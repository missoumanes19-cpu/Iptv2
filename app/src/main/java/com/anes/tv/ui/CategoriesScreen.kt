package com.anes.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import com.anes.tv.data.Kind
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.unit.dp
import com.anes.tv.data.CategoryFavorites
import com.anes.tv.data.CategoryScanner
import com.anes.tv.data.Channel
import com.anes.tv.data.ChannelCategory
import com.anes.tv.data.ChannelLanguage
import com.anes.tv.data.LanguageSorter
import com.anes.tv.data.SmartClassifier
import com.anes.tv.data.Store
import com.anes.tv.data.buildHttpClient
import com.anes.tv.i18n.layoutDirectionFor
import com.anes.tv.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SOURCES_KEY = "category_scan_sources"

/** The five lists, in the order: sport, movies, news, music, kids. */
private val CATEGORY_ORDER = listOf(
    ChannelCategory.SPORTS,
    ChannelCategory.MOVIES,
    ChannelCategory.NEWS,
    ChannelCategory.MUSIC,
    ChannelCategory.KIDS,
)

private sealed interface ScanState {
    data object Idle : ScanState
    data object Searching : ScanState
    data class Done(val count: Int) : ScanState
}

private fun ChannelCategory.label(lang: String): String = when (this) {
    ChannelCategory.SPORTS -> tr(lang, "رياضة", "Sport", "Sports")
    ChannelCategory.MOVIES -> tr(lang, "أفلام", "Films", "Movies")
    ChannelCategory.NEWS -> tr(lang, "أخبار", "Actualités", "News")
    ChannelCategory.MUSIC -> tr(lang, "موسيقى", "Musique", "Music")
    ChannelCategory.KIDS -> tr(lang, "أطفال", "Enfants", "Kids")
    else -> tr(lang, "أخرى", "Autres", "Other")
}

private fun autoLabel(s: ScanState, lang: String): String = when (s) {
    ScanState.Idle -> tr(lang, "بحث تلقائي", "Recherche auto", "Auto search")
    ScanState.Searching -> tr(lang, "جارٍ البحث…", "Recherche…", "Searching…")
    is ScanState.Done -> tr(lang, "أُضيف ${s.count}", "Ajoutés : ${s.count}", "Added: ${s.count}")
}

private fun Store.scanSources(): List<String> =
    getJson(SOURCES_KEY)?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

/**
 * Favorites lists. They are stored apart from the normal favorites of the home screen.
 * Auto search scans every category at once and shows what it added. Manual search adds chosen channels.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    channels: List<Channel>, onBack: () -> Unit,
    onPlay: (List<Channel>, Int) -> Unit, onOpenSeries: (Channel) -> Unit,
) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val favs = remember { CategoryFavorites(store) }
    val lang = remember { store.language }
    val client = remember { buildHttpClient(store) }
    val scope = rememberCoroutineScope()
    // Known channel names (assets/channel_names.json) are loaded once and used by every scan.
    remember(ctx) { SmartClassifier.loadDictionary(ctx) }

    var tab by remember { mutableStateOf(0) }
    var version by remember { mutableIntStateOf(0) }
    var autoState by remember { mutableStateOf<ScanState>(ScanState.Idle) }
    var lastAdded by remember { mutableStateOf<Map<ChannelCategory, List<Channel>>>(emptyMap()) }
    val sources = remember { store.scanSources() }
    var manualQuery by remember { mutableStateOf("") }
    var showManual by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }

    val category = CATEGORY_ORDER[tab]

    LaunchedEffect(tab) { manualQuery = "" }

    val saved by androidx.compose.runtime.produceState(emptyList<Channel>(), version, tab) {
        value = withContext(Dispatchers.IO) { LanguageSorter.sort(favs.load(category), lang) }
    }
    val savedKeys = remember(saved) { saved.mapTo(HashSet()) { it.favKey } }
    val addedNow = lastAdded[category].orEmpty()
    val manualResults = remember(manualQuery, channels) {
        val q = manualQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else channels.asSequence()
            .filter { it.name.lowercase().contains(q) }
            .distinctBy { it.favKey }
            .take(60)
            .toList()
            .let { LanguageSorter.sort(it, lang) }
    }

    val shown = remember(saved, addedNow, manualQuery, manualResults) {
        if (manualQuery.isBlank()) (addedNow + saved).distinctBy { it.favKey } else manualResults
    }
    val live = remember(shown) { shown.filter { it.kind == Kind.LIVE } }
    fun play(ch: Channel) {
        when (ch.kind) {
            Kind.SERIES -> onOpenSeries(ch)
            Kind.VOD -> onPlay(listOf(ch), 0)
            Kind.LIVE -> onPlay(live, live.indexOf(ch))
        }
    }

    // Auto search: every loaded channel and every online source, for all five categories.
    fun runAuto() {
        scope.launch {
            autoState = ScanState.Searching
            val limit = if (store.weakDevice) 200 else 500
            val outcome = withContext(Dispatchers.IO) {
                try {
                    // One source at a time, keeping only the matches, so a TV does not run out of memory.
                    val found = LinkedHashMap<ChannelCategory, LinkedHashMap<String, Channel>>()
                    fun collect(list: List<Channel>) {
                        for ((c, items) in CategoryScanner.groupByCategory(list, lang)) {
                            val bucket = found.getOrPut(c) { LinkedHashMap() }
                            for (ch in items) if (bucket.size < limit) bucket.putIfAbsent(ch.favKey, ch)
                        }
                    }
                    collect(channels)
                    for (src in sources) collect(CategoryScanner.fetchAll(client, listOf(src)))
                    val added = LinkedHashMap<ChannelCategory, List<Channel>>()
                    for (c in CATEGORY_ORDER) added[c] = favs.merge(c, found[c]?.values?.toList().orEmpty())
                    added to found.keys.toSet()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: OutOfMemoryError) {
                    null
                } catch (e: Exception) {
                    null
                }
            }
            if (outcome == null) {
                autoState = ScanState.Idle
                version++
                android.widget.Toast.makeText(ctx, tr(lang, "تعذر إكمال البحث", "Recherche impossible", "Search could not finish"), android.widget.Toast.LENGTH_LONG).show()
                return@launch
            }
            val (result, matches) = outcome
            manualQuery = ""
            val current = CATEGORY_ORDER[tab]
            if (result[current].isNullOrEmpty()) {
                val first = CATEGORY_ORDER.indexOfFirst { !result[it].isNullOrEmpty() }
                if (first >= 0) tab = first
                else if (current !in matches) tab = CATEGORY_ORDER.indexOfFirst { it in matches }.takeIf { it >= 0 } ?: tab
            }
            lastAdded = result
            autoState = ScanState.Done(result.values.sumOf { it.size })
            version++
        }
    }

    fun removeFav(ch: Channel) {
        favs.remove(category, ch.favKey)
        lastAdded = lastAdded.mapValues { (k, v) -> if (k == category) v.filter { it.favKey != ch.favKey } else v }
        version++
    }

    fun deleteChannels(targets: List<ChannelCategory>) {
        targets.forEach { favs.clear(it) }
        lastAdded = lastAdded.filterKeys { it !in targets }
        autoState = ScanState.Idle
        askDelete = false
        version++
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionFor(lang)) {
        if (askDelete) {
            AlertDialog(
                onDismissRequest = { askDelete = false },
                title = { Text(tr(lang, "حذف القنوات", "Supprimer les chaînes", "Delete channels")) },
                text = {
                    Text(tr(lang,
                        "سيتم حذف القنوات من قوائم هذه الصفحة، بما فيها المضافة يدوياً.",
                        "Les chaînes de ces listes seront supprimées, y compris les ajouts manuels.",
                        "Channels in these lists will be deleted, including manually added ones."))
                },
                confirmButton = {
                    Column(horizontalAlignment = Alignment.End) {
                        TextButton(onClick = { deleteChannels(listOf(category)) }) {
                            Text(tr(lang, "حذف قائمة ${category.label(lang)}", "Supprimer la liste ${category.label(lang)}", "Delete the ${category.label(lang)} list"))
                        }
                        TextButton(onClick = { deleteChannels(CATEGORY_ORDER) }) {
                            Text(tr(lang, "حذف كل القوائم", "Supprimer toutes les listes", "Delete all lists"))
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { askDelete = false }) { Text(tr(lang, "إلغاء", "Annuler", "Cancel")) }
                },
            )
        }
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                }
                Text(
                    tr(lang, "المفضلة", "Favoris", "Favorites"),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = { runAuto() }, enabled = autoState != ScanState.Searching) {
                    if (autoState == ScanState.Searching) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Search, contentDescription = null)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(autoLabel(autoState, lang))
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    showManual = !showManual
                    if (!showManual) manualQuery = ""
                }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(tr(lang, "بحث يدوي", "Recherche manuelle", "Manual search"))
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { askDelete = true }, enabled = autoState != ScanState.Searching) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(tr(lang, "حذف", "Supprimer", "Delete"))
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(Modifier.weight(1f).fillMaxWidth()) {
                // Categories stacked vertically on the left.
                Column(Modifier.width(160.dp).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CATEGORY_ORDER.forEachIndexed { i, c ->
                        val selected = tab == i
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { tab = i }
                                .padding(14.dp),
                        ) {
                            Text(
                                c.label(lang),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }

                Spacer(Modifier.width(16.dp))

                Column(Modifier.weight(1f).fillMaxHeight()) {
                    // Manual add: opened by the header button; tap + to add the channels you choose.
                    if (showManual) {
                    OutlinedTextField(
                        value = manualQuery,
                        onValueChange = { manualQuery = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(
                                tr(
                                    lang,
                                    "ابحث عن قناة لإضافتها يدوياً",
                                    "Chercher une chaîne à ajouter",
                                    "Search a channel to add",
                                )
                            )
                        },
                    )

                    Spacer(Modifier.height(8.dp))
                    }

                    val listState = rememberLazyListState()
                    LaunchedEffect(tab, manualQuery, autoState) { listState.scrollToItem(0) }
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    ) {
                        if (manualQuery.isBlank()) {
                            if (addedNow.isNotEmpty()) {
                                item {
                                    Text(
                                        tr(lang, "أُضيفت في آخر فحص (${addedNow.size})", "Ajoutées au dernier scan (${addedNow.size})", "Added in the last scan (${addedNow.size})"),
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                }
                            } else if (autoState is ScanState.Done) {
                                item {
                                    Text(
                                        tr(lang, "لم تُضف قنوات جديدة في آخر فحص", "Aucune nouvelle chaîne au dernier scan", "No new channels in the last scan"),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }

                            item {
                                Text(
                                    tr(lang, "القنوات المضافة (${saved.size})", "Chaînes ajoutées (${saved.size})", "Added channels (${saved.size})"),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                            }
                            if (saved.isEmpty()) {
                                item {
                                    Text(
                                        tr(
                                            lang,
                                            "لا توجد قنوات بعد. اضغط «بحث تلقائي» أو «بحث يدوي».",
                                            "Aucune chaîne. Appuyez sur « Recherche auto » ou cherchez.",
                                            "No channels yet. Tap “Auto search” or search manually.",
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                            items(shown, key = { "saved_" + it.favKey }) { ch ->
                                FavoriteChannelRow(ch, { play(ch) }) {
                                    IconButton(onClick = { removeFav(ch) }) {
                                        Icon(Icons.Default.Star, contentDescription = tr(lang, "إزالة من المفضلة", "Retirer des favoris", "Remove from favorites"), tint = Color(0xFFFFC107))
                                    }
                                }
                            }
                        } else {
                            item {
                                Text(tr(lang, "نتائج البحث", "Résultats", "Results"), style = MaterialTheme.typography.titleSmall)
                            }
                            items(manualResults, key = { "res_" + it.favKey }) { ch ->
                                val on = ch.favKey in savedKeys
                                FavoriteChannelRow(ch, { play(ch) }) {
                                    IconButton(
                                        onClick = {
                                            favs.merge(category, listOf(ch))
                                            version++
                                        },
                                        enabled = !on,
                                    ) {
                                        Icon(
                                            if (on) Icons.Default.Star else Icons.Default.Add,
                                            contentDescription = if (on) tr(lang, "في المفضلة", "Dans les favoris", "In favorites") else tr(lang, "إضافة للمفضلة", "Ajouter aux favoris", "Add to favorites"),
                                            tint = if (on) Color(0xFFFFC107) else MaterialTheme.colorScheme.primary,
                                        )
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

@Composable
private fun FavoriteChannelRow(ch: Channel, onPlay: () -> Unit, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        ChannelRow(ch, fav = false, onClick = onPlay, onLongClick = null, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(4.dp))
        LanguageBadge(ch.language)
        trailing()
    }
}

@Composable
private fun LanguageBadge(lang: ChannelLanguage) {
    if (lang == ChannelLanguage.OTHER) return
    val (text, color) = when (lang) {
        ChannelLanguage.AR -> Pair("AR", Color(0xFF2E7D32))
        ChannelLanguage.FR -> Pair("FR", Color(0xFF1565C0))
        ChannelLanguage.EN -> Pair("EN", Color(0xFFEF6C00))
        ChannelLanguage.OTHER -> Pair("", Color.Transparent)
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(text, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}
