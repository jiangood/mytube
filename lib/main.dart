import 'package:animations/animations.dart';
import 'package:dynamic_color/dynamic_color.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:intl/intl.dart';
import 'package:provider/provider.dart';
import 'package:receive_intent/receive_intent.dart' as intent;
import 'package:mytube/providers/app_settings.dart';
import 'package:mytube/internal/global.dart';
import 'package:mytube/languages/languages.dart';
import 'package:mytube/providers/content_provider.dart';
import 'package:mytube/providers/download_provider.dart';
import 'package:mytube/providers/media_provider.dart';
import 'package:mytube/providers/sleep_timer_provider.dart';
import 'package:mytube/providers/ui_provider.dart';
import 'package:mytube/screens/home/home.dart';
import 'package:mytube/screens/intro/intro.dart';
import 'package:mytube/ui/components/fancy_scaffold.dart';
import 'package:mytube/ui/components/nested_will_pop_scope.dart';
import 'package:mytube/ui/components/palette_loader.dart';
import 'package:mytube/ui/components/scroll_behaviour.dart';
import 'package:mytube/ui/players/video_player.dart';
import 'package:mytube/ui/themes/adaptive.dart';
import 'package:mytube/ui/themes/dark.dart';
import 'package:mytube/ui/themes/light.dart';
import 'package:timeago/timeago.dart' as timeago;

final internalNavigatorKey = GlobalKey<NavigatorState>();
final navigatorKey = GlobalKey<NavigatorState>();
final snackbarKey = GlobalKey<ScaffoldState>();

void main() async {
  // Initialize WidgetsBinding
  WidgetsFlutterBinding.ensureInitialized();

  // Initialize Global Variables
  await initGlobals();

  // Numbers and dates ("1.2万", "2 天前") follow the app language too.
  Intl.defaultLocale = appLanguageCode;

  // Relative dates ("2 days ago") use the app language; register the Chinese
  // timeago messages so dates follow the UI language.
  timeago.setLocaleMessages('zh', timeago.ZhCnMessages());

  // Initialize App Settings
  await AppSettings.initSettings();

  // Check for an init intent
  intent.Intent? initIntent;
  try {
    initIntent = await intent.ReceiveIntent.getInitialIntent();
  } catch (e) {
    if (kDebugMode) {
      print(e.toString());
    }
  }

  // Set System UI Mode
  // if ((deviceInfo.version.sdkInt ?? 28) >= 29 && false) {
  //   SystemChrome.setEnabledSystemUIMode(
  //     SystemUiMode.edgeToEdge
  //   );
  //   SystemChrome.setSystemUIOverlayStyle(
  //     const SystemUiOverlayStyle(
  //       systemNavigationBarColor: Colors.transparent,
  //       statusBarColor: Colors.transparent 
  //     )
  //   );
  // }

  // Run App
  runApp(MyTube(initIntent: initIntent));
}

class MyTube extends StatefulWidget {
  const MyTube({this.initIntent, Key? key}) : super(key: key);
  final intent.Intent? initIntent;
  static void setLocale(BuildContext context, Locale newLocale) {
    var state = context.findAncestorStateOfType<_MyTubeState>();
    state!.setLocale(newLocale);
  }

  @override
  State<MyTube> createState() => _MyTubeState();
}

class _MyTubeState extends State<MyTube> {

  // Intent
  intent.Intent? get initIntent => widget.initIntent;

  // Language
  Locale? _locale;
  void setLocale(Locale locale) {
    setState(() {
      _locale = locale;
    });
  }

  @override
  void initState() {
    super.initState();
    // Keep using the language the user picked instead of the device language.
    _locale = getSelectedLocale();
  }

  @override
  Widget build(BuildContext context) {
    return MultiProvider(
      providers: [
        ChangeNotifierProvider<UiProvider>(
          create: (context) => UiProvider()
        ),
        ChangeNotifierProvider<MediaProvider>(
          create: (context) => MediaProvider()
        ),
        ChangeNotifierProvider<SleepTimerProvider>(
          create: (context) => SleepTimerProvider()
        ),
        ChangeNotifierProvider<ContentProvider>(
          create: (context) => ContentProvider()
        ),
        ChangeNotifierProvider<DownloadProvider>(
          create: (context) => DownloadProvider()
        ),
        ChangeNotifierProvider<AppSettings>(
          create: (context) => AppSettings()
        ),
      ],
      child: Builder(
        builder: (context) {
          return DynamicColorBuilder(
            builder: (lightScheme, darkScheme) {
              List<Locale> supportedLocales = [];
              for (var element in supportedLanguages) {
                supportedLocales.add(Locale(element.languageCode, ''));
              }

              // Load Providers
              UiProvider uiProvider = Provider.of(context);
              ContentProvider contentProvider = Provider.of(context);
              AppSettings appSettings = Provider.of(context);

              return MaterialApp(
    
                // Providing a restorationScopeId allows the Navigator built by the
                // MaterialApp to restore the navigation stack when a user leaves and
                // returns to the app after it has been killed while running in the
                // background.
                restorationScopeId: 'app',
    
                // Locale Related Stuff
                locale: _locale,
                supportedLocales: supportedLocales,
                localizationsDelegates: [
                  FallbackLocalizationDelegate(),
                  const AppLocalizationsDelegate(),
                  GlobalMaterialLocalizations.delegate,
                  GlobalWidgetsLocalizations.delegate,
                  GlobalCupertinoLocalizations.delegate,
                ],
                localeResolutionCallback: (locale, supportedLocales) {
                  for (var supportedLocale in supportedLocales) {
                    if (supportedLocale.languageCode == locale?.languageCode) {
                      return supportedLocale;
                    }
                  }
                  return supportedLocales.first;
                },
              
                // Define a light and dark color theme. Then, read the user's
                // preferred ThemeMode (light, dark, or system default) from the
                // SettingsController to display the correct theme.
                theme: appSettings.enableMaterialYou ? adaptiveTheme(lightScheme, Brightness.light) : lightTheme(),
                darkTheme: appSettings.enableMaterialYou ? adaptiveTheme(darkScheme, Brightness.dark) : darkTheme(),
                themeMode: appSettings.enableMaterialYou ? ThemeMode.system : uiProvider.themeMode,
                scrollBehavior: CustomScrollBehavior(androidSdkVersion: deviceInfo.version.sdkInt),
                home: Scaffold(
                  resizeToAvoidBottomInset: false,
                  key: snackbarKey,
                  body: PaletteLoader(
                    controller: uiProvider.paletteLoaderController,
                    video: contentProvider.playingContent?.videoDetails,
                    builder: (context, colors) {
                      WidgetsBinding.instance.addPostFrameCallback((_) {
                        Provider.of<MediaProvider>(context, listen: false).currentColors = colors;
                      });
                      return FancyScaffold(
                        resizeToAvoidBottomInset: false,
                        key: internalNavigatorKey,
                        body: NestedWillPopScope(
                          onWillPop: () async {
                            if (navigatorKey.currentState?.canPop() ?? false) {
                              navigatorKey.currentState?.maybePop();
                              return false;
                            }
                            return true;
                          },
                          child: Navigator(
                            key: navigatorKey,
                            onGenerateRoute: (settings) {
                              Widget widget;
                              // Manage your route names here
                              switch (settings.name) {
                                case 'intro':
                                  widget = const IntroScreen();
                                  break;
                                case 'home':
                                  widget = HomeScreen(
                                    initIntent: initIntent
                                  );
                                  break;
                                default:
                                  throw Exception('Invalid route: ${settings.name}');
                              }
                              // You can also return a PageRouteBuilder and
                              // define custom transitions between pages
                              return PageRouteBuilder(
                                settings: settings,
                                barrierColor: Colors.transparent,
                                transitionDuration: const Duration(milliseconds: 500),
                                reverseTransitionDuration: const Duration(milliseconds: 500),
                                transitionsBuilder: (context, animation, secondaryAnimation, child) {
                                  return SharedAxisTransition(
                                    fillColor: Colors.transparent,
                                    animation: animation,
                                    secondaryAnimation: secondaryAnimation,
                                    transitionType: SharedAxisTransitionType.scaled,
                                    child: child,
                                  );
                                },
                                pageBuilder: (context, animation, secondaryAnimation) {
                                  return widget;
                                }
                              );
                            },
                            initialRoute: initialRoute,
                          ),
                        ),
                        floatingWidgetConfig: FloatingWidgetConfig(
                          backdropColor: Colors.black,
                          backdropEnabled: true,
                          onSlide: (position) => onSlideVideoPlayer(position),
                        ),
                        floatingWidgetController: uiProvider.fwController,
                        videoFloatingWidget: contentProvider.playingContent != null ? const VideoPlayer() : null,
                      );
                    }
                  ),
                )
              );
            }
          );
        }
      ),
    );
  }

  // Change appbar visibility on video player slide
  void onSlideVideoPlayer(double position) {
    AppSettings appSettings = Provider.of(internalNavigatorKey.currentContext!, listen: false);
    if (position > 0.95) {
      final overlays = [ SystemUiOverlay.bottom ];
      if (!appSettings.hideSystemAppBarOnVideoPlayerExpanded) {
        overlays.add(SystemUiOverlay.top);
      }
      SystemChrome.setEnabledSystemUIMode(SystemUiMode.manual, overlays: overlays);
    } else if (position < 0.95) {
      SystemChrome.setEnabledSystemUIMode(SystemUiMode.manual, overlays: SystemUiOverlay.values);
    }
  }

}