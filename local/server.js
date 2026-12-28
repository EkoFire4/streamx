import { createServer } from "node:http";
import { randomBytes, randomUUID } from "node:crypto";
import { readFileSync, mkdirSync, realpathSync } from "node:fs";
import { join, extname } from "node:path";
import { torrentio } from "../torrentio.js";
import { runJob } from "../jobs.js";
import { Failure } from "../download.js";

const sample = JSON.parse(
  readFileSync(new URL("../bunny.json", import.meta.url)),
);
const assets = new Map([
  ["/", ["index.html", "text/html"]],
  ["/app.js", ["app.js", "text/javascript"]],
  ["/style.css", ["style.css", "text/css"]],
]);
export async function serve({
  destination,
  dir,
  token,
  signal,
  fetcher = fetch,
}) {
  mkdirSync(destination, { recursive: true, mode: 0o700 });
  const root = realpathSync(destination);
  const key = randomBytes(32).toString("hex");
  const choices = new Map(),
    jobs = new Map();
  let origin;
  function launch(item) {
    const controller = new AbortController();
    const job = { name: item.name, state: "queued", bytes: 0 };
    jobs.set(item.name, { item, job, controller });
    runJob(item.plan, join(root, item.name), {
      token,
      dir,
      fetcher,
      signal: AbortSignal.any([signal, controller.signal]),
      report: (data) => Object.assign(job, data),
    }).catch((e) => {
      if (job.state !== "cancelled")
        Object.assign(job, {
          state: "failed",
          error: e instanceof Failure ? e.message : "Download failed",
        });
    });
  }
  const server = createServer(async (req, res) => {
    res.setHeader("Cache-Control", "no-store");
    res.setHeader(
      "Content-Security-Policy",
      "default-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'",
    );
    res.setHeader("Referrer-Policy", "no-referrer");
    res.setHeader("X-Content-Type-Options", "nosniff");
    function send(status, value) {
      res.writeHead(status, { "Content-Type": "application/json" });
      res.end(
        JSON.stringify(typeof value === "string" ? { error: value } : value),
      );
    }
    try {
      if ("http://" + req.headers.host !== origin)
        return send(403, "Invalid host");
      if (req.method === "GET" && assets.has(req.url)) {
        const [file, type] = assets.get(req.url);
        const content = readFileSync(new URL(file, import.meta.url));
        res.writeHead(200, { "Content-Type": type + "; charset=utf-8" });
        return res.end(content);
      }
      if (
        req.method !== "POST" ||
        req.url !== "/api" ||
        req.headers.origin !== origin ||
        req.headers.authorization !== "Bearer " + key
      )
        return send(403, "Open the private link from your terminal");
      let raw = "";
      for await (const chunk of req) {
        raw += chunk;
        if (raw.length > 4096) return send(413, "Request too large");
      }
      const { action, type, id, choice, name, consent } = JSON.parse(raw);
      if (action === "status")
        return send(200, {
          connected: Boolean(token),
          jobs: [...jobs.values()].map((x) => x.job),
        });
      if (action === "search") {
        if (typeof id !== "string" || !["movie", "series"].includes(type))
          return send(400, "Invalid search");
        const sources = await torrentio(type, id, fetcher).catch((e) => {
          throw new Failure(e.message);
        });
        return send(
          200,
          sources.slice(0, 100).map((s) => {
            const choice = randomUUID();
            const name =
              id.replaceAll(":", "-") +
              "-" +
              s.hash +
              "-" +
              s.index +
              extname(s.path).toLowerCase();
            choices.set(choice, {
              name,
              plan: {
                ...s,
                id,
                type,
                authorised: true,
                integrity: "torbox-size",
              },
            });
            if (choices.size > 500) choices.delete(choices.keys().next().value);
            return { choice, path: s.path, quality: s.quality, seeds: s.seeds };
          }),
        );
      }
      if (action === "cancel") {
        const entry = jobs.get(name);
        if (!entry) return send(404, "Unknown job");
        entry.controller.abort();
        return send(200, {});
      }
      if (!["retry", "start"].includes(action) || consent !== true)
        return send(400, "Confirm download rights first");
      const item =
        action === "retry"
          ? jobs.get(name)?.item
          : choice === "sample"
            ? { name: "Big-Buck-Bunny.ogv", plan: sample }
            : choices.get(choice);
      if (!item) return send(404, "Selection expired. Search again");
      if (item.plan !== sample && !token)
        return send(403, "Restart with TorBox enabled");
      const active = [...jobs.values()].filter(
        (x) => !["failed", "cancelled", "complete"].includes(x.job.state),
      );
      if (active.length >= 3 || active.some((x) => x.item.name === item.name))
        return send(409, "Download already active or three jobs running");
      launch(item);
      send(202, { name: item.name });
    } catch (e) {
      send(400, e instanceof Failure ? e.message : "Invalid request");
    }
  });
  await new Promise((resolve, reject) =>
    server.once("error", reject).listen(0, "127.0.0.1", resolve),
  );
  origin = "http://127.0.0.1:" + server.address().port;
  signal.addEventListener("abort", () => server.close(), { once: true });
  return origin + "/#" + key;
}
