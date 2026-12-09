import 'dart:async';

import 'package:animations/animations.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:newpipeextractor_dart/utils/url.dart';
import 'package:provider/provider.dart';
import 'package:receive_intent/receive_intent.dart' as intent;
import 'package:mytube/main.dart';
import 'package:mytube/internal/global.dart';
import 'package:mytube/internal/media_utils.dart';
import 'package:mytube/internal/models/audio_track.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/providers/app_settings.dart';
import 'package:mytube/providers/content_provider.dart';
import 'package:mytube/providers/listen_mode_provider.dart';
import 'package:mytube/providers/ui_provider.dart';
import 'package:mytube/screens/home/home_default/home_default.dart';
import 'package:mytube/screens/home/home_downloads/home_downloads.dart';
import 'package:mytube/screens/home/home_library/home_library.dart';
import 'package:mytube/services/picture_in_picture.dart';
import 'package:mytube/ui/components/fancy_scaffold.dart';
import 'package:mytube/ui/components/nested_will_pop_scope.dart';
import 'package:mytube/ui/sheets/auto_update_notice.dart';
import 'package:mytube/ui/sheets/disclaimer.dart';
import 'package:mytube/ui/ui_utils.dart';

class HomeScreen extends StatefulWidget {
  const HomeScreen({
    this.initIntent,
    Key? key}) : super(key: key);
  final intent.Intent? initIntent;
  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> with WidgetsBindingObserver {

  // Intent Listener
  StreamSubscription? _sub;

  final List<Widget> screens = const [
    HomeDefault(),
    HomeDownloads(),
    HomeLibrary()
  ];

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _sub = intent.ReceiveIntent.receivedIntentStream.listen(processIntent, onError: (e) {
      if (kDebugMode) {
        print(e.toString());
      }
    });
    WidgetsBinding.instance.addPostFrameCallback((timeStamp) async {
      // Check first run
      if (appFirstRun) {
        // Show Disclaimer
        await UiUtils.showModal(
          context: internalNavigatorKey.currentContext!,
          modal: const DisclaimerSheet());
        await sharedPreferences.setBool('appFirstRun', false);
      }
      // Show auto-update sheet
      if (autoUpdateNotice && mounted) {
        await UiUtils.showModal(
          context: context,
          modal: const AutoUpdateNoticeSheet());
        await sharedPreferences.setBool('autoUpdateNotice', false);
      }
      processIntent(widget.initIntent);
    });
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _sub?.cancel();
    super.dispose();
  }

  void processIntent(intent.Intent? intent) async {
    ContentProvider contentProvider = Provider.of(context, listen: false);
    UiProvider uiProvider = Provider.of(context, listen: false);
    final url = intent?.extra?['android.intent.extra.TEXT'];
    if (url != null) {
      final video = await YoutubeId.getIdFromStreamUrl(url);
      final playlist = await YoutubeId.getIdFromPlaylistUrl(url);
      if (video != null || playlist != null) {
        await contentProvider.loadVideoPlayer(url);
        uiProvider.fwController.open();
      }
    }
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) async {
    super.didChangeAppLifecycleState(state);
    switch (state) {
      case AppLifecycleState.resumed:
        if (kDebugMode) {
          print('App resumed');
        }
        if (Provider.of<ListenModeProvider>(context, listen: false).isActive) {
          // The audio-only listening mode owns playback while it is active.
          break;
        }
        if (AppSettings.enableBackgroundListening && audioHandler.playbackState.value.playing) {
          final contentProvider = Provider.of<ContentProvider>(context, listen: false);
          final controller = contentProvider.playingContent?.videoPlayerController.videoPlayerController;
          if (controller != null) {
            audioHandler.customAction('stopBackgroundPlayback').then((data) {
              final positionMs = data is Map
                ? (data['positionMs'] as num?)?.toInt()
                : null;
              final position = positionMs != null
                ? Duration(milliseconds: positionMs)
                : Duration(seconds: data is Map ? (data['position'] as num?)?.toInt() ?? 0 : 0);
              if (position == controller.value.position) {
                controller.play();
              } else {
                controller.seekTo(position).then((_) => controller.play());
              }
            });
          }
        }
        ContentProvider contentProvider = Provider.of(context, listen: false);
        contentProvider.setState();
        break;
      case AppLifecycleState.inactive:
        if (kDebugMode) {
          print('App inactive');
        }
        break;
      case AppLifecycleState.paused:
        if (kDebugMode) {
          print('App paused');
        }
        // Keep the audio playing when the user is listening with the screen
        // off: the audio handler is already driving playback.
        if (Provider.of<ListenModeProvider>(context, listen: false).isActive) {
          break;
        }
        // If the app is entering a picture-in-picture window the video player
        // keeps the video, so don't hand the audio over to background
        // listening.
        final videoLabel = Languages.of(context)!.labelVideo;
        if (PictureInPictureService.instance.isSupported) {
          final inPip = PictureInPictureService.instance.isInPipMode.value
            || await PictureInPictureService.instance.checkIsInPipMode();
          if (!mounted || inPip) break;
        }
        final contentProvider = Provider.of<ContentProvider>(context, listen: false);
        final playingContent = contentProvider.playingContent;
        final controller = playingContent?.videoPlayerController.videoPlayerController;
        if (AppSettings.enableBackgroundListening) {
          final videoDetails = playingContent?.videoDetails;
          final audioUrl = videoDetails?.audioWithBestAacQualityForLanguage(preferredAudioLanguage)?.url;
          if ((controller?.value.isPlaying ?? false) && audioUrl != null) {
            final position = controller!.value.position.inSeconds;
            final positionMs = controller.value.position.inMilliseconds;
            controller.pause().then((_) {
              audioHandler.customAction('initBackgroundPlayback', {
                'position': position,
                'positionMs': positionMs,
                'audioUrl': audioUrl,
                'title': videoDetails!.videoInfo.name ?? videoLabel,
                'artist': videoDetails.videoInfo.uploaderName,
                'duration': videoDetails.videoInfo.length ?? 0,
                'artUrl': videoDetails.videoInfo.thumbnails.highestResOrNull,
              });
            });
          }
        } else if (controller?.value.isPlaying ?? false) {
          // Background listening is disabled, so don't keep playing audio
          // while the app is not visible.
          controller!.pause();
        }
        break;
      case AppLifecycleState.detached:
        if (kDebugMode) {
          print('App detached');
        }
        break;
      case AppLifecycleState.hidden:
        // TODO: Handle this case.
        break;
    }
  }

  @override
  Widget build(BuildContext context) {
    SystemChrome.setSystemUIOverlayStyle(
      SystemUiOverlayStyle(
        statusBarIconBrightness: Theme.of(context).brightness,
        statusBarColor: Colors.transparent,
        systemNavigationBarColor: Theme.of(context).cardColor,
        systemNavigationBarIconBrightness: Theme.of(context).brightness,
      )
    );
    final ContentProvider contentProvider = Provider.of(context);
    final UiProvider uiProvider = Provider.of(context);
    return NestedWillPopScope(
      onWillPop: () {
        if (uiProvider.fwController.isPanelOpen) {
          uiProvider.fwController.close();
          return Future.value(false);
        } else {
          if (uiProvider.onAltRoute) {
            return Future.value(true);
          } else {
            if (uiProvider.selectedPageIndex == 0) {
              if (uiProvider.homeSearchNode.hasFocus) {
                uiProvider.homeSearchNode.unfocus();
                contentProvider.setState();
                return Future.value(false);
              }
              if (contentProvider.searchContent != null) {
                contentProvider.clearSearchContent();
                return Future.value(false);
              }
            }
            return Future.value(true);
          }
        }
      },
      child: FancyScaffold(
        body: PageTransitionSwitcher(
          transitionBuilder: (
            Widget child,
            Animation<double> animation,
            Animation<double> secondaryAnimation,
          ) {
            return FadeThroughTransition(
              fillColor: Colors.transparent,
              animation: animation,
              secondaryAnimation: secondaryAnimation,
              child: child,
            );
          },
          duration: const Duration(milliseconds: 300),
          child: screens[uiProvider.selectedPageIndex]
        ),
      ),
    );
  }

}