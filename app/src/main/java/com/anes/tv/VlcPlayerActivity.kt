package com.anes.tv

import android.app.AlertDialog
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.anes.tv.data.Channel
import com.anes.tv.data.DiskCache
import com.anes.tv.data.XtreamApi
import com.anes.tv.data.buildHttpClient
import java.io.File
import com.anes.tv.data.Kind
import com.anes.tv.data.ProfileType
import com.anes.tv.data.Store
import com.anes.tv.features.StalkerLinks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

/** Simple built-in VLC player: play/pause, previous/next, seek and automatic reconnect. */
class VlcPlayerActivity : ComponentActivity() {
    private lateinit var store: Store
    private lateinit var vlc: LibVLC
    private lateinit var player: MediaPlayer
    private lateinit var video: VLCVideoLayout
    private lateinit var spinner: ProgressBar
    private lateinit var nameView: TextView
    private lateinit var bar: LinearLayout
    private var queue: List<Channel> = emptyList()
    private var index = 0
    private var retries = 0
    private var startJob: Job? = null
    private var stallJob: Job? = null
    private var hideJob: Job? = null
    private var resumeAt = 0L
    private var stopped = false

    private var epgJob: Job? = null
    private var aspect = 0
    private lateinit var favButton: Button
    private lateinit var recordButton: Button
    private var playingUrl = ""
    private lateinit var epgView: TextView
    private val epgApi by lazy { XtreamApi(buildHttpClient(store), DiskCache(File(cacheDir, "http"))) }

    private val current get() = queue[index]

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        queue = PlaybackQueue.items
        if (queue.isEmpty()) {
            finish()
            return
        }
        index = PlaybackQueue.index.coerceIn(0, queue.lastIndex)
        store = Store(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        vlc = LibVLC(this, arrayListOf("--http-reconnect"))
        vlc.setUserAgent("ANES TV", store.userAgent)
        player = MediaPlayer(vlc)

        video = VLCVideoLayout(this)
        spinner = ProgressBar(this)
        nameView = TextView(this).apply { setTextColor(Color.WHITE); textSize = 18f; setPadding(24, 0, 24, 0) }
        bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xAA000000.toInt())
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            fun button(label: String, action: () -> Unit) = addView(Button(context).apply {
                text = label
                setOnClickListener { action(); showBar() }
            })
            button("⏮") { open(index - 1) }
            button("⏯") { toggle() }
            button("⏭") { open(index + 1) }
            button("🔊") { chooseTrack(audio = true) }
            button("CC") { chooseTrack(audio = false) }
            button("⛶") { cycleAspect() }
            recordButton = Button(context).apply {
                text = "●"
                setTextColor(Color.RED)
                setOnClickListener { toggleRecording() }
            }
            addView(recordButton)
            favButton = Button(context).apply {
                setOnClickListener {
                    text = if (store.toggleFavorite(current)) "★" else "☆"
                    showBar()
                }
            }
            addView(favButton)
            epgView = TextView(context).apply { setTextColor(Color.LTGRAY); textSize = 14f }
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(nameView)
                addView(epgView.apply { setPadding(24, 0, 24, 0) })
            })
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(video)
            addView(spinner, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
            addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
            setOnClickListener { showBar() }
        })
        player.attachViews(video, null, true, false)
        player.setEventListener { event ->
            when (event.type) {
                MediaPlayer.Event.Buffering ->
                    if (event.buffering >= 100f) ready() else waiting()
                MediaPlayer.Event.Playing -> {
                    if (resumeAt > 0) {
                        player.setTime(resumeAt)
                        resumeAt = 0
                    }
                }
                MediaPlayer.Event.EncounteredError -> reconnect()
                MediaPlayer.Event.EndReached ->
                    if (current.kind == Kind.LIVE) reconnect()
                    else {
                        store.setPosition(current.url, 0)
                        if (index < queue.lastIndex) open(index + 1) else finish()
                    }
            }
        }
        open(index)
    }

    private fun open(i: Int) {
        if (i !in queue.indices) return
        com.anes.tv.features.Recorder.stop()
        save()
        index = i
        retries = 0
        store.addHistory(current)
        nameView.text = current.name
        recordButton.text = "●"
        recordButton.visibility = if (current.kind == Kind.LIVE) View.VISIBLE else View.GONE
        favButton.text = if (store.favorites().any { it.favKey == current.favKey }) "★" else "☆"
        loadEpg(current)
        showBar()
        start()
    }

    private fun loadEpg(ch: Channel) {
        epgJob?.cancel()
        epgView.text = ""
        if (ch.kind != Kind.LIVE) return
        val profile = store.profiles().firstOrNull { it.key == store.activeKey } ?: return
        if (profile.type != ProfileType.XTREAM || !ch.url.startsWith(profile.host)) return
        epgJob = lifecycleScope.launch {
            try {
                val now = System.currentTimeMillis() / 1000
                epgView.text = epgApi.shortEpg(profile.host, profile.user, profile.pass, ch.id)
                    .filter { it.endSec > now }.take(2).joinToString("  •  ") { it.title }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                epgView.text = ""
            }
        }
    }

    private fun chooseTrack(audio: Boolean) {
        val tracks = (if (audio) player.audioTracks else player.spuTracks).orEmpty()
        if (tracks.isEmpty()) {
            val message = if (store.language == "ar") "لا توجد مسارات متاحة" else "No tracks available"
            android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val selected = if (audio) player.audioTrack else player.spuTrack
        AlertDialog.Builder(this)
            .setSingleChoiceItems(
                tracks.map { it.name }.toTypedArray(),
                tracks.indexOfFirst { it.id == selected },
            ) { dialog, which ->
                if (audio) player.setAudioTrack(tracks[which].id) else player.setSpuTrack(tracks[which].id)
                dialog.dismiss()
            }
            .show()
    }

    private fun toggleRecording() {
        if (current.kind != Kind.LIVE) return
        com.anes.tv.features.Recorder.toggle(this, playingUrl, current.name, store.userAgent, canTap = false, arabic = store.language == "ar")
        recordButton.text = if (com.anes.tv.features.Recorder.recording) "■" else "●"
        showBar()
    }

    private fun cycleAspect() {
        val modes = listOf(
            MediaPlayer.ScaleType.SURFACE_BEST_FIT,
            MediaPlayer.ScaleType.SURFACE_FIT_SCREEN,
            MediaPlayer.ScaleType.SURFACE_FILL,
        )
        aspect = (aspect + 1) % modes.size
        player.setVideoScale(modes[aspect])
    }

    private fun start(delayMs: Long = 0) {
        stallJob?.cancel()
        stallJob = null
        startJob?.cancel()
        spinner.visibility = View.VISIBLE
        val ch = current
        startJob = lifecycleScope.launch {
            delay(delayMs)
            player.stop()
            var url = ch.url
            if (StalkerLinks.isPending(url)) {
                val profile = store.profiles().firstOrNull { it.key == store.activeKey && it.type == ProfileType.STALKER }
                url = try {
                    withContext(Dispatchers.IO) { StalkerLinks.resolve(profile!!, ch.url) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    fail()
                    return@launch
                }
            }
            playingUrl = url
            resumeAt = if (ch.kind == Kind.LIVE) 0L else store.position(ch.url)
            val media = Media(vlc, Uri.parse(url))
            when (store.decodeMode) {
                "sw", "software" -> media.setHWDecoderEnabled(false, false)
                "hw", "hardware" -> media.setHWDecoderEnabled(true, true)
                else -> media.setHWDecoderEnabled(true, false)
            }
            val cacheMs = maxOf(3, store.prebufferSeconds) * 1000
            media.addOption(":network-caching=$cacheMs")
            player.media = media
            media.release()
            player.play()
            waiting()
        }
    }

    private fun waiting() {
        spinner.visibility = View.VISIBLE
        if (current.kind != Kind.LIVE || stallJob?.isActive == true) return
        stallJob = lifecycleScope.launch {
            delay(maxOf(12, store.prebufferSeconds + 10) * 1000L)
            stallJob = null
            reconnect()
        }
    }

    private fun ready() {
        stallJob?.cancel()
        stallJob = null
        spinner.visibility = View.GONE
        retries = 0
    }

    private fun reconnect() {
        if (stopped) return
        if (retries >= 3) {
            fail()
            return
        }
        retries++
        if (current.kind != Kind.LIVE) save()
        start(1500L * retries)
    }

    private fun fail() {
        stallJob?.cancel()
        stallJob = null
        spinner.visibility = View.GONE
        nameView.text = getString(R.string.err_playback)
        hideJob?.cancel()
        bar.visibility = View.VISIBLE
    }

    private fun toggle() {
        if (player.isPlaying) {
            stallJob?.cancel()
            stallJob = null
            player.pause()
        } else if (retries >= 3) {
            open(index)
        } else {
            player.play()
        }
    }

    private fun showBar() {
        bar.visibility = View.VISIBLE
        hideJob?.cancel()
        hideJob = lifecycleScope.launch {
            delay(5000)
            bar.visibility = View.GONE
        }
    }

    private fun seek(ms: Long) {
        if (current.kind != Kind.LIVE && player.length > 0) {
            player.setTime((player.time + ms).coerceIn(0, player.length))
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (queue.isEmpty() || event.action != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(event)
        val hidden = bar.visibility != View.VISIBLE
        when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_RECORD -> toggleRecording()
            KeyEvent.KEYCODE_CHANNEL_UP -> open(index + 1)
            KeyEvent.KEYCODE_CHANNEL_DOWN -> open(index - 1)
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> toggle()
            KeyEvent.KEYCODE_DPAD_UP -> open(index + 1)
            KeyEvent.KEYCODE_DPAD_DOWN -> open(index - 1)
            KeyEvent.KEYCODE_DPAD_LEFT -> if (hidden) seek(-10_000) else return super.dispatchKeyEvent(event)
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (hidden) seek(10_000) else return super.dispatchKeyEvent(event)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER ->
                if (hidden) showBar() else return super.dispatchKeyEvent(event)
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    private fun save() {
        if (current.kind == Kind.LIVE || !::player.isInitialized) return
        val length = player.length
        val time = player.time
        if (length < 120_000) return
        store.setPosition(current.url, if (time > 15_000 && time < length - 30_000) time else 0L)
    }

    override fun onStart() {
        super.onStart()
        if (stopped) {
            stopped = false
            player.attachViews(video, null, true, false)
            start()
        }
    }

    override fun onStop() {
        super.onStop()
        if (queue.isEmpty()) return
        stopped = true
        com.anes.tv.features.Recorder.stop()
        save()
        startJob?.cancel()
        stallJob?.cancel()
        stallJob = null
        player.stop()
        player.detachViews()
    }

    override fun onDestroy() {
        if (::player.isInitialized) {
            player.setEventListener(null)
            player.release()
            vlc.release()
        }
        super.onDestroy()
    }
}
