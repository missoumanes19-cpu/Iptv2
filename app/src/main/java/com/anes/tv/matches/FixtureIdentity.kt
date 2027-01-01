package com.anes.tv.matches

import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** The match the viewer asked about. [startMs] is null when only a date is known (channel title). */
data class MatchQuery(
    val id: String,
    val home: String,
    val away: String,
    val date: String,
    val startMs: Long?,
    val league: String = "",
    /** Starting year of a league season. Set instead of a date: home v away happens once per season. */
    val season: Int? = null,
) {
    val cacheKey: String get() = "$id|${FixtureIdentity.team(home)}|${FixtureIdentity.team(away)}|$date"
}

fun SimpleMatch.toQuery() = MatchQuery(id, homeTeam, awayTeam, date, startTimeMs, league)

/** One fixture as a single source describes it right now. */
data class FixtureInfo(
    val sourceId: String,
    val home: String,
    val away: String,
    val startMs: Long,
    val league: String = "",
    /** API-Football style short status (NS, 1H, FT, PST...). Empty when the source does not say. */
    val phase: String = "",
    val homeScore: Int? = null,
    val awayScore: Int? = null,
    val minute: Int? = null,
    /** Other spellings the same source gives for each side. */
    val homeAlt: String = "",
    val awayAlt: String = "",
    /** Source-specific context needed to ask for line-ups (ESPN league slug, home team id). */
    val extra: String = "",
)

/** Decides whether two providers talk about the same fixture. Deliberately strict: no substring matching. */
object FixtureIdentity {
    /** Largest kick-off difference accepted between two providers. */
    const val KICKOFF_TOLERANCE_MS = 3L * 3_600_000L

    private val marks = Regex("\\p{M}+")
    private val separators = Regex("[^\\p{L}\\p{N}]+")
    private val noise = setOf("fc", "cf", "afc", "sc", "ac", "cd", "ud", "rc", "rcd", "club", "de", "and")
    private val years = Regex("\\b(19|20)\\d{2}([/-]\\d{2,4})?\\b")

    private fun plain(value: String): String {
        val text = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(marks, "")
        return text.split(separators).filter { it.isNotEmpty() && it !in noise }.joinToString(" ")
    }

    private val teamAliases: Map<String, String> = listOf(
        listOf("wolverhampton wanderers", "wolves"), listOf("tottenham hotspur", "tottenham", "spurs"),
        listOf("brighton hove albion", "brighton"), listOf("west ham united", "west ham"),
        listOf("newcastle united", "newcastle"), listOf("leeds united", "leeds"),
        listOf("nottingham forest", "nott m forest"), listOf("manchester city", "man city"),
        listOf("manchester united", "man united", "man utd"), listOf("paris saint germain", "paris sg", "psg"),
        listOf("inter", "internazionale", "inter milan", "internazionale milano"),
        listOf("bayern munich", "bayern munchen", "bayern"), listOf("atletico madrid", "atletico"),
        listOf("athletic", "athletic bilbao"), listOf("real betis", "betis", "real betis balompie"),
        listOf("real sociedad", "real sociedad futbol"), listOf("celta vigo", "celta"),
        listOf("alaves", "deportivo alaves"), listOf("sporting cp", "sporting lisbon"),
        listOf("ivory coast", "cote d ivoire"), listOf("czech republic", "czechia"),
        listOf("united states", "usa"), listOf("south korea", "korea republic"),
        listOf("dr congo", "congo dr"), listOf("cape verde", "cabo verde", "cape verde islands"),
    ).flatMap { group -> group.map { plain(it) to plain(group.first()) } }.toMap()

    fun team(name: String): String = plain(name).let { teamAliases[it] ?: it }

    fun sameTeam(wanted: String, vararg offered: String): Boolean {
        val key = team(wanted)
        return key.isNotEmpty() && offered.any { it.isNotBlank() && team(it) == key }
    }

    private val competitions: Map<String, String> = mapOf(
        "eng.1" to listOf("premier league", "english premier league", "الدوري الإنجليزي"),
        "eng.fa" to listOf("fa cup", "english fa cup"),
        "eng.league_cup" to listOf("league cup", "efl cup", "carabao cup", "english carabao cup", "english league cup"),
        "esp.1" to listOf("la liga", "laliga", "spanish laliga", "primera division", "الدوري الإسباني"),
        "esp.copa_del_rey" to listOf("copa del rey", "spanish copa del rey"),
        "esp.super_cup" to listOf("spanish supercopa", "supercopa de espana"),
        "ita.1" to listOf("serie a", "italian serie a"),
        "ger.1" to listOf("bundesliga", "german bundesliga"),
        "fra.1" to listOf("ligue 1", "french ligue 1"),
        "eng.charity" to listOf("community shield", "english fa community shield"),
        "ita.coppa_italia" to listOf("coppa italia"),
        "ita.super_cup" to listOf("supercoppa italiana", "italian supercoppa"),
        "ger.dfb_pokal" to listOf("dfb pokal", "german cup"),
        "ger.super_cup" to listOf("german supercup"),
        "fra.coupe_de_france" to listOf("coupe de france"),
        "fra.super_cup" to listOf("trophee des champions", "french trophee des champions"),
        "uefa.champions" to listOf("uefa champions league", "champions league", "دوري أبطال أوروبا"),
        "uefa.europa" to listOf("uefa europa league", "europa league"),
        "uefa.europa.conf" to listOf("uefa europa conference league", "uefa conference league", "europa conference league"),
        "fifa.world" to listOf("world cup", "fifa world cup", "كأس العالم"),
        "caf.nations" to listOf("africa cup of nations", "caf africa cup of nations"),
        "uefa.euro" to listOf("euro championship", "uefa european championship", "uefa euro", "كأس أمم أوروبا"),
    ).flatMap { (slug, names) -> names.map { plain(it) to slug } }.toMap()

    /** ESPN slug of a competition, or null when the name is not one we know. */
    fun competition(name: String): String? = competitions[plain(name.replace(years, " "))]

    /**
     * [byOwnId] means the fixture was fetched with the id this same provider issued, so a changed
     * kick-off (a rescheduled match) is accepted. Teams and competition are always verified.
     */
    fun matches(q: MatchQuery, f: FixtureInfo, byOwnId: Boolean = false, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (!sameTeam(q.home, f.home, f.homeAlt) || !sameTeam(q.away, f.away, f.awayAlt)) return false
        val wanted = competition(q.league)
        val offered = competition(f.league)
        if (wanted != null && offered != null && wanted != offered) return false
        if (q.season != null) {
            // Without a date the competition must be confirmed, and the kick-off must fall in that season.
            if (wanted == null || offered != wanted) return false
            val played = Instant.ofEpochMilli(f.startMs).atZone(zone).toLocalDate()
            return played >= LocalDate.of(q.season, 7, 1) && played < LocalDate.of(q.season + 1, 7, 1)
        }
        if (byOwnId) return true
        val start = q.startMs
            ?: return Instant.ofEpochMilli(f.startMs).atZone(zone).toLocalDate().toString() == q.date
        return kotlin.math.abs(f.startMs - start) <= KICKOFF_TOLERANCE_MS
    }
}

/** Reads "Team A vs Team B 2026-03-01" from a channel or programme title, for fixtures outside the feed. */
object TitleQuery {
    private val versus = Regex("\\s+(?:vs\\.?|v|×|ضد)\\s+", RegexOption.IGNORE_CASE)
    private val segments = Regex("[|:\\[\\]()•,]+|\\s[-–]\\s")
    private val isoDate = Regex("\\b(20\\d{2})[-/.](\\d{1,2})[-/.](\\d{1,2})\\b")
    private val dayFirst = Regex("\\b(\\d{1,2})[-/.](\\d{1,2})[-/.](20\\d{2})\\b")

    private val seasonYears = Regex("\\b(20\\d{2})\\s*[/-]\\s*(?:20)?(\\d{2})\\b")

    /** Competitions where an ordered pair of teams meets exactly once a season. */
    private val onceASeason = setOf("eng.1", "esp.1")

    fun parse(title: String): MatchQuery? {
        val parts = title.split(segments)
        val part = parts.firstOrNull { versus.containsMatchIn(it) } ?: return null
        val teams = part.replace(isoDate, " ").replace(dayFirst, " ").split(versus).map { it.trim() }
        if (teams.size != 2 || teams.any { it.length < 3 }) return null

        val iso = isoDate.find(title)
        val numbers = iso?.destructured?.toList() ?: dayFirst.find(title)?.destructured?.toList()?.reversed()
        if (numbers != null) {
            val (y, m, d) = numbers.map { it.toInt() }
            if (m !in 1..12 || d !in 1..31) return null
            return MatchQuery("", teams[0], teams[1], "%04d-%02d-%02d".format(Locale.ROOT, y, m, d), null)
        }

        // No date: a guide title such as "A vs B - English Premier League 2026/2027" still names one fixture.
        val league = parts.map { it.trim() }.firstOrNull { FixtureIdentity.competition(it) in onceASeason } ?: return null
        val years = seasonYears.find(title) ?: return null
        val first = years.groupValues[1].toInt()
        if (years.groupValues[2].toInt() != (first + 1) % 100) return null
        return MatchQuery("", teams[0], teams[1], "season-$first", null, league, first)
    }
}
