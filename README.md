# MediaForge

Discover authorised movies and episodes and download them locally. See the [MediaForge guide](V2.md) and [release checks](V2-ACCEPTANCE.md). Run `node mediaforge.js --help` for commands.
Start the [local dashboard](V2.md#local-dashboard) with `node mediaforge.js serve ~/Downloads/MediaForge`.


# StreamX

Authorised media discovery add-on for Stremio, with Nuvio compatibility planned.

## Status

Pre-beta v0.9.0. The local source archive has 54 passing Node tests. Source import is pending. This repository is public; never commit credentials or private installation URLs.

## Planned development

- Cloudflare Workers deployment
- Modular source adapters and stream ranking
- Optional encrypted credential storage, disabled by default
- Live client and provider verification before production release

No live service is currently deployed.
