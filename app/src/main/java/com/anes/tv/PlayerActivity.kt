package com.anes.tv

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
import com.anes.tv.features.ProgressiveTranslator
import com.anes.tv.features.CcAi
import com.anes.tv.ui.AppIcon
import com.anes.tv.features.SrtCues
import com.anes.tv.features.SubCue
import com.anes.tv.features.TranslationCache
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.text.Cue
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
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import android.util.TypedValue
import com.anes.tv.data.Channel
import com.anes.tv.data.ChannelCategory
import com.anes.tv.data.DiskCache
import com.anes.tv.data.EpgItem
import com.anes.tv.data.Kind
import com.anes.tv.data.ProfileType
import com.anes.tv.data.Store
import com.anes.tv.data.SmartClassifier
import com.anes.tv.data.XtreamApi
import com.anes.tv.matches.MatchRepository
import com.anes.tv.matches.SimpleMatch
import com.anes.tv.data.buildHttpClient
import com.anes.tv.ui.AnesTheme
import com.anes.tv.ui.Gold
import com.anes.tv.ui.TvCard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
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
    private var matchCache by mutableStateOf<List<SimpleMatch>>(emptyList())
    private var lineupMatch by mutableStateOf<SimpleMatch?>(null)
    private var lineupArchive by mutableStateOf<List<SimpleMatch>>(emptyList())
    private var matchLoadJob: Job? = null
    private var scheduleLoading by mutableStateOf(false)
    private var tracks by mutableStateOf(Tracks.EMPTY)
    private var tracksDialog by mutableStateOf<Int?>(null)
    private var isFav by mutableStateOf(false)
    private var subUrlDialog by mutableStateOf<Boolean?>(null) // value = translate?
    private var consentFor by mutableStateOf<Int?>(null) // 1 = from URL, 2 = from file, 3 = live
    private var subStatus by mutableStateOf<String?>(null)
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
    private var retries = 0
    private var stallJob: Job? = null

    private val current: Channel get() = queue[index]
    private val seekable: Boolean get() = durationMs > 0

    // ------------------------------------------------------------------ lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SmartClassifier.loadDictionary(this)
        queue = PlaybackQueue.items.map(SmartClassifier::classify)
        startSubs = PlaybackQueue.pendingSubtitles
        PlaybackQueue.pendingSubtitles = emptyList()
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

        resize = when (store.aspect) {
            "cover" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            "stretch" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        val dataSources = OkHttpDataSource.Factory(client).setUserAgent(store.userAgent)
        val taken = LiveTransfer.take(intent.getLongExtra(LiveTransfer.EXTRA, 0L), current)
        // Picture effects must be set before prepare(), so the preview's prepared player cannot be reused.
        val effects = (if (store.cleanPicture) listOf(com.anes.tv.features.CleanPicture()) else emptyList()) +
            com.anes.tv.features.PictureTuning.effects(store.pictureMode)
        val ongoing = if (effects.isEmpty()) taken else { taken?.release(); null }
        fromPreview = ongoing != null
        player = ongoing ?: ExoPlayer.Builder(this, DefaultRenderersFactory(this).setEnableDecoderFallback(true))
            .setLoadControl(playerLoadControl(store))
            .setMediaSourceFactory(DefaultMediaSourceFactory(com.anes.tv.features.RecordingDataSource.Factory(DefaultDataSource.Factory(this, dataSources))))
            .build()
        if (effects.isNotEmpty()) player.setVideoEffects(effects)
        player.addListener(playerListener)

        com.anes.tv.ui.UiScale.load(store)
        setContent { AnesTheme(store.paletteId, store.uiStyle) { PlayerUi() } }
        if (current.kind == Kind.LIVE && current.category == ChannelCategory.SPORTS) loadMatchSchedule()
        if (ongoing == null) {
            play(index)
        } else {
            player.volume = 1f
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE).build()
            playing = player.isPlaying
            tracks = player.currentTracks
            playerListener.onPlaybackStateChanged(player.playbackState)
            isFav = store.favorites().any { it.favKey == current.favKey }
            loadEpg(current)
            showControls()
        }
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

    private var fromPreview = false
    private var returnedToPreview = false

    override fun onPause() {
        // The previous activity resumes before onStop, so hand off here, not in onDestroy.
        if (isFinishing && fromPreview && !returnedToPreview && ::player.isInitialized &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || !isInPictureInPictureMode) &&
            resolveJob?.isActive != true && LiveTransfer.returnToPreview(current, player)) {
            returnedToPreview = true
            retryJob?.cancel()
            cancelStallWatch()
            hideJob?.cancel()
            player.removeListener(playerListener)
            playerView?.player = null
        }
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        com.anes.tv.features.Recorder.stop()
        if (::player.isInitialized && !returnedToPreview) {
            savePosition()
            player.pause()
        }
    }

    override fun onDestroy() {
        stopProgressive()
        if (::player.isInitialized && !returnedToPreview) {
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

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) takeStartSubs()
            buffering = state == Player.STATE_BUFFERING
            if (buffering) watchStall() else cancelStallWatch()
            when (state) {
                Player.STATE_READY -> {
                    error = null
                    retries = 0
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

        override fun onTracksChanged(t: Tracks) { tracks = t }
        override fun onRenderedFirstFrame() {
            if (store.autoFrameRate) com.anes.tv.features.PictureTuning.matchFrameRate(window, player.videoFormat?.frameRate ?: 0f)
        }
        override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
            renderLive(cueGroup.cues)
        }
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (liveEnabled) resetLine()
        }

    }

    /** A live server can stop sending without closing the connection: reconnect instead of waiting. */
    private fun watchStall() {
        if (current.kind != Kind.LIVE || stallJob?.isActive == true) return
        stallJob = lifecycleScope.launch {
            delay(12_000)
            if (!player.playWhenReady || player.playbackState != Player.STATE_BUFFERING) return@launch
            player.stop()
            if (retries < 3) {
                retries++
                scheduleRetry(0)
            } else {
                buffering = false
                error = getString(R.string.err_playback)
                controls = true
            }
        }
    }

    private fun cancelStallWatch() {
        stallJob?.cancel()
        stallJob = null
    }

    private fun scheduleRetry(delayMs: Long) {
        retryJob?.cancel()
        retryJob = lifecycleScope.launch {
            delay(delayMs)
            if (com.anes.tv.features.StalkerLinks.isPending(current.url)) {
                resolveStalker(current)
                return@launch
            }
            player.seekToDefaultPosition()
            player.prepare()
            player.play()
        }
    }

    private fun onEnded() {
        if (durationMs > 0) {
            store.setPosition(current.url, 0)
            if (index < queue.lastIndex) play(index + 1) else showControls()
        } else {
            scheduleRetry(1500) // a live stream that "ended" has usually just dropped
        }
    }

    private fun looksHls(url: String) = url.contains(".m3u8", ignoreCase = true)

    private var smartJob: Job? = null

    /**
     * Smart preload: finds the original subtitle, translates the first minute (the video waits up to
     * 10 s for it when [holdStart]), then keeps translating in the background until the end.
     */
    private fun startSmartPreload(ch: Channel, holdStart: Boolean = false) {
        smartJob?.cancel()
        val target = store.translateLang
        val wanted = store.smartSub || CcAi.requested(this, ch.name, target)
        if (!wanted || !store.translateConsent || ch.kind != Kind.VOD || ch.url.startsWith("file:")) return
        val hold = holdStart
        smartJob = lifecycleScope.launch {
            var released = !hold
            fun release() {
                if (released) return
                released = true
                subStatus = null
                if (current.url == ch.url) player.playWhenReady = true
            }
            try {
                if (hold) {
                    player.playWhenReady = false
                    subStatus = tr("جارٍ ترجمة بداية الفيلم…", "Translating the start of the movie…", "Traduction du début du film…")
                }
                val deadline = android.os.SystemClock.elapsedRealtime() + 10_000L
                val fetch = async(Dispatchers.IO) {
                    SmartSubtitles.fetchSource(this@PlayerActivity, buildHttpClient(store), store, ch.name)
                }
                var file = if (hold) withTimeoutOrNull(10_000L) { fetch.await() } else fetch.await()
                if (file == null && hold && fetch.isActive) {
                    release() // slow search: let the movie start, the translation joins when it is ready
                    file = fetch.await()
                }
                val source: File = file ?: return@launch
                if (liveEnabled || current.url != ch.url) return@launch
                if (target == "en") {
                    loadSubtitle(null, Uri.fromFile(source), false)
                    return@launch
                }
                val srt = withContext(Dispatchers.IO) { source.readText() }
                val engine = beginProgressive(srt) ?: return@launch
                if (!released) {
                    val left = (deadline - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(1_500L)
                    engine.prime(player.currentPosition, 60_000L, left)
                }
                release()
                engine.startBackground({ progPos }) { progressiveProblem() }
            } finally {
                release()
            }
        }
    }

    /** Offline download with a subtitle saved next to it: load that subtitle automatically. */
    private fun attachSidecarSubtitle(url: String) {
        if (!url.startsWith("file:")) return
        val path = Uri.parse(url).path ?: return
        val sub = File(path.substringBeforeLast('.') + ".srt")
        if (sub.exists()) loadSubtitle(null, Uri.fromFile(sub), false)
    }

    private fun play(i: Int) {
        stopLive()
        stopProgressive()
        consentFor = null
        com.anes.tv.features.Recorder.stop()
        retryJob?.cancel()
        cancelStallWatch()
        savePosition()
        index = i.coerceIn(0, queue.lastIndex)
        retries = 0
        error = null
        epg = emptyList()
        lineupMatch = null
        positionMs = 0
        durationMs = 0
        val ch = current
        updateLineupMatch(ch, matchCache)
        if (ch.kind == Kind.LIVE && ch.category == ChannelCategory.SPORTS && matchCache.isEmpty() && matchLoadJob?.isActive != true) {
            loadMatchSchedule()
        }
        store.addHistory(ch)
        isFav = store.favorites().any { it.favKey == ch.favKey }

        if (com.anes.tv.features.StalkerLinks.isPending(ch.url)) {
            player.stop()
            resolveStalker(ch)
            return
        }
        startMedia(ch, ch.url)
    }

    private var resolveJob: Job? = null

    /** Stalker links are short-lived: ask the portal for a fresh one each time the channel starts or is retried. */
    private fun resolveStalker(ch: Channel) {
        buffering = true
        val profile = store.profiles().firstOrNull { it.key == store.activeKey && it.type == ProfileType.STALKER }
        if (profile == null) {
            error = getString(R.string.err_playback)
            controls = true
            return
        }
        resolveJob?.cancel()
        resolveJob = lifecycleScope.launch {
            try {
                val real = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.anes.tv.features.StalkerLinks.resolve(profile, ch.url)
                }
                // The user may have zapped to another channel while the portal was answering.
                if (queue.getOrNull(index)?.favKey == ch.favKey) startMedia(ch, real)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (queue.getOrNull(index)?.favKey == ch.favKey) {
                    buffering = false
                    error = getString(R.string.err_playback)
                    controls = true
                }
            }
        }
    }

    private fun startMedia(ch: Channel, streamUrl: String) {
        val item = MediaItem.Builder()
            .setUri(streamUrl)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(ch.name).build())
            .apply { if (looksHls(streamUrl)) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()
        com.anes.tv.features.Recorder.retarget(streamUrl)
        player.setMediaItem(item)
        val saved = store.position(ch.url)
        if (saved > 0) player.seekTo(saved)
        player.prepare()
        player.playWhenReady = true
        watchStall()
        attachSidecarSubtitle(ch.url)
        startSmartPreload(ch, holdStart = true)
        player.setPlaybackSpeed(speed)

        loadEpg(ch)
        showControls()
    }

    /** Loads the cached fixtures immediately, then refreshes them in the background. */
    private fun loadMatchSchedule() {
        matchLoadJob?.cancel()
        scheduleLoading = true
        matchLoadJob = lifecycleScope.launch {
            val repo = MatchRepository(applicationContext, store)
            val cached = withContext(Dispatchers.IO) { repo.cached() }
            matchCache = cached
            if (queue.isNotEmpty()) updateLineupMatch(current, cached)
            lineupArchive = withContext(Dispatchers.IO) { repo.lineupArchive() }
            if (queue.isNotEmpty()) updateLineupMatch(current, matchCache)
            val fresh = try {
                withContext(Dispatchers.IO) { repo.refresh() }
            } catch (_: Exception) {
                null
            }
            if (fresh != null) {
                matchCache = fresh
                if (queue.isNotEmpty()) updateLineupMatch(current, fresh)
            }
            scheduleLoading = false
        }
    }

    /** Current fixtures and historical archive are searched together. Fixture ID is the identity;
     * repeated meetings between the same clubs are intentionally kept as separate matches. */
    private fun lineupList(matches: List<SimpleMatch>): List<SimpleMatch> {
        val merged = mutableListOf<SimpleMatch>()
        fun teamKey(value: String) = value.lowercase(java.util.Locale.ROOT)
            .replace(Regex("\\b(fc|cf|afc|sc|club)\\b"), " ")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
        (matches + lineupArchive).forEach { item ->
            val index = merged.indexOfFirst { old ->
                old.id == item.id || (old.date == item.date &&
                    kotlin.math.abs(old.startTimeMs - item.startTimeMs) <= 15 * 60_000L &&
                    teamKey(old.homeTeam) == teamKey(item.homeTeam) &&
                    teamKey(old.awayTeam) == teamKey(item.awayTeam))
            }
            if (index < 0) merged.add(item) else {
                val old = merged[index]
                // Current fixture data wins; archived verified line-ups fill only missing sides.
                merged[index] = old.copy(
                    homeLineup = old.homeLineup ?: item.homeLineup,
                    awayLineup = old.awayLineup ?: item.awayLineup,
                )
            }
        }
        return merged.sortedByDescending { it.startTimeMs }
    }

    /** Never attach a football lineup to a non-sports channel or an unrelated match. */
    private fun updateLineupMatch(ch: Channel, matches: List<SimpleMatch>) {
        if (ch.kind != Kind.LIVE || ch.category != ChannelCategory.SPORTS) {
            lineupMatch = null
            return
        }
        val candidates = lineupList(matches)
        // Both teams must be named. Fixture ID + date keep repeated meetings distinct.
        // The programme on now names the match; before kick-off it can be the next one (studio show).
        val now = System.currentTimeMillis() / 1000
        val programmes = listOfNotNull(
            epg.firstOrNull { it.startSec <= now && now < it.endSec },
            epg.firstOrNull { it.startSec > now && it.startSec - now <= 90 * 60 },
        )
        lineupMatch = programmes.firstNotNullOfOrNull {
            com.anes.tv.matches.TeamMatcher.find("${it.title} ${it.detail}", candidates)
        } ?: com.anes.tv.matches.TeamMatcher.find("${ch.name} ${ch.group}", candidates)
    }

    private fun currentProgramme(): String {
        val now = System.currentTimeMillis() / 1000
        return epg.firstOrNull { it.startSec <= now && now < it.endSec }?.title.orEmpty()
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
        val saved = com.anes.tv.features.EpgGuide.upcoming(profile.key, ch.epgId?.takeIf { it.isNotBlank() } ?: ch.id)
        if (saved.isNotEmpty()) { epg = saved; updateLineupMatch(ch, matchCache); return }
        val xtream = profile.type == ProfileType.XTREAM && ch.url.startsWith(profile.host)
        if (!xtream && profile.type != ProfileType.STALKER) return
        lifecycleScope.launch {
            try {
                val items = if (xtream) epgApi.shortEpg(profile.host, profile.user, profile.pass, ch.id)
                    else withContext(Dispatchers.IO) {
                        com.anes.tv.features.StalkerLinks.client(profile.url, profile.mac).shortEpg(ch.id)
                    }
                if (current.id == ch.id) { epg = items; updateLineupMatch(ch, matchCache) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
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

    private fun showOpenSubsMenu() {
        val accountLabel = tr("⚙ حساب OpenSubtitles (اختياري)", "⚙ OpenSubtitles account (optional)", "⚙ Compte OpenSubtitles (facultatif)")
        val smartLabel = if (store.smartSub) tr("✔ الترجمة التلقائية المُسبقة", "✔ Smart preload", "✔ Préchargement intelligent")
            else tr("○ الترجمة التلقائية المُسبقة", "○ Smart preload", "○ Préchargement intelligent")
        val labels = osLanguages.map { it.first } + accountLabel + smartLabel
        android.app.AlertDialog.Builder(this)
            .setTitle(tr("ترجمة من OpenSubtitles", "Subtitles from OpenSubtitles", "Sous-titres OpenSubtitles"))
            .setItems(labels.toTypedArray()) { _, i ->
                when (i) {
                    osLanguages.size -> askOpenSubsCredentials {}
                    osLanguages.size + 1 -> if (store.smartSub) {
                    store.smartSub = false
                    smartJob?.cancel()
                } else startTranslateFlow(4)
                    else -> searchOpenSubs(osLanguages[i].second)
                }
            }
            .setNegativeButton(tr("إغلاق", "Close", "Fermer"), null).show()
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

    /** Search by the movie title with tags such as [FHD] or |FR| removed. Official API if an account exists, else the public endpoint. */
    private fun searchOpenSubs(lang: String) {
        val raw = queue.getOrNull(index)?.name.orEmpty()
        val title = raw.replace(Regex("\\[.*?]|\\|[^|]*\\||\\(\\d{4}\\)"), " ").replace(Regex("\\s+"), " ").trim()
        flash(tr("جارٍ البحث...", "Searching...", "Recherche..."))
        lifecycleScope.launch {
            val hasAccount = store.osApiKey.isNotBlank() && store.osUser.isNotBlank()
            val results = withContext(Dispatchers.IO) {
                val client = OpenSubtitlesClient(buildHttpClient(store), store.osApiKey)
                val official = if (hasAccount) runCatching { client.search(title, lang) }.getOrDefault(emptyList()) else emptyList()
                official.ifEmpty { runCatching { client.searchLegacy(title, lang) }.getOrDefault(emptyList()) }
            }
            if (results.isEmpty()) {
                flash(tr("لا توجد ترجمات لهذه اللغة", "No subtitles for this language", "Aucun sous-titre pour cette langue"))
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
                flash(e.message ?: tr("فشل التحميل", "Download failed", "Échec du téléchargement"))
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
            tr("أبعاد الصورة", "Picture size", "Format de l'image"),
            tr("ترجمة حية", "Live translation", "Traduction en direct"),
            tr("مظهر الترجمة", "Subtitle style", "Style des sous-titres"),
            tr("تنقية الصورة: ", "Clean picture: ", "Nettoyer l'image : ") +
                if (store.cleanPicture) tr("تعمل", "On", "Activé") else tr("إيقاف", "Off", "Désactivé"),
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
                8 -> cycleAspect()
                9 -> toggleLive()
                10 -> showSubtitleStyleMenu()
                11 -> toggleCleanPicture()
            }
            showControls()
        }
    }

    /** Video effects must be set before the player is prepared, so the player screen is rebuilt. */
    private fun toggleCleanPicture() {
        store.cleanPicture = !store.cleanPicture
        PlaybackQueue.index = index
        recreate()
    }

    private fun toggleRecording() {
        if (current.kind != Kind.LIVE) return
        val url = player.currentMediaItem?.localConfiguration?.uri?.toString() ?: return
        com.anes.tv.features.Recorder.toggle(this, url, current.name, store.userAgent, canTap = true, arabic = store.language == "ar")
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
            appendLine("FPS: " + (v?.frameRate?.takeIf { it > 0f }?.let { "%.0f".format(java.util.Locale.US, java.util.Locale.US, it) } ?: "—"))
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
            if (player.isPlaying && tracksDialog == null && error == null && !(sideOpen && (store.controlStyle == "premium" || !seekable))) controls = false
        }
    }

    private fun hideControls() { hideJob?.cancel(); controls = false; if (store.controlStyle == "premium" || !seekable) sideOpen = false }

    // ------------------------------------------------------------------ external / translated subtitles

    private var liveEnabled by mutableStateOf(false)
    private var liveView: androidx.media3.ui.SubtitleView? = null
    private var warnedLive = false
    private var liveSource = "auto"
    private var liveTarget = "ar"
    private var liveText = ""
    private var liveJob: Job? = null
    private var clearJob: Job? = null
    private var shownUntil = 0L
    private var revision = 0L
    private val liveCache = android.util.LruCache<String, String>(512)
    private val liveTranslator by lazy { SubtitleTranslator(store.translateEmail, 4L) }

    private fun toggleLive() {
        if (liveEnabled) {
            stopLive()
            flash(tr("أُوقفت الترجمة الحية", "Live translation off", "Traduction désactivée"))
        } else if (trackOptions(C.TRACK_TYPE_TEXT).none { it.supported }) {
            flash(tr("اختر ملف ترجمة أولاً", "Add subtitles first", "Ajoutez des sous-titres"))
            tracksDialog = C.TRACK_TYPE_TEXT
        } else startTranslateFlow(3)
    }

    private fun startLive() {
        val options = trackOptions(C.TRACK_TYPE_TEXT).filter { it.supported && it.group != null }
        fun language(o: TrackOption) = o.group?.getTrackFormat(o.index)?.language.orEmpty()
            .substringBefore('-').lowercase(java.util.Locale.ROOT)
        val choice = options.firstOrNull { it.selected }
            ?: options.firstOrNull { language(it) in listOf("en", "eng") }
            ?: options.firstOrNull() ?: return
        smartJob?.cancel()
        stopProgressive()
        liveSource = when (val lang = language(choice)) {
            "eng" -> "en"
            "ara" -> "ar"
            "fra", "fre" -> "fr"
            else -> if (lang.length == 2) lang else "auto"
        }
        liveTarget = store.translateLang
        warnedLive = false
        liveEnabled = true
        playerView?.subtitleView?.visibility = android.view.View.INVISIBLE
        val warmTarget = liveTarget
        lifecycleScope.launch { runCatching { liveTranslator.translateLive("Hello", "en", warmTarget) } }
        flash(tr("الترجمة الحية مفعّلة", "Live translation on", "Traduction activée"))
        if (choice.selected) renderLive(player.currentCues.cues)
        else player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(requireNotNull(choice.group).mediaTrackGroup, choice.index))
            .build()
    }

    private fun stopLive() {
        liveEnabled = false
        resetLine()
    }

    private fun resetLine() {
        revision++
        liveText = ""
        clearJob?.cancel()
        liveJob?.cancel()
        liveJob = null
        shownUntil = 0L
        liveView?.setCues(emptyList())
        playerView?.subtitleView?.visibility =
            if (liveEnabled || progOn) android.view.View.INVISIBLE else android.view.View.VISIBLE
    }

    private fun holdLine() {
        clearJob?.cancel()
        clearJob = lifecycleScope.launch {
            delay((shownUntil - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L))
            liveView?.setCues(emptyList())
            playerView?.subtitleView?.visibility =
                if (liveEnabled || progOn) android.view.View.INVISIBLE else android.view.View.VISIBLE
        }
    }

    private fun showLine(text: String) {
        val view = liveView ?: return
        playerView?.subtitleView?.visibility = android.view.View.INVISIBLE
        view.setCues(listOf(Cue.Builder().setText(text).build()))
        shownUntil = android.os.SystemClock.elapsedRealtime() + (1200L + text.length * 60L).coerceIn(1500L, 7000L)
        if (liveText.isEmpty()) holdLine()
    }

    private fun renderLive(cues: List<Cue>) {
        if (!liveEnabled) return
        if (cues.any { it.bitmap != null }) {
            stopLive()
            flash(tr("لا يمكن ترجمة الصور، اختر مسارًا نصيًا", "Select a text-based subtitle track"))
            return
        }
        val text = SubtitleTranslator.clean(cues.mapNotNull { it.text?.toString() }.joinToString(" "))
        if (text == liveText) return
        if (text.isEmpty()) {
            liveText = ""
            holdLine()
            return
        }
        resetLine()
        liveText = text
        if (liveSource == liveTarget || text.length > 4500) return
        val key = "$liveSource|$liveTarget|$text"
        liveCache.get(key)?.let { showLine(it); return }
        val ticket = revision
        val source = liveSource
        val target = liveTarget
        val translator = liveTranslator
        liveJob = lifecycleScope.launch {
            try {
                val result = translator.translateLive(text, source, target)
                if (isActive && liveEnabled && ticket == revision) {
                    warnedLive = false
                    liveCache.put(key, result)
                    showLine(result)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (liveEnabled && ticket == revision) showLine(text)
                if (liveEnabled && ticket == revision && !warnedLive) {
                    warnedLive = true
                    android.widget.Toast.makeText(this@PlayerActivity,
                        tr("تعذرت الترجمة، سيظهر النص الأصلي. تحقق من الاتصال.", "Translation unavailable. Showing original captions. Check your connection."),
                        android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // ------------------------------------------------------------------ progressive translation

    private var progOn = false
    private var progCues: List<SubCue> = emptyList()
    private var progTranslator: ProgressiveTranslator? = null
    private var progJob: Job? = null
    private var progShown: String? = null
    @Volatile private var progPos = 0L

    /** Shows the translation of each line over the video (the original stays hidden), updating as lines arrive. */
    private fun beginProgressive(srt: String): ProgressiveTranslator? {
        val cues = SrtCues.parse(srt)
        if (cues.isEmpty()) return null
        stopProgressive()
        stopLive()
        val lang = store.translateLang
        val translator = ProgressiveTranslator(cues, TranslationCache.of(this, lang), SubtitleTranslator(store.translateEmail), lang)
        progTranslator = translator
        progCues = cues
        progOn = true
        progShown = null
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        playerView?.subtitleView?.visibility = android.view.View.INVISIBLE
        progPos = player.currentPosition
        progJob = lifecycleScope.launch {
            while (isActive) {
                val pos = player.currentPosition
                progPos = pos
                val cue = SrtCues.at(progCues, pos)
                val text = cue?.let { progTranslator?.translated(it.text) ?: it.text }
                if (text != progShown) {
                    progShown = text
                    liveView?.setCues(if (text == null) emptyList() else listOf(Cue.Builder().setText(text).build()))
                }
                delay(150)
            }
        }
        return translator
    }

    private fun stopProgressive() {
        progJob?.cancel()
        progJob = null
        progTranslator?.close()
        progTranslator = null
        progCues = emptyList()
        progShown = null
        if (!progOn) return
        progOn = false
        liveView?.setCues(emptyList())
        if (!liveEnabled) {
            playerView?.subtitleView?.visibility = android.view.View.VISIBLE
            if (::player.isInitialized) {
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
            }
        }
    }

    private fun progressiveProblem() = runOnUiThread {
        flash(tr("تعذرت الترجمة، سيظهر النص الأصلي. تحقق من الاتصال.", "Translation unavailable. Showing original captions. Check your connection.", "Traduction indisponible. Texte d'origine affiché."))
    }

    private fun startTranslateFlow(kind: Int) {
        if (store.translateConsent) proceedTranslate(kind) else consentFor = kind
    }

    private fun proceedTranslate(kind: Int) {
        if (kind == 3) return startLive()
        if (kind == 4) {
            store.smartSub = true
            if (!liveEnabled) startSmartPreload(current)
            return
        }
        if (kind == 1) subUrlDialog = true else { pickTranslate = true; pickSubtitle.launch(arrayOf("*/*")) }
    }

    /** CC+: translate the subtitle link to the language selected in Settings. */
    private fun translateToArabic() = startTranslateFlow(1)

    /** Applies the saved subtitle style to the live subtitle view (no reload needed). */
    private fun applySubtitleStyle() {
        for (sv in listOfNotNull(playerView?.subtitleView, liveView)) {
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
    }

    private fun showSubtitleStyleMenu() {
        val (labels, actions) = subtitleStyleChoices(store) { applySubtitleStyle() }
        android.app.AlertDialog.Builder(this)
            .setTitle(tr("مظهر الترجمة", "Subtitle style", "Style des sous-titres"))
            .setItems(labels) { _, i -> actions[i]() }
            .setNegativeButton(tr("إغلاق", "Close", "Fermer"), null).show()
    }

    private fun loadSubtitle(url: String?, uri: Uri?, translate: Boolean) {
        lifecycleScope.launch {
            try {
                if (translate) {
                    smartJob?.cancel()
                    val r = SubtitleHelper.prepare(this@PlayerActivity, url, uri, null, store.language == "ar") { msg ->
                        runOnUiThread { subStatus = msg }
                    }
                    val srt = withContext(Dispatchers.IO) { r.file.readText() }
                    val engine = beginProgressive(srt) ?: throw IllegalStateException(
                        tr("الترجمة التلقائية تدعم SRT وVTT فقط", "Auto-translation supports SRT and VTT only", "La traduction automatique prend en charge SRT et VTT uniquement"),
                    )
                    subStatus = tr("جارٍ ترجمة بداية الملف…", "Translating the start of the file…", "Traduction du début du fichier…")
                    engine.prime(player.currentPosition, 60_000L, 4_000L)
                    engine.startBackground({ progPos }) { progressiveProblem() }
                    subStatus = tr("الترجمة مفعّلة وتكتمل تدريجياً", "Translation on, completing in the background", "Traduction active, elle se termine en arrière-plan")
                    delay(4000)
                    subStatus = null
                    return@launch
                }
                val r = SubtitleHelper.prepare(this@PlayerActivity, url, uri, null, store.language == "ar") { msg ->
                    runOnUiThread { subStatus = msg }
                }
                addSubtitle(r.file)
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

    private fun addSubtitle(file: File) {
        stopLive()
        stopProgressive()
        val cur = player.currentMediaItem ?: return
        val mime = if (file.extension.equals("ass", true)) MimeTypes.TEXT_SSA else MimeTypes.APPLICATION_SUBRIP
        val sub = MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(file))
            .setMimeType(mime)
            .setLabel(tr("ترجمة خارجية", "External"))
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
        val pos = if (durationMs > 0) player.currentPosition else C.TIME_UNSET
        val resume = player.playWhenReady
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
        player.setMediaItem(cur.buildUpon().setSubtitleConfigurations(listOf(sub)).build(), pos)
        player.prepare()
        player.playWhenReady = resume
    }

    // ------------------------------------------------------------------ notices, volume, brightness

    private val audioManager by lazy {
        getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
    }

    private fun flash(msg: String) {
        notice = Privacy.stripUrls(msg)
        lifecycleScope.launch {
            delay(2000)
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
            KeyEvent.KEYCODE_MEDIA_RECORD -> { toggleRecording(); return true }
            KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_CHANNEL_UP -> { step(+1); return true }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_CHANNEL_DOWN -> { step(-1); return true }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { seekBy(30_000); return true }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { seekBy(-30_000); return true }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_GUIDE -> { sideOpen = !sideOpen; showControls(); return true }
        }
        // Live channels: up/down change channel even with the bar showing; OK opens the channel list.
        if (!seekable && !sideOpen && error == null) {
            when (e.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> { step(-1); showControls(); return true }
                KeyEvent.KEYCODE_DPAD_DOWN -> { step(+1); showControls(); return true }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                    if (!controls) { sideOpen = true; showControls(); return true }
            }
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
                            liveView = androidx.media3.ui.SubtitleView(ctx).also { addView(it, -1, -1) }
                            applySubtitleStyle()
                        }
                    },
                    update = { it.resizeMode = resize },
                    modifier = Modifier.fillMaxSize(),
                )

                // Tap layer: toggles the overlay on touch devices.
                // Swiping up or down sets brightness (left side) or volume (right side), with no visible buttons.
                var swipe by remember { mutableStateOf<Pair<Boolean, Float>?>(null) } // isVolume to level
                Box(
                    Modifier.fillMaxSize().pointerInput(Unit) {
                        var side = 0 // -1 brightness, 1 volume, 0 middle (ignored)
                        var level = 0f
                        detectVerticalDragGestures(
                            onDragStart = { o ->
                                side = when {
                                    o.x < size.width * .35f -> -1
                                    o.x > size.width * .65f -> 1
                                    else -> 0
                                }
                                level = if (side == 1) currentVolume() else brightness
                            },
                            onDragEnd = { swipe = null },
                            onDragCancel = { swipe = null },
                        ) { change, dy ->
                            if (side != 0) {
                                change.consume()
                                level = (level - dy / (size.height * .7f)).coerceIn(0f, 1f)
                                if (side == 1) applyVolume(level) else applyBrightness(level.coerceAtLeast(.02f))
                                swipe = (side == 1) to level
                            }
                        }
                    }.pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { if (controls) hideControls() else showControls() },
                            onDoubleTap = { o -> seekBy(if (o.x < size.width / 2f) -10_000L else 10_000L) },
                        )
                    }
                )

                if (buffering && error == null) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                }

                swipe?.let { (isVolume, level) ->
                    Text(
                        (if (isVolume) "🔊 " else "☀ ") + "${(level * 100).roundToInt()}%", color = Color.White,
                        modifier = Modifier.align(Alignment.Center)
                            .background(Color(0x66000000), RoundedCornerShape(16.dp)).padding(horizontal = 20.dp, vertical = 12.dp),
                    )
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

                // Small reminder while the controls are hidden.
                if (!controls && com.anes.tv.features.Recorder.recording) {
                    Box(Modifier.align(Alignment.TopEnd).padding(18.dp).background(Color.Red, RoundedCornerShape(50)).padding(6.dp))
                }

                tracksDialog?.let { type -> TrackDialog(type) }
                subUrlDialog?.let { translateFlag -> SubUrlDialog(translateFlag) }
                consentFor?.let { ConsentDialog(it) }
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
            liveTranslation = liveEnabled,
            series = current.kind == Kind.SERIES,
            clean = store.cleanPicture,
            lineupEnabled = current.kind == Kind.LIVE && current.category == ChannelCategory.SPORTS,
            lineupMatch = lineupMatch,
            lineupCandidates = lineupList(matchCache),
            lineupTitle = "${current.name} | ${currentProgramme()}",
            lineupScheduleLoading = scheduleLoading,
        )
        val actions = ChromeActions(
            onLineupOpen = { loadMatchSchedule() },
            onTogglePlay = { togglePlay() },
            onSeek = { seekBy(it) },
            onPrev = { step(-1) },
            onNext = { step(+1) },
            onPlayIndex = { if (store.controlStyle == "premium" || !seekable) { sideOpen = false; showControls() }; play(it) },
            onFavorite = { toggleFavorite() },
            onRecord = { toggleRecording(); showControls() },
            onAudio = { tracksDialog = C.TRACK_TYPE_AUDIO },
            onSubtitles = { tracksDialog = C.TRACK_TYPE_TEXT },
            onAspect = { cycleAspect() },
            onUnavailable = { unavailable() },
            onVolume = { applyVolume(it) },
            onBrightness = { applyBrightness(it) },
            onSpeed = { cycleSpeed() },
            onExit = { finish() },
            onTranslateArabic = { translateToArabic() },
            onSeekTo = { f -> if (seekable) player.seekTo((f * durationMs).toLong()) },
            onLiveTranslate = { toggleLive() },
            onSubtitleStyle = { showSubtitleStyleMenu() },
            onSettings = { showAdvancedMenu() },
            onChannels = { sideOpen = !sideOpen; showControls() },
            onClean = { toggleCleanPicture() },
        )
        androidx.activity.compose.BackHandler(enabled = sideOpen && (data.series || data.controlStyle == "premium")) { sideOpen = false; showControls() }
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
            AppIcon(icon, null, Modifier.padding(if (big) 14.dp else 10.dp).size(if (big) 36.dp else 26.dp), tint = tint)
        }
    }

    @Composable
    private fun LabelBtn(icon: ImageVector, label: String, onClick: () -> Unit) {
        TvCard(onClick, shape = RoundedCornerShape(50)) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(icon, null, Modifier.size(20.dp), tint = Color.White)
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
                        TrackRow(tr("بحث في OpenSubtitles", "Search OpenSubtitles", "Rechercher sur OpenSubtitles"), false) {
                            tracksDialog = null
                            showOpenSubsMenu()
                        }
                        TrackRow(tr("إضافة ملف ترجمة", "Add subtitle file", "Ajouter un fichier"), false) {
                            tracksDialog = null
                            pickTranslate = false
                            pickSubtitle.launch(arrayOf("*/*"))
                        }
                        TrackRow(stringResource(R.string.player_off), textOff) {
                            stopLive()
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
                                if (isText) stopLive()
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
                        "سيُرسل نص الترجمة إلى Google، وعند تعذّر الترجمة إلى MyMemory مع بريد الترجمة إن أضفته. قد تنطبق حدود استخدام. هل توافق؟",
                        "Subtitle text goes to Google and, on failure, to MyMemory with your optional translation email. Usage limits may apply. Continue?",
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
                if (selected) AppIcon(Icons.Default.Check, null, Modifier.size(20.dp))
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
        SimpleDateFormat("HH:mm", java.util.Locale.US).format(Date(epochSec * 1000))
}

private fun fmtTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(java.util.Locale.US, java.util.Locale.US, h, m, s) else "%d:%02d".format(java.util.Locale.US, java.util.Locale.US, m, s)
}
