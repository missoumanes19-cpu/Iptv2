package com.anes.tv.features

import android.content.Context
import android.content.SharedPreferences
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

data class RadioPlace(val id: String, val title: String, val country: String, val size: Int, val lat: Double?, val lon: Double?)

data class RadioStationItem(val id: String, val title: String, val subtitle: String)

/** Arabic names for the countries shown first (same list as the Flutter version). */
val arabCountries = mapOf(
    "Algeria" to "الجزائر", "Morocco" to "المغرب", "Tunisia" to "تونس", "Libya" to "ليبيا", "Egypt" to "مصر",
    "Saudi Arabia" to "السعودية", "United Arab Emirates" to "الإمارات", "Qatar" to "قطر", "Kuwait" to "الكويت",
    "Bahrain" to "البحرين", "Oman" to "عُمان", "Yemen" to "اليمن", "Iraq" to "العراق", "Syria" to "سوريا",
    "Lebanon" to "لبنان", "Jordan" to "الأردن", "Palestine" to "فلسطين", "Sudan" to "السودان",
    "Mauritania" to "موريتانيا", "Somalia" to "الصومال", "Djibouti" to "جيبوتي", "Comoros" to "جزر القمر",
)

/** Approximate centres of countries, used by the globe when a place has no coordinates. */
val countryCentres: Map<String, Pair<Double, Double>> = mapOf(
    "Algeria" to (28.0 to 1.7), "Morocco" to (31.8 to -7.1), "Tunisia" to (33.9 to 9.5), "Libya" to (26.3 to 17.2),
    "Egypt" to (26.8 to 30.8), "Saudi Arabia" to (23.9 to 45.1), "United Arab Emirates" to (23.4 to 53.8),
    "Qatar" to (25.4 to 51.2), "Kuwait" to (29.3 to 47.5), "Bahrain" to (26.0 to 50.6), "Oman" to (21.5 to 55.9),
    "Yemen" to (15.6 to 48.5), "Iraq" to (33.2 to 43.7), "Syria" to (34.8 to 38.9), "Lebanon" to (33.9 to 35.9),
    "Jordan" to (31.2 to 36.5), "Palestine" to (31.9 to 35.2), "Sudan" to (12.9 to 30.2), "Mauritania" to (21.0 to -10.9),
    "Somalia" to (5.2 to 46.2), "Djibouti" to (11.8 to 42.6), "Comoros" to (-11.9 to 43.9),
    "France" to (46.2 to 2.2), "Germany" to (51.2 to 10.4), "Spain" to (40.5 to -3.7), "Italy" to (41.9 to 12.6),
    "United Kingdom" to (55.4 to -3.4), "Turkey" to (39.0 to 35.2), "United States" to (37.1 to -95.7),
    "Canada" to (56.1 to -106.3), "Brazil" to (-14.2 to -51.9), "India" to (20.6 to 78.9), "China" to (35.9 to 104.2),
    "Russia" to (61.5 to 105.3), "Japan" to (36.2 to 138.3),
)

/** Radio Garden client (unofficial API, same endpoints as the Flutter version) plus favourites and the player. */
class RadioGarden(private val http: OkHttpClient, private val prefs: SharedPreferences) {
    companion object {
        private const val BASE = "https://radio.garden/api"
        private const val UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"
        private const val CACHE_MS = 3 * 86_400_000L
        fun streamUrl(id: String) = "$BASE/ara/content/listen/$id/channel.mp3"
    }

    private fun get(path: String): Any {
        val req = Request.Builder().url("$BASE$path").header("User-Agent", UA).header("Accept", "application/json").build()
        http.newCall(req).execute().use { r ->
            check(r.isSuccessful) { "Radio Garden HTTP ${r.code}" }
            val text = r.body!!.string().trim()
            return if (text.startsWith("[")) JSONArray(text) else JSONObject(text)
        }
    }

    /** All places, cached for 3 days. */
    fun places(force: Boolean = false): List<RadioPlace> {
        val cached = prefs.getString("places", null)
        val ts = prefs.getLong("places_ts", 0L)
        if (!force && cached != null && System.currentTimeMillis() - ts < CACHE_MS) return parsePlaces(JSONArray(cached))
        val list = (get("/ara/content/places") as? JSONObject)?.optJSONObject("data")?.optJSONArray("list")
            ?: error("استجابة غير متوقعة من Radio Garden")
        prefs.edit().putString("places", list.toString()).putLong("places_ts", System.currentTimeMillis()).apply()
        return parsePlaces(list)
    }

    private fun parsePlaces(arr: JSONArray): List<RadioPlace> = (0 until arr.length()).mapNotNull { i ->
        val row = arr.optJSONArray(i)
        val o = arr.optJSONObject(i)
        if (o != null && o.has("id")) {
            val geo = o.optJSONArray("geo")
            RadioPlace(o.optString("id"), o.optString("title"), o.optString("country"), o.optInt("size"),
                geo?.optDouble(1)?.takeIf { !it.isNaN() }, geo?.optDouble(0)?.takeIf { !it.isNaN() })
        } else if (row != null) {
            // cached rows keep the same order as the JSON from the API
            RadioPlace(row.optString(0), row.optString(1), row.optString(2), row.optInt(3), null, null)
        } else null
    }

    fun channels(placeId: String): List<RadioStationItem> = extract(get("/ara/content/page/$placeId/channels"))

    fun search(query: String): List<RadioStationItem> =
        extract(get("/search?q=${URLEncoder.encode(query, "UTF-8")}"))

    /** Finds station links (/listen/<name>/<id>) anywhere in the response. */
    private fun extract(root: Any): List<RadioStationItem> {
        val out = LinkedHashMap<String, RadioStationItem>()
        fun visit(n: Any?) {
            when (n) {
                is JSONArray -> for (i in 0 until n.length()) visit(n.opt(i))
                is JSONObject -> {
                    val pg = n.optJSONObject("page") ?: n
                    val url = pg.optString("url")
                    if (url.startsWith("/listen/")) {
                        val id = url.split("/").filter { it.isNotEmpty() }.last()
                        val place = pg.optJSONObject("place")?.optString("title").orEmpty()
                        val sub = pg.optString("subtitle").ifBlank { place }
                        out.putIfAbsent(id, RadioStationItem(id, pg.optString("title").ifBlank { id }, sub))
                    } else {
                        n.keys().forEach { k -> visit(n.opt(k)) }
                    }
                }
            }
        }
        visit(root)
        return out.values.toList()
    }

    fun favorites(): List<RadioStationItem> {
        val arr = JSONArray(prefs.getString("favs", "[]") ?: "[]")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            RadioStationItem(o.getString("id"), o.getString("title"), o.optString("subtitle"))
        }
    }

    /** Adds or removes a favourite; returns true when it is now a favourite. */
    fun toggleFavorite(item: RadioStationItem): Boolean {
        val list = favorites().toMutableList()
        val exists = list.any { it.id == item.id }
        if (exists) list.removeAll { it.id == item.id } else list.add(item)
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("title", it.title).put("subtitle", it.subtitle)) }
        prefs.edit().putString("favs", arr.toString()).apply()
        return !exists
    }
}

/** Single radio player shared by the screen and the mini bar. It keeps playing in the background through [RadioPlaybackService]. */
object RadioPlayer {
    private var exo: ExoPlayer? = null
    private var appCtx: Context? = null
    private val _now = MutableStateFlow<RadioStationItem?>(null)
    val now: StateFlow<RadioStationItem?> = _now.asStateFlow()

    fun play(context: Context, item: RadioStationItem) {
        val app = context.applicationContext
        appCtx = app
        val player = exo ?: ExoPlayer.Builder(app)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true, // pause for calls and other apps, resume afterwards
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK) // keep the CPU and Wi-Fi awake while streaming
            .build()
            .also { exo = it }
        player.setMediaItem(MediaItem.fromUri(RadioGarden.streamUrl(item.id)))
        player.prepare()
        player.playWhenReady = true
        _now.value = item
        RadioPlaybackService.start(app, item.title)
    }

    /** Stops the audio only (used by the service's Stop button). */
    fun stopPlayback() {
        exo?.stop()
        _now.value = null
    }

    /** Stops the audio and removes the background notification. */
    fun stop() {
        stopPlayback()
        appCtx?.let { RadioPlaybackService.stop(it) }
    }
}
