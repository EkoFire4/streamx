# Approved upstream configuration

StreamX supports permissioned Stremio-compatible direct-media upstreams on Cloudflare Workers. No additional server is required.

## Cloudflare settings

In the existing Worker, add APPROVED_UPSTREAMS as a secret containing a JSON array. Example (placeholder domains only; not a working provider):

```json
[{"baseUrl":"https://addon.example.test/config","permissionConfirmed":true,"allowedOrigins":["https://media.example.test"]}]
```

Use only endpoints whose operator permits this integration and whose media you are authorised to access. Do not embed credentials in URLs. Up to four configurations and eight media origins per configuration are accepted. Use stable public direct-media URLs, not user-specific signed URLs, since discovery can be cached.

Enable ENABLE_APPROVED_UPSTREAMS=true using the beta deployment workflow or Worker settings. Check /health for upstreamDiscovery and upstreamsConfigured. These indicate configuration readiness, not network availability.

## Compatibility contract

GET /stream/movie/{imdbId}.json or /stream/series/{imdbId}:{season}:{episode}.json relative to baseUrl. Responses must contain a streams array with HTTPS direct media URLs, resolution in title, description, name or filename (explicit 4K/UHD also accepted), and optional behaviorHints.filename and behaviorHints.videoSize. Redirects, proxy headers and notWebReady streams are rejected. Explicit authorised torrent references are accepted only when the provider configuration sets `allowTorrents: true` and `ENABLE_TORRENTS=true`. A valid 40-character infoHash and explicit nonnegative integer fileIdx are mandatory; missing file indexes are never guessed. Direct media origin checks remain unchanged.

## Verification

Use an authorised open film, confirm a unique upstream source appears in the stream response, then test native client downloading and offline playback. A returned URL is not proof of successful download. Disable upstream discovery to roll back. No named third-party service has been certified by this implementation. Comet, MediaFusion, StremThru and Torrentio require individual operator permission and compatibility verification; do not assume public instances permit aggregation. A provider returning hashes without file indexes, external URLs, or header-dependent streams is not compatible. Torrent references do not establish Debrid availability or download success.
