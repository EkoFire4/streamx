import { torrentio } from "./torrentio.js";

export const panel = `<section class="panel" id="torrentio"><h2>Torrentio</h2>
<label><input type="checkbox" id="torrentio-public"> Include public Torrentio sources</label>
<small>For authorised movies and episodes. Direct peer-to-peer playback exposes your IP address to peers. No API key needed. Private configurations use their own providers instead.</small>
<p><a href="https://torrentio.strem.fun/configure" target="_blank" rel="noopener noreferrer">Configure a private Torrentio manifest ↗</a></p></section>`;

export function configure(script) {
  return (
    script.replace(
      "const path='/cfg-'",
      "const path=($('torrentio-public')?.checked?'/torrentio':'')+'/cfg-'",
    ) + "\n$('torrentio-public')?.addEventListener('change',update);"
  );
}

export async function publicAddon(
  request,
  env,
  fetcher = (url, options) => fetch(url, { ...options, redirect: "manual" }),
) {
  const url = new URL(request.url);
  const match =
    /^\/torrentio(?:\/cfg-(balanced|mobile|cinema)-(5|10|20)-(any|720|1080|2160))?\/(manifest\.json|stream\/(movie|series)\/([^/]+)\.json)$/.exec(
      url.pathname,
    );
  const headers = {
    "access-control-allow-origin": "*",
    "cache-control": "no-store",
  };
  const json = (body, status = 200) => Response.json(body, { headers, status });
  if (!match || !["GET", "OPTIONS"].includes(request.method))
    return json({ error: "Invalid route" }, 404);
  if (request.method === "OPTIONS")
    return new Response(null, { status: 204, headers });
  const [, profile, limit = "10", quality = "any", route, type, raw] = match;
  url.pathname = url.pathname.slice("/torrentio".length);
  url.search = "";
  const backend = await env.ADDON.fetch(new Request(url, request));
  if (!backend.ok) return backend;
  const data = await backend.json();
  if (route === "manifest.json")
    return json({
      ...data,
      id: "org.mediaforge.torrentio",
      name: "MediaForge · Torrentio",
    });
  const streams = data.streams || [];
  for (const s of streams)
    if (s.name) s.name = s.name.replace(/^StreamX/, "MediaForge");
  let id;
  try {
    id = decodeURIComponent(raw);
  } catch {
    return json({ error: "Invalid identifier" }, 400);
  }
  if (
    !(type === "movie" ? /^tt\d{7,12}$/ : /^tt\d{7,12}:\d{1,4}:\d{1,4}$/).test(
      id,
    )
  )
    return json({ streams });
  const seen = new Set(streams.map((s) => s.infoHash + ":" + s.fileIdx));
  try {
    const sources = await torrentio(type, id, fetcher);
    if (profile === "mobile") sources.sort((a, b) => a.quality - b.quality);
    for (const s of sources) {
      if (quality !== "any" && (!s.quality || s.quality > Number(quality)))
        continue;
      if (seen.has(s.hash + ":" + s.index)) continue;
      streams.push({
        name:
          "MediaForge · Torrentio" + (s.quality ? " " + s.quality + "p" : ""),
        title: s.path + " · " + s.seeds + " seeds",
        infoHash: s.hash,
        fileIdx: s.index,
        behaviorHints: { filename: s.path },
      });
    }
    headers["x-mediaforge-torrentio"] = String(sources.length);
  } catch (e) {
    headers["x-mediaforge-torrentio"] = e.message;
  }
  return json({ streams: streams.slice(0, Number(limit)) });
}
