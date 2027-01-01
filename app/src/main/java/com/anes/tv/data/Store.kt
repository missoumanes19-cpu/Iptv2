package com.anes.tv.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

const val DEFAULT_UA = "VLC/3.0.20 LibVLC/3.0.20"
private const val MAX_PROFILES = 200

fun defaultLanguage(): String =
    java.util.Locale.getDefault().language.takeIf { it in setOf("ar", "en", "fr") } ?: "ar"

/** Settings, saved servers, favorites and resume positions (SharedPreferences). */
class Store(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("anes_tv", Context.MODE_PRIVATE)

    var userAgent: String
        get() = sp.getString("ua", null)?.takeIf { it.isNotBlank() } ?: DEFAULT_UA
        set(v) { sp.edit().putString("ua", v).apply() }

    /** "ts" or "m3u8" — extension used for Xtream live URLs. */
    var liveFormat: String
        get() = sp.getString("live_fmt", "auto") ?: "auto"
        set(v) { sp.edit().putString("live_fmt", v).apply() }

    var bufferSeconds: Int
        get() = sp.getInt("buffer_s", 30)
        set(v) { sp.edit().putInt("buffer_s", v).apply() }

    /** Built-in playback engine: EXO (default) or VLC. */
    var playerEngine: String
        get() = if (sp.getString("player_engine", "EXO") == "VLC") "VLC" else "EXO"
        set(v) { sp.edit().putString("player_engine", v).apply() }

    /** Parallel connections per download. */
    var downloadParts: Int
        get() = sp.getInt("download_parts", 4)
        set(v) { sp.edit().putInt("download_parts", v).apply() }

    var language: String
        get() = sp.getString("lang", null) ?: defaultLanguage()
        set(v) { sp.edit().putString("lang", v).apply() }

    var languageChosen: Boolean
        get() = sp.getBoolean("lang_chosen", sp.contains("lang"))
        set(v) { sp.edit().putBoolean("lang_chosen", v).apply() }

    /** "tv" or "phone"; empty until the first-run question is answered. */
    var deviceType: String
        get() = sp.getString("device_type", "") ?: ""
        set(v) { sp.edit().putString("device_type", v).apply() }

    var weakDevice: Boolean
        get() = sp.getBoolean("weak_device", false)
        set(v) { sp.edit().putBoolean("weak_device", v).apply() }

    var adaptiveCache: Boolean
        get() = sp.getBoolean("adaptive_cache", true)
        set(v) { sp.edit().putBoolean("adaptive_cache", v).apply() }

    var autoUpdate: Boolean
        get() = sp.getBoolean("auto_update", true)
        set(v) { sp.edit().putBoolean("auto_update", v).apply() }

    /** Interface size, 0.5..1.5: text, images/icons and boxes (cards) are scaled independently. */
    var uiTextScale: Float
        get() = sp.getFloat("ui_text_scale", 0.7f)
        set(v) { sp.edit().putFloat("ui_text_scale", v).apply() }
    var uiIconScale: Float
        get() = sp.getFloat("ui_icon_scale", 0.8f)
        set(v) { sp.edit().putFloat("ui_icon_scale", v).apply() }
    var uiBoxScale: Float
        get() = sp.getFloat("ui_box_scale", 0.8f)
        set(v) { sp.edit().putFloat("ui_box_scale", v).apply() }

    var translateLang: String
        get() = sp.getString("translate_lang", "ar") ?: "ar"
        set(v) { sp.edit().putString("translate_lang", v).apply() }

    var subtitleSize: Int
        get() = sp.getInt("sub_size", 36)
        set(v) { sp.edit().putInt("sub_size", v).apply() }

    /** RGB text color */
    var subtitleColor: Int
        get() = sp.getInt("sub_color", 0xFFFFFF)
        set(v) { sp.edit().putInt("sub_color", v).apply() }

    /** "github" for the built-in online server (its details are hidden), "custom" for anything the user added. */
    var serverType: String
        get() = sp.getString("server_type", "custom") ?: "custom"
        set(v) { sp.edit().putString("server_type", v).apply() }

    /** Optional e-mail sent to the translation service: it raises the free daily quota. */
    var translateEmail: String
        get() = sp.getString("translate_email", "") ?: ""
        set(v) { sp.edit().putString("translate_email", v.trim()).apply() }

    /** Smart preload: prepares a translated subtitle in the background while a movie plays. */
    var smartSub: Boolean
        get() = sp.getBoolean("smart_sub", false)
        set(v) { sp.edit().putBoolean("smart_sub", v).apply() }

    /** Language of the subtitle saved with each download: "off" or an ISO code. */
    var downloadSubLang: String
        get() = sp.getString("dl_sub_lang", "off") ?: "off"
        set(v) { sp.edit().putString("dl_sub_lang", v).apply() }

    /** OpenSubtitles account (free). The API key comes from opensubtitles.com. */
    var osApiKey: String
        get() = sp.getString("os_api_key", "") ?: ""
        set(v) { sp.edit().putString("os_api_key", v).apply() }
    var osUser: String
        get() = sp.getString("os_user", "") ?: ""
        set(v) { sp.edit().putString("os_user", v).apply() }
    var osPass: String
        get() = sp.getString("os_pass", "") ?: ""
        set(v) { sp.edit().putString("os_pass", v).apply() }

    /** Optional sports-data keys typed by the user. They stay on the device and are never built into the APK. */
    var apiFootballKey: String
        get() = sp.getString("apifootball_key", "") ?: ""
        set(v) { sp.edit().putString("apifootball_key", v.trim()).apply() }
    var sportApiKey: String
        get() = sp.getString("sportapi_key", "") ?: ""
        set(v) { sp.edit().putString("sportapi_key", v.trim()).apply() }
    var footballDataKey: String
        get() = sp.getString("footballdata_key", "") ?: ""
        set(v) { sp.edit().putString("footballdata_key", v.trim()).apply() }

    /** ARGB background color; the alpha byte is the opacity */
    var subtitleBg: Int
        get() = sp.getInt("sub_bg", 0x80000000.toInt())
        set(v) { sp.edit().putInt("sub_bg", v).apply() }

    /** auto | hardware | software */
    var decodeMode: String
        get() = sp.getString("decode_mode", "auto") ?: "auto"
        set(v) { sp.edit().putString("decode_mode", v).apply() }

    /** contain | cover | stretch | original | 16_9 | 4_3 */
    var aspect: String
        get() = sp.getString("aspect", "contain") ?: "contain"
        set(v) { sp.edit().putString("aspect", v).apply() }

    /** glass | classic | minimal: look of the player control panel */
    private val controlKey get() = when (uiStyle) { "premium" -> "premium_control_style"; "guide" -> "guide_control_style"; else -> "control_style" }
    var controlStyle: String
        get() = sp.getString(controlKey, null) ?: when (uiStyle) {
            "premium" -> "premium"
            "guide" -> "guide"
            "horizon" -> "orbit"
            else -> "glass"
        }
        set(v) { sp.edit().putString(controlKey, v).apply() }

    var autoFrameRate: Boolean
        get() = sp.getBoolean("auto_frame_rate", false)
        set(v) { sp.edit().putBoolean("auto_frame_rate", v).apply() }

    /** Noise and block smoothing, without colour changes. */
    var cleanPicture: Boolean
        get() = sp.getBoolean("clean_picture", false)
        set(v) { sp.edit().putBoolean("clean_picture", v).apply() }

    /** off | vivid | cinema */
    var pictureMode: String
        get() = sp.getString("picture_mode", "off") ?: "off"
        set(v) { sp.edit().putString("picture_mode", v).apply() }

    var cacheMb: Int
        get() = sp.getInt("cache_mb", 64)
        set(v) { sp.edit().putInt("cache_mb", v).apply() }

    /** Seconds buffered before playback starts (0 = default). */
    var prebufferSeconds: Int
        get() = sp.getInt("prebuffer_s", 0)
        set(v) { sp.edit().putInt("prebuffer_s", v).apply() }

    var translateConsent: Boolean
        get() = sp.getBoolean("translate_consent_google_memory_v2", false)
        set(v) { sp.edit().putBoolean("translate_consent_google_memory_v2", v).apply() }

    var paletteId: String
        get() = sp.getString("palette", "purple") ?: "purple"
        set(v) { sp.edit().putString("palette", v).apply() }

    var silverLive: Boolean
        get() = sp.getBoolean("silver_live", false) // off on first run; the user turns it on
        set(v) { sp.edit().putBoolean("silver_live", v).apply() }

    var uiStyle: String
        get() = sp.getString("ui_style", null)?.takeIf { it in setOf("classic", "premium", "cinema", "guide") } ?: "horizon"
        set(v) { sp.edit().putString("ui_style", if (v in setOf("classic", "premium", "cinema", "guide")) v else "horizon").apply() }

    var activeKey: String?
        get() = sp.getString("active", null)
        set(v) { sp.edit().putString("active", v).apply() }

    /** Small JSON blobs owned by other classes (they live in the same prefs file, so backups include them). */
    fun getJson(key: String): String? = sp.getString(key, null)

    fun putJson(key: String, value: String?) {
        sp.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }

    // ---- physically separated profile inventories ----
    private fun profileBucket(type: ProfileType) = "profiles_${type.name.lowercase()}"
    fun onlineProfiles(): List<Profile> = readObjects("profiles_online").mapNotNull { Profile.fromJson(it) }

    /** Legacy profiles are read for migration; new profiles are written to a type-specific bucket. */
    fun profiles(): List<Profile> {
        val all = ArrayList<Profile>()
        all += readObjects("profiles").mapNotNull { Profile.fromJson(it) }
        ProfileType.values().forEach { type -> all += readObjects(profileBucket(type)).mapNotNull { Profile.fromJson(it) } }
        all += onlineProfiles()
        return all.distinctBy { it.key }.take(MAX_PROFILES)
    }

    fun saveProfile(p: Profile, online: Boolean = false) {
        val bucket = if (online) "profiles_online" else profileBucket(p.type)
        val list = readObjects(bucket).mapNotNull { Profile.fromJson(it) }.filter { it.key != p.key }.toMutableList()
        list.add(0, p)
        writeObjects(bucket, list.take(MAX_PROFILES).map { it.toJson() })
    }

    fun deleteProfile(p: Profile) {
        listOf("profiles", "profiles_online", *ProfileType.values().map { profileBucket(it) }.toTypedArray()).forEach { bucket ->
            val remaining = readObjects(bucket).mapNotNull { Profile.fromJson(it) }.filter { it.key != p.key }
            writeObjects(bucket, remaining.map { it.toJson() })
        }
        if (activeKey == p.key) activeKey = null
    }

    // ---- per-profile inventory snapshots ----
    fun recordInventory(profile: Profile, kind: Kind, count: Int, updatedAt: Long = System.currentTimeMillis()) {
        val key = "inventory_${sha1(profile.key)}_${kind.name.lowercase()}"
        putJson(key, JSONObject().put("count", count).put("updatedAt", updatedAt).toString())
    }

    fun inventorySummary(profile: Profile): String {
        fun count(kind: Kind): Int = try {
            JSONObject(getJson("inventory_${sha1(profile.key)}_${kind.name.lowercase()}") ?: "{}").optInt("count", 0)
        } catch (_: Exception) { 0 }
        return "قنوات ${count(Kind.LIVE)} • أفلام ${count(Kind.VOD)} • مسلسلات ${count(Kind.SERIES)}"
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
    fun position(url: String): Long = try {
        sp.getLong("pos_${url.hashCode()}", 0L)
    } catch (e: ClassCastException) {
        0L
    }

    fun setPosition(url: String, ms: Long) {
        val k = "pos_${url.hashCode()}"
        sp.edit().apply { if (ms <= 0) remove(k) else putLong(k, ms) }.apply()
    }

    /** Export all app preferences for encrypted local backup. */
    fun exportSnapshot(): String {
        val root = JSONObject()
        sp.all.forEach { (key, value) ->
            when (value) {
                is String, is Boolean, is Int, is Long, is Float -> root.put(key, value)
                is Set<*> -> root.put(key, JSONArray(value.filterIsInstance<String>()))
            }
        }
        return root.toString()
    }

    /** Restore a previously validated snapshot. The caller must decrypt/authenticate it first. */
    fun restoreSnapshot(json: String) {
        val root = JSONObject(json)
        val editor = sp.edit().clear()
        val keys = root.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = root.opt(key)
            when (value) {
                is String -> editor.putString(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Int -> if (key.startsWith("pos_")) editor.putLong(key, value.toLong()) else editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Double -> editor.putFloat(key, value.toFloat())
                is JSONArray -> editor.putStringSet(key, (0 until value.length()).map { value.optString(it) }.toSet())
            }
        }
        check(editor.commit()) { "تعذر حفظ النسخة الاحتياطية" }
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
