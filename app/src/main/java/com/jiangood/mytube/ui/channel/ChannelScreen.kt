package com.jiangood.mytube.ui.channel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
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
import com.jiangood.mytube.data.model.ChannelDetails
import com.jiangood.mytube.ui.components.EmptyView
import com.jiangood.mytube.ui.components.ErrorView
import com.jiangood.mytube.ui.components.LoadingView
import com.jiangood.mytube.ui.components.VideoCard
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.ui.rememberLibraryRepository
import com.jiangood.mytube.util.Formats
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelScreen(
    channelId: String,
    onBack: () -> Unit,
    onVideoClick: (String) -> Unit,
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

            state.error != null -> ErrorView(
                message = state.error ?: stringResource(R.string.error_generic),
                onRetry = { viewModel.load(channelId) },
                modifier = Modifier.padding(padding),
            )

            state.videos.isEmpty() -> EmptyView(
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
                    ChannelHeader(
                        state = state,
                        isSubscribed = isSubscribed,
                        onToggleSubscription = {
                            scope.launch {
                                library.toggleSubscription(
                                    ChannelDetails(
                                        channelId = channelId,
                                        name = state.name,
                                        avatarUrl = state.avatarUrl,
                                        bannerUrl = state.bannerUrl,
                                        subscriberCount = state.subscriberCount,
                                        description = state.description,
                                    ),
                                )
                            }
                        },
                    )
                }
                items(state.videos, key = { it.videoId }) { item ->
                    VideoCard(item = item, onClick = { onVideoClick(item.videoId) })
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
                    .height(120.dp),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp)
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
                        text = stringResource(
                            R.string.subscribers,
                            Formats.compactCount(state.subscriberCount),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            FilledTonalButton(onClick = onToggleSubscription) {
                Text(
                    stringResource(
                        if (isSubscribed) R.string.subscribed else R.string.subscribe,
                    ),
                )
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
        Text(
            text = stringResource(R.string.videos),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}
