package com.anes.tv.features

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.core.content.ContextCompat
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
    /** MediaStore uri when the file is written in Movies/ANES-TV (Android 10+). */
    val uri: String? = null,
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
    private lateinit var appCtx: Context
    private lateinit var privateDir: File
    /** Subtitles stay in the app's own folder: Android does not let apps create non-media files in public folders. */
    private lateinit var subDir: File
    private lateinit var indexFile: File
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _items = MutableStateFlow<List<DownloadItem>>(emptyList())
    val items: StateFlow<List<DownloadItem>> = _items.asStateFlow()
    private var current: Job? = null
    private var currentId: String? = null

    fun init(context: Context, client: OkHttpClient, settings: Store) {
        if (::privateDir.isInitialized) return
        http = client
        store = settings
        val app = context.applicationContext
        appCtx = app
        privateDir = File(app.filesDir, "downloads").apply { mkdirs() }
        subDir = File(app.filesDir, "offline_subs").apply { mkdirs() }
        indexFile = File(privateDir, "index.json")
        // Older versions kept the list next to the files; keep showing those downloads.
        val oldIndex = File(app.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: privateDir, "index.json")
        if (!indexFile.exists() && oldIndex.exists()) runCatching { oldIndex.copyTo(indexFile) }
        // A download that was running when the app closed is shown as paused; the user resumes it.
        _items.value = load().map { if (it.status == "downloading" || it.status == "queued") it.copy(status = "paused") else it }
        save()
    }

    /** Returns false if the same URL is already in the list. */
    fun enqueue(name: String, url: String): Boolean {
        require(url.startsWith("https://") || url.startsWith("http://")) { "رابط التنزيل غير صالح" }
        require(!url.substringBefore('?').endsWith(".m3u8", ignoreCase = true)) {
            "تنزيل بث HLS غير مدعوم حالياً؛ يلزم رابط ملف فيديو مباشر"
        }
        val id = Integer.toHexString(url.hashCode())
        if (_items.value.any { it.id == id }) return false
        val ext = url.substringBefore('?').substringAfterLast('.', "mkv").take(5).ifBlank { "mkv" }
        val safe = name.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").trim().ifEmpty { "download" }
        val target = createTarget("$id-$safe.$ext", ext)
        val item = DownloadItem(id = id, name = name.ifBlank { safe }, url = url, path = target.first, uri = target.second)
        update { it + item }
        pump()
        return true
    }

    fun pause(id: String) {
        update { list -> list.map { if (it.id == id && (it.status == "queued" || it.status == "downloading")) it.copy(status = "paused") else it } }
        if (currentId == id) current?.cancel()
    }

    fun resume(id: String) {
        update { list -> list.map { if (it.id == id && (it.status == "paused" || it.status == "error")) it.copy(status = "queued", error = null) else it } }
        pump()
    }

    fun delete(id: String) {
        if (currentId == id) current?.cancel()
        val item = _items.value.firstOrNull { it.id == id } ?: return
        update { list -> list.filterNot { it.id == id } }
        File(item.path).delete()
        item.uri?.let { runCatching { appCtx.contentResolver.delete(Uri.parse(it), null, null) } }
        val base = File(item.path).nameWithoutExtension
        subDir.listFiles { f -> f.name.startsWith(base) }?.forEach { it.delete() }
    }

    /** Subtitle that belongs to a downloaded video (same name, .srt) in the app's folder. */
    fun sidecarFile(videoPath: String): File = File(subDir, File(videoPath).nameWithoutExtension + ".srt")

    private fun pump() {
        if (current?.isActive == true) return
        val next = _items.value.firstOrNull { it.status == "queued" } ?: return
        currentId = next.id
        current = scope.launch {
            try {
                download(next.id)
            } catch (ignored: CancellationException) {
                // paused or deleted by the user: keep the partial file and move on
            } catch (e: Exception) {
                fail(next.id, e.message)
            } finally {
                currentId = null
            }
            pump()
        }
    }

    private suspend fun download(id: String) {
        val item = _items.value.firstOrNull { it.id == id } ?: return
        val file = File(item.path)
        val have = if (file.exists()) file.length() else 0L
        val req = Request.Builder().url(item.url).header("User-Agent", DEFAULT_UA)
            .apply { if (have > 0) header("Range", "bytes=$have-") }
            .build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful && r.code != 206) { fail(id, "HTTP ${r.code}"); return }
            val body = r.body ?: run { fail(id, "empty response"); return }
            val resumed = r.code == 206 && have > 0
            var got = if (resumed) have else 0L
            if (!resumed && file.exists() && item.uri == null) file.delete()
            val total = body.contentLength().let { if (it > 0) it + got else -1L }
            update { list -> list.map { if (it.id == id) it.copy(status = "downloading", received = got, total = total, error = null) else it } }
            body.byteStream().use { input ->
                openTarget(item, file, resumed, have).use { out ->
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
            finishTarget(item)
            update { list ->
                list.map { if (it.id == id) it.copy(status = "done", received = got, total = if (total > 0) total else got) else it }
            }
            _items.value.firstOrNull { it.id == id }?.let { done -> runCatching { fetchSubtitle(done) } }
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
                val out = File(subDir, "${File(item.path).nameWithoutExtension}_$language.srt").apply { writeText(srt) }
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
        sidecarFile(item.path).writeText(srt)
    }

    private fun fail(id: String, msg: String?) {
        update { list -> list.map { if (it.id == id) it.copy(status = "error", error = msg?.let { m -> Privacy.stripUrls(m) }) else it } }
    }

    @Synchronized
    private fun update(change: (List<DownloadItem>) -> List<DownloadItem>) {
        _items.value = change(_items.value)
        save()
    }

    private fun publicFolder(): File = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "ANES-TV")

    private fun mimeFor(ext: String): String = when (ext.lowercase()) {
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "avi" -> "video/x-msvideo"
        "ts" -> "video/mp2t"
        "mov" -> "video/quicktime"
        else -> "video/mp4"
    }

    /** Where a new download is written: Movies/ANES-TV when allowed, otherwise the app's own folder. */
    private fun createTarget(fileName: String, ext: String): Pair<String, String?> {
        val app = appCtx
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, mimeFor(ext))
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/ANES-TV")
                put(MediaStore.Video.Media.IS_PENDING, 1) // hidden from other apps until complete
            }
            val uri = runCatching { app.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) }.getOrNull()
            if (uri != null) return File(publicFolder(), fileName).path to uri.toString()
        } else if (ContextCompat.checkSelfPermission(app, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
            publicFolder().mkdirs()
            return File(publicFolder(), fileName).path to null
        }
        return File(privateDir, fileName).path to null
    }

    /** Opens the download file for writing; resumes at [have] bytes when [resumed]. */
    private fun openTarget(item: DownloadItem, file: File, resumed: Boolean, have: Long): FileOutputStream {
        val uri = item.uri ?: return FileOutputStream(file, resumed)
        val pfd = appCtx.contentResolver.openFileDescriptor(Uri.parse(uri), "rw") ?: error("تعذر فتح ملف التنزيل")
        val out = ParcelFileDescriptor.AutoCloseOutputStream(pfd)
        if (resumed) out.channel.position(have) else out.channel.truncate(0)
        return out
    }

    /** Makes a finished download visible to file managers and the gallery. */
    private fun finishTarget(item: DownloadItem) {
        val uri = item.uri
        if (uri != null) {
            runCatching {
                appCtx.contentResolver.update(Uri.parse(uri), ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            }
        } else if (item.path.startsWith(publicFolder().path)) {
            MediaScannerConnection.scanFile(appCtx, arrayOf(item.path), null, null)
        }
    }

    private fun save() {
        val arr = JSONArray()
        _items.value.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("name", it.name).put("url", it.url).put("path", it.path)
                    .put("received", it.received).put("total", it.total).put("status", it.status)
                    .put("error", it.error ?: JSONObject.NULL)
                    .put("subtitles", JSONArray(it.subtitles)).put("subNote", it.subNote ?: JSONObject.NULL)
                    .put("uri", it.uri ?: JSONObject.NULL)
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
                uri = if (o.isNull("uri")) null else o.optString("uri"),
            )
        }
    }.getOrElse { emptyList() }
}
