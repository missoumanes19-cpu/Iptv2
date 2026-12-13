package com.anes.tv.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ResponsiveLayoutTest {
    @Test fun phonePortraitUsesCompactOrMediumLayout() {
        assertEquals(AnesWindowClass.MEDIUM, classifyAnesWindow(393, 852, false))
        assertEquals(AnesWindowClass.COMPACT, classifyAnesWindow(320, 640, false))
    }

    @Test fun phoneLandscapeAndTabletUseExpandedLayout() {
        assertEquals(AnesWindowClass.EXPANDED, classifyAnesWindow(740, 360, false))
        assertEquals(AnesWindowClass.EXPANDED, classifyAnesWindow(800, 1280, false))
    }

    @Test fun televisionResolutionClassesScaleUp() {
        assertEquals(AnesWindowClass.TV, classifyAnesWindow(1280, 720, true))
        assertEquals(AnesWindowClass.TV_LARGE, classifyAnesWindow(1920, 1080, true))
        assertEquals(AnesWindowClass.TV_LARGE, classifyAnesWindow(3840, 2160, true))
    }

    @Test fun adaptiveGridNeverReturnsZeroColumns() {
        assertEquals(1, adaptiveColumnCount(180, 200))
        assertEquals(2, adaptiveColumnCount(360, 160, 12))
        assertEquals(5, adaptiveColumnCount(1280, 220, 12))
    }
}
