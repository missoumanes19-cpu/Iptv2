package com.anes.tv

import com.anes.tv.ui.SkinIcon

import android.net.Uri
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Build
import android.util.Rational
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.media3.datasource.DefaultDataSource
import com.anes.tv.features.SubtitleHelper
import com.anes.tv.features.OpenSubtitlesClient
import com.anes.tv.features.Privacy
import com.anes.tv.features.SmartSubtitles
import com.anes.tv.features.SubtitleTranslator
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.TrackSelectionOverride
import com.anes.tv.ui.ChromeActions
import com.anes.tv.ui.ChromeData
import com.anes.tv.ui.PlayerChrome
import com.anes.tv.ui.streamHdrLabel
import com.anes.tv.ui.subtitleStyleChoices
import kotlin.math.roundToInt
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import android.util.TypedValue
import com.anes.tv.data.Channel
import com.anes.tv.data.DiskCache
import com.anes.tv.data.EpgItem
import com.anes.tv.data.Kind
import com.anes.tv.data.ProfileType
import com.anes.tv.data.Store
import com.anes.tv.data.XtreamApi
import com.anes.tv.data.buildHttpClient
import com.anes.tv.ui.AnesTheme
import com.anes.tv.ui.IndependentDesign
import com.anes.tv.ui.Gold
import com.anes.tv.ui.TvCard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class TrackOption(val label: String, val group: Tracks.Group?, val index: Int, val selected: Boolean, val supported: Boolean = true)

class PlayerActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(newBase.withAppLocale())


    private lateinit var store: Store
    private lateinit var player: ExoPlayer
    private lateinit var epgApi: XtreamApi
    private var queue: List<Channel> = emptyList()

    private var index by mutableIntStateOf(0)
    private var controls by mutableStateOf(true)
    private var playing by mutableStateOf(true)
    private var buffering by mutableStateOf(true)
    private var error by mutableStateOf<String?>(null)
    private var positionMs by mutableLongStateOf(0L)
    private var durationMs by mutableLongStateOf(0L)
    private var scrubbing by mutableStateOf(false)
    private var resize by mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT)
    private var speed by mutableFloatStateOf(1f)
    private var epg by mutableStateOf<List<EpgItem>>(emptyList())
    private var tracks by mutableStateOf(Tracks.EMPTY)
    /** Subtitle files attached by the app; each has its own id so its track can be found after a reload. */
    private val extSubs = ArrayList<MediaItem.SubtitleConfiguration>()
    private var lastSubtitleSource: File? = null
    private var extCounter = 0
    private var pendingExtId: String? = null
    private var pendingExtExplicit = false
    /** The subtitle the user was watching before a reload, and whether subtitles were turned off. */
    private var keepTextKey: String? = null
    private var keepTextDisabled = false
    private var tracksDialog by mutableStateOf<Int?>(null)
    private var isFav by mutableStateOf(false)
    private var subUrlDialog by mutableStateOf<Boolean?>(null) // value = translate?
    private var consentFor by mutableStateOf<Int?>(null) // 1 = from URL, 2 = from file
    private var subStatus by mutableStateOf<String?>(null)

    // Live translation of the movie's own (embedded) subtitle line by line, like the Flutter version.
    private var liveTrOn by mutableStateOf(false)
    private var liveTrText by mutableStateOf<String?>(null)
    private var liveTrSrc = ""
    private var liveErrShown = false
    private var bitmapWarned = false
    private var liveTrShownAt = 0L
    private var liveTrHold: Job? = null
    private val liveTrCache = object : LinkedHashMap<String, String>(256, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, String>?) = size > 1500
    }
    private var liveTranslator: com.anes.tv.features.SubtitleTranslator? = null
    private var sideOpen by mutableStateOf(false)
    private var notice by mutableStateOf<String?>(null)
    private var volume by mutableStateOf(0f)
    private var brightness by mutableStateOf(0.5f)
    private var playerView: PlayerView? = null
    private var pickTranslate = false
    private val pickSubtitle = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) loadSubtitle(null, uri, pickTranslate)
    }

    private fun tr(ar: String, en: String, fr: String = en): String = when (store.language) {
        "ar" -> ar
        "fr" -> fr
        else -> en
    }

    private var hideJob: Job? = null
    private var retryJob: Job? = null
    private var endedRetries = 0
    private var retries = 0
    // Adaptive recovery: count genuine rebuffer events after the first successful start.
    private val recentStalls = ArrayDeque<Long>()
    private var hadReadyPlayback = false
    private var lastStallAtMs = 0L
    private var adaptiveQualityReduced = false

    private val current: Channel get() = queue[index]
    private val seekable: Boolean get() = durationMs > 0

    // Live time-shift: the player plays at once while the last SHIFT_WINDOW_MS stay buffered, so live can be rewound.
    private var shiftStartMs by mutableLongStateOf(0L)
    private var shiftWindowMs by mutableLongStateOf(0L)

    // ------------------------------------------------------------------ lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        queue = PlaybackQueue.items
        startSubs = PlaybackQueue.pendingSubtitles
        PlaybackQueue.pendingSubtitles = emptyList()
        if (queue.isEmpty() && savedInstanceState != null) restoreFrom(savedInstanceState)
        if (queue.isEmpty()) {
            finish()
            return
        }
        store = Store(this)
        index = PlaybackQueue.index.coerceIn(0, queue.lastIndex)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        brightness = window.attributes.screenBrightness.let { if (it < 0f) 0.5f else it }
        volume = currentVolume()
        val client = buildHttpClient(store)
        epgApi = XtreamApi(client, DiskCache(File(cacheDir, "http")))

        // Match the Flutter/MPV buffering policy: live starts with a 30s read-ahead,
        // VOD uses the configured prebuffer plan, and memory is capped at 64/32 MB.
        val weakDevice = PlayerTuning.constrained(this@PlayerActivity, store.weakDevice)
        val playerBuffer = PlayerTuning.config(
            context = this,
            live = current.kind == Kind.LIVE,
            prebufferSeconds = store.prebufferSeconds,
            cacheMb = store.cacheMb,
            weakDevice = weakDevice,
        )
        val loadControl = PlayerTuning.buildLoadControl(playerBuffer)
        resize = when (store.aspect) {
            "cover" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            "stretch" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        val dataSources = OkHttpDataSource.Factory(client).setUserAgent(store.userAgent)
        player = ExoPlayer.Builder(this, DefaultRenderersFactory(this).setEnableDecoderFallback(true))
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(this, dataSources)))
            .build()
        player.addListener(playerListener)

        setContent { AnesTheme(store.paletteId, store.uiStyle) { IndependentDesign("player", store.paletteId, store.uiStyle) { PlayerUi() } } }
        play(index)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) &&
            ::player.isInitialized && player.isPlaying) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode && ::player.isInitialized) player.playWhenReady = true
    }

    override fun onStop() {
        super.onStop()
        if (::player.isInitialized) {
            savePosition()
            player.pause()
        }
    }

    override fun onDestroy() {
        if (::player.isInitialized) {
            savePosition()
            player.removeListener(playerListener)
            player.release()
        }
        super.onDestroy()
    }

    // ------------------------------------------------------------------ playback

    private var startSubs: List<String> = emptyList()

    /** Loads the subtitle files saved with an offline download, once, when the video is ready. */
    private fun takeStartSubs() {
        val subs = startSubs
        if (subs.isEmpty()) return
        startSubs = emptyList()
        subs.forEach { loadSubtitle(null, Uri.fromFile(File(it)), false) }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }

        override fun onCues(cueGroup: CueGroup) {
            if (liveTrOn) {
                // Picture subtitles (PGS, VobSub) have no text to translate: say so instead of showing nothing.
                if (!bitmapWarned && cueGroup.cues.isNotEmpty() && cueGroup.cues.all { it.bitmap != null && it.text == null }) {
                    bitmapWarned = true
                    flash(tr("هذه الترجمة مصوّرة ولا يمكن ترجمة نصها، اختر ترجمة نصية", "This subtitle is an image track: its text cannot be translated", "Ce sous-titre est une image : choisissez une piste texte"), 6000L)
                }
                onLiveSubText(cueGroup.cues.joinToString(" ") { it.text?.toString().orEmpty() })
            }
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) {
                takeStartSubs()
                hadReadyPlayback = true
                // Four calm minutes restore automatic ABR selection.
                if (adaptiveQualityReduced && lastStallAtMs > 0L &&
                    android.os.SystemClock.elapsedRealtime() - lastStallAtMs >= 4 * 60_000L) {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .clearOverridesOfType(C.TRACK_TYPE_VIDEO).build()
                    adaptiveQualityReduced = false
                    recentStalls.clear()
                }
            }
            if (state == Player.STATE_BUFFERING && hadReadyPlayback && player.playWhenReady && store.adaptiveCache) {
                registerRebufferAndAdapt()
            }
            buffering = state == Player.STATE_BUFFERING
            when (state) {
                Player.STATE_READY -> {
                    error = null
                    retries = 0
                    endedRetries = 0
                    durationMs = if (player.isCurrentMediaItemLive || player.duration == C.TIME_UNSET) 0L else player.duration
                }
                Player.STATE_ENDED -> onEnded()
            }
        }

        override fun onPlayerError(e: PlaybackException) {
            if (retries < 3) {
                retries++
                scheduleRetry(1500L * retries)
            } else {
                error = getString(R.string.err_playback) + " (" + e.errorCodeName + ")"
                controls = true
            }
        }

        override fun onTracksChanged(t: Tracks) {
            tracks = t
            if (pendingExtId != null) applySubtitleChoice(t)
            else restoreSubtitlePreference(t)
        }

    }

    /** Mirrors Flutter PlaybackTuning: 2/4/6 stalls in a rolling 3-minute window. */
    private fun registerRebufferAndAdapt() {
        val now = android.os.SystemClock.elapsedRealtime()
        recentStalls.addLast(now)
        while (recentStalls.isNotEmpty() && now - recentStalls.first() > 3 * 60_000L) {
            recentStalls.removeFirst()
        }
        lastStallAtMs = now
        val level = PlayerTuning.levelForStalls(recentStalls.size)
        if (level == 0) return
        val selected = player.currentTracks.groups
            .filter { it.type == C.TRACK_TYPE_VIDEO }
            .flatMap { group ->
                (0 until group.length).filter { group.isTrackSelected(it) }
                    .map { group.getTrackFormat(it).bitrate }
            }.filter { it > 0 }.maxOrNull() ?: return
        val lower = player.currentTracks.groups
            .filter { it.type == C.TRACK_TYPE_VIDEO }
            .flatMap { group ->
                (0 until group.length).filter { group.isTrackSupported(it) }
                    .map { group to it }
            }
            .mapNotNull { (group, trackIndex) ->
                val format = group.getTrackFormat(trackIndex)
                if (format.bitrate in 1 until selected) Triple(group, trackIndex, format.bitrate) else null
            }
            .maxByOrNull { it.third } ?: return
        // Reduce only one rung at a time; do not override when the stream exposes no lower rendition.
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
            .setOverrideForType(TrackSelectionOverride(lower.first.mediaTrackGroup, lower.second))
            .build()
        adaptiveQualityReduced = true
        flash(tr("تقطّع الشبكة: خُفّضت الجودة تلقائياً", "Network stalls: quality reduced automatically", "Réseau instable : qualité réduite"))
    }

    private fun scheduleRetry(delayMs: Long) {
        retryJob?.cancel()
        retryJob = lifecycleScope.launch {
            delay(delayMs)
            // A movie resumes where it stopped; only a live stream jumps to its live edge.
            if (current.kind == Kind.LIVE) player.seekToDefaultPosition()
            player.prepare()
            player.play()
        }
    }

    private fun onEnded() {
        if (current.kind == Kind.LIVE) {
            // A live stream that ended has usually just dropped: reconnect a few times, then show the error.
            if (endedRetries < 5) {
                endedRetries++
                scheduleRetry(1500L * endedRetries)
            } else {
                error = getString(R.string.err_playback) + " (ENDED)"
                controls = true
            }
            return
        }
        // A movie or episode that reached its end: the next one, or the controls.
        store.setPosition(current.url, 0)
        if (index < queue.lastIndex) play(index + 1) else showControls()
    }

    private fun looksHls(url: String) = url.contains(".m3u8", ignoreCase = true)

    private var smartJob: Job? = null

    /** Smart preload: prepares a translated subtitle for a movie while it plays, then adds it as a track. */
    private fun startSmartPreload(ch: Channel) {
        smartJob?.cancel()
        if (!store.smartSub || ch.kind != Kind.VOD || ch.url.startsWith("file:")) return
        val target = store.translateLang
        smartJob = lifecycleScope.launch(kotlinx.coroutines.CoroutineExceptionHandler { _, _ -> }) {
            val path = withContext(Dispatchers.IO) {
                SmartSubtitles.prepare(this@PlayerActivity, buildHttpClient(store), store, ch.name, target) { !isActive }
            }
            if (path != null && current.url == ch.url) loadSubtitle(null, Uri.fromFile(File(path)), false, explicit = false)
        }
    }

    /** Offline download with a subtitle saved next to it: load that subtitle automatically. */
    private fun attachSidecarSubtitle(url: String) {
        if (!url.startsWith("file:")) return
        val path = Uri.parse(url).path ?: return
        val sub = com.anes.tv.features.DownloadQueue.sidecarFile(path)
        if (sub.exists()) loadSubtitle(null, Uri.fromFile(sub), false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // The process can be killed in the background: keep what is needed to resume.
        // Only a small window of the playlist: a whole category can be far too big for a saved state.
        if (queue.isEmpty()) return
        val cur = index.coerceIn(0, queue.lastIndex)
        val from = (cur - 20).coerceAtLeast(0)
        val to = (cur + 20).coerceAtMost(queue.lastIndex)
        val items = org.json.JSONArray()
        for (i in from..to) items.put(queue[i].toJson())
        outState.putString("anes_queue", items.toString())
        outState.putInt("anes_queue_index", cur - from)
        val subs = org.json.JSONArray()
        for (s in extSubs) {
            subs.put(
                org.json.JSONObject()
                    .put("uri", s.uri.toString())
                    .put("id", s.id ?: "")
                    .put("mime", s.mimeType ?: "")
                    .put("label", s.label?.toString() ?: ""),
            )
        }
        outState.putString("anes_subs", subs.toString())
    }

    /** Restores the playlist and the external subtitles after the process was killed in the background. */
    private fun restoreFrom(state: Bundle) {
        val arr = state.getString("anes_queue")?.let { runCatching { org.json.JSONArray(it) }.getOrNull() } ?: return
        val items = (0 until arr.length()).mapNotNull { k ->
            runCatching { Channel.fromJson(arr.getJSONObject(k)) }.getOrNull()
        }
        if (items.isEmpty()) return
        queue = items
        PlaybackQueue.index = state.getInt("anes_queue_index", 0).coerceIn(0, items.lastIndex)
        val subs = state.getString("anes_subs")?.let { runCatching { org.json.JSONArray(it) }.getOrNull() }
        if (subs != null) {
            for (k in 0 until subs.length()) {
                runCatching {
                    val o = subs.getJSONObject(k)
                    extSubs.add(
                        MediaItem.SubtitleConfiguration.Builder(Uri.parse(o.getString("uri")))
                            .setId(o.optString("id"))
                            .setMimeType(o.optString("mime"))
                            .setLabel(o.optString("label"))
                            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                            .build(),
                    )
                }
            }
        }
    }

    private fun play(i: Int) {
        retryJob?.cancel()
        savePosition()
        if (i != index) { extSubs.clear(); pendingExtId = null }
        index = i.coerceIn(0, queue.lastIndex)
        retries = 0
        error = null
        hadReadyPlayback = false
        recentStalls.clear()
        lastStallAtMs = 0L
        adaptiveQualityReduced = false
        epg = emptyList()
        positionMs = 0
        durationMs = 0
        shiftStartMs = 0
        shiftWindowMs = 0
        val ch = current
        store.addHistory(ch)
        isFav = store.favorites().any { it.favKey == ch.favKey }

        val item = MediaItem.Builder()
            .setUri(ch.url)
            .setSubtitleConfigurations(extSubs.toList())
            .setMediaMetadata(MediaMetadata.Builder().setTitle(ch.name).build())
            .apply { if (looksHls(ch.url)) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()
        player.setMediaItem(item)
        val saved = store.position(ch.url)
        if (saved > 0) player.seekTo(saved)
        player.prepare()
        player.playWhenReady = true
        attachSidecarSubtitle(ch.url)
        startSmartPreload(ch)
        player.setPlaybackSpeed(speed)

        loadEpg(ch)
        showControls()
    }

    private fun savePosition() {
        if (!::player.isInitialized || queue.isEmpty()) return
        val d = player.duration
        if (d == C.TIME_UNSET || d < 120_000 || player.isCurrentMediaItemLive) return
        val p = player.currentPosition
        store.setPosition(current.url, if (p > 15_000 && p < d - 30_000) p else 0L)
    }

    private fun loadEpg(ch: Channel) {
        if (ch.kind != Kind.LIVE) return
        val profile = store.profiles().firstOrNull { it.key == store.activeKey } ?: return
        if (profile.type != ProfileType.XTREAM || !ch.url.startsWith(profile.host)) return
        lifecycleScope.launch {
            try {
                val items = epgApi.shortEpg(profile.host, profile.user, profile.pass, ch.id)
                if (current.id == ch.id) epg = items
            } catch (e: CancellationException) {
                throw e
            } catch (ignored: Exception) {
            }
        }
    }

    private fun togglePlay() { if (player.isPlaying) player.pause() else player.play(); showControls() }

    private fun seekBy(ms: Long) {
        if (!seekable) return
        val target = (player.currentPosition + ms).coerceIn(0L, durationMs)
        player.seekTo(target)
        positionMs = target
        showControls()
    }

    private fun step(delta: Int) {
        val n = index + delta
        if (n in queue.indices) play(n)
    }

    private fun cycleSpeed() {
        val steps = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
        speed = steps[(steps.indexOf(speed) + 1).mod(steps.size)]
        player.setPlaybackSpeed(speed)
        showControls()
    }

    private fun cycleAspect() {
        resize = when (resize) {
            AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            AspectRatioFrameLayout.RESIZE_MODE_FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        showControls()
    }

    private fun toggleFavorite() {
        isFav = store.toggleFavorite(current)
        showControls()
    }

    // ------------------------------------------------------------------ +CC: subtitles from OpenSubtitles

    private val osLanguages = listOf(
        "العربية" to "ar", "English" to "en", "Français" to "fr", "Türkçe" to "tr", "Deutsch" to "de",
        "Español" to "es", "Italiano" to "it", "Português" to "pt", "Русский" to "ru", "فارسی" to "fa",
    )

    /** +CC: first level, two choices: translation tools or OpenSubtitles. */
    private fun showOpenSubsMenu() {
        val translateLabel = if (liveTrOn) tr("✔ ترجمة الكتابة — إيقاف", "✔ Translate subtitles — off", "✔ Traduire les sous-titres — arrêter")
            else tr("🌐 ترجمة الكتابة حسب الإعدادات", "🌐 Translate subtitles (per settings)", "🌐 Traduire les sous-titres (réglages)")
        val osLabel = tr("📥 OpenSubtitles", "📥 OpenSubtitles", "📥 OpenSubtitles")
        runCatching {
            android.app.AlertDialog.Builder(this)
                .setTitle(tr("الترجمة", "Subtitles", "Sous-titres"))
                .setItems(arrayOf(translateLabel, osLabel)) { _, i ->
                    // "ترجمة" translates the on-screen subtitle right away, into the language set in Settings.
                    if (i == 0) startTranslateFlow(3) else showOpenSubsLanguages()
                }
                .setNegativeButton(tr("إغلاق", "Close", "Fermer"), null).show()
        }.onFailure { flash(it.message ?: tr("تعذر فتح القائمة", "Cannot open the menu", "Impossible d'ouvrir le menu")) }
    }

    /** "OpenSubtitles": languages, account and smart preload. */
    private fun showOpenSubsLanguages() {
        val accountLabel = tr("⚙ حساب OpenSubtitles", "⚙ OpenSubtitles account", "⚙ Compte OpenSubtitles")
        val smartLabel = if (store.smartSub) tr("✔ الترجمة التلقائية المُسبقة", "✔ Smart preload", "✔ Préchargement intelligent")
            else tr("○ الترجمة التلقائية المُسبقة", "○ Smart preload", "○ Préchargement intelligent")
        val labels = osLanguages.map { it.first } + accountLabel + smartLabel
        runCatching {
            android.app.AlertDialog.Builder(this)
                .setTitle(tr("ترجمة من OpenSubtitles", "Subtitles from OpenSubtitles", "Sous-titres OpenSubtitles"))
                .setItems(labels.toTypedArray()) { _, i ->
                    when {
                        i == osLanguages.size -> askOpenSubsCredentials {}
                        i == osLanguages.size + 1 -> { store.smartSub = !store.smartSub }
                        else -> searchOpenSubs(osLanguages[i].second)
                    }
                }
                .setNegativeButton(tr("إغلاق", "Close", "Fermer"), null).show()
        }.onFailure { flash(it.message ?: tr("تعذر فتح القائمة", "Cannot open the menu", "Impossible d'ouvrir le menu")) }
    }

    private fun askOpenSubsCredentials(onSaved: () -> Unit) {
        val box = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(40, 16, 40, 0)
        }
        fun field(hint: String, value: String, password: Boolean): android.widget.EditText {
            val e = android.widget.EditText(this)
            e.hint = hint
            e.setText(value)
            if (password) e.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            box.addView(e)
            return e
        }
        val key = field("API key", store.osApiKey, false)
        val user = field(tr("اسم المستخدم", "Username", "Nom d'utilisateur"), store.osUser, false)
        val pass = field(tr("كلمة المرور", "Password", "Mot de passe"), store.osPass, true)
        android.app.AlertDialog.Builder(this)
            .setTitle("OpenSubtitles")
            .setView(box)
            .setPositiveButton(tr("حفظ", "Save", "Enregistrer")) { _, _ ->
                store.osApiKey = key.text.toString().trim()
                store.osUser = user.text.toString().trim()
                store.osPass = pass.text.toString()
                onSaved()
            }
            .setNegativeButton(tr("إلغاء", "Cancel", "Annuler"), null).show()
    }

    /** Search by the movie title with tags such as [FHD] or |FR| removed. Works without an account (public endpoint); the official API is used when a key is set. */
    private fun searchOpenSubs(lang: String) {
        val raw = queue.getOrNull(index)?.name.orEmpty()
        val title = raw.replace(Regex("\\[.*?]|\\|[^|]*\\||\\(\\d{4}\\)"), " ").replace(Regex("\\s+"), " ").trim()
        flash(tr("جارٍ البحث...", "Searching...", "Recherche..."))
        lifecycleScope.launch {
            val searchOutcome = withContext(Dispatchers.IO) {
                runCatching {
                    val client = OpenSubtitlesClient(buildHttpClient(store), store.osApiKey)
                    // Official API first when a key is set; its failure must not stop the other one.
                    val official = if (store.osApiKey.isBlank()) emptyList<OpenSubtitlesClient.Result>()
                        else runCatching { client.search(title, lang) }.getOrDefault(emptyList())
                    official.ifEmpty { client.searchLegacy(title, lang) }
                }
            }
            val results = searchOutcome.getOrDefault(emptyList())
            if (results.isEmpty()) {
                val detail = searchOutcome.exceptionOrNull()?.message
                flash(detail ?: tr("لم يعثر OpenSubtitles على ترجمة لهذه اللغة", "OpenSubtitles found no subtitles for this language", "Aucun sous-titre trouvé pour cette langue"), 5000L)
                return@launch
            }
            val top = results.take(15)
            android.app.AlertDialog.Builder(this@PlayerActivity)
                .setTitle(tr("اختر الترجمة", "Choose subtitle", "Choisir le sous-titre"))
                .setItems(top.map { "${it.release.ifBlank { "—" }}  ·  ↓${it.downloads}" }.toTypedArray()) { _, i ->
                    downloadOpenSub(top, i)
                }
                .setNegativeButton(tr("إغلاق", "Close", "Fermer"), null).show()
        }
    }

    /** Downloads the chosen subtitle; if it is not usable, the next results are tried (up to 8). */
    private fun downloadOpenSub(list: List<OpenSubtitlesClient.Result>, chosen: Int) {
        flash(tr("جارٍ تحميل الترجمة...", "Downloading subtitle...", "Téléchargement..."))
        lifecycleScope.launch {
            try {
                val srt = withContext(Dispatchers.IO) {
                    val client = OpenSubtitlesClient(buildHttpClient(store), store.osApiKey)
                    val order = (list.drop(chosen) + list.take(chosen)).take(8)
                    order.asSequence().mapNotNull { r ->
                        runCatching {
                            r.link?.let { client.downloadLegacy(it) } ?: client.download(r.fileId, store.osUser, store.osPass)
                        }.getOrNull()
                    }.firstOrNull { OpenSubtitlesClient.isUsable(it) }
                        ?: throw IllegalStateException(tr("لم أجد ترجمة صالحة لهذا الفيلم", "No usable subtitle for this title", "Aucun sous-titre utilisable"))
                }
                val file = File(cacheDir, "opensub_${System.currentTimeMillis()}.srt").apply { writeText(srt) }
                loadSubtitle(null, Uri.fromFile(file), false)
            } catch (e: Exception) {
                flash(e.message ?: tr("فشل التحميل", "Download failed", "Échec du téléchargement"), 5000L)
            }
        }
    }

    // ------------------------------------------------------------------ advanced menu

    private var sleepJob: Job? = null
    private var sleepMinutes = 0
    private var digitBuf = ""
    private var digitJob: Job? = null

    private fun pickFrom(title: String, labels: List<String>, onPick: (Int) -> Unit) {
        android.app.AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(labels.toTypedArray()) { _, i -> onPick(i) }
            .setNegativeButton(tr("إغلاق", "Close", "Fermer"), null)
            .show()
    }

    /** The ⚙ button: speed, sleep timer, quality, stream info, reload and go-live. */
    private fun showAdvancedMenu() {
        val sleepLabel = if (sleepMinutes == 0) tr("إيقاف", "Off", "Désactivé") else "$sleepMinutes min"
        val items = listOf(
            tr("سرعة التشغيل: ${speed}×", "Playback speed: ${speed}×", "Vitesse : ${speed}×"),
            tr("مؤقت النوم: $sleepLabel", "Sleep timer: $sleepLabel", "Minuterie : $sleepLabel"),
            tr("الجودة", "Quality", "Qualité"),
            tr("معلومات البث", "Stream info", "Infos du flux"),
            tr("إعادة تحميل البث", "Reload stream", "Recharger le flux"),
            tr("الذهاب للمباشر", "Go live", "Aller au direct"),
            tr("الصوت", "Audio", "Audio"),
            tr("الترجمة", "Subtitles", "Sous-titres"),
        )
        pickFrom(tr("إعدادات متقدمة", "Advanced", "Avancé"), items) { i ->
            when (i) {
                0 -> {
                    val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
                    pickFrom(tr("سرعة التشغيل", "Playback speed", "Vitesse"), speeds.map { "${it}×" }) { k ->
                        speed = speeds[k]
                        player.setPlaybackSpeed(speed)
                    }
                }
                1 -> {
                    val options = listOf(0, 15, 30, 60, 90)
                    pickFrom(tr("مؤقت النوم", "Sleep timer", "Minuterie"), options.map { if (it == 0) tr("إيقاف", "Off", "Désactivé") else "$it min" }) { k ->
                        setSleepTimer(options[k])
                    }
                }
                2 -> showQualityMenu()
                3 -> showStreamInfo()
                4 -> play(index)
                5 -> if (seekable) player.seekToDefaultPosition()
                6 -> tracksDialog = C.TRACK_TYPE_AUDIO
                7 -> tracksDialog = C.TRACK_TYPE_TEXT
            }
            showControls()
        }
    }

    private fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        sleepMinutes = minutes
        if (minutes == 0) return
        sleepJob = lifecycleScope.launch {
            delay(minutes * 60_000L)
            player.pause()
            flash(tr("انتهى مؤقت النوم", "Sleep timer ended", "Minuterie terminée"))
            sleepMinutes = 0
        }
    }

    /** Lists the video qualities of the current stream; "Auto" removes the manual choice. */
    private fun showQualityMenu() {
        val labels = ArrayList<String>()
        val actions = ArrayList<() -> Unit>()
        labels.add(tr("تلقائي", "Auto", "Auto"))
        actions.add {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO).build()
        }
        player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }.forEach { g ->
            for (i in 0 until g.length) {
                if (!g.isTrackSupported(i)) continue
                val f = g.getTrackFormat(i)
                labels.add(if (f.height > 0) "${f.height}p" else "Track ${i + 1}")
                actions.add {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                        .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i))
                        .build()
                }
            }
        }
        pickFrom(tr("الجودة", "Quality", "Qualité"), labels) { actions[it]() }
    }

    private fun showStreamInfo() {
        val v = player.videoFormat
        val a = player.audioFormat
        val text = buildString {
            appendLine(tr("الدقة", "Resolution", "Résolution") + ": " + (v?.let { "${it.width}×${it.height}" } ?: "—"))
            appendLine(tr("الفيديو", "Video", "Vidéo") + ": " + (v?.codecs ?: "—"))
            appendLine(tr("الصوت", "Audio", "Audio") + ": " + (a?.codecs ?: "—"))
            appendLine(tr("معدل البيانات", "Bitrate", "Débit") + ": " +
                ((v?.bitrate ?: -1).takeIf { it > 0 }?.let { "${it / 1000} kbps" } ?: "—"))
            appendLine("FPS: " + (v?.frameRate?.takeIf { it > 0f }?.let { "%.0f".format(it) } ?: "—"))
        }
        android.app.AlertDialog.Builder(this)
            .setTitle(tr("معلومات البث", "Stream info", "Infos du flux"))
            .setMessage(text)
            .setPositiveButton(tr("إغلاق", "Close", "Fermer"), null)
            .show()
    }

    /** Remote number keys: type a channel number, the channel changes after a short pause. */
    private fun digitInput(d: Int) {
        digitBuf += d.toString()
        flash(digitBuf)
        digitJob?.cancel()
        digitJob = lifecycleScope.launch {
            delay(1500)
            val n = digitBuf.toIntOrNull()
            digitBuf = ""
            if (n != null && n in 1..queue.size) play(n - 1)
        }
    }

    private fun showControls() {
        controls = true
        hideJob?.cancel()
        hideJob = lifecycleScope.launch {
            delay(5000)
            if (player.isPlaying && tracksDialog == null && error == null) controls = false
        }
    }

    private fun hideControls() { hideJob?.cancel(); controls = false }

    // ------------------------------------------------------------------ external / translated subtitles

    private fun cleanSub(v: String) = v.replace(Regex("<[^>]*>|\\{[^}]*}"), "").replace(Regex("\\s*\\n\\s*"), " ").trim()

    private fun onLiveSubText(raw: String) {
        val src = cleanSub(raw)
        if (src == liveTrSrc) return
        liveTrSrc = src
        if (src.isEmpty()) { holdThenClearLiveTr(); return }
        liveTrHold?.cancel()
        liveTrCache[src]?.let { showLiveTr(it); return }
        // Show the original line at once, so the screen is never blank while the translation is pending.
        showLiveTr(src)
        lifecycleScope.launch(kotlinx.coroutines.CoroutineExceptionHandler { _, _ -> }) {
            val (out, err) = withContext(Dispatchers.IO) {
                val tr = liveTranslator?.takeIf { it.target == store.translateLang }
                    ?: com.anes.tv.features.SubtitleTranslator.forTarget(this@PlayerActivity, store.translateLang).also { liveTranslator = it }
                tr.translate(src) to tr.lastError
            }
            if (out != null && out.isNotBlank()) {
                liveTrCache[src] = out
            } else if (err != null && !liveErrShown) {
                liveErrShown = true
                flash(tr("تعذّرت الترجمة الحية (${err})", "Live translation failed (${err})"))
            }
            // Ignore it only if live translation was turned off or a newer line already started.
            if (!liveTrOn || (liveTrSrc.isNotEmpty() && liveTrSrc != src)) return@launch
            if (out != null && out.isNotBlank()) showLiveTr(out)
        }
    }

    private fun showLiveTr(text: String) {
        liveTrText = text
        liveTrShownAt = System.currentTimeMillis()
        if (liveTrSrc.isEmpty()) holdThenClearLiveTr()
    }

    /** The original line ended: keep the translation up long enough to be read. */
    private fun holdThenClearLiveTr() {
        val text = liveTrText ?: return
        liveTrHold?.cancel()
        val readMs = maxOf(1500L, text.length * 60L)
        val left = readMs - (System.currentTimeMillis() - liveTrShownAt)
        liveTrHold = lifecycleScope.launch {
            if (left > 0) delay(left)
            if (liveTrSrc.isEmpty()) liveTrText = null
        }
    }

    private var fetchJob: Job? = null

    /** The translate button: turns the live overlay on or off while a subtitle plays; with no subtitle it fetches one. */
    private fun toggleLiveTranslate() {
        if (liveTrOn) {
            setLiveTranslate(false)
            return
        }
        val selected = player.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
        val translatedNow = selected != null && (0 until selected.length).any { i ->
            selected.isTrackSelected(i) && selected.getTrackFormat(i).id?.startsWith("anes_ext_") == true
        }
        when {
            translatedNow -> {
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                flash(tr("إيقاف الترجمة", "Subtitles off", "Sous-titres désactivés"))
            }
            selected != null -> setLiveTranslate(true)
            else -> fetchTranslatedSubtitle()
        }
    }

    /** No subtitle is playing: finds one for this title, translates it, and plays it as a normal track. */
    private fun fetchTranslatedSubtitle() {
        val ch = current
        if (ch.kind != Kind.VOD) {
            flash(tr("الترجمة متاحة للأفلام والمسلسلات فقط", "Subtitles are only available for movies and series", "Sous-titres disponibles pour les films et séries"), 4000L)
            return
        }
        if (fetchJob?.isActive == true) {
            flash(tr("الترجمة قيد التحضير…", "Subtitles are being prepared…", "Sous-titres en préparation…"), 3000L)
            return
        }
        val target = store.translateLang
        flash(
            tr("جارٍ البحث عن ترجمة وترجمتها… قد يستغرق ذلك دقيقة", "Looking for a subtitle and translating it… this can take a minute", "Recherche et traduction des sous-titres… environ une minute"),
            6000L,
        )
        fetchJob = lifecycleScope.launch(kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
            flash(tr("تعذّرت إضافة الترجمة: ", "Could not add the subtitle: ") + (e.message ?: ""), 6000L)
        }) {
            val path = withContext(Dispatchers.IO) {
                SmartSubtitles.prepare(this@PlayerActivity, buildHttpClient(store), store, ch.name, target) { !isActive }
            }
            if (current.url != ch.url) return@launch
            if (path == null) {
                flash(tr("لم تُضف الترجمة: ", "No subtitle added: ", "Aucun sous-titre ajouté : ") + (SmartSubtitles.lastReason ?: ""), 8000L)
            } else {
                addSubtitle(File(path), explicit = true)
                flash(tr("تمت إضافة الترجمة", "Subtitle added", "Sous-titre ajouté"), 3000L)
            }
        }
    }

    private fun setLiveTranslate(on: Boolean) {
        liveTrOn = on
        if (on) liveErrShown = false
        liveTrSrc = ""
        liveTrText = null
        liveTrHold?.cancel()
        playerView?.subtitleView?.visibility = if (on) android.view.View.GONE else android.view.View.VISIBLE
        if (on) {
            val hasText = player.currentTracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
            flash(
                if (hasText) tr("ترجمة الترجمة: تشغيل", "Live subtitle translation: on", "Traduction des sous-titres : activée")
                else tr("اختر ترجمة من زر CC أولاً", "Pick a subtitle with the CC button first", "Choisissez d'abord un sous-titre avec CC"),
            )
        } else flash(tr("ترجمة الترجمة: إيقاف", "Live subtitle translation: off", "Traduction des sous-titres : désactivée"))
    }

    private fun startTranslateFlow(kind: Int) {
        if (store.translateConsent) proceedTranslate(kind) else consentFor = kind
    }

    private fun proceedTranslate(kind: Int) {
        when (kind) {
            1 -> subUrlDialog = true
            3 -> toggleLiveTranslate()
            else -> { pickTranslate = true; pickSubtitle.launch(arrayOf("*/*")) }
        }
    }

    /** CC+: translate the subtitle link to the language selected in Settings. */
    private fun translateToArabic() = startTranslateFlow(1)

    /** Applies the saved subtitle style to the live subtitle view (no reload needed). */
    private fun applySubtitleStyle() {
        val sv = playerView?.subtitleView ?: return
        sv.setStyle(
            CaptionStyleCompat(
                0xFF000000.toInt() or store.subtitleColor,
                store.subtitleBg,
                android.graphics.Color.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_NONE,
                android.graphics.Color.WHITE,
                null,
            ),
        )
        sv.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, store.subtitleSize.toFloat())
    }

    private fun showSubtitleStyleMenu() {
        val (labels, actions) = subtitleStyleChoices(store) { applySubtitleStyle() }
        val allLabels = labels + tr(
            "⏱ ضبط توقيت الترجمة (${store.subtitleOffsetMs} ms)",
            "⏱ Subtitle timing (${store.subtitleOffsetMs} ms)",
            "⏱ Synchronisation (${store.subtitleOffsetMs} ms)"
        )
        android.app.AlertDialog.Builder(this)
            .setTitle(tr("مظهر وإعدادات الترجمة", "Subtitle appearance & settings", "Style et réglages des sous-titres"))
            .setItems(allLabels) { _, i ->
                if (i < actions.size) actions[i]() else showSubtitleOffsetDialog()
            }
            .setNegativeButton(tr("إغلاق", "Close", "Fermer"), null).show()
    }

    /** Offset is stored per active profile and applied to imported subtitle timestamps. */
    private fun showSubtitleOffsetDialog() {
        val steps = listOf(-10_000L, -5_000L, -2_000L, -500L, 0L, 500L, 2_000L, 5_000L, 10_000L)
        val labels = steps.map { v ->
            val sign = if (v > 0) "+" else ""
            "$sign${v / 1000.0} s"
        }.toTypedArray()
        val current = store.subtitleOffsetMs
        val selected = steps.indexOf(current).coerceAtLeast(4)
        android.app.AlertDialog.Builder(this)
            .setTitle(tr("توقيت الترجمة — موجب = تأخير", "Subtitle timing — positive = delay", "Décalage — positif = retard"))
            .setSingleChoiceItems(labels, selected) { dialog, which ->
                store.subtitleOffsetMs = steps[which]
                lastSubtitleSource?.let { source ->
                    // Reload with the new per-profile offset while preserving the current playback position.
                    addSubtitle(source, explicit = true)
                }
                dialog.dismiss()
                flash(tr("تم حفظ توقيت الترجمة", "Subtitle timing saved", "Synchronisation enregistrée"))
            }
            .setNegativeButton(tr("إغلاق", "Close", "Fermer"), null).show()
    }

    private fun loadSubtitle(url: String?, uri: Uri?, translate: Boolean, explicit: Boolean = true) {
        lifecycleScope.launch {
            try {
                val target = if (translate) store.translateLang else null
                val r = SubtitleHelper.prepare(this@PlayerActivity, url, uri, target, store.language == "ar") { msg ->
                    runOnUiThread { subStatus = msg }
                }
                lastSubtitleSource = r.file
                addSubtitle(r.file, explicit)
                subStatus = r.note ?: tr("تمت إضافة الترجمة", "Subtitle added")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                subStatus = e.message ?: tr("فشل تحميل الترجمة", "Subtitle failed")
            }
            delay(4000)
            subStatus = null
        }
    }

    private fun addSubtitle(file: File, explicit: Boolean = true) {
        val cur = player.currentMediaItem ?: return
        val offsetFile = runCatching { SubtitleHelper.withOffset(file, store.subtitleOffsetMs) }.getOrDefault(file)
        val ext = offsetFile.extension.lowercase()
        val mime = when (ext) {
            "ass", "ssa" -> MimeTypes.TEXT_SSA
            else -> MimeTypes.APPLICATION_SUBRIP
        }
        val id = "anes_ext_${++extCounter}"
        val sub = MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(offsetFile))
            .setId(id)
            .setMimeType(mime)
            .setLabel(tr("ترجمة خارجية", "External"))
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
        extSubs.add(sub)
        while (extSubs.size > 4) extSubs.removeAt(0)
        // Remember what the user is watching: the reload must not silently switch it.
        val selected = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
        keepTextKey = selected?.let { g ->
            (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { trackKey(g.getTrackFormat(it)) }
        }
        keepTextDisabled = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
        pendingExtId = id
        pendingExtExplicit = explicit
        // Keep the place in the movie (a reload must not restart it), unless it is a live stream.
        val pos = if (player.isCurrentMediaItemLive) C.TIME_UNSET else player.currentPosition
        val resume = player.playWhenReady
        player.setMediaItem(cur.buildUpon().setSubtitleConfigurations(extSubs.toList()).build(), pos)
        player.prepare()
        player.playWhenReady = resume
    }

    private var restoringSubtitlePreference = false

    private fun restoreSubtitlePreference(t: Tracks) {
        if (restoringSubtitlePreference) return
        val preference = store.subtitleTrackPreference ?: return
        if (preference == "off") {
            if (!player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)) {
                restoringSubtitlePreference = true
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                restoringSubtitlePreference = false
            }
            return
        }
        val match = t.groups.filter { it.type == C.TRACK_TYPE_TEXT }.firstNotNullOfOrNull { g ->
            (0 until g.length).firstOrNull { i ->
                val f = g.getTrackFormat(i)
                f.language.equals(preference, true) || f.label.equals(preference, true)
            }?.let { g to it }
        } ?: return
        if (match.first.isTrackSelected(match.second) || !match.first.isTrackSupported(match.second)) return
        restoringSubtitlePreference = true
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(match.first.mediaTrackGroup, match.second))
            .build()
        restoringSubtitlePreference = false
    }

    private fun trackKey(f: Format): String = f.id ?: "${f.language}|${f.label}|${f.sampleMimeType}"

    /**
     * After the reload: a subtitle the user asked for is selected; a background one (smart preload)
     * never replaces what the user already chose, and only appears when no subtitle was chosen.
     */
    private fun applySubtitleChoice(t: Tracks) {
        val newId = pendingExtId ?: return
        val added = t.groups.firstOrNull { g ->
            g.type == C.TRACK_TYPE_TEXT && g.length > 0 && g.mediaTrackGroup.getFormat(0).id == newId
        } ?: return
        pendingExtId = null
        val others = t.groups.filter { it.type == C.TRACK_TYPE_TEXT && it !== added }
        val key = keepTextKey
        val pick: Pair<Tracks.Group, Int>? = when {
            pendingExtExplicit -> added to 0
            key != null -> others.firstNotNullOfOrNull { g ->
                (0 until g.length).firstOrNull { trackKey(g.getTrackFormat(it)) == key }?.let { g to it }
            }
            !keepTextDisabled && others.all { it.length == 0 } -> added to 0
            else -> null
        }
        val ok = pick != null && pick.first.isTrackSupported(pick.second)
        val params = player.trackSelectionParameters.buildUpon()
            .setSelectUndeterminedTextLanguage(true)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !ok)
        if (ok && pick != null) {
            params.setOverrideForType(TrackSelectionOverride(pick.first.mediaTrackGroup, pick.second))
        }
        player.trackSelectionParameters = params.build()
    }

    // ------------------------------------------------------------------ notices, volume, brightness

    private val audioManager by lazy {
        getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
    }

    private fun flash(msg: String, ms: Long = 2000L) {
        notice = Privacy.stripUrls(msg)
        lifecycleScope.launch {
            delay(ms)
            notice = null
        }
    }

    private fun unavailable() = flash(
        tr("غير متوفر لهذا السيرفر بعد", "Not available for this server yet", "Pas encore disponible pour ce serveur"),
    )

    private fun currentVolume(): Float {
        val max = audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC).toFloat() / max
    }

    private fun applyVolume(v: Float) {
        val max = audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
        audioManager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, (v * max).roundToInt(), 0)
        volume = v
    }

    private fun applyBrightness(v: Float) {
        window.attributes = window.attributes.also { it.screenBrightness = v }
        brightness = v
    }

    // ------------------------------------------------------------------ remote / keyboard

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN && e.keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) {
            digitInput(e.keyCode - KeyEvent.KEYCODE_0)
            return true
        }
        if (!::player.isInitialized || e.action != KeyEvent.ACTION_DOWN || tracksDialog != null ||
            subUrlDialog != null || consentFor != null) {
            return super.dispatchKeyEvent(e)
        }
        when (e.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { togglePlay(); return true }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { player.play(); showControls(); return true }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> { player.pause(); showControls(); return true }
            KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_CHANNEL_UP -> { step(+1); return true }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_CHANNEL_DOWN -> { step(-1); return true }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { seekBy(30_000); return true }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { seekBy(-30_000); return true }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_GUIDE -> { sideOpen = !sideOpen; showControls(); return true }
        }
        if (!controls) {
            // Overlay hidden: the remote acts directly on the video.
            when (e.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> if (!seekable) { step(-1); return true }
                KeyEvent.KEYCODE_DPAD_DOWN -> if (!seekable) { step(+1); return true }
                KeyEvent.KEYCODE_DPAD_LEFT -> if (seekable) { seekBy(-10_000); return true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> if (seekable) { seekBy(10_000); return true }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                    showControls(); return true
                }
            }
        } else {
            showControls() // any key restarts the auto-hide timer
        }
        return super.dispatchKeyEvent(e)
    }

    // ------------------------------------------------------------------ UI

    @Composable
    private fun PlayerUi() {
        // Transport controls keep their physical order (prev ... next) in RTL locales.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            val playFocus = remember { FocusRequester() }

            LaunchedEffect(Unit) {
                while (true) {
                    if (!scrubbing) positionMs = player.currentPosition
                    if (durationMs == 0L) {
                        val edge = maxOf(player.currentPosition, player.bufferedPosition)
                        val start = maxOf(0L, edge - SHIFT_WINDOW_MS)
                        shiftStartMs = start
                        shiftWindowMs = if (PlayerTuning.constrained(this@PlayerActivity, store.weakDevice)) 0L else edge - start
                    }
                    if (durationMs > 0 && player.duration != C.TIME_UNSET) durationMs = player.duration
                    delay(500)
                }
            }
            LaunchedEffect(controls) {
                if (controls) {
                    delay(120)
                    runCatching { playFocus.requestFocus() }
                }
            }

            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                            player = this@PlayerActivity.player
                            playerView = this
                            applySubtitleStyle()
                            subtitleView?.visibility = if (liveTrOn) android.view.View.GONE else android.view.View.VISIBLE
                        }
                    },
                    update = { it.resizeMode = resize },
                    modifier = Modifier.fillMaxSize(),
                )

                // Tap layer: toggles the overlay on touch devices.
                Box(
                    Modifier.fillMaxSize().pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { if (controls) hideControls() else showControls() },
                            onDoubleTap = { o -> seekBy(if (o.x < size.width / 2f) -10_000L else 10_000L) },
                        )
                    }
                )

                if (buffering && error == null) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                }

                AnimatedVisibility(controls, enter = fadeIn(), exit = fadeOut()) {
                    ControlsOverlay(playFocus)
                }

                error?.let { msg ->
                    Column(
                        Modifier.align(Alignment.Center).background(Color(0xCC000000), RoundedCornerShape(16.dp)).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(msg, color = Color.White)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextButton({ retries = 0; error = null; scheduleRetry(0) }) { Text(stringResource(R.string.retry)) }
                            TextButton({ finish() }) { Text(stringResource(R.string.close)) }
                        }
                    }
                }

                tracksDialog?.let { type -> TrackDialog(type) }
                subUrlDialog?.let { translateFlag -> SubUrlDialog(translateFlag) }
                consentFor?.let { ConsentDialog(it) }
                liveTrText?.let { txt ->
                    Text(
                        txt,
                        color = Color(0xFF000000.toInt() or store.subtitleColor),
                        fontSize = store.subtitleSize.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 56.dp, start = 24.dp, end = 24.dp)
                            .background(Color(store.subtitleBg), RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
                subStatus?.let { msg ->
                    Text(
                        msg, color = Color.White,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 24.dp)
                            .background(Color(0xCC000000), RoundedCornerShape(12.dp)).padding(12.dp),
                    )
                }
            }
        }
    }

    @Composable
    private fun ControlsOverlay(@Suppress("UNUSED_PARAMETER") playFocus: FocusRequester) {
        val nowMs = System.currentTimeMillis()
        val nowItem = epg.firstOrNull { it.startSec * 1000 <= nowMs && nowMs < it.endSec * 1000 } ?: epg.firstOrNull()
        val nextItem = nowItem?.let { n -> epg.firstOrNull { it.startSec >= n.endSec } }
        val frac = nowItem?.let {
            ((nowMs / 1000 - it.startSec).toFloat() / (it.endSec - it.startSec).coerceAtLeast(1L)).coerceIn(0f, 1f)
        } ?: 0f
        val live = !seekable
        val data = ChromeData(
            lang = store.language,
            controlStyle = store.controlStyle,
            channels = queue,
            curIndex = index,
            channelName = current.name,
            nowTitle = nowItem?.title,
            nowStart = nowItem?.startSec,
            nowEnd = nowItem?.endSec,
            nextTitle = nextItem?.title,
            nextStart = nextItem?.startSec,
            epgFrac = frac,
            clock = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(nowMs)),
            playing = playing,
            live = live,
            posMs = positionMs,
            durMs = durationMs,
            shiftPosMs = (positionMs - shiftStartMs).coerceAtLeast(0L),
            shiftWindowMs = shiftWindowMs,
            favorite = isFav,
            aspectLabel = stringResource(
                when (resize) {
                    AspectRatioFrameLayout.RESIZE_MODE_FILL -> R.string.player_aspect_fill
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> R.string.player_aspect_zoom
                    else -> R.string.player_aspect_fit
                },
            ),
            speedLabel = if (live) null else "${speed}×",
            hdrLabel = streamHdrLabel(player.videoFormat),
            volume = volume,
            brightness = brightness,
            showSide = sideOpen,
            notice = notice,
        )
        val actions = ChromeActions(
            onTogglePlay = { togglePlay() },
            onSeek = { seekBy(it) },
            onPrev = { step(-1) },
            onNext = { step(+1) },
            onPlayIndex = { play(it) },
            onFavorite = { toggleFavorite() },
            onAudio = { tracksDialog = C.TRACK_TYPE_AUDIO },
            onSubtitles = { tracksDialog = C.TRACK_TYPE_TEXT },
            onAspect = { cycleAspect() },
            onUnavailable = { unavailable() },
            onVolume = { applyVolume(it) },
            onBrightness = { applyBrightness(it) },
            onSpeed = { cycleSpeed() },
            onExit = { finish() },
            onTranslateArabic = { translateToArabic() },
            onSeekTo = { f ->
                if (seekable) player.seekTo((f * durationMs).toLong())
                else if (shiftWindowMs > 5_000L) {
                    val t = shiftStartMs + (f * shiftWindowMs).toLong()
                    player.seekTo(t); positionMs = t; showControls()
                }
            },
            onLiveTranslate = { showOpenSubsMenu() },
            onSubtitleStyle = { showSubtitleStyleMenu() },
            onSettings = { showAdvancedMenu() },
            onChannels = { sideOpen = !sideOpen; showControls() },
        )
        PlayerChrome(data, actions, visible = true)
    }

    @Composable
    private fun IconBtn(
        icon: ImageVector,
        modifier: Modifier = Modifier,
        big: Boolean = false,
        tint: Color = Color.White,
        onClick: () -> Unit,
    ) {
        TvCard(onClick, modifier, shape = CircleShape) {
            SkinIcon(icon, null, Modifier.padding(if (big) 14.dp else 10.dp).size(if (big) 36.dp else 26.dp), tint = tint)
        }
    }

    @Composable
    private fun LabelBtn(icon: ImageVector, label: String, onClick: () -> Unit) {
        TvCard(onClick, shape = RoundedCornerShape(50)) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                SkinIcon(icon, null, Modifier.size(20.dp), tint = Color.White)
                Spacer(Modifier.width(8.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }

    @Composable
    private fun TrackDialog(type: Int) {
        val options = trackOptions(type)
        val isText = type == C.TRACK_TYPE_TEXT
        val textOff = isText && !tracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
        AlertDialog(
            onDismissRequest = { tracksDialog = null; showControls() },
            title = { Text(stringResource(if (isText) R.string.player_subtitles else R.string.player_audio)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isText) {
                        TrackRow(stringResource(R.string.player_off), textOff) {
                            store.subtitleTrackPreference = "off"
                            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                            tracksDialog = null; showControls()
                        }
                    }
                    if (options.isEmpty() && !isText) Text(stringResource(R.string.player_no_tracks))
                    options.forEach { o ->
                        TrackRow(
                            if (o.supported) o.label else "${o.label}  (${tr("غير مدعوم على هذا الجهاز", "Not supported on this device", "Non pris en charge")})",
                            o.selected && !(isText && textOff),
                        ) {
                            val g = o.group
                            if (o.supported && g != null) {
                                if (isText) {
                                    val format = g.getTrackFormat(o.index)
                                    store.subtitleTrackPreference = format.language?.takeIf { it.isNotBlank() && it != "und" }
                                        ?: format.label?.takeIf { it.isNotBlank() }
                                }
                                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                    .setTrackTypeDisabled(type, false)
                                    .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, o.index))
                                    .build()
                            }
                            tracksDialog = null; showControls()
                        }
                    }
                }
            },
            confirmButton = { TextButton({ tracksDialog = null; showControls() }) { Text(stringResource(R.string.close)) } },
        )
    }

    @Composable
    private fun SubUrlDialog(translateFlag: Boolean) {
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { subUrlDialog = null; showControls() },
            title = { Text(if (translateFlag) tr("ترجمة تلقائية من رابط", "Auto-translate from URL") else tr("تحميل ترجمة من رابط", "Load subtitle from URL")) },
            text = { OutlinedTextField(url, { url = it }, singleLine = true, label = { Text("URL (SRT / VTT)") }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton({
                    val u = url.trim()
                    subUrlDialog = null
                    if (u.isNotEmpty()) loadSubtitle(u, null, translateFlag)
                    showControls()
                }) { Text(tr("تحميل", "Load")) }
            },
            dismissButton = { TextButton({ subUrlDialog = null; showControls() }) { Text(tr("إلغاء", "Cancel")) } },
        )
    }

    @Composable
    private fun ConsentDialog(kind: Int) {
        AlertDialog(
            onDismissRequest = { consentFor = null; showControls() },
            title = { Text(tr("ترجمة تلقائية", "Auto-translation")) },
            text = {
                Text(
                    tr(
                        "سيتم إرسال نص الترجمة إلى خدمة ترجمة خارجية عبر الإنترنت لترجمته. هل توافق؟",
                        "The subtitle text will be sent to an external online translation service. Continue?",
                    )
                )
            },
            confirmButton = {
                TextButton({ store.translateConsent = true; consentFor = null; proceedTranslate(kind) }) { Text(tr("موافق", "Agree")) }
            },
            dismissButton = { TextButton({ consentFor = null; showControls() }) { Text(tr("إلغاء", "Cancel")) } },
        )
    }

    @Composable
    private fun TrackRow(label: String, selected: Boolean, onClick: () -> Unit) {
        TvCard(onClick, Modifier.fillMaxWidth(), selected = selected) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (selected) SkinIcon(Icons.Default.Check, null, Modifier.size(20.dp))
            }
        }
    }

    private val iso3ToIso2 = mapOf(
        "fre" to "fr", "fra" to "fr", "tur" to "tr", "ara" to "ar", "eng" to "en",
        "ger" to "de", "deu" to "de", "spa" to "es", "ita" to "it", "por" to "pt", "rus" to "ru",
        "chi" to "zh", "zho" to "zh", "jpn" to "ja", "kor" to "ko", "hin" to "hi", "fas" to "fa", "per" to "fa",
    )

    /** Readable name of a track language, e.g. "fre" -> "Français" (in the app's UI language). */
    private fun langName(code: String?): String? {
        if (code.isNullOrBlank() || code == "und") return null
        val two = if (code.length == 2) code else iso3ToIso2[code.lowercase()] ?: return code
        return Locale(two).displayLanguage.takeIf { it.isNotBlank() } ?: code
    }

    /** Every track of this type, including ones this device cannot decode (shown but not selectable). */
    private fun trackOptions(type: Int): List<TrackOption> =
        tracks.groups.filter { it.type == type }.flatMap { g ->
            (0 until g.length).map { i ->
                val f = g.getTrackFormat(i)
                val lang = langName(f.language)
                val name = listOfNotNull(f.label, lang, f.sampleMimeType?.substringAfter('/')?.uppercase()).distinct().joinToString(" · ")
                val label = name.ifEmpty { "#${i + 1}" }
                val ok = g.isTrackSupported(i)
                TrackOption(label, g, i, g.isTrackSelected(i), ok)
            }
        }

    private fun clock(epochSec: Long): String =
        SimpleDateFormat("HH:mm", Locale.US).format(Date(epochSec * 1000))
}

private fun fmtTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(Locale.US, h, m, s) else "%d:%02d".format(Locale.US, m, s)
}

/** How much of the live stream stays rewindable (ms). */
private const val SHIFT_WINDOW_MS = 60_000L
