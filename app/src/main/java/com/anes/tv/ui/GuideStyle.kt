package com.anes.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anes.tv.data.Channel
import kotlinx.coroutines.delay

internal val guideBg = Color(0xFF0F1B2D)
internal val guidePanel = Color(0xFF1A2A42)
internal val guideAmber = Color(0xFFFFB547)
internal val guidePalette = AppPalette("guide", "دليل القنوات", "Channel guide", guideAmber, Color(0xFFFFC56E), Color(0xFFFFD699), Color(0xFF3A3326), guideBg)

/** One entry of the side rail. */
class RailItem(val label: String, val icon: ImageVector, val selected: Boolean = false, val onClick: () -> Unit)

/** The side rail that stays on every screen in the guide style. Icons only on narrow screens. */
@Composable
internal fun GuideRail(items: List<RailItem>) {
    val wide = LocalConfiguration.current.screenWidthDp >= 840
    LazyColumn(
        Modifier.width(if (wide) 168.dp else 60.dp).fillMaxHeight().background(guideBg),
        contentPadding = PaddingValues(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(items) { _, item ->
            TvCard(item.onClick, Modifier.fillMaxWidth().height(44.dp), selected = item.selected) {
                Row(Modifier.align(Alignment.CenterStart).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val tint = if (item.selected) guideAmber else Color.White
                    AppIcon(item.icon, item.label, Modifier.size(22.dp), tint)
                    if (wide) {
                        Spacer(Modifier.width(10.dp))
                        Text(item.label, color = tint, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** Categories and list on one side, live preview with programme details on the other. */
@Composable
internal fun GuideBrowser(
    cats: List<Triple<String, String, Int>>,
    category: String,
    change: (String) -> Unit,
    shown: List<Channel>,
    current: Channel?,
    wide: Boolean,
    select: (Channel) -> Unit,
    play: (Channel, Int) -> Unit,
    edit: (Channel) -> Unit,
    preview: @Composable (Channel, Modifier) -> Unit,
) {
    val rows = rememberLazyListState()
    LaunchedEffect(category) { rows.scrollToItem(0) }
    val list: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(cats) { _, (id, title, _) ->
                    TvCard({ change(id) }, selected = id == category) {
                        Text(title, Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            color = if (id == category) guideAmber else Color.White, fontSize = 14.sp)
                    }
                }
            }
            if (shown.isEmpty()) Text(androidx.compose.ui.res.stringResource(com.anes.tv.R.string.no_results), color = Color.White)
            LazyColumn(Modifier.fillMaxWidth().weight(1f), state = rows, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(shown) { i, ch ->
                    val selected = current?.favKey == ch.favKey
                    var focused by remember(ch.favKey) { mutableStateOf(false) }
                    // Moving the remote over a row previews it after a short pause.
                    LaunchedEffect(focused, ch.favKey) { if (focused) { delay(350); select(ch) } }
                    TvCard(
                        { if (selected) play(ch, i) else select(ch) },
                        Modifier.fillMaxWidth().onFocusChanged { focused = it.hasFocus },
                        onLongClick = { edit(ch) },
                        selected = selected,
                    ) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text((i + 1).toString(), color = guideAmber, fontSize = 13.sp)
                            RemoteImage(ch.logo, Modifier.size(40.dp), fallback = kindIcon(ch.kind))
                            Column(Modifier.weight(1f)) {
                                Text(ch.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (ch.group.isNotBlank()) Text(ch.group, color = Color.White.copy(.7f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
    if (wide) Row(Modifier.fillMaxSize().background(guideBg).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        list(Modifier.weight(1f).fillMaxHeight())
        if (current != null) preview(current, Modifier.weight(1.45f).fillMaxHeight())
    } else Column(Modifier.fillMaxSize().background(guideBg).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (current != null) preview(current, Modifier.fillMaxWidth().fillMaxHeight(.45f))
        list(Modifier.weight(1f).fillMaxWidth())
    }
}

/** Player overlay: channel list at the side, programme and controls at the bottom. */
@Composable
internal fun GuidePlayer(d: ChromeData, a: ChromeActions) {
    fun tr(ar: String, en: String, fr: String) = pick(d.lang, ar, en, fr)
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(150); runCatching { playFocus.requestFocus() } }
    val textDirection = if (d.lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 700.dp
        CompositionLocalProvider(LocalLayoutDirection provides textDirection) {
            Row(Modifier.fillMaxSize().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if ((wide || d.showSide) && d.channels.size > 1) {
                    val start = d.curIndex.coerceIn(d.channels.indices)
                    val state = rememberLazyListState(start)
                    LaunchedEffect(start) { state.scrollToItem(start) }
                    LazyColumn(Modifier.width(250.dp).fillMaxHeight().background(guideBg.copy(.92f), RoundedCornerShape(12.dp)).padding(6.dp),
                        state = state, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        itemsIndexed(d.channels) { i, ch ->
                            TvCard({ a.onPlayIndex(i) }, Modifier.fillMaxWidth(), selected = i == start) {
                                Text("${i + 1}  ${ch.name}", Modifier.padding(12.dp), color = if (i == start) guideAmber else Color.White,
                                    fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        GuideKey(Icons.Default.Close, tr("خروج", "Exit", "Quitter"), a.onExit)
                        Spacer(Modifier.weight(1f))
                        Text(listOfNotNull(d.hdrLabel, d.clock).joinToString("  "), color = Color.White, fontSize = 16.sp)
                    }
                    Column(Modifier.fillMaxWidth().background(guideBg.copy(.94f), RoundedCornerShape(14.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(d.channelName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        d.nowTitle?.let { Text(it, color = guideAmber, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        d.nextTitle?.let { Text(tr("التالي: ", "Next: ", "Ensuite : ") + it, color = Color.White.copy(.75f), fontSize = 13.sp, maxLines = 1) }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                val progress = when {
                                    d.live -> d.epgFrac
                                    d.durMs > 0 -> d.posMs.toFloat() / d.durMs
                                    else -> 0f
                                }
                                if (progress.isFinite()) LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(5.dp), color = guideAmber, trackColor = guidePanel)
                                LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                                    item { GuideKey(Icons.Default.SkipPrevious, tr("السابق", "Previous", "Précédent"), a.onPrev) }
                                    if (!d.live) item { GuideKey(Icons.Default.Replay10, "-10", { a.onSeek(-10_000L) }) }
                                    item {
                                        GuideKey(if (d.playing) Icons.Default.Pause else Icons.Default.PlayArrow, tr("تشغيل / إيقاف", "Play / pause", "Lecture / pause"),
                                            a.onTogglePlay, Modifier.focusRequester(playFocus))
                                    }
                                    if (!d.live) item { GuideKey(Icons.Default.Forward10, "+10", { a.onSeek(10_000L) }) }
                                    item { GuideKey(Icons.Default.SkipNext, tr("التالي", "Next", "Suivant"), a.onNext) }
                                    if (!wide) item { GuideKey(Icons.Default.QueueMusic, tr("القنوات", "Channels", "Chaînes"), a.onChannels) }
                                    item { GuideKey(Icons.Default.VolumeUp, tr("الصوت", "Audio", "Audio"), a.onAudio) }
                                    item { GuideKey(Icons.Default.ClosedCaption, tr("الترجمة", "Subtitles", "Sous-titres"), a.onSubtitles) }
                                    item { GuideKey(Icons.Default.Translate, tr("ترجمة حية", "Live translation", "Traduction"), a.onLiveTranslate) }
                                    item { GuideKey(Icons.Default.AspectRatio, d.aspectLabel, a.onAspect) }
                                    item { GuideKey(if (d.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, tr("المفضلة", "Favorite", "Favori"), a.onFavorite) }
                                    if (d.live) item { RecordDot(a.onRecord) }
                                    item { GuideKey(Icons.Default.Tune, tr("الإعدادات", "Settings", "Réglages"), a.onSettings) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideKey(icon: ImageVector, label: String, click: () -> Unit, modifier: Modifier = Modifier) {
    TvCard(click, modifier.size(48.dp)) {
        AppIcon(icon, label, Modifier.align(Alignment.Center).size(24.dp), Color.White)
    }
}
