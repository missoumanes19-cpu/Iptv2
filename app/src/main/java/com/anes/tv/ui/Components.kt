package com.anes.tv.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anes.tv.data.Channel
import com.anes.tv.data.Kind

/**
 * Focusable, clickable surface with a visible focus ring so it works with touch AND a TV remote (D-pad).
 * Long-press (or long-press on OK) triggers [onLongClick].
 * When [background] is given (list rows, tabs) focus is shown as a lighter overlay + white ring.
 */
@Composable
private fun uiCardShape(): Shape = when (LocalUiStyle.current) {
    "classic" -> RoundedCornerShape(6.dp)
    "cinema" -> RoundedCornerShape(18.dp)
    else -> RoundedCornerShape(12.dp)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    shape: Shape = uiCardShape(),
    selected: Boolean = false,
    background: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val horizon = LocalUiStyle.current == "horizon"
    val premium = LocalUiStyle.current == "premium" || LocalUiStyle.current == "cinema"
    val cinema = LocalUiStyle.current == "cinema"
    val fill = when {
        premium && (focused || selected) -> (if (cinema) cinemaRed else champagne).copy(if (focused) .22f else .12f).compositeOver(if (cinema) cinemaPanel else slatePanel)
        premium -> if (cinema) cinemaPanel else slatePanel
        horizon && focused -> Color(0xFF18535C)
        horizon && selected -> Color(0xFF153C47)
        horizon && background == null -> deck
        background != null && focused -> Color.White.copy(alpha = 0.22f).compositeOver(background)
        background != null -> background
        focused -> scheme.surfaceVariant
        selected -> Accent.copy(alpha = 0.25f)
        else -> scheme.surface
    }
    val ring = if (premium) (if (cinema) cinemaRed else champagne) else if (horizon) aqua else if (background != null) Color.White else Accent
    val nested = InBox.current
    ScaledBy(if (nested) 1f else boxScale()) {
    androidx.compose.runtime.CompositionLocalProvider(InBox provides true) {
    Box(
        modifier = modifier.remoteMotion(focused)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(fill)
            .then(when {
                focused -> Modifier.border(3.dp, ring, shape)
                premium -> Modifier.border(if (cinema && (selected || focused)) 2.dp else 1.dp, if (cinema) cinemaRed.copy(if (selected || focused) .95f else .35f) else if (selected) champagne else Color.White.copy(.10f), shape)
                horizon -> Modifier.border(1.dp, if (selected) aqua else Color.White.copy(alpha = .12f), shape)
                else -> Modifier
            })
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        content = content,
    )
    }
    }
}

/** True inside a card, so a card nested in another card is not scaled twice. */
private val InBox = androidx.compose.runtime.compositionLocalOf { false }

fun kindIcon(kind: Kind): ImageVector = when (kind) {
    Kind.LIVE -> Icons.Default.LiveTv
    Kind.VOD -> Icons.Default.Movie
    Kind.SERIES -> Icons.Default.VideoLibrary
}

@Composable
fun RemoteImage(
    url: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    fallback: ImageVector = Icons.Default.LiveTv,
) {
    ScaledBy(iconScale()) {
        if (url.isBlank()) {
            Box(modifier, contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(fallback, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            }
        } else {
            AsyncImage(model = url, contentDescription = null, modifier = modifier, contentScale = contentScale)
        }
    }
}

@Composable
fun ChannelRow(
    ch: Channel,
    fav: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    TvCard(onClick, modifier.fillMaxWidth().heightIn(min = if (LocalUiStyle.current == "cinema") 88.dp else 72.dp), onLongClick, shape = if (LocalUiStyle.current == "cinema") RoundedCornerShape(16.dp) else uiCardShape()) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            RemoteImage(ch.logo, Modifier.size(if (LocalUiStyle.current == "cinema") 60.dp else 52.dp).clip(uiCardShape()), fallback = kindIcon(ch.kind))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(ch.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                if (ch.group.isNotBlank()) {
                    Text(
                        ch.group, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (fav) AppIcon(Icons.Default.Star, null, tint = Gold, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun PosterCard(
    ch: Channel,
    fav: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    TvCard(onClick, modifier, onLongClick, shape = if (LocalUiStyle.current == "cinema") RoundedCornerShape(18.dp) else uiCardShape()) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
                RemoteImage(ch.logo, Modifier.fillMaxSize(), ContentScale.Crop, kindIcon(ch.kind))
                if (fav) {
                    AppIcon(
                        Icons.Default.Star, null, tint = Gold,
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp),
                    )
                }
            }
            Text(
                ch.name, Modifier.padding(8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Pill-shaped button/tab used in the top bar and dialogs. */
@Composable
fun NavChip(
    label: String?,
    icon: ImageVector?,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    TvCard(onClick, modifier, shape = RoundedCornerShape(50), selected = selected) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) AppIcon(icon, label, Modifier.size(20.dp))
            if (icon != null && label != null) Spacer(Modifier.width(8.dp))
            if (label != null) Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TvCard(onClick, modifier, shape = RoundedCornerShape(50), selected = true) {
        Text(
            text, Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun LoadingPercentBox(progress: Int?, modifier: Modifier = Modifier) {
    val pct = progress?.coerceIn(0, 100)
    Column(modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        if (pct == null) CircularProgressIndicator()
        else {
            Text("${pct}%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth(0.72f))
        }
        Spacer(Modifier.height(8.dp))
        Text("جارٍ تحميل البيانات…", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun MessageBox(title: String, body: String? = null, action: Pair<String, () -> Unit>? = null) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            if (body != null) {
                Text(
                    body, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (action != null) PrimaryButton(action.first, onClick = action.second)
        }
    }
}

@Composable
fun ActionButton(
    icon: ImageVector,
    label: String,
    filled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val fg = if (filled) MaterialTheme.colorScheme.onPrimary else Color.White
    TvCard(onClick, modifier, shape = RoundedCornerShape(50), background = if (filled) Accent else Color(0x33FFFFFF)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(icon, null, Modifier.size(20.dp), tint = fg)
            Spacer(Modifier.width(8.dp))
            Text(label, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}
