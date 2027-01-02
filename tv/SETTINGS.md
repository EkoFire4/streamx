# MediaForge TV 2.2

Select a heading with the remote to expand it. Down moves to its first control. Select the heading again or press Back to collapse it. Opening another section closes the previous one.

| Section | Controls |
| --- | --- |
| Account, profiles & linked browser | Connect or replace MediaForge, manage profiles, pair a browser and disconnect |
| Catalogues & stream add-ons | Import HoneyForge, restore default rows and manage stream providers |
| Playback & source quality | Resolution, file limit, fallback, next episode, skip interval and resume rewind |
| Home rows & trailers | Personal and catalogue row order, visibility, autoplay, sound and delay of 1, 3, 5 or 10 seconds |
| Downloads & storage | Choose internal or removable storage and see available space |
| App updates | Check the installed version, check for updates and enable daily checks |

Timing preferences are shared across profiles. Skip defaults to 10 seconds and supports 5, 10, 15, 30 or 60 seconds. Resume rewind is off by default. Choose 5, 10, 15 or 30 seconds to replay the preceding scene when opening a saved position. The default trailer delay remains 3 seconds.

During playback press Menu and choose **Sleep timer**. Choose 15, 30, 45, 60 or 90 minutes. The player exits when the timer expires or the title ends, whichever comes first. This temporarily suppresses automatic next episode playback. Choose Off to cancel. Leaving the player clears the timer. The timer does not power off the TV.

## Personalise Home

Under **Settings → Home rows & trailers**, choose **Arrange personal rows** or **Arrange catalogue rows**. Select a row to hide, show or move it. Changes save immediately for the current profile. **Restore default rows** resets only the open group.

Home shows nonempty personal rows first. The first four enabled catalogue rows follow. Move a reserve row to the top to feature it. Catalogue choices use the installed manifest and require a network connection. A row with no results will be absent on Home.

## Library

Open a title and choose **Add to favourites**. Favourites and My List are independent. Holding Select on a Home card still toggles My List.

**Recently finished** records up to 60 titles when playback reaches the end, starting with this update. Clear that list or clear **Continue Watching** separately. Clearing Continue Watching removes saved positions. Neither action deletes downloads. Removing an offline file also removes its playback entries.

## Playback menu in 2.4

Press Menu during playback. Preferred audio language is saved per profile and applies when a matching track is available. Audio track overrides it for the current playback session.

Subtitle timing shifts embedded captions earlier or later in 100 or 500 millisecond steps, up to five seconds. Changes apply to upcoming cues. Reset restores the original timing. Changing sources or reopening playback resets the adjustment.

Playback statistics refresh once a second. Video bitrate is the format's reported bitrate when available. Buffered time is measured ahead of playback. Next source consumes a remaining Quick Play backup at the current timestamp and keeps paused playback paused. Different cuts may have different timelines.

## Discover and Search in 2.5

Choose Discover from the sidebar for Cinemeta browsing by type, genre, premiere year and minimum IMDb rating. Sorting and combined filters apply within each catalogue page. Use Next page even if a filtered page has no matches.

Search accepts titles and direct IMDb IDs, including episode IDs. Direct IDs open immediately. Search results support release year and sorting. Title queries go to Cinemeta. The ten most recent searches are encrypted on this TV per profile. Use Remove or Clear searches to delete them. Only paste private installation links in Settings.

## For You and Trakt in 2.6

Library → For You uses a title you choose from Favourites, My List or Recently finished. Cinemeta receives that title ID and a genre query. The TV ranks matches by shared genres and excludes titles from those three shelves. No Trakt account is required.

The optional Trakt integration requires your own registered Trakt OAuth application with redirect URI `urn:ietf:wg:oauth:2.0:oob`. Under Settings → Account, profiles & linked browser → Trakt enter its client ID and client secret directly on your trusted TV. Never share them or the activation code. Approve at https://trakt.tv/activate then select I approved access. Credentials and tokens use the profile's encrypted vault. Disconnect removes the local copy. Revoke access from your Trakt account separately.

Library → Trakt reads your online watchlist, recommendations and history on demand. Use a title's Trakt watchlist action to add or remove it across linked devices. My List stays local. Send a finished title explicitly to publish its IMDb ID, episode number when applicable and completion time. Sending twice may create duplicate plays. There is no background upload or automatic merging of local and cloud lists. Trakt items without IMDb IDs are skipped.

## Downloads in 2.7

Downloads shows internal and connected USB capacity, the selected destination, complete file sizes and partial bytes. Filter by Queue, Paused or failed, or Offline. Download next puts a waiting title directly behind the active transfer. Hold removes it from the queue and keeps its bytes. Resume adds it to the queue and starts processing if idle. Pause queue stops the active transfer. Cancel download and Delete require confirmation and remove the file.

Speed and remaining time are estimates based on recent byte progress. Transient interruptions get up to three retries with minimum waits of 2, 4 and 8 seconds. HTTP 429 and 503 responses with a valid Retry-After up to two minutes respect that delay. Longer requests pause the queue for manual resumption. HTTP 429 without a valid delay also pauses it. A partial file is never appended to a different ticket.

## Providers in 2.8

Under Settings → Playback & source quality, choose a preferred debrid service or Automatic. The TV recognises MediaForge responses labelled TorBox, Real-Debrid, EasyDebrid, AllDebrid, Premiumize or Debrid-Link. The existing private web configuration determines which services actually return streams. Preference does not connect an account. Only TorBox playback tickets with a known size support offline saving.

Quick Play normally checks MediaForge first and then installed stream add-ons until one returns eligible sources. Enable **Search installed add-ons together** to send the title ID to all installed stream providers. The TV waits up to 40 seconds overall and allows up to 1.5 seconds for more results after the first eligible response. With fallback enabled, Quick Play picks up to three alternatives, favouring different providers. The size cap always applies, including to unknown sizes when capped.

Provider health shows observations from this app session. A source count confirms discovery only. A rendered first frame confirms playback started. Automatic playback failure or a stall lowers that provider's ranking for two minutes within the available results. A manual switch has no penalty. Clear observations to reset rankings.

## Subtitles in 2.9

Press Menu during playback. Preferred subtitle language applies to embedded tracks when available and moves the preferred language to the top of online results. Subtitle height and the yellow-on-black contrast style are saved per profile. Positioned cues may override height.

Choose External subtitles → OpenSubtitles to send the movie or episode ID to the Stremio OpenSubtitles service. Select a language and release. Automatic lookup is off by default. Enabling it sends the title ID when starting playback, including for downloaded titles. It preloads choices and leaves selection to you.

Open local SRT or WebVTT uses the device document picker. It requires a picker app and a profile without a PIN because switching apps locks protected profiles. Use UTF-8 files up to 2 MiB. External subtitles last for the current player session. Adjust Subtitle timing to compensate for different releases. Remove external subtitles to restore embedded captions.

## TV 3.0.0

Press Menu on a Home poster to search, open Downloads, set up sources or manage browser installs. Back returns to the shelf. Remotes without Menu can reach the setup guide in the first Settings section. A catalogue supplies titles and a stream add-on supplies sources. Connecting MediaForge is optional when using other sources.

## TV 3.1.0

Title pages and For You use the active profile to exclude favourites, My List, in-progress and finished titles. An episode excludes its series. Genre overlap ranks first, then shared directors and cast when available. Ranking stays local. Cinemeta receives the requested title ID and genre.

## TV 3.2.0

Under Playback & source quality, choose a next-episode delay of 5, 10 (default), 15 or 30 seconds. Still watching? defaults to Never. Choose 1–4 episodes to require confirmation after that many consecutive episodes. Play now starts a fresh count. Cancel or Back dismisses the prompt. The count follows automatic transitions through Quick Play and offline playback.

In the player, Sleep timer → Stop after this title ends playback without starting another episode. This does not change your autoplay preference.

## TV 3.3.0

In Downloads & storage, enable Smart Downloads per profile to queue the following episode after the first frame. Requires a connected MediaForge account. The lookup sends the series ID to Cinemeta. The queue respects existing size and storage settings. Unmetered by default, checked at lookup and transfer start. A network change during transfer does not stop it.

Cleanup is separately opt-in. Finish a Smart offline episode and exit the player to remove that copy. Manual downloads and other profiles’ Smart copies are retained. Downloads are shared across profiles.

## TV 3.4.0

Search → Voice input opens the installed device speech service. Review its text before submitting. Use the keyboard if the device has no compatible service. A PIN-protected profile may lock when an external recogniser opens.

On a title page, choose Explore cast or Browse by genre when supplied by Cinemeta. Cast results use a name search within the same media type and can include documentaries about the person. These shortcuts do not add to recent searches.

## TV 3.5.0

During playback open Menu → Audio sync. If speech trails the picture, choose Earlier. If speech comes first, choose Later. Adjust by 25 or 100 ms up to 500 ms either way. This shifts the video clock while audio and subtitle timing remain independent. Switching sources resets the offset.

Subtitle height offers 20 bottom margins from 4% to 80% per profile. Explicitly positioned cues may override this preference. Jump to percentage seeks in 5% steps on seekable titles with a known duration.

## TV 3.6.0

Focus the timeline and use Left or Right to see a time preview. Offline files use the nearest available keyframe on Android 8.1 and later. Streaming previews use up to 48 in-memory snapshots sampled every five seconds during playback on Android 7 and later. Missing or unsupported frames show time only. No extra stream requests are made. Changing source or leaving the player clears the snapshots.

## TV 3.7.0

Press Menu → Scene bookmarks during playback. Save the time shown when the list opened, or select a saved time to jump or remove it. Teal marks indicate saved scenes. Each profile can keep 50 positions per title or episode, rounded down to seconds. Streamed and downloaded copies with the same IMDb and episode ID share positions. Different edits of a film may have different timings.

## TV 3.8.0

Library → Collections lets each profile create up to 30 named watchlists. Open a movie or series and choose Collections to add or remove it. The same title can belong to several lists. Rename or delete a collection from its page. Deleting a collection leaves other lists and downloads intact. Collections are encrypted on this device and do not sync to Trakt.

Select All shelves to filter the Library by viewing progress, favourites, My List or completed titles.

## TV 3.9.0

Open Library → Collections, then select a collection. Pin to Home shows it after the personal rows. Up to four collections can be pinned per profile. Empty rows stay hidden. Cover selects a title for the card and the first position on Home. The remaining items appear alphabetically up to 16 total. The complete list stays in Library.

Artwork requests send the displayed IMDb IDs to images.metahub.space. Collection names and profile names stay on the device.

## TV 4.0.0

Episode cards show available stills, air dates, descriptions and profile progress. Browse 12 episodes at a time and use Previous or Next for longer seasons. Download season still covers the whole season. Devices reporting low RAM use a smaller artwork cache and fewer concurrent image requests.

## TV 4.1.0

Series pages offer Resume for the most recent in-progress regular streaming episode or Up next after the last completed one. Show in season focuses that episode without starting Quick Play. This uses the current profile’s IMDb episode history. Offline job IDs are separate. Specials are excluded and future calendar dates are checked against UTC. On seasons longer than 12 episodes, Jump to opens the episode picker.

## TV 4.2.0

Title pages identify complete downloads by exact IMDb and episode ID. Select a Saved episode to play the local file or view online sources. Series shortcuts now include offline progress when the matching copy is present. Movies have a Play saved copy button. Browsing online title metadata still needs a connection. Use Downloads when fully offline.

### Episode filters (4.3.0)

Choose Filter above the season controls to show all, unwatched, in-progress or saved episodes. Unwatched excludes episodes with resume progress. The filter carries across seasons. Jump and paging use the filtered list. Download season still covers the entire season.

### Filtered downloads (4.4.0)

Choose Unwatched or In progress in a season. The filtered download button includes matching episodes across all pages and excludes saved copies. Review the count and free space before confirming. Existing jobs are skipped when queued. Download season still requests the full season.

### Appearance (4.5.0)

Open Settings → Appearance to choose poster size, square, rounded or soft corners, and shelf spacing. AMOLED uses black for the sidebar and main background. Controls keep their contrast. Preferences are shared across profiles. Movies and Series use the Home trailer blend. Embedded black bars within a trailer remain to preserve captions.

### Poster preview (4.6.0)

Appearance shows three sample posters at Home shelf size. The centre card shows the focus outline. Restore appearance defaults resets only the shared appearance preferences after confirmation.

### Poster focus (4.7.0)

Settings → Appearance → Focus colour changes the selected poster on shelves and in grids. Shelf outline adjusts the border width on Home, Movies and Series. The centre preview shows both choices. Restore appearance defaults returns to gold with a standard outline.

### Reduce poster motion (4.8.0)

Settings → Appearance → Reduce poster motion keeps posters stationary on focus across Home, Movies and Series. Focus outlines remain visible. Autoplay trailers have their own setting. Restore appearance defaults re-enables poster motion.

### Catalogue titles (4.9.0)

Settings → Appearance → Always show catalogue poster titles adds up to two lines over a dark fade on Home catalogue shelves, Movies and Series. The setting is off by default. Continue Watching and offline cards retain their own labels.

### Catalogue title size (4.10.0)

Settings → Appearance → Catalogue title size changes the live preview and Home catalogue captions without changing poster dimensions. Choose Standard, Large or Extra large. Enable Always show catalogue poster titles for captions on Movies and Series. Long titles still use up to two lines.

### Hide episode spoilers (4.11.0)

Under Playback & source quality, enable Hide episode spoilers for the current profile. The series browser hides names, stills and descriptions for episodes outside completed history, including partially watched episodes. Hold Select for a temporary reveal. This setting does not filter provider names, filenames, downloads, trailers or player metadata.

### Quick Play recovery (4.12.0)

In Playback & source quality, enable alternatives and choose a continuous buffering timeout of 10, 15, 20 (default), 30 or 45 seconds. Optional repeated buffering recovery switches at the current position after three separate stalls lasting at least three seconds within a rolling minute of playback. Startup is excluded from the repeated count. Pausing, seeking or changing source resets it. Requires an available backup. Offline playback is unchanged.

### Playback panel (4.13.0)

Press Menu during playback or select Controls in the player header. Use Up and Down to navigate and Back to dismiss. Replay last 15 seconds seeks back and starts playback. The end time estimate uses playback speed and excludes future interruptions. Audio sync, subtitle preferences and seeking have grouped menus. Next source appears when Quick Play has alternatives. No system overlay permission is required.

### TV remote shortcut (4.14.0)

With the playback bar hidden, press Down once to open Controls. Use Up and Down to choose an action, OK to select and Back to dismiss. When the bar is visible, Down retains its normal navigation behaviour. You can also highlight Controls at the top right and press OK, or use Menu on a Fire TV remote. HDMI-CEC must forward the key to Fire TV.

### Playback shortcuts (4.15.0)

Open the player controls and move Up to the header. Use Left and Right to choose Controls, Replay 15s, Audio or Subtitles, then press OK. On displays under 720 dp wide the full Controls panel holds these actions. The status line shows available video height, speed and estimated remaining minutes. Down still opens the panel while controls are hidden.

### English audio (4.16.0)

Settings → Playback & source quality → Preferred audio applies per profile. English is the default unless you already chose a language or Automatic. Streaming and offline playback prefer supported tracks tagged with that language. English audio labels also improve ranking within the same resolution tier when English is preferred. Provider order, size limits and subtitle settings are preserved. Use Audio during playback to override a track.

### Active audio (4.17.0)

The Audio shortcut displays the current track language code. Press Down while the playback bar is hidden to see the language name and change tracks. Unlabelled tracks keep the plain Audio label. The language comes from the file metadata.

### Subtitle status (4.18.0)

The playback bar shows Off, a language code, On for an unlabelled active track, or EXT for external captions. Press Down when the bar is hidden, then select Subtitles. External subtitles is available even without embedded tracks. Selecting Off disables both embedded and external captions for the current playback.

### Remote controls and subtitles (4.19.0)

When controls are hidden, centre OK toggles playback. Down opens a narrower panel with Pause or Resume first. Back closes visible controls. From fullscreen, Back asks before exiting. Keep watching preserves the prior play or pause state. Settings → Playback & source quality → Preferred subtitles stores a language, Automatic or Off for the current profile. Off also skips automatic external lookup.

### TV remote guide (4.20.0)

Press Up when the controls are hidden to focus Play/Pause without changing playback. Press Down from fullscreen and select TV remote guide for a reminder of the shortcuts.

### Remote seeking (4.21.0)

With controls hidden, tap Left or Right once per skip. Skip forward and back defaults to 10 seconds and supports 5, 10, 15, 30 or 60 seconds. The TV remote guide shows the current interval. With controls visible, the arrows navigate as usual.

Movies and Series use the same poster dimensions and horizontal spacing as Home. Short screens can shrink posters to keep the title controls visible.

### My List in Movies and Series (4.22.0)

Hold OK on a poster to save or remove it. If your remote does not send a long press, press Up, then Right twice. Select + to save or ✓ to remove. Down returns to the same poster. My List is private to the active profile.

### Compact playback panel (4.23.0)

The floating panel keeps the title and progress visible above a scrolling list. Up and Down move between options. Back closes the panel.

### Playback panel position (4.24.0)

Press Down from fullscreen to open options. Left and Right place the panel on that side without changing the selected row. Each profile remembers its own side. With the controls hidden, Left and Right still seek.

### Playback options navigation (4.25.0)

The counter shows the current row and total options. Tap Up from the first row to jump to TV remote guide. Tap Down from the last row to return to the first. Holding an arrow stops at the edge until you release and press again.

### Back in playback options (4.26.0)

Press Back from a dialog opened in the playback panel to return to the same row. Inside Seek & restart, Audio & sync or Subtitle settings, Back from a choice dialog returns to its group first. Back on the panel closes it.

### Storage reserve (4.27.0)

Settings → Downloads & storage → Keep free on download drive applies to all profiles and both manual and Smart Downloads. Choose 32 MiB (existing default), 256 MiB, 512 MiB, 1 GiB, 2 GiB or 5 GiB. Transfers check remaining bytes before starting or resuming and every 8 MiB. Other apps can still use space between checks. If the queue pauses, free space or lower the reserve and resume. Existing files are kept.

### Queue forecast (4.28.0)

Downloads shows remaining queued bytes after subtracting partial files, across all filters. Once every size is known, the queue estimate uses the current transfer rate. It excludes future connection and retry delays. Unknown sizes are counted separately.

### Connection-aware Quick Play (4.29.0)

Enable Settings → Playback & source quality → Quick Play · Adapt to recent streaming speed. The first stream uses normal preferences. After at least two seconds and 256 KiB of network samples, subsequent Quick Play searches on that network can lower the preferred resolution for 15 minutes. Below 4 Mbps the target is 480p, below 10 Mbps it is 720p, and below 30 Mbps it is 1080p. A lower user preference wins. These are estimates because bitrate varies by release. No extra speed test runs. Samples stay in memory.

The setting is off by default. It does not switch resolution mid-stream, override Provider order or change manual browsing and offline downloads. File size limits, English audio preferences, provider priority and fallback sources still apply.

### For You on Home (4.30.0)

Open Settings → Home rows & trailers → For You · Favourite genres. Choose one or more genres and Save. Return to Home to see up to 16 movies and 16 series below the catalogue rows. Turn off clears the current profile’s choices.

Matching runs on this device using genre tags from the first 100 entries of each loaded catalogue. More matching genres rank first. Favourites, My List, unfinished and finished titles are excluded, including series with an episode in viewing history. Rows without matches are hidden. Normal catalogue, artwork and trailer requests still apply.

### Episode calendar (4.31.0)

Open Library → Episode calendar → Check dates. Cinemeta receives the active profile’s saved series IDs from My List and Favourites in groups of up to ten. Check the next group to add its dates. The calendar uses published dates from today through the next 29 days, skips specials and undated episodes, and opens the series on selection. Dates do not confirm playback availability.

### New Episodes (4.32.0)

Library → Episode calendar → Check dates updates Home for the checked series. The encrypted profile cache stores dates and episode identifiers. Failed requests retain previous dates. Home shows one recent release per saved series from the last 14 calendar days, skipping finished and in-progress episodes. Dates are not playback guarantees. OK opens episode sources. More info opens the series. Use Settings → Home rows & trailers → Arrange personal rows to move or hide New Episodes.

### Cast credits (4.33.0)

Select Explore cast on a title and choose a performer. Switch between movies and series or choose Check more to check another eight candidates. Cinemeta receives the name and candidate IMDb IDs. Matches require the same full name in the cast list. This is a partial filmography and people with identical names may overlap. Search by name opens broader results.

### Device video decoders (4.34.0)

Settings → Playback & source quality → Video decoder report lists Android decoders for AVC, HEVC, VP9, AV1 and Dolby Vision. Quick Play moves candidates labelled with a missing decoder to the end of its ranked list by default. Turn off Prefer available video decoders to disable this. Provider order, manual browsing and downloads are unchanged. Missing labels or an unavailable inventory preserve existing relative order. The check cannot predict smooth playback or HDR support.

### Audio decoder compatibility (4.35.0)

Settings → Playback & source quality → Audio decoder report lists local Android decoders. Prefer available audio decoders is optional and off by default. Quick Play moves sources with only unrecognised-by-device audio formats behind alternatives within the same English preference group. Unlabelled sources retain their relative order. Video decoder priority still applies. Provider order, manual selection and downloads stay unchanged. HDMI passthrough and Atmos output depend on your equipment.

### Intro and credits (4.36.0)

Settings → Playback & source quality offers separate profile toggles for intros and credits. Both start off. MediaForge uses selected-track ID3 chapters named Intro, Opening credits, Credits, End credits or Closing credits when Media3 exposes them. Many streams lack these markers.

For manual timing, pause at the boundary, hide the bar with Back and press Down → Intro & credits → Mark intro start. Repeat at the end with Mark intro end. The position is captured when you open Intro & credits. Credits work the same way. The next playback of the same ID and exact duration uses your encrypted profile marks. Cuts of identical length can still differ. Clear both saved ranges removes them. Each marked segment skips once per playback source, allowing rewind. Seeking requires a known duration and a seekable source.

### Trakt resume handoff (4.37.0)

Link the same Trakt account on both devices. Under Library → Trakt choose Send resume point, select a streaming title and confirm. On the second device choose Get resume point, select the title and confirm before replacing local progress. Open Continue Watching. Only the selected title identifier and progress are sent for the pause. Trakt may associate activity with your account. No automatic uploads.

Import checks up to 50 playback entries. Titles need an IMDb ID, runtime and progress above 0% and below 97%. Offline jobs are excluded. The displayed time uses Trakt runtime until playback uses the actual seekable duration and configured rewind. Different edits can resume at different scenes.

### Source details (4.38.0)
Open View sources to compare resolution, video format, HDR and audio tags. These come from provider labels and filenames. A missing decoder warning reflects Android's decoder list. HDMI audio passthrough may still work. Selection order and automatic playback are unchanged.

### Returning to sources (4.39.0)
Press Back from the Play or Download menu to return to the same file. Choose Refresh sources at the bottom for updated results or expired links.

### Smaller files (4.40.0)
In View sources, press Up from the first file and choose Smallest first. Unknown sizes appear last. Restore original order or refresh to reset the list. Sorting only affects this screen.

### Ekovia TV preview (4.41.0)
Ekovia is the TV app. MediaForge remains the service name in Settings. Install over the existing app to retain data. This preview uses the same package and update channel.

### Ekovia 4.42.0
Choose Connect Ekovia in Settings to use your existing private MediaForge link. Keep the app installed when updating. The older update URL and package identity remain valid.

### English audio tags (4.43.0)
Press Up from the first source to filter by English audio when only some results have that tag. Provider labels and filenames may be incomplete. Show all sources restores untagged files. The filter works with Smallest first and resets on refresh.

### Manual playback recovery (4.43.0)
Play now uses only the selected file. Play with backups starts there and can try up to three other distinct HTTPS links in displayed order after failure or a stall. Each attempted source may contact its provider. The failure message uses status codes and omits private URLs.

### Playback diagnostics (4.44.0)
Settings → Playback & source quality → Provider health shows the last failure time and reason alongside current results. A successful backup restores priority without erasing the previous error. Details stay in memory on this TV until cleared, evicted or the process ends. Use Clear observations and reset priorities to remove them.

### Title search (4.45.0)
Sidebar Search looks for both movies and series. Choose Type to narrow results. Select a Series poster to browse seasons and episodes. Search from Collections starts with that collection type. Release year for series means the premiere year.

### Find episode (4.46.0)
On a series page, choose Find episode and enter part of a title, S02E03 or 2x03. E3 lists episode 3 across seasons. Season 0 covers specials. With spoiler protection enabled, only watched episode titles are searchable by name. Back returns to the query.

### Browsing updates (4.47.0)
Sources show provider and known size before sorting, with a download label for eligible files. Select a source to read its full description. Search cards separate type and year from the title. Home shows the focused shelf position and counts only available cards.

### Remote browsing (4.48.0)
Mixed search results include All, Movies and Series with counts. Change the selection without another catalogue request. Back from a title preserves that choice. The focused source expands to four lines. Home remembers your column when you cross shorter shelves.

Collections use slim shelf headings and show the focused poster position. Source rows show resolution on the left and decimal file size on the right. A dash indicates missing data. Focus expands the file details.

### Ekovia addresses (4.49.0)

Use https://ekovia.ekoile123.workers.dev/ for configuration and https://ekovia-link.ekoile123.workers.dev/devices for browser pairing. Existing MediaForge links and download tickets remain valid until revoked or expired. Previously paired browsers can use the saved TVs link on the new page.

### Live TV beta (4.50.0)

Select Live TV in the sidebar and enter a trusted, authorised final HTTPS playlist URL. One URL is encrypted per profile. Manage playlist lets you replace, reload or remove it. The TV fetches the list on opening. Import accepts UTF-8 extended M3U with named EXTINF entries and HTTPS HLS channels, or a direct HLS manifest. Limit 8 MiB and 30,000 distinct URLs. Import does not follow redirects. MPEG-TS channel URLs outside HLS, Xtream login, DRM, guide data and remote playlist delivery are outside this beta.

OK opens a channel or shows its banner. Up and Down change channels. Back returns to the current row. OK retries a failed stream. Live viewing does not create movie resume entries. Use only trusted playlists since providers control the hosts the TV contacts.

### Live TV beta (4.51.0)

Use Live TV → Use Xtream Codes, or Categories → Manage playlist for an existing list. The provider must offer HTTPS get.php M3U Plus export with HLS output. Full player_api.php, guide, catch-up and plain HTTP are unsupported. The export URL contains credentials. Treat it like a password.

In My TVs, choose Live TV on a linked browser and send an authorised playlist or Xtream export. The browser encrypts the URL before delivery. Check the host and approve on the intended TV profile, then reopen Live TV. Saving verifies the playlist structure, not playback.

Press Right on a channel to toggle its star. Categories offers Favourites and playlist groups. Stars match exact channel URLs, so rotating signed URLs can reset matches. Up and Down stay within the selected list. OK shows group, favourite and video height when available.

### TV guide beta (4.52.0)

Open Live TV → TV guide for the selected category or favourites. Compatible Xtream get.php playlists use xmltv.php on the same server. For other playlists, enter a trusted final HTTPS XMLTV or gzip link under Guide settings. The profile vault stores the custom URL after a successful match. Forget custom guide restores automatic selection. Remove the playlist to clear its custom guide.

This build uses exact M3U tvg-id and XMLTV channel ID matches. Use UTF-8 with full start and stop timestamps (numeric offset or UTC by default), up to 64 MiB decompressed and 50,000 matching programmes in the six-hour window. DTDs are disabled. Use Refresh for a new window. Current and upcoming titles update every 30 seconds. Missing listings do not prevent playback.

Select a row with OK. Up and Down switch channels in the current list. Back returns to the selected guide row. After loading the guide, OK during playback shows available programme information.

### Live TV beta (4.53.0)

Choose Search above the channels to search the full playlist by name and group. Words can appear in any order. Back restores the previous list. The number badge indicates position within the displayed list. After the TV guide loads, channel rows show available current programmes.

Recent shows up to 20 distinct channels after their first video frame, newest first. The profile vault stores encrypted channel identifiers. Rotating stream URLs can invalidate entries. Clear them under Categories → Manage playlist → Clear recently watched channels.

Exact tvg-id remains authoritative. For an entry without an ID, the guide also accepts a unique XMLTV display-name matching its channel name, ignoring case and differences in spaces, periods, underscores and hyphens. XMLTV channel definitions should precede programmes. Ambiguous names remain unmatched.

### Live TV beta (4.54.0)

During playback, Up and Down switch immediately. Left toggles between the current and previous channel in this session. Right opens a quick picker within your current list. Browse with the arrows, press OK to tune or Back to close without changing channel. Outside the picker, OK shows programme information or retries a failed stream. Back returns to your guide or channel list.

After player-level network failures, timeouts, expired live windows, HTTP 408 or 5xx responses, the app schedules up to three retries at 2, 4 and 8 seconds. A continuous 25-second buffering stall also triggers recovery. The budget resets after 30 seconds ready. Switching or closing cancels pending retries. Authentication and unsupported formats do not trigger extra app retries.

### Live TV beta (4.55.0)

Open Live TV → Providers to switch, rename the current provider, or choose A–Z or provider channel order. The selection applies to this profile. Use Add or manage playlist to add a subscription or remove the one named at the top. Saved providers also appears on setup if the current provider cannot load. Each profile has six slots. The original playlist stays in slot one. Identical URLs reuse a slot. Changed URLs use a new slot. Removal clears that slot’s guide, history, stars, nickname and sort setting.

For a remote guide, select the provider on your TV first. In My TVs choose Live TV · XMLTV guide. Enter a trusted final HTTPS XMLTV or XMLTV.gz URL, send and check the provider name and host on the TV before approving. The TV verifies that listings match before saving. Reopen Live TV → TV guide. Earlier versions do not support remote guide delivery.

### Live TV 4.56 beta
Plain and gzip M3U imports support up to 32 MiB of decoded data, 64 KiB per line and 30,000 distinct channels. Use a final HTTPS URL. The same limits apply to linked TV imports.

### Sports Hub 4.57 beta
Open Live TV → TV guide → Sports Hub with a loaded XMLTV guide. Cards show scheduled broadcasts from the current channel selection over the next six hours. Matching uses sports names, channel groups and fixture titles. Replays and studio shows can appear. Select a card to tune to a channel now, even for upcoming events. Back returns to the Hub. Refresh the guide to fetch new listings.

### Sports Hub 4.58 beta
Press Up from the first card for All, On air, Upcoming and Search. Search matches words in the programme title, channel name or group within the current guide. Clear filters resets both time and text. Use Update times to recalculate the list.

### Playlist recovery 4.59 beta
Live TV allows 20 seconds to connect and 60 seconds of read inactivity. After a socket timeout it retries once from the beginning with a 90-second read timeout. These limits apply to local and linked playlist imports. On the TV, Retry playlist reuses the address without saving it until verification succeeds. HTTP errors and invalid playlists do not trigger an automatic retry.

### Saved channel lists 4.60 beta
After a successful import, Open last channel list is available during refresh and after timeout for up to 24 hours. The Android cache stores encrypted channel metadata and URLs per profile and provider, up to 2 MiB compressed per list. Android can evict these files. Removing the provider deletes its list. Video and the programme guide still need network access.

### Live playback 4.61 beta
From the channel list press Up and choose Sports Hub. Without a guide you can browse recognised sports networks and choose Load sports listings to connect XMLTV. Direct HTTPS transport streams and HLS are supported. A format parsing failure before the first frame switches the player format once. Provider HTTP errors are shown without URLs.

### Live TV 4.62 beta
Press Right then OK on the current channel for Playback format. With one channel press Right only. Choose HLS or Direct for this attempt, or Auto to retry detection. A rendered frame updates the channel preference for this loaded list. No extra provider data is saved to disk.

### Beta updates and redirects 4.62
Build with -PekoviaBeta for the beta feed. Default builds still use stable. In Settings → App updates check the channel and version, enable daily checks or check manually. Android requires approval for installation. Live TV retries eligible GET redirects over HTTPS only, including attempts to upgrade HTTP destinations. HTTP-only servers remain unsupported.

### Match Centre 4.62 beta
Open Sports Hub → Match Centre for six football competitions. ESPN scoreboard and badge requests go directly to ESPN when opened. Use Refresh for the latest available scores. Listings can be delayed. XMLTV channel matching happens locally and requires both teams and a start within 90 minutes. Selecting a channel tunes now.

### Automatic EPG 4.62 beta
After import the saved XMLTV feed takes priority. Without one, Ekovia checks same-origin x-tvg-url, url-tvg and tvg-url headers or uses Xtream XMLTV. Approve a different host in TV guide settings. Refresh the playlist to rediscover M3U headers after opening cached channels. A compatible feed and matching listings are required.

### Live endpoints 4.63 beta
For numeric Xtream live channels Auto can retry the other HTTPS stream format once at startup. Right then OK opens Playback format. Direct requests the TS endpoint and HLS requests the playlist. If a provider redirects to an HTTP service on a custom port and TLS fails, the player tries standard HTTPS on that same host once. Certificate verification remains enabled. Non-Xtream channel addresses remain unchanged unless they share the same numeric path layout.

### Live TV 4.64 diagnostics
Right then OK → Connection report shows up to six distinct errors for the current channel, including redirect and TLS steps. With one channel press Right only. The report is in memory and omits server addresses and raw exceptions. HTTP media links inside HLS are tried over HTTPS only.

### Live compatibility 4.65 beta
Live TV → Providers → HTTP playback compatibility → Allow HTTP enables HTTP channels and cross-protocol redirects for the selected subscription. The setting defaults off and is cleared on removal. HTTP can expose media credentials and allow tampering. Playlist downloads, Xtream login, XMLTV and updates still require HTTPS. Android cleartext permission is app-wide. Network checks in the app restrict HTTP playback to the selected Live TV providers.

### Live TV 4.66 beta
Match Centre enlarges the focused score and crests. Sports listings expand on focus.
Auto mode checks for prolonged rebuffering and a stopped playback clock. It can switch between HLS and MPEG-TS for numeric Xtream channels. After repeated failures it can use a different URL in this playlist with the same nonempty guide ID, name and group. Manual format selection disables automatic switching until retuning.
XMLTV supports up to five HTTPS redirects and 192 MiB of decompressed XML.

### Live TV 4.67 beta
Match Centre puts on-air coverage first. Within each group and in Sports Hub, feeds that played smoothly rank ahead of untested feeds. Recent stalls and playback errors lower a feed’s priority. Auto recovery also considers this history when choosing among eligible same-station backups. Ratings are held in memory for the current Live TV browser only.

### Programme guide 4.68 beta
Opening a playlist restores matching encrypted listings from the TV cache. Saved listings show the local snapshot time. Snapshots at least 30 minutes old trigger a background fetch when loading the playlist. Refresh requests a new guide immediately. Failed or empty refreshes keep the previous listings. Snapshots expire after six hours or when all shows have ended. Removing the provider or forgetting the guide clears its snapshot.

### Channel ratings 4.69 beta
Live TV restores ratings on playlist load. Each profile and provider keeps up to 256 feed fingerprints, scores and timestamps in the encrypted vault. Entries older than seven days are ignored on load. A changed stream URL starts unrated. Live TV → Providers → Reset channel ratings clears the current provider’s ratings without affecting favourites or recent channels. Removing a provider deletes its history.

### Match Centre 4.70 beta
The featured fixture stays above a horizontal strip. Left and Right change the featured fixture. Down moves to the selected compact card, Up returns to the featured match, and OK checks coverage. Up from the featured match opens the controls. Team colours, logos, venue and league artwork depend on the selected competition’s ESPN feed.
Sports Hub is also in the sidebar. Choose yesterday through seven days ahead. My Sports uses follows saved on the active profile. Select Follow on the top row or under a fixture, or select a team in Tables. Live Now and Starting Soon (next two hours) filter the selected date. All Events covers the six listed football competitions. Fight Night uses cached XMLTV listings and League Networks groups cached sports channels by provider category. Load Live TV and its guide first for coverage.

### Timeline guide 4.70 beta
Live TV → TV guide opens a 90-minute timeline when listings are available. Browse with the arrow keys. OK tunes the live channel, including when a future programme is selected. Use Jump to now to reset time, or Now / Next for the compact view and manual refresh. Channel filters use playlist names and groups.

Guide settings → Auto guide · UK requests the public EPGShare UK1 feed without sending the provider playlist. The TV matches IDs first, then unique normalised display names. Selecting this option replaces the current guide after a successful match. The existing playlist and Xtream automatic guides remain available. Public coverage varies.

### Worldwide guides 4.71 beta
Live TV → TV guide → Guide settings → Worldwide auto guide detects regions from playlist groups, channel names and guide ID suffixes. Choose guide countries lets you select one or more of 72 regions instead. The automatic mode is opt-in. Selecting a guide replaces the previous guide after listings match.

The combined public URL https://epgshare01.online/epgshare01/epg_ripper_ALL_SOURCES1.xml.gz is also recognised as the automatic preset. Ekovia downloads regional files instead of unpacking the whole archive. These include 69 country or territory options from EPGShare and CN, RU and TW from epg.pw. Specialty feeds and the large US local archive are not all included. Servers see normal requests for the selected regions. Playlist URLs, credentials and channel names are never sent for matching.

Each feed has a 192 MiB uncompressed limit and the merged guide retains up to 50,000 programmes in the next six hours. An untagged channel matching several regions stays unassigned. Refetch on playlist opening after two hours. Cancel stops the merge between requests. A partial background refresh keeps the previous cached schedule.

### TV navigation and previews
Sports Hub is in the sidebar. Settings → Live TV contains Providers, programme guide setup and the optional muted live preview. The preview is off initially because it uses a provider connection. Settings → Sports Hub can start on My Sports, follow competitions and remove saved follows. Add individual teams via a fixture or league table.

The timeline now has a channel group rail, programme information and progress, live watch action and fixed Jump to now control. Channel group filters are based on playlist metadata. Programme descriptions depend on the XMLTV source. Preview always shows live TV, even when a future programme has focus.
