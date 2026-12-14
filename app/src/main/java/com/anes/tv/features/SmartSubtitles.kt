package com.anes.tv.features

import android.content.Context
import com.anes.tv.data.Store
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Smart subtitles: finds an English subtitle (then one in the user's language), translates it,
 * and keeps the result in a local cache. Mirrors the Flutter SmartSubtitlePreloader.
 */
object SmartSubtitles {
    private const val MAX_FILES = 150
    private const val TIMEOUT_MS = 4 * 60_000L
    private val running = ConcurrentHashMap.newKeySet<String>()

    /** Why the last call returned nothing, for the user (no subtitle found, OpenSubtitles error, ...). */
    @Volatile
    var lastReason: String? = null
        private set

    private data class Block(val head: String, val text: String)

    /** Title without quality/year tags such as [FHD], |FR| or (2010). */
    fun cleanTitle(raw: String): String =
        raw.replace(Regex("\\[.*?]|\\|[^|]*\\||\\(\\d{4}\\)"), " ").replace(Regex("\\s+"), " ").trim()

    /**
     * Returns the path of a subtitle file, or null (then [lastReason] says why).
     * Blocking: call it from a background thread.
     * A complete translation is cached; a partial one (more than 10% of lines failed) is returned
     * for this session only and is retried next time.
     */
    fun prepare(
        context: Context,
        http: OkHttpClient,
        store: Store,
        rawTitle: String,
        target: String,
        isCancelled: () -> Boolean,
    ): String? {
        lastReason = null
        val title = cleanTitle(rawTitle)
        if (title.isEmpty()) {
            lastReason = "عنوان غير صالح للبحث"
            return null
        }
        val key = md5("${title.lowercase()}|$target")
        if (!running.add(key)) {
            lastReason = "الترجمة قيد التحضير بالفعل"
            return null
        }
        try {
            val dir = File(context.filesDir, "anes_smart_subtitles").apply { mkdirs() }
            val cached = File(dir, "$key.srt")
            if (cached.exists() && cached.length() > 0) {
                cached.setLastModified(System.currentTimeMillis())
                return cached.path
            }

            // English first, then the user's own language (no translation needed in that case).
            var sourceLang = "en"
            var source = findSub(http, store, title, "en")
            if (source == null && target != "en") {
                sourceLang = target
                source = findSub(http, store, title, target)
            }
            if (source == null) {
                lastReason = lastReason ?: "لم نجد ترجمة لهذا العنوان على OpenSubtitles"
                return null
            }
            if (isCancelled()) return null
            val blocks = parseBlocks(source)
            if (blocks.isEmpty()) {
                lastReason = "ملف الترجمة الذي وُجد لا يحتوي أسطراً صالحة"
                return null
            }

            val deadline = System.currentTimeMillis() + TIMEOUT_MS
            val cancelled = { isCancelled() || System.currentTimeMillis() > deadline }
            var complete = true
            val outputs: List<String>
            if (sourceLang != target) {
                val translator = SubtitleTranslator.forTarget(context, target)
                val res = translator.translateAll(blocks.map { it.text }, isCancelled = cancelled)
                if (cancelled()) {
                    lastReason = "انتهت مهلة الترجمة قبل اكتمالها"
                    return null
                }
                complete = res.unique == 0 || res.failed <= res.unique * 0.1
                outputs = blocks.map { b ->
                    val c = SubtitleTranslator.clean(b.text)
                    "${b.head}\n${res.map[c] ?: c}"
                }
            } else {
                outputs = blocks.map { "${it.head}\n${it.text}" }
            }

            val out = File(dir, if (complete) "$key.srt" else "$key.partial.srt")
            val tmp = File(dir, "$key.tmp")
            tmp.writeText(outputs.joinToString("\n\n") + "\n")
            out.delete()
            if (!tmp.renameTo(out)) {
                lastReason = "تعذّر حفظ ملف الترجمة"
                return null
            }
            prune(dir)
            return out.path
        } catch (e: Exception) {
            lastReason = e.message ?: e.javaClass.simpleName
            return null
        } finally {
            running.remove(key)
        }
    }

    private fun findSub(http: OkHttpClient, store: Store, title: String, lang: String): String? {
        val client = OpenSubtitlesClient(http, store.osApiKey)
        // The official API first when a key is set; if it fails, the older service is tried.
        val official = if (store.osApiKey.isBlank()) emptyList<OpenSubtitlesClient.Result>()
            else runCatching { client.search(title, lang) }.getOrDefault(emptyList())
        val list = try {
            official.ifEmpty { client.searchLegacy(title, lang) }
        } catch (e: Exception) {
            lastReason = "OpenSubtitles: ${e.message ?: e.javaClass.simpleName}"
            return null
        }
        val raw = list.asSequence().take(8).mapNotNull { r ->
            runCatching {
                r.link?.let { client.downloadLegacy(it) } ?: client.download(r.fileId, store.osUser, store.osPass)
            }.getOrNull()
        }.firstOrNull { OpenSubtitlesClient.isUsable(it) }
        if (raw == null) {
            lastReason = if (list.isEmpty()) {
                "لا توجد نتائج لهذا العنوان على OpenSubtitles"
            } else {
                "لم نجد ملف ترجمة صالحاً بين ${list.size} نتيجة"
            }
            return null
        }
        return raw.replace("\r\n", "\n")
    }

    private fun parseBlocks(srt: String): List<Block> =
        srt.trim().split(Regex("\\n\\s*\\n")).mapNotNull { block ->
            val lines = block.lines()
            val arrow = lines.indexOfFirst { it.contains("-->") }
            if (arrow < 0 || arrow + 1 >= lines.size) null
            else Block(lines.take(arrow + 1).joinToString("\n"), lines.drop(arrow + 1).joinToString("\n"))
        }

    private fun prune(dir: File) {
        val files = dir.listFiles { f -> f.name.endsWith(".srt") }?.sortedBy { it.lastModified() } ?: return
        if (files.size > MAX_FILES) files.take(files.size - MAX_FILES).forEach { it.delete() }
    }

    private fun md5(s: String): String =
        java.security.MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
