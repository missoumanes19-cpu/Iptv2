package com.anes.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anes.tv.MainViewModel
import com.anes.tv.R
import com.anes.tv.data.Channel
import com.anes.tv.data.Kind
import kotlinx.coroutines.delay

private const val MAX_RESULTS = 200

/**
 * Search across live channels, movies and series that are already loaded.
 * Loads the three lists first if they are not loaded yet; matching is by name, with a short debounce.
 */
@Composable
fun SearchScreen(vm: MainViewModel, onBack: () -> Unit, onPick: (Channel) -> Unit) {
    val sections by vm.sections.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Channel>>(emptyList()) }

    BackHandler { onBack() }

    LaunchedEffect(Unit) {
        listOf(Kind.LIVE, Kind.VOD, Kind.SERIES).forEach { k ->
            if (sections[k]?.loaded != true) vm.load(k)
        }
    }

    val loading = listOf(Kind.LIVE, Kind.VOD, Kind.SERIES).any { sections[it]?.loading == true }
    val all = remember(sections) { listOf(Kind.LIVE, Kind.VOD, Kind.SERIES).flatMap { sections[it]?.items.orEmpty() } }

    LaunchedEffect(query, all) {
        delay(300)
        val s = query.trim().lowercase()
        results = if (s.isEmpty()) emptyList() else all.filter { it.name.lowercase().contains(s) }.take(MAX_RESULTS)
    }

    Column(Modifier.fillMaxSize().padding(LocalResponsiveMetrics.current.contentPadding)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TvCard(onBack, Modifier.size(responsiveDp(48.dp, 52.dp, 64.dp, 72.dp)), shape = RoundedCornerShape(22.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SkinIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                }
            }
            Spacer(Modifier.size(8.dp))
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                ),
            )
        }
        Spacer(Modifier.size(12.dp))

        when {
            loading && results.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            results.isEmpty() && query.isNotBlank() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.no_results), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(results, key = { it.favKey }) { ch ->
                    TvCard(
                        onClick = { onPick(ch) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = responsiveDp(10.dp, 12.dp, 18.dp, 22.dp)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SkinIcon(kindIcon(ch.kind), null, Modifier.size(22.dp))
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(ch.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                ch.group, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    }
                }
            }
        }
    }
}
