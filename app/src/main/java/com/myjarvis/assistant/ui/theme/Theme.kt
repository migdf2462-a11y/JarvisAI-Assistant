package com.myjarvis.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object JarvisColors {
    val Background = Color(0xFF050A14)
    val Surface = Color(0xFF0B1424)
    val SurfaceElevated = Color(0xFF101D33)
    val Border = Color(0xFF1D3554)
    val BorderGlow = Color(0x6600E5FF)

    val Cyan = Color(0xFF00E5FF)
    val CyanSoft = Color(0xFF80F4FF)
    val CyanDim = Color(0x2800E5FF)
    val Emerald = Color(0xFF00E676)
    val Violet = Color(0xFFB388FF)
    val Amber = Color(0xFFFFAB40)
    val Coral = Color(0xFFFF5252)

    val TextPrimary = Color(0xFFEAF6FF)
    val TextSecondary = Color(0xFF8FAAC4)
    val TextMuted = Color(0xFF5D7691)
}

private val JarvisColorScheme = darkColorScheme(
    primary = JarvisColors.Cyan,
    onPrimary = Color(0xFF001A22),
    secondary = JarvisColors.Violet,
    onSecondary = Color.White,
    tertiary = JarvisColors.Emerald,
    background = JarvisColors.Background,
    onBackground = JarvisColors.TextPrimary,
    surface = JarvisColors.Surface,
    onSurface = JarvisColors.TextPrimary,
    surfaceVariant = JarvisColors.SurfaceElevated,
    onSurfaceVariant = JarvisColors.TextSecondary,
    error = JarvisColors.Coral,
    outline = JarvisColors.Border
)

@Composable
fun JarvisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JarvisColorScheme,
        content = content
    )
}
