package com.anes.tv.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.anes.tv.R
import com.anes.tv.data.Channel
import com.anes.tv.data.Kind

internal val ink = Color(0xFF090F19)
internal val slatePanel = Color(0xFF182335)
internal val champagne = Color(0xFFFFD48A)
internal val premiumPalette = AppPalette("premium", "بريميوم", "Premium", champagne, Color(0xFFFFE6BC), Color.White, slatePanel, ink)

@Composable
private fun PremiumTile(tile: Tile, modifier: Modifier, picture: Int? = null, hero: Boolean = false, iconOnly: Boolean = false) {
    TvCard(tile.onClick, modifier, shape = RoundedCornerShape(if (hero) 22.dp else 14.dp)) {
        if (picture != null) {
            Image(painterResource(picture), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(ink.copy(.06f), ink.copy(.32f), ink.copy(.98f)))))
        }
        Row(Modifier.align(if (picture == null) Alignment.Center else Alignment.BottomStart).padding(if (hero) 20.dp else 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppIcon(if (hero) Icons.Default.PlayCircleFilled else tile.icon, if (iconOnly) tile.label else null, Modifier.size(if (hero) 42.dp else 21.dp), tint = champagne)
            if (!iconOnly) Text(tile.label, color = Color.White, fontSize = if (hero) 26.sp else 14.sp, lineHeight = if (hero) 30.sp else 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun PremiumMenu(server: String?, live: Tile, actions: List<Tile>, sections: List<Tile>, resume: Tile?, tools: List<Tile>) {
    BoxWithConstraints(Modifier.fillMaxSize().background(ink)) {
        val wide = maxWidth >= 720.dp
        val inset = if (wide) 20.dp else 10.dp
        val height = (maxHeight - inset * 2 - 128.dp).coerceIn(230.dp, 480.dp)
        val images = listOf(R.drawable.cover_1, R.drawable.cover_2, R.drawable.cover_3, R.drawable.cover_4)
        val gap = Arrangement.spacedBy(8.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(inset), verticalArrangement = gap) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = gap) {
                Image(painterResource(R.drawable.logo), null, Modifier.size(40.dp))
                Column {
                    Text("ANES TV", color = Color.White, fontWeight = FontWeight.Black, fontSize = 19.sp)
                    Text("PREMIUM", color = champagne, letterSpacing = 2.sp, fontSize = 11.sp)
                }
                Text(server.orEmpty(), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White.copy(.72f))
                WeatherChip()
                if (wide && resume != null) PremiumTile(resume, Modifier.weight(1.4f).height(52.dp))
                actions.forEach { PremiumTile(it, Modifier.size(48.dp), iconOnly = true) }
            }
            if (!wide && resume != null) PremiumTile(resume, Modifier.fillMaxWidth().height(50.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) {
                PremiumTile(live, Modifier.weight(1f).height(if (wide) height else 164.dp), R.drawable.horizon_arena, hero = true)
                if (wide) Column(Modifier.weight(1.1f), verticalArrangement = gap) {
                    repeat(2) { r -> Row(horizontalArrangement = gap) {
                        repeat(2) { c -> val i = r * 2 + c; PremiumTile(sections[i], Modifier.weight(1f).height((height - 8.dp) / 2), images[i]) }
                    } }
                }
            }
            if (!wide) sections.chunked(2).forEachIndexed { r, row -> Row(horizontalArrangement = gap) {
                row.forEachIndexed { i, tile -> PremiumTile(tile, Modifier.weight(1f).height(112.dp), images[2 * r + i]) }
            } }
            tools.chunked(if (wide) 6 else 2).forEach { row -> Row(horizontalArrangement = gap) {
                row.forEach { PremiumTile(it, Modifier.weight(1f).height(58.dp)) }
            } }
        }
    }
}

@Composable
internal fun PremiumBrowser(cats: List<Triple<String,String,Int>>, category: String, change: (String) -> Unit,
    shown: List<Channel>, current: Channel?, favorites: Set<String>, wide: Boolean, select: (Channel) -> Unit,
    play: (Channel,Int) -> Unit, favorite: (Channel) -> Unit, preview: @Composable (Channel,Modifier) -> Unit) {
    Column(Modifier.fillMaxSize().background(ink).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(cats) { _, (id, title, count) ->
                TvCard({ change(id) }, selected = category == id, shape = RoundedCornerShape(24.dp)) {
                    Row(Modifier.padding(horizontal = 15.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(title, color = if (category == id) champagne else Color.White, maxLines = 1)
                        if (count >= 0) Text(count.toString(), color = champagne, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (!wide && current?.kind == Kind.LIVE) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                LivePreview(current, Modifier.fillMaxWidth().height(minOf(220.dp, maxHeight * .46f))) {
                    play(current, shown.indexOf(current).coerceAtLeast(0))
                }
            }
        }
        if (current == null) MessageBox(stringResource(R.string.no_results)) else Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
            LaunchedEffect(category, shown) { listState.scrollToItem(0) }
            LazyColumn(Modifier.weight(1f).fillMaxHeight(), state = listState, verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                itemsIndexed(shown) { i, ch ->
                    val active = (wide || ch.kind == Kind.LIVE) && current.favKey == ch.favKey
                    Column {
                        TvCard({ if (ch.kind == Kind.LIVE && !active) select(ch) else play(ch,i) }, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) select(ch) }, onLongClick = { favorite(ch) }, selected = active) {
                            Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text((i+1).toString().padStart(2,'0'), color = champagne, fontSize = 14.sp)
                                RemoteImage(ch.logo, Modifier.width(46.dp).height(if (ch.kind == Kind.LIVE) 42.dp else 66.dp).clip(RoundedCornerShape(8.dp)), if (ch.kind == Kind.LIVE) ContentScale.Fit else ContentScale.Crop, kindIcon(ch.kind))
                                Column(Modifier.weight(1f)) {
                                    Text(ch.name, color = if (active) champagne else Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                                    if (ch.group.isNotBlank()) Text(ch.group, color = Color.White.copy(.68f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (ch.favKey in favorites) AppIcon(Icons.Default.Star, stringResource(R.string.tab_favorites), Modifier.size(20.dp), champagne)
                                AppIcon(Icons.Default.PlayArrow, stringResource(R.string.play), Modifier.size(22.dp), champagne)
                            }
                        }
                        if (ch.kind == Kind.VOD && !wide) Row(Modifier.horizontalScroll(rememberScrollState())) { CcAiButton(ch, false); MediaDownload(ch, false) }
                    }
                }
            }
            if (wide) preview(current, Modifier.weight(1.15f).fillMaxHeight().padding(bottom = 12.dp).clip(RoundedCornerShape(18.dp)).background(slatePanel))
        }
    }
}
