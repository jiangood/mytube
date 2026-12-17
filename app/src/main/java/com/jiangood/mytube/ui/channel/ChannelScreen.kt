package com.jiangood.mytube.ui.channel

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.AsyncImage
import com.jiangood.mytube.R
import com.jiangood.mytube.data.local.LibraryData
import com.jiangood.mytube.data.model.ChannelDetails
import com.jiangood.mytube.ui.Feedback
import com.jiangood.mytube.ui.components.CompactTabRow
import com.jiangood.mytube.ui.components.ErrorView
import com.jiangood.mytube.ui.components.LoadingView
import com.jiangood.mytube.ui.components.VideoCard
import com.jiangood.mytube.ui.components.VideoGridCard
import com.jiangood.mytube.ui.components.responsiveColumns
import com.jiangood.mytube.ui.components.watchedFractionOf
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.ui.rememberLibraryRepository
import com.jiangood.mytube.ui.subscriberLabel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChannelScreen(
    channelId: String,
    onBack: () -> Unit,
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
) {
    val repository = rememberContentRepository()
    val viewModel: ChannelViewModel = viewModel(
        factory = viewModelFactory { initializer { ChannelViewModel(repository) } },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val library = rememberLibraryRepository()
    val libraryData by library.data.collectAsStateWithLifecycle(initialValue = LibraryData())
    val scope = rememberCoroutineScope()
    val isSubscribed = libraryData.subscriptions.any { it.channelId == channelId }
    val favoriteIds = remember(libraryData.favorites) {
        libraryData.favorites.mapTo(mutableSetOf()) { it.videoId }
    }
    val subscribedMessage = stringResource(R.string.subscribed_channel)
    val unsubscribedMessage = stringResource(R.string.unsubscribed)
    val undoLabel = stringResource(R.string.undo)
    var tab by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(channelId) { viewModel.load(channelId) }

    LaunchedEffect(listState, state.videos.size) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .distinctUntilChanged()
            .collect { index ->
                if (index != null && index >= state.videos.lastIndex - 2) {
                    viewModel.loadMore()
                }
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                title = {
                    Text(
                        text = state.name.ifBlank { stringResource(R.string.channel) },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        },
    ) { padding ->
        when {
            state.loading -> LoadingView(Modifier.padding(padding))

            state.error -> ErrorView(
                message = stringResource(R.string.load_failed),
                onRetry = { viewModel.load(channelId) },
                modifier = Modifier.padding(padding),
            )

            else -> BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                val columns = responsiveColumns(maxWidth)
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item {
                        ChannelHeader(
                            state = state,
                            isSubscribed = isSubscribed,
                            onToggleSubscription = {
                                val wasSubscribed = isSubscribed
                                val details = ChannelDetails(
                                    channelId = channelId,
                                    name = state.name,
                                    avatarUrl = state.avatarUrl,
                                    bannerUrl = state.bannerUrl,
                                    subscriberCount = state.subscriberCount,
                                    description = state.description,
                                )
                                scope.launch {
                                    library.toggleSubscription(details)
                                    if (wasSubscribed) {
                                        Feedback.show(unsubscribedMessage, undoLabel) {
                                            library.toggleSubscription(details)
                                        }
                                    } else {
                                        Feedback.show(subscribedMessage)
                                    }
                                }
                            },
                        )
                    }
                    stickyHeader {
                        Surface(tonalElevation = 1.dp) {
                            CompactTabRow(
                                titles = listOf(
                                    stringResource(R.string.videos),
                                    stringResource(R.string.channel_about),
                                ),
                                selectedIndex = tab,
                                onSelected = { tab = it },
                            )
                        }
                    }
                    if (tab == 0) {
                        if (state.videos.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = stringResource(R.string.channel_no_videos),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                    TextButton(onClick = { viewModel.load(channelId) }) {
                                        Text(stringResource(R.string.refresh))
                                    }
                                }
                            }
                        } else {
                            if (columns == 1) {
                                items(state.videos, key = { it.videoId }) { item ->
                                    VideoCard(
                                        item = item,
                                        onClick = { onVideoClick(item.videoId) },
                                        onChannelClick = onChannelClick,
                                        watchedFraction = watchedFractionOf(
                                            libraryData.progress[item.videoId],
                                            item.durationSeconds,
                                        ),
                                        isFavorite = item.videoId in favoriteIds,
                                    )
                                }
                            } else {
                                items(
                                    state.videos.chunked(columns),
                                    key = { row -> row.first().videoId },
                                ) { row ->
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        row.forEach { item ->
                                            Box(modifier = Modifier.weight(1f)) {
                                                VideoGridCard(
                                                    item = item,
                                                    onClick = { onVideoClick(item.videoId) },
                                                    onChannelClick = onChannelClick,
                                                    watchedFraction = watchedFractionOf(
                                                        libraryData.progress[item.videoId],
                                                        item.durationSeconds,
                                                    ),
                                                    isFavorite = item.videoId in favoriteIds,
                                                )
                                            }
                                        }
                                        repeat(columns - row.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                            if (state.loadingMore) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator()
                                    }
                                }
                            } else if (state.loadMoreError) {
                                item {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.load_more_failed),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        TextButton(onClick = viewModel::loadMore) {
                                            Text(stringResource(R.string.retry))
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            val noDescription = stringResource(R.string.no_description)
                            Text(
                                text = state.description.ifBlank { noDescription },
                                modifier = Modifier.padding(16.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelHeader(
    state: ChannelUiState,
    isSubscribed: Boolean,
    onToggleSubscription: () -> Unit,
) {
    Column {
        if (!state.bannerUrl.isNullOrBlank()) {
            AsyncImage(
                model = state.bannerUrl,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AsyncImage(
                model = state.avatarUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentScale = ContentScale.Crop,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                if (state.subscriberCount > 0) {
                    Text(
                        text = subscriberLabel(state.subscriberCount),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (isSubscribed) {
                FilledTonalButton(onClick = onToggleSubscription) {
                    Text(stringResource(R.string.subscribed))
                }
            } else {
                Button(onClick = onToggleSubscription) {
                    Text(stringResource(R.string.subscribe))
                }
            }
        }
        if (state.description.isNotBlank()) {
            Text(
                text = state.description,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
