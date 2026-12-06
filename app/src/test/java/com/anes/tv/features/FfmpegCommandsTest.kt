package com.anes.tv.features

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FfmpegCommandsTest {
    @Test fun trimKeepsPathsAsSingleArguments() {
        val args = FfmpegCommands.trim("/sdcard/My video.mp4", "/sdcard/out.mp4", 5, 20)
        assertTrue(args.contains("/sdcard/My video.mp4"))
        assertEquals("5", args[2])
        assertEquals("20", args[6])
    }

    @Test(expected = IllegalArgumentException::class)
    fun trimRejectsNegativeStart() { FfmpegCommands.trim("a", "b", -1, 3) }
}
