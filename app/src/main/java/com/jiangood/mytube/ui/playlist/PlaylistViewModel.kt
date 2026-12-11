package com.jiangood.mytube.ui.playlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jiangood.mytube.data.model.PlaylistDetails
import com.jiangood.mytube.data.model.VideoItem
import com.jiangood.mytube.data.repo.ContentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlaylistUiState(
    val playlistId: String = "",
    val details: PlaylistDetails? = null,
    val items: List<VideoItem> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val loadMoreError: Boolean = false,
    val error: Boolean = false,
    val nextPage: Any? = null,
)

class PlaylistViewModel(private val repository: ContentRepository) : ViewModel() {

    private val _state = MutableStateFlow(PlaylistUiState())
    val state: StateFlow<PlaylistUiState> = _state.asStateFlow()

    fun load(playlistId: String) {
        if (playlistId.isBlank()) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    playlistId = playlistId,
                    loading = true,
                    error = false,
                    loadMoreError = false,
                )
            }
            runCatching { repository.playlist(playlistId) }
                .onSuccess { page ->
                    _state.update {
                        it.copy(
                            details = page.details,
                            items = page.items.distinctBy { video -> video.videoId },
                            nextPage = page.nextPage,
                            loading = false,
                        )
                    }
                }
                .onFailure {
                    _state.update { it.copy(loading = false, error = true) }
                }
        }
    }

    fun loadMore() {
        val current = _state.value
        if (current.loading || current.loadingMore || current.nextPage == null) return
        _state.update { it.copy(loadingMore = true, loadMoreError = false) }
        viewModelScope.launch {
            runCatching { repository.playlist(current.playlistId, current.nextPage) }
                .onSuccess { page ->
                    _state.update {
                        it.copy(
                            items = (it.items + page.items).distinctBy { video -> video.videoId },
                            nextPage = page.nextPage,
                            loadingMore = false,
                            loadMoreError = false,
                        )
                    }
                }
                .onFailure {
                    _state.update { it.copy(loadingMore = false, loadMoreError = true) }
                }
        }
    }
}
