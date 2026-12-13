package com.anes.tv.data

import android.content.Context
import android.net.Uri
import com.anes.tv.R
import com.anes.tv.features.StalkerClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File

class Repository(context: Context, val store: Store) {
    private val app = context.applicationContext
    val client = buildHttpClient(store)
    val cache = DiskCache(File(app.cacheDir, "http"))
    val xtream = XtreamApi(client, cache)

    private val m3uDir get() = File(app.filesDir, "m3u").also { it.mkdirs() }
    private fun fileFor(p: Profile) = File(m3uDir, p.url.removePrefix("file:") + ".m3u")

    suspend fun verifyXtream(host: String, user: String, pass: String) {
        xtream.login(host, user, pass)
    }

    suspend fun load(profile: Profile, kind: Kind, force: Boolean): List<Channel> = when (profile.type) {
        ProfileType.XTREAM -> xtream.streams(
            profile.host, profile.user, profile.pass, kind,
            liveExt = store.liveFormat.takeIf { it == "m3u8" } ?: "ts",
            uncategorized = app.getString(R.string.uncategorized),
            force = force,
        )
        ProfileType.M3U_URL -> if (kind == Kind.LIVE) m3uFromUrl(profile.url, force) else emptyList()
        ProfileType.M3U_FILE -> if (kind == Kind.LIVE) m3uFromFile(profile) else emptyList()
        ProfileType.STALKER -> if (kind == Kind.LIVE) stalkerChannels(profile) else emptyList()
    }

    suspend fun episodes(profile: Profile, seriesId: String): List<Channel> =
        xtream.episodes(profile.host, profile.user, profile.pass, seriesId,
            seasonLabel = { app.getString(R.string.season_fmt, it) })


    private suspend fun stalkerChannels(profile: Profile): List<Channel> = withContext(Dispatchers.IO) {
        val client = StalkerClient(profile.url, profile.mac)
        val rows = client.loadChannels()
        val channels = rows.mapNotNull { row ->
            val id = row.optString("id").ifBlank { row.optString("ch_id") }
            val name = row.optString("name").ifBlank { row.optString("title") }
            val cmd = row.optString("cmd")
            if (id.isBlank() || name.isBlank() || cmd.isBlank()) return@mapNotNull null
            val logo = row.optString("logo").ifBlank { row.optString("screenshot_uri") }
            val group = row.optString("tv_genre_title").ifBlank { row.optString("genre_title") }
            val stream = runCatching { client.createLink(cmd) }.getOrDefault("")
            if (stream.isBlank()) null else Channel(id, name, group, logo, stream,
                epgId = row.optString("xmltv_id").ifBlank { null }, kind = Kind.LIVE)
        }
        if (channels.isEmpty()) throw IllegalStateException("لم يعرض Portal قنوات قابلة للتشغيل؛ قد يتطلب مزودك معرّف جهاز أو جلسة إضافية")
        channels
    }

    private suspend fun m3uFromUrl(url: String, force: Boolean): List<Channel> {
        val http = url.toHttpUrlOrNull() ?: throw UserError(R.string.err_host_invalid)
        val key = http.toString()
        val cached = if (force) null else cache.get(key)
        val text = cached ?: client.fetchText(http)
        val list = withContext(Dispatchers.Default) { M3uParser.parse(text) }
        if (list.isEmpty()) throw UserError(R.string.err_no_channels)
        if (cached == null) cache.put(key, text)
        return list
    }

    private suspend fun m3uFromFile(p: Profile): List<Channel> = withContext(Dispatchers.IO) {
        val f = fileFor(p)
        if (!f.exists()) throw UserError(R.string.err_file_missing)
        val list = M3uParser.parse(f.readText())
        if (list.isEmpty()) throw UserError(R.string.err_no_channels)
        list
    }

    /** Copies a picked M3U file into app storage and returns a profile pointing at it. */
    suspend fun importM3uFile(uri: Uri, name: String): Profile = withContext(Dispatchers.IO) {
        val content = app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: throw UserError(R.string.err_file_missing)
        if (M3uParser.parse(content).isEmpty()) throw UserError(R.string.err_no_channels)
        val id = sha1(content).take(12)
        File(m3uDir, "$id.m3u").writeText(content)
        Profile(ProfileType.M3U_FILE, name.ifBlank { "M3U" }, url = "file:$id")
    }

    fun deleteProfile(p: Profile) {
        if (p.type == ProfileType.M3U_FILE) fileFor(p).delete()
        store.deleteProfile(p)
    }

    fun clearCache() = cache.clear()
}
