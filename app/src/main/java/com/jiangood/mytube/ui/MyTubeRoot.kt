package com.jiangood.mytube.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.jiangood.mytube.R
import com.jiangood.mytube.link.IntentRouter
import com.jiangood.mytube.link.LinkRequest
import com.jiangood.mytube.link.LinkServer
import com.jiangood.mytube.link.RecaptchaActivity
import com.jiangood.mytube.link.RecaptchaStore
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
import com.jiangood.mytube.ui.settings.SettingsScreen
import com.jiangood.mytube.ui.rememberSettingsRepository
import kotlinx.coroutines.launch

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

@Composable
fun MyTubeRoot() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = rootDestinations.any { it.route == currentRoute }
    val context = LocalContext.current
    val contentRepository = rememberContentRepository()
    val downloadRepository = rememberDownloadRepository()
    val scope = rememberCoroutineScope()
    val settingsRepository = rememberSettingsRepository()
    val settings by settingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = com.jiangood.mytube.data.local.AppSettings(),
    )
    val challenge by RecaptchaStore.challenge.collectAsStateWithLifecycle()

    if (settings.firstRun) {
        IntroScreen(
            onContinue = {
                scope.launch { settingsRepository.setFirstRun(false) }
            },
        )
        return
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
            runCatching { contentRepository.video(videoId) }.onSuccess { details ->
                details.qualities.firstOrNull()?.let { quality ->
                    downloadRepository.enqueue(details, quality)
                    android.widget.Toast.makeText(
                        context,
                        R.string.download_started,
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        } else {
            navController.navigate("player/$videoId")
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
    val showMiniPlayer = nowPlaying != null &&
        currentRoute?.startsWith("player") != true &&
        currentRoute?.startsWith("listen") != true

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            Column {
                if (showMiniPlayer) {
                    MiniPlayer(
                        onOpen = { videoId -> navController.navigate("player/$videoId") },
                        onClose = { },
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
                                Icon(destination.icon, contentDescription = null)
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
                        navController.navigate("player/$videoId")
                    },
                    onSearchClick = { navController.navigate("search") },
                )
            }
            composable("downloads") { DownloadsScreen() }
            composable("library") {
                LibraryScreen(
                    onVideoClick = { videoId ->
                        navController.navigate("player/$videoId")
                    },
                    onChannelClick = { channelId ->
                        navController.navigate("channel/$channelId")
                    },
                    onSettingsClick = { navController.navigate("settings") },
                )
            }
            composable("settings") {
                SettingsScreen(onBack = { navController.popBackStack() })
            }
            composable("search") {
                SearchScreen(
                    onBack = { navController.popBackStack() },
                    onVideoClick = { videoId ->
                        navController.navigate("player/$videoId")
                    },
                )
            }
            composable("player/{videoId}") { entry ->
                PlayerScreen(
                    videoId = entry.arguments?.getString("videoId").orEmpty(),
                    onBack = { navController.popBackStack() },
                    onVideoClick = { videoId ->
                        navController.navigate("player/$videoId")
                    },
                    onChannelClick = { channelId ->
                        navController.navigate("channel/$channelId")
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
                )
            }
            composable("channel/{channelId}") { entry ->
                ChannelScreen(
                    channelId = entry.arguments?.getString("channelId").orEmpty(),
                    onBack = { navController.popBackStack() },
                    onVideoClick = { videoId ->
                        navController.navigate("player/$videoId")
                    },
                )
            }
        }
    }
}
