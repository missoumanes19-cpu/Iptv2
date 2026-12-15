package com.anes.tv

import com.anes.tv.features.SrtCues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SrtCuesTest {
    private val srt = """
        1
        00:00:01,000 --> 00:00:03,500
        <i>Bonjour</i>
        tout le monde

        2
        00:00:04,000 --> 00:00:05,000
        {\an8}Salut

        3
        00:01:10,5 --> 00:01:12,000
        Fin
    """.trimIndent()

    @Test fun parsesTimesAndCleansText() {
        val cues = SrtCues.parse(srt)
        assertEquals(3, cues.size)
        assertEquals(1000L, cues[0].startMs)
        assertEquals(3500L, cues[0].endMs)
        assertEquals("Bonjour tout le monde", cues[0].text)
        assertEquals("Salut", cues[1].text)
        assertEquals(70_500L, cues[2].startMs)
    }

    @Test fun findsTheLineAtAPosition() {
        val cues = SrtCues.parse(srt)
        assertNull(SrtCues.at(cues, 500L))
        assertEquals("Bonjour tout le monde", SrtCues.at(cues, 2000L)?.text)
        assertNull(SrtCues.at(cues, 3800L))
        assertEquals("Salut", SrtCues.at(cues, 4500L)?.text)
        assertEquals("Fin", SrtCues.at(cues, 71_000L)?.text)
        assertNull(SrtCues.at(cues, 80_000L))
    }

    @Test fun assFilesGiveNoCues() {
        assertEquals(0, SrtCues.parse("[Script Info]\nTitle: x\n[Events]\nDialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,Hi").size)
    }
}
