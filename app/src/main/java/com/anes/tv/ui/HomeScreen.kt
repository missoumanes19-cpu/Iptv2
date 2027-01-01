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
import androidx.compose.material.icons.outlined.*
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
import com.anes.tv.data.CategoryOrganizer
import com.anes.tv.data.CategoryPrefs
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
private const val CAT_EDIT = "__edit"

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
    onRadio: () -> Unit = {},
    onFavLists: () -> Unit = {},
    /** Set by the guide style, whose side rail replaces the main menu and the top tabs. */
    forced: HomeSection? = null,
) {
    val palette = LocalPalette.current
    var menuSection by rememberSaveable { mutableStateOf(HomeSection.MENU) }
    val section = forced ?: menuSection
    var category by rememberSaveable(forced) { mutableStateOf(CAT_ALL) }
    var query by rememberSaveable(forced) { mutableStateOf("") }
    val active by vm.active.collectAsStateWithLifecycle()

    BackHandler(enabled = forced == null && section != HomeSection.MENU) { menuSection = HomeSection.MENU }

    LaunchedEffect(section, active) { section.kind()?.let { vm.load(it) } }

    val go: (HomeSection, String) -> Unit = { s, c ->
        menuSection = s
        category = c
        query = ""
    }

    Box(Modifier.fillMaxSize().background(if (LocalUiStyle.current == "horizon") SolidColor(night) else Brush.verticalGradient(palette.homeGrad))) {
        if (section == HomeSection.MENU) {
            HomeMenu(vm, go, onServers, onSettings, onExit, onPlay, onSearch, onDownloads, onDiagnostics, onRadio, onFavLists)
        } else {
            HomeBrowser(
                vm = vm, section = section, category = category, query = query, onSettings = onSettings,
                onSection = { go(it, CAT_ALL) }, onCategory = { category = it }, onQuery = { query = it },
                onServers = onServers, onOpenSeries = onOpenSeries, onPlay = onPlay,
                isXtream = active?.type == ProfileType.XTREAM, hasServer = active != null,
                hasVod = active?.type == ProfileType.XTREAM || active?.type == ProfileType.M3U_URL || active?.type == ProfileType.M3U_FILE,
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
    val home: HomeSection? = null,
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
    onRadio: () -> Unit,
    onFavLists: () -> Unit,
) {
    val ctx = LocalContext.current
    val active by vm.active.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val last = history.firstOrNull()
    val version = remember {
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty() } catch (e: Exception) { "" }
    }

    val live = Tile(Icons.Outlined.LiveTv, stringResource(R.string.tab_live), big = true, hue = 265, home = HomeSection.LIVE) { LastSection.value = HomeSection.LIVE; go(HomeSection.LIVE, CAT_ALL) }
    val movies = Tile(Icons.Outlined.Movie, stringResource(R.string.tab_movies), home = HomeSection.MOVIES) { LastSection.value = HomeSection.MOVIES; go(HomeSection.MOVIES, CAT_ALL) }
    val series = Tile(Icons.Outlined.VideoLibrary, stringResource(R.string.tab_series), home = HomeSection.SERIES) { LastSection.value = HomeSection.SERIES; go(HomeSection.SERIES, CAT_ALL) }
    val favorites = Tile(Icons.Outlined.StarBorder, stringResource(R.string.tab_favorites)) { onFavLists() }
    val radioBig = Tile(Icons.Outlined.Radio, stringResource(R.string.tile_radio), hue = 200, onClick = onRadio)
    val server = Tile(Icons.Outlined.Storage, stringResource(R.string.tile_server), hue = 210, onClick = onServers)
    val search = Tile(Icons.Outlined.Search, stringResource(R.string.action_search), flat = true, onClick = onSearch)
    val downloads = Tile(Icons.Outlined.FileDownload, stringResource(R.string.tile_downloads), flat = true, hue = 330, onClick = onDownloads)
    val diagnostics = Tile(Icons.Outlined.MonitorHeart, stringResource(R.string.tile_diagnostics), flat = true, onClick = onDiagnostics)
    val radio = Tile(Icons.Outlined.Radio, stringResource(R.string.tile_radio), flat = true, onClick = onRadio)
    val settings = Tile(Icons.Outlined.Settings, stringResource(R.string.action_settings), flat = true, hue = 50, onClick = onSettings)
    val reloadLabel = when (ctx.resources.configuration.locale.language) {
        "ar" -> "تحديث"
        "fr" -> "Actualiser"
        else -> "Update"
    }
    val reload = Tile(Icons.Outlined.Sync, reloadLabel, flat = true, hue = 160) { vm.reload() }
    val exit = Tile(Icons.Outlined.PowerSettingsNew, stringResource(R.string.tile_exit), flat = true, hue = 0, onClick = onExit)

    if (LocalUiStyle.current != "classic") {
        val resume = last?.let { channel ->
            Tile(Icons.Default.History, stringResource(R.string.last_channel) + ": " + channel.name) {
                onPlay(listOf(channel), 0)
            }
        }
        val shortcuts = listOf(search)
        val destinations = listOf(movies, series, radio, favorites)
        val tools = listOf(server, downloads, reload, diagnostics, settings, exit)
        if (LocalUiStyle.current == "premium" || LocalUiStyle.current == "cinema") PremiumMenu(active?.name, live, shortcuts, destinations, resume, tools)
        else HorizonMenu(active?.name, live, shortcuts, destinations, resume, tools)
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        val compact = maxHeight < 430.dp
        val body = if (wide) Modifier.fillMaxSize().verticalScroll(rememberScrollState()).height(maxOf(maxHeight, 302.dp)) else Modifier.fillMaxSize()
        Column(body) {
            // header: last channel chip + server name, then the logo
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (last != null) {
                    TvCard({ onPlay(listOf(last), 0) }, shape = RoundedCornerShape(20.dp), background = PanelBg, modifier = Modifier.weight(1f, fill = false)) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(Icons.Default.History, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.last_channel) + ": " + last.name,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp,
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (compact) {
                    Image(painterResource(R.drawable.logo), null, Modifier.size(40.dp))
                    Spacer(Modifier.width(10.dp))
                }
                WeatherChip()
                Spacer(Modifier.width(8.dp))
                HeaderIcon(Icons.Outlined.Search, stringResource(R.string.action_search), onSearch)
                Spacer(Modifier.width(8.dp))
                HeaderIcon(Icons.Outlined.StarBorder, stringResource(R.string.tab_favorites)) { onFavLists() }
                Spacer(Modifier.width(8.dp))
                HeaderIcon(Icons.Outlined.FileDownload, stringResource(R.string.tile_downloads), onDownloads)
                Spacer(Modifier.width(12.dp))
                active?.let { Text(it.name, Modifier.width(64.dp), overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onBackground.copy(alpha = .72f), fontSize = 12.sp, maxLines = 1) }
            }
            if (!compact) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.logo), null, Modifier.size(68.dp))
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
                    Column(Modifier.weight(4f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(diagnostics, settings, reload, exit).forEach { MenuTile(it, Modifier.weight(1f).fillMaxWidth()) }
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
                    items(listOf(live, movies, series, radioBig, server, diagnostics, settings, reload, exit)) { t ->
                        MenuTile(t, Modifier.aspectRatio(1.5f))
                    }
                }
            }
            if (!compact) Text(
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
    val fill = when {
        t.flat -> Brush.linearGradient(listOf(PanelBg, PanelBg))
        else -> Brush.linearGradient(p.tileGrad)
    }
    BoxWithConstraints(
        modifier
            .then(if (t.home == LastSection.value) Modifier.homeFocus() else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(fill)
            .border(if (focused) 2.5.dp else 1.dp, if (focused) p.accent2 else Color(0x1FFFFFFF), shape)
            .clickable(onClick = t.onClick),
        contentAlignment = Alignment.Center,
    ) {
        val short = maxHeight < 84.dp
        val iconSize = when {
            t.flat -> 20.dp
            t.big -> minOf(62.dp, maxHeight * .4f)
            short -> 22.dp
            else -> 30.dp
        }
        if (t.flat || (short && !t.big)) {
            Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(t.icon, null, Modifier.size(iconSize), tint = Color.White)
                Spacer(Modifier.width(6.dp))
                Text(t.label, Modifier.weight(1f, fill = false), color = Color.White, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                AppIcon(t.icon, null, Modifier.size(iconSize), tint = Color.White)
                Spacer(Modifier.height(if (t.big) 8.dp else 4.dp))
                Text(
                    t.label, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontSize = if (t.big) 19.sp else 14.sp, lineHeight = if (t.big) 26.sp else 20.sp,
                    color = Color.White, fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

// ============================ browser (tabs + 3 panes) ============================

@Composable
private fun HomeBrowser(
    vm: MainViewModel,
    onSettings: () -> Unit,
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
    hasVod: Boolean = isXtream,
) {
    val kind = section.kind() ?: Kind.LIVE
    val sections by vm.sections.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val sec = sections[kind]

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 640.dp
        if (section == HomeSection.LIVE && vm.repo.store.silverLive && LocalUiStyle.current != "guide" && hasServer && sec != null && sec.items.isNotEmpty()) {
            Column(Modifier.fillMaxSize().background(silverCanvas).padding(horizontal = 12.dp)) {
                SilverHeader(query, onQuery, onSettings, onSection)
                Panes(vm, section, sec.items, favorites, history, category, onCategory, query, wide, onOpenSeries, onPlay, silver = true)
            }
            return@BoxWithConstraints
        }
        Column(Modifier.fillMaxSize()) {
            if (LocalUiStyle.current == "guide") {
                // The side rail replaces the tabs.
            } else if (LocalUiStyle.current != "classic") {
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
                (kind == Kind.SERIES && !isXtream) || (kind == Kind.VOD && !hasVod) -> MessageBox(stringResource(R.string.section_unavailable))
                sec == null || (sec.loading && sec.items.isEmpty()) -> LoadingPercentBox(sec?.progress)
                sec.error != null && sec.items.isEmpty() ->
                    MessageBox(sec.error, action = stringResource(R.string.retry) to { vm.load(kind, force = true) })
                else -> Column(Modifier.fillMaxSize()) {
                    if (sec.loading) {
                        val pct = sec.progress
                        if (pct != null) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                LinearProgressIndicator(progress = { pct.coerceIn(0, 100) / 100f }, modifier = Modifier.weight(1f).height(3.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("${pct}%", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp))
                        }
                    }
                    Panes(vm, section, sec.items, favorites, history, category, onCategory, query, wide, onOpenSeries, onPlay)
                }
            }
        }
    }
}

@Composable
private fun TopTabs(section: HomeSection, onSection: (HomeSection) -> Unit, query: String, onQuery: (String) -> Unit, wide: Boolean) {
    if (LocalUiStyle.current != "classic") {
        val highlight = if (LocalUiStyle.current == "premium") champagne else if (LocalUiStyle.current == "cinema") cinemaRed else aqua
        val tabs = listOf(R.string.tab_home, R.string.tab_live, R.string.tab_movies, R.string.tab_series)
        @Composable fun Buttons(modifier: Modifier) {
            Row(modifier, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                tabs.forEachIndexed { i, label ->
                    val target = HomeSection.values()[i]
                    TvCard({ onSection(target) }, Modifier.weight(1f).height(48.dp), selected = section == target, shape = RoundedCornerShape(12.dp)) {
                        Text(stringResource(label), Modifier.align(Alignment.Center), color = if (section == target) highlight else Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        AppIcon(Icons.Default.Search, null, Modifier.size(20.dp))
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
    silver: Boolean = false,
) {
    val lblRecent = stringResource(R.string.cat_recent)
    val lblAll = stringResource(R.string.all_categories)
    val lblFav = stringResource(R.string.tab_favorites)

    val favs = remember(favorites, section) { favorites.filter { it.homeSection() == section } }
    val hist = remember(history, section) { history.filter { it.homeSection() == section } }
    val favKeys = remember(favorites) { favorites.map { it.favKey }.toSet() }
    // ---- the user's edits: package order / language-first, hidden and moved items
    val kind = section.kind() ?: Kind.LIVE
    val prefsByKind by vm.categoryPrefs.collectAsStateWithLifecycle()
    val prefs = prefsByKind[kind] ?: CategoryPrefs()
    val lang = vm.repo.store.language
    val edited = remember(items, prefs) { CategoryOrganizer.applyItemEdits(items, prefs) }
    val counts = remember(edited) { edited.groupingBy { it.group }.eachCount() }
    val names = remember(edited, prefs, lang) {
        CategoryOrganizer.orderedNames(CategoryOrganizer.serverOrder(edited), prefs, lang)
    }
    val lblEdit = "✎ " + pick(lang, "تعديل الباقات", "Edit packages", "Modifier les paquets")
    val cats = remember(names, counts, prefs, favs.size, hist.size, edited.size, lblRecent, lblAll, lblFav, lblEdit) {
        buildList<Triple<String, String, Int>> {
            add(Triple(CAT_RECENT, lblRecent, hist.size))
            add(Triple(CAT_ALL, lblAll, edited.size))
            add(Triple(CAT_FAV, lblFav, favs.size))
            add(Triple(CAT_EDIT, lblEdit, -1)) // count -1: shown without a number
            names.forEach { g -> add(Triple(g, CategoryOrganizer.label(g, prefs), counts[g] ?: 0)) }
        }
    }
    var editor by remember { mutableStateOf(false) }
    var itemEdit by remember { mutableStateOf<Channel?>(null) }
    val pickCategory: (String) -> Unit = { id -> if (id == CAT_EDIT) editor = true else onCategory(id) }
    // A package that was hidden or emptied while selected: go back to "All".
    LaunchedEffect(names, category) {
        if (category !in setOf(CAT_ALL, CAT_FAV, CAT_RECENT) && category !in names) onCategory(CAT_ALL)
    }
    if (editor) CategoryEditorDialog(vm, kind, items, names, counts, prefs, lang) { editor = false }
    itemEdit?.let { picked ->
        val original = items.firstOrNull { it.favKey == picked.favKey }?.group ?: picked.group
        ItemEditDialog(vm, kind, picked, original, names, picked.favKey in favorites.map { it.favKey }.toSet(), lang) { itemEdit = null }
    }
    val base = remember(edited, category, favs, hist) {
        when (category) {
            CAT_ALL -> edited
            CAT_FAV -> favs
            CAT_RECENT -> hist
            else -> edited.filter { it.group == category }
        }
    }
    val shown = remember(base, query) {
        val q = query.trim()
        if (q.isEmpty()) base else base.filter { it.name.contains(q, ignoreCase = true) }
    }
    var selKey by remember(section, category) { mutableStateOf<String?>(null) }
    val cur = shown.firstOrNull { it.favKey == selKey } ?: shown.firstOrNull()
    if (cur?.kind == Kind.LIVE) {
        androidx.compose.runtime.DisposableEffect(shown, section, category) {
            val unsubscribe = com.anes.tv.LiveTransfer.listen { channel ->
                val match = shown.firstOrNull { it.kind == Kind.LIVE && it.url == channel.url }
                if (match != null) selKey = match.favKey
                match != null
            }
            onDispose { unsubscribe() }
        }
    }

    fun play(ch: Channel, index: Int) {
        when (ch.kind) {
            Kind.SERIES -> onOpenSeries(ch)
            Kind.VOD -> onPlay(listOf(ch), 0)
            Kind.LIVE -> onPlay(shown, index)
        }
    }

    if (silver) {
        SilverChannels(vm, cats, category, pickCategory, shown, cur, favKeys, wide,
            select = { selKey = it.favKey }, play = ::play)
        return
    }
    if (LocalUiStyle.current == "guide") {
        GuideBrowser(cats, category, pickCategory, shown, cur, wide,
            select = { selKey = it.favKey }, play = ::play, edit = { itemEdit = it }) { item, modifier ->
            Preview(vm, item, item.favKey in favKeys,
                onPlay = { play(item, shown.indexOf(item).coerceAtLeast(0)) }, modifier = modifier)
        }
        return
    }
    if (LocalUiStyle.current == "premium" || LocalUiStyle.current == "cinema") {
        androidx.compose.runtime.key(section) {
            PremiumBrowser(cats, category, pickCategory, shown, cur, favKeys, wide,
                select = { selKey = it.favKey }, play = ::play, favorite = { itemEdit = it }) { item, modifier ->
                Preview(vm, item, item.favKey in favKeys,
                    onPlay = { play(item, shown.indexOf(item).coerceAtLeast(0)) }, modifier = modifier)
            }
        }
        return
    }
    if (!wide && cur?.kind == Kind.LIVE) {
        LivePreview(cur, Modifier.fillMaxWidth().fillMaxHeight(.4f)) {
            play(cur, shown.indexOf(cur).coerceAtLeast(0))
        }
    }
    if (LocalUiStyle.current == "horizon") {
        Row(Modifier.fillMaxSize().background(night).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            androidx.compose.runtime.key(section) {
                LazyColumn(Modifier.width(if (wide) 180.dp else 108.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(cats.size) { i ->
                        val (id, label, count) = cats[i]
                        TvCard({ pickCategory(id) }, Modifier.fillMaxWidth().height(48.dp), selected = id == category, shape = RoundedCornerShape(10.dp)) {
                            Row(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(label, Modifier.weight(1f), fontSize = 14.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = if (id == category) aqua else Color.White)
                                if (count >= 0) Text(count.toString(), Modifier.padding(start = 3.dp), fontSize = 13.sp, color = aqua)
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
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val active = live && ch.favKey == cur?.favKey
                            TvCard({ if (live && !active) selKey = ch.favKey else play(ch, i) }, Modifier.weight(1f), selected = active, onLongClick = { itemEdit = ch }, shape = RoundedCornerShape(10.dp)) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                RemoteImage(ch.logo, Modifier.width(38.dp).height(if (live) 38.dp else 48.dp).clip(RoundedCornerShape(6.dp)), if (live) ContentScale.Fit else ContentScale.Crop, kindIcon(ch.kind))
                                Text(ch.name, Modifier.weight(1f), color = Color.White, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (ch.favKey in favKeys) AppIcon(Icons.Default.Star, stringResource(R.string.tab_favorites), Modifier.size(18.dp), tint = aqua)
                            }
                            }
                            if (ch.kind == Kind.VOD) CcAiButton(ch, expanded = wide)
                            if (ch.kind == Kind.VOD) MediaDownload(ch, expanded = wide)
                        }
                    }
                }
            }
            if (wide && cur?.kind == Kind.LIVE) {
                LivePreview(cur, Modifier.weight(1.1f).fillMaxHeight()) {
                    play(cur, shown.indexOf(cur).coerceAtLeast(0))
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
                TvCard({ pickCategory(key) }, Modifier.fillMaxWidth().padding(vertical = 2.dp), shape = RectangleShape, background = if (on) CatOn else PanelBg) {
                    Row(Modifier.padding(horizontal = if (wide) 12.dp else 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontSize = if (wide) 12.5.sp else 11.sp, color = if (on) Gold else MaterialTheme.colorScheme.onSurface,
                        )
                        if (count >= 0) Text("$count", fontSize = if (wide) 11.sp else 10.sp, color = if (on) Gold else Color(0xB3FFFFFF))
                    }
                }
            }
        }
        Box(Modifier.width(2.dp).fillMaxHeight().background(Divider))

        // ---- content browser: the interface style decides the look for live, movies and series alike
        LazyColumn(
            Modifier.weight(if (wide) 4f else 1f).fillMaxHeight(),
            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            itemsIndexed(shown) { i, ch ->
                val on = cur != null && ch.favKey == cur.favKey
                TvCard(
                    onClick = { if ((!wide && ch.kind != Kind.LIVE) || on) play(ch, i) else selKey = ch.favKey },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    onLongClick = { itemEdit = ch },
                    shape = RoundedCornerShape(12.dp),
                    background = if (on) Color(0x663A5273) else PanelBg,
                ) {
                    Row(Modifier.padding(horizontal = 9.dp).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", Modifier.width(28.dp), fontSize = 12.sp, color = if (on) Gold else Color(0xB3FFFFFF), maxLines = 1)
                        RemoteImage(ch.logo, Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x42000000)), fallback = kindIcon(ch.kind))
                        Spacer(Modifier.width(10.dp))
                        Text(ch.name, Modifier.weight(1f), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = if (on) Gold else MaterialTheme.colorScheme.onSurface)
                        if (ch.favKey in favKeys) AppIcon(Icons.Default.Star, null, Modifier.size(16.dp), tint = Gold)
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
    val guide by vm.downloadedEpg.collectAsStateWithLifecycle()
    LaunchedEffect(ch.favKey, guide) {
        delay(300) // don't hit the server while the user is still scrolling with the remote
        vm.loadEpg(ch)
    }
    val epg = if (epgState.first == ch.favKey) epgState.second else emptyList()
    val nowMs = System.currentTimeMillis()
    val now = epg.firstOrNull { it.startSec * 1000 <= nowMs && nowMs < it.endSec * 1000 }
    val next = now?.let { n -> epg.firstOrNull { it.startSec >= n.endSec } }

    Column(modifier, horizontalAlignment = Alignment.Start) {
        if (ch.kind == Kind.LIVE) {
            LivePreview(ch, Modifier.fillMaxWidth().weight(1f), onPlay)
        } else Box(
            Modifier.fillMaxWidth().weight(1f).background(Color.Black).clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            if (ch.logo.isNotBlank()) {
                RemoteImage(ch.logo, Modifier.fillMaxSize().padding(18.dp), ContentScale.Fit, kindIcon(ch.kind))
            }
            AppIcon(Icons.Default.PlayCircleFilled, null, Modifier.size(56.dp), tint = Color(0xB3FFFFFF))
        }
        Column(
            Modifier.fillMaxWidth().background(Color(0x42000000)).padding(8.dp),
        ) {
            Text(ch.name, fontSize = 16.sp, lineHeight = 21.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            if (now != null) {
                Text("${channelTime(now.startSec)} – ${channelTime(now.endSec)}   ${now.title}", color = Color(0xB3FFFFFF))
                Spacer(Modifier.height(6.dp))
                val frac = ((nowMs - now.startSec * 1000f) / ((now.endSec - now.startSec) * 1000f)).coerceIn(0f, 1f)
                LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().height(3.dp))
            }
            if (next != null) {
                Text(
                    stringResource(R.string.next_label) + " " + channelTime(next.startSec) + "  " + next.title,
                    Modifier.padding(top = 6.dp), color = Color(0x8AFFFFFF), fontSize = 12.sp,
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ActionButton(Icons.Default.PlayArrow, stringResource(R.string.play), filled = true, onClick = onPlay)
                if (ch.kind == Kind.VOD) CcAiButton(ch, expanded = true)
                if (ch.kind == Kind.VOD) MediaDownload(ch, expanded = true)
                ActionButton(
                    if (fav) Icons.Default.Star else Icons.Default.StarBorder,
                    stringResource(if (fav) R.string.fav_remove else R.string.fav_add),
                    filled = false,
                ) { vm.toggleFavorite(ch) }
            }
        }
    }
}

internal fun channelTime(epochSec: Long): String {
    val c = java.util.Calendar.getInstance().apply { timeInMillis = epochSec * 1000 }
    return "%02d:%02d".format(java.util.Locale.US, c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE))
}

@Composable
private fun HeaderIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    TvCard(onClick = onClick, modifier = Modifier.size(40.dp), shape = CircleShape, background = PanelBg) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AppIcon(icon, description, Modifier.size(20.dp))
        }
    }
}
