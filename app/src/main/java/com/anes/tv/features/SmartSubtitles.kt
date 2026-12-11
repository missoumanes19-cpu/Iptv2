package com.anes.tv.features

import android.content.Context
import com.anes.tv.data.Store
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Smart preload: finds an English subtitle, translates it to the chosen language in the background,
 * and keeps the result in a local cache. Mirrors the Flutter SmartSubtitlePreloader.
 */
object SmartSubtitles {
    private const val MAX_FILES = 150
    private const val TIMEOUT_MS = 4 * 60_000L
    private val running = ConcurrentHashMap.newKeySet<String>()

    private data class Block(val head: String, val text: String)

    /** Title without quality/year tags such as [FHD], |FR| or (2010). */
    fun cleanTitle(raw: String): String =
        raw.replace(Regex("\\[.*?]|\\|[^|]*\\||\\(\\d{4}\\)"), " ").replace(Regex("\\s+"), " ").trim()

    /** Returns the path of a ready subtitle file, or null. Blocking: call it from a background thread. */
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
            val source = findEnglish(http, store, title) ?: return null
            if (isCancelled()) return null
            val blocks = parseBlocks(source)
            if (blocks.isEmpty()) return null

            val translator = SubtitleTranslator(store.translateEmail)
            val deadline = System.currentTimeMillis() + TIMEOUT_MS
            val done = HashMap<String, String>()
            var failed = 0
            val outputs = blocks.map { b ->
                if (isCancelled() || System.currentTimeMillis() > deadline) return null
                val text = if (target == "en") b.text else done.getOrPut(b.text) {
                    runCatching { translator.translate(b.text, "en", target) }.getOrElse { failed++; b.text }
                }
                "${b.head}\n$text"
            }
            // Too many failed lines: not good enough to keep as the final version.
            if (target != "en" && failed > done.size * 0.1) return null

            val tmp = File(dir, "$key.tmp")
            tmp.writeText(outputs.joinToString("\n\n") + "\n")
            if (!tmp.renameTo(cached)) return null
            prune(dir)
            return cached.path
        } catch (_: Exception) {
            return null
        } finally {
            running.remove(key)
        }
    }

    private fun findEnglish(http: OkHttpClient, store: Store, title: String): String? {
        // Works without an account (public endpoint, as in the Flutter version). The official API is used when a key is set.
        val client = OpenSubtitlesClient(http, store.osApiKey)
        val list = if (store.osApiKey.isBlank()) runCatching { client.searchLegacy(title, "en") }.getOrDefault(emptyList())
            else runCatching { client.search(title, "en") }.getOrDefault(emptyList())
                .ifEmpty { runCatching { client.searchLegacy(title, "en") }.getOrDefault(emptyList()) }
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
