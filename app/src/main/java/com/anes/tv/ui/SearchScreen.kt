package com.anes.tv.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anes.tv.MainViewModel
import com.anes.tv.R
import com.anes.tv.data.Channel
import com.anes.tv.data.Kind

@Composable
fun SearchScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenSeries: (Channel) -> Unit,
    onPlay: (List<Channel>, Int) -> Unit,
) {
    val sections by vm.sections.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    val all = remember(sections) { sections.values.flatMap { it.items } }
    val q = query.trim()
    val results = remember(all, q) {
        if (q.length < 2) emptyList() else all.filter { it.name.contains(q, ignoreCase = true) }.take(200)
    }
    val favKeys = remember(favorites) { favorites.map { it.favKey }.toSet() }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(stringResource(R.string.action_search), onBack)
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.search_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        when {
            q.length < 2 -> MessageBox(stringResource(R.string.search_min))
            results.isEmpty() -> MessageBox(stringResource(R.string.no_results))
            else -> ChannelGrid(Kind.LIVE, results, favKeys, { vm.toggleFavorite(it) }, onOpenSeries, onPlay)
        }
    }
}
