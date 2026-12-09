package com.jiangood.mytube.playback

import com.jiangood.mytube.data.model.VideoDetails
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object NowPlaying {
    private val _details = MutableStateFlow<VideoDetails?>(null)
    val details: StateFlow<VideoDetails?> = _details

    fun set(value: VideoDetails) {
        _details.value = value
    }

    fun clear() {
        _details.value = null
    }
}
