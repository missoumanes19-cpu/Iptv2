package com.anes.tv

import com.anes.tv.data.Kind
import com.anes.tv.data.M3uParser
import com.anes.tv.data.XtreamParsers
import com.anes.tv.data.normalizeM3uUrl
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParsersTest {

    @Test
    fun m3u_parsesChannelsGroupsAndLogos() {
        val m3u = "#EXTM3U\n" +
            "#EXTINF:-1 tvg-id=\"a1\" tvg-name=\"Channel A\" tvg-logo=\"http://x/a.png\" group-title=\"News\",Channel A\n" +
            "http://host/live/1.ts\n" +
            "#EXTINF:-1 group-title=\"Sports\",Channel B\n" +
            "http://host/live/2.m3u8\n"
        val ch = M3uParser.parse(m3u)
        assertEquals(2, ch.size)
        assertEquals("Channel A", ch[0].name)
        assertEquals("News", ch[0].group)
        assertEquals("http://x/a.png", ch[0].logo)
        assertEquals("a1", ch[0].epgId)
        assertEquals("Sports", ch[1].group)
        assertEquals("http://host/live/2.m3u8", ch[1].url)
        assertNull(ch[1].epgId)
    }

    @Test
    fun m3u_emptyOrNoUrlsGivesEmptyList() {
        assertTrue(M3uParser.parse("").isEmpty())
        assertTrue(M3uParser.parse("#EXTM3U\n#EXTINF:-1,Only name\n").isEmpty())
    }

    @Test
    fun githubBlobLinkBecomesRaw() {
        assertEquals(
            "https://raw.githubusercontent.com/u/Live/main/list.m3u",
            normalizeM3uUrl("https://github.com/u/Live/blob/main/list.m3u"),
        )
        assertEquals("https://example.com/a.m3u", normalizeM3uUrl(" https://example.com/a.m3u "))
    }

    @Test
    fun xtream_liveAndVodUrls() {
        val arr = JSONArray(
            "[{\"stream_id\":5,\"name\":\"Live 1\",\"category_id\":\"3\",\"stream_icon\":\"http://i/1.png\",\"epg_channel_id\":\"e1\"}]"
        )
        val live = XtreamParsers.streams(arr, "http://h:80", "u", "p", Kind.LIVE, "m3u8", mapOf("3" to "News"), "Other")
        assertEquals("http://h:80/live/u/p/5.m3u8", live[0].url)
        assertEquals("News", live[0].group)
        assertEquals("e1", live[0].epgId)

        val vod = JSONArray("[{\"stream_id\":9,\"name\":\"Film\",\"container_extension\":\"mkv\"}]")
        val movies = XtreamParsers.streams(vod, "http://h", "u", "p", Kind.VOD, "ts", emptyMap(), "Other")
        assertEquals("http://h/movie/u/p/9.mkv", movies[0].url)
        assertEquals("Other", movies[0].group)
    }

    @Test
    fun xtream_seriesHasNoUrlAndUsesCover() {
        val arr = JSONArray("[{\"series_id\":12,\"name\":\"Show\",\"cover\":\"http://c/1.jpg\"}]")
        val s = XtreamParsers.streams(arr, "http://h", "u", "p", Kind.SERIES, "ts", emptyMap(), "Other")
        assertEquals("", s[0].url)
        assertEquals("12", s[0].id)
        assertEquals("http://c/1.jpg", s[0].logo)
        assertEquals("series:12", s[0].favKey)
    }

    @Test
    fun xtream_episodesAreSortedBySeasonAndEpisode() {
        val info = JSONObject(
            "{\"episodes\":{" +
                "\"2\":[{\"id\":\"21\",\"episode_num\":1,\"title\":\"S2E1\",\"container_extension\":\"mp4\"}]," +
                "\"1\":[{\"id\":\"12\",\"episode_num\":2,\"title\":\"S1E2\"},{\"id\":\"11\",\"episode_num\":1,\"title\":\"S1E1\"}]}}"
        )
        val eps = XtreamParsers.episodes(info, "http://h", "u", "p") { "Season $it" }
        assertEquals(listOf("S1E1", "S1E2", "S2E1"), eps.map { it.name })
        assertEquals("Season 1", eps[0].group)
        assertEquals("http://h/series/u/p/11.mp4", eps[0].url)
    }
}
