package com.anes.tv.matches

import android.content.Context
import com.anes.tv.data.Store
import com.anes.tv.data.buildHttpClient
import com.anes.tv.data.fetchText
import com.anes.tv.data.sha1
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Free schedule source, no API key. Replace it with your own matches.json raw link if you prefer.
 * Check the path on GitHub before shipping: the season folder changes each year.
 */
const val DEFAULT_MATCH_SOURCE =
    "https://raw.githubusercontent.com/missoumanes19-cpu/Iptv2/main/matches.json"

object MatchParser {
    private val utcOffset = Regex("UTC\\s*([+-])\\s*(\\d{1,2})(?::?(\\d{2}))?", RegexOption.IGNORE_CASE)
    private val clockFormat = DateTimeFormatter.ofPattern("H:mm")
    private val hourMinute = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * Accepts {"name": "...", "matches": [...]} (openfootball style) or a plain array.
     * Each match is parsed inside its own try/catch: one broken line is skipped, the rest is kept.
     */
    fun parse(body: String): List<SimpleMatch> {
        val root = try {
            JSONTokener(body.trimStart('\uFEFF', ' ', '\n', '\r', '\t')).nextValue()
        } catch (_: JSONException) {
            return emptyList()
        }
        if (root is JSONObject && root.has("response")) return parseApi(root.getJSONArray("response"))
        val (league, list) = when (root) {
            is JSONObject -> Pair(root.optString("name", root.optString("league")), root.optJSONArray("matches"))
            is JSONArray -> Pair("", root)
            else -> return emptyList()
        }
        if (list == null) return emptyList()

        val now = System.currentTimeMillis()
        val out = ArrayList<SimpleMatch>(list.length())
        for (i in 0 until list.length()) {
            try {
                val o = list.optJSONObject(i) ?: continue
                out.add(parseOne(o, league, now))
            } catch (_: Exception) {
                // A broken line must not stop the whole schedule.
            }
        }
        return out.sortedBy { it.startTimeMs }
    }

    /** API-Football competition ids shown in the app. */
    private val wantedLeagues = setOf(
        39, 45, 48, 528, // England: Premier League, FA Cup, League Cup, Community Shield
        140, 143, 556, // Spain: La Liga, Copa del Rey, Super Cup
        1, 6, 4, // World Cup, Africa Cup of Nations, Euro
        2, 3, 848, // Champions League, Europa League, Conference League
    )

    private fun parseApi(list: JSONArray): List<SimpleMatch> {
        val out = ArrayList<SimpleMatch>(list.length())
        for (i in 0 until list.length()) {
            try {
                val o = list.getJSONObject(i)
                if (o.getJSONObject("league").getInt("id") !in wantedLeagues) continue
                val f = o.getJSONObject("fixture")
                val st = f.getJSONObject("status")
                val teams = o.getJSONObject("teams")
                val goals = o.getJSONObject("goals")
                val start = f.getLong("timestamp") * 1000L
                val local = Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault())
                out.add(
                    SimpleMatch(
                        id = f.getLong("id").toString(),
                        league = o.getJSONObject("league").getString("name"),
                        homeTeam = teams.getJSONObject("home").getString("name"),
                        awayTeam = teams.getJSONObject("away").getString("name"),
                        date = local.toLocalDate().toString(),
                        time = local.format(hourMinute),
                        startTimeMs = start,
                        status = statusAt(start, System.currentTimeMillis()),
                        homeScore = if (goals.isNull("home")) null else goals.getInt("home"),
                        awayScore = if (goals.isNull("away")) null else goals.getInt("away"),
                        minute = if (st.isNull("elapsed")) null else st.getInt("elapsed"),
                        phase = st.optString("short"),
                        homeLogo = teams.getJSONObject("home").optString("logo"),
                        awayLogo = teams.getJSONObject("away").optString("logo"),
                    )
                )
            } catch (_: JSONException) {
                // Skip a broken entry.
            }
        }
        val now = System.currentTimeMillis()
        return out.map { it.copy(status = it.statusNow(now)) }.sortedBy { it.startTimeMs }
    }

    private fun recent(o: JSONObject, name: String): List<Recent> {
        val a = o.optJSONArray(name) ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            a.optJSONObject(i)?.let {
                Recent(it.optString("date"), it.optString("opponent"), it.optInt("scored"), it.optInt("conceded"))
            }
        }
    }

    private fun lineup(o: JSONObject, name: String): Lineup? {
        val l = o.optJSONObject(name) ?: return null
        val a = l.optJSONArray("players") ?: return null
        val players = (0 until a.length()).mapNotNull { i ->
            a.optJSONObject(i)?.let { Player(it.optInt("n"), it.optString("name"), it.optString("grid")) }
        }
        return if (players.isEmpty()) null else Lineup(l.optString("formation"), players)
    }

    private fun parseOne(o: JSONObject, defaultLeague: String, now: Long): SimpleMatch {
        val home = o.optString("homeTeam").ifEmpty { o.optString("team1") }.trim()
        val away = o.optString("awayTeam").ifEmpty { o.optString("team2") }.trim()
        require(home.isNotEmpty() && away.isNotEmpty()) { "missing team" }

        val league = o.optString("league").ifEmpty { defaultLeague }.ifEmpty { "—" }
        val startMs = startOf(o)
        val local = Instant.ofEpochMilli(startMs).atZone(ZoneId.systemDefault())
        val id = o.optString("id").ifEmpty { sha1("$league|$home|$away|$startMs").take(16) }

        val score = o.optString("score").split("-").map { it.trim().toIntOrNull() }
        val phase = when (o.optString("status")) {
            "LIVE" -> "LIVE"
            "FINISHED" -> "FT"
            "POSTPONED" -> "PST"
            "CANCELLED" -> "CANC"
            else -> ""
        }

        val parsed = SimpleMatch(
            id = id,
            league = league,
            homeTeam = home,
            awayTeam = away,
            date = local.toLocalDate().toString(),
            time = local.format(hourMinute),
            startTimeMs = startMs,
            status = statusAt(startMs, now),
            homeScore = score.getOrNull(0),
            awayScore = score.getOrNull(1),
            phase = phase,
            venue = o.optString("venue"),
            round = o.optString("round"),
            homeRecent = recent(o, "homeRecent"),
            awayRecent = recent(o, "awayRecent"),
            homeLineup = lineup(o, "homeLineup"),
            awayLineup = lineup(o, "awayLineup"),
            homeLogo = o.optString("homeLogo"),
            awayLogo = o.optString("awayLogo"),
        )
        return parsed.copy(status = parsed.statusNow(now))
    }

    /**
     * Converts date + time into epoch millis. A "UTC+2" style offset in `time` or `timezone` is used
     * when present; without one the time is treated as UTC. The result is shown in the device zone.
     */
    private fun startOf(o: JSONObject): Long {
        if (o.has("startTimeMs")) return o.getLong("startTimeMs")

        val date = LocalDate.parse(o.getString("date").trim())
        val rawTime = o.optString("time").ifEmpty { "00:00" }
        val zoneText = o.optString("timezone").ifEmpty { rawTime }
        val offsetSeconds = utcOffset.find(zoneText)?.let { m ->
            val sign = if (m.groupValues[1] == "-") -1 else 1
            val hours = m.groupValues[2].toInt()
            val minutes = m.groupValues[3].ifEmpty { "0" }.toInt()
            sign * (hours * 3600 + minutes * 60)
        } ?: 0

        val clock = rawTime.replace(utcOffset, "").trim().ifEmpty { "00:00" }
        val time = LocalTime.parse(clock, clockFormat)
        return date.atTime(time).toEpochSecond(ZoneOffset.ofTotalSeconds(offsetSeconds)) * 1000L
    }
}

/** Downloads the schedule and keeps the last good copy on the device for offline use. */
class MatchRepository(context: Context, private val store: Store) {
    private val cacheFile = File(context.filesDir, "matches_cache.json")
    private val client by lazy { buildHttpClient(store) }

    /** The last successful schedule saved on the device. Empty when nothing was saved yet. */
    fun cached(): List<SimpleMatch> {
        if (!cacheFile.exists()) return emptyList()
        return try {
            MatchParser.parse(cacheFile.readText())
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Downloads the schedule. Throws when the server is unreachable or the file has no usable match. */
    suspend fun refresh(url: String = DEFAULT_MATCH_SOURCE): List<SimpleMatch> {
        val parsedUrl = url.toHttpUrlOrNull() ?: throw IllegalArgumentException("invalid url")
        // An empty list is valid here: a day without matches in the chosen competitions.
        val body = client.fetchText(parsedUrl)
        val list = MatchParser.parse(body)
        cacheFile.writeText(body)
        return list
    }

    /** Line-ups of past and current matches, kept by the updater for replays. */
    suspend fun lineupArchive(): List<SimpleMatch> {
        val file = File(cacheFile.parentFile, "lineups_archive.json")
        val url = DEFAULT_MATCH_SOURCE.replace("matches.json", "lineups.json").toHttpUrlOrNull()
        return try {
            val body = client.fetchText(url!!)
            MatchParser.parse(body).also { file.writeText(body) }
        } catch (_: Exception) {
            runCatching { MatchParser.parse(file.readText()) }.getOrDefault(emptyList())
        }
    }

    /** Imports a JSON file picked from the phone. */
    fun importText(body: String): List<SimpleMatch> = saveIfValid(body)

    private fun saveIfValid(body: String): List<SimpleMatch> {
        val list = MatchParser.parse(body)
        require(list.isNotEmpty()) { "no matches found" }
        cacheFile.writeText(body)
        return list
    }
}
