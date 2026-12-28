import test from "node:test";
import assert from "node:assert/strict";
import worker from "../worker.js";
import { libraryMatches, libraryStream } from "../torbox-native.js";
const meta = {
  type: "series",
  id: "tt0052442",
  name: "One Step Beyond",
  year: "1959–1961",
};
const id = meta.id + ":1:2";
const item = {
  id: 33,
  download_type: "torrent",
  name: "One Step Beyond (1959)",
  download_finished: true,
  files: [
    { id: 45, name: "One.Step.Beyond.S01E01.mp4", size: 20 },
    { id: 78, name: "Season 1/One.Step.Beyond.S01E02.1080p.mp4", size: 25 },
  ],
};
test("library lookup selects one episode and rejects incomplete or ambiguous packs", () => {
  const matches = (x) => libraryMatches([x], meta, "series", id, 1080);
  assert.equal(matches(item)[0].asset, "torbox:torrent:33:78");
  for (const override of [
    { name: "One Step Beyond 2020" },
    { download_finished: false },
    { download_present: false },
    { files: [...item.files, item.files[1]] },
    { airlocked: true },
  ])
    assert.deepEqual(matches({ ...item, ...override }), []);
  assert.deepEqual(libraryMatches([item], meta, "series", id, 720), []);
});
test("movie matches title and year, not similarly named titles", () => {
  const target = {
    id: "tt2285752",
    name: "Tears of Steel",
    type: "movie",
    year: 2012,
  };
  const match = (name) =>
    libraryMatches(
      [
        {
          ...item,
          name,
          download_type: "webdl",
          files: [{ name: name + ".mkv", size: 100, id: 2 }],
        },
      ],
      target,
      "movie",
      target.id,
      Infinity,
    );
  assert.equal(match("Tears of Steel (2012)")[0].asset, "torbox:web:33:2");
  assert.deepEqual(match("Tears of Steel 2 (2012)"), []);
  assert.deepEqual(match("Tears of Steel (2018)"), []);
});
test("native library works during a private upstream 429 with no raw torrents exposed", async (t) => {
  const origin = "https://example.org",
    secret = "private-fixture";
  const entries = new Map();
  const env = {
    PUBLIC_MODE: "true",
    ENABLE_CREDENTIALS: "true",
    VAULT_KEY: "ab".repeat(32),
    ENABLE_PRIVATE_TORRENTIO: "true",
    PRIVATE_TORRENTIO_ORIGIN: "https://addon.example.org",
    USER_VAULT: {
      put: (k, v) => entries.set(k, v),
      get: (k) => JSON.parse(entries.get(k)),
    },
    REQUEST_LIMITER: { limit: () => ({ success: true }) },
  };
  const visits = [];
  t.mock.method(globalThis, "fetch", async (url, opts) => {
    const u = new URL(url);
    visits.push(u.pathname);
    if (u.host === "addon.example.org")
      return new Response(null, { status: 429 });
    if (u.host === "v3-cinemeta.strem.io") {
      assert.equal(opts.headers, undefined);
      return Response.json({ meta });
    }
    assert.equal(u.host, "api.torbox.app");
    if (u.pathname.endsWith("/search")) {
      assert.equal(opts.headers.authorization, "Bearer " + secret);
      assert.equal(u.searchParams.get("files"), "true");
      return Response.json({ success: true, data: [item] });
    }
    assert.equal(u.searchParams.get("file_id"), "78");
    return Response.json({
      success: true,
      data: "https://cdn.example.org/episode.mp4",
    });
  });
  const config = await worker.fetch(
    new Request(origin + "/api/config", {
      method: "POST",
      headers: { origin },
      body: JSON.stringify({
        credentials: { torBox: secret },
        settings: "cfg-balanced-10-any",
        privateTorrentio: "https://addon.example.org/config/manifest.json",
        torBoxLibrary: true,
      }),
    }),
    env,
  );
  assert.equal(config.status, 201);
  const { manifest } = await config.json();
  const result = await worker.fetch(
    new Request(new URL("stream/series/" + id + ".json", manifest)),
    env,
  );
  assert.equal(result.headers.get("X-TorBox-Library"), "resolved");
  assert.equal(result.headers.get("X-Torrentio-Status"), "http-429");
  const { streams } = await result.json();
  assert.equal(streams[0].url, "https://cdn.example.org/episode.mp4");
  assert.ok(!JSON.stringify(streams).includes(secret));
  assert.equal(streams[0].infoHash, undefined);
  assert.ok(visits.includes("/v1/api/downloads/search"));
});
test("provider refusal does not expose tokens", async () => {
  const result = await libraryStream(
    "secret",
    "series",
    id,
    Infinity,
    async (url) =>
      String(url).includes("cinemeta")
        ? Response.json({ meta })
        : new Response(null, { status: 401 }),
  );
  assert.deepEqual(result, { state: "http-401" });
});
test("hydrate TorBox search summaries using the selected item ID", async () => {
  for (const [kind, route] of [
    ["torrent", "torrents"],
    ["webdl", "webdl"],
    ["usenet", "usenet"],
  ]) {
    const result = await libraryStream(
      "private-token",
      "series",
      id,
      Infinity,
      async (url, opts) => {
        const u = new URL(url);
        if (u.host.includes("cinemeta")) return Response.json({ meta });
        if (u.pathname.endsWith("/search"))
          return Response.json({
            success: true,
            data: [{ download_type: kind, id: 33, progress: 1, cached: true }],
          });
        if (u.pathname.endsWith("/myitem")) {
          assert.equal(u.pathname, "/v1/api/" + route + "/myitem");
          assert.equal(u.searchParams.get("id"), "33");
          assert.equal(opts.headers.authorization, "Bearer private-token");
          return Response.json({
            success: true,
            data: { ...item, download_type: kind },
          });
        }
        assert.equal(u.pathname, "/v1/api/" + route + "/requestdl");
        assert.equal(u.searchParams.get("file_id"), "78");
        assert.equal(
          u.searchParams.get((kind === "webdl" ? "web" : kind) + "_id"),
          "33",
        );
        return Response.json({
          success: true,
          data: "https://cdn.example.org/video.mp4",
        });
      },
    );
    assert.equal(result.state, "resolved");
  }
});
test("distinguish empty search, unavailable files, identity and resolution", async () => {
  for (const [data, state] of [
    [[], "empty"],
    [[{ ...item, download_present: false }], "no-files"],
    [[{ ...item, name: "Another series" }], "no-match"],
    [[item], "quality"],
  ]) {
    const result = await libraryStream(
      "private-token",
      "series",
      id,
      720,
      async (u) =>
        String(u).includes("cinemeta")
          ? Response.json({ meta })
          : Response.json({ success: true, data }),
    );
    assert.equal(result.state, state);
  }
});
