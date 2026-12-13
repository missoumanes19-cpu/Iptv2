package com.anes.tv.ui

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext

/** Independent visual profiles. Each screen owns its palette and layout preset. */
object ScreenDesigns {
    val screens = listOf(
        "home" to "الرئيسية", "movies" to "الأفلام", "series" to "المسلسلات",
        "live" to "البث المباشر", "radio" to "الراديو", "servers" to "السيرفرات",
        "settings" to "الإعدادات", "player" to "مشغل الفيديو"
    )
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("anes_screen_designs", Context.MODE_PRIVATE)
    fun palette(context: Context, screen: String, fallback: String): String = prefs(context).getString("${screen}_palette", fallback) ?: fallback
    fun style(context: Context, screen: String, fallback: String): String = prefs(context).getString("${screen}_style", fallback) ?: fallback
    fun save(context: Context, screen: String, palette: String, style: String) {
        prefs(context).edit().putString("${screen}_palette", palette).putString("${screen}_style", style).apply()
    }
    fun reset(context: Context, screen: String) { prefs(context).edit().remove("${screen}_palette").remove("${screen}_style").apply() }
}

@Composable
fun IndependentDesign(screen: String, fallbackPalette: String, fallbackStyle: String, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val palette = remember(screen, fallbackPalette) { paletteById(ScreenDesigns.palette(context, screen, fallbackPalette)) }
    val style = remember(screen, fallbackStyle) { ScreenDesigns.style(context, screen, fallbackStyle) }
    val base = MaterialTheme.colorScheme
    val light = palette.bg.luminance() > .5f
    val scheme = base.copy(
        primary = palette.accent,
        onPrimary = if (palette.accent.luminance() > .55f) Color.Black else Color.White,
        background = palette.bg,
        onBackground = if (light) Color(0xFF171B24) else Color.White,
        surface = palette.card,
        onSurface = if (light) Color(0xFF171B24) else Color.White,
        surfaceVariant = palette.field,
        onSurfaceVariant = palette.muted,
        outlineVariant = palette.border
    )
    CompositionLocalProvider(LocalPalette provides palette, LocalUiStyle provides style) {
        MaterialTheme(colorScheme = scheme, shapes = skinShapes(skinOf(style)), typography = skinTypography(skinOf(style)), content = content)
    }
}
