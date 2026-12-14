package com.anes.tv.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.anes.tv.R

private val arenaNight = Color(0xFF07121C)
private val arenaDeck = Color(0xFF132532)
private val arenaAqua = Color(0xFF56EBD4)

@Composable
internal fun ArenaMenu(server: String?, live: Tile, actions: List<Tile>, sections: List<Tile>, resume: Tile?, tools: List<Tile>) {
    BoxWithConstraints(Modifier.fillMaxSize().background(arenaNight)) {
        val wide = maxWidth >= 640.dp
        val bannerHeight = if (wide) (maxHeight * .39f).coerceIn(152.dp, 320.dp) else 168.dp
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = if (wide) 28.dp else 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(painterResource(R.drawable.logo), null, Modifier.size(46.dp))
                Text("ANES TV", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(server.orEmpty(), Modifier.weight(1f), color = arenaAqua, maxLines = 1, overflow = TextOverflow.Ellipsis)
                actions.forEach { action ->
                    ArenaButton(action, Modifier.size(48.dp)) { ink -> Icon(action.icon, action.label, tint = ink) }
                }
            }
            ArenaButton(live, Modifier.fillMaxWidth().height(bannerHeight)) {
                Image(painterResource(R.drawable.horizon_arena), null, Modifier.fillMaxSize().scale(if (rtl) 1f else -1f, 1f), contentScale = ContentScale.Crop, alignment = if (wide) Alignment.Center else androidx.compose.ui.BiasAbsoluteAlignment(-.55f, 0f))
                val shade = listOf(Color.Transparent, arenaNight.copy(alpha = .12f), arenaNight.copy(alpha = .95f))
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(if (rtl) shade else shade.reversed())).padding(horizontal = if (wide) 34.dp else 18.dp), contentAlignment = Alignment.CenterStart) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(live.label, color = Color.White, fontSize = if (wide) 35.sp else 25.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Default.PlayArrow, null, Modifier.background(arenaAqua, RoundedCornerShape(30.dp)).padding(horizontal = 20.dp, vertical = 7.dp).size(26.dp), tint = arenaNight)
                    }
                }
            }
            sections.chunked(if (wide) 4 else 2).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    group.forEach { tile ->
                        ArenaButton(tile, Modifier.weight(1f).heightIn(min = 94.dp)) { ink ->
                            Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(tile.icon, null, Modifier.size(28.dp), tint = ink)
                                Text(tile.label, color = if (ink == arenaNight) arenaNight else Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
            resume?.let { ArenaShortcut(it, Modifier.fillMaxWidth()) }
            tools.chunked(if (wide && this@BoxWithConstraints.maxWidth >= 900.dp) 6 else if (wide) 3 else 2).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.forEach { ArenaShortcut(it, Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun ArenaShortcut(tile: Tile, modifier: Modifier) {
    ArenaButton(tile, modifier.heightIn(min = 50.dp)) { ink ->
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(tile.icon, null, Modifier.size(18.dp), tint = ink)
            Text(tile.label, color = if (ink == arenaNight) arenaNight else Color.White.copy(alpha = .84f), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ArenaButton(tile: Tile, modifier: Modifier, body: @Composable (Color) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Box(modifier.remoteMotion(focused).onFocusChanged { focused = it.isFocused }.clip(shape)
        .background(if (focused) arenaAqua else arenaDeck)
        .border(if (focused) 3.dp else 1.dp, if (focused) arenaAqua else Color.White.copy(alpha = .09f), shape)
        .clickable(onClick = tile.onClick), contentAlignment = Alignment.Center) {
        body(if (focused) arenaNight else arenaAqua)
    }
}
