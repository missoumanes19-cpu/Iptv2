package com.anes.tv.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

@Composable
fun AnesTheme(paletteId: String = "purple", content: @Composable () -> Unit) {
    val p = paletteById(paletteId)
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = p.accent,
                onPrimary = if (p.accent.luminance() > 0.5f) Color.Black else Color.White,
                background = p.bg,
                onBackground = Color.White,
                surface = p.card,
                onSurface = Color.White,
                surfaceVariant = p.border,
                onSurfaceVariant = p.muted,
                error = Color(0xFFFF6B6B),
            ),
            content = content,
        )
    }
}
