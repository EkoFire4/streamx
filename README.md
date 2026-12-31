# MediaForge (StreamX)

Discover authorised movies and episodes and download them locally. See the [MediaForge guide](V2.md) and [release checks](V2-ACCEPTANCE.md). Run `node mediaforge.js --help` for commands.
Start the [local dashboard](V2.md#local-dashboard) with `node mediaforge.js serve ~/Downloads/MediaForge`.

MediaForge is an authorised media discovery and Debrid aggregation project for Stremio and Nuvio, with an optional local downloader. Its goal is to discover new sources through configured upstream providers, resolve eligible media through Debrid services, and deliver playable streams without requiring a pre-existing completed download.

## Current status

Version **0.10.0** — pre-beta. The Cloudflare Worker implements manifest and stream endpoints, private configuration, provider resolution, source ranking and transfer reservations. New-source discovery has been reported working in development, but upstream rate limiting and end-to-end TorBox playback remain unresolved. Live deployment status and client compatibility have not been independently verified for this revision.

## Architecture

```text
Nuvio / Stremio
  -> MediaForge Worker
  -> Configured discovery providers
  -> Source validation and ranking
  -> Debrid resolution
  -> Playback
```

The local downloader is a separate workflow. See [the local downloader guide](V2.md) and [release acceptance criteria](V2-ACCEPTANCE.md).

## Development

```sh
npm install
npm test
npm run dev
```

The Worker entry point is `worker.js`; deployment configuration is in `wrangler.toml`. Deploy only to an appropriately configured Cloudflare account using `npm run deploy` after reviewing bindings, secrets and release checks.

## Priorities

- Verify independent upstream integrations and graceful fallback when a provider is unavailable or rate-limited.
- Validate TorBox resolution, file selection and actual playback using authorised media.
- Verify configurable quality and file-size preferences.
- Test Nuvio and Stremio separately before production release.

Passing automated tests or returning a manifest does not establish successful playback.

## Security and authorised use

Use only media you are authorised to access. This repository is public: never commit API keys, private installation URLs, signed playback URLs or credential-bearing configuration. Keep secrets in private configuration or the deployment secret store.
