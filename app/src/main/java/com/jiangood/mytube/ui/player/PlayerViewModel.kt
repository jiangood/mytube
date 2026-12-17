package com.jiangood.mytube.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jiangood.mytube.ai.SummaryException
import com.jiangood.mytube.ai.SummaryFailure
import com.jiangood.mytube.ai.SummaryRepository
import com.jiangood.mytube.ai.SummaryStage
import com.jiangood.mytube.data.download.DownloadRepository
import com.jiangood.mytube.data.download.DownloadTask
import com.jiangood.mytube.data.model.CommentItem
import com.jiangood.mytube.data.model.SubtitleCue
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.repo.ContentRepository
import com.jiangood.mytube.util.AppLog
import kotlinx.coroutines.CancellationException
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
    val commentsLoadMoreError: Boolean = false,
    val commentsRequested: Boolean = false,
    val commentsNextPage: Any? = null,
    val commentsDisabled: Boolean = false,
    val commentsCount: Int? = null,
    val summary: String? = null,
    val summaryLoading: Boolean = false,
    val summaryError: SummaryFailure? = null,
    val summaryRequested: Boolean = false,
    val summaryStage: SummaryStage? = null,
    val summaryPartial: String = "",
    val subtitles: List<SubtitleCue> = emptyList(),
    val subtitlesLoading: Boolean = false,
    val subtitlesLoaded: Boolean = false,
)

class PlayerViewModel(
    private val repository: ContentRepository,
    private val downloads: DownloadRepository? = null,
    private val summaries: SummaryRepository? = null,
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
            val fallback = (cachedFallback ?: downloadFallback)
                ?.withUploadTimeFallback(downloadFallback)
            _state.value = PlayerUiState(videoId = videoId, details = fallback, loading = true)
            runCatching { repository.video(videoId) }
                .onSuccess { details ->
                    _state.update {
                        it.copy(
                            details = details.withUploadTimeFallback(it.details ?: fallback),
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

    fun loadSubtitles(force: Boolean = false) {
        val current = _state.value
        if (current.videoId.isBlank()) return
        if (!force && (current.subtitlesLoading || current.subtitlesLoaded)) return
        val videoId = current.videoId
        viewModelScope.launch {
            _state.update {
                if (it.videoId != videoId) return@update it
                it.copy(subtitlesLoading = true)
            }
            val cues = try {
                repository.subtitles(videoId)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLog.w(
                    "Player",
                    "Could not load subtitles for $videoId: ${error.message}",
                    error,
                )
                emptyList()
            }
            _state.update {
                if (it.videoId != videoId) return@update it
                it.copy(
                    subtitles = cues,
                    subtitlesLoading = false,
                    subtitlesLoaded = true,
                )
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
                it.copy(
                    commentsLoading = true,
                    commentsError = false,
                    commentsLoadMoreError = false,
                    commentsRequested = true,
                )
            }
            runCatching { repository.comments(videoId) }
                .onSuccess { page ->
                    _state.update {
                        if (it.videoId != videoId) return@update it
                        it.copy(
                            comments = page.items.distinctBy { comment -> comment.commentId },
                            commentsNextPage = page.nextPage,
                            commentsDisabled = page.commentsDisabled,
                            commentsCount = page.commentsCount,
                            commentsLoading = false,
                            commentsLoadMoreError = false,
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
                it.copy(commentsLoading = true, commentsLoadMoreError = false)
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
                        commentsCount = page.commentsCount ?: it.commentsCount,
                        commentsLoading = false,
                        commentsLoadMoreError = false,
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
                    it.copy(commentsLoading = false, commentsLoadMoreError = true)
                }
            }
        }
    }

    fun generateSummary(force: Boolean = false) {
        val current = _state.value
        val details = current.details ?: return
        val summaryRepository = summaries ?: return
        if (current.summaryLoading) return
        val videoId = details.videoId
        viewModelScope.launch {
            _state.update {
                if (it.videoId != videoId) return@update it
                it.copy(
                    // Keep any existing summary visible until the regeneration
                    // succeeds, so an AI failure never removes useful content.
                    summary = it.summary,
                    summaryLoading = true,
                    summaryError = null,
                    summaryRequested = true,
                    summaryStage = SummaryStage.FETCHING_TRANSCRIPT,
                    summaryPartial = "",
                )
            }
            try {
                val summary = summaryRepository.summarize(
                    details = details,
                    force = force,
                    onStage = { stage ->
                        _state.update {
                            if (it.videoId != videoId) return@update it
                            it.copy(summaryStage = stage)
                        }
                    },
                    onPartial = { partial ->
                        _state.update {
                            if (it.videoId != videoId) return@update it
                            it.copy(
                                summaryStage = SummaryStage.STREAMING,
                                summaryPartial = partial,
                            )
                        }
                    },
                )
                _state.update {
                    if (it.videoId != videoId) return@update it
                    it.copy(
                        summary = summary,
                        summaryLoading = false,
                        summaryError = null,
                        summaryStage = null,
                        summaryPartial = "",
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: SummaryException) {
                AppLog.w(
                    "Player",
                    "Could not summarize $videoId: ${error.message}",
                    error,
                )
                _state.update {
                    if (it.videoId != videoId) return@update it
                    it.copy(
                        summaryLoading = false,
                        summaryError = error.failure,
                        summaryStage = null,
                        summaryPartial = "",
                    )
                }
            } catch (error: Exception) {
                AppLog.w(
                    "Player",
                    "Could not summarize $videoId: ${error.message}",
                    error,
                )
                _state.update {
                    if (it.videoId != videoId) return@update it
                    it.copy(
                        summaryLoading = false,
                        summaryError = SummaryFailure.UNKNOWN,
                        summaryStage = null,
                        summaryPartial = "",
                    )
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

    /**
     * Offline metadata cached before publish time was recorded can still lack
     * the date, while the download task has it (or vice versa). Merge both so
     * a downloaded video always shows the best available publish time.
     */
    private fun VideoDetails.withUploadTimeFallback(fallback: VideoDetails?): VideoDetails {
        if (fallback == null) return this
        val mergedUploadedAt = uploadedAt ?: fallback.uploadedAt
        val mergedUploadDate = uploadDate?.takeIf { it.isNotBlank() } ?: fallback.uploadDate
        if (mergedUploadedAt == uploadedAt && mergedUploadDate == uploadDate) return this
        return copy(uploadedAt = mergedUploadedAt, uploadDate = mergedUploadDate)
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
