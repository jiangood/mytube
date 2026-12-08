import 'dart:convert';

import 'package:newpipeextractor_dart/newpipeextractor_dart.dart';
import 'package:songtube/internal/global.dart';

class CacheUtils {

  // -------------------------
  // Cached Watch History
  // -------------------------
  static List<StreamInfoItem> get watchHistory {
    String? json = sharedPreferences.getString('watchHistory');
    if (json == null) return [];
    var map = jsonDecode(json);
    List<StreamInfoItem> history = [];
    if (map.isNotEmpty) {
      map.forEach((element) {
        history.add(StreamInfoItem.fromMap(element));
      });
    }
    return history;
  }
  static set watchHistory(List<StreamInfoItem> history) {
    List<Map<dynamic, dynamic>> map =
      history.map((e) => e.toMap()).toList();
    sharedPreferences.setString('watchHistory', jsonEncode(map));
  }

}
