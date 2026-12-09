package com.jiangood.mytube.playback

import com.jiangood.mytube.data.model.VideoDetails
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object NowPlaying {
    private val _details = MutableStateFlow<VideoDetails?>(null)
    val details: StateFlow<VideoDetails?> = _details

    /**
     * Content URI of the downloaded file being played, or null when the current
     * source is a network stream. Keeping it here lets the mini player reopen
     * the local file in the same player instead of falling back to streaming.
     */
    private val _localUri = MutableStateFlow<String?>(null)
    val localUri: StateFlow<String?> = _localUri

    fun set(value: VideoDetails, localUri: String? = null) {
        _details.value = value
        _localUri.value = localUri
    }

    fun clear() {
        _details.value = null
        _localUri.value = null
    }
}
