package com.anes.tv.ui

import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.foundation.clickable
import android.view.LayoutInflater
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.anes.tv.R
import com.anes.tv.data.Channel
import com.anes.tv.data.Store
import com.anes.tv.data.buildHttpClient
import kotlinx.coroutines.delay

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun LivePreview(ch: Channel, modifier: Modifier, expand: () -> Unit) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val app = LocalContext.current.applicationContext
    val prefs = remember(app) { Store(app) }
    val lang = prefs.language
    val champagne = if (prefs.silverLive) silverCanvas else com.anes.tv.ui.champagne
    val source = remember(app) { OkHttpDataSource.Factory(buildHttpClient(prefs)).setUserAgent(prefs.userAgent) }
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black)) {
        if (lifecycle != Lifecycle.State.RESUMED) return@Box
        var player by remember { mutableStateOf<ExoPlayer?>(null) }
        var muted by remember { mutableStateOf(true) }
        var attempt by remember(ch.url) { mutableIntStateOf(0) }
        var ready by remember(ch.url, attempt) { mutableStateOf(false) }
        var failed by remember(ch.url, attempt) { mutableStateOf(false) }
        var big by remember { mutableStateOf(false) } // in-place enlarge, playback never stops
        DisposableEffect(source) {
            val engine = ExoPlayer.Builder(app)
                .setMediaSourceFactory(DefaultMediaSourceFactory(source))
                .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(2500, 8000, 750, 1500).build())
                .build()
            engine.volume = 0f
            engine.trackSelectionParameters = engine.trackSelectionParameters.buildUpon().setMaxVideoSize(960, 540).build()
            player = engine
            onDispose { engine.release() }
        }
        val engine = player ?: return@Box
        LaunchedEffect(engine, muted) { engine.volume = if (muted) 0f else 1f }
        DisposableEffect(engine, ch.url, attempt) {
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    ready = state == Player.STATE_READY
                    if (state == Player.STATE_ENDED) failed = true
                }
                override fun onPlayerError(error: PlaybackException) { failed = true }
            }
            engine.addListener(listener)
            onDispose {
                engine.removeListener(listener)
                engine.stop()
                engine.clearMediaItems()
            }
        }
        LaunchedEffect(engine, ch.url, attempt) {
            delay(550)
            var url = ch.url.trim()
            if (com.anes.tv.features.StalkerLinks.isPending(url)) {
                val profile = prefs.profiles().firstOrNull { it.key == prefs.activeKey && it.type == com.anes.tv.data.ProfileType.STALKER }
                val real = if (profile == null) null else try {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.anes.tv.features.StalkerLinks.resolve(profile, url)
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                if (real == null) {
                    failed = true
                    return@LaunchedEffect
                }
                url = real
            }
            if (!url.startsWith("https://", true) && !url.startsWith("http://", true)) {
                failed = true
                return@LaunchedEffect
            }
            val item = MediaItem.Builder().setUri(url).apply {
                if (url.contains(".m3u8", true)) setMimeType(MimeTypes.APPLICATION_M3U8)
            }.build()
            engine.setMediaItem(item)
            engine.prepare()
            engine.play()
        }
        LaunchedEffect(ready, failed, ch.url, attempt) {
            if (!ready && !failed) {
                delay(15000)
                engine.stop()
                failed = true
            }
        }
        AndroidView(factory = { context ->
            LayoutInflater.from(context).inflate(R.layout.live_preview, null) as PlayerView
        }, modifier = Modifier.fillMaxSize(), onReset = null, onRelease = { it.player = null }, update = { it.player = engine })
        if (failed) {
            Row(Modifier.align(Alignment.Center).padding(bottom = 46.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(pick(lang, "تعذّرت المعاينة", "Preview unavailable", "Aperçu indisponible"), color = Color.White, fontSize = 14.sp)
                TvCard({ attempt++ }) { Text(stringResource(R.string.retry), Modifier.padding(8.dp), color = champagne) }
            }
        } else if (!ready) CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp), color = champagne)
        else Row(Modifier.align(Alignment.TopStart).padding(6.dp).background(ink.copy(.82f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp)) {
            Text(pick(lang, "مباشر", "LIVE", "DIRECT"), color = champagne, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(ink.copy(.75f)).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(ch.name, Modifier.weight(1f).clickable { big = true }, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
            TvCard({ muted = !muted }, Modifier.size(46.dp)) {
                AppIcon(if (muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                    if (muted) pick(lang, "تشغيل الصوت", "Unmute", "Activer le son") else pick(lang, "كتم الصوت", "Mute", "Couper le son"), Modifier.align(Alignment.Center), champagne)
            }
            TvCard({ big = true }, Modifier.size(46.dp)) {
                AppIcon(Icons.Default.Fullscreen, pick(lang, "ملء الشاشة", "Fullscreen", "Plein écran"), Modifier.align(Alignment.Center), champagne)
            }
        }
        if (big) Dialog(
            onDismissRequest = { big = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(factory = { context ->
                    LayoutInflater.from(context).inflate(R.layout.live_preview, null) as PlayerView
                }, modifier = Modifier.fillMaxSize(), update = { it.player = engine })
                Row(
                    Modifier.align(Alignment.BottomEnd).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TvCard({ muted = !muted }, Modifier.size(52.dp)) {
                        AppIcon(
                            if (muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                            if (muted) pick(lang, "تشغيل الصوت", "Unmute", "Activer le son") else pick(lang, "كتم الصوت", "Mute", "Couper le son"),
                            Modifier.align(Alignment.Center), champagne,
                        )
                    }
                    TvCard({ big = false }, Modifier.size(52.dp)) {
                        AppIcon(Icons.Default.FullscreenExit, pick(lang, "تصغير", "Reduce", "Réduire"), Modifier.align(Alignment.Center), champagne)
                    }
                }
            }
        }
    }
}
