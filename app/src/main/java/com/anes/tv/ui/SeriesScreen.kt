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
 * are never pushed below the visible area.
 */
@Composable
fun SeriesScreen(vm: MainViewModel, onBack: () -> Unit, onPlay: (List<Channel>, Int) -> Unit) {
    val state by vm.seriesState.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val s = state ?: return
    val context = LocalContext.current
    val isFav = favorites.any { it.favKey == s.series.favKey }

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
                SeriesList(s.series.name, s.series.logo, isFav, onFav, seasons, season, onPick, eps, isEpFav, toggleEp, onPlay, onDownload)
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
