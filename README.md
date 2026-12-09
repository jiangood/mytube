# MyTube

MyTube is a native Android client for YouTube, focused on browsing, watching and
downloading videos. It is a from-scratch Kotlin + Jetpack Compose rewrite of the
original Flutter app, using the same `NewPipeExtractor` upstream for YouTube
data.

## Features

+ Subscription feed and favorites on the home screen
+ Search with suggestions, filters and pagination
+ Channels and playlists
+ Video player with quality and audio-track selection
+ Background playback, picture-in-picture and a global mini player
+ Listen mode with playback speed and a sleep timer (including end of video)
+ Favorites, watch history, subscriptions and resume progress
+ Download queue with foreground notifications, video + audio muxing and
+ MediaStore saving to `Movies/MyTube`
+ System, light and dark themes with optional Material You colors
+ English and Simplified Chinese, with in-app language switching
+ Backup and restore, plus one-time import of the Flutter app's local data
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
`MyTube-<version>-native.apk` plus its SHA-256 to the GitHub release. The
`Android native CI` workflow runs unit tests and builds the debug APK on pushes
and pull requests.

## Architecture

+ `app/src/main/java/com/jiangood/mytube/data` — NewPipeExtractor bridge,
  repositories, DataStore and download pipeline
+ `app/src/main/java/com/jiangood/mytube/playback` — Media3 session service,
  playback state, listen mode and sleep timer
+ `app/src/main/java/com/jiangood/mytube/ui` — Compose screens and components
+ `app/src/main/java/com/jiangood/mytube/link` — MyTube Link server, intents and
  reCAPTCHA WebView

## Credits

This project is based on [SongTube](https://github.com/SongTube/SongTube-App) by
Artixo. All original credits and the license are preserved in
[LICENSE](LICENSE).
