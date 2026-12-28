import { boundedJson } from "./security.js";
import { sealPlayback } from "./vault.js";
import { limited } from "./provider-fetch.js";
import { selectVideoFile } from "./files.js";

// Only account inventory and cache lookups during discovery. Resolve on selection.
export async function otherSources({
  env,
  credentials,
  installation,
  origin,
  publicSearch,
  upstream,
  type,
  id,
  maxQuality,
  limit,
  fetcher = fetch,
}) {
  const items = new Map();
  for (const s of [
    ...upstream
      .filter((x) => x.type === type && x.id === id)
      .map((x) => ({
        hash: x.infoHash,
        index: x.fileIdx,
        path: x.filename,
        quality: x.quality,
      })),
    ...(await publicSearch).items,
  ]) {
    if (
      !/^[a-f0-9]{40}$/i.test(s.hash) ||
      typeof s.path !== "string" ||
      s.path.length > 255 ||
      /[\\/\x00-\x1f]/.test(s.path) ||
      !selectVideoFile([s], type, id) ||
      (Number.isFinite(maxQuality) && (!s.quality || s.quality > maxQuality))
    )
      continue;
    items.set(s.hash.toLowerCase() + ":" + s.index, {
      ...s,
      hash: s.hash.toLowerCase(),
    });
    if (items.size === 40) break;
  }
  if (!items.size) return [];
  const results = await Promise.allSettled(
    ["realDebrid", "easyDebrid"].map(async (provider) => {
      const token = credentials[provider];
      if (!token) return [];
      const rd = provider === "realDebrid";
      const candidates = [...items.values()].filter((s) => rd || s.index === 0);
      if (!candidates.length) return [];
      const options = {
        headers: { authorization: "Bearer " + token },
        redirect: "manual",
        signal: AbortSignal.timeout(4000),
      };
      if (!rd) {
        options.method = "POST";
        options.headers["content-type"] = "application/json";
        options.body = JSON.stringify({
          urls: candidates.map((s) => "magnet:?xt=urn:btih:" + s.hash),
        });
      }
      const r = await limited(
        fetcher,
        provider + ":matches:" + token,
        env.STREAM_CACHE,
      )(
        rd
          ? "https://api.real-debrid.com/rest/1.0/torrents?limit=100"
          : "https://easydebrid.com/api/v1/link/lookup",
        options,
      );
      if (!r.ok) return [];
      const data = await boundedJson(r, 1000000);
      if (
        rd
          ? !Array.isArray(data)
          : !Array.isArray(data?.cached) ||
            data.cached.length !== candidates.length
      )
        return [];
      const hits = candidates.filter((s, i) =>
        rd
          ? data.some(
              (x) =>
                x?.status === "downloaded" && x.hash?.toLowerCase() === s.hash,
            )
          : data.cached[i] === true,
      );
      return Promise.all(
        hits.slice(0, limit).map(async (s) => ({
          name:
            "StreamX · " + (rd ? "Real-Debrid library" : "EasyDebrid cache"),
          title: s.path,
          behaviorHints: { filename: s.path },
          url:
            origin +
            "/play/" +
            (await sealPlayback(env, {
              installation,
              provider,
              hash: s.hash,
              index: s.index,
              path: s.path,
            })),
        })),
      );
    }),
  );
  return results.flatMap((r) => (r.status === "fulfilled" ? r.value : []));
}
export function interleave(primary, secondary) {
  const entries = [];
  for (let i = 0; i < Math.max(primary.length, secondary.length); i++) {
    if (primary[i]) entries.push(primary[i]);
    if (secondary[i]) entries.push(secondary[i]);
  }
  return entries;
}
