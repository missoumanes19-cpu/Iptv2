package com.anes.tv.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.anes.tv.i18n.layoutDirectionFor
import com.anes.tv.i18n.tr
import com.anes.tv.matches.Pitch
import com.anes.tv.matches.SimpleMatch

/** Line-ups over the player. A match picked by hand is remembered for that channel. */
@Composable
internal fun LineupDialog(
    lang: String,
    channelKey: String,
    detected: SimpleMatch?,
    candidates: List<SimpleMatch>,
    onClose: () -> Unit,
) {
    val prefs = LocalContext.current.getSharedPreferences("lineup_choice", Context.MODE_PRIVATE)
    var chosen by remember { mutableStateOf(prefs.getString(channelKey, null)) }
    var picking by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    // Looked up by id so a refresh updates what is on screen.
    val match = candidates.firstOrNull { it.id == chosen } ?: detected

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionFor(lang)) {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                // The pitch is twice as wide as it is high: size the panel so it fits the screen.
                val width = minOf(maxWidth * .94f, (maxHeight - 96.dp) * 2f)
                Surface(Modifier.width(width).heightIn(max = maxHeight * .96f), shape = MaterialTheme.shapes.large) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val title = match?.let {
                                val score = if (it.homeScore != null && it.awayScore != null) "${it.homeScore} : ${it.awayScore}" else it.time
                                val minute = it.minute?.let { m -> "  $m'" }.orEmpty()
                                "${it.homeTeam}   $score$minute   ${it.awayTeam}"
                            } ?: tr(lang, "تشكيلة المباراة", "Compositions", "Line-ups")
                            Text(title, Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (match != null && candidates.size > 1) {
                                TextButton(onClick = { picking = !picking; if (!picking) search = "" }) { Text(tr(lang, "تغيير المباراة", "Changer", "Change match")) }
                            }
                            TextButton(onClick = onClose) { Text("✕") }
                        }
                        if (match == null || picking) {
                            if (candidates.isEmpty()) {
                                Text(tr(lang, "لا توجد تشكيلات متاحة حالياً", "Aucune composition disponible", "No line-ups available yet"))
                            }
                            OutlinedTextField(
                                search, { search = it }, Modifier.fillMaxWidth(), singleLine = true,
                                label = { Text(tr(lang, "ابحث باسم الفريق", "Chercher une équipe", "Search a team")) },
                            )
                            candidates.filter { "${it.homeTeam} ${it.awayTeam}".contains(search.trim(), ignoreCase = true) }
                                .take(30).forEach { c ->
                                OutlinedButton(
                                    onClick = { chosen = c.id; picking = false; search = ""; prefs.edit().putString(channelKey, c.id).apply() },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("${c.homeTeam} - ${c.awayTeam}   ${c.date}") }
                            }
                        } else {
                            Pitch(match, lang)
                        }
                    }
                }
            }
        }
    }
}
