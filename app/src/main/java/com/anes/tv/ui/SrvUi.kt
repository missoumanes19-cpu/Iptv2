package com.anes.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal val SrvAccent = Color(0xFF60A5FA)
internal val SrvGreen = Color(0xFF34D399)
internal val SrvRed = Color(0xFFF87171)
private val PanelFill = Color(0xFF111B2E)
private val Line = Color(0x26FFFFFF)
private val Blue = Brush.horizontalGradient(listOf(Color(0xFF1D9BF0), Color(0xFF3B5BDB)))

internal fun Modifier.srvPanel(edge: Color = Line) =
    clip(RoundedCornerShape(18.dp)).background(PanelFill).border(1.dp, edge, RoundedCornerShape(18.dp)).padding(16.dp)

/** Equal-width cells; the column count follows the available width (phone or TV). */
@Composable
internal fun <T> SrvGrid(items: List<T>, minCell: Int, maxColumns: Int, cell: @Composable (T, Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = (maxWidth.value / minCell).toInt().coerceIn(1, maxColumns)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { cell(it, Modifier.weight(1f)) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Side by side on wide screens, stacked on narrow ones. */
@Composable
internal fun SrvSplit(sideWeight: Float, side: @Composable ColumnScope.() -> Unit, main: @Composable ColumnScope.() -> Unit) {
    val gap = Arrangement.spacedBy(12.dp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 600.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(sideWeight).srvPanel(), verticalArrangement = gap, content = side)
                Column(Modifier.weight(1f).srvPanel(), verticalArrangement = gap, content = main)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.fillMaxWidth().srvPanel(), verticalArrangement = gap, content = main)
                Column(Modifier.fillMaxWidth().srvPanel(), verticalArrangement = gap, content = side)
            }
        }
    }
}

@Composable
internal fun ColumnScope.SrvTitle(title: String, subtitle: String, status: String) {
    val center = Modifier.align(Alignment.CenterHorizontally)
    Text(title, center, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
    Text(subtitle, center, style = MaterialTheme.typography.bodySmall, color = SrvAccent, textAlign = TextAlign.Center)
    SrvChip(status, SrvGreen, center)
}

@Composable
internal fun SrvChip(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = .14f)).padding(horizontal = 12.dp, vertical = 4.dp),
        color = color, style = MaterialTheme.typography.labelMedium, maxLines = 1,
    )
}

/** Remote-friendly button. It paints its own fill so that every app theme keeps the text readable. */
@Composable
internal fun SrvButton(
    text: String, icon: ImageVector, modifier: Modifier = Modifier,
    filled: Boolean = false, tint: Color = Color.White, enabled: Boolean = true, onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    TvCard({ if (enabled) onClick() }, modifier.alpha(if (enabled) 1f else .4f), shape = shape) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 46.dp)
                .then(if (filled) Modifier.background(Blue) else Modifier.background(tint.copy(alpha = .08f)).border(1.dp, tint.copy(alpha = .35f), shape))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(icon, null, Modifier.size(18.dp), tint = tint)
            Spacer(Modifier.width(8.dp))
            Text(text, color = tint, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun SrvIconBox(icon: ImageVector, size: Int = 56) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(14.dp)).background(SrvAccent.copy(alpha = .14f)),
        contentAlignment = Alignment.Center,
    ) { AppIcon(icon, null, Modifier.size((size * .6f).dp), tint = SrvAccent) }
}
