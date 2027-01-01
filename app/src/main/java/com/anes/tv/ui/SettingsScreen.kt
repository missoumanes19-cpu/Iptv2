package com.anes.tv.ui

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusable
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.focus.FocusDirection
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anes.tv.MainViewModel
import com.anes.tv.R
import com.anes.tv.data.DEFAULT_UA
import com.anes.tv.data.Kind
import com.anes.tv.data.ProfileType
import com.anes.tv.features.PlayerDiagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val PageBg = Color(0xFF0B0C0F)
private val CardBg = Color(0xFF121316)
private val Stroke = Color(0xFF2A2D33)
private val ChipBg = Color(0xFF17181C)
private val ChipSel = Color(0xFF3A465A)
private val HeaderFrom = Color(0xFF0A0F18)
private val HeaderTo = Color(0xFF10233F)
private val IconBlue = Color(0xFF4C8DFF)
private val Muted = Color(0xFF9AA3B2)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun SettingCard(title: String, icon: ImageVector, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surface).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)) {
        Row(
            Modifier.fillMaxWidth().background(Brush.horizontalGradient(LocalPalette.current.homeGrad)).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val box = RoundedCornerShape(14.dp)
            Box(
                Modifier.size(46.dp).clip(box).background(MaterialTheme.colorScheme.surfaceVariant).border(1.dp, MaterialTheme.colorScheme.outlineVariant, box),
                contentAlignment = Alignment.Center,
            ) { AppIcon(icon, null, tint = Accent, modifier = Modifier.size(24.dp)) }
            Spacer(Modifier.width(14.dp))
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun Label(text: String) = Text(text, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun ScaleSlider(label: String, value: Float, onChange: (Float) -> Unit, onDone: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Column(
        Modifier.fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .border(2.dp, if (focused) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(12.dp))
            .onKeyEvent {
                val side = it.key == Key.DirectionLeft || it.key == Key.DirectionRight
                if (side && it.type == KeyEventType.KeyDown) {
                    // The slider is mirrored in Arabic, so the arrows follow what is on screen.
                    val up = (it.key == Key.DirectionRight) != rtl
                    onChange((Math.round((value + if (up) .05f else -.05f) * 20f) / 20f).coerceIn(UiScale.MIN, UiScale.MAX))
                    onDone()
                }
                side
            }
            .focusable()
            .padding(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), fontSize = 15.sp)
            Text("${(value * 100).roundToInt()}%", fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value,
            onValueChange = { onChange(Math.round(it * 20f) / 20f) },
            modifier = Modifier.focusProperties { canFocus = false },
            valueRange = UiScale.MIN..UiScale.MAX,
            steps = 13,
            onValueChangeFinished = onDone,
        )
    }
}

/** A miniature of the app (posters and channel rows) drawn with the chosen sizes before they are applied. */
@Composable
private fun ScalePreview(text: Float, icons: Float, boxes: Float, titles: List<String>, channel: String) {
    val d = LocalDensity.current
    // Sample cards must never take the remote's focus.
    val noFocus = Modifier.focusProperties { canFocus = false }
    val art = listOf(
        listOf(Color(0xFF8E2DE2), Color(0xFF4A00E0)),
        listOf(Color(0xFFF2994A), Color(0xFF9B2C2C)),
        listOf(Color(0xFF11998E), Color(0xFF0F3443)),
    )
    CompositionLocalProvider(
        // Keep the system font size and swap only the app's text factor for the draft one.
        LocalDensity provides Density(d.density, d.fontScale / UiScale.text * text),
        LocalIconScaleOverride provides icons,
        LocalBoxScaleOverride provides boxes,
    ) {
        Column(
            Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.background, RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                titles.forEachIndexed { i, title ->
                    TvCard(onClick = {}, modifier = noFocus.width(110.dp)) {
                        Column {
                            Box(
                                Modifier.fillMaxWidth().height(140.dp).background(Brush.verticalGradient(art[i % art.size])),
                                contentAlignment = Alignment.Center,
                            ) { AppIcon(Icons.Default.Movie, null, Modifier.size(44.dp), tint = Color.White) }
                            Text(title, Modifier.padding(8.dp), fontSize = 14.sp, maxLines = 1)
                        }
                    }
                }
            }
            repeat(2) { i ->
                TvCard(onClick = {}, modifier = noFocus.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(Icons.Default.LiveTv, null, Modifier.size(32.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("$channel ${i + 1}", fontSize = 16.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    TvCard(onClick, Modifier.border(1.dp, Stroke, shape), shape = shape, background = if (selected) ChipSel else ChipBg) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            if (selected) {
                Spacer(Modifier.width(8.dp))
                AppIcon(Icons.Default.Check, null, Modifier.size(18.dp), tint = Color.White)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Chips(options: List<Pair<T, String>>, current: T, onPick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) -> Chip(label, value == current) { onPick(value) } }
    }
}

@Composable
private fun SecretField(label: String, initial: String, onChange: (String) -> Unit) {
    var value by remember { mutableStateOf(initial) }
    OutlinedTextField(
        value = value,
        onValueChange = { value = it; onChange(it) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth().dpadExit(),
    )
}

@Composable
private fun ToggleRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    TvCard({ onChange(!checked) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), background = Color.Transparent) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = checked, onCheckedChange = null)
        }
    }
}

/** Lets the remote leave a text field with up and down. */
@Composable
private fun Modifier.dpadExit(): Modifier {
    val focus = LocalFocusManager.current
    return onPreviewKeyEvent {
        val vertical = it.key == Key.DirectionUp || it.key == Key.DirectionDown
        if (vertical && it.type == KeyEventType.KeyDown) {
            focus.moveFocus(if (it.key == Key.DirectionUp) FocusDirection.Up else FocusDirection.Down)
        }
        vertical
    }
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, onClick: () -> Unit) {
    TvCard(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), background = Color.Transparent) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(icon, null, tint = Accent, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(14.dp))
            Text(title, Modifier.weight(1f), fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
            AppIcon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaletteGrid(selectedId: String, ar: Boolean, onPick: (String) -> Unit) {
    // Same order as the reference design (right-to-left, 4 per row).
    val order = listOf("gold", "red", "cyber", "midnight", "emerald", "light", "glass", "orange", "royal", "slate", "blue", "green", "purple", "teal", "sky", "indigo", "pink", "lime")
    val items = order.map { paletteById(it) }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { p ->
            val on = p.id == selectedId
            TvCard({ onPick(p.id) }, Modifier.size(42.dp), shape = CircleShape, background = Color.Transparent) {
                Box(
                    Modifier.align(Alignment.Center).size(32.dp).clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(p.accent2, p.accent))),
                    contentAlignment = Alignment.Center,
                ) { if (on) AppIcon(Icons.Default.Check, if (ar) p.labelAr else p.labelEn, tint = Color.White, modifier = Modifier.size(20.dp)) }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit, onFeatures: () -> Unit) {
    // A large system font size made the settings text oversized on TV; keep the designed size.
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
        SettingsScreenContent(vm, onBack, onFeatures)
    }
}

@Composable
private fun SettingsScreenContent(vm: MainViewModel, onBack: () -> Unit, onFeatures: () -> Unit) {
    val store = vm.repo.store
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var lang by remember { mutableStateOf(store.language) }
    var weak by remember { mutableStateOf(store.weakDevice) }
    var adaptive by remember { mutableStateOf(store.adaptiveCache) }
    var autoUpdate by remember { mutableStateOf(store.autoUpdate) }
    var translate by remember { mutableStateOf(store.translateLang) }
    var subSize by remember { mutableStateOf(store.subtitleSize) }
    var subColor by remember { mutableStateOf(store.subtitleColor) }
    var subBg by remember { mutableStateOf(store.subtitleBg) }
    var translateEmail by remember { mutableStateOf(store.translateEmail) }
    var engine by remember { mutableStateOf(store.playerEngine) }
    var decode by remember { mutableStateOf(store.decodeMode) }
    var aspect by remember { mutableStateOf(store.aspect) }
    var controlStyle by remember { mutableStateOf(store.controlStyle) }
    var cacheMb by remember { mutableStateOf(store.cacheMb) }
    var pre by remember { mutableStateOf(store.prebufferSeconds) }
    var live by remember { mutableStateOf(store.liveFormat) }
    var ua by remember { mutableStateOf(store.userAgent) }
    var diag by remember { mutableStateOf<String?>(null) }
    var selectedSection by remember { mutableStateOf("general") }
    val paletteId by vm.palette.collectAsStateWithLifecycle()
    var customAccent by remember(paletteId) { mutableStateOf(paletteId.split('_').getOrNull(1) ?: "8B5CF6") }
    var customBackground by remember(paletteId) { mutableStateOf(paletteId.split('_').getOrNull(2) ?: "10131A") }
    val uiStyle by vm.uiStyle.collectAsStateWithLifecycle()

    val ar = lang == "ar"
    fun t(a: String, e: String) = if (ar) a else e

    val version = remember {
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty() } catch (e: Exception) { "" }
    }

    // ---------------------------------------------------------------- cards
    val languageCard: @Composable () -> Unit = {
        SettingCard(t("اللغة", "Language"), Icons.Default.Language) {
            Chips(listOf("ar" to "العربية", "en" to "English", "fr" to "Français"), lang) {
                if (it != lang) {
                    lang = it
                    store.language = it
                    ctx.findActivity()?.recreate()
                }
            }
        }
    }
    val styleCard: @Composable () -> Unit = {
        SettingCard(t("شكل الواجهات", "Interface style"), Icons.Default.Tune) {
            Label(when (uiStyle) {
                "premium" -> t("بريميوم: تصميم فاخر داكن بلمسات ذهبية", "Premium: dark luxury design with gold accents")
                "cinema" -> t("Cinema Vision: تصميم سينمائي أسود وأحمر ببطاقات وملصقات كبيرة", "Cinema Vision: cinematic black and red layout with larger cards and posters")
                "guide" -> t("دليل القنوات: شريط جانبي وقائمة مع معاينة حية", "Channel guide: side rail and list with live preview")
                else -> t("يؤثر في شكل البطاقات والقوائم في التطبيق", "Changes card and list styling throughout the app")
            })
            Chips(
                listOf(
                    "guide" to t("دليل القنوات", "Channel guide"),
                    "cinema" to t("سينمائي", "Cinema Vision"),
                    "premium" to t("بريميوم", "Premium"),
                    "horizon" to t("أفق الأفقي", "Horizon Horizontal"),
                    "classic" to t("كلاسيكي", "Classic"),
                ), uiStyle,
            ) { vm.setUiStyle(it); controlStyle = store.controlStyle }
            var silver by remember { mutableStateOf(store.silverLive) }
            ToggleRow(pick(store.language, "القنوات الفضية", "Silver channels", "Chaînes argentées"),
                pick(store.language, "لشاشة البث المباشر فقط", "Live TV screen only", "Télévision en direct uniquement"), silver) {
                store.silverLive = it
                silver = it
            }
            Label(t("الألوان (للشكلين الكلاسيكي والأفقي)", "Colors (Classic and Horizon styles)"))
            PaletteGrid(paletteId, ar) { vm.setPalette(it) }
            androidx.compose.material3.HorizontalDivider(color = Stroke)
            Label(t("أنشئ ألوانك الخاصة", "Create your own colors"))
            OutlinedTextField(
                value = customAccent,
                onValueChange = { customAccent = it.filter { c -> c.isDigit() || c.lowercaseChar() in 'a'..'f' }.take(6).uppercase() },
                label = { Text(t("اللون الرئيسي HEX", "Accent color HEX")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().dpadExit(),
            )
            OutlinedTextField(
                value = customBackground,
                onValueChange = { customBackground = it.filter { c -> c.isDigit() || c.lowercaseChar() in 'a'..'f' }.take(6).uppercase() },
                label = { Text(t("لون الخلفية HEX", "Background color HEX")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().dpadExit(),
            )
            Chip(t("تطبيق وحفظ الثيم", "Apply and save theme"), false) {
                if (customAccent.length == 6 && customBackground.length == 6) {
                    vm.setPalette(customPaletteId(customAccent, customBackground))
                } else vm.message.value = t("أدخل 6 رموز HEX لكل لون", "Enter 6 HEX digits for each color")
            }
        }
    }
    val defaultPlayerCard: @Composable () -> Unit = {
        SettingCard(t("المشغّل الافتراضي", "Default player"), Icons.Default.SmartDisplay) {
            Chips(listOf("EXO" to "ExoPlayer", "VLC" to "VLC"), engine) { engine = it; store.playerEngine = it }
        }
    }
    val playerCard: @Composable () -> Unit = {
        SettingCard(t("المشغّل", "Player"), Icons.Default.Tune) {
            Label(t("هذه الخيارات تخص المشغّل الداخلي فقط", "These options apply to the built-in player only"))
            Label(t("وضع فك التشفير", "Decoding mode"))
            Chips(
                listOf("auto" to t("تلقائي", "Auto"), "hardware" to t("عتاد (Hardware)", "Hardware"), "software" to t("برمجي (Software)", "Software")),
                decode,
            ) { decode = it; store.decodeMode = it }
            Label(t("نسبة العرض الافتراضية", "Default aspect ratio"))
            Chips(
                listOf(
                    "contain" to t("احتواء", "Fit"), "cover" to t("ملء الشاشة", "Fill screen"), "stretch" to t("تمديد", "Stretch"),
                    "original" to t("الحجم الأصلي", "Original"), "16_9" to "16:9", "4_3" to "4:3",
                ),
                aspect,
            ) { aspect = it; store.aspect = it }
            var matchRate by remember { mutableStateOf(store.autoFrameRate) }
            ToggleRow(t("مطابقة معدل الإطارات", "Match frame rate"),
                t("قد تسودّ الشاشة لحظة عند التبديل", "The screen may go black briefly while switching"), matchRate) {
                store.autoFrameRate = it
                matchRate = it
            }
            var clean by remember { mutableStateOf(store.cleanPicture) }
            ToggleRow(t("تنقية الصورة", "Clean picture"),
                t("تخفيف التشويش والمربعات دون تغيير الألوان", "Softens noise and blocks without changing colors"), clean) {
                store.cleanPicture = it
                clean = it
            }
            var picture by remember { mutableStateOf(store.pictureMode) }
            Label(t("تحسين الصورة (أوقفه لمحتوى HDR)", "Picture enhancement (turn off for HDR)"))
            Chips(listOf("off" to t("إيقاف", "Off"), "vivid" to t("حيوي", "Vivid"), "cinema" to t("سينمائي", "Cinema")), picture) {
                picture = it
                store.pictureMode = it
            }
            Label(t("نمط لوحة التحكم", "Control panel style"))
            Chips(
                listOf("guide" to t("دليل القنوات", "Guide"), "premium" to t("بريميوم", "Premium"), "orbit" to t("أفق", "Horizon"), "glass" to t("زجاجي", "Glass"), "classic" to t("كلاسيكي", "Classic"), "minimal" to t("بسيط", "Minimal"), "immersive" to t("غامر", "Immersive")),
                controlStyle,
            ) { controlStyle = it; store.controlStyle = it }
            Label(t("حجم الذاكرة المؤقتة", "Cache size"))
            Chips(listOf(32, 64, 128, 256).map { it to "$it MB" }, cacheMb) { cacheMb = it; store.cacheMb = it }
            Label(t("التخزين المؤقت قبل التشغيل", "Buffer before playback"))
            Chips(listOf(0, 5, 10, 20, 30).map { it to if (it == 0) t("إيقاف", "Off") else "$it s" }, pre) {
                pre = it; store.prebufferSeconds = it
            }
            Label(t("صيغة البث المباشر", "Live stream format"))
            Chips(listOf("auto" to t("تلقائي", "Auto"), "ts" to "TS", "m3u8" to "M3U8 (HLS)"), live) {
                if (it != live) {
                    live = it
                    store.liveFormat = it
                    vm.invalidate(Kind.LIVE)
                }
            }
        }
    }
    val performanceCard: @Composable () -> Unit = {
        SettingCard(t("الأداء", "Performance"), Icons.Default.Speed) {
            ToggleRow(
                t("وضع الأجهزة الضعيفة", "Low-end device mode"),
                t("يقلّل الذاكرة والتخزين المؤقت ويسرّع الواجهة", "Reduces memory and cache, speeds up the UI"),
                weak,
            ) { weak = it; store.weakDevice = it }
            ToggleRow(t("تكييف الذاكرة المؤقتة تلقائياً", "Adapt cache automatically"), null, adaptive) {
                adaptive = it; store.adaptiveCache = it
            }
        }
    }
    val sizeCard: @Composable () -> Unit = {
        SettingCard(t("حجم الواجهة", "Interface size"), Icons.Default.FormatSize) {
            var textDraft by remember { mutableStateOf(UiScale.text) }
            var iconDraft by remember { mutableStateOf(UiScale.icons) }
            var boxDraft by remember { mutableStateOf(UiScale.boxes) }
            Label(t("بالريموت: اختر الشريط ثم اضغط يمين أو يسار.", "Remote: select a slider, then press left or right."))
            ScalePreview(
                textDraft, iconDraft, boxDraft,
                listOf(t("فيلم", "Movie"), t("مسلسل", "Series"), t("وثائقي", "Documentary")),
                t("قناة", "Channel"),
            )
            ScaleSlider(t("النص", "Text"), textDraft, { textDraft = it }) { UiScale.setText(textDraft, store) }
            ScaleSlider(t("الصور والأيقونات", "Images and icons"), iconDraft, { iconDraft = it }) { UiScale.setIcons(iconDraft, store) }
            ScaleSlider(t("المربعات والبطاقات", "Boxes and cards"), boxDraft, { boxDraft = it }) { UiScale.setBoxes(boxDraft, store) }
            Chip(t("إعادة الضبط إلى الافتراضي", "Reset to defaults"), false) {
                UiScale.reset(store)
                textDraft = UiScale.DEFAULT_TEXT; iconDraft = UiScale.DEFAULT_ICON; boxDraft = UiScale.DEFAULT_BOX
            }
        }
    }
    val translateCard: @Composable () -> Unit = {
        SettingCard(t("ترجمة التنزيلات التلقائية", "Automatic subtitle translation"), Icons.Default.Translate) {
            Label(t("لغة الترجمة", "Translation language"))
            Chips(
                listOf(
                    "ar" to "العربية", "en" to "English", "fr" to "Français", "de" to "Deutsch", "tr" to "Türkçe",
                    "es" to "Español", "pt" to "Português", "fa" to "فارسی", "ru" to "Русский", "it" to "Italiano",
                ),
                translate,
            ) { translate = it; store.translateLang = it }
            Label(t("حجم الترجمة", "Subtitle size"))
            Chips(
                listOf(24 to t("صغير", "Small"), 36 to t("متوسط", "Medium"), 48 to t("كبير", "Large"), 64 to t("كبير جداً", "X-Large")),
                subSize,
            ) { subSize = it; store.subtitleSize = it }
            Label(t("لون الكتابة", "Text color"))
            Chips(
                listOf(0xFFFFFF to t("أبيض", "White"), 0xFFFF00 to t("أصفر", "Yellow"), 0x00FFFF to t("سماوي", "Cyan"), 0x00FF00 to t("أخضر", "Green")),
                subColor,
            ) { subColor = it; store.subtitleColor = it }
            Label(t("لون خلفية الكتابة", "Background color"))
            Chips(
                listOf(0x00000000 to t("بدون", "None"), 0x80000000.toInt() to "50%", 0xC0000000.toInt() to "75%", 0xFF000000.toInt() to t("أسود كامل", "Solid")),
                subBg,
            ) { subBg = it; store.subtitleBg = it }
            OutlinedTextField(
                value = translateEmail,
                onValueChange = { translateEmail = it; store.translateEmail = it },
                singleLine = true,
                label = { Text(t("بريدك الإلكتروني (لحصة ترجمة أكبر)", "Your e-mail (larger translation quota)")) },
                modifier = Modifier.fillMaxWidth().dpadExit(),
            )
        }
    }
    val lineupKeysCard: @Composable () -> Unit = {
        SettingCard(t("مصادر التشكيلة (اختياري)", "Line-up sources (optional)"), Icons.Default.Info) {
            Label(t("ESPN يعمل دون مفتاح. المفاتيح تبقى على هذا الجهاز.", "ESPN needs no key. Keys stay on this device."))
            SecretField("API-Football", store.apiFootballKey) { store.apiFootballKey = it }
            SecretField("SportAPI", store.sportApiKey) { store.sportApiKey = it }
            SecretField("football-data.org", store.footballDataKey) { store.footballDataKey = it }
        }
    }
    val generalCard: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        languageCard()
        lineupKeysCard()
        SettingCard(t("عام", "General"), Icons.Default.Settings) {
            ToggleRow(t("التحديث التلقائي من السيرفر", "Auto-update from server"), null, autoUpdate) {
                autoUpdate = it; store.autoUpdate = it
            }
            LinkRow(Icons.Default.Lock, t("الرقابة الأبوية", "Parental controls"), onFeatures)
            LinkRow(Icons.Default.VisibilityOff, t("إخفاء تصنيفات", "Hide categories")) {
                vm.message.value = t("هذه الميزة غير متاحة بعد", "This feature is not available yet")
            }
            LinkRow(Icons.Default.Speed, t("تشخيص الاتصال", "Connection diagnostics")) {
                val p = vm.active.value
                if (p == null) {
                    diag = t("لا يوجد سيرفر نشط", "No active server")
                } else {
                    diag = t("جارٍ الفحص...", "Checking...")
                    scope.launch {
                        val target = if (p.type == ProfileType.XTREAM) p.host else p.url
                        diag = withContext(Dispatchers.IO) {
                            val d = PlayerDiagnostics().diagnose(target)
                            t("الإنترنت: ", "Internet: ") + (if (d.internet) "✓" else "✗") +
                                "\n" + t("السيرفر: ", "Server: ") + (when (d.hostReachable) { true -> "✓"; false -> "✗"; null -> "?" }) +
                                "\n" + d.suggestion
                        }
                    }
                }
            }
            LinkRow(Icons.Default.DeleteSweep, t("مسح الذاكرة المؤقتة", "Clear cache")) { vm.clearCache() }
            OutlinedTextField(
                value = ua,
                onValueChange = { ua = it; store.userAgent = it.trim().ifEmpty { DEFAULT_UA } },
                label = { Text(stringResourceUa()) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().dpadExit(),
            )
        }
        }
    }
    val aboutCard: @Composable () -> Unit = {
        SettingCard(t("حول التطبيق", "About"), Icons.Default.Info) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(Icons.Default.SmartDisplay, null, tint = Accent, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("ANES TV", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurface)
                    Text("v$version", fontSize = 15.sp, color = Muted)
                }
            }
        }
    }

    // ---------------------------------------------------------------- page: two-pane settings navigation
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenHeader(t("الإعدادات", "Settings"), onBack)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 520.dp
            val entries = listOf(
                Triple("general", t("إعدادات عامة", "General"), Icons.Default.Settings),
                Triple("layout", t("شكل الواجهات", "Interface style"), Icons.Default.Tune),
                Triple("default", t("المشغّل الافتراضي", "Default player"), Icons.Default.SmartDisplay),
                Triple("player", t("إعدادات المشغّل", "Player settings"), Icons.Default.Tune),
                Triple("performance", t("الأداء", "Performance"), Icons.Default.Speed),
                Triple("subtitles", t("الترجمة", "Subtitles"), Icons.Default.Subtitles),
                Triple("size", t("حجم الواجهة", "Interface size"), Icons.Default.FormatSize),
                Triple("about", t("حول التطبيق", "About"), Icons.Default.Info),
            )
            val selectedContent: @Composable () -> Unit = when (selectedSection) {
                "layout" -> styleCard
                "default" -> defaultPlayerCard
                "player" -> playerCard
                "performance" -> performanceCard
                "subtitles" -> translateCard
                "size" -> sizeCard
                "about" -> aboutCard
                else -> generalCard
            }
            if (uiStyle != "classic") {
                Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(entries.size) { i ->
                            val (key, label, icon) = entries[i]
                            HorizonTab(label, key == selectedSection, icon) { selectedSection = key }
                        }
                    }
                    androidx.compose.runtime.key(selectedSection) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 14.dp)) { selectedContent() }
                    }
                }
                return@BoxWithConstraints
            }
            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(
                    Modifier.width(if (wide) 210.dp else 126.dp).fillMaxHeight()
                        .clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, Stroke, RoundedCornerShape(20.dp)).padding(8.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(R.drawable.logo), null, Modifier.size(if (wide) 38.dp else 28.dp))
                        if (wide) {
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("ANES TV", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("${t("الإعدادات", "Settings")} · v$version", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, maxLines = 1)
                            }
                        }
                    }
                    entries.forEach { (key, label, icon) ->
                        val selected = selectedSection == key
                        TvCard(
                            onClick = { selectedSection = key },
                            modifier = Modifier.fillMaxWidth().height(if (wide) 40.dp else 42.dp),
                            shape = RoundedCornerShape(12.dp),
                            background = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent,
                        ) {
                            Row(Modifier.fillMaxSize().padding(horizontal = if (wide) 10.dp else 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                AppIcon(icon, null, tint = if (selected) MaterialTheme.colorScheme.primary else Muted, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(7.dp))
                                Text(label, Modifier.weight(1f), color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = if (wide) 14.sp else 11.sp, maxLines = 2,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surface).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                        .verticalScroll(rememberScrollState()).padding(if (wide) 16.dp else 9.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    selectedContent()
                }
            }
        }
    }

    diag?.let { msg ->
        AlertDialog(
            onDismissRequest = { diag = null },
            title = { Text(t("تشخيص الاتصال", "Connection diagnostics")) },
            text = { Text(msg) },
            confirmButton = { TextButton({ diag = null }) { Text(t("إغلاق", "Close")) } },
        )
    }
}

@Composable
private fun stringResourceUa(): String = androidx.compose.ui.res.stringResource(R.string.settings_user_agent)

@Composable
private fun Banner(version: String) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.fillMaxWidth().height(120.dp).clip(shape)
            .background(Brush.horizontalGradient(if (LocalUiStyle.current == "cinema") listOf(cinemaBg, Color(0xFF351014)) else listOf(Color(0xFF0B1424), HeaderTo)))
            .border(1.dp, Stroke, shape).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.logo), null, Modifier.size(80.dp).clip(RoundedCornerShape(18.dp)))
        Spacer(Modifier.width(16.dp))
        Column {
            Text("ANES TV", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
            if (LocalUiStyle.current == "cinema") Text("CINEMA VISION", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = cinemaRed, letterSpacing = 2.sp)
            Text("v$version", fontSize = 16.sp, color = Muted)
        }
    }
}
