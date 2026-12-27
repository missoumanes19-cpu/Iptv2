package com.anes.tv.features

import android.view.Window
import androidx.media3.common.Effect
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import kotlin.math.abs
import kotlin.math.roundToInt

object PictureTuning {
    /** Colour and contrast presets for the built-in ExoPlayer. */
    fun effects(mode: String): List<Effect> = when (mode) {
        "vivid" -> listOf(Contrast(0.08f), HslAdjustment.Builder().adjustSaturation(18f).build())
        "cinema" -> listOf(Contrast(0.12f), HslAdjustment.Builder().adjustSaturation(-6f).build())
        else -> emptyList()
    }

    /** Switches the screen to a refresh rate that is a whole multiple of the video frame rate. */
    fun matchFrameRate(window: Window, fps: Float) {
        if (fps <= 0f) return
        @Suppress("DEPRECATION")
        val display = window.windowManager.defaultDisplay ?: return
        val current = display.mode
        fun error(rate: Float): Float {
            val ratio = rate / fps
            val whole = ratio.roundToInt()
            return if (whole < 1) Float.MAX_VALUE else abs(ratio - whole) / whole
        }
        val best = display.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight && error(it.refreshRate) < 0.002f }
            .minWithOrNull(compareBy<android.view.Display.Mode> { error(it.refreshRate) }.thenByDescending { it.refreshRate })
            ?: return
        if (window.attributes.preferredDisplayModeId != best.modeId) {
            window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
        }
    }
}
