package com.jiangood.mytube.ui.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.AsyncImage
import com.jiangood.mytube.R
import com.jiangood.mytube.data.local.LibraryData
import com.jiangood.mytube.playback.PlaybackQueue
import com.jiangood.mytube.ui.components.EmptyView
import com.jiangood.mytube.ui.components.ErrorView
import com.jiangood.mytube.ui.components.LoadingView
import com.jiangood.mytube.ui.components.VideoCard
import com.jiangood.mytube.ui.playlistCountLabel
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.ui.rememberLibraryRepository
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistScreen(
    playlistId: String,
    onBack: () -> Unit,
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
) {
    val repository = rememberContentRepository()
    val libraryRepository = rememberLibraryRepository()
    val libraryData by libraryRepository.data.collectAsStateWithLifecycle(
        initialValue = LibraryData(),
    )
    val favoriteIds = libraryData.favorites.mapTo(mutableSetOf()) { it.videoId }
    val viewModel: PlaylistViewModel = viewModel(
        factory = viewModelFactory { initializer { PlaylistViewModel(repository) } },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    LaunchedEffect(playlistId) { viewModel.load(playlistId) }
    LaunchedEffect(listState, state.items.size) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .distinctUntilChanged()
            .collect { index ->
                if (index != null && index >= state.items.lastIndex - 2) {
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
                        text = state.details?.name ?: stringResource(R.string.playlist),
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
                message = stringResource(R.string.error_generic),
                onRetry = { viewModel.load(playlistId) },
                modifier = Modifier.padding(padding),
            )
            state.items.isEmpty() -> EmptyView(
                text = stringResource(R.string.no_results),
                modifier = Modifier.padding(padding),
            )
            else -> LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                item {
                    PlaylistHeader(
                        state = state,
                        onPlayAll = {
                            val ids = state.items.map { it.videoId }
                            if (ids.isNotEmpty()) {
                                PlaybackQueue.start(ids)
                                onVideoClick(ids.first())
                            }
                        },
                        onChannelClick = onChannelClick,
                    )
                }
                itemsIndexed(state.items, key = { _, item -> item.videoId }) { index, item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = (index + 1).toString(),
                            modifier = Modifier
                                .width(32.dp)
                                .padding(start = 8.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        VideoCard(
                            item = item,
                            onClick = {
                                PlaybackQueue.start(
                                    state.items.map { it.videoId },
                                    index,
                                )
                                onVideoClick(item.videoId)
                            },
                            onChannelClick = onChannelClick,
                            modifier = Modifier.weight(1f),
                            isFavorite = item.videoId in favoriteIds,
                        )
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
        }
    }
}

@Composable
private fun PlaylistHeader(
    state: PlaylistUiState,
    onPlayAll: () -> Unit,
    onChannelClick: (String) -> Unit,
) {
    val details = state.details ?: return
    Column(modifier = Modifier.padding(16.dp)) {
        Row {
            AsyncImage(
                model = details.thumbnailUrl,
                contentDescription = null,
                modifier = Modifier
                    .width(140.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentScale = ContentScale.Crop,
            )
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(
                    text = details.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!details.uploader.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.playlist_by, details.uploader),
                        modifier = Modifier.clickable {
                            details.uploaderId?.let(onChannelClick)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (details.streamCount > 0) {
                    Text(
                        text = playlistCountLabel(details.streamCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Button(
            onClick = onPlayAll,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
        ) {
            Icon(Icons.Outlined.PlayArrow, contentDescription = null)
            Text(
                text = stringResource(R.string.play_all),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}
