package com.anes.tv.matches

enum class MatchStatus { UPCOMING, LIVE, FINISHED, POSTPONED, CANCELLED }

data class SimpleMatch(
    val id: String,
    val league: String,
    val homeTeam: String,
    val awayTeam: String,
    /** yyyy-MM-dd in the device's time zone */
    val date: String,
    /** HH:mm in the device's time zone */
    val time: String,
    val startTimeMs: Long,
    val status: MatchStatus,
    val homeScore: Int? = null,
    val awayScore: Int? = null,
    /** Minutes played, as last reported by the server */
    val minute: Int? = null,
    /** API-Football short status (1H, HT, FT...). Empty for plain schedule files. */
    val phase: String = "",
    val homeLogo: String = "",
    val awayLogo: String = "",
    val venue: String = "",
    val round: String = "",
    val homeRecent: List<Recent> = emptyList(),
    val awayRecent: List<Recent> = emptyList(),
    val homeLineup: Lineup? = null,
    val awayLineup: Lineup? = null,
)

/** A match is "live" for this long after kick-off (play, stoppage and half-time). */
const val MATCH_LIVE_WINDOW_MS = 110L * 60_000L

/** The bell rings this long before kick-off. */
const val REMINDER_LEAD_MS = 15L * 60_000L

fun statusAt(startMs: Long, nowMs: Long): MatchStatus = when {
    nowMs < startMs -> MatchStatus.UPCOMING
    nowMs < startMs + MATCH_LIVE_WINDOW_MS -> MatchStatus.LIVE
    else -> MatchStatus.FINISHED
}

val FINISHED_PHASES = setOf("FT", "AET", "PEN", "CANC", "ABD", "AWD", "WO")
private val LIVE_PHASES = setOf("1H", "HT", "2H", "ET", "BT", "P", "LIVE", "INT", "SUSP")

fun SimpleMatch.statusNow(nowMs: Long): MatchStatus = when (phase) {
    "PST" -> MatchStatus.POSTPONED
    "CANC", "ABD" -> MatchStatus.CANCELLED
    in FINISHED_PHASES -> MatchStatus.FINISHED
    in LIVE_PHASES -> MatchStatus.LIVE
    else -> statusAt(startTimeMs, nowMs)
}

/** "HH:MM:SS" for the time left before kick-off. */
fun formatCountdown(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val h = total / 3600L
    val m = (total % 3600L) / 60L
    val s = total % 60L
    return "%02d:%02d:%02d".format(java.util.Locale.US, h, m, s)
}

/** A finished match seen earlier by the updater, from one team's side. */
data class Recent(val date: String, val opponent: String, val scored: Int, val conceded: Int)

data class Player(val number: Int, val name: String, val grid: String)
data class Lineup(val formation: String, val players: List<Player>)
