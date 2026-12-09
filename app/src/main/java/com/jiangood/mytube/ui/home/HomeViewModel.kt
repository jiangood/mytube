package com.jiangood.mytube.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jiangood.mytube.data.local.LibraryData
import com.jiangood.mytube.data.local.LibraryRepository
import com.jiangood.mytube.data.local.StoredChannel
import com.jiangood.mytube.data.model.VideoItem
import com.jiangood.mytube.data.repo.ContentRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope

data class HomeUiState(
    val subscriptions: List<StoredChannel> = emptyList(),
    val feed: List<VideoItem> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

class HomeViewModel(
    private val contentRepository: ContentRepository,
    libraryRepository: LibraryRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    val libraryData: StateFlow<LibraryData> = libraryRepository.data.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryData(),
    )

    private var loadedSubscriptions: List<StoredChannel> = emptyList()

    init {
        viewModelScope.launch {
            libraryData
                .map { it.subscriptions }
                .distinctUntilChanged()
                .collect { subscriptions ->
                    loadedSubscriptions = subscriptions
                    _state.update { it.copy(subscriptions = subscriptions) }
                    if (subscriptions.isEmpty()) {
                        _state.update {
                            it.copy(feed = emptyList(), loading = false, error = null)
                        }
                    } else {
                        loadFeed(subscriptions)
                    }
                }
        }
    }

    fun refresh() {
        if (loadedSubscriptions.isNotEmpty()) {
            loadFeed(loadedSubscriptions)
        }
    }

    private fun loadFeed(subscriptions: List<StoredChannel>) {
        if (_state.value.loading) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching {
                supervisorScope {
                    subscriptions.take(10).map { channel ->
                        async {
                            runCatching {
                                contentRepository.channelVideos(channel.channelId, null).items
                            }.getOrDefault(emptyList())
                        }
                    }.map { it.await() }
                }
            }.onSuccess { pages ->
                val videos = pages.flatten()
                    .distinctBy { it.videoId }
                    .take(60)
                _state.update {
                    it.copy(
                        feed = videos,
                        loading = false,
                        error = if (videos.isEmpty()) "No recent videos" else null,
                    )
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        loading = false,
                        error = error.message ?: "Failed to load subscriptions",
                    )
                }
            }
        }
    }
}
