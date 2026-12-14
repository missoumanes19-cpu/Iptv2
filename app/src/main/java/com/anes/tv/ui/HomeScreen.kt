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
    val palette = LocalPalette.current
    var section by rememberSaveable { mutableStateOf(HomeSection.MENU) }
    var category by rememberSaveable { mutableStateOf(CAT_ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    val active by vm.active.collectAsStateWithLifecycle()

    BackHandler(enabled = section != HomeSection.MENU) { section = HomeSection.MENU }

    LaunchedEffect(section, active) { section.kind()?.let { vm.load(it) } }

    val go: (HomeSection, String) -> Unit = { s, c ->
        section = s
        category = c
        query = ""
    }

    Box(Modifier.fillMaxSize().background(if (LocalUiStyle.current == "horizon") SolidColor(night) else Brush.verticalGradient(palette.homeGrad))) {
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

// ============================ main menu ============================

internal class Tile(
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

    if (LocalUiStyle.current == "horizon" || LocalUiStyle.current == "arena") {
        val resume = last?.let { channel ->
            Tile(Icons.Default.History, stringResource(R.string.last_channel) + ": " + channel.name) {
                onPlay(listOf(channel), 0)
            }
        }
        val shortcuts = listOf(search, settings)
        val destinations = listOf(movies, series, radio, favorites)
        val tools = listOf(server, downloads, reload, diagnostics, ffmpeg, exit)
        if (LocalUiStyle.current == "arena") ArenaMenu(active?.name, live, shortcuts, destinations, resume, tools)
        else HorizonMenu(active?.name, live, shortcuts, destinations, resume, tools)
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 640.dp
        Column(Modifier.fillMaxSize()) {
            // header: last channel chip + server name, then the logo
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (last != null) {
                    TvCard({ onPlay(listOf(last), 0) }, shape = RoundedCornerShape(20.dp), background = PanelBg, modifier = Modifier.weight(1f, fill = false)) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.History, null, Modifier.size(16.dp))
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
                Image(painterResource(R.drawable.logo), null, Modifier.size(84.dp))
            }

            if (wide) {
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
                        listOf(search, diagnostics, ffmpeg, settings, reload, exit).forEach { MenuTile(it, Modifier.weight(1f).fillMaxWidth()) }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(listOf(live, movies, series, radioBig, server, settings, reload, exit)) { t ->
                        MenuTile(t, Modifier.aspectRatio(1.5f))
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
    val shape = RoundedCornerShape(10.dp)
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
            .border(if (focused) 2.5.dp else 1.dp, if (focused) p.accent2 else Color(0x1FFFFFFF), shape)
            .clickable(onClick = t.onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (t.flat) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(t.icon, null, Modifier.size(22.dp), tint = Color.White)
                Spacer(Modifier.width(8.dp))
                Text(t.label, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(t.icon, null, Modifier.size(if (t.big) 76.dp else 30.dp), tint = Color.White)
                Spacer(Modifier.height(if (t.big) 14.dp else 4.dp))
                Text(
                    t.label, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    fontSize = if (t.big) 22.sp else 14.sp, lineHeight = if (t.big) 30.sp else 20.sp,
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
            if (LocalUiStyle.current == "horizon") {
                androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.padding(8.dp)) { TopTabs(section, onSection, query, onQuery, wide) }
                }
            } else TopTabs(section, onSection, query, onQuery, wide)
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
    if (LocalUiStyle.current == "horizon") {
        val tabs = listOf(R.string.tab_home, R.string.tab_live, R.string.tab_movies, R.string.tab_series)
        @Composable fun Buttons(modifier: Modifier) {
            Row(modifier, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                tabs.forEachIndexed { i, label ->
                    val target = HomeSection.values()[i]
                    TvCard({ onSection(target) }, Modifier.weight(1f).height(48.dp), selected = section == target, shape = RoundedCornerShape(12.dp)) {
                        Text(stringResource(label), Modifier.align(Alignment.Center), color = if (section == target) aqua else Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (wide) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Buttons(Modifier.weight(1f))
            SearchField(query, onQuery, Modifier.width(165.dp))
        } else Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Buttons(Modifier.fillMaxWidth())
            SearchField(query, onQuery, Modifier.fillMaxWidth())
        }
        return
    }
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
        Icon(Icons.Default.Search, null, Modifier.size(20.dp))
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

    fun play(ch: Channel, index: Int) {
        when (ch.kind) {
            Kind.SERIES -> onOpenSeries(ch)
            Kind.VOD -> onPlay(listOf(ch), 0)
            Kind.LIVE -> onPlay(shown, index)
        }
    }

    if (LocalUiStyle.current == "horizon") {
        Row(Modifier.fillMaxSize().background(night).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            androidx.compose.runtime.key(section) {
                LazyColumn(Modifier.width(if (wide) 180.dp else 108.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(cats.size) { i ->
                        val (id, label, count) = cats[i]
                        TvCard({ onCategory(id) }, Modifier.fillMaxWidth().height(48.dp), selected = id == category, shape = RoundedCornerShape(10.dp)) {
                            Row(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(label, Modifier.weight(1f), fontSize = 14.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = if (id == category) aqua else Color.White)
                                Text(count.toString(), Modifier.padding(start = 3.dp), fontSize = 13.sp, color = aqua)
                            }
                        }
                    }
                }
            }
            if (shown.isEmpty()) MessageBox(stringResource(R.string.no_results))
            else androidx.compose.runtime.key(section, category, query) {
                val live = section == HomeSection.LIVE
                LazyColumn(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(shown) { i, ch ->
                        TvCard({ play(ch, i) }, Modifier.fillMaxWidth(), onLongClick = { vm.toggleFavorite(ch) }, shape = RoundedCornerShape(10.dp)) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                RemoteImage(ch.logo, Modifier.width(38.dp).height(if (live) 38.dp else 48.dp).clip(RoundedCornerShape(6.dp)), if (live) ContentScale.Fit else ContentScale.Crop, kindIcon(ch.kind))
                                Text(ch.name, Modifier.weight(1f), color = Color.White, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (ch.favKey in favKeys) Icon(Icons.Default.Star, stringResource(R.string.tab_favorites), Modifier.size(18.dp), tint = aqua)
                            }
                        }
                    }
                }
            }
        }
        return
    }
    Row(Modifier.fillMaxSize()) {
        // ---- categories
        LazyColumn(Modifier.width(if (wide) 180.dp else 110.dp).fillMaxHeight(), contentPadding = PaddingValues(6.dp)) {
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
        Box(Modifier.width(2.dp).fillMaxHeight().background(Divider))

        // ---- content browser: the interface style decides the look for live, movies and series alike
        if (LocalUiStyle.current in setOf("classic", "minimal")) {
            LazyColumn(
                Modifier.weight(if (wide) 4f else 1f).fillMaxHeight(),
                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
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
                            if (ch.favKey in favKeys) Icon(Icons.Default.Star, null, Modifier.size(16.dp), tint = Gold)
                        }
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (wide) 126.dp else 104.dp),
                modifier = Modifier.weight(if (wide) 4f else 1f).fillMaxHeight(),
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
                                    Icon(Icons.Default.Star, null, Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp), tint = Gold)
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

        // ---- preview (wide screens only)
        if (wide) {
            Box(Modifier.width(2.dp).fillMaxHeight().background(Divider))
            if (cur == null) {
                Box(Modifier.weight(5f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.pick_channel), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Preview(
                    vm, cur, cur.favKey in favKeys,
                    onPlay = { play(cur, shown.indexOfFirst { it.favKey == cur.favKey }.coerceAtLeast(0)) },
                    modifier = Modifier.weight(5f).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun Preview(vm: MainViewModel, ch: Channel, fav: Boolean, onPlay: () -> Unit, modifier: Modifier) {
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
            Icon(Icons.Default.PlayCircleFilled, null, Modifier.size(56.dp), tint = Color(0xB3FFFFFF))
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
            }
        }
    }
}

private fun hm(epochSec: Long): String {
    val c = java.util.Calendar.getInstance().apply { timeInMillis = epochSec * 1000 }
    return "%02d:%02d".format(c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE))
}

@Composable
private fun HeaderIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    TvCard(onClick = onClick, modifier = Modifier.size(40.dp), shape = CircleShape, background = PanelBg) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(icon, description, Modifier.size(20.dp))
        }
    }
}
