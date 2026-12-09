package com.jiangood.mytube

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
            LaunchedEffect(settings.autoPictureInPicture, settings.backgroundPlayback) {
                PlaybackStateHolder.autoEnterPip = settings.autoPictureInPicture
                PlaybackStateHolder.backgroundPlaybackEnabled = settings.backgroundPlayback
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

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
            pipSupported &&
            PlaybackStateHolder.autoEnterPip &&
            PlaybackStateHolder.isPlaying.value
        ) {
            enterPipMode()
        }
    }

    fun enterPipMode(): Boolean {
        if (!pipSupported) return false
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
        PlaybackStateHolder.setVideoDisabled(false)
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
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational((ratio * 1000).roundToInt(), 1000))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(
                PlaybackStateHolder.autoEnterPip && PlaybackStateHolder.isPlaying.value,
            )
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }
}
