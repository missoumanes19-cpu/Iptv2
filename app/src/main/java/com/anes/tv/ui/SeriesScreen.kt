package com.anes.tv.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anes.tv.MainViewModel
import com.anes.tv.R
import com.anes.tv.data.Channel
import com.anes.tv.data.Kind

@Composable
fun SeriesScreen(vm: MainViewModel, onBack: () -> Unit, onPlay: (List<Channel>, Int) -> Unit) {
    val state by vm.seriesState.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val s = state ?: return
    val isFav = favorites.any { it.favKey == s.series.favKey }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(s.series.name, onBack)
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            RemoteImage(
                s.series.logo, Modifier.size(width = 48.dp, height = 64.dp).clip(RoundedCornerShape(10.dp)),
                ContentScale.Crop, kindIcon(Kind.SERIES),
            )
            Spacer(Modifier.width(16.dp))
            Text(
                s.series.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            TvCard({ vm.toggleFavorite(s.series) }, shape = CircleShape) {
                AppIcon(
                    if (isFav) Icons.Default.Star else Icons.Default.StarBorder, null,
                    Modifier.padding(10.dp).size(26.dp), tint = Gold,
                )
            }
        }
        when {
            s.loading -> LoadingPercentBox(s.progress)
            s.error != null -> MessageBox(s.error, action = stringResource(R.string.retry) to { vm.openSeries(s.series) })
            s.episodes.isEmpty() -> MessageBox(stringResource(R.string.no_episodes))
            else -> {
                val seasons = remember(s.episodes) { s.episodes.map { it.group }.distinct() }
                var picked by rememberSaveable { mutableStateOf<String?>(null) }
                val season = picked?.takeIf { it in seasons } ?: seasons.first()
                val eps = remember(s.episodes, season) { s.episodes.filter { it.group == season } }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        seasons.forEach { name -> NavChip(name, null, name == season) { picked = name } }
                    }
                    SeasonDownload(season, eps)
                }
                MediaRail(eps, vertical = true, spacing = if (LocalUiStyle.current == "horizon") 4.dp else 10.dp, padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) { i, ep ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ChannelRow(ep, favorites.any { it.favKey == ep.favKey }, { onPlay(eps, i) }, { vm.toggleFavorite(ep) }, Modifier.weight(1f))
                        val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
                        CcAiButton(ep, expanded = wide)
                        MediaDownload(ep, expanded = wide)
                    }
                }
            }
        }
    }
}
