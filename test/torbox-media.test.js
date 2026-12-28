import test from "node:test";
import assert from "node:assert/strict";
import { relayMedia } from "../torbox-media.js";
import { torBox } from "../providers.js";
const target = new URL("https://cdn.torbox.app/video?auth=fixture-secret");
const req = (range) =>
  new Request("https://example.test/play", { headers: range ? { range } : {} });
test("private TorBox delivery rejects unrelated hosts, arbitrary ports and API redirects", async () => {
  for (const url of [
    "https://cdn.torbox.app.example.com",
    "https://api.torbox.app",
    "https://cdn.torbox.app:8443",
  ]) {
    const provider = torBox("fixture-secret", async () =>
      Response.json({ success: true, data: url + "/fixture-secret" }),
    );
    await assert.rejects(provider.playback("torbox:torrent:123:2"), {
      code: "unsafe",
    });
  }
});
test("relay supports full playback, open-ended ranges and suffix seeks", async () => {
  for (const [range, expected, length] of [
    [null, null, 20],
    ["bytes=15-", "bytes 15-19/20", 5],
    ["bytes=-7", "bytes 13-19/20", 7],
  ]) {
    const r = await relayMedia(
      target,
      req(range),
      20,
      async () =>
        new Response(new Uint8Array(length), {
          status: range ? 206 : 200,
          headers: {
            "content-type": "video/mp4",
            "content-length": String(length),
            ...(range ? { "content-range": expected } : {}),
          },
        }),
    );
    assert.equal(r.status, range ? 206 : 200);
    assert.equal(r.headers.get("content-range"), expected);
    assert.equal((await r.arrayBuffer()).byteLength, length);
  }
});
test("relay never follows redirects or forwards errors, invalid ranges or incorrect bytes", async () => {
  for (const response of [
    Response.redirect(target),
    new Response("fixture-secret", { status: 403 }),
    new Response("fixture-secret", {
      status: 206,
      headers: { "content-type": "video/mp4", "content-range": "bytes 1-2/20" },
    }),
  ]) {
    const r = await relayMedia(
      target,
      req("bytes=0-1"),
      20,
      async () => response,
    );
    assert.equal(r.status, 502);
    assert.doesNotMatch(await r.text(), /fixture-secret/);
  }
  assert.equal(
    (await relayMedia(target, req("bytes=20-"), 20, () => assert.fail()))
      .status,
    416,
  );
});
