package com.anes.tv.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

val LocalUiStyle = staticCompositionLocalOf { "horizon" }

@Composable
fun AnesTheme(paletteId: String = "purple", uiStyle: String = "horizon", content: @Composable () -> Unit) {
    val p = if (uiStyle == "premium") premiumPalette else if (uiStyle == "horizon" && paletteId == "purple")
        AppPalette("horizon", "أفق", "Horizon", aqua, aqua, Color.White, deck, night)
    else paletteById(paletteId)
    val light = p.id == "light" || p.bg.luminance() > 0.5f
    val scheme = if (light) lightColorScheme(
        primary = p.accent,
        onPrimary = Color.White,
        background = p.bg,
        onBackground = Color(0xFF171B24),
        surface = Color.White,
        onSurface = Color(0xFF171B24),
        surfaceVariant = Color(0xFFE2E8F0),
        onSurfaceVariant = Color(0xFF536174),
        error = Color(0xFFB42318),
    ) else darkColorScheme(
        primary = p.accent,
        onPrimary = if (p.accent.luminance() > 0.5f) Color.Black else Color.White,
        background = p.bg,
        onBackground = Color.White,
        surface = p.card,
        onSurface = Color.White,
        surfaceVariant = p.border,
        onSurfaceVariant = p.muted,
        error = Color(0xFFFF6B6B),
    )
    val density = androidx.compose.ui.platform.LocalDensity.current
    val textScale = UiScale.text
    CompositionLocalProvider(
        LocalPalette provides p,
        LocalUiStyle provides uiStyle,
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, density.fontScale * textScale),
    ) {
        val colors = if (uiStyle == "premium") scheme.copy(
            secondary = champagne, onSecondary = ink, primaryContainer = slatePanel,
            onPrimaryContainer = champagne, secondaryContainer = slatePanel, onSecondaryContainer = champagne,
            outline = champagne.copy(.55f), outlineVariant = Color.White.copy(.14f), surfaceTint = champagne,
            surfaceContainer = slatePanel, surfaceContainerHigh = slatePanel, surfaceContainerLow = ink
        ) else scheme
        MaterialTheme(colorScheme = colors, content = content)
    }
}
