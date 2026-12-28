import test from "node:test";
import assert from "node:assert/strict";
import { findNew, searchPublic } from "../new-sources.js";
import { limited } from "../provider-fetch.js";
import { retryWindow } from "../torrentio-cooldown.js";
function cache() {
  const values = new Map();
  return {
    values,
    get(k, t) {
      const v = values.get(k);
      return v && t === "json" ? JSON.parse(v) : v;
    },
    put(k, v) {
      values.set(k, v);
    },
  };
}
test("shared public cooldown skips Torrentio across titles and TorBox Search selects the requested episode", async () => {
  const kv = cache(),
    hash = "b".repeat(40),
    calls = [];
  const fetcher = async (url, options) => {
    const u = new URL(url);
    calls.push(u);
    if (u.hostname === "torrentio.strem.fun")
      return new Response(null, {
        status: 429,
        headers: { "retry-after": "120" },
      });
    if (u.hostname === "search-api.torbox.app")
      return Response.json({
        success: true,
        data: {
          metadata: { imdb_id: "tt1234567" },
          torrents: [{ type: "torrent", hash, cached: true }],
        },
      });
    return Response.json({
      success: true,
      data: [
        {
          hash,
          files: [
            { name: "Show.S01E01.mp4", size: 11 },
            { name: "Show.S01E02.720p.mp4", size: 22 },
          ],
        },
      ],
    });
  };
  const first = await searchPublic("movie", "tt2285752", fetcher, kv);
  assert.equal(first.retry, 120);
  const result = await findNew({
    env: { STREAM_CACHE: kv, VAULT_KEY: "ab".repeat(32) },
    installation: "a".repeat(64),
    origin: "https://example.org",
    token: "dummy-test",
    type: "series",
    id: "tt1234567:1:2",
    fetcher,
    limit: 5,
  });
  assert.equal(calls.length, 3);
  assert.equal(calls[1].pathname, "/torrents/imdb_id:tt1234567");
  assert.equal(calls[1].searchParams.get("episode"), "2");
  assert.equal(calls[1].searchParams.get("season"), "1");
  assert.equal(result.streams[0].behaviorHints.videoSize, 22);
  assert.match(result.streams[0].title, /TorBox Search/);
  assert.doesNotMatch(
    JSON.stringify([...kv.values]),
    /dummy-test|Show|tt1234567/,
  );
});
test("HTTP date and provider-specific cooldowns keep other providers available", async () => {
  const kv = cache();
  let calls = 0;
  const date = new Date(Date.now() + 90000).toUTCString();
  assert.ok(retryWindow(date).seconds >= 89);
  const request = async () => {
    calls++;
    return new Response(null, {
      status: 429,
      headers: { "retry-after": date },
    });
  };
  await limited(request, "one", kv)();
  const blocked = await limited(request, "one", kv)();
  assert.equal(blocked.status, 429);
  assert.ok(Number(blocked.headers.get("retry-after")) > 0);
  await limited(request, "two", kv)();
  assert.equal(calls, 2);
});
test("public discovery reuses only normalized results", async () => {
  const kv = cache();
  let calls = 0;
  const fetcher = async () => {
    calls++;
    return Response.json({
      streams: [
        {
          infoHash: "c".repeat(40),
          fileIdx: 3,
          url: "https://example.com/secret",
          behaviorHints: { filename: "Film.mp4" },
        },
      ],
    });
  };
  for (let i = 0; i < 2; i++)
    assert.equal(
      (await searchPublic("movie", "tt2285752", fetcher, kv)).items.length,
      1,
    );
  assert.equal(calls, 1);
  assert.doesNotMatch(JSON.stringify([...kv.values]), /secret/);
});
