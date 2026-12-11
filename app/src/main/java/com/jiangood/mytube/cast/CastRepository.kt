package com.jiangood.mytube.cast

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.jiangood.mytube.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/** The current casting session. */
data class CastSession(
    val device: CastDevice,
    val title: String,
    val mediaUri: String,
    val playing: Boolean = false,
    val positionSeconds: Long = 0L,
    val durationSeconds: Long = 0L,
    val busy: Boolean = true,
)

/** A failed cast operation, mapped to a localized message by the UI. */
enum class CastFailure {
    Connect,
    ConnectionLost,
    Control,
}

data class CastState(
    val devices: List<CastDevice> = emptyList(),
    val discovering: Boolean = false,
    val session: CastSession? = null,
    val error: CastFailure? = null,
)

/**
 * Discovers DLNA renderers and controls a cast of one downloaded file.
 *
 * The media server and the UPnP control calls are process-wide so playback
 * keeps going while the user leaves the downloads screen.
 */
class CastRepository(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = DlnaClient()
    private val discovery = DlnaDiscovery(appContext, client)
    private val server = LocalMediaServer(appContext)
    private val mutex = Mutex()

    private val _state = MutableStateFlow(CastState())
    val state: StateFlow<CastState> = _state.asStateFlow()

    private var pollJob: Job? = null
    private var connectJob: Job? = null

    fun discover() {
        if (_state.value.discovering) return
        _state.update { it.copy(discovering = true, error = null) }
        scope.launch {
            val devices = runCatching { discovery.discover() }.getOrDefault(emptyList())
            _state.update { it.copy(devices = devices, discovering = false) }
        }
    }

    fun cast(device: CastDevice, media: CastMedia) {
        if (_state.value.session?.busy == true) return
        connectJob?.cancel()
        connectJob = scope.launch {
            mutex.withLock {
                pollJob?.cancel()
                pollJob = null
                val previous = _state.value.session
                server.stop()
                if (previous != null) {
                    runCatching { client.stop(previous.device) }
                }
                _state.update {
                    it.copy(
                        session = CastSession(
                            device = device,
                            title = media.title,
                            mediaUri = media.contentUri.toString(),
                        ),
                        error = null,
                    )
                }
                try {
                    val started = server.start(media.contentUri)
                        ?: throw IOException("No reachable network address")
                    currentCoroutineContext().ensureActive()
                    val metadata = buildDidl(media.title, started.url, started.mimeType)
                    client.setAvTransportUri(device, started.url, metadata)
                    currentCoroutineContext().ensureActive()
                    client.play(device)
                    currentCoroutineContext().ensureActive()
                    _state.update { state ->
                        val session = state.session
                        if (session?.device?.id == device.id) {
                            state.copy(session = session.copy(busy = false, playing = true))
                        } else {
                            state
                        }
                    }
                    startCastService(device, media.title)
                    startPolling(device)
                } catch (canceled: CancellationException) {
                    server.stop()
                    stopCastService()
                    throw canceled
                } catch (error: Exception) {
                    AppLog.w(
                        "Cast",
                        "Could not cast \"${media.title}\" to ${device.name}: ${error.message}",
                        error,
                    )
                    server.stop()
                    stopCastService()
                    _state.update { it.copy(session = null, error = CastFailure.Connect) }
                }
            }
        }
    }

    fun togglePlayPause() {
        val session = _state.value.session ?: return
        if (session.busy) return
        val playing = !session.playing
        _state.update { state ->
            val current = state.session
            if (current?.device?.id != session.device.id) {
                state
            } else {
                state.copy(
                    session = current.copy(playing = playing, busy = true),
                    error = null,
                )
            }
        }
        scope.launch {
            try {
                if (playing) client.play(session.device) else client.pause(session.device)
            } catch (error: Exception) {
                AppLog.w("Cast", "Could not toggle playback on ${session.device.name}", error)
                _state.update { it.copy(error = CastFailure.Control) }
            } finally {
                _state.update { state ->
                    val current = state.session
                    if (current?.device?.id != session.device.id) {
                        state
                    } else {
                        state.copy(session = current.copy(busy = false))
                    }
                }
            }
        }
    }

    fun seekTo(seconds: Long) {
        val session = _state.value.session ?: return
        _state.update { state ->
            val current = state.session
            if (current?.device?.id != session.device.id) {
                state
            } else {
                state.copy(session = current.copy(positionSeconds = seconds.coerceAtLeast(0)))
            }
        }
        scope.launch {
            runCatching { client.seek(session.device, seconds) }
                .onFailure { error ->
                    AppLog.w("Cast", "Could not seek on ${session.device.name}", error)
                    _state.update { it.copy(error = CastFailure.Control) }
                }
        }
    }

    fun stop() {
        connectJob?.cancel()
        pollJob?.cancel()
        pollJob = null
        val session = _state.value.session
        server.stop()
        stopCastService()
        _state.update { it.copy(session = null) }
        if (session != null) {
            scope.launch { runCatching { client.stop(session.device) } }
        }
    }

    private fun startCastService(device: CastDevice, title: String) {
        runCatching {
            ContextCompat.startForegroundService(
                appContext,
                Intent(appContext, CastService::class.java)
                    .putExtra(CastService.EXTRA_TITLE, title)
                    .putExtra(CastService.EXTRA_DEVICE, device.name),
            )
        }.onFailure { error ->
            // Casting still works while the app is in the foreground.
            AppLog.w("Cast", "Could not start the cast service", error)
        }
    }

    private fun stopCastService() {
        runCatching { appContext.stopService(Intent(appContext, CastService::class.java)) }
    }

    private fun startPolling(device: CastDevice) {
        pollJob?.cancel()
        pollJob = scope.launch {
            var failures = 0
            while (isActive) {
                val session = _state.value.session ?: break
                if (session.device.id != device.id) break
                val transport = runCatching { client.transportState(device) }.getOrNull()
                if (transport == null) {
                    failures++
                    if (failures >= MAX_POLL_FAILURES) {
                        server.stop()
                        stopCastService()
                        _state.update {
                            it.copy(session = null, error = CastFailure.ConnectionLost)
                        }
                        break
                    }
                } else {
                    failures = 0
                    val position = runCatching { client.position(device) }.getOrNull()
                    _state.update { state ->
                        val current = state.session
                        if (current == null || current.device.id != device.id) {
                            state
                        } else {
                            state.copy(
                                session = current.copy(
                                    playing = transport == "PLAYING" ||
                                        transport == "TRANSITIONING",
                                    positionSeconds = position?.first
                                        ?: current.positionSeconds,
                                    durationSeconds = position?.second
                                        ?.takeIf { it > 0L }
                                        ?: current.durationSeconds,
                                    busy = false,
                                ),
                                error = null,
                            )
                        }
                    }
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private companion object {
        const val POLL_INTERVAL_MS = 2_000L
        const val MAX_POLL_FAILURES = 3
    }
}
