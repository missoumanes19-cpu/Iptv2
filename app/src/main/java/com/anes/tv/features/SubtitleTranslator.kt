package com.anes.tv.features

import android.content.Context
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Google Translate (public web endpoint, unofficial). Mirrors the Flutter SubtitleTranslator:
 * batches, parallel workers, per-line fallback, and a persistent cache per target language.
 * Subtitle text is sent online.
 */
class SubtitleTranslator private constructor(val target: String, private val file: File?) {

    class BatchResult(val map: Map<String, String>, val failed: Int, val unique: Int)

    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
    private val cache: MutableMap<String, String> = synchronized(LOCK) { CACHES.getOrPut(target) { load(file) } }

    companion object {
        private const val MAX_CACHE = 5000
        private const val KEEP_CACHE = 3000
        private const val SAVE_EVERY = 15
        private const val WORKERS = 4
        private const val MAX_LINES = 25
        private const val MAX_CHARS = 1200
        private const val UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"
        private val LOCK = Any()
        private val CACHES = HashMap<String, MutableMap<String, String>>()
        private val DIRTY = HashMap<String, Int>()

        fun forTarget(context: Context, target: String): SubtitleTranslator =
            SubtitleTranslator(target, File(context.filesDir, "sub_tr_$target.json"))

        /** Removes HTML/ASS tags and joins multi-line text into one line. */
        fun clean(s: String): String = s
            .replace(Regex("<[^>]*>|\\{[^}]*\\}"), "")
            .replace(Regex("\\s*\\n\\s*"), " ")
            .trim()

        private fun load(file: File?): MutableMap<String, String> {
            val map = LinkedHashMap<String, String>()
            try {
                if (file != null && file.exists()) {
                    val obj = JSONObject(file.readText())
                    obj.keys().forEach { k -> map[k] = obj.optString(k) }
                }
            } catch (_: Exception) {
            }
            return map
        }
    }

    fun flush() {
        synchronized(LOCK) {
            if ((DIRTY[target] ?: 0) > 0) persistLocked()
        }
    }

    /** One line. Returns null on failure (nothing is cached then). */
    fun translate(raw: String): String? {
        val text = clean(raw)
        if (text.isEmpty()) return null
        synchronized(LOCK) { cache[text] }?.let { return it }
        val out = request(text)?.takeIf { it.isNotBlank() } ?: return null
        remember(text, out)
        return out
    }

    /**
     * Translates many lines: cache hits first, then batches on 4 workers.
     * A failed batch is retried line by line; lines that still fail keep their original text.
     */
    fun translateAll(
        raws: List<String>,
        onProgress: (Double) -> Unit = {},
        isCancelled: () -> Boolean = { false },
    ): BatchResult {
        val out = HashMap<String, String>()
        val todo = ArrayList<String>()
        val seen = HashSet<String>()
        synchronized(LOCK) {
            for (r in raws) {
                val c = clean(r)
                if (c.isEmpty() || !seen.add(c)) continue
                val hit = cache[c]
                if (hit != null) out[c] = hit else todo.add(c)
            }
        }

        val batches = ArrayList<List<String>>()
        var cur = ArrayList<String>()
        var len = 0
        for (c in todo) {
            if (cur.isNotEmpty() && (cur.size >= MAX_LINES || len + c.length > MAX_CHARS)) {
                batches.add(cur)
                cur = ArrayList()
                len = 0
            }
            cur.add(c)
            len += c.length + 1
        }
        if (cur.isNotEmpty()) batches.add(cur)

        val total = todo.size
        val doneCount = AtomicInteger(0)
        val failed = AtomicInteger(0)
        val results = ConcurrentHashMap<String, String>()
        val next = AtomicInteger(0)
        val workers = List(WORKERS) {
            Thread {
                while (!isCancelled()) {
                    val i = next.getAndIncrement()
                    if (i >= batches.size) return@Thread
                    val b = batches[i]
                    val res = requestBatch(b)
                    if (res != null) {
                        b.forEachIndexed { k, line ->
                            results[line] = res[k]
                            remember(line, res[k])
                        }
                    } else {
                        for (line in b) {
                            if (isCancelled()) return@Thread
                            val t = translate(line)
                            if (t == null) {
                                failed.incrementAndGet()
                                results[line] = line
                            } else {
                                results[line] = t
                            }
                        }
                    }
                    val done = doneCount.addAndGet(b.size)
                    onProgress(if (total == 0) 1.0 else done.toDouble() / total)
                }
            }
        }
        workers.forEach { it.start() }
        workers.forEach { it.join() }
        flush()
        out.putAll(results)
        return BatchResult(out, failed.get(), seen.size)
    }

    private fun remember(src: String, out: String) {
        synchronized(LOCK) {
            cache[src] = out
            val d = (DIRTY[target] ?: 0) + 1
            DIRTY[target] = d
            if (d >= SAVE_EVERY) persistLocked()
        }
    }

    /** Must be called while holding LOCK. */
    private fun persistLocked() {
        if (cache.size > MAX_CACHE) {
            // Drop only the oldest entries, not the whole cache.
            cache.keys.take(cache.size - KEEP_CACHE).forEach { cache.remove(it) }
        }
        DIRTY[target] = 0
        val f = file ?: return
        try {
            val tmp = File(f.path + ".tmp")
            tmp.writeText(JSONObject(cache as Map<*, *>).toString())
            tmp.renameTo(f)
        } catch (_: Exception) {
        }
    }

    private fun requestBatch(lines: List<String>): List<String>? {
        val joined = request(lines.joinToString("\n")) ?: return null
        val parts = joined.trimEnd().split("\n")
        if (parts.size != lines.size) return null // count changed: translate line by line
        return parts.map { it.trim() }
    }

    private fun request(text: String): String? = try {
        val url = "https://translate.googleapis.com/translate_a/single".toHttpUrl().newBuilder()
            .addQueryParameter("client", "gtx")
            .addQueryParameter("sl", "auto")
            .addQueryParameter("tl", target)
            .addQueryParameter("dt", "t")
            .addQueryParameter("q", text)
            .build()
        val req = Request.Builder().url(url).header("User-Agent", UA).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else {
                val segs = JSONArray(resp.body?.string().orEmpty()).getJSONArray(0)
                val sb = StringBuilder()
                for (i in 0 until segs.length()) {
                    val seg = segs.optJSONArray(i)
                    if (seg != null && seg.length() > 0) sb.append(seg.optString(0))
                }
                sb.toString()
            }
        }
    } catch (_: Exception) {
        null
    }
}
