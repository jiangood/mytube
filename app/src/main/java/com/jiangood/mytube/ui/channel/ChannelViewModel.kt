package com.jiangood.mytube.ui.channel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jiangood.mytube.data.model.VideoItem
import com.jiangood.mytube.data.repo.ContentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChannelUiState(
    val channelId: String = "",
    val name: String = "",
    val avatarUrl: String? = null,
    val bannerUrl: String? = null,
    val subscriberCount: Long = 0,
    val description: String = "",
    val videos: List<VideoItem> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val loadMoreError: Boolean = false,
    val error: Boolean = false,
    val nextPage: Any? = null,
)

class ChannelViewModel(private val repository: ContentRepository) : ViewModel() {

    private val _state = MutableStateFlow(ChannelUiState())
    val state: StateFlow<ChannelUiState> = _state.asStateFlow()

    fun load(channelId: String) {
        if (channelId.isBlank()) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    channelId = channelId,
                    loading = true,
                    error = false,
                    loadMoreError = false,
                )
            }
            runCatching { repository.channel(channelId) }
                .onSuccess { page ->
                    _state.update {
                        it.copy(
                            name = page.details.name,
                            avatarUrl = page.details.avatarUrl,
                            bannerUrl = page.details.bannerUrl,
                            subscriberCount = page.details.subscriberCount,
                            description = page.details.description,
                            videos = page.videos.distinctBy { video -> video.videoId },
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
            runCatching {
                repository.channelVideos(current.channelId, current.nextPage)
            }.onSuccess { page ->
                _state.update {
                    it.copy(
                        videos = (it.videos + page.items).distinctBy { video -> video.videoId },
                        nextPage = page.nextPage,
                        loadingMore = false,
                        loadMoreError = false,
                    )
                }
            }.onFailure {
                _state.update { it.copy(loadingMore = false, loadMoreError = true) }
            }
        }
    }
}
