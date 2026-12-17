# Changelog

## 2.39.1

### Downloads
- Explained why download options could not be loaded instead of showing a
  generic error, with classified reasons such as network failure, timeout,
  YouTube verification, unavailable videos and missing streams, plus a retry
  action in the dialog.
- Logged download option failures with technical details to the in-app log and
  reused expired video details whose signed stream URLs are still valid when
  refreshing from YouTube fails.

## 2.39.0

### Search
- Added channel search with a Channels filter chip. Channel results show the
  avatar, name, subscriber count and description, and tapping one opens the
  channel page.
- Included channels returned by the All filter alongside videos, kept channel
  results in the local database for offline use, and cached channel search
  pages with pagination.

## 2.38.0

### Playback history
- Added a playback history panel to the top-right corner of the home screen.
  The panel is collapsed by default, lists recently watched videos with their
  thumbnails and metadata, and lets you play a video or clear the history.
- Recorded watched videos with their metadata and kept watched videos hidden
  from the home feed until the history is cleared.

## 2.37.0

### Sharing
- Added sharing of downloaded videos as local video files from the player, video
  menus and the downloads list, with a choice between the YouTube link and the
  local file when a download is available.

## 2.36.0

### AI summary
- Summarized long video transcripts in chunks and combined the results instead
  of cutting the captions off after the first 12,000 characters, and stopped
  dropping long video descriptions from the prompt.
- Gave chat completions a large output token budget, and treated a stream that
  ends before a finish reason or `[DONE]` as an incomplete response instead of
  saving a truncated summary.
- Changed the summary format to lead with numbered key viewpoints followed by
  supporting facts and concrete details, instead of a generic overview.

### Subtitles
- Turned the player's Subtitles tab into a Chinese article made of natural
  paragraphs with timestamps removed, instead of a list of timed caption cues.

## 2.35.0

### Playback
- Cached streamed video and audio on disk with a bounded 512 MB cache and
  least-recently-used eviction, so rewatching a video on a slow network does
  not download it again.
- Included the video cache size in Settings storage stats and cleared it along
  with the content cache.

## 2.34.0

### AI summary
- Kept the previous summary visible while regenerating, and restored it when
  regeneration fails instead of clearing it.
- Made OpenCode Go requests cancelable so leaving the player or switching
  videos aborts in-flight HTTP calls.
- Documented AI failure-isolation rules and fallback behavior for AI features.

### Player
- Simplified comment headers to show only the muted relative timestamp.

## 2.33.4

### Player
- Made the delete action on downloaded videos match the neutral style of the
  other player actions, and clarified the confirmation dialog button.

## 2.33.3

### Player
- Added a delete button when playing a downloaded video, with a confirmation
  dialog, so the local file can be removed right after watching.
- Removed the explicit picture-in-picture buttons from the player action row and
  fullscreen menu; leaving the app still enters picture-in-picture automatically.

## 2.33.2

### UI
- Reduced video title weight and size on the player page and video cards so
  long titles fit more comfortably.

## 2.33.1

### Settings
- Removed the in-app update toggle; the app now checks for a new release on
  every launch.
- Combined the app version with the "Check for updates" action in Settings.

## 2.33.0

### UI and accessibility
- Improved video cards on narrow phones with adaptive thumbnail widths, and
  added 2/3-column grids on tablets and foldables across Home, Discover,
  Search, Channel and Playlist.
- Added visible 10-second rewind and forward buttons to the player controls
  while keeping double-tap seeking.
- Reworked the Listen page to scroll under large fonts, moved timestamps below
  the slider, and added selected-state accessibility semantics.
- Raised touch targets to at least 48dp for subtitles, sleep-timer options,
  playlist authors and other compact controls.
- Improved search, API key, casting device, playback error and progress
  semantics for screen readers.
- Simplified the Home top bar by moving Discover and Settings into an overflow
  menu, and raised the minimum tab label size.
- Added empty-state actions, clearer network error messages, unified Snackbar
  feedback with undo for subscriptions and favorites, and consistent styles for
  destructive confirmations.
- Hid raw technical playback error details from player and Listen screens.
- Made update downloads cancelable or hideable to the background while
  downloading.
- Fixed MiniPlayer bottom inset handling and added system-bar and width safety
  to the intro screen.

## 2.32.0

### Listen page
- Redesigned the listen page with an immersive dark layout: blurred artwork
  backdrop, centered cover art, title and uploader, quick actions, a progress
  bar with 15-second skip buttons and a play/pause button.
- Added a sleep-timer bottom sheet with preset durations (15, 30, 45, 60 and 90
  minutes), a live countdown in the heading and an end-of-video option.
- Added playback speed, audio track selection and favorite actions to the
  listen page.

## 2.31.0

### AI summary
- The OpenCode Go model setting now fetches the available chat models and
  lets you pick one from a list instead of typing a model ID manually.

## 2.30.0

### UI
- Video cards now show view counts in Chinese units such as "1.2万"
  instead of "1.2M 次观看".
- Publish dates are shown as Chinese relative times such as "1年前" across
  video cards, the player and downloads.
- Video listings now request Simplified Chinese localization so titles are
  Chinese whenever YouTube provides a Chinese version or auto-translation.
- Localized remaining English fallbacks for audio tracks and resolutions.

## 2.29.0

### UI
- Unified video cards across Home, Discover, Search, Channel, Playlist, Related
  videos and Favorites with the same compact horizontal layout: a 16:9
  thumbnail on the left with the title, uploader and metadata on the right.
- Home and Discover feeds now use the compact list cards instead of oversized
  full-width grid cards, so more videos fit on screen.

## 2.28.0

### Home
- Added a Discover screen from the home app bar. It builds a random video pool
  from trending, older uploads of subscribed channels and locally cached
  videos, then provides shuffle, pull-to-refresh and one-tap random play.
- Membership-only videos are excluded from listings.

### Player
- Swapped the Subtitles and Related tabs.
- Comment authors now appear on the bottom right, after the publish time.

### AI summary
- AI summaries require captions and are skipped when a video has none.

### Accessibility
- Added TalkBack actions for play/pause and seeking, announced playback state,
  and kept the player controls visible while an accessibility service is
  active.
- Enlarged compact tab touch targets and marked quality and audio options as
  selectable radio buttons.
- Increased secondary text contrast and removed the fixed height on the
  subscription button.

### Removed
- Removed in-app language switching and the English translation; the
  interface is now Simplified Chinese only.

## 2.27.1

### Player
- Captions are read from a single mobile player response instead of
  extracting the watch page again. A failed timed-text request no longer opens
  the YouTube verification dialog, and caption URLs that need a PO token are
  skipped in favour of the iOS or visionOS client.

## 2.27.0

### Player
- Captions and AI summaries now use YouTube's translated captions when a
  video has no track in Simplified Chinese or English, falling back to the
  source-language captions if translation fails.
- Subtitle caches are stored per language so Chinese and English tracks do not
  overwrite each other.

## 2.26.0

### Player
- AI summaries now show stage progress (fetching captions, connecting to the
  AI service, writing the summary) and stream the generated text as it arrives.
- Added a Subtitles tab that lists timed captions, highlights the active cue
  and seeks to a cue when it is tapped.
- Subtitles are fetched and cached when a video starts playing and when it is
  downloaded, so AI summaries reuse them instead of waiting again.

### Downloads
- Downloaded videos keep their subtitles cached for offline use, and removing
  the last download releases them with the other offline data.

## 2.25.0

### Player
- Added AI video summaries in a new player tab using an OpenCode Go API key.
  Summaries use the video title, description and captions, are cached per
  model, and can be regenerated on demand.
- Added OpenCode Go API key and model settings, with the key stored only on
  the device.

### AI summary
- Added an OpenCode Go chat client, caption transcript selection and parsing,
  and localized prompts for English and Simplified Chinese.
- Added unit tests for the client, prompt builder and transcript parser.

### Downloads
- Keeps the publish date visible in the downloads list.

## 2.24.0

### Player
- Comments now load the next page automatically as you scroll instead of
  requiring the "Show more" button.
- The comments tab shows the total comment count, cached locally for offline
  use.
- Comment author names are aligned to the right next to the publish time.

### Downloads
- Downloaded videos show their publish date alongside the quality and uploader,
  and older downloads recover the date from cached metadata after upgrading.
- Offline playback keeps the publish date when an older download restores its
  metadata.

## 2.23.0

### Removed
- Dynamic color (Material You) was removed, along with its settings toggle and
  legacy import. The app now always uses its built-in light and dark palettes.
- Backup and restore were removed from settings, along with the backup model,
  download-repository restore support and related tests.

## 2.22.0

### Player
- The listen page now sizes its artwork to the leftover height instead of
  making the page scrollable, so the sparse screen no longer shows a vertical
  scroll bar.

### Removed
- Playback speed controls were removed from the player and listen page.
- Channel blacklisting was removed, including its settings entry, channel and
  video menu actions, and feed/search filtering. The local database now drops
  blocked rows during upgrade.

## 2.21.0

### Home
- Favorites is now the last home tab, after the feed, channels and downloads.

### Changed
- Tabs on second-level screens (channel videos/about, player comments/related
  and the downloads active/completed split) are compact pill labels instead of
  full-width tab bars, so they take less vertical space and leave more room for
  content.

## 2.20.0

### Home
- Downloads joined the home tab row next to the feed, favorites and channels,
  so the bottom navigation bar is gone and every top-level destination lives
  on one screen.
- The downloads tab keeps its active/completed split, with the pause, resume
  and clear-finished actions in the home app bar.

### Changed
- The English subscription tab label is now "Channels", which fits the
  four-tab row without shrinking.

## 2.19.0

### Home
- Home and the library are now a single screen with top tabs for the
  subscription feed, favorites and subscriptions. Settings moved to the home
  app bar, and the separate library tab in the bottom bar is gone.
- The favorites tab lists saved videos and removes one with a snackbar that
  offers an undo.

### Changed
- Channel blocking moved from a permanent top bar button into an overflow menu,
  since it is used far less than the back and refresh actions.

### Removed
- Watch history was removed, including its setting, library list and clear
  action. The local database now drops the history rows during upgrade so no
  stale entries remain on disk.

## 2.18.0

### Storage
- Cached YouTube data now lives in a local SQLite database instead of JSON
  files in the cache directory. Expired entries are no longer deleted
  automatically; they stay available as offline fallbacks, and only an explicit
  clear removes them.
- Fetched feed, channel, playlist, search, video and comment data is also
  mirrored into relational tables. Screens render the local rows first and
  refresh stale pages in the background, so navigation and app starts do not
  wait for the network.
- Videos under a channel, related videos and comments are now queryable rows in
  the local database. The library (favorites, history, subscriptions, blocked
  channels and playback progress) moved from a DataStore JSON blob to the same
  database.
- Downloading a video pins its metadata, related videos and the first page of
  comments for offline playback. Removing the last download only unpins that
  data; clearing the cache explicitly keeps it for videos that are still
  downloaded.
- Settings shows the cached data size and offers a manual clear that keeps the
  offline data of downloaded videos.

## 2.17.0

### Player
- Comment timestamps are shown as a localized relative time such as
  "2 minutes ago", calculated from the comment's upload date instead of the
  text YouTube returns for the request language.
- YouTube now receives a complete locale such as "zh-CN", so dates and other
  localized metadata follow the app language even when the country matters.
- Comment like counts are no longer shown.

### Removed
- The subtitle sheet and transcript export were removed. The timed-text URLs
  handed out by the extractor no longer loaded reliably, and the sheet ended
  in an error instead of showing subtitles.

## 2.16.0

### Performance
- Trending, search, suggestions, channels, playlists, comments and subtitles
  are now cached in memory and on disk. Revisiting a screen no longer spends
  the anonymous YouTube quota again, and results stay available offline.
- When YouTube rate-limits a request or reCaptcha blocks it, the last cached
  copy is shown instead of an error screen. Cached videos are only reused
  while their signed stream URLs are still valid.
- Pulling to refresh the subscriptions feed forces a network reload instead of
  reusing cached channel pages.

### Player
- Comments and related videos now live in tabs below the video, so switching
  between them keeps the player and its controls in place.
- Comment author names use the secondary text colour, making the comment body
  easier to scan.

## 2.15.0

### Downloads
- Downloads now select 720p by default. When a video has no 720p stream the
  app picks the next resolution up, or the best available stream so downloads
  still work. The same default applies to the download sheet and to downloads
  started from shared links.

### Interface
- A comment's publish time and like count now sit at the top right of the
  comment, leaving the author and body to use the full width.

## 2.14.0

### Player
- The subtitle sheet now doubles as a transcript: it groups cues into readable
  paragraphs with timestamps, lets text be selected, switches between subtitle
  tracks, and copies the full transcript to the clipboard.

### Interface
- Comments use a tighter layout with smaller text and no avatars, so more of the
  discussion fits on screen.

## 2.13.0

### Casting
- Downloaded videos can now be cast to DLNA televisions and media receivers on
  the same Wi-Fi network. The app serves the file from the device with byte-range
  seeking and keeps a foreground notification while casting.
- Completed downloads show a cast action next to play, and the local player
  exposes cast for the downloaded video that is currently open.

## 2.12.0

### Downloads
- Partial downloads now live in app-private storage instead of the cache
  directory, so clearing the cache or low-storage cleanup no longer destroys
  resumable data.
- Enqueuing a download that is already queued or running no longer starts a
  second worker that could corrupt the same part files.
- Audio track choices are limited to codecs compatible with the selected video
  container, and the quality's own audio stream is the default.
- MP4 files are muxed with Media3, which handles more codecs and containers than
  the framework muxer. Large 4K key frames no longer risk a truncated sample.
- Downloads check free storage before transferring and after probing the remote
  size; the source streams are deleted as soon as muxing succeeds.
- HTTP `Retry-After` is honoured, signed URLs are refreshed shortly before their
  `expire` timestamp, and progress uses the real byte ratio of the streams.
- Android 15's six-hour dataSync foreground-service limit is handled gracefully:
  running transfers pause with their partial files intact instead of killing
  the process.
- The downloads page has bulk pause and resume actions for queued, active and
  failed transfers.

## 2.11.0

### Player
- Player controls now use 48dp touch targets, and the progress slider is easier
  to grab.
- Double-tap the left or right side to seek 10 seconds; the action is also
  exposed to screen readers.
- Entering fullscreen rotates to landscape, and vertical videos use their real
  aspect ratio instead of being squeezed into 16:9.
- Playing a playlist keeps its order for auto-play, and the Subscribe button on
  the player now unsubscribes instead of opening the channel.
- Player actions show labels, and the overflow is reachable by horizontal
  scroll. Controls stay visible while paused, while the menu is open, while
  dragging, and when playback ends.

### Interface
- Added snackbar feedback with Undo for blocking channels, removing favorites,
  and unblocking channels.
- Added an explicit "Clear finished" action to the downloads page.
- Search is reachable from Downloads and Library; search suggestions can be
  dismissed by tapping outside or pressing back, and paginated lists show a
  retry action when loading more videos fails.
- Download options can be cancelled while loading, downloads with an unknown
  size show an indeterminate bar, and completed downloads have an explicit
  play button.
- Notification permission is requested when downloads or background playback
  are used instead of at launch.
- The home feed uses a skeleton placeholder while loading and no longer flashes
  the welcome screen before subscriptions are read.
- Channel tabs stay pinned while scrolling, and Settings radio choices now have
  proper accessibility semantics.
- Intro, Listen and player controls scroll gracefully with large fonts; the
  sleep timer gains an "End of video" option.
- Library, Downloads and Settings gained search/destructive-action polish, and
  favorite state is reflected in the video menu.

## 2.10.0

### Removed
- The Read mode, which turned a video's captions into an article, has been
  removed together with saved articles.
- AI summaries and the related service, endpoint, model and API key settings
  have been removed.
- The Audio language setting has been removed. Audio tracks are now ordered by
  the device language automatically.

## 2.9.0

### Player
- Comments are shown again below the channel row on the portrait playback page,
  with loading, disabled, retry and "show more" states.

## 2.8.1

### Blacklist
- Channels can now be blocked or unblocked directly from the top bar of the
  channel page, with the blocked state reflected by the icon.

### Player
- The listen page now fits on one screen. Artwork shrinks with the available
  height, and in landscape the artwork and track details sit side by side, so
  the transport, speed and sleep-timer controls no longer need scrolling.

### Downloads
- The download options sheet opens fully expanded and shows quality and
  audio-track choices as fixed-height radio rows, keeping the download button
  visible.

### Read video
- Captions load from the track URL as extracted (TTML) first, then fall back
  through WebVTT, JSON3 and SRV3 until one format parses. Legacy SRV
  transcripts and TTML clock timings are now understood instead of showing
  "Couldn't load captions".
- A failed caption load can be retried from the notice, and the in-app log
  records the HTTP status and a response preview for diagnosis.

## 2.8.0

### Downloads
- The quality list now starts on the best available resolution and hides
  anything below 720p unless the video has nothing higher.
- Audio tracks are sorted by language, with the device language or the one
  chosen in Settings shown first. Tracks for the same language are reduced to
  the best quality stream so the list stays short and easy to pick from.

### Blacklist
- The blacklist now blocks channels only; video and keyword blocking were
  removed.

### Read video
- AI summaries now work out of the box with a built-in free service that needs
  no API key. Long transcripts are shortened for the free tier, and a custom
  OpenAI-compatible endpoint can still be configured in Settings.

## 2.7.0

### Blacklist
- Channels, videos and keywords can be blocked from a video's overflow menu or
  managed in Settings → Blacklist.
- Blocked channels, videos and keywords are hidden from search results, the
  subscription feed and related videos, with blocked keywords matching both
  titles and channel names.

### Downloads
- Downloads pause when connectivity drops and resume automatically on the next
  network, keeping already downloaded data instead of starting over.
- Expired stream URLs are refreshed instead of failing the download.
- Completed downloads open by tapping the row.

## 2.6.1

### Downloads
- Picking a download from a video menu now opens the full download options
  sheet with quality and audio-track selection, instead of always downloading
  the default quality. A loading dialog is shown while the options load.
- Redownloading a task asks for the quality and audio track again and replaces
  the old file, so a different version can be downloaded.
- The downloads list shows a progress bar with speed, percentage and downloaded
  size on one compact row. Open, resume and cancel stay inline, while
  redownload and delete moved into an overflow menu.
- Deleting a download now asks for confirmation before removing the file.

### Player
- The player's download sheet uses the same quality and audio-track selection
  as the rest of the app, starting on the currently playing audio track.

## 2.6.0

### Read video
- Videos can now be opened as articles. Captions are turned into readable
  paragraphs with timestamps, reading time and caption-language switching.
- The reader has quick actions for saving the article to the library, copying
  its text, sharing it and changing the text size. Saved articles have their
  own tab in the library.
- Selecting a timestamp in the article opens the player at that moment.

### AI summary
- Articles can be summarized with any OpenAI-compatible chat-completions
  service. Endpoint, model and API key are configured in Settings.
- The first summary asks for consent because the article text is sent to the
  configured provider.
- Long transcripts are summarized in chunks first and then combined, and the
  summary is kept when the article is saved.

## 2.5.5

### Downloads
- Completed downloads now open in the in-app player instead of an external
  app, and play directly from the downloaded file, even without a connection.
- The mini player keeps using the downloaded file when you leave the player and
  reopen it, instead of falling back to streaming.

### Player
- The player's top bar has been removed. The back button now floats over the
  video, and fullscreen, overflow (quality, speed, listen mode, download,
  picture-in-picture) and the progress controls share one compact bottom row.

### Updates
- The app now checks for new releases on launch when in-app updates are
  enabled, and the update dialog stays open with its download progress while
  you move between pages.

## 2.5.4

### Player
- Playback controls are now a compact row: the play/pause button sits to the
  left of the progress bar, and the progress bar and its thumb are smaller.
- The center of the player no longer shows rewind and fast-forward buttons.

### Downloads
- Active and completed downloads are now separated into tabs.
- Interrupted downloads can be continued, and canceled, failed or completed
  downloads can be started over from scratch.

## 2.5.3

### Subscriptions
- Unsubscribing is now only possible from a channel's page. The player's
  subscribed button opens the channel instead of unsubscribing, and the
  subscription list no longer shows an unsubscribe button.

## 2.5.2

### Player
- Reduced the size of the player's top bar icons and transport controls so
  they take less space over the video.
- The player now shows the video thumbnail while it is loading instead of a
  black surface, and the page uses a blurred cover backdrop while details
  load.

### Fixes
- The mini player now stays clear of the system navigation bar on pages
  without the bottom tab bar, such as Settings, Search, playlists and channels.

## 2.5.1

### Player
- Portrait playback now shows quality, playback speed, picture-in-picture and
  download actions as chips below the video instead of hiding them in the
  player's overflow menu.
- Listen mode lays out 20, 40 and 60 minute sleep timer buttons directly on the
  page, with the active option highlighted, a live countdown and a turn-off
  action.

### Downloads
- Video cards now include a Download action in the overflow menu, which opens
  the quality picker without leaving the list.
- Downloading now resumes from the saved partial file after a cancel, a
  failure or an app restart instead of starting from the beginning. Update
  APK downloads resume the same way.
- Download rows now show the transferred and total size instead of a progress
  bar, and completed downloads show their final file size.

## 2.5.0

### Downloads
- The downloads page now shows the live transfer speed next to each active
  download.
- The update dialog now shows a progress bar with the transferred size and
  speed while a release APK is downloading.

## 2.4.1

### Player
- Removed the comments section from the portrait playback page.

## 2.4.0

### Player
- Removed the video description from the portrait playback page.
- Reduced the video title size so it takes less vertical space.

## 2.3.0

### Player
- The player now uses Media3's Compose UI for the video surface and standard
  controls, replacing the custom control layer. Double-tap seeking and captions
  are no longer available.

## 2.2.0

### Search
- The search box now accepts pasted YouTube links: `youtu.be`, `watch?v=`,
  `shorts`, `live` and `embed` links resolve to the linked video, and playlist
  links open the playlist directly.
- Link input skips suggestions, works without an `https://` prefix, and is
  recognized when pasted inside shared text.

### Player
- Video descriptions are shown as clean text: HTML entities and non-breaking
  spaces are normalized, URLs are tappable, and timestamps seek the player.
- Reduced the title size so long video titles fit better in portrait.

## 2.1.5

### Updates
- Checking for updates now reads a small `version.json` manifest published with
  each release, so it no longer fails silently when GitHub's API is rate limited
  or unreachable. The API is still used as a fallback for older releases.
- A failed update check now reports that it could not reach the server instead
  of claiming the installed version is the latest.
- Downloaded APKs are stored under a version-named file in a cleaned cache
  directory, checked for a complete transfer, and verified against the installed
  version and the advertised release version before the installer opens. This
  prevents an old cached download from being installed as the new release or the
  system rejecting the update with a "same version already installed" error.
- The release workflow now fails when the tag, `versionName`, `versionCode` and
  built APK versions do not match, and publishes the manifest with every release.

## 2.1.4

### Fixes
- Channel links are now URI-encoded before navigation, so channel IDs
  containing reserved characters no longer crash the app.
- Empty or invalid channel IDs are ignored with a friendly message and written
  to the in-app log instead of attempting an invalid route.
- Channel URLs now support canonical IDs, handles, legacy user/custom paths and
  full URLs.
- Subscriptions can no longer be saved with an empty channel ID.

## 2.1.3

### Diagnostics
- Added an in-app runtime log viewer under Settings → Diagnostics, with copy
  and clear actions.
- Subscription feed failures now record the channel name, channel ID and full
  exception stack trace in the in-app log.
- Uncaught exceptions are captured in the same log.

## 2.1.2

### Fixes
- The inline player no longer lets the seek bar overlap the playback
  buttons in portrait, and the seek bar no longer shifts as the time labels
  change width.
- Home subscription feeds now resolve each channel and its videos tab the same way
  as the channel screen before loading the first page, instead of relying on a
  manually built tab handler.
- Added a warning log with the channel name and ID when a subscription feed
  request fails.

## 2.1.1

### Fixes
- Fixed the Home subscription feed failing with a generic error because the
  first page of each channel was requested as a pagination page.

## 2.1.0

### Player
- New portrait player: 16:9 inline video with title, actions, channel,
  description, comments and related videos below it.
- Landscape or the fullscreen button enters immersive fullscreen.
- Added 10-second skip, double-tap seek, playback speed, captions and
  auto-play next.
- Added a proper overflow menu instead of squeezing seven actions into the top
  bar; quality and audio-track sheets are now scrollable and localized.
- Playback state is preserved when changing quality, audio or captions.
- Finished videos no longer resume at the last second; progress is cleared near
  the end and saved less aggressively.

### Navigation and lists
- Removed the duplicated Favorites tab from Home; Favorites and Subscriptions
  now live in Library only.
- Adaptive video grid on Home and watched-progress indicators on cards.
- Added pull-to-refresh, channel Videos/About tabs, playlist cover/author/count
  and a Play all button.
- Related videos replace the current player instead of stacking a new player
  for every click.
- Downloads tab now shows an active-download badge and a Clear completed action.

### Design and accessibility
- Completed the red/neutral Material 3 palette instead of falling back to the
  default purple surfaces.
- Splash screen, app icon on the intro page and status-bar icon colors that
  follow the in-app light/dark setting.
- Added accessible labels to player, mini-player, refresh and overflow controls.
- Localized all player strings and added plural resources for views, subscribers
  and sleep-timer minutes.
- Added confirmation dialogs for clearing history, restoring backups and
  unsubscribing.

### Fixes
- Search now scrolls back to the top for a new query and has a clear button.
- Fixed LIVE badges incorrectly appearing for videos with unknown duration.
- Removed raw extractor errors from the UI in favor of friendly localized
  messages.
- Fixed sensor-time DataStore writes from the download slider and oversized
  download error text.
- Empty channels now keep their header, and empty subscription feeds are shown
  as an empty state rather than an error.
