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
