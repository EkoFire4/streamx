import { selectVideoFile } from "./files.js";
import { boundedJson } from "./security.js";

export function normalizeSources(streams, type, id) {
  const unique = new Map();
  for (const s of streams) {
    const hash =
        typeof s?.infoHash === "string" ? s.infoHash.toLowerCase() : "",
      index = s?.fileIdx;
    const path = s?.behaviorHints?.filename;
    if (
      !/^[a-f0-9]{40}$/.test(hash) ||
      typeof path !== "string" ||
      /[\x00-\x1f]/.test(path)
    )
      continue;
    if (!selectVideoFile([{ index, path }], type, id)) continue;
    const quality = Number(
      /(2160|1080|720|480)p/i.exec(s.name + " " + path)?.[1] ||
        (/4k/i.test(s.name) ? 2160 : 0),
    );
    const seeds = Number(/👤\s*(\d{1,8})/.exec(s.title)?.[1] || 0);
    const key = hash + ":" + index;
    if (!unique.has(key) || unique.get(key).seeds < seeds)
      unique.set(key, { hash, index, path, quality, seeds });
  }
  return [...unique.values()].sort(
    (a, b) =>
      b.quality - a.quality ||
      b.seeds - a.seeds ||
      a.hash.localeCompare(b.hash) ||
      a.index - b.index,
  );
}

export async function torrentio(type, id, fetcher = fetch) {
  if (
    !(
      (type === "movie" && /^tt\d{7,12}$/.test(id)) ||
      (type === "series" && /^tt\d{7,12}:\d{1,4}:\d{1,4}$/.test(id))
    )
  )
    throw Error("Invalid movie or episode ID");
  let stage = "request";
  try {
    const r = await fetcher(
      "https://torrentio.strem.fun/stream/" + type + "/" + id + ".json",
      { redirect: "manual", signal: AbortSignal.timeout(15000) },
    );
    if (!r.ok) throw Object.assign(Error(), { status: r.status });
    stage = "reading response";
    const { streams } = await boundedJson(r, 4000000);
    if (!Array.isArray(streams)) throw Error();
    stage = "normalization";
    return normalizeSources(streams, type, id);
  } catch (e) {
    throw Error(
      e.name === "TimeoutError"
        ? "Torrentio timeout"
        : e.status
          ? "Torrentio HTTP " + e.status
          : "Torrentio unavailable during " + stage,
    );
  }
}
