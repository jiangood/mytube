package com.jiangood.mytube.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.jiangood.mytube.R
import com.jiangood.mytube.data.download.DownloadStatus
import com.jiangood.mytube.link.IntentRouter
import com.jiangood.mytube.link.LinkRequest
import com.jiangood.mytube.link.LinkServer
import com.jiangood.mytube.link.RecaptchaActivity
import com.jiangood.mytube.link.RecaptchaStore
import com.jiangood.mytube.playback.PlaybackQueue
import com.jiangood.mytube.util.AppLog
import com.jiangood.mytube.util.MediaSelection
import com.jiangood.mytube.util.YouTubeUrl
import com.jiangood.mytube.ui.channel.ChannelScreen
import com.jiangood.mytube.ui.downloads.DownloadsScreen
import com.jiangood.mytube.ui.home.HomeScreen
import com.jiangood.mytube.ui.intro.IntroScreen
import com.jiangood.mytube.ui.library.LibraryScreen
import com.jiangood.mytube.ui.player.ListenScreen
import com.jiangood.mytube.ui.playlist.PlaylistScreen
import com.jiangood.mytube.ui.components.MiniPlayer
import com.jiangood.mytube.ui.player.PlayerScreen
import com.jiangood.mytube.ui.search.SearchScreen
import com.jiangood.mytube.ui.settings.BlacklistScreen
import com.jiangood.mytube.ui.settings.LogScreen
import com.jiangood.mytube.ui.settings.SettingsScreen
import com.jiangood.mytube.ui.rememberSettingsRepository
import com.jiangood.mytube.ui.update.UpdatePrompt
import com.jiangood.mytube.ui.update.UpdatePromptState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

private data class RootDestination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
)

private val rootDestinations = listOf(
    RootDestination("home", R.string.nav_home, Icons.Outlined.Home),
    RootDestination("downloads", R.string.nav_downloads, Icons.Outlined.Download),
    RootDestination("library", R.string.nav_library, Icons.Outlined.VideoLibrary),
)

private const val PLAYER_ROUTE =
    "player/{videoId}?localUri={localUri}&startSeconds={startSeconds}"

private fun playerRoute(
    videoId: String,
    localUri: String? = null,
    startSeconds: Long = 0,
): String {
    val query = buildList {
        if (!localUri.isNullOrBlank()) add("localUri=${Uri.encode(localUri)}")
        if (startSeconds > 0) add("startSeconds=$startSeconds")
    }
    return if (query.isEmpty()) {
        "player/$videoId"
    } else {
        "player/$videoId?${query.joinToString("&")}"
    }
}

@Composable
fun MyTubeRoot() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = rootDestinations.any { it.route == currentRoute }
    val context = LocalContext.current
    val contentRepository = rememberContentRepository()
    val downloadRepository = rememberDownloadRepository()
    val libraryRepository = rememberLibraryRepository()
    val scope = rememberCoroutineScope()
    val settingsRepository = rememberSettingsRepository()
    val settingsState by settingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = null,
    )
    val challenge by RecaptchaStore.challenge.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        Feedback.events.collect { event ->
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = event.actionLabel,
                withDismissAction = event.actionLabel == null,
                duration = if (event.actionLabel != null) {
                    SnackbarDuration.Long
                } else {
                    SnackbarDuration.Short
                },
            )
            if (result == SnackbarResult.ActionPerformed) {
                event.onAction?.invoke()
            }
        }
    }

    val settings = settingsState
    if (settings == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        )
        return
    }

    if (settings.firstRun) {
        IntroScreen(
            onContinue = {
                scope.launch { settingsRepository.setFirstRun(false) }
            },
        )
        return
    }

    // Check for a new release once per app launch, unless the user turned
    // in-app update checks off.
    LaunchedEffect(settings.inAppUpdates) {
        if (settings.inAppUpdates) UpdatePromptState.checkOnLaunch(context)
    }

    suspend fun handleLink(url: String, download: Boolean) {
        val videoId = YouTubeUrl.videoId(url)
        val playlistId = YouTubeUrl.playlistId(url)
        if (videoId == null && playlistId != null) {
            navController.navigate("playlist/$playlistId")
            return
        }
        if (videoId == null) return
        if (download) {
            requestNotificationPermission(context)
            runCatching { contentRepository.video(videoId) }.onSuccess { details ->
                val quality = details.qualities.getOrNull(
                    MediaSelection.defaultQualityIndex(details.qualities),
                ) ?: return@onSuccess
                downloadRepository.enqueue(details, quality)
                android.widget.Toast.makeText(
                    context,
                    R.string.download_started,
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        } else {
            PlaybackQueue.clear()
            navController.navigate("player/$videoId")
        }
    }

    fun openChannel(channelId: String) {
        AppLog.i("Navigation", "Opening channel: $channelId")
        if (channelId.isBlank()) {
            AppLog.w("Navigation", "Ignoring blank channel id")
            android.widget.Toast.makeText(
                context,
                R.string.error_generic,
                android.widget.Toast.LENGTH_SHORT,
            ).show()
            return
        }
        val route = "channel/${Uri.encode(channelId)}"
        runCatching { navController.navigate(route) }
            .onFailure { error ->
                AppLog.e("Navigation", "Failed to open channel $channelId", error)
                android.widget.Toast.makeText(
                    context,
                    R.string.error_generic,
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
    }

    LaunchedEffect(Unit) {
        launch {
            IntentRouter.texts.collect { handleLink(it, download = false) }
        }
        launch {
            LinkServer.requests.collect { request: LinkRequest ->
                handleLink(request.url, request.download)
            }
        }
    }

    if (challenge != null) {
        AlertDialog(
            onDismissRequest = { RecaptchaStore.clearChallenge() },
            title = { Text(stringResource(R.string.verification)) },
            text = { Text(stringResource(R.string.recaptcha_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        context.startActivity(
                            android.content.Intent(context, RecaptchaActivity::class.java)
                                .putExtra(RecaptchaActivity.EXTRA_URL, challenge),
                        )
                        RecaptchaStore.clearChallenge()
                    },
                ) {
                    Text(stringResource(R.string.open_verification))
                }
            },
            dismissButton = {
                TextButton(onClick = { RecaptchaStore.clearChallenge() }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    val nowPlaying by com.jiangood.mytube.playback.NowPlaying.details.collectAsStateWithLifecycle()
    val downloadTasks by downloadRepository.tasks.collectAsStateWithLifecycle()
    val activeDownloads = downloadTasks.count {
        it.status == DownloadStatus.QUEUED ||
            it.status == DownloadStatus.DOWNLOADING ||
            it.status == DownloadStatus.MUXING ||
            it.status == DownloadStatus.SAVING
    }
    val showMiniPlayer = nowPlaying != null &&
        currentRoute?.startsWith("player") != true &&
        currentRoute?.startsWith("listen") != true

    LaunchedEffect(nowPlaying?.videoId, currentRoute) {
        val video = nowPlaying ?: return@LaunchedEffect
        if (currentRoute?.startsWith("player") == true) return@LaunchedEffect
        var lastSavedPosition = -1L
        while (true) {
            val position = com.jiangood.mytube.playback.PlaybackStateHolder.positionMs.value
            val duration = com.jiangood.mytube.playback.PlaybackStateHolder.durationMs.value
            val playing = com.jiangood.mytube.playback.PlaybackStateHolder.isPlaying.value
            // Paused playback should save once (so a seek is remembered) but not
            // rewrite the same position to DataStore every ten seconds.
            if (position > 0 && (playing || position != lastSavedPosition)) {
                val threshold = max(3_000L, (duration * 0.05).toLong())
                if (duration > 0 && position >= duration - threshold) {
                    libraryRepository.clearProgress(video.videoId)
                } else {
                    libraryRepository.saveProgress(video.videoId, position)
                }
                lastSavedPosition = position
            }
            delay(10_000)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                // The bottom bar already clears the navigation bar when it is
                // present; otherwise the snackbar needs to do it itself.
                modifier = if (showBottomBar || showMiniPlayer) {
                    Modifier
                } else {
                    Modifier.navigationBarsPadding()
                },
            )
        },
        bottomBar = {
            Column {
                if (showMiniPlayer) {
                    MiniPlayer(
                        onOpen = { videoId, localUri ->
                            navController.navigate(playerRoute(videoId, localUri))
                        },
                        onClose = { },
                        navigationBarInset = !showBottomBar,
                    )
                }
                if (showBottomBar) {
                    NavigationBar {
                    rootDestinations.forEach { destination ->
                        val selected = currentRoute == destination.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                if (destination.route == "downloads" && activeDownloads > 0) {
                                    BadgedBox(
                                        badge = {
                                            Badge { Text(activeDownloads.toString()) }
                                        },
                                    ) {
                                        Icon(destination.icon, contentDescription = null)
                                    }
                                } else {
                                    Icon(destination.icon, contentDescription = null)
                                }
                            },
                            label = { Text(stringResource(destination.labelRes)) },
                        )
                    }
                }
            }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(padding),
        ) {
            composable("home") {
                HomeScreen(
                    onVideoClick = { videoId ->
                        PlaybackQueue.clear()
                        navController.navigate("player/$videoId")
                    },
                    onChannelClick = { channelId ->
                        openChannel(channelId)
                    },
                    onSearchClick = { navController.navigate("search") },
                )
            }
            composable("downloads") {
                DownloadsScreen(
                    onOpen = { task ->
                        task.outputUri?.let { uri ->
                            PlaybackQueue.clear()
                            navController.navigate(playerRoute(task.videoId, uri))
                        }
                    },
                    onSearchClick = { navController.navigate("search") },
                )
            }
            composable("library") {
                LibraryScreen(
                    onVideoClick = { videoId ->
                        PlaybackQueue.clear()
                        navController.navigate("player/$videoId")
                    },
                    onChannelClick = { channelId ->
                        openChannel(channelId)
                    },
                    onSettingsClick = { navController.navigate("settings") },
                    onSearchClick = { navController.navigate("search") },
                )
            }
            composable("settings") {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onLogsClick = { navController.navigate("logs") },
                    onBlacklistClick = { navController.navigate("blacklist") },
                )
            }
            composable("blacklist") {
                BlacklistScreen(onBack = { navController.popBackStack() })
            }
            composable("logs") {
                LogScreen(onBack = { navController.popBackStack() })
            }
            composable("search") {
                SearchScreen(
                    onBack = { navController.popBackStack() },
                    onVideoClick = { videoId ->
                        PlaybackQueue.clear()
                        navController.navigate("player/$videoId")
                    },
                    onChannelClick = { channelId ->
                        openChannel(channelId)
                    },
                    onPlaylistClick = { playlistId ->
                        navController.navigate("playlist/$playlistId")
                    },
                )
            }
            composable(
                route = PLAYER_ROUTE,
                arguments = listOf(
                    navArgument("videoId") { type = NavType.StringType },
                    navArgument("localUri") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("startSeconds") {
                        type = NavType.LongType
                        defaultValue = 0L
                    },
                ),
            ) { entry ->
                PlayerScreen(
                    videoId = entry.arguments?.getString("videoId").orEmpty(),
                    localUri = entry.arguments?.getString("localUri"),
                    startSeconds = entry.arguments?.getLong("startSeconds") ?: 0L,
                    onBack = { navController.popBackStack() },
                    onVideoClick = { videoId ->
                        navController.navigate(playerRoute(videoId)) {
                            popUpTo(entry.destination.id) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onChannelClick = { channelId ->
                        openChannel(channelId)
                    },
                    onListenClick = { videoId ->
                        navController.navigate("listen/$videoId")
                    },
                )
            }
            composable("listen/{videoId}") { entry ->
                ListenScreen(
                    videoId = entry.arguments?.getString("videoId").orEmpty(),
                    onBack = { navController.popBackStack() },
                )
            }
            composable("playlist/{playlistId}") { entry ->
                PlaylistScreen(
                    playlistId = entry.arguments?.getString("playlistId").orEmpty(),
                    onBack = { navController.popBackStack() },
                    onVideoClick = { videoId ->
                        navController.navigate("player/$videoId")
                    },
                    onChannelClick = { channelId ->
                        openChannel(channelId)
                    },
                )
            }
            composable("channel/{channelId}") { entry ->
                ChannelScreen(
                    channelId = entry.arguments?.getString("channelId").orEmpty(),
                    onBack = { navController.popBackStack() },
                    onVideoClick = { videoId ->
                        PlaybackQueue.clear()
                        navController.navigate("player/$videoId")
                    },
                    onChannelClick = { channelId ->
                        openChannel(channelId)
                    },
                )
            }
        }
    }

    UpdatePrompt()
}
