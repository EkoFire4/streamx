import { boundedJson } from "./security.js";
import { selectVideoFile } from "./files.js";
import { limited } from "./provider-fetch.js";

export async function searchTorBox(type, id, token, fetcher, kv) {
  if (
    !(type === "movie"
      ? /^tt\d{7,12}$/.test(id)
      : type === "series" && /^tt\d{7,12}:\d{1,4}:\d{1,4}$/.test(id))
  )
    return { state: "search-invalid" };
  const [imdb, season, episode] = id.split(":");
  const url = new URL("https://search-api.torbox.app/torrents/imdb_id:" + imdb);
  url.search = new URLSearchParams({
    check_cache: "true",
    check_owned: "false",
    metadata: "true",
    search_user_engines: "false",
    ...(season ? { season, episode } : {}),
  });
  try {
    const r = await limited(
      fetcher,
      "torbox-search:" + token,
      kv,
    )(url, {
      headers: { authorization: "Bearer " + token },
      redirect: "manual",
      signal: AbortSignal.timeout(6000),
    });
    if (!r.ok)
      return {
        state: "search-" + r.status,
        retry: r.status === 429 ? r.headers.get("retry-after") : null,
      };
    const body = await boundedJson(r, 4000000);
    const data = body?.data;
    if (
      !body?.success ||
      !Array.isArray(data?.torrents) ||
      (data.metadata?.imdb_id && data.metadata.imdb_id !== imdb)
    )
      return { state: "search-unavailable" };
    const hashes = new Set();
    for (const row of data.torrents) {
      if (
        row?.type === "torrent" &&
        row.cached !== false &&
        typeof row.hash === "string" &&
        /^[a-f0-9]{40}$/i.test(row.hash)
      )
        hashes.add(row.hash.toLowerCase());
      if (hashes.size === 40) break;
    }
    return {
      items: [...hashes].map((hash) => ({ hash, label: "TorBox Search" })),
      state: "search-empty",
    };
  } catch {
    return { state: "search-unavailable" };
  }
}

export function fromCache(files, type, id, maxQuality) {
  if (!Array.isArray(files) || files.length > 10000) return;
  const selected = selectVideoFile(
    files.map((f, index) => ({ index, path: f?.name })),
    type,
    id,
  );
  if (!selected) return;
  const path = selected.path.split(/[\\/]/).pop();
  if (path.length > 255 || /[\x00-\x1f]/.test(path)) return;
  const quality = Number(
    /(2160|1080|720|480)p/i.exec(path)?.[1] || (/4k/i.test(path) ? 2160 : 0),
  );
  if (Number.isFinite(maxQuality) && (!quality || quality > maxQuality)) return;
  return { path, quality };
}
