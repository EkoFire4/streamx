import { cooldown, retryWindow } from "./torrentio-cooldown.js";

export function kvGate(kv) {
  if (!kv) return globalThis.caches?.default;
  return {
    async match(key) {
      const data = await kv.get(key);
      return data ? new Response(data) : undefined;
    },
    async put(key, response) {
      const body = await response.text();
      const seconds = Math.ceil((JSON.parse(body).until - Date.now()) / 1000);
      await kv.put(key, body, { expirationTtl: Math.max(60, seconds) });
    },
  };
}

// The scope is hashed before storage. No account responses enter the cache.
export function limited(fetcher, scope, kv) {
  return async (url, opts) => {
    const gate = await cooldown(scope, kvGate(kv));
    if (gate.remaining)
      return new Response(null, {
        status: 429,
        headers: { "retry-after": String(gate.remaining.seconds) },
      });
    const r = await fetcher(url, opts);
    if (r.status === 429)
      await gate.save?.(retryWindow(r.headers.get("retry-after")));
    return r;
  };
}
