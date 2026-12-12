package com.anes.tv.features

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Optional online translation via MyMemory. Avoid sending private subtitle content without consent. */
class SubtitleTranslator(private val email: String = "") {
    private val client = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()
    private val fastClient = client.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()

    fun translate(text: String, source: String, target: String): String {
        require(text.isNotBlank() && text.length <= 4500) { "النص فارغ أو أطول من الحد المسموح" }
        val url = "https://api.mymemory.translated.net/get".toHttpUrl().newBuilder()
            .addQueryParameter("q", text)
            .addQueryParameter("langpair", (if (source.equals("auto", true)) "Autodetect" else source.lowercase()) + "|" + target.lowercase())
            .apply { if (email.isNotBlank()) addQueryParameter("de", email) }
            .build()
        val request = Request.Builder().url(url).header("User-Agent", "ANES-TV/2").build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "فشل طلب الترجمة (${response.code})" }
            val obj = JSONObject(response.body?.string().orEmpty())
            val status = obj.opt("responseStatus")?.toString()?.toIntOrNull() ?: 200
            val result = obj.optJSONObject("responseData")?.optString("translatedText").orEmpty()
            check(status == 200 && !result.startsWith("MYMEMORY WARNING")) { "فشل طلب الترجمة ($status)" }
            check(result.isNotBlank()) { "لم تُرجع خدمة الترجمة نتيجة" }
            return unescapeHtml(result)
        }
    }

    /**
     * Primary engine: no daily character quota like MyMemory's free tier, accepts ~4000 chars per request.
     * It is Google's public web endpoint (unofficial), so callers must fall back to [translate] on failure.
     */
    fun translateFast(text: String, source: String, target: String): String {
        require(text.isNotBlank() && text.length <= 4500) { "النص فارغ أو أطول من الحد المسموح" }
        // Same request as the Flutter app (GET, same parameters), which is known to work.
        val url = "https://translate.googleapis.com/translate_a/single".toHttpUrl().newBuilder()
            .addQueryParameter("client", "gtx")
            .addQueryParameter("sl", if (source.equals("auto", true)) "auto" else source.lowercase())
            .addQueryParameter("tl", target.lowercase())
            .addQueryParameter("dt", "t")
            .addQueryParameter("q", text)
            .build()
        val request = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
        fastClient.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "فشل طلب الترجمة (${response.code})" }
            val parts: JSONArray = JSONArray(response.body?.string().orEmpty()).getJSONArray(0)
            val sb = StringBuilder()
            for (i in 0 until parts.length()) sb.append(parts.getJSONArray(i).optString(0))
            check(sb.isNotBlank()) { "لم تُرجع خدمة الترجمة نتيجة" }
            return sb.toString()
        }
    }

    private fun unescapeHtml(s: String): String =
        s.replace(Regex("&#(x?[0-9a-fA-F]+);")) { m ->
            val v = m.groupValues[1]
            val cp = if (v.startsWith("x", true)) v.substring(1).toIntOrNull(16) else v.toIntOrNull()
            if (cp == null || cp !in 0..0x10FFFF) m.value else String(Character.toChars(cp))
        }
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

    fun translateSrtBlocks(srt: String, source: String, target: String): String {
        val blocks = srt.replace("\r\n", "\n").trim().split(Regex("\\n\\s*\\n"))
        return blocks.joinToString("\n\n") { block ->
            val lines = block.lines()
            val firstText = lines.indexOfFirst { it.contains("-->") }.let { if (it < 0) lines.size else it + 1 }
            if (firstText >= lines.size) block else {
                val head = lines.take(firstText)
                val body = lines.drop(firstText).joinToString("\n")
                head.joinToString("\n") + "\n" + translate(body, source, target)
            }
        } + "\n"
    }
}
