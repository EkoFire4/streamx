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
  let mode = "normal";
  let posts = 0,
    selected,
    onlyCached;
  t.mock.method(globalThis, "fetch", async (url, options) => {
    const u = new URL(url);
    if (u.hostname === "nexus-369.neur.tb-cdn.st") {
      if (mode === "download")
        return new Response(new Uint8Array(75), {
          headers: {
            "content-type": "video/mp4",
            "content-length": "75",
            "set-cookie": secret,
          },
        });
      if (mode === "private" && options.headers.Range !== "bytes=0-1023") {
        assert.equal(options.redirect, "manual");
        assert.deepEqual(options.headers, {
          "Accept-Encoding": "identity",
          Range: "bytes=10-14",
        });
        return new Response(new Uint8Array(5), {
          status: 206,
          headers: {
            "content-range": "bytes 10-14/75",
            "content-type": "video/mp4",
            location: secret,
            "set-cookie": secret,
          },
        });
      }
      assert.deepEqual(options.headers, { Range: "bytes=0-1023" });
      return new Response(new Uint8Array(75), {
        status: 206,
        headers: { "Content-Range": "bytes 0-74/75" },
      });
    }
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
    if (u.pathname.endsWith("mylist") && u.searchParams.get("files") === "true")
      return data([{ id: 99, hash, download_finished: true, files: [file] }]);
    if (u.pathname.endsWith("mylist"))
      return data(posts ? [{ id: 99, hash }] : []);
    if (u.pathname.endsWith("createtorrent")) {
      posts++;
      onlyCached = options.body.get("add_only_if_cached");
      return data({ torrent_id: 99 });
    }
    if (u.pathname.endsWith("myitem") && mode === "outage")
      return new Response(null, { status: 503 });
    if (u.pathname.endsWith("myitem") && mode === "locked")
      return data({ id: 99, hash, airlocked: true });
    if (u.pathname.endsWith("myitem"))
      return data({ id: 99, hash, download_finished: true, files: [file] });
    if (u.pathname.endsWith("requestdl")) {
      if (mode === "private")
        return data("https://nexus-369.neur.tb-cdn.st/file?auth=" + secret);
      if (mode === "timeout") throw new DOMException(secret, "TimeoutError");
      if (mode === "bad-body") return new Response(secret);
      if (mode === "denied") return new Response(secret, { status: 403 });
      selected = u.searchParams.get("file_id");
      return data("https://nexus-369.neur.tb-cdn.st/file.mp4");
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
    "https://nexus-369.neur.tb-cdn.st/file.mp4",
  );
  assert.equal(posts, 1);
  assert.equal(onlyCached, "true");
  assert.equal(selected, "18");
  const probe = await call(url, { headers: { "X-MediaForge-Probe": "range" } });
  assert.equal(probe.status, 200);
  assert.equal(probe.headers.get("location"), null);
  assert.match(await probe.text(), /first 75 bytes/);
  mode = "private";
  const stream = await call(url, {
    headers: {
      range: "bytes=10-14",
      authorization: "Bearer private",
      cookie: "secret",
    },
  });
  assert.equal(stream.status, 206);
  assert.equal(stream.headers.get("content-range"), "bytes 10-14/75");
  assert.equal(stream.headers.get("location"), null);
  assert.equal(stream.headers.get("set-cookie"), null);
  assert.equal((await stream.arrayBuffer()).byteLength, 5);
  const check = await call(url, { headers: { "X-MediaForge-Probe": "range" } });
  assert.equal(check.status, 200);
  assert.ok(!(await check.text()).includes(secret));
  mode = "download";
  const download = await call(url + "?download=1");
  assert.equal(download.status, 200);
  assert.equal(
    download.headers.get("content-disposition"),
    'attachment; filename="MediaForge-Show.S01E02.1080p.mp4"',
  );
  assert.equal((await download.arrayBuffer()).byteLength, 75);
  assert.equal(download.headers.get("set-cookie"), null);
  mode = "outage";
  assert.equal((await call(url)).status, 307);
  mode = "locked";
  assert.equal((await call(url)).status, 403);
  mode = "timeout";
  const timeout = await call(url);
  assert.equal(timeout.status, 504);
  assert.equal(await timeout.text(), "TorBox download link timed out");
  mode = "bad-body";
  assert.equal(
    await (await call(url)).text(),
    "TorBox returned an unreadable download response",
  );
  mode = "denied";
  const denied = await call(url);
  assert.equal(denied.status, 502);
  assert.equal(await denied.text(), "TorBox download link returned HTTP 403");
  assert.equal(posts, 1);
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

test("rank cached episode files before limiting and enforce the per-file cap", async () => {
  const items = [2160, 1080, 720].map((quality, i) => ({
    hash: String(i + 1).repeat(40),
    index: 7,
    path: path.replace("1080", quality),
    quality,
  }));
  const data = items.map(({ hash, path }, i) => ({
    hash,
    files: [
      { name: path, size: [18e9, 3e9, 1e9][i] },
      { name: "other.mp4", size: 50e9 },
    ],
  }));
  const search = (options = {}) =>
    findNew({
      env: { VAULT_KEY: "ab".repeat(32) },
      origin,
      installation: hash,
      type: "series",
      id,
      limit: 1,
      publicSearch: { items },
      fetcher: async () => Response.json({ success: true, data }),
      ...options,
    });
  const small = await search();
  assert.equal(small.streams.length, 1);
  assert.match(small.streams[0].title, /1\.00 GB · 720p/);
  assert.equal(
    (await search({ profile: "cinema" })).streams[0].behaviorHints.videoSize,
    18e9,
  );
  assert.equal(
    (await search({ profile: "cinema", maxFileMB: 1000 })).streams[0]
      .behaviorHints.videoSize,
    1e9,
  );
  assert.equal((await search({ maxFileMB: 500 })).state, "size-limit");
});
