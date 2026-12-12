package com.anes.tv.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anes.tv.MainViewModel
import com.anes.tv.R
import com.anes.tv.data.Channel
import com.anes.tv.data.Kind
import com.anes.tv.data.ProfileType
import com.anes.tv.features.DownloadQueue
import android.widget.Toast
import kotlinx.coroutines.delay

/**
 * Port of the Flutter "classic" UI (IBO-Player style): a gradient main menu of tiles,
 * then a three-pane browser (categories | channels | preview).
 */
enum class HomeSection { MENU, LIVE, MOVIES, SERIES }

private const val CAT_ALL = "__all"
private const val CAT_FAV = "__fav"
private const val CAT_RECENT = "__recent"

private val PanelBg = Color(0x33FFFFFF)
private val PanelOn = Color(0x66FFFFFF)
private val CatOn = Color(0x55FFFFFF)
private val Divider = Color(0x3DFFFFFF)

private fun HomeSection.kind(): Kind? = when (this) {
    HomeSection.LIVE -> Kind.LIVE
    HomeSection.MOVIES -> Kind.VOD
    HomeSection.SERIES -> Kind.SERIES
    HomeSection.MENU -> null
}

private fun Channel.homeSection(): HomeSection = when {
    kind == Kind.LIVE -> HomeSection.LIVE
    kind == Kind.SERIES || url.contains("/series/") -> HomeSection.SERIES
    else -> HomeSection.MOVIES
}

@Composable
fun HomeScreen(
    vm: MainViewModel,
    onServers: () -> Unit,
    onSettings: () -> Unit,
    onExit: () -> Unit,
    onOpenSeries: (Channel) -> Unit,
    onPlay: (List<Channel>, Int) -> Unit,
    onSearch: () -> Unit = {},
    onDownloads: () -> Unit = {},
    onDiagnostics: () -> Unit = {},
    onFfmpeg: () -> Unit = {},
    onRadio: () -> Unit = {},
) {
    var section by rememberSaveable { mutableStateOf(HomeSection.MENU) }
    var category by rememberSaveable { mutableStateOf(CAT_ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    val active by vm.active.collectAsStateWithLifecycle()
    val fallbackPalette by vm.palette.collectAsStateWithLifecycle()
    val fallbackStyle by vm.uiStyle.collectAsStateWithLifecycle()
    val designKey = when (section) { HomeSection.MENU -> "home"; HomeSection.MOVIES -> "movies"; HomeSection.SERIES -> "series"; HomeSection.LIVE -> "live" }

    BackHandler(enabled = section != HomeSection.MENU) { section = HomeSection.MENU }

    LaunchedEffect(section, active) { section.kind()?.let { vm.load(it) } }

    val go: (HomeSection, String) -> Unit = { s, c ->
        section = s
        category = c
        query = ""
    }

    IndependentDesign(designKey, fallbackPalette, fallbackStyle) {
    val palette = LocalPalette.current
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(palette.homeGrad))) {
        if (section == HomeSection.MENU) {
            HomeMenu(vm, go, onServers, onSettings, onExit, onPlay, onSearch, onDownloads, onDiagnostics, onFfmpeg, onRadio)
        } else {
            HomeBrowser(
                vm = vm, section = section, category = category, query = query,
                onSection = { go(it, CAT_ALL) }, onCategory = { category = it }, onQuery = { query = it },
                onServers = onServers, onOpenSeries = onOpenSeries, onPlay = onPlay,
                isXtream = active?.type == ProfileType.XTREAM, hasServer = active != null,
            )
        }
    }
    }
}

// ============================ main menu ============================

private class Tile(
    val icon: ImageVector,
    val label: String,
    val big: Boolean = false,
    val flat: Boolean = false,
    val hue: Int = -1,
    val onClick: () -> Unit,
)

@Composable
private fun HomeMenu(
    vm: MainViewModel,
    go: (HomeSection, String) -> Unit,
    onServers: () -> Unit,
    onSettings: () -> Unit,
    onExit: () -> Unit,
    onPlay: (List<Channel>, Int) -> Unit,
    onSearch: () -> Unit,
    onDownloads: () -> Unit,
    onDiagnostics: () -> Unit,
    onFfmpeg: () -> Unit,
    onRadio: () -> Unit,
) {
    val ctx = LocalContext.current
    val active by vm.active.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val last = history.firstOrNull()
    val version = remember {
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty() } catch (e: Exception) { "" }
    }

    val live = Tile(Icons.Default.LiveTv, stringResource(R.string.tab_live), big = true, hue = 265) { go(HomeSection.LIVE, CAT_ALL) }
    val movies = Tile(Icons.Default.Movie, stringResource(R.string.tab_movies)) { go(HomeSection.MOVIES, CAT_ALL) }
    val series = Tile(Icons.Default.VideoLibrary, stringResource(R.string.tab_series)) { go(HomeSection.SERIES, CAT_ALL) }
    val favorites = Tile(Icons.Default.Star, stringResource(R.string.tab_favorites)) { go(HomeSection.LIVE, CAT_FAV) }
    val radioBig = Tile(Icons.Default.Radio, stringResource(R.string.tile_radio), hue = 200, onClick = onRadio)
    val server = Tile(Icons.Default.Dns, stringResource(R.string.tile_server), hue = 210, onClick = onServers)
    val search = Tile(Icons.Default.Search, stringResource(R.string.action_search), flat = true, onClick = onSearch)
    val downloads = Tile(Icons.Default.Download, stringResource(R.string.tile_downloads), flat = true, hue = 330, onClick = onDownloads)
    val diagnostics = Tile(Icons.Default.Info, stringResource(R.string.tile_diagnostics), flat = true, onClick = onDiagnostics)
    val ffmpeg = Tile(Icons.Default.Build, stringResource(R.string.tile_ffmpeg), flat = true, onClick = onFfmpeg)
    val radio = Tile(Icons.Default.Radio, stringResource(R.string.tile_radio), flat = true, onClick = onRadio)
    val settings = Tile(Icons.Default.Settings, stringResource(R.string.action_settings), flat = true, hue = 50, onClick = onSettings)
    val reload = Tile(Icons.Default.Refresh, stringResource(R.string.tile_reload), flat = true, hue = 160) { vm.reload() }
    val exit = Tile(Icons.AutoMirrored.Filled.ExitToApp, stringResource(R.string.tile_exit), flat = true, hue = 0, onClick = onExit)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 640.dp
        Column(Modifier.fillMaxSize()) {
            // header: last channel chip + server name, then the logo
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (last != null) {
                    TvCard({ onPlay(listOf(last), 0) }, shape = RoundedCornerShape(20.dp), background = PanelBg, modifier = Modifier.weight(1f, fill = false)) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            SkinIcon(Icons.Default.History, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.last_channel) + ": " + last.name,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp,
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                HeaderIcon(Icons.Default.Search, stringResource(R.string.action_search), onSearch)
                Spacer(Modifier.width(8.dp))
                HeaderIcon(Icons.Default.Star, stringResource(R.string.tab_favorites)) { go(HomeSection.LIVE, CAT_FAV) }
                Spacer(Modifier.width(8.dp))
                HeaderIcon(Icons.Default.Download, stringResource(R.string.tile_downloads), onDownloads)
                Spacer(Modifier.width(12.dp))
                active?.let { Text(it.name, color = MaterialTheme.colorScheme.onBackground.copy(alpha = .72f), fontSize = 12.sp, maxLines = 1) }
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.logo), null, Modifier.size(if (LocalIsTv.current) 104.dp else 84.dp))
            }

            if (LocalUiStyle.current in AltMenuStyles) {
                HomeAltMenu(
                    listOf(live, movies, series, favorites, radioBig, downloads, server, ffmpeg, diagnostics, settings, reload, exit),
                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                )
            } else if (wide) {
                Row(
                    Modifier.weight(1f).fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 10.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MenuTile(live, Modifier.weight(5f).fillMaxHeight())
                    Column(Modifier.weight(5f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MenuTile(movies, Modifier.weight(1f).fillMaxHeight())
                            MenuTile(series, Modifier.weight(1f).fillMaxHeight())
                        }
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MenuTile(radioBig, Modifier.weight(1f).fillMaxHeight())
                            MenuTile(server, Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                    Column(Modifier.weight(4f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(diagnostics, settings, reload, exit).forEach { MenuTile(it, Modifier.weight(1f).fillMaxWidth()) }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = responsiveDp(148.dp, 184.dp, 250.dp, 310.dp)),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(LocalResponsiveMetrics.current.contentPadding),
                    horizontalArrangement = Arrangement.spacedBy(LocalResponsiveMetrics.current.cardGap),
                    verticalArrangement = Arrangement.spacedBy(LocalResponsiveMetrics.current.cardGap),
                ) {
                    items(listOf(live, movies, series, radioBig, server, settings, reload, exit)) { t ->
                        MenuTile(t, Modifier.aspectRatio(if (LocalIsTv.current) 1.7f else 1.35f))
                    }
                }
            }
            Text(
                "v$version", color = MaterialTheme.colorScheme.onBackground.copy(alpha = .58f),
                modifier = Modifier.align(Alignment.End).padding(end = 28.dp, bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun MenuTile(t: Tile, modifier: Modifier) {
    val p = LocalPalette.current
    var focused by remember { mutableStateOf(false) }
    val shape = uiPanelShape()
    // Launcher style: each tile has its own colour gradient (hue from the Flutter launcher).
    val launcher = LocalUiStyle.current == "launcher" && t.hue >= 0
    val fill = when {
        launcher -> Brush.linearGradient(listOf(Color.hsl(t.hue.toFloat(), .65f, .45f), Color.hsl(((t.hue + 40) % 360).toFloat(), .60f, .22f)))
        t.flat -> Brush.linearGradient(listOf(PanelBg, PanelBg))
        else -> Brush.linearGradient(p.tileGrad)
    }
    Box(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(fill)
            .border(if (focused) (if (LocalIsTv.current) 4.dp else 2.5.dp) else 1.dp, if (focused) p.accent2 else Color(0x1FFFFFFF), shape)
            .clickable(onClick = t.onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (t.flat) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkinIcon(t.icon, null, Modifier.size(22.dp), tint = Color.White)
                Spacer(Modifier.width(8.dp))
                Text(t.label, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                SkinIcon(t.icon, null, Modifier.size(if (t.big) { if (LocalIsTv.current) 88.dp else 76.dp } else if (LocalIsTv.current) 38.dp else 30.dp), tint = Color.White)
                Spacer(Modifier.height(if (t.big) 14.dp else 4.dp))
                Text(
                    t.label, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    fontSize = if (t.big) { if (LocalIsTv.current) 26.sp else 22.sp } else if (LocalIsTv.current) 17.sp else 14.sp, lineHeight = if (t.big) 34.sp else 22.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

// ============================ browser (tabs + 3 panes) ============================

@Composable
private fun HomeBrowser(
    vm: MainViewModel,
    section: HomeSection,
    category: String,
    query: String,
    onSection: (HomeSection) -> Unit,
    onCategory: (String) -> Unit,
    onQuery: (String) -> Unit,
    onServers: () -> Unit,
    onOpenSeries: (Channel) -> Unit,
    onPlay: (List<Channel>, Int) -> Unit,
    isXtream: Boolean,
    hasServer: Boolean,
) {
    val kind = section.kind() ?: Kind.LIVE
    val sections by vm.sections.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val sec = sections[kind]

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 640.dp
        Column(Modifier.fillMaxSize()) {
            TopTabs(section, onSection, query, onQuery, wide)
            Box(Modifier.fillMaxWidth().height(2.dp).background(Divider))
            when {
                !hasServer -> MessageBox(
                    stringResource(R.string.no_server_title), stringResource(R.string.no_server_body),
                    stringResource(R.string.action_servers) to onServers,
                )
                !isXtream && kind != Kind.LIVE -> MessageBox(stringResource(R.string.section_unavailable))
                sec == null || (sec.loading && sec.items.isEmpty()) -> LoadingBox()
                sec.error != null && sec.items.isEmpty() ->
                    MessageBox(sec.error, action = stringResource(R.string.retry) to { vm.load(kind, force = true) })
                else -> Panes(
                    vm, section, sec.items, favorites, history, category, onCategory, query, wide, onOpenSeries, onPlay,
                )
            }
        }
    }
}

@Composable
private fun TopTabs(section: HomeSection, onSection: (HomeSection) -> Unit, query: String, onQuery: (String) -> Unit, wide: Boolean) {
    @Composable
    fun Tab(label: Int, target: HomeSection) {
        val on = section == target
        TvCard({ onSection(target) }, shape = RectangleShape, background = Color.Transparent) {
            Text(
                stringResource(label), Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                color = if (on) Gold else MaterialTheme.colorScheme.onBackground, maxLines = 1,
            )
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
            Tab(R.string.tab_home, HomeSection.MENU)
            Tab(R.string.tab_live, HomeSection.LIVE)
            Tab(R.string.tab_movies, HomeSection.MOVIES)
            Tab(R.string.tab_series, HomeSection.SERIES)
        }
        SearchField(query, onQuery, Modifier.width(if (wide) 200.dp else 130.dp))
        Image(painterResource(R.drawable.logo), null, Modifier.padding(horizontal = 10.dp).size(30.dp))
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier) {
    Row(
        modifier.height(38.dp).clip(RoundedCornerShape(20.dp)).background(Color(0x1AFFFFFF)).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SkinIcon(Icons.Default.Search, null, Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(stringResource(R.string.search_placeholder), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 1)
            }
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = true,
                textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Panes(
    vm: MainViewModel,
    section: HomeSection,
    items: List<Channel>,
    favorites: List<Channel>,
    history: List<Channel>,
    category: String,
    onCategory: (String) -> Unit,
    query: String,
    wide: Boolean,
    onOpenSeries: (Channel) -> Unit,
    onPlay: (List<Channel>, Int) -> Unit,
) {
    val context = LocalContext.current
    val lblRecent = stringResource(R.string.cat_recent)
    val lblAll = stringResource(R.string.all_categories)
    val lblFav = stringResource(R.string.tab_favorites)

    val favs = remember(favorites, section) { favorites.filter { it.homeSection() == section } }
    val hist = remember(history, section) { history.filter { it.homeSection() == section } }
    val favKeys = remember(favorites) { favorites.map { it.favKey }.toSet() }
    val counts = remember(items) { items.groupingBy { it.group }.eachCount() }
    val cats = remember(counts, favs.size, hist.size, items.size, lblRecent, lblAll, lblFav) {
        buildList<Triple<String, String, Int>> {
            add(Triple(CAT_RECENT, lblRecent, hist.size))
            add(Triple(CAT_ALL, lblAll, items.size))
            add(Triple(CAT_FAV, lblFav, favs.size))
            counts.forEach { (g, n) -> add(Triple(g, g, n)) }
        }
    }
    val base = remember(items, category, favs, hist) {
        when (category) {
            CAT_ALL -> items
            CAT_FAV -> favs
            CAT_RECENT -> hist
            else -> items.filter { it.group == category }
        }
    }
    val shown = remember(base, query) {
        val q = query.trim()
        if (q.isEmpty()) base else base.filter { it.name.contains(q, ignoreCase = true) }
    }
    var selKey by remember(section, category) { mutableStateOf<String?>(null) }
    val cur = shown.firstOrNull { it.favKey == selKey } ?: shown.firstOrNull()

    fun enqueueDownload(ch: Channel) {
        if (ch.kind == Kind.LIVE) {
            Toast.makeText(context, "التنزيل متاح للأفلام والحلقات فقط", Toast.LENGTH_SHORT).show()
            return
        }
        val result = runCatching { DownloadQueue.enqueue(ch.name, ch.url) }
        val message = when {
            result.isFailure -> result.exceptionOrNull()?.message ?: "تعذر بدء التنزيل"
            result.getOrNull() == true -> "أُضيف إلى قائمة التنزيلات"
            else -> "هذا العنصر موجود في قائمة التنزيلات"
        }
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun play(ch: Channel, index: Int) {
        when (ch.kind) {
            Kind.SERIES -> onOpenSeries(ch)
            Kind.VOD -> onPlay(listOf(ch), 0)
            Kind.LIVE -> onPlay(shown, index)
        }
    }

    val style = LocalUiStyle.current

    // ---- category rail (side) — the "console" style uses a chip row on top instead
    val rail: @Composable (Modifier) -> Unit = { m ->
        LazyColumn(m, contentPadding = PaddingValues(6.dp)) {
            items(cats.size) { i ->
                val (key, label, count) = cats[i]
                val on = key == category
                TvCard({ onCategory(key) }, Modifier.fillMaxWidth().padding(vertical = 2.dp), shape = RectangleShape, background = if (on) CatOn else PanelBg) {
                    Row(Modifier.padding(horizontal = if (wide) 12.dp else 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontSize = if (wide) 12.5.sp else 11.sp, color = if (on) Gold else MaterialTheme.colorScheme.onSurface,
                        )
                        Text("$count", fontSize = if (wide) 11.sp else 10.sp, color = if (on) Gold else Color(0xB3FFFFFF))
                    }
                }
            }
        }
    }
    val chips: @Composable () -> Unit = {
        LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(cats.size) { i ->
                val (key, label, count) = cats[i]
                NavChip("$label · $count", null, key == category) { onCategory(key) }
            }
        }
    }

    // ---- browsers: each interface style has its own layout
    val listBrowser: @Composable (Modifier) -> Unit = { m ->
        LazyColumn(m, contentPadding = PaddingValues(horizontal = 7.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            itemsIndexed(shown) { i, ch ->
                val on = cur != null && ch.favKey == cur.favKey
                TvCard(
                    onClick = { if (!wide || on) play(ch, i) else selKey = ch.favKey },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    onLongClick = { vm.toggleFavorite(ch) },
                    shape = RoundedCornerShape(12.dp),
                    background = if (on) Color(0x663A5273) else PanelBg,
                ) {
                    Row(Modifier.padding(horizontal = 9.dp).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", Modifier.width(28.dp), fontSize = 12.sp, color = if (on) Gold else Color(0xB3FFFFFF), maxLines = 1)
                        RemoteImage(ch.logo, Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x42000000)), fallback = kindIcon(ch.kind))
                        Spacer(Modifier.width(10.dp))
                        Text(ch.name, Modifier.weight(1f), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = if (on) Gold else MaterialTheme.colorScheme.onSurface)
                        if (ch.favKey in favKeys) SkinIcon(Icons.Default.Star, null, Modifier.size(16.dp), tint = Gold)
                    }
                }
            }
        }
    }

    val gridBrowser: @Composable (Modifier) -> Unit = { m ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = LocalResponsiveMetrics.current.minPosterWidth),
            modifier = m,
            contentPadding = PaddingValues(8.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(shown) { ch ->
                val index = shown.indexOfFirst { it.favKey == ch.favKey }.coerceAtLeast(0)
                val on = cur != null && ch.favKey == cur.favKey
                TvCard(
                    onClick = { if (!wide || on) play(ch, index) else selKey = ch.favKey },
                    onLongClick = { vm.toggleFavorite(ch) },
                    shape = RoundedCornerShape(13.dp),
                    background = if (on) Color(0x663A5273) else PanelBg,
                ) {
                    Column(Modifier.fillMaxWidth().padding(7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(9.dp)).background(Color(0xFF171D28)), contentAlignment = Alignment.Center) {
                            RemoteImage(ch.logo, Modifier.fillMaxSize(), ContentScale.Crop, kindIcon(ch.kind))
                            if (ch.favKey in favKeys) {
                                SkinIcon(Icons.Default.Star, null, Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp), tint = Gold)
                            }
                            if (ch.kind != Kind.LIVE) {
                                Box(
                                    Modifier.align(Alignment.BottomEnd).padding(6.dp)
                                        .clip(CircleShape).background(Color(0xCC111111))
                                        .clickable { enqueueDownload(ch) }.padding(8.dp),
                                ) { SkinIcon(Icons.Default.Download, "تنزيل", Modifier.size(18.dp), tint = Color.White) }
                            }
                        }
                        Text(ch.name, Modifier.fillMaxWidth(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis,
                            color = if (on) Gold else MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Start)
                    }
                }
            }
        }
    }

    // "guide": text-first rows with the group as a subtitle and the position number on the left.
    val guideBrowser: @Composable (Modifier) -> Unit = { m ->
        LazyColumn(m, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(shown) { i, ch ->
                val on = cur != null && ch.favKey == cur.favKey
                TvCard(
                    onClick = { if (!wide || on) play(ch, i) else selKey = ch.favKey },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 70.dp),
                    onLongClick = { vm.toggleFavorite(ch) },
                    shape = RoundedCornerShape(8.dp),
                    background = if (on) Color(0x663A5273) else PanelBg,
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", Modifier.width(44.dp), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            color = if (on) Gold else Color(0x99FFFFFF), maxLines = 1)
                        Column(Modifier.weight(1f)) {
                            Text(ch.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (on) Gold else MaterialTheme.colorScheme.onSurface)
                            if (ch.group.isNotBlank()) {
                                Text(ch.group, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color(0xB3FFFFFF))
                            }
                        }
                        if (ch.favKey in favKeys) SkinIcon(Icons.Default.Star, null, Modifier.size(16.dp), tint = Gold)
                        if (ch.kind != Kind.LIVE) {
                            Box(Modifier.padding(start = 8.dp).clip(CircleShape).clickable { enqueueDownload(ch) }.padding(6.dp)) {
                                SkinIcon(Icons.Default.Download, "تنزيل", Modifier.size(18.dp), tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }

    // "wall": large posters with the title printed over a dark gradient.
    val wallBrowser: @Composable (Modifier) -> Unit = { m ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = if (wide) 150.dp else 112.dp),
            modifier = m,
            contentPadding = PaddingValues(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(shown) { ch ->
                val index = shown.indexOfFirst { it.favKey == ch.favKey }.coerceAtLeast(0)
                val on = cur != null && ch.favKey == cur.favKey
                TvCard(
                    onClick = { if (!wide || on) play(ch, index) else selKey = ch.favKey },
                    onLongClick = { vm.toggleFavorite(ch) },
                    shape = RoundedCornerShape(16.dp),
                    background = if (on) Color(0x663A5273) else PanelBg,
                ) {
                    Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(Color(0xFF171D28))) {
                        RemoteImage(ch.logo, Modifier.fillMaxSize(), ContentScale.Crop, kindIcon(ch.kind))
                        Box(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(96.dp)
                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEE000000)))),
                        )
                        Text(
                            ch.name, Modifier.align(Alignment.BottomStart).padding(10.dp).fillMaxWidth(),
                            fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            color = if (on) Gold else Color.White,
                        )
                        if (ch.favKey in favKeys) {
                            SkinIcon(Icons.Default.Star, null, Modifier.align(Alignment.TopEnd).padding(8.dp).size(18.dp), tint = Gold)
                        }
                    }
                }
            }
        }
    }

    val browser: @Composable (Modifier) -> Unit = { m ->
        when (style) {
            "classic", "minimal" -> listBrowser(m)
            "guide" -> guideBrowser(m)
            "wall" -> wallBrowser(m)
            else -> gridBrowser(m)
        }
    }

    val preview: @Composable (Modifier) -> Unit = { m ->
        if (cur == null) {
            Box(m, contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.pick_channel), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Preview(
                vm, cur, cur.favKey in favKeys,
                onPlay = { play(cur, shown.indexOfFirst { it.favKey == cur.favKey }.coerceAtLeast(0)) },
                modifier = m,
            )
        }
    }

    if (style == "console") {
        Column(Modifier.fillMaxSize()) {
            chips()
            Box(Modifier.fillMaxWidth().height(2.dp).background(Divider))
            Row(Modifier.weight(1f).fillMaxWidth()) {
                browser(Modifier.weight(if (wide) 4f else 1f).fillMaxHeight())
                if (wide) {
                    Box(Modifier.width(2.dp).fillMaxHeight().background(Divider))
                    preview(Modifier.weight(5f).fillMaxHeight())
                }
            }
        }
    } else {
        Row(Modifier.fillMaxSize()) {
            rail(Modifier.width(if (wide) 180.dp else 110.dp).fillMaxHeight())
            Box(Modifier.width(2.dp).fillMaxHeight().background(Divider))
            browser(Modifier.weight(if (wide) 4f else 1f).fillMaxHeight())
            if (wide) {
                Box(Modifier.width(2.dp).fillMaxHeight().background(Divider))
                preview(Modifier.weight(5f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun Preview(vm: MainViewModel, ch: Channel, fav: Boolean, onPlay: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val epgState by vm.epg.collectAsStateWithLifecycle()
    LaunchedEffect(ch.favKey) {
        delay(300) // don't hit the server while the user is still scrolling with the remote
        vm.loadEpg(ch)
    }
    val epg = if (epgState.first == ch.favKey) epgState.second else emptyList()
    val nowMs = System.currentTimeMillis()
    val now = epg.firstOrNull { it.startSec * 1000 <= nowMs && nowMs < it.endSec * 1000 }
    val next = now?.let { n -> epg.firstOrNull { it.startSec >= n.endSec } }

    Column(modifier, horizontalAlignment = Alignment.Start) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black).clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            if (ch.logo.isNotBlank()) {
                RemoteImage(ch.logo, Modifier.fillMaxSize().padding(18.dp), ContentScale.Fit, kindIcon(ch.kind))
            }
            SkinIcon(Icons.Default.PlayCircleFilled, null, Modifier.size(56.dp), tint = Color(0xB3FFFFFF))
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).background(Color(0x42000000)).verticalScroll(rememberScrollState()).padding(14.dp),
        ) {
            Text(ch.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            if (now != null) {
                Text("${hm(now.startSec)} – ${hm(now.endSec)}   ${now.title}", color = Color(0xB3FFFFFF))
                Spacer(Modifier.height(6.dp))
                val frac = ((nowMs - now.startSec * 1000f) / ((now.endSec - now.startSec) * 1000f)).coerceIn(0f, 1f)
                LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().height(3.dp))
            }
            if (next != null) {
                Text(
                    stringResource(R.string.next_label) + " " + hm(next.startSec) + "  " + next.title,
                    Modifier.padding(top = 6.dp), color = Color(0x8AFFFFFF), fontSize = 12.sp,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton(Icons.Default.PlayArrow, stringResource(R.string.play), filled = true, onClick = onPlay)
                ActionButton(
                    if (fav) Icons.Default.Star else Icons.Default.StarBorder,
                    stringResource(if (fav) R.string.fav_remove else R.string.fav_add),
                    filled = false,
                ) { vm.toggleFavorite(ch) }
                if (ch.kind != Kind.LIVE) {
                    ActionButton(Icons.Default.Download, "تنزيل", filled = false) {
                        val added = runCatching { DownloadQueue.enqueue(ch.name, ch.url) }
                        val msg = if (added.getOrDefault(false)) "أُضيف إلى قائمة التنزيلات" else added.exceptionOrNull()?.message ?: "العنصر موجود في التنزيلات"
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
}

private fun hm(epochSec: Long): String {
    val c = java.util.Calendar.getInstance().apply { timeInMillis = epochSec * 1000 }
    return "%02d:%02d".format(java.util.Locale.US, c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE))
}

@Composable
private fun HeaderIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    TvCard(onClick = onClick, modifier = Modifier.size(40.dp), shape = CircleShape, background = PanelBg) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            SkinIcon(icon, description, Modifier.size(20.dp))
        }
    }
}

// ============================ alternative home layouts ============================

internal val AltMenuStyles = setOf("wall", "guide", "console", "carousel", "circles", "sidebar", "glass")

@Composable
private fun HomeAltMenu(tiles: List<Tile>, modifier: Modifier) {
    when (LocalUiStyle.current) {
        "wall" -> LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = responsiveDp(150.dp, 190.dp, 260.dp, 320.dp)),
            modifier = modifier,
            contentPadding = PaddingValues(4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { items(tiles) { t -> WallTile(t, Modifier.fillMaxWidth().aspectRatio(0.72f)) } }
        "guide" -> LazyColumn(
            modifier,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { items(tiles) { t -> GuideTile(t) } }
        "carousel" -> CarouselHome(tiles, modifier)
        "circles" -> CirclesHome(tiles, modifier)
        "sidebar" -> SidebarHome(tiles, modifier)
        "glass" -> GlassHome(tiles, modifier)
        else -> ConsoleHome(tiles, modifier)
    }
}

/** "carousel": one large card that changes by itself every few seconds, with dots showing the position. */
@Composable
private fun CarouselHome(tiles: List<Tile>, modifier: Modifier) {
    val p = LocalPalette.current
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(tiles.size) {
        while (true) {
            kotlinx.coroutines.delay(5000)
            index = (index + 1) % tiles.size
        }
    }
    val current = tiles[index.coerceIn(0, tiles.lastIndex)]
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TvCard(onClick = current.onClick, Modifier.fillMaxWidth().weight(1f), shape = RoundedCornerShape(20.dp), background = PanelBg) {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(p.homeGrad))) {
                SkinIcon(current.icon, null, Modifier.align(Alignment.TopEnd).padding(28.dp).size(84.dp), tint = Color.White.copy(alpha = .85f))
                Text(
                    current.label, Modifier.align(Alignment.BottomStart).padding(28.dp),
                    color = Color.White, fontWeight = FontWeight.Bold, fontSize = 40.sp,
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            tiles.indices.forEach { i ->
                Box(
                    Modifier.padding(horizontal = 4.dp).size(if (i == index) 12.dp else 8.dp)
                        .clip(CircleShape).background(if (i == index) p.accent else Color(0x66FFFFFF)),
                )
            }
        }
    }
}

/** "circles": big round buttons with a label under each one, easy to reach with a remote. */
@Composable
private fun CirclesHome(tiles: List<Tile>, modifier: Modifier) {
    val p = LocalPalette.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = responsiveDp(140.dp, 170.dp, 210.dp, 240.dp)),
        modifier = modifier,
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        items(tiles) { t ->
            val accent = if (t.hue >= 0) Color.hsl(t.hue.toFloat(), .6f, .5f) else p.accent
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TvCard(onClick = t.onClick, Modifier.size(responsiveDp(110.dp, 130.dp, 160.dp, 180.dp)), shape = CircleShape, background = accent) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        SkinIcon(t.icon, null, Modifier.size(44.dp), tint = Color.White)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(t.label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** "sidebar": a tall menu on the left that shows labels when it has focus, icons only otherwise. */
@Composable
private fun SidebarHome(tiles: List<Tile>, modifier: Modifier) {
    var focused by remember { mutableStateOf(false) }
    val expandedWidth = responsiveDp(260.dp, 300.dp, 360.dp, 400.dp)
    val width by animateDpAsState(if (focused) expandedWidth else 84.dp, label = "sidebarWidth")
    Row(modifier) {
        LazyColumn(
            Modifier.width(width).fillMaxHeight().onFocusChanged { focused = it.hasFocus },
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(8.dp),
        ) {
            items(tiles) { t ->
                TvCard(onClick = t.onClick, Modifier.fillMaxWidth().height(60.dp), shape = RoundedCornerShape(10.dp), background = PanelBg) {
                    Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        SkinIcon(t.icon, null, Modifier.size(26.dp))
                        if (focused) {
                            Spacer(Modifier.width(14.dp))
                            Text(t.label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp)
                        }
                    }
                }
            }
        }
    }
}

/** "glass": translucent cards with a soft border over the palette background. */
@Composable
private fun GlassHome(tiles: List<Tile>, modifier: Modifier) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = responsiveDp(170.dp, 210.dp, 260.dp, 300.dp)),
        modifier = modifier,
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(tiles) { t ->
            TvCard(onClick = t.onClick, Modifier.fillMaxWidth().height(responsiveDp(120.dp, 140.dp, 170.dp, 190.dp)),
                shape = RoundedCornerShape(22.dp), background = Color(0x2EFFFFFF)) {
                Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    SkinIcon(t.icon, null, Modifier.size(30.dp), tint = Color.White)
                    Text(t.label, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                }
            }
        }
    }
}

@Composable
private fun WallTile(t: Tile, modifier: Modifier) {
    val p = LocalPalette.current
    val brush = if (t.flat) Brush.linearGradient(listOf(PanelBg, PanelBg)) else Brush.verticalGradient(p.tileGrad)
    TvCard(onClick = t.onClick, modifier = modifier, shape = RoundedCornerShape(18.dp), background = PanelBg) {
        Box(Modifier.fillMaxSize().background(brush)) {
            SkinIcon(t.icon, null, Modifier.align(Alignment.TopStart).padding(16.dp).size(34.dp), tint = Color.White)
            Text(
                t.label, Modifier.align(Alignment.BottomStart).padding(14.dp),
                color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GuideTile(t: Tile) {
    val p = LocalPalette.current
    val accent = if (t.hue >= 0) Color.hsl(t.hue.toFloat(), .6f, .5f) else p.accent
    TvCard(onClick = t.onClick, Modifier.fillMaxWidth().height(72.dp), shape = RoundedCornerShape(10.dp), background = PanelBg) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(accent), contentAlignment = Alignment.Center) {
                SkinIcon(t.icon, null, Modifier.size(24.dp), tint = Color.White)
            }
            Spacer(Modifier.width(14.dp))
            Text(t.label, Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            SkinIcon(Icons.Default.ChevronRight, null, Modifier.size(24.dp), tint = Color(0x99FFFFFF))
        }
    }
}

/** "console": a list of the sections on the left and a large hero for the first one (live TV). */
@Composable
private fun ConsoleHome(tiles: List<Tile>, modifier: Modifier) {
    val p = LocalPalette.current
    val hero = tiles.first()
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        LazyColumn(
            Modifier.width(responsiveDp(190.dp, 230.dp, 290.dp, 330.dp)).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(tiles) { t ->
                TvCard(onClick = t.onClick, Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(14.dp), background = PanelBg) {
                    Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        SkinIcon(t.icon, null, Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(t.label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp)
                    }
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            TvCard(onClick = hero.onClick, Modifier.fillMaxWidth().weight(1.4f), shape = RoundedCornerShape(24.dp), background = PanelBg) {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(p.homeGrad))) {
                    SkinIcon(hero.icon, null, Modifier.align(Alignment.TopEnd).padding(24.dp).size(72.dp), tint = Color.White.copy(alpha = .85f))
                    Text(
                        hero.label, Modifier.align(Alignment.BottomStart).padding(24.dp),
                        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 34.sp,
                    )
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 150.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(tiles.drop(1)) { t ->
                    TvCard(onClick = t.onClick, Modifier.fillMaxWidth().height(96.dp), shape = RoundedCornerShape(14.dp), background = PanelBg) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            SkinIcon(t.icon, null, Modifier.size(24.dp))
                            Text(t.label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}
