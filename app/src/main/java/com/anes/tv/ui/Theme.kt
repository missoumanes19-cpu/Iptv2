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
fun uiPanelShape() = when (LocalUiStyle.current) {
    "classic" -> RoundedCornerShape(6.dp)
    "minimal" -> RoundedCornerShape(3.dp)
    "modern" -> RoundedCornerShape(22.dp)
    "launcher" -> RoundedCornerShape(16.dp)
    "wall" -> RoundedCornerShape(18.dp)
    "guide" -> RoundedCornerShape(8.dp)
    "console" -> RoundedCornerShape(14.dp)
    "carousel" -> RoundedCornerShape(20.dp)
    "circles" -> RoundedCornerShape(50)
    "sidebar" -> RoundedCornerShape(10.dp)
    "glass" -> RoundedCornerShape(22.dp)
    else -> RoundedCornerShape(12.dp)
}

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
    val shapes = when (uiStyle) {
        "classic" -> Shapes(RoundedCornerShape(4.dp), RoundedCornerShape(6.dp), RoundedCornerShape(8.dp), RoundedCornerShape(10.dp), RoundedCornerShape(12.dp))
        "minimal" -> Shapes(RoundedCornerShape(2.dp), RoundedCornerShape(3.dp), RoundedCornerShape(4.dp), RoundedCornerShape(6.dp), RoundedCornerShape(8.dp))
        "modern" -> Shapes(RoundedCornerShape(14.dp), RoundedCornerShape(18.dp), RoundedCornerShape(22.dp), RoundedCornerShape(26.dp), RoundedCornerShape(30.dp))
        "launcher" -> Shapes(RoundedCornerShape(10.dp), RoundedCornerShape(14.dp), RoundedCornerShape(18.dp), RoundedCornerShape(22.dp), RoundedCornerShape(26.dp))
        else -> Shapes(RoundedCornerShape(8.dp), RoundedCornerShape(12.dp), RoundedCornerShape(16.dp), RoundedCornerShape(20.dp), RoundedCornerShape(24.dp))
    }
    CompositionLocalProvider(
        LocalPalette provides p,
        LocalUiStyle provides uiStyle,
        LocalIsTv provides isTv,
        LocalResponsiveMetrics provides responsive,
    ) {
        MaterialTheme(colorScheme = scheme, shapes = shapes, content = content)
    }
}
