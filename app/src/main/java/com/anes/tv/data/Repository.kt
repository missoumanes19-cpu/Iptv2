package com.anes.tv.data

import android.content.Context
import android.net.Uri
import com.anes.tv.R
import com.anes.tv.features.StalkerLinks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.File

class Repository(context: Context, val store: Store) {
    private val app = context.applicationContext
    val client = buildHttpClient(store)
    private val cacheRoot get() = File(app.cacheDir, "sources").also { it.mkdirs() }
    private val profileCaches = java.util.concurrent.ConcurrentHashMap<String, DiskCache>()
    private fun cacheFor(profile: Profile) = profileCaches.getOrPut(sha1(profile.key)) {
        DiskCache(File(cacheRoot, sha1(profile.key)))
    }
    private val verifyCache = DiskCache(File(app.cacheDir, "verify"))
    val xtream = XtreamApi(client, verifyCache)
    private val xtreamApis = java.util.concurrent.ConcurrentHashMap<String, XtreamApi>()
    private fun xtreamFor(profile: Profile) = xtreamApis.getOrPut(sha1(profile.key)) { XtreamApi(client, cacheFor(profile)) }

    /** True when a list was shown from an older saved copy because its server could not be reached. */
    @Volatile var servedStale = false
    fun takeStale(): Boolean {
        val v = servedStale || xtream.servedStale || xtreamApis.values.any { it.servedStale }
        servedStale = false
        xtream.servedStale = false
        xtreamApis.values.forEach { it.servedStale = false }
        return v
    }

    private val m3uDir get() = File(app.filesDir, "m3u").also { it.mkdirs() }
    private fun fileFor(p: Profile) = File(m3uDir, p.url.removePrefix("file:") + ".m3u")

    suspend fun verifyXtream(host: String, user: String, pass: String) {
        xtream.login(host, user, pass)
    }

    suspend fun load(profile: Profile, kind: Kind, force: Boolean, onProgress: ((Int) -> Unit)? = null): List<Channel> = when (profile.type) {
        ProfileType.XTREAM -> xtreamFor(profile).streams(
            profile.host, profile.user, profile.pass, kind,
            liveExt = store.liveFormat.takeIf { it == "m3u8" } ?: "ts",
            uncategorized = app.getString(R.string.uncategorized),
            force = force,
            onProgress = onProgress,
        )
        ProfileType.M3U_URL -> if (kind == Kind.SERIES) emptyList() else m3uFromUrl(profile, force, onProgress).ofKind(kind)
        ProfileType.M3U_FILE -> if (kind == Kind.SERIES) emptyList() else m3uFromFile(profile).ofKind(kind)
        ProfileType.STALKER -> stalkerContent(profile, kind, force, onProgress)
    }

    suspend fun episodes(profile: Profile, seriesId: String, onProgress: ((Int) -> Unit)? = null): List<Channel> =
        if (profile.type == ProfileType.STALKER) stalkerEpisodes(profile, seriesId, onProgress)
        else xtreamFor(profile).episodes(profile.host, profile.user, profile.pass, seriesId,
            seasonLabel = { app.getString(R.string.season_fmt, it) }, onProgress = onProgress)



    /** Downloads XMLTV automatically for sources which publish a standard guide URL. */
    suspend fun downloadEpg(profile: Profile): List<EpgItem> = withContext(Dispatchers.IO) {
        val epgUrl = when (profile.type) {
            ProfileType.XTREAM -> {
                val base = profile.host.trimEnd('/').toHttpUrlOrNull() ?: throw UserError(R.string.err_host_invalid)
                base.newBuilder().encodedPath(base.encodedPath.trimEnd('/') + "/xmltv.php")
                    .addQueryParameter("username", profile.user).addQueryParameter("password", profile.pass).build()
            }
            ProfileType.M3U_URL -> {
                val playlist = profile.url.toHttpUrlOrNull() ?: return@withContext emptyList()
                // Only the #EXTM3U header is needed: do not download the whole playlist again.
                val header = client.newCall(Request.Builder().url(playlist).build()).execute().use { r ->
                    r.body?.byteStream()?.bufferedReader()?.let { reader ->
                        generateSequence { reader.readLine() }.take(5)
                            .firstOrNull { it.contains("#EXTM3U", true) }
                    }.orEmpty()
                }
                guideUrl(header) ?: return@withContext emptyList()
            }
            ProfileType.M3U_FILE -> {
                val file = fileFor(profile)
                if (!file.exists()) return@withContext emptyList()
                val header = file.useLines { lines -> lines.firstOrNull { it.contains("#EXTM3U", true) }.orEmpty() }
                guideUrl(header) ?: return@withContext emptyList()
            }
            // Stalker portals have no bulk guide: it is requested per channel.
            ProfileType.STALKER -> return@withContext emptyList()
        }
        // Parsed while downloading, so a large guide does not have to fit in memory.
        client.newCall(Request.Builder().url(epgUrl).build()).execute().use { r ->
            val body = r.body
            if (!r.isSuccessful || body == null) throw java.io.IOException("EPG HTTP ${r.code}")
            val input = java.io.BufferedInputStream(body.byteStream())
            input.mark(2)
            val gzip = input.read() == 0x1f && input.read() == 0x8b
            input.reset()
            val now = System.currentTimeMillis() / 1000
            com.anes.tv.features.XmlTvEpg.parse(
                if (gzip) java.util.zip.GZIPInputStream(input) else input,
                fromSec = now - 6 * 3600, toSec = now + 48 * 3600,
            )
        }
    }

    /** An external XMLTV guide, returned under the lookup key of each [channels] entry it matches. */
    suspend fun fileEpg(file: File, channels: List<Channel>): Map<String, List<EpgItem>> = withContext(Dispatchers.IO) {
        file.inputStream().use { readGuide(it, channels) }
    }

    /** Saves a guide to disk; the old copy stays if the new download fails or is not a guide. */
    suspend fun downloadGuide(url: String, target: File) = withContext(Dispatchers.IO) {
        val tmp = File(target.path + ".tmp")
        try {
            client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                val body = r.body
                if (!r.isSuccessful || body == null) throw java.io.IOException("EPG HTTP ${r.code}")
                tmp.outputStream().use { body.byteStream().copyTo(it) }
            }
            val gzip = tmp.inputStream().use { it.read() == 0x1f && it.read() == 0x8b }
            if (!gzip || !tmp.renameTo(target)) throw java.io.IOException("EPG file invalid")
        } finally {
            tmp.delete()
        }
    }

    private fun readGuide(stream: java.io.InputStream, channels: List<Channel>): Map<String, List<EpgItem>> {
            val input = java.io.BufferedInputStream(stream)
            input.mark(2)
            val gzip = input.read() == 0x1f && input.read() == 0x8b
            input.reset()
            val names = HashMap<String, MutableList<String>>()
            // Channels come before programmes in XMLTV, so the links are made at the first programme.
            val links by lazy {
                val index = com.anes.tv.features.EpgMatcher.Index(names)
                channels.mapNotNull { c ->
                    index.match(c.name, c.epgId)?.let { it to (c.epgId?.takeIf(String::isNotBlank) ?: c.id) }
                }.groupBy({ it.first }, { it.second })
            }
            val now = System.currentTimeMillis() / 1000
            val items = com.anes.tv.features.XmlTvEpg.parse(
                if (gzip) java.util.zip.GZIPInputStream(input) else input,
                fromSec = now - 6 * 3600, toSec = now + 48 * 3600,
                names = names, keep = { it in links },
            )
            val byGuide = items.groupBy { it.channelId }
            return buildMap {
                byGuide.forEach { (guideId, list) -> links[guideId]?.forEach { key -> put(key, list) } }
            }
    }

    /** First guide address in a playlist header (url-tvg may list several, separated by commas). */
    private fun guideUrl(header: String) =
        Regex("""(?:url-tvg|x-tvg-url)\s*=\s*(?:"([^"]+)"|'([^']+)'|(\S+))""", RegexOption.IGNORE_CASE)
            .find(header)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }
            ?.split(',')?.firstNotNullOfOrNull { it.trim().toHttpUrlOrNull() }

    /** M3U lists mix live streams and movies: keep the part the section asks for. */
    private fun List<Channel>.ofKind(kind: Kind): List<Channel> {
        val part = filter { it.kind == kind }
        if (part.isNotEmpty()) return part
        // A playlist made only of video-file links is still a channel list.
        if (kind == Kind.LIVE && isNotEmpty()) return this
        throw UserError(R.string.err_no_channels)
    }

    private suspend fun stalkerContent(profile: Profile, kind: Kind, force: Boolean, onProgress: ((Int) -> Unit)?): List<Channel> = withContext(Dispatchers.IO) {
        val disk = cacheFor(profile)
        val cacheKey = "stalker:${profile.key}:${kind.name}"
        val cached = if (force) null else disk.get(cacheKey)
        if (cached != null) {
            onProgress?.invoke(100)
            val array = org.json.JSONArray(cached)
            return@withContext (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let { Channel.fromJson(it) } }
        }
        val client = StalkerLinks.client(profile.url, profile.mac)
        onProgress?.invoke(5)
        val rows = try {
            when (kind) {
                Kind.LIVE -> client.loadChannels()
                Kind.VOD -> client.loadVod("vod")
                Kind.SERIES -> client.loadVod("series")
            }
        } catch (e: Exception) {
            val stale = disk.getStale(cacheKey) ?: throw e
            onProgress?.invoke(100)
            val array = org.json.JSONArray(stale)
            return@withContext (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let { Channel.fromJson(it) } }
        }
        onProgress?.invoke(85)
        val root = client.root()
        val channels = rows.mapNotNull { row ->
            val id = row.optString("id").ifBlank { row.optString("ch_id") }.ifBlank { row.optString("series_id") }
            val name = row.optString("name").ifBlank { row.optString("title") }
            val cmd = row.optString("cmd").ifBlank { row.optString("stream_url") }
            if (id.isBlank() || name.isBlank() || (kind != Kind.SERIES && cmd.isBlank())) return@mapNotNull null
            var logo = row.optString("logo").ifBlank { row.optString("screenshot_uri") }.ifBlank { row.optString("cover") }
            if (logo.startsWith("/")) logo = root + logo
            val group = row.optString("genre_title").ifBlank { row.optString("category_name") }
                .ifBlank { row.optString("tv_genre_title") }.ifBlank { app.getString(R.string.uncategorized) }
            val type = if (kind == Kind.LIVE) "itv" else "vod"
            Channel(id, name, group, logo, if (kind == Kind.SERIES) "" else StalkerLinks.wrap(cmd, type),
                epgId = row.optString("xmltv_id").ifBlank { null }, kind = kind)
        }
        onProgress?.invoke(100)
        if (channels.isEmpty() && kind == Kind.LIVE) throw IllegalStateException("لم يعرض Portal قنوات قابلة للتشغيل")
        val json = org.json.JSONArray()
        channels.forEach { json.put(it.toJson()) }
        disk.put(cacheKey, json.toString())
        channels
    }

    private suspend fun stalkerEpisodes(profile: Profile, seriesId: String, onProgress: ((Int) -> Unit)?): List<Channel> = withContext(Dispatchers.IO) {
        val disk = cacheFor(profile)
        val cacheKey = "stalker:${profile.key}:episodes:$seriesId"
        disk.get(cacheKey)?.let { cached ->
            onProgress?.invoke(100)
            val array = org.json.JSONArray(cached)
            return@withContext (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let { Channel.fromJson(it) } }
        }
        val client = StalkerLinks.client(profile.url, profile.mac)
        onProgress?.invoke(10)
        val rows = client.loadSeriesEpisodes(seriesId)
        val root = client.root()
        val result = rows.mapNotNull { row ->
            val id = row.optString("id").ifBlank { row.optString("episode_id") }
            val name = row.optString("name").ifBlank { row.optString("title") }
            val cmd = row.optString("cmd").ifBlank { row.optString("stream_url") }
            if (name.isBlank() || cmd.isBlank()) return@mapNotNull null
            var logo = row.optString("screenshot_uri").ifBlank { row.optString("logo") }
            if (logo.startsWith("/")) logo = root + logo
            Channel(id.ifBlank { "$seriesId-${name.hashCode()}" }, name,
                row.optString("season_name").ifBlank { row.optString("season" ) }, logo,
                StalkerLinks.wrap(cmd, "vod", true), kind = Kind.VOD)
        }
        onProgress?.invoke(100)
        val json = org.json.JSONArray()
        result.forEach { json.put(it.toJson()) }
        disk.put(cacheKey, json.toString())
        result
    }

    private suspend fun m3uFromUrl(profile: Profile, force: Boolean, onProgress: ((Int) -> Unit)? = null): List<Channel> {
        val http = profile.url.toHttpUrlOrNull() ?: throw UserError(R.string.err_host_invalid)
        val cache = cacheFor(profile)
        val key = "m3u:${profile.key}:${http}"
        val cached = if (force) null else cache.get(key)
        if (cached != null) onProgress?.invoke(100)
        var fresh = cached == null
        val text = cached ?: try {
            client.fetchText(http, onProgress)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Playlist host unreachable: keep working with the last saved copy.
            val old = if (e is UserError && e.res == R.string.err_auth) null else cache.getStale(key)
            if (old == null) throw e
            servedStale = true
            fresh = false
            onProgress?.invoke(100)
            old
        }
        val list = withContext(Dispatchers.Default) { M3uParser.parse(text) }
        if (list.isEmpty()) throw UserError(R.string.err_no_channels)
        if (cached == null && fresh) cache.put(key, text)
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

    fun clearCache() {
        cacheRoot.listFiles()?.forEach { it.deleteRecursively() }
        verifyCache.clear()
        profileCaches.clear()
        xtreamApis.clear()
    }
}
