import test from "node:test";
import assert from "node:assert/strict";
import { saveOffline, downloadName } from "../offline.js";
import worker from "../worker.js";
function sink() {
  const chunks = [];
  return {
    chunks,
    async createWritable() {
      return {
        write: (x) => chunks.push(...x),
        close: () => chunks.push("done"),
        abort: () => chunks.push("abort"),
      };
    },
  };
}
const headers = { "content-disposition": "attachment; filename=example.mp4" };
test("offline retries an interrupted episode from the last written byte", async () => {
  const out = sink();
  let calls = 0;
  await saveOffline(
    "test",
    4,
    out,
    new AbortController().signal,
    () => {},
    async (u, o) => {
      if (!calls++) return new Response(new Uint8Array([1, 2]), { headers });
      assert.equal(o.headers.Range, "bytes=2-");
      return new Response(new Uint8Array([3, 4]), {
        status: 206,
        headers: { ...headers, "content-range": "bytes 2-3/4" },
      });
    },
  );
  assert.deepEqual(out.chunks, [1, 2, 3, 4, "done"]);
  assert.equal(
    downloadName("folder/Show.S02E01.mkv"),
    "MediaForge-Show.S02E01.mkv",
  );
});
test("cancelled and mismatched downloads never commit", async () => {
  for (const cancel of [true, false]) {
    const out = sink(),
      c = new AbortController();
    await assert.rejects(
      saveOffline(
        "test",
        3,
        out,
        c.signal,
        () => {
          if (cancel) c.abort();
        },
        async () => new Response(new Uint8Array([1]), { headers }),
      ),
    );
    assert.deepEqual(out.chunks, [1, "abort"]);
  }
});
test("private Torrentio discovery matches Real-Debrid and EasyDebrid without TorBox", async (t) => {
  const origin = "https://example.org",
    hash = "a".repeat(40),
    filename = "Film.mp4",
    map = new Map();
  const env = {
    ENABLE_CREDENTIALS: "true",
    PUBLIC_MODE: "true",
    VAULT_KEY: "ad".repeat(32),
    REQUEST_LIMITER: { limit: () => ({ success: true }) },
    USER_VAULT: {
      put: (k, v) => map.set(k, v),
      get: (k) => JSON.parse(map.get(k) || "null"),
    },
    TRANSFER_RESERVATIONS: {},
  };
  const credentials = {
    realDebrid: "private-real",
    easyDebrid: "private-easy",
  };
  const call = (u, o) => worker.fetch(new Request(u, o), env);
  const r = await call(origin + "/api/config", {
    method: "POST",
    headers: { origin },
    body: JSON.stringify({
      settings: "cfg-balanced-10-any",
      credentials,
      otherSources: true,
    }),
  });
  assert.equal(r.status, 201);
  const { manifest } = await r.json();
  const log = [];
  t.mock.method(globalThis, "fetch", async (url, opts) => {
    const u = new URL(url);
    log.push([u.hostname, u.pathname, opts.headers?.authorization]);
    if (u.hostname === "torrentio.strem.fun")
      return Response.json({
        streams: [{ infoHash: hash, fileIdx: 0, behaviorHints: { filename } }],
      });
    if (u.hostname === "easydebrid.com")
      return Response.json(
        u.pathname.endsWith("lookup")
          ? { cached: [true] }
          : { files: [{ filename, url: "https://media.example/easy" }] },
      );
    if (u.pathname.endsWith("/torrents"))
      return Response.json([{ id: "ABC", status: "downloaded", hash }]);
    if (u.pathname.endsWith("/ABC"))
      return Response.json({
        files: [{ selected: 1, path: "/Film.mp4" }],
        links: ["https://example.org/asset"],
      });
    return Response.json({ download: "https://media.example/real" });
  });
  const reply = await call(new URL("stream/movie/tt1234567.json", manifest));
  const { streams } = await reply.json();
  assert.equal(streams.length, 2);
  assert.ok(!JSON.stringify(streams).includes("private-"));
  assert.equal(log.length, 3);
  for (const stream of streams) {
    const p = await call(stream.url);
    assert.equal(p.status, 307);
    assert.equal(
      p.headers.get("location"),
      "https://media.example/" +
        (stream.name.includes("Real-Debrid") ? "real" : "easy"),
    );
  }
  for (const [host, , auth] of log)
    assert.equal(
      auth,
      host === "torrentio.strem.fun"
        ? undefined
        : "Bearer " +
            (host === "easydebrid.com"
              ? credentials.easyDebrid
              : credentials.realDebrid),
    );
});
