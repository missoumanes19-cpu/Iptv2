package com.anes.tv.features

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import android.media.MediaScannerConnection
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.Protocol
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicLongArray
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
 * In-app download queue. One file at a time, saved in the phone's Download/ANES TV folder.
 * A file is split into parts fetched in parallel; pause and resume continue every part (HTTP Range).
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
    private lateinit var app: Context
    /** Open connections, closed at once on pause or delete. */
    private val calls: MutableSet<okhttp3.Call> = java.util.Collections.synchronizedSet(HashSet<okhttp3.Call>())
    private fun cancelCurrent() {
        current?.cancel()
        synchronized(calls) { calls.forEach { it.cancel() } }
    }

    fun init(context: Context, client: OkHttpClient, settings: Store) {
        if (::dir.isInitialized) return
        http = client
        store = settings
        app = context.applicationContext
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
        val taken = _items.value.mapTo(hashSetOf()) { it.path }
        fun freeFile(name: String, ext: String): File {
            val folder = publicDir()
            var n = 1
            var file = File(folder, "$name.$ext")
            while (file.exists() || file.path in taken) file = File(folder, "$name (${++n}).$ext")
            taken.add(file.path)
            return file
        }
        val additions = entries.mapNotNull { (name, raw) ->
            val url = raw.trim()
            if (!(url.startsWith("https://") || url.startsWith("http://")) || !seen.add(url)) return@mapNotNull null
            val id = java.util.UUID.randomUUID().toString()
            val ext = url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "mkv")
                .takeIf { it.matches(Regex("[a-zA-Z0-9]{1,5}")) } ?: "mkv"
            val safe = name.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").trim().take(64).ifEmpty { "download" }
            DownloadItem(id, name.ifBlank { safe }, url, freeFile(safe, ext).path)
        }
        if (additions.isNotEmpty()) {
            update { it + additions }
            // A foreground service keeps this process alive when the user leaves ANES TV.
            ContextCompat.startForegroundService(app, Intent(app, DownloadForegroundService::class.java))
            pump()
        }
        return additions.size
    }

    /** Download/ANES TV, visible to file managers. Falls back to the app folder without permission. */
    private fun publicDir(): File {
        val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "ANES TV")
        return if ((folder.isDirectory || folder.mkdirs()) && folder.canWrite()) folder else dir
    }

    private fun partFile(item: DownloadItem) = File(item.path + ".part")
    private fun stateFile(id: String) = File(dir, "$id.parts")

    private fun scan(path: String) = MediaScannerConnection.scanFile(app, arrayOf(path), null, null)

    @Synchronized
    fun pause(id: String) {
        update { list -> list.map { if (it.id == id && (it.status == "queued" || it.status == "downloading")) it.copy(status = "paused") else it } }
        if (currentId == id) cancelCurrent()
    }

    fun resume(id: String) {
        update { list -> list.map { if (it.id == id && (it.status == "paused" || it.status == "error")) it.copy(status = "queued", error = null) else it } }
        pump()
    }

    @Synchronized
    fun delete(id: String) {
        val item = _items.value.firstOrNull { it.id == id } ?: return
        update { list -> list.filterNot { it.id == id } }
        if (currentId == id) cancelCurrent()
        val base = item.path.substringBeforeLast('.')
        val subtitles = item.subtitles + "$base.srt"
        (subtitles + item.path + partFile(item).path + stateFile(id).path).forEach { File(it).delete() }
        scan(item.path)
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

    private class HttpError(val code: Int) : IOException("HTTP $code")
    private class Segment(val start: Long, val end: Long, var done: Long)

    private val downloader by lazy { http.newBuilder().protocols(listOf(Protocol.HTTP_1_1)).build() }

    private fun request(url: String, range: String?) = Request.Builder().url(url)
        .header("User-Agent", DEFAULT_UA)
        .header("Accept-Encoding", "identity")
        .apply { if (range != null) header("Range", range) }
        .build()

    /** Size of the file when the server supports ranges, otherwise -1. */
    private fun probe(url: String): Long = downloader.newCall(request(url, "bytes=0-0")).execute().use { r ->
        if (!r.isSuccessful) throw HttpError(r.code)
        if (r.code != 206) -1L else r.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull() ?: -1L
    }

    private fun progress(id: String, got: Long, total: Long) {
        update { list -> list.map { if (it.id == id && it.status != "paused") it.copy(status = "downloading", received = got, total = total, error = null) else it } }
    }

    private suspend fun download(id: String) {
        val item = _items.value.firstOrNull { it.id == id } ?: return
        val target = File(item.path)
        target.parentFile?.mkdirs()
        val part = partFile(item)
        // A partial file left by the previous version continues from its length.
        if (!part.exists() && target.exists()) target.renameTo(part)
        var failures = 0
        var parallel = store.downloadParts
        while (true) {
            val before = _items.value.firstOrNull { it.id == id }?.received ?: return
            try {
                val total = probe(item.url)
                if (total > 0) segmented(item, part, total, parallel) else stream(item, part)
                break
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                // Many IPTV accounts allow one connection only: keep the progress and use one.
                if (e is HttpError && parallel > 1) {
                    parallel = 1
                    continue
                }
                val now = _items.value.firstOrNull { it.id == id }?.received ?: return
                failures = if (now > before) 1 else failures + 1
                if (failures > 5) throw e
                delay(2000L * failures)
            }
        }
        currentCoroutineContext().ensureActive()
        if (!part.renameTo(target)) throw IOException("تعذر حفظ الملف")
        stateFile(id).delete()
        scan(target.path)
        update { list ->
            list.map { if (it.id == id) it.copy(status = "done", received = target.length(), total = target.length(), error = null) else it }
        }
        _items.value.firstOrNull { it.id == id }?.let { done -> runCatching { fetchSubtitle(done) } }
    }

    private fun loadSegments(item: DownloadItem, part: File, total: Long, count: Int): List<Segment> {
        val saved = runCatching {
            val o = JSONObject(stateFile(item.id).readText())
            check(o.getLong("total") == total && part.length() == total)
            val a = o.getJSONArray("parts")
            (0 until a.length()).map { a.getJSONArray(it).let { p -> Segment(p.getLong(0), p.getLong(1), p.getLong(2)) } }
        }.getOrNull()
        if (saved != null) return saved
        // No saved state: bytes at the start of a plain partial file are still valid.
        val have = if (!stateFile(item.id).exists() && part.length() < total) part.length() else 0L
        val pieces = if (total - have < 4L * 1024 * 1024) 1 else count
        val size = (total - have) / pieces
        val fresh = (0 until pieces).map { i ->
            val start = have + i * size
            Segment(start, if (i == pieces - 1) total - 1 else start + size - 1, 0L)
        }
        return if (have > 0) listOf(Segment(0, have - 1, have)) + fresh else fresh
    }

    private suspend fun segmented(item: DownloadItem, part: File, total: Long, parallel: Int) {
        val segments = loadSegments(item, part, total, store.downloadParts)
        val missing = total - segments.sumOf { it.done }
        if (part.length() < total && (part.parentFile?.usableSpace ?: 0L) < missing) {
            fail(item.id, "لا توجد مساحة كافية في الهاتف")
            throw CancellationException()
        }
        val done = AtomicLongArray(segments.size)
        segments.forEachIndexed { i, s -> done.set(i, s.done) }
        fun got() = segments.indices.sumOf { done.get(it) }
        fun persist() {
            val a = JSONArray()
            segments.forEachIndexed { i, s -> a.put(JSONArray().put(s.start).put(s.end).put(done.get(i))) }
            stateFile(item.id).writeText(JSONObject().put("total", total).put("parts", a).toString())
        }
        // State is written before the file grows, so its length is never mistaken for progress.
        persist()
        RandomAccessFile(part, "rw").use { it.setLength(total) }
        progress(item.id, got(), total)
        val gate = Semaphore(parallel)
        try {
            coroutineScope {
                val ticker = launch {
                    while (true) {
                        delay(700)
                        persist()
                        progress(item.id, got(), total)
                    }
                }
                segments.indices.map { i ->
                    launch { gate.withPermit { fetchSegment(item.url, part, segments[i], done, i) } }
                }.joinAll()
                ticker.cancel()
            }
        } finally {
            if (_items.value.any { it.id == item.id }) {
                persist()
                update { list -> list.map { if (it.id == item.id) it.copy(received = got()) else it } }
            }
        }
    }

    private suspend fun fetchSegment(url: String, part: File, s: Segment, done: AtomicLongArray, i: Int) {
        val from = s.start + done.get(i)
        if (from > s.end) return
        val call = downloader.newCall(request(url, "bytes=$from-${s.end}"))
        calls.add(call)
        try {
            call.execute().use { r ->
                if (r.code != 206) throw HttpError(r.code)
                val input = r.body?.byteStream() ?: throw IOException("empty response")
                RandomAccessFile(part, "rw").use { out ->
                    out.seek(from)
                    val buf = ByteArray(64 * 1024)
                    var left = s.end - from + 1
                    while (left > 0) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                        if (n < 0) throw IOException("connection closed")
                        out.write(buf, 0, n)
                        left -= n
                        done.addAndGet(i, n.toLong())
                    }
                }
            }
        } finally {
            calls.remove(call)
        }
    }

    /** For servers without range support: one connection, from the beginning. */
    private suspend fun stream(item: DownloadItem, part: File) {
        downloader.newCall(request(item.url, null)).execute().use { r ->
            if (!r.isSuccessful) throw HttpError(r.code)
            val body = r.body ?: throw IOException("empty response")
            val total = body.contentLength()
            var got = 0L
            var last = 0L
            body.byteStream().use { input ->
                FileOutputStream(part).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        got += n
                        if (System.currentTimeMillis() - last > 500) {
                            last = System.currentTimeMillis()
                            progress(item.id, got, total)
                        }
                    }
                }
            }
            if (total > 0 && got < total) throw IOException("connection closed")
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
                val base = item.path.substringBeforeLast('.')
                val out = File("$base.$language.srt").apply { writeText(srt) }
                // The same-name copy is what players load automatically.
                File("$base.srt").writeText(srt)
                scan(out.path)
                scan("$base.srt")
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
        val out = File(item.path.substringBeforeLast('.') + ".srt")
        out.writeText(srt)
        scan(out.path)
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
