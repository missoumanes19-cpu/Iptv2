package com.anes.tv.features

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.Charset

/** Downloads/imports a subtitle, normalizes it to SRT (or keeps ASS) and optionally machine-translates it. */
object SubtitleHelper {
    class Prepared(val file: File, val note: String?)

    private class Block(val head: String, val body: String)

    private const val MAX_BYTES = 8 * 1024 * 1024
    private const val BATCH_BYTES = 900 // fast engine takes ~4000 chars; MyMemory fallback is split smaller

    suspend fun prepare(
        ctx: Context,
        url: String?,
        uri: Uri?,
        translateTo: String?,
        ar: Boolean,
        onStatus: (String) -> Unit,
    ): Prepared = withContext(Dispatchers.IO) {
        fun t(a: String, e: String) = if (ar) a else e
        val dir = File(ctx.filesDir, "subtitles").also { it.mkdirs() }
        onStatus(t("جارٍ تحميل الترجمة…", "Loading subtitle…"))

        val bytes: ByteArray = when {
            url != null -> {
                val tmp = File(dir, "download.tmp")
                SubtitleService().download(url.trim(), tmp)
                tmp.readBytes().also { tmp.delete() }
            }
            uri != null -> {
                val b = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException(t("تعذر قراءة الملف", "Cannot read the file"))
                require(b.size <= MAX_BYTES) { t("حجم ملف الترجمة كبير جداً", "Subtitle file is too large") }
                b
            }
            else -> throw IllegalArgumentException("no subtitle source")
        }

        var text = decode(bytes)
        val sourceName = (uri?.lastPathSegment ?: url?.substringBefore('?')?.substringAfterLast('/')).orEmpty()
        val assLike = text.contains("[Script Info]", ignoreCase = true) &&
            (text.contains("[Events]", true) || text.contains("[V4+ Styles]", true) ||
             text.contains("[V4 Styles]", true) || sourceName.endsWith(".ass", true) ||
             sourceName.endsWith(".ssa", true))
        val isAss = assLike
        if (!isAss) {
            text = toSrt(text)
            require(Regex("-->").findAll(text).count() > 0) {
                t("ملف الترجمة لا يحتوي على توقيت صالح", "Subtitle file contains no valid timed cues")
            }
        }

        if (translateTo == null) {
            val ext = if (isAss) {
                if (sourceName.endsWith(".ssa", true)) "ssa" else "ass"
            } else "srt"
            val f = File(dir, "external_${System.currentTimeMillis()}.$ext")
            f.writeText(text)
            return@withContext Prepared(f, null)
        }
        require(!isAss) { t("الترجمة التلقائية تدعم SRT وVTT فقط", "Auto-translation supports SRT and VTT only") }

        val blocks = parse(text)
        require(blocks.isNotEmpty()) { t("ملف الترجمة فارغ أو غير صالح", "Subtitle file is empty or invalid") }
        val translator = SubtitleTranslator(com.anes.tv.data.Store(ctx).translateEmail)
        val out = Array(blocks.size) { blocks[it].body }
        var done = 0
        var failures = 0
        var i = 0
        while (i < blocks.size) {
            val idx = ArrayList<Int>()
            var size = 0
            while (i < blocks.size) {
                val b = blocks[i].body
                if (b.isBlank()) { i++; continue }
                val n = b.toByteArray().size + 5
                if (idx.isNotEmpty() && size + n > BATCH_BYTES) break
                idx.add(i); size += n; i++
            }
            if (idx.isEmpty()) break
            try {
                val res = translateBatch(translator, idx.map { blocks[it].body }, translateTo)
                idx.forEachIndexed { k, bi -> out[bi] = res[k] }
                done += idx.size
                failures = 0
            } catch (e: Exception) {
                failures++
                if (failures >= 3) break // most likely the free daily quota is used up
            }
            onStatus(t("جارٍ الترجمة… ", "Translating… ") + (i * 100 / blocks.size) + "%")
        }
        if (done == 0) {
            throw IllegalStateException(
                t("فشلت الترجمة. ربما استُنفدت الحصة المجانية اليومية. أضف بريدك في الإعدادات لحصة أكبر.", "Translation failed. The free daily quota may be used up. Add your e-mail in Settings for a larger quota.")
            )
        }
        val f = File(dir, "translated.srt")
        val content = blocks.indices.joinToString("\n\n") { blocks[it].head + "\n" + out[it] } + "\n"
        // Safety: never hand the player an empty or broken track (that is what made the subtitle vanish).
        val cueCount = parse(content).count { it.body.isNotBlank() }
        require(cueCount > 0) { t("الترجمة الناتجة فارغة، لم تُطبَّق", "The translated subtitle is empty; it was not applied") }
        f.writeText(content)
        val total = blocks.count { it.body.isNotBlank() }
        Prepared(
            f,
            if (done < total) t("ترجمة جزئية: $done من $total", "Partial translation: $done of $total") else null,
        )
    }


    /** Creates a timed copy with a user offset. Positive values delay cues; negative values advance them. */
    fun withOffset(source: File, offsetMs: Long): File {
        if (offsetMs == 0L) return source
        val out = File(source.parentFile, "offset_${offsetMs}_${source.nameWithoutExtension}.${source.extension}")
        val raw = source.readText()
        val adjusted = if (source.extension.equals("ass", true) || source.extension.equals("ssa", true)) {
            val time = Regex("""(?<!\d)(\d+):(\d{2}):(\d{2})\.(\d{2})(?!\d)""")
            time.replace(raw) { m ->
                val total = (((m.groupValues[1].toLong() * 60 + m.groupValues[2].toLong()) * 60 +
                    m.groupValues[3].toLong()) * 1000 + m.groupValues[4].toLong() * 10 + offsetMs)
                    .coerceAtLeast(0L)
                val h = total / 3_600_000
                val min = (total / 60_000) % 60
                val sec = (total / 1000) % 60
                val cs = (total % 1000) / 10
                "%d:%02d:%02d.%02d".format(h, min, sec, cs)
            }
        } else {
            val time = Regex("""(?<!\d)(?:(\d{1,2}):)?(\d{2}):(\d{2}),?(\d{3})(?!\d)""")
            time.replace(raw) { m ->
                val h = m.groupValues[1].ifBlank { "0" }.toLong()
                val total = (((h * 60 + m.groupValues[2].toLong()) * 60 +
                    m.groupValues[3].toLong()) * 1000 + m.groupValues[4].toLong() + offsetMs)
                    .coerceAtLeast(0L)
                "%02d:%02d:%02d,%03d".format(total / 3_600_000, (total / 60_000) % 60,
                    (total / 1000) % 60, total % 1000)
            }
        }
        out.writeText(adjusted)
        return out
    }

    private fun translateBatch(tr: SubtitleTranslator, bodies: List<String>, target: String): List<String> {
        // 1) fast engine, whole batch at once; 2) fast engine one by one; 3) MyMemory (small quota) one by one.
        try {
            if (bodies.size == 1) return listOf(tr.translateFast(bodies[0], "auto", target))
            val res = tr.translateFast(bodies.joinToString("\n|||\n"), "auto", target)
            val parts = res.split(Regex("\\s*\\|\\|\\|\\s*")).map { it.trim() }
            if (parts.size == bodies.size) return parts
            return bodies.map { tr.translateFast(it, "auto", target) }
        } catch (e: Exception) {
            return bodies.map { tr.translate(it, "auto", target) }
        }
    }

    private fun decode(b: ByteArray): String {
        val u = String(b, Charsets.UTF_8).removePrefix("\uFEFF")
        return if (u.contains('\uFFFD')) String(b, Charset.forName("windows-1256")) else u
    }

    /** SRT/VTT -> clean, renumbered SRT. */
    private fun toSrt(raw: String): String {
        var s = raw.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (s.startsWith("WEBVTT")) {
            s = s.substringAfter("\n\n", "")
            s = Regex("(\\d{1,2}:)?(\\d{2}):(\\d{2})\\.(\\d{3})").replace(s) { m ->
                val h = m.groupValues[1].ifEmpty { "00:" }
                "$h${m.groupValues[2]}:${m.groupValues[3]},${m.groupValues[4]}"
            }
            s = s.replace(Regex("<[^>]+>"), "")
        }
        val timing = Regex("(\\S+)\\s*-->\\s*(\\S+)")
        return s.split(Regex("\\n\\s*\\n")).filter { it.contains("-->") }.mapIndexed { i, b ->
            val lines = b.lines()
            val ti = lines.indexOfFirst { it.contains("-->") }
            val m = timing.find(lines[ti])
            val line = if (m != null) "${m.groupValues[1]} --> ${m.groupValues[2]}" else lines[ti]
            "${i + 1}\n$line\n" + lines.drop(ti + 1).joinToString("\n")
        }.joinToString("\n\n").trim() + "\n"
    }

    private fun parse(srt: String): List<Block> =
        srt.trim().split(Regex("\\n\\s*\\n")).mapNotNull { b ->
            val lines = b.lines()
            val ti = lines.indexOfFirst { it.contains("-->") }
            if (ti < 0) null else Block(lines.take(ti + 1).joinToString("\n"), lines.drop(ti + 1).joinToString("\n"))
        }
}
