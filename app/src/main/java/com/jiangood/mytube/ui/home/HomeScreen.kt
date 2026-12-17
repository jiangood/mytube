package com.jiangood.mytube.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.AsyncImage
import com.jiangood.mytube.R
import com.jiangood.mytube.data.download.DownloadStatus
import com.jiangood.mytube.data.download.DownloadTask
import com.jiangood.mytube.data.local.StoredChannel
import com.jiangood.mytube.data.local.StoredVideo
import com.jiangood.mytube.data.local.WatchHistoryEntry
import com.jiangood.mytube.data.local.toVideoItem
import com.jiangood.mytube.ui.components.EmptyView
import com.jiangood.mytube.ui.components.ErrorView
import com.jiangood.mytube.ui.components.LoadingView
import com.jiangood.mytube.ui.components.VideoCard
import com.jiangood.mytube.ui.components.VideoFeed
import com.jiangood.mytube.ui.components.VideoListSkeleton
import com.jiangood.mytube.ui.Feedback
import com.jiangood.mytube.ui.components.watchedFractionOf
import com.jiangood.mytube.ui.downloads.DownloadsTab
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.ui.rememberDownloadRepository
import com.jiangood.mytube.ui.rememberLibraryRepository
import com.jiangood.mytube.ui.subscriberLabel
import com.jiangood.mytube.util.Formats

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    onSettingsClick: () -> Unit,
    onSearchClick: () -> Unit,
    onDiscoverClick: () -> Unit,
    onDownloadOpen: (DownloadTask) -> Unit,
) {
    val contentRepository = rememberContentRepository()
    val libraryRepository = rememberLibraryRepository()
    val downloadRepository = rememberDownloadRepository()
    val viewModel: HomeViewModel = viewModel(
        factory = viewModelFactory {
            initializer { HomeViewModel(contentRepository, libraryRepository) }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val libraryData by viewModel.libraryData.collectAsStateWithLifecycle()
    val downloadTasks by downloadRepository.tasks.collectAsStateWithLifecycle()
    val favoriteIds = libraryData.favorites.mapTo(mutableSetOf()) { it.videoId }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var downloadsSubTab by rememberSaveable { mutableIntStateOf(0) }
    var showClearFinished by remember { mutableStateOf(false) }
    var showOverflow by remember { mutableStateOf(false) }
    // The history panel starts collapsed and only expands from the top bar.
    var showHistory by remember { mutableStateOf(false) }
    val watchHistoryCleared = stringResource(R.string.watch_history_cleared)

    // Restart anything left queued after a process death or a service timeout,
    // just like visiting the downloads screen used to.
    LaunchedEffect(Unit) { downloadRepository.resume() }

    val stoppableDownloads = downloadTasks.filter {
        it.status == DownloadStatus.QUEUED ||
            it.status == DownloadStatus.DOWNLOADING ||
            (it.status == DownloadStatus.ERROR && it.waitingForNetwork)
    }
    val resumableDownloads = downloadTasks.filter {
        it.status == DownloadStatus.CANCELED || it.status == DownloadStatus.ERROR
    }
    val completedDownloads = downloadTasks.filter {
        it.status == DownloadStatus.COMPLETED
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    if (tab == 0) {
                        IconButton(onClick = viewModel::refresh) {
                            Icon(
                                Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.refresh),
                            )
                        }
                    }
                    if (tab == 2) {
                        if (downloadsSubTab == 0) {
                            if (stoppableDownloads.isNotEmpty()) {
                                IconButton(onClick = downloadRepository::pauseAll) {
                                    Icon(
                                        Icons.Filled.Pause,
                                        contentDescription = stringResource(
                                            R.string.downloads_pause_all,
                                        ),
                                    )
                                }
                            }
                            if (resumableDownloads.isNotEmpty()) {
                                IconButton(onClick = downloadRepository::resumeAll) {
                                    Icon(
                                        Icons.Filled.PlayArrow,
                                        contentDescription = stringResource(
                                            R.string.downloads_resume_all,
                                        ),
                                    )
                                }
                            }
                        } else if (completedDownloads.isNotEmpty()) {
                            IconButton(onClick = { showClearFinished = true }) {
                                Icon(
                                    Icons.Outlined.DeleteSweep,
                                    contentDescription = stringResource(R.string.clear_completed),
                                )
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { showHistory = true }) {
                            Icon(
                                Icons.Outlined.History,
                                contentDescription = stringResource(R.string.playback_history),
                            )
                        }
                        DropdownMenu(
                            expanded = showHistory,
                            onDismissRequest = { showHistory = false },
                            modifier = Modifier
                                .widthIn(min = 280.dp, max = 340.dp)
                                .heightIn(max = 420.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.playback_history),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                if (libraryData.watchHistory.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            viewModel.clearWatchHistory()
                                            Feedback.show(watchHistoryCleared)
                                            showHistory = false
                                        },
                                    ) {
                                        Icon(
                                            Icons.Outlined.DeleteSweep,
                                            contentDescription = stringResource(
                                                R.string.clear_watch_history,
                                            ),
                                        )
                                    }
                                }
                            }
                            if (libraryData.watchHistory.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.watch_history_empty),
                                    modifier = Modifier.padding(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 4.dp,
                                        bottom = 16.dp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .heightIn(max = 360.dp)
                                        .verticalScroll(rememberScrollState()),
                                ) {
                                    libraryData.watchHistory.forEach { entry ->
                                        HistoryRow(
                                            entry = entry,
                                            onClick = {
                                                showHistory = false
                                                onVideoClick(entry.videoId)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    IconButton(onClick = onSearchClick) {
                        Icon(
                            Icons.Outlined.Search,
                            contentDescription = stringResource(R.string.search),
                        )
                    }
                    Box {
                        IconButton(onClick = { showOverflow = true }) {
                            Icon(
                                Icons.Outlined.MoreVert,
                                contentDescription = stringResource(R.string.more),
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflow,
                            onDismissRequest = { showOverflow = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.discover_title)) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Outlined.Shuffle,
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    showOverflow = false
                                    onDiscoverClick()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.clear_watch_history)) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Outlined.DeleteSweep,
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    showOverflow = false
                                    viewModel.clearWatchHistory()
                                    Feedback.show(watchHistoryCleared)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.settings)) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Outlined.Settings,
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    showOverflow = false
                                    onSettingsClick()
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    text = { HomeTabLabel(R.string.nav_home) },
                )
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { HomeTabLabel(R.string.subscriptions) },
                )
                Tab(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    text = { HomeTabLabel(R.string.nav_downloads) },
                )
                Tab(
                    selected = tab == 3,
                    onClick = { tab = 3 },
                    text = { HomeTabLabel(R.string.favorites) },
                )
            }
            when (tab) {
                0 -> {
                    when {
                        !state.loaded -> LoadingView()
                        state.subscriptions.isEmpty() -> WelcomeView(
                            onSearch = onSearchClick,
                            onDiscover = onDiscoverClick,
                        )
                        else -> {
                            PullToRefreshBox(
                                isRefreshing = state.loading && state.feed.isNotEmpty(),
                                onRefresh = viewModel::refresh,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                when {
                                    state.loading && state.feed.isEmpty() -> VideoListSkeleton()
                                    state.error && state.feed.isEmpty() -> ErrorView(
                                        message = stringResource(R.string.load_failed),
                                        onRetry = viewModel::refresh,
                                    )
                                    state.feed.isEmpty() -> EmptyView(
                                        text = stringResource(R.string.home_subscriptions_empty),
                                        actionLabel = stringResource(R.string.refresh),
                                        onAction = viewModel::refresh,
                                    )
                                    else -> VideoFeed(
                                        videos = state.feed,
                                        onVideoClick = onVideoClick,
                                        onChannelClick = onChannelClick,
                                        progress = libraryData.progress,
                                        favorites = favoriteIds,
                                    )
                                }
                            }
                        }
                    }
                }
                1 -> SubscriptionList(
                    subscriptions = libraryData.subscriptions,
                    onChannelClick = onChannelClick,
                    onSearchClick = onSearchClick,
                )
                2 -> DownloadsTab(
                    tasks = downloadTasks,
                    repository = downloadRepository,
                    subTab = downloadsSubTab,
                    onSubTabChange = { downloadsSubTab = it },
                    onOpen = onDownloadOpen,
                    onBrowse = onSearchClick,
                )
                3 -> VideoList(
                    videos = libraryData.favorites,
                    emptyText = stringResource(R.string.no_favorites),
                    emptyActionLabel = stringResource(R.string.search),
                    progress = libraryData.progress,
                    favoriteIds = favoriteIds,
                    onVideoClick = onVideoClick,
                    onChannelClick = onChannelClick,
                    onEmptyAction = onSearchClick,
                )
            }
        }
    }

    if (showClearFinished) {
        AlertDialog(
            onDismissRequest = { showClearFinished = false },
            title = { Text(stringResource(R.string.clear_finished_title)) },
            text = { Text(stringResource(R.string.clear_finished_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearFinished = false
                        downloadRepository.clearFinished()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(stringResource(R.string.clear_completed))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearFinished = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun HistoryRow(
    entry: WatchHistoryEntry,
    onClick: () -> Unit,
) {
    val title = entry.title.ifBlank { entry.videoId }
    val meta = buildList {
        entry.uploader?.takeIf { it.isNotBlank() }?.let(::add)
        Formats.relativeTime(entry.watchedAt, null)?.let(::add)
    }.joinToString(" · ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = entry.thumbnailUrl,
            contentDescription = null,
            modifier = Modifier
                .width(84.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentScale = ContentScale.Crop,
        )
        Column(
            modifier = Modifier
                .padding(start = 12.dp)
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun HomeTabLabel(textRes: Int) {
    // Four equal tabs leave little horizontal room on a narrow phone, so long
    // English labels step down instead of wrapping; never go below 12sp.
    Text(
        text = stringResource(textRes),
        autoSize = TextAutoSize.StepBased(
            minFontSize = 12.sp,
            maxFontSize = MaterialTheme.typography.titleSmall.fontSize,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun WelcomeView(
    onSearch: () -> Unit,
    onDiscover: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.home_welcome_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.home_welcome_body),
            modifier = Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onSearch,
            modifier = Modifier.padding(top = 20.dp),
        ) {
            Text(stringResource(R.string.search))
        }
        TextButton(
            onClick = onDiscover,
            modifier = Modifier.padding(top = 4.dp),
        ) {
            Text(stringResource(R.string.discover_title))
        }
    }
}

@Composable
private fun VideoList(
    videos: List<StoredVideo>,
    emptyText: String,
    progress: Map<String, Long>,
    favoriteIds: Set<String> = emptySet(),
    emptyActionLabel: String? = null,
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    onEmptyAction: (() -> Unit)? = null,
) {
    if (videos.isEmpty()) {
        EmptyView(
            text = emptyText,
            actionLabel = emptyActionLabel,
            onAction = onEmptyAction,
        )
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(videos, key = { it.videoId }) { video ->
            VideoCard(
                item = video.toVideoItem(),
                onClick = { onVideoClick(video.videoId) },
                onChannelClick = onChannelClick,
                watchedFraction = watchedFractionOf(
                    progress[video.videoId],
                    video.durationSeconds,
                ),
                isFavorite = video.videoId in favoriteIds,
            )
        }
    }
}

@Composable
private fun SubscriptionList(
    subscriptions: List<StoredChannel>,
    onChannelClick: (String) -> Unit,
    onSearchClick: () -> Unit,
) {
    if (subscriptions.isEmpty()) {
        EmptyView(
            text = stringResource(R.string.no_subscriptions),
            actionLabel = stringResource(R.string.search),
            onAction = onSearchClick,
        )
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(subscriptions, key = { it.channelId }) { channel ->
            ListItem(
                headlineContent = { Text(channel.name) },
                supportingContent = {
                    if (channel.subscriberCount > 0) {
                        Text(subscriberLabel(channel.subscriberCount))
                    }
                },
                leadingContent = {
                    AsyncImage(
                        model = channel.avatarUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentScale = ContentScale.Crop,
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onChannelClick(channel.channelId) },
            )
            HorizontalDivider()
        }
    }
}
