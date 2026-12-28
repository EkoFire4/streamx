// Preserve the incoming origin for same-origin configuration and generated links.
// The original service keeps all its vault, rate limiting and provider bindings.
export default {
  async fetch(request, env) {
    const response = await env.ADDON.fetch(request);
    if (request.method !== "GET" || !response.ok) return response;
    const path = new URL(request.url).pathname;
    const headers = new Headers(response.headers);
    for (const name of ["content-length", "content-encoding", "etag"])
      headers.delete(name);
    const reply = body => new Response(body, {status: response.status, headers});
    if (["/", "/admin", "/admin.js", "/configure.js"].includes(path))
      return reply((await response.text()).replaceAll("StreamX", "MediaForge"));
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
