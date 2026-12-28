// Run only in the authenticated beta deployment job. Never log API responses.
import { appendFile } from "node:fs/promises";
const root =
  "https://api.cloudflare.com/client/v4/accounts/" +
  process.env.CLOUDFLARE_ACCOUNT_ID +
  "/storage/kv/namespaces";
async function request(query, body) {
  const r = await fetch(root + query, {
    method: body ? "POST" : "GET",
    redirect: "error",
    headers: {
      Authorization: "Bearer " + process.env.CLOUDFLARE_API_TOKEN,
      "Content-Type": "application/json",
    },
    body: body && JSON.stringify(body),
  });
  if (!r.ok) throw Error("Cloudflare KV operation failed, HTTP " + r.status);
  const data = await r.json();
  if (!data.success) throw Error("KV operation failed");
  return data;
}
const title = "MEDIAFORGE_CACHE";
let namespace;
for (let page = 1; ; page++) {
  const { result, result_info } = await request("?per_page=100&page=" + page);
  namespace = result.find((x) => x.title === title);
  if (namespace || page >= result_info.total_pages || !result.length) break;
}
if (!namespace) namespace = (await request("", { title })).result;
if (!/^[a-f0-9]{32}$/.test(namespace.id) || namespace.title !== title)
  throw Error("Unexpected namespace");
console.log("::add-mask::" + namespace.id);
await appendFile(
  "wrangler.toml",
  '\n[[kv_namespaces]]\nbinding = "STREAM_CACHE"\nid = "' +
    namespace.id +
    '"\n',
);
console.log("MEDIAFORGE_CACHE ready for STREAM_CACHE");
