import 'dart:convert';

import 'package:songtube/internal/global.dart';

/// Stores the last playback position of a video so the user can resume where
/// they left off, even after restarting the app.
class PlaybackProgress {

  // Minimum position worth remembering (avoids resuming a few seconds in)
  static const Duration _minPosition = Duration(seconds: 5);

  // Positions this close to the end are discarded
  static const Duration _endThreshold = Duration(seconds: 5);

  static String _key(String videoKey) {
    return 'playback_position_${base64Url.encode(utf8.encode(videoKey))}';
  }

  /// Returns the saved position for [videoKey], or null if there is none.
  static Duration? position(String videoKey) {
    final milliseconds = sharedPreferences.getInt(_key(videoKey));
    if (milliseconds == null || milliseconds <= 0) {
      return null;
    }
    return Duration(milliseconds: milliseconds);
  }

  /// Saves [position] for [videoKey].
  static Future<void> save(String videoKey, Duration position, {Duration? duration}) async {
    if (position < _minPosition) {
      return;
    }
    // Clear the stored position when the video is basically finished, so the
    // next playback starts from the beginning.
    if (duration != null && duration > Duration.zero &&
        position >= duration - _endThreshold) {
      await clear(videoKey);
      return;
    }
    await sharedPreferences.setInt(_key(videoKey), position.inMilliseconds);
  }

  /// Removes any saved position for [videoKey].
  static Future<void> clear(String videoKey) async {
    await sharedPreferences.remove(_key(videoKey));
  }

}
