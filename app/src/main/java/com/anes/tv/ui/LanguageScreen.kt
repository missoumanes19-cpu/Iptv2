package com.anes.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * First-run language picker. The text is written in all three languages on purpose,
 * because the user has not chosen one yet.
 */
@Composable
fun LanguageScreen(onPick: (String) -> Unit) {
    val languages = listOf("ar" to "العربية", "en" to "English", "fr" to "Français")
    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(if (LocalUiStyle.current == "cinema") listOf(cinemaBg, Color(0xFF351014)) else if (LocalUiStyle.current == "premium") listOf(ink, slatePanel) else if (LocalUiStyle.current == "horizon") listOf(night, deck) else listOf(Color(0xFF150F2E), Color(0xFF2F1F66))))
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("ANES TV", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(10.dp))
        Text(
            "اختر لغة التطبيق  •  Choose your language  •  Choisissez la langue",
            style = MaterialTheme.typography.bodyLarge,
            color = if (LocalUiStyle.current == "cinema") Color.White else Color(0xFFD0C8E8),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            languages.forEach { (tag, label) ->
                TvCard(
                    onClick = { onPick(tag) },
                    modifier = if (LocalUiStyle.current != "classic") Modifier.weight(1f).height(88.dp) else Modifier.width(220.dp).height(120.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
