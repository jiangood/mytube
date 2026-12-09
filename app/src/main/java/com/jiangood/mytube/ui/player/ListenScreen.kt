package com.jiangood.mytube.ui.player

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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
import com.jiangood.mytube.util.Formats
import kotlinx.coroutines.delay
import kotlin.math.max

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
                Text(stringResource(R.string.player_error))
                Button(onClick = { viewModel.load(videoId) }) {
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
    var speed by remember { mutableStateOf(1f) }
    var sliderPosition by remember { mutableStateOf<Float?>(null) }
    var showSleepSheet by remember { mutableStateOf(false) }
    val remaining by SleepTimer.remainingMs.collectAsStateWithLifecycle()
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 16.dp)
                    .size(280.dp)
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
                    model = details.thumbnailUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            Text(
                text = details.title,
                modifier = Modifier.padding(top = 24.dp),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = details.uploader ?: stringResource(R.string.unknown_uploader),
                modifier = Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Slider(
                value = sliderPosition ?: position.toFloat(),
                onValueChange = { sliderPosition = it },
                onValueChangeFinished = {
                    sliderPosition?.let { controller?.seekTo(it.toLong()) }
                    sliderPosition = null
                },
                valueRange = 0f..max(duration, 1L).toFloat(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    Formats.duration((sliderPosition ?: position.toFloat()).toLong() / 1000),
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(Formats.duration(duration / 1000), style = MaterialTheme.typography.labelMedium)
            }

            FilledIconButton(
                onClick = {
                    controller?.let { if (it.isPlaying) it.pause() else it.play() }
                },
                modifier = Modifier
                    .padding(top = 12.dp)
                    .size(72.dp),
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(
                        if (isPlaying) R.string.pause else R.string.play,
                    ),
                    modifier = Modifier.size(36.dp),
                )
            }

            Text(
                text = stringResource(R.string.speed),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { value ->
                    FilterChip(
                        selected = speed == value,
                        onClick = {
                            speed = value
                            controller?.setPlaybackSpeed(value)
                        },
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

            OutlinedButton(
                onClick = { showSleepSheet = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp),
            ) {
                Icon(Icons.Outlined.Bedtime, contentDescription = null)
                Text(
                    text = when {
                        untilEnd -> stringResource(R.string.sleep_until_end)
                        remaining != null -> stringResource(
                            R.string.sleep_timer_remaining,
                            formatRemaining(remaining!!),
                        )
                        else -> stringResource(R.string.sleep_timer)
                    },
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            Box(modifier = Modifier.size(24.dp))
        }
    }

    if (showSleepSheet) {
        ModalBottomSheet(onDismissRequest = { showSleepSheet = false }) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
            ) {
                Text(
                    text = stringResource(R.string.sleep_timer),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                androidx.compose.material3.ListItem(
                    headlineContent = { Text(stringResource(R.string.sleep_until_end)) },
                    modifier = Modifier.clickable {
                        SleepTimer.startUntilEnd()
                        showSleepSheet = false
                    },
                )
                listOf(5, 10, 15, 30, 45, 60).forEach { minutes ->
                    androidx.compose.material3.ListItem(
                        headlineContent = {
                            Text(
                                pluralStringResource(
                                    R.plurals.sleep_timer_minutes,
                                    minutes,
                                    minutes,
                                ),
                            )
                        },
                        modifier = Modifier.clickable {
                            SleepTimer.start(minutes)
                            showSleepSheet = false
                        },
                    )
                }
                androidx.compose.material3.ListItem(
                    headlineContent = { Text(stringResource(R.string.sleep_timer_off)) },
                    modifier = Modifier.clickable {
                        SleepTimer.cancel()
                        showSleepSheet = false
                    },
                )
            }
        }
    }
}

private fun formatRemaining(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
