package com.jiangood.mytube.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.AsyncImage
import com.jiangood.mytube.R
import com.jiangood.mytube.data.local.StoredArticle
import com.jiangood.mytube.data.local.StoredChannel
import com.jiangood.mytube.data.local.StoredVideo
import com.jiangood.mytube.data.local.toVideoItem
import com.jiangood.mytube.ui.components.EmptyView
import com.jiangood.mytube.ui.components.VideoCard
import com.jiangood.mytube.ui.rememberLibraryRepository
import com.jiangood.mytube.ui.subscriberLabel
import com.jiangood.mytube.util.Formats

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    onArticleClick: (String) -> Unit,
    onSettingsClick: () -> Unit,
) {
    val repository = rememberLibraryRepository()
    val viewModel: LibraryViewModel = viewModel(
        factory = viewModelFactory { initializer { LibraryViewModel(repository) } },
    )
    val data by viewModel.data.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showClearHistory by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_library)) },
                actions = {
                    if (tab == 0 && data.history.isNotEmpty()) {
                        IconButton(onClick = { showClearHistory = true }) {
                            Icon(
                                Icons.Outlined.DeleteSweep,
                                contentDescription = stringResource(R.string.clear_history),
                            )
                        }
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
                    text = { Text(stringResource(R.string.history)) },
                )
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text(stringResource(R.string.favorites)) },
                )
                Tab(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    text = { Text(stringResource(R.string.articles)) },
                )
                Tab(
                    selected = tab == 3,
                    onClick = { tab = 3 },
                    text = { Text(stringResource(R.string.subscriptions)) },
                )
            }
            when (tab) {
                0 -> VideoList(
                    videos = data.history,
                    emptyText = stringResource(R.string.no_history),
                    progress = data.progress,
                    onVideoClick = onVideoClick,
                    onChannelClick = onChannelClick,
                )
                1 -> VideoList(
                    videos = data.favorites,
                    emptyText = stringResource(R.string.no_favorites),
                    progress = data.progress,
                    onVideoClick = onVideoClick,
                    onChannelClick = onChannelClick,
                    onRemove = viewModel::removeFavorite,
                )
                2 -> ArticleList(
                    articles = data.savedArticles,
                    onArticleClick = onArticleClick,
                    onRemove = viewModel::removeSavedArticle,
                )
                else -> SubscriptionList(
                    subscriptions = data.subscriptions,
                    onChannelClick = onChannelClick,
                )
            }
        }
    }

    if (showClearHistory) {
        AlertDialog(
            onDismissRequest = { showClearHistory = false },
            title = { Text(stringResource(R.string.confirm_clear_history_title)) },
            text = { Text(stringResource(R.string.confirm_clear_history_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearHistory = false
                        viewModel.clearHistory()
                    },
                ) {
                    Text(stringResource(R.string.clear_history))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistory = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun VideoList(
    videos: List<StoredVideo>,
    emptyText: String,
    progress: Map<String, Long>,
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    onRemove: ((String) -> Unit)? = null,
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
                    )
                }
                if (onRemove != null) {
                    IconButton(onClick = { onRemove(video.videoId) }) {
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
private fun ArticleList(
    articles: List<StoredArticle>,
    onArticleClick: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    if (articles.isEmpty()) {
        EmptyView(text = stringResource(R.string.no_articles))
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(articles, key = { it.article.videoId }) { stored ->
            val article = stored.article
            val savedDate = Formats.uploadDate(epochMillis = stored.savedAt, fallback = null)
            val meta = listOfNotNull(
                article.uploader?.takeIf { it.isNotBlank() },
                if (article.readingMinutes > 0) {
                    stringResource(R.string.article_read_time, article.readingMinutes)
                } else {
                    null
                },
                savedDate,
            ).joinToString(" · ")
            ListItem(
                headlineContent = {
                    Text(
                        text = article.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                supportingContent = {
                    if (meta.isNotEmpty()) {
                        Text(
                            text = meta,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                leadingContent = {
                    AsyncImage(
                        model = article.thumbnailUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .size(width = 96.dp, height = 54.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentScale = ContentScale.Crop,
                    )
                },
                trailingContent = {
                    IconButton(onClick = { onRemove(article.videoId) }) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.remove),
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onArticleClick(article.videoId) },
            )
            HorizontalDivider()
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
