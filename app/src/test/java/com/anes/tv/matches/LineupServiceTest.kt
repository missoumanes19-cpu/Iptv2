package com.anes.tv.matches

import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset

/** Fake provider answers; team and player names here exist only in tests. */
class LineupServiceTest {
    private val kickoff = Instant.parse("2026-03-01T15:00:00Z").toEpochMilli()
    private var now = kickoff + 5 * 3_600_000L // an old, finished match

    private fun query(id: String = "100", home: String = "Arsenal", away: String = "Chelsea", start: Long = kickoff) =
        MatchQuery(id, home, away, Instant.ofEpochMilli(start).atZone(ZoneOffset.UTC).toLocalDate().toString(), start, "Premier League")

    private class FakeHttp(val answer: (String) -> String) : LineupHttp {
        val calls = ArrayList<String>()
        override suspend fun get(url: String, headers: Map<String, String>): String {
            calls += url
            return answer(url)
        }
    }

    private fun apiFixtures(status: String = "FT", home: String = "Arsenal") = JSONObject().put(
        "response",
        JSONArray().put(
            JSONObject()
                .put("fixture", JSONObject().put("id", 100).put("timestamp", kickoff / 1000)
                    .put("status", JSONObject().put("short", status)))
                .put("league", JSONObject().put("name", "Premier League"))
                .put("teams", JSONObject()
                    .put("home", JSONObject().put("id", 1).put("name", home))
                    .put("away", JSONObject().put("id", 2).put("name", "Chelsea")))
                .put("goals", JSONObject().put("home", 2).put("away", 1)),
        ),
    ).toString()

    private fun apiLineups() = JSONObject().put(
        "response",
        JSONArray(listOf(1, 2).map { team ->
            JSONObject().put("team", JSONObject().put("id", team)).put("formation", "4-3-3").put(
                "startXI",
                JSONArray((1..11).map {
                    JSONObject().put("player", JSONObject().put("name", "Api $team-$it").put("number", it).put("grid", "1:$it"))
                }),
            )
        }),
    ).toString()

    private val emptyResponse = """{"errors":[],"response":[]}"""

    private fun espnBoard(state: String = "post", date: String = "2026-03-01T15:00Z", home: String = "Arsenal") =
        """{"leagues":[{"name":"English Premier League"}],"events":[{"id":"900","date":"$date",
        "status":{"type":{"state":"$state","name":"STATUS_X"}},"competitions":[{"competitors":[
        {"homeAway":"home","score":"2","team":{"displayName":"$home"}},
        {"homeAway":"away","score":"1","team":{"displayName":"Chelsea"}}]}]}]}"""

    private fun espnSummary() = JSONObject().put(
        "rosters",
        JSONArray(listOf("home", "away").map { side ->
            JSONObject().put("homeAway", side).put("roster", JSONArray((1..11).map {
                JSONObject().put("starter", true).put("jersey", "$it")
                    .put("athlete", JSONObject().put("displayName", "Espn $side $it"))
                    .put("position", JSONObject().put("abbreviation", if (it == 1) "G" else "M"))
            }))
        }),
    ).toString()

    private fun espnAnswer(url: String, state: String = "post") =
        if ("summary" in url) espnSummary() else espnBoard(state)

    private fun service(http: LineupHttp, feed: List<SimpleMatch> = emptyList()) = LineupService(
        listOf(ApiFootballSource({ "k" }, http, ZoneOffset.UTC), EspnSource(http), FeedSource { feed }),
        null,
    ) { now }

    private fun find(s: LineupService, q: MatchQuery = query()) = runBlocking { s.find(q) }

    @Test fun apiFootballLineupIsUsedFirst_andCachedForAnOldMatch() {
        val http = FakeHttp { if ("lineups" in it) apiLineups() else apiFixtures() }
        val s = service(http)
        val r = find(s)
        assertTrue(r.complete)
        assertEquals(listOf("API-Football"), r.sources)
        assertEquals(2, r.fixture?.homeScore)
        assertFalse(http.calls.any { "espn" in it })
        val calls = http.calls.size
        now += 3_600_000L
        assertTrue(find(s).fromCache)
        assertEquals(calls, http.calls.size)
    }

    @Test fun emptyApiFootballResponseFallsBackToEspn() {
        val http = FakeHttp { if ("espn" in it) espnAnswer(it) else emptyResponse }
        val r = find(service(http))
        assertTrue(r.complete)
        assertEquals(listOf("ESPN"), r.sources)
    }

    @Test fun apiFootballErrorFieldFallsBackToEspn() {
        val http = FakeHttp { if ("espn" in it) espnAnswer(it) else """{"errors":{"plan":"no"},"response":[]}""" }
        val r = find(service(http))
        assertEquals(listOf("ESPN"), r.sources)
        assertEquals(AttemptOutcome.ERROR, r.attempts.first().outcome)
    }

    @Test fun liveMatchReportsLiveStatus() {
        now = kickoff + 30 * 60_000L
        val http = FakeHttp { if ("espn" in it) espnAnswer(it, "in") else emptyResponse }
        val r = find(service(http))
        assertTrue(r.complete)
        assertEquals("LIVE", r.fixture?.phase)
    }

    @Test fun allSourcesEmptyGivesUnavailableAndNothingFinalIsCached() {
        var published = false
        val http = FakeHttp {
            when {
                "lineups" in it -> if (published) apiLineups() else emptyResponse
                "api-sports" in it -> apiFixtures()
                "summary" in it -> "{}"
                else -> espnBoard()
            }
        }
        val s = service(http)
        val r = find(s)
        assertFalse(r.hasLineup)
        assertEquals(NoLineupReason.NOT_PUBLISHED, r.reason)
        published = true
        now += 61_000L
        assertTrue(find(s).complete)
    }

    @Test fun invalidFixtureIdIsNotFound() {
        val http = FakeHttp { if ("espn" in it) """{"events":[]}""" else emptyResponse }
        val r = find(service(http), query(id = "999999999"))
        assertFalse(r.hasLineup)
        assertEquals(NoLineupReason.NOT_FOUND, r.reason)
    }

    @Test fun noInternetIsReportedAsOffline() {
        val r = find(service(FakeHttp { throw IOException("offline") }))
        assertFalse(r.hasLineup)
        assertEquals(NoLineupReason.OFFLINE, r.reason)
    }

    @Test fun otherTeamsOrOtherDateAreRejected() {
        val wrongTeam = FakeHttp {
            when {
                "lineups" in it -> apiLineups()
                "api-sports" in it -> apiFixtures(home = "Arsenal U21")
                "summary" in it -> espnSummary()
                else -> espnBoard(home = "Arsenal Women")
            }
        }
        assertFalse(find(service(wrongTeam)).hasLineup)

        val otherDay = FakeHttp {
            if ("summary" in it) espnSummary() else if ("espn" in it) espnBoard(date = "2026-02-01T15:00Z") else emptyResponse
        }
        assertFalse(find(service(otherDay)).hasLineup)
    }

    @Test fun postponedMatchShowsNoLineup() {
        val http = FakeHttp { if ("lineups" in it) apiLineups() else apiFixtures(status = "PST") }
        val r = find(service(http))
        assertFalse(r.hasLineup)
        assertEquals(NoLineupReason.POSTPONED, r.reason)
        assertFalse(http.calls.any { "lineups" in it })
    }

    @Test fun feedArchiveIsTheLastResortAndNotCalledOfficial() {
        val eleven = Lineup("4-4-2", (1..11).map { Player(it, "Feed $it", "1:$it") })
        val old = SimpleMatch("espn900", "Premier League", "Arsenal", "Chelsea", "2026-03-01", "15:00", kickoff,
            MatchStatus.FINISHED, homeLineup = eleven, awayLineup = eleven)
        val r = find(service(FakeHttp { throw IOException("down") }, listOf(old)))
        assertNotNull(r.home)
        assertFalse(r.confirmed)
    }

    @Test fun cachedLineupSurvivesLosingTheConnection() {
        var online = true
        val http = FakeHttp {
            if (!online) throw IOException("offline")
            if ("lineups" in it) apiLineups() else apiFixtures()
        }
        val s = service(http)
        find(s)
        online = false
        val r = runBlocking { s.find(query(), force = true) }
        assertTrue(r.complete)
        assertTrue(r.fromCache)
    }

    @Test fun titleWithoutADateIsNotGuessed() {
        assertNull(TitleQuery.parse("beIN 1: Arsenal vs Chelsea"))
        val q = TitleQuery.parse("beIN 1: Arsenal vs Chelsea | 2026-03-01")
        assertEquals("Arsenal", q?.home)
        assertEquals("Chelsea", q?.away)
        assertEquals("2026-03-01", q?.date)
    }

    @Test fun seasonTitleWithoutADateFindsTheLeagueFixture() {
        now = kickoff + 60L * 86_400_000L // a replay shown two months later
        val q = TitleQuery.parse("beIN | Arsenal vs Chelsea - English Premier League 2025/2026")!!
        assertEquals(2025, q.season)
        val http = FakeHttp {
            when {
                "summary" in it -> espnSummary()
                covers(it, "20260301") -> espnBoard()
                else -> """{"events":[]}"""
            }
        }
        val r = runBlocking {
            LineupService(listOf(EspnSource(http) { now }), null) { now }.find(q)
        }
        assertTrue(r.complete)
    }

    private fun covers(url: String, day: String): Boolean {
        val span = url.substringAfter("dates=").substringBefore('&').split('-')
        return span.size == 2 && day >= span[0] && day <= span[1]
    }

    @Test fun cupTitleWithoutADateIsStillNotGuessed() {
        assertNull(TitleQuery.parse("Arsenal vs Chelsea - English FA Cup 2025/2026"))
    }
}
