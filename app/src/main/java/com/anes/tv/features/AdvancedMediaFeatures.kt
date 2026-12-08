package com.anes.tv.features

import android.app.DownloadManager
import android.content.Context
import android.database.Cursor
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import java.net.InetAddress
import java.net.URL
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request

/** One normalized result for the global search page. */
data class SearchHit(
    val id: String,
    val title: String,
    val subtitle: String,
    val group: String,
    val image: String,
    val streamUrl: String,
    val kind: String,
)

/** Searches live, VOD and series using one query and stable de-duplication. */
object UnifiedSearch {
    fun search(query: String, sources: List<List<SearchHit>>, limit: Int = 250): List<SearchHit> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return sources.asSequence().flatten()
            .filter { it.title.lowercase().contains(q) || it.group.lowercase().contains(q) || it.subtitle.lowercase().contains(q) }
            .distinctBy { it.streamUrl.ifBlank { "${it.kind}:${it.id}" } }
            .take(limit.coerceIn(1, 1000)).toList()
    }
}

/** User-defined groups store channel keys, not copied stream credentials. */
data class CustomChannelGroup(val id: String, val name: String, val channelKeys: List<String>)

class CustomGroupStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("anes_tv_groups", Context.MODE_PRIVATE)
    fun all(): List<CustomChannelGroup> {
        val raw = prefs.getString("groups_v1", "[]") ?: "[]"
        return runCatching {
            val a = org.json.JSONArray(raw)
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val keys = o.optJSONArray("keys") ?: org.json.JSONArray()
                CustomChannelGroup(o.optString("id"), o.optString("name"),
                    (0 until keys.length()).map { keys.optString(it) }.filter { it.isNotBlank() })
            }
        }.getOrDefault(emptyList())
    }
    @Synchronized fun save(group: CustomChannelGroup) {
        require(group.name.isNotBlank()) { "اسم المجموعة مطلوب" }
        val list = all().filterNot { it.id == group.id } + group.copy(
            name = group.name.trim(), channelKeys = group.channelKeys.distinct())
        val a = org.json.JSONArray()
        list.forEach { g ->
            val keys = org.json.JSONArray().also { arr -> g.channelKeys.forEach(arr::put) }
            a.put(org.json.JSONObject().put("id", g.id).put("name", g.name).put("keys", keys))
        }
        prefs.edit().putString("groups_v1", a.toString()).apply()
    }
    fun delete(id: String) { saveAll(all().filterNot { it.id == id }) }
    private fun saveAll(groups: List<CustomChannelGroup>) {
        val a = org.json.JSONArray()
        groups.forEach { g -> a.put(org.json.JSONObject().put("id", g.id).put("name", g.name)
            .put("keys", org.json.JSONArray(g.channelKeys))) }
        prefs.edit().putString("groups_v1", a.toString()).apply()
    }
}

/** Query Android DownloadManager for progress and expose pause/cancel controls where supported. */
data class DownloadRecord(
    val id: Long, val title: String, val status: Int, val downloadedBytes: Long,
    val totalBytes: Long, val reason: Int,
) {
    val progressPercent: Int get() = if (totalBytes <= 0) 0 else
        ((downloadedBytes * 100L / totalBytes).toInt()).coerceIn(0, 100)
}

class AdvancedDownloadManager(context: Context) {
    private val app = context.applicationContext
    private val manager = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    fun list(): List<DownloadRecord> {
        val cursor = manager.query(DownloadManager.Query())
        return cursor.use { c ->
            val out = mutableListOf<DownloadRecord>()
            while (c.moveToNext()) out += c.toRecord()
            out
        }
    }
    fun cancel(vararg ids: Long) { if (ids.isNotEmpty()) manager.remove(*ids) }
    fun openDownloaded(id: Long): Uri? = manager.getUriForDownloadedFile(id)

    private fun Cursor.toRecord(): DownloadRecord {
        fun col(name: String) = getColumnIndex(name)
        fun long(name: String) = col(name).takeIf { it >= 0 }?.let { getLong(it) } ?: 0L
        fun int(name: String) = col(name).takeIf { it >= 0 }?.let { getInt(it) } ?: 0
        val title = col(DownloadManager.COLUMN_TITLE).takeIf { it >= 0 }?.let { getString(it) }.orEmpty()
        return DownloadRecord(long(DownloadManager.COLUMN_ID), title,
            int(DownloadManager.COLUMN_STATUS), long(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR),
            long(DownloadManager.COLUMN_TOTAL_SIZE_BYTES), int(DownloadManager.COLUMN_REASON))
    }
}

data class NetworkReport(
    val connected: Boolean, val validatedInternet: Boolean, val wifi: Boolean,
    val metered: Boolean, val dnsResolved: Boolean, val latencyMs: Long?,
    val host: String?, val recommendation: String,
)

/** Diagnoses Android's active network and a stream host; does not rely on ICMP ping. */
class NetworkDiagnostics(private val context: Context) {
    fun inspect(streamUrl: String? = null): NetworkReport {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork
        val caps = network?.let(cm::getNetworkCapabilities)
        val connected = caps != null
        val validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val metered = cm.isActiveNetworkMetered
        val host = runCatching { streamUrl?.let { URL(it).host } }.getOrNull()
        var latency: Long? = null
        val resolved = if (host.isNullOrBlank()) true else runCatching {
            val start = System.nanoTime()
            InetAddress.getByName(host)
            latency = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)
            true
        }.getOrDefault(false)
        val recommendation = when {
            !connected -> "لا يوجد اتصال شبكة؛ تحقق من Wi-Fi أو بيانات الهاتف"
            !validated -> "الشبكة متصلة لكن الإنترنت غير مؤكد؛ تحقق من البوابة وDNS"
            !resolved -> "تعذر حل اسم خادم البث؛ جرّب DNS آخر أو تحقق من رابط السيرفر"
            metered -> "الاتصال محدود الاستهلاك؛ راقب جودة البث والتنزيلات"
            else -> "الاتصال متاح؛ إذا استمر الخطأ تحقق من الاشتراك والرابط ومسارات الترميز"
        }
        return NetworkReport(connected, validated, wifi, metered, resolved, latency, host, recommendation)
    }
}

/** Kids profile policy. The PIN hash/verification remains owned by ParentalGate. */
data class KidsPolicy(
    val enabled: Boolean,
    val maxRating: Int,
    val blockedGroups: Set<String>,
    val hideSettings: Boolean = true,
) {
    fun allows(group: String, rating: Int?): Boolean =
        !enabled || (group !in blockedGroups && (rating == null || rating <= maxRating))
}

/** Helpers for validating stream/audio/subtitle timing controls. */
object PlaybackControlRules {
    fun subtitleDelayMs(value: Long) = value.coerceIn(-30_000L, 30_000L)
    fun audioDelayMs(value: Long) = value.coerceIn(-10_000L, 10_000L)
    fun playbackSpeed(value: Float) = value.coerceIn(0.25f, 3.0f)
}
