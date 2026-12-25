# Free-tier deployment review

StreamX uses Cloudflare Workers for discovery and configuration, not media-byte relaying. Native clients must retrieve authorised media directly. No VPS is required by StreamX.

## Current request fan-out

Discovery permits up to five configured feeds, five query endpoints, eight indexers, four approved upstreams (including the fixture when enabled), four private manifest adapters, and optional archive discovery. This is an adapter count, not a guaranteed subrequest count: archive and credential resolution can make additional requests. Private configurations bypass shared cache. Do not enable every source merely because it appears in the catalogue.

## Deployment recommendation

Keep unused sources disabled, use only permissioned endpoints, retain bounded responses and existing timeouts, and monitor Worker request, CPU, KV and Durable Object usage in the Cloudflare dashboard. Do not enable paid services. Provider subscriptions are separate from hosting. Free-plan capacity and live download compatibility have not been established by this code review.
