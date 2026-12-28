package com.anes.tv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

@Composable
internal fun Modifier.remoteMotion(focused: Boolean): Modifier {
    val motion by animateFloatAsState(if (focused) 1f else 0f, tween(160), label = "remoteFocus")
    return graphicsLayer {
        scaleX = .976f + .024f * motion
        scaleY = scaleX
        translationY = -1.dp.toPx() * motion
    }
}

@Composable
private fun Control(icon: ImageVector, title: String, action: () -> Unit, modifier: Modifier = Modifier, main: Boolean = false) {
    TvCard(action, modifier.size(if (main) 62.dp else 48.dp), shape = CircleShape, background = if (main) Color(0xFF10605C) else deck) {
        AppIcon(icon, title, Modifier.align(Alignment.Center).size(if (main) 32.dp else 23.dp), tint = Color.White)
    }
}

@Composable
internal fun OrbitControls(d: ChromeData, a: ChromeActions) {
    fun tr(ar: String, en: String, fr: String) = pick(d.lang, ar, en, fr)
    val play = remember { FocusRequester() }
    val queue = remember { FocusRequester() }
    val hasQueue = d.showSide && d.channels.isNotEmpty()
    val fraction = if (d.live) d.epgFrac else if (d.durMs > 0) d.posMs.toFloat() / d.durMs else 0f
    val progress = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0f
    LaunchedEffect(hasQueue) { if (!hasQueue) play.requestFocus() }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to night.copy(.85f), .32f to Color.Transparent, .62f to Color.Transparent, 1f to night.copy(.96f))).padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Control(Icons.AutoMirrored.Filled.ArrowBack, tr("رجوع", "Back", "Retour"), a.onExit)
            Column(Modifier.weight(1f)) {
                Text(d.channelName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                d.nowTitle?.let { Text(it, color = aqua, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            if (d.live) RecordDot(a.onRecord)
            if (d.live) Text(tr("مباشر", "LIVE", "DIRECT"), color = aqua, fontWeight = FontWeight.Bold)
            Text(d.clock, color = Color.White)
            Control(if (d.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, tr("المفضلة", "Favorite", "Favori"), a.onFavorite)
            Control(Icons.Default.Tune, tr("الإعدادات", "Settings", "Réglages"), a.onSettings)
        }
        if (hasQueue) {
            val start = d.curIndex.coerceIn(0, d.channels.lastIndex)
            val state = rememberLazyListState(start)
            LaunchedEffect(start) { state.scrollToItem(start) }
            LazyColumn(Modifier.weight(1f).fillMaxWidth().background(night.copy(.88f), RoundedCornerShape(18.dp)), state = state, verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(10.dp)) {
                itemsIndexed(d.channels) { index, ch ->
                    if (index == start) LaunchedEffect(index) { queue.requestFocus() }
                    TvCard({ a.onPlayIndex(index) }, Modifier.fillMaxWidth().then(if (index == start) Modifier.focusRequester(queue) else Modifier), selected = index == start, background = deck) {
                        Text(ch.name, Modifier.padding(14.dp), color = if (index == start) aqua else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        } else CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Control(Icons.Default.SkipPrevious, tr("السابق", "Previous", "Précédent"), a.onPrev)
                if (!d.live) Control(Icons.Default.Replay10, tr("رجوع عشر ثوانٍ", "Back 10 seconds", "Reculer de 10 secondes"), { a.onSeek(-10000L) })
                Control(if (d.playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (d.playing) tr("إيقاف مؤقت", "Pause", "Pause") else tr("تشغيل", "Play", "Lecture"), a.onTogglePlay, Modifier.focusRequester(play), true)
                if (!d.live) Control(Icons.Default.Forward10, tr("تقديم عشر ثوانٍ", "Forward 10 seconds", "Avancer de 10 secondes"), { a.onSeek(10000L) })
                Control(Icons.Default.SkipNext, tr("التالي", "Next", "Suivant"), a.onNext)
            }
        }
        Column(Modifier.fillMaxWidth()) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                if (d.live) {
                    if (d.nowTitle != null) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), color = aqua, trackColor = deck)
                } else if (d.durMs > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(fmt(d.posMs), color = Color.White)
                    Slider(value = progress, onValueChange = a.onSeekTo, modifier = Modifier.weight(1f).semantics { contentDescription = tr("موضع التشغيل", "Playback position", "Position") }, colors = SliderDefaults.colors(thumbColor = aqua, activeTrackColor = aqua, inactiveTrackColor = deck))
                    Text(fmt(d.durMs), color = Color.White)
                }
            }
            Row(Modifier.align(Alignment.CenterHorizontally).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (d.series) HorizonTab(tr("الأجزاء", "Episodes", "Épisodes"), hasQueue, Icons.Default.QueueMusic, a.onChannels)
                HorizonTab(tr("الصوت", "Audio", "Audio"), false, Icons.Default.VolumeUp, a.onAudio)
                HorizonTab(tr("الترجمة", "Subtitles", "Sous-titres"), false, Icons.Default.ClosedCaption, a.onSubtitles)
                HorizonTab(d.aspectLabel, false, Icons.Default.AspectRatio, a.onAspect)
                HorizonTab(tr("تنقية الصورة", "Clean picture", "Nettoyer"), d.clean, Icons.Default.AutoFixHigh, a.onClean)
                HorizonTab(tr("ترجمة حية", "Live translation", "Traduction"), false, Icons.Default.Translate, a.onLiveTranslate)
                HorizonTab(tr("مظهر الترجمة", "Subtitle style", "Style"), false, Icons.Default.TextFormat, a.onSubtitleStyle)
            }
        }
    }
}
