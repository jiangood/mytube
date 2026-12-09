package com.jiangood.mytube.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jiangood.mytube.data.model.CommentItem
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.repo.ContentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlayerUiState(
    val videoId: String = "",
    val details: VideoDetails? = null,
    val loading: Boolean = false,
    val error: Boolean = false,
    val comments: List<CommentItem> = emptyList(),
    val commentsLoading: Boolean = false,
    val commentsError: Boolean = false,
    val commentsRequested: Boolean = false,
    val commentsNextPage: Any? = null,
    val commentsDisabled: Boolean = false,
)

class PlayerViewModel(private val repository: ContentRepository) : ViewModel() {

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    fun load(videoId: String) {
        if (videoId.isBlank()) return
        viewModelScope.launch {
            _state.value = PlayerUiState(videoId = videoId, loading = true)
            runCatching { repository.video(videoId) }
                .onSuccess { details ->
                    _state.update { it.copy(details = details, loading = false) }
                }
                .onFailure {
                    _state.update { it.copy(loading = false, error = true) }
                }
        }
    }

    fun loadComments() {
        val current = _state.value
        if (current.commentsLoading || current.commentsRequested) return
        if (current.error) return
        viewModelScope.launch {
            _state.update {
                it.copy(commentsLoading = true, commentsError = false, commentsRequested = true)
            }
            runCatching { repository.comments(current.videoId) }
                .onSuccess { page ->
                    _state.update {
                        it.copy(
                            comments = page.items.distinctBy { comment -> comment.commentId },
                            commentsNextPage = page.nextPage,
                            commentsDisabled = page.commentsDisabled,
                            commentsLoading = false,
                        )
                    }
                }
                .onFailure {
                    _state.update {
                        it.copy(commentsLoading = false, commentsError = true)
                    }
                }
        }
    }

    fun retryComments() {
        _state.update { it.copy(commentsRequested = false) }
        loadComments()
    }

    fun loadMoreComments() {
        val current = _state.value
        if (current.commentsLoading || current.commentsNextPage == null) return
        viewModelScope.launch {
            _state.update { it.copy(commentsLoading = true) }
            runCatching {
                repository.comments(current.videoId, current.commentsNextPage)
            }.onSuccess { page ->
                _state.update {
                    it.copy(
                        comments = (it.comments + page.items)
                            .distinctBy { comment -> comment.commentId },
                        commentsNextPage = page.nextPage,
                        commentsLoading = false,
                    )
                }
            }.onFailure {
                _state.update { it.copy(commentsLoading = false) }
            }
        }
    }
}
