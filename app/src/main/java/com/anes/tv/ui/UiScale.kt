package com.anes.tv.ui

import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.anes.tv.data.Store

/**
 * User-chosen interface size. Three independent factors (0.8 to 1.5):
 * text, images and icons, boxes (cards and buttons, with everything inside them).
 */
object UiScale {
    const val MIN = 0.5f
    const val MAX = 1.5f

    /** First-run defaults: text 70%, images/icons 80%, boxes 80%. The user can still go up or down. */
    const val DEFAULT_TEXT = 0.7f
    const val DEFAULT_ICON = 0.8f
    const val DEFAULT_BOX = 0.8f

    var text by mutableFloatStateOf(DEFAULT_TEXT)
        private set
    var icons by mutableFloatStateOf(DEFAULT_ICON)
        private set
    var boxes by mutableFloatStateOf(DEFAULT_BOX)
        private set

    private fun fit(v: Float) = (Math.round(v.coerceIn(MIN, MAX) * 20f) / 20f)

    fun load(store: Store) {
        text = fit(store.uiTextScale)
        icons = fit(store.uiIconScale)
        boxes = fit(store.uiBoxScale)
    }

    fun setText(v: Float, store: Store) { text = fit(v); store.uiTextScale = text }
    fun setIcons(v: Float, store: Store) { icons = fit(v); store.uiIconScale = icons }
    fun setBoxes(v: Float, store: Store) { boxes = fit(v); store.uiBoxScale = boxes }

    fun reset(store: Store) {
        setText(DEFAULT_TEXT, store)
        setIcons(DEFAULT_ICON, store)
        setBoxes(DEFAULT_BOX, store)
    }
}

/** The settings preview overrides these so it can show a size before it is applied. */
val LocalIconScaleOverride = compositionLocalOf<Float?> { null }
val LocalBoxScaleOverride = compositionLocalOf<Float?> { null }

@Composable
internal fun iconScale(): Float = LocalIconScaleOverride.current ?: UiScale.icons

@Composable
internal fun boxScale(): Float = LocalBoxScaleOverride.current ?: UiScale.boxes

/**
 * Makes every dp inside (sizes, paddings, borders) [factor] times bigger while text keeps its own size:
 * the density grows and the font scale shrinks by the same factor.
 */
@Composable
internal fun ScaledBy(factor: Float, content: @Composable () -> Unit) {
    if (factor == 1f) {
        content()
        return
    }
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density * factor, d.fontScale / factor), content = content)
}

/** Drop-in replacement for Material's Icon that follows the "images and icons" size. */
@Composable
fun AppIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    ScaledBy(iconScale()) { Icon(imageVector, contentDescription, modifier, tint) }
}
