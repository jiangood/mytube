# MyTube

MyTube is a video client for YouTube, forked from
[SongTube](https://github.com/SongTube/SongTube-App). The original app bundled a
full music player; this fork removes the music/audio-only features and keeps the
video experience.

## Features

+ Browse trending videos
+ Search videos with filters
+ View, create and save video playlists
+ Subscribe to channels
+ Save videos to favorites
+ Watch history (can be paused in settings)
+ Video player with quality selection, comments, description and suggestions
+ Resume playback
+ Background listening (switches to audio-only playback automatically when the app is minimized)
+ Sleep timer (stops after a chosen time, or after the current video finishes), grouped with background listening in the player
+ Picture-in-Picture support
+ Download videos up to full quality
+ Custom download folder for videos
+ MyTube Link support (open/download videos from the browser extension)
+ System, Light & Dark themes
+ UI customizations
+ English and Simplified Chinese languages
+ Backup & restore local data

## Removed from the original app

The following music-oriented features were intentionally removed in this fork:

+ Music player
+ Music library, albums and artists
+ Audio-only downloads and audio format conversion (MP3, OGG, AAC, WAV)
+ Audio tags, artwork editor and MusicBrainz metadata
+ Equalizer and loudness enhancements

## Build

MyTube targets Android only. Requirements: Flutter 3.x and the Android SDK.

Some older plugins are not AGP 9-ready. After fetching dependencies, run the
compatibility patch once, then build:

```bash
flutter pub get
./tool/patch_agp9_plugins.sh
flutter build apk
```

Official releases are built by GitHub Actions from `v*` tags. The APK is signed
with the release keystore stored in the repository secrets, and the workflow
verifies the certificate fingerprint before publishing.

## Credits

This project is based on [SongTube](https://github.com/SongTube/SongTube-App) by
Artixo. All original credits and the license are preserved in
[LICENSE](LICENSE).
