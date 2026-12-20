package com.clipradar.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ClipRadarAccent = Color(0xFFFF5A36)
val ClipRadarYellow = Color(0xFFFFD600)
val ClipRadarBg = Color(0xFF0D0F14)
val ClipRadarSurface = Color(0xFF171A22)
val ClipRadarSurfaceVariant = Color(0xFF222633)

private val DarkColors = darkColorScheme(
    primary = ClipRadarAccent,
    onPrimary = Color.White,
    secondary = ClipRadarYellow,
    onSecondary = Color.Black,
    background = ClipRadarBg,
    onBackground = Color(0xFFF3F4F6),
    surface = ClipRadarSurface,
    onSurface = Color(0xFFF3F4F6),
    surfaceVariant = ClipRadarSurfaceVariant,
    onSurfaceVariant = Color(0xFFB8C0CC)
)

@Composable
fun ClipRadarTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        content = content
    )
}
