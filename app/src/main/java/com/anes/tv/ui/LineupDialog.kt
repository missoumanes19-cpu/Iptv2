package com.anes.tv.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

/** One-button lineup view. It never asks the viewer to search or choose another fixture. */
@Composable
internal fun LineupDialog(
    lang: String,
    match: SimpleMatch?,
    onClose: () -> Unit,
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionFor(lang)) {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val width = minOf(maxWidth * .94f, (maxHeight - 96.dp) * 2f)
                Surface(Modifier.width(width).heightIn(max = maxHeight * .96f), shape = MaterialTheme.shapes.large) {
                    Column(
                        Modifier.verticalScroll(rememberScrollState()).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val title = match?.let {
                                val score = if (it.homeScore != null && it.awayScore != null) "${it.homeScore} : ${it.awayScore}" else it.time
                                "${it.homeTeam}   $score   ${it.awayTeam}"
                            } ?: tr(lang, "تشكيلة المباراة", "Compositions", "Line-ups")
                            Text(title, Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = onClose) { Text("✕") }
                        }
                        Text(
                            match?.let { "${it.date} • ${it.league}" }
                                ?: tr(lang, "تعذر تحديد المباراة الصحيحة", "Match introuvable", "Exact match not found"),
                            Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (match == null || (match.homeLineup == null && match.awayLineup == null)) {
                            Text(
                                tr(lang, "التشكيلة غير متوفرة", "Composition indisponible", "Line-up unavailable"),
                                Modifier.fillMaxWidth().padding(vertical = 28.dp),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.titleMedium,
                            )
                        } else {
                            Pitch(match, lang)
                            if (match.homeLineup == null || match.awayLineup == null) {
                                Text(
                                    tr(lang, "تشكيلة أحد الفريقين غير متوفرة", "Composition d'une équipe indisponible", "One team's line-up is unavailable"),
                                    Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
