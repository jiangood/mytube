import 'dart:async';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

/// Bridges the Dart side with Android's picture-in-picture window
/// ("浮窗播放").
///
/// Mainstream video apps keep the video playing in a small floating window
/// when the user leaves the app. The native side owns the window itself; this
/// service exposes it to Flutter, reports when the window opens or closes (so
/// the interface can show the video alone) and forwards the play/pause action
/// drawn in the window.
class PictureInPictureService {
  PictureInPictureService._();

  static final PictureInPictureService instance = PictureInPictureService._();

  static const MethodChannel _channel = MethodChannel('mytube/pip');
  static const EventChannel _events = EventChannel('mytube/pip_events');

  bool _initialized = false;
  bool _supported = false;

  /// Whether the device supports picture-in-picture at all.
  bool get isSupported => _supported;

  /// Emits `true` while the app is displayed in a picture-in-picture window.
  final ValueNotifier<bool> isInPipMode = ValueNotifier<bool>(false);

  /// Actions requested from the picture-in-picture window.
  final StreamController<String> _actions = StreamController<String>.broadcast();
  Stream<String> get actions => _actions.stream;

  double _aspectRatio = 16 / 9;
  bool _playing = false;
  bool _autoEnter = true;

  /// Prepares the channels with the native side. Safe to call more than once.
  Future<void> initialize() async {
    if (_initialized) return;
    _initialized = true;
    if (!Platform.isAndroid) return;
    try {
      _supported = await _channel.invokeMethod<bool>('isSupported') ?? false;
      if (!_supported) return;
      _events.receiveBroadcastStream().listen(_handleEvent, onError: (Object _) {});
    } on MissingPluginException {
      _supported = false;
    } catch (_) {
      _supported = false;
    }
  }

  void _handleEvent(dynamic event) {
    if (event is! Map) return;
    switch (event['event']) {
      case 'pipChanged':
        final inPip = event['isInPip'] == true;
        if (isInPipMode.value != inPip) {
          isInPipMode.value = inPip;
          if (inPip) {
            // Keep the native parameters current while the window is open.
            _pushState();
          }
        }
        break;
      case 'action':
        final action = event['action'];
        if (action is String && !_actions.isClosed) {
          _actions.add(action);
        }
        break;
    }
  }

  /// Opens the picture-in-picture window with the current video.
  Future<bool> enter({double aspectRatio = 16 / 9}) async {
    if (!_supported) return false;
    _aspectRatio = aspectRatio;
    try {
      return await _channel.invokeMethod<bool>('enterPip', {
        'aspectRatio': aspectRatio,
      }) ?? false;
    } catch (_) {
      return false;
    }
  }

  /// Keeps the native window in sync with playback so the automatic entry
  /// and the play/pause action behave correctly.
  Future<void> updatePlaybackState({
    required bool playing,
    required bool autoEnter,
    double? aspectRatio,
  }) async {
    if (!_supported) return;
    _playing = playing;
    _autoEnter = autoEnter;
    if (aspectRatio != null && aspectRatio > 0) {
      _aspectRatio = aspectRatio;
    }
    await _pushState();
  }

  /// Refreshes the automatic entry preference without touching playback.
  Future<void> updateAutoEnter(bool autoEnter) async {
    if (!_supported) return;
    _autoEnter = autoEnter;
    await _pushState();
  }

  /// Asks the native side whether the app is currently in the floating
  /// window. Unlike [isInPipMode] this accounts for a transition that has
  /// started but not completed yet.
  Future<bool> checkIsInPipMode() async {
    if (!_supported) return false;
    try {
      return await _channel.invokeMethod<bool>('isInPipMode') ?? false;
    } catch (_) {
      return isInPipMode.value;
    }
  }

  Future<void> _pushState() async {
    try {
      await _channel.invokeMethod<void>('setPipState', {
        'playing': _playing,
        'autoEnter': _autoEnter,
        'aspectRatio': _aspectRatio,
      });
    } catch (_) {
      // The activity may be gone (for example while it is being destroyed).
    }
  }

  @visibleForTesting
  void resetForTesting() {
    _initialized = false;
    _supported = false;
    isInPipMode.value = false;
  }
}
