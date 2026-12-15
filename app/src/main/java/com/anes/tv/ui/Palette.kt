package com.anes.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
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
    private val customBackground: Color? = null,
) {
    private val hue: Float = FloatArray(3).also { ColorUtils.colorToHSL(accent.toArgb(), it) }[0]
    private val sat: Float = if (id == "slate") .08f else .34f
    private val hsat: Float = if (id == "slate") .12f else .60f
    private val tileSat: Float = if (id == "slate") .25f else .70f

    val bg = customBackground ?: if (id == "light") Color(0xFFF4F6FA) else hsl(hue, sat * .9f, .035f)
    val bar = if (id == "premium") ink else if (id == "light") Color(0xFFFFFFFF) else hsl(hue, sat, .06f)
    val card = if (id == "premium") slatePanel else if (id == "light") Color(0xFFFFFFFF) else hsl(hue, sat, .105f)
    val field = if (id == "premium") ink else if (id == "light") Color(0xFFF0F3F8) else hsl(hue, sat, .075f)
    val border = if (id == "premium") Color(0xFF32405A) else if (id == "light") Color(0xFFD9E0EA) else hsl(hue, sat * .9f, .20f)
    val muted = if (id == "premium") Color(0xFFB7C1D1) else if (id == "light") Color(0xFF536174) else hsl(hue, .12f, .68f)
    val sub = if (id == "premium") Color.White else if (id == "light") Color(0xFF344054) else hsl(hue, .25f, .80f)
    val homeGrad = when {
        id == "light" -> listOf(Color(0xFFF4F6FA), Color(0xFFEAF0FA), Color(0xFFDDE8FA))
        customBackground != null -> listOf(customBackground, customBackground.copy(alpha = .96f), customBackground.copy(alpha = .90f))
        else -> listOf(hsl(hue - 12f, hsat, .10f), hsl(hue, hsat, .15f), hsl(hue + 12f, hsat + .05f, .19f))
    }
    val tileGrad = if (id == "light" || (customBackground?.luminance() ?: 0f) > .5f) listOf(hsl(hue, .72f, .36f), hsl(hue, .72f, .22f)) else listOf(hsl(hue, tileSat, .46f), hsl(hue, tileSat, .26f))
}

private fun auto(id: String, ar: String, en: String, argb: Long): AppPalette {
    val a = Color(argb)
    val h = FloatArray(3).also { ColorUtils.colorToHSL(a.toArgb(), it) }[0]
    return AppPalette(id, ar, en, a, hsl(h, .85f, .62f), hsl(h, .85f, .74f), hsl(h, .55f, .16f))
}

val allPalettes: List<AppPalette> = listOf(
    AppPalette("purple", "بنفسجي", "Purple", Color(0xFF8B5CF6), Color(0xFFA78BFA), Color(0xFFC4B5FD), Color(0xFF33236B)),
    AppPalette("gold", "ذهبي فاخر", "Luxury Gold", Color(0xFFF5B301), Color(0xFFFFC933), Color(0xFFFFD66B), Color(0xFF3A2C08)),
    AppPalette("blue", "أزرق", "Blue", Color(0xFF168BFF), Color(0xFF42A5FF), Color(0xFF62B2FF), Color(0xFF123C70)),
    AppPalette("green", "أخضر", "Green", Color(0xFF19B37A), Color(0xFF34D399), Color(0xFF6EE7B7), Color(0xFF0E3F30)),
    AppPalette("red", "أحمر سينمائي", "Cinema Red", Color(0xFFE50914), Color(0xFFFF424B), Color(0xFFFF8A8F), Color(0xFF4A1417)),
    auto("teal", "فيروزي", "Teal", 0xFF14B8A6),
    auto("sky", "سماوي", "Sky", 0xFF0EA5E9),
    auto("indigo", "نيلي", "Indigo", 0xFF6366F1),
    auto("pink", "وردي", "Pink", 0xFFEC4899),
    auto("orange", "برتقالي الغروب", "Sunset Orange", 0xFFF97316),
    auto("lime", "ليموني", "Lime", 0xFF84CC16),
    auto("slate", "تيتانيوم", "Titanium", 0xFF94A3B8),
    auto("cyber", "نيون سايبر", "Cyber Neon", 0xFF9B5CFF),
    auto("midnight", "أزرق منتصف الليل", "Midnight Blue", 0xFF2878D0),
    auto("emerald", "زمردي", "Emerald", 0xFF00A878),
    auto("glass", "زجاج فاخر", "Glass Premium", 0xFF62B6CB),
    auto("royal", "بنفسجي ملكي", "Royal Purple", 0xFF7C3AED),
    AppPalette("light", "أبيض نقي", "Pure Light", Color(0xFF2457C5), Color(0xFF4778E8), Color(0xFF7398F0), Color(0xFFDCE6FA)),
)

private fun customPalette(id: String): AppPalette? {
    if (!id.startsWith("custom_")) return null
    val parts = id.split('_')
    if (parts.size != 3) return null
    return try {
        val accent = Color(android.graphics.Color.parseColor("#${parts[1]}"))
        val base = Color(android.graphics.Color.parseColor("#${parts[2]}"))
        val h = FloatArray(3).also { ColorUtils.colorToHSL(accent.toArgb(), it) }[0]
        AppPalette("custom", "مخصص", "Custom", accent, hsl(h, .75f, .64f), hsl(h, .85f, .78f), hsl(h, .45f, .18f), base)
    } catch (_: Exception) { null }
}

fun paletteById(id: String): AppPalette = customPalette(id) ?: allPalettes.firstOrNull { it.id == id } ?: allPalettes.first()
fun customPaletteId(accentHex: String, backgroundHex: String): String = "custom_${accentHex.filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' }.uppercase()}_${backgroundHex.filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' }.uppercase()}"

val LocalPalette = staticCompositionLocalOf { allPalettes.first() }

/** Main accent (buttons, focus ring). */
val Accent: Color
    @Composable @ReadOnlyComposable get() = LocalPalette.current.accent

/** Highlight color used for selected text and stars (the old app's `kAccent2`). */
val Gold: Color
    @Composable @ReadOnlyComposable get() = LocalPalette.current.accent2
