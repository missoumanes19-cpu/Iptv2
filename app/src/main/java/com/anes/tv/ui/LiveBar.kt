package com.anes.tv.ui

import android.net.TrafficStats
import android.os.Process
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anes.tv.data.Channel
import com.anes.tv.matches.SimpleMatch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val liveAccent = Color(0xFF5FE8D0)

/** What is on now and next; times are in seconds. */
class LiveEpg(val now: String?, val start: Long?, val end: Long?, val next: String?, val nextStart: Long?, val progress: Float)

/** The overlay for live channels, shared by both players and every control style. */
@Composable
fun LiveOverlay(
    lang: String,
    channels: List<Channel>,
    index: Int,
    epg: LiveEpg,
    favorite: Boolean,
    showList: Boolean,
    onExit: () -> Unit,
    onRecord: () -> Unit,
    onFavorite: () -> Unit,
    onSettings: () -> Unit,
    onToggleList: () -> Unit,
    onPick: (Int) -> Unit,
    /** Null where the player cannot clean the picture (VLC). */
    onClean: (() -> Unit)? = null,
    lineupEnabled: Boolean = false,
    lineupMatch: SimpleMatch? = null,
    lineupCandidates: List<SimpleMatch> = emptyList(),
) {
    fun tr(ar: String, en: String, fr: String) = pick(lang, ar, en, fr)
    fun hour(sec: Long) = SimpleDateFormat("HH:mm", Locale.US).format(Date(sec * 1000))
    val channel = channels.getOrNull(index) ?: return
    val context = LocalContext.current
    var speed by remember { mutableStateOf(0f) }
    var clock by remember { mutableStateOf("") }
    var showLineup by remember { mutableStateOf(false) }
    var selectedLineup by remember(lineupMatch, channel.favKey) { mutableStateOf(lineupMatch) }
    LaunchedEffect(Unit) {
        var last = TrafficStats.getUidRxBytes(Process.myUid())
        var lastTime = System.nanoTime()
        while (true) {
            clock = SimpleDateFormat("HH:mm", Locale.US).format(Date())
            delay(1000)
            val bytes = TrafficStats.getUidRxBytes(Process.myUid())
            val time = System.nanoTime()
            speed = (bytes - last).coerceAtLeast(0) * 8f / ((time - lastTime) / 1_000f)  // Mb/s
            last = bytes
            lastTime = time
        }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(showList) { if (!showList) { delay(150); runCatching { focus.requestFocus() } } }
    BackHandler(enabled = showList || showLineup) { if (showLineup) showLineup = false else onToggleList() }
    val direction = if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr

    val focusManager = LocalFocusManager.current
    Box(Modifier.fillMaxSize().onPreviewKeyEvent {
        val side = it.key == Key.DirectionLeft || it.key == Key.DirectionRight
        if (side && !showList && it.type == KeyEventType.KeyDown) {
            focusManager.moveFocus(if (it.key == Key.DirectionRight) FocusDirection.Next else FocusDirection.Previous)
        }
        side && !showList
    }) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LiveKey(Icons.AutoMirrored.Filled.ArrowBack, tr("رجوع", "Back", "Retour"), onClick = onExit)
                Spacer(Modifier.weight(1f))
                LiveKey(if (com.anes.tv.features.Recorder.recording) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                    tr("تسجيل", "Record", "Enregistrer"), Color.Red, onRecord)
                Text(tr("مباشر", "LIVE", "DIRECT"), color = liveAccent, fontSize = 15.sp)
                Text(clock, color = Color.White, fontSize = 16.sp)
                LiveKey(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, tr("المفضلة", "Favorite", "Favori"), onClick = onFavorite)
                if (onClean != null) {
                    val on = remember { com.anes.tv.data.Store(context).cleanPicture }
                    LiveKey(Icons.Default.AutoFixHigh, tr("تنقية الصورة", "Clean picture", "Nettoyer l'image"),
                        if (on) liveAccent else Color.White, onClean)
                }
                LiveKey(Icons.Default.Tune, tr("الإعدادات", "Settings", "Réglages"), onClick = onSettings)
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp)
                .background(Color.Black.copy(.65f), RoundedCornerShape(16.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                epg.now?.let { title ->
                    val times = if (epg.start != null && epg.end != null) "  ${hour(epg.start)} - ${hour(epg.end)}" else ""
                    Text(tr("الآن: ", "Now: ", "Maintenant : ") + title + times, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    LinearProgressIndicator(progress = { epg.progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(4.dp),
                        color = liveAccent, trackColor = Color.White.copy(.25f))
                }
                epg.next?.let { title ->
                    Text(tr("التالي: ", "Next: ", "Ensuite : ") + title + (epg.nextStart?.let { "  ${hour(it)}" } ?: ""),
                        color = Color.White.copy(.7f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RemoteImage(channel.logo, Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)), fallback = Icons.Default.LiveTv)
                    Text((index + 1).toString(), color = liveAccent, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text(channel.name, Modifier.weight(1f), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(tr("سرعة الإنترنت", "Speed", "Débit"), color = Color.White.copy(.7f), fontSize = 10.sp)
                        Text(String.format(Locale.US, "%.1f Mb/s", speed), color = Color.White, fontSize = 14.sp)
                    }
                    TvCard(onToggleList, Modifier.focusRequester(focus)) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(Icons.Default.List, null, Modifier.size(20.dp), liveAccent)
                            Spacer(Modifier.width(8.dp))
                            Text(tr("قائمة القنوات", "Channels", "Chaînes"), color = Color.White, fontSize = 13.sp)
                        }
                    }
                    if (lineupEnabled) {
                        TvCard({ showLineup = !showLineup }, Modifier.border(1.dp, Color(0xFFE50914), RoundedCornerShape(12.dp))) {
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("⚽", fontSize = 17.sp)
                                Spacer(Modifier.width(7.dp))
                                Text(tr("التشكيلة", "Line-up", "Composition"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
            if (showList) {
                val state = rememberLazyListState(index)
                val current = remember { FocusRequester() }
                LaunchedEffect(Unit) { delay(150); runCatching { current.requestFocus() } }
                LazyColumn(Modifier.align(Alignment.CenterStart).width(280.dp).fillMaxHeight()
                    .background(Color.Black.copy(.88f)).padding(8.dp), state = state, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { LiveKey(Icons.Default.Close, tr("إغلاق", "Close", "Fermer"), onClick = onToggleList) }
                    itemsIndexed(channels) { i, ch ->
                        TvCard({ onPick(i) }, Modifier.fillMaxWidth().then(if (i == index) Modifier.focusRequester(current) else Modifier),
                            selected = i == index) {
                            Text("${i + 1}  ${ch.name}", Modifier.padding(12.dp), color = if (i == index) liveAccent else Color.White,
                                fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        if (showLineup && lineupEnabled) {
            LineupPanel(selectedLineup, lineupCandidates, lang, onSelect = { selectedLineup = it }, onClose = { showLineup = false }, modifier = Modifier.align(Alignment.TopEnd).padding(top = 78.dp, end = 18.dp, bottom = 104.dp))
        }
    }
}

@Composable
private fun LineupPanel(match: SimpleMatch?, candidates: List<SimpleMatch>, lang: String, onSelect: (SimpleMatch?) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val ar = lang == "ar"
    Column(
        modifier.widthIn(min = 300.dp, max = 560.dp).fillMaxWidth(.48f)
            .background(Color(0xF20A1018), RoundedCornerShape(16.dp))
            .border(1.5.dp, Color(0xFF263B4A), RoundedCornerShape(16.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(match?.league ?: if (ar) "تشكيلة المباراة" else "Match line-ups", color = Color(0xFF5FE8D0), fontSize = 10.sp, maxLines = 1, modifier = Modifier.weight(1f))
            Text(match?.let { "${it.homeTeam}  •  ${it.awayTeam}" } ?: if (ar) "لا توجد تشكيلة مرتبطة حالياً" else "No linked line-up", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(2f))
            TvCard(onClose, Modifier.size(26.dp), shape = CircleShape) {
                Text("×", color = Color.White, fontSize = 19.sp, modifier = Modifier.align(Alignment.Center))
            }
        }
        if (match == null) {
            Text(if (ar) "اختر المباراة لعرض تشكيلتي الفريقين:" else "Select a match to view both line-ups:", color = Color(0xFFB8C3CC), fontSize = 11.sp)
            if (candidates.isEmpty()) {
                Text(if (ar) "لا توجد بيانات تشكيلات متاحة حالياً." else "No line-up data is currently available.", color = Color(0xFFB8C3CC), fontSize = 10.sp)
            } else {
                candidates.take(8).forEach { candidate ->
                    TvCard({ onSelect(candidate) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${candidate.homeTeam}  -  ${candidate.awayTeam}", color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(candidate.time, color = Color(0xFF5FE8D0), fontSize = 10.sp)
                        }
                    }
                }
            }
        } else {
            TvCard({ onSelect(null) }, Modifier, shape = RoundedCornerShape(8.dp)) {
                Text(if (ar) "اختيار مباراة أخرى" else "Choose another match", color = Color(0xFF5FE8D0), fontSize = 10.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TeamLineup(match.homeTeam, match.homeLogo, match.homeLineup?.formation.orEmpty(), match.homeLineup?.players.orEmpty(), Color(0xFFE50914), Modifier.weight(1f))
                TeamLineup(match.awayTeam, match.awayLogo, match.awayLineup?.formation.orEmpty(), match.awayLineup?.players.orEmpty(), Color(0xFF1266D6), Modifier.weight(1f))
            }
            MiniLineupPitch(match)
        }
    }
}

@Composable
private fun TeamLineup(name: String, logo: String, formation: String, players: List<com.anes.tv.matches.Player>, color: Color, modifier: Modifier) {
    Column(modifier.background(Color(0x66000000), RoundedCornerShape(9.dp)).padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            RemoteImage(logo, Modifier.size(22.dp), fallback = Icons.Default.SportsSoccer)
            Text(name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        Text(formation.ifBlank { "—" }, color = Color(0xFF9DAAB4), fontSize = 10.sp)
        players.take(11).forEach { player ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(17.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
                    Text(player.number.toString(), color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
                Text(player.name, color = Color.White, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
        if (players.isEmpty()) Text("—", color = Color(0xFF9DAAB4), fontSize = 10.sp)
    }
}

@Composable
private fun MiniLineupPitch(match: SimpleMatch) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF176B3A))) {
        Canvas(Modifier.fillMaxSize()) {
            val line = Color(0xFFD7EAD9)
            val stroke = 1.dp.toPx()
            drawRect(line, style = Stroke(stroke))
            drawLine(line, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), stroke)
            drawCircle(line, size.height * .18f, Offset(size.width / 2, size.height / 2), style = Stroke(stroke))
            drawRect(line, Offset(0f, size.height * .2f), androidx.compose.ui.geometry.Size(size.width * .12f, size.height * .6f), style = Stroke(stroke))
            drawRect(line, Offset(size.width * .88f, size.height * .2f), androidx.compose.ui.geometry.Size(size.width * .12f, size.height * .6f), style = Stroke(stroke))
            fun drawPlayers(players: List<com.anes.tv.matches.Player>, left: Boolean, color: Color) {
                players.take(11).forEachIndexed { i, player ->
                    val parts = player.grid.split(":")
                    val row = parts.getOrNull(0)?.toFloatOrNull()?.coerceIn(1f, 5f) ?: (i / 4 + 1f)
                    val col = parts.getOrNull(1)?.toFloatOrNull()?.coerceIn(1f, 5f) ?: (i % 4 + 1f)
                    val x = if (left) (row / 6f) else (1f - row / 6f)
                    val y = col / 6f
                    drawCircle(color, 4.dp.toPx(), Offset(size.width * x, size.height * y))
                }
            }
            drawPlayers(match.homeLineup?.players.orEmpty(), true, Color(0xFFFF5252))
            drawPlayers(match.awayLineup?.players.orEmpty(), false, Color(0xFF62A7FF))
        }
    }
}

@Composable
private fun LiveKey(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    TvCard(onClick, Modifier.size(44.dp), shape = CircleShape) {
        AppIcon(icon, label, Modifier.align(Alignment.Center).size(22.dp), tint)
    }
}
