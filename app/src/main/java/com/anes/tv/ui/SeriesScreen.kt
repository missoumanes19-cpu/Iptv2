package com.anes.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.widget.Toast
import com.anes.tv.MainViewModel
import com.anes.tv.R
import com.anes.tv.data.Channel
import com.anes.tv.data.Kind
import com.anes.tv.features.DownloadQueue

/**
 * Series page. The whole page is one scrollable list (header, seasons and episodes), so the episodes
 * are never pushed below the visible area. Each interface style has its own arrangement of the same content.
 */
@Composable
fun SeriesScreen(vm: MainViewModel, onBack: () -> Unit, onPlay: (List<Channel>, Int) -> Unit) {
    val state by vm.seriesState.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val s = state ?: return
    val context = LocalContext.current
    val isFav = favorites.any { it.favKey == s.series.favKey }
    val style = LocalUiStyle.current

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(s.series.name, onBack)
        when {
            s.loading -> {
                SeriesHeader(s.series.name, s.series.logo, isFav) { vm.toggleFavorite(s.series) }
                LoadingBox()
            }
            s.error != null -> {
                SeriesHeader(s.series.name, s.series.logo, isFav) { vm.toggleFavorite(s.series) }
                MessageBox(s.error, action = stringResource(R.string.retry) to { vm.openSeries(s.series) })
            }
            s.episodes.isEmpty() -> {
                SeriesHeader(s.series.name, s.series.logo, isFav) { vm.toggleFavorite(s.series) }
                MessageBox(stringResource(R.string.no_episodes))
            }
            else -> {
                val seasons = remember(s.episodes) { s.episodes.map { it.group }.distinct() }
                var picked by rememberSaveable { mutableStateOf<String?>(null) }
                val season = picked?.takeIf { it in seasons } ?: seasons.first()
                val eps = remember(s.episodes, season) { s.episodes.filter { it.group == season } }
                val onPick: (String) -> Unit = { picked = it }
                val onFav: () -> Unit = { vm.toggleFavorite(s.series) }
                val onDownload: (Channel) -> Unit = { ep ->
                    val result = runCatching { DownloadQueue.enqueue(ep.name, ep.url) }
                    val msg = when {
                        result.isFailure -> result.exceptionOrNull()?.message ?: "تعذر بدء التنزيل"
                        result.getOrNull() == true -> "أُضيفت الحلقة إلى التنزيلات"
                        else -> "الحلقة موجودة في التنزيلات"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
                val isEpFav: (Channel) -> Boolean = { ep -> favorites.any { it.favKey == ep.favKey } }
                val toggleEp: (Channel) -> Unit = { ep -> vm.toggleFavorite(ep) }

                Box(Modifier.fillMaxWidth().weight(1f)) {
                when (style) {
                    "wall" -> SeriesWall(s.series.name, s.series.logo, isFav, onFav, seasons, season, onPick, eps, isEpFav, toggleEp, onPlay, onDownload)
                    "guide" -> SeriesGuide(s.series.name, s.series.logo, isFav, onFav, seasons, season, onPick, eps, isEpFav, toggleEp, onPlay, onDownload)
                    "console" -> SeriesConsole(s.series.name, s.series.logo, isFav, onFav, seasons, season, onPick, eps, isEpFav, toggleEp, onPlay, onDownload)
                    else -> SeriesList(s.series.name, s.series.logo, isFav, onFav, seasons, season, onPick, eps, isEpFav, toggleEp, onPlay, onDownload)
                }
                }
            }
        }
    }
}

@Composable
private fun SeriesHeader(name: String, logo: String, fav: Boolean, onFav: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = responsiveDp(12.dp, 18.dp, 32.dp, 44.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RemoteImage(
            logo,
            Modifier.size(width = responsiveDp(72.dp, 100.dp, 148.dp, 180.dp), height = responsiveDp(108.dp, 150.dp, 222.dp, 270.dp))
                .clip(RoundedCornerShape(10.dp)),
            ContentScale.Crop, kindIcon(Kind.SERIES),
        )
        Spacer(Modifier.width(responsiveDp(12.dp, 16.dp, 24.dp, 32.dp)))
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
        TvCard(onFav, shape = CircleShape) {
            SkinIcon(
                if (fav) Icons.Default.Star else Icons.Default.StarBorder, null,
                Modifier.padding(10.dp).size(26.dp), tint = Gold,
            )
        }
    }
}

@Composable
private fun SeasonChips(seasons: List<String>, season: String, onPick: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        seasons.forEach { name -> NavChip(name, null, name == season) { onPick(name) } }
    }
}

/** Default style: header, season chips and the episode rows in one list. */
@Composable
private fun SeriesList(
    name: String, logo: String, fav: Boolean, onFav: () -> Unit,
    seasons: List<String>, season: String, onPick: (String) -> Unit,
    eps: List<Channel>, isEpFav: (Channel) -> Boolean, toggleEp: (Channel) -> Unit,
    onPlay: (List<Channel>, Int) -> Unit, onDownload: (Channel) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item { SeriesHeader(name, logo, fav, onFav) }
        item { SeasonChips(seasons, season, onPick) }
        itemsIndexed(eps) { i, ep ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    ChannelRow(ep, isEpFav(ep), { onPlay(eps, i) }, { toggleEp(ep) })
                }
                IconButton(onClick = { onDownload(ep) }) {
                    SkinIcon(Icons.Default.Download, contentDescription = "تنزيل الحلقة", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

/** "wall": poster header and season chips, then episode tiles with a still image in a grid. */
@Composable
private fun SeriesWall(
    name: String, logo: String, fav: Boolean, onFav: () -> Unit,
    seasons: List<String>, season: String, onPick: (String) -> Unit,
    eps: List<Channel>, isEpFav: (Channel) -> Boolean, toggleEp: (Channel) -> Unit,
    onPlay: (List<Channel>, Int) -> Unit, onDownload: (Channel) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = responsiveDp(190.dp, 230.dp, 300.dp, 340.dp)),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { SeriesHeader(name, logo, fav, onFav) }
        item(span = { GridItemSpan(maxLineSpan) }) { SeasonChips(seasons, season, onPick) }
        gridItemsIndexed(eps) { i, ep ->
            TvCard({ onPlay(eps, i) }, shape = RoundedCornerShape(16.dp), onLongClick = { toggleEp(ep) }) {
                Column {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color(0xFF171D28))) {
                        RemoteImage(ep.logo, Modifier.fillMaxSize(), ContentScale.Crop, kindIcon(Kind.VOD))
                        Box(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(60.dp)
                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD000000)))),
                        )
                        Text(
                            "${i + 1}", Modifier.align(Alignment.TopStart).padding(8.dp),
                            color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        )
                        if (isEpFav(ep)) {
                            SkinIcon(Icons.Default.Star, null, Modifier.align(Alignment.TopEnd).padding(8.dp).size(18.dp), tint = Gold)
                        }
                        Box(
                            Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(CircleShape)
                                .background(Color(0xCC111111)).clickable { onDownload(ep) }.padding(7.dp),
                        ) { SkinIcon(Icons.Default.Download, "تنزيل", Modifier.size(16.dp), tint = Color.White) }
                    }
                    Text(
                        ep.name, Modifier.fillMaxWidth().padding(10.dp),
                        maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/** "guide": numbered episode rows; the seasons are a vertical list of labels above them. */
@Composable
private fun SeriesGuide(
    name: String, logo: String, fav: Boolean, onFav: () -> Unit,
    seasons: List<String>, season: String, onPick: (String) -> Unit,
    eps: List<Channel>, isEpFav: (Channel) -> Boolean, toggleEp: (Channel) -> Unit,
    onPlay: (List<Channel>, Int) -> Unit, onDownload: (Channel) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { SeriesHeader(name, logo, fav, onFav) }
        item { SeasonChips(seasons, season, onPick) }
        itemsIndexed(eps) { i, ep ->
            TvCard(
                { onPlay(eps, i) },
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 64.dp),
                shape = RoundedCornerShape(8.dp),
                onLongClick = { toggleEp(ep) },
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${i + 1}", Modifier.width(40.dp),
                        fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0x99FFFFFF), maxLines = 1,
                    )
                    Text(ep.name, Modifier.weight(1f), fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (isEpFav(ep)) SkinIcon(Icons.Default.Star, null, Modifier.size(16.dp), tint = Gold)
                    IconButton(onClick = { onDownload(ep) }) {
                        SkinIcon(Icons.Default.Download, contentDescription = "تنزيل الحلقة", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

/** "console": seasons and the show on the left, episodes on the right. */
@Composable
private fun SeriesConsole(
    name: String, logo: String, fav: Boolean, onFav: () -> Unit,
    seasons: List<String>, season: String, onPick: (String) -> Unit,
    eps: List<Channel>, isEpFav: (Channel) -> Boolean, toggleEp: (Channel) -> Unit,
    onPlay: (List<Channel>, Int) -> Unit, onDownload: (Channel) -> Unit,
) {
    Row(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.width(responsiveDp(260.dp, 300.dp, 380.dp, 420.dp)).fillMaxHeight(),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { SeriesHeader(name, logo, fav, onFav) }
            items(seasons) { label ->
                TvCard(
                    { onPick(label) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(56.dp),
                    shape = RoundedCornerShape(14.dp), selected = label == season,
                ) {
                    Text(label, Modifier.padding(horizontal = 16.dp).fillMaxSize(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontWeight = if (label == season) FontWeight.Bold else FontWeight.Normal, color = if (label == season) Gold else Color.Unspecified)
                }
            }
        }
        Box(Modifier.width(2.dp).fillMaxHeight().background(Color(0x3DFFFFFF)))
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(eps) { i, ep ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        CompactEpisode(ep, i, isEpFav(ep), { onPlay(eps, i) }, { toggleEp(ep) })
                    }
                    IconButton(onClick = { onDownload(ep) }) {
                        SkinIcon(Icons.Default.Download, contentDescription = "تنزيل الحلقة", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

/** Compact episode row: small still on the left, name and number on the right. */
@Composable
private fun CompactEpisode(ep: Channel, index: Int, fav: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    TvCard(onClick, Modifier.fillMaxWidth().height(72.dp), shape = RoundedCornerShape(12.dp), onLongClick = onLongClick) {
        Row(Modifier.fillMaxSize().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            RemoteImage(
                ep.logo,
                Modifier.size(width = 102.dp, height = 56.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF171D28)),
                ContentScale.Crop, kindIcon(Kind.VOD),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(ep.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text("الحلقة ${index + 1}", fontSize = 12.sp, color = Color(0xB3FFFFFF))
            }
            if (fav) SkinIcon(Icons.Default.Star, null, Modifier.size(18.dp), tint = Gold)
        }
    }
}
