package com.anes.tv.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anes.tv.R
import com.anes.tv.data.Store
import com.anes.tv.data.buildHttpClient
import com.anes.tv.features.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

private val page = Color(0xFF0B111C)
private val panel = Color(0xFF141B29)
private val line = Color(0xFF2A3446)
private val red = Color(0xFFFF3B36)

/** Countries listed first in the side bar. */
private val featured = listOf("United Kingdom", "Canada", "United States", "Algeria", "France", "Saudi Arabia", "Germany")

private fun arabicName(country: String): String = arabCountries[country]
    ?: Locale.getISOCountries().firstOrNull { Locale("", it).getDisplayCountry(Locale.ENGLISH).equals(country, true) }
        ?.let { Locale("", it).getDisplayCountry(Locale("ar")) }
    ?: country

private fun flag(country: String): String {
    val code = Locale.getISOCountries().firstOrNull { Locale("", it).getDisplayCountry(Locale.ENGLISH).equals(country, true) }
        ?: return "📻"
    return code.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
}

/** Radio: now playing on the left, the stations of one city as cards beside it. */
@Composable
fun RadioScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val prefs = remember { ctx.getSharedPreferences("radio_prefs", Context.MODE_PRIVATE) }
    val api = remember { RadioGarden(buildHttpClient(store), prefs) }
    val cinema = LocalUiStyle.current == "cinema"
    val pageColor = if (cinema) cinemaBg else page
    val panelColor = if (cinema) cinemaPanel else panel
    val lineColor = if (cinema) cinemaRed.copy(.38f) else line
    val accentColor = if (cinema) cinemaRed else red
    val ar = store.language == "ar"
    fun t(a: String, e: String) = if (ar) a else e

    var places by remember { mutableStateOf<List<RadioPlace>>(emptyList()) }
    var place by remember {
        mutableStateOf(prefs.getString("last_id", null)?.let {
            RadioPlace(it, prefs.getString("last_title", "")!!, prefs.getString("last_country", "")!!, 0, null, null)
        })
    }
    var stations by remember { mutableStateOf<List<RadioStationItem>>(emptyList()) }
    var favs by remember { mutableStateOf(api.favorites()) }
    var filter by remember { mutableStateOf("all") }
    var query by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var browsing by remember { mutableStateOf<String?>(null) }
    var state by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<List<RadioStationItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    BackHandler { onBack() }

    LaunchedEffect(reload) {
        try {
            places = withContext(Dispatchers.IO) { api.places(force = reload > 0) }
        } catch (e: Exception) {
            error = ctx.getString(R.string.radio_failed)
        }
    }
    LaunchedEffect(place, reload) {
        val p = place ?: return@LaunchedEffect
        loading = true
        error = null
        stations = emptyList()
        try {
            stations = withContext(Dispatchers.IO) { api.channels(p.id) }
        } catch (e: Exception) {
            error = ctx.getString(R.string.radio_failed)
        } finally {
            loading = false
        }
    }

    fun open(p: RadioPlace) {
        place = p
        filter = "all"
        query = ""
        prefs.edit().putString("last_id", p.id).putString("last_title", p.title).putString("last_country", p.country).apply()
    }
    /** A country's largest city, used only for the very first visit. */
    fun openCountry(name: String) {
        places.filter { it.country == name }.maxByOrNull { it.size }?.let { open(it) }
    }
    LaunchedEffect(places) { if (place == null && places.isNotEmpty()) openCountry("Algeria") }

    // Three letters or more also search every station in the directory.
    LaunchedEffect(query) {
        found = emptyList()
        if (query.trim().length < 3) return@LaunchedEffect
        delay(500)
        runCatching { withContext(Dispatchers.IO) { api.search(query.trim()) } }.onSuccess { found = it }
    }

    val source = when (filter) {
        "fav" -> favs
        "am" -> stations.filter { Regex("\\bAM\\b", RegexOption.IGNORE_CASE).containsMatchIn(it.title) }
        "fm" -> stations.filter { Regex("\\bFM\\b|\\d{2,3}\\.\\d", RegexOption.IGNORE_CASE).containsMatchIn(it.title) }
        else -> stations
    }
    // A query that names no station here (a country name, say) leaves the list as it is.
    val shown = if (query.isBlank()) source
    else (source.filter { it.title.contains(query.trim(), true) } + found).distinctBy { it.id }.ifEmpty { source }

    val countries = remember(places) {
        places.map { it.country }.distinct().sortedWith(
            compareBy({ featured.indexOf(it).let { i -> if (i < 0) featured.size else i } }, { !arabCountries.containsKey(it) }, { it }),
        )
    }

    if (picking) PlacePicker(places, ar, onClose = { picking = false }) { open(it); picking = false }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val country = place?.country.orEmpty()
        Row(Modifier.fillMaxSize().background(pageColor).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NowPanel(ar, place?.title.orEmpty(), Modifier.weight(.29f).fillMaxHeight())
            Column(Modifier.weight(.49f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RoundButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back), 40, onClick = onBack)
                    Text("🌎 ${flag(country)}", fontSize = 20.sp)
                    Text(
                        "Countries & Stations • راديو العالم", Modifier.weight(1f),
                        color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    RoundButton(Icons.Default.Refresh, t("تحديث", "Refresh"), 36) { reload++ }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip(t("⭐ المفضلة", "⭐ Favorites"), filter == "fav") { filter = "fav"; query = "" }
                    Chip(t("الكل", "All"), filter == "all") { filter = "all"; query = "" }
                    Chip(t("البلدان", "Countries"), false) { picking = true }
                    Chip("AM", filter == "am") { filter = "am" }
                    Chip("FM", filter == "fm") { filter = "fm" }
                    Chip("🔍", query.isNotEmpty()) { searchFocus.requestFocus() }
                }
                Text(
                    "Stations • المحطات  (${place?.title.orEmpty()} / $country) ▾",
                    Modifier.fillMaxWidth().clickable { picking = true }.padding(vertical = 4.dp),
                    color = Color(0xFFC5CEDB), fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                when {
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = accentColor) }
                    error != null && filter != "fav" -> Text(error!!, color = accentColor)
                    shown.isEmpty() -> Text(stringResource(R.string.radio_empty), color = Color(0xFF9AA6B8))
                    else -> StationGrid(shown, favs.map { it.id }.toSet(), place?.title.orEmpty()) { api.toggleFavorite(it); favs = api.favorites() }
                }
            }
            Column(Modifier.weight(.22f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth().focusRequester(searchFocus), singleLine = true, shape = RoundedCornerShape(12.dp),
                    placeholder = { Text(t("بلد أو محطة", "Country or station"), fontSize = 13.sp) },
                    trailingIcon = { Icon(Icons.Default.Search, null) },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = accentColor, unfocusedBorderColor = lineColor),
                )
                val selectedCountry = browsing
                if (selectedCountry == null) {
                    Text("Countries • البلدان", color = Color.White, fontWeight = FontWeight.Bold)
                    val listed = countries.filter { query.isBlank() || it.contains(query.trim(), true) || arabicName(it).contains(query.trim()) }
                        .ifEmpty { countries }
                    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        items(listed, key = { it }) { name ->
                            SideRow(flag(name), name, arabicName(name), name == country) { browsing = name; state = null; query = "" }
                        }
                    }
                } else {
                    val cities = places.filter { it.country == selectedCountry }.sortedBy { it.title }
                    // Titles such as "Windsor ON" carry a state code: list the states first.
                    val states = cities.mapNotNull { stateOf(it.title) }.distinct().sorted()
                    val byState = states.isNotEmpty() && cities.count { stateOf(it.title) != null } * 2 > cities.size
                    val chosen = state
                    Button(
                        onClick = { if (chosen != null) state = null else browsing = null; query = "" },
                        colors = ButtonDefaults.buttonColors(containerColor = if (LocalUiStyle.current == "cinema") cinemaPanel else panel, contentColor = Color.White),
                    ) { Text("← ${flag(selectedCountry)} ${chosen ?: arabicName(selectedCountry)}", maxLines = 1) }
                    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (byState && chosen == null) {
                            val listed = (states + "…").filter { query.isBlank() || it.contains(query.trim(), true) }
                            items(listed, key = { it }) { code ->
                                val count = cities.count { (stateOf(it.title) ?: "…") == code }
                                if (count > 0) SideRow("📍", code, t("$count مدينة", "$count cities"), false) { state = code; query = "" }
                            }
                        } else {
                            val inState = if (chosen == null) cities else cities.filter { (stateOf(it.title) ?: "…") == chosen }
                            items(inState.filter { query.isBlank() || it.title.contains(query.trim(), true) }, key = { it.id }) { p ->
                                SideRow("📍", p.title, t("${p.size} محطة", "${p.size} stations"), p.id == place?.id) { open(p) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun stateOf(title: String): String? = Regex("[ ,]([A-Z]{2,3})$").find(title.trim())?.groupValues?.get(1)

@Composable
private fun SideRow(icon: String, title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val panelColor = if (LocalUiStyle.current == "cinema") cinemaPanel else panel
    Row(
        Modifier.fillMaxWidth().clip(shape).background(if (selected) panelColor else Color.Transparent)
            .border(1.dp, if (selected) (if (LocalUiStyle.current == "cinema") cinemaRed else line) else Color.Transparent, shape)
            .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(icon, fontSize = 22.sp)
        Column {
            Text(title, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = Color(0xFF9AA6B8), fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
private fun StationGrid(list: List<RadioStationItem>, favs: Set<String>, city: String, toggleFavorite: (RadioStationItem) -> Unit) {
    val ctx = LocalContext.current
    val now by RadioPlayer.now.collectAsStateWithLifecycle()
    LazyVerticalGrid(GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(list, key = { it.id }) { s ->
            val active = now?.id == s.id
            val shape = RoundedCornerShape(16.dp)
            Row(
                Modifier.fillMaxWidth().height(84.dp).clip(shape).background(if (active) (if (LocalUiStyle.current == "cinema") Color(0xFF481419) else Color(0xFF3A1D28)) else if (LocalUiStyle.current == "cinema") cinemaPanel else panel)
                    .border(BorderStroke(if (active) 2.dp else 1.dp, if (active) (if (LocalUiStyle.current == "cinema") cinemaRed else red) else if (LocalUiStyle.current == "cinema") cinemaRed.copy(.35f) else line), shape)
                    .clickable {
                        if (!active) Recorder.stop()
                        RadioPlayer.play(ctx, s)
                    }.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Logo(s, 44, CircleShape)
                Column(Modifier.weight(1f)) {
                    Text(s.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(s.subtitle.ifBlank { city }, color = Color(0xFF9AA6B8), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (active) Icon(Icons.Default.GraphicEq, null, Modifier.size(16.dp), tint = Color.White)
                RoundButton(if (s.id in favs) Icons.Default.Star else Icons.Default.StarBorder, "Favorite", 32,
                    tint = if (s.id in favs) Color(0xFFF5B301) else Color(0xFF9AA6B8)) { toggleFavorite(s) }
            }
        }
    }
}

/** The directory has no logos, so each station gets its frequency or initials on its own colour. */
@Composable
private fun Logo(s: RadioStationItem, size: Int, shape: androidx.compose.ui.graphics.Shape) {
    val colors = listOf(Color(0xFF1D6FB8), Color(0xFFC62828), Color(0xFF4E8F2F), Color(0xFF7B3FA0), Color(0xFFD9731A))
    val text = Regex("\\d{2,4}(\\.\\d)?").find(s.title)?.value
        ?: s.title.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.uppercase()
    Box(Modifier.size(size.dp).clip(shape).background(colors[abs(s.id.hashCode() % colors.size)]), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, fontWeight = FontWeight.Black, fontSize = (size * .28f).sp)
    }
}

@Composable
private fun NowPanel(ar: Boolean, city: String, modifier: Modifier) {
    val ctx = LocalContext.current
    val item by RadioPlayer.now.collectAsStateWithLifecycle()
    val playing by RadioPlayer.playing.collectAsStateWithLifecycle()
    var volume by remember { mutableFloatStateOf(RadioPlayer.volume) }
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.clip(shape).background(if (LocalUiStyle.current == "cinema") cinemaPanel else panel).border(1.dp, if (LocalUiStyle.current == "cinema") cinemaRed.copy(.35f) else line, shape).verticalScroll(rememberScrollState()).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val s = item
        if (s == null) {
            Text("📻", fontSize = 56.sp)
            Text(if (ar) "اختر محطة" else "Choose a station", color = Color.White)
            return@Column
        }
        Text(
            if (playing) (if (ar) "● مباشر الآن" else "● LIVE") else (if (ar) "متوقف مؤقتاً" else "Paused"),
            color = if (playing) Color(0xFF45D69A) else Color(0xFFFFC16B), fontSize = 12.sp, modifier = Modifier.align(Alignment.End),
        )
        Box(Modifier.border(3.dp, if (LocalUiStyle.current == "cinema") cinemaRed else red, RoundedCornerShape(20.dp)).padding(5.dp)) { Logo(s, 88, RoundedCornerShape(16.dp)) }
        Text(s.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, textAlign = TextAlign.Center, maxLines = 2)
        Text(s.subtitle.ifBlank { city }, color = Color(0xFF9AA6B8), fontSize = 13.sp, maxLines = 1)
        Wave(playing, Modifier.fillMaxWidth().height(30.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play / pause", 58, background = if (LocalUiStyle.current == "cinema") cinemaRed else red) {
                RadioPlayer.togglePlayback()
            }
            RoundButton(if (Recorder.recording) Icons.Default.Stop else Icons.Default.FiberManualRecord, "Record", 48, tint = if (LocalUiStyle.current == "cinema") cinemaRed else red, background = if (LocalUiStyle.current == "cinema") cinemaBg else page) {
                Recorder.toggle(ctx, RadioGarden.streamUrl(s.id), s.title, "Mozilla/5.0 (Linux; Android 13)", canTap = false, arabic = ar, audio = true)
            }
            RoundButton(Icons.Default.Stop, stringResource(R.string.radio_stop), 48, background = if (LocalUiStyle.current == "cinema") cinemaBg else page) {
                Recorder.stop()
                RadioPlayer.stop()
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.VolumeUp, "Volume", tint = Color.White)
            Slider(
                volume, { volume = it; RadioPlayer.volume = it }, Modifier.weight(1f).padding(start = 8.dp),
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = if (LocalUiStyle.current == "cinema") cinemaRed.copy(.25f) else line),
            )
        }
    }
}

@Composable
private fun Wave(playing: Boolean, modifier: Modifier) {
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        0f, 6.2832f, infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart), label = "phase",
    )
    val waveAccent = if (LocalUiStyle.current == "cinema") cinemaRed else red
    Canvas(modifier) {
        val bars = 40
        val step = size.width / bars
        for (i in 0 until bars) {
            val h = size.height * if (playing) .2f + .75f * abs(sin(i * .7f + phase) * sin(i * .23f)) else .15f
            val x = step * (i + .5f)
            drawLine(if (i == bars / 2) waveAccent else Color(0xFF66758C), Offset(x, (size.height - h) / 2), Offset(x, (size.height + h) / 2),
                strokeWidth = step * .4f, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun PlacePicker(places: List<RadioPlace>, ar: Boolean, onClose: () -> Unit, onPick: (RadioPlace) -> Unit) {
    var country by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val countries = remember(places) {
        places.map { it.country }.distinct().sortedWith(compareBy({ !arabCountries.containsKey(it) }, { it }))
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (country == null) (if (ar) "اختر البلد" else "Choose country") else (if (ar) "اختر المدينة" else "Choose city")) },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text(if (ar) "بحث" else "Search") })
                if (places.isEmpty()) CircularProgressIndicator()
                LazyColumn(Modifier.height(220.dp)) {
                    val c = country
                    if (c == null) items(countries.filter { query.isBlank() || it.contains(query, true) || arabCountries[it]?.contains(query) == true }) { name ->
                        TextButton(onClick = { country = name; query = "" }) {
                            Text("${flag(name)} ${if (ar) arabCountries[name] ?: name else name}")
                        }
                    } else items(places.filter { it.country == c && (query.isBlank() || it.title.contains(query, true)) }, key = { it.id }) { p ->
                        TextButton(onClick = { onPick(p) }) { Text("${p.title} (${p.size})") }
                    }
                }
            }
        },
        confirmButton = { if (country != null) TextButton(onClick = { country = null; query = "" }) { Text(if (ar) "البلدان" else "Countries") } },
        dismissButton = { TextButton(onClick = onClose) { Text(if (ar) "إغلاق" else "Close") } },
    )
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = if (selected) (if (LocalUiStyle.current == "cinema") cinemaRed else red) else if (LocalUiStyle.current == "cinema") cinemaPanel else panel, contentColor = Color.White),
    ) { Text(label, maxLines = 1) }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, size: Int, tint: Color = Color.White, background: Color = Color.Transparent, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(size.dp).clip(CircleShape).background(background)) {
        Icon(icon, label, Modifier.size((size * .55f).dp), tint = tint)
    }
}
