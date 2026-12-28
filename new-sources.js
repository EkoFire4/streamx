import { downloadName } from "./offline.js";
import { isMediaHost, relayMedia } from "./torbox-media.js";
import { LinkFailure } from "./torbox-link.js";
import { kvGate } from "./provider-fetch.js";
import { cooldown, retryWindow } from "./torrentio-cooldown.js";
import { limited } from "./provider-fetch.js";
import { searchTorBox, fromCache } from "./torbox-search.js";
import { selectVideoFile } from "./files.js";
import { torrentio } from "./torrentio.js";
import { boundedJson } from "./security.js";
import { readUser, sealPlayback, openPlayback } from "./vault.js";
import { durableTransferClaim } from "./transfer-reservations.js";
import { submitTorBoxCachedTransfer } from "./torbox-retrieval.js";
import { torBox, resolveUserTorrent } from "./providers.js";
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
export async function searchPublic(type, id, fetcher = fetch, kv) {
  const key = "public:torrentio:v1:" + type + ":" + id;
  try {
    const hit = await kv?.get(key, "json");
    if (Array.isArray(hit) && hit.length) return { items: hit };
  } catch {}
  let retry;
  try {
    const request = limited(fetcher, "public:torrentio", kv);
    const items = await torrentio(type, id, async (url, options) => {
      const r = await request(url, {
        ...options,
        signal: AbortSignal.timeout(5000),
      });
      if (r.status === 429)
        retry = retryWindow(r.headers.get("retry-after")).seconds;
      return r;
    });
    if (items.length)
      try {
        await kv?.put(key, JSON.stringify(items.slice(0, 100)), {
          expirationTtl: 900,
        });
      } catch {}
    return { items };
  } catch (e) {
    return {
      items: [],
      retry,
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
    const response = await (publicSearch ??
      searchPublic(type, id, fetcher, env?.STREAM_CACHE));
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
    let sources = [...candidates.values()]
      .filter(
        (s) =>
          s.path.length <= 255 &&
          !/[\\/]/.test(s.path) &&
          (!Number.isFinite(maxQuality) ||
            (s.quality && s.quality <= maxQuality)),
      )
      .slice(0, 40);
    if (!sources.length) {
      const fallback = await searchTorBox(
        type,
        id,
        token,
        fetcher,
        env?.STREAM_CACHE,
      );
      sources = fallback.items || [];
      if (!sources.length)
        return { state: fallback.state, retry: fallback.retry };
    }
    stage = "cache";
    const url = new URL(base + "checkcached");
    url.searchParams.set(
      "hash",
      [...new Set(sources.map((s) => s.hash))].join(","),
    );
    url.searchParams.set("format", "list");
    url.searchParams.set("list_files", "true");
    const r = await limited(
      fetcher,
      "torbox-cache:" + token,
      env?.STREAM_CACHE,
    )(url, {
      headers: { authorization: "Bearer " + token },
      signal: AbortSignal.timeout(4500),
      redirect: "manual",
    });
    if (!r.ok) return { state: "cache-" + r.status };
    const body = await boundedJson(r, 6000000);
    if (!body?.success || !Array.isArray(body.data)) return { state: "cache" };
    const matches = [];
    let excluded = false;
    for (let s of sources) {
      const hit = body.data.find((x) => x?.hash?.toLowerCase() === s.hash);
      if (!s.path) {
        const matched = fromCache(hit?.files, type, id, maxQuality);
        if (!matched) continue;
        s = { ...s, ...matched };
      }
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
  const other = choice.provider;
  if (
    other
      ? !user?.otherSources ||
        !["realDebrid", "easyDebrid"].includes(other) ||
        !user.credentials[other]
      : !user?.newSources || !token
  )
    return fail(403, "Access revoked");
  if (req.method === "HEAD") return new Response(null, { headers });
  if (
    req.method !== "GET" ||
    /prefetch/i.test(
      [req.headers.get("purpose"), req.headers.get("sec-purpose")].join(" "),
    )
  )
    return fail(405, "Playback only");
  if (other) {
    if (new URL(req.url).searchParams.has("download"))
      return fail(400, "Offline saving requires a TorBox source");
    const result = await resolveUserTorrent(
      { [other]: user.credentials[other] },
      choice.hash,
      choice.index,
      fetcher,
      { path: choice.path, index: choice.index },
    );
    if (!result)
      return fail(502, "Provider could not match the selected video");
    return new Response(null, {
      status: 307,
      headers: { ...headers, location: result.url },
    });
  }
  let retry;
  const delayed = () =>
    new Response(
      "TorBox rate limited playback. Retry in " + retry + " seconds.",
      { status: 429, headers: { ...headers, "retry-after": String(retry) } },
    );
  let stage = "TorBox transfer check";
  const deadline = Date.now() + 12000;
  let upstreamStatus;
  const failure = () => {
    if (retry) return delayed();
    if (Date.now() >= deadline) return fail(504, stage + " timed out");
    if (upstreamStatus)
      return fail(502, stage + " returned HTTP " + upstreamStatus);
    return fail(502, stage + " failed");
  };
  try {
    const raw = fetcher;
    fetcher = async (url, options) => {
      const target = new URL(url);
      if (target.hostname !== "api.torbox.app") return raw(url, options);
      stage =
        {
          mylist: "TorBox library lookup",
          checkcached: "TorBox cache check",
          createtorrent: "TorBox cached transfer",
          myitem: "TorBox file lookup",
          requestdl: "TorBox download link",
        }[target.pathname.split("/").pop()] || "TorBox lookup";
      upstreamStatus = undefined;
      const remaining = deadline - Date.now();
      if (remaining <= 0) throw Error("Deadline");
      const timeout = AbortSignal.timeout(remaining);
      // Workers support AbortSignal.timeout but not all runtimes provide any().
      const signal =
        options.signal && AbortSignal.any
          ? AbortSignal.any([options.signal, timeout])
          : timeout;
      const scope = target.pathname.endsWith("/checkcached")
        ? "torbox-cache:"
        : "torbox:" + target.pathname + ":";
      const r = await limited(
        raw,
        scope + token,
        env.STREAM_CACHE,
      )(url, { ...options, signal });
      if (!r.ok) upstreamStatus = r.status;
      if (r.status === 429)
        retry = retryWindow(r.headers.get("retry-after")).seconds;
      return r;
    };
    const { hash, path, size } = choice;
    const result = await submitTorBoxCachedTransfer(
      { token, hash, authorised: true, consent: true },
      {
        claim: async (key) => {
          const gate = await cooldown(
            "torbox:/v1/api/torrents/createtorrent:" + token,
            kvGate(env.STREAM_CACHE),
          );
          if (gate.remaining) {
            retry = gate.remaining.seconds;
            return false;
          }
          return durableTransferClaim(env.TRANSFER_RESERVATIONS)(key);
        },
        fetcher,
      },
    );
    if (retry) return delayed();
    if (!["existing", "reserved", "submitted"].includes(result.state))
      return failure();
    stage = "TorBox file lookup";
    let useList = result.torrentId === undefined;
    for (const delay of [0, 400, 1000, 1800, 2800]) {
      if (Date.now() + delay >= deadline)
        return fail(504, stage + " timed out");
      if (delay) await new Promise((resolve) => setTimeout(resolve, delay));
      const endpoint = useList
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
      if (retry) return delayed();
      // A newly added item may be visible in mylist before myitem.
      // Reconcile using read-only requests. Never repeat the transfer POST.
      if (r.status === 404 || r.status >= 500) {
        await r.body?.cancel();
        useList = result.torrentId === undefined || !useList;
        continue;
      }
      if (!r.ok) return failure();
      const body = await boundedJson(r, 6000000);
      if (!body.success) return failure();
      const matching = []
        .concat(body.data)
        .filter(
          (x) =>
            typeof x?.hash === "string" &&
            x.hash.toLowerCase() === hash &&
            (result.torrentId === undefined || x.id === result.torrentId),
        );
      if (matching.length > 1) return fail(409, "Ambiguous TorBox transfer");
      if (matching[0]?.airlocked)
        return fail(403, "TorBox has locked this transfer");
      if (
        matching[0]?.download_finished === true &&
        matching[0].download_present === false
      )
        return fail(
          410,
          "TorBox no longer has this file. Choose another source.",
        );
      if (!matching.length || !matching[0].files?.length)
        useList = result.torrentId === undefined || !useList;
      const hits = matching.filter(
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
      const location = await torBox(token, fetcher).playback(
        "torbox:torrent:" + hits[0].id + ":" + file.id,
      );
      if (req.headers.get("X-MediaForge-Probe") === "range") {
        stage = "TorBox media check";
        const target = location.privateMedia ?? new URL(location);
        if (!isMediaHost(target))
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
      if (new URL(req.url).searchParams.get("download") === "1") {
        const media = await relayMedia(
          location.privateMedia ?? new URL(location),
          req,
          size,
          fetcher,
        );
        if (media.ok)
          media.headers.set(
            "content-disposition",
            'attachment; filename="' + downloadName(path) + '"',
          );
        return media;
      }
      if (location.privateMedia)
        return await relayMedia(location.privateMedia, req, size, fetcher);
      return new Response(null, {
        status: 307,
        headers: { ...headers, location },
      });
    }
    if (upstreamStatus) return failure();
    return new Response(
      result.state === "reserved"
        ? "Transfer already requested but not confirmed. Choose another source."
        : "TorBox has not made the file available. Retry shortly or choose another source.",
      { status: 503, headers: { ...headers, "retry-after": "15" } },
    );
  } catch (error) {
    if (
      error instanceof LinkFailure &&
      !retry &&
      (!upstreamStatus || upstreamStatus < 400)
    ) {
      if (Date.now() >= deadline || error.code === "timeout")
        return fail(504, "TorBox download link timed out");
      return fail(502, error.message);
    }

    if (retry) return delayed();
    return failure();
  }
}
