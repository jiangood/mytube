package com.jiangood.mytube.ui.player

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import android.text.Html
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.jiangood.mytube.MainActivity
import com.jiangood.mytube.R
import com.jiangood.mytube.data.local.AppSettings
import com.jiangood.mytube.data.local.LibraryData
import com.jiangood.mytube.data.model.AudioTrack
import com.jiangood.mytube.data.model.AudioTrackKind
import com.jiangood.mytube.data.model.ChannelDetails
import com.jiangood.mytube.data.model.CommentItem
import com.jiangood.mytube.data.model.SubtitleTrack
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.playback.NowPlaying
import com.jiangood.mytube.playback.PlaybackCommands
import com.jiangood.mytube.playback.PlaybackService
import com.jiangood.mytube.playback.PlaybackStateHolder
import com.jiangood.mytube.playback.SleepTimer
import com.jiangood.mytube.ui.components.VideoCard
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.ui.rememberDownloadRepository
import com.jiangood.mytube.ui.rememberLibraryRepository
import com.jiangood.mytube.ui.rememberSettingsRepository
import com.jiangood.mytube.ui.subscriberLabel
import com.jiangood.mytube.ui.viewCountLabel
import com.jiangood.mytube.util.Formats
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

@Composable
fun PlayerScreen(
    videoId: String,
    onBack: () -> Unit,
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    onListenClick: (String) -> Unit,
) {
    val repository = rememberContentRepository()
    val viewModel: PlayerViewModel = viewModel(
        factory = viewModelFactory { initializer { PlayerViewModel(repository) } },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(videoId) { viewModel.load(videoId) }

    when {
        state.loading && state.details == null -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.White,
                )
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(8.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = Color.White,
                    )
                }
            }
        }

        state.error && state.details == null -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(8.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = Color.White,
                    )
                }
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
                    )
                    Button(
                        onClick = { viewModel.load(videoId) },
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerContent(
    details: VideoDetails,
    playerState: PlayerUiState,
    viewModel: PlayerViewModel,
    onBack: () -> Unit,
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    onListenClick: (String) -> Unit,
) {
    val context = LocalContext.current
    val inPip by PlaybackStateHolder.isInPip.collectAsStateWithLifecycle()
    val library = rememberLibraryRepository()
    val libraryData by library.data.collectAsStateWithLifecycle(initialValue = LibraryData())
    val downloadRepository = rememberDownloadRepository()
    val settingsRepository = rememberSettingsRepository()
    val settings by settingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = AppSettings(),
    )
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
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

    var selectedQualityIndex by remember(details.videoId) {
        mutableStateOf(
            details.qualities.indexOfFirst { it.height in 720..1080 }
                .takeIf { it >= 0 } ?: 0,
        )
    }
    var selectedAudioIndex by remember(details.videoId, settings.audioLanguage) {
        mutableIntStateOf(chooseAudioIndex(details.audioTracks, settings.audioLanguage))
    }
    var selectedSubtitleIndex by remember(details.videoId) { mutableIntStateOf(-1) }
    var resumePosition by remember { mutableLongStateOf(0L) }
    var resumeMillis by remember(details.videoId) { mutableStateOf<Long?>(null) }
    var resumeLoaded by remember(details.videoId) { mutableStateOf(false) }
    var sourceReload by remember { mutableIntStateOf(0) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(details.durationSeconds * 1000) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var playWhenReadyState by remember { mutableStateOf(true) }
    var speed by remember { mutableStateOf(1f) }
    var controlsVisible by remember { mutableStateOf(true) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showDownloadSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var playbackError by remember { mutableStateOf(false) }
    var sliderPosition by remember { mutableStateOf<Float?>(null) }
    var descriptionExpanded by remember { mutableStateOf(false) }
    val downloadStarted = stringResource(R.string.download_started)
    var seekFeedback by remember { mutableStateOf<Long?>(null) }
    var feedbackId by remember { mutableIntStateOf(0) }

    BackHandler {
        if (isFullscreen) isFullscreen = false else onBack()
    }

    LaunchedEffect(details.videoId, settings.watchHistory) {
        NowPlaying.set(details)
        if (settings.watchHistory) {
            library.addHistory(details)
        }
    }

    LaunchedEffect(details.videoId) {
        resumeMillis = runCatching {
            library.data.first().progress[details.videoId]
        }.getOrNull()
        resumeLoaded = true
    }

    LaunchedEffect(details.videoId) {
        viewModel.loadComments()
    }

    LaunchedEffect(controller, details.videoId) {
        val player = controller ?: return@LaunchedEffect
        player.sendCustomCommand(
            SessionCommand(PlaybackCommands.SET_VIDEO_DISABLED, Bundle.EMPTY),
            Bundle().apply { putBoolean(PlaybackCommands.KEY_VIDEO_DISABLED, false) },
        )
    }

    DisposableEffect(controller, details.videoId, settings.autoPlayNext) {
        val player = controller
        if (player == null) {
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    isBuffering = playbackState == Player.STATE_BUFFERING
                    if (playbackState == Player.STATE_ENDED) {
                        scope.launch { library.clearProgress(details.videoId) }
                        if (settings.autoPlayNext && !SleepTimer.untilEnd.value) {
                            details.related
                                .firstOrNull { it.videoId != details.videoId }
                                ?.let { next -> onVideoClick(next.videoId) }
                        }
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    playbackError = true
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
        selectedQualityIndex,
        selectedAudioIndex,
        selectedSubtitleIndex,
        resumeLoaded,
        sourceReload,
    ) {
        val player = controller ?: return@LaunchedEffect
        if (!resumeLoaded) return@LaunchedEffect
        val saved = resumeMillis ?: 0L
        val quality = details.qualities.getOrNull(selectedQualityIndex)
        val videoUrl = quality?.videoUrl ?: details.hlsUrl ?: details.dashUrl
        if (videoUrl.isNullOrBlank()) {
            playbackError = true
            return@LaunchedEffect
        }
        val audioUrl = when {
            quality?.isVideoOnly == true ->
                details.audioTracks.getOrNull(selectedAudioIndex)?.url ?: quality.audioUrl
            else -> quality?.audioUrl
        }
        val mediaType = when {
            quality != null -> PlaybackCommands.TYPE_PROGRESSIVE
            !details.hlsUrl.isNullOrBlank() -> PlaybackCommands.TYPE_HLS
            else -> PlaybackCommands.TYPE_DASH
        }
        val totalMs = (details.durationSeconds * 1000).takeIf { it > 0 }
        val candidate = resumePosition.takeIf { it > 0 } ?: saved
        val startPosition = if (totalMs != null && isNearEnd(candidate, totalMs)) 0L else candidate
        val subtitle = details.subtitles.getOrNull(selectedSubtitleIndex)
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
            subtitle?.let {
                putString(PlaybackCommands.KEY_SUBTITLE_URL, it.url)
                putString(PlaybackCommands.KEY_SUBTITLE_MIME, it.mimeType)
                putString(PlaybackCommands.KEY_SUBTITLE_LANGUAGE, it.language)
                putString(PlaybackCommands.KEY_SUBTITLE_LABEL, it.label)
            }
        }
        resumePosition = 0
        playbackError = false
        player.sendCustomCommand(
            SessionCommand(PlaybackCommands.SET_SOURCE, Bundle.EMPTY),
            args,
        )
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

    LaunchedEffect(controlsVisible, isPlaying, inPip, fullscreen) {
        if (controlsVisible && isPlaying && !inPip) {
            delay(4_000)
            controlsVisible = false
        }
    }

    LaunchedEffect(feedbackId) {
        if (feedbackId > 0) {
            delay(700)
            seekFeedback = null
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
        val window = context.findActivity()?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    fun seekBy(deltaMs: Long) {
        val player = controller ?: return
        val total = if (duration > 0) duration else player.duration
        val target = (player.currentPosition + deltaMs).coerceIn(0L, max(total, 0L))
        player.seekTo(target)
        position = target
        seekFeedback = deltaMs
        feedbackId++
    }

    fun toggleFullscreen() {
        isFullscreen = !isFullscreen
    }

    val playerSurfaceModifier = if (fullscreen || inPip) {
        Modifier.fillMaxSize()
    } else {
        Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
    }

    if (fullscreen || inPip) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            PlayerSurface(
                controller = controller,
                isBuffering = isBuffering,
                playbackError = playbackError || controllerError,
                inPip = inPip,
                fullscreen = true,
                controlsVisible = controlsVisible,
                title = details.title,
                isPlaying = isPlaying,
                position = position,
                duration = duration,
                sliderPosition = sliderPosition,
                speed = speed,
                seekFeedback = seekFeedback,
                qualitiesAvailable = details.qualities.isNotEmpty(),
                subtitlesAvailable = details.subtitles.isNotEmpty(),
                pipSupported = pipSupported,
                onBack = onBack,
                onToggleControls = { controlsVisible = !controlsVisible },
                onSeekBy = ::seekBy,
                onPlayPause = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
                onSliderChange = { sliderPosition = it },
                onSliderFinished = {
                    sliderPosition?.let { controller?.seekTo(it.toLong()) }
                    sliderPosition = null
                },
                onFullscreen = ::toggleFullscreen,
                onQuality = { showQualitySheet = true },
                onCaptions = { showSubtitleSheet = true },
                onSpeed = { showSpeedSheet = true },
                onListen = { onListenClick(details.videoId) },
                onDownload = { showDownloadSheet = true },
                onPip = { (context.findActivity() as? MainActivity)?.enterPipMode() },
                onRetry = {
                    playbackError = false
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
                playbackError = playbackError || controllerError,
                inPip = inPip,
                fullscreen = false,
                controlsVisible = controlsVisible,
                title = details.title,
                isPlaying = isPlaying,
                position = position,
                duration = duration,
                sliderPosition = sliderPosition,
                speed = speed,
                seekFeedback = seekFeedback,
                qualitiesAvailable = details.qualities.isNotEmpty(),
                subtitlesAvailable = details.subtitles.isNotEmpty(),
                pipSupported = pipSupported,
                onBack = onBack,
                onToggleControls = { controlsVisible = !controlsVisible },
                onSeekBy = ::seekBy,
                onPlayPause = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
                onSliderChange = { sliderPosition = it },
                onSliderFinished = {
                    sliderPosition?.let { controller?.seekTo(it.toLong()) }
                    sliderPosition = null
                },
                onFullscreen = ::toggleFullscreen,
                onQuality = { showQualitySheet = true },
                onCaptions = { showSubtitleSheet = true },
                onSpeed = { showSpeedSheet = true },
                onListen = { onListenClick(details.videoId) },
                onDownload = { showDownloadSheet = true },
                onPip = { (context.findActivity() as? MainActivity)?.enterPipMode() },
                onRetry = {
                    playbackError = false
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
                        isFavorite = isFavorite,
                        onToggleFavorite = { scope.launch { library.toggleFavorite(details) } },
                        onDownload = { showDownloadSheet = true },
                        onListen = { onListenClick(details.videoId) },
                        onShare = { shareVideo(context, details.videoId) },
                    )
                }
                item {
                    ChannelRow(
                        details = details,
                        isSubscribed = isSubscribed,
                        onChannelClick = {
                            details.uploaderId?.let(onChannelClick)
                        },
                        onToggleSubscription = {
                            scope.launch {
                                library.toggleSubscription(
                                    ChannelDetails(
                                        channelId = details.uploaderId.orEmpty(),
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
                item {
                    DescriptionSection(
                        details = details,
                        expanded = descriptionExpanded,
                        onToggle = { descriptionExpanded = !descriptionExpanded },
                        onSeekTo = { positionMs -> controller?.seekTo(positionMs) },
                    )
                }
                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Text(
                        text = stringResource(R.string.comments),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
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
                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Text(
                        text = stringResource(R.string.related),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                items(
                    details.related.distinctBy { it.videoId },
                    key = { it.videoId },
                ) { item ->
                    VideoCard(
                        item = item,
                        onClick = { onVideoClick(item.videoId) },
                        onChannelClick = onChannelClick,
                    )
                }
            }
        }
    }

    if (showQualitySheet) {
        QualitySheet(
            details = details,
            selectedQualityIndex = selectedQualityIndex,
            selectedAudioIndex = selectedAudioIndex,
            onSelectQuality = { index ->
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
        DownloadSheet(
            details = details,
            selectedAudioIndex = selectedAudioIndex,
            onDownload = { quality ->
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

    if (showSubtitleSheet) {
        SubtitleSheet(
            subtitles = details.subtitles,
            selectedIndex = selectedSubtitleIndex,
            onSelect = { index ->
                resumePosition = controller?.currentPosition ?: 0L
                selectedSubtitleIndex = index
                showSubtitleSheet = false
            },
            onDismiss = { showSubtitleSheet = false },
        )
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun PlayerSurface(
    controller: MediaController?,
    isBuffering: Boolean,
    playbackError: Boolean,
    inPip: Boolean,
    fullscreen: Boolean,
    controlsVisible: Boolean,
    title: String,
    isPlaying: Boolean,
    position: Long,
    duration: Long,
    sliderPosition: Float?,
    speed: Float,
    seekFeedback: Long?,
    qualitiesAvailable: Boolean,
    subtitlesAvailable: Boolean,
    pipSupported: Boolean,
    onBack: () -> Unit,
    onToggleControls: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onSliderChange: (Float) -> Unit,
    onSliderFinished: () -> Unit,
    onFullscreen: () -> Unit,
    onQuality: () -> Unit,
    onCaptions: () -> Unit,
    onSpeed: () -> Unit,
    onListen: () -> Unit,
    onDownload: () -> Unit,
    onPip: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showMenu by remember { mutableStateOf(false) }
    val sliderColors = SliderDefaults.colors(
        thumbColor = Color.White,
        activeTrackColor = MaterialTheme.colorScheme.primary,
        inactiveTrackColor = Color.White.copy(alpha = 0.35f),
    )
    val playButtonSize = if (fullscreen) 64.dp else 56.dp
    val playIconSize = if (fullscreen) 36.dp else 32.dp
    val skipIconSize = if (fullscreen) 32.dp else 28.dp
    val transportSpacing = if (fullscreen) 16.dp else 8.dp
    val topModifier = if (fullscreen) {
        Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent),
                ),
            )
            .displayCutoutPadding()
            .statusBarsPadding()
            .padding(horizontal = 4.dp, vertical = 4.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent),
                ),
            )
            .padding(horizontal = 4.dp, vertical = 2.dp)
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .pointerInput(fullscreen, inPip) {
                if (!inPip) {
                    detectTapGestures(
                        onTap = { onToggleControls() },
                        onDoubleTap = { offset ->
                            val delta = when {
                                offset.x < size.width / 3f -> -10_000L
                                offset.x > size.width * 2f / 3f -> 10_000L
                                else -> 0L
                            }
                            if (delta != 0L) onSeekBy(delta)
                        },
                    )
                }
            },
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                }
            },
            update = { it.player = controller },
            modifier = Modifier.fillMaxSize(),
        )

        if (isBuffering && !playbackError && !inPip) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White,
            )
        }

        if (playbackError && !inPip) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.82f), RoundedCornerShape(12.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.playback_failed),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(
                    onClick = onRetry,
                    modifier = Modifier.padding(top = 12.dp),
                ) {
                    Text(stringResource(R.string.retry))
                }
            }
        }

        if (!inPip) {
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = topModifier,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.back),
                                tint = Color.White,
                            )
                        }
                        Text(
                            text = title,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(
                                    Icons.Outlined.MoreVert,
                                    contentDescription = stringResource(R.string.more),
                                    tint = Color.White,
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
                                if (subtitlesAvailable) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.captions)) },
                                        onClick = {
                                            showMenu = false
                                            onCaptions()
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
                                if (pipSupported) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.picture_in_picture)) },
                                        onClick = {
                                            showMenu = false
                                            onPip()
                                        },
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(transportSpacing),
                        ) {
                            IconButton(onClick = { onSeekBy(-10_000) }) {
                                Icon(
                                    Icons.Outlined.Replay10,
                                    contentDescription = stringResource(R.string.skip_back),
                                    tint = Color.White,
                                    modifier = Modifier.size(skipIconSize),
                                )
                            }
                            FilledIconButton(
                                onClick = onPlayPause,
                                modifier = Modifier.size(playButtonSize),
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) {
                                        Icons.Filled.Pause
                                    } else {
                                        Icons.Filled.PlayArrow
                                    },
                                    contentDescription = stringResource(
                                        if (isPlaying) R.string.pause else R.string.play,
                                    ),
                                    modifier = Modifier.size(playIconSize),
                                )
                            }
                            IconButton(onClick = { onSeekBy(10_000) }) {
                                Icon(
                                    Icons.Outlined.Forward10,
                                    contentDescription = stringResource(R.string.skip_forward),
                                    tint = Color.White,
                                    modifier = Modifier.size(skipIconSize),
                                )
                            }
                        }

                        if (seekFeedback != null) {
                            Box(
                                modifier = Modifier
                                    .background(Color.Black.copy(alpha = 0.7f), CircleShape)
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = if (seekFeedback < 0) "−10s" else "+10s",
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                        }
                    }

                    Column(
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
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = Formats.duration(
                                    (sliderPosition ?: position.toFloat()).toLong() / 1000,
                                ),
                                modifier = Modifier
                                    .widthIn(min = 44.dp)
                                    .padding(end = 4.dp),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Slider(
                                value = sliderPosition ?: position.toFloat(),
                                onValueChange = onSliderChange,
                                onValueChangeFinished = onSliderFinished,
                                valueRange = 0f..max(duration, 1L).toFloat(),
                                colors = sliderColors,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp),
                            )
                            Text(
                                text = Formats.duration(duration / 1000),
                                modifier = Modifier
                                    .widthIn(min = 44.dp)
                                    .padding(start = 4.dp),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                textAlign = TextAlign.Start,
                                maxLines = 1,
                                softWrap = false,
                            )
                            IconButton(onClick = onFullscreen) {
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
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoInfoHeader(
    details: VideoDetails,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onDownload: () -> Unit,
    onListen: () -> Unit,
    onShare: () -> Unit,
) {
    val views = if (details.viewCount > 0) viewCountLabel(details.viewCount) else null
    val meta = listOfNotNull(
        views,
        details.uploadDate?.takeIf { it.isNotBlank() },
    ).joinToString(" · ")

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
                .padding(top = 12.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AssistChip(
                onClick = onToggleFavorite,
                label = {
                    Text(
                        stringResource(
                            if (isFavorite) R.string.saved else R.string.save,
                        ),
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (isFavorite) {
                            Icons.Filled.Favorite
                        } else {
                            Icons.Outlined.FavoriteBorder
                        },
                        contentDescription = null,
                    )
                },
            )
            if (details.qualities.isNotEmpty()) {
                AssistChip(
                    onClick = onDownload,
                    label = { Text(stringResource(R.string.download)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.Download, contentDescription = null)
                    },
                )
            }
            AssistChip(
                onClick = onListen,
                label = { Text(stringResource(R.string.listen_mode)) },
                leadingIcon = {
                    Icon(Icons.Outlined.Headphones, contentDescription = null)
                },
            )
            AssistChip(
                onClick = onShare,
                label = { Text(stringResource(R.string.share)) },
                leadingIcon = {
                    Icon(Icons.Outlined.Share, contentDescription = null)
                },
            )
        }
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
        Button(onClick = onToggleSubscription) {
            Text(
                stringResource(
                    if (isSubscribed) R.string.subscribed else R.string.subscribe,
                ),
            )
        }
    }
}

@Composable
private fun DescriptionSection(
    details: VideoDetails,
    expanded: Boolean,
    onToggle: () -> Unit,
    onSeekTo: (Long) -> Unit,
) {
    val noDescription = stringResource(R.string.no_description)
    val description = remember(details.description, noDescription) {
        details.description
            .let { Html.fromHtml(it, Html.FROM_HTML_MODE_LEGACY).toString() }
            .replace('\u00A0', ' ')
            .trim()
            .ifBlank { noDescription }
    }
    val linkColor = MaterialTheme.colorScheme.primary
    val currentOnSeekTo by rememberUpdatedState(onSeekTo)
    val annotatedDescription = remember(description, linkColor) {
        buildDescriptionText(description, linkColor) { currentOnSeekTo(it) }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                RoundedCornerShape(12.dp),
            )
            .padding(12.dp),
    ) {
        Text(
            text = annotatedDescription,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
        )
        if (description.length > 160) {
            TextButton(
                onClick = onToggle,
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
            ) {
                Text(
                    stringResource(
                        if (expanded) R.string.show_less else R.string.show_more,
                    ),
                )
            }
        }
    }
}

private val descriptionLinkPattern = Regex(
    """(https?://\S+|www\.\S+)|((?:\d{1,2}:)?\d{1,2}:\d{2})""",
)

private fun buildDescriptionText(
    description: String,
    linkColor: Color,
    onSeekTo: (Long) -> Unit,
) = buildAnnotatedString {
    val linkStyles = TextLinkStyles(
        style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
    )
    val timestampStyles = TextLinkStyles(style = SpanStyle(color = linkColor))
    var cursor = 0
    descriptionLinkPattern.findAll(description).forEach { match ->
        append(description, cursor, match.range.first)
        val url = match.groups[1]?.value
        val timestamp = match.groups[2]?.value
        when {
            url != null -> {
                val href = if (url.startsWith("http", ignoreCase = true)) url else "https://$url"
                withLink(LinkAnnotation.Url(href, linkStyles)) { append(url) }
            }
            timestamp != null -> {
                val seconds = parseTimestamp(timestamp)
                if (seconds != null) {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = "seek:$seconds",
                            styles = timestampStyles,
                            linkInteractionListener = { onSeekTo(seconds * 1000) },
                        ),
                    ) { append(timestamp) }
                } else {
                    append(timestamp)
                }
            }
        }
        cursor = match.range.last + 1
    }
    append(description, cursor, description.length)
}

private fun parseTimestamp(text: String): Long? {
    val parts = text.split(':').map { it.toIntOrNull() ?: return null }
    return when (parts.size) {
        2 -> {
            val (minutes, seconds) = parts
            if (seconds < 60) minutes * 60L + seconds else null
        }
        3 -> {
            val (hours, minutes, seconds) = parts
            if (minutes < 60 && seconds < 60) hours * 3600L + minutes * 60L + seconds else null
        }
        else -> null
    }
}

@Composable
private fun CommentRow(comment: CommentItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AsyncImage(
            model = comment.authorAvatarUrl,
            contentDescription = null,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentScale = ContentScale.Crop,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = comment.author,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            comment.publishedTime?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = comment.text,
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (comment.likeCount > 0) {
                Text(
                    text = Formats.compactCount(comment.likeCount.toLong()),
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    HorizontalDivider()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QualitySheet(
    details: VideoDetails,
    selectedQualityIndex: Int,
    selectedAudioIndex: Int,
    onSelectQuality: (Int) -> Unit,
    onSelectAudio: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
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
            items(details.qualities.indices.toList(), key = { it }) { index ->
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
                        if (index == selectedQualityIndex) {
                            Icon(Icons.Outlined.Check, contentDescription = null)
                        }
                    },
                    modifier = Modifier.clickable { onSelectQuality(index) },
                )
            }
            if (details.audioTracks.size > 1 &&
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
                items(details.audioTracks.indices.toList(), key = { "audio-$it" }) { index ->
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
private fun DownloadSheet(
    details: VideoDetails,
    selectedAudioIndex: Int,
    onDownload: (com.jiangood.mytube.data.model.VideoQuality) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item {
                Text(
                    text = stringResource(R.string.download_quality),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            items(details.qualities, key = { it.label }) { quality ->
                val audioUrl = when {
                    quality.isVideoOnly ->
                        details.audioTracks.getOrNull(selectedAudioIndex)?.url
                            ?: quality.audioUrl
                    else -> quality.audioUrl
                }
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
                    modifier = Modifier.clickable {
                        val selected = if (audioUrl != quality.audioUrl) {
                            quality.copy(audioUrl = audioUrl)
                        } else {
                            quality
                        }
                        onDownload(selected)
                    },
                )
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubtitleSheet(
    subtitles: List<SubtitleTrack>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item {
                Text(
                    text = stringResource(R.string.captions),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.captions_off)) },
                    trailingContent = {
                        if (selectedIndex < 0) {
                            Icon(Icons.Outlined.Check, contentDescription = null)
                        }
                    },
                    modifier = Modifier.clickable { onSelect(-1) },
                )
            }
            items(subtitles.indices.toList(), key = { it }) { index ->
                val subtitle = subtitles[index]
                val auto = stringResource(R.string.captions_auto)
                val language = subtitle.language
                ListItem(
                    headlineContent = { Text(subtitle.label) },
                    supportingContent = {
                        val parts = buildList {
                            if (subtitle.autoGenerated) add(auto)
                            language?.takeIf { it.isNotBlank() }?.let(::add)
                        }
                        if (parts.isNotEmpty()) {
                            Text(parts.joinToString(" · "))
                        }
                    },
                    trailingContent = {
                        if (index == selectedIndex) {
                            Icon(Icons.Outlined.Check, contentDescription = null)
                        }
                    },
                    modifier = Modifier.clickable { onSelect(index) },
                )
            }
        }
    }
}

@Composable
private fun audioTrackDescription(track: AudioTrack): String {
    val bitrate = if (track.bitrate > 0) {
        stringResource(R.string.audio_bitrate, track.bitrate)
    } else {
        ""
    }
    val dub = stringResource(R.string.audio_dub)
    val descriptive = stringResource(R.string.audio_description)
    val parts = buildList {
        if (bitrate.isNotEmpty()) add(bitrate)
        track.language?.let(::add)
        if (track.kind == AudioTrackKind.DUBBED) add(dub)
        if (track.kind == AudioTrackKind.DESCRIPTIVE) add(descriptive)
    }
    return parts.joinToString(" · ")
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

private fun chooseAudioIndex(tracks: List<AudioTrack>, preference: String): Int {
    if (tracks.isEmpty()) return 0
    val language = when (preference) {
        "original" -> null
        "auto" -> Locale.getDefault().language
        else -> preference
    }
    if (!language.isNullOrBlank()) {
        val matching = tracks.indexOfFirst {
            it.kind != AudioTrackKind.DESCRIPTIVE &&
                it.language?.startsWith(language, ignoreCase = true) == true
        }
        if (matching >= 0) return matching
    }
    return tracks.indexOfFirst {
        it.kind == AudioTrackKind.ORIGINAL || it.kind == AudioTrackKind.UNKNOWN
    }.takeIf { it >= 0 } ?: 0
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
