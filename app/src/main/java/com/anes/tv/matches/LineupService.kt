package com.anes.tv.matches

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

enum class NoLineupReason { NOT_FOUND, NOT_PUBLISHED, TOO_EARLY, POSTPONED, CANCELLED, OFFLINE, SOURCES_FAILED }

enum class AttemptOutcome { NO_KEY, NOT_FOUND, EMPTY, FOUND, NETWORK, ERROR }

data class Attempt(val source: String, val outcome: AttemptOutcome)

data class LineupResult(
    val home: Lineup? = null,
    val away: Lineup? = null,
    val sources: List<String> = emptyList(),
    val confirmed: Boolean = false,
    /** Freshest status, score and kick-off a source reported. */
    val fixture: FixtureInfo? = null,
    val checkedAtMs: Long = 0L,
    val fromCache: Boolean = false,
    val reason: NoLineupReason? = null,
    val attempts: List<Attempt> = emptyList(),
) {
    val hasLineup: Boolean get() = home != null || away != null
    val complete: Boolean get() = home != null && away != null
}

/**
 * Tries every source in order until both verified elevens are known. Only real line-ups are cached;
 * an empty or failed answer is never stored.
 */
class LineupService(
    private val sources: List<LineupSource>,
    private val cacheFile: File?,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val lock = Mutex()

    /** Recent "nothing yet" answers, in memory only, so repeated presses do not burn API quota. */
    private val misses = HashMap<String, LineupResult>()

    suspend fun find(q: MatchQuery, force: Boolean = false): LineupResult = lock.withLock {
        val now = clock()
        if (!force) misses[q.cacheKey]?.let { if (now - it.checkedAtMs < MISS_TTL_MS) return@withLock it }
        val cache = readCache()
        val entry = cache.optJSONObject(q.cacheKey)
        val cached = entry?.let { runCatching { decode(it) }.getOrNull() }
        if (!force && cached != null && now - cached.checkedAtMs < ttl(cached, now)) return@withLock cached

        val ids = entry?.optJSONObject("ids") ?: JSONObject()
        val attempts = ArrayList<Attempt>()
        val used = ArrayList<String>()
        var fixture: FixtureInfo? = null
        var home: Lineup? = null
        var away: Lineup? = null
        var confirmed = true
        var tooEarly = false

        for (source in sources) {
            if (home != null && away != null) break
            if (!source.configured) {
                attempts += Attempt(source.label, AttemptOutcome.NO_KEY)
                continue
            }
            val outcome = try {
                val found = source.locate(q, ids.optString(source.id).ifEmpty { null })
                if (found == null) {
                    AttemptOutcome.NOT_FOUND
                } else {
                    ids.put(source.id, found.sourceId)
                    if (fixture == null || (fixture.phase.isEmpty() && found.phase.isNotEmpty())) fixture = found
                    val phase = fixture?.phase.orEmpty()
                    if (phase in NOT_PLAYED) {
                        AttemptOutcome.EMPTY
                    } else if (found.startMs - now > EARLIEST_LINEUP_MS) {
                        tooEarly = true
                        AttemptOutcome.EMPTY
                    } else {
                        val sides = source.lineups(found)
                        // An unconfirmed eleven before kick-off could be a prediction.
                        val usable = sides.confirmed || now >= found.startMs
                        val newHome = sides.home?.takeIf { usable && home == null && valid(it) }
                        val newAway = sides.away?.takeIf { usable && away == null && valid(it) }
                        if (newHome != null || newAway != null) {
                            home = home ?: newHome
                            away = away ?: newAway
                            confirmed = confirmed && sides.confirmed
                            used += source.label
                            AttemptOutcome.FOUND
                        } else {
                            AttemptOutcome.EMPTY
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SourceHttpException) {
                AttemptOutcome.ERROR
            } catch (e: IOException) {
                AttemptOutcome.NETWORK
            } catch (e: Exception) {
                AttemptOutcome.ERROR
            }
            attempts += Attempt(source.label, outcome)
        }

        val phase = fixture?.phase.orEmpty()
        val tried = attempts.filter { it.outcome != AttemptOutcome.NO_KEY }
        val result = LineupResult(
            home = home,
            away = away,
            sources = used,
            confirmed = used.isNotEmpty() && confirmed,
            fixture = fixture,
            checkedAtMs = now,
            attempts = attempts,
            reason = when {
                home != null || away != null -> null
                phase == "PST" -> NoLineupReason.POSTPONED
                phase == "CANC" || phase == "ABD" -> NoLineupReason.CANCELLED
                tooEarly -> NoLineupReason.TOO_EARLY
                // The feed can still answer from its copy on the device, so it does not prove we are online.
                tried.any { it.outcome == AttemptOutcome.NETWORK } && tried.all {
                    it.outcome == AttemptOutcome.NETWORK ||
                        (it.source == FEED_LABEL && it.outcome == AttemptOutcome.NOT_FOUND)
                } -> NoLineupReason.OFFLINE
                tried.any { it.outcome == AttemptOutcome.EMPTY } -> NoLineupReason.NOT_PUBLISHED
                tried.any { it.outcome == AttemptOutcome.ERROR || it.outcome == AttemptOutcome.NETWORK } ->
                    NoLineupReason.SOURCES_FAILED
                else -> NoLineupReason.NOT_FOUND
            },
        )
        val changed = phase in NOT_PLAYED || (fixture != null && cached?.fixture != null && kotlin.math.abs(fixture.startMs - cached.fixture.startMs) > FixtureIdentity.KICKOFF_TOLERANCE_MS)
        when {
            // Keep the better copy: a verified line-up of this same fixture beats a worse new answer.
            !changed && cached != null && score(cached) > score(result) ->
                return@withLock cached.copy(fixture = fixture ?: cached.fixture, attempts = attempts)
            result.hasLineup -> write(cache, q.cacheKey, encode(result).put("ids", ids))
            changed && cached != null -> write(cache, q.cacheKey, null)
            // Remember which id each provider uses, without storing an empty line-up.
            cached == null && ids.length() > 0 -> write(cache, q.cacheKey, JSONObject().put("at", now).put("ids", ids))
        }
        if (result.hasLineup || result.reason == NoLineupReason.OFFLINE) misses.remove(q.cacheKey) else misses[q.cacheKey] = result
        result
    }

    private fun score(r: LineupResult) = (if (r.home != null) 1 else 0) + (if (r.away != null) 1 else 0)

    private fun valid(l: Lineup) = l.players.size == 11 &&
        l.players.all { it.name.isNotBlank() } &&
        l.players.map { it.number to it.name }.distinct().size == 11

    private fun ttl(r: LineupResult, now: Long): Long {
        val f = r.fixture
        val finished = f != null && (f.phase in FINISHED_PHASES || now - f.startMs > 3 * 3_600_000L)
        return when {
            r.complete && finished -> 7L * 24 * 3_600_000L
            finished -> 30 * 60_000L
            else -> 2 * 60_000L
        }
    }

    private fun readCache(): JSONObject =
        runCatching { JSONObject(cacheFile!!.readText()) }.getOrElse { memory }

    private var memory = JSONObject()

    private fun write(cache: JSONObject, key: String, value: JSONObject?) {
        if (value == null) cache.remove(key) else cache.put(key, value)
        while (cache.length() > MAX_ENTRIES) {
            val oldest = cache.keys().asSequence().minByOrNull { cache.getJSONObject(it).optLong("at") } ?: break
            cache.remove(oldest)
        }
        memory = cache
        runCatching { cacheFile?.writeText(cache.toString()) }
    }

    private fun encode(lineup: Lineup?): JSONObject? = lineup?.let { l ->
        JSONObject().put("f", l.formation).put(
            "p",
            JSONArray(l.players.map { JSONObject().put("n", it.number).put("name", it.name).put("grid", it.grid) }),
        )
    }

    private fun decodeLineup(o: JSONObject?): Lineup? = o?.let {
        val a = it.getJSONArray("p")
        Lineup(it.optString("f"), (0 until a.length()).map { i ->
            val p = a.getJSONObject(i)
            Player(p.getInt("n"), p.getString("name"), p.getString("grid"))
        })
    }

    private fun encode(r: LineupResult): JSONObject {
        val o = JSONObject().put("at", r.checkedAtMs).put("confirmed", r.confirmed).put("sources", JSONArray(r.sources))
        encode(r.home)?.let { o.put("home", it) }
        encode(r.away)?.let { o.put("away", it) }
        r.fixture?.let { f ->
            val j = JSONObject().put("id", f.sourceId).put("home", f.home).put("away", f.away)
                .put("start", f.startMs).put("league", f.league).put("phase", f.phase)
            f.homeScore?.let { j.put("hs", it) }
            f.awayScore?.let { j.put("as", it) }
            f.minute?.let { j.put("min", it) }
            o.put("fixture", j)
        }
        return o
    }

    private fun decode(o: JSONObject): LineupResult {
        val names = o.getJSONArray("sources")
        val f = o.optJSONObject("fixture")
        return LineupResult(
            home = decodeLineup(o.optJSONObject("home")),
            away = decodeLineup(o.optJSONObject("away")),
            sources = (0 until names.length()).map { names.getString(it) },
            confirmed = o.getBoolean("confirmed"),
            checkedAtMs = o.getLong("at"),
            fromCache = true,
            fixture = f?.let {
                FixtureInfo(
                    it.getString("id"), it.getString("home"), it.getString("away"), it.getLong("start"),
                    it.optString("league"), it.optString("phase"),
                    if (it.has("hs")) it.getInt("hs") else null,
                    if (it.has("as")) it.getInt("as") else null,
                    if (it.has("min")) it.getInt("min") else null,
                )
            },
        )
    }

    private companion object {
        /** Official elevens appear about an hour before kick-off. */
        const val EARLIEST_LINEUP_MS = 100L * 60_000L
        const val MAX_ENTRIES = 100
        const val MISS_TTL_MS = 60_000L
        val NOT_PLAYED = setOf("PST", "CANC", "ABD")
    }
}
