import { installPanel, installTV, forwardTV } from "./tv-install.js";
import { panel, configure, publicAddon } from "./web-torrentio.js";
const mark = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 160 120" width="48" height="36" aria-hidden="true">
<defs>
<linearGradient id="fold" x2=".8" y2="1"><stop stop-color="#ffc440"/><stop offset=".55" stop-color="#cf8417"/><stop offset="1" stop-color="#ffce62"/></linearGradient>
<linearGradient id="face" x2=".3" y2="1"><stop stop-color="#ffce5d"/><stop offset=".55" stop-color="#ffbc35"/><stop offset="1" stop-color="#ffe182"/></linearGradient>
</defs>
<path fill="url(#face)" d="M26 5H139L119 30H26Q19 30 19 23V12Q19 5 26 5ZM26 90H119L139 115H26Q19 115 19 108V97Q19 90 26 90Z"/>
<path fill="url(#fold)" d="M19 48H83V72H19Z"/>
<path fill="url(#face)" d="M80 37Q80 33 84 35L127 57Q132 60 127 63L84 85Q80 87 80 83Z"/>
</svg>`;

// Only brand the setup page. Keep the service identity in manifests and provider settings.
function connectPage(html) {
  return html
    .replace("<title>MediaForge configuration</title>", "<title>Ekovia Connect</title>")
    .replace("STREAM DISCOVERY / CONFIGURATION", "EKOVIA CONNECT")
    .replace(/<h1 class="brand">[\s\S]*?<\/h1>/, `<h1 class="brand">${mark} Ekovia</h1>`)
    .replace(/(?:Your cinema\. Your way|Make streaming yours)\. Connect your providers and personalise your experience\./,
      "Connect your providers and send an Ekovia configuration to your TV.")
    .replace('</h1><p>', '</h1><p><a href="https://mediaforge-link.ekoile123.workers.dev/devices" target="_blank" rel="noopener noreferrer">My TVs</a>')
    .replace('Download offline</a> · <a', 'Download offline</a><a')
    .replace('Provider catalogue</a><br>', 'Provider catalogue</a>')
    .replace("03 · Install MediaForge", "03 · Install the MediaForge add-on");
}

// Preserve the incoming origin for same-origin configuration and generated links.
// The original service keeps all its vault, rate limiting and provider bindings.
export default {
  async fetch(request, env) {
    if (new URL(request.url).pathname === "/api/tv-send") return forwardTV(request,env);
    if (new URL(request.url).pathname.startsWith("/torrentio/"))
      return publicAddon(request, env);
    const response = await env.ADDON.fetch(request);
    if (request.method !== "GET" || !response.ok) return response;
    const path = new URL(request.url).pathname;
    const headers = new Headers(response.headers);
    for (const name of ["content-length", "content-encoding", "etag"])
      headers.delete(name);
    const reply = (body) =>
      new Response(body, { status: response.status, headers });
    if (["/", "/admin", "/admin.js", "/configure.js"].includes(path)) {
      let text = (await response.text()).replaceAll("StreamX", "MediaForge");
      if (path === "/")
        text = connectPage(text).replace(
          '<section class="panel"><h2>02',
          panel + '<section class="panel"><h2>02',
        );
      if (path === "/") text = text.replace('<div class="install-grid">', installPanel + '<div class="install-grid">');
      if (path === "/configure.js") text = configure(text) + "\n;" + installTV;
      if (path === "/" || path === "/configure.js") headers.set("cache-control","no-store");
      if (new URL(request.url).origin === "https://ekovia.ekoile123.workers.dev" && path === "/")
        text = text.replace("https://mediaforge-link.ekoile123.workers.dev/devices", "https://ekovia-link.ekoile123.workers.dev/devices");
      return reply(text);
    }
    if (path.endsWith("/manifest.json") || path.includes("/stream/")) {
      const data = await response.json();
      for (const entry of data.streams ?? [data])
        if (typeof entry.name === "string")
          entry.name = entry.name.replace(/^StreamX\b/, "MediaForge");
      return reply(JSON.stringify(data));
    }
    return response;
  },
};
