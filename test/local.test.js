import test from "node:test";
import assert from "node:assert/strict";
import { mkdtempSync, rmSync } from "node:fs";
import { join } from "node:path";
import { tmpdir } from "node:os";
import { serve } from "../local/server.js";

async function setup(t, fetcher) {
  const ctrl = new AbortController(),
    dir = mkdtempSync(join(tmpdir(), "forge-"));
  t.after(() => {
    ctrl.abort();
    rmSync(dir, { recursive: true, force: true });
  });
  const { origin, hash } = new URL(
    await serve({
      destination: dir,
      dir,
      token: "private-fixture",
      signal: ctrl.signal,
      fetcher,
    }),
  );
  return (body, headers = {}) =>
    fetch(origin + "/api", {
      method: "POST",
      headers: { origin, authorization: "Bearer " + hash.slice(1), ...headers },
      body: JSON.stringify(body),
    });
}
test("local dashboard authenticates requests, rejects cross-origin calls and blocks arbitrary URLs", async (t) => {
  const api = await setup(t, () => assert.fail());
  const status = { action: "status" };
  assert.equal(
    (await api(status, { authorization: "Bearer wrong" })).status,
    403,
  );
  assert.equal(
    (await api(status, { origin: "https://unrelated.example" })).status,
    403,
  );
  assert.deepEqual(await (await api(status)).json(), {
    connected: true,
    jobs: [],
  });
  assert.equal((await api({ action: "start", choice: "sample" })).status, 400);
  assert.equal(
    (
      await api({
        action: "start",
        choice: "https://example.org",
        consent: true,
      })
    ).status,
    404,
  );
});
test("dashboard uses opaque episode choices and never returns the TorBox credential", async (t) => {
  const api = await setup(t, async () =>
    Response.json({
      streams: [
        {
          fileIdx: 3,
          infoHash: "d".repeat(40),
          behaviorHints: { filename: "Film.S02E03.mp4" },
        },
      ],
    }),
  );
  const results = await (
    await api({ action: "search", type: "series", id: "tt1234567:2:3" })
  ).json();
  assert.equal(results.length, 1);
  assert.equal(results[0].path, "Film.S02E03.mp4");
  assert.ok(results[0].choice);
  assert.ok(!JSON.stringify(results).includes("private-fixture"));
});
test("duplicate starts are rejected and cancellation releases a local job", async (t) => {
  const api = await setup(
    t,
    (_, opts) =>
      new Promise((_, reject) =>
        opts.signal.addEventListener("abort", () => reject(Error())),
      ),
  );
  const start = { action: "start", choice: "sample", consent: true };
  for (let i = 0; i < 2; i++) {
    const res = await api(
      i
        ? { action: "retry", name: "Big-Buck-Bunny.ogv", consent: true }
        : start,
    );
    assert.equal(res.status, 202);
    const { name } = await res.json();
    assert.equal((await api(start)).status, 409);
    await api({ action: "cancel", name });
    const status = await (await api({ action: "status" })).json();
    assert.equal(status.jobs[0].state, "cancelled");
  }
});
