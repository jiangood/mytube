package com.jiangood.mytube.playback

import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.jiangood.mytube.data.extractor.MyTubeDownloader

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
        mediaSession = MediaSession.Builder(this, player)
            .setCallback(PlaybackCallback())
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
                                title = args.getString(PlaybackCommands.KEY_TITLE).orEmpty(),
                                artist = args.getString(PlaybackCommands.KEY_ARTIST),
                                artworkUrl = args.getString(PlaybackCommands.KEY_ARTWORK),
                            ),
                            startPosition,
                        )
                        exoPlayer.prepare()
                        exoPlayer.play()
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
        title: String,
        artist: String?,
        artworkUrl: String?,
    ): MediaSource {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(MyTubeDownloader.USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(20_000)
            .setReadTimeoutMs(30_000)
        val dataSourceFactory = DefaultDataSource.Factory(this, httpFactory)

        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setArtworkUri(artworkUrl?.let(android.net.Uri::parse))
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .build()

        val videoItem = MediaItem.Builder()
            .setUri(videoUrl)
            .setMediaId(videoUrl)
            .setMediaMetadata(metadata)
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
                    val audioItem = MediaItem.Builder().setUri(audioUrl).build()
                    MergingMediaSource(
                        videoSource,
                        ProgressiveMediaSource.Factory(dataSourceFactory)
                            .createMediaSource(audioItem),
                    )
                }
            }
        }
    }
}

object PlaybackCommands {
    const val SET_SOURCE = "com.jiangood.mytube.SET_SOURCE"
    const val SET_VIDEO_DISABLED = "com.jiangood.mytube.SET_VIDEO_DISABLED"

    const val KEY_VIDEO_URL = "video_url"
    const val KEY_AUDIO_URL = "audio_url"
    const val KEY_MEDIA_TYPE = "media_type"
    const val KEY_TITLE = "title"
    const val KEY_ARTIST = "artist"
    const val KEY_ARTWORK = "artwork"
    const val KEY_POSITION = "position"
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

    @Volatile var autoEnterPip: Boolean = true
    @Volatile var backgroundPlaybackEnabled: Boolean = true
    @Volatile var hasVideo: Boolean = true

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

    fun attach(player: Player) {
        if (this.player === player) return
        this.player?.removeListener(listener)
        this.player = player
        player.addListener(listener)
        _isPlaying.value = player.isPlaying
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
