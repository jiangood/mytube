import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:permission_handler/permission_handler.dart';
import 'package:songtube/internal/global.dart';
import 'package:songtube/internal/models/download/download_info.dart';
import 'package:songtube/internal/models/download/download_item.dart';
import 'package:songtube/internal/models/video_download.dart';
import 'package:songtube/providers/app_settings.dart';

class DownloadProvider extends ChangeNotifier {

  DownloadProvider() {
    fetchDownloads().then((value) {
      downloadedVideos = value;
      notifyListeners();
    });
  }

  // Queued/Cancelled Downloads
  List<DownloadItem> queue = [];
  List<DownloadItem> canceled = [];

  // Downloaded Videos
  List<VideoDownload> downloadedVideos = [];

  // Max simultaneous downloads
  int maxSimultaneousDownloads = AppSettings.maxSimultaneousDownloads;

  // Handle Single Video Download
  Future<void> handleDownloadItem({required DownloadInfo info}) async {
    // Downloads are written through the MediaStore on Android 10 and above,
    // so only older versions need a runtime storage permission.
    if (androidSdk < 30) {
      await Permission.storage.request();
    }
    queue.add(await DownloadItem.buildData(info: info)
      ..onDownloadCancelled = (id) {
        moveToCancelled(id);
      }
      ..onDownloadCompleted = (id, download) {
        handleNewDownload(download: download);
        final index = queue.indexWhere((element) => element.id == id);
        queue.removeAt(index);
        notifyListeners();
        checkQueue();
      });
    checkQueue();
  }

  void checkQueue() {
    // Update simultaneous downloads size
    maxSimultaneousDownloads = AppSettings.maxSimultaneousDownloads;
    if (queue.isEmpty) return;
    final maxDownloads = queue.length <= maxSimultaneousDownloads
      ? queue.length : maxSimultaneousDownloads;
    for (int i = 0; i < maxDownloads; i++) {
      if (queue[i].downloadStatus.value == 'queued') {
        queue[i].initDownload();
      }
    }
    notifyListeners();
  }

  void moveToCancelled(String id) {
    int index = queue.indexWhere((element) => element.id == id);
    canceled.add(queue[index]);
    queue.removeAt(index);
    notifyListeners();
    checkQueue();
  }

  void retryDownload(String id) {
    final index = canceled.indexWhere((element) => element.id == id);
    canceled[index].resetStreams();
    queue.add(canceled[index]);
    canceled.removeAt(index);
    notifyListeners();
    checkQueue();
  }

  void cancelDownload(String id) async {
    final index = queue.indexWhere((element) => element.id == id);
    queue[index].canceled = true;
    canceled.add(queue[index]);
    queue.removeAt(index);
    notifyListeners();
    checkQueue();
  }

  void handleNewDownload({required VideoDownload download}) {
    // Update downloaded videos list
    downloadedVideos.add(download);
    // Save video into sharedPreferences
    saveDownload(download);
  }

  // Fetch Downloaded Videos
  Future<List<VideoDownload>> fetchDownloads() async {
    final json = sharedPreferences.getString('user-downloads');
    if (json == null) {
      return [];
    } else {
      final List<VideoDownload> downloadList = [];
      final List<dynamic> mapList = jsonDecode(json);
      for (final element in mapList) {
        final item = VideoDownload.fromMap(element);
        if (item.isVideoFile && await File(item.id).exists()) {
          downloadList.add(item);
        }
      }
      saveDownloads(downloadList);
      return downloadList;
    }
  }

  // Save video to downloads
  Future<void> saveDownload(VideoDownload download) async {
    final json = sharedPreferences.getString('user-downloads');
    final map = download.toMap();
    if (json == null) {
      List<dynamic> mapList = [map];
      sharedPreferences.setString('user-downloads', jsonEncode(mapList));
    } else {
      final List<dynamic> mapList = jsonDecode(json);
      mapList.add(map);
      await sharedPreferences.setString('user-downloads', jsonEncode(mapList));
    }
  }

  // Save list of videos to downloads
  Future<void> saveDownloads(List<VideoDownload> videos) async {
    final mapList = List.generate(videos.length, (index) {
      return videos[index].toMap();
    });
    final json = jsonEncode(mapList);
    await sharedPreferences.setString('user-downloads', json);
  }

  // Delete a Download
  Future<void> deleteDownload(VideoDownload item) async {
    try {
      await File(item.id).delete();
      downloadedVideos.removeWhere((element) => element.id == item.id);
      await saveDownloads(downloadedVideos);
      notifyListeners();
    } catch (e) {
      if (kDebugMode) {
        print(e.toString());
      }
    }
  }

}
