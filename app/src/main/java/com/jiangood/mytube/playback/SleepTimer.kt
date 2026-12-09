package com.jiangood.mytube.playback

import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

object SleepTimer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _remainingMs = MutableStateFlow<Long?>(null)
    val remainingMs: StateFlow<Long?> = _remainingMs

    private val _untilEnd = MutableStateFlow(false)
    val untilEnd: StateFlow<Boolean> = _untilEnd

    private val _activeMinutes = MutableStateFlow<Int?>(null)
    val activeMinutes: StateFlow<Int?> = _activeMinutes

    private var job: Job? = null

    fun start(minutes: Int) {
        if (minutes <= 0) return
        job?.cancel()
        _untilEnd.value = false
        _activeMinutes.value = minutes
        val end = System.currentTimeMillis() + minutes * 60_000L
        job = scope.launch {
            while (true) {
                val remaining = end - System.currentTimeMillis()
                if (remaining <= 0) {
                    _remainingMs.value = null
                    _activeMinutes.value = null
                    PlaybackStateHolder.pause()
                    break
                }
                _remainingMs.value = remaining
                delay(1_000)
            }
        }
    }

    fun startUntilEnd() {
        val player = PlaybackStateHolder.currentPlayer() ?: return
        cancel()
        _untilEnd.value = true
        job = scope.launch {
            while (player.playbackState != Player.STATE_ENDED) {
                delay(1_000)
            }
            _untilEnd.value = false
            PlaybackStateHolder.pause()
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        _remainingMs.value = null
        _activeMinutes.value = null
        _untilEnd.value = false
    }
}
