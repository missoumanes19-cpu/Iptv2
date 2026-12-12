package com.anes.tv.features

import android.content.Context
import com.anes.tv.data.Store
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Smart preload: finds an English subtitle (then one in the user's language), translates it
 * in the background, and keeps the result in a local cache. Mirrors the Flutter SmartSubtitlePreloader.
 */
object SmartSubtitles {
    private const val MAX_FILES = 150
    private const val TIMEOUT_MS = 4 * 60_000L
    private val running = ConcurrentHashMap.newKeySet<String>()

    private data class Block(val head: String, val text: String)

    /** Title without quality/year tags such as [FHD], |FR| or (2010). */
    fun cleanTitle(raw: String): String =
        raw.replace(Regex("\\[.*?]|\\|[^|]*\\||\\(\\d{4}\\)"), " ").replace(Regex("\\s+"), " ").trim()

    /**
     * Returns the path of a subtitle file, or null. Blocking: call it from a background thread.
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
        val title = cleanTitle(rawTitle)
        if (title.isEmpty()) return null
        val key = md5("${title.lowercase()}|$target")
        if (!running.add(key)) return null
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
            if (isCancelled() || source == null) return null
            val blocks = parseBlocks(source)
            if (blocks.isEmpty()) return null

            val deadline = System.currentTimeMillis() + TIMEOUT_MS
            val cancelled = { isCancelled() || System.currentTimeMillis() > deadline }
            var complete = true
            val outputs: List<String>
            if (sourceLang != target) {
                val translator = SubtitleTranslator.forTarget(context, target)
                val res = translator.translateAll(blocks.map { it.text }, isCancelled = cancelled)
                if (cancelled()) return null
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
            if (!tmp.renameTo(out)) return null
            prune(dir)
            return out.path
        } catch (_: Exception) {
            return null
        } finally {
            running.remove(key)
        }
    }

    private fun findSub(http: OkHttpClient, store: Store, title: String, lang: String): String? {
        val client = OpenSubtitlesClient(http, store.osApiKey)
        val list = if (store.osApiKey.isBlank()) runCatching { client.searchLegacy(title, lang) }.getOrDefault(emptyList())
        else runCatching { client.search(title, lang) }.getOrDefault(emptyList())
            .ifEmpty { runCatching { client.searchLegacy(title, lang) }.getOrDefault(emptyList()) }
        val raw = list.asSequence().take(8).mapNotNull { r ->
            runCatching { r.link?.let { client.downloadLegacy(it) } ?: client.download(r.fileId, store.osUser, store.osPass) }.getOrNull()
        }.firstOrNull { OpenSubtitlesClient.isUsable(it) } ?: return null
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
