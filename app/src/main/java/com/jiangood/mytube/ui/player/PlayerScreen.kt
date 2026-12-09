package com.jiangood.mytube.ui.player

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.model.VideoQuality
import com.jiangood.mytube.playback.NowPlaying
import com.jiangood.mytube.playback.PlaybackCommands
import com.jiangood.mytube.playback.PlaybackService
import com.jiangood.mytube.playback.PlaybackStateHolder
import com.jiangood.mytube.ui.components.VideoCard
import com.jiangood.mytube.ui.rememberContentRepository
import com.jiangood.mytube.ui.rememberDownloadRepository
import com.jiangood.mytube.ui.rememberSettingsRepository
import com.jiangood.mytube.ui.rememberLibraryRepository
import com.jiangood.mytube.util.Formats
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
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
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = Color.White)
            }
        }

        state.error != null && state.details == null -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = state.error ?: stringResource(R.string.player_error),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Button(
                    onClick = { viewModel.load(videoId) },
                    modifier = Modifier.padding(top = 16.dp),
                ) {
                    Text(stringResource(R.string.retry))
                }
                Button(
                    onClick = onBack,
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Text(stringResource(R.string.back))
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
    val isFavorite = libraryData.favorites.any { it.videoId == details.videoId }

    val sessionToken = remember(context) {
        SessionToken(context, ComponentName(context, PlaybackService::class.java))
    }
    val controllerFuture = remember(context) {
        MediaController.Builder(context, sessionToken).buildAsync()
    }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var controllerError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(controllerFuture) {
        val listener = Runnable {
            runCatching { controllerFuture.get() }
                .onSuccess { controller = it }
                .onFailure { controllerError = it.message }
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
    var resumePosition by remember { mutableLongStateOf(0L) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(details.durationSeconds * 1000) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var controlsVisible by remember { mutableStateOf(true) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showDetailsSheet by remember { mutableStateOf(false) }
    var showDownloadSheet by remember { mutableStateOf(false) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var sliderPosition by remember { mutableStateOf<Float?>(null) }

    BackHandler(onBack = onBack)

    LaunchedEffect(details.videoId, settings.watchHistory) {
        NowPlaying.set(details)
        if (settings.watchHistory) {
            library.addHistory(details)
        }
    }

    LaunchedEffect(controller, details.videoId) {
        val player = controller ?: return@LaunchedEffect
        player.sendCustomCommand(
            SessionCommand(PlaybackCommands.SET_VIDEO_DISABLED, Bundle.EMPTY),
            Bundle().apply { putBoolean(PlaybackCommands.KEY_VIDEO_DISABLED, false) },
        )
    }

    DisposableEffect(controller) {
        val player = controller
        if (player == null) {
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    isBuffering = playbackState == Player.STATE_BUFFERING
                }

                override fun onPlayerError(error: PlaybackException) {
                    playbackError = error.message ?: error.errorCodeName
                }

                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }
            }
            player.addListener(listener)
            isPlaying = player.isPlaying
            onDispose { player.removeListener(listener) }
        }
    }

    LaunchedEffect(controller, details.videoId, selectedQualityIndex, selectedAudioIndex) {
        val player = controller ?: return@LaunchedEffect
        val quality = details.qualities.getOrNull(selectedQualityIndex)
        val videoUrl = quality?.videoUrl ?: details.hlsUrl ?: details.dashUrl
        if (videoUrl.isNullOrBlank()) {
            playbackError = "No playable stream"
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
        val startPosition = resumePosition.takeIf { it > 0 }
            ?: libraryData.progress[details.videoId]
            ?: 0L
        val args = Bundle().apply {
            putString(PlaybackCommands.KEY_VIDEO_URL, videoUrl)
            putString(PlaybackCommands.KEY_AUDIO_URL, audioUrl)
            putString(PlaybackCommands.KEY_MEDIA_TYPE, mediaType)
            putString(PlaybackCommands.KEY_TITLE, details.title)
            putString(PlaybackCommands.KEY_ARTIST, details.uploader)
            putString(PlaybackCommands.KEY_ARTWORK, details.thumbnailUrl)
            putLong(PlaybackCommands.KEY_POSITION, startPosition)
        }
        resumePosition = 0
        playbackError = null
        player.sendCustomCommand(
            SessionCommand(PlaybackCommands.SET_SOURCE, Bundle.EMPTY),
            args,
        )
    }

    LaunchedEffect(controller, details.videoId) {
        val player = controller ?: return@LaunchedEffect
        try {
            while (true) {
                position = player.currentPosition.coerceAtLeast(0)
                val playerDuration = player.duration
                if (playerDuration > 0) duration = playerDuration
                isPlaying = player.isPlaying
                library.saveProgress(details.videoId, position)
                delay(5000)
            }
        } finally {
            withContext(NonCancellable) {
                controller?.let { library.saveProgress(details.videoId, it.currentPosition) }
            }
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, inPip) {
        if (controlsVisible && isPlaying && !inPip) {
            delay(4000)
            controlsVisible = false
        }
    }

    DisposableEffect(Unit) {
        val activity = context.findActivity()
        val window = activity?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        insetsController?.hide(WindowInsetsCompat.Type.systemBars())
        insetsController?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = null,
                indication = null,
            ) {
                if (!inPip) controlsVisible = !controlsVisible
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

        if (isBuffering && playbackError == null && !inPip) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White,
            )
        }

        if (!inPip) {
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent),
                                ),
                            )
                            .statusBarsPadding()
                            .padding(8.dp),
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
                            text = details.title,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        IconButton(onClick = { scope.launch { library.toggleFavorite(details) } }) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Filled.Favorite
                                else Icons.Outlined.FavoriteBorder,
                                contentDescription = null,
                                tint = if (isFavorite) Color(0xFFFF4D6D) else Color.White,
                            )
                        }
                        IconButton(onClick = { onListenClick(details.videoId) }) {
                            Icon(
                                Icons.Outlined.Headphones,
                                contentDescription = null,
                                tint = Color.White,
                            )
                        }
                        if (details.qualities.isNotEmpty()) {
                            IconButton(onClick = { showDownloadSheet = true }) {
                                Icon(
                                    Icons.Outlined.Download,
                                    contentDescription = stringResource(R.string.download),
                                    tint = Color.White,
                                )
                            }
                        }
                        IconButton(onClick = { showDetailsSheet = true }) {
                            Icon(
                                Icons.Outlined.Info,
                                contentDescription = null,
                                tint = Color.White,
                            )
                        }
                        IconButton(
                            onClick = {
                                (context.findActivity() as? MainActivity)?.enterPipMode()
                            },
                        ) {
                            Icon(
                                Icons.Outlined.PictureInPictureAlt,
                                contentDescription = "Picture in picture",
                                tint = Color.White,
                            )
                        }
                        if (details.qualities.isNotEmpty()) {
                            IconButton(onClick = { showQualitySheet = true }) {
                                Icon(
                                    Icons.Outlined.HighQuality,
                                    contentDescription = stringResource(R.string.quality),
                                    tint = Color.White,
                                )
                            }
                        }
                    }

                    FilledIconButton(
                        onClick = {
                            controller?.let {
                                if (it.isPlaying) it.pause() else it.play()
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(8.dp),
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = stringResource(
                                if (isPlaying) R.string.pause else R.string.play,
                            ),
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)),
                                ),
                            )
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = Formats.duration(
                                    (sliderPosition ?: position.toFloat()).toLong() / 1000,
                                ),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Text(
                                text = Formats.duration(duration / 1000),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        Slider(
                            value = sliderPosition ?: position.toFloat(),
                            onValueChange = { sliderPosition = it },
                            onValueChangeFinished = {
                                sliderPosition?.let { controller?.seekTo(it.toLong()) }
                                sliderPosition = null
                            },
                            valueRange = 0f..max(duration, 1L).toFloat(),
                        )
                    }
                }
            }
        }

        (playbackError ?: controllerError)?.let { error ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.82f))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = error,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(
                    onClick = {
                        playbackError = null
                        controllerError = null
                        controller?.prepare()
                        controller?.play()
                    },
                    modifier = Modifier.padding(top = 12.dp),
                ) {
                    Text(stringResource(R.string.retry))
                }
            }
        }
    }

    if (showQualitySheet) {
        ModalBottomSheet(onDismissRequest = { showQualitySheet = false }) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
            ) {
                Text(
                    text = stringResource(R.string.quality),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                details.qualities.forEachIndexed { index, quality ->
                    ListItem(
                        headlineContent = { Text(quality.label) },
                        supportingContent = {
                            Text(
                                buildString {
                                    if (quality.isVideoOnly) append("video + audio")
                                    else append("muxed")
                                    quality.codec?.let { append(" · $it") }
                                },
                            )
                        },
                        trailingContent = {
                            if (index == selectedQualityIndex) {
                                Icon(Icons.Outlined.Check, contentDescription = null)
                            }
                        },
                        modifier = Modifier.clickable {
                            if (index != selectedQualityIndex) {
                                resumePosition = controller?.currentPosition ?: 0L
                                selectedQualityIndex = index
                            }
                            showQualitySheet = false
                        },
                    )
                }
                if (details.audioTracks.size > 1 &&
                    details.qualities.getOrNull(selectedQualityIndex)?.isVideoOnly == true
                ) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Text(
                        text = stringResource(R.string.audio_track),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    details.audioTracks.forEachIndexed { index, track ->
                        ListItem(
                            headlineContent = { Text(track.label) },
                            supportingContent = {
                                Text(
                                    buildString {
                                        if (track.bitrate > 0) append("${track.bitrate} kbps")
                                        track.language?.let { append(" · $it") }
                                        if (track.kind == AudioTrackKind.DUBBED) append(" · dub")
                                        if (track.kind == AudioTrackKind.DESCRIPTIVE) append(" · description")
                                    },
                                )
                            },
                            trailingContent = {
                                if (index == selectedAudioIndex) {
                                    Icon(Icons.Outlined.Check, contentDescription = null)
                                }
                            },
                            modifier = Modifier.clickable {
                                resumePosition = controller?.currentPosition ?: 0L
                                selectedAudioIndex = index
                                showQualitySheet = false
                            },
                        )
                    }
                }
            }
        }
    }

    if (showDownloadSheet) {
        ModalBottomSheet(onDismissRequest = { showDownloadSheet = false }) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
            ) {
                Text(
                    text = stringResource(R.string.download_quality),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                details.qualities.forEach { quality ->
                    val audioUrl = when {
                        quality.isVideoOnly ->
                            details.audioTracks.getOrNull(selectedAudioIndex)?.url
                                ?: quality.audioUrl
                        else -> quality.audioUrl
                    }
                    ListItem(
                        headlineContent = { Text(quality.label) },
                        supportingContent = {
                            Text(
                                buildString {
                                    if (quality.isVideoOnly) append("video + audio")
                                    else append("muxed")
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
                            downloadRepository.enqueue(details, selected)
                            Toast.makeText(
                                context,
                                context.getString(R.string.download_started),
                                Toast.LENGTH_SHORT,
                            ).show()
                            showDownloadSheet = false
                        },
                    )
                }
            }
        }
    }

    if (showDetailsSheet) {
        PlayerDetailsSheet(
            details = details,
            state = playerState,
            viewModel = viewModel,
            onDismiss = { showDetailsSheet = false },
            onVideoClick = {
                showDetailsSheet = false
                onVideoClick(it)
            },
            onChannelClick = {
                showDetailsSheet = false
                onChannelClick(it)
            },
            onClosePlayer = onBack,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerDetailsSheet(
    details: VideoDetails,
    state: PlayerUiState,
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit,
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    onClosePlayer: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    LaunchedEffect(tab) {
        if (tab == 1) viewModel.loadComments()
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .navigationBarsPadding(),
        ) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    text = { Text(stringResource(R.string.description)) },
                )
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text(stringResource(R.string.comments)) },
                )
                Tab(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    text = { Text(stringResource(R.string.related)) },
                )
            }
            when (tab) {
                0 -> DescriptionTab(details, onChannelClick, onClosePlayer)
                1 -> CommentsTab(state, viewModel)
                else -> RelatedTab(details, onVideoClick)
            }
        }
    }
}

@Composable
private fun DescriptionTab(
    details: VideoDetails,
    onChannelClick: (String) -> Unit,
    onClosePlayer: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = details.title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AsyncImage(
                model = details.uploaderAvatarUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(40.dp)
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
                        text = stringResource(
                            R.string.subscribers,
                            Formats.compactCount(details.uploaderSubscriberCount),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!details.uploaderId.isNullOrBlank()) {
                TextButton(onClick = { onChannelClick(details.uploaderId) }) {
                    Text(stringResource(R.string.channel))
                }
            }
        }
        Text(
            text = buildList {
                if (details.viewCount > 0) {
                    add(stringResource(R.string.views, Formats.compactCount(details.viewCount)))
                }
                details.uploadDate?.takeIf { it.isNotBlank() }?.let(::add)
            }.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        Text(
            text = details.description.ifBlank { stringResource(R.string.no_description) },
            style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onClick = onClosePlayer) {
            Text(stringResource(R.string.back))
        }
    }
}

@Composable
private fun CommentsTab(
    state: PlayerUiState,
    viewModel: PlayerViewModel,
) {
    when {
        state.commentsLoading && state.comments.isEmpty() -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        state.commentsDisabled -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.comments_disabled))
            }
        }

        state.commentsError != null && state.comments.isEmpty() -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(state.commentsError)
                TextButton(onClick = viewModel::loadComments) {
                    Text(stringResource(R.string.retry))
                }
            }
        }

        state.comments.isEmpty() -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.no_comments))
            }
        }

        else -> {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(state.comments, key = { it.commentId }) { comment ->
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
                if (state.commentsNextPage != null) {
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
        }
    }
}

@Composable
private fun RelatedTab(
    details: VideoDetails,
    onVideoClick: (String) -> Unit,
) {
    if (details.related.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.no_results))
        }
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(details.related, key = { it.videoId }) { item ->
                VideoCard(item = item, onClick = { onVideoClick(item.videoId) })
            }
        }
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
