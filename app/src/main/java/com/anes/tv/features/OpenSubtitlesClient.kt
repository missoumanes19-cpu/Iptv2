package com.anes.tv.features

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** Minimal client for the OpenSubtitles REST API (v1). Needs an API key and a free account for downloads. */
class OpenSubtitlesClient(client: OkHttpClient, private val apiKey: String) {

    // Own copy without the app-wide interceptor: it replaces the User-Agent, and these servers need theirs.
    private val http: OkHttpClient = client.newBuilder().apply { interceptors().clear() }.build()

    /** [link] is set for results from the legacy endpoint (no account needed); otherwise use [fileId]. */
    data class Result(val fileId: Long, val language: String, val release: String, val downloads: Int, val link: String? = null)

    private val base = "https://api.opensubtitles.com/api/v1"
    private val json = "application/json".toMediaType()
    private var token: String? = null

    private fun api(url: String): Request.Builder = Request.Builder().url(url)
        .header("Api-Key", apiKey)
        .header("User-Agent", "ANES-TV v2.0")
        .header("Accept", "application/json")

    /** Subtitles matching [title] in the given ISO 639-1 language code (e.g. "fr", "ar", "tr"). */
    fun search(title: String, language: String): List<Result> {
        val q = URLEncoder.encode(title, "UTF-8")
        val req = api("$base/subtitles?query=$q&languages=$language&order_by=download_count&order_direction=desc").get().build()
        http.newCall(req).execute().use { r ->
            check(r.isSuccessful) { "OpenSubtitles HTTP ${r.code}" }
            val data = JSONObject(r.body!!.string()).optJSONArray("data") ?: JSONArray()
            return (0 until data.length()).mapNotNull { i ->
                val a = data.getJSONObject(i).optJSONObject("attributes") ?: return@mapNotNull null
                val files = a.optJSONArray("files") ?: return@mapNotNull null
                if (files.length() == 0) return@mapNotNull null
                Result(
                    fileId = files.getJSONObject(0).getLong("file_id"),
                    language = a.optString("language"),
                    release = a.optString("release"),
                    downloads = a.optInt("download_count"),
                )
            }
        }
    }

    private fun login(user: String, pass: String): String {
        token?.let { return it }
        val body = JSONObject().put("username", user).put("password", pass).toString().toRequestBody(json)
        http.newCall(api("$base/login").post(body).build()).execute().use { r ->
            check(r.isSuccessful) { "OpenSubtitles login HTTP ${r.code}" }
            val t = JSONObject(r.body!!.string()).optString("token")
            check(t.isNotBlank()) { "OpenSubtitles: no token (check username and password)" }
            token = t
            return t
        }
    }

    /** Returns the subtitle file content (SRT text). */
    fun download(fileId: Long, user: String, pass: String): String {
        val tk = login(user, pass)
        val body = JSONObject().put("file_id", fileId).toString().toRequestBody(json)
        val req = api("$base/download").header("Authorization", "Bearer $tk").post(body).build()
        val link = http.newCall(req).execute().use { r ->
            check(r.isSuccessful) { "OpenSubtitles download HTTP ${r.code}" }
            JSONObject(r.body!!.string()).getString("link")
        }
        http.newCall(Request.Builder().url(link).header("User-Agent", "ANES-TV v2.0").get().build()).execute().use { r ->
            check(r.isSuccessful) { "subtitle file HTTP ${r.code}" }
            return decodeBytes(r.body!!.bytes())
        }
    }

    private val legacyLang = mapOf(
        "ar" to "ara", "en" to "eng", "fr" to "fre", "es" to "spa", "tr" to "tur", "de" to "ger", "ru" to "rus",
        "fa" to "per", "pt" to "por", "it" to "ita", "zh" to "chi", "ja" to "jpn",
    )

    /** Old public endpoint: no key and no account. Used when no account is configured. */
    fun searchLegacy(title: String, language: String): List<Result> {
        val name = URLEncoder.encode(title.lowercase(), "UTF-8").replace("+", "%20")
        val lang3 = legacyLang[language] ?: "all"
        val req = Request.Builder()
            .url("https://rest.opensubtitles.org/search/query-$name/sublanguageid-$lang3")
            .header("User-Agent", "TemporaryUserAgent")
            .header("X-User-Agent", "TemporaryUserAgent")
            .get().build()
        http.newCall(req).execute().use { r ->
            check(r.isSuccessful) { "legacy HTTP ${r.code}" }
            val list = JSONArray(r.body!!.string())
            return (0 until list.length()).mapNotNull { i ->
                val e = list.optJSONObject(i) ?: return@mapNotNull null
                if (e.optString("SubHearingImpaired") == "1") return@mapNotNull null
                val link = e.optString("SubDownloadLink").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                Result(
                    fileId = -1L,
                    language = language,
                    release = e.optString("MovieReleaseName"),
                    downloads = e.optString("SubDownloadsCnt").toIntOrNull() ?: 0,
                    link = link,
                )
            }.sortedByDescending { it.downloads }
        }
    }

    /** Downloads a legacy subtitle; the file may be gzip-compressed. */
    fun downloadLegacy(link: String): String {
        val req = Request.Builder().url(link).header("User-Agent", "TemporaryUserAgent").get().build()
        http.newCall(req).execute().use { r ->
            check(r.isSuccessful) { "legacy file HTTP ${r.code}" }
            val bytes = r.body!!.bytes()
            val raw = if (bytes.size > 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
                java.util.zip.GZIPInputStream(bytes.inputStream()).use { it.readBytes() }
            } else bytes
            return decodeBytes(raw)
        }
    }

    companion object {
        /** Like the Flutter version: a file must have at least 30 timed lines to be used. */
        fun isUsable(srt: String): Boolean = Regex("-->").findAll(srt).count() >= 30

        /** UTF-8 when valid, otherwise Windows-1256 (common for Arabic subtitles). */
        fun decodeBytes(b: ByteArray): String = try {
            Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString().removePrefix("\uFEFF")
        } catch (ignored: Exception) {
            String(b, java.nio.charset.Charset.forName("windows-1256"))
        }
    }
}
