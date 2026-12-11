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
import androidx.compose.material.icons.filled.Download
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
import androidx.compose.ui.platform.LocalContext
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
import com.anes.tv.features.DownloadQueue
import android.widget.Toast

@Composable
fun SeriesScreen(vm: MainViewModel, onBack: () -> Unit, onPlay: (List<Channel>, Int) -> Unit) {
    val state by vm.seriesState.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val s = state ?: return
    val context = LocalContext.current
    val isFav = favorites.any { it.favKey == s.series.favKey }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(s.series.name, onBack)
        Row(Modifier.padding(horizontal = responsiveDp(12.dp, 18.dp, 32.dp, 44.dp)), verticalAlignment = Alignment.CenterVertically) {
            RemoteImage(
                s.series.logo, Modifier.size(width = responsiveDp(72.dp, 100.dp, 148.dp, 180.dp), height = responsiveDp(108.dp, 150.dp, 222.dp, 270.dp)).clip(RoundedCornerShape(10.dp)),
                ContentScale.Crop, kindIcon(Kind.SERIES),
            )
            Spacer(Modifier.width(responsiveDp(12.dp, 16.dp, 24.dp, 32.dp)))
            Text(
                s.series.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            TvCard({ vm.toggleFavorite(s.series) }, shape = CircleShape) {
                Icon(
                    if (isFav) Icons.Default.Star else Icons.Default.StarBorder, null,
                    Modifier.padding(10.dp).size(26.dp), tint = Gold,
                )
            }
        }
        when {
            s.loading -> LoadingBox()
            s.error != null -> MessageBox(s.error, action = stringResource(R.string.retry) to { vm.openSeries(s.series) })
            s.episodes.isEmpty() -> MessageBox(stringResource(R.string.no_episodes))
            else -> {
                val seasons = remember(s.episodes) { s.episodes.map { it.group }.distinct() }
                var picked by rememberSaveable { mutableStateOf<String?>(null) }
                val season = picked?.takeIf { it in seasons } ?: seasons.first()
                val eps = remember(s.episodes, season) { s.episodes.filter { it.group == season } }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    seasons.forEach { name -> NavChip(name, null, name == season) { picked = name } }
                }
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(eps) { i, ep ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                                ChannelRow(ep, favorites.any { it.favKey == ep.favKey }, { onPlay(eps, i) }, { vm.toggleFavorite(ep) })
                            }
                            androidx.compose.material3.IconButton(onClick = {
                                val result = runCatching { DownloadQueue.enqueue(ep.name, ep.url) }
                                val msg = when {
                                    result.isFailure -> result.exceptionOrNull()?.message ?: "تعذر بدء التنزيل"
                                    result.getOrNull() == true -> "أُضيفت الحلقة إلى التنزيلات"
                                    else -> "الحلقة موجودة في التنزيلات"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Default.Download, contentDescription = "تنزيل الحلقة", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}
