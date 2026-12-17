package com.jiangood.mytube.ui.player

import android.content.ComponentName
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.jiangood.mytube.data.local.LibraryData
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.model.VideoQuality
import com.jiangood.mytube.playback.NowPlaying
import com.jiangood.mytube.playback.PlaybackCommands
import com.jiangood.mytube.playback.PlaybackService
import com.jiangood.mytube.playback.PlaybackStateHolder
import com.jiangood.mytube.playback.SleepTimer
import com.jiangood.mytube.ui.components.audioTrackDescription
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.ui.rememberLibraryRepository
import com.jiangood.mytube.ui.theme.MediaPalette
import com.jiangood.mytube.ui.Feedback
import com.jiangood.mytube.util.AppLog
import com.jiangood.mytube.util.MediaSelection
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// The artwork absorbs the leftover height, so the page always fits on one
// screen without a vertical scroll bar.
private val ArtworkMaxSize = 250.dp
private val CompactHeightThreshold = 600.dp
private const val SEEK_STEP_MS = 15_000L
private val SleepTimerOptions = listOf(0, 15, 30, 45, 60, 90)
private val SpeedOptions = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

// The listen page is always an immersive dark surface like the video player,
// using the shared media tokens instead of ad-hoc per-screen hex values.
private val ListenBackground = MediaPalette.Background
private val ListenSurface = MediaPalette.Surface
private val ListenSurfaceHigh = MediaPalette.SurfaceHigh
private val ListenAccent = MediaPalette.Accent

private enum class ListenSheet { SLEEP, SPEED, AUDIO }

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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ListenBackground),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = Color.White)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ListenBackground)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = stringResource(R.string.player_error),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(state.errorReason.messageRes),
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                )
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
    val library = rememberLibraryRepository()
    val libraryData by library.data.collectAsStateWithLifecycle(initialValue = LibraryData())
    val scope = rememberCoroutineScope()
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
    var activeSheet by remember { mutableStateOf<ListenSheet?>(null) }
    val remaining by SleepTimer.remainingMs.collectAsStateWithLifecycle()
    val activeMinutes by SleepTimer.activeMinutes.collectAsStateWithLifecycle()
    val untilEnd by SleepTimer.untilEnd.collectAsStateWithLifecycle()

    val isFavorite = libraryData.favorites.any { it.videoId == details.videoId }
    val savedToFavorites = stringResource(R.string.saved_to_favorites)
    val removedFromFavorites = stringResource(R.string.removed_from_favorites)
    val undoLabel = stringResource(R.string.undo)
    val listenQuality = remember(details.qualities) { pickListenQuality(details.qualities) }
    val audioIndices = remember(details.audioTracks) {
        MediaSelection.visibleAudioIndices(details.audioTracks, "auto")
    }
    val canPickAudio = listenQuality?.isVideoOnly == true && audioIndices.size > 1
    var selectedAudioIndex by remember(details.videoId) {
        mutableIntStateOf(
            MediaSelection.defaultAudioIndex(
                tracks = details.audioTracks,
                preference = "auto",
                indices = audioIndices,
                preferredUrl = listenQuality?.audioUrl,
            ),
        )
    }
    var sourceReload by remember { mutableIntStateOf(0) }
    var reloadPosition by remember { mutableLongStateOf(0L) }
    var reloadPlayWhenReady by remember { mutableStateOf(true) }

    BackHandler(onBack = onBack)

    DisposableEffect(controllerFuture) {
        val listener = Runnable { controller = runCatching { controllerFuture.get() }.getOrNull() }
        controllerFuture.addListener(listener, androidx.core.content.ContextCompat.getMainExecutor(context))
        onDispose {
            PlaybackStateHolder.listenMode = false
            controller?.let { player ->
                runCatching { player.setPlaybackSpeed(1f) }
                player.sendCustomCommand(
                    SessionCommand(PlaybackCommands.SET_VIDEO_DISABLED, Bundle.EMPTY),
                    Bundle().apply { putBoolean(PlaybackCommands.KEY_VIDEO_DISABLED, false) },
                )
            }
            MediaController.releaseFuture(controllerFuture)
        }
    }

    LaunchedEffect(controller, details.videoId, sourceReload) {
        val player = controller ?: return@LaunchedEffect
        PlaybackStateHolder.listenMode = true
        val videoUrl = listenQuality?.videoUrl ?: details.hlsUrl ?: details.dashUrl
        if (sourceReload == 0) {
            if (player.mediaItemCount == 0 && !videoUrl.isNullOrBlank()) {
                playbackFailure = null
                player.sendCustomCommand(
                    SessionCommand(PlaybackCommands.SET_SOURCE, Bundle.EMPTY),
                    listenSourceArgs(
                        details = details,
                        quality = listenQuality,
                        audioIndex = selectedAudioIndex,
                        startPosition = 0L,
                        playWhenReady = true,
                    ),
                )
            }
        } else if (!videoUrl.isNullOrBlank()) {
            playbackFailure = null
            player.sendCustomCommand(
                SessionCommand(PlaybackCommands.SET_SOURCE, Bundle.EMPTY),
                listenSourceArgs(
                    details = details,
                    quality = listenQuality,
                    audioIndex = selectedAudioIndex,
                    startPosition = reloadPosition,
                    playWhenReady = reloadPlayWhenReady,
                ),
            )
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

    Box(modifier = Modifier.fillMaxSize()) {
        ListenBackdrop(thumbnailUrl = details.thumbnailUrl)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
        ) {
            ListenTopBar(title = stringResource(R.string.listen_mode), onBack = onBack)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                val fontScale = LocalDensity.current.fontScale
                val compact = maxHeight < CompactHeightThreshold * fontScale
                val skipBack: () -> Unit = {
                    controller?.let { player ->
                        player.seekTo((player.currentPosition - SEEK_STEP_MS).coerceAtLeast(0L))
                    }
                }
                val skipForward: () -> Unit = {
                    controller?.let { player ->
                        val target = player.currentPosition + SEEK_STEP_MS
                        val total = if (player.duration > 0) player.duration else duration
                        player.seekTo(if (total > 0) target.coerceAtMost(total) else target)
                    }
                }
                val togglePlay: () -> Unit = {
                    controller?.let { if (it.isPlaying) it.pause() else it.play() }
                }
                val sleepLabel = when {
                    untilEnd -> stringResource(R.string.listen_timer_until_end_short)
                    remaining != null -> formatRemaining(remaining ?: 0L)
                    else -> stringResource(R.string.listen_timer)
                }
                val selectedTrack = details.audioTracks.getOrNull(selectedAudioIndex)
                val audioLabel = if (canPickAudio && selectedTrack != null) {
                    selectedTrack.label
                } else {
                    stringResource(R.string.audio_track)
                }
                val speedLabel = stringResource(R.string.listen_speed, formatSpeed(speed))
                val favoriteLabel = stringResource(
                    if (isFavorite) R.string.saved else R.string.save,
                )

                val actions: @Composable () -> Unit = {
                    ListenActionRow(
                        sleepLabel = sleepLabel,
                        sleepActive = remaining != null || untilEnd,
                        audioLabel = audioLabel,
                        audioActive = canPickAudio,
                        speedLabel = speedLabel,
                        speedActive = abs(speed - 1f) > 0.001f,
                        favoriteLabel = favoriteLabel,
                        favoriteActive = isFavorite,
                        onSleepClick = { activeSheet = ListenSheet.SLEEP },
                        onAudioClick = { activeSheet = ListenSheet.AUDIO },
                        onSpeedClick = { activeSheet = ListenSheet.SPEED },
                        onFavoriteClick = {
                            val willBeFavorite = !isFavorite
                            scope.launch {
                                library.toggleFavorite(details)
                                if (willBeFavorite) {
                                    Feedback.show(savedToFavorites)
                                } else {
                                    Feedback.show(removedFromFavorites, undoLabel) {
                                        library.toggleFavorite(details)
                                    }
                                }
                            }
                        },
                    )
                }
                val progress: @Composable () -> Unit = {
                    ListenProgressRow(
                        position = position,
                        displayedPosition = sliderPosition ?: position.toFloat(),
                        duration = duration,
                        onSliderChange = { sliderPosition = it },
                        onSliderChangeFinished = {
                            sliderPosition?.let { controller?.seekTo(it.toLong()) }
                            sliderPosition = null
                        },
                        onSeekBack = skipBack,
                        onSeekForward = skipForward,
                    )
                }
                val playButton: @Composable () -> Unit = {
                    ListenPlayButton(
                        isPlaying = isPlaying,
                        compact = compact,
                        onClick = togglePlay,
                    )
                }

                if (maxWidth > maxHeight) {
                    ListenLandscapeContent(
                        details = details,
                        compact = compact,
                        failure = playbackFailure,
                        actions = actions,
                        progress = progress,
                        playButton = playButton,
                    )
                } else {
                    ListenPortraitContent(
                        details = details,
                        compact = compact,
                        failure = playbackFailure,
                        actions = actions,
                        progress = progress,
                        playButton = playButton,
                    )
                }
            }
        }

        when (activeSheet) {
            ListenSheet.SLEEP -> ListenSleepTimerSheet(
                activeMinutes = activeMinutes,
                remainingMs = remaining,
                untilEnd = untilEnd,
                remainingDurationMs = max(duration - position, 0L),
                onStart = { minutes -> SleepTimer.start(minutes) },
                onStartUntilEnd = { SleepTimer.startUntilEnd() },
                onCancel = { SleepTimer.cancel() },
                onDismiss = { activeSheet = null },
            )

            ListenSheet.SPEED -> ListenSpeedSheet(
                currentSpeed = speed,
                onSelect = { value ->
                    speed = value
                    controller?.setPlaybackSpeed(value)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null },
            )

            ListenSheet.AUDIO -> ListenAudioSheet(
                details = details,
                indices = if (canPickAudio) audioIndices else emptyList(),
                selectedIndex = selectedAudioIndex,
                onSelect = { index ->
                    val player = controller
                    if (player != null && index != selectedAudioIndex) {
                        selectedAudioIndex = index
                        reloadPosition = player.currentPosition.coerceAtLeast(0L)
                        reloadPlayWhenReady = player.playWhenReady
                        sourceReload += 1
                    }
                    activeSheet = null
                },
                onDismiss = { activeSheet = null },
            )

            null -> Unit
        }
    }
}

@Composable
private fun ListenBackdrop(
    thumbnailUrl: String?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ListenBackground),
    ) {
        AsyncImage(
            model = thumbnailUrl,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .blur(42.dp)
                .alpha(0.42f),
            contentScale = ContentScale.Crop,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.42f),
                            ListenBackground.copy(alpha = 0.9f),
                            ListenBackground,
                        ),
                    ),
                ),
        )
    }
}

@Composable
private fun ListenTopBar(
    title: String,
    onBack: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 4.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(R.string.back),
                tint = Color.White,
                modifier = Modifier.size(32.dp),
            )
        }
        Text(
            text = title,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 56.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.9f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ListenPortraitContent(
    details: VideoDetails,
    compact: Boolean,
    failure: PlaybackFailure?,
    actions: @Composable () -> Unit,
    progress: @Composable () -> Unit,
    playButton: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val artworkSize = minOf(
            (maxWidth - 48.dp).coerceAtLeast(0.dp),
            maxHeight * 0.42f,
            if (compact) 180.dp else ArtworkMaxSize,
        ).coerceAtLeast(96.dp)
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
            Spacer(modifier = Modifier.height(if (compact) 6.dp else 10.dp))
            actions()
            Spacer(modifier = Modifier.height(if (compact) 2.dp else 6.dp))
            progress()
            Spacer(modifier = Modifier.height(if (compact) 4.dp else 8.dp))
            playButton()
            failure?.let { ListenPlaybackFailure(failure = it, compact = compact) }
        }
    }
}

@Composable
private fun ListenLandscapeContent(
    details: VideoDetails,
    compact: Boolean,
    failure: PlaybackFailure?,
    actions: @Composable () -> Unit,
    progress: @Composable () -> Unit,
    playButton: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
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
                size = minOf(maxWidth, maxHeight, if (compact) 170.dp else 220.dp),
            )
        }
        BoxWithConstraints(
            modifier = Modifier
                .weight(1.35f)
                .fillMaxHeight(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                ListenTrackInfo(details = details, compact = true, maxTitleLines = 1)
                Spacer(modifier = Modifier.height(6.dp))
                actions()
                Spacer(modifier = Modifier.height(2.dp))
                progress()
                Spacer(modifier = Modifier.height(4.dp))
                playButton()
                failure?.let { ListenPlaybackFailure(failure = it, compact = true) }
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
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.verticalGradient(
                    listOf(ListenSurfaceHigh, ListenSurface),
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
    maxTitleLines: Int = if (compact) 1 else 2,
) {
    Text(
        text = details.title,
        modifier = Modifier.padding(top = if (compact) 6.dp else 12.dp),
        style = if (compact) {
            MaterialTheme.typography.titleMedium
        } else {
            MaterialTheme.typography.titleLarge
        },
        fontWeight = FontWeight.Bold,
        color = Color.White,
        textAlign = TextAlign.Center,
        maxLines = maxTitleLines,
        overflow = TextOverflow.Ellipsis,
    )
    Text(
        text = details.uploader ?: stringResource(R.string.unknown_uploader),
        modifier = Modifier.padding(top = 2.dp),
        style = if (compact) {
            MaterialTheme.typography.bodySmall
        } else {
            MaterialTheme.typography.bodyMedium
        },
        color = Color.White.copy(alpha = 0.66f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ListenActionRow(
    sleepLabel: String,
    sleepActive: Boolean,
    audioLabel: String,
    audioActive: Boolean,
    speedLabel: String,
    speedActive: Boolean,
    favoriteLabel: String,
    favoriteActive: Boolean,
    onSleepClick: () -> Unit,
    onAudioClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onFavoriteClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ListenAction(
            icon = Icons.Outlined.Timer,
            label = sleepLabel,
            contentDescription = stringResource(R.string.listen_timer),
            active = sleepActive,
            onClick = onSleepClick,
            modifier = Modifier.weight(1f),
        )
        ListenAction(
            icon = Icons.Outlined.GraphicEq,
            label = audioLabel,
            contentDescription = stringResource(R.string.audio_track),
            active = audioActive,
            onClick = onAudioClick,
            modifier = Modifier.weight(1f),
        )
        ListenAction(
            icon = Icons.Outlined.Speed,
            label = speedLabel,
            contentDescription = stringResource(R.string.listen_speed_title),
            active = speedActive,
            onClick = onSpeedClick,
            modifier = Modifier.weight(1f),
        )
        ListenAction(
            icon = if (favoriteActive) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            label = favoriteLabel,
            contentDescription = favoriteLabel,
            active = favoriteActive,
            onClick = onFavoriteClick,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ListenAction(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = if (active) ListenAccent else Color.White.copy(alpha = 0.78f)
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClickLabel = contentDescription, onClick = onClick)
            .semantics { selected = active }
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(26.dp),
        )
        Text(
            text = label,
            modifier = Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = tint,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ListenProgressRow(
    position: Long,
    displayedPosition: Float,
    duration: Long,
    onSliderChange: (Float) -> Unit,
    onSliderChangeFinished: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
) {
    val durationMs = max(duration, 1L)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SeekCircleButton(
            seconds = (SEEK_STEP_MS / 1000).toInt(),
            forward = false,
            contentDescription = stringResource(R.string.listen_seek_back_15),
            onClick = onSeekBack,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Slider(
                value = displayedPosition.coerceIn(0f, durationMs.toFloat()),
                onValueChange = onSliderChange,
                onValueChangeFinished = onSliderChangeFinished,
                valueRange = 0f..durationMs.toFloat(),
                modifier = Modifier.fillMaxWidth(),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = ListenAccent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.20f),
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                ),
            )
            Text(
                text = "${formatClock(displayedPosition.toLong())} / ${formatClock(duration)}",
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
            )
        }
        SeekCircleButton(
            seconds = (SEEK_STEP_MS / 1000).toInt(),
            forward = true,
            contentDescription = stringResource(R.string.listen_seek_forward_15),
            onClick = onSeekForward,
        )
    }
}

@Composable
private fun SeekCircleButton(
    seconds: Int,
    forward: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val tint = Color.White.copy(alpha = 0.88f)
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .semantics { this.contentDescription = contentDescription },
    ) {
        Box(
            modifier = Modifier.size(36.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 1.8.dp.toPx()
                val radius = (size.minDimension - stroke) / 2f
                val center = Offset(size.width / 2f, size.height / 2f)
                val startAngle = if (forward) 300f else 240f
                val sweep = if (forward) 300f else -300f
                val endAngle = startAngle + sweep
                drawArc(
                    color = tint,
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                val endRad = Math.toRadians(endAngle.toDouble())
                val end = Offset(
                    center.x + radius * cos(endRad).toFloat(),
                    center.y + radius * sin(endRad).toFloat(),
                )
                val tangent = if (forward) {
                    Offset(-sin(endRad).toFloat(), cos(endRad).toFloat())
                } else {
                    Offset(sin(endRad).toFloat(), -cos(endRad).toFloat())
                }
                val normal = Offset(-tangent.y, tangent.x)
                val arrowLength = 5.dp.toPx()
                val arrowHalf = 3.4.dp.toPx()
                val base = Offset(
                    end.x - tangent.x * arrowLength,
                    end.y - tangent.y * arrowLength,
                )
                val path = Path().apply {
                    moveTo(end.x, end.y)
                    lineTo(base.x + normal.x * arrowHalf, base.y + normal.y * arrowHalf)
                    lineTo(base.x - normal.x * arrowHalf, base.y - normal.y * arrowHalf)
                    close()
                }
                drawPath(path = path, color = tint)
            }
            Text(
                text = seconds.toString(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = tint,
            )
        }
    }
}

@Composable
private fun ListenPlayButton(
    isPlaying: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
) {
    FilledIconButton(
        onClick = onClick,
        modifier = Modifier.size(if (compact) 52.dp else 62.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = Color.White,
            contentColor = ListenBackground,
        ),
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = stringResource(
                if (isPlaying) R.string.pause else R.string.play,
            ),
            modifier = Modifier.size(if (compact) 26.dp else 30.dp),
        )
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
        color = ListenAccent,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    Text(
        text = stringResource(failure.reason.messageRes),
        modifier = Modifier.padding(top = 2.dp),
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = 0.66f),
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListenBottomSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = ListenSurface,
        contentColor = Color.White,
        tonalElevation = 0.dp,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.32f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 18.dp),
            content = content,
        )
    }
}

@Composable
private fun ListenSleepTimerSheet(
    activeMinutes: Int?,
    remainingMs: Long?,
    untilEnd: Boolean,
    remainingDurationMs: Long,
    onStart: (Int) -> Unit,
    onStartUntilEnd: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    val timerActive = activeMinutes != null || untilEnd
    val headline = when {
        untilEnd -> stringResource(R.string.listen_sleep_until_end_title)
        activeMinutes != null -> stringResource(
            R.string.listen_sleep_title_remaining,
            formatRemaining(remainingMs ?: activeMinutes * 60_000L),
        )
        else -> stringResource(R.string.listen_sleep_sheet_title)
    }
    val options = remember(activeMinutes) {
        val extra = activeMinutes?.takeIf { it > 0 && it !in SleepTimerOptions }
        if (extra != null) (SleepTimerOptions + extra).sorted() else SleepTimerOptions
    }
    val remainingMinutes = max(1L, (remainingDurationMs + 59_999L) / 60_000L).toInt()
    val remainingDurationLabel = if (remainingDurationMs > 0) {
        pluralStringResource(
            R.plurals.sleep_timer_minutes,
            remainingMinutes,
            remainingMinutes,
        )
    } else {
        stringResource(R.string.listen_sleep_until_end_subtitle)
    }

    ListenBottomSheet(onDismiss = onDismiss) {
        Text(
            text = headline,
            modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 12.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (timerActive) ListenAccent else Color.White,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(ListenSurfaceHigh)
                .padding(vertical = 12.dp),
        ) {
            options.chunked(3).forEach { rowOptions ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    rowOptions.forEach { minutes ->
                        val selected = if (minutes == 0) {
                            activeMinutes == null && !untilEnd
                        } else {
                            activeMinutes == minutes && !untilEnd
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = {
                                        if (minutes == 0) onCancel() else onStart(minutes)
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) Color.White.copy(alpha = 0.18f) else Color.Transparent,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (minutes == 0) {
                                        stringResource(R.string.listen_sleep_off)
                                    } else {
                                        minutes.toString()
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.62f),
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Surface(
            onClick = onStartUntilEnd,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(24.dp),
            color = ListenSurfaceHigh,
            contentColor = Color.White,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.listen_sleep_until_end_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (untilEnd) ListenAccent else Color.White,
                )
                Text(
                    text = remainingDurationLabel,
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.60f),
                )
            }
        }
    }
}

@Composable
private fun ListenSpeedSheet(
    currentSpeed: Float,
    onSelect: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    ListenBottomSheet(onDismiss = onDismiss) {
        Text(
            text = stringResource(R.string.listen_speed_title),
            modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 12.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(ListenSurfaceHigh),
        ) {
            SpeedOptions.forEachIndexed { index, value ->
                val selected = abs(currentSpeed - value) < 0.001f
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = { onSelect(value) },
                        )
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatSpeed(value),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = ListenAccent,
                        )
                    }
                }
                if (index != SpeedOptions.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        color = Color.White.copy(alpha = 0.08f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ListenAudioSheet(
    details: VideoDetails,
    indices: List<Int>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    ListenBottomSheet(onDismiss = onDismiss) {
        Text(
            text = stringResource(R.string.audio_track),
            modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 12.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(ListenSurfaceHigh),
        ) {
            if (indices.isEmpty()) {
                Text(
                    text = stringResource(R.string.listen_no_audio_tracks),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.62f),
                )
            } else {
                indices.forEachIndexed { position, index ->
                    val track = details.audioTracks.getOrNull(index) ?: return@forEachIndexed
                    val selected = index == selectedIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { onSelect(index) },
                            )
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color.White,
                            )
                            val description = audioTrackDescription(track)
                            if (description.isNotBlank()) {
                                Text(
                                    text = description,
                                    modifier = Modifier.padding(top = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.58f),
                                )
                            }
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = ListenAccent,
                            )
                        }
                    }
                    if (position != indices.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            color = Color.White.copy(alpha = 0.08f),
                        )
                    }
                }
            }
        }
    }
}

private fun pickListenQuality(qualities: List<VideoQuality>): VideoQuality? =
    qualities.firstOrNull {
        it.height in 360..720 && it.isVideoOnly && !it.audioUrl.isNullOrBlank()
    }
        ?: qualities.firstOrNull { it.height in 360..720 }
        ?: qualities.firstOrNull()

private fun listenSourceArgs(
    details: VideoDetails,
    quality: VideoQuality?,
    audioIndex: Int,
    startPosition: Long,
    playWhenReady: Boolean,
): Bundle {
    val videoUrl = quality?.videoUrl ?: details.hlsUrl ?: details.dashUrl
    val audioUrl = when {
        quality == null -> null
        quality.isVideoOnly -> details.audioTracks.getOrNull(audioIndex)?.url ?: quality.audioUrl
        else -> quality.audioUrl
    }
    val mediaType = when {
        quality != null -> PlaybackCommands.TYPE_PROGRESSIVE
        !details.hlsUrl.isNullOrBlank() -> PlaybackCommands.TYPE_HLS
        else -> PlaybackCommands.TYPE_DASH
    }
    return Bundle().apply {
        putString(PlaybackCommands.KEY_VIDEO_URL, videoUrl)
        putString(PlaybackCommands.KEY_AUDIO_URL, audioUrl)
        putString(PlaybackCommands.KEY_MEDIA_TYPE, mediaType)
        putString(PlaybackCommands.KEY_VIDEO_ID, details.videoId)
        putString(PlaybackCommands.KEY_TITLE, details.title)
        putString(PlaybackCommands.KEY_ARTIST, details.uploader)
        putString(PlaybackCommands.KEY_ARTWORK, details.thumbnailUrl)
        putLong(PlaybackCommands.KEY_POSITION, startPosition)
        putBoolean(PlaybackCommands.KEY_PLAY_WHEN_READY, playWhenReady)
    }
}

private fun formatRemaining(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

private fun formatClock(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

private fun formatSpeed(speed: Float): String {
    val value = speed.toDouble()
    return if (abs(value * 10 - Math.round(value * 10)) < 0.001) {
        String.format(Locale.US, "%.1fx", value)
    } else {
        String.format(Locale.US, "%.2fx", value)
    }
}
