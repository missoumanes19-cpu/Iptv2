package com.anes.tv.data

import org.json.JSONArray
import org.json.JSONObject

/** Pure JSON -> model conversion for the Xtream Codes API (unit-testable). */
object XtreamParsers {

    private fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key)

    fun categories(arr: JSONArray): List<Category> =
        (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let { Category(it.str("category_id"), it.str("category_name")) }
        }

    fun streams(
        arr: JSONArray,
        host: String,
        user: String,
        pass: String,
        kind: Kind,
        liveExt: String,
        categoryNames: Map<String, String>,
        uncategorized: String,
    ): List<Channel> {
        val out = ArrayList<Channel>(arr.length())
        for (i in 0 until arr.length()) {
            val e = arr.optJSONObject(i) ?: continue
            val id = e.str("stream_id").ifEmpty { e.str("series_id") }
            if (id.isEmpty()) continue
            val url = when (kind) {
                Kind.LIVE -> "$host/live/$user/$pass/$id.$liveExt"
                Kind.VOD -> "$host/movie/$user/$pass/$id.${e.str("container_extension").ifEmpty { "mp4" }}"
                Kind.SERIES -> ""
            }
            out.add(
                Channel(
                    id = id,
                    name = e.str("name"),
                    group = categoryNames[e.str("category_id")] ?: uncategorized,
                    logo = e.str("stream_icon").ifEmpty { e.str("cover") },
                    url = url,
                    epgId = e.str("epg_channel_id").ifEmpty { null },
                    kind = kind,
                )
            )
        }
        return out
    }

    /** Flattens `get_series_info` into episodes grouped by season label, ordered by season/episode. */
    fun episodes(
        info: JSONObject,
        host: String,
        user: String,
        pass: String,
        seasonLabel: (String) -> String,
    ): List<Channel> {
        val raw = info.opt("episodes")
        val bySeason = LinkedHashMap<String, JSONArray>()
        when (raw) {
            is JSONObject -> raw.keys().forEach { k -> raw.optJSONArray(k)?.let { bySeason[k] = it } }
            is JSONArray -> for (i in 0 until raw.length()) raw.optJSONArray(i)?.let { bySeason[(i + 1).toString()] = it }
            else -> return emptyList()
        }
        val result = ArrayList<Channel>()
        val seasons = bySeason.keys.sortedWith(compareBy({ it.toIntOrNull() ?: Int.MAX_VALUE }, { it }))
        for (season in seasons) {
            val list = bySeason.getValue(season)
            val items = (0 until list.length()).mapNotNull { list.optJSONObject(it) }
                .sortedBy { it.str("episode_num").toIntOrNull() ?: Int.MAX_VALUE }
            for (item in items) {
                val id = item.str("id")
                if (id.isEmpty()) continue
                val ext = item.str("container_extension").ifEmpty { "mp4" }
                val title = item.str("title").ifEmpty { item.str("name") }.ifEmpty { "Episode $id" }
                val image = item.optJSONObject("info")?.let { if (it.isNull("movie_image")) "" else it.optString("movie_image") }.orEmpty()
                result.add(
                    Channel(
                        id = id,
                        name = title,
                        group = seasonLabel(season),
                        logo = image,
                        url = "$host/series/$user/$pass/$id.$ext",
                        kind = Kind.VOD,
                    )
                )
            }
        }
        return result
    }
}
