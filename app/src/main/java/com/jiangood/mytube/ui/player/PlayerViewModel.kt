package com.jiangood.mytube.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jiangood.mytube.data.download.DownloadRepository
import com.jiangood.mytube.data.download.DownloadTask
import com.jiangood.mytube.data.model.CommentItem
import com.jiangood.mytube.data.model.SubtitleTrack
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.repo.ContentRepository
import com.jiangood.mytube.data.subtitle.SubtitleCue
import com.jiangood.mytube.data.subtitle.SubtitleParagraph
import com.jiangood.mytube.data.subtitle.TranscriptBuilder
import com.jiangood.mytube.util.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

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
    val subtitlesTrackUrl: String? = null,
    val subtitlesLoading: Boolean = false,
    val subtitlesError: Boolean = false,
    val subtitleParagraphs: List<SubtitleParagraph> = emptyList(),
)

class PlayerViewModel(
    private val repository: ContentRepository,
    private val downloads: DownloadRepository? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val subtitleCache = mutableMapOf<String, List<SubtitleCue>>()

    fun load(videoId: String, localUri: String? = null) {
        val local = localUri?.takeIf { it.isNotBlank() }
        if (videoId.isBlank() && local == null) return
        viewModelScope.launch {
            // A downloaded file can be played offline, so start from the saved
            // download metadata and only upgrade to the network details (view
            // count, related videos and so on) when they are available.
            val fallback = local?.let { uri ->
                findDownload(uri)?.toVideoDetails()
            }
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

    /**
     * Loads one caption track for the transcript popup. Tracks are cached by
     * URL so switching languages back and forth does not hit the network again.
     */
    fun loadSubtitles(track: SubtitleTrack? = null) {
        val current = _state.value
        val details = current.details ?: return
        val tracks = sortSubtitleTracks(details.subtitles)
        if (tracks.isEmpty()) return
        val selected = track
            ?: tracks.firstOrNull { it.url == current.subtitlesTrackUrl }
            ?: chooseSubtitleTrack(tracks)
            ?: return
        val videoId = current.videoId
        val cached = subtitleCache[selected.url]
        if (!cached.isNullOrEmpty()) {
            _state.update {
                if (it.videoId != videoId) it
                else it.copy(
                    subtitlesTrackUrl = selected.url,
                    subtitleParagraphs = TranscriptBuilder.toParagraphs(cached),
                    subtitlesLoading = false,
                    subtitlesError = false,
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update {
                if (it.videoId != videoId) it
                else it.copy(
                    subtitlesTrackUrl = selected.url,
                    subtitleParagraphs = emptyList(),
                    subtitlesLoading = true,
                    subtitlesError = false,
                )
            }
            runCatching { repository.captions(selected) }
                .onSuccess { cues ->
                    if (cues.isNotEmpty()) subtitleCache[selected.url] = cues
                    _state.update {
                        if (it.videoId != videoId || it.subtitlesTrackUrl != selected.url) {
                            it
                        } else {
                            it.copy(
                                subtitleParagraphs = TranscriptBuilder.toParagraphs(cues),
                                subtitlesLoading = false,
                                subtitlesError = cues.isEmpty(),
                            )
                        }
                    }
                }
                .onFailure { error ->
                    AppLog.w(
                        "Player",
                        "Could not load subtitles for $videoId: ${error.failureDetail()}",
                        error,
                    )
                    _state.update {
                        if (it.videoId != videoId || it.subtitlesTrackUrl != selected.url) {
                            it
                        } else {
                            it.copy(subtitlesLoading = false, subtitlesError = true)
                        }
                    }
                }
        }
    }

    fun retrySubtitles() {
        val current = _state.value
        val track = current.details?.subtitles
            ?.firstOrNull { it.url == current.subtitlesTrackUrl }
        loadSubtitles(track)
    }

    private fun sortSubtitleTracks(tracks: List<SubtitleTrack>): List<SubtitleTrack> =
        tracks.sortedWith(
            compareBy<SubtitleTrack> { it.autoGenerated }
                .thenBy { it.label.lowercase(Locale.ROOT) },
        )

    private fun chooseSubtitleTrack(tracks: List<SubtitleTrack>): SubtitleTrack? {
        val preferred = Locale.getDefault().language.lowercase(Locale.ROOT)
        fun matches(track: SubtitleTrack): Boolean {
            val language = track.language?.lowercase(Locale.ROOT) ?: return false
            return language == preferred || language.startsWith("$preferred-")
        }
        return tracks.firstOrNull { !it.autoGenerated && matches(it) }
            ?: tracks.firstOrNull { !it.autoGenerated }
            ?: tracks.firstOrNull { matches(it) }
            ?: tracks.firstOrNull()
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
        uploadDate = null,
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
