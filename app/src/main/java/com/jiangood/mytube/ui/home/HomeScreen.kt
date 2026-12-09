package com.jiangood.mytube.ui.home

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.jiangood.mytube.data.local.toVideoItem
import com.jiangood.mytube.ui.components.EmptyView
import com.jiangood.mytube.ui.components.ErrorView
import com.jiangood.mytube.ui.components.LoadingView
import com.jiangood.mytube.ui.components.VideoCard
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.ui.rememberLibraryRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onVideoClick: (String) -> Unit,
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
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    if (tab == 0) {
                        IconButton(onClick = viewModel::refresh) {
                            Icon(
                                Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.retry),
                            )
                        }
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
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clickable(onClick = onSearchClick),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        Icons.Outlined.Search,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.search_hint),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    text = { Text(stringResource(R.string.subscriptions)) },
                )
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text(stringResource(R.string.favorites)) },
                )
            }

            if (tab == 0) {
                SubscriptionFeed(
                    state = state,
                    onRetry = viewModel::refresh,
                    onSearch = onSearchClick,
                    onVideoClick = onVideoClick,
                )
            } else {
                if (libraryData.favorites.isEmpty()) {
                    EmptyView(text = stringResource(R.string.home_favorites_empty))
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(libraryData.favorites, key = { it.videoId }) { video ->
                            VideoCard(
                                item = video.toVideoItem(),
                                onClick = { onVideoClick(video.videoId) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubscriptionFeed(
    state: HomeUiState,
    onRetry: () -> Unit,
    onSearch: () -> Unit,
    onVideoClick: (String) -> Unit,
) {
    if (state.subscriptions.isEmpty()) {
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
        return
    }

    when {
        state.loading && state.feed.isEmpty() -> LoadingView()
        state.error != null && state.feed.isEmpty() -> ErrorView(
            message = state.error,
            onRetry = onRetry,
        )
        state.feed.isEmpty() -> EmptyView(text = stringResource(R.string.home_subscriptions_empty))
        else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(state.feed, key = { it.videoId }) { video ->
                VideoCard(item = video, onClick = { onVideoClick(video.videoId) })
            }
        }
    }
}
