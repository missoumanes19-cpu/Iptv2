package com.anes.tv.features

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpgMatcherTest {
    private val index = EpgMatcher.Index(
        mapOf("beINSports1.qa@SD" to listOf("beIN Sports 1"), "max1" to listOf("beIN Sports MAX 1")),
    )

    @Test fun ignoresQualityButKeepsNumberVariantAndLanguage() {
        assertEquals("beINSports1.qa@SD", index.match("AR: beIN SPORT 1 FHD", null))
        assertEquals("max1", index.match("beIN Sports MAX 1 4K", null))
        assertNull(index.match("FR: beIN Sports 1 HD", null))
        assertNull(index.match("beIN Sports 2", null))
    }
}
