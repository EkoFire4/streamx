import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { createHash } from "node:crypto";
import { execFileSync, spawn } from "node:child_process";
import { createServer } from "node:https";
import { once } from "node:events";
import { torrentio, normalizeSources } from "../torrentio.js";
import { resolveUserTorrent } from "../providers.js";
import { runJob, retrieve } from "../jobs.js";
import { download } from "../download.js";

const hash = "a".repeat(40),
  path = "Show.S01E02.mp4",
  id = "tt1234567:1:2";
const source = {
  infoHash: hash,
  fileIdx: 1,
  behaviorHints: { filename: path },
  name: "1080p",
  title: "👤 3",
};
const sha = (b) => createHash("sha256").update(b).digest("hex");
function temp(t) {
  const dir = fs.mkdtempSync(join(tmpdir(), "sx-"));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  return dir;
}
function movie(dir) {
  const file = join(dir, "source.mp4");
  execFileSync("ffmpeg", [
    "-v",
    "error",
    "-f",
    "lavfi",
    "-i",
    "testsrc2=size=128x96:duration=1",
    "-c:v",
    "mpeg4",
    file,
  ]);
  return fs.readFileSync(file);
}
test("episode matching, quality ranking and duplicate swarm entries", () => {
  const streams = [
    source,
    { ...source, title: "👤 7" },
    { ...source, infoHash: "b".repeat(40), name: "4k" },
    ...["Show.S01E01.mp4", "Show.S01E02E03.mp4", "Sample.S01E02.mp4"].map(
      (filename) => ({ ...source, fileIdx: 4, behaviorHints: { filename } }),
    ),
  ];
  assert.deepEqual(
    normalizeSources(streams, "series", id).map((s) => s.seeds),
    [3, 7],
  );
  assert.equal(normalizeSources([source], "movie", "tt1234567").length, 1);
});
test("independent empty, HTTP and timeout diagnostics", async () => {
  for (const [response, message] of [
    [new Response("", { status: 403 }), /403/],
    [new DOMException("secret", "TimeoutError"), /timeout/],
  ]) {
    await assert.rejects(
      torrentio("series", id, async () => {
        if (response instanceof Error) throw response;
        return response;
      }),
      message,
    );
  }
  assert.deepEqual(
    await torrentio("series", id, async () => Response.json({ streams: [] })),
    [],
  );
});
test("TorBox uses the matched nonzero file and its opaque ID", async () => {
  const expected = { index: 1, path, sizeBytes: 9 };
  const files = [
    { name: "Other.mp4", id: 4 },
    { name: "Season/" + path, id: 51, size: 9 },
  ];
  let request;
  const fetcher = async (url) => {
    if (String(url).includes("mylist"))
      return Response.json({
        success: true,
        data: [{ hash, download_finished: true, files, id: 7 }],
      });
    request = new URL(url);
    return Response.json({ success: true, data: "https://example.org/film" });
  };
  assert.ok(
    await resolveUserTorrent({ torBox: "fixture" }, hash, 1, fetcher, expected),
  );
  assert.equal(request.searchParams.get("file_id"), "51");
  files[0].name = path;
  assert.equal(
    await resolveUserTorrent({ torBox: "fixture" }, hash, 1, fetcher, expected),
    null,
  );
});
test("uncertain POST cannot be repeated across retries", async (t) => {
  const dir = temp(t);
  let posts = 0;
  const input = {
    token: "private-test",
    hash,
    expected: { index: 1, path },
    authorised: true,
    consent: true,
  };
  const fetcher = async (url, o) => {
    if (o.method === "POST") {
      posts++;
      throw Error(input.token);
    }
    return Response.json({
      success: true,
      data: String(url).includes("checkcached") ? [{ hash }] : [],
    });
  };
  const run = () =>
    retrieve(input, dir, new AbortController().signal, fetcher, 0);
  await assert.rejects(run(), /unavailable/);
  await assert.rejects(run(), /reserved/);
  assert.equal(posts, 1);
});
test("cancel persists state without credentials or final file", async (t) => {
  const dir = temp(t),
    output = join(dir, "out"),
    controller = new AbortController();
  const plan = {
    url: "https://example.org/?private-test",
    authorised: true,
    size: 10,
    sha256: sha("test"),
  };
  const reports = [];
  await assert.rejects(
    runJob(plan, output, {
      dir,
      signal: controller.signal,
      report: (j) => reports.push(j),
      fetcher: async () => {
        controller.abort();
        throw Error(plan.url);
      },
    }),
    /Cancelled/,
  );
  assert.equal(reports.at(-1).state, "cancelled");
  assert.ok(!fs.existsSync(output));
  assert.ok(
    !fs
      .readFileSync(join(dir, reports[0].id + ".json"), "utf8")
      .includes("private-test"),
  );
});
test("interrupted download resumes exact range and rejects bad digest", async (t) => {
  const dir = temp(t),
    output = join(dir, "out"),
    bytes = movie(dir);
  let calls = 0,
    range;
  const opts = {
    output,
    size: bytes.length,
    sha256: sha(bytes),
    signal: new AbortController().signal,
    delay: 0,
    update() {},
    resolve: async () => "https://example.org",
    fetcher: async (_, o) => {
      if (!calls++) return new Response(bytes.subarray(0, 500));
      range = o.headers.range;
      return new Response(bytes.subarray(500), {
        status: 206,
        headers: {
          "content-range":
            "bytes 500-" + (bytes.length - 1) + "/" + bytes.length,
        },
      });
    },
  };
  await download(opts);
  assert.equal(range, "bytes=500-");
  assert.deepEqual(fs.readFileSync(output), bytes);
  await assert.rejects(
    download({
      ...opts,
      output: output + "2",
      sha256: sha("wrong"),
      fetcher: async () => new Response(bytes),
    }),
    /SHA-256/,
  );
  assert.ok(!fs.existsSync(output + "2"));
});
test("CLI end to end over real HTTPS, filesystem, FFmpeg and persisted status", async (t) => {
  const dir = temp(t),
    bytes = movie(dir),
    output = join(dir, "saved.mp4");
  const key = join(dir, "key"),
    cert = join(dir, "cert");
  execFileSync(
    "openssl",
    [
      "req",
      "-x509",
      "-newkey",
      "rsa:2048",
      "-nodes",
      "-subj",
      "/CN=localhost",
      "-addext",
      "subjectAltName=IP:127.0.0.1",
      "-keyout",
      key,
      "-out",
      cert,
    ],
    { stdio: "ignore" },
  );
  const server = createServer(
    { key: fs.readFileSync(key), cert: fs.readFileSync(cert) },
    (_, res) => res.end(bytes),
  );
  server.listen(0, "127.0.0.1");
  await once(server, "listening");
  t.after(() => server.close());
  const env = { HOME: dir, PATH: process.env.PATH, NODE_EXTRA_CA_CERTS: cert };
  const child = spawn(process.execPath, ["mediaforge.js", "download", output], {
    env,
  });
  let log = "";
  child.stdout.on("data", (b) => (log += b));
  child.stderr.on("data", (b) => (log += b));
  child.stdin.end(
    JSON.stringify({
      authorised: true,
      url: "https://127.0.0.1:" + server.address().port + "/?private-test",
      size: bytes.length,
      sha256: sha(bytes),
    }),
  );
  assert.equal((await once(child, "close"))[0], 0, log);
  assert.ok(!log.includes("private-test"));
  const job = JSON.parse(log.trim().split("\n").pop());
  assert.equal(
    JSON.parse(
      execFileSync(process.execPath, ["mediaforge.js", "status", job.id], { env }),
    ).state,
    "complete",
  );
  assert.deepEqual(fs.readFileSync(output), bytes);
});
test("episode discovery through cached submission, reconciliation and local delivery", async (t) => {
  const dir = temp(t),
    output = join(dir, "episode.mp4"),
    bytes = movie(dir);
  const plan = {
    id,
    type: "series",
    authorised: true,
    hash,
    index: 1,
    path,
    size: bytes.length,
    sha256: sha(bytes),
  };
  let submitted = 0,
    selected;
  const fetcher = async (u, o) => {
    const url = new URL(u);
    if (url.hostname === "torrentio.strem.fun")
      return Response.json({ streams: [source] });
    if (url.hostname === "media.example") return new Response(bytes);
    const data = (items) => Response.json({ success: true, data: items });
    if (url.pathname.endsWith("mylist"))
      return data(
        submitted
          ? [
              {
                hash,
                id: 6,
                download_finished: true,
                files: [
                  { id: 7, name: "other.mp4" },
                  { id: 15, name: path, size: bytes.length },
                ],
              },
            ]
          : [],
      );
    if (url.pathname.endsWith("checkcached")) return data([{ hash }]);
    if (url.pathname.endsWith("createtorrent") && o.method === "POST") {
      submitted++;
      return data({});
    }
    if (url.pathname.endsWith("requestdl")) {
      selected = url.searchParams.get("file_id");
      return data("https://media.example/episode.mp4?signed");
    }
    throw Error();
  };
  await runJob(plan, output, {
    dir,
    token: "private-test",
    signal: new AbortController().signal,
    report() {},
    fetcher,
  });
  assert.equal(submitted, 1);
  assert.equal(selected, "15");
  assert.deepEqual(fs.readFileSync(output), bytes);
});

test("TorBox size mode delivers a decoded episode without trusting an old partial", async (t) => {
  const dir = temp(t),
    output = join(dir, "episode.mp4"),
    bytes = movie(dir);
  const plan = {
    id,
    type: "series",
    authorised: true,
    hash,
    index: 1,
    path,
    integrity: "torbox-size",
  };
  const reports = [];
  let size = bytes.length,
    transfers = 0;
  const options = {
    dir,
    token: "private-test",
    signal: new AbortController().signal,
    report: (j) => reports.push(j),
    fetcher: async (u, o) => {
      const url = new URL(u);
      if (url.hostname === "torrentio.strem.fun")
        return Response.json({ streams: [source] });
      if (url.pathname.endsWith("mylist"))
        return Response.json({
          success: true,
          data: [
            {
              hash,
              id: 8,
              download_finished: true,
              files: [
                { name: "other", id: 6 },
                { name: path, id: 33, size },
              ],
            },
          ],
        });
      if (url.pathname.endsWith("requestdl"))
        return Response.json({
          success: true,
          data: "https://media.example/video",
        });
      if (url.hostname === "media.example") {
        transfers++;
        assert.equal(o.headers.range, undefined);
        return new Response(bytes);
      }
      throw Error();
    },
  };
  fs.writeFileSync(output + ".mediaforge-part", Buffer.alloc(size));
  await runJob(plan, output, options);
  assert.deepEqual(fs.readFileSync(output), bytes);
  const job = reports.at(-1);
  assert.equal(job.state, "complete");
  assert.equal(job.integrity, "torbox-size");
  assert.equal(job.observedSha256, sha(bytes));
  assert.equal(job.sha256, undefined);
  assert.equal(job.size, size);
  assert.ok(!JSON.stringify(reports).includes("private-test"));
  await assert.rejects(
    runJob({ ...plan, index: 2 }, output, options),
    /another source/,
  );
  size = undefined;
  await assert.rejects(runJob(plan, output + "2", options), /valid file size/);
  assert.equal(transfers, 1);
});
test("TorBox size opt-in cannot replace a direct URL or pinned digest", async (t) => {
  const dir = temp(t),
    output = join(dir, "video");
  for (const fields of [
    { url: "https://example.org" },
    { sha256: sha("pinned") },
    { size: 42 },
  ]) {
    await assert.rejects(
      runJob(
        { authorised: true, integrity: "torbox-size", ...fields },
        output,
        { dir },
      ),
      /cannot override/,
    );
  }
});

test("MediaForge reads existing job history through both entry points", t => {
  const HOME = temp(t);
  const legacy = join(HOME, ".streamx-v2");
  fs.mkdirSync(legacy, { mode: 0o700 });
  const key = "a".repeat(64);
  fs.writeFileSync(join(legacy, key + ".json"), '{"state":"complete"}');
  for (const cli of ["mediaforge.js", "streamx.js"]) {
    const result = execFileSync(process.execPath, [cli, "status", key], { env: { HOME } });
    assert.equal(JSON.parse(result).state, "complete");
  }
});
