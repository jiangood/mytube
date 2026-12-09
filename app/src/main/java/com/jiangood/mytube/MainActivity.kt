package com.jiangood.mytube

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.jiangood.mytube.data.local.AppSettings
import com.jiangood.mytube.data.local.AppThemeMode
import com.jiangood.mytube.link.IntentRouter
import com.jiangood.mytube.playback.PlaybackStateHolder
import com.jiangood.mytube.ui.MyTubeRoot
import com.jiangood.mytube.ui.rememberSettingsRepository
import com.jiangood.mytube.ui.theme.MyTubeTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val pipSupported: Boolean by lazy {
        packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val settingsRepository = rememberSettingsRepository()
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(
                initialValue = AppSettings(),
            )
            val darkTheme = when (settings.themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
            }
            LaunchedEffect(settings.autoPictureInPicture, settings.backgroundPlayback) {
                PlaybackStateHolder.autoEnterPip = settings.autoPictureInPicture
                PlaybackStateHolder.backgroundPlaybackEnabled = settings.backgroundPlayback
                updatePipParams()
            }
            MyTubeTheme(darkTheme = darkTheme, dynamicColor = settings.dynamicColor) {
                MyTubeRoot()
            }
        }

        IntentRouter.handle(intent)

        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
        }

        if (pipSupported) {
            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    launch {
                        PlaybackStateHolder.isPlaying.collect { updatePipParams() }
                    }
                    launch {
                        PlaybackStateHolder.aspectRatio.collect { updatePipParams() }
                    }
                    launch {
                        PlaybackStateHolder.listenModeFlow.collect { updatePipParams() }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        IntentRouter.handle(intent)

        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
        }
    }

    fun enterPipMode(): Boolean {
        if (!pipSupported || PlaybackStateHolder.listenMode) return false
        return runCatching {
            updatePipParams()
            enterPictureInPictureMode(buildPipParams())
        }.getOrDefault(false)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        PlaybackStateHolder.setInPip(isInPictureInPictureMode)
        updatePipParams()
    }

    override fun onResume() {
        super.onResume()
        PlaybackStateHolder.setInPip(false)
        updatePipParams()
    }

    override fun onStart() {
        super.onStart()
        if (!PlaybackStateHolder.listenMode) {
            PlaybackStateHolder.setVideoDisabled(false)
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isInPictureInPictureMode) {
            if (PlaybackStateHolder.backgroundPlaybackEnabled) {
                PlaybackStateHolder.setVideoDisabled(true)
            } else {
                PlaybackStateHolder.pause()
            }
        }
    }

    private fun updatePipParams() {
        if (!pipSupported) return
        runCatching { setPictureInPictureParams(buildPipParams()) }
    }

    private fun buildPipParams(): PictureInPictureParams {
        val ratio = PlaybackStateHolder.aspectRatio.value
            .takeIf { it.isFinite() && it > 0f }
            ?.coerceIn(1f / 2.39f, 2.39f)
            ?: (16f / 9f)
        val metrics = resources.displayMetrics
        val videoHeight = (metrics.widthPixels * 9 / 16).coerceAtMost(metrics.heightPixels)
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational((ratio * 1000).roundToInt(), 1000))
            .setSourceRectHint(
                android.graphics.Rect(0, 0, metrics.widthPixels, videoHeight),
            )
            .setAutoEnterEnabled(
                PlaybackStateHolder.autoEnterPip &&
                    PlaybackStateHolder.isPlaying.value &&
                    !PlaybackStateHolder.listenMode,
            )
            .setSeamlessResizeEnabled(true)
        return builder.build()
    }
}
