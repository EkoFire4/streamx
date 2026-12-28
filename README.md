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

## V2 downloader on streamx-v2

The V2 branch contains a local downloader alongside the Worker. See [V2 usage](V2.md) and [release gates](V2-ACCEPTANCE.md). The pre-beta status above describes the earlier add-on.
