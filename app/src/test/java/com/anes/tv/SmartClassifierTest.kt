package com.anes.tv

import com.anes.tv.data.Channel
import com.anes.tv.data.ChannelCategory
import com.anes.tv.data.ChannelLanguage
import com.anes.tv.data.Kind
import com.anes.tv.data.LanguageSorter
import com.anes.tv.data.SmartClassifier
import com.anes.tv.matches.MatchParser
import org.junit.Assert.assertEquals
import org.junit.Test

class SmartClassifierTest {
    private fun ch(name: String, group: String = "", tvg: String? = null) = Channel(
        id = name, name = name, group = group, logo = "", url = "http://x/$name", epgId = tvg, kind = Kind.LIVE,
    )

    @Test fun sportsFromKeyword() {
        assertEquals(ChannelCategory.SPORTS, SmartClassifier.classify(ch("beIN Sports 1 HD", "Sports")).category)
    }

    @Test fun documentaryBeatsNews() {
        assertEquals(ChannelCategory.DOCUMENTARY, SmartClassifier.classify(ch("Al Jazeera Documentary")).category)
    }

    @Test fun arabicScriptGivesArabicLanguage() {
        val c = SmartClassifier.classify(ch("قناة الجزيرة الوثائقية"))
        assertEquals(ChannelCategory.DOCUMENTARY, c.category)
        assertEquals(ChannelLanguage.AR, c.language)
    }

    @Test fun frenchFromCanalKeyword() {
        val c = SmartClassifier.classify(ch("Canal+ Foot", "FR"))
        assertEquals(ChannelCategory.SPORTS, c.category)
        assertEquals(ChannelLanguage.FR, c.language)
    }

    @Test fun shortKeywordMatchesWholeWordOnly() {
        // "cn" (kids) must not match inside "cnn"; CNN is news.
        assertEquals(ChannelCategory.NEWS, SmartClassifier.classify(ch("CNN International")).category)
    }

    @Test fun appLanguageDecidesOrder() {
        val en = SmartClassifier.classify(ch("BBC News"))
        val ar = SmartClassifier.classify(ch("Spacetoon Arabic"))
        val fr = SmartClassifier.classify(ch("TF1 France"))
        assertEquals(listOf(fr, ar, en).map { it.name }, LanguageSorter.sort(listOf(en, ar, fr), "fr").map { it.name })
    }

    @Test fun arabicAppOrdersAlgeriaThenArabicSportsThenArabicThenFrench() {
        val fr = SmartClassifier.classify(ch("TF1 France"))
        val arGeneral = SmartClassifier.classify(ch("Spacetoon Arabic"))
        val arSport = SmartClassifier.classify(ch("beIN Sports Arabic", "Sports"))
        val dz = SmartClassifier.classify(ch("Canal Algerie"))
        val names = LanguageSorter.sort(listOf(fr, arGeneral, arSport, dz), "ar").map { it.name }
        assertEquals(listOf("Canal Algerie", "beIN Sports Arabic", "Spacetoon Arabic", "TF1 France"), names)
    }

    @Test fun brokenMatchIsSkipped() {
        val json = """{"name":"Liga","matches":[{"date":"2026-12-20","time":"21:00","team1":"A","team2":"B"},{"team1":"Broken"}]}"""
        val list = MatchParser.parse(json)
        assertEquals(1, list.size)
        assertEquals("Liga", list[0].league)
    }
}
