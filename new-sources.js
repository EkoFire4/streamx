import { torrentio } from "./torrentio.js";
import { boundedJson } from "./security.js";
import { readUser, sealPlayback, openPlayback } from "./vault.js";
import { durableTransferClaim } from "./transfer-reservations.js";
import { submitTorBoxCachedTransfer } from "./torbox-retrieval.js";
import { torBox } from "./providers.js";
import { rateGuard } from "./config.js";

const base = "https://api.torbox.app/v1/api/torrents/";
function selectedFile(files, path, size) {
  if (!Array.isArray(files) || files.length > 10000) return;
  const hits = files.filter(
    (f) =>
      typeof f?.name === "string" &&
      f.name.split(/[\\/]/).pop().normalize("NFC") === path.normalize("NFC"),
  );
  const file = hits[0];
  if (
    hits.length !== 1 ||
    file.infected ||
    file.zipped ||
    !Number.isSafeInteger(file.size) ||
    file.size < 1 ||
    (size && file.size !== size)
  )
    return;
  return file;
}
export async function findNew({
  env,
  token,
  installation,
  origin,
  type,
  id,
  maxQuality,
  limit,
  fetcher = (...a) => fetch(...a),
}) {
  let stage = "discovery";
  try {
    const sources = (await torrentio(type, id, fetcher))
      .filter(
        (s) =>
          s.path.length <= 255 &&
          !/[\\/]/.test(s.path) &&
          (!Number.isFinite(maxQuality) ||
            (s.quality && s.quality <= maxQuality)),
      )
      .slice(0, 40);
    if (!sources.length) return { state: "empty" };
    stage = "cache";
    const url = new URL(base + "checkcached");
    url.searchParams.set(
      "hash",
      [...new Set(sources.map((s) => s.hash))].join(","),
    );
    url.searchParams.set("format", "list");
    url.searchParams.set("list_files", "true");
    const r = await fetcher(url, {
      headers: { authorization: "Bearer " + token },
      signal: AbortSignal.timeout(4500),
      redirect: "manual",
    });
    if (!r.ok) return { state: "cache-" + r.status };
    const body = await boundedJson(r, 6000000);
    if (!body?.success || !Array.isArray(body.data)) return { state: "cache" };
    const streams = [];
    for (const s of sources) {
      const hit = body.data.find((x) => x?.hash?.toLowerCase() === s.hash);
      const file = selectedFile(hit?.files, s.path);
      if (!file) continue;
      const ticket = await sealPlayback(env, {
        installation,
        hash: s.hash,
        path: s.path,
        size: file.size,
      });
      streams.push({
        name: "StreamX · TorBox cached",
        title: s.path + " · " + s.seeds + " seeds",
        url: origin + "/play/" + ticket,
        behaviorHints: { filename: s.path, videoSize: file.size },
      });
      if (streams.length >= limit) break;
    }
    return {
      state: streams.length
        ? "found"
        : body.data.length
          ? "file-mismatch"
          : "uncached",
      streams,
      count: sources.length,
    };
  } catch (e) {
    return {
      state: e.message === "Torrentio HTTP 429" ? "discovery-429" : stage,
    };
  }
}

export async function play(req, env, fetcher = (...a) => fetch(...a)) {
  const headers = {
    "cache-control": "no-store",
    "referrer-policy": "no-referrer",
    "access-control-allow-origin": "*",
  };
  const fail = (status, message) => new Response(message, { status, headers });
  if (
    !env.REQUEST_LIMITER ||
    !env.TRANSFER_RESERVATIONS ||
    !(await rateGuard(env, req)).success
  )
    return fail(429, "Playback unavailable");
  const choice = await openPlayback(env, new URL(req.url).pathname.slice(6));
  if (!choice) return fail(404, "Refresh sources");
  const user = await readUser(env, choice.installation);
  const token = user?.credentials?.torBox;
  if (!user?.newSources || !token) return fail(403, "Access revoked");
  if (req.method === "HEAD") return new Response(null, { headers });
  if (
    req.method !== "GET" ||
    /prefetch/i.test(
      [req.headers.get("purpose"), req.headers.get("sec-purpose")].join(" "),
    )
  )
    return fail(405, "Playback only");
  try {
    const { hash, path, size } = choice;
    const result = await submitTorBoxCachedTransfer(
      { token, hash, authorised: true, consent: true },
      { claim: durableTransferClaim(env.TRANSFER_RESERVATIONS), fetcher },
    );
    if (!["existing", "reserved", "submitted"].includes(result.state))
      return fail(503, "Could not confirm availability");
    for (const delay of [0, 600, 1400]) {
      if (delay) await new Promise((resolve) => setTimeout(resolve, delay));
      const endpoint =
        result.torrentId === undefined
          ? "mylist?limit=100"
          : "myitem?id=" + result.torrentId;
      const r = await fetcher(
        base + endpoint + "&files=true&bypass_cache=true",
        {
          headers: { authorization: "Bearer " + token },
          redirect: "manual",
          signal: AbortSignal.timeout(3000),
        },
      );
      if (!r.ok) break;
      const body = await boundedJson(r, 6000000);
      if (!body.success) break;
      const hits = []
        .concat(body.data)
        .filter(
          (x) =>
            x?.hash?.toLowerCase() === hash &&
            x.download_finished === true &&
            x.download_present !== false &&
            !x.airlocked,
        );
      if (hits.length !== 1) continue;
      const file = selectedFile(hits[0].files, path, size);
      if (
        !file ||
        !Number.isSafeInteger(file.id) ||
        !Number.isSafeInteger(hits[0].id)
      )
        return fail(409, "File mismatch");
      const location = await torBox(token, fetcher).resolve(
        "torbox:torrent:" + hits[0].id + ":" + file.id,
      );
      return new Response(null, {
        status: 307,
        headers: { ...headers, location },
      });
    }
    return fail(503, "File not ready");
  } catch {
    return fail(503, "TorBox unavailable");
  }
}
