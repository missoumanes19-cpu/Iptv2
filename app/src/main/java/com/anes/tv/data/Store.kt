package com.anes.tv.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

const val DEFAULT_UA = "VLC/3.0.20 LibVLC/3.0.20"
private const val MAX_PROFILES = 200

/** Settings, saved servers, favorites and resume positions (SharedPreferences). */
class Store(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("anes_tv", Context.MODE_PRIVATE)

    var userAgent: String
        get() = sp.getString("ua", null)?.takeIf { it.isNotBlank() } ?: DEFAULT_UA
        set(v) { sp.edit().putString("ua", v).apply() }

    /** "ts" or "m3u8" — extension used for Xtream live URLs. */
    var liveFormat: String
        get() = sp.getString("live_fmt", "ts") ?: "ts"
        set(v) { sp.edit().putString("live_fmt", v).apply() }

    var bufferSeconds: Int
        get() = sp.getInt("buffer_s", 30)
        set(v) { sp.edit().putInt("buffer_s", v).apply() }

    var paletteId: String
        get() = sp.getString("palette", "purple") ?: "purple"
        set(v) { sp.edit().putString("palette", v).apply() }

    var activeKey: String?
        get() = sp.getString("active", null)
        set(v) { sp.edit().putString("active", v).apply() }

    // ---- profiles ----
    fun profiles(): List<Profile> = readObjects("profiles").mapNotNull { Profile.fromJson(it) }

    fun saveProfile(p: Profile) {
        val list = profiles().filter { it.key != p.key }.toMutableList()
        list.add(0, p)
        writeObjects("profiles", list.take(MAX_PROFILES).map { it.toJson() })
    }

    fun deleteProfile(p: Profile) {
        writeObjects("profiles", profiles().filter { it.key != p.key }.map { it.toJson() })
        if (activeKey == p.key) activeKey = null
    }

    // ---- favorites ----
    fun favorites(): List<Channel> = readObjects("favorites").map { Channel.fromJson(it) }

    /** @return true when the channel was added, false when it was removed. */
    fun toggleFavorite(ch: Channel): Boolean {
        val list = favorites().toMutableList()
        val i = list.indexOfFirst { it.favKey == ch.favKey }
        val added = i < 0
        if (added) list.add(0, ch) else list.removeAt(i)
        writeObjects("favorites", list.map { it.toJson() })
        return added
    }

    // ---- recently watched ----
    fun history(): List<Channel> = readObjects("history").map { Channel.fromJson(it) }

    fun addHistory(ch: Channel) {
        val list = history().filter { it.favKey != ch.favKey }.toMutableList()
        list.add(0, ch)
        writeObjects("history", list.take(100).map { it.toJson() })
    }

    // ---- resume positions ----
    fun position(url: String): Long = sp.getLong("pos_${url.hashCode()}", 0L)

    fun setPosition(url: String, ms: Long) {
        val k = "pos_${url.hashCode()}"
        sp.edit().apply { if (ms <= 0) remove(k) else putLong(k, ms) }.apply()
    }

    private fun readObjects(key: String): List<JSONObject> {
        val raw = sp.getString(key, null) ?: return emptyList()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).mapNotNull { a.optJSONObject(it) }
        } catch (e: JSONException) {
            emptyList()
        }
    }

    private fun writeObjects(key: String, items: List<JSONObject>) {
        val a = JSONArray()
        items.forEach { a.put(it) }
        sp.edit().putString(key, a.toString()).apply()
    }
}
