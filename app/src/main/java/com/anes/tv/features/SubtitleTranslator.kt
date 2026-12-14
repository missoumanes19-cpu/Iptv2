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
 * Google Translate (public web endpoint, unofficial). Same logic as the Flutter SubtitleTranslator:
 * batches, parallel workers, per-line fallback, and a persistent cache per target language.
 * Subtitle text is sent online.
 */
class SubtitleTranslator private constructor(val target: String, private val file: File?) {

    class BatchResult(val map: Map<String, String>, val failed: Int, val unique: Int)

    /** Why the last request failed, for the user (e.g. "HTTP 429" or "SocketTimeoutException"). */
    @Volatile
    var lastError: String? = null
        private set

    private val cache: MutableMap<String, String> = synchronized(LOCK) { CACHES.getOrPut(target) { load(file) } }

    companion object {
        private const val MAX_CACHE = 5000
        private const val KEEP_CACHE = 3000
        private const val SAVE_EVERY = 15
        private const val WORKERS = 4
        private const val MAX_LINES = 25
        private const val MAX_CHARS = 600 // keeps the request URL short, even for non-Latin text
        private const val UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"
        private val LOCK = Any()
        private val CACHES = HashMap<String, MutableMap<String, String>>()
        private val DIRTY = HashMap<String, Int>()

        private val client: OkHttpClient by lazy {
            OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
        }

        // A live line stays on screen for a few seconds only: never wait longer than this for it.
        private val fastClient: OkHttpClient by lazy {
            client.newBuilder().callTimeout(5, TimeUnit.SECONDS).build()
        }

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
            } catch (ignored: Exception) {
            }
            return map
        }
    }

    fun flush() {
        synchronized(LOCK) {
            if ((DIRTY[target] ?: 0) > 0) persistLocked()
            Unit
        }
    }

    /** One line. Returns null on failure (nothing is cached then; see lastError). */
    fun translate(raw: String): String? {
        val text = clean(raw)
        if (text.isEmpty()) return null
        synchronized(LOCK) { cache[text] }?.let { return it }
        val out = request(text, fast = true)?.takeIf { it.isNotBlank() } ?: return null
        remember(text, out)
        return out
    }

    /**
     * Translates many lines: cache hits first, then batches on 4 workers.
     * A failed batch is retried once; if the service still fails, its lines keep their original text.
     * Lines are sent one by one only when the service answers with a changed line count.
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
                try {
                while (!isCancelled()) {
                    val i = next.getAndIncrement()
                    if (i >= batches.size) return@Thread
                    val b = batches[i]
                    val joined = requestJoined(b)
                    val parts = joined?.trimEnd()?.split("\n")?.map { it.trim() }
                    when {
                        parts != null && parts.size == b.size -> b.forEachIndexed { k, line ->
                            results[line] = parts[k]
                            remember(line, parts[k])
                        }
                        // The service failed: do not send every line again, that only adds to the rate limit.
                        joined == null -> b.forEach { line ->
                            failed.incrementAndGet()
                            results[line] = line
                        }
                        // The line count changed: translate the lines one by one.
                        else -> {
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
                    }
                    val done = doneCount.addAndGet(b.size)
                    onProgress(if (total == 0) 1.0 else done.toDouble() / total)
                }
                } catch (ignored: Throwable) {
                    // a worker must never die with an uncaught exception: unfinished lines keep their text
                }
            }
        }
        workers.forEach { it.start() }
        workers.forEach { t -> runCatching { t.join() } }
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
            Unit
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
        } catch (ignored: Exception) {
        }
    }

    /** Joined reply of one batch (null if the service failed twice). */
    private fun requestJoined(lines: List<String>): String? {
        val joined = lines.joinToString("\n")
        return request(joined, fast = false) ?: run {
            Thread.sleep(1500) // one retry: rate limits are often temporary
            request(joined, fast = false)
        }
    }

    private fun request(text: String, fast: Boolean): String? {
        lastError = null
        val url = "https://translate.googleapis.com/translate_a/single".toHttpUrl().newBuilder()
            .addQueryParameter("client", "gtx")
            .addQueryParameter("sl", "auto")
            .addQueryParameter("tl", target)
            .addQueryParameter("dt", "t")
            .addQueryParameter("q", text)
            .build()
        val req = Request.Builder().url(url).header("User-Agent", UA).build()
        return try {
            (if (fast) fastClient else client).newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    lastError = "HTTP ${resp.code}"
                    null
                } else {
                    val segs = JSONArray(resp.body?.string().orEmpty()).getJSONArray(0)
                    val sb = StringBuilder()
                    for (i in 0 until segs.length()) {
                        val seg = segs.optJSONArray(i)
                        if (seg != null && seg.length() > 0) sb.append(seg.optString(0))
                    }
                    val s = sb.toString()
                    if (s.isBlank()) {
                        lastError = "empty response"
                        null
                    } else {
                        s
                    }
                }
            }
        } catch (e: Exception) {
            lastError = e.javaClass.simpleName
            null
        }
    }
}
