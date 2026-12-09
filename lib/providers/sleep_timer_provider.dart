import 'dart:async';

import 'package:flutter/foundation.dart';

/// Countdown used to stop playback after a given amount of time, or after the
/// current video has finished. Handy when watching or listening right before
/// going to sleep.
class SleepTimerProvider extends ChangeNotifier {

  Timer? _timer;
  DateTime? _endsAt;
  VoidCallback? _onExpire;

  /// When true the timer waits for the current video to reach its end instead
  /// of counting down ("stop after this video").
  bool _stopAfterCurrent = false;

  /// Whether a sleep timer is currently running.
  bool get isActive => _endsAt != null || _stopAfterCurrent;

  /// Whether playback should stop once the current video finishes.
  bool get stopAfterCurrent => _stopAfterCurrent;

  /// The moment the timer will fire.
  DateTime? get endsAt => _endsAt;

  /// Whole minutes left until the timer fires, rounded up.
  int get remainingMinutes => (remaining.inSeconds / 60).ceil();

  /// Time left until the timer fires.
  Duration get remaining {
    final end = _endsAt;
    if (end == null) {
      return Duration.zero;
    }
    final left = end.difference(DateTime.now());
    return left.isNegative ? Duration.zero : left;
  }

  /// Starts (or restarts) the timer for [duration].
  /// [onExpire] is called when the timer reaches zero.
  void start(Duration duration, {VoidCallback? onExpire}) {
    _cancelInternal(notify: false);
    _onExpire = onExpire;
    _endsAt = DateTime.now().add(duration);
    _timer = Timer.periodic(const Duration(seconds: 1), (_) {
      if (remaining <= Duration.zero) {
        _fire();
      } else {
        notifyListeners();
      }
    });
    notifyListeners();
  }

  /// Stops playback once the current video reaches its end.
  /// [onExpire] is called when the video finishes.
  void startAfterCurrent({VoidCallback? onExpire}) {
    _cancelInternal(notify: false);
    _onExpire = onExpire;
    _stopAfterCurrent = true;
    notifyListeners();
  }

  /// Called by the player whenever the current video reaches its end.
  void notifyPlaybackCompleted() {
    if (_stopAfterCurrent) {
      _fire();
    }
  }

  /// Cancels the running timer, if any.
  void cancel() {
    _cancelInternal();
  }

  void _cancelInternal({bool notify = true}) {
    _timer?.cancel();
    _timer = null;
    _endsAt = null;
    _stopAfterCurrent = false;
    _onExpire = null;
    if (notify) {
      notifyListeners();
    }
  }

  void _fire() {
    final callback = _onExpire;
    _cancelInternal(notify: false);
    notifyListeners();
    callback?.call();
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

}
