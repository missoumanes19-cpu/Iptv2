package com.anes.tv.features

import com.anes.tv.data.Profile
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * MAG / Stalker portal client. The portal address can be typed in several shapes
 * (`http://host/c/`, `http://host/stalker_portal/c/`, `http://host/portal.php`...), so the API
 * endpoint is discovered during the handshake. Access is provider-dependent.
 */
class StalkerClient(portal: String, macAddress: String) {
    private val typed = portal.trim().trimEnd('/')
    private val mac = macAddress.trim().uppercase()
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    @Volatile private var token: String? = null
    @Volatile private var endpoint: String? = null

    init {
        require(typed.toHttpUrlOrNull() != null) { "رابط Portal غير صالح" }
        require(Regex("^([0-9A-F]{2}:){5}[0-9A-F]{2}$").matches(mac)) { "عنوان MAC غير صالح" }
    }

    /** Where the portal's API may live, most likely first. */
    private fun endpointCandidates(): List<String> {
        if (typed.substringBefore('?').endsWith(".php", ignoreCase = true)) return listOf(typed)
        val url = typed.toHttpUrlOrNull()!!
        val root = "${url.scheme}://${url.host}" + (if (url.port != okhttp3.HttpUrl.defaultPort(url.scheme)) ":${url.port}" else "")
        val base = typed.removeSuffix("/c").removeSuffix("/C")
        return listOf(
            "$base/portal.php",
            "$base/server/load.php",
            "$base/stalker_portal/server/load.php",
            "$root/portal.php",
            "$root/stalker_portal/server/load.php",
            "$root/server/load.php",
        ).distinct()
    }

    @Synchronized
    fun handshake(): String {
        token = null
        var last: Exception? = null
        val known = endpoint
        val list = if (known != null) listOf(known) else endpointCandidates()
        for (candidate in list) {
            try {
                endpoint = candidate
                val obj = rawCall(candidate, mapOf("type" to "stb", "action" to "handshake", "token" to "", "JsHttpRequest" to "1-xml"), useToken = false)
                val js = obj.optJSONObject("js")
                val value = js?.optString("token").orEmpty().ifBlank { js?.optJSONObject("data")?.optString("token").orEmpty() }
                if (value.isNotBlank()) {
                    token = value
                    // Many portals insist on a profile request before they serve any list.
                    runCatching {
                        rawCall(candidate, mapOf("type" to "stb", "action" to "get_profile", "hd" to "1", "stb_type" to "MAG250",
                            "ver" to "ImageDescription: 0.2.18-r14-pub-250; ImageDate: Fri Jan 15 15:20:44 EET 2016; PORTAL version: 5.5.0; API Version: JS API version: 328; STB API version: 134; Player Engine version: 0x566",
                            "JsHttpRequest" to "1-xml"))
                    }
                    return value
                }
                last = IllegalStateException("لم يقبل Portal عملية المصافحة")
            } catch (e: IOException) {
                last = e
            } catch (e: org.json.JSONException) {
                last = e
            }
            endpoint = null
        }
        throw last ?: IllegalStateException("لم يقبل Portal عملية المصافحة")
    }

    /** `genre id -> title` (used to name the packages). */
    fun loadGenres(): Map<String, String> {
        val obj = call(mapOf("type" to "itv", "action" to "get_genres", "JsHttpRequest" to "1-xml"))
        return rows(obj).mapNotNull { r ->
            val id = r.optString("id").ifBlank { r.optString("tv_genre_id") }
            val title = r.optString("title").ifBlank { r.optString("name") }
            if (id.isBlank() || title.isBlank()) null else id to title
        }.toMap()
    }

    fun loadCategories(): List<JSONObject> = rows(call(mapOf("type" to "itv", "action" to "get_genres", "JsHttpRequest" to "1-xml")))

    /** All live channels: one request when the portal allows it, otherwise page by page. */
    fun loadChannels(): List<JSONObject> {
        val all = runCatching { rows(call(mapOf("type" to "itv", "action" to "get_all_channels", "JsHttpRequest" to "1-xml"))) }
            .getOrDefault(emptyList())
        if (all.isNotEmpty()) return all
        val out = ArrayList<JSONObject>()
        var page = 1
        var total = Int.MAX_VALUE
        while (page <= 200 && out.size < total) {
            val obj = call(mapOf("type" to "itv", "action" to "get_ordered_list", "genre" to "*", "force_ch_link_check" to "",
                "fav" to "0", "sortby" to "number", "hd" to "0", "p" to page.toString(), "JsHttpRequest" to "1-xml"))
            val data = rows(obj)
            if (data.isEmpty()) break
            out.addAll(data)
            total = obj.optJSONObject("js")?.optString("total_items")?.toIntOrNull() ?: total
            page++
        }
        return out
    }

    /** VOD and series lists are provider-dependent; unsupported endpoints return an empty list. */
    fun loadVod(kind: String): List<JSONObject> {
        require(kind == "vod" || kind == "series")
        val all = ArrayList<JSONObject>()
        var page = 1
        while (page <= 200) {
            val rows = runCatching {
                rows(call(mapOf("type" to kind, "action" to "get_ordered_list", "category" to "*", "movie_id" to "",
                    "season_id" to "", "p" to page.toString(), "JsHttpRequest" to "1-xml")))
            }.getOrDefault(emptyList())
            if (rows.isEmpty()) break
            all.addAll(rows)
            if (rows.size < 50) break
            page++
        }
        return all.distinctBy { it.optString("id").ifBlank { it.optString("series_id") } }
    }

    fun loadSeriesEpisodes(seriesId: String): List<JSONObject> {
        val attempts = listOf(
            mapOf("type" to "series", "action" to "get_ordered_list", "movie_id" to seriesId, "series_id" to seriesId, "season_id" to "*", "JsHttpRequest" to "1-xml"),
            mapOf("type" to "series", "action" to "get_series_info", "movie_id" to seriesId, "series_id" to seriesId, "JsHttpRequest" to "1-xml"),
        )
        for (params in attempts) {
            val result = runCatching { rows(call(params)) }.getOrDefault(emptyList())
            if (result.isNotEmpty()) return result
        }
        return emptyList()
    }

    /** Portal root, used to complete relative logo paths. */
    /** Now and next programmes of one channel. */
    fun shortEpg(channelId: String): List<com.anes.tv.data.EpgItem> =
        rows(call(mapOf("type" to "itv", "action" to "get_short_epg", "ch_id" to channelId, "JsHttpRequest" to "1-xml")))
            .mapNotNull { row ->
                val start = row.optString("start_timestamp").toLongOrNull() ?: return@mapNotNull null
                val end = row.optString("stop_timestamp").toLongOrNull() ?: return@mapNotNull null
                val title = row.optString("name").trim()
                if (title.isEmpty()) null else com.anes.tv.data.EpgItem(title, start, end, channelId)
            }

    fun root(): String {
        val url = typed.toHttpUrlOrNull() ?: return typed
        return "${url.scheme}://${url.host}" + (if (url.port != okhttp3.HttpUrl.defaultPort(url.scheme)) ":${url.port}" else "")
    }

    /** Returns the real stream URL for a channel command. The link is short-lived: ask for it when playing. */
    fun createLink(command: String, mediaType: String = "itv", series: Boolean = false): String {
        val fallback = stripCommand(command).takeIf { it.startsWith("http", ignoreCase = true) }
        val url = try {
            val obj = call(mapOf("type" to mediaType, "action" to "create_link", "cmd" to command, "series" to if (series) "1" else "",
                "forced_storage" to "undefined", "disable_ad" to "0", "download" to "0", "JsHttpRequest" to "1-xml"))
            stripCommand(obj.optJSONObject("js")?.optString("cmd").orEmpty())
        } catch (e: IOException) {
            fallback ?: throw e
        }
        return url.takeIf { it.isNotBlank() } ?: fallback ?: throw IllegalStateException("لم يرجع Portal رابط تشغيل صالحًا")
    }

    private fun stripCommand(cmd: String) = cmd.trim().removePrefix("ffmpeg ").removePrefix("auto ").trim()

    /** The data array: `js` itself, or `js.data`, depending on the action. */
    private fun rows(obj: JSONObject): List<JSONObject> {
        val js = obj.opt("js")
        val arr: JSONArray = when (js) {
            is JSONArray -> js
            is JSONObject -> js.optJSONArray("data") ?: return emptyList()
            else -> return emptyList()
        }
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    }

    /** One call with automatic handshake, and one renewed handshake when the token was refused. */
    private fun call(params: Map<String, String>): JSONObject {
        if (token.isNullOrBlank() || endpoint == null) handshake()
        return try {
            rawCall(endpoint!!, params)
        } catch (e: AuthExpired) {
            handshake()
            rawCall(endpoint!!, params)
        }
    }

    private class AuthExpired : IOException("Portal token expired")

    private fun rawCall(endpointUrl: String, params: Map<String, String>, useToken: Boolean = true): JSONObject {
        val url = endpointUrl.toHttpUrlOrNull() ?: throw IOException("Portal URL invalid")
        val full = url.newBuilder().apply { params.forEach { (k, v) -> addQueryParameter(k, v) } }.build()
        val request = Request.Builder().url(full)
            .header("User-Agent", "Mozilla/5.0 (QtEmbedded; U; Linux; C) AppleWebKit/533.3 (KHTML, like Gecko) MAG200 stbapp ver: 2 rev: 250 Safari/533.3")
            .header("X-User-Agent", "Model: MAG250; Link: WiFi")
            .header("Cookie", "mac=$mac; stb_lang=en; timezone=GMT")
            .apply { if (useToken && !token.isNullOrBlank()) header("Authorization", "Bearer $token") }
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code == 401 || response.code == 403) {
                if (useToken) throw AuthExpired()
                throw IOException("Portal HTTP ${response.code}")
            }
            if (!response.isSuccessful) throw IOException("Portal HTTP ${response.code}")
            val body = response.body?.string().orEmpty().trim().removePrefix("\uFEFF")
            if (body.isEmpty()) throw IOException("Portal returned an empty answer")
            val obj = JSONObject(body)
            if (useToken && obj.optString("js") == "Authorization failed.") throw AuthExpired()
            return obj
        }
    }
}

/**
 * Stalker channels are stored as `stalker:<command>`: a stream link only lives a short time, so it is
 * requested from the portal when the channel is actually played.
 */
object StalkerLinks {
    const val PREFIX = "stalker:"
    private val clients = ConcurrentHashMap<String, StalkerClient>()

    fun isPending(url: String) = url.startsWith(PREFIX)
    fun wrap(command: String, mediaType: String = "itv", series: Boolean = false) =
        PREFIX + mediaType + ":" + (if (series) "1:" else "0:") + command

    fun client(portal: String, mac: String): StalkerClient =
        clients.getOrPut("${portal.trim().trimEnd('/')}|${mac.trim().uppercase()}") { StalkerClient(portal, mac) }

    /** Resolve short-lived live/VOD/episode links only when playback starts. */
    fun resolve(profile: Profile, pendingUrl: String): String {
        val payload = pendingUrl.removePrefix(PREFIX)
        val parts = payload.split(":", limit = 3)
        val mediaType = parts.getOrNull(0)?.takeIf { it in setOf("itv", "vod", "series") } ?: "itv"
        val isSeries = parts.getOrNull(1) == "1"
        val command = if (parts.size == 3) parts[2] else payload
        return client(profile.url, profile.mac).createLink(command, mediaType, isSeries)
    }
}
