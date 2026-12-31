package com.anes.tv

import android.app.AlertDialog
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.lifecycle.lifecycleScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List as ListIcon
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.anes.tv.data.Channel
import com.anes.tv.data.DiskCache
import com.anes.tv.data.Kind
import com.anes.tv.data.ProfileType
import com.anes.tv.data.Store
import com.anes.tv.data.XtreamApi
import com.anes.tv.data.buildHttpClient
import com.anes.tv.features.StalkerLinks
import java.io.File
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

/** Built-in VLC player with a streaming-style overlay and automatic reconnect. */
class VlcPlayerActivity : ComponentActivity() {
    private lateinit var store: Store
    private lateinit var vlc: LibVLC
    private lateinit var player: MediaPlayer
    private lateinit var video: VLCVideoLayout
    private var queue: List<Channel> = emptyList()
    private var index by mutableIntStateOf(0)
    private var retries = 0
    private var startJob: Job? = null
    private var stallJob: Job? = null
    private var hideJob: Job? = null
    private var resumeAt = 0L
    private var stopped = false

    private var epgJob: Job? = null
    private var aspect = 0
    private var playingUrl = ""
    private var loading by mutableStateOf(true)
    private var barVisible by mutableStateOf(true)
    private var failed by mutableStateOf(false)
    private var playing by mutableStateOf(true)
    private var favorite by mutableStateOf(false)
    private var epg by mutableStateOf("")
    private var guide by mutableStateOf<List<Triple<String, Long, Long>>>(emptyList())
    private var listOpen by mutableStateOf(false)
    private var position by mutableLongStateOf(0L)
    private var duration by mutableLongStateOf(0L)
    private val epgApi by lazy { XtreamApi(buildHttpClient(store), DiskCache(File(cacheDir, "http"))) }

    private val accent = Color(0xFFE50914)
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
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { Screen() } }
        player.attachViews(video, null, true, false)
        lifecycleScope.launch {
            while (true) {
                playing = player.isPlaying
                position = player.time.coerceAtLeast(0)
                duration = player.length.coerceAtLeast(0)
                delay(500)
            }
        }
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
        failed = false
        position = 0
        duration = 0
        favorite = store.favorites().any { it.favKey == current.favKey }
        loadEpg(current)
        showBar()
        start()
    }

    private fun loadEpg(ch: Channel) {
        epgJob?.cancel()
        epg = ""
        guide = emptyList()
        if (ch.kind != Kind.LIVE) return
        val profile = store.profiles().firstOrNull { it.key == store.activeKey } ?: return
        val saved = com.anes.tv.features.EpgGuide.upcoming(profile.key, ch.epgId?.takeIf { it.isNotBlank() } ?: ch.id)
        if (saved.isNotEmpty()) { guide = saved.take(2).map { Triple(it.title, it.startSec, it.endSec) }; return }
        val xtream = profile.type == ProfileType.XTREAM && ch.url.startsWith(profile.host)
        if (!xtream && profile.type != ProfileType.STALKER) return
        epgJob = lifecycleScope.launch {
            try {
                val now = System.currentTimeMillis() / 1000
                val items = if (xtream) epgApi.shortEpg(profile.host, profile.user, profile.pass, ch.id)
                    else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.anes.tv.features.StalkerLinks.client(profile.url, profile.mac).shortEpg(ch.id)
                    }
                guide = items.filter { it.endSec > now }.take(2).map { Triple(it.title, it.startSec, it.endSec) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                epg = ""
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

    private fun liveMenu() {
        val ar = store.language == "ar"
        val items = if (ar) arrayOf("الصوت", "الترجمة", "حجم الصورة") else arrayOf("Audio", "Subtitles", "Picture size")
        AlertDialog.Builder(this)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> chooseTrack(audio = true)
                    1 -> chooseTrack(audio = false)
                    else -> cycleAspect()
                }
            }
            .show()
    }

    private fun toggleRecording() {
        if (current.kind != Kind.LIVE) return
        com.anes.tv.features.Recorder.toggle(this, playingUrl, current.name, store.userAgent, canTap = false, arabic = store.language == "ar")
        showBar()
    }

    private fun chooseChannel() {
        AlertDialog.Builder(this)
            .setSingleChoiceItems(queue.map { it.name }.toTypedArray(), index) { dialog, which ->
                dialog.dismiss()
                open(which)
            }
            .show()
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
        loading = true
        failed = false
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
        loading = true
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
        loading = false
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
        loading = false
        failed = true
        hideJob?.cancel()
        barVisible = true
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
        barVisible = true
        hideJob?.cancel()
        hideJob = lifecycleScope.launch {
            delay(5000)
            if (!failed && !listOpen) barVisible = false
        }
    }

    private fun seek(ms: Long) {
        if (current.kind != Kind.LIVE && player.length > 0) {
            player.setTime((player.time + ms).coerceIn(0, player.length))
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (queue.isEmpty() || event.action != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(event)
        if (current.kind == Kind.LIVE && !listOpen && !failed) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> { open(index - 1); return true }
                KeyEvent.KEYCODE_DPAD_DOWN -> { open(index + 1); return true }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                    if (!barVisible) { listOpen = true; showBar(); return true }
            }
        }
        when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_RECORD -> toggleRecording()
            KeyEvent.KEYCODE_CHANNEL_UP -> open(index + 1)
            KeyEvent.KEYCODE_CHANNEL_DOWN -> open(index - 1)
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { toggle(); showBar() }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                // With the controls open the keys move between buttons.
                if (barVisible) {
                    showBar()
                    return super.dispatchKeyEvent(event)
                }
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> open(index + 1)
                    KeyEvent.KEYCODE_DPAD_DOWN -> open(index - 1)
                    KeyEvent.KEYCODE_DPAD_LEFT -> seek(-10_000)
                    KeyEvent.KEYCODE_DPAD_RIGHT -> seek(10_000)
                    else -> showBar()
                }
            }
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    @Composable
    private fun Screen() {
        val ar = store.language == "ar"
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
                    detectTapGestures { if (barVisible && !failed) { barVisible = false; listOpen = false } else showBar() }
                },
            ) {
                AndroidView(factory = { video }, modifier = Modifier.fillMaxSize())
                if (loading && !failed) CircularProgressIndicator(Modifier.align(Alignment.Center), color = accent)
                if (barVisible) Controls(ar)
            }
        }
    }

    @Composable
    private fun Controls(ar: Boolean) {
        val live = current.kind == Kind.LIVE
        if (live) {
            val nowSec = System.currentTimeMillis() / 1000
            val first = guide.getOrNull(0)
            val second = guide.getOrNull(1)
            val progress = if (first == null) 0f else (nowSec - first.second).toFloat() / (first.third - first.second).coerceAtLeast(1L)
            com.anes.tv.ui.LiveOverlay(
                store.language, queue, index,
                com.anes.tv.ui.LiveEpg(first?.first, first?.second, first?.third, second?.first, second?.second, progress),
                favorite, listOpen,
                onExit = { finish() },
                onRecord = { toggleRecording() },
                onFavorite = { showBar(); favorite = store.toggleFavorite(current) },
                onSettings = { showBar(); liveMenu() },
                onToggleList = { listOpen = !listOpen; showBar() },
                onPick = { listOpen = false; open(it) },
            )
            return
        }
        val recording = com.anes.tv.features.Recorder.recording
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        fun t(a: String, e: String) = if (ar) a else e
        fun act(action: () -> Unit): () -> Unit = { showBar(); action() }

        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Color(0xD9000000), .3f to Color(0x33000000), .65f to Color(0x33000000), 1f to Color(0xE6000000)),
            ),
        ) {
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Round(Icons.AutoMirrored.Filled.ArrowBack, t("رجوع", "Back")) { finish() }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(current.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val info = when {
                        failed -> getString(R.string.err_playback)
                        live -> listOf(t("مباشر", "LIVE"), epg).filter { it.isNotBlank() }.joinToString(" • ")
                        else -> current.group
                    }
                    Text(info, color = Color(0xFFD0D8DD), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
                if (live) Round(if (recording) Icons.Filled.Stop else Icons.Filled.FiberManualRecord, t("تسجيل", "Record"), tint = accent, onClick = act { toggleRecording() })
                Round(if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, t("المفضلة", "Favorite"), onClick = act { favorite = store.toggleFavorite(current) })
            }

            Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(72.dp), verticalAlignment = Alignment.CenterVertically) {
                if (live) Round(Icons.Filled.SkipPrevious, t("القناة السابقة", "Previous"), 64, onClick = act { open(index - 1) })
                else Round(Icons.Filled.Replay10, t("رجوع 10 ثوانٍ", "Back 10s"), 64, onClick = act { seek(-10_000) })
                Round(
                    if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, t("تشغيل / إيقاف", "Play / pause"), 84,
                    modifier = Modifier.focusRequester(focus), background = Color(0x73000000),
                    onClick = act { toggle(); playing = !playing },
                )
                if (live) Round(Icons.Filled.SkipNext, t("القناة التالية", "Next"), 64, onClick = act { open(index + 1) })
                else Round(Icons.Filled.Forward10, t("تقديم 10 ثوانٍ", "Forward 10s"), 64, onClick = act { seek(10_000) })
            }

            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    var dragged by remember { mutableStateOf<Float?>(null) }
                    val progress = if (live) 1f else if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
                    Slider(
                        value = dragged ?: progress,
                        onValueChange = { if (!live) { dragged = it; showBar() } },
                        onValueChangeFinished = {
                            dragged?.let { if (duration > 0) { player.setTime((it * duration).toLong()); position = (it * duration).toLong() } }
                            dragged = null
                        },
                        enabled = !live,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = Color(0xFF77838C),
                            disabledThumbColor = accent, disabledActiveTrackColor = accent,
                        ),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(if (live) t("مباشر", "LIVE") else clock((duration - position).coerceAtLeast(0)), color = Color.White, fontSize = 13.sp)
                }
                CompositionLocalProvider(LocalLayoutDirection provides if (ar) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) {
                        if (current.kind == Kind.SERIES) Action(Icons.AutoMirrored.Filled.ListIcon, t("الأجزاء", "Episodes"), act { chooseChannel() })
                        if (live) Action(Icons.AutoMirrored.Filled.ListIcon, t("القنوات", "Channels"), act { chooseChannel() })
                        else if (index < queue.lastIndex) Action(Icons.Filled.SkipNext, if (current.kind == Kind.SERIES) t("الحلقة التالية", "Next episode") else t("التالي", "Next"), act { open(index + 1) })
                        Action(Icons.Filled.Audiotrack, t("الصوت", "Audio"), act { chooseTrack(audio = true) })
                        Action(Icons.Filled.ClosedCaption, t("الترجمة", "Subtitles"), act { chooseTrack(audio = false) })
                        Action(Icons.Filled.AspectRatio, t("حجم الصورة", "Picture size"), act { cycleAspect() })
                    }
                }
            }
        }
    }

    @Composable
    private fun Round(
        icon: ImageVector,
        label: String,
        size: Int = 44,
        modifier: Modifier = Modifier,
        tint: Color = Color.White,
        background: Color = Color.Transparent,
        onClick: () -> Unit,
    ) {
        IconButton(onClick = onClick, modifier = modifier.size(size.dp).background(background, CircleShape)) {
            Icon(icon, label, Modifier.size((size * .56f).dp), tint = tint)
        }
    }

    @Composable
    private fun Action(icon: ImageVector, label: String, onClick: () -> Unit) {
        TextButton(onClick = onClick, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) {
            Icon(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, fontWeight = FontWeight.Bold)
        }
    }

    private fun clock(ms: Long): String {
        val total = ms / 1000
        val h = total / 3600
        val m = total / 60 % 60
        val sec = total % 60
        return if (h > 0) String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, sec)
        else String.format(java.util.Locale.US, "%02d:%02d", m, sec)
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
