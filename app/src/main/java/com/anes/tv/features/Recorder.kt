package com.anes.tv.features

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DataSpec
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Records one live channel at a time into Download/ANES TV/Recordings.
 * A plain (TS) stream in ExoPlayer is copied from the bytes being played, so no second connection
 * is needed. HLS and the VLC player are recorded through a connection of their own.
 */
object Recorder {
    var recording by mutableStateOf(false)
        private set

    private val http = OkHttpClient.Builder().readTimeout(20, TimeUnit.SECONDS).build()
    private val main = Handler(Looper.getMainLooper())
    private lateinit var app: Context
    @Volatile private var session = 0
    @Volatile private var call: okhttp3.Call? = null
    private var out: FileOutputStream? = null
    private var file: File? = null
    private var tappedUrl: String? = null

    fun folder(context: Context): File {
        val public = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "ANES TV/Recordings")
        if ((public.isDirectory || public.mkdirs()) && public.canWrite()) return public
        return File(context.getExternalFilesDir(null) ?: context.filesDir, "Recordings").apply { mkdirs() }
    }

    fun toggle(context: Context, url: String, name: String, userAgent: String, canTap: Boolean, arabic: Boolean, audio: Boolean = false) {
        app = context.applicationContext
        if (recording) {
            stop()
            return
        }
        if (!url.startsWith("http", true)) return
        val safe = name.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").trim().take(60).ifEmpty { "record" }
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val target = File(folder(app), "${safe}_$stamp.${if (audio) "mp3" else "ts"}")
        val hls = url.contains(".m3u8", true)
        try {
            synchronized(this) {
                out = FileOutputStream(target)
                file = target
                tappedUrl = if (canTap && !hls) url else null
            }
        } catch (e: IOException) {
            toast(if (arabic) "تعذر إنشاء ملف التسجيل" else "Cannot create the recording file")
            return
        }
        recording = true
        val mine = ++session
        toast(if (arabic) "بدأ التسجيل" else "Recording started")
        if (canTap && !hls) return
        Thread {
            try {
                if (hls) recordHls(url, userAgent, mine) else recordStream(url, userAgent, mine)
            } catch (e: Exception) {
                main.post {
                    if (mine == session) {
                        stop()
                        toast(if (arabic) "توقف التسجيل: السيرفر رفض الاتصال أو الصيغة غير مدعومة" else "Recording stopped: connection refused or format not supported")
                    }
                }
            }
        }.start()
    }

    /** The same channel got a new link (Stalker portals). */
    @Synchronized
    fun retarget(url: String) {
        if (tappedUrl != null) tappedUrl = url
    }

    fun stop() {
        if (!recording) return
        recording = false
        session++
        call?.cancel()
        val done = synchronized(this) {
            tappedUrl = null
            runCatching { out?.close() }
            out = null
            file.also { file = null }
        } ?: return
        if (done.length() == 0L) done.delete()
        else {
            MediaScannerConnection.scanFile(app, arrayOf(done.path), null, null)
            if (done.extension == "ts") toMp4(app, done) else toast("✔ ${done.name}")
        }
    }

    /** Recordings being rewritten as MP4 right now (paths of the MP4 files). */
    var converting by mutableStateOf(emptySet<String>())
        private set

    /** Rewrites a recording as MP4 and removes the TS file. The TS file is kept if this fails. */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun toMp4(context: Context, source: File, onDone: () -> Unit = {}) {
        app = context.applicationContext
        val target = File(source.path.removeSuffix(".ts") + ".mp4")
        if (target.path in converting) return
        converting = converting + target.path
        fun finish(ok: Boolean) {
            converting = converting - target.path
            if (ok) source.delete() else target.delete()
            MediaScannerConnection.scanFile(app, arrayOf(source.path, target.path), null, null)
            toast(if (ok) "✔ ${target.name}" else "MP4 ✖ — ${source.name}")
            onDone()
        }
        try {
            Transformer.Builder(app)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) = finish(true)
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) = finish(false)
                })
                .build()
                .start(MediaItem.fromUri(Uri.fromFile(source)), target.path)
        } catch (e: Exception) {
            finish(false)
        }
    }

    private fun toast(text: String) = Toast.makeText(app, text, Toast.LENGTH_SHORT).show()

    @Synchronized
    private fun write(owner: Int, data: ByteArray, offset: Int, length: Int) {
        if (owner == session) out?.write(data, offset, length)
    }

    @Synchronized
    fun tap(url: String?, data: ByteArray, offset: Int, length: Int) {
        if (url != null && url == tappedUrl) runCatching { out?.write(data, offset, length) }
    }

    private fun open(url: HttpUrl, userAgent: String): okhttp3.Response {
        val request = Request.Builder().url(url).header("User-Agent", userAgent).build()
        val next = http.newCall(request)
        call = next
        val response = next.execute()
        if (!response.isSuccessful) {
            response.close()
            throw IOException("HTTP ${response.code}")
        }
        return response
    }

    private fun copy(owner: Int, response: okhttp3.Response): Long {
        var total = 0L
        val input = response.body?.byteStream() ?: return 0L
        val buffer = ByteArray(64 * 1024)
        while (owner == session) {
            val n = input.read(buffer)
            if (n < 0) break
            write(owner, buffer, 0, n)
            total += n
        }
        return total
    }

    private fun recordStream(url: String, userAgent: String, owner: Int) {
        var failures = 0
        while (owner == session) {
            try {
                if (open(url.toHttpUrl(), userAgent).use { copy(owner, it) } > 0) failures = 0 else failures++
            } catch (e: IOException) {
                failures++
            }
            if (failures > 5) throw IOException("stream lost")
            if (owner == session) Thread.sleep(1000)
        }
    }

    private fun recordHls(url: String, userAgent: String, owner: Int) {
        var playlist = url.toHttpUrl()
        var last = -1L
        var initWritten = false
        var failures = 0
        while (owner == session) {
            try {
                val (base, text) = open(playlist, userAgent).use { it.request.url to it.body!!.string() }
                val lines = text.lines().map { it.trim() }
                if (lines.any { it.startsWith("#EXT-X-KEY") && !it.contains("METHOD=NONE") }) {
                    throw IllegalStateException("encrypted")
                }
                if (lines.any { it.startsWith("#EXT-X-STREAM-INF") }) {
                    // Master playlist: follow the variant with the highest bandwidth.
                    val best = lines.indices.filter { lines[it].startsWith("#EXT-X-STREAM-INF") }.maxByOrNull {
                        Regex("[:,]BANDWIDTH=(\\d+)").find(lines[it])?.groupValues?.get(1)?.toLong() ?: 0L
                    }!!
                    playlist = base.resolve(lines.drop(best + 1).first { it.isNotEmpty() && !it.startsWith("#") })!!
                    continue
                }
                var sequence = lines.firstOrNull { it.startsWith("#EXT-X-MEDIA-SEQUENCE:") }?.substringAfter(':')?.toLongOrNull() ?: 0L
                val init = lines.firstOrNull { it.startsWith("#EXT-X-MAP:") }?.substringAfter("URI=\"")?.substringBefore('"')
                if (init != null && !initWritten) {
                    open(base.resolve(init)!!, userAgent).use { copy(owner, it) }
                    initWritten = true
                }
                for (line in lines) {
                    if (line.isEmpty() || line.startsWith("#")) continue
                    if (sequence > last && owner == session) {
                        open(base.resolve(line)!!, userAgent).use { copy(owner, it) }
                        last = sequence
                    }
                    sequence++
                }
                failures = 0
            } catch (e: IOException) {
                if (++failures > 5) throw e
            }
            if (owner == session) Thread.sleep(3000)
        }
    }
}

/** Passes the player's bytes through and hands a copy to [Recorder]. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class RecordingDataSource(private val source: DataSource) : DataSource by source {
    private var url: String? = null

    override fun open(dataSpec: DataSpec): Long {
        url = dataSpec.uri.toString()
        return source.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val n = source.read(buffer, offset, length)
        if (n != C.RESULT_END_OF_INPUT && n > 0) Recorder.tap(url, buffer, offset, n)
        return n
    }

    override fun getUri(): Uri? = source.uri
    override fun getResponseHeaders(): Map<String, List<String>> = source.responseHeaders

    class Factory(private val upstream: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource = RecordingDataSource(upstream.createDataSource())
    }
}
