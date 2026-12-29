package com.anes.tv.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.anes.tv.R

internal val night = Color(0xFF07121C)
internal val deck = Color(0xFF132532)
internal val aqua = Color(0xFF56EBD4)
internal val horizonIcons = listOf(Icons.Outlined.Sensors, Icons.Outlined.Theaters, Icons.Outlined.Tv, Icons.Outlined.Headphones, Icons.Outlined.FavoriteBorder)
private val covers = listOf(R.drawable.cover_0, R.drawable.cover_1, R.drawable.cover_2, R.drawable.cover_3, R.drawable.cover_4)

@Composable
internal fun HorizonMenu(server: String?, live: Tile, actions: List<Tile>, sections: List<Tile>, resume: Tile?, tools: List<Tile>) {
    val cinema = LocalUiStyle.current == "cinema"
    val menuBg = if (cinema) cinemaBg else night
    val menuAccent = if (cinema) cinemaRed else aqua
    BoxWithConstraints(Modifier.fillMaxSize().background(menuBg)) {
        val compact = maxHeight < 460.dp || maxWidth < 800.dp
        val gap = if (compact) 4.dp else 14.dp
        val padding = if (compact) 6.dp else 24.dp
        val available = maxWidth - padding * 2
        val cardWidth = ((available - gap * 4) / 5)
        val height = (maxHeight - padding * 2 - gap * 2 - (if (available < 720.dp) 148.dp else 100.dp)).coerceIn(104.dp, (cardWidth * 2.55f).coerceAtLeast(144.dp))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding), verticalArrangement = Arrangement.spacedBy(gap)) {
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(painterResource(R.drawable.logo), null, Modifier.size(if (compact) 30.dp else 44.dp))
                Text("ANES TV", color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (compact) 14.sp else 18.sp)
                Text(server.orEmpty(), Modifier.weight(1f), color = menuAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                WeatherChip()
                MatchesButton(menuAccent)
                resume?.let { Shortcut(it, Icons.Outlined.Restore, if (compact) Modifier.size(46.dp) else Modifier.widthIn(max = available * .28f), compact) }
                actions.forEachIndexed { i, t -> Shortcut(t, if (i == 0) Icons.Outlined.ManageSearch else Icons.Outlined.Tune, Modifier.size(46.dp), true) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                (listOf(live) + sections).forEachIndexed { i, tile ->
                    TvCard(tile.onClick, (if (tile.home == LastSection.value) Modifier.homeFocus() else Modifier).weight(1f).height(height), shape = RoundedCornerShape(if (compact) 10.dp else 18.dp)) {
                        Image(painterResource(covers[i]), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, .43f to Color.Transparent, 1f to menuBg)))
                        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = if (compact) 10.dp else 22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            AppIcon(horizonIcons[i], null, Modifier.size(if (compact) 24.dp else 34.dp), tint = menuAccent)
                            Text(tile.label, fontSize = if (compact) 14.sp else 20.sp, lineHeight = if (compact) 16.sp else 24.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = Color.White, fontWeight = FontWeight.Bold, maxLines = if (compact) 2 else 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            val icons = listOf(Icons.Outlined.Storage, Icons.Outlined.FileDownload, Icons.Outlined.Sync, Icons.Outlined.MonitorHeart, Icons.Outlined.Settings, Icons.Outlined.PowerSettingsNew)
            val columns = if (available < 720.dp) 3 else 6
            tools.chunked(columns).forEachIndexed { r, group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    group.forEachIndexed { i, t -> Shortcut(t, icons[r * columns + i], Modifier.weight(1f).height(48.dp)) }
                }
            }
        }
    }
}

@Composable
private fun Shortcut(tile: Tile, icon: ImageVector, modifier: Modifier, iconOnly: Boolean = false) {
    val menuAccent = if (LocalUiStyle.current == "cinema") cinemaRed else aqua
    TvCard(tile.onClick, modifier, shape = RoundedCornerShape(26.dp)) {
        Row(Modifier.align(Alignment.Center).padding(4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppIcon(icon, if (iconOnly) tile.label else null, Modifier.size(18.dp), tint = menuAccent)
            if (!iconOnly) Text(tile.label, color = Color.White, fontSize = 14.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun <T> MediaRail(data: List<T>, vertical: Boolean = false, key: ((T) -> Any)? = null, width: Dp = 286.dp, spacing: Dp = 6.dp, padding: PaddingValues = PaddingValues(0.dp), content: @Composable (Int, T) -> Unit) {
    val keys: ((Int, T) -> Any)? = key?.let { id -> { _, item -> id(item) } }
    if (!vertical && LocalUiStyle.current == "horizon") {
        LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = padding) {
            itemsIndexed(data, key = keys) { index, item ->
                Column(Modifier.width(width).clip(RoundedCornerShape(16.dp)).background(androidx.compose.material3.MaterialTheme.colorScheme.surface).verticalScroll(rememberScrollState())) { content(index, item) }
            }
        }
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(spacing), contentPadding = padding) {
            itemsIndexed(data, key = keys) { index, item -> content(index, item) }
        }
    }
}

@Composable
internal fun HorizonTab(label: String, selected: Boolean, icon: ImageVector? = null, action: () -> Unit) {
    val highlight = when (LocalUiStyle.current) { "premium" -> champagne; "cinema" -> cinemaRed; else -> aqua }
    TvCard(action, selected = selected, shape = RoundedCornerShape(28.dp)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null) AppIcon(icon, null, Modifier.size(20.dp), tint = highlight)
            Text(label, color = if (selected) highlight else Color.White, fontSize = 15.sp, maxLines = 1)
        }
    }
}
