package com.anes.tv.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

val LocalUiStyle = staticCompositionLocalOf { "cinematic" }
val LocalIsTv = staticCompositionLocalOf { false }

@Composable
fun uiPanelShape() = skinShape()

@Composable
fun AnesTheme(paletteId: String = "purple", uiStyle: String = "cinematic", content: @Composable () -> Unit) {
    val p = paletteById(paletteId)
    val light = paletteId == "light" || p.bg.luminance() > 0.5f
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
    val responsive = rememberAnesResponsiveMetrics()
    val isTv = responsive.isTv
    val skin = skinOf(uiStyle)
    val shapes = skinShapes(skin)
    CompositionLocalProvider(
        LocalPalette provides p,
        LocalUiStyle provides uiStyle,
        LocalIsTv provides isTv,
        LocalResponsiveMetrics provides responsive,
    ) {
        MaterialTheme(colorScheme = scheme, shapes = shapes, typography = skinTypography(skin), content = content)
    }
}
