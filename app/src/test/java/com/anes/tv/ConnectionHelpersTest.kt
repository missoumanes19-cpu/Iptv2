package com.anes.tv

import com.anes.tv.data.Kind
import com.anes.tv.data.M3uParser
import com.anes.tv.data.RemoteServerConfig
import com.anes.tv.data.ProfileType
import com.anes.tv.data.XtreamLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionHelpersTest {
    @Test fun xtreamAddressIsCleanedFromPastedLinks() {
        assertEquals("http://host:8080", XtreamLink.parse("host:8080/").host)
        assertEquals("http://host:8080", XtreamLink.parse("http://host:8080/c/").host)
        val link = XtreamLink.parse("http://host:8080/get.php?username=u1&password=p1&type=m3u_plus&output=ts")
        assertEquals("http://host:8080", link.host)
        assertEquals("u1", link.user)
        assertEquals("p1", link.pass)
        assertEquals("https://host", XtreamLink.parse("https://host/player_api.php").host)
        assertEquals("http://host/panel", XtreamLink.parse("http://host/panel/c").host)
    }

    @Test fun httpsIsOnlyTriedWhenNoSchemeWasTyped() {
        assertEquals(listOf("http://h:8080", "https://h:8080"), XtreamLink.candidates(XtreamLink.parse("h:8080")))
        assertEquals(listOf("http://h:8080"), XtreamLink.candidates(XtreamLink.parse("http://h:8080")))
        assertEquals(listOf("https://h"), XtreamLink.candidates(XtreamLink.parse("https://h")))
    }

    @Test fun m3uSplitsMoviesFromLiveAndReadsOddAttributes() {
        val text = "#EXTM3U\n" +
            "#EXTINF:-1 tvg-id=\"x\" group-title=\"A, B\" tvg-logo='http://l/1.png',Live One\n" +
            "http://h/live/u/p/1.ts\n" +
            "#EXTGRP:Films\n" +
            "#EXTINF:-1,Film One\n" +
            "http://h/movie/u/p/2.mkv\n"
        val list = M3uParser.parse(text)
        assertEquals(2, list.size)
        assertEquals("Live One", list[0].name)
        assertEquals("A, B", list[0].group)
        assertEquals("http://l/1.png", list[0].logo)
        assertEquals(Kind.LIVE, list[0].kind)
        assertEquals("Films", list[1].group)
        assertEquals(Kind.VOD, list[1].kind)
        assertEquals(Kind.VOD, M3uParser.kindOf("http://h/files/a.mp4?token=1"))
        assertEquals(Kind.LIVE, M3uParser.kindOf("http://h/live/1.m3u8"))
    }

    @Test fun onlineConfigAcceptsM3uAndStalkerListsAndCleansXtreamHost() {
        val json = """{"xtream_servers":[{"server_name":"A","host":"host:8080/c/","username":"u","password":"p"}],
            "m3u_servers":[{"server_name":"M","m3u_url":"https://example.com/l.m3u"}],
            "stalker_servers":[{"server_name":"S","portal":"http://p.example/c/","mac":"00:1a:79:12:34:56"}]}"""
        val parsed = RemoteServerConfig.parse(json, "test")
        assertEquals(listOf(ProfileType.XTREAM, ProfileType.M3U_URL, ProfileType.STALKER), parsed.profiles.map { it.type })
        assertEquals("http://host:8080", parsed.profiles[0].host)
        assertEquals("00:1A:79:12:34:56", parsed.profiles[2].mac)
        assertTrue(parsed.profiles[2].url.endsWith("/c"))
        assertFalse(parsed.profiles.any { it.name.isEmpty() })
    }
}
