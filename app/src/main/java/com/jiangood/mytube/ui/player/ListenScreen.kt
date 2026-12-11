package com.jiangood.mytube.ui.player

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import coil.compose.AsyncImage
import com.jiangood.mytube.R
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.playback.NowPlaying
import com.jiangood.mytube.playback.PlaybackCommands
import com.jiangood.mytube.playback.PlaybackService
import com.jiangood.mytube.playback.PlaybackStateHolder
import com.jiangood.mytube.playback.SleepTimer
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.util.AppLog
import com.jiangood.mytube.util.Formats
import kotlinx.coroutines.delay
import kotlin.math.max

// The artwork shrinks with the available height so the page never scrolls.
private val ArtworkMaxSize = 240.dp
private val CompactHeightThreshold = 600.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListenScreen(
    videoId: String,
    onBack: () -> Unit,
) {
    val contentRepository = rememberContentRepository()
    val viewModel: PlayerViewModel = viewModel(
        factory = viewModelFactory { initializer { PlayerViewModel(contentRepository) } },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val nowPlaying by NowPlaying.details.collectAsStateWithLifecycle()

    val details = nowPlaying?.takeIf { it.videoId == videoId } ?: state.details
    LaunchedEffect(videoId) {
        if (nowPlaying?.videoId != videoId) {
            viewModel.load(videoId)
        }
    }

    if (details == null) {
        if (state.loading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = stringResource(R.string.player_error),
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(state.errorReason.messageRes),
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                state.errorDetail?.let { detail ->
                    Text(
                        text = detail,
                        modifier = Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(onClick = { viewModel.load(videoId) }, modifier = Modifier.padding(top = 8.dp)) {
                    Text(stringResource(R.string.retry))
                }
                Button(onClick = onBack, modifier = Modifier.padding(top = 8.dp)) {
                    Text(stringResource(R.string.back))
                }
            }
        }
        return
    }

    ListenContent(details = details, onBack = onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListenContent(
    details: VideoDetails,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val sessionToken = remember(context) {
        SessionToken(context, ComponentName(context, PlaybackService::class.java))
    }
    val controllerFuture = remember(context) {
        MediaController.Builder(context, sessionToken).buildAsync()
    }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(details.durationSeconds * 1000) }
    var isPlaying by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var sliderPosition by remember { mutableStateOf<Float?>(null) }
    var playbackFailure by remember { mutableStateOf<PlaybackFailure?>(null) }
    val remaining by SleepTimer.remainingMs.collectAsStateWithLifecycle()
    val activeMinutes by SleepTimer.activeMinutes.collectAsStateWithLifecycle()
    val untilEnd by SleepTimer.untilEnd.collectAsStateWithLifecycle()

    BackHandler(onBack = onBack)

    DisposableEffect(controllerFuture) {
        val listener = Runnable { controller = runCatching { controllerFuture.get() }.getOrNull() }
        controllerFuture.addListener(listener, androidx.core.content.ContextCompat.getMainExecutor(context))
        onDispose {
            PlaybackStateHolder.listenMode = false
            controller?.sendCustomCommand(
                SessionCommand(PlaybackCommands.SET_VIDEO_DISABLED, Bundle.EMPTY),
                Bundle().apply { putBoolean(PlaybackCommands.KEY_VIDEO_DISABLED, false) },
            )
            MediaController.releaseFuture(controllerFuture)
        }
    }

    LaunchedEffect(controller, details.videoId) {
        val player = controller ?: return@LaunchedEffect
        PlaybackStateHolder.listenMode = true
        if (player.mediaItemCount == 0) {
            val quality = details.qualities.firstOrNull { it.height in 360..720 }
                ?: details.qualities.firstOrNull()
            val videoUrl = quality?.videoUrl ?: details.hlsUrl ?: details.dashUrl
            if (videoUrl != null) {
                playbackFailure = null
                val args = Bundle().apply {
                    putString(PlaybackCommands.KEY_VIDEO_URL, videoUrl)
                    putString(PlaybackCommands.KEY_AUDIO_URL, quality?.audioUrl)
                    putString(
                        PlaybackCommands.KEY_MEDIA_TYPE,
                        when {
                            quality != null -> PlaybackCommands.TYPE_PROGRESSIVE
                            !details.hlsUrl.isNullOrBlank() -> PlaybackCommands.TYPE_HLS
                            else -> PlaybackCommands.TYPE_DASH
                        },
                    )
                    putString(PlaybackCommands.KEY_TITLE, details.title)
                    putString(PlaybackCommands.KEY_ARTIST, details.uploader)
                    putString(PlaybackCommands.KEY_ARTWORK, details.thumbnailUrl)
                    putLong(PlaybackCommands.KEY_POSITION, 0L)
                }
                player.sendCustomCommand(
                    SessionCommand(PlaybackCommands.SET_SOURCE, Bundle.EMPTY),
                    args,
                )
            }
        }
        player.sendCustomCommand(
            SessionCommand(PlaybackCommands.SET_VIDEO_DISABLED, Bundle.EMPTY),
            Bundle().apply { putBoolean(PlaybackCommands.KEY_VIDEO_DISABLED, true) },
        )
    }

    DisposableEffect(controller) {
        val player = controller
        if (player == null) {
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }

                override fun onPlayerError(error: PlaybackException) {
                    AppLog.w(
                        "Player",
                        "Listen playback error for ${details.videoId}: ${error.failureDetail()}",
                        error,
                    )
                    playbackFailure = PlaybackFailure(
                        reason = error.toPlayerFailureReason(),
                        detail = error.failureDetail(),
                    )
                }
            }
            player.addListener(listener)
            isPlaying = player.isPlaying
            speed = player.playbackParameters.speed
            onDispose { player.removeListener(listener) }
        }
    }

    LaunchedEffect(controller) {
        val player = controller ?: return@LaunchedEffect
        while (true) {
            position = player.currentPosition.coerceAtLeast(0)
            if (player.duration > 0) duration = player.duration
            isPlaying = player.isPlaying
            speed = player.playbackParameters.speed
            delay(500)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                title = { Text(stringResource(R.string.listen_mode)) },
            )
        },
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (maxWidth > maxHeight) {
                ListenLandscapeContent(
                    details = details,
                    isPlaying = isPlaying,
                    position = position,
                    duration = duration,
                    sliderPosition = sliderPosition,
                    speed = speed,
                    activeMinutes = activeMinutes,
                    remainingMs = remaining,
                    untilEnd = untilEnd,
                    failure = playbackFailure,
                    onTogglePlay = {
                        controller?.let { if (it.isPlaying) it.pause() else it.play() }
                    },
                    onSliderChange = { sliderPosition = it },
                    onSliderChangeFinished = {
                        sliderPosition?.let { controller?.seekTo(it.toLong()) }
                        sliderPosition = null
                    },
                    onSpeedChange = { value ->
                        speed = value
                        controller?.setPlaybackSpeed(value)
                    },
                    onSleepTimerStart = { minutes -> SleepTimer.start(minutes) },
                    onSleepTimerUntilEnd = { SleepTimer.startUntilEnd() },
                    onSleepTimerCancel = { SleepTimer.cancel() },
                )
            } else {
                ListenPortraitContent(
                    details = details,
                    isPlaying = isPlaying,
                    position = position,
                    duration = duration,
                    sliderPosition = sliderPosition,
                    speed = speed,
                    activeMinutes = activeMinutes,
                    remainingMs = remaining,
                    untilEnd = untilEnd,
                    failure = playbackFailure,
                    compact = maxHeight < CompactHeightThreshold,
                    onTogglePlay = {
                        controller?.let { if (it.isPlaying) it.pause() else it.play() }
                    },
                    onSliderChange = { sliderPosition = it },
                    onSliderChangeFinished = {
                        sliderPosition?.let { controller?.seekTo(it.toLong()) }
                        sliderPosition = null
                    },
                    onSpeedChange = { value ->
                        speed = value
                        controller?.setPlaybackSpeed(value)
                    },
                    onSleepTimerStart = { minutes -> SleepTimer.start(minutes) },
                    onSleepTimerUntilEnd = { SleepTimer.startUntilEnd() },
                    onSleepTimerCancel = { SleepTimer.cancel() },
                )
            }
        }
    }
}

@Composable
private fun ListenPortraitContent(
    details: VideoDetails,
    isPlaying: Boolean,
    position: Long,
    duration: Long,
    sliderPosition: Float?,
    speed: Float,
    activeMinutes: Int?,
    remainingMs: Long?,
    untilEnd: Boolean,
    failure: PlaybackFailure?,
    compact: Boolean,
    onTogglePlay: () -> Unit,
    onSliderChange: (Float) -> Unit,
    onSliderChangeFinished: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onSleepTimerStart: (Int) -> Unit,
    onSleepTimerUntilEnd: () -> Unit,
    onSleepTimerCancel: () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val artworkSize = minOf(maxWidth * 0.68f, maxHeight * 0.4f, ArtworkMaxSize)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(horizontal = 24.dp, vertical = if (compact) 4.dp else 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            ListenArtwork(
                thumbnailUrl = details.thumbnailUrl,
                size = artworkSize,
            )
            ListenTrackInfo(details = details, compact = compact)
            if (compact) {
                ListenCompactTransport(
                    isPlaying = isPlaying,
                    position = position,
                    duration = duration,
                    sliderPosition = sliderPosition,
                    onTogglePlay = onTogglePlay,
                    onSliderChange = onSliderChange,
                    onSliderChangeFinished = onSliderChangeFinished,
                )
            } else {
                ListenTransport(
                    isPlaying = isPlaying,
                    position = position,
                    duration = duration,
                    sliderPosition = sliderPosition,
                    compact = false,
                    onTogglePlay = onTogglePlay,
                    onSliderChange = onSliderChange,
                    onSliderChangeFinished = onSliderChangeFinished,
                )
            }
            failure?.let { ListenPlaybackFailure(failure = it, compact = compact) }
            ListenSpeedSection(
                speed = speed,
                compact = compact,
                inline = compact,
                onSpeedChange = onSpeedChange,
            )
            ListenSleepSection(
                activeMinutes = activeMinutes,
                remainingMs = remainingMs,
                untilEnd = untilEnd,
                compact = compact,
                inline = compact,
                onStart = onSleepTimerStart,
                onStartUntilEnd = onSleepTimerUntilEnd,
                onCancel = onSleepTimerCancel,
            )
        }
    }
}

@Composable
private fun ListenLandscapeContent(
    details: VideoDetails,
    isPlaying: Boolean,
    position: Long,
    duration: Long,
    sliderPosition: Float?,
    speed: Float,
    activeMinutes: Int?,
    remainingMs: Long?,
    untilEnd: Boolean,
    failure: PlaybackFailure?,
    onTogglePlay: () -> Unit,
    onSliderChange: (Float) -> Unit,
    onSliderChangeFinished: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onSleepTimerStart: (Int) -> Unit,
    onSleepTimerUntilEnd: () -> Unit,
    onSleepTimerCancel: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            ListenArtwork(
                thumbnailUrl = details.thumbnailUrl,
                size = minOf(maxWidth, maxHeight, ArtworkMaxSize),
            )
        }
        BoxWithConstraints(
            modifier = Modifier
                .weight(1.25f)
                .fillMaxHeight(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                ListenTrackInfo(details = details, compact = true, maxTitleLines = 1)
                ListenCompactTransport(
                    isPlaying = isPlaying,
                    position = position,
                    duration = duration,
                    sliderPosition = sliderPosition,
                    onTogglePlay = onTogglePlay,
                    onSliderChange = onSliderChange,
                    onSliderChangeFinished = onSliderChangeFinished,
                )
                failure?.let { ListenPlaybackFailure(failure = it, compact = true) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        ListenSpeedSection(
                            speed = speed,
                            compact = true,
                            inline = false,
                            onSpeedChange = onSpeedChange,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        ListenSleepSection(
                            activeMinutes = activeMinutes,
                            remainingMs = remainingMs,
                            untilEnd = untilEnd,
                            compact = true,
                            inline = false,
                            onStart = onSleepTimerStart,
                            onStartUntilEnd = onSleepTimerUntilEnd,
                            onCancel = onSleepTimerCancel,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ListenArtwork(
    thumbnailUrl: String?,
    size: Dp,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ),
            ),
    ) {
        AsyncImage(
            model = thumbnailUrl,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
    }
}

@Composable
private fun ListenTrackInfo(
    details: VideoDetails,
    compact: Boolean,
    maxTitleLines: Int = 2,
) {
    Text(
        text = details.title,
        modifier = Modifier.padding(top = if (compact) 8.dp else 12.dp),
        style = if (compact) {
            MaterialTheme.typography.titleLarge
        } else {
            MaterialTheme.typography.headlineSmall
        },
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = maxTitleLines,
        overflow = TextOverflow.Ellipsis,
    )
    Text(
        text = details.uploader ?: stringResource(R.string.unknown_uploader),
        modifier = Modifier.padding(top = 2.dp),
        style = if (compact) {
            MaterialTheme.typography.bodyMedium
        } else {
            MaterialTheme.typography.bodyLarge
        },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ListenTransport(
    isPlaying: Boolean,
    position: Long,
    duration: Long,
    sliderPosition: Float?,
    compact: Boolean,
    onTogglePlay: () -> Unit,
    onSliderChange: (Float) -> Unit,
    onSliderChangeFinished: () -> Unit,
) {
    val displayedPosition = sliderPosition ?: position.toFloat()
    Slider(
        value = displayedPosition,
        onValueChange = onSliderChange,
        onValueChangeFinished = onSliderChangeFinished,
        valueRange = 0f..max(duration, 1L).toFloat(),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (compact) 8.dp else 12.dp),
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = Formats.duration(displayedPosition.toLong() / 1000),
            style = MaterialTheme.typography.labelMedium,
        )
        Text(
            text = Formats.duration(duration / 1000),
            style = MaterialTheme.typography.labelMedium,
        )
    }
    FilledIconButton(
        onClick = onTogglePlay,
        modifier = Modifier
            .padding(top = if (compact) 4.dp else 8.dp)
            .size(if (compact) 56.dp else 64.dp),
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = stringResource(
                if (isPlaying) R.string.pause else R.string.play,
            ),
            modifier = Modifier.size(if (compact) 28.dp else 32.dp),
        )
    }
}

@Composable
private fun ListenCompactTransport(
    isPlaying: Boolean,
    position: Long,
    duration: Long,
    sliderPosition: Float?,
    onTogglePlay: () -> Unit,
    onSliderChange: (Float) -> Unit,
    onSliderChangeFinished: () -> Unit,
) {
    val displayedPosition = sliderPosition ?: position.toFloat()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilledIconButton(
            onClick = onTogglePlay,
            modifier = Modifier.size(56.dp),
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = stringResource(
                    if (isPlaying) R.string.pause else R.string.play,
                ),
                modifier = Modifier.size(28.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Slider(
                value = displayedPosition,
                onValueChange = onSliderChange,
                onValueChangeFinished = onSliderChangeFinished,
                valueRange = 0f..max(duration, 1L).toFloat(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = Formats.duration(displayedPosition.toLong() / 1000),
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    text = Formats.duration(duration / 1000),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun ListenPlaybackFailure(
    failure: PlaybackFailure,
    compact: Boolean,
) {
    Text(
        text = stringResource(R.string.playback_failed),
        modifier = Modifier.padding(top = if (compact) 4.dp else 8.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    Text(
        text = stringResource(failure.reason.messageRes),
        modifier = Modifier.padding(top = 2.dp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    if (!compact) {
        failure.detail?.let { detail ->
            Text(
                text = detail,
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ListenInlineSection(
    title: String,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.widthIn(max = 120.dp),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
private fun ListenSpeedSection(
    speed: Float,
    compact: Boolean,
    inline: Boolean,
    onSpeedChange: (Float) -> Unit,
) {
    val title = stringResource(R.string.speed)
    if (inline) {
        ListenInlineSection(title = title) {
            ListenSpeedChips(speed = speed, onSpeedChange = onSpeedChange)
        }
    } else {
        Text(
            text = title,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (compact) 10.dp else 14.dp),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (compact) 2.dp else 4.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ListenSpeedChips(speed = speed, onSpeedChange = onSpeedChange)
        }
    }
}

@Composable
private fun ListenSpeedChips(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
) {
    listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { value ->
        FilterChip(
            selected = speed == value,
            onClick = { onSpeedChange(value) },
            label = {
                val label = if (value % 1f == 0f) {
                    value.toInt().toString()
                } else {
                    value.toString()
                }
                Text(stringResource(R.string.speed_value, label))
            },
        )
    }
}

@Composable
private fun ListenSleepSection(
    activeMinutes: Int?,
    remainingMs: Long?,
    untilEnd: Boolean,
    compact: Boolean,
    inline: Boolean,
    onStart: (Int) -> Unit,
    onStartUntilEnd: () -> Unit,
    onCancel: () -> Unit,
) {
    val title = stringResource(R.string.sleep_timer)
    if (inline) {
        ListenInlineSection(title = title) {
            ListenSleepChips(
                activeMinutes = activeMinutes,
                untilEnd = untilEnd,
                onStart = onStart,
                onStartUntilEnd = onStartUntilEnd,
                onCancel = onCancel,
            )
        }
    } else {
        Text(
            text = title,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (compact) 10.dp else 14.dp),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (compact) 2.dp else 4.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ListenSleepChips(
                activeMinutes = activeMinutes,
                untilEnd = untilEnd,
                onStart = onStart,
                onStartUntilEnd = onStartUntilEnd,
                onCancel = onCancel,
            )
        }
    }
    if (remainingMs != null) {
        Text(
            text = stringResource(
                R.string.sleep_timer_remaining,
                formatRemaining(remainingMs),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ListenSleepChips(
    activeMinutes: Int?,
    untilEnd: Boolean,
    onStart: (Int) -> Unit,
    onStartUntilEnd: () -> Unit,
    onCancel: () -> Unit,
) {
    FilterChip(
        selected = untilEnd,
        onClick = onStartUntilEnd,
        label = { Text(stringResource(R.string.sleep_until_end)) },
    )
    listOf(20, 40, 60).forEach { minutes ->
        FilterChip(
            selected = activeMinutes == minutes,
            onClick = { onStart(minutes) },
            label = {
                Text(
                    pluralStringResource(
                        R.plurals.sleep_timer_minutes,
                        minutes,
                        minutes,
                    ),
                )
            },
        )
    }
    if (activeMinutes != null || untilEnd) {
        AssistChip(
            onClick = onCancel,
            label = { Text(stringResource(R.string.sleep_timer_off)) },
        )
    }
}

private fun formatRemaining(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
