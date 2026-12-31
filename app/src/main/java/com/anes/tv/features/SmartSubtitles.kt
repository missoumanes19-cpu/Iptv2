package com.anes.tv.features

import android.content.Context
import com.anes.tv.data.Store
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Smart subtitle lookup and background translation for ANES TV. */
object SmartSubtitles {
    private const val MAX_FILES = 150
    private const val TIMEOUT_MS = 4 * 60_000L
    private const val CACHE_VERSION = "v2"
    private val running = ConcurrentHashMap.newKeySet<String>()

    private data class Block(val head: String, val text: String)
    private data class FoundSubtitle(val text: String, val language: String)

    /** Removes release tags while preserving the readable movie title. */
    fun cleanTitle(raw: String): String = raw
        .replace(Regex("\\[.*?]|\\|[^|]*\\||\\(\\d{4}\\)"), " ")
        .replace(Regex("\\s+"), " ").trim()

    /**
     * Search order: original title in the requested language, translated English title in the
     * requested language, then the same title variants in English for automatic translation.
     * Call from a background thread; subtitle download never blocks video startup.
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
        val language = target.trim().lowercase().takeIf { it.matches(Regex("[a-z]{2,3}")) } ?: "ar"
        val key = md5("$CACHE_VERSION|${title.lowercase()}|$language")
        if (!running.add(key)) return null
        try {
            val dir = File(context.filesDir, "anes_smart_subtitles").apply { mkdirs() }
            val cached = File(dir, "$key.srt")
            if (cached.exists() && cached.length() > 0) {
                cached.setLastModified(System.currentTimeMillis())
                return cached.path
            }

            val found = findSubtitle(http, store, title, language, isCancelled) ?: return null
            if (isCancelled()) return null
            val source = found.text
            val blocks = parseBlocks(source)
            if (blocks.isEmpty()) return null

            // A subtitle already in the user's selected language must not be translated again.
            val finalText = if (found.language == language || language == "en") {
                source
            } else {
                val translator = SubtitleTranslator(store.translateEmail)
                val deadline = System.currentTimeMillis() + TIMEOUT_MS
                val done = HashMap<String, String>()
                val lines = blocks.map { SubtitleTranslator.clean(it.text) }
                val todo = lines.filter { it.isNotBlank() }.distinct()
                if (todo.isEmpty()) return null
                var failed = 0
                var start = 0
                while (start < todo.size) {
                    if (isCancelled() || System.currentTimeMillis() > deadline) return null
                    var end = start
                    var length = 0
                    while (end < todo.size && end - start < 25) {
                        length += todo[end].length + 1
                        if (end > start && length > 1200) break
                        end++
                    }
                    val batch = todo.subList(start, end)
                    val result = runCatching { translator.batch(batch, language) }.getOrNull()
                    batch.forEachIndexed { index, line ->
                        if (isCancelled() || System.currentTimeMillis() > deadline) return null
                        val translated = result?.get(index)
                            ?: runCatching { translator.translate(line, found.language, language) }.getOrNull()
                        if (translated != null) done[line] = translated
                        else if (++failed > todo.size * 0.1) return null
                    }
                    start = end
                }
                blocks.mapIndexed { i, block -> "${block.head}\n${done[lines[i]] ?: block.text}" }
                    .joinToString("\n\n") + "\n"
            }

            val tmp = File(dir, "$key.tmp")
            tmp.writeText(finalText)
            if (!tmp.renameTo(cached)) return null
            prune(dir)
            return cached.path
        } catch (_: Exception) {
            return null
        } finally {
            running.remove(key)
        }
    }

    /** State marker used by the CC AI UI. */
    fun ccMarker(context: Context, rawTitle: String, target: String): File? {
        val title = cleanTitle(rawTitle)
        if (title.isEmpty()) return null
        val dir = File(context.filesDir, "anes_smart_subtitles").apply { mkdirs() }
        return File(dir, "cc_${md5("$CACHE_VERSION|${title.lowercase()}|$target")}.state")
    }

    /** Fetch an English source subtitle for CC AI, trying both original and translated titles. */
    fun fetchSource(context: Context, http: OkHttpClient, store: Store, rawTitle: String): File? {
        val title = cleanTitle(rawTitle)
        if (title.isEmpty()) return null
        return try {
            val dir = File(context.filesDir, "anes_smart_subtitles").apply { mkdirs() }
            val file = File(dir, "src_${md5("$CACHE_VERSION|${title.lowercase()}")}.src")
            if (file.exists() && file.length() > 0) {
                file.setLastModified(System.currentTimeMillis())
                return file
            }
            val text = findSubtitle(http, store, title, "en") { false }?.text ?: return null
            val tmp = File(dir, "src_${md5("$CACHE_VERSION|${title.lowercase()}")}.tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) return null
            prune(dir)
            file
        } catch (_: Exception) {
            null
        }
    }

    /** Build a small set of title queries without changing the title shown in the app. */
    private fun titleVariants(store: Store, title: String): List<String> {
        val variants = linkedSetOf(title.trim())
        // Translate the title itself to English (not the whole subtitle). This helps when IPTV
        // providers expose a localized French/Arabic title but OpenSubtitles indexes English names.
        runCatching {
            SubtitleTranslator(store.translateEmail).translate(title, "auto", "en")
        }.getOrNull()?.let { translated ->
            val clean = cleanTitle(translated).trim()
            if (clean.isNotBlank() && !clean.equals(title, ignoreCase = true)) variants.add(clean)
        }
        return variants.toList()
    }

    private fun findSubtitle(
        http: OkHttpClient,
        store: Store,
        title: String,
        targetLanguage: String,
        isCancelled: () -> Boolean,
    ): FoundSubtitle? {
        val client = OpenSubtitlesClient(http, store.osApiKey)
        val hasAccount = store.osApiKey.isNotBlank() && store.osUser.isNotBlank()
        val titles = titleVariants(store, title)
        val languages = if (targetLanguage == "en") listOf("en") else listOf(targetLanguage, "en")

        for (language in languages) {
            for (query in titles) {
                if (isCancelled()) return null
                val results = (if (hasAccount) {
                    runCatching { client.search(query, language) }.getOrDefault(emptyList())
                } else emptyList()).ifEmpty {
                    runCatching { client.searchLegacy(query, language) }.getOrDefault(emptyList())
                }
                for (result in results.take(8)) {
                    if (isCancelled()) return null
                    val downloaded = runCatching {
                        result.link?.let { client.downloadLegacy(it) }
                            ?: client.download(result.fileId, store.osUser, store.osPass)
                    }.getOrNull() ?: continue
                    if (OpenSubtitlesClient.isUsable(downloaded)) {
                        return FoundSubtitle(downloaded.replace("\r\n", "\n"), language)
                    }
                }
            }
        }
        return null
    }

    private fun parseBlocks(srt: String): List<Block> =
        srt.trim().split(Regex("\\n\\s*\\n")).mapNotNull { block ->
            val lines = block.lines()
            val arrow = lines.indexOfFirst { it.contains("-->") }
            if (arrow < 0 || arrow + 1 >= lines.size) null
            else Block(lines.take(arrow + 1).joinToString("\n"), lines.drop(arrow + 1).joinToString("\n"))
        }

    private fun prune(dir: File) {
        val files = dir.listFiles { f -> f.name.endsWith(".srt") || f.name.endsWith(".src") }
            ?.sortedBy { it.lastModified() } ?: return
        if (files.size > MAX_FILES) files.take(files.size - MAX_FILES).forEach { it.delete() }
    }

    private fun md5(s: String): String = java.security.MessageDigest.getInstance("MD5")
        .digest(s.toByteArray()).joinToString("") { "%02x".format(java.util.Locale.US, it) }
}
