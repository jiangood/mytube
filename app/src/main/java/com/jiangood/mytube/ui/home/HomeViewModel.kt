package com.jiangood.mytube.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jiangood.mytube.data.local.LibraryData
import com.jiangood.mytube.data.local.LibraryRepository
import com.jiangood.mytube.data.local.StoredChannel
import com.jiangood.mytube.data.model.VideoItem
import com.jiangood.mytube.data.repo.ContentRepository
import com.jiangood.mytube.util.AppLog
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

data class HomeUiState(
    val subscriptions: List<StoredChannel> = emptyList(),
    val feed: List<VideoItem> = emptyList(),
    val loading: Boolean = false,
    val error: Boolean = false,
    val loaded: Boolean = false,
)

class HomeViewModel(
    private val contentRepository: ContentRepository,
    private val libraryRepository: LibraryRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    val libraryData: StateFlow<LibraryData> = libraryRepository.data.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryData(),
    )

    private var feedJob: Job? = null
    private var rawFeed: List<VideoItem> = emptyList()
    private var watchedIds: Set<String> = emptySet()

    init {
        viewModelScope.launch {
            var previousSubscriptions: List<StoredChannel>? = null
            libraryRepository.data.collect { data ->
                val subscriptionsChanged = data.subscriptions != previousSubscriptions
                previousSubscriptions = data.subscriptions
                watchedIds = data.watchHistory.mapTo(mutableSetOf()) { it.videoId }
                _state.update {
                    it.copy(
                        subscriptions = data.subscriptions,
                        feed = visibleFeed(rawFeed),
                        loaded = true,
                    )
                }
                if (subscriptionsChanged) loadFeed(data.subscriptions)
            }
        }
    }

    fun refresh() {
        loadFeed(_state.value.subscriptions, forceRefresh = true)
    }

    fun removeFavorite(videoId: String) {
        viewModelScope.launch { libraryRepository.removeFavorite(videoId) }
    }

    fun clearWatchHistory() {
        viewModelScope.launch { libraryRepository.clearWatchHistory() }
    }

    private fun visibleFeed(videos: List<VideoItem>): List<VideoItem> =
        videos.filterNot { it.videoId in watchedIds }

    private fun loadFeed(subscriptions: List<StoredChannel>, forceRefresh: Boolean = false) {
        feedJob?.cancel()
        if (subscriptions.isEmpty()) {
            rawFeed = emptyList()
            _state.update {
                it.copy(feed = emptyList(), loading = false, error = false)
            }
            return
        }
        feedJob = viewModelScope.launch {
            val requested = subscriptions.take(20)
            AppLog.i("HomeFeed", "Loading ${requested.size} subscriptions")
            _state.update { it.copy(loading = true, error = false) }
            val semaphore = Semaphore(5)
            val results = supervisorScope {
                requested.map { channel ->
                    async {
                        semaphore.withPermit {
                            runCatching {
                                contentRepository.channelVideos(
                                    channelId = channel.channelId,
                                    page = null,
                                    forceRefresh = forceRefresh,
                                ).items
                            }.onFailure { error ->
                                AppLog.w(
                                    "HomeFeed",
                                    "Failed to load ${channel.name} (${channel.channelId})",
                                    error,
                                )
                            }
                        }
                    }
                }.map { it.await() }
            }
            val anySuccess = results.any { it.isSuccess }
            val videos = results
                .mapNotNull { it.getOrNull() }
                .flatten()
                .filterNot { it.requiresMembership }
                .distinctBy { it.videoId }
                .sortedByDescending { it.uploadedAt ?: 0L }
                .take(80)
            val failed = results.count { it.isFailure }
            AppLog.i(
                "HomeFeed",
                "Loaded ${videos.size} videos (${requested.size - failed} channels ok, $failed failed)",
            )
            rawFeed = videos
            _state.update {
                it.copy(
                    feed = visibleFeed(videos),
                    loading = false,
                    error = !anySuccess,
                )
            }
        }
    }
}
