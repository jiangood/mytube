package com.jiangood.mytube.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = MyTubeRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E2),
    onPrimaryContainer = Color(0xFF3E0016),
    inversePrimary = Color(0xFFFFB1C1),
    secondary = Color(0xFFB0003A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD9E2),
    onSecondaryContainer = Color(0xFF3E0016),
    tertiary = Color(0xFF6B5B5F),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF2DDE1),
    onTertiaryContainer = Color(0xFF251A1D),
    background = LightBackground,
    onBackground = Color(0xFF1D1B1C),
    surface = LightSurface,
    onSurface = Color(0xFF1D1B1C),
    surfaceVariant = Color(0xFFF3E3E6),
    onSurfaceVariant = Color(0xFF534345),
    surfaceTint = MyTubeRed,
    inverseSurface = Color(0xFF322F30),
    inverseOnSurface = Color(0xFFF7EEF0),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF8A7276),
    outlineVariant = Color(0xFFDCC5C9),
    scrim = Color.Black,
    surfaceBright = LightSurface,
    surfaceDim = Color(0xFFE8D6D9),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFF2F4),
    surfaceContainer = Color(0xFFFCEBEE),
    surfaceContainerHigh = Color(0xFFF6E5E8),
    surfaceContainerHighest = Color(0xFFF0DFE2),
)

private val DarkColors = darkColorScheme(
    primary = MyTubeRedDark,
    onPrimary = Color(0xFF5F1128),
    primaryContainer = Color(0xFF7A1734),
    onPrimaryContainer = Color(0xFFFFD9E2),
    inversePrimary = MyTubeRed,
    secondary = MyTubeRedDark,
    onSecondary = Color(0xFF5F1128),
    secondaryContainer = Color(0xFF7A1734),
    onSecondaryContainer = Color(0xFFFFD9E2),
    tertiary = Color(0xFFD6C2C5),
    onTertiary = Color(0xFF3A2E31),
    tertiaryContainer = Color(0xFF524447),
    onTertiaryContainer = Color(0xFFF2DDE1),
    background = DarkBackground,
    onBackground = Color(0xFFF2E9EA),
    surface = DarkSurface,
    onSurface = Color(0xFFF2E9EA),
    surfaceVariant = Color(0xFF3A2F31),
    onSurfaceVariant = Color(0xFFD9C2C6),
    surfaceTint = MyTubeRedDark,
    inverseSurface = Color(0xFFF2E9EA),
    inverseOnSurface = Color(0xFF322F30),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFFA28A8E),
    outlineVariant = Color(0xFF4E4043),
    scrim = Color.Black,
    surfaceBright = Color(0xFF3A3536),
    surfaceDim = DarkBackground,
    surfaceContainerLowest = Color(0xFF0A0A0A),
    surfaceContainerLow = Color(0xFF1A1819),
    surfaceContainer = Color(0xFF1E1C1D),
    surfaceContainerHigh = Color(0xFF282526),
    surfaceContainerHighest = Color(0xFF332F30),
)

@Composable
fun MyTubeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor -> {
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
