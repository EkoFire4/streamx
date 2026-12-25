# StreamX 0.10.0 beta
## Deployment
Run Deploy beta on main with enable_debrid and enable_debrid_open_test true, rotate_vault_key false. Keep ENABLE_TORBOX_RETRIEVAL disabled. The SQLite Durable Object migration is included. Check CI and /health after deployment.
## Acceptance
- Public manifest has stream resources and no catalogs.
- Private configuration verifies provider credentials without disclosing keys.
- Real-Debrid: verify active premium, request tt2285752 and confirm genuine provider URL.
- TorBox: use an already completed authorised web download of the exact test source, matching filename and size. Verify actual API response compatibility.
- Install private manifest in client; confirm playback, native download option, completion and offline playback separately.
- Do not share private manifests or signed media URLs.
## Limitations
No live provider success established. Hoster support and client download functionality are unverified. Automatic transfer retrieval is internal only, disabled and not exposed. Reservation recovery does not release uncertain submissions. No additional catalogue or media proxy.


## Verified upstream checkpoint (2026-12-25)
Commit `3e307efcf9ee09225a181db77addea85b2d402d8` passed live first-party fixture discovery in isolation mode. User observed binding=true, stage=matched, HTTP 200, received=1, accepted=1; public movie endpoint returned Approved upstream with filename and 372178639-byte metadata. This verifies discovery only, not file transfer, third-party providers, or native client downloads. Keep external providers permissioned. Restore normal discovery by unchecking isolate_upstream_test on next production deployment; do not rotate vault key.
