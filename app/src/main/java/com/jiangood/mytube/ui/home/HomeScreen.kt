package com.jiangood.mytube.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jiangood.mytube.R
import com.jiangood.mytube.ui.components.EmptyView
import com.jiangood.mytube.ui.components.ErrorView
import com.jiangood.mytube.ui.components.LoadingView
import com.jiangood.mytube.ui.components.VideoGridFeed
import com.jiangood.mytube.ui.components.VideoGridSkeleton
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.ui.rememberLibraryRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    onSearchClick: () -> Unit,
) {
    val contentRepository = rememberContentRepository()
    val libraryRepository = rememberLibraryRepository()
    val viewModel: HomeViewModel = viewModel(
        factory = viewModelFactory {
            initializer { HomeViewModel(contentRepository, libraryRepository) }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val libraryData by viewModel.libraryData.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = viewModel::refresh) {
                        Icon(
                            Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.refresh),
                        )
                    }
                    IconButton(onClick = onSearchClick) {
                        Icon(
                            Icons.Outlined.Search,
                            contentDescription = stringResource(R.string.search),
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
            when {
                !state.loaded -> LoadingView()
                state.subscriptions.isEmpty() -> WelcomeView(onSearch = onSearchClick)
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
                                favorites = libraryData.favorites
                                    .mapTo(mutableSetOf()) { it.videoId },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeView(onSearch: () -> Unit) {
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
    }
}
