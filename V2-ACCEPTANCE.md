# MediaForge acceptance criteria

Both reliable discovery and actual authorised media downloading are release blockers. Preserve the existing main branch until verified.

## Release gates

- Discover independently verified licensed movie and episodic media fixtures through configured sources; verify exact identity.
- Distinguish no results, authentication failures, timeouts and unavailable providers without leaking secrets.
- Validate file identity, availability and playable URLs independently of discovery.
- Explicitly initiate authorised download jobs; persist job identity, progress, retry state and terminal outcome.
- Deliver actual media bytes to an explicitly configured destination; verify size and checksum against trusted fixture metadata.
- Recover from interrupted transfers and prevent duplicate submissions; reconcile uncertain provider outcomes before retrying.
- Verify movie and episode workflows end to end against licensed fixtures, including failure and recovery cases.
- Validate Stremio and Nuvio separately; do not treat a manifest response as playback proof.
- Record deployed commit, configuration presence, test evidence and known limitations. Never expose credentials.

## Implementation order

1. Persistent job state model and deterministic tests.
2. Direct HTTPS licensed fixture download and integrity verification.
3. Discovery and provider diagnostics, identity validation and integration tests.
4. Authenticated job API, storage delivery and deployment verification.
5. Client compatibility and release review.

No production release or main-branch merge until the gates pass. Unit tests and HTTP smoke tests alone are insufficient.
