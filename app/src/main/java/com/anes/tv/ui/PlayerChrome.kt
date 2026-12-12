package com.anes.tv.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VolumeUp

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Format
import com.anes.tv.data.Channel
import com.anes.tv.data.Store
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Everything the player overlay shows. Built by each player screen, which keeps playback itself. */
class ChromeData(
    val lang: String,
    val controlStyle: String,
    val channels: List<Channel>,
    val curIndex: Int,
    val channelName: String,
    val nowTitle: String?,
    val nowStart: Long?,
    val nowEnd: Long?,
    val nextTitle: String?,
    val nextStart: Long?,
    val epgFrac: Float,
    val clock: String,
    val playing: Boolean,
    val live: Boolean,
    val posMs: Long,
    val durMs: Long,
    val shiftPosMs: Long = 0L,
    val shiftWindowMs: Long = 0L,
    val favorite: Boolean,
    val aspectLabel: String,
    val speedLabel: String?,
    val hdrLabel: String?,
    val volume: Float,
    val brightness: Float,
    val showSide: Boolean,
    val notice: String?,
)

/** What the overlay asks the player to do. */
class ChromeActions(
    val onTogglePlay: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onPrev: () -> Unit,
    val onNext: () -> Unit,
    val onPlayIndex: (Int) -> Unit,
    val onFavorite: () -> Unit,
    val onAudio: () -> Unit,
    val onSubtitles: () -> Unit,
    val onAspect: () -> Unit,
    val onUnavailable: () -> Unit,
    val onVolume: (Float) -> Unit,
    val onBrightness: (Float) -> Unit,
    val onSpeed: () -> Unit,
    val onExit: () -> Unit,
    val onSettings: () -> Unit = {},
    val onChannels: () -> Unit = {},
    val onTranslateArabic: () -> Unit = {},
    val onSeekTo: (Float) -> Unit = {},
    val onLiveTranslate: () -> Unit = {},
    val onSubtitleStyle: () -> Unit = {},
)

/** Name of the HDR formats the screen supports, or null if it has no HDR support. */
fun displayHdrLabel(context: Context): String? {
    if (Build.VERSION.SDK_INT < 24) return null
    val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    val caps = dm.getDisplay(Display.DEFAULT_DISPLAY)?.hdrCapabilities ?: return null
    val names = mutableListOf<String>()
    caps.supportedHdrTypes.forEach { t: Int ->
        val label: String? = when {
            t == Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> "Dolby Vision"
            t == Display.HdrCapabilities.HDR_TYPE_HDR10 -> "HDR10"
            t == Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS -> "HDR10+"
            t == Display.HdrCapabilities.HDR_TYPE_HLG -> "HLG"
            else -> null
        }
        if (label != null) names.add(label)
    }
    return if (names.isEmpty()) null else names.joinToString(" • ")
}

/** HDR format of the stream that is playing (ExoPlayer only), or null for SDR. */
fun streamHdrLabel(f: Format?): String? {
    if (f == null) return null
    val codecs = f.codecs.orEmpty()
    if (codecs.startsWith("dvh") || codecs.startsWith("dva")) return "Dolby Vision"
    return when (f.colorInfo?.colorTransfer) {
        C.COLOR_TRANSFER_ST2084 -> "HDR10"
        C.COLOR_TRANSFER_HLG -> "HLG"
        else -> null
    }
}

/** The player overlay. The style decides the layout: glass / classic / minimal / immersive. */
@Composable
fun PlayerChrome(d: ChromeData, a: ChromeActions, visible: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        if (d.controlStyle == "immersive") {
            ImmersiveContent(d, a, visible)
        } else {
            StandardContent(d, a, visible)
        }
        d.notice?.let { msg ->
            Box(Modifier.align(Alignment.Center).panel(d.controlStyle).padding(horizontal = 18.dp, vertical = 10.dp)) {
                ChromeText(msg, 15, bold = true)
            }
        }
    }
}

@Composable
private fun StandardContent(d: ChromeData, a: ChromeActions, visible: Boolean) {
    Row(Modifier.fillMaxSize()) {
        if (d.showSide) ChannelsPanel(d, a, Modifier.fillMaxHeight())
        Column(Modifier.weight(1f).fillMaxHeight()) {
            if (visible) {
                TopBar(d, a, Modifier)
                Spacer(Modifier.weight(1f))
                BottomBar(d, a)
            }
        }
    }
}

/** Layout like the reference screen: round buttons on top, sliders on the sides, big transport in the middle. */
@Composable
private fun ImmersiveContent(d: ChromeData, a: ChromeActions, visible: Boolean) {
    Box(Modifier.fillMaxSize()) {
        if (d.showSide) ChannelsPanel(d, a, Modifier.align(Alignment.CenterStart))
        if (visible) {
            Row(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!d.live) {
                    RoundButton("←") { a.onExit() }
                    Spacer(Modifier.width(16.dp))
                }
                ChromeText(d.channelName, 22, bold = true)
                Spacer(Modifier.weight(1f))
                RoundButton("▭") { a.onUnavailable() }
                Spacer(Modifier.width(12.dp))
                RoundButton("🔒") { a.onUnavailable() }
                Spacer(Modifier.width(12.dp))
                RoundButton("⚙") { a.onSettings() }
            }


            if (!d.live) Row(
                Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BigControl("⏮") { a.onPrev() }
                BigControl(if (d.playing) "❚❚" else "▶") { a.onTogglePlay() }
                BigControl("⏭") { a.onNext() }
            }

            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = responsiveDp(14.dp, 24.dp, 40.dp, 56.dp), vertical = responsiveDp(10.dp, 14.dp, 22.dp, 28.dp)),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ToolItem("☰", pick(d.lang, "قائمة القنوات", "List of Chains", "Liste des chaînes")) { a.onChannels() }
                ToolItem("⛶", d.aspectLabel) { a.onAspect() }
                ToolItem("🔊", pick(d.lang, "الصوت", "Audio", "Audio")) { a.onAudio() }
                ToolItem("CC", pick(d.lang, "الترجمة", "Subtitles", "Sous-titres")) { a.onSubtitles() }
                ToolItem("+CC", pick(d.lang, "ترجمة حية", "Live translate", "Traduction")) { a.onLiveTranslate() }
                ToolItem("⊞", pick(d.lang, "تعدد الشاشات", "Multi-Screen", "Multi-écran")) { a.onUnavailable() }
                ToolItem("Aa", pick(d.lang, "مظهر الترجمة", "Subtitle style", "Style")) { a.onSubtitleStyle() }
            }
        }
    }
}

@Composable
private fun RoundButton(icon: String, onClick: () -> Unit) {
    TvCard(
        onClick,
        Modifier.size(responsiveDp(48.dp, 56.dp, 72.dp, 88.dp)),
        shape = CircleShape,
        background = Color(0xCC6A4BD8),
    ) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Glyph(icon, 15) } }
}

@Composable
private fun BigControl(icon: String, onClick: () -> Unit) {
    TvCard(onClick, Modifier.size(responsiveDp(76.dp, 96.dp, 128.dp, 152.dp)), shape = CircleShape, background = Color(0x55000000)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Glyph(icon, 32)
        }
    }
}

@Composable
private fun ToolItem(icon: String, label: String, onClick: () -> Unit) {
    TvCard(onClick, shape = skinShape(), background = Color(0x33000000)) {
        Column(
        Modifier.padding(horizontal = responsiveDp(10.dp, 16.dp, 22.dp, 28.dp), vertical = responsiveDp(8.dp, 10.dp, 14.dp, 18.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Glyph(icon, 18)
        ChromeText(label, 11)
        }
    }
}

@Composable
private fun TopBar(d: ChromeData, a: ChromeActions, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth().padding(10.dp).panel(d.controlStyle).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!d.live) {
            RoundButton("←") { a.onExit() }
            Spacer(Modifier.width(12.dp))
        }
        Box(
            Modifier.size(responsiveDp(48.dp, 56.dp, 72.dp, 88.dp)).clip(RoundedCornerShape(10.dp)).background(Color.White),
            contentAlignment = Alignment.Center,
        ) { ChromeText(d.channelName.take(3), 12, bold = true, color = Color(0xFF1C2A4A)) }
        Spacer(Modifier.width(12.dp))
        ChromeText(d.channelName, 15, bold = true, max = 1)
    }
}

/** Bottom layer: progress, transport in the middle, tools on both sides. */
@Composable
private fun BottomBar(d: ChromeData, a: ChromeActions) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp).panel(d.controlStyle).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val shift = d.live && d.shiftWindowMs > 5_000L
            if (shift) ChromeText("-" + fmt(d.shiftWindowMs - d.shiftPosMs), 10) else ChromeText(fmt(d.posMs), 10)
            val frac = if (shift) (d.shiftPosMs.toFloat() / d.shiftWindowMs).coerceIn(0f, 1f)
                else if (d.live) 1f else (d.posMs.toFloat() / d.durMs).coerceIn(0f, 1f)
            Box(
                Modifier.weight(1f).height(28.dp)
                    .pointerInput(d.live, shift) {
                        if (!d.live || shift) detectTapGestures { o -> a.onSeekTo((o.x / size.width).coerceIn(0f, 1f)) }
                    }
                    .pointerInput(d.live, shift) {
                        if (!d.live || shift) detectHorizontalDragGestures { change, _ ->
                            a.onSeekTo((change.position.x / size.width).coerceIn(0f, 1f))
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33FFFFFF))) {
                    Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(Accent))
                }
                if (!d.live || shift) Row(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.weight(frac.coerceAtLeast(0.001f)))
                    Box(Modifier.size(16.dp).clip(CircleShape).background(Color.White))
                    Spacer(Modifier.weight((1f - frac).coerceAtLeast(0.001f)))
                }
            }
            if (d.live) LiveBadge() else ChromeText(fmt(d.durMs), 10)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ChromePill("☰") { a.onChannels() }
                ChromePill("⚙") { a.onSettings() }
                ChromePill(if (d.favorite) "★" else "☆") { a.onFavorite() }
            }
            if (!d.live) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                ChromePill("⏮") { a.onPrev() }
                ChromePill(if (d.playing) "❚❚" else "▶", big = true) { a.onTogglePlay() }
                ChromePill("⏭") { a.onNext() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ChromePill("🔊") { a.onAudio() }
                ChromePill("CC") { a.onSubtitles() }
                ChromePill("+CC") { a.onLiveTranslate() }
                ChromePill("⛶") { a.onAspect() }
            }
        }
    }
}

@Composable
private fun MiniEpg(d: ChromeData) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).panel(d.controlStyle)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ChromeText(pick(d.lang, "الآن", "Now", "Maintenant"), 12, color = Muted)
        ChromeText(d.nowTitle ?: "—", 14, bold = true)
        val s = d.nowStart
        val e = d.nowEnd
        if (s != null && e != null) ChromeText("${hm(s)} – ${hm(e)}", 12, color = Muted)
        Box(Modifier.width(160.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33FFFFFF))) {
            Box(Modifier.fillMaxWidth(d.epgFrac).fillMaxHeight().background(Accent))
        }
        Spacer(Modifier.weight(1f))
        ChromeText(pick(d.lang, "التالي", "Next", "Ensuite"), 12, color = Muted)
        ChromeText(d.nextTitle ?: "—", 14)
        d.nextStart?.let { ChromeText(hm(it), 12, color = Muted) }
    }
}

@Composable
private fun ChannelsPanel(d: ChromeData, a: ChromeActions, modifier: Modifier) {
    Column(modifier.padding(responsiveDp(10.dp, 16.dp, 24.dp, 32.dp)).width(responsiveDp(260.dp, 300.dp, 380.dp, 460.dp)).fillMaxHeight(0.85f).panel(d.controlStyle).padding(12.dp)) {
        ChromeText(pick(d.lang, "القنوات", "Channels", "Chaînes"), 14, bold = true)
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(d.channels) { i, ch ->
                TvCard(
                    onClick = { a.onPlayIndex(i) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    selected = i == d.curIndex,
                ) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            ChromeText(ch.name, 12, bold = true)
                            ChromeText(ch.group, 9, color = Muted)
                        }
                        LiveBadge()
                    }
                }
            }
        }
    }
}

@Composable
private fun Sliders(d: ChromeData, a: ChromeActions, modifier: Modifier) {
    Row(
        modifier.padding(16.dp).panel(d.controlStyle).padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        VerticalBar(d.volume, "🔊", a.onVolume)
        VerticalBar(d.brightness, "☀", a.onBrightness)
    }
}

/** Vertical bar; drag up or down to change the value (0..1). */
@Composable
private fun VerticalBar(value: Float, icon: String, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ChromeText(icon, 16)
        Box(
            Modifier.width(18.dp).height(180.dp).clip(RoundedCornerShape(9.dp)).background(Color(0x33FFFFFF))
                .pointerInput(Unit) {
                    detectVerticalDragGestures { change, _ ->
                        onChange(1f - (change.position.y / size.height).coerceIn(0f, 1f))
                    }
                },
        ) {
            Box(
                Modifier.fillMaxWidth().fillMaxHeight(value.coerceIn(0f, 1f)).align(Alignment.BottomCenter)
                    .background(Accent),
            )
        }
        ChromeText("${(value * 100).roundToInt()}", 11, color = Muted)
    }
}

@Composable
private fun ChromePill(label: String, big: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .height(if (big) 56.dp else 40.dp)
            .clip(RoundedCornerShape(if (big) 28.dp else 10.dp))
            .background(if (big) Accent else Color(0x33FFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = if (big) 22.dp else 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Glyph(label, if (big) 18 else 11, bold = big)
    }
}

@Composable
private fun LiveBadge() = Tag("LIVE", Color(0xFFE5484D))

@Composable
private fun Tag(text: String, color: Color = Color(0x66FFFFFF)) {
    Box(Modifier.clip(RoundedCornerShape(4.dp)).background(color).padding(horizontal = 7.dp, vertical = 2.dp)) {
        ChromeText(text, 9, bold = true)
    }
}


private fun glyphVector(t: String): ImageVector? = when (t) {
    "☰" -> Icons.Default.FormatListBulleted
    "⛶" -> Icons.Default.AspectRatio
    "🔊" -> Icons.Default.VolumeUp
    "CC" -> Icons.Default.ClosedCaption
    "+CC" -> Icons.Default.Translate
    "⊞" -> Icons.Default.GridView
    "Aa" -> Icons.Default.TextFields
    "⏮" -> Icons.Default.SkipPrevious
    "⏭" -> Icons.Default.SkipNext
    "▶" -> Icons.Default.PlayArrow
    "❚❚" -> Icons.Default.Pause
    "←" -> Icons.AutoMirrored.Filled.ArrowBack
    "⚙" -> Icons.Default.Settings
    "▭" -> Icons.Default.PictureInPictureAlt
    "🔒" -> Icons.Default.Lock
    "★" -> Icons.Default.Star
    "☆" -> Icons.Default.StarBorder
    else -> null
}

/** Player button symbol: drawn with the current skin's own icon family; plain text when it has no icon. */
@Composable
private fun Glyph(text: String, size: Int, bold: Boolean = true) {
    val v = glyphVector(text)
    if (v == null) { ChromeText(text, size, bold = bold); return }
    val d = responsiveDp((size * 1.4f).dp, (size * 1.6f).dp, (size * 2f).dp, (size * 2.3f).dp)
    SkinIcon(v, null, Modifier.size(d), tint = Color.White)
}

@Composable
private fun ChromeText(text: String, size: Int = 14, bold: Boolean = false, color: Color = Color.White, max: Int = 1) {
    Text(
        text,
        color = color,
        fontSize = responsiveSp(size.sp, (size * 1.12f).sp, (size * 1.35f).sp, (size * 1.55f).sp),
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        maxLines = max,
        overflow = TextOverflow.Ellipsis,
    )
}

private val Muted = Color(0xFFC9C2E6)

private fun pick(lang: String, ar: String, en: String, fr: String): String = when (lang) {
    "ar" -> ar
    "fr" -> fr
    else -> en
}

private fun Modifier.panel(style: String): Modifier = when (style) {
    "classic" -> this.background(Color(0xF015161B), RoundedCornerShape(14.dp))
    "minimal" -> this.background(
        Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))), RoundedCornerShape(14.dp),
    )
    else -> this.background(Color(0x9912101E), RoundedCornerShape(12.dp))
        .border(0.5.dp, Color(0x22FFFFFF), RoundedCornerShape(12.dp))
}

private fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0L)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(Locale.US, h, m, sec) else "%02d:%02d".format(Locale.US, m, sec)
}

private fun hm(sec: Long): String = SimpleDateFormat("HH:mm", Locale.US).format(Date(sec * 1000))

/** Subtitle style presets: text size (sp), text color (RGB), background (ARGB). */
val SUB_SIZES = listOf(24, 36, 48, 64)
val SUB_COLORS = listOf(0xFFFFFF, 0xFFFF00, 0x00FFFF, 0x00FF00)
val SUB_BGS = listOf(0x00000000, 0x80000000.toInt(), 0xC0000000.toInt(), 0xFF000000.toInt())

private fun <T> byLang(lang: String, ar: T, en: T, fr: T): T = when (lang) {
    "ar" -> ar
    "fr" -> fr
    else -> en
}

/** Labels for the menu that edits the subtitle style; each entry applies its value to [store] and calls [onChanged]. */
fun subtitleStyleChoices(store: Store, onChanged: () -> Unit): Pair<Array<String>, List<() -> Unit>> {
    val lang = store.language
    val sizeNames = byLang(lang, listOf("صغير", "متوسط", "كبير", "كبير جداً"), listOf("Small", "Medium", "Large", "X-Large"), listOf("Petit", "Moyen", "Grand", "Très grand"))
    val colorNames = byLang(lang, listOf("أبيض", "أصفر", "سماوي", "أخضر"), listOf("White", "Yellow", "Cyan", "Green"), listOf("Blanc", "Jaune", "Cyan", "Vert"))
    val bgNames = byLang(lang, listOf("بدون", "50%", "75%", "أسود كامل"), listOf("None", "50%", "75%", "Solid"), listOf("Aucun", "50%", "75%", "Opaque"))
    val sizeLabel = byLang(lang, "الحجم", "Size", "Taille")
    val colorLabel = byLang(lang, "اللون", "Color", "Couleur")
    val bgLabel = byLang(lang, "الخلفية", "Background", "Fond")
    val labels = ArrayList<String>()
    val actions = ArrayList<() -> Unit>()
    SUB_SIZES.forEachIndexed { i, v ->
        labels.add("$sizeLabel: ${sizeNames[i]}")
        actions.add { store.subtitleSize = v; onChanged() }
    }
    SUB_COLORS.forEachIndexed { i, v ->
        labels.add("$colorLabel: ${colorNames[i]}")
        actions.add { store.subtitleColor = v; onChanged() }
    }
    SUB_BGS.forEachIndexed { i, v ->
        labels.add("$bgLabel: ${bgNames[i]}")
        actions.add { store.subtitleBg = v; onChanged() }
    }
    return labels.toTypedArray() to actions
}
