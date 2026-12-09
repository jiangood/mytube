package com.jiangood.mytube.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = MyTubeRed,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = androidx.compose.ui.graphics.Color(0xFFFFD9E2),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFF3E0016),
    secondary = MyTubeRed,
    background = LightBackground,
    surface = LightSurface,
)

private val DarkColors = darkColorScheme(
    primary = MyTubeRedDark,
    onPrimary = androidx.compose.ui.graphics.Color(0xFF5F1128),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFF7A1734),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFFFD9E2),
    secondary = MyTubeRedDark,
    background = DarkBackground,
    surface = DarkSurface,
)

@Composable
fun MyTubeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MyTubeTypography,
        content = content,
    )
}
