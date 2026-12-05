package com.anes.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

private fun hsl(h: Float, s: Float, l: Float): Color =
    Color(ColorUtils.HSLToColor(floatArrayOf(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))))

/** Same derivation rules as the Flutter app's `applyPalette` (art.dart). */
class AppPalette(
    val id: String,
    val labelAr: String,
    val labelEn: String,
    val accent: Color,
    val accent2: Color,
    val accent3: Color,
    val selBg: Color,
) {
    private val hue: Float = FloatArray(3).also { ColorUtils.colorToHSL(accent.toArgb(), it) }[0]
    private val sat: Float = if (id == "slate") .08f else .34f
    private val hsat: Float = if (id == "slate") .12f else .60f
    private val tileSat: Float = if (id == "slate") .25f else .70f

    val bg = hsl(hue, sat * .9f, .035f)
    val bar = hsl(hue, sat, .06f)
    val card = hsl(hue, sat, .105f)
    val field = hsl(hue, sat, .075f)
    val border = hsl(hue, sat * .9f, .20f)
    val muted = hsl(hue, .12f, .68f)
    val sub = hsl(hue, .25f, .80f)
    val homeGrad = listOf(hsl(hue - 12f, hsat, .10f), hsl(hue, hsat, .15f), hsl(hue + 12f, hsat + .05f, .19f))
    val tileGrad = listOf(hsl(hue, tileSat, .46f), hsl(hue, tileSat, .26f))
}

private fun auto(id: String, ar: String, en: String, argb: Long): AppPalette {
    val a = Color(argb)
    val h = FloatArray(3).also { ColorUtils.colorToHSL(a.toArgb(), it) }[0]
    return AppPalette(id, ar, en, a, hsl(h, .85f, .62f), hsl(h, .85f, .74f), hsl(h, .55f, .16f))
}

val allPalettes: List<AppPalette> = listOf(
    AppPalette("purple", "بنفسجي", "Purple", Color(0xFF8B5CF6), Color(0xFFA78BFA), Color(0xFFC4B5FD), Color(0xFF33236B)),
    AppPalette("gold", "ذهبي", "Gold", Color(0xFFF5B301), Color(0xFFFFC933), Color(0xFFFFD66B), Color(0xFF3A2C08)),
    AppPalette("blue", "أزرق", "Blue", Color(0xFF168BFF), Color(0xFF42A5FF), Color(0xFF62B2FF), Color(0xFF123C70)),
    AppPalette("green", "أخضر", "Green", Color(0xFF19B37A), Color(0xFF34D399), Color(0xFF6EE7B7), Color(0xFF0E3F30)),
    AppPalette("red", "أحمر", "Red", Color(0xFFE5484D), Color(0xFFFF6B6F), Color(0xFFFF9A9D), Color(0xFF4A1417)),
    auto("teal", "فيروزي", "Teal", 0xFF14B8A6),
    auto("sky", "سماوي", "Sky", 0xFF0EA5E9),
    auto("indigo", "نيلي", "Indigo", 0xFF6366F1),
    auto("pink", "وردي", "Pink", 0xFFEC4899),
    auto("orange", "برتقالي", "Orange", 0xFFF97316),
    auto("lime", "ليموني", "Lime", 0xFF84CC16),
    auto("slate", "رمادي", "Slate", 0xFF94A3B8),
)

fun paletteById(id: String): AppPalette = allPalettes.firstOrNull { it.id == id } ?: allPalettes.first()

val LocalPalette = staticCompositionLocalOf { allPalettes.first() }

/** Main accent (buttons, focus ring). */
val Accent: Color
    @Composable @ReadOnlyComposable get() = LocalPalette.current.accent

/** Highlight color used for selected text and stars (the old app's `kAccent2`). */
val Gold: Color
    @Composable @ReadOnlyComposable get() = LocalPalette.current.accent2
