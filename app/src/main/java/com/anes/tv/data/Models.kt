package com.anes.tv.data

import org.json.JSONObject

enum class Kind { LIVE, VOD, SERIES }

enum class ChannelCategory { SPORTS, MOVIES, MUSIC, KIDS, QURAN, NEWS, DOCUMENTARY, OTHER }

enum class ChannelLanguage { AR, FR, EN, OTHER }

data class Channel(
    val id: String,
    val name: String,
    val group: String,
    val logo: String,
    val url: String,
    val epgId: String? = null,
    val kind: Kind = Kind.LIVE,
    /** Filled by SmartClassifier from name/group/tvg-id. Derived, so it is not written to the JSON cache. */
    val category: ChannelCategory = ChannelCategory.OTHER,
    val language: ChannelLanguage = ChannelLanguage.OTHER,
    val isFavorite: Boolean = false,
) {
    /** Stable key for favorites. Series have no stream URL, so they use their id. */
    val favKey: String get() = if (url.isNotEmpty()) url else "series:$id"

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("group", group).put("logo", logo)
        .put("url", url).put("epgId", epgId ?: "").put("kind", kind.name)

    companion object {
        fun fromJson(o: JSONObject): Channel = Channel(
            id = o.optString("id"),
            name = o.optString("name"),
            group = o.optString("group"),
            logo = o.optString("logo"),
            url = o.optString("url"),
            epgId = o.optString("epgId").ifEmpty { null },
            kind = runCatching { Kind.valueOf(o.optString("kind")) }.getOrDefault(Kind.LIVE),
        )
    }
}

data class Category(val id: String, val name: String)

data class EpgItem(val title: String, val startSec: Long, val endSec: Long, val channelId: String = "", val detail: String = "")

enum class ProfileType { XTREAM, M3U_URL, M3U_FILE, STALKER }

data class Profile(
    val type: ProfileType,
    val name: String,
    val host: String = "",
    val user: String = "",
    val pass: String = "",
    val url: String = "",
    val mac: String = "",
) {
    val key: String
        get() = "${type.name}|${if (type == ProfileType.XTREAM) host else url}|${if (type == ProfileType.STALKER) mac else user}"

    fun toJson(): JSONObject = JSONObject()
        .put("type", type.name).put("name", name).put("host", host)
        .put("user", user).put("pass", pass).put("url", url).put("mac", mac)

    companion object {
        fun fromJson(o: JSONObject): Profile? {
            val type = runCatching { ProfileType.valueOf(o.optString("type")) }.getOrNull() ?: return null
            return Profile(
                type = type,
                name = o.optString("name"),
                host = o.optString("host"),
                user = o.optString("user"),
                pass = o.optString("pass"),
                url = o.optString("url"),
                mac = o.optString("mac"),
            )
        }
    }
}
