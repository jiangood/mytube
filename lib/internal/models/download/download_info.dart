import 'package:newpipeextractor_dart/models/streams/audioOnlyStream.dart';
import 'package:newpipeextractor_dart/models/streams/videoOnlyStream.dart';

/// Information required to download a single video.
///
/// Downloads are video-only in this app: the selected video stream is merged
/// with the best matching audio stream into one file.
class DownloadInfo {

  DownloadInfo({
    required this.url,
    required this.name,
    required this.duration,
    required this.audioStream,
    required this.videoStream,
    this.uploader,
    this.thumbnailUrl,
  });

  final String url;
  final String name;
  final int duration;
  final AudioOnlyStream audioStream;
  final VideoOnlyStream videoStream;
  final String? uploader;
  final String? thumbnailUrl;

}
