package com.anes.tv.matches

import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.anes.tv.data.Store
import com.anes.tv.i18n.layoutDirectionFor
import com.anes.tv.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

private enum class MatchTab { TODAY, TOMORROW, LEAGUES }

private fun MatchTab.label(lang: String): String = when (this) {
    MatchTab.TODAY -> tr(lang, "اليوم", "Aujourd'hui", "Today")
    MatchTab.TOMORROW -> tr(lang, "غداً", "Demain", "Tomorrow")
    MatchTab.LEAGUES -> tr(lang, "البطولات", "Ligues", "Leagues")
}

private fun notificationsAllowed(ctx: Context): Boolean =
    Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchScheduleScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val lang = remember { store.language }
    val repo = remember { MatchRepository(ctx, store) }
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }

    var matches by remember { mutableStateOf<List<SimpleMatch>>(emptyList()) }
    var refreshing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableStateOf(MatchTab.TODAY) }
    var league by remember { mutableStateOf<String?>(null) }
    var openedId by remember { mutableStateOf<String?>(null) }
    // Looked up by id so the dialog follows score updates.
    matches.firstOrNull { it.id == openedId }?.let { MatchDetails(it, lang) { openedId = null } }
    var standings by remember { mutableStateOf(false) }
    var alarmTick by remember { mutableIntStateOf(0) }
    var notifOk by remember { mutableStateOf(notificationsAllowed(ctx)) }

    // Ticks once a second: drives the live status and the countdowns.
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000)
        }
    }

    fun refresh() {
        scope.launch {
            refreshing = true
            message = try {
                matches = withContext(Dispatchers.IO) { repo.refresh() }
                tr(lang, "تم تحديث الجدول", "Calendrier mis à jour", "Schedule updated")
            } catch (e: IllegalStateException) {
                e.message.orEmpty()
            } catch (_: Exception) {
                tr(
                    lang,
                    "تعذر التحديث، يُعرض آخر جدول محفوظ",
                    "Mise à jour impossible, dernier calendrier affiché",
                    "Update failed, showing the last saved schedule",
                )
            } finally {
                refreshing = false
            }
        }
    }

    LaunchedEffect(Unit) {
        matches = withContext(Dispatchers.IO) { repo.cached() }
        refresh()
        // Every 10 minutes, and only while a match should be playing, to save data.
        while (true) {
            delay(10 * 60_000L)
            val t = System.currentTimeMillis()
            val playing = matches.any { it.phase !in FINISHED_PHASES && t - it.startTimeMs in 0L..3 * 3_600_000L }
            if (playing) refresh()
        }
    }


    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                message = try {
                    val text = withContext(Dispatchers.IO) {
                        ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    }
                    matches = withContext(Dispatchers.IO) { repo.importText(text) }
                    tr(lang, "تم استيراد الملف", "Fichier importé", "File imported")
                } catch (_: Exception) {
                    tr(
                        lang,
                        "ملف غير صالح: لا توجد مباريات",
                        "Fichier invalide : aucun match",
                        "Invalid file: no matches",
                    )
                }
            }
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifOk = granted
    }

    fun onBell(m: SimpleMatch) {
        if (MatchAlarms.isSet(ctx, m)) {
            MatchAlarms.cancel(ctx, m)
            message = tr(lang, "أُلغي التذكير", "Rappel annulé", "Reminder removed")
        } else if (!notifOk) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (MatchAlarms.schedule(ctx, m)) {
            message = tr(lang, "سيصلك تنبيه قبل 15 دقيقة", "Rappel 15 min avant le match", "Reminder set for 15 min before")
        } else {
            message = tr(lang, "فات وقت التذكير لهذه المباراة", "Trop tard pour ce rappel", "Too late for this reminder")
        }
        alarmTick++
    }

    val todayDate = LocalDate.now(zone)
    val leagues = remember(matches) { matches.map { it.league }.distinct() }
    val visible = remember(matches, tab, league, todayDate) {
        when (tab) {
            MatchTab.TODAY -> matches.filter { it.date == todayDate.toString() }
            MatchTab.TOMORROW -> matches.filter { it.date == todayDate.plusDays(1).toString() }
            MatchTab.LEAGUES -> matches.filter { league == null || it.league == league }
        }
    }

    if (standings) {
        StandingsScreen(lang) { standings = false }
        return
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionFor(lang)) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                }
                Text(
                    tr(lang, "المباريات", "Matchs", "Matches"),
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    MatchTab.entries.forEach { t ->
                        FilterChip(selected = tab == t, onClick = { tab = t }, label = { Text(t.label(lang)) })
                    }
                    FilterChip(selected = false, onClick = { standings = true }, label = { Text(tr(lang, "الترتيب", "Classement", "Standings")) })
                }
                IconButton(onClick = { importPicker.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
                    Icon(Icons.Default.FileOpen, contentDescription = tr(lang, "استيراد ملف", "Importer", "Import"))
                }
                IconButton(onClick = { refresh() }, enabled = !refreshing) {
                    Icon(Icons.Default.Refresh, contentDescription = tr(lang, "تحديث", "Actualiser", "Refresh"))
                }
            }

            if (tab == MatchTab.LEAGUES) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    item {
                        FilterChip(
                            selected = league == null,
                            onClick = { league = null },
                            label = { Text(tr(lang, "الكل", "Tout", "All")) },
                        )
                    }
                    items(leagues) { l ->
                        FilterChip(
                            selected = league == l,
                            onClick = { league = l },
                            label = { Text(l) },
                        )
                    }
                }
            }

            message?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }

            Spacer(Modifier.height(8.dp))

            Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (visible.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    tr(lang, "لا توجد مباريات في هذا القسم", "Aucun match dans cette section", "No matches in this section"),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    } else {
                        items(visible, key = { it.id }) { m ->
                            val alarmOn = remember(alarmTick, m.id) { MatchAlarms.isSet(ctx, m) }
                            val canRemind = m.startTimeMs - REMINDER_LEAD_MS > now
                            MatchCard(
                                m = m,
                                now = now,
                                lang = lang,
                                alarmOn = alarmOn,
                                canRemind = canRemind,
                                onBell = { onBell(m) },
                                onOpen = { openedId = m.id },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatchCard(
    m: SimpleMatch,
    now: Long,
    lang: String,
    alarmOn: Boolean,
    canRemind: Boolean,
    onBell: () -> Unit,
    onOpen: () -> Unit,
) {
    val status = m.statusNow(now)
    val msLeft = m.startTimeMs - now

    Card(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    m.league,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                StatusBadge(status, msLeft, lang)
                if (status == MatchStatus.UPCOMING) {
                    IconButton(onClick = onBell, enabled = alarmOn || canRemind, modifier = Modifier.size(32.dp)) {
                        Icon(
                            if (alarmOn) Icons.Default.Notifications else Icons.Default.NotificationsNone,
                            contentDescription = tr(lang, "تذكير", "Rappel", "Reminder"),
                            modifier = Modifier.size(20.dp),
                            tint = if (alarmOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                TeamSide(m.homeTeam, m.homeLogo, Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(70.dp)) {
                    val scored = status != MatchStatus.UPCOMING && m.homeScore != null && m.awayScore != null
                    // Home is on the right in Arabic, so each number stays next to its team.
                    Text(
                        if (scored) "${m.homeScore} - ${m.awayScore}" else m.time,
                        style = MaterialTheme.typography.titleLarge.copy(
                            textDirection = if (lang == "ar") androidx.compose.ui.text.style.TextDirection.Rtl
                            else androidx.compose.ui.text.style.TextDirection.Ltr,
                        ),
                    )
                    val played = when {
                        status != MatchStatus.LIVE -> null
                        m.phase == "HT" -> tr(lang, "استراحة", "Mi-temps", "Half-time")
                        else -> m.minute?.let { "$it'" }
                    }
                    Text(played ?: if (scored) m.time else m.date, style = MaterialTheme.typography.labelSmall)
                }
                TeamSide(m.awayTeam, m.awayLogo, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MatchDetails(m: SimpleMatch, lang: String, onClose: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.fillMaxWidth(0.95f),
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(m.league) },
        text = {
            Column(
                Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TeamSide(m.homeTeam, m.homeLogo, Modifier.weight(1f))
                    val score = if (m.homeScore != null && m.awayScore != null) "${m.homeScore} : ${m.awayScore}" else m.time
                    Text(score, style = MaterialTheme.typography.headlineSmall)
                    TeamSide(m.awayTeam, m.awayLogo, Modifier.weight(1f))
                }
                Text("${m.date}  ${m.time}")
                if (m.round.isNotEmpty()) Text(m.round)
                if (m.venue.isNotEmpty()) Text(m.venue)
                com.anes.tv.ui.LineupContent(lang, m, m.toQuery())
                listOf(m.homeTeam to m.homeRecent, m.awayTeam to m.awayRecent).forEach { (team, list) ->
                    Text(tr(lang, "آخر نتائج $team", "Derniers résultats : $team", "Recent results: $team"), style = MaterialTheme.typography.titleSmall)
                    if (list.isEmpty()) Text(tr(lang, "لا توجد نتائج محفوظة بعد", "Pas encore de résultats", "No saved results yet"))
                    list.forEach { r ->
                        val outcome = when {
                            r.scored > r.conceded -> tr(lang, "فوز", "Victoire", "Won")
                            r.scored < r.conceded -> tr(lang, "خسارة", "Défaite", "Lost")
                            else -> tr(lang, "تعادل", "Nul", "Draw")
                        }
                        val goals = "${maxOf(r.scored, r.conceded)}-${minOf(r.scored, r.conceded)}"
                        Text("$outcome $goals • ${r.opponent} • ${r.date}")
                    }
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onClose) { Text(tr(lang, "إغلاق", "Fermer", "Close")) } },
    )
}

@Composable
private fun TeamSide(name: String, logo: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (logo.isNotEmpty()) {
            coil.compose.AsyncImage(model = crest(logo), contentDescription = null, modifier = Modifier.size(30.dp))
            Spacer(Modifier.height(4.dp))
        }
        Text(
            name,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StatusBadge(status: MatchStatus, msLeft: Long, lang: String) {
    val soon = msLeft in 1L..(6L * 3_600_000L)
    val pair: Pair<String, Color> = when (status) {
        MatchStatus.LIVE -> Pair(tr(lang, "مباشر الآن", "EN DIRECT", "LIVE"), Color(0xFFE53935))
        MatchStatus.UPCOMING ->
            if (soon) Pair(formatCountdown(msLeft), Color(0xFF1E88E5))
            else Pair(tr(lang, "قادمة", "À venir", "Upcoming"), Color(0xFF546E7A))
        MatchStatus.FINISHED -> Pair(tr(lang, "انتهت", "Terminé", "Finished"), Color(0xFF616161))
        MatchStatus.POSTPONED -> Pair(tr(lang, "مؤجلة", "Reporté", "Postponed"), Color(0xFF8D6E63))
        MatchStatus.CANCELLED -> Pair(tr(lang, "ملغاة", "Annulé", "Cancelled"), Color(0xFF8D6E63))
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(pair.second)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(pair.first, color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}
