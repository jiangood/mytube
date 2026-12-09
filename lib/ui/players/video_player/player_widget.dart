import 'dart:async';

import 'package:eva_icons_flutter/eva_icons_flutter.dart';
import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:image_fade/image_fade.dart';
import 'package:newpipeextractor_dart/newpipeextractor_dart.dart';
import 'package:provider/provider.dart';
import 'package:rxdart/rxdart.dart';
import 'package:screen_brightness/screen_brightness.dart';
import 'package:mytube/internal/global.dart';
import 'package:mytube/internal/models/audio_track.dart';
import 'package:mytube/internal/models/content_wrapper.dart';
import 'package:mytube/internal/models/playback_quality.dart';
import 'package:mytube/internal/playback_progress.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/main.dart';
import 'package:mytube/providers/app_settings.dart';
import 'package:mytube/providers/content_provider.dart';
import 'package:mytube/providers/listen_mode_provider.dart';
import 'package:mytube/providers/sleep_timer_provider.dart';
import 'package:mytube/providers/ui_provider.dart';
import 'package:mytube/services/picture_in_picture.dart';
import 'package:mytube/ui/animations/animated_text.dart';
import 'package:mytube/ui/components/shimmer_container.dart';
import 'package:mytube/ui/players/listen_player.dart';
import 'package:mytube/ui/players/video_player/pages/quality_selection.dart';
import 'package:mytube/ui/players/video_player/player_ui/play_pause_button.dart';
import 'package:mytube/ui/players/video_player/player_ui/player_app_bar.dart';
import 'package:mytube/ui/players/video_player/player_ui/player_progress_bar.dart';
import 'package:mytube/ui/sheets/snack_bar.dart';
import 'package:mytube/ui/text_styles.dart';
import 'package:mytube/ui/ui_utils.dart';
import 'package:video_player/video_player.dart';
import 'package:volume_controller/volume_controller.dart';
import 'package:wakelock_plus/wakelock_plus.dart';
import 'package:mytube/internal/media_utils.dart';

class VideoPlayerWidget extends StatefulWidget {
  const VideoPlayerWidget({
    required this.content,
    required this.onAspectRatioUpdate,
    required this.onFullscreen,
    required this.onOpenChapters,
    super.key});
  final ContentWrapper content;
  final Function(double) onAspectRatioUpdate;
  final Function() onFullscreen;
  final Function() onOpenChapters;
  @override
  State<VideoPlayerWidget> createState() => VideoPlayerWidgetState();
}

class VideoPlayerWidgetState extends State<VideoPlayerWidget> {

  VideoPlayerController? controller;
  // Player Variables (width is set automatically)
  bool finishedPlaying = false;
  bool isPlaying = false;
  bool hideControls = true;
  bool videoEnded = false;
  bool buffering = true;
  bool isSeeking = false;
  bool showVolumeUI     = false;
  bool showBrightnessUI = false;
  String? currentVolumePercentage;
  String? currentBrightnessPercentage;
  VideoPlaybackQuality? currentQuality;
  // Audio track picked by the user for the current video (null = automatic)
  AudioOnlyStream? selectedAudio;
  bool lockPlayer = true;
  bool interfaceLocked = false;

  // Guards against pushing two listening screens at once
  bool _openingListenMode = false;

  // Picture-in-picture actions requested from the floating window
  StreamSubscription<String>? _pipActionSubscription;

  // Reverse and Forward Animation
  bool showReverse = false;
  bool showForward = false;

  Timer? overlayDismissTimer;

  YoutubeVideo? _youtubeVideo;
  YoutubeVideo? get youtubeVideo => _youtubeVideo;
  set youtubeVideo(YoutubeVideo? video) {
    if (video == null) {
      _youtubeVideo = null;
      finishedPlaying = false;
      showAutoplay = false;
      controller?.removeListener(() { });
      controller?.dispose().then((value) {
        setState(() {
          controller = null;
        });
      });
    } else {
      if (youtubeVideo != video) {
        // Persist where the previous video was left before swapping it out
        _saveProgress();
        _youtubeVideo = video;
        finishedPlaying = false;
        currentQuality = null;
        selectedAudio = null;
        loadVideo();
      }
    }
  }

  // Key used to store/restore the playback position of the current video
  String? _videoKey;

  // Throttle for writing the playback position to disk
  DateTime _lastProgressSave = DateTime.fromMillisecondsSinceEpoch(0);

  String? _currentVideoKey() => widget.content.videoDetails?.videoInfo.url;

  void _saveProgress() {
    final key = _videoKey;
    final player = controller;
    if (key == null || player == null || !player.value.isInitialized) {
      return;
    }
    final position = player.value.position;
    final duration = player.value.duration;
    if (position.inMilliseconds <= 0) {
      return;
    }
    PlaybackProgress.save(key, position, duration: duration);
  }

  Duration? get currentPosition => controller?.value.position;

  void handleSeek(Duration position) {
    Future.delayed(const Duration(seconds: 1), () {
      finishedPlaying = false;
    });
    controller?.seekTo(position);
  }

  // Called when the sleep timer reaches zero: stop playback without touching
  // the saved playback position.
  void _onSleepTimerExpire() {
    controller?.pause();
    if (!mounted) {
      audioHandler.customAction('stopBackgroundPlayback');
      return;
    }
    final listenMode = Provider.of<ListenModeProvider>(context, listen: false);
    if (listenMode.isActive) {
      // Keep the listening position so leaving the mode resumes from here.
      listenMode.stopForSleepTimer();
    } else {
      audioHandler.customAction('stopBackgroundPlayback');
    }
    setState(() => isPlaying = false);
  }

  // Hand the current video's audio over to the audio-only listening mode.
  Future<void> _enterListenMode() async {
    if (_openingListenMode) return;
    final details = widget.content.videoDetails;
    final player = controller;
    if (details == null || player == null || !player.value.isInitialized) {
      return;
    }
    final audioUrl = selectedAudio?.url
      ?? currentQuality?.audioUrl
      ?? details.audioWithBestAacQualityForLanguage(preferredAudioLanguage)?.url;
    if (audioUrl == null) {
      _showListenError();
      return;
    }
    _openingListenMode = true;
    final listenMode = Provider.of<ListenModeProvider>(context, listen: false);
    try {
      await listenMode.enter(
        videoController: player,
        audioUrl: audioUrl,
        title: details.videoInfo.name ?? '',
        uploader: details.videoInfo.uploaderName ?? '',
        artUrl: details.videoInfo.thumbnails.highestResOrNull,
        duration: player.value.duration,
        videoKey: details.videoInfo.url,
      );
      if (!mounted) {
        listenMode.exit(resumeVideo: false);
        return;
      }
      await Navigator.of(context, rootNavigator: true).push(
        PageRouteBuilder(
          opaque: true,
          transitionDuration: const Duration(milliseconds: 320),
          reverseTransitionDuration: const Duration(milliseconds: 260),
          pageBuilder: (context, animation, secondaryAnimation) => ListenPlayerPage(
            onSleepTimerExpire: _onSleepTimerExpire,
          ),
          transitionsBuilder: (context, animation, secondaryAnimation, child) {
            final curved = CurvedAnimation(
              parent: animation,
              curve: Curves.easeOutCubic,
            );
            return FadeTransition(
              opacity: curved,
              child: SlideTransition(
                position: Tween<Offset>(
                  begin: const Offset(0, 0.06),
                  end: Offset.zero,
                ).animate(curved),
                child: child,
              ),
            );
          },
        ),
      );
    } catch (_) {
      _showListenError();
    } finally {
      _openingListenMode = false;
    }
  }

  void _showListenError() {
    if (!mounted) return;
    showSnackbar(customSnackBar: CustomSnackBar(
      icon: Icons.headphones_rounded,
      title: Languages.of(context)!.labelListenToVideoError,
    ));
  }

  // Called when the background audio finishes while the app is minimized.
  void _onBackgroundPlaybackCompleted() {
    if (_sleepTimer?.stopAfterCurrent ?? false) {
      _sleepTimer?.notifyPlaybackCompleted();
    }
  }

  late final void Function() _backgroundPlaybackCompletedListener =
    _onBackgroundPlaybackCompleted;

  // ignore: close_sinks
  final BehaviorSubject<double> _dragPositionSubject =
    BehaviorSubject.seeded(0);

  // UI
  bool _showControls   = true;
  bool get showControls {
    return _showControls;
  }
  set showControls(bool value) {
    setState(() {
      _showControls = value;
    });
  }
  bool _showBackdrop   = true;
  bool get showBackdrop {
    return _showBackdrop;
  }
  set showBackdrop(bool value) {
    setState(() {
      _showBackdrop = value;
    });
  }

  void showControlsHandler() {
    if (!showControls) {
      setState(() {
        showControls = true;
        showBackdrop = true;
      });
      if ((controller?.value.isPlaying ?? false) && !interfaceLocked) {
        Future.delayed(const Duration(seconds: 5), () {
          if (interfaceLocked) {
            return;
          }
          if (!(controller?.value.isPlaying ?? true)) {
            return;
          }
          if (mounted && showControls == true && !isSeeking) {
            setState(() {
              showControls = false;
              showBackdrop = false;
            });
          }
        });
      }
    } else {
      setState(() {
        showControls = false;
        showBackdrop = false;
      });
    }
  }

  Future<void> handleVolumeGesture(double primaryDelta) async {
    double sensitivity = 1 / 15;
    bool isDraggingUp = primaryDelta < 0;

    double currentVolume = await VolumeController.instance.getVolume();

    // volume is maximum or minimum
    if ((currentVolume >= 1 && isDraggingUp) ||
        (currentVolume <= 0 && !isDraggingUp) ||
        primaryDelta == 0) {
      setState(() {
        showControls = false;
        showVolumeUI = true;
        showBackdrop = true;
        showBrightnessUI = false;
      });
      return;
    }

    double newVolume = isDraggingUp
        ? currentVolume + sensitivity
        : currentVolume - sensitivity;
    currentVolumePercentage = "${(newVolume * 100).round()}";
    VolumeController.instance.setVolume(newVolume);

    if (showVolumeUI) {
      setState(() {});
    } else {
      setState(() {
        showControls     = false;
        showVolumeUI     = true;
        showBackdrop     = true;
        showBrightnessUI = false;
      });
    }

    rescheduleOverlayHideTimer();
  }

  void handleBrightnessGesture(double primaryDelta) async {
    double sensitivity = 0.01;
    bool isDraggingUp = primaryDelta < 0;

    double currentBrightness = await ScreenBrightness.instance.application;

    // brightness is maximum or minimum
    if ((currentBrightness >= 0.99 && isDraggingUp) ||
        (currentBrightness <= 0.01 && !isDraggingUp) ||
        primaryDelta == 0) {
      setState(() {
        showControls = false;
        showVolumeUI = false;
        showBackdrop = true;
        showBrightnessUI = true;
      });
      return;
    }

    double newBrightness = isDraggingUp
        ? currentBrightness + sensitivity
        : currentBrightness - sensitivity;
    currentBrightnessPercentage = "${(newBrightness * 100).round()}";
    ScreenBrightness.instance.setApplicationScreenBrightness(newBrightness);

    if (showBrightnessUI) {
      setState(() {});
    } else {
      setState(() {
        showControls = false;
        showVolumeUI = false;
        showBackdrop = true;
        showBrightnessUI = true;
      });
    }

    rescheduleOverlayHideTimer();
  }

  void rescheduleOverlayHideTimer() {
    overlayDismissTimer?.cancel();
    overlayDismissTimer = Timer(const Duration(seconds: 3), () {
      if (mounted) {
        setState(() {
          showControls = false;
          showVolumeUI = false;
          showBackdrop = false;
          showBrightnessUI = false;
        });
      }
    });
  }

  @override
  void didUpdateWidget(covariant VideoPlayerWidget oldWidget) {
    youtubeVideo = widget.content.videoDetails;
    super.didUpdateWidget(oldWidget);
  }

  SleepTimerProvider? _sleepTimer;

  @override
  void initState() {
    WakelockPlus.enable();
    // volume_controller 3.x moved showSystemUI from a setVolume() argument to an
    // instance field, and it defaults to true. We draw our own volume overlay.
    VolumeController.instance.showSystemUI = false;
    audioHandler.onPlaybackCompleted = _backgroundPlaybackCompletedListener;
    _pipActionSubscription =
      PictureInPictureService.instance.actions.listen(_onPictureInPictureAction);
    _updatePictureInPictureState();
    super.initState();
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _sleepTimer = Provider.of<SleepTimerProvider>(context, listen: false);
    _updatePictureInPictureState();
  }

  // Keep the floating window in sync with playback so leaving the app opens it
  // automatically and the play/pause action shows the right icon.
  void _updatePictureInPictureState() {
    final service = PictureInPictureService.instance;
    if (!service.isSupported) return;
    service.updatePlaybackState(
      playing: controller?.value.isPlaying ?? false,
      autoEnter: AppSettings.enableAutoPictureInPictureMode,
      aspectRatio: controller?.value.aspectRatio ?? 16 / 9,
    );
  }

  void _onPictureInPictureAction(String action) {
    if (action == 'togglePlayback') {
      _togglePlaybackFromPictureInPicture();
    }
  }

  Future<void> _togglePlaybackFromPictureInPicture() async {
    final player = controller;
    if (player == null || !player.value.isInitialized) return;
    if (player.value.isPlaying) {
      await player.pause();
    } else {
      await player.play();
    }
    if (mounted) {
      setState(() => isPlaying = player.value.isPlaying);
    }
    _updatePictureInPictureState();
  }

  Future<void> _enterPictureInPicture() async {
    final service = PictureInPictureService.instance;
    if (!service.isSupported) return;
    _updatePictureInPictureState();
    await service.enter(aspectRatio: controller?.value.aspectRatio ?? 16 / 9);
  }

  // Every quality the player can start on, sorted from highest to lowest
  // resolution. Video only streams take priority since they reach 720p and
  // above and are paired with the best audio available, muxed streams only
  // fill in the resolutions those don't provide
  List<VideoPlaybackQuality> get _playableQualities {
    final qualities = <String, VideoPlaybackQuality>{};
    for (final quality in [...?widget.content.videoOnlyOptions, ...?widget.content.videoOptions]) {
      if (quality.videoUrl == null) continue;
      qualities.putIfAbsent(quality.resolution, () => quality);
    }
    return qualities.values.toList()
      ..sort((a, b) => (int.tryParse(b.resolution) ?? 0).compareTo(int.tryParse(a.resolution) ?? 0));
  }

  // Quality to start playback on, the closest one at or below the last quality
  // used by the user (720p when there's no preference stored yet)
  VideoPlaybackQuality _defaultQuality() {
    final options = widget.content.videoOptions!;
    final qualities = _playableQualities;
    if (qualities.isEmpty) {
      return options.last;
    }
    final preferred = int.tryParse(AppSettings.lastVideoQuality) ?? 720;
    return qualities.firstWhere((element) => (int.tryParse(element.resolution) ?? 0) <= preferred,
      orElse: () => qualities.last);
  }

  void loadVideo({Duration? position}) async {
    Future.delayed(const Duration(seconds: 2), () {
      setState(() => hideControls = true);
    });
    finishedPlaying = false;
    showAutoplay = false;
    lockPlayer = true;
    if (controller != null) {
      controller!.removeListener(() { });
    }
    // Remember which video we are playing and where to resume from
    _videoKey = _currentVideoKey();
    Duration? resumePosition = position;
    if (resumePosition == null && _videoKey != null) {
      resumePosition = PlaybackProgress.position(_videoKey!);
    }
    // Choose video quality
    currentQuality ??= _defaultQuality();
    setState(() {});
    controller = VideoPlayerController.network(
      videoDataSource: currentQuality!.videoUrl,
      audioDataSource: currentQuality!.audioUrl
    );
    _updatePictureInPictureState();
    controller?.initialize().then((_) async {
      if (resumePosition != null) {
        await controller?.seekTo(resumePosition);
      }
      await controller?.play();
      lockPlayer = false;
      setState(() {isPlaying = true; buffering = false;});
      setState(() { showControls = false; showBackdrop = false; });
      widget.onAspectRatioUpdate(controller?.value.aspectRatio ?? 16/9);
      _updatePictureInPictureState();
    });
    controller?.addListener(() {
      // Playing Chjeck
      if (controller?.value.isPlaying != isPlaying) {
        setState(() {
          isPlaying = controller?.value.isPlaying ?? false;
        });
        _updatePictureInPictureState();
      }
      // Buffering Checks
      if ((controller?.value.isBuffering ?? false) && buffering == false) {
        setState(() => buffering = true);
      }
      if (!(controller?.value.isBuffering ?? false) && buffering == true) {
        setState(() => buffering = false);
      }
      // Persist playback position every few seconds so we can resume later
      if (controller?.value.isPlaying ?? false) {
        final now = DateTime.now();
        if (now.difference(_lastProgressSave) >= const Duration(seconds: 5)) {
          _lastProgressSave = now;
          _saveProgress();
        }
      }
      // AutoPlay Logic
      if (!lockPlayer) {
        final autoplayCondition = controller != null && controller?.value.position.inSeconds == controller?.value.duration.inSeconds;
        if (autoplayCondition) {
          if (!finishedPlaying) {
            finishedPlaying = true;
            controller?.pause();
            // "Stop after this video" ends playback here instead of
            // suggesting the next video.
            if (_sleepTimer?.stopAfterCurrent ?? false) {
              _sleepTimer?.notifyPlaybackCompleted();
              return;
            }
            setState(() {
              showAutoplay = true;
            });
            runAutoplay();
          }
        }
      }

    });
  }

  // Autoplay Details
  bool showAutoplay = false;
  int autoplayDelay = 10;
  int autoplayCurrent = 10;

  // Autoplay Logic
  void runAutoplay() {
    Timer.periodic(const Duration(seconds: 1), (timer) {
      if (showAutoplay == false) {
        timer.cancel();
        autoplayCurrent = autoplayDelay;
        return;
      }
      setState(() {
        autoplayCurrent -= 1;
      });
      if (autoplayCurrent == 0) {
        timer.cancel();
        autoplayCurrent = autoplayDelay;
        playNext();
      }
    });
  }

  // Load next video in provider
  void playNext() {
    final contentProvider = Provider.of<ContentProvider>(context, listen: false);
    if (widget.content.infoItem is StreamInfoItem) {
      final related = contentProvider.playingContent?.videoSuggestionsController.relatedStreams;
      if (related == null || related.isEmpty) return;
      contentProvider.loadVideoPlayer(
        related.first,
        previousUrl: contentProvider.playingContent?.infoItem.url);
    } else {
      contentProvider.loadNextPlaylistVideo();
    }
  }

  @override
  void dispose() {
    if (audioHandler.onPlaybackCompleted == _backgroundPlaybackCompletedListener) {
      audioHandler.onPlaybackCompleted = null;
    }
    _sleepTimer?.cancel();
    _saveProgress();
    _pipActionSubscription?.cancel();
    PictureInPictureService.instance.updatePlaybackState(
      playing: false,
      autoEnter: AppSettings.enableAutoPictureInPictureMode,
      aspectRatio: controller?.value.aspectRatio ?? 16 / 9,
    );
    controller?.dispose();
    WakelockPlus.disable();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    widget.content.videoPlayerController._addState(this);
    return ValueListenableBuilder<bool>(
      valueListenable: PictureInPictureService.instance.isInPipMode,
      builder: (context, inPip, _) {
        return AnimatedSwitcher(
          duration: const Duration(milliseconds: 300),
          child: Container(
            color: Colors.black,
            child: controller != null
              ? _videoPlayer(inPip)
              : _thumbnail(),
          ),
        );
      },
    );
  }

  Widget _videoPlayer(bool inPip) {
    UiProvider uiProvider = Provider.of(context);
    return Stack(
      alignment: Alignment.center,
      children: [
        AnimatedSwitcher(
          duration: kAnimationDuration,
          child: AspectRatio(
            aspectRatio: controller?.value.aspectRatio ?? 16/9,
            child: VideoPlayer(controller!)),
        ),
        // In the picture-in-picture window only the video is shown.
        if (!inPip)
          AnimatedSwitcher(
            duration: const Duration(milliseconds: 300),
            child: showAutoplay
              ? autoplayOverlay()
              : AnimatedBuilder(
                  animation: uiProvider.fwController.animationController,
                  builder: (context, child) {
                    return Opacity(
                      opacity: (uiProvider.fwController.animationController.value - (1 - uiProvider.fwController.animationController.value)) > 0
                        ? (uiProvider.fwController.animationController.value - (1 - uiProvider.fwController.animationController.value)) : 0,
                      child: child,
                    );
                  },
                  child: _playbackControlsOverlay(),
                ),
          )
      ],
    );
  }

  Widget _thumbnail() {
    return Stack(
      fit: StackFit.expand,
      children: [
        Opacity(
          opacity: 0.6,
          child: ImageFade(
            fadeDuration: const Duration(milliseconds: 300),
            placeholder: const ShimmerContainer(height: null, width: null),
            fit: BoxFit.cover,
            image: networkImageOrNull(widget.content.videoDetails?.videoInfo.thumbnails.highestResOrNull)),
        ),
        Center(
          child: CircularProgressIndicator(
            valueColor: AlwaysStoppedAnimation(Theme.of(context).primaryColor),
          ),
        ),
      ],
    );
  }

  // Full UI for playback controls and gestures
  Widget _playbackControlsOverlay() {
    return Stack(
      children: [
        // Player Gestures Detector
        Flex(
          direction: Axis.horizontal,
          children: [
            Flexible(
              flex: 1,
              child: GestureDetector(
                onTap: showControlsHandler,
                onDoubleTap: () {
                  if (controller?.value.isInitialized ?? false) {
                    Duration seekNewPosition;
                    if ((currentPosition ?? const Duration(seconds: 0)) < const Duration(seconds: 10)) {
                      seekNewPosition = Duration.zero;
                    } else {
                      seekNewPosition = (currentPosition ?? const Duration(seconds: 0)) - const Duration(seconds: 10);
                    }
                    handleSeek(seekNewPosition);
                    setState(() => showReverse = true);
                    Future.delayed(const Duration(milliseconds: 500), ()
                      => setState(() => showReverse = false));
                  }
                },
                onVerticalDragUpdate: MediaQuery.of(context).orientation == Orientation.landscape
                  ? (update) { handleBrightnessGesture(update.primaryDelta ?? 0); } : null,
                child: AnimatedContainer(
                  duration: const Duration(milliseconds: 300),
                  curve: kAnimationCurve,
                  width: double.infinity,
                  height: double.infinity,
                  color: !showBackdrop
                    ? Colors.transparent
                    : Theme.of(context).cardColor.withOpacity(0.8),
                  child: Center(
                    child: AnimatedSwitcher(
                      duration: const Duration(milliseconds: 300),
                      reverseDuration: const Duration(milliseconds: 300),
                      child: showBrightnessUI
                        ? Row(
                          mainAxisAlignment: MainAxisAlignment.center,
                          children: [
                            const Icon(EvaIcons.sun,
                              color: Colors.white,
                              size: 32),
                            const SizedBox(width: 12),
                            Text(
                              "$currentBrightnessPercentage%",
                              style: GoogleFonts.poppins(
                                color: Colors.white,
                                fontSize: 36,
                                letterSpacing: 0.2,
                                fontWeight: FontWeight.w700
                              ),
                            ),
                          ],
                        )
                        : Container()
                    ),
                  ),
                ),
              ),
            ),
            Flexible(
              flex: 1,
              child: GestureDetector(
                onTap: showControlsHandler,
                onDoubleTap: () {
                  if (controller?.value.isInitialized ?? false) {
                    handleSeek((currentPosition ?? const Duration(seconds: 0)) + const Duration(seconds: 10));
                    setState(() => showForward = true);
                    Future.delayed(const Duration(milliseconds: 500), ()
                      => setState(() => showForward = false));
                  }
                },
                onVerticalDragUpdate: MediaQuery.of(context).orientation == Orientation.landscape
                  ? (update) { handleVolumeGesture(update.primaryDelta ?? 0); } : null,
                child: AnimatedContainer(
                  duration: const Duration(milliseconds: 300),
                  curve: kAnimationCurve,
                  width: double.infinity,
                  height: double.infinity,
                  color: !showBackdrop
                    ? Colors.transparent
                    : Theme.of(context).cardColor.withOpacity(0.8),
                  child: Center(
                    child: AnimatedSwitcher(
                      duration: const Duration(milliseconds: 300),
                      reverseDuration: const Duration(milliseconds: 300),
                      child: showVolumeUI
                        ? Row(
                          mainAxisAlignment: MainAxisAlignment.center,
                          children: [
                            const Icon(EvaIcons.volumeUp,
                              color: Colors.white,
                              size: 32),
                            const SizedBox(width: 12),
                            Text(
                              "$currentVolumePercentage%",
                              style: GoogleFonts.poppins(
                                color: Colors.white,
                                fontSize: 36,
                                letterSpacing: 0.2,
                                fontWeight: FontWeight.w700
                              ),
                            ),
                          ],
                        )
                        : Container()
                    ),
                  ),
                ),
              ),
            ),
          ],
        ),
        // Player Fast Forward/Backward Animation
        IgnorePointer(
          ignoring: true,
          child: Flex(
            direction: Axis.horizontal,
            children: [
              Flexible(
                flex: 1,
                child: Container(
                  margin: const EdgeInsets.all(50),
                  alignment: Alignment.center,
                  color: Colors.transparent,
                  child: AnimatedSwitcher(
                    duration: const Duration(milliseconds: 250),
                    child: showReverse
                      ? const Icon(Icons.replay_10_rounded,
                          color: Colors.white,
                          size: 40)
                      : Container()
                  ),
                ),
              ),
              Flexible(
                flex: 1,
                child: Container(
                  margin: const EdgeInsets.all(50),
                  alignment: Alignment.center,
                  color: Colors.transparent,
                  child: AnimatedSwitcher(
                    duration: const Duration(milliseconds: 250),
                    child: showForward
                      ? const Icon(Icons.forward_10_rounded,
                          color: Colors.white,
                          size: 40)
                      : Container()
                  ),
                ),
              )
            ],
          ),
        ),
        // Player controls UI
        AnimatedSwitcher(
          duration: const Duration(milliseconds: 200),
          child: showControls ? SizedBox(
            width: MediaQuery.of(context).size.width,
            height: MediaQuery.of(context).size.height,
            child: Stack(
              alignment: Alignment.center,
              children: [
                // Player AppBar
                Align(
                  alignment: Alignment.topLeft,
                  child: VideoPlayerAppBar(
                    interfaceLocked: interfaceLocked,
                    videoTitle: widget.content.videoDetails?.videoInfo.name ?? '',
                    onListen: _enterListenMode,
                    onPictureInPicture: PictureInPictureService.instance.isSupported
                      ? _enterPictureInPicture
                      : null,
                    onMinimize: () {
                      Provider.of<UiProvider>(context, listen: false).fwController.close();
                    },
                    onLockInterface: () {
                      setState(() {
                        interfaceLocked = !interfaceLocked;
                        if (!interfaceLocked) {
                          showControlsHandler();
                        }
                      });
                    },
                  ),
                ),
                // Play/Pause Buttons
                AnimatedSwitcher(
                  duration: const Duration(milliseconds: 300),
                  child: !buffering ? VideoPlayerPlayPauseButton(
                    isPlaying: isPlaying,
                    onPlayPause: () async {
                      if (controller?.value.isPlaying ?? false) {
                        await controller?.pause();
                        isPlaying = false;
                      } else {
                        await controller?.play();
                        isPlaying = true;
                        showControlsHandler();
                      }
                      setState(() {});
                    },
                  ) : const SizedBox(),
                ),
                _progressBar()
              ],
            ),
          ) : Container()
        ),
        // Player buffering indicator
        Center(
          child: buffering
            ? const CircularProgressIndicator(
                valueColor: AlwaysStoppedAnimation(Colors.white),
                strokeWidth: 2)
            : Container()
        )
      ],
    );
  }

  Widget _progressBar() {
    return Align(
      alignment: Alignment.bottomCenter,
      child: Builder(
        builder: (context) {
          return StreamBuilder<Object>(
            stream: Rx.combineLatest2<double, double, double>(
              _dragPositionSubject.stream,
              Stream.periodic(const Duration(milliseconds: 1000), ((computationCount) {
                return computationCount.toDouble();
              })),
              (dragPosition, _) => dragPosition),
            builder: (context, snapshot) {
              return VideoPlayerProgressBar(
                onPresetTap: () {
                  UiUtils.showModal(
                    context: internalNavigatorKey.currentContext!,
                    modal: PlaybackQualitySheet(
                      content: widget.content,
                      currentPlaybackSpeed: controller?.value.playbackSpeed ?? 1.00,
                      onPlaybackSpeedChange: (speed) {
                        controller?.setPlaybackSpeed(speed);
                      },
                      currentQuality: currentQuality!,
                      audioTracks: widget.content.videoDetails?.distinctAudioTracks ?? const <AudioOnlyStream>[],
                      currentAudioUrl: currentQuality!.audioUrl,
                      onChangeAudio: (track) async {
                        final position = controller?.value.position;
                        controller?.removeListener(() { });
                        await controller?.dispose();
                        setState(() {
                          controller = null;
                          selectedAudio = track;
                          currentQuality = currentQuality!.copyWith(audioUrl: track.url);
                        });
                        loadVideo(position: position);
                      },
                      onChangeQuality: (quality) async {
                        final position = controller?.value.position;
                        controller?.removeListener(() { });
                        await controller?.dispose();
                        AppSettings.lastVideoQuality = quality.resolution;
                        // Keep the manually picked audio track when the new
                        // quality also pairs a separate audio stream.
                        final audio = selectedAudio;
                        if (audio != null && quality.audioUrl != null) {
                          quality = quality.copyWith(audioUrl: audio.url);
                        }
                        setState(() { controller = null; currentQuality = quality; });
                        loadVideo(position: position);
                  }));
                },
                segments: widget.content.videoDetails?.segments,
                onShowSegments: () {
                  widget.onOpenChapters();
                },
                position: controller?.value.position ?? const Duration(seconds: 0),
                duration: controller?.value.duration ?? const Duration(seconds: 1),
                onSeek: (double newPosition) {
                  handleSeek(Duration(seconds: newPosition.round()));
                  setState(() => isSeeking = false);
                },
                onFullScreenTap: () {
                  widget.onFullscreen();
                },
                onSeekStart: () {
                  setState(() => isSeeking = true);
                },
              );
            }
          );
        }
      ),
    );
  }

  Widget autoplayOverlay() {
    ContentProvider contentProvider = Provider.of(context);
    final nextStream = contentProvider.playingContent!.infoItem is PlaylistInfoItem
      ? contentProvider.nextPlaylistVideo
      : contentProvider.playingContent!.videoSuggestionsController.relatedStreams?.first;
    return Stack(
      fit: StackFit.expand,
      children: [
        Container(color: Theme.of(context).cardColor.withOpacity(0.9)),
        if (nextStream != null)
        Padding(
          padding: const EdgeInsets.only(left: 12, right: 12),
          child: Column(
            mainAxisAlignment: MainAxisAlignment.center,
            crossAxisAlignment: CrossAxisAlignment.center,
            children: [
              // Next Video Details
              Flex(
                direction: Axis.horizontal,
                mainAxisAlignment: MainAxisAlignment.center,
                crossAxisAlignment: CrossAxisAlignment.center,
                children: [
                  Flexible(
                    flex: 1,
                    child: SizedBox(
                      height: 100,
                      child: ClipRRect(
                        borderRadius: BorderRadius.circular(15),
                        child: AspectRatio(
                          aspectRatio: 16/9,
                          child: Builder(
                            builder: (context) {
                              // PlaylistInfoItem.thumbnails is a List<String>
                              // that can come back empty; StreamInfoItem's is a
                              // StreamThumbnail, which is always derivable.
                              final thumbnail = nextStream is StreamInfoItem
                                ? nextStream.thumbnails?.hqdefault
                                : (nextStream as PlaylistInfoItem).thumbnails.highestResOrNull;
                              if (thumbnail == null) {
                                return const ShimmerContainer(height: null, width: null);
                              }
                              return Image.network(thumbnail, fit: BoxFit.cover);
                            },
                          ),
                        )
                      ),
                    ),
                  ),
                  const SizedBox(width: 12),
                  Flexible(
                    flex: 1,
                    child: Column(
                      mainAxisAlignment: MainAxisAlignment.start,
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        AnimatedText(Languages.of(context)!.playingNextIn(autoplayCurrent), style: subtitleTextStyle(context, bold: true), auto: true),
                        Text('${nextStream.name}', style: smallTextStyle(context).copyWith(), maxLines: 2),
                        Text('${Languages.of(context)!.labelBy} ${nextStream.uploaderName}', style: smallTextStyle(context, opacity: 0.6).copyWith(fontSize: 12), maxLines: 1),
                      ],
                    ),
                  )
                ],
              ),
              const SizedBox(height: 12),
              // Cancel or Play Now Buttons
              Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  // Cancel
                  GestureDetector(
                    onTap: () {
                      setState(() {
                        showAutoplay = false;
                      });
                    },
                    child: Container(
                      padding: const EdgeInsets.only(left: 24, right: 24, top: 6, bottom: 6),
                      decoration: BoxDecoration(
                        color: Theme.of(context).cardColor,
                        borderRadius: BorderRadius.circular(15)
                      ),
                      child: AnimatedText(Languages.of(context)!.labelCancel, style: subtitleTextStyle(context, bold: true), auto: false),
                    ),
                  ),
                  const SizedBox(width: 12),
                  // Play Now
                  GestureDetector(
                    onTap: () {
                      playNext();
                    },
                    child: Container(
                      padding: const EdgeInsets.only(left: 24, right: 24, top: 6, bottom: 6),
                      decoration: BoxDecoration(
                        color: Theme.of(context).cardColor,
                        borderRadius: BorderRadius.circular(15)
                      ),
                      child: AnimatedText(Languages.of(context)!.labelPlayNow, style: subtitleTextStyle(context, bold: true), auto: true),
                    ),
                  ),
                ],
              )
            ],
          ),
        ),
      ],
    );
  }

}

class VideoPlayerWidgetController {

  VideoPlayerWidgetState? _videoPlayerWidgetState;

  void _addState(VideoPlayerWidgetState state) {
    _videoPlayerWidgetState = state;
  }

  // Get the VideoPlayer Controller
  VideoPlayerController? get videoPlayerController => _videoPlayerWidgetState?.controller;

}