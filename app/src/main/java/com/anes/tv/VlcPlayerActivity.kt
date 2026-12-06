package com.anes.tv

import android.app.AlertDialog
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf as stateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.anes.tv.data.Channel
import com.anes.tv.data.DiskCache
import com.anes.tv.data.EpgItem
import com.anes.tv.data.Kind
import com.anes.tv.data.ProfileType
import com.anes.tv.data.Store
import com.anes.tv.data.XtreamApi
import com.anes.tv.data.buildHttpClient
import com.anes.tv.features.SubtitleHelper
import com.anes.tv.ui.AnesTheme
import com.anes.tv.ui.TvCard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import java.io.File
import java.util.ArrayList
import kotlin.math.roundToInt

/**
 * Native LibVLC playback screen. The video is a SurfaceView; the controls are a Compose layer on top.
 * Control panel style (Settings): glass | classic | minimal.
 */
class VlcPlayerActivity : ComponentActivity() {
    private var libVlc: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private lateinit var store: Store
    private lateinit var epgApi: XtreamApi
    private lateinit var controlStyle: String
    private var queue: List<Channel> = emptyList()
    private var index = 0
    private var pickTranslate = false
    private var aspectMode = 0
    private var pollJob: Job? = null

    // UI state read by the Compose overlay
    private var showUi by stateOf(true)
    private var showSide by stateOf(false)
    private var uiTick by stateOf(0L)
    private var playing by stateOf(false)
    private var posMs by stateOf(0L)
    private var durMs by stateOf(0L)
    private var clock by stateOf("")
    private var curIndex by stateOf(0)
    private var favorite by stateOf(false)
    private var notice by stateOf<String?>(null)
    private var epgNow by stateOf<EpgItem?>(null)
    private var epgNext by stateOf<EpgItem?>(null)
    private var epgFrac by stateOf(0f)
    private var volume by stateOf(0f)
    private var brightness by stateOf(0.5f)
    private var aspectLabel by stateOf("")

    private val pickSubtitle = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) loadSubtitle(null, uri, pickTranslate)
    }

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(newBase.withAppLocale())

    /** Label for the language saved in Settings (ar / en / fr). */
    private fun tr(ar: String, en: String, fr: String = en): String = when (store.language) {
        "ar" -> ar
        "fr" -> fr
        else -> en
    }

    private val audio by lazy { getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        queue = PlaybackQueue.items
        if (queue.isEmpty()) { finish(); return }
        index = PlaybackQueue.index.coerceIn(0, queue.lastIndex)
        curIndex = index
        store = Store(this)
        controlStyle = store.controlStyle
        epgApi = XtreamApi(buildHttpClient(store), DiskCache(File(cacheDir, "http")))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).hide(WindowInsetsCompat.Type.systemBars())
        brightness = window.attributes.screenBrightness.let { if (it < 0f) 0.5f else it }
        volume = currentVolume()

        val video = SurfaceView(this)
        val overlay = ComposeView(this).apply {
            setContent { AnesTheme(store.paletteId) { PlayerOverlay() } }
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            addView(video, FrameLayout.LayoutParams(-1, -1))
            addView(overlay, FrameLayout.LayoutParams(-1, -1))
        })

        val options = ArrayList<String>().apply { add("--network-caching=${(store.bufferSeconds * 1000).coerceIn(5000, 120000)}") }
        val vlc = LibVLC(this, options)
        libVlc = vlc
        mediaPlayer = MediaPlayer(vlc).also { player ->
            player.vlcVout.setVideoView(video)
            player.vlcVout.attachViews()
        }
        applyAspect(0)
        play(index)
        startPolling()
    }

    // ---------------- playback ----------------

    private fun play(next: Int) {
        if (queue.isEmpty()) return
        index = next.coerceIn(0, queue.lastIndex)
        curIndex = index
        val channel = queue[index]
        store.addHistory(channel)
        favorite = store.favorites().any { it.favKey == channel.favKey }
        epgNow = null
        epgNext = null
        loadEpg(channel)
        val vlc = libVlc ?: return
        val media = Media(vlc, Uri.parse(channel.url)).apply {
            addOption(":http-user-agent=${store.userAgent}")
            addOption(":network-caching=${(store.bufferSeconds * 1000).coerceIn(5000, 120000)}")
        }
        mediaPlayer?.media = media
        media.release()
        mediaPlayer?.play()
    }

    private fun togglePlay() {
        mediaPlayer?.let { if (it.isPlaying) it.pause() else it.play() }
        touch()
    }

    private fun seekBy(ms: Long) {
        mediaPlayer?.let { it.time = (it.time + ms).coerceAtLeast(0L) }
        touch()
    }

    private fun applyAspect(mode: Int) {
        val p = mediaPlayer ?: return
        aspectMode = mode
        val dm = resources.displayMetrics
        when (mode) {
            0 -> { p.setAspectRatio(null); p.setScale(0f) }                       // fit
            1 -> { p.setAspectRatio("16:9"); p.setScale(0f) }
            2 -> { p.setAspectRatio("${dm.widthPixels}:${dm.heightPixels}"); p.setScale(0f) } // fill
            else -> { p.setAspectRatio(null); p.setScale(1f) }                    // original
        }
        aspectLabel = aspectNames()[mode]
    }

    private fun aspectNames() = listOf(
        tr("ملاءمة", "Fit", "Ajuster"), "16:9",
        tr("ملء الشاشة", "Fill", "Plein écran"), tr("أصلي", "Original", "Original"),
    )

    private fun cycleAspect() { applyAspect((aspectMode + 1) % 4); touch() }

    private fun showAspectMenu() {
        val names = aspectNames().toTypedArray()
        AlertDialog.Builder(this).setTitle(tr("أبعاد الشاشة", "Aspect ratio", "Format de l'image"))
            .setItems(names) { _, i -> applyAspect(i) }
            .setNegativeButton(tr("إغلاق", "Close", "Fermer"), null).show()
    }

    private fun flash(msg: String) {
        notice = msg
        lifecycleScope.launch { delay(2000); notice = null }
    }

    private fun unavailable() = flash(tr("غير متوفر لهذا السيرفر بعد", "Not available for this server yet", "Pas encore disponible pour ce serveur"))

    private fun startPolling() {
        pollJob = lifecycleScope.launch {
            while (isActive) {
                mediaPlayer?.let { p ->
                    playing = p.isPlaying
                    posMs = p.time
                    durMs = p.length
                }
                val c = java.util.Calendar.getInstance()
                clock = "%02d:%02d".format(c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE))
                epgNow?.let { now ->
                    val t = System.currentTimeMillis() / 1000
                    epgFrac = ((t - now.startSec).toFloat() / (now.endSec - now.startSec).coerceAtLeast(1L)).coerceIn(0f, 1f)
                }
                delay(500)
            }
        }
    }

    private fun loadEpg(ch: Channel) {
        if (ch.kind != Kind.LIVE) return
        val profile = store.profiles().firstOrNull { it.key == store.activeKey } ?: return
        if (profile.type != ProfileType.XTREAM || !ch.url.startsWith(profile.host)) return
        lifecycleScope.launch {
            try {
                val items = epgApi.shortEpg(profile.host, profile.user, profile.pass, ch.id)
                if (queue.getOrNull(index)?.favKey != ch.favKey) return@launch
                val now = System.currentTimeMillis() / 1000
                val cur = items.firstOrNull { now >= it.startSec && now < it.endSec }
                epgNow = cur
                epgNext = items.firstOrNull { it.startSec >= (cur?.endSec ?: now) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    // ---------------- menus (audio, subtitles) ----------------

    private fun mark(selected: Boolean) = if (selected) "✓ " else "    "

    private fun trackLabel(name: String?, id: Int): String = name?.takeIf { it.isNotBlank() } ?: "Track $id"

    private fun showAudioMenu() {
        val player = mediaPlayer ?: return
        val tracks = player.audioTracks?.filter { it.id != -1 }.orEmpty()
        if (tracks.isEmpty()) { flash(tr("لا توجد مسارات صوت", "No audio tracks", "Aucune piste audio")); return }
        val current = player.audioTrack
        val labels = tracks.map { t -> mark(t.id == current) + trackLabel(t.name, t.id) }
        AlertDialog.Builder(this)
            .setTitle(tr("الصوت", "Audio", "Audio"))
            .setItems(labels.toTypedArray()) { _, i -> player.setAudioTrack(tracks[i].id) }
            .setNegativeButton(tr("إغلاق", "Close", "Fermer"), null)
            .show()
    }

    private fun showSubtitleMenu() {
        val player = mediaPlayer ?: return
        val current = player.spuTrack
        val labels = ArrayList<String>()
        val actions = ArrayList<() -> Unit>()
        labels += mark(current == -1) + tr("إيقاف", "Off", "Désactivés")
        actions += { player.setSpuTrack(-1) }
        player.spuTracks?.filter { it.id != -1 }?.forEach { t ->
            labels += mark(t.id == current) + trackLabel(t.name, t.id)
            actions += { player.setSpuTrack(t.id) }
        }
        labels += "    " + tr("تحميل ترجمة من رابط", "Load subtitle from URL", "Charger les sous-titres depuis un lien")
        actions += { askUrl(false) }
        labels += "    " + tr("تحميل ترجمة من ملف", "Load subtitle from file", "Charger les sous-titres depuis un fichier")
        actions += { pickTranslate = false; pickSubtitle.launch(arrayOf("*/*")) }
        labels += "    " + tr("ترجمة تلقائية من رابط", "Auto-translate from URL", "Traduction auto depuis un lien")
        actions += { translateFlow(1) }
        labels += "    " + tr("ترجمة تلقائية من ملف", "Auto-translate from file", "Traduction auto depuis un fichier")
        actions += { translateFlow(2) }
        AlertDialog.Builder(this).setTitle(tr("الترجمة", "Subtitles", "Sous-titres"))
            .setItems(labels.toTypedArray()) { _, i -> actions[i]() }.show()
    }

    private fun askUrl(translate: Boolean) {
        val input = EditText(this).apply { hint = "URL (SRT / VTT)"; setSingleLine() }
        AlertDialog.Builder(this).setTitle(tr("رابط الترجمة", "Subtitle URL", "Lien des sous-titres")).setView(input)
            .setPositiveButton(tr("تحميل", "Load", "Charger")) { _, _ ->
                input.text.toString().trim().takeIf { it.isNotEmpty() }?.let { loadSubtitle(it, null, translate) }
            }
            .setNegativeButton(tr("إلغاء", "Cancel", "Annuler"), null).show()
    }

    private fun translateFlow(kind: Int) {
        val proceed = { if (kind == 1) askUrl(true) else { pickTranslate = true; pickSubtitle.launch(arrayOf("*/*")) } }
        if (store.translateConsent) proceed() else {
            AlertDialog.Builder(this).setTitle(tr("ترجمة تلقائية", "Auto-translation", "Traduction automatique"))
                .setMessage(tr(
                    "سيتم إرسال نص الترجمة إلى خدمة MyMemory الخارجية لترجمته. الخدمة المجانية لها حصة يومية محدودة. هل توافق؟",
                    "The subtitle text will be sent to the external MyMemory service for translation. The free service has a limited daily quota. Continue?",
                    "Le texte des sous-titres sera envoyé au service externe MyMemory pour traduction. Le service gratuit a un quota quotidien limité. Continuer ?",
                ))
                .setPositiveButton(tr("موافق", "Agree", "Accepter")) { _, _ -> store.translateConsent = true; proceed() }
                .setNegativeButton(tr("إلغاء", "Cancel", "Annuler"), null).show()
        }
    }

    private fun loadSubtitle(url: String?, uri: Uri?, translate: Boolean) {
        lifecycleScope.launch {
            try {
                val target = if (translate) store.translateLang else null
                val r = SubtitleHelper.prepare(this@VlcPlayerActivity, url, uri, target, store.language == "ar") { msg ->
                    runOnUiThread { flash(msg) }
                }
                mediaPlayer?.addSlave(IMedia.Slave.Type.Subtitle, Uri.fromFile(r.file), true)
                flash(r.note ?: tr("تمت إضافة الترجمة", "Subtitle added", "Sous-titres ajoutés"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                flash(e.message ?: tr("فشل تحميل الترجمة", "Subtitle failed", "Échec du chargement des sous-titres"))
            }
        }
    }

    // ---------------- volume / brightness ----------------

    private fun currentVolume(): Float {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
    }

    private fun setVolume(v: Float) {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v * max).roundToInt(), 0)
        volume = v
    }

    private fun setBrightness(v: Float) {
        window.attributes = window.attributes.also { it.screenBrightness = v }
        brightness = v
    }

    // ---------------- UI state helpers ----------------

    private fun touch(show: Boolean = true) {
        showUi = show
        uiTick = System.currentTimeMillis()
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN) {
            when (e.keyCode) {
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_GUIDE -> { showSide = !showSide; touch(); return true }
            }
            if (!showSide) {
                when (e.keyCode) {
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { togglePlay(); return true }
                    KeyEvent.KEYCODE_DPAD_LEFT -> { seekBy(-10_000); return true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { seekBy(10_000); return true }
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> { play(index + 1); touch(); return true }
                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> { play(index - 1); touch(); return true }
                }
            }
        }
        return super.dispatchKeyEvent(e)
    }

    override fun onStop() { super.onStop(); mediaPlayer?.pause() }

    override fun onDestroy() {
        pollJob?.cancel()
        mediaPlayer?.let { it.stop(); it.vlcVout.detachViews(); it.release() }
        mediaPlayer = null
        libVlc?.release()
        libVlc = null
        super.onDestroy()
    }

    // ---------------- Compose overlay ----------------

    @Composable
    private fun PlayerOverlay() {
        LaunchedEffect(uiTick, playing) {
            if (showUi && playing) {
                delay(4000)
                showUi = false
            }
        }
        Box(
            Modifier.fillMaxSize().clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null,
            ) { touch(!showUi) },
        ) {
            if (showSide) ChannelsPanel(Modifier.align(Alignment.CenterStart))
            if (showUi) {
                TopBar(Modifier.align(Alignment.TopCenter))
                Column(Modifier.align(Alignment.BottomCenter)) {
                    BottomBar()
                    MiniEpg()
                }
                Sliders(Modifier.align(Alignment.CenterEnd))
            }
            notice?.let { msg ->
                Box(Modifier.align(Alignment.Center).panel(controlStyle).padding(horizontal = 18.dp, vertical = 10.dp)) {
                    T(msg, 15, bold = true)
                }
            }
        }
    }

    @Composable
    private fun TopBar(modifier: Modifier) {
        val ch = queue.getOrNull(curIndex)
        Row(
            modifier.fillMaxWidth().padding(16.dp).panel(controlStyle).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(Color.White),
                contentAlignment = Alignment.Center,
            ) { T(ch?.name?.take(3).orEmpty(), 12, bold = true, color = Color(0xFF1C2A4A)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(ch?.name.orEmpty(), 18, bold = true)
                    Spacer(Modifier.width(8.dp))
                    LiveBadge()
                }
                T(epgNow?.title ?: "—", 14)
            }
            Pill(aspectLabel.ifEmpty { "16:9" }) { showAspectMenu() }
            Spacer(Modifier.width(8.dp))
            Pill(tr("الصوت", "Audio", "Audio")) { showAudioMenu() }
            Spacer(Modifier.width(8.dp))
            Pill("CC") { showSubtitleMenu() }
            Spacer(Modifier.width(8.dp))
            Pill("⚙") { showAspectMenu() }
            Spacer(Modifier.width(12.dp))
            T(clock, 15, bold = true)
        }
    }

    @Composable
    private fun BottomBar() {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).panel(controlStyle).padding(14.dp)) {
            ProgressRow()
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill(if (favorite) "★" else "☆") {
                        val ch = queue.getOrNull(index)
                        if (ch != null) favorite = store.toggleFavorite(ch)
                    }
                    Pill("⧉ PiP") { unavailable() }
                    Pill("↺ Catch-up") { unavailable() }
                    Pill("Cast") { unavailable() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill("⏮") { play(index - 1) }
                    Pill("⏪10") { seekBy(-10_000) }
                    Pill(if (playing) "❚❚" else "▶", big = true) { togglePlay() }
                    Pill("10⏩") { seekBy(10_000) }
                    Pill("⏭") { play(index + 1) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(tr("الصوت", "Audio", "Audio")) { showAudioMenu() }
                    Pill("CC") { showSubtitleMenu() }
                }
            }
        }
    }

    @Composable
    private fun ProgressRow() {
        val isLive = durMs <= 0L
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            T(fmt(posMs), 12)
            Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33FFFFFF))) {
                val frac = if (isLive) 1f else (posMs.toFloat() / durMs).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(Color(0xFF8B5CF6)))
            }
            if (isLive) LiveBadge() else T("-" + fmt(durMs - posMs), 12)
        }
    }

    @Composable
    private fun MiniEpg() {
        val now = epgNow
        val next = epgNext
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).panel(controlStyle).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            T(tr("الآن", "Now", "Maintenant"), 12, color = Color(0xFFC9C2E6))
            T(now?.title ?: "—", 14, bold = true)
            if (now != null) T("${hm(now.startSec)} – ${hm(now.endSec)}", 12, color = Color(0xFFC9C2E6))
            Box(Modifier.width(160.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33FFFFFF))) {
                Box(Modifier.fillMaxWidth(epgFrac).fillMaxHeight().background(Color(0xFF8B5CF6)))
            }
            Spacer(Modifier.weight(1f))
            T(tr("التالي", "Next", "Ensuite"), 12, color = Color(0xFFC9C2E6))
            T(next?.title ?: "—", 14)
            if (next != null) T(hm(next.startSec), 12, color = Color(0xFFC9C2E6))
        }
    }

    @Composable
    private fun ChannelsPanel(modifier: Modifier) {
        Column(modifier.padding(16.dp).width(300.dp).fillMaxHeight(0.85f).panel(controlStyle).padding(12.dp)) {
            T(tr("القنوات", "Channels", "Chaînes"), 14, bold = true)
            Spacer(Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(queue) { i, ch ->
                    TvCard(
                        onClick = { play(i); touch() },
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        selected = i == curIndex,
                    ) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                T(ch.name, 14, bold = true)
                                T(ch.group, 11, color = Color(0xFFC9C2E6))
                            }
                            LiveBadge()
                        }
                    }
                }
            }
        }
    }

    /** Right-hand volume and brightness bars; drag up or down. */
    @Composable
    private fun Sliders(modifier: Modifier) {
        Row(modifier.padding(16.dp).panel(controlStyle).padding(vertical = 12.dp, horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            VerticalBar(volume, "🔊") { setVolume(it) }
            VerticalBar(brightness, "☀") { setBrightness(it) }
        }
    }

    @Composable
    private fun VerticalBar(value: Float, icon: String, onChange: (Float) -> Unit) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            T(icon, 16)
            Box(
                Modifier.width(18.dp).height(180.dp).clip(RoundedCornerShape(9.dp)).background(Color(0x33FFFFFF))
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { change, _ ->
                            onChange(1f - (change.position.y / size.height).coerceIn(0f, 1f))
                        }
                    },
            ) {
                Box(Modifier.fillMaxWidth().fillMaxHeight(value.coerceIn(0f, 1f)).align(Alignment.BottomCenter).background(Color(0xFF8B5CF6)))
            }
            T("${(value * 100).roundToInt()}", 11, color = Color(0xFFC9C2E6))
        }
    }

    @Composable
    private fun Pill(label: String, big: Boolean = false, onClick: () -> Unit) {
        TvCard(
            onClick,
            Modifier.height(if (big) 56.dp else 40.dp).then(if (big) Modifier.width(72.dp) else Modifier),
            shape = RoundedCornerShape(if (big) 28.dp else 10.dp),
            background = if (big) Color(0xFF8B5CF6) else Color(0x33FFFFFF),
        ) {
            Box(Modifier.fillMaxSize().padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                T(label, if (big) 20 else 13, bold = big)
            }
        }
    }

    @Composable
    private fun LiveBadge() {
        Box(Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFFE5484D)).padding(horizontal = 7.dp, vertical = 2.dp)) {
            T("LIVE", 11, bold = true)
        }
    }

    @Composable
    private fun T(text: String, size: Int = 14, bold: Boolean = false, color: Color = Color.White) {
        Text(
            text,
            color = color,
            fontSize = size.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }

    private fun Modifier.panel(style: String): Modifier = when (style) {
        "classic" -> this.background(Color(0xF015161B), RoundedCornerShape(14.dp))
        "minimal" -> this.background(
            Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))), RoundedCornerShape(14.dp),
        )
        else -> this.background(Color(0x9912101E), RoundedCornerShape(16.dp))
            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(16.dp))
    }

    private fun fmt(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0L)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
    }

    private fun hm(sec: Long): String =
        java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(sec * 1000))
}
