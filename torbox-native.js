import { normalise } from "./metadata.js";
import { selectVideoFile } from "./files.js";
import { boundedJson } from "./security.js";
import { torBox } from "./providers.js";

// Require an exact title and year, or an explicit matching IMDb tag.
// A bare title is not enough to distinguish remakes.
function identity(name, base, title, year) {
  const words = normalise(name);
  const tags = words.match(/\btt\d{7,12}\b/g);
  if (tags) return tags.every((tag) => tag === base);
  const prefix = title + " " + year;
  return words === prefix || words.startsWith(prefix + " ");
}

export function libraryMatches(items, meta, type, id, maxQuality) {
  const base = id.split(":")[0],
    title = normalise(meta.name);
  const year = /^\d{4}/.exec(String(meta.year || meta.releaseInfo))?.[0];
  if (!title || !year || meta.id !== base || meta.type !== type) return [];
  const matches = [];
  for (const entry of items) {
    if (
      !["torrent", "webdl", "usenet"].includes(entry?.download_type) ||
      !Number.isSafeInteger(entry.id) ||
      entry.id < 0 ||
      entry.airlocked ||
      entry.download_present === false ||
      entry.download_finished === false ||
      !(
        entry.download_finished === true ||
        (entry.download_present === true && entry.progress === 1)
      ) ||
      !Array.isArray(entry.files) ||
      entry.files.length > 10000
    )
      continue;
    const files = entry.files.map((file, index) => ({
      index,
      path: file?.name,
    }));
    const selected = selectVideoFile(files, type, id);
    if (!selected) continue;
    const file = entry.files[selected.index];
    if (
      file.infected ||
      file.zipped ||
      !Number.isSafeInteger(file.id) ||
      file.id < 0 ||
      !Number.isSafeInteger(file.size) ||
      file.size < 1
    )
      continue;
    const name = file.name.split(/[\\/]/).pop();
    if (type === "movie" && /\bS\d+E\d+/i.test(name)) continue;
    const tags =
      normalise(name + " " + (entry.name || "")).match(/\btt\d{7,12}\b/g) || [];
    if (tags.some((tag) => tag !== base)) continue;
    if (
      !identity(name, base, title, year) &&
      !identity(entry.name, base, title, year)
    )
      continue;
    if (
      type === "series" &&
      !normalise(name).startsWith(title + " ") &&
      !tags.length
    )
      continue;
    const quality = Number(
      /\b(2160|1080|720|480|360)p\b/i.exec(name)?.[1] || 0,
    );
    if (quality > maxQuality || (!quality && Number.isFinite(maxQuality)))
      continue;
    matches.push({
      quality,
      asset:
        "torbox:" +
        (entry.download_type === "webdl" ? "web" : entry.download_type) +
        ":" +
        entry.id +
        ":" +
        file.id,
    });
  }
  return matches.sort((a, b) => b.quality - a.quality);
}

export async function libraryStream(
  token,
  type,
  id,
  maxQuality,
  fetcher = (...args) => fetch(...args),
) {
  if (
    !token ||
    !(type === "movie" ? /^tt\d{7,12}$/ : /^tt\d{7,12}:\d{1,4}:\d{1,4}$/).test(
      id,
    )
  )
    return { state: "invalid" };
  const base = id.split(":")[0];
  const signal = AbortSignal.timeout(6500);
  let stage = "metadata";
  try {
    const info = await fetcher(
      "https://v3-cinemeta.strem.io/meta/" + type + "/" + base + ".json",
      { signal, redirect: "manual" },
    );
    if (!info.ok) return { state: "metadata" };
    const { meta } = await boundedJson(info, 3000000);
    if (meta?.id !== base || meta.type !== type || !normalise(meta.name))
      return { state: "metadata" };
    stage = "search";
    const url = new URL("https://api.torbox.app/v1/api/downloads/search");
    url.searchParams.set(
      "query",
      normalise(meta.name).split(" ").slice(0, 10).join(" ").slice(0, 200),
    );
    url.searchParams.set("files", "true");
    url.searchParams.set("limit", "50");
    const r = await fetcher(url, {
      signal,
      redirect: "manual",
      headers: { authorization: "Bearer " + token },
    });
    if (!r.ok) return { state: "http-" + r.status };
    const body = await boundedJson(r, 4000000);
    if (body?.success !== true || !Array.isArray(body.data))
      return { state: "unavailable" };
    if (!body.data.length) return { state: "empty" };
    const items = body.data;
    let [hit] = libraryMatches(items, meta, type, id, maxQuality);
    // Search summaries can omit files and completion flags. Read the exact
    // provider item before trusting a candidate, even when progress is 1.
    if (!hit) {
      stage = "details";
      const partial = items
        .filter(
          (x) =>
            x &&
            ["torrent", "webdl", "usenet"].includes(x.download_type) &&
            Number.isSafeInteger(x.id) &&
            x.id >= 0 &&
            !x.airlocked &&
            x.download_finished !== false &&
            x.download_present !== false &&
            (x.progress === 1 ||
              x.download_finished === true ||
              x.cached === true) &&
            (!x.files?.length ||
              (x.download_finished == null && x.download_present == null)),
        )
        .slice(0, 3);
      for (const item of partial) {
        const kind =
          item.download_type === "torrent" ? "torrents" : item.download_type;
        const detail = await fetcher(
          "https://api.torbox.app/v1/api/" +
            kind +
            "/myitem?id=" +
            item.id +
            "&files=true",
          {
            signal,
            redirect: "manual",
            headers: { authorization: "Bearer " + token },
          },
        );
        if (detail.status === 404) continue;
        if (!detail.ok) return { state: "http-" + detail.status };
        const data = await boundedJson(detail, 4000000);
        if (data?.success !== true || data.data?.id !== item.id) continue;
        Object.assign(item, {
          ...data.data,
          download_type: item.download_type,
        });
        [hit] = libraryMatches([item], meta, type, id, maxQuality);
        if (hit) break;
      }
    }
    if (!hit) {
      if (libraryMatches(items, meta, type, id, Infinity).length)
        return { state: "quality" };
      if (
        !items.some(
          (x) =>
            x?.files?.length &&
            x.download_present !== false &&
            x.download_finished !== false &&
            !x.airlocked,
        )
      )
        return { state: "no-files" };
      return { state: "no-match" };
    }
    stage = "link";
    const link = await torBox(token, (u, o) =>
      fetcher(u, { ...o, signal }),
    ).resolve(hit.asset);
    return {
      state: "resolved",
      stream: {
        name: "StreamX · TorBox",
        title:
          meta.name +
          " · TorBox library" +
          (hit.quality ? " · " + hit.quality + "p" : ""),
        url: link,
      },
    };
  } catch {
    return { state: signal.aborted ? "timeout" : stage };
  }
}
