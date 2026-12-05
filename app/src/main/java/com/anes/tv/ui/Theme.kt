package com.anes.tv.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Accent = Color(0xFF36C6A5)
val Gold = Color(0xFFFFC857)
private val Bg = Color(0xFF101820)
private val Panel = Color(0xFF17232E)
private val PanelHi = Color(0xFF243546)

@Composable
fun AnesTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = Color.Black,
            background = Bg,
            onBackground = Color.White,
            surface = Panel,
            onSurface = Color.White,
            surfaceVariant = PanelHi,
            onSurfaceVariant = Color(0xFFB8C7D1),
            error = Color(0xFFFF6B6B),
        ),
        content = content,
    )
}
