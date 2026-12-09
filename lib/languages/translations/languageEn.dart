import 'package:mytube/languages/languages.dart';

class LanguageEn extends Languages {

  // Introduction Screens
  @override
  String get labelAppWelcome => "Welcome to";
  @override
  String get labelNext => "Next";
  // Bottom Navigation Bar
  @override
  String get labelHome => "Home";
  @override
  String get labelDownloads => "Downloads";
  @override
  String get labelMore => "More";

  // Home Screen
  @override
  String get labelTrending => "Trending";
  @override
  String get labelFavorites => "Favorites";
  // Downloads Screen
  @override
  String get labelDownloading => "Downloading";
  @override
  String get labelCancelled => "Cancelled";
  @override
  String get labelCompleted => "Completed";

  // Download Status/Error Messages
  @override
  String get labelDownloadStarting => "Download Starting...";
  // Media Screen
  @override
  String get labelVideos => "Videos";
  // Navigate Screen
  @override
  String get labelSearchYoutube => "Search YouTube...";

  // More Screen
  @override
  String get labelSettings => "Settings";
  @override
  String get labelTheme => "Theme";
  @override
  String get labelUseSystemTheme => "Use System Theme";
  @override
  String get labelUseSystemThemeJustification =>
    "Enable/Disable automatic Theme";
  @override
  String get labelEnableDarkTheme => "Enable Dark Theme";
  @override
  String get labelEnableDarkThemeJustification =>
    "Use Dark Theme by default";
  @override
  String get labelVideoFolder => "Video Folder";
  @override
  String get labelBackup => "Backup";
  @override
  String get labelRestore => "Restore";
  // Player Settings
  @override
  String get labelPlayerSettings => "Player Settings";
  // Common Words (One word labels)
  @override
  String get labelSystem => "System";
  @override
  String get labelShare => "Share";
  @override
  String get labelVideo => "Video";
  @override
  String get labelDownload => "Download";
  @override
  String get labelPlaylist => "Playlist";
  @override
  String get labelVersion => "Version";
  @override
  String get labelCancel => "Cancel";
  @override
  String get labelGeneral => "General";
  @override
  String get labelLibrary => "Library";
  @override
  String get labelCreate => "Create";
  @override
  String get labelPlaylists => "Playlists";
  @override
  String get labelQuality => "Quality";
  @override
  String get labelSubscribe => "Subscribe";

  // Other Translations
  @override
  String get labelNoFavoriteVideos => 'No Favorite Videos';
  @override
  String get labelNoFavoriteVideosDescription => 'Search for videos and save them as favorites. They will appear here';
  @override
  String get labelNoSubscriptions => 'No Subscriptions';
  @override
  String get labelNoSubscriptionsDescription => 'Tap the button above to show suggested Channels!';
  @override
  String get labelNoPlaylists => 'No Playlists';
  @override
  String get labelNoPlaylistsDescription => 'Search for videos or playlists and save them. They will appear here';
  @override
  String get labelSearch => 'Search';
  @override
  String get labelSubscriptions => 'Subscriptions';
  @override
  String get labelNoDownloadsCanceled => 'No Downloads Canceled';
  @override
  String get labelNoDownloadsCanceledDescription => 'Good news! But if you cancel or something goes wrong with the download, you can check from here';
  @override
  String get labelNoDownloadsYet => 'No Downloads Yet';
  @override
  String get labelNoDownloadsYetDescription => 'Go home, search for something to download or wait for the queue!';
  @override
  String get labelYourQueueIsEmpty => 'Your queue is empty';
  @override
  String get labelYourQueueIsEmptyDescription => 'Go home and search for something to download!';
  @override
  String get labelQueue => 'Queue';
  @override
  String get labelSearchDownloads => 'Search Downloads';
  @override
  String get labelWatchHistory => 'Watch History';
  @override
  String get labelWatchHistoryDescription => 'Look at which videos you have seen';
  @override
  String get labelBackupAndRestore => 'Backup & Restore';
  @override
  String get labelBackupAndRestoreDescription => 'Save or resture all of your local data';
  @override
  String get labelMytubeLink => 'MyTube Link';
  @override
  String get labelMytubeLinkDescription => 'Allow the MyTube browser extension to detect this device';
  @override
  String get labelSeeMore => 'See more';
  @override
  String get labelPleaseWaitAMoment => 'Please wait a moment';
  @override
  String get labelWeAreDone => 'We are done';
  @override
  String get labelEnjoyTheApp => 'Enjoy the\nApp';
  @override
  String get labelMytubeIsBackDescription => 'MyTube is back with a cleaner look and set of features, have fun watching videos!';
  @override
  String get labelLetsGo => 'Let\'s go';
  @override
  String get labelPoweredBy => 'Powered by';
  @override
  String get labelGetStarted => 'Get Started';
  @override
  String get labelAllowUsToHave => 'Allow us to have';
  @override
  String get labelStorageRead => 'Storage\nRead';
  @override
  String get labelStorageReadDescription => 'Allow access to your storage so MyTube can save downloaded videos';
  @override
  String get labelContinue => 'Continue';
  @override
  String get labelAllowStorageRead => 'Allow Storage Read';
  @override
  String get labelSelectYourPreferred => 'Select your preferred';
  @override
  String get labelLight => 'Light';
  @override
  String get labelDark => 'Dark';
  @override
  String get labelSimultaneousDownloads => 'Simultaneous Downloads';
  @override
  String get labelSimultaneousDownloadsDescription => 'Define how many downloads can happen at the same time';
  @override
  String get labelItems => 'Items';
  @override
  String get labelCurrent => 'Current';
  @override
  String get labelPauseWatchHistory => 'Pause Watch History';
  @override
  String get labelPauseWatchHistoryDescription => 'While paused, videos are not saved into the watch history list';
  @override
  String get labelLockNavigationBar => 'Lock Navigation Bar';
  @override
  String get labelLockNavigationBarDescription => 'Locks the navigation bar from hiding and showing automatically on scroll';
  @override
  String get labelBackgroundListening => 'Background listening';
  @override
  String get labelBackgroundListeningDescription => 'Automatically switch to audio-only playback when the app is minimized';
  @override
  String get labelHomeScreen => 'Home Screen';
  @override
  String get labelHomeScreenDescription => 'Change the default landing screen when you open the app';
  @override
  String get labelAbout => 'About';
  String get labelAboutDescription => 'Licenses, version and project info';
  @override
  String get labelPages => 'Pages';
  @override
  String get labelClearWatchHistory => 'Clear Watch History';
  @override
  String get labelClearWatchHistoryDescription =>  'You\'re about to delete all your watch history videos, this action cannot be undone, proceed?';
  @override
  String get labelDelete => 'Delete';
  @override
  String get labelAppUpdate => 'App Update';
  @override
  String get labelWhatsNew => 'What\'s New';
  @override
  String get labelLater => 'Later';
  @override
  String get labelUpdate => 'Update';
  @override
  String get labelUnsubscribe => 'Unsubscribe';
  @override
  String get labelLoading => 'Loading';
  @override
  String get labelVideoDownloadDescription =>  'Choose a video quality from the list and download it';
  @override
  String get labelCurrentQuality => 'Current Quality';
  @override
  String get labelFastStreamingOptions => 'Fast Streaming Options';
  @override
  String get labelStreamingOptions => 'Streaming Options';
  @override
  String get labelComments => 'Comments';
  @override
  String get labelPinned => 'Pinned';
  @override
  String get labelLikedByAuthor => 'Liked by Author';
  @override
  String get labelDescription => 'Description';
  @override
  String get labelViews => 'Views';
  @override
  String get labelPlayingNextIn => 'Playing next in';
  @override
  String get labelPlayNow => 'Play Now';
  @override
  String get labelLoadingPlaylist => 'Loading Playlist';
  @override
  String get labelPlaylistReachedTheEnd => 'Playlist reached the end';
  @override
  String get labelLiked => 'Liked';
  @override
  String get labelLike => 'Like';
  @override
  String get labelVideoRemovedFromFavorites => 'Video removed from favorites';
  @override
  String get labelVideoAddedToFavorites => 'Video added to favorites';
  @override
  String get labelDownloaded => 'Downloaded';
  @override
  String get labelCreatePlaylist => 'Create Playlist';
  @override
  String get labelAddVideoToPlaylist => 'Add video to playlist';
  @override
  String get labelBackupDescription => 'Backup all of your local data into a single file that can be used to restore later';
  @override
  String get labelBackupCreated => 'Backup Created';
  @override
  String get labelBackupRestored => 'Backup Restored';
  @override
  String get labelRestoreDescription => 'Restore all your data from a backup file';
  @override
  String get labelChannelSuggestions => 'Channel Suggestions';
  @override
  String get labelFetchingChannels => 'Fetching Channels';
  @override
  String get labelShareVideo => 'Shared Video';
  @override
  String get labelShareDescription => 'Share with friends or other platforms';
  @override
  String get labelRemoveFromPlaylists => 'Remove from playlist';
  @override
  String get labelThisActionCannotBeUndone => 'This action cannot be undone';
  @override
  String get labelAddVideoToPlaylistDescription => 'Add to existing or new video playlist';
  @override
  String get labelAddToPlaylists => 'Add to playlists';
  @override
  String get labelEditableOnceSaved => 'Editable once saved';
  @override
  String get labelPlaylistRemoved => 'Playlist Removed';
  @override
  String get labelPlaylistSaved => 'Playlist Saved';
  @override
  String get labelRemoveFromFavorites => 'Remove from favorites';
  @override
  String get labelRemoveFromFavoritesDescription => 'Remove this video from your favorites';
  @override
  String get labelSaveToFavorites => 'Save to favorites';
  @override
  String get labelSaveToFavoritesDescription => 'Add video to your list of favorites';
  @override
  String get labelSharePlaylist => 'Share Playlist';
  @override
  String get labelRemoveThisVideoFromThisList => 'Remove this video from this list';
  @override
  String get labelPlaylistName => 'PlaylistName';
  @override
  String get labelCreateVideoPlaylist => 'Create Video Playlist';
  @override
  String get labelSearchFilters => 'Search Filters';
  @override
  String get labelContains => 'Contains';
  @override
  String get labelPlaybackSpeed => 'Playback speed';
  // Sleep timer
  @override
  String get labelSleepTimer => 'Sleep timer';
  @override
  String get labelSleepTimerDescription => 'Pause playback after the selected time';
  @override
  String get labelSleepTimerOff => 'Turn off timer';
  @override
  String get labelStopAfterCurrent => 'Stop after this video';
  @override
  String get labelMinuteShort => 'min';
  @override
  String get labelMinutesLeft => 'min left';
  // Labels and descriptions that used to be hardcoded in English
  @override
  String get labelSubscribers => 'Subscribers';
  @override
  String get labelLikes => 'Likes';
  @override
  String get labelUnknown => 'Unknown';
  @override
  String get labelUser => 'User';
  @override
  String get labelBy => 'by';
  @override
  String get labelChapters => 'Chapters';
  @override
  String get labelNoDescription => 'This video has no description';
  @override
  String get labelGoBack => 'Go back';
  @override
  String get labelPlay => 'Play';
  @override
  String get labelPause => 'Pause';
  @override
  String get labelMinimizePlayer => 'Minimize player';
  @override
  String get labelLockPlayerInterface => 'Lock player interface';
  @override
  String get labelFullscreen => 'Fullscreen';
  @override
  String get labelChangeLanguage => 'Change language';
  @override
  String get labelDynamicColors => 'Dynamic Colors';
  @override
  String get labelDynamicColorsDescription =>
      'Enable or disable accent color based on the video colors palette';
  @override
  String get labelFontFamily => 'Font Family';
  @override
  String get labelFontFamilyDescription => 'Use default System font family';
  @override
  String get labelInAppUpdates => 'In-App Updates';
  @override
  String get labelInAppUpdatesDescription =>
      'Allow MyTube to check for updates in the background';
  @override
  String get labelInAppUpdatesBodyBefore =>
      'MyTube performs an update check every time the app is opened, and its made from its GitHub repo ';
  @override
  String get labelInAppUpdatesBodyAfter =>
      '. This allow us to inform you of the newest version as soon as its out, '
      'allowing you to download and install it in-app.\n\n'
      'This feature is enabled by default, but you can opt-out from this using the switch bellow.';
  @override
  String get labelSuggestionsView => 'Suggestions View';
  @override
  String get labelSuggestionsViewDescription =>
      'Change view mode of video suggestions in the video player';
  @override
  String get labelCollapsed => 'Collapsed';
  @override
  String get labelExpanded => 'Expanded';
  @override
  String get labelHideSystemAppBar => 'Hide System AppBar';
  @override
  String get labelHideSystemAppBarDescription =>
      'Hides system appbar when the video player is expanded';
  @override
  String get labelDisclaimer => 'Disclaimer';
  @override
  String get labelDisclaimerBody =>
      'This Software is released "as-is", without any warranty, responsibility or liability. '
      'In no event shall the Author of this Software be liable for any special, consequential, '
      'incidental or indirect damages whatsoever (including, without limitation, damages for '
      'loss of business profits, business interruption, loss of business information, or any '
      'other pecuniary loss) arising out of the use of inability to use this product, even if '
      'Author of this Software is aware of the possibility of such damages and known defect.';
  @override
  String get labelPersistentFilters => 'Persistent Filters';
  @override
  String get labelPersistentFiltersDescription =>
      'Search filters will be saved even on app restart';
  @override
  String get labelOptions => 'OPTIONS';
  @override
  String get labelVideoPlaylists => 'VIDEO PLAYLISTS';
  @override
  String get labelAreYouSureIrreversible =>
      'Are you sure? This action is irreversible!';
  @override
  String get labelOpenVideoPlayer => 'Open Video Player';
  @override
  String get labelShow => 'Show';
  @override
  String get labelDeviceIp => 'Device IP';
  @override
  String get labelInitializing => 'Initializing...';
  @override
  String get labelQueued => 'Queued';
  @override
  String get labelDownloadingVideo => 'Downloading Video...';
  @override
  String get labelDownloadingAudio => 'Downloading Audio...';
  @override
  String get labelSavingDownload => 'Saving download...';
  @override
  String get labelSharedFromApp => 'Shared from MyTube';
  @override
  String get labelNoComments => 'No comments yet';
  @override
  String get labelChannels => 'Channels';
  @override
  String get labelMusicSongs => 'Music songs';
  @override
  String get labelMusicVideos => 'Music videos';
  // Audio track selection
  @override
  String get labelAudioTrack => 'Audio';
  @override
  String get labelAudioLanguage => 'Audio language';
  @override
  String get labelAudioLanguageDescription => 'Which audio track plays by default';
  @override
  String get labelAudioLanguageAuto => 'Follow app language';
  @override
  String get labelAudioLanguageOriginal => 'Always original audio';
  @override
  String get labelOriginalAudio => 'Original';
  @override
  String get labelDubbedAudio => 'Dub';
  @override
  String get labelAudioDescription => 'Audio description';
  @override
  String languageName(String code) {
    return switch (code.split('-').first.toLowerCase()) {
      'zh' => 'Chinese',
      'en' => 'English',
      'ja' => 'Japanese',
      'ko' => 'Korean',
      'fr' => 'French',
      'de' => 'German',
      'es' => 'Spanish',
      'ru' => 'Russian',
      'ar' => 'Arabic',
      'pt' => 'Portuguese',
      'hi' => 'Hindi',
      'it' => 'Italian',
      'th' => 'Thai',
      'vi' => 'Vietnamese',
      'id' => 'Indonesian',
      'tr' => 'Turkish',
      _ => code.toUpperCase(),
    };
  }
}
