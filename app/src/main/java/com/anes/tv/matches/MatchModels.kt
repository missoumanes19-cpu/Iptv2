package com.anes.tv.matches

enum class MatchStatus { UPCOMING, LIVE, FINISHED }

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

fun SimpleMatch.statusNow(nowMs: Long): MatchStatus = statusAt(startTimeMs, nowMs)

/** "HH:MM:SS" for the time left before kick-off. */
fun formatCountdown(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val h = total / 3600L
    val m = (total % 3600L) / 60L
    val s = total % 60L
    return "%02d:%02d:%02d".format(java.util.Locale.US, h, m, s)
}
