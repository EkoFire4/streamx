import { isMediaHost } from "./torbox-media.js";
import { boundedJson, httpsUrl } from "./security.js";

// Only fixed messages cross the playback boundary. Provider bodies can include credentials.
const reasons = {
  timeout: "TorBox download link timed out",
  network: "TorBox download link connection failed",
  response: "TorBox returned an unreadable download response",
  denied: "TorBox declined to issue a download link",
  missing: "TorBox returned no download URL",
  api: "TorBox returned an API link instead of a media destination.",
  port: "TorBox returned a media URL on an unsupported port.",
  host: "TorBox returned an unrecognised delivery host.",
  unsafe: "MediaForge blocked an unsafe TorBox URL",
  invalid: "TorBox returned an invalid download URL",
  account: "TorBox declined the account or subscription",
  unavailable: "TorBox reports this file is unavailable",
};
export class LinkFailure extends Error {
  constructor(code) {
    super(reasons[code]);
    this.code = code;
  }
}

function validate(value, token, redirect, privatePlayback) {
  if (typeof value !== "string" || !value.trim())
    throw new LinkFailure("missing");
  try {
    const link = httpsUrl(value);
    if (privatePlayback && link.hostname === "api.torbox.app")
      throw new LinkFailure("api");
    if (privatePlayback && link.port) throw new LinkFailure("port");
    if (privatePlayback && !isMediaHost(link)) throw new LinkFailure("host");
    if (link.hostname === "api.torbox.app" || (redirect && !isMediaHost(link)))
      throw new LinkFailure("unsafe");
    let decoded = link.href;
    for (let i = 0; i < 3; i++) {
      if (decoded.includes(token)) {
        if (privatePlayback && isMediaHost(link)) return { privateMedia: link };
        throw new LinkFailure("unsafe");
      }
      const next = decodeURIComponent(decoded);
      if (next === decoded) break;
      decoded = next;
    }
    return link.href;
  } catch (e) {
    if (e instanceof LinkFailure) throw e;
    throw new LinkFailure("invalid");
  }
}

export async function requestLink(
  url,
  token,
  fetcher,
  privatePlayback = false,
) {
  // Retry only the read-only link request, never the transfer. Keep the
  // API URL server-side even when using TorBox's redirect response mode.
  for (const redirect of [false, true]) {
    const request = new URL(url);
    request.searchParams.set("redirect", String(redirect));
    const signal = AbortSignal.timeout(redirect ? 3500 : 5000);
    let response;
    try {
      response = await fetcher(request, { redirect: "manual", signal });
    } catch (e) {
      if (!redirect) continue;
      throw new LinkFailure(
        signal.aborted || e?.name === "TimeoutError" ? "timeout" : "network",
      );
    }
    if ([301, 302, 303, 307, 308].includes(response.status)) {
      await response.body?.cancel();
      return validate(
        response.headers.get("location"),
        token,
        true,
        privatePlayback,
      );
    }
    if (!response.ok) {
      await response.body?.cancel();
      if (!redirect && [502, 503, 504].includes(response.status)) continue;
      throw new LinkFailure("denied");
    }
    let result;
    try {
      result = await boundedJson(response, 65536);
    } catch {
      if (!redirect) continue;
      throw new LinkFailure(signal.aborted ? "timeout" : "response");
    }
    if (result?.success === false) {
      if (
        ["BAD_TOKEN", "AUTH_ERROR", "INVALID_PLAN", "PLAN_EXPIRED"].includes(
          result.error,
        )
      )
        throw new LinkFailure("account");
      if (
        [
          "DOWNLOAD_NOT_FINISHED",
          "DOWNLOAD_NOT_FOUND",
          "FILE_NOT_FOUND",
        ].includes(result.error)
      )
        throw new LinkFailure("unavailable");
      throw new LinkFailure("denied");
    }
    if (
      result?.success !== true ||
      typeof result.data !== "string" ||
      !result.data.trim()
    ) {
      if (!redirect) continue;
      throw new LinkFailure("missing");
    }
    // Never follow an API permalink supplied in a response. Rebuild the
    // redirect request from the verified transfer and file identifiers.
    if (
      privatePlayback &&
      !redirect &&
      /^https:\/\/api\.torbox\.app\//i.test(result.data)
    )
      continue;
    return validate(result.data, token, false, privatePlayback);
  }
}
