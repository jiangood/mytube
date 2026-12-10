package com.jiangood.mytube.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jiangood.mytube.data.download.DownloadRepository
import com.jiangood.mytube.data.download.DownloadTask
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
