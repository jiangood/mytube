import 'dart:async';

import 'package:flutter/foundation.dart';

/// Simple countdown that is used to stop playback after a given amount of time,
/// handy when listening right before going to sleep.
class SleepTimerProvider extends ChangeNotifier {

  Timer? _timer;
  DateTime? _endsAt;
  VoidCallback? _onExpire;

  /// Whether a sleep timer is currently running.
  bool get isActive => _endsAt != null;

  /// The moment the timer will fire.
  DateTime? get endsAt => _endsAt;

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

  /// Cancels the running timer, if any.
  void cancel() {
    _cancelInternal();
  }

  void _cancelInternal({bool notify = true}) {
    _timer?.cancel();
    _timer = null;
    _endsAt = null;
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
