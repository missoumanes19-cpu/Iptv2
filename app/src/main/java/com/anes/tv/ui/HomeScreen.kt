package com.anes.tv.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anes.tv.MainViewModel
import com.anes.tv.R
import com.anes.tv.Section
import com.anes.tv.data.Channel
import com.anes.tv.data.Kind
import com.anes.tv.data.ProfileType

private enum class HomeTab(@StringRes val label: Int, val icon: ImageVector, val kind: Kind?) {
    LIVE(R.string.tab_live, Icons.Default.LiveTv, Kind.LIVE),
    MOVIES(R.string.tab_movies, Icons.Default.Movie, Kind.VOD),
    SERIES(R.string.tab_series, Icons.Default.VideoLibrary, Kind.SERIES),
    FAVORITES(R.string.tab_favorites, Icons.Default.Star, null),
}

@Composable
fun HomeScreen(
    vm: MainViewModel,
    onSearch: () -> Unit,
    onServers: () -> Unit,
    onSettings: () -> Unit,
    onOpenSeries: (Channel) -> Unit,
    onPlay: (List<Channel>, Int) -> Unit,
) {
    val active by vm.active.collectAsStateWithLifecycle()
    val sections by vm.sections.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }

    val isXtream = active?.type == ProfileType.XTREAM
    val tabs = remember(isXtream) {
        if (isXtream) HomeTab.entries.toList() else listOf(HomeTab.LIVE, HomeTab.FAVORITES)
    }
    val current = tabs.getOrElse(tabIndex) { tabs.first() }
    val favKeys = remember(favorites) { favorites.map { it.favKey }.toSet() }

    LaunchedEffect(current, active) { current.kind?.let { vm.load(it) } }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("ANES TV", style = MaterialTheme.typography.titleLarge, color = Accent, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            tabs.forEachIndexed { i, t ->
                NavChip(stringResource(t.label), t.icon, selected = t == current) { tabIndex = i }
            }
            Spacer(Modifier.width(16.dp))
            NavChip(null, Icons.Default.Search, false) { onSearch() }
            NavChip(null, Icons.Default.Refresh, false) { current.kind?.let { vm.load(it, force = true) } }
            NavChip(null, Icons.Default.Dns, false) { onServers() }
            NavChip(null, Icons.Default.Settings, false) { onSettings() }
        }

        val onToggleFav: (Channel) -> Unit = { vm.toggleFavorite(it) }
        when {
            current == HomeTab.FAVORITES -> {
                if (favorites.isEmpty()) {
                    MessageBox(stringResource(R.string.tab_favorites), stringResource(R.string.favorites_empty))
                } else {
                    ChannelGrid(Kind.LIVE, favorites, favKeys, onToggleFav, onOpenSeries, onPlay)
                }
            }
            active == null -> MessageBox(
                stringResource(R.string.no_server_title),
                stringResource(R.string.no_server_body),
                stringResource(R.string.action_servers) to onServers,
            )
            else -> {
                val kind = current.kind ?: Kind.LIVE
                ContentPane(
                    kind = kind,
                    section = sections[kind] ?: Section(loading = true),
                    favKeys = favKeys,
                    onRefresh = { vm.load(kind, force = true) },
                    onToggleFav = onToggleFav,
                    onOpenSeries = onOpenSeries,
                    onPlay = onPlay,
                )
            }
        }
    }
}

@Composable
private fun ContentPane(
    kind: Kind,
    section: Section,
    favKeys: Set<String>,
    onRefresh: () -> Unit,
    onToggleFav: (Channel) -> Unit,
    onOpenSeries: (Channel) -> Unit,
    onPlay: (List<Channel>, Int) -> Unit,
) {
    when {
        section.loading && section.items.isEmpty() -> LoadingBox()
        section.error != null && section.items.isEmpty() ->
            MessageBox(section.error, action = stringResource(R.string.retry) to onRefresh)
        else -> {
            var cat by rememberSaveable(kind) { mutableStateOf<String?>(null) }
            val groups = remember(section.items) { section.items.map { it.group }.distinct() }
            LaunchedEffect(groups) { if (cat != null && cat !in groups) cat = null }
            val shown = remember(section.items, cat) {
                val c = cat
                if (c == null) section.items else section.items.filter { it.group == c }
            }
            Column {
                if (section.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item { NavChip(stringResource(R.string.all_categories), null, cat == null) { cat = null } }
                    items(groups.size) { i ->
                        val g = groups[i]
                        NavChip(g, null, cat == g) { cat = g }
                    }
                }
                ChannelGrid(kind, shown, favKeys, onToggleFav, onOpenSeries, onPlay)
            }
        }
    }
}

/** Shared grid: poster cards for movies/series, wide rows for live channels and mixed lists. */
@Composable
fun ChannelGrid(
    kind: Kind,
    items: List<Channel>,
    favKeys: Set<String>,
    onToggleFav: (Channel) -> Unit,
    onOpenSeries: (Channel) -> Unit,
    onPlay: (List<Channel>, Int) -> Unit,
) {
    val poster = kind != Kind.LIVE
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (poster) 130.dp else 300.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // No stable keys on purpose: M3U playlists often contain duplicate ids/urls.
        itemsIndexed(items) { i, ch ->
            val click = {
                when (ch.kind) {
                    Kind.SERIES -> onOpenSeries(ch)
                    Kind.VOD -> onPlay(listOf(ch), 0)
                    Kind.LIVE -> onPlay(items, i)
                }
            }
            val fav = ch.favKey in favKeys
            if (poster) PosterCard(ch, fav, click, { onToggleFav(ch) })
            else ChannelRow(ch, fav, click, { onToggleFav(ch) })
        }
    }
}
