package com.example.turfbook.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Green = Color(0xFF3DDC84)
val Amber = Color(0xFFFFC857)
val Bg = Color(0xFF0D1410)
val Surface1 = Color(0xFF16201A)
val Surface2 = Color(0xFF1F2D24)
val Muted = Color(0xFF9AA8A0)
val Danger = Color(0xFFFF6B6B)
val Blue = Color(0xFF6CB6FF)

private val Scheme = darkColorScheme(
    primary = Green,
    onPrimary = Color(0xFF04210F),
    secondary = Amber,
    onSecondary = Color(0xFF241A00),
    background = Bg,
    onBackground = Color(0xFFE8F0EB),
    surface = Surface1,
    onSurface = Color(0xFFE8F0EB),
    surfaceVariant = Surface2,
    onSurfaceVariant = Muted,
    error = Danger,
)

@Composable
fun TurfTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
