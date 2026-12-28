import test from "node:test";
import assert from "node:assert/strict";
import { torBox } from "../providers.js";
test("TorBox resolves existing selected torrent file", async () => {
  const p = torBox("fixture-secret", async (u) => {
    assert.equal(u.pathname, "/v1/api/torrents/requestdl");
    assert.equal(u.searchParams.get("file_id"), "2");
    assert.equal(u.searchParams.get("redirect"), "false");
    return Response.json({
      success: true,
      data: "https://example.test/video.mp4",
    });
  });
  assert.equal(
    await p.resolve("torbox:torrent:123:2"),
    "https://example.test/video.mp4",
  );
});
test("TorBox rejects token-bearing links", async () => {
  const p = torBox("fixture-secret", async () =>
    Response.json({
      success: true,
      data: "https://example.test/video?token=fixture-secret",
    }),
  );
  await assert.rejects(p.resolve("torbox:web:123:2"));
});

test("TorBox recovers unreadable link responses via a manual CDN redirect", async () => {
  const calls = [];
  const p = torBox("fixture-secret", async (u, opts) => {
    calls.push([
      u.searchParams.get("redirect"),
      opts.redirect,
      u.searchParams.get("file_id"),
    ]);
    return calls.length === 1
      ? new Response("invalid")
      : Response.redirect("https://cdn.torbox.app/file", 302);
  });
  assert.equal(
    await p.resolve("torbox:torrent:94:7"),
    "https://cdn.torbox.app/file",
  );
  assert.deepEqual(calls, [
    ["false", "manual", "7"],
    ["true", "manual", "7"],
  ]);
});

test("TorBox never forwards unsafe redirects or retries account rejection", async () => {
  for (const url of [
    "https://cdn.torbox.app/%2566ixture-secret",
    "https://evil.test/file",
    "https://api.torbox.app/file",
  ]) {
    const p = torBox("fixture-secret", async () => Response.redirect(url));
    await assert.rejects(p.resolve("torbox:torrent:123:2"), { code: "unsafe" });
  }
  let calls = 0;
  const p = torBox("fixture-secret", async () => {
    calls++;
    return Response.json({
      success: false,
      error: "BAD_TOKEN",
      detail: "fixture-secret",
    });
  });
  await assert.rejects(p.resolve("torbox:torrent:123:2"), {
    code: "account",
    message: "TorBox declined the account or subscription",
  });
  assert.equal(calls, 1);
});
