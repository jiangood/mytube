package com.jiangood.mytube.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.AsyncImage
import com.jiangood.mytube.R
import com.jiangood.mytube.data.local.LibraryData
import com.jiangood.mytube.data.model.ChannelItem
import com.jiangood.mytube.ui.components.EmptyView
import com.jiangood.mytube.ui.components.ErrorView
import com.jiangood.mytube.ui.components.LoadingView
import com.jiangood.mytube.ui.components.VideoFeed
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.ui.rememberLibraryRepository
import com.jiangood.mytube.ui.subscriberLabel
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    onPlaylistClick: (String) -> Unit,
) {
    val repository = rememberContentRepository()
    val libraryRepository = rememberLibraryRepository()
    val libraryData by libraryRepository.data.collectAsStateWithLifecycle(
        initialValue = LibraryData(),
    )
    val favoriteIds = remember(libraryData.favorites) {
        libraryData.favorites.mapTo(mutableSetOf()) { it.videoId }
    }
    val viewModel: SearchViewModel = viewModel(
        factory = viewModelFactory {
            initializer { SearchViewModel(repository) }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    var showSuggestions by remember { mutableStateOf(true) }
    val suggestionsVisible = showSuggestions &&
        state.query.isNotBlank() &&
        state.suggestions.isNotEmpty()

    BackHandler(enabled = suggestionsVisible) { showSuggestions = false }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    LaunchedEffect(state.requestId) {
        if (state.requestId > 0) listState.scrollToItem(0)
    }

    LaunchedEffect(state.openPlaylistId) {
        val playlistId = state.openPlaylistId ?: return@LaunchedEffect
        viewModel.consumeOpenPlaylist()
        onPlaylistClick(playlistId)
    }

    val resultCount = state.results.size + state.channels.size
    LaunchedEffect(listState, resultCount) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .distinctUntilChanged()
            .collect { index ->
                if (index != null && index >= resultCount - 3) {
                    viewModel.loadNextPage()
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
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = {
                            showSuggestions = true
                            viewModel.onQueryChange(it)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                        label = { Text(stringResource(R.string.search)) },
                        placeholder = { Text(stringResource(R.string.search_hint)) },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { viewModel.clearQuery() }) {
                                    Icon(
                                        Icons.Outlined.Close,
                                        contentDescription = stringResource(R.string.clear_search),
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            imeAction = ImeAction.Search,
                        ),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                            onSearch = {
                                showSuggestions = false
                                focusManager.clearFocus()
                                viewModel.submit()
                            },
                        ),
                    )
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (state.hasSearched) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = state.filter == null,
                        onClick = { viewModel.setFilter(null) },
                        label = { Text(stringResource(R.string.filter_all)) },
                    )
                    FilterChip(
                        selected = state.filter == "videos",
                        onClick = { viewModel.setFilter("videos") },
                        label = { Text(stringResource(R.string.filter_videos)) },
                    )
                    FilterChip(
                        selected = state.filter == "channels",
                        onClick = { viewModel.setFilter("channels") },
                        label = { Text(stringResource(R.string.filter_channels)) },
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (suggestionsVisible) {
                                Modifier.clearAndSetSemantics { }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    when {
                        state.loading -> LoadingView()

                        state.error -> ErrorView(
                            message = stringResource(R.string.load_failed),
                            onRetry = { viewModel.submit() },
                        )

                        state.hasSearched && resultCount == 0 -> EmptyView(
                            text = stringResource(R.string.no_results),
                        )

                        else -> VideoFeed(
                            videos = state.results,
                            onVideoClick = onVideoClick,
                            onChannelClick = onChannelClick,
                            progress = libraryData.progress,
                            favorites = favoriteIds,
                            listState = listState,
                            headerContent = if (state.channels.isNotEmpty()) {
                                {
                                    items(
                                        items = state.channels,
                                        key = { channel -> "channel-${channel.channelId}" },
                                    ) { channel ->
                                        ChannelResultCard(
                                            channel = channel,
                                            onClick = { onChannelClick(channel.channelId) },
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                            extraContent = {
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
                                            TextButton(onClick = viewModel::loadNextPage) {
                                                Text(stringResource(R.string.retry))
                                            }
                                        }
                                    }
                                }
                            },
                        )
                    }
                }

                if (suggestionsVisible) {
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClickLabel = stringResource(R.string.close),
                            ) { showSuggestions = false },
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 4.dp),
                        ) {
                            items(state.suggestions, key = { it }) { suggestion ->
                                ListItem(
                                    headlineContent = { Text(suggestion) },
                                    leadingContent = {
                                        Icon(Icons.Outlined.Search, contentDescription = null)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            showSuggestions = false
                                            focusManager.clearFocus()
                                            viewModel.useSuggestion(suggestion)
                                        },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelResultCard(
    channel: ChannelItem,
    onClick: () -> Unit,
) {
    val subscribers = if (channel.subscriberCount > 0) {
        subscriberLabel(channel.subscriberCount)
    } else {
        null
    }
    val subtitle = listOfNotNull(
        subscribers,
        channel.description.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    ListItem(
        headlineContent = {
            Text(
                text = channel.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = if (subtitle.isNotBlank()) {
            {
                Text(
                    text = subtitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            null
        },
        leadingContent = {
            AsyncImage(
                model = channel.avatarUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentScale = ContentScale.Crop,
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    )
    HorizontalDivider()
}
