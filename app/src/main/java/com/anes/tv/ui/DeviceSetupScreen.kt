package com.anes.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.anes.tv.data.Store

/** Interface sizes (text, icons, boxes) suggested for each TV screen size in inches. */
private val TV_SIZES = listOf(
    32 to Triple(.85f, .95f, .95f),
    43 to Triple(.8f, .9f, .9f),
    50 to Triple(.75f, .85f, .85f),
    60 to Triple(.7f, .8f, .8f),
    75 to Triple(.65f, .7f, .7f),
)

/** First run, after the language: phone or TV, and for a TV the screen size. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceSetupScreen(store: Store, onDone: () -> Unit) {
    val lang = store.language
    fun tr(ar: String, en: String, fr: String) = pick(lang, ar, en, fr)
    var tv by remember { mutableStateOf(false) }
    BackHandler(enabled = tv) { tv = false }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
    ) {
        Text(
            if (tv) tr("ما حجم شاشة تلفازك؟", "What size is your TV?", "Quelle est la taille de votre téléviseur ?")
            else tr("على أي جهاز ستشاهد؟", "Which device are you using?", "Quel appareil utilisez-vous ?"),
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        key(tv) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (!tv) {
                    Option(Icons.Default.Tv, tr("تلفاز أو TV Box", "TV or TV box", "Téléviseur ou box TV"), Modifier.homeFocus()) { tv = true }
                    Option(Icons.Default.PhoneAndroid, tr("هاتف أو لوحي", "Phone or tablet", "Téléphone ou tablette")) {
                        UiScale.reset(store)
                        store.deviceType = "phone"
                        onDone()
                    }
                } else {
                    TV_SIZES.forEachIndexed { i, (inches, scale) ->
                        Option(Icons.Default.Tv, tr("$inches بوصة", "$inches inch", "$inches pouces"), if (i == 0) Modifier.homeFocus() else Modifier) {
                            UiScale.setText(scale.first, store)
                            UiScale.setIcons(scale.second, store)
                            UiScale.setBoxes(scale.third, store)
                            store.deviceType = "tv"
                            onDone()
                        }
                    }
                }
            }
        }
        Text(
            tr(
                "لا تقلق من الاختيار: يمكنك ضبط الحجم كما يريحك في أي وقت من الإعدادات ← حجم الواجهة.",
                "No worries: you can fine-tune the size any time in Settings → Interface size.",
                "Pas d'inquiétude : la taille se règle à tout moment dans Réglages → Taille de l'interface.",
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Option(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TvCard(onClick, modifier.width(150.dp).height(110.dp), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.align(Alignment.Center).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AppIcon(icon, null, Modifier.size(34.dp))
            Spacer(Modifier.height(8.dp))
            Text(label, textAlign = TextAlign.Center)
        }
    }
}
