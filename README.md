# MyTube

MyTube is a native Android client for YouTube, focused on browsing, watching and
downloading videos. It is a from-scratch Kotlin + Jetpack Compose rewrite of the
original Flutter app, using the same `NewPipeExtractor` upstream for YouTube
data.

## Features

+ Subscription feed with a chronological, adaptive video grid and pull-to-refresh
+ Random discovery that mixes trending, subscribed channels' back catalog and
  locally cached videos, with shuffle and one-tap random play
+ Home with top tabs for the feed, favorites, channels and downloads, so all
  top-level navigation lives on one screen without a bottom bar
+ Search with suggestions, video and channel filters, pagination and a clear
  action, including pasted YouTube video and playlist links
+ Channels with Videos/About tabs, and playlists with cover, author and count
+ Portrait player with inline title, actions, channel, comments and related
  videos; landscape or tap enters immersive fullscreen
+ Player controls with 10-second skip, quality, audio tracks, auto-play
+ next and picture-in-picture
+ AI video summaries in the player using an OpenCode Go API key, powered by
  the video title, description and captions
+ Background playback, picture-in-picture and a global mini player with progress
+ Immersive listen mode with a sleep-timer sheet (preset durations and end of
  video), 15-second skip, playback speed, audio tracks and favorites
+ Favorites, subscriptions, watched-progress indicators and resume
+ Download queue with foreground notifications, video + audio muxing and
+ MediaStore saving to `Movies/MyTube`
+ Cast downloaded videos to DLNA televisions and media receivers on the same
+ network, including play/pause, seeking and a foreground casting notification
+ Full red/neutral Material 3 palette, splash screen, light/dark themes
+ Simplified Chinese interface
+ One-time import of the Flutter app's local data
+ MyTube Link (port 1458), share/view intents and reCAPTCHA verification
+ In-app update check with APK download and install

## Requirements

+ Android 16 or later (`minSdk 36`)
+ JDK 21
+ Android SDK 36

## Build

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

Release signing reads `key.properties` from the repository root (or the legacy
`android/key.properties` path). The file is not committed:

```properties
storeFile=/absolute/path/to/mytube-release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

## Release

Pushing a `v*` tag runs `.github/workflows/release.yml`, builds a signed release
APK, re-signs it with v1 + v2 + v3 schemes, and publishes
`MyTube-<version>-native.apk` plus its SHA-256 to the GitHub release. The release
body is copied from the matching `## <version>` section in `CHANGELOG.md`, so
update `CHANGELOG.md` before tagging; if the section is missing, the commit
subjects since the previous tag are used instead. The workflow fails the build
when the tag does not match `versionName`, when `versionCode` does not increase
past the previous tag, or when the built APK reports a different version, so a
release can never be published under the wrong version. Each release also
publishes a `version.json` manifest (`versionName`, `versionCode`, APK name and
notes); the in-app updater reads it from
`/releases/latest/download/version.json`, so update checks do not depend on
GitHub's rate-limited API. The `Android native CI` workflow runs unit tests and
builds the debug APK on pushes and pull requests.

## Architecture

+ `app/src/main/java/com/jiangood/mytube/data` — NewPipeExtractor bridge,
  repositories, the SQLite local database, DataStore settings and download
  pipeline
+ `app/src/main/java/com/jiangood/mytube/playback` — Media3 session service,
  playback state, listen mode and sleep timer
+ `app/src/main/java/com/jiangood/mytube/cast` — DLNA discovery, local media
  server and cast controls
+ `app/src/main/java/com/jiangood/mytube/ui` — Compose screens and components
+ `app/src/main/java/com/jiangood/mytube/link` — MyTube Link server, intents and
  reCAPTCHA WebView
+ `app/src/main/java/com/jiangood/mytube/ai` — OpenCode Go summary client,
  transcript parsing and prompt building

## Credits

This project is based on [SongTube](https://github.com/SongTube/SongTube-App) by
Artixo. All original credits and the license are preserved in
[LICENSE](LICENSE).
