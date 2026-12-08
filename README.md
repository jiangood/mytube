# SongTube (Video Client Fork)

A fork of [SongTube](https://github.com/SongTube/SongTube-App) focused on being a
**video client**. The original app bundled a full music player; this fork removes
the music/audio-only features and keeps the video experience.

## Features

+ Browse trending videos
+ Search videos with filters
+ View, create and save video playlists
+ Subscribe to channels
+ Save videos to favorites
+ Watch history (can be paused in settings)
+ Video player with quality selection, comments, description and suggestions
+ Resume playback
+ Sleep timer (stops playback after a chosen amount of time)
+ Background playback (keeps the current video's audio playing when the app is in the background)
+ Picture-in-Picture support
+ Download videos up to full quality
+ Custom download folder for videos
+ SongTube Link support (open/download videos from the browser extension)
+ System, Light & Dark themes
+ UI customizations
+ Backup & restore local data

## Removed from the original app

The following music-oriented features were intentionally removed in this fork:

+ Music player
+ Music library, albums and artists
+ Audio-only downloads and audio format conversion (MP3, OGG, AAC, WAV)
+ Audio tags, artwork editor and MusicBrainz metadata
+ Equalizer and loudness enhancements

## Build

Requirements: Flutter 3.x and the Android SDK.

```bash
flutter pub get
flutter build apk
```

## Credits

This project is based on [SongTube](https://github.com/SongTube/SongTube-App) by
Artixo. All original credits and the license are preserved in
[LICENSE](LICENSE).
