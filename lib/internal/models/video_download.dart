import 'dart:convert';

/// A downloaded video file stored on the device.
///
/// This replaces the old music-oriented `SongItem` model. All downloads in
/// this app are videos now, so no audio metadata (album/artist/genre/tags)
/// is tracked.
class VideoDownload {

  VideoDownload({
    required this.id,
    required this.title,
    this.uploader,
    this.duration,
    this.thumbnailUrl,
    this.videoId,
    required this.lastModified,
  });

  /// File path on the device.
  final String id;

  /// Video title.
  final String title;

  /// Channel / uploader name.
  final String? uploader;

  /// Video duration.
  final Duration? duration;

  /// Remote thumbnail URL (used for display, no local artwork is stored).
  final String? thumbnailUrl;

  /// YouTube video id or URL, used to reopen the video in the player.
  final String? videoId;

  /// Last modification time of the downloaded file.
  final DateTime lastModified;

  /// Whether the file is a video container (used to ignore old audio-only
  /// downloads left over from the music version of the app).
  bool get isVideoFile {
    final extension = id.split('.').last.toLowerCase();
    return const ['mp4', 'webm', 'mkv', 'm4v', 'mov'].contains(extension);
  }

  Map<String, dynamic> toMap() {
    return <String, dynamic>{
      'id': id,
      'title': title,
      'uploader': uploader,
      // Keep reading old backups that used "artist" for the uploader.
      'artist': uploader,
      'duration': duration?.inSeconds,
      'thumbnailUrl': thumbnailUrl,
      'videoId': videoId,
      'lastModified': lastModified.toString(),
    };
  }

  factory VideoDownload.fromMap(Map<String, dynamic> map) {
    return VideoDownload(
      id: map['id'] ?? '',
      title: map['title'] ?? '',
      uploader: map['uploader'] ?? map['artist'],
      duration: map['duration'] != null
        ? Duration(seconds: map['duration'])
        : null,
      thumbnailUrl: map['thumbnailUrl'] ?? map['artworkUrl'],
      videoId: map['videoId'],
      lastModified: map['lastModified'] != null
        ? DateTime.tryParse(map['lastModified']) ?? DateTime.now()
        : DateTime.now(),
    );
  }

  String toJson() => json.encode(toMap());

  factory VideoDownload.fromJson(String source) =>
    VideoDownload.fromMap(json.decode(source) as Map<String, dynamic>);

  @override
  String toString() {
    return 'VideoDownload(id: $id, title: $title, uploader: $uploader, '
      'duration: $duration, thumbnailUrl: $thumbnailUrl, '
      'videoId: $videoId, lastModified: $lastModified)';
  }

  @override
  bool operator ==(Object other) {
    if (identical(this, other)) return true;
    return other is VideoDownload &&
      other.id == id &&
      other.title == title &&
      other.uploader == uploader &&
      other.duration == duration &&
      other.thumbnailUrl == thumbnailUrl &&
      other.videoId == videoId &&
      other.lastModified == lastModified;
  }

  @override
  int get hashCode {
    return id.hashCode ^
      title.hashCode ^
      uploader.hashCode ^
      duration.hashCode ^
      thumbnailUrl.hashCode ^
      videoId.hashCode ^
      lastModified.hashCode;
  }
}
