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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.defaultMinSize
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
    "minimal" -> RoundedCornerShape(3.dp)
    "modern" -> RoundedCornerShape(22.dp)
    "launcher" -> RoundedCornerShape(16.dp)
    "wall" -> RoundedCornerShape(18.dp)
    "guide" -> RoundedCornerShape(8.dp)
    "console" -> RoundedCornerShape(14.dp)
    "carousel" -> RoundedCornerShape(20.dp)
    "circles" -> RoundedCornerShape(50)
    "sidebar" -> RoundedCornerShape(10.dp)
    "glass" -> RoundedCornerShape(22.dp)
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
    val fill = when {
        background != null && focused -> Color.White.copy(alpha = 0.22f).compositeOver(background)
        background != null -> background
        focused -> scheme.surfaceVariant
        selected -> Accent.copy(alpha = 0.25f)
        else -> scheme.surface
    }
    val ring = if (background != null) Color.White else Accent
    val focusWidth = LocalResponsiveMetrics.current.focusRing
    val styleOverlay = when (LocalUiStyle.current) {
        "classic" -> Color.Black.copy(alpha = .035f)
        "minimal" -> Color.Transparent
        "modern" -> Accent.copy(alpha = .055f)
        "launcher" -> Accent.copy(alpha = .10f)
        else -> Color.Transparent
    }
    Box(
        modifier = modifier
            .defaultMinSize(
                minWidth = LocalResponsiveMetrics.current.minTouchTarget,
                minHeight = LocalResponsiveMetrics.current.minTouchTarget,
            )
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (styleOverlay == Color.Transparent) fill else fill.compositeOver(styleOverlay))
            .then(if (focused) Modifier.border(focusWidth, ring, shape) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        content = content,
    )
}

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
    if (url.isBlank()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Icon(fallback, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
        }
    } else {
        AsyncImage(model = url, contentDescription = null, modifier = modifier, contentScale = contentScale)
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
    TvCard(onClick, modifier.fillMaxWidth().heightIn(min = responsiveDp(64.dp, 76.dp, 96.dp, 112.dp)), onLongClick) {
        Row(Modifier.padding(responsiveDp(9.dp, 12.dp, 18.dp, 22.dp)), verticalAlignment = Alignment.CenterVertically) {
            RemoteImage(ch.logo, Modifier.size(responsiveDp(44.dp, 54.dp, 72.dp, 88.dp)).clip(uiCardShape()), fallback = kindIcon(ch.kind))
            Spacer(Modifier.width(responsiveDp(10.dp, 12.dp, 18.dp, 22.dp)))
            Column(Modifier.weight(1f)) {
                Text(ch.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = if (LocalIsTv.current) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge)
                if (ch.group.isNotBlank()) {
                    Text(
                        ch.group, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (fav) Icon(Icons.Default.Star, null, tint = Gold, modifier = Modifier.size(20.dp))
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
    TvCard(onClick, modifier, onLongClick) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
                RemoteImage(ch.logo, Modifier.fillMaxSize(), ContentScale.Crop, kindIcon(ch.kind))
                if (fav) {
                    Icon(
                        Icons.Default.Star, null, tint = Gold,
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(responsiveDp(18.dp, 20.dp, 26.dp, 32.dp)),
                    )
                }
            }
            Text(
                ch.name,
                Modifier.fillMaxWidth().padding(responsiveDp(6.dp, 8.dp, 12.dp, 14.dp)),
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = if (LocalIsTv.current) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodySmall,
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
        Row(Modifier.padding(horizontal = responsiveDp(12.dp, 16.dp, 22.dp, 28.dp), vertical = responsiveDp(8.dp, 10.dp, 14.dp, 16.dp)), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Icon(icon, label, Modifier.size(responsiveDp(18.dp, 22.dp, 28.dp, 34.dp)))
            if (icon != null && label != null) Spacer(Modifier.width(8.dp))
            if (label != null) Text(label, style = if (LocalIsTv.current) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TvCard(onClick, modifier, shape = RoundedCornerShape(50), selected = true) {
        Text(
            text, Modifier.padding(horizontal = responsiveDp(18.dp, 24.dp, 34.dp, 42.dp), vertical = responsiveDp(10.dp, 12.dp, 18.dp, 22.dp)),
            style = if (LocalIsTv.current) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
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
            Icon(icon, null, Modifier.size(20.dp), tint = fg)
            Spacer(Modifier.width(8.dp))
            Text(label, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}
