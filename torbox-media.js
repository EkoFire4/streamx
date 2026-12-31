// Only a server-resolved TorBox CDN URL may reach this transport.
// Never forward client credentials or reflect upstream headers and error bodies.
// Regional delivery zones published by https://api.torbox.app/v1/api/speedtest.
// Require a label boundary, never a substring or an arbitrary tb-cdn TLD.
const zones = [
  "torbox.app",
  "tb-cdn.st",
  "tb-cdn.io",
  "tb-cdn.earth",
  "tb-cdn.pw",
  "tb-cdn.cx",
];
export function isMediaHost(url) {
  return (
    url.protocol === "https:" &&
    !url.username &&
    !url.password &&
    !url.port &&
    zones.some((zone) => url.hostname.endsWith("." + zone)) &&
    url.hostname !== "api.torbox.app"
  );
}

function interval(range, size) {
  if (!range) return [0, size - 1];
  const m = /^bytes=(\d{0,16})-(\d{0,16})$/.exec(range);
  if (!m || (!m[1] && !m[2])) return;
  const start = m[1] ? Number(m[1]) : Math.max(0, size - Number(m[2]));
  const end = m[1] && m[2] ? Math.min(size - 1, Number(m[2])) : size - 1;
  if (start <= end && start < size) return [start, end];
}

export async function relayMedia(target, req, size, fetcher) {
  const headers = {
    "cache-control": "private, no-store",
    "referrer-policy": "no-referrer",
    "access-control-allow-origin": "*",
    "x-content-type-options": "nosniff",
    "accept-ranges": "bytes",
  };
  const fail = (status, message) => new Response(message, { status, headers });
  if (!isMediaHost(target) || !Number.isSafeInteger(size) || size < 1)
    return fail(502, "Invalid media destination");
  const range = req.headers.get("range");
  const bounds = interval(range, size);
  if (!bounds) {
    headers["content-range"] = "bytes */" + size;
    return fail(416, "Invalid byte range");
  }
  const [start, end] = bounds;
  const controller = new AbortController();
  // Only time out connection setup. A movie can stream for hours.
  const timeout = setTimeout(() => controller.abort(), 12000);
  let response;
  try {
    response = await fetcher(target, {
      redirect: "manual",
      cache: "no-store",
      signal: controller.signal,
      headers: {
        "Accept-Encoding": "identity",
        ...(range ? { Range: range } : {}),
      },
    });
  } catch {
    return fail(502, "TorBox media connection failed");
  } finally {
    clearTimeout(timeout);
  }
  const type = response.headers
    .get("content-type")
    ?.split(";")[0]
    .trim()
    .toLowerCase();
  const length = response.headers.get("content-length");
  const expected = "bytes " + start + "-" + end + "/" + size;
  if (
    !response.body ||
    response.status !== (range ? 206 : 200) ||
    (range && response.headers.get("content-range") !== expected) ||
    (length !== null && Number(length) !== end - start + 1) ||
    (!range && length === null) ||
    !["identity", null].includes(response.headers.get("content-encoding")) ||
    !/^(video\/[a-z0-9.+-]+|application\/(octet-stream|x-matroska|mp4))$/.test(
      type,
    )
  ) {
    await response.body?.cancel().catch(() => {});
    return fail(
      502,
      "TorBox media response rejected (HTTP " + response.status + ")",
    );
  }
  headers["content-type"] = type;
  headers["content-length"] = String(end - start + 1);
  if (range) headers["content-range"] = expected;
  return new Response(response.body, { status: response.status, headers });
}
