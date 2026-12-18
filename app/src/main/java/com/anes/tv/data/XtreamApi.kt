package com.anes.tv.data

import android.util.Base64
import com.anes.tv.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class XtreamApi(private val client: OkHttpClient, private val cache: DiskCache) {

    /** True when the last list was served from an older saved copy because the server could not be reached. */
    @Volatile var servedStale = false

    private fun action(kind: Kind) = when (kind) {
        Kind.LIVE -> "get_live_streams"
        Kind.VOD -> "get_vod_streams"
        Kind.SERIES -> "get_series"
    }

    private fun categoryAction(kind: Kind) = when (kind) {
        Kind.LIVE -> "get_live_categories"
        Kind.VOD -> "get_vod_categories"
        Kind.SERIES -> "get_series_categories"
    }

    /** Verifies credentials; throws [UserError] when the server rejects them. */
    suspend fun login(host: String, user: String, pass: String): JSONObject {
        val data = call(host, user, pass, "", force = true)
        if (data !is JSONObject || !data.has("user_info")) throw UserError(R.string.err_unexpected)
        val status = data.optJSONObject("user_info")?.optString("status").orEmpty()
        if (status.isNotEmpty() && !status.equals("Active", ignoreCase = true)) {
            throw UserError(R.string.err_account_inactive, status)
        }
        return data
    }

    suspend fun categories(host: String, user: String, pass: String, kind: Kind, force: Boolean = false): List<Category> {
        val arr = call(host, user, pass, categoryAction(kind), force = force) as? JSONArray ?: return emptyList()
        return XtreamParsers.categories(arr)
    }

    suspend fun streams(
        host: String, user: String, pass: String, kind: Kind,
        liveExt: String, uncategorized: String, force: Boolean = false, onProgress: ((Int) -> Unit)? = null,
    ): List<Channel> = coroutineScope {
        // Categories are optional and small; fetch them in parallel with the big list.
        val cats = async {
            try {
                categories(host, user, pass, kind, force)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
        }
        val arr = call(host, user, pass, action(kind), force = force, onProgress = onProgress) as? JSONArray ?: JSONArray()
        val names = cats.await().associate { it.id to it.name }
        withContext(Dispatchers.Default) {
            XtreamParsers.streams(arr, host, user, pass, kind, liveExt, names, uncategorized)
        }
    }

    suspend fun episodes(
        host: String, user: String, pass: String, seriesId: String,
        seasonLabel: (String) -> String, force: Boolean = false, onProgress: ((Int) -> Unit)? = null,
    ): List<Channel> {
        val info = call(host, user, pass, "get_series_info", mapOf("series_id" to seriesId), force, onProgress) as? JSONObject
            ?: return emptyList()
        return XtreamParsers.episodes(info, host, user, pass, seasonLabel)
    }

    suspend fun shortEpg(host: String, user: String, pass: String, streamId: String): List<EpgItem> {
        val obj = call(host, user, pass, "get_short_epg", mapOf("stream_id" to streamId, "limit" to "4"), force = true) as? JSONObject
            ?: return emptyList()
        val arr = obj.optJSONArray("epg_listings") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val e = arr.optJSONObject(i) ?: return@mapNotNull null
            EpgItem(
                title = decode(e.optString("title")),
                startSec = e.optString("start_timestamp").toLongOrNull() ?: 0L,
                endSec = e.optString("stop_timestamp").toLongOrNull() ?: 0L,
            )
        }
    }

    private fun decode(s: String): String = try {
        String(Base64.decode(s, Base64.DEFAULT), Charsets.UTF_8)
    } catch (e: IllegalArgumentException) {
        s
    }

    private suspend fun call(
        host: String, user: String, pass: String, action: String,
        extra: Map<String, String> = emptyMap(), force: Boolean = false, onProgress: ((Int) -> Unit)? = null,
    ): Any {
        val base = "$host/player_api.php".toHttpUrlOrNull() ?: throw UserError(R.string.err_host_invalid)
        val url: HttpUrl = base.newBuilder()
            .addQueryParameter("username", user)
            .addQueryParameter("password", pass)
            .apply {
                if (action.isNotEmpty()) addQueryParameter("action", action)
                extra.forEach { (k, v) -> addQueryParameter(k, v) }
            }
            .build()
        val key = url.toString()
        val cached = if (force) null else cache.get(key)
        if (cached != null) onProgress?.invoke(100)
        // Big lists only: when the server is down, show the last good copy instead of an empty screen.
        val isList = action.startsWith("get_") && action != "get_series_info" && action != "get_short_epg"
        var fresh = cached == null
        val text = cached ?: try {
            client.fetchText(url, onProgress)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val wrongLogin = e is UserError && e.res == R.string.err_auth
            val old = if (isList && !wrongLogin) cache.getStale(key) else null
            if (old == null) throw e
            servedStale = true
            fresh = false
            onProgress?.invoke(100)
            old
        }
        val data = withContext(Dispatchers.Default) { parse(text) }
        validate(data, action)
        if (cached == null && fresh) cache.put(key, text)
        return data
    }

    private fun parse(text: String): Any {
        val t = text.trim().removePrefix("\uFEFF")
        return try {
            if (t.startsWith("[")) JSONArray(t) else JSONObject(t)
        } catch (e: JSONException) {
            throw UserError(R.string.err_invalid_response)
        }
    }

    private fun validate(data: Any, action: String) {
        if (data is JSONObject && data.optJSONObject("user_info")?.optString("auth") == "0") {
            throw UserError(R.string.err_auth)
        }
        val listAction = action.startsWith("get_") && action != "get_series_info" && action != "get_short_epg"
        if (listAction && data !is JSONArray) throw UserError(R.string.err_unexpected)
    }
}
