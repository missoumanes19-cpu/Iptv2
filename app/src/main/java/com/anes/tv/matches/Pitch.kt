package com.anes.tv.matches

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anes.tv.i18n.tr

/** Horizontal pitch with both line-ups. The home side is on the right in Arabic, like the header. */
@Composable
internal fun Pitch(m: SimpleMatch, lang: String) {
    if (m.homeLineup == null && m.awayLineup == null) {
        Text(tr(lang, "لم تعلن التشكيلة بعد", "Compositions pas encore annoncées", "Line-ups not announced yet"))
        return
    }
    Text("${m.homeTeam} ${m.homeLineup?.formation.orEmpty()}  •  ${m.awayTeam} ${m.awayLineup?.formation.orEmpty()}", style = MaterialTheme.typography.labelMedium)
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(2f).background(Color(0xFF1F6B3A))) {
        val w = maxWidth
        val h = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val line = Color(0xFFCFE8D6)
            val stroke = Stroke(1.5.dp.toPx())
            drawRect(line, style = stroke)
            drawLine(line, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), stroke.width)
            drawCircle(line, size.height * .15f, style = stroke)
            val box = Size(size.width * .13f, size.height * .54f)
            drawRect(line, Offset(0f, size.height * .23f), box, style = stroke)
            drawRect(line, Offset(size.width - box.width, size.height * .23f), box, style = stroke)
        }
        val homeRight = lang == "ar"
        listOf(Triple(m.homeLineup, homeRight, Color(0xFFF29A1F)), Triple(m.awayLineup, !homeRight, Color.White))
            .forEach { (lineup, onRight, shirt) ->
                if (lineup == null) return@forEach
                // grid is "row:column", row 1 being the goalkeeper
                val rows = lineup.players.groupBy { it.grid.substringBefore(':').toIntOrNull() ?: 1 }.toSortedMap()
                rows.keys.forEachIndexed { r, key ->
                    val line = rows.getValue(key)
                    line.forEachIndexed { c, p ->
                        val depth = (r + .5f) / rows.size * .5f
                        val x = if (onRight) 1f - depth else depth
                        val y = (c + .5f) / line.size
                        Column(
                            Modifier.absoluteOffset(w * x - 30.dp, h * y - 17.dp).width(60.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.size(20.dp).background(shirt, CircleShape), contentAlignment = Alignment.Center) {
                                Text("${p.number}", color = Color.Black, fontSize = 10.sp)
                            }
                            Text(p.name.substringAfterLast(' '), color = Color.White, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
    }
}
