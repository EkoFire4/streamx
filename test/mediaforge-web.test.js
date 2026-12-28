import test from "node:test";
import assert from "node:assert/strict";
import web from "../mediaforge-web.js";
test("MediaForge keeps the installation identity and only changes display names", async () => {
  const data = { id: "org.streamx.discovery", name: "StreamX · balanced" };
  const r = await web.fetch(new Request("https://example.org/manifest.json"), {
    ADDON: { fetch: () => Response.json(data) },
  });
  assert.deepEqual(await r.json(), { ...data, name: "MediaForge · balanced" });
});
test("configuration retains origin and untouched response", async () => {
  const req = new Request("https://example.org/api/config", {
    method: "POST",
    body: "{}",
  });
  const result = Response.json({
    manifest: "https://example.org/manifest.json",
  });
  assert.equal(
    await web.fetch(req, {
      ADDON: {
        fetch: (r) => {
          assert.equal(r, req);
          return result;
        },
      },
    }),
    result,
  );
});
import { publicAddon } from "../web-torrentio.js";
test("public Torrentio passes only the episode ID and preserves nonzero indices", async () => {
  const env = { ADDON: { fetch: (r) => Response.json({ streams: [] }) } };
  const r = await publicAddon(
    new Request(
      "https://example.org/torrentio/cfg-balanced-10-any/stream/series/tt1234567%3A1%3A2.json",
    ),
    env,
    async (url) => {
      assert.equal(
        url,
        "https://torrentio.strem.fun/stream/series/tt1234567:1:2.json",
      );
      return Response.json({
        streams: [
          {
            infoHash: "a".repeat(40),
            fileIdx: 3,
            behaviorHints: { filename: "Film.S01E02.mkv" },
          },
        ],
      });
    },
  );
  assert.equal((await r.json()).streams[0].fileIdx, 3);
  assert.equal(
    (
      await publicAddon(
        new Request("https://example.org/torrentio/u-secret/manifest.json"),
        env,
      )
    ).status,
    404,
  );
});
