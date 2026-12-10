package com.anes.tv.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp

/**
 * Responsive layout classes are based on available dp space, not physical pixels.
 * This lets Android density scaling handle 720p/1080p/4K TVs consistently.
 */
enum class AnesWindowClass { COMPACT, MEDIUM, EXPANDED, TV, TV_LARGE }

data class AnesResponsiveMetrics(
    val windowClass: AnesWindowClass,
    val widthDp: Int,
    val heightDp: Int,
    val isLandscape: Boolean,
    val isTv: Boolean,
    val contentPadding: Dp,
    val cardGap: Dp,
    val minPosterWidth: Dp,
    val minTouchTarget: Dp,
    val focusRing: Dp,
)

val LocalResponsiveMetrics = staticCompositionLocalOf {
    AnesResponsiveMetrics(
        AnesWindowClass.COMPACT, 360, 640, false, false,
        12.dp, 8.dp, 112.dp, 48.dp, 2.dp
    )
}

fun classifyAnesWindow(widthDp: Int, heightDp: Int, isTv: Boolean): AnesWindowClass = when {
    isTv && widthDp >= 1500 -> AnesWindowClass.TV_LARGE
    isTv || widthDp >= 1000 -> AnesWindowClass.TV
    widthDp >= 600 || (widthDp >= 480 && heightDp < widthDp) -> AnesWindowClass.EXPANDED
    widthDp >= 360 -> AnesWindowClass.MEDIUM
    else -> AnesWindowClass.COMPACT
}

@Composable
fun rememberAnesResponsiveMetrics(): AnesResponsiveMetrics {
    val config = LocalConfiguration.current
    val tvMode = (config.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION
    val tv = tvMode || config.smallestScreenWidthDp >= 600 || config.screenWidthDp >= 1000
    val width = config.screenWidthDp
    val height = config.screenHeightDp
    val window = classifyAnesWindow(width, height, tv)
    val landscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
    return when (window) {
        AnesWindowClass.COMPACT -> AnesResponsiveMetrics(window, width, height, landscape, false, 10.dp, 6.dp, 104.dp, 48.dp, 2.dp)
        AnesWindowClass.MEDIUM -> AnesResponsiveMetrics(window, width, height, landscape, false, 14.dp, 8.dp, 124.dp, 48.dp, 2.dp)
        AnesWindowClass.EXPANDED -> AnesResponsiveMetrics(window, width, height, landscape, false, 20.dp, 12.dp, 148.dp, 52.dp, 3.dp)
        AnesWindowClass.TV -> AnesResponsiveMetrics(window, width, height, landscape, true, 36.dp, 18.dp, 190.dp, 64.dp, 4.dp)
        AnesWindowClass.TV_LARGE -> AnesResponsiveMetrics(window, width, height, landscape, true, 52.dp, 24.dp, 240.dp, 72.dp, 5.dp)
    }
}

@Composable
fun responsiveDp(phone: Dp, tablet: Dp, tv: Dp, largeTv: Dp = tv): Dp {
    val metrics = LocalResponsiveMetrics.current
    return when (metrics.windowClass) {
        AnesWindowClass.COMPACT, AnesWindowClass.MEDIUM -> phone
        AnesWindowClass.EXPANDED -> tablet
        AnesWindowClass.TV -> tv
        AnesWindowClass.TV_LARGE -> largeTv
    }
}

/** Calculates a grid count from actual available width and the desired card width. */
fun adaptiveColumnCount(availableWidthDp: Int, minCardWidthDp: Int, gapDp: Int = 12): Int =
    ((availableWidthDp + gapDp) / (minCardWidthDp + gapDp)).coerceAtLeast(1)

@Composable
fun responsiveSp(phone: TextUnit, tablet: TextUnit, tv: TextUnit, largeTv: TextUnit = tv): TextUnit {
    return when (LocalResponsiveMetrics.current.windowClass) {
        AnesWindowClass.COMPACT, AnesWindowClass.MEDIUM -> phone
        AnesWindowClass.EXPANDED -> tablet
        AnesWindowClass.TV -> tv
        AnesWindowClass.TV_LARGE -> largeTv
    }
}
