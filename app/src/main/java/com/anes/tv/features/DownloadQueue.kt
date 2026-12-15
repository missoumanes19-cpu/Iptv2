package com.anes.tv.features

import android.content.Context
import android.os.Environment
import com.anes.tv.data.DEFAULT_UA
import com.anes.tv.data.Store
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/** status: queued | downloading | paused | done | error */
data class DownloadItem(
    val id: String,
    val name: String,
    val url: String,
    val path: String,
    val received: Long = 0L,
    val total: Long = -1L,
    val status: String = "queued",
    val error: String? = null,
    val subtitles: List<String> = emptyList(),
    val subNote: String? = null,
) {
    val progress: Float get() = if (total > 0) (received.toFloat() / total).coerceIn(0f, 1f) else 0f
}

/**
 * In-app download queue. One file at a time, saved in the app's own folder (no storage permission).
 * Pause and resume continue from the bytes already on disk (HTTP Range). The list survives restarts.
 */
object DownloadQueue {
    private lateinit var http: OkHttpClient
    private lateinit var store: Store
    private lateinit var dir: File
    private lateinit var indexFile: File
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _items = MutableStateFlow<List<DownloadItem>>(emptyList())
    val items: StateFlow<List<DownloadItem>> = _items.asStateFlow()
    private var current: Job? = null
    private var currentId: String? = null

    fun init(context: Context, client: OkHttpClient, settings: Store) {
        if (::dir.isInitialized) return
        http = client
        store = settings
        val app = context.applicationContext
        dir = app.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: File(app.filesDir, "downloads")
        dir.mkdirs()
        indexFile = File(dir, "index.json")
        // A download that was running when the app closed is shown as paused; the user resumes it.
        _items.value = load().map { if (it.status == "downloading" || it.status == "queued") it.copy(status = "paused") else it }
        save()
    }

    /** Returns false if the same URL is already in the list. */
    fun enqueue(name: String, url: String): Boolean {
        require(url.startsWith("https://") || url.startsWith("http://")) { "رابط التنزيل غير صالح" }
        return enqueueBatch(listOf(name to url)) == 1
    }

    @Synchronized
    fun enqueueBatch(entries: List<Pair<String, String>>): Int {
        val seen = _items.value.mapTo(hashSetOf()) { it.url }
        val additions = entries.mapNotNull { (name, raw) ->
            val url = raw.trim()
            if (!(url.startsWith("https://") || url.startsWith("http://")) || !seen.add(url)) return@mapNotNull null
            val id = java.util.UUID.randomUUID().toString()
            val ext = url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "mkv")
                .takeIf { it.matches(Regex("[a-zA-Z0-9]{1,5}")) } ?: "mkv"
            val safe = name.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").trim().take(64).ifEmpty { "download" }
            DownloadItem(id, name.ifBlank { safe }, url, File(dir, "$id-$safe.$ext").path)
        }
        if (additions.isNotEmpty()) {
            update { it + additions }
            pump()
        }
        return additions.size
    }

    @Synchronized
    fun pause(id: String) {
        update { list -> list.map { if (it.id == id && (it.status == "queued" || it.status == "downloading")) it.copy(status = "paused") else it } }
        if (currentId == id) current?.cancel()
    }

    fun resume(id: String) {
        update { list -> list.map { if (it.id == id && (it.status == "paused" || it.status == "error")) it.copy(status = "queued", error = null) else it } }
        pump()
    }

    @Synchronized
    fun delete(id: String) {
        val item = _items.value.firstOrNull { it.id == id } ?: return
        update { list -> list.filterNot { it.id == id } }
        if (currentId == id) current?.cancel()
        File(item.path).delete()
    }

    @Synchronized
    private fun pump() {
        if (current != null) return
        val next = _items.value.firstOrNull { it.status == "queued" } ?: return
        val worker = scope.launch(start = CoroutineStart.LAZY) {
            try {
                download(next.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isActive) fail(next.id, e.message)
            }
        }
        currentId = next.id
        current = worker
        worker.invokeOnCompletion {
            synchronized(DownloadQueue) {
                if (current === worker) {
                    current = null
                    currentId = null
                    pump()
                }
            }
        }
        worker.start()
    }

    private suspend fun download(id: String) {
        val item = _items.value.firstOrNull { it.id == id } ?: return
        val file = File(item.path)
        val have = if (file.exists()) file.length() else 0L
        val req = Request.Builder().url(item.url).header("User-Agent", DEFAULT_UA)
            .apply { if (have > 0) header("Range", "bytes=$have-") }
            .build()
        val worker = currentCoroutineContext()
        http.newCall(req).execute().use { r ->
            worker.ensureActive()
            if (!r.isSuccessful && r.code != 206) { fail(id, "HTTP ${r.code}"); return }
            val body = r.body ?: run { fail(id, "empty response"); return }
            val resumed = r.code == 206 && have > 0
            var got = if (resumed) have else 0L
            if (!resumed && file.exists()) file.delete()
            val total = body.contentLength().let { if (it > 0) it + got else -1L }
            update { list -> list.map { if (it.id == id && it.status != "paused" && current?.isActive == true) it.copy(status = "downloading", received = got, total = total, error = null) else it } }
            body.byteStream().use { input ->
                FileOutputStream(file, resumed).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var last = System.currentTimeMillis()
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        got += n
                        if (System.currentTimeMillis() - last > 500) {
                            last = System.currentTimeMillis()
                            update { list -> list.map { if (it.id == id) it.copy(received = got) else it } }
                        }
                    }
                }
            }
            update { list ->
                list.map { if (it.id == id && it.status != "paused" && current?.isActive == true) it.copy(status = "done", received = got, total = if (total > 0) total else got) else it }
            }
            worker.ensureActive()
            _items.value.firstOrNull { it.id == id && it.status == "done" }?.let { done -> runCatching { fetchSubtitle(done) } }
        }
    }

    /** Fetches a subtitle for the download from OpenSubtitles and saves it next to the video. */
    fun attachSubtitle(id: String, language: String, apiKey: String, user: String, pass: String) {
        val item = _items.value.firstOrNull { it.id == id } ?: return
        scope.launch {
            try {
                val client = OpenSubtitlesClient(http, apiKey)
                val hasAccount = apiKey.isNotBlank() && user.isNotBlank()
                val title = cleanTitle(item.name)
                val results = (if (hasAccount) runCatching { client.search(title, language) }.getOrDefault(emptyList()) else emptyList())
                    .ifEmpty { runCatching { client.searchLegacy(title, language) }.getOrDefault(emptyList()) }
                val best = results.firstOrNull()
                if (best == null) {
                    note(id, "لا توجد ترجمة لهذه اللغة")
                    return@launch
                }
                val link = best.link
                val srt = if (link != null) client.downloadLegacy(link) else client.download(best.fileId, user, pass)
                val out = File(dir, "${File(item.path).nameWithoutExtension}_$language.srt").apply { writeText(srt) }
                update { list ->
                    list.map { if (it.id == id) it.copy(subtitles = (it.subtitles + out.path).distinct(), subNote = null) else it }
                }
            } catch (e: Exception) {
                note(id, e.message ?: "فشل جلب الترجمة")
            }
        }
    }

    private fun note(id: String, msg: String) {
        update { list -> list.map { if (it.id == id) it.copy(subNote = msg) else it } }
    }

    /** Removes tags such as [FHD], |FR| and the year, so the search uses the movie title. */
    private fun cleanTitle(raw: String): String =
        raw.replace(Regex("\\[.*?]|\\|[^|]*\\||\\(\\d{4}\\)"), " ").replace(Regex("\\s+"), " ").trim()

    /** Saves an OpenSubtitles file next to the video (same name, .srt), so offline playback shows it. */
    private fun fetchSubtitle(item: DownloadItem) {
        val lang = store.downloadSubLang
        if (lang == "off") return
        val title = item.name.replace(Regex("\\[.*?]|\\|[^|]*\\||\\(\\d{4}\\)"), " ").replace(Regex("\\s+"), " ").trim()
        val client = OpenSubtitlesClient(http, store.osApiKey)
        val hasAccount = store.osApiKey.isNotBlank() && store.osUser.isNotBlank()
        val list = (if (hasAccount) runCatching { client.search(title, lang) }.getOrDefault(emptyList()) else emptyList())
            .ifEmpty { runCatching { client.searchLegacy(title, lang) }.getOrDefault(emptyList()) }
        val srt = list.asSequence().take(8).mapNotNull { r ->
            runCatching { r.link?.let { client.downloadLegacy(it) } ?: client.download(r.fileId, store.osUser, store.osPass) }.getOrNull()
        }.firstOrNull { OpenSubtitlesClient.isUsable(it) } ?: return
        File(item.path.substringBeforeLast('.') + ".srt").writeText(srt)
    }

    private fun fail(id: String, msg: String?) {
        update { list -> list.map { if (it.id == id && it.status != "paused" && current?.isActive == true) it.copy(status = "error", error = msg?.let { m -> Privacy.stripUrls(m) }) else it } }
    }

    @Synchronized
    private fun update(change: (List<DownloadItem>) -> List<DownloadItem>) {
        _items.value = change(_items.value)
        save()
    }

    private fun save() {
        val arr = JSONArray()
        _items.value.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("name", it.name).put("url", it.url).put("path", it.path)
                    .put("received", it.received).put("total", it.total).put("status", it.status)
                    .put("error", it.error ?: JSONObject.NULL)
                    .put("subtitles", JSONArray(it.subtitles)).put("subNote", it.subNote ?: JSONObject.NULL)
            )
        }
        runCatching { indexFile.writeText(arr.toString()) }
    }

    private fun load(): List<DownloadItem> = runCatching {
        val arr = JSONArray(indexFile.readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            DownloadItem(
                id = o.getString("id"), name = o.getString("name"), url = o.getString("url"), path = o.getString("path"),
                received = o.optLong("received"), total = o.optLong("total", -1L),
                status = o.optString("status", "paused"),
                error = if (o.isNull("error")) null else o.optString("error"),
                subtitles = o.optJSONArray("subtitles")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
                subNote = if (o.isNull("subNote")) null else o.optString("subNote"),
            )
        }
    }.getOrElse { emptyList() }
}
