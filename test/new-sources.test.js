import test from "node:test";
import assert from "node:assert/strict";
import worker from "../worker.js";
import { findNew } from "../new-sources.js";
const origin = "https://example.test",
  hash = "a".repeat(40),
  path = "Show.S01E02.1080p.mp4",
  id = "tt1234567:1:2";
const fixture = {
  infoHash: hash,
  fileIdx: 7,
  behaviorHints: { filename: path },
};
const file = { id: 18, name: path, size: 75 };
test("new episode outside library resolves only on playback and cannot be replayed after revocation", async (t) => {
  const map = new Map(),
    secret = "fake-credential";
  const env = {
    ENABLE_CREDENTIALS: "true",
    PUBLIC_MODE: "true",
    VAULT_KEY: "bd".repeat(32),
    REQUEST_LIMITER: { limit: () => ({ success: true }) },
    USER_VAULT: {
      put: (k, v) => map.set(k, v),
      get: (k) => JSON.parse(map.get(k) || "null"),
      delete: (k) => map.delete(k),
    },
    TRANSFER_RESERVATIONS: {
      idFromName: (x) => x,
      get: () => ({ fetch: async () => Response.json({ claimed: true }) }),
    },
  };
  let posts = 0,
    selected,
    onlyCached;
  t.mock.method(globalThis, "fetch", async (url, options) => {
    const u = new URL(url);
    if (u.hostname === "torrentio.strem.fun") {
      assert.equal(options.headers, undefined);
      return Response.json({
        streams: [
          fixture,
          { ...fixture, behaviorHints: { filename: "Show.S01E03.mp4" } },
        ],
      });
    }
    assert.equal(u.hostname, "api.torbox.app");
    const data = (x) => Response.json({ success: true, data: x });
    if (u.pathname.endsWith("checkcached"))
      return data([{ hash, files: [file] }]);
    if (u.pathname.endsWith("mylist")) return data([]);
    if (u.pathname.endsWith("createtorrent")) {
      posts++;
      onlyCached = options.body.get("add_only_if_cached");
      return data({ torrent_id: 99 });
    }
    if (u.pathname.endsWith("myitem"))
      return data({ id: 99, hash, download_finished: true, files: [file] });
    if (u.pathname.endsWith("requestdl")) {
      selected = u.searchParams.get("file_id");
      return data("https://media.example/file.mp4");
    }
    throw Error();
  });
  const call = (url, opts) => worker.fetch(new Request(url, opts), env);
  const config = await call(origin + "/api/config", {
    method: "POST",
    headers: { origin },
    body: JSON.stringify({
      credentials: { torBox: secret },
      settings: "cfg-balanced-10-any",
      newSources: true,
    }),
  });
  const { manifest } = await config.json();
  const token = new URL(manifest).pathname.split("/")[1].slice(2);
  const r = await call(new URL("stream/series/" + id + ".json", manifest));
  assert.equal(r.headers.get("X-New-Sources"), "found");
  const { streams } = await r.json();
  assert.equal(streams.length, 1);
  assert.equal(streams[0].infoHash, undefined);
  const { url } = streams[0];
  assert.ok(url.startsWith(origin + "/play/"));
  assert.ok(!url.includes(token) && !url.includes(secret));
  assert.equal((await call(url, { method: "HEAD" })).status, 200);
  assert.equal((await call(url + "00")).status, 404);
  assert.equal(posts, 0);
  const playback = await call(url);
  assert.equal(playback.status, 307);
  assert.equal(
    playback.headers.get("location"),
    "https://media.example/file.mp4",
  );
  assert.equal(posts, 1);
  assert.equal(onlyCached, "true");
  assert.equal(selected, "18");
  await call(origin + "/api/config", {
    method: "DELETE",
    headers: { origin, authorization: "Bearer " + token },
  });
  assert.equal((await call(url)).status, 403);
  assert.equal(posts, 1);
});
test("new search rejects wrong episode in cache and handles empty cache", async () => {
  for (const data of [
    [],
    [{ hash, files: [{ ...file, name: "Show.S01E03.mp4" }] }],
  ]) {
    const result = await findNew({
      type: "series",
      id,
      token: "fake",
      limit: 10,
      fetcher: async (u) =>
        String(u).includes("torrentio")
          ? Response.json({ streams: [fixture] })
          : Response.json({ success: true, data }),
    });
    assert.deepEqual(result.streams, []);
  }
});

test("configured upstream sources reach TorBox during public Torrentio failure", async () => {
  const candidate = {
    type: "series",
    id,
    filename: path,
    fileIdx: 7,
    infoHash: hash,
    quality: 1080,
    sizeBytes: 75,
    source: "Private Comet",
  };
  const result = await findNew({
    env: { VAULT_KEY: "bd".repeat(32) },
    installation: "a".repeat(64),
    origin,
    type: "series",
    id,
    limit: 5,
    token: "fixture-key",
    upstream: [
      candidate,
      { ...candidate, source: "Private StremThru" },
      { ...candidate, id: "tt1234567:1:1" },
    ],
    fetcher: async (u, o) => {
      if (String(u).includes("torrentio"))
        return new Response(null, { status: 429 });
      assert.equal(new URL(u).searchParams.get("hash"), hash);
      assert.equal(o.headers.authorization, "Bearer fixture-key");
      return Response.json({ success: true, data: [{ hash, files: [file] }] });
    },
  });
  assert.equal(result.count, 1);
  assert.equal(result.streams.length, 1);
  assert.ok(result.streams[0].url.startsWith(origin + "/play/"));
});
