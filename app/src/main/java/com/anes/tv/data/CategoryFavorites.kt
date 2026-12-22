package com.anes.tv.data

import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Auto-scan favorites, one list per category. They live apart from the manual favorites
 * (Store.favorites), which are never modified here. Uniqueness is by favKey (the stream URL).
 */
class CategoryFavorites(private val store: Store) {
    private fun key(c: ChannelCategory) = "autofav_${c.name}"

    fun load(c: ChannelCategory): List<Channel> {
        val text = store.getJson(key(c)) ?: return emptyList()
        return try {
            val arr = JSONArray(text)
            (0 until arr.length()).mapNotNull { i ->
                try {
                    arr.optJSONObject(i)?.let { Channel.fromJson(it) }
                } catch (_: Exception) {
                    null
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Adds the channels whose URL is not in this category yet. Returns the channels that were really added. */
    fun merge(c: ChannelCategory, incoming: List<Channel>): List<Channel> {
        val current = load(c).toMutableList()
        val seen = current.mapTo(HashSet()) { it.favKey }
        val added = ArrayList<Channel>()
        for (ch in incoming) {
            if (ch.favKey.isEmpty() || !seen.add(ch.favKey)) continue
            val item = ch.copy(category = c, isFavorite = true)
            current.add(item)
            added.add(item)
        }
        if (added.isNotEmpty()) save(c, current)
        return added
    }

    fun remove(c: ChannelCategory, favKey: String) {
        save(c, load(c).filter { it.favKey != favKey })
    }

    fun clear(c: ChannelCategory) = save(c, emptyList())

    private fun save(c: ChannelCategory, list: List<Channel>) {
        store.putJson(key(c), JSONArray(list.map { it.toJson() }).toString())
    }
}

object CategoryScanner {

    class OnlineResult(val items: List<Channel>, val failedSources: Int)

    /** Local scan: every channel already loaded in the app, classified and filtered to one category. */
    fun localScan(all: List<Channel>, c: ChannelCategory, appLang: String): List<Channel> {
        val found = all.asSequence()
            .map(SmartClassifier::classify)
            .filter { it.category == c }
            .distinctBy { it.favKey }
            .toList()
        return LanguageSorter.sort(found, appLang)
    }

    /**
     * Online scan: downloads every source (M3U or JSON), classifies the channels with the same engine
     * and returns the matches for preview. A failing source is counted, never fatal.
     */
    suspend fun onlineScan(
        client: OkHttpClient,
        sources: List<String>,
        c: ChannelCategory,
        appLang: String,
    ): OnlineResult {
        val collected = ArrayList<Channel>()
        var failed = 0
        for (src in sources) {
            val url = src.trim().toHttpUrlOrNull()
            if (url == null) {
                failed++
                continue
            }
            try {
                collected.addAll(parsePlaylist(client.fetchText(url)))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed++
            }
        }
        val matches = collected.asSequence()
            .map(SmartClassifier::classify)
            .filter { it.category == c }
            .distinctBy { it.favKey }
            .toList()
        return OnlineResult(LanguageSorter.sort(matches, appLang), failed)
    }

    /** Downloads every online source once and returns all channels found. Failing sources are skipped. */
    suspend fun fetchAll(client: OkHttpClient, sources: List<String>): List<Channel> {
        val out = ArrayList<Channel>()
        for (src in sources) {
            val url = src.trim().toHttpUrlOrNull() ?: continue
            try {
                out.addAll(parsePlaylist(client.fetchText(url)))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // skip this source
            }
        }
        return out
    }

    /** Classifies every channel once and groups the matches by category (OTHER is dropped). */
    fun groupByCategory(all: List<Channel>, appLang: String): Map<ChannelCategory, List<Channel>> {
        val groups = HashMap<ChannelCategory, MutableList<Channel>>()
        for (ch in all) {
            val c = SmartClassifier.classify(ch)
            if (c.category == ChannelCategory.OTHER) continue
            groups.getOrPut(c.category) { ArrayList() }.add(c)
        }
        return groups.mapValues { (_, list) -> LanguageSorter.sort(list.distinctBy { it.favKey }, appLang) }
    }

    /** Accepts an M3U playlist, or a JSON array (or {"channels": [...]}) of {name, url, group, logo}. */
    fun parsePlaylist(body: String): List<Channel> {
        val text = body.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        if (text.startsWith("#EXTM3U", ignoreCase = true) || text.contains("#EXTINF", ignoreCase = true)) {
            return M3uParser.parse(text)
        }
        return try {
            val arr = when (val root = JSONTokener(text).nextValue()) {
                is JSONArray -> root
                is JSONObject -> root.optJSONArray("channels") ?: JSONArray()
                else -> JSONArray()
            }
            (0 until arr.length()).mapNotNull { i ->
                try {
                    val o: JSONObject = arr.optJSONObject(i) ?: return@mapNotNull null
                    val url = o.optString("url")
                    if (url.isEmpty()) return@mapNotNull null
                    Channel(
                        id = sha1(url),
                        name = o.optString("name").ifEmpty { url.substringAfterLast('/') },
                        group = o.optString("group").ifEmpty { "Other" },
                        logo = o.optString("logo"),
                        url = url,
                        epgId = o.optString("epgId").ifEmpty { null },
                        kind = M3uParser.kindOf(url),
                    )
                } catch (_: Exception) {
                    null
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
