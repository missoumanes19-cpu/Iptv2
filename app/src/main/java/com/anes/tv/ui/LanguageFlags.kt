package com.anes.tv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Rectangular, vector-drawn country flags (not emoji), used beside language names. */
@Composable
fun LanguageFlag(code: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(4.dp)
    Canvas(modifier.clip(shape).border(1.dp, Color.White.copy(alpha = .22f), shape)) {
        val w = size.width
        val h = size.height
        fun rect(c: Color, l: Float, t: Float, r: Float, b: Float) = drawRect(c, Offset(l, t), androidx.compose.ui.geometry.Size(r-l, b-t))
        when (code) {
            "fr", "it", "ro" -> { rect(Color(0xFF0055A4),0f,0f,w/3,h); rect(Color.White,w/3,0f,2*w/3,h); rect(Color(0xFFEF4135),2*w/3,0f,w,h) }
            "de" -> { rect(Color.Black,0f,0f,w,h/3); rect(Color(0xFFDD0000),0f,h/3,w,2*h/3); rect(Color(0xFFFFCE00),0f,2*h/3,w,h) }
            "es" -> { rect(Color(0xFFAA151B),0f,0f,w,h*.25f); rect(Color(0xFFF1BF00),0f,h*.25f,w,h*.75f); rect(Color(0xFFAA151B),0f,h*.75f,w,h) }
            "pt" -> { rect(Color(0xFF006600),0f,0f,w*.4f,h); rect(Color(0xFFFF0000),w*.4f,0f,w,h) }
            "tr" -> { rect(Color(0xFFE30A17),0f,0f,w,h); drawCircle(Color.White, h*.23f, Offset(w*.43f,h*.5f)); drawCircle(Color(0xFFE30A17), h*.18f, Offset(w*.48f,h*.5f)); drawCircle(Color.White,h*.055f,Offset(w*.65f,h*.5f)) }
            "ru" -> { rect(Color.White,0f,0f,w,h/3); rect(Color(0xFF0039A6),0f,h/3,w,2*h/3); rect(Color(0xFFD52B1E),0f,2*h/3,w,h) }
            "fa" -> { rect(Color(0xFF239F40),0f,0f,w,h/3); rect(Color.White,0f,h/3,w,2*h/3); rect(Color(0xFFDA0000),0f,2*h/3,w,h) }
            "ar" -> { rect(Color(0xFF006233),0f,0f,w/2,h); rect(Color.White,w/2,0f,w,h); drawCircle(Color(0xFFD21034),h*.20f,Offset(w*.52f,h*.5f)); drawCircle(Color.White,h*.16f,Offset(w*.55f,h*.5f)) }
            "en" -> {
                rect(Color(0xFF012169),0f,0f,w,h)
                // White diagonal cross, then red vertical/horizontal cross.
                val sw = h*.16f
                drawLine(Color.White, Offset(0f,0f), Offset(w,h), sw, cap=androidx.compose.ui.graphics.StrokeCap.Square)
                drawLine(Color.White, Offset(w,0f), Offset(0f,h), sw, cap=androidx.compose.ui.graphics.StrokeCap.Square)
                rect(Color.White,w*.40f,0f,w*.60f,h); rect(Color.White,0f,h*.34f,w,h*.66f)
                rect(Color(0xFFC8102E),w*.45f,0f,w*.55f,h); rect(Color(0xFFC8102E),0f,h*.42f,w,h*.58f)
            }
            "nl" -> { rect(Color(0xFFAE1C28),0f,0f,w,h/3); rect(Color.White,0f,h/3,w,2*h/3); rect(Color(0xFF21468B),0f,2*h/3,w,h) }
            "uk" -> { // Fallback for language tags mapped to the United Kingdom.
                rect(Color(0xFF012169),0f,0f,w,h); rect(Color.White,w*.40f,0f,w*.60f,h); rect(Color.White,0f,h*.34f,w,h*.66f); rect(Color(0xFFC8102E),w*.45f,0f,w*.55f,h); rect(Color(0xFFC8102E),0f,h*.42f,w,h*.58f)
            }
            else -> { rect(Color(0xFF334155),0f,0f,w,h); rect(Color.White,w/3,0f,2*w/3,h); rect(Color(0xFFDC2626),2*w/3,0f,w,h) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanguageChips(options: List<Pair<String, String>>, current: String, onPick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (code, name) ->
            val selected = code == current
            val shape = RoundedCornerShape(12.dp)
            TvCard(
                onClick = { onPick(code) },
                modifier = Modifier.border(if (selected) 2.dp else 1.dp, if (selected) Accent else MaterialTheme.colorScheme.outlineVariant, shape),
                shape = shape,
                background = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = .20f) else MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    LanguageFlag(code, Modifier.size(width = 34.dp, height = 22.dp))
                    Text(name, color = MaterialTheme.colorScheme.onSurface, fontSize = if (LocalResponsiveMetrics.current.isTv) 17.sp else 15.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                }
            }
        }
    }
}
