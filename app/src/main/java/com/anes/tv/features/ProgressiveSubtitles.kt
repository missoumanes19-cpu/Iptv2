package com.anes.tv.features

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** One subtitle line with its timing. [text] is already cleaned (no tags, a single line). */
data class SubCue(val startMs: Long, val endMs: Long, val text: String)

object SrtCues {
    private val timing = Regex("""(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})""")

    private fun ms(h: String, m: String, s: String, f: String): Long =
        ((h.toLong() * 60 + m.toLong()) * 60 + s.toLong()) * 1000 + f.padEnd(3, '0').toLong()

    /** Parses SRT text (VTT is converted to SRT before it gets here). ASS files give an empty list. */
    fun parse(srt: String): List<SubCue> =
        srt.replace("\r\n", "\n").replace('\r', '\n').removePrefix("\uFEFF").trim()
            .split(Regex("""\n\s*\n"""))
            .mapNotNull { block ->
                val lines = block.lines()
                val at = lines.indexOfFirst { it.contains("-->") }
                if (at < 0) return@mapNotNull null
                val m = timing.find(lines[at]) ?: return@mapNotNull null
                val g = m.groupValues
                val text = SubtitleTranslator.clean(lines.drop(at + 1).joinToString(" "))
                if (text.isEmpty()) null else SubCue(ms(g[1], g[2], g[3], g[4]), ms(g[5], g[6], g[7], g[8]), text)
            }
            .sortedBy { it.startMs }

    /** The line to show at [pos], or null between lines. [cues] must be sorted by start time. */
    fun at(cues: List<SubCue>, pos: Long): SubCue? {
        var lo = 0
        var hi = cues.size - 1
        var idx = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (cues[mid].startMs <= pos) { idx = mid; lo = mid + 1 } else hi = mid - 1
        }
        var i = idx
        var checked = 0
        while (i >= 0 && checked < 4) {
            if (pos < cues[i].endMs) return cues[i]
            i--
            checked++
        }
        return null
    }
}

/** Translated lines kept on disk per target language, so a line is never translated twice. */
class TranslationCache(context: Context, target: String) {
    companion object {
        private const val MAX = 20_000
        private const val KEEP = 15_000
        private val instances = ConcurrentHashMap<String, TranslationCache>()

        /** One shared cache per language, so the player and the CC AI button see each other's lines at once. */
        fun of(context: Context, target: String): TranslationCache =
            instances.getOrPut(target) { TranslationCache(context.applicationContext, target) }
    }

    private val file = File(File(context.filesDir, "anes_tr_cache").apply { mkdirs() }, "$target.json")
    private val map = ConcurrentHashMap<String, String>()
    @Volatile private var loaded = false
    @Volatile private var dirty = 0

    /** Reads the file once. Call it from a background thread. */
    @Synchronized
    fun ensureLoaded() {
        if (loaded) return
        runCatching {
            if (file.exists()) {
                val o = JSONObject(file.readText())
                for (k in o.keys()) map.putIfAbsent(k, o.getString(k))
            }
        }
        loaded = true
    }

    fun get(key: String): String? = map[key]

    fun put(key: String, value: String) {
        map[key] = value
        dirty++
    }

    @Synchronized
    fun flush() {
        if (dirty == 0 || !loaded) return
        runCatching {
            if (map.size > MAX) map.keys.take(map.size - KEEP).forEach { map.remove(it) }
            val o = JSONObject()
            for ((k, v) in map) o.put(k, v)
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(o.toString())
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
            dirty = 0
        }
    }
}

/**
 * Translates a whole subtitle file progressively: [prime] handles the first minute before playback,
 * then [startBackground] keeps going from the current playback position until every line is done.
 */
class ProgressiveTranslator(
    private val cues: List<SubCue>,
    private val cache: TranslationCache,
    private val translator: SubtitleTranslator,
    private val target: String,
) {
    private companion object {
        const val BATCH_LINES = 25
        const val BATCH_CHARS = 1200
        const val MAX_LINE = 1000
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var stopPrime = false

    /** The translation of [text] if it is ready yet. Safe to call from the main thread. */
    fun translated(text: String): String? = cache.get(text)

    /** Translates the lines starting at [fromMs] for up to [timeoutMs]. Returns when done or timed out. */
    suspend fun prime(fromMs: Long, windowMs: Long = 60_000L, timeoutMs: Long = 10_000L) {
        stopPrime = false
        val job = scope.async {
            cache.ensureLoaded()
            while (isActive && !stopPrime) {
                val batch = nextBatch(fromMs, fromMs + windowMs, wrap = false)
                if (batch.isEmpty() || !translateBatch(batch)) break
            }
            cache.flush()
        }
        withTimeoutOrNull(timeoutMs) { job.await() }
        stopPrime = true
    }

    /** Keeps translating from wherever playback is now (it follows seeks) until nothing is left. */
    fun startBackground(positionMs: () -> Long, onProblem: () -> Unit) {
        scope.launch {
            cache.ensureLoaded()
            var fails = 0
            var rounds = 0
            while (isActive) {
                val batch = nextBatch(positionMs(), Long.MAX_VALUE, wrap = true)
                if (batch.isEmpty()) break
                if (translateBatch(batch)) {
                    fails = 0
                    if (++rounds % 4 == 0) cache.flush()
                } else {
                    fails++
                    if (fails == 3) onProblem()
                    if (fails >= 8) break
                    delay(2_000L * fails)
                }
            }
            cache.flush()
        }
    }

    /**
     * Translates every line from the start of the file, reporting progress from 0 to 1.
     * Returns true when all lines have a translation, false if translation kept failing.
     */
    suspend fun translateAll(onProgress: (Float) -> Unit): Boolean = withContext(Dispatchers.IO) {
        cache.ensureLoaded()
        val all = cues.map { it.text }.filter { it.length <= MAX_LINE }.toSet()
        if (all.isEmpty()) return@withContext true
        var fails = 0
        var rounds = 0
        while (true) {
            ensureActive()
            val done = all.count { cache.get(it) != null }
            onProgress(done.toFloat() / all.size)
            if (done >= all.size) break
            val batch = nextBatch(0L, Long.MAX_VALUE, wrap = false)
            if (batch.isEmpty()) break
            if (translateBatch(batch)) {
                fails = 0
                if (++rounds % 4 == 0) cache.flush()
            } else {
                if (++fails >= 4) {
                    cache.flush()
                    return@withContext false
                }
                delay(1_500L * fails)
            }
        }
        cache.flush()
        true
    }

    fun close() {
        scope.cancel()
        Thread { cache.flush() }.start()
    }

    /** Next group of untranslated lines at or after [fromMs] (wrapping to the start when [wrap]). */
    private fun nextBatch(fromMs: Long, untilMs: Long, wrap: Boolean): List<String> {
        val n = cues.size
        if (n == 0) return emptyList()
        var start = cues.indexOfFirst { it.endMs >= fromMs }
        if (start < 0) {
            if (!wrap) return emptyList()
            start = 0
        }
        val out = ArrayList<String>()
        var length = 0
        for (k in 0 until n) {
            val i = start + k
            if (i >= n && !wrap) break
            val cue = cues[i % n]
            if (!wrap && cue.startMs > untilMs) break
            val text = cue.text
            if (text.length > MAX_LINE || cache.get(text) != null || text in out) continue
            if (out.isNotEmpty() && (out.size >= BATCH_LINES || length + text.length + 1 > BATCH_CHARS)) break
            out.add(text)
            length += text.length + 1
        }
        return out
    }

    /** True if at least one line of the batch was translated and stored. */
    private fun translateBatch(lines: List<String>): Boolean {
        val whole = if (lines.size > 1) runCatching { translator.batch(lines, target) }.getOrNull() else null
        var ok = 0
        var failures = 0
        for ((i, line) in lines.withIndex()) {
            val t = whole?.get(i) ?: runCatching { translator.translate(line, "auto", target) }.getOrNull()
            if (t != null && t.isNotBlank()) {
                cache.put(line, t)
                ok++
            } else if (++failures >= 2 && ok == 0) {
                break // offline or quota used up: do not wait for every remaining line to time out
            }
        }
        return ok > 0
    }
}
