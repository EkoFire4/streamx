import { installPanel, installTV, forwardTV } from "./tv-install.js";
import { panel, configure, publicAddon } from "./web-torrentio.js";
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
        text = text.replace(
          '<section class="panel"><h2>02',
          panel + '<section class="panel"><h2>02',
        );
      if (path === "/") text = text.replace('<div class="install-grid">', installPanel + '<div class="install-grid">');
      if (path === "/configure.js") text = configure(text) + "\n;(" + installTV.toString() + ")();";
      if (path === "/" || path === "/configure.js") headers.set("cache-control","no-store");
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
