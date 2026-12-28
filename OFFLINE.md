# Offline viewing in MediaForge

Open [offline downloads](https://mediaforge.ekoile123.workers.dev/#source-test). Use your private installation link with **Find new sources with Torrentio + TorBox** enabled. Keep that link private. The current page can also use a link it just created.

Enter a movie IMDb ID or the series IMDb ID followed by season and episode, such as `tt1234567:1:2`. Choose **Check sources**, select a matching TorBox file, then choose **Download for offline viewing**. Saving can add the selected cached transfer to your account. Only save media you have permission to download.

Save one movie or episode at a time. Keep the tab open until the file finishes. Browsers supporting the file picker write directly to disk and can retry an interrupted network read twice during that session. A successful save checks the byte count. Other browsers use the browser download manager. Files remain in their original format, so choose a player that supports the codec. If a link expires, refresh sources.

## Which providers are available?

The [provider catalogue](https://mediaforge.ekoile123.workers.dev/#catalogue) explains integration status. Opening a catalogue entry does not connect an account. A private manifest may contain credentials. Only enter one in its dedicated field.

- TorBox checks compatible results from public Torrentio and configured upstreams. TorBox Search runs when no eligible discovery candidates are available. Completed library lookup is optional.
- The additional provider checkbox lets public Torrentio and compatible upstreams supply candidates for Real-Debrid and EasyDebrid. Real-Debrid checks the latest 100 library entries for downloaded items. EasyDebrid checks cached releases at file index zero and verifies a single matching file on selection. These two paths provide playback only.
- AllDebrid, Premiumize and Debrid-Link support compatible hoster links. They do not provide the same new torrent retrieval flow.
- Upstreams with enabled private fields can be configured directly. They must supply compatible hashes, filenames and file indices to participate in cache matching. Review and planned entries do not search for titles.
