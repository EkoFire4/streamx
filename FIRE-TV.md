# MediaForge TV preview

The TV app is independent of the Nuvio add-on. It targets Android TV and Android-based Fire TV devices running Android 6 / API 23 or later, including Fire OS 6 and newer Android-based versions. Vega OS does not install Android APKs. This preview has no Google Play Services dependency.

## Install

Use a trusted copy of the signed APK. On an Android-based Fire TV, transfer the file from your phone or computer and open it in a file manager. If needed, allow that file manager under Settings → My Fire TV → Developer options → Install unknown apps. Disable the permission after installation. Another option for an already connected development device is `adb install -r MediaForge-TV.apk`.

## Connect and browse

1. Choose **Movies** or **Series** and pick a HoneyForge collection. The default profile uses HoneyForge's key-free Cinemeta rows. Search uses Cinemeta, which also supplies season and episode metadata.
2. In **Settings → Connect MediaForge**, enter a private installation link from [MediaForge](https://mediaforge.ekoile123.workers.dev/) with new TorBox sources enabled. The 64 characters between `/u-` and `/manifest.json` also work. A paired Fire TV phone keyboard can make entry easier. Do not use your TorBox key in this field.
3. Optionally open [HoneyForge](https://honeyforge.vercel.app/) on your phone, build a profile and use its installation link under **Import HoneyForge or another catalogue**. TMDB-backed rows need a key configured in HoneyForge. Installation links can include keys. Treat them as secrets.
4. **Add Stremio stream add-on** accepts trusted HTTPS or stremio:// links ending in /manifest.json. Choose the provider on the title screen. Direct HTTPS playback is supported for compatible IMDb movie and episode sources. Torrent-only results, mandatory proxy headers, DRM, arbitrary metadata ID schemes and non-HTTPS streams are outside this preview. External add-ons receive your IP address and requests directly. Use trusted providers only.
5. Select a movie or an episode → **MediaForge** → a cached source → **Play now** or **Download for offline viewing**. Use only authorised media. Playback or download may add the cached transfer to your TorBox account.

## Offline viewing

Choose internal or mounted removable storage in Settings before starting. Only drives exposed by Android for app-specific storage are listed. Keep the drive connected. The app requires space for the file plus a reserve. Some drive formats cannot store individual files above 4 GB.

One transfer runs at a time. In **Downloads**, choose **Pause**, then **Resume** or **Cancel download**. Interrupted downloads retry twice. Resume checks the server byte range before appending. The current server tickets expire after two hours. If the ticket expires, remove the incomplete file and select a fresh source. Completed files play offline in the app. Deleting app data or uninstalling removes app-specific downloads. Disconnect removes the local account link. Revoke the installation in MediaForge to invalidate the link itself.

The app stores private configuration and job records using Android Keystore encryption. Media files use ordinary app-specific storage. The player relies on the codecs your device supports.

## Build and test

With Java 17, Gradle 8.9 and Android SDK 35, run:

    gradle -p tv testDebugUnitTest assembleRelease
    gradle -p tv connectedDebugAndroidTest

The CI artifact is unsigned. Sign a release locally using Android SDK apksigner. Never commit the signing key. Updates must use the same application ID and key.

## Remote install in 1.6.0

In Settings select **Connect MediaForge**, **Import HoneyForge or another catalogue**, or **Add Stremio stream add-on**. Choose **Remote install** and scan the QR with a trusted phone. The devices can use different internet connections. Paste the corresponding manifest link into the phone page and choose **Send to MediaForge TV**. Return to the TV and choose **Verify and save** only if you sent the link. If a session expires or fails, start a new one. Same-Wi-Fi QR and manual entry remain available.

Each QR is private and lasts at most three minutes. The browser reads the random 256-bit key from the URL fragment and clears the fragment. It encrypts the link using AES-GCM with a random IV and authenticates the setup mode. The dedicated mediaforge-link Worker receives a SHA-256 session identifier and ciphertext. Its Durable Object allows one delivery and schedules deletion. Closing the TV dialog stops polling. The browser page itself must be trusted because it handles plaintext. Keep QR images and installation links private. No persistent device association is created.

Run `node --test test/remote-link.test.js` for local coverage. Set `MF_LINK_SMOKE=1` to exercise the deployed relay with a synthetic manifest. Use the Deploy beta workflow's link_only option to deploy only this relay.

## Install in MediaForge from the website

Requires MediaForge TV 1.6.0 or later. Create a private configuration on the MediaForge website. In TV Settings, choose Connect MediaForge (or Replace link), then Remote install. On the website choose Install in MediaForge. Scan the TV QR code inside the dialog if supported. Otherwise, scan with your phone camera and choose Copy pairing link on the page that opens. Paste that short-lived private link into the dialog on the same phone. Choose Send to TV and confirm with Verify and save on the TV. Keep the pairing link private and clear it from your clipboard. The site does not receive confirmation of installation.

The web_only deployment option updates the mediaforge and mediaforge-link Workers. It leaves streamx-addon and its provider settings unchanged.

## Install a HoneyForge catalogue (web integration 1.8.0)

On https://honeyforge.vercel.app/ choose rows and open **Finalize → Install in MediaForge**. In MediaForge TV 1.6.0 or newer, open **Settings → Import HoneyForge or another catalogue → Remote install**. Scan inside the dialog or use the phone pairing page's **Copy pairing link** option. Choose **Send to TV**, then **Verify and save** on the TV. This replaces the active catalogue and leaves the provider configuration alone. Keep the pairing code and catalogue link private. The catalogue link can contain keys. The TV accepts links up to 32,000 characters.

HoneyForge is deployed separately on Vercel. For future builds based on the original site, apply the integrate function from honeyforge/patch.mjs to the original public/index.html once, and publish honeyforge/tv-send.cjs as api/tv-send.js alongside the unchanged HoneyForge files. Retain these changes when redeploying HoneyForge from other sources.

## Direct installs with TV 1.9.0

Open **Settings → Linked browser → Link browser**. On a trusted phone or computer visit https://mediaforge-link.ekoile123.workers.dev/devices and enter the ten characters within three minutes. Compare the eight characters shown on both screens before selecting Allow. One browser can remember multiple named TVs. Each TV accepts one linked browser at a time for up to 90 days. Unlink on the TV before switching browsers.

From MediaForge or HoneyForge use **Install in MediaForge → Choose a saved TV** in the same browser. Allow the device manager pop-up. It uses the current manifest unless you supply a replacement. You can also paste a manifest directly into the manager and select its type. Never paste individual provider credentials. Select Send to TV. MediaForge checks for requests about every 12 seconds while its main activity is open and focused. A single encrypted request can wait up to 24 hours. Once received, dismissing it requires resending. Review and verify on TV before saving. Queued means delivery is pending, not confirmation of installation.

The browser stores a non-exportable Web Crypto key in IndexedDB. Android stores its key in the device vault. The relay stores an opaque channel and encrypted pending payload. Choose Unlink on TV to stop receiving, and Forget in the browser to remove its saved entry. Forgetting the browser entry alone does not revoke a TV link. Clearing site data requires pairing again. Older versions can still use one-time QR.

## Installation status in TV 2.0.0

Existing 1.9 browser links continue to work. The device manager shows **Last install** for the selected TV. Cancel is available only while the request is queued. Once the TV collects the request, check the source host and select **Verify and save** or **Dismiss**. Saving refreshes Home if it is open. A failed verification leaves the existing configuration in place.

The manager checks every five seconds while visible and shows only the latest request. Each receipt identifies the encrypted message by its SHA-256 digest. The relay drops the ciphertext on collection, cancellation or expiry. It keeps the latest status and digest until a newer request replaces them or the device link ends. An older TV or a lost network response may leave the status at collected. Check the TV before resending. A saved configuration does not establish that a provider can play every title.
