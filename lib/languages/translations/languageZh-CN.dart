import 'package:mytube/languages/languages.dart';

class LanguageZhCN extends Languages {

  // Introduction Screens
  @override
  String get labelAppWelcome => "欢迎来到";
  @override
  String get labelNext => "下一步";
  // Bottom Navigation Bar
  @override
  String get labelHome => "主页";
  @override
  String get labelDownloads => "下载";
  @override
  String get labelMore => "更多";

  // Home Screen
  @override
  String get labelTrending => "热门";
  @override
  String get labelFavorites => "收藏";
  // Downloads Screen
  @override
  String get labelDownloading => "下载中";
  @override
  String get labelCancelled => "已取消";
  @override
  String get labelCompleted => "已完成";

  // Download Status/Error Messages
  @override
  String get labelDownloadStarting => "开始下载...";
  // Media Screen
  @override
  String get labelVideos => "视频";
  // Navigate Screen
  @override
  String get labelSearchYoutube => "搜索 YouTube...";

  // More Screen
  @override
  String get labelSettings => "设置";
  @override
  String get labelTheme => "主题";
  @override
  String get labelUseSystemTheme => "跟随系统";
  @override
  String get labelUseSystemThemeJustification =>
    "启用/禁用 跟随系统主题";
  @override
  String get labelEnableDarkTheme => "启用深色主题";
  @override
  String get labelEnableDarkThemeJustification =>
    "默认启用深色主题";
  @override
  String get labelVideoFolder => "视频文件夹";
  @override
  String get labelBackup => "备份";
  @override
  String get labelRestore => "恢复";
  // Player Settings
  @override
  String get labelPlayerSettings => "播放器设置";
  // Common Words (One word labels)
  @override
  String get labelSystem => "系统";
  @override
  String get labelShare => "分享";
  @override
  String get labelVideo => "视频";
  @override
  String get labelDownload => "下载";
  @override
  String get labelPlaylist => "播放列表";
  @override
  String get labelVersion => "版本";
  @override
  String get labelCancel => "取消";
  @override
  String get labelGeneral => "通用";
  @override
  String get labelLibrary => "库";
  @override
  String get labelCreate => "创建";
  @override
  String get labelPlaylists => "播放列表";
  @override
  String get labelQuality => "画质";
  @override
  String get labelSubscribe => "订阅";

  // Other Translations
  @override
  String get labelNoFavoriteVideos => '没有已收藏的视频';
  @override
  String get labelNoFavoriteVideosDescription => '这里将会出现已收藏的视频';
  @override
  String get labelNoSubscriptions => '没有已订阅的内容';
  @override
  String get labelNoSubscriptionsDescription => '点击上面的按钮显示推荐的频道！';
  @override
  String get labelNoPlaylists => '没有播放列表';
  @override
  String get labelNoPlaylistsDescription => '这里将会出现已保存的视频或播放列表';
  @override
  String get labelSearch => '搜索';
  @override
  String get labelSubscriptions => '订阅';
  @override
  String get labelNoDownloadsCanceled => '没有已取消的下载任务';
  @override
  String get labelNoDownloadsCanceledDescription => '好消息！如果您取消下载或下载时出现问题，您可以从这里查看';
  @override
  String get labelNoDownloadsYet => '没有已下载的内容';
  @override
  String get labelNoDownloadsYetDescription => '可以搜索一些你感兴趣的内容并下载，他们将会出现在此处';
  @override
  String get labelYourQueueIsEmpty => '你的队列为空';
  @override
  String get labelYourQueueIsEmptyDescription => '可以尝试搜索并下载您感兴趣的内容';
  @override
  String get labelQueue => '队列';
  @override
  String get labelSearchDownloads => '搜索下载的内容';
  @override
  String get labelWatchHistory => '观看历史';
  @override
  String get labelWatchHistoryDescription => '查看你看过的视频';
  @override
  String get labelBackupAndRestore => '备份与恢复';
  @override
  String get labelBackupAndRestoreDescription => '保存或恢复你的本地数据';
  @override
  String get labelMytubeLink => 'MyTube 链接';
  @override
  String get labelMytubeLinkDescription => '允许 MyTube 浏览器扩展检测此设备';
  @override
  String get labelSeeMore => '查看更多';
  @override
  String get labelPleaseWaitAMoment => '请稍等';
  @override
  String get labelWeAreDone => '已完成';
  @override
  String get labelEnjoyTheApp => '使用愉快';
  @override
  String get labelMytubeIsBackDescription => 'MyTube 已回归！更干净的外观和一系列功能，尽情观看视频吧！';
  @override
  String get labelLetsGo => '开始吧';
  @override
  String get labelPoweredBy => 'Powered by';
  @override
  String get labelGetStarted => '开始';
  @override
  String get labelAllowUsToHave => '允许我们获取';
  @override
  String get labelStorageRead => '访问\n存储';
  @override
  String get labelStorageReadDescription => '允许访问存储空间，以便 MyTube 保存下载的视频';
  @override
  String get labelContinue => '继续';
  @override
  String get labelAllowStorageRead => '允许访问存储';
  @override
  String get labelSelectYourPreferred => '选择您的首选';
  @override
  String get labelLight => '浅色';
  @override
  String get labelDark => '深色';
  @override
  String get labelSimultaneousDownloads => '同时下载数量';
  @override
  String get labelSimultaneousDownloadsDescription => '设置同时下载的数量';
  @override
  String get labelItems => '项目';
  @override
  String get labelCurrent => '当前';
  @override
  String get labelPauseWatchHistory => '暂停记录播放历史';
  @override
  String get labelPauseWatchHistoryDescription => '暂停时，播放的历史记录不会保存到历史记录列表中';
  @override
  String get labelLockNavigationBar => '锁定导航栏';
  @override
  String get labelLockNavigationBarDescription => '锁定导航栏，使其不会在滚动时自动隐藏和显示';
  @override
  String get labelBackgroundListening => '后台听视频';
  @override
  String get labelBackgroundListeningDescription => '应用最小化时自动切换到后台听，仅播放当前视频的声音';
  @override
  String get labelHomeScreen => '主页';
  @override
  String get labelHomeScreenDescription => '打开App时更改默认显示的页面';
  @override
  String get labelAbout => '关于';
  String get labelAboutDescription => '许可证、版本与项目信息';
  @override
  String get labelPages => '页面';
  @override
  String get labelClearWatchHistory => '清除播放历史记录';
  @override
  String get labelClearWatchHistoryDescription =>  '您即将删除所有观看播放记录视频，此操作无法撤消，是否继续？';
  @override
  String get labelDelete => '删除';
  @override
  String get labelAppUpdate => '应用更新';
  @override
  String get labelWhatsNew => '新增功能';
  @override
  String get labelLater => '稍后';
  @override
  String get labelUpdate => '更新';
  @override
  String get labelUnsubscribe => '取消订阅';
  @override
  String get labelLoading => '加载中';
  @override
  String get labelVideoDownloadDescription =>  '从列表中选择视频质量并下载';
  @override
  String get labelCurrentQuality => '当前画质';
  @override
  String get labelFastStreamingOptions => '快速流媒体选项';
  @override
  String get labelStreamingOptions => '流选项';
  @override
  String get labelComments => '评论';
  @override
  String get labelPinned => '置顶';
  @override
  String get labelLikedByAuthor => '作者点赞';
  @override
  String get labelDescription => '描述';
  @override
  String get labelViews => '播放次数';
  @override
  String get labelPlayingNextIn => '接下来播放';
  @override
  String playingNextIn(int seconds) => '$seconds 秒后播放';
  @override
  String get labelPlayNow => '现在播放';
  @override
  String get labelLoadingPlaylist => '正在加载播放列表';
  @override
  String get labelPlaylistReachedTheEnd => '播放列表已结束';
  @override
  String get labelLiked => '喜欢';
  @override
  String get labelLike => '喜欢';
  @override
  String get labelVideoRemovedFromFavorites => '视频已从收藏夹移除';
  @override
  String get labelVideoAddedToFavorites => '视频已添加至收藏夹';
  @override
  String get labelDownloaded => '已下载';
  @override
  String get labelCreatePlaylist => '创建播放列表';
  @override
  String get labelAddVideoToPlaylist => '将视频添加到播放列表';
  @override
  String get labelBackupDescription => '将所有本地数据备份到一个文件中，以便以后进行恢复';
  @override
  String get labelBackupCreated => '备份已创建';
  @override
  String get labelBackupRestored => '备份已恢复';
  @override
  String get labelRestoreDescription => '从备份文件中恢复所有数据';
  @override
  String get labelChannelSuggestions => '推荐的频道';
  @override
  String get labelFetchingChannels => '正在获取频道';
  @override
  String get labelShareVideo => '分享视频';
  @override
  String get labelShareDescription => '分享给朋友或分享至其他平台';
  @override
  String get labelRemoveFromPlaylists => '从播放列表移除';
  @override
  String get labelThisActionCannotBeUndone => '此操作不能撤消';
  @override
  String get labelAddVideoToPlaylistDescription => '添加到现有或新的视频播放列表';
  @override
  String get labelAddToPlaylists => '添加到播放列表';
  @override
  String get labelEditableOnceSaved => '保存后可编辑';
  @override
  String get labelPlaylistRemoved => '播放列表已删除';
  @override
  String get labelPlaylistSaved => '播放列表已保存';
  @override
  String get labelRemoveFromFavorites => '从收藏夹中删除';
  @override
  String get labelRemoveFromFavoritesDescription => '从收藏夹中移除此视频';
  @override
  String get labelSaveToFavorites => '保存到收藏夹';
  @override
  String get labelSaveToFavoritesDescription => '将视频添加到您的收藏列表中';
  @override
  String get labelSharePlaylist => '分享播放列表';
  @override
  String get labelRemoveThisVideoFromThisList => '从这个列表中移除这个视频';
  @override
  String get labelPlaylistName => '播放列表名称';
  @override
  String get labelCreateVideoPlaylist => '创建视频播放列表';
  @override
  String get labelSearchFilters => '搜索筛选';
  @override
  String get labelContains => '包含';
  @override
  String get labelPlaybackSpeed => '回放速度';
  // 定时关闭
  @override
  String get labelSleepTimer => '定时关闭';
  @override
  String get labelSleepTimerDescription => '到达设定时间后自动暂停播放';
  @override
  String get labelSleepTimerOff => '关闭定时';
  @override
  String get labelStopAfterCurrent => '播完再停';
  @override
  String get labelMinuteShort => '分钟';
  @override
  String get labelMinutesLeft => '分钟后关闭';
}
