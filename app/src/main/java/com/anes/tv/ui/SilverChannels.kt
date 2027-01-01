package com.anes.tv.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anes.tv.MainViewModel
import com.anes.tv.R
import com.anes.tv.data.Channel
import kotlinx.coroutines.delay

internal val silverCanvas = Color(0xFFE5E8ED)
private val paper = Color(0xFFF9FAFC)
private val graphite = Color(0xFF20252D)
private val steel = Color(0xFF525E6E)
private val rim = Color(0xFFB6BFCD)
private val metal = Brush.linearGradient(listOf(rim, paper, silverCanvas, rim))
private val curve = RoundedCornerShape(14.dp)

@Composable
private fun SilverButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color = graphite, action: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    IconButton(onClick = action, modifier = Modifier.size(48.dp).onFocusChanged { focused = it.isFocused }
        .border(2.dp, if (focused) tint else Color.Transparent, curve)) {
        Icon(icon, label, Modifier.size(22.dp), tint)
    }
}

@Composable
internal fun SilverHeader(query: String, update: (String) -> Unit, settings: () -> Unit, navigate: (HomeSection) -> Unit) {
    var searching by rememberSaveable { mutableStateOf(query.isNotEmpty()) }
    var menu by remember { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    Row(Modifier.fillMaxWidth().height(58.dp), verticalAlignment = Alignment.CenterVertically) {
        Box {
            SilverButton(stringResource(R.string.tab_home), Icons.Default.Menu) { menu = true }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                listOf(R.string.tab_home, R.string.tab_live, R.string.tab_movies, R.string.tab_series).forEachIndexed { i, res ->
                    DropdownMenuItem(text = { Text(stringResource(res)) }, onClick = { menu = false; navigate(HomeSection.values()[i]) })
                }
            }
        }
        if (searching) {
            BasicTextField(query, update, Modifier.weight(1f).focusRequester(requester).background(paper, curve).padding(10.dp),
                textStyle = TextStyle(color = graphite, fontSize = 16.sp), singleLine = true,
                decorationBox = { field -> Box { if (query.isEmpty()) Text(stringResource(R.string.search_placeholder), color = steel, maxLines = 1); field() } })
            LaunchedEffect(Unit) { requester.requestFocus() }
        } else {
            Text("ANES TV", Modifier.weight(1f), color = graphite, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = 22.sp)
        }
        Row(Modifier.background(paper, RoundedCornerShape(26.dp))) {
            SilverButton(stringResource(R.string.search_placeholder), if (searching) Icons.Default.Close else Icons.Default.Search) {
                if (searching) update("")
                searching = !searching
            }
            SilverButton(stringResource(R.string.action_settings), Icons.Default.Tune, action = settings)
        }
    }
}

@Composable
internal fun SilverChannels(vm: MainViewModel, cats: List<Triple<String,String,Int>>, category: String,
    change: (String) -> Unit, shown: List<Channel>, current: Channel?, favorites: Set<String>, wide: Boolean,
    select: (Channel) -> Unit, play: (Channel,Int) -> Unit) {
    var small by rememberSaveable { mutableStateOf(false) }
    val lang = vm.repo.store.language
    val tabs = rememberLazyListState()
    val rows = rememberLazyListState()
    LaunchedEffect(category) { tabs.scrollToItem(cats.indexOfFirst { it.first == category }.coerceAtLeast(0)) }
    LaunchedEffect(category, shown) { rows.scrollToItem(0) }
    val channels: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier) {
            LazyRow(Modifier.fillMaxWidth(), state = tabs) {
                itemsIndexed(cats) { _, (id, title, _) ->
                    var focused by remember { mutableStateOf(false) }
                    Column(Modifier.onFocusChanged { focused = it.isFocused }.background(if (focused) rim else Color.Transparent, curve)
                        .clickable { change(id) }.padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(title, Modifier.padding(vertical = 11.dp), color = if (category == id) graphite else steel,
                            fontSize = 15.sp, fontWeight = if (id == category) FontWeight.Bold else FontWeight.Normal)
                        Box(Modifier.width(34.dp).height(3.dp).background(if (category == id) graphite else Color.Transparent, curve))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (shown.isEmpty()) Text(stringResource(R.string.no_results), color = graphite)
            LazyColumn(Modifier.fillMaxWidth().weight(1f).clip(curve).background(paper).padding(4.dp), state = rows) {
                itemsIndexed(shown) { i, ch ->
                    val selected = current?.favKey == ch.favKey
                    val fg = if (selected) paper else graphite
                    var focused by remember(ch.favKey) { mutableStateOf(false) }
                    LaunchedEffect(focused, ch.favKey) { if (focused) { delay(250); select(ch) } }
                    Row(Modifier.fillMaxWidth().clip(curve).background(if (selected) graphite else paper), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).onFocusChanged { focused = it.isFocused }.border(2.dp, if (focused) fg else Color.Transparent, curve)
                            .clickable { if (selected) play(ch,i) else select(ch) }.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text((i+1).toString().padStart(2,'0'), color = fg.copy(.78f), fontSize = 13.sp)
                            RemoteImage(ch.logo, Modifier.size(42.dp).background(metal, RoundedCornerShape(9.dp)).padding(3.dp), ContentScale.Fit, Icons.Default.Tv)
                            Column(Modifier.weight(1f)) {
                                Text(ch.name, color = fg, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (ch.group.isNotBlank()) Text(ch.group, color = fg.copy(.8f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (selected) Icon(Icons.Default.Equalizer, null, Modifier.size(20.dp), fg)
                        }
                        SilverButton(stringResource(R.string.tab_favorites), if (ch.favKey in favorites) Icons.Default.Star else Icons.Default.StarBorder, fg) { vm.toggleFavorite(ch) }
                    }
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = 8.dp)) {
        val height = maxHeight
        val viewer: @Composable (Modifier) -> Unit = { modifier ->
            if (current != null) {
                val compact = !wide && (small || height < 330.dp)
                Column(modifier.clip(RoundedCornerShape(18.dp)).background(metal).padding(4.dp).clip(curve).background(graphite)) {
                    Box(Modifier.fillMaxWidth().heightIn(max = if (wide) maxOf(110.dp, height - 100.dp) else if (compact) 108.dp else height * .44f)) {
                        LivePreview(current, Modifier.fillMaxWidth().aspectRatio(16f/9f)) { play(current, shown.indexOf(current).coerceAtLeast(0)) }
                        if (!wide && height >= 330.dp) Box(Modifier.align(Alignment.TopEnd).background(graphite.copy(.8f), curve)) {
                            SilverButton(if (small) pick(lang,"توسيع","Expand","Agrandir") else pick(lang,"تصغير","Collapse","Réduire"),
                                if (small) Icons.Default.ExpandMore else Icons.Default.ExpandLess, paper) { small = !small }
                        }
                    }
                    if (!compact) SilverGuide(vm, current)
                }
            }
        }
        if (wide) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            channels(Modifier.weight(1f))
            viewer(Modifier.weight(1.42f))
        } else Column(Modifier.fillMaxSize()) {
            viewer(Modifier.fillMaxWidth())
            channels(Modifier.weight(1f))
        }
    }
}

@Composable
private fun SilverGuide(vm: MainViewModel, channel: Channel) {
    val state by vm.epg.collectAsStateWithLifecycle()
    val lang = vm.repo.store.language
    var seconds by remember { mutableLongStateOf(System.currentTimeMillis()/1000) }
    val guide by vm.downloadedEpg.collectAsStateWithLifecycle()
    LaunchedEffect(channel.favKey, guide) {
        delay(500)
        while (true) {
            vm.loadEpg(channel)
            repeat(10) { seconds = System.currentTimeMillis()/1000; delay(30000) }
        }
    }
    val programs = if (state.first == channel.favKey) state.second else emptyList()
    val now = programs.firstOrNull { seconds >= it.startSec && seconds < it.endSec }
    val next = programs.firstOrNull { it.startSec >= (now?.endSec ?: seconds) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (now != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(now.title, Modifier.weight(1f), color = paper, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${channelTime(now.startSec)} – ${channelTime(now.endSec)}", color = rim, fontSize = 13.sp)
            }
            val progress = (seconds-now.startSec).toFloat()/(now.endSec-now.startSec)
            Box(Modifier.fillMaxWidth().height(4.dp).background(steel, curve)) {
                Box(Modifier.fillMaxWidth(progress.coerceIn(0f,1f)).fillMaxHeight().background(metal, curve))
            }
        } else if (next == null) Text(pick(lang,"دليل البرامج غير متاح","No programme information","Guide indisponible"), color = rim, fontSize = 14.sp)
        if (next != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(pick(lang,"التالي","Next","Ensuite"), color = paper, fontSize = 14.sp)
            Text(next.title, Modifier.weight(1f), color = rim, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(channelTime(next.startSec), color = rim, fontSize = 13.sp)
        }
    }
}
