import 'package:flutter/material.dart';
import 'package:intl/intl.dart';
import 'package:mytube/internal/global.dart';
import 'package:mytube/internal/language_tag.dart';
import 'package:mytube/languages/translations/languageEn.dart';
import 'package:mytube/languages/translations/languageZh-CN.dart';
import 'package:mytube/main.dart';

/// Multi-Language Support for MyTube, for new Languages to be supported
/// a new [File] in this project [languages/translations] folder needs to be
/// created named: [language<Code>.dart], you can then copy the contents
/// of any other already supported Language and adapt/translate it to your
/// new one.
///
/// To finish your new Language implementation you would only need to add
/// a new [LanguageData] to the [_supportedLanguages] list bellow and a new
/// switch case to your Language File in [_loadLocale] also bellow this.
final supportedLanguages = <LanguageData>[
  // English (US)
  LanguageData("🇺🇸", "English", 'en'),
  // Chinese (Simplified)
  LanguageData("🇨🇳", "简体中文", 'zh'),
];
Future<Languages> _loadLocale(Locale locale) async {
  switch (locale.languageCode) {
    // English (US)
    case 'en':
      return LanguageEn();
    // Chinese (Simplified)
    case 'zh':
    // Keep supporting the old "cn" language code stored by older versions.
    case 'cn':
      return LanguageZhCN();
    // Default Language (English)
    default:
      return LanguageEn();
  }
}

/// Language strings for [languageCode], for code that runs outside the widget
/// tree such as background downloads and media notifications.
Languages languageFor(String languageCode) =>
    normalizeLanguageTag(languageCode) == 'zh' ? LanguageZhCN() : LanguageEn();

// -------------------
// Language Data Class
// -------------------
class LanguageData {
  final String flag;
  final String name;
  final String languageCode;

  LanguageData(this.flag, this.name, this.languageCode);
}

class AppLocalizationsDelegate extends LocalizationsDelegate<Languages> {
  const AppLocalizationsDelegate();

  @override
  bool isSupported(Locale locale) {
    List<String> supportedLanguageCodes = [];
    supportedLanguages
        .forEach((element) => supportedLanguageCodes.add(element.languageCode));
    return supportedLanguageCodes.contains(locale.languageCode);
  }

  @override
  Future<Languages> load(Locale locale) => _loadLocale(locale);

  @override
  bool shouldReload(LocalizationsDelegate<Languages> old) => false;
}

class FallbackLocalizationDelegate
    extends LocalizationsDelegate<MaterialLocalizations> {
  @override
  bool isSupported(Locale locale) => true;
  @override
  Future<MaterialLocalizations> load(Locale locale) async =>
      DefaultMaterialLocalizations();
  @override
  bool shouldReload(_) => false;
}

abstract class Languages {
  static Languages? of(BuildContext context) {
    return Localizations.of<Languages>(context, Languages);
  }

  // Introduction Screens
  String get labelAppWelcome;
  String get labelNext;

  // Bottom Navigation Bar
  String get labelHome;
  String get labelDownloads;
  String get labelMore;

  // Home Screen
  String get labelTrending;
  String get labelFavorites;

  // Downloads Screen
  String get labelDownloading;
  String get labelCancelled;
  String get labelCompleted;

  // Download Status/Error Messages
  String get labelDownloadStarting;

  // Media Screen
  String get labelVideos;

  // Navigate Screen
  String get labelSearchYoutube;

  // More Screen
  String get labelSettings;
  String get labelTheme;
  String get labelUseSystemTheme;
  String get labelUseSystemThemeJustification;
  String get labelEnableDarkTheme;
  String get labelEnableDarkThemeJustification;
  String get labelVideoFolder;
  String get labelBackup;
  String get labelRestore;

  // Player Settings
  String get labelPlayerSettings;

  // Common Words (One word labels)
  String get labelSystem;
  String get labelShare;
  String get labelVideo;
  String get labelDownload;
  String get labelPlaylist;
  String get labelVersion;
  String get labelCancel;
  String get labelGeneral;
  String get labelLibrary;
  String get labelCreate;
  String get labelPlaylists;
  String get labelQuality;
  String get labelSubscribe;

  // Other Translations
  String get labelNoFavoriteVideos;
  String get labelNoFavoriteVideosDescription;
  String get labelNoSubscriptions;
  String get labelNoSubscriptionsDescription;
  String get labelNoPlaylists;
  String get labelNoPlaylistsDescription;
  String get labelSearch;
  String get labelSubscriptions;
  String get labelNoDownloadsCanceled;
  String get labelNoDownloadsCanceledDescription;
  String get labelNoDownloadsYet;
  String get labelNoDownloadsYetDescription;
  String get labelYourQueueIsEmpty;
  String get labelYourQueueIsEmptyDescription;
  String get labelQueue;
  String get labelSearchDownloads;
  String get labelWatchHistory;
  String get labelWatchHistoryDescription;
  String get labelBackupAndRestore;
  String get labelBackupAndRestoreDescription;
  String get labelMytubeLink;
  String get labelMytubeLinkDescription;
  String get labelSeeMore;
  String get labelPleaseWaitAMoment;
  String get labelWeAreDone;
  String get labelEnjoyTheApp;
  String get labelMytubeIsBackDescription;
  String get labelLetsGo;
  String get labelPoweredBy;
  String get labelGetStarted;
  String get labelAllowUsToHave;
  String get labelStorageRead;
  String get labelStorageReadDescription;
  String get labelContinue;
  String get labelAllowStorageRead;
  String get labelSelectYourPreferred;
  String get labelLight;
  String get labelDark;
  String get labelSimultaneousDownloads;
  String get labelSimultaneousDownloadsDescription;
  String get labelItems;
  String get labelCurrent;
  String get labelPauseWatchHistory;
  String get labelPauseWatchHistoryDescription;
  String get labelLockNavigationBar;
  String get labelLockNavigationBarDescription;
  String get labelBackgroundListening;
  String get labelBackgroundListeningDescription;
  String get labelHomeScreen;
  String get labelHomeScreenDescription;
  String get labelAbout;
  String get labelAboutDescription;
  String get labelPages;
  String get labelClearWatchHistory;
  String get labelClearWatchHistoryDescription;
  String get labelDelete;
  String get labelAppUpdate;
  String get labelWhatsNew;
  String get labelLater;
  String get labelUpdate;
  String get labelUnsubscribe;
  String get labelLoading;
  String get labelVideoDownloadDescription;
  String get labelCurrentQuality;
  String get labelFastStreamingOptions;
  String get labelStreamingOptions;
  String get labelComments;
  String get labelPinned;
  String get labelLikedByAuthor;
  String get labelDescription;
  String get labelViews;
  String get labelPlayingNextIn;
  /// Autoplay countdown, e.g. "Playing next in 10" / "10 秒后播放下一个".
  String playingNextIn(int seconds) => '$labelPlayingNextIn $seconds';
  String get labelPlayNow;
  String get labelLoadingPlaylist;
  String get labelPlaylistReachedTheEnd;
  String get labelLiked;
  String get labelLike;
  String get labelVideoRemovedFromFavorites;
  String get labelVideoAddedToFavorites;
  String get labelDownloaded;
  String get labelCreatePlaylist;
  String get labelAddVideoToPlaylist;
  String get labelBackupDescription;
  String get labelBackupCreated;
  String get labelBackupRestored;
  String get labelRestoreDescription;
  String get labelChannelSuggestions;
  String get labelFetchingChannels;
  String get labelShareVideo;
  String get labelShareDescription;
  String get labelRemoveFromPlaylists;
  String get labelThisActionCannotBeUndone;
  String get labelAddVideoToPlaylistDescription;
  String get labelAddToPlaylists;
  String get labelEditableOnceSaved;
  String get labelPlaylistRemoved;
  String get labelPlaylistSaved;
  String get labelRemoveFromFavorites;
  String get labelRemoveFromFavoritesDescription;
  String get labelSaveToFavorites;
  String get labelSaveToFavoritesDescription;
  String get labelSharePlaylist;
  String get labelRemoveThisVideoFromThisList;
  String get labelPlaylistName;
  String get labelCreateVideoPlaylist;
  String get labelSearchFilters;
  String get labelContains;
  String get labelPlaybackSpeed;
  // Sleep timer
  String get labelSleepTimer;
  String get labelSleepTimerDescription;
  String get labelSleepTimerOff;
  String get labelStopAfterCurrent;
  String get labelMinuteShort;
  String get labelMinutesLeft;
  // Labels and descriptions that used to be hardcoded in English
  String get labelSubscribers;
  String get labelLikes;
  String get labelUnknown;
  String get labelUser;
  String get labelBy;
  String get labelChapters;
  String get labelNoDescription;
  String get labelGoBack;
  String get labelPlay;
  String get labelPause;
  String get labelMinimizePlayer;
  String get labelLockPlayerInterface;
  String get labelFullscreen;
  String get labelChangeLanguage;
  String get labelDynamicColors;
  String get labelDynamicColorsDescription;
  String get labelFontFamily;
  String get labelFontFamilyDescription;
  String get labelInAppUpdates;
  String get labelInAppUpdatesDescription;
  String get labelInAppUpdatesBodyBefore;
  String get labelInAppUpdatesBodyAfter;
  String get labelSuggestionsView;
  String get labelSuggestionsViewDescription;
  String get labelCollapsed;
  String get labelExpanded;
  String get labelHideSystemAppBar;
  String get labelHideSystemAppBarDescription;
  String get labelDisclaimer;
  String get labelDisclaimerBody;
  String get labelPersistentFilters;
  String get labelPersistentFiltersDescription;
  String get labelOptions;
  String get labelVideoPlaylists;
  String get labelAreYouSureIrreversible;
  String get labelOpenVideoPlayer;
  String get labelShow;
  String get labelDeviceIp;
  String get labelInitializing;
  String get labelQueued;
  String get labelDownloadingVideo;
  String get labelDownloadingAudio;
  String get labelSavingDownload;
  String get labelSharedFromApp;
  String get labelNoComments;
  String get labelChannels;
  String get labelMusicSongs;
  String get labelMusicVideos;
  // Audio track selection
  String get labelAudioTrack;
  String get labelAudioLanguage;
  String get labelAudioLanguageDescription;
  String get labelAudioLanguageAuto;
  String get labelAudioLanguageOriginal;
  String get labelOriginalAudio;
  String get labelDubbedAudio;
  String get labelAudioDescription;
  String languageName(String code);
}

// ----------------------------------------
// Methods To Get, Set an Save App Language
// ----------------------------------------

Locale setLocale(String languageCode) {
  sharedPreferences.setString(prefSelectedLanguageCode, languageCode);
  return _locale(languageCode);
}

Locale getLocale() {
  String languageCode =
      sharedPreferences.getString(prefSelectedLanguageCode) ?? "en";
  return _locale(languageCode);
}

/// Locale the app should start with: the language picked by the user, or null
/// when they have not picked one yet (the device language is used then).
Locale? getSelectedLocale() {
  final languageCode = sharedPreferences.getString(prefSelectedLanguageCode);
  if (languageCode == null || languageCode.isEmpty) return null;
  return _locale(languageCode);
}

Locale _locale(String languageCode) {
  final code = normalizeLanguageTag(languageCode) ?? '';
  return code.isNotEmpty ? Locale(code, '') : const Locale('en', '');
}

void changeLanguage(BuildContext context, String selectedLanguageCode) async {
  var locale = setLocale(selectedLanguageCode);
  // Number and date formatting follow the language too.
  Intl.defaultLocale = locale.languageCode;
  MyTube.setLocale(context, locale);
}
