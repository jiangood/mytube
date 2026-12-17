package com.jiangood.mytube.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.core.net.toUri
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.jiangood.mytube.MainActivity
import com.jiangood.mytube.data.extractor.MyTubeDownloader
import com.jiangood.mytube.util.AppLog
import kotlinx.coroutines.launch

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        PlaybackStateHolder.attach(player)
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        mediaSession = MediaSession.Builder(this, player)
            .setCallback(PlaybackCallback())
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.player?.release()
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    private inner class PlaybackCallback : MediaSession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                .buildUpon()
                .add(SessionCommand(PlaybackCommands.SET_SOURCE, android.os.Bundle.EMPTY))
                .add(SessionCommand(PlaybackCommands.SET_VIDEO_DISABLED, android.os.Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: android.os.Bundle,
        ): ListenableFuture<SessionResult> {
            return when (customCommand.customAction) {
                PlaybackCommands.SET_SOURCE -> {
                    runCatching {
                        val startPosition = args.getLong(PlaybackCommands.KEY_POSITION, 0L)
                        val exoPlayer = session.player as ExoPlayer
                        exoPlayer.setMediaSource(
                            buildSource(
                                videoUrl = requireNotNull(args.getString(PlaybackCommands.KEY_VIDEO_URL)),
                                audioUrl = args.getString(PlaybackCommands.KEY_AUDIO_URL),
                                mediaType = args.getString(PlaybackCommands.KEY_MEDIA_TYPE),
                                videoId = args.getString(PlaybackCommands.KEY_VIDEO_ID),
                                title = args.getString(PlaybackCommands.KEY_TITLE).orEmpty(),
                                artist = args.getString(PlaybackCommands.KEY_ARTIST),
                                artworkUrl = args.getString(PlaybackCommands.KEY_ARTWORK),
                            ),
                            startPosition,
                        )
                        exoPlayer.prepare()
                        if (args.getBoolean(PlaybackCommands.KEY_PLAY_WHEN_READY, true)) {
                            exoPlayer.play()
                        }
                    }.onFailure {
                        AppLog.e("Player", "Could not set playback source", it)
                    }
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                PlaybackCommands.SET_VIDEO_DISABLED -> {
                    val disabled = args.getBoolean(PlaybackCommands.KEY_VIDEO_DISABLED, false)
                    session.player.trackSelectionParameters = session.player.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, disabled)
                        .build()
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                else -> super.onCustomCommand(session, controller, customCommand, args)
            }
        }

        override fun onPostConnect(session: MediaSession, controller: MediaSession.ControllerInfo) {
            PlaybackStateHolder.attach(session.player)
        }
    }

    private fun buildSource(
        videoUrl: String,
        audioUrl: String?,
        mediaType: String?,
        videoId: String?,
        title: String,
        artist: String?,
        artworkUrl: String?,
    ): MediaSource {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(MyTubeDownloader.USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(20_000)
            .setReadTimeoutMs(30_000)
        val cacheable = !isLocalMediaUri(videoUrl) &&
            (audioUrl.isNullOrBlank() || !isLocalMediaUri(audioUrl))
        val dataSourceFactory = if (cacheable) {
            CacheDataSource.Factory()
                .setCache(VideoCache.get(this))
                .setUpstreamDataSourceFactory(DefaultDataSource.Factory(this, httpFactory))
                .setCacheKeyFactory { dataSpec -> dataSpec.key ?: dataSpec.uri.toString() }
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        } else {
            DefaultDataSource.Factory(this, httpFactory)
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setArtworkUri(artworkUrl?.toUri())
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .build()

        val videoItem = MediaItem.Builder()
            .setUri(videoUrl)
            .setMediaId(videoUrl)
            .setMediaMetadata(metadata)
            .apply {
                if (cacheable) {
                    streamCacheKey(videoId, "video", videoUrl)?.let(::setCustomCacheKey)
                }
            }
            .build()

        return when (mediaType) {
            PlaybackCommands.TYPE_HLS -> HlsMediaSource.Factory(dataSourceFactory)
                .createMediaSource(videoItem)

            PlaybackCommands.TYPE_DASH -> DashMediaSource.Factory(dataSourceFactory)
                .createMediaSource(videoItem)

            else -> {
                val videoSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(videoItem)
                if (audioUrl.isNullOrBlank()) {
                    videoSource
                } else {
                    val audioItem = MediaItem.Builder()
                        .setUri(audioUrl)
                        .apply {
                            if (cacheable) {
                                streamCacheKey(videoId, "audio", audioUrl)
                                    ?.let(::setCustomCacheKey)
                            }
                        }
                        .build()
                    MergingMediaSource(
                        videoSource,
                        ProgressiveMediaSource.Factory(dataSourceFactory)
                            .createMediaSource(audioItem),
                    )
                }
            }
        }
    }

    private fun isLocalMediaUri(url: String): Boolean =
        url.startsWith("content://", ignoreCase = true) ||
            url.startsWith("file://", ignoreCase = true)
}

object PlaybackCommands {
    const val SET_SOURCE = "com.jiangood.mytube.SET_SOURCE"
    const val SET_VIDEO_DISABLED = "com.jiangood.mytube.SET_VIDEO_DISABLED"

    const val KEY_VIDEO_URL = "video_url"
    const val KEY_AUDIO_URL = "audio_url"
    const val KEY_MEDIA_TYPE = "media_type"
    const val KEY_VIDEO_ID = "video_id"
    const val KEY_TITLE = "title"
    const val KEY_ARTIST = "artist"
    const val KEY_ARTWORK = "artwork"
    const val KEY_POSITION = "position"
    const val KEY_PLAY_WHEN_READY = "play_when_ready"
    const val KEY_VIDEO_DISABLED = "video_disabled"

    const val TYPE_HLS = "hls"
    const val TYPE_DASH = "dash"
    const val TYPE_PROGRESSIVE = "progressive"
}

/**
 * Tiny bridge between the playback service / player screen and the activity
 * that owns the picture-in-picture window.
 */
object PlaybackStateHolder {
    private val _isPlaying = kotlinx.coroutines.flow.MutableStateFlow(false)
    val isPlaying: kotlinx.coroutines.flow.StateFlow<Boolean> = _isPlaying

    private val _isInPip = kotlinx.coroutines.flow.MutableStateFlow(false)
    val isInPip: kotlinx.coroutines.flow.StateFlow<Boolean> = _isInPip

    private val _aspectRatio = kotlinx.coroutines.flow.MutableStateFlow(16f / 9f)
    val aspectRatio: kotlinx.coroutines.flow.StateFlow<Float> = _aspectRatio

    private val _positionMs = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val positionMs: kotlinx.coroutines.flow.StateFlow<Long> = _positionMs

    private val _durationMs = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val durationMs: kotlinx.coroutines.flow.StateFlow<Long> = _durationMs

    private val scope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate,
    )

    init {
        scope.launch {
            while (true) {
                player?.let { current ->
                    _positionMs.value = current.currentPosition.coerceAtLeast(0)
                    val duration = current.duration
                    if (duration > 0) _durationMs.value = duration
                }
                kotlinx.coroutines.delay(1_000)
            }
        }
    }

    private val _listenMode = kotlinx.coroutines.flow.MutableStateFlow(false)
    val listenModeFlow: kotlinx.coroutines.flow.StateFlow<Boolean> = _listenMode

    @Volatile var autoEnterPip: Boolean = true
    @Volatile var backgroundPlaybackEnabled: Boolean = true
    @Volatile var listenMode: Boolean = false
        set(value) {
            field = value
            _listenMode.value = value
        }

    @Volatile private var measuredBandwidthBps = 0

    private var player: Player? = null
    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            _isPlaying.value = playing
        }

        override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _aspectRatio.value = videoSize.width.toFloat() / videoSize.height.toFloat()
            }
        }
    }

    private val analyticsListener = object : AnalyticsListener {
        override fun onBandwidthEstimate(
            eventTime: AnalyticsListener.EventTime,
            elapsedMs: Int,
            bytesTransferred: Long,
            bitrateEstimate: Long,
        ) {
            if (bitrateEstimate > 0) {
                measuredBandwidthBps = bitrateEstimate
                    .coerceAtMost(Int.MAX_VALUE.toLong())
                    .toInt()
            }
        }
    }

    fun attach(player: Player) {
        if (this.player === player) return
        (this.player as? ExoPlayer)?.removeAnalyticsListener(analyticsListener)
        this.player?.removeListener(listener)
        this.player = player
        player.addListener(listener)
        (player as? ExoPlayer)?.addAnalyticsListener(analyticsListener)
        _isPlaying.value = player.isPlaying
        _positionMs.value = player.currentPosition.coerceAtLeast(0)
        if (player.duration > 0) _durationMs.value = player.duration
        val size = player.videoSize
        if (size.width > 0 && size.height > 0) {
            _aspectRatio.value = size.width.toFloat() / size.height.toFloat()
        }
    }

    fun setInPip(inPip: Boolean) {
        _isInPip.value = inPip
    }

    fun pause() {
        runCatching { player?.pause() }
    }

    fun currentPlayer(): Player? = player

    /**
     * ExoPlayer's latest throughput estimate in bits per second, or 0 while it
     * has not measured enough samples yet.
     */
    fun bandwidthEstimateBps(): Int = measuredBandwidthBps

    fun togglePlayPause() {
        runCatching {
            player?.let { if (it.isPlaying) it.pause() else it.play() }
        }
    }

    fun stop() {
        runCatching {
            player?.let {
                it.stop()
                it.clearMediaItems()
            }
        }
        _positionMs.value = 0L
        _durationMs.value = 0L
    }

    fun setVideoDisabled(disabled: Boolean) {
        runCatching {
            player?.let {
                it.trackSelectionParameters = it.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, disabled)
                    .build()
            }
        }
    }
}
