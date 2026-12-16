package com.jiangood.mytube.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.jiangood.mytube.data.local.toVideoItem
import com.jiangood.mytube.ui.Feedback
import com.jiangood.mytube.ui.components.EmptyView
import com.jiangood.mytube.ui.components.ErrorView
import com.jiangood.mytube.ui.components.LoadingView
import com.jiangood.mytube.ui.components.VideoCard
import com.jiangood.mytube.ui.components.VideoGridFeed
import com.jiangood.mytube.ui.components.VideoGridSkeleton
import com.jiangood.mytube.ui.downloads.DownloadsTab
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.ui.rememberDownloadRepository
import com.jiangood.mytube.ui.rememberLibraryRepository
import com.jiangood.mytube.ui.subscriberLabel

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
    val removedFromFavorites = stringResource(R.string.removed_from_favorites)
    val undoLabel = stringResource(R.string.undo)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var downloadsSubTab by rememberSaveable { mutableIntStateOf(0) }
    var showClearFinished by remember { mutableStateOf(false) }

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
                    IconButton(onClick = onDiscoverClick) {
                        Icon(
                            Icons.Outlined.Shuffle,
                            contentDescription = stringResource(R.string.discover_title),
                        )
                    }
                    IconButton(onClick = onSearchClick) {
                        Icon(
                            Icons.Outlined.Search,
                            contentDescription = stringResource(R.string.search),
                        )
                    }
                    IconButton(onClick = onSettingsClick) {
                        Icon(
                            Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.settings),
                        )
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
                                    state.loading && state.feed.isEmpty() -> VideoGridSkeleton()
                                    state.error && state.feed.isEmpty() -> ErrorView(
                                        message = stringResource(R.string.error_generic),
                                        onRetry = viewModel::refresh,
                                    )
                                    state.feed.isEmpty() -> EmptyView(
                                        text = stringResource(R.string.home_subscriptions_empty),
                                    )
                                    else -> VideoGridFeed(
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
                )
                2 -> DownloadsTab(
                    tasks = downloadTasks,
                    repository = downloadRepository,
                    subTab = downloadsSubTab,
                    onSubTabChange = { downloadsSubTab = it },
                    onOpen = onDownloadOpen,
                )
                3 -> VideoList(
                    videos = libraryData.favorites,
                    emptyText = stringResource(R.string.no_favorites),
                    progress = libraryData.progress,
                    favoriteIds = favoriteIds,
                    onVideoClick = onVideoClick,
                    onChannelClick = onChannelClick,
                    onRemove = { video ->
                        viewModel.removeFavorite(video.videoId)
                        Feedback.show(removedFromFavorites, undoLabel) {
                            libraryRepository.toggleFavorite(video.toVideoItem())
                        }
                    },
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
private fun HomeTabLabel(textRes: Int) {
    // Four equal tabs leave little horizontal room on a narrow phone, so long
    // English labels step down a bit instead of wrapping to a second line.
    Text(
        text = stringResource(textRes),
        autoSize = TextAutoSize.StepBased(
            minFontSize = 10.sp,
            maxFontSize = MaterialTheme.typography.titleSmall.fontSize,
        ),
        maxLines = 1,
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
            Text(stringResource(R.string.search_hint))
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
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    onRemove: ((StoredVideo) -> Unit)? = null,
) {
    if (videos.isEmpty()) {
        EmptyView(text = emptyText)
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(videos, key = { it.videoId }) { video ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.weight(1f)) {
                    val durationMs = video.durationSeconds * 1000L
                    val watched = progress[video.videoId]
                        ?.takeIf { durationMs > 0 }
                        ?.let { (it.toFloat() / durationMs).coerceIn(0f, 1f) }
                    VideoCard(
                        item = video.toVideoItem(),
                        onClick = { onVideoClick(video.videoId) },
                        onChannelClick = onChannelClick,
                        watchedFraction = watched,
                        isFavorite = video.videoId in favoriteIds,
                    )
                }
                if (onRemove != null) {
                    IconButton(onClick = { onRemove(video) }) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.remove),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubscriptionList(
    subscriptions: List<StoredChannel>,
    onChannelClick: (String) -> Unit,
) {
    if (subscriptions.isEmpty()) {
        EmptyView(text = stringResource(R.string.no_subscriptions))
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
