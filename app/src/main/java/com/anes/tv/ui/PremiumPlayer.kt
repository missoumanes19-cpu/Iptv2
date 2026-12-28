package com.anes.tv.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

@Composable
private fun KeyButton(icon: ImageVector, label: String, click: () -> Unit, modifier: Modifier = Modifier, strong: Boolean = false) {
    TvCard(click, modifier.size(if (strong) 60.dp else 48.dp), shape = CircleShape, selected = strong) {
        AppIcon(icon, label, Modifier.align(Alignment.Center).size(if (strong) 34.dp else 23.dp), if (strong) champagne else Color.White)
    }
}

@Composable
internal fun PremiumPlayer(d: ChromeData, a: ChromeActions) {
    fun tr(ar: String, en: String, fr: String) = pick(d.lang, ar, en, fr)
    val queue = if (d.series) tr("الأجزاء", "Episodes", "Épisodes") else tr("قائمة التشغيل", "Playlist", "Liste de lecture")
    val focus = remember { FocusRequester() }
    if (d.showSide && d.channels.isNotEmpty()) {
        val start = d.curIndex.coerceIn(d.channels.indices)
        val state = rememberLazyListState(start)
        LaunchedEffect(start) { state.scrollToItem(start) }
        Column(Modifier.fillMaxHeight().widthIn(max = 350.dp).fillMaxWidth().background(ink.copy(.96f)).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(queue, Modifier.weight(1f), color = champagne, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                KeyButton(Icons.Default.Close, tr("إغلاق", "Close", "Fermer"), a.onChannels)
            }
            LazyColumn(state = state, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(d.channels) { i, ch ->
                    val active = start == i
                    if (active) LaunchedEffect(i) { focus.requestFocus() }
                    TvCard({ a.onPlayIndex(i) }, Modifier.fillMaxWidth().then(if (active) Modifier.focusRequester(focus) else Modifier), selected = active) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text((i+1).toString(), color = champagne)
                            RemoteImage(ch.logo, Modifier.size(40.dp), fallback = kindIcon(ch.kind))
                            Column(Modifier.weight(1f)) {
                                Text(ch.name, color = if (active) champagne else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                                Text(ch.group, color = Color.White.copy(.7f), maxLines = 1, fontSize = 13.sp, overflow = TextOverflow.Ellipsis)
                            }
                            if (active) AppIcon(Icons.Default.Equalizer, null, Modifier.size(20.dp), champagne)
                        }
                    }
                }
            }
        }
        return
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to ink.copy(.92f), .38f to Color.Transparent, .56f to Color.Transparent, 1f to ink))) {
        val wide = maxWidth >= 560.dp
        val tall = maxHeight >= 360.dp
        Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KeyButton(Icons.AutoMirrored.Filled.ArrowBack, tr("رجوع", "Back", "Retour"), a.onExit)
                if (wide) d.channels.getOrNull(d.curIndex)?.let { RemoteImage(it.logo, Modifier.size(44.dp), fallback = kindIcon(it.kind)) }
                Column(Modifier.weight(1f)) {
                    Text(d.channelName, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    d.nowTitle?.let { Text(it, color = champagne, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                if (d.live) RecordDot(a.onRecord)
                if (wide && d.live) Text(tr("مباشر", "LIVE", "DIRECT"), color = champagne, fontWeight = FontWeight.Bold)
                if (wide) Text(d.clock, color = Color.White)
                KeyButton(if (d.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, tr("المفضلة", "Favorite", "Favori"), a.onFavorite)
                KeyButton(Icons.Default.Tune, tr("الإعدادات", "Settings", "Réglages"), a.onSettings)
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (wide) 16.dp else 4.dp)) {
                    KeyButton(Icons.Default.SkipPrevious, tr("السابق", "Previous", "Précédent"), a.onPrev)
                    if (!d.live) KeyButton(Icons.Default.Replay10, tr("إرجاع عشر ثوانٍ", "Back ten seconds", "Reculer de dix secondes"), { a.onSeek(-10000L) })
                    KeyButton(if (d.playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (d.playing) tr("إيقاف مؤقت", "Pause", "Pause") else tr("تشغيل", "Play", "Lecture"), a.onTogglePlay, Modifier.focusRequester(focus), true)
                    if (!d.live) KeyButton(Icons.Default.Forward10, tr("تقديم عشر ثوانٍ", "Forward ten seconds", "Avancer de dix secondes"), { a.onSeek(10000L) })
                    KeyButton(Icons.Default.SkipNext, tr("التالي", "Next", "Suivant"), a.onNext)
                }
            }
            Column(Modifier.fillMaxWidth().background(ink.copy(.86f), RoundedCornerShape(20.dp)).padding(8.dp)) {
                if (tall && d.live) d.nextTitle?.let { Text(tr("التالي: ", "Next: ", "Ensuite : ") + it, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    if (d.live && d.nowTitle != null && d.epgFrac.isFinite()) LinearProgressIndicator(progress = { d.epgFrac.coerceIn(0f,1f) }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), color = champagne, trackColor = slatePanel)
                    if (!d.live && d.durMs > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(fmt(d.posMs), color = Color.White)
                        Slider((d.posMs.toFloat()/d.durMs).coerceIn(0f,1f), a.onSeekTo, Modifier.weight(1f), colors = SliderDefaults.colors(thumbColor = champagne, activeTrackColor = champagne, inactiveTrackColor = slatePanel))
                        Text(fmt(d.durMs), color = Color.White)
                    }
                }
                Row(Modifier.align(Alignment.CenterHorizontally).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (d.series) HorizonTab(tr("الأجزاء", "Episodes", "Épisodes"), false, Icons.Default.QueueMusic, a.onChannels)
                    HorizonTab(tr("الصوت", "Audio", "Audio"), false, Icons.Default.VolumeUp, a.onAudio)
                    HorizonTab(tr("الترجمة", "Subtitles", "Sous-titres"), false, Icons.Default.ClosedCaption, a.onSubtitles)
                    HorizonTab(d.aspectLabel, false, Icons.Default.AspectRatio, a.onAspect)
                    HorizonTab(tr("تنقية الصورة", "Clean picture", "Nettoyer"), d.clean, Icons.Default.AutoFixHigh, a.onClean)
                    HorizonTab(tr("ترجمة حية", "Live translation", "Traduction"), d.liveTranslation, Icons.Default.Translate, a.onLiveTranslate)
                    HorizonTab(tr("مظهر الترجمة", "Subtitle style", "Style"), false, Icons.Default.TextFormat, a.onSubtitleStyle)
                }
            }
        }
    }
}
