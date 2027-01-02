package com.anes.tv.matches

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** A plain HTTPS GET. Throws [IOException] for connection failures and non-2xx answers. */
fun interface LineupHttp {
    suspend fun get(url: String, headers: Map<String, String>): String
}

/** The server answered, but with an error status. */
class SourceHttpException(val code: Int) : IOException("HTTP $code")

data class SideLineups(
    val home: Lineup?,
    val away: Lineup?,
    /** True only when the provider publishes this as the official starting eleven. */
    val confirmed: Boolean,
)

interface LineupSource {
    val id: String
    val label: String

    /** False when the source needs a key that has not been entered. */
    val configured: Boolean get() = true

    /** The provider's own record of this fixture, or null when it does not have it. */
    suspend fun locate(q: MatchQuery, knownId: String?): FixtureInfo?

    suspend fun lineups(f: FixtureInfo): SideLineups
}

private val NO_LINEUPS = SideLineups(null, null, false)

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

private fun JSONObject.text(name: String): String = if (isNull(name)) "" else optString(name)

private fun JSONObject.number(name: String): Int? =
    if (isNull(name)) null else optString(name).toDoubleOrNull()?.toInt()

private fun millis(iso: String): Long = OffsetDateTime.parse(iso).toInstant().toEpochMilli()

private fun utcDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()

private fun day(q: MatchQuery): LocalDate = q.startMs?.let(::utcDate) ?: LocalDate.parse(q.date)

/** Builds a line-up from (row, column, number, name); row 1 is the goalkeeper. */
private data class Spot(val row: Int, val col: Int, val number: Int, val name: String)

private fun lineupOf(formation: String, spots: List<Spot>): Lineup? {
    if (spots.isEmpty()) return null
    val ordered = spots.sortedWith(compareBy({ it.row }, { it.col }))
    return Lineup(formation, ordered.map { Player(it.number, it.name, "${it.row}:${it.col}") })
}

/** Row from a position name such as "Centre-Back", "Defensive Midfield" or "Goalkeeper". */
private fun rowOf(position: String): Int {
    val p = position.lowercase()
    return when {
        "keeper" in p || p == "g" -> 1
        "defensive mid" in p -> 3
        "attacking mid" in p -> 5
        "mid" in p || p == "m" -> 4
        "back" in p || "defen" in p || p == "d" -> 2
        else -> 6
    }
}

private fun byPosition(players: List<Triple<Int, String, String>>): Lineup? {
    val counts = HashMap<Int, Int>()
    val spots = players.map { (number, name, position) ->
        val row = rowOf(position)
        val col = (counts[row] ?: 0) + 1
        counts[row] = col
        Spot(row, col, number, name)
    }
    val formation = counts.keys.filter { it > 1 }.sorted().joinToString("-") { counts.getValue(it).toString() }
    return lineupOf(formation, spots)
}

class ApiFootballSource(
    private val key: () -> String,
    private val http: LineupHttp,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : LineupSource {
    override val id = "apifootball"
    override val label = "API-Football"
    override val configured get() = key().isNotBlank()

    private suspend fun call(path: String): JSONArray {
        val body = JSONObject(http.get("https://v3.football.api-sports.io/$path", mapOf("x-apisports-key" to key().trim())))
        // Bad keys, quota and plan limits come back as HTTP 200 with a filled "errors" field.
        val errors = body.opt("errors")
        if ((errors is JSONObject && errors.length() > 0) || (errors is JSONArray && errors.length() > 0)) {
            throw IllegalStateException("API-Football refused the request")
        }
        return body.getJSONArray("response")
    }

    private fun info(o: JSONObject): FixtureInfo {
        val fixture = o.getJSONObject("fixture")
        val status = fixture.getJSONObject("status")
        val teams = o.getJSONObject("teams")
        val goals = o.optJSONObject("goals") ?: JSONObject()
        return FixtureInfo(
            sourceId = fixture.getLong("id").toString(),
            home = teams.getJSONObject("home").getString("name"),
            away = teams.getJSONObject("away").getString("name"),
            startMs = fixture.getLong("timestamp") * 1000L,
            league = o.optJSONObject("league")?.text("name").orEmpty(),
            phase = status.text("short"),
            homeScore = goals.number("home"),
            awayScore = goals.number("away"),
            minute = status.number("elapsed"),
            extra = teams.getJSONObject("home").getLong("id").toString(),
        )
    }

    override suspend fun locate(q: MatchQuery, knownId: String?): FixtureInfo? {
        // A plain number in the app's feed is an API-Football fixture id. It is verified like any other.
        val ownId = knownId ?: q.id.takeIf { it.length in 1..10 && it.all(Char::isDigit) }
        if (ownId != null) {
            call("fixtures?id=$ownId").objects().map(::info)
                .firstOrNull { FixtureIdentity.matches(q, it, byOwnId = true) }?.let { return it }
        }
        if (q.season != null) {
            val league = when (FixtureIdentity.competition(q.league)) {
                "eng.1" -> 39
                "esp.1" -> 140
                else -> return null
            }
            return call("fixtures?league=$league&season=${q.season}").objects()
                .mapNotNull { runCatching { info(it) }.getOrNull() }
                .filter { FixtureIdentity.matches(q, it, zone = zone) }.singleOrNull()
        }
        val path = if (q.startMs != null) "fixtures?date=${day(q)}&timezone=UTC" else "fixtures?date=${q.date}&timezone=${URLEncoder.encode(zone.id, "UTF-8")}"
        return call(path).objects().mapNotNull { runCatching { info(it) }.getOrNull() }
            .filter { FixtureIdentity.matches(q, it, zone = zone) }.singleOrNull()
    }

    override suspend fun lineups(f: FixtureInfo): SideLineups {
        var home: Lineup? = null
        var away: Lineup? = null
        for (team in call("fixtures/lineups?fixture=${f.sourceId}").objects()) {
            val players = team.optJSONArray("startXI").objects().mapNotNull { it.optJSONObject("player") }
            val grids = players.map { p -> p.text("grid").split(':').mapNotNull { it.toIntOrNull() } }
            val lineup = if (grids.all { it.size == 2 }) {
                lineupOf(
                    team.text("formation"),
                    players.mapIndexed { i, p -> Spot(grids[i][0], grids[i][1], p.number("number") ?: 0, p.text("name")) },
                )
            } else {
                byPosition(players.map { Triple(it.number("number") ?: 0, it.text("name"), it.text("pos")) })
            }
            if (team.getJSONObject("team").getLong("id").toString() == f.extra) home = lineup else away = lineup
        }
        return SideLineups(home, away, confirmed = true)
    }
}

/** ESPN's public (undocumented) soccer endpoints. No key. */
class EspnSource(
    private val http: LineupHttp,
    private val clock: () -> Long = System::currentTimeMillis,
) : LineupSource {
    override val id = "espn"
    override val label = "ESPN"

    private val base = "https://site.api.espn.com/apis/site/v2/sports/soccer/"
    private val slugs = listOf(
        "eng.1", "eng.fa", "eng.league_cup", "esp.1", "ita.1", "ger.1", "fra.1", "esp.copa_del_rey", "esp.super_cup",
        "eng.charity", "ita.coppa_italia", "ita.super_cup", "ger.dfb_pokal", "ger.super_cup",
        "fra.coupe_de_france", "fra.super_cup", "uefa.champions", "uefa.europa", "uefa.europa.conf", "fifa.world", "caf.nations", "uefa.euro",
    )
    private val compact = DateTimeFormatter.BASIC_ISO_DATE

    private fun info(slug: String, league: String, ev: JSONObject): FixtureInfo {
        val type = ev.getJSONObject("status").getJSONObject("type")
        val competitors = ev.getJSONArray("competitions").getJSONObject(0).getJSONArray("competitors").objects()
        val home = competitors.first { it.text("homeAway") == "home" }
        val away = competitors.first { it.text("homeAway") == "away" }
        val state = type.text("state")
        val name = type.text("name")
        val phase = when {
            "POSTPONED" in name -> "PST"
            "CANCEL" in name -> "CANC"
            "ABANDONED" in name -> "ABD"
            "SUSPENDED" in name -> "SUSP"
            "HALFTIME" in name -> "HT"
            state == "in" -> "LIVE"
            state == "post" -> "FT"
            else -> "NS"
        }
        val played = state != "pre"
        return FixtureInfo(
            sourceId = ev.getString("id"),
            home = home.getJSONObject("team").getString("displayName"),
            away = away.getJSONObject("team").getString("displayName"),
            homeAlt = home.getJSONObject("team").text("shortDisplayName"),
            awayAlt = away.getJSONObject("team").text("shortDisplayName"),
            // ESPN writes "2026-03-01T15:00Z" (no seconds), which OffsetDateTime accepts.
            startMs = millis(ev.getString("date")),
            league = league,
            phase = phase,
            homeScore = if (played) home.number("score") else null,
            awayScore = if (played) away.number("score") else null,
            extra = slug,
        )
    }

    override suspend fun locate(q: MatchQuery, knownId: String?): FixtureInfo? {
        val ownId = knownId ?: q.id.takeIf { it.startsWith("espn") }?.removePrefix("espn")
        val spans = spans(q)
        val wanted = FixtureIdentity.competition(q.league)
        var failure: Exception? = null
        for (slug in if (wanted != null) listOf(wanted) else slugs) {
            for (span in spans) {
                val events = try {
                    val board = JSONObject(http.get("$base$slug/scoreboard?dates=$span&limit=500", emptyMap()))
                    val league = board.optJSONArray("leagues")?.optJSONObject(0)?.text("name").orEmpty()
                    board.getJSONArray("events").objects().mapNotNull { runCatching { info(slug, league, it) }.getOrNull() }
                } catch (e: SourceHttpException) {
                    failure = e // one missing competition must not stop the others
                    continue
                }
                if (ownId != null) {
                    events.firstOrNull { it.sourceId == ownId && FixtureIdentity.matches(q, it, byOwnId = true) }?.let { return it }
                }
                events.filter { FixtureIdentity.matches(q, it) }.singleOrNull()?.let { return it }
            }
        }
        failure?.let { throw it }
        return null
    }

    /**
     * The months to ask for, newest first. ESPN answers HTTP 400 to date ranges, but accepts a single
     * day or a whole month (yyyyMM).
     */
    private fun spans(q: MatchQuery): List<String> {
        val season = q.season ?: return day(q).let { d ->
            listOf(d, d.minusDays(1), d.plusDays(1)).map(::month).distinct()
        }
        val first = LocalDate.of(season, 8, 1)
        val last = minOf(utcDate(clock()).plusDays(1), LocalDate.of(season + 1, 6, 30))
        return months(first, last)
    }

    private fun month(d: LocalDate): String = d.format(compact).take(6)

    private fun months(from: LocalDate, to: LocalDate): List<String> =
        generateSequence(to.withDayOfMonth(1)) { it.minusMonths(1) }
            .takeWhile { it >= from.withDayOfMonth(1) }
            .map(::month).toList()

    private fun place(abbreviation: String): Pair<Int, Int> {
        val base = abbreviation.substringBefore('-')
        val side = abbreviation.substringAfter('-', "")
        val row = when (base) {
            "G" -> 1
            "CD", "LB", "RB", "D", "SW", "LCB", "RCB", "CB" -> 2
            "DM", "LWB", "RWB" -> 3
            "AM" -> 5
            "F", "CF", "ST", "LW", "RW", "LF", "RF" -> 6
            else -> 4
        }
        val col = when {
            base.startsWith("L") -> 1
            base.startsWith("R") -> 5
            side == "L" -> 2
            side == "R" -> 4
            else -> 3
        }
        return row to col
    }

    /** Before the official elevens are out: each side's starters in its latest finished match. */
    suspend fun expected(q: MatchQuery): SideLineups {
        val today = utcDate(clock())
        val recentMonths = months(today.minusDays(45), today)
        val wanted = listOfNotNull(
            FixtureIdentity.competition(q.league), "eng.1", "esp.1", "ita.1", "ger.1", "fra.1", "uefa.champions",
        ).distinct()
        val played = wanted.flatMap { slug ->
            recentMonths.flatMap { span ->
                try {
                    JSONObject(http.get("$base$slug/scoreboard?dates=$span&limit=500", emptyMap()))
                        .getJSONArray("events").objects().mapNotNull { runCatching { info(slug, "", it) }.getOrNull() }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList<FixtureInfo>()
                }
            }
        }.filter { it.phase == "FT" }.sortedByDescending { it.startMs }

        suspend fun last(team: String): Lineup? {
            val game = played.firstOrNull {
                FixtureIdentity.sameTeam(team, it.home, it.homeAlt) || FixtureIdentity.sameTeam(team, it.away, it.awayAlt)
            } ?: return null
            return try {
                val both = lineups(game)
                if (FixtureIdentity.sameTeam(team, game.home, game.homeAlt)) both.home else both.away
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
        return SideLineups(last(q.home), last(q.away), confirmed = false)
    }

    override suspend fun lineups(f: FixtureInfo): SideLineups {
        val summary = JSONObject(http.get("$base${f.extra}/summary?event=${f.sourceId}", emptyMap()))
        var home: Lineup? = null
        var away: Lineup? = null
        for (roster in summary.optJSONArray("rosters").objects()) {
            val spots = roster.optJSONArray("roster").objects().filter { it.optBoolean("starter") }.map { p ->
                val (row, col) = place(p.optJSONObject("position")?.text("abbreviation").orEmpty())
                Spot(row, col, p.number("jersey") ?: 0, p.getJSONObject("athlete").getString("displayName"))
            }
            val lineup = lineupOf(roster.text("formation"), spots)
            when (roster.text("homeAway")) {
                "home" -> home = lineup
                "away" -> away = lineup
            }
        }
        return SideLineups(home, away, confirmed = true)
    }
}

/** sportapi.ai, the same integration as scripts/sportapi_lineups.py. */
class SportApiSource(private val key: () -> String, private val http: LineupHttp) : LineupSource {
    override val id = "sportapi"
    override val label = "SportAPI"
    override val configured get() = key().isNotBlank()

    private suspend fun call(path: String) =
        JSONObject(http.get("https://sportapi.ai/api/$path", mapOf("X-Api-Key" to key().trim())))

    override suspend fun locate(q: MatchQuery, knownId: String?): FixtureInfo? {
        if (q.season != null) return null // this provider can only be searched day by day
        // The provider's match calendar is kept in Central European time.
        val date = q.startMs?.let { Instant.ofEpochMilli(it).atZone(ZoneId.of("Europe/Paris")).toLocalDate().toString() } ?: q.date
        val found = call("fixtures/date/$date").getJSONArray("data").objects().mapNotNull { o ->
            runCatching {
                FixtureInfo(
                    sourceId = o.getString("id"),
                    home = o.text("home_team"),
                    away = o.text("away_team"),
                    homeAlt = o.text("home_short"),
                    awayAlt = o.text("away_short"),
                    startMs = millis(o.getString("kickoff_utc")),
                )
            }.getOrNull()
        }
        found.firstOrNull { it.sourceId == knownId && FixtureIdentity.matches(q, it, byOwnId = true) }?.let { return it }
        return found.filter { FixtureIdentity.matches(q, it) }.singleOrNull()
    }

    override suspend fun lineups(f: FixtureInfo): SideLineups {
        val answer = call("fixtures/${f.sourceId}/lineups")
        if (!answer.optBoolean("available")) return NO_LINEUPS
        val data = answer.optJSONObject("data") ?: return NO_LINEUPS
        // Never show a predicted eleven, whichever way the provider flags it.
        val flags = listOf(answer, data)
        if (flags.any { it.optBoolean("predicted") || (it.has("confirmed") && !it.optBoolean("confirmed")) }) return NO_LINEUPS
        fun side(name: String) = byPosition(
            data.optJSONObject(name)?.optJSONArray("starters").objects()
                .map { Triple(it.number("shirt") ?: 0, it.text("name"), it.text("position")) },
        )
        return SideLineups(side("home"), side("away"), confirmed = flags.any { it.optBoolean("confirmed") })
    }
}

/** football-data.org v4. Line-ups are only returned to plans that include them; otherwise the lists are empty. */
class FootballDataSource(private val key: () -> String, private val http: LineupHttp) : LineupSource {
    override val id = "footballdata"
    override val label = "football-data.org"
    override val configured get() = key().isNotBlank()

    private suspend fun call(path: String) = JSONObject(
        http.get(
            "https://api.football-data.org/v4/$path",
            mapOf("X-Auth-Token" to key().trim(), "X-Unfold-Lineups" to "true"),
        ),
    )

    private fun info(o: JSONObject): FixtureInfo {
        val home = o.getJSONObject("homeTeam")
        val away = o.getJSONObject("awayTeam")
        val score = o.optJSONObject("score")?.optJSONObject("fullTime")
        val phase = when (o.text("status")) {
            "IN_PLAY" -> "LIVE"
            "PAUSED" -> "HT"
            "FINISHED" -> "FT"
            "POSTPONED" -> "PST"
            "SUSPENDED" -> "SUSP"
            "CANCELLED" -> "CANC"
            "AWARDED" -> "AWD"
            else -> "NS"
        }
        return FixtureInfo(
            sourceId = o.getLong("id").toString(),
            home = home.text("name"),
            away = away.text("name"),
            homeAlt = home.text("shortName"),
            awayAlt = away.text("shortName"),
            startMs = millis(o.getString("utcDate")),
            league = o.optJSONObject("competition")?.text("name").orEmpty(),
            phase = phase,
            homeScore = score?.number("home"),
            awayScore = score?.number("away"),
        )
    }

    override suspend fun locate(q: MatchQuery, knownId: String?): FixtureInfo? {
        val path = if (q.season != null) {
            val code = when (FixtureIdentity.competition(q.league)) {
                "eng.1" -> "PL"
                "esp.1" -> "PD"
                else -> return null
            }
            "competitions/$code/matches?season=${q.season}"
        } else {
            val date = day(q)
            // dateTo is exclusive.
            "matches?dateFrom=${date.minusDays(1)}&dateTo=${date.plusDays(2)}"
        }
        val found = call(path)
            .getJSONArray("matches").objects().mapNotNull { runCatching { info(it) }.getOrNull() }
        found.firstOrNull { it.sourceId == knownId && FixtureIdentity.matches(q, it, byOwnId = true) }?.let { return it }
        return found.filter { FixtureIdentity.matches(q, it) }.singleOrNull()
    }

    override suspend fun lineups(f: FixtureInfo): SideLineups {
        val match = call("matches/${f.sourceId}")
        fun side(name: String): Lineup? {
            val team = match.optJSONObject(name) ?: return null
            val players = team.optJSONArray("lineup").objects()
                .map { Triple(it.number("shirtNumber") ?: 0, it.text("name"), it.text("position")) }
            return byPosition(players)?.let { l -> l.copy(formation = team.text("formation").ifEmpty { l.formation }) }
        }
        return SideLineups(side("homeTeam"), side("awayTeam"), confirmed = true)
    }
}

const val FEED_LABEL = "ANES TV"

/** The app's own published matches.json + lineups.json, filled by the GitHub workflow. */
class FeedSource(private val load: suspend () -> List<SimpleMatch>) : LineupSource {
    override val id = "feed"
    override val label = FEED_LABEL

    /** Line-ups of the entry found by [locate]; a new instance of this source is not needed per match. */
    private val found = java.util.concurrent.ConcurrentHashMap<String, Pair<Lineup?, Lineup?>>()

    override suspend fun locate(q: MatchQuery, knownId: String?): FixtureInfo? {
        val same = load().mapNotNull { m ->
            val info = FixtureInfo(m.id, m.homeTeam, m.awayTeam, m.startTimeMs, m.league, m.phase, m.homeScore, m.awayScore)
            if (FixtureIdentity.matches(q, info, byOwnId = m.id == q.id && m.startTimeMs == q.startMs)) m to info else null
        }
        // matches.json and lineups.json can each hold one side of the same fixture.
        val first = same.firstOrNull() ?: return null
        found[q.cacheKey] = same.firstNotNullOfOrNull { it.first.homeLineup } to same.firstNotNullOfOrNull { it.first.awayLineup }
        return first.second.copy(extra = q.cacheKey)
    }

    override suspend fun lineups(f: FixtureInfo): SideLineups {
        val (home, away) = found[f.extra] ?: return NO_LINEUPS
        return SideLineups(home, away, confirmed = false)
    }
}
