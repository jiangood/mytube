import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:newpipeextractor_dart/utils/httpClient.dart';
import 'package:path_provider/path_provider.dart';
import 'package:rxdart/rxdart.dart';
import 'package:mytube/internal/ffmpeg/converter.dart';
import 'package:mytube/internal/global.dart';
import 'package:mytube/internal/media_utils.dart';
import 'package:mytube/internal/models/download/download_info.dart';
import 'package:mytube/internal/models/video_download.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/providers/app_settings.dart';
import 'package:uuid/uuid.dart';

/// A single video download in the download queue.
///
/// The flow is: download the video stream, download the audio stream, merge
/// both with FFmpeg, then move the resulting file to the user's video folder.
class DownloadItem {

  DownloadItem({
    required this.downloadInfo,
    required this.downloadPath,
    required this.downloadFile,
    required this.onDownloadCancelled,
    required this.onDownloadCompleted
  });

  final String id = const Uuid().v4();
  final DownloadInfo downloadInfo;

  /// Temporary directory where the streams are downloaded.
  final Directory downloadPath;

  /// File being written / merged.
  File downloadFile;

  // Download Callbacks
  Function(String id, VideoDownload download) onDownloadCompleted;
  Function(String id) onDownloadCancelled;

  // Download Related Stuff
  final BehaviorSubject<double?> downloadProgress = BehaviorSubject.seeded(null);
  final BehaviorSubject<String?> downloadStatus = BehaviorSubject.seeded('queued');

  // Error message in case anything goes wrong
  String? errorMessage;

  // Cancel Status
  bool canceled = false;

  /// Build a download item, resolving the temporary path asynchronously.
  static Future<DownloadItem> buildData({required DownloadInfo info}) async {
    final directory = await getApplicationDocumentsDirectory();
    return DownloadItem(
      downloadInfo: info,
      downloadPath: directory,
      downloadFile: File(
        '${directory.path}/${MediaUtils.getRandomString(10)}'),
      onDownloadCancelled: (_) {},
      onDownloadCompleted: (_, __) {}
    );
  }

  // Reset current Streams
  void resetStreams() {
    downloadProgress.add(null);
    downloadStatus.add(null);
  }

  // Close Streams, when the initDownload() process has finalized
  // or this download object is no longer needed
  void closeStreams() {
    downloadProgress.close();
    downloadStatus.close();
  }

  /// Convert the finished file into a [VideoDownload] record.
  Future<VideoDownload> _toVideoDownload(String path) async {
    final stats = await FileStat.stat(path);
    return VideoDownload(
      id: path,
      title: downloadInfo.name,
      uploader: downloadInfo.uploader,
      duration: Duration(seconds: downloadInfo.duration),
      thumbnailUrl: downloadInfo.thumbnailUrl,
      videoId: downloadInfo.url,
      lastModified: stats.changed,
    );
  }

  /// Initialize this video download.
  ///
  /// Anything we need to run to process the download must check if [canceled]
  /// is true and stop this function as soon as possible.
  Future<void> initDownload() async {
    resetStreams();
    final languages = languageFor(appLanguageCode);
    downloadStatus.add(languages.labelInitializing);

    // Download video stream
    final videoFile = await _downloadStream(
      downloadInfo.videoStream, context: languages.labelDownloadingVideo);
    if (videoFile == null) {
      onDownloadCancelled(id);
      return;
    }

    // Download audio stream
    final audioFile = await _downloadStream(
      downloadInfo.audioStream, context: languages.labelDownloadingAudio);
    if (audioFile == null) {
      onDownloadCancelled(id);
      return;
    }

    // Merge both files together with FFmpeg
    downloadFile = await FFmpegConverter.writeAudioToVideo(
      videoPath: videoFile.path, audioPath: audioFile.path);

    // Move to user video directory (if this fails the download is kept in the
    // app's internal storage, the user can move it out later)
    downloadStatus.add(languages.labelSavingDownload);
    downloadFile = await copyDownload() ?? downloadFile;

    // Deem this download as completed
    onDownloadCompleted(id, await _toVideoDownload(downloadFile.path));
  }

  // Start Downloading our Stream
  Future<File?> _downloadStream(dynamic stream, {required String context}) async {
    // Download to a temporary file in the app's external storage
    File download = File(
      "${(await getExternalStorageDirectory())!.path}/${MediaUtils.getRandomString(10)}"
    );
    if (await download.exists()) {
      await download.delete();
    }
    await download.create();

    // Update Streams
    downloadStatus.add(context);

    // Stream to Download
    dynamic streamToDownload = stream;

    // Try fetch content-length
    int contentLengthTries = 0;
    if (streamToDownload.size == null) {
      while (contentLengthTries <= 4) {
        streamToDownload.size = await MediaUtils.getContentSize(
          streamToDownload.url, timeout: 3 * (contentLengthTries + 1));
        if (streamToDownload.size != null) {
          break;
        } else {
          contentLengthTries += 1;
          if (kDebugMode) {
            print('content size null after ${3 * (contentLengthTries + 1)} seconds, retrying...');
          }
        }
      }
    }

    // Check if content-length is still null, if it is, cancel download
    if (streamToDownload.size == null) {
      return null;
    }

    // StreamData
    Stream<List<int>> streamData = ExtractorHttpClient.getStream(
      streamToDownload,
      headers: {'Keep-Alive': 'timeout=1, max=1000'}
    );

    // Update Streams
    downloadProgress.add(0.0);

    // Open the file in write mode
    final ioSink = download.openWrite(mode: FileMode.write);

    // Track Downloaded Bytes
    int totalDownloaded = 0;

    // Start stream download while updating internal
    // BehaviorSubject for external access
    await for (var data in streamData) {
      if (canceled) {
        ioSink.close();
        downloadStatus.add(languageFor(appLanguageCode).labelCancelled);
        onDownloadCancelled(id);
        return null;
      }
      totalDownloaded += data.length;
      downloadProgress.add((totalDownloaded / streamToDownload.size));
      ioSink.add(data);
    }
    await ioSink.flush();
    await ioSink.close();
    downloadProgress.add(null);
    return download;
  }

  /// Copy the finished file to the user's video folder.
  Future<File?> copyDownload() async {
    try {
      final format = downloadFile.path.split('/').last.split('.').last;
      final path = AppSettings.videoDirectory.path;
      final result = await downloadFile.copy(
        '$path/${MediaUtils.removeToxicSymbols(downloadInfo.name)}.$format');
      await downloadFile.delete();
      return result;
    } catch (e) {
      if (kDebugMode) {
        print(e);
      }
    }
    return null;
  }

}
