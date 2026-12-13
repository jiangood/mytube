package com.jiangood.mytube.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jiangood.mytube.data.download.DownloadRepository
import com.jiangood.mytube.data.download.DownloadTask
import com.jiangood.mytube.data.model.CommentItem
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.repo.ContentRepository
import com.jiangood.mytube.util.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class PlayerUiState(
    val videoId: String = "",
    val details: VideoDetails? = null,
    val loading: Boolean = false,
    val error: Boolean = false,
    val errorReason: PlayerFailureReason = PlayerFailureReason.Unknown,
    val errorDetail: String? = null,
    val comments: List<CommentItem> = emptyList(),
    val commentsLoading: Boolean = false,
    val commentsError: Boolean = false,
    val commentsRequested: Boolean = false,
    val commentsNextPage: Any? = null,
    val commentsDisabled: Boolean = false,
)

class PlayerViewModel(
    private val repository: ContentRepository,
    private val downloads: DownloadRepository? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    fun load(videoId: String, localUri: String? = null) {
        val local = localUri?.takeIf { it.isNotBlank() }
        if (videoId.isBlank() && local == null) return
        viewModelScope.launch {
            // A downloaded file can be played offline, so start from the saved
            // download metadata and the pinned offline copy (title, related
            // videos, comments and so on). Only upgrade to the network details
            // when they are available.
            val download = local?.let { uri -> findDownload(uri) }
            val downloadFallback = download?.toVideoDetails()
            val cachedFallback = if (local != null) {
                runCatching { repository.cachedVideo(videoId) }.getOrNull()
            } else {
                null
            }
            val fallback = cachedFallback ?: downloadFallback
            _state.value = PlayerUiState(videoId = videoId, details = fallback, loading = true)
            runCatching { repository.video(videoId) }
                .onSuccess { details ->
                    _state.update {
                        it.copy(
                            details = details,
                            loading = false,
                            error = false,
                            errorReason = PlayerFailureReason.Unknown,
                            errorDetail = null,
                        )
                    }
                    // Opening a downloaded video refreshes and pins the offline
                    // copy (including comments) for older downloads that were
                    // created before the local database existed.
                    if (local != null) {
                        runCatching { repository.cacheForOffline(details) }
                    }
                }
                .onFailure { error ->
                    AppLog.w(
                        "Player",
                        "Could not load video $videoId: ${error.failureDetail()}",
                        error,
                    )
                    _state.update {
                        it.copy(
                            details = fallback,
                            loading = false,
                            error = fallback == null,
                            errorReason = error.toPlayerFailureReason(),
                            errorDetail = error.failureDetail(),
                        )
                    }
                }
        }
    }

    fun loadComments() {
        val current = _state.value
        if (current.commentsLoading || current.commentsRequested) return
        if (current.videoId.isBlank()) return
        val videoId = current.videoId
        viewModelScope.launch {
            _state.update {
                if (it.videoId != videoId) return@update it
                it.copy(commentsLoading = true, commentsError = false, commentsRequested = true)
            }
            runCatching { repository.comments(videoId) }
                .onSuccess { page ->
                    _state.update {
                        if (it.videoId != videoId) return@update it
                        it.copy(
                            comments = page.items.distinctBy { comment -> comment.commentId },
                            commentsNextPage = page.nextPage,
                            commentsDisabled = page.commentsDisabled,
                            commentsLoading = false,
                        )
                    }
                }
                .onFailure { error ->
                    AppLog.w(
                        "Player",
                        "Could not load comments for $videoId: ${error.failureDetail()}",
                        error,
                    )
                    _state.update {
                        if (it.videoId != videoId) return@update it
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
        val videoId = current.videoId
        viewModelScope.launch {
            _state.update {
                if (it.videoId != videoId) return@update it
                it.copy(commentsLoading = true)
            }
            runCatching {
                repository.comments(videoId, current.commentsNextPage)
            }.onSuccess { page ->
                _state.update {
                    if (it.videoId != videoId) return@update it
                    it.copy(
                        comments = (it.comments + page.items)
                            .distinctBy { comment -> comment.commentId },
                        commentsNextPage = page.nextPage,
                        commentsLoading = false,
                    )
                }
            }.onFailure { error ->
                AppLog.w(
                    "Player",
                    "Could not load more comments for $videoId: ${error.failureDetail()}",
                    error,
                )
                _state.update {
                    if (it.videoId != videoId) return@update it
                    it.copy(commentsLoading = false)
                }
            }
        }
    }

    private suspend fun findDownload(uri: String): DownloadTask? {
        downloads?.tasks?.value
            ?.firstOrNull { it.outputUri == uri }
            ?.let { return it }
        // The download list may still be restored from disk right after a
        // process restart, so give it a moment before giving up.
        return withTimeoutOrNull(2_000) {
            downloads?.tasks?.first { tasks -> tasks.any { it.outputUri == uri } }
                ?.firstOrNull { it.outputUri == uri }
        }
    }

    private fun DownloadTask.toVideoDetails(): VideoDetails = VideoDetails(
        videoId = videoId,
        title = title,
        description = "",
        uploader = uploader,
        uploaderId = null,
        uploaderAvatarUrl = null,
        uploaderSubscriberCount = 0,
        viewCount = 0,
        likeCount = 0,
        uploadDate = uploadDate,
        uploadedAt = uploadedAt,
        thumbnailUrl = thumbnailUrl,
        durationSeconds = 0,
        qualities = emptyList(),
        audioTracks = emptyList(),
        related = emptyList(),
        hlsUrl = null,
        dashUrl = null,
        isLive = false,
    )
}
