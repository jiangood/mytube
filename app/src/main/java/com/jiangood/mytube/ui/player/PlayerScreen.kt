package com.jiangood.mytube.ui.player

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import androidx.media3.ui.compose.material3.Player as Media3Player
import androidx.media3.ui.compose.material3.buttons.PlayPauseButton
import androidx.media3.ui.compose.material3.indicator.DurationText
import androidx.media3.ui.compose.material3.indicator.PositionText
import androidx.media3.ui.compose.indicators.ProgressIndicator
import coil.compose.AsyncImage
import com.jiangood.mytube.MainActivity
import com.jiangood.mytube.R
import com.jiangood.mytube.cast.CastMedia
import com.jiangood.mytube.data.local.AppSettings
import com.jiangood.mytube.data.local.LibraryData
import com.jiangood.mytube.data.local.filterBlocked
import com.jiangood.mytube.data.model.AudioTrack
import com.jiangood.mytube.data.model.ChannelDetails
import com.jiangood.mytube.data.model.CommentItem
import com.jiangood.mytube.data.model.SubtitleTrack
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.subtitle.SubtitleParagraph
import com.jiangood.mytube.data.subtitle.TranscriptBuilder
import com.jiangood.mytube.playback.NowPlaying
import com.jiangood.mytube.playback.PlaybackCommands
import com.jiangood.mytube.playback.PlaybackQueue
import com.jiangood.mytube.playback.PlaybackService
import com.jiangood.mytube.playback.PlaybackStateHolder
import com.jiangood.mytube.playback.SleepTimer
import com.jiangood.mytube.ui.cast.CastSheet
import com.jiangood.mytube.ui.components.DownloadOptionsSheet
import com.jiangood.mytube.ui.components.HtmlText
import com.jiangood.mytube.ui.components.audioTrackDescription
import com.jiangood.mytube.ui.components.VideoCard
import com.jiangood.mytube.ui.rememberCastRepository
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.ui.rememberDownloadRepository
import com.jiangood.mytube.ui.rememberLibraryRepository
import com.jiangood.mytube.ui.rememberSettingsRepository
import com.jiangood.mytube.ui.requestNotificationPermission
import com.jiangood.mytube.ui.subscriberLabel
import com.jiangood.mytube.ui.viewCountLabel
import com.jiangood.mytube.util.AppLog
import com.jiangood.mytube.util.ChineseText
import com.jiangood.mytube.util.Formats
import com.jiangood.mytube.util.MediaSelection
import com.jiangood.mytube.util.YouTubeUrl
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

private const val SEEK_STEP_MS = 10_000L

@Composable
fun PlayerScreen(
    videoId: String,
    localUri: String? = null,
    startSeconds: Long = 0,
    onBack: () -> Unit,
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    onListenClick: (String) -> Unit,
) {
    val repository = rememberContentRepository()
    val downloadRepository = rememberDownloadRepository()
    val viewModel: PlayerViewModel = viewModel(
        factory = viewModelFactory {
            initializer { PlayerViewModel(repository, downloadRepository) }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(videoId, localUri) { viewModel.load(videoId, localUri) }

    when {
        state.loading && state.details == null -> {
            PlayerLoadingPlaceholder(videoId = videoId, onBack = onBack)
        }

        state.error && state.details == null -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                PlayerBackdrop(videoId = videoId)
                PlayerBackButton(
                    onBack = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(4.dp),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.player_error),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(state.errorReason.messageRes),
                        color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    state.errorDetail?.let { detail ->
                        Text(
                            text = detail,
                            color = Color.White.copy(alpha = 0.55f),
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    Button(
                        onClick = { viewModel.load(videoId, localUri) },
                        modifier = Modifier.padding(top = 16.dp),
                    ) {
                        Text(stringResource(R.string.retry))
                    }
                }
            }
        }

        state.details != null -> {
            PlayerContent(
                details = state.details!!,
                localUri = localUri,
                startSeconds = startSeconds,
                playerState = state,
                viewModel = viewModel,
                onBack = onBack,
                onVideoClick = onVideoClick,
                onChannelClick = onChannelClick,
                onListenClick = onListenClick,
            )
        }
    }
}

@Composable
private fun PlayerLoadingPlaceholder(
    videoId: String,
    onBack: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        PlayerBackdrop(videoId = videoId)
        CircularProgressIndicator(
            modifier = Modifier
                .align(Alignment.Center)
                .size(32.dp),
            color = Color.White,
            strokeWidth = 3.dp,
        )
        PlayerBackButton(
            onBack = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(4.dp),
        )
    }
}

@Composable
private fun PlayerBackdrop(
    videoId: String,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        AsyncImage(
            model = videoThumbnailUrl(videoId),
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .blur(24.dp)
                .alpha(0.6f),
            contentScale = ContentScale.Crop,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.35f),
                            Color.Black.copy(alpha = 0.88f),
                        ),
                    ),
                ),
        )
    }
}

private fun videoThumbnailUrl(videoId: String): String =
    "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun PlayerContent(
    details: VideoDetails,
    localUri: String?,
    startSeconds: Long,
    playerState: PlayerUiState,
    viewModel: PlayerViewModel,
    onBack: () -> Unit,
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    onListenClick: (String) -> Unit,
) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val localPlayback = !localUri.isNullOrBlank()
    val inPip by PlaybackStateHolder.isInPip.collectAsStateWithLifecycle()
    val videoAspect by PlaybackStateHolder.aspectRatio.collectAsStateWithLifecycle()
    val library = rememberLibraryRepository()
    val libraryData by library.data.collectAsStateWithLifecycle(initialValue = LibraryData())
    val relatedVideos = remember(details.related, libraryData) {
        libraryData.filterBlocked(details.related)
    }
    val favoriteIds = remember(libraryData.favorites) {
        libraryData.favorites.mapTo(mutableSetOf()) { it.videoId }
    }
    val downloadRepository = rememberDownloadRepository()
    val castRepository = rememberCastRepository()
    val castState by castRepository.state.collectAsStateWithLifecycle()
    val settingsRepository = rememberSettingsRepository()
    val settings by settingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = AppSettings(),
    )
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var selectedTab by rememberSaveable(details.videoId) { mutableIntStateOf(0) }
    val tabItemIndex = if (details.uploaderId.isNullOrBlank()) 1 else 2

    fun selectTab(index: Int) {
        if (selectedTab == index) return
        selectedTab = index
        if (listState.firstVisibleItemIndex > tabItemIndex) {
            scope.launch { listState.scrollToItem(tabItemIndex) }
        }
    }
    val isFavorite = libraryData.favorites.any { it.videoId == details.videoId }
    val isSubscribed = details.uploaderId?.let { id ->
        libraryData.subscriptions.any { it.channelId == id }
    } == true
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var isFullscreen by rememberSaveable { mutableStateOf(landscape) }
    val pipSupported = remember(context) {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    LaunchedEffect(landscape) { isFullscreen = landscape }
    val fullscreen = isFullscreen

    val sessionToken = remember(context) {
        SessionToken(context, ComponentName(context, PlaybackService::class.java))
    }
    val controllerFuture = remember(context) {
        MediaController.Builder(context, sessionToken).buildAsync()
    }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var controllerError by remember { mutableStateOf(false) }

    DisposableEffect(controllerFuture) {
        val listener = Runnable {
            runCatching { controllerFuture.get() }
                .onSuccess { controller = it }
                .onFailure { controllerError = true }
        }
        controllerFuture.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose { MediaController.releaseFuture(controllerFuture) }
    }

    var autoQuality by remember(details.videoId) { mutableStateOf(true) }
    var selectedQualityIndex by remember(details.videoId) {
        mutableIntStateOf(
            MediaSelection.defaultQualityIndex(details.qualities)
                .takeIf { it >= 0 } ?: 0,
        )
    }
    var selectedAudioIndex by remember(details.videoId) {
        mutableIntStateOf(chooseAudioIndex(details.audioTracks, "auto"))
    }
    var resumePosition by remember { mutableLongStateOf(0L) }
    var resumeMillis by remember(details.videoId) { mutableStateOf<Long?>(null) }
    var resumeLoaded by remember(details.videoId) { mutableStateOf(false) }
    var sourceReload by remember { mutableIntStateOf(0) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(details.durationSeconds * 1000) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var playWhenReadyState by remember { mutableStateOf(true) }
    var speed by remember { mutableFloatStateOf(1f) }
    var controlsVisible by remember { mutableStateOf(true) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showDownloadSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showCastSheet by remember { mutableStateOf(false) }
    var showSubtitlesSheet by remember { mutableStateOf(false) }
    var playbackFailure by remember { mutableStateOf<PlaybackFailure?>(null) }
    val downloadStarted = stringResource(R.string.download_started)

    BackHandler {
        if (isFullscreen) {
            isFullscreen = false
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else {
            onBack()
        }
    }

    LaunchedEffect(details, localUri) {
        NowPlaying.set(details, localUri?.takeIf { it.isNotBlank() })
    }

    LaunchedEffect(details.videoId, settings.watchHistory) {
        if (settings.watchHistory) {
            library.addHistory(details)
        }
    }

    LaunchedEffect(details.videoId, startSeconds) {
        val saved = runCatching {
            library.data.first().progress[details.videoId]
        }.getOrNull()
        resumeMillis = if (startSeconds > 0) startSeconds * 1000 else saved
        resumeLoaded = true
    }

    LaunchedEffect(details.videoId) {
        viewModel.loadComments()
    }

    LaunchedEffect(details.videoId) {
        showSubtitlesSheet = false
    }

    LaunchedEffect(controller, details.videoId) {
        val player = controller ?: return@LaunchedEffect
        player.sendCustomCommand(
            SessionCommand(PlaybackCommands.SET_VIDEO_DISABLED, Bundle.EMPTY),
            Bundle().apply { putBoolean(PlaybackCommands.KEY_VIDEO_DISABLED, false) },
        )
    }

    // The television takes over playback, so silence the local copy.
    LaunchedEffect(castState.session?.mediaUri, controller) {
        val session = castState.session ?: return@LaunchedEffect
        if (!localUri.isNullOrBlank() && session.mediaUri == localUri) {
            controller?.pause()
        }
    }

    DisposableEffect(controller, details.videoId, settings.autoPlayNext, relatedVideos) {
        val player = controller
        if (player == null) {
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    isBuffering = playbackState == Player.STATE_BUFFERING
                    if (playbackState == Player.STATE_ENDED) {
                        controlsVisible = true
                        scope.launch { library.clearProgress(details.videoId) }
                        if (settings.autoPlayNext && !SleepTimer.untilEnd.value) {
                            val nextId = PlaybackQueue.next(details.videoId)
                                ?: relatedVideos
                                    .firstOrNull { it.videoId != details.videoId }
                                    ?.videoId
                            if (nextId != null) onVideoClick(nextId)
                        }
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    AppLog.w(
                        "Player",
                        "Playback error for ${details.videoId}: ${error.failureDetail()}",
                        error,
                    )
                    playbackFailure = PlaybackFailure(
                        reason = error.toPlayerFailureReason(),
                        detail = error.failureDetail(),
                    )
                }

                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }

                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    playWhenReadyState = playWhenReady
                }
            }
            player.addListener(listener)
            isPlaying = player.isPlaying
            playWhenReadyState = player.playWhenReady
            speed = player.playbackParameters.speed
            onDispose { player.removeListener(listener) }
        }
    }

    LaunchedEffect(
        controller,
        details.videoId,
        localUri,
        selectedQualityIndex,
        selectedAudioIndex,
        resumeLoaded,
        sourceReload,
    ) {
        val player = controller ?: return@LaunchedEffect
        if (!resumeLoaded) return@LaunchedEffect
        val saved = resumeMillis ?: 0L
        val quality = details.qualities.getOrNull(selectedQualityIndex)
        val videoUrl = if (localPlayback) {
            localUri
        } else {
            quality?.videoUrl ?: details.hlsUrl ?: details.dashUrl
        }
        if (videoUrl.isNullOrBlank()) {
            AppLog.w(
                "Player",
                "No playable stream for ${details.videoId} (quality=${quality?.label})",
            )
            playbackFailure = PlaybackFailure(
                reason = PlayerFailureReason.NoStream,
                detail = quality?.label,
            )
            return@LaunchedEffect
        }
        val audioUrl = if (localPlayback) {
            null
        } else {
            when {
                quality?.isVideoOnly == true ->
                    details.audioTracks.getOrNull(selectedAudioIndex)?.url ?: quality.audioUrl
                else -> quality?.audioUrl
            }
        }
        val mediaType = when {
            localPlayback -> PlaybackCommands.TYPE_PROGRESSIVE
            quality != null -> PlaybackCommands.TYPE_PROGRESSIVE
            !details.hlsUrl.isNullOrBlank() -> PlaybackCommands.TYPE_HLS
            else -> PlaybackCommands.TYPE_DASH
        }
        val totalMs = (details.durationSeconds * 1000).takeIf { it > 0 }
        val candidate = resumePosition.takeIf { it > 0 } ?: saved
        val startPosition = if (totalMs != null && isNearEnd(candidate, totalMs)) 0L else candidate
        val shouldPlay = if (resumePosition > 0) playWhenReadyState else true
        val args = Bundle().apply {
            putString(PlaybackCommands.KEY_VIDEO_URL, videoUrl)
            putString(PlaybackCommands.KEY_AUDIO_URL, audioUrl)
            putString(PlaybackCommands.KEY_MEDIA_TYPE, mediaType)
            putString(PlaybackCommands.KEY_TITLE, details.title)
            putString(PlaybackCommands.KEY_ARTIST, details.uploader)
            putString(PlaybackCommands.KEY_ARTWORK, details.thumbnailUrl)
            putLong(PlaybackCommands.KEY_POSITION, startPosition)
            putBoolean(PlaybackCommands.KEY_PLAY_WHEN_READY, shouldPlay)
        }
        resumePosition = 0
        playbackFailure = null
        player.sendCustomCommand(
            SessionCommand(PlaybackCommands.SET_SOURCE, Bundle.EMPTY),
            args,
        )
    }

    LaunchedEffect(controller, details.videoId, autoQuality, localPlayback) {
        if (!autoQuality || localPlayback) return@LaunchedEffect
        while (true) {
            val estimate = PlaybackStateHolder.bandwidthEstimateBps()
            if (estimate > 0) {
                val target = MediaSelection.autoQualityIndex(
                    qualities = details.qualities,
                    bandwidthBps = estimate,
                    currentIndex = selectedQualityIndex,
                )
                val activeController = controller
                if (target >= 0 && target != selectedQualityIndex && activeController != null) {
                    resumePosition = activeController.currentPosition.coerceAtLeast(0L)
                    selectedQualityIndex = target
                }
            }
            delay(5_000)
        }
    }

    LaunchedEffect(controller, details.videoId) {
        val player = controller ?: return@LaunchedEffect
        var lastSaved = 0L
        var cleared = false
        try {
            while (true) {
                val current = player.currentPosition.coerceAtLeast(0)
                position = current
                val playerDuration = player.duration
                if (playerDuration > 0) duration = playerDuration
                isPlaying = player.isPlaying
                speed = player.playbackParameters.speed
                val total = player.duration
                if (isNearEnd(current, total)) {
                    if (!cleared) {
                        library.clearProgress(details.videoId)
                        cleared = true
                    }
                    lastSaved = -1L
                } else if (current > 0 && (lastSaved < 0 || abs(current - lastSaved) >= 10_000)) {
                    library.saveProgress(details.videoId, current)
                    lastSaved = current
                }
                delay(1_000)
            }
        } finally {
            withContext(NonCancellable) {
                val finalPosition = position.coerceAtLeast(0)
                if (isNearEnd(finalPosition, duration)) {
                    library.clearProgress(details.videoId)
                } else if (finalPosition > 0) {
                    library.saveProgress(details.videoId, finalPosition)
                }
            }
        }
    }

    DisposableEffect(fullscreen) {
        val activity = context.findActivity()
        val window = activity?.window
        val insets = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (fullscreen) {
            insets?.hide(WindowInsetsCompat.Type.systemBars())
            insets?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            insets?.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            insets?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(Unit) {
        val window = activity?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    fun toggleFullscreen() {
        val entering = !isFullscreen
        isFullscreen = entering
        activity?.requestedOrientation = if (entering) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val posterUrl = details.thumbnailUrl ?: videoThumbnailUrl(details.videoId)
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val maxPlayerHeight = with(density) {
        (windowInfo.containerSize.height * 0.62f).toDp()
    }
    val playerSurfaceModifier = if (fullscreen || inPip) {
        Modifier.fillMaxSize()
    } else {
        Modifier
            .fillMaxWidth()
            .heightIn(max = maxPlayerHeight)
            .aspectRatio(videoAspect.coerceIn(1f, 16f / 9f))
    }

    if (fullscreen || inPip) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            PlayerSurface(
                controller = controller,
                isBuffering = isBuffering,
                playbackErrorReason = if (controllerError) {
                    PlayerFailureReason.Service
                } else {
                    playbackFailure?.reason
                },
                playbackErrorDetail = if (controllerError) null else playbackFailure?.detail,
                inPip = inPip,
                fullscreen = true,
                controlsVisible = controlsVisible,
                isPlaying = isPlaying,
                posterUrl = posterUrl,
                speed = speed,
                qualitiesAvailable = !localPlayback && details.qualities.isNotEmpty(),
                pipSupported = pipSupported,
                onBack = onBack,
                onToggleControls = { controlsVisible = !controlsVisible },
                onFullscreen = ::toggleFullscreen,
                onQuality = { showQualitySheet = true },
                onSpeed = { showSpeedSheet = true },
                onListen = { onListenClick(details.videoId) },
                onDownload = { showDownloadSheet = true },
                onSubtitles = {
                    viewModel.loadSubtitles()
                    showSubtitlesSheet = true
                },
                subtitlesAvailable = details.subtitles.isNotEmpty(),
                onPip = { (context.findActivity() as? MainActivity)?.enterPipMode() },
                onRetry = {
                    playbackFailure = null
                    controllerError = false
                    resumePosition = controller?.currentPosition ?: 0L
                    sourceReload++
                },
                modifier = playerSurfaceModifier,
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding(),
        ) {
            PlayerSurface(
                controller = controller,
                isBuffering = isBuffering,
                playbackErrorReason = if (controllerError) {
                    PlayerFailureReason.Service
                } else {
                    playbackFailure?.reason
                },
                playbackErrorDetail = if (controllerError) null else playbackFailure?.detail,
                inPip = inPip,
                fullscreen = false,
                controlsVisible = controlsVisible,
                isPlaying = isPlaying,
                posterUrl = posterUrl,
                speed = speed,
                qualitiesAvailable = !localPlayback && details.qualities.isNotEmpty(),
                pipSupported = pipSupported,
                onBack = onBack,
                onToggleControls = { controlsVisible = !controlsVisible },
                onFullscreen = ::toggleFullscreen,
                onQuality = { showQualitySheet = true },
                onSpeed = { showSpeedSheet = true },
                onListen = { onListenClick(details.videoId) },
                onDownload = { showDownloadSheet = true },
                onSubtitles = {
                    viewModel.loadSubtitles()
                    showSubtitlesSheet = true
                },
                subtitlesAvailable = details.subtitles.isNotEmpty(),
                onPip = { (context.findActivity() as? MainActivity)?.enterPipMode() },
                onRetry = {
                    playbackFailure = null
                    controllerError = false
                    resumePosition = controller?.currentPosition ?: 0L
                    sourceReload++
                },
                modifier = playerSurfaceModifier,
            )

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                item {
                    VideoInfoHeader(
                        details = details,
                        localPlayback = localPlayback,
                        isFavorite = isFavorite,
                        speed = speed,
                        pipSupported = pipSupported,
                        onToggleFavorite = { scope.launch { library.toggleFavorite(details) } },
                        onQuality = { showQualitySheet = true },
                        onSpeed = { showSpeedSheet = true },
                        onDownload = { showDownloadSheet = true },
                        onListen = { onListenClick(details.videoId) },
                        onSubtitles = {
                            viewModel.loadSubtitles()
                            showSubtitlesSheet = true
                        },
                        onPip = { (context.findActivity() as? MainActivity)?.enterPipMode() },
                        onShare = { shareVideo(context, details.videoId) },
                        onCast = if (localPlayback) {
                            { showCastSheet = true }
                        } else {
                            null
                        },
                    )
                }
                if (!details.uploaderId.isNullOrBlank()) {
                    item {
                        ChannelRow(
                            details = details,
                            isSubscribed = isSubscribed,
                            onChannelClick = {
                                onChannelClick(details.uploaderId)
                            },
                            onToggleSubscription = {
                                scope.launch {
                                    library.toggleSubscription(
                                        ChannelDetails(
                                            channelId = details.uploaderId,
                                            name = details.uploader.orEmpty(),
                                            avatarUrl = details.uploaderAvatarUrl,
                                            bannerUrl = null,
                                            subscriberCount = details.uploaderSubscriberCount,
                                            description = details.description,
                                        ),
                                    )
                                }
                            },
                        )
                    }
                }
                stickyHeader {
                    Surface(tonalElevation = 2.dp) {
                        PrimaryTabRow(selectedTabIndex = selectedTab) {
                            Tab(
                                selected = selectedTab == 0,
                                onClick = { selectTab(0) },
                                text = { Text(stringResource(R.string.comments)) },
                            )
                            Tab(
                                selected = selectedTab == 1,
                                onClick = { selectTab(1) },
                                text = { Text(stringResource(R.string.related)) },
                            )
                        }
                    }
                }
                if (selectedTab == 0) {
                    if (playerState.commentsLoading && playerState.comments.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (playerState.commentsDisabled) {
                        item {
                            Text(
                                text = stringResource(R.string.comments_disabled),
                                modifier = Modifier.padding(16.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else if (playerState.commentsError && playerState.comments.isEmpty()) {
                        item {
                            TextButton(
                                onClick = viewModel::retryComments,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            ) {
                                Text(stringResource(R.string.comments_failed))
                            }
                        }
                    } else if (playerState.comments.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.no_comments),
                                modifier = Modifier.padding(16.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        items(playerState.comments, key = { it.commentId }) { comment ->
                            CommentRow(comment)
                        }
                        if (playerState.commentsNextPage != null) {
                            item {
                                TextButton(
                                    onClick = viewModel::loadMoreComments,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                ) {
                                    Text(stringResource(R.string.show_more))
                                }
                            }
                        }
                    }
                } else if (relatedVideos.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.no_results),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    items(
                        relatedVideos.distinctBy { it.videoId },
                        key = { it.videoId },
                    ) { item ->
                        VideoCard(
                            item = item,
                            onClick = {
                                PlaybackQueue.clear()
                                onVideoClick(item.videoId)
                            },
                            onChannelClick = onChannelClick,
                            isFavorite = item.videoId in favoriteIds,
                        )
                    }
                }
            }
        }
    }

    if (showQualitySheet) {
        QualitySheet(
            details = details,
            autoQuality = autoQuality,
            selectedQualityIndex = selectedQualityIndex,
            selectedAudioIndex = selectedAudioIndex,
            onSelectAuto = {
                autoQuality = true
                showQualitySheet = false
            },
            onSelectQuality = { index ->
                autoQuality = false
                if (index != selectedQualityIndex) {
                    resumePosition = controller?.currentPosition ?: 0L
                    selectedQualityIndex = index
                }
                showQualitySheet = false
            },
            onSelectAudio = { index ->
                resumePosition = controller?.currentPosition ?: 0L
                selectedAudioIndex = index
                showQualitySheet = false
            },
            onDismiss = { showQualitySheet = false },
        )
    }

    if (showDownloadSheet) {
        DownloadOptionsSheet(
            details = details,
            initialAudioIndex = selectedAudioIndex,
            onDownload = { _, quality ->
                requestNotificationPermission(context)
                downloadRepository.enqueue(details, quality)
                Toast.makeText(
                    context,
                    downloadStarted,
                    Toast.LENGTH_SHORT,
                ).show()
                showDownloadSheet = false
            },
            onDismiss = { showDownloadSheet = false },
        )
    }

    if (showSpeedSheet) {
        SpeedSheet(
            speed = speed,
            onSelect = { value ->
                speed = value
                controller?.setPlaybackSpeed(value)
                showSpeedSheet = false
            },
            onDismiss = { showSpeedSheet = false },
        )
    }

    if (showCastSheet && !localUri.isNullOrBlank()) {
        CastSheet(
            media = CastMedia(
                title = details.title,
                contentUri = localUri.toUri(),
            ),
            onDismiss = { showCastSheet = false },
        )
    }

    if (showSubtitlesSheet) {
        SubtitlesSheet(
            title = details.title,
            tracks = details.subtitles,
            state = playerState,
            onSelectTrack = { viewModel.loadSubtitles(it) },
            onRetry = viewModel::retrySubtitles,
            onDismiss = { showSubtitlesSheet = false },
        )
    }

}

@androidx.annotation.OptIn(UnstableApi::class, ExperimentalApi::class)
@Composable
private fun PlayerSurface(
    controller: MediaController?,
    isBuffering: Boolean,
    playbackErrorReason: PlayerFailureReason?,
    playbackErrorDetail: String?,
    inPip: Boolean,
    fullscreen: Boolean,
    controlsVisible: Boolean,
    isPlaying: Boolean,
    posterUrl: String?,
    speed: Float,
    qualitiesAvailable: Boolean,
    pipSupported: Boolean,
    onBack: () -> Unit,
    onToggleControls: () -> Unit,
    onFullscreen: () -> Unit,
    onQuality: () -> Unit,
    onSpeed: () -> Unit,
    onListen: () -> Unit,
    onDownload: () -> Unit,
    onSubtitles: () -> Unit,
    subtitlesAvailable: Boolean,
    onPip: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showMenu by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var seekHint by remember { mutableIntStateOf(0) } // -1 rewind, 1 forward, 0 hidden
    var seekHintToken by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val rewindLabel = stringResource(R.string.seek_back_10_desc)
    val forwardLabel = stringResource(R.string.seek_forward_10_desc)
    val showControls = controlsVisible && !inPip

    fun flashSeekHint(direction: Int) {
        seekHint = direction
        val token = ++seekHintToken
        scope.launch {
            delay(700)
            if (token == seekHintToken) seekHint = 0
        }
    }

    fun seekBy(deltaMs: Long) {
        val player = controller ?: return
        val duration = player.duration
        val position = player.currentPosition + deltaMs
        player.seekTo(
            if (duration > 0) position.coerceIn(0L, duration) else position.coerceAtLeast(0L),
        )
        flashSeekHint(if (deltaMs < 0) -1 else 1)
    }

    LaunchedEffect(showControls) {
        if (!showControls) showMenu = false
    }

    // Keep the controls on screen while paused, while the overflow menu is
    // open, or while the user is dragging the progress slider.
    LaunchedEffect(showControls, isPlaying, showMenu, isScrubbing) {
        if (showControls && isPlaying && !showMenu && !isScrubbing) {
            delay(4_000)
            onToggleControls()
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(rewindLabel) {
                        seekBy(-SEEK_STEP_MS)
                        true
                    },
                    CustomAccessibilityAction(forwardLabel) {
                        seekBy(SEEK_STEP_MS)
                        true
                    },
                )
            }
            .pointerInput(inPip, controller) {
                if (!inPip) {
                    detectTapGestures(
                        onTap = { onToggleControls() },
                        // Double-tap left/right to seek, double-tap the middle to
                        // toggle playback. Single tap still only toggles controls.
                        onDoubleTap = { offset ->
                            when {
                                offset.x < size.width * 0.35f -> seekBy(-SEEK_STEP_MS)
                                offset.x > size.width * 0.65f -> seekBy(SEEK_STEP_MS)
                                else -> controller?.let {
                                    if (it.isPlaying) it.pause() else it.play()
                                }
                            }
                        },
                    )
                }
            },
    ) {
        Media3Player(
            player = controller,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
            shutter = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                ) {
                    if (!posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = posterUrl,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.08f),
                                        Color.Black.copy(alpha = 0.45f),
                                    ),
                                ),
                            ),
                    )
                }
            },
            showControls = showControls,
            topControls = null,
            centerControls = null,
            bottomControls = { _, _ ->
                AnimatedVisibility(
                    visible = showControls,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)),
                                ),
                            )
                            .then(
                                if (fullscreen) {
                                    Modifier
                                        .displayCutoutPadding()
                                        .navigationBarsPadding()
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CompositionLocalProvider(
                            LocalMinimumInteractiveComponentSize provides 0.dp,
                        ) {
                            PlayPauseButton(
                                player = controller,
                                modifier = Modifier.size(48.dp),
                                iconSize = 20.dp,
                                tint = Color.White,
                            )
                            PositionText(
                                player = controller,
                                modifier = Modifier
                                    .widthIn(min = 40.dp)
                                    .padding(start = 2.dp, end = 4.dp),
                                color = Color.White,
                            )
                            CompactProgressSlider(
                                player = controller,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 4.dp),
                                onScrubStart = { isScrubbing = true },
                                onScrubEnd = { isScrubbing = false },
                            )
                            DurationText(
                                player = controller,
                                modifier = Modifier
                                    .widthIn(min = 40.dp)
                                    .padding(start = 4.dp, end = 4.dp),
                                color = Color.White,
                            )
                            if (fullscreen) {
                                Box {
                                    IconButton(
                                        onClick = { showMenu = true },
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(
                                            Icons.Outlined.MoreVert,
                                            contentDescription = stringResource(R.string.more),
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showMenu,
                                        onDismissRequest = { showMenu = false },
                                    ) {
                                        if (qualitiesAvailable) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.quality_audio)) },
                                                onClick = {
                                                    showMenu = false
                                                    onQuality()
                                                },
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    stringResource(
                                                        R.string.speed_value,
                                                        formatSpeed(speed),
                                                    ),
                                                )
                                            },
                                            onClick = {
                                                showMenu = false
                                                onSpeed()
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.listen_mode)) },
                                            onClick = {
                                                showMenu = false
                                                onListen()
                                            },
                                        )
                                        if (qualitiesAvailable) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.download)) },
                                                onClick = {
                                                    showMenu = false
                                                    onDownload()
                                                },
                                            )
                                        }
                                        if (subtitlesAvailable) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.subtitles)) },
                                                onClick = {
                                                    showMenu = false
                                                    onSubtitles()
                                                },
                                            )
                                        }
                                        if (pipSupported) {
                                            DropdownMenuItem(
                                                text = {
                                                    Text(stringResource(R.string.picture_in_picture))
                                                },
                                                onClick = {
                                                    showMenu = false
                                                    onPip()
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            IconButton(
                                onClick = onFullscreen,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = if (fullscreen) {
                                        Icons.Outlined.FullscreenExit
                                    } else {
                                        Icons.Outlined.Fullscreen
                                    },
                                    contentDescription = stringResource(
                                        if (fullscreen) {
                                            R.string.exit_fullscreen
                                        } else {
                                            R.string.fullscreen
                                        },
                                    ),
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            },
            errorOverlay = {
                val reason = playbackErrorReason
                if (reason != null && !inPip) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 360.dp)
                            .background(Color.Black.copy(alpha = 0.82f), RoundedCornerShape(12.dp))
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.playback_failed),
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(reason.messageRes),
                            color = Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        playbackErrorDetail?.let { detail ->
                            Text(
                                text = detail,
                                color = Color.White.copy(alpha = 0.55f),
                                style = MaterialTheme.typography.labelSmall,
                                textAlign = TextAlign.Center,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                        Button(
                            onClick = onRetry,
                            modifier = Modifier.padding(top = 12.dp),
                        ) {
                            Text(stringResource(R.string.retry))
                        }
                    }
                }
            },
        )

        if (showControls && !fullscreen && !inPip) {
            PlayerBackButton(
                onBack = onBack,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp),
                withScrim = true,
            )
        }

        if (seekHint != 0) {
            Row(
                modifier = Modifier
                    .align(
                        if (seekHint < 0) Alignment.CenterStart else Alignment.CenterEnd,
                    )
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.66f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (seekHint < 0) {
                        Icons.Outlined.FastRewind
                    } else {
                        Icons.Outlined.FastForward
                    },
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(
                        if (seekHint < 0) R.string.seek_back_10 else R.string.seek_forward_10,
                    ),
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }

        if (isBuffering && playbackErrorReason == null && !inPip) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(32.dp),
                color = Color.White,
                strokeWidth = 3.dp,
            )
        }
    }
}

@Composable
private fun PlayerBackButton(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    withScrim: Boolean = false,
) {
    IconButton(
        onClick = onBack,
        modifier = modifier.size(48.dp),
    ) {
        Box(
            modifier = Modifier
                .size(if (withScrim) 36.dp else 40.dp)
                .then(
                    if (withScrim) {
                        Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.38f))
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.back),
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompactProgressSlider(
    player: Player?,
    modifier: Modifier = Modifier,
    thumbColor: Color = Color.White,
    activeTrackColor: Color = MaterialTheme.colorScheme.primary,
    inactiveTrackColor: Color = Color.White.copy(alpha = 0.35f),
    onScrubStart: () -> Unit = {},
    onScrubEnd: () -> Unit = {},
) {
    var trackWidthPx by remember { mutableIntStateOf(0) }
    ProgressIndicator(
        player = player,
        totalTickCount = trackWidthPx,
    ) {
        var isDragging by remember { mutableStateOf(false) }
        var seekPosition by remember { mutableFloatStateOf(0f) }
        val enabled = changingProgressEnabled
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
            Slider(
                value = if (isDragging) seekPosition else currentPositionProgress,
                onValueChange = {
                    if (!isDragging) onScrubStart()
                    isDragging = true
                    seekPosition = it
                },
                onValueChangeFinished = {
                    updateCurrentPositionProgress(seekPosition)
                    isDragging = false
                    onScrubEnd()
                },
                modifier = modifier
                    .height(48.dp)
                    .onSizeChanged { (width, _) -> trackWidthPx = width },
                enabled = enabled,
                colors = SliderDefaults.colors(
                    thumbColor = thumbColor,
                    activeTrackColor = activeTrackColor,
                    inactiveTrackColor = inactiveTrackColor,
                ),
                thumb = {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .background(thumbColor, CircleShape),
                    )
                },
                track = { state ->
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp),
                    ) {
                        val centerY = size.height / 2f
                        drawLine(
                            color = inactiveTrackColor,
                            start = Offset(0f, centerY),
                            end = Offset(size.width, centerY),
                            strokeWidth = size.height,
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = activeTrackColor,
                            start = Offset(0f, centerY),
                            end = Offset(size.width * state.value, centerY),
                            strokeWidth = size.height,
                            cap = StrokeCap.Round,
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun VideoInfoHeader(
    details: VideoDetails,
    localPlayback: Boolean,
    isFavorite: Boolean,
    speed: Float,
    pipSupported: Boolean,
    onToggleFavorite: () -> Unit,
    onQuality: () -> Unit,
    onSpeed: () -> Unit,
    onDownload: () -> Unit,
    onListen: () -> Unit,
    onSubtitles: () -> Unit,
    onPip: () -> Unit,
    onShare: () -> Unit,
    onCast: (() -> Unit)? = null,
) {
    val views = if (details.viewCount > 0) viewCountLabel(details.viewCount) else null
    val uploadDate = Formats.uploadDate(
        epochMillis = details.uploadedAt,
        fallback = details.uploadDate,
        includeTime = details.uploadDate?.contains('T') == true,
    )
    val meta = listOfNotNull(views, uploadDate).joinToString(" · ")

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(
            text = details.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        if (meta.isNotEmpty()) {
            Text(
                text = meta,
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InfoActionButton(
                icon = if (isFavorite) {
                    Icons.Filled.Favorite
                } else {
                    Icons.Outlined.FavoriteBorder
                },
                label = stringResource(if (isFavorite) R.string.saved else R.string.save),
                contentDescription = stringResource(
                    if (isFavorite) R.string.saved else R.string.save,
                ),
                onClick = onToggleFavorite,
                tint = if (isFavorite) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (!localPlayback && details.qualities.isNotEmpty()) {
                InfoActionButton(
                    icon = Icons.Outlined.Tune,
                    label = stringResource(R.string.action_quality),
                    contentDescription = stringResource(R.string.quality_audio),
                    onClick = onQuality,
                )
            }
            InfoActionButton(
                icon = Icons.Outlined.Speed,
                label = stringResource(R.string.speed_value, formatSpeed(speed)),
                contentDescription = stringResource(
                    R.string.playback_speed_with_value,
                    formatSpeed(speed),
                ),
                onClick = onSpeed,
            )
            if (!localPlayback && details.qualities.isNotEmpty()) {
                InfoActionButton(
                    icon = Icons.Outlined.Download,
                    label = stringResource(R.string.download),
                    contentDescription = stringResource(R.string.download),
                    onClick = onDownload,
                )
            }
            InfoActionButton(
                icon = Icons.Outlined.Headphones,
                label = stringResource(R.string.listen_mode),
                contentDescription = stringResource(R.string.listen_mode),
                onClick = onListen,
            )
            if (details.subtitles.isNotEmpty()) {
                InfoActionButton(
                    icon = Icons.Outlined.Subtitles,
                    label = stringResource(R.string.subtitles),
                    contentDescription = stringResource(R.string.subtitles),
                    onClick = onSubtitles,
                )
            }
            if (pipSupported) {
                InfoActionButton(
                    icon = Icons.Outlined.PictureInPictureAlt,
                    label = stringResource(R.string.action_pip),
                    contentDescription = stringResource(R.string.picture_in_picture),
                    onClick = onPip,
                )
            }
            if (onCast != null) {
                InfoActionButton(
                    icon = Icons.Outlined.Cast,
                    label = stringResource(R.string.cast),
                    contentDescription = stringResource(R.string.cast),
                    onClick = onCast,
                )
            }
            InfoActionButton(
                icon = Icons.Outlined.Share,
                label = stringResource(R.string.share),
                contentDescription = stringResource(R.string.share),
                onClick = onShare,
            )
        }
    }
}

@Composable
private fun InfoActionButton(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Column(
        modifier = modifier
            .width(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = label,
            modifier = Modifier
                .padding(top = 4.dp)
                .clearAndSetSemantics { },
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ChannelRow(
    details: VideoDetails,
    isSubscribed: Boolean,
    onChannelClick: () -> Unit,
    onToggleSubscription: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onChannelClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AsyncImage(
            model = details.uploaderAvatarUrl,
            contentDescription = null,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentScale = ContentScale.Crop,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = details.uploader ?: stringResource(R.string.unknown_uploader),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            if (details.uploaderSubscriberCount > 0) {
                Text(
                    text = subscriberLabel(details.uploaderSubscriberCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Button(
            onClick = onToggleSubscription,
            modifier = Modifier.height(32.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
            colors = if (isSubscribed) {
                ButtonDefaults.filledTonalButtonColors()
            } else {
                ButtonDefaults.buttonColors()
            },
        ) {
            Text(
                text = stringResource(
                    if (isSubscribed) R.string.subscribed else R.string.subscribe,
                ),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun CommentRow(comment: CommentItem) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = comment.author,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                comment.publishedTime?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                if (comment.likeCount > 0) {
                    Icon(
                        imageVector = Icons.Outlined.ThumbUp,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = Formats.compactCount(comment.likeCount.toLong()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        val commentText = remember(comment.text) {
            ChineseText.htmlToSimplified(comment.text)
        }
        HtmlText(
            html = commentText,
            modifier = Modifier.padding(top = 2.dp),
            style = MaterialTheme.typography.bodySmall,
        )
    }
    HorizontalDivider()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubtitlesSheet(
    title: String,
    tracks: List<SubtitleTrack>,
    state: PlayerUiState,
    onSelectTrack: (SubtitleTrack) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sortedTracks = remember(tracks) {
        tracks.sortedWith(
            compareBy<SubtitleTrack> { it.autoGenerated }
                .thenBy { it.label.lowercase(Locale.ROOT) },
        )
    }
    val selectedTrack = sortedTracks.firstOrNull { it.url == state.subtitlesTrackUrl }
    val paragraphs = state.subtitleParagraphs

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.subtitles),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    selectedTrack?.let { track ->
                        Text(
                            text = track.label + if (track.autoGenerated) {
                                " · " + stringResource(R.string.subtitles_auto)
                            } else {
                                ""
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (paragraphs.isNotEmpty()) {
                    IconButton(
                        onClick = { copyTranscript(context, title, paragraphs) },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.subtitles_copy),
                        )
                    }
                }
            }
            if (sortedTracks.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sortedTracks.forEach { track ->
                        FilterChip(
                            selected = track.url == state.subtitlesTrackUrl,
                            onClick = { onSelectTrack(track) },
                            label = {
                                Text(
                                    track.label + if (track.autoGenerated) {
                                        " · " + stringResource(R.string.subtitles_auto_short)
                                    } else {
                                        ""
                                    },
                                )
                            },
                        )
                    }
                }
            }
            when {
                state.subtitlesLoading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = stringResource(R.string.subtitles_loading),
                            modifier = Modifier.padding(top = 12.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                state.subtitlesError -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.subtitles_failed),
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                        )
                        TextButton(
                            onClick = onRetry,
                            modifier = Modifier.padding(top = 8.dp),
                        ) {
                            Text(stringResource(R.string.retry))
                        }
                    }
                }

                paragraphs.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.subtitles_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                    ) {
                        itemsIndexed(paragraphs) { index, paragraph ->
                            TranscriptParagraphRow(paragraph)
                            if (index != paragraphs.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TranscriptParagraphRow(paragraph: SubtitleParagraph) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        val timestamp = Formats.duration(paragraph.startSeconds)
        if (timestamp.isNotEmpty()) {
            Text(
                text = timestamp,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        SelectionContainer {
            Text(
                text = paragraph.text,
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

private fun copyTranscript(
    context: Context,
    title: String,
    paragraphs: List<SubtitleParagraph>,
) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(
        ClipData.newPlainText(
            title,
            TranscriptBuilder.plainText(title, paragraphs),
        ),
    )
    Toast.makeText(context, R.string.subtitles_copied, Toast.LENGTH_SHORT).show()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QualitySheet(
    details: VideoDetails,
    autoQuality: Boolean,
    selectedQualityIndex: Int,
    selectedAudioIndex: Int,
    onSelectAuto: () -> Unit,
    onSelectQuality: (Int) -> Unit,
    onSelectAudio: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val qualityIndices = remember(details.qualities) {
        MediaSelection.playerQualityIndices(details.qualities)
    }
    val audioIndices = remember(details.audioTracks) {
        MediaSelection.visibleAudioIndices(details.audioTracks, "auto")
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item {
                Text(
                    text = stringResource(R.string.quality_audio),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.quality_auto)) },
                    supportingContent = {
                        val current = details.qualities.getOrNull(selectedQualityIndex)?.label
                        Text(
                            buildString {
                                append(stringResource(R.string.quality_auto_description))
                                if (autoQuality && current != null) {
                                    append(" · ")
                                    append(current)
                                }
                            },
                        )
                    },
                    trailingContent = {
                        if (autoQuality) {
                            Icon(Icons.Outlined.Check, contentDescription = null)
                        }
                    },
                    modifier = Modifier.clickable(onClick = onSelectAuto),
                )
            }
            items(qualityIndices, key = { "quality-$it" }) { index ->
                val quality = details.qualities[index]
                ListItem(
                    headlineContent = { Text(quality.label) },
                    supportingContent = {
                        val kind = stringResource(
                            if (quality.isVideoOnly) {
                                R.string.quality_video_only
                            } else {
                                R.string.quality_muxed
                            },
                        )
                        Text(
                            buildString {
                                append(kind)
                                quality.codec?.let { append(" · $it") }
                            },
                        )
                    },
                    trailingContent = {
                        if (!autoQuality && index == selectedQualityIndex) {
                            Icon(Icons.Outlined.Check, contentDescription = null)
                        }
                    },
                    modifier = Modifier.clickable { onSelectQuality(index) },
                )
            }
            if (audioIndices.size > 1 &&
                details.qualities.getOrNull(selectedQualityIndex)?.isVideoOnly == true
            ) {
                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Text(
                        text = stringResource(R.string.audio_track),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                items(audioIndices, key = { "audio-$it" }) { index ->
                    val track = details.audioTracks[index]
                    ListItem(
                        headlineContent = { Text(track.label) },
                        supportingContent = {
                            Text(audioTrackDescription(track))
                        },
                        trailingContent = {
                            if (index == selectedAudioIndex) {
                                Icon(Icons.Outlined.Check, contentDescription = null)
                            }
                        },
                        modifier = Modifier.clickable { onSelectAudio(index) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpeedSheet(
    speed: Float,
    onSelect: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.playback_speed),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { value ->
                    FilterChip(
                        selected = abs(speed - value) < 0.01f,
                        onClick = { onSelect(value) },
                        label = {
                            Text(stringResource(R.string.speed_value, formatSpeed(value)))
                        },
                    )
                }
            }
        }
    }
}

private fun isNearEnd(positionMs: Long, durationMs: Long): Boolean {
    if (durationMs <= 0) return false
    val threshold = max(3_000L, (durationMs * 0.05).toLong())
    return positionMs >= durationMs - threshold
}

private fun formatSpeed(value: Float): String =
    if (value % 1f == 0f) value.toInt().toString() else value.toString()

private fun shareVideo(context: Context, videoId: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, YouTubeUrl.watchUrl(videoId))
    }
    runCatching {
        context.startActivity(Intent.createChooser(send, context.getString(R.string.share)))
    }
}

private fun chooseAudioIndex(tracks: List<AudioTrack>, preference: String): Int =
    MediaSelection.defaultAudioIndex(tracks, preference)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
