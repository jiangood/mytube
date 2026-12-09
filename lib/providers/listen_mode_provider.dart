import 'dart:async';

import 'package:audio_service/audio_service.dart';
import 'package:flutter/foundation.dart';
import 'package:mytube/internal/global.dart';
import 'package:mytube/internal/playback_progress.dart';
import 'package:video_player/video_player.dart';
import 'package:wakelock_plus/wakelock_plus.dart';

/// Drives the "listen to video" (audio-only) mode shown by [ListenPlayerPage].
///
/// The video controller is paused when the mode starts and its audio is handed
/// over to the global [audioHandler], so playback keeps going with the screen
/// off or with the app in the background. Leaving the mode moves the position
/// back into the video player.
class ListenModeProvider extends ChangeNotifier {
  ListenModeProvider() {
    _playbackSubscription = audioHandler.playbackState.listen((state) {
      if (!_active) return;
      if (state.processingState == AudioProcessingState.completed) {
        _playing = false;
        _position = _duration;
        notifyListeners();
      }
    });
  }

  StreamSubscription<PlaybackState>? _playbackSubscription;
  Timer? _ticker;

  bool _disposed = false;

  bool _active = false;
  bool _playing = false;
  Duration _position = Duration.zero;
  Duration _duration = Duration.zero;
  double _speed = 1.0;
  String _title = '';
  String _uploader = '';
  String? _artUrl;
  String? _audioUrl;
  String? _videoKey;
  VideoPlayerController? _videoController;

  DateTime _lastProgressSave = DateTime.fromMillisecondsSinceEpoch(0);

  /// Whether the app is currently in audio-only listening mode.
  bool get isActive => _active;

  bool get isPlaying => _playing;
  Duration get position => _position;
  Duration get duration => _duration;
  double get speed => _speed;
  String get title => _title;
  String get uploader => _uploader;
  String? get artUrl => _artUrl;

  /// Starts listening to [audioUrl] from the position of [videoController].
  Future<void> enter({
    required VideoPlayerController videoController,
    required String audioUrl,
    required String title,
    required String uploader,
    required String? artUrl,
    required Duration duration,
    String? videoKey,
  }) async {
    if (_active) return;
    _videoController = videoController;
    _audioUrl = audioUrl;
    _videoKey = videoKey;
    _title = title;
    _uploader = uploader;
    _artUrl = artUrl;
    _duration = duration;
    _position = videoController.value.position;
    _speed = 1.0;
    _active = true;
    _playing = true;
    notifyListeners();

    await videoController.pause();
    // Listening is meant to work with the screen off.
    await WakelockPlus.disable();
    try {
      await _startFrom(_position);
    } catch (_) {
      // Restore the video when the audio stream cannot be opened.
      _active = false;
      _playing = false;
      _videoController = null;
      notifyListeners();
      await WakelockPlus.enable();
      try {
        await videoController.play();
      } catch (_) {}
      rethrow;
    }
    _startTicker();
  }

  /// Leaves listening mode and, when [resumeVideo] is true, hands playback
  /// back to the video player.
  Future<void> exit({bool resumeVideo = true}) async {
    if (!_active) return;
    if (_playing) {
      _position = _currentPosition();
    }
    _ticker?.cancel();
    _ticker = null;

    Duration position = _position;
    try {
      final data = await audioHandler.customAction('stopBackgroundPlayback');
      if (data is Map) {
        final positionMs = (data['positionMs'] as num?)?.toInt();
        final reported = Duration(milliseconds: positionMs ?? 0);
        // A stopped player reports 0: keep the position captured before stop.
        if (reported > Duration.zero || position == Duration.zero) {
          position = reported;
        }
      }
    } catch (_) {
      // The audio source may already be gone (for example after it finished).
    }

    _active = false;
    _playing = false;
    final videoController = _videoController;
    _videoController = null;
    _saveProgress(position);
    notifyListeners();

    if (resumeVideo && videoController != null) {
      try {
        if (videoController.value.isInitialized) {
          await WakelockPlus.enable();
          await videoController.seekTo(position);
          await videoController.play();
        }
      } catch (_) {
        // The video player may have been dismissed while listening.
      }
    }
  }

  Future<void> togglePlayPause() async {
    if (!_active) return;
    if (_playing) {
      await audioHandler.pause();
      _playing = false;
      notifyListeners();
      return;
    }

    var start = _position;
    if (_duration > Duration.zero &&
        start >= _duration - const Duration(seconds: 1)) {
      start = Duration.zero;
    }
    final state = audioHandler.playbackState.value.processingState;
    try {
      if (state == AudioProcessingState.idle ||
          state == AudioProcessingState.completed) {
        await _startFrom(start);
      } else {
        if (start != _position) {
          await audioHandler.seek(start);
        }
        await audioHandler.play();
      }
    } catch (_) {
      return;
    }
    _position = start;
    _playing = true;
    _startTicker();
    notifyListeners();
  }

  Future<void> seek(Duration position) async {
    if (!_active) return;
    final clamped = _clamp(position);
    _position = clamped;
    notifyListeners();
    try {
      if (audioHandler.playbackState.value.processingState !=
          AudioProcessingState.idle) {
        await audioHandler.seek(clamped);
      }
    } catch (_) {
      // Ready to seek once playback starts again.
    }
  }

  Future<void> skipBy(Duration offset) => seek(_position + offset);

  Future<void> setSpeed(double speed) async {
    if (!_active) return;
    _speed = speed;
    try {
      await audioHandler.setSpeed(speed);
    } catch (_) {}
    notifyListeners();
  }

  /// Stops playback from the sleep timer without losing the current position.
  Future<void> stopForSleepTimer() async {
    if (!_active) return;
    final state = audioHandler.playbackState.value.processingState;
    if (audioHandler.playing || state == AudioProcessingState.ready) {
      _position = _currentPosition();
    }
    _ticker?.cancel();
    _ticker = null;
    if (state != AudioProcessingState.idle) {
      try {
        await audioHandler.customAction('stopBackgroundPlayback');
      } catch (_) {}
    }
    _playing = false;
    _saveProgress(_position);
    notifyListeners();
  }

  Future<void> _startFrom(Duration position) async {
    final audioUrl = _audioUrl;
    if (audioUrl == null) return;
    await audioHandler.customAction('initBackgroundPlayback', {
      'positionMs': position.inMilliseconds,
      'audioUrl': audioUrl,
      'title': _title,
      'artist': _uploader,
      'duration': _duration.inSeconds,
      'artUrl': _artUrl,
    });
    if (_speed != 1.0) {
      await audioHandler.setSpeed(_speed);
    }
  }

  void _startTicker() {
    _ticker?.cancel();
    _ticker = Timer.periodic(const Duration(milliseconds: 500), (_) {
      if (!_active) return;
      final state = audioHandler.playbackState.value.processingState;
      _playing = audioHandler.playing;
      if (state != AudioProcessingState.idle) {
        _position = _currentPosition();
        final now = DateTime.now();
        if (now.difference(_lastProgressSave) >= const Duration(seconds: 5)) {
          _lastProgressSave = now;
          _saveProgress(_position);
        }
      }
      notifyListeners();
    });
  }

  void _saveProgress(Duration position) {
    final key = _videoKey;
    if (key == null || position <= Duration.zero) return;
    PlaybackProgress.save(key, position, duration: _duration);
  }

  Duration _currentPosition() {
    if (!_active) return _position;
    try {
      return _clamp(audioHandler.position);
    } catch (_) {
      return _position;
    }
  }

  Duration _clamp(Duration position) {
    if (position < Duration.zero) {
      return Duration.zero;
    }
    if (_duration > Duration.zero && position > _duration) {
      return _duration;
    }
    return position;
  }

  @override
  void notifyListeners() {
    if (_disposed) return;
    super.notifyListeners();
  }

  @override
  void dispose() {
    _disposed = true;
    _ticker?.cancel();
    _playbackSubscription?.cancel();
    super.dispose();
  }
}
