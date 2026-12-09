import 'package:audio_service/audio_service.dart';
import 'package:just_audio/just_audio.dart';
import 'package:mytube/internal/global.dart';
import 'package:mytube/languages/languages.dart';

/// Audio handler used for background listening and the "listen to video"
/// (audio-only) mode.
///
/// The in-app video player pauses when the app goes to the background or when
/// the user enters the listening mode, so the current video's audio stream is
/// handed over to this handler. When the app comes back to the foreground the
/// position is returned to the video player.
class StAudioHandler extends BaseAudioHandler with SeekHandler {

  /// How far the notification's rewind/fast-forward buttons jump.
  static const Duration skipInterval = Duration(seconds: 15);

  StAudioHandler() {
    _player.playbackEventStream.listen((event) {
      playbackState.add(playbackState.value.copyWith(
        controls: [
          MediaControl.rewind,
          if (_player.playing) MediaControl.pause else MediaControl.play,
          MediaControl.fastForward,
          MediaControl.stop,
        ],
        systemActions: const {
          MediaAction.seek,
          MediaAction.seekBackward,
          MediaAction.seekForward,
          MediaAction.rewind,
          MediaAction.fastForward,
        },
        processingState: const {
          ProcessingState.idle: AudioProcessingState.idle,
          ProcessingState.loading: AudioProcessingState.loading,
          ProcessingState.buffering: AudioProcessingState.buffering,
          ProcessingState.ready: AudioProcessingState.ready,
          ProcessingState.completed: AudioProcessingState.completed,
        }[_player.processingState]!,
        playing: _player.playing,
        updatePosition: _player.position,
        bufferedPosition: _player.bufferedPosition,
        speed: _player.speed,
      ));
    });
    _player.processingStateStream.listen((event) {
      if (event == ProcessingState.completed) {
        stop();
        onPlaybackCompleted?.call();
      }
    });
  }

  late final AudioPlayer _player = AudioPlayer();

  bool backgroundPlaybackEnabled = false;

  /// Called when the background audio reaches its end, so the player can
  /// finish the sleep timer's "stop after this video" mode.
  void Function()? onPlaybackCompleted;

  // Current playback state, used by the listening mode UI.
  Duration get position => _player.position;

  Duration get duration =>
      _player.duration ?? mediaItem.value?.duration ?? Duration.zero;

  bool get playing => _player.playing;

  double get speed => _player.speed;

  @override
  Future<void> play() => _player.play();

  @override
  Future<void> pause() => _player.pause();

  @override
  Future<void> stop() async {
    backgroundPlaybackEnabled = false;
    mediaItem.add(null);
    await _player.stop();
    return super.stop();
  }

  @override
  Future<void> seek(Duration position) => _player.seek(_clamp(position));

  @override
  Future<void> setSpeed(double speed) => _player.setSpeed(speed);

  // Lock screen / notification skip buttons.
  @override
  Future<void> rewind() => seek(_player.position - skipInterval);

  @override
  Future<void> fastForward() => seek(_player.position + skipInterval);

  Duration _clamp(Duration position) {
    if (position < Duration.zero) {
      return Duration.zero;
    }
    final total = _player.duration;
    if (total != null && position > total) {
      return total;
    }
    return position;
  }

  @override
  Future<dynamic> customAction(String name, [Map<String, dynamic>? extras]) async {
    if (name == 'initBackgroundPlayback') {
      final positionMs = (extras!['positionMs'] as num?)?.toInt();
      final position = positionMs != null
        ? Duration(milliseconds: positionMs)
        : Duration(seconds: (extras['position'] as num?)?.toInt() ?? 0);
      final audioUrl = extras['audioUrl'] as String;
      final item = MediaItem(
        id: audioUrl,
        title: extras['title'] as String? ?? languageFor(appLanguageCode).labelVideo,
        artist: extras['artist'] as String?,
        duration: Duration(
          seconds: (extras['duration'] as num?)?.toInt() ?? 0),
        artUri: extras['artUrl'] != null
          ? Uri.tryParse(extras['artUrl'] as String)
          : null,
      );
      await stop();
      backgroundPlaybackEnabled = true;
      await _player.setAudioSource(
        AudioSource.uri(Uri.parse(audioUrl), tag: item),
        initialPosition: position,
        preload: false,
      );
      await _player.setSpeed(1.0);
      mediaItem.add(item);
      play();
    }
    if (name == 'stopBackgroundPlayback') {
      final positionMs = _player.position.inMilliseconds;
      await stop();
      return {
        'position': positionMs ~/ 1000,
        'positionMs': positionMs,
      };
    }
    return null;
  }

}
