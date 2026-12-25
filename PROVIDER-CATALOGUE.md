# Provider catalogue roadmap

Reference: https://github.com/Viren070/AIOStreams (AGPL-3.0). This roadmap describes protocol interoperability; no upstream source code is copied.

| Integration | Interface | Status |
|---|---|---|
| Comet | Stremio manifest | Private adapter implemented; live verification pending |
| StremThru Wrap | Stremio manifest | Private adapter implemented; live verification pending |
| AIOStreams | Stremio manifest | Proposed aggregated import |
| StremThru Store | Stremio manifest | Review personal library compatibility |
| Torrentio | Stremio manifest | Review permission and compatibility |
| MediaFusion | Stremio manifest | Optional; disabled by default |
| Prowlarr / Jackett | Torznab | Existing generic interface; requires authorised endpoint |
| Bitmagnet / Zilean | External service | Review protocol and hosting requirements |
| Google Drive | Personal media | Review authorised library integration |
| Custom add-ons | Stremio manifest | Proposed administrator-approved registry |

## Constraints

Cloudflare Worker only; no required additional hosting or subscriptions. Existing service subscriptions may be necessary. Catalogue entries are not evidence of free endpoint availability or permission. No automatic connection to public instances. Credential-bearing manifests belong in the encrypted private vault, never shared caches or logs. Only authorised media. Native client downloads must be verified independently of stream discovery.

## Acceptance

A provider is operational only after permission, protocol compatibility, private isolation, source discovery and authorised native download tests are verified. AIOStreams aggregation should avoid querying the same underlying providers twice.
