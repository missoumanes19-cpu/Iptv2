package com.anes.tv.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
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
import com.anes.tv.matches.AttemptOutcome
import com.anes.tv.matches.FixtureIdentity
import com.anes.tv.matches.LineupProvider
import com.anes.tv.matches.LineupResult
import com.anes.tv.matches.MatchQuery
import com.anes.tv.matches.MatchStatus
import com.anes.tv.matches.NoLineupReason
import com.anes.tv.matches.Pitch
import com.anes.tv.matches.SideLineups
import com.anes.tv.matches.SimpleMatch
import com.anes.tv.matches.TitleQuery
import com.anes.tv.matches.statusNow
import com.anes.tv.matches.toQuery

/** One-button lineup view. It never asks the viewer to search or choose another fixture or source. */
@Composable
internal fun LineupDialog(
    lang: String,
    match: SimpleMatch?,
    title: String,
    scheduleLoading: Boolean,
    candidates: List<SimpleMatch>,
    onClose: () -> Unit,
) {
    val named = remember(title) { TitleQuery.parse(title) }
    // The guide names home first: never accept the reverse fixture from the schedule.
    val scheduled = match?.takeIf {
        named == null || (FixtureIdentity.sameTeam(named.home, it.homeTeam) && FixtureIdentity.sameTeam(named.away, it.awayTeam))
    }
    // When the channel name does not say which match is on, the viewer picks it from the list.
    var picked by remember(title) { mutableStateOf<SimpleMatch?>(null) }
    val shownMatch = picked ?: scheduled
    val query = shownMatch?.toQuery() ?: named
    val choices = remember(candidates) {
        val now = System.currentTimeMillis()
        candidates.filter { it.startTimeMs - now in -24 * 3_600_000L..72 * 3_600_000L }.sortedBy { it.startTimeMs }
    }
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
                            Text(
                                query?.let { "${it.home}  —  ${it.away}" }
                                    ?: tr(lang, "تشكيلة المباراة", "Compositions", "Line-ups"),
                                Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            TextButton(onClick = onClose) { Text("✕") }
                        }
                        when {
                            query != null -> LineupContent(lang, shownMatch, query)
                            scheduleLoading -> Loading(lang)
                            choices.isEmpty() -> Message(tr(lang, "لا توجد مباريات قريبة", "Aucun match proche", "No matches soon"))
                            else -> {
                                Message(tr(lang, "اختر المباراة", "Choisissez le match", "Pick the match"))
                                choices.forEach { m ->
                                    OutlinedButton(onClick = { picked = m }, modifier = Modifier.fillMaxWidth()) {
                                        Text("${m.homeTeam} — ${m.awayTeam}  •  ${m.date} ${m.time}", textAlign = TextAlign.Center)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Searches every source for [query] and shows the first verified line-up. */
@Composable
internal fun LineupContent(lang: String, match: SimpleMatch?, query: MatchQuery) {
    val context = LocalContext.current
    var retry by remember(query.cacheKey) { mutableIntStateOf(0) }
    var result by remember(query.cacheKey) { mutableStateOf<LineupResult?>(null) }
    var searching by remember(query.cacheKey) { mutableStateOf(true) }
    LaunchedEffect(query.cacheKey, retry) {
        searching = true
        while (true) {
            result = LineupProvider.get(context).find(query, force = retry > 0 && searching)
            searching = false
            // Keep a running match up to date; the service's short cache prevents extra requests.
            val f = result?.fixture ?: break
            if (f.phase !in setOf("1H", "HT", "2H", "ET", "BT", "P", "LIVE", "INT", "SUSP")) break
            kotlinx.coroutines.delay(125_000L)
        }
    }
    val found = result
    if (searching || found == null) {
        Loading(lang)
        return
    }

    val shown = merged(match, query, found)
    val score = if (shown.homeScore != null && shown.awayScore != null) "${shown.homeScore} : ${shown.awayScore}" else shown.time
    val now = System.currentTimeMillis()
    val status = when (shown.statusNow(now)) {
        MatchStatus.LIVE -> tr(lang, "مباشر", "En direct", "Live")
        MatchStatus.UPCOMING -> tr(lang, "قادمة", "À venir", "Upcoming")
        MatchStatus.FINISHED -> tr(lang, "انتهت", "Terminé", "Finished")
        MatchStatus.POSTPONED -> tr(lang, "مؤجلة", "Reporté", "Postponed")
        MatchStatus.CANCELLED -> tr(lang, "ملغاة", "Annulé", "Cancelled")
    }
    if (shown.startTimeMs > 0L) {
        Note("$score • $status • ${shown.date}" + if (shown.league.isNotEmpty()) " • ${shown.league}" else "")
    }

    // Any match that has not finished and has no official elevens yet.
    val early = !found.hasLineup && (shown.startTimeMs <= 0L ||
        shown.statusNow(now).let { it == MatchStatus.UPCOMING || it == MatchStatus.LIVE })
    if (early) {
        var loading by remember(query.cacheKey) { mutableStateOf(true) }
        var guess by remember(query.cacheKey) { mutableStateOf<SideLineups?>(null) }
        LaunchedEffect(query.cacheKey, retry) {
            loading = true
            guess = LineupProvider.expected(context, query)
            loading = false
        }
        if (loading) {
            Loading(lang)
            return
        }
        val side = guess
        if (side != null && (side.home != null || side.away != null)) {
            Message(tr(lang, "تشكيلة متوقعة (ليست رسمية)", "Composition probable (non officielle)", "Expected line-up (not official)"))
            Note(tr(lang, "من آخر مباراة لكل فريق. الرسمية تظهر قبل المباراة بنحو ساعة.",
                "D'après le dernier match de chaque équipe. L'officielle sort environ une heure avant.",
                "From each team's last match. The official one appears about an hour before kick-off."))
            Pitch(shown.copy(homeLineup = side.home, awayLineup = side.away), lang)
            TextButton(onClick = { retry++ }, modifier = Modifier.fillMaxWidth()) {
                Text(tr(lang, "تحديث", "Actualiser", "Refresh"))
            }
            return
        }
    }

    if (!found.hasLineup) {
        Message(tr(lang, "التشكيلة غير متوفرة", "Composition indisponible", "Line-up unavailable"))
        Note(
            when (found.reason) {
                NoLineupReason.OFFLINE -> tr(lang, "لا يوجد اتصال بالإنترنت", "Pas de connexion", "No internet connection")
                NoLineupReason.TOO_EARLY -> tr(lang, "لم تُعلن بعد، تُنشر قبل المباراة بنحو ساعة", "Pas encore annoncée", "Not announced yet")
                NoLineupReason.POSTPONED -> tr(lang, "المباراة مؤجلة", "Match reporté", "Match postponed")
                NoLineupReason.CANCELLED -> tr(lang, "المباراة ملغاة", "Match annulé", "Match cancelled")
                NoLineupReason.SOURCES_FAILED -> tr(lang, "تعذر الاتصال بالمصادر", "Sources injoignables", "The sources could not be reached")
                else -> tr(lang, "لا توجد تشكيلة موثوقة في المصادر", "Aucune composition fiable", "No source has a reliable line-up")
            },
        )
        // What each source answered, so that a failure can be diagnosed from a screenshot.
        Note(
            found.attempts.joinToString("\n") { a ->
                "${a.source}: " + when (a.outcome) {
                    AttemptOutcome.NO_KEY -> tr(lang, "لا يوجد مفتاح", "Pas de clé", "No key")
                    AttemptOutcome.NOT_FOUND -> tr(lang, "لم يجد المباراة", "Match introuvable", "Match not found")
                    AttemptOutcome.EMPTY -> tr(lang, "وجد المباراة دون تشكيلة", "Sans composition", "No line-up")
                    AttemptOutcome.FOUND -> tr(lang, "وجد تشكيلة", "Trouvée", "Found")
                    AttemptOutcome.NETWORK -> tr(lang, "تعذر الاتصال", "Injoignable", "Unreachable")
                    AttemptOutcome.ERROR -> tr(lang, "رد بخطأ", "Erreur", "Error")
                }
            },
        )
        TextButton(onClick = { retry++ }, modifier = Modifier.fillMaxWidth()) {
            Text(tr(lang, "إعادة المحاولة", "Réessayer", "Retry"))
        }
        return
    }

    if (shown.statusNow(now) == MatchStatus.FINISHED && now - shown.startTimeMs > 6 * 3_600_000L) {
        Note(tr(lang, "تشكيلة مباراة سابقة بتاريخ ${shown.date}", "Composition du match du ${shown.date}", "Line-up of the match played ${shown.date}"))
    }
    Pitch(shown, lang)
    if (!found.complete) {
        Note(tr(lang, "تشكيلة أحد الفريقين غير متوفرة", "Composition d'une équipe indisponible", "One team's line-up is unavailable"))
    }
    val kind = if (found.confirmed) {
        tr(lang, "تشكيلة رسمية", "Composition officielle", "Official line-up")
    } else {
        tr(lang, "تشكيلة معلنة، غير مؤكدة رسمياً", "Composition non confirmée", "Reported, not officially confirmed")
    }
    Note("$kind • ${found.sources.joinToString(" + ")}")
}

/** The schedule entry updated with what the sources say now. */
private fun merged(match: SimpleMatch?, query: MatchQuery, found: LineupResult): SimpleMatch {
    val f = found.fixture
    val start = f?.startMs ?: match?.startTimeMs ?: query.startMs
    val local = start?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()) }
    val base = match ?: SimpleMatch(
        id = query.id,
        league = f?.league.orEmpty(),
        homeTeam = query.home,
        awayTeam = query.away,
        date = if (query.season == null) query.date else "",
        time = "",
        startTimeMs = start ?: 0L,
        status = MatchStatus.UPCOMING,
    )
    return base.copy(
        date = local?.toLocalDate()?.toString() ?: base.date,
        time = local?.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) ?: base.time,
        startTimeMs = start ?: base.startTimeMs,
        phase = f?.phase?.ifEmpty { null } ?: base.phase,
        homeScore = f?.homeScore ?: base.homeScore,
        awayScore = f?.awayScore ?: base.awayScore,
        minute = f?.minute ?: base.minute,
        // Only what the search verified; never whatever happened to be in the old schedule file.
        homeLineup = found.home,
        awayLineup = found.away,
    )
}

@Composable
private fun Loading(lang: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator()
        Note(tr(lang, "جارٍ البحث عن التشكيلة...", "Recherche de la composition...", "Searching for the line-up..."))
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text,
        Modifier.fillMaxWidth().padding(vertical = 20.dp),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
