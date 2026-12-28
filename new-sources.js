import { selectVideoFile } from "./files.js";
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
export async function searchPublic(type, id, fetcher) {
  try {
    return { items: await torrentio(type, id, fetcher) };
  } catch (e) {
    return {
      items: [],
      error: e.message === "Torrentio HTTP 429" ? "discovery-429" : "discovery",
    };
  }
}
export async function findNew({
  env,
  token,
  installation,
  origin,
  type,
  id,
  maxQuality,
  profile = "balanced",
  maxFileMB = 0,
  limit,
  upstream = [],
  publicSearch,
  fetcher = (...a) => fetch(...a),
}) {
  let stage = "discovery";
  try {
    const response = await (publicSearch ?? searchPublic(type, id, fetcher));
    const candidates = new Map();
    for (const x of upstream) {
      if (
        x.type !== type ||
        x.id !== id ||
        !/^([a-f0-9]{40})$/i.test(x.infoHash) ||
        !x.filename
      )
        continue;
      if (!selectVideoFile([{ index: x.fileIdx, path: x.filename }], type, id))
        continue;
      const hash = x.infoHash.toLowerCase();
      const label = [
        "Private Torrentio",
        "Private Comet",
        "Private StremThru",
        "Private AIOStreams",
      ].includes(x.source)
        ? x.source
        : "Configured upstream";
      candidates.set(hash + ":" + x.fileIdx, {
        hash,
        index: x.fileIdx,
        path: x.filename,
        size: x.sizeBytes,
        quality: x.quality,
        label,
      });
    }
    for (const x of response.items) {
      const key = x.hash + ":" + x.index;
      if (!candidates.has(key))
        candidates.set(key, { ...x, label: "Torrentio" });
    }
    const sources = [...candidates.values()]
      .filter(
        (s) =>
          s.path.length <= 255 &&
          !/[\\/]/.test(s.path) &&
          (!Number.isFinite(maxQuality) ||
            (s.quality && s.quality <= maxQuality)),
      )
      .slice(0, 40);
    if (!sources.length) return { state: response.error || "empty" };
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
    const matches = [];
    let excluded = false;
    for (const s of sources) {
      const hit = body.data.find((x) => x?.hash?.toLowerCase() === s.hash);
      const file = selectedFile(hit?.files, s.path, s.size);
      if (!file) continue;
      if (maxFileMB && file.size > maxFileMB * 1e6) {
        excluded = true;
        continue;
      }
      matches.push({ s, file });
    }
    matches.sort((a, b) => {
      const quality = (b.s.quality || 0) - (a.s.quality || 0);
      const bytes = a.file.size - b.file.size;
      return profile === "cinema" ? quality || bytes : bytes || quality;
    });
    const streams = [];
    for (const { s, file } of matches.slice(0, limit)) {
      const size =
        file.size >= 1e9
          ? (file.size / 1e9).toFixed(2) + " GB"
          : Math.ceil(file.size / 1e6) + " MB";
      const ticket = await sealPlayback(env, {
        installation,
        hash: s.hash,
        path: s.path,
        size: file.size,
      });
      streams.push({
        name: "StreamX · TorBox cached",
        title: [size, s.quality && s.quality + "p", s.label, s.path]
          .filter(Boolean)
          .join(" · "),
        url: origin + "/play/" + ticket,
        behaviorHints: { filename: s.path, videoSize: file.size },
      });
    }
    return {
      state: streams.length
        ? "found"
        : excluded
          ? "size-limit"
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
  let stage = "TorBox transfer check";
  try {
    const { hash, path, size } = choice;
    const result = await submitTorBoxCachedTransfer(
      { token, hash, authorised: true, consent: true },
      { claim: durableTransferClaim(env.TRANSFER_RESERVATIONS), fetcher },
    );
    if (!["existing", "reserved", "submitted"].includes(result.state))
      return fail(503, "Could not confirm availability");
    stage = "TorBox file lookup";
    for (const delay of [0, 600, 1400, 2500, 3500]) {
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
      if (r.status === 404 && result.state === "submitted") continue;
      if (!r.ok) return fail(503, stage + " returned HTTP " + r.status);
      const body = await boundedJson(r, 6000000);
      if (!body.success) break;
      const hits = []
        .concat(body.data)
        .filter(
          (x) =>
            x?.hash?.toLowerCase() === hash &&
            (x.download_finished === true ||
              (x.download_finished == null &&
                x.download_present === true &&
                x.progress === 1)) &&
            x.download_present !== false &&
            !x.airlocked,
        );
      if (hits.length !== 1) continue;
      if (!hits[0].files?.length) continue;
      const file = selectedFile(hits[0].files, path, size);
      if (
        !file ||
        !Number.isSafeInteger(file.id) ||
        !Number.isSafeInteger(hits[0].id)
      )
        return fail(409, "File mismatch");
      stage = "TorBox download link";
      const location = await torBox(token, fetcher).resolve(
        "torbox:torrent:" + hits[0].id + ":" + file.id,
      );
      if (req.headers.get("X-MediaForge-Probe") === "range") {
        stage = "TorBox media check";
        const target = new URL(location);
        if (!target.hostname.endsWith(".torbox.app") || target.port)
          return fail(502, "Link issued. Media host cannot be checked here.");
        const media = await fetcher(target, {
          headers: { Range: "bytes=0-1023" },
          redirect: "manual",
          signal: AbortSignal.timeout(8000),
        });
        try {
          if (media.status !== 206)
            return fail(
              502,
              "Media range request returned HTTP " + media.status,
            );
          const end = Math.min(1023, size - 1);
          if (
            media.headers.get("content-range") !==
            "bytes 0-" + end + "/" + size
          )
            return fail(502, "Media range or file size mismatch");
          const reader = media.body.getReader();
          let bytes = 0;
          while (bytes <= end) {
            const chunk = await reader.read();
            if (chunk.done) break;
            bytes += chunk.value.length;
          }
          reader.releaseLock();
          if (bytes !== end + 1) return fail(502, "Incomplete media range");
          return new Response(
            "TorBox returned the first " +
              bytes +
              " bytes (HTTP 206). Device playback still needs testing.",
            { headers },
          );
        } finally {
          await media.body?.cancel().catch(() => {});
        }
      }
      return new Response(null, {
        status: 307,
        headers: { ...headers, location },
      });
    }
    return fail(503, "File not ready");
  } catch {
    return fail(503, stage + " failed");
  }
}
