package com.jiangood.mytube.ui.discover

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jiangood.mytube.R
import com.jiangood.mytube.data.local.LibraryData
import com.jiangood.mytube.ui.components.EmptyView
import com.jiangood.mytube.ui.components.ErrorView
import com.jiangood.mytube.ui.components.LoadingView
import com.jiangood.mytube.ui.components.VideoGridFeed
import com.jiangood.mytube.ui.components.VideoGridSkeleton
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.ui.rememberLibraryRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    onBack: () -> Unit,
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
) {
    val contentRepository = rememberContentRepository()
    val libraryRepository = rememberLibraryRepository()
    val viewModel: DiscoverViewModel = viewModel(
        factory = viewModelFactory {
            initializer { DiscoverViewModel(contentRepository, libraryRepository) }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val libraryData by libraryRepository.data.collectAsStateWithLifecycle(
        initialValue = LibraryData(),
    )
    val favoriteIds = remember(libraryData.favorites) {
        libraryData.favorites.mapTo(mutableSetOf()) { it.videoId }
    }
    val gridState = rememberLazyGridState()

    LaunchedEffect(state.shuffleId) {
        if (state.shuffleId > 0) gridState.scrollToItem(0)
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
                title = { Text(stringResource(R.string.discover_title)) },
                actions = {
                    IconButton(
                        onClick = viewModel::shuffle,
                        enabled = state.videos.isNotEmpty() || !state.loading,
                    ) {
                        Icon(
                            Icons.Outlined.Shuffle,
                            contentDescription = stringResource(R.string.discover_shuffle),
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            if (state.videos.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = {
                        viewModel.randomVideo()?.let { video -> onVideoClick(video.videoId) }
                    },
                    icon = {
                        Icon(Icons.Outlined.Shuffle, contentDescription = null)
                    },
                    text = { Text(stringResource(R.string.discover_play_random)) },
                )
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                state.loading && state.videos.isEmpty() -> VideoGridSkeleton()

                !state.loaded -> LoadingView()

                state.error && state.videos.isEmpty() -> ErrorView(
                    message = stringResource(R.string.error_generic),
                    onRetry = { viewModel.load() },
                )

                state.videos.isEmpty() -> EmptyView(
                    text = stringResource(R.string.discover_empty),
                )

                else -> PullToRefreshBox(
                    isRefreshing = state.refreshing,
                    onRefresh = { viewModel.load(forceRefresh = true) },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    VideoGridFeed(
                        videos = state.videos,
                        onVideoClick = onVideoClick,
                        onChannelClick = onChannelClick,
                        progress = libraryData.progress,
                        favorites = favoriteIds,
                        gridState = gridState,
                        contentPadding = PaddingValues(
                            start = 6.dp,
                            top = 6.dp,
                            end = 6.dp,
                            bottom = 96.dp,
                        ),
                    )
                }
            }
        }
    }
}
