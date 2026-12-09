import 'dart:async';

import 'package:animations/animations.dart';
import 'package:eva_icons_flutter/eva_icons_flutter.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:newpipeextractor_dart/utils/url.dart';
import 'package:provider/provider.dart';
import 'package:receive_intent/receive_intent.dart' as intent;
import 'package:mytube/languages/languages.dart';
import 'package:mytube/main.dart';
import 'package:mytube/internal/global.dart';
import 'package:mytube/internal/media_utils.dart';
import 'package:mytube/internal/models/audio_track.dart';
import 'package:mytube/providers/app_settings.dart';
import 'package:mytube/providers/content_provider.dart';
import 'package:mytube/providers/ui_provider.dart';
import 'package:mytube/screens/home/home_default/home_default.dart';
import 'package:mytube/screens/home/home_downloads/home_downloads.dart';
import 'package:mytube/screens/home/home_library/home_library.dart';
import 'package:mytube/ui/animations/animated_icon.dart';
import 'package:mytube/ui/components/bottom_navigation_bar.dart';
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
  void didChangeAppLifecycleState(AppLifecycleState state) {
    super.didChangeAppLifecycleState(state);
    switch (state) {
      case AppLifecycleState.resumed:
        if (kDebugMode) {
          print('App resumed');
        }
        if (AppSettings.enableBackgroundListening && audioHandler.playbackState.value.playing) {
          final contentProvider = Provider.of<ContentProvider>(context, listen: false);
          final controller = contentProvider.playingContent?.videoPlayerController.videoPlayerController;
          if (controller != null) {
            audioHandler.customAction('stopBackgroundPlayback').then((data) {
              final position = Duration(
                seconds: data is Map ? (data['position'] as num?)?.toInt() ?? 0 : 0);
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
        final contentProvider = Provider.of<ContentProvider>(context, listen: false);
        final playingContent = contentProvider.playingContent;
        final controller = playingContent?.videoPlayerController.videoPlayerController;
        if (AppSettings.enableBackgroundListening) {
          final videoDetails = playingContent?.videoDetails;
          final audioUrl = videoDetails?.originalAudioWithBestAacQuality?.url;
          if ((controller?.value.isPlaying ?? false) && audioUrl != null) {
            final position = controller!.value.position.inSeconds;
            controller.pause().then((_) {
              audioHandler.customAction('initBackgroundPlayback', {
                'position': position,
                'audioUrl': audioUrl,
                'title': videoDetails!.videoInfo.name ?? 'Video',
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
            if (uiProvider.bottomNavigationBarIndex == 0) {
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
          child: screens[uiProvider.bottomNavigationBarIndex]
        ),
        bottomNavigationBar: MyTubeNavigation(
          selectedIndex: uiProvider.bottomNavigationBarIndex,
          backgroundColor: Theme.of(context).cardColor,
          onItemTap: (int tappedIndex) {
            setState(() {
              uiProvider.bottomNavigationBarIndex = tappedIndex;
            });
          },
          destinations: [
            NavigationDestination(
              icon: Icon(EvaIcons.homeOutline, color: Theme.of(context).iconTheme.color!.withOpacity(0.4)),
              selectedIcon: const AppAnimatedIcon(EvaIcons.homeOutline),
              label: Languages.of(context)!.labelHome,
            ),
            NavigationDestination(
              icon: Icon(EvaIcons.downloadOutline, color: Theme.of(context).iconTheme.color!.withOpacity(0.4)),
              selectedIcon: const AppAnimatedIcon(EvaIcons.downloadOutline),
              label: Languages.of(context)!.labelDownloads,
            ),
            NavigationDestination(
              icon: Icon(EvaIcons.bookOpenOutline, color: Theme.of(context).iconTheme.color!.withOpacity(0.4)),
              selectedIcon: const AppAnimatedIcon(EvaIcons.bookOpenOutline),
              label: Languages.of(context)!.labelLibrary,
            ),
          ],
        ),
      ),
    );
  }

}