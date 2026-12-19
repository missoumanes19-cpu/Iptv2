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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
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
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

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

private fun Store.saveScanSources(list: List<String>) {
    putJson(SOURCES_KEY, list.distinct().joinToString("\n").ifEmpty { null })
}

/**
 * Favorites lists. They are stored apart from the normal favorites of the home screen.
 * Auto search scans every category at once and shows what it added. Manual search adds chosen channels.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(channels: List<Channel>, onBack: () -> Unit) {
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
    var sources by remember { mutableStateOf(store.scanSources()) }
    var newSource by remember { mutableStateOf("") }
    var manualQuery by remember { mutableStateOf("") }

    val category = CATEGORY_ORDER[tab]

    LaunchedEffect(tab) { manualQuery = "" }

    val saved = remember(version, tab) { LanguageSorter.sort(favs.load(category), lang) }
    val savedKeys = remember(version, tab) { saved.mapTo(HashSet()) { it.favKey } }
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

    // Auto search: every loaded channel and every online source, for all five categories.
    fun runAuto() {
        scope.launch {
            autoState = ScanState.Searching
            val result = withContext(Dispatchers.IO) {
                val remote = CategoryScanner.fetchAll(client, sources)
                val grouped = CategoryScanner.groupByCategory(channels + remote, lang)
                val added = LinkedHashMap<ChannelCategory, List<Channel>>()
                for (c in CATEGORY_ORDER) {
                    added[c] = favs.merge(c, grouped[c].orEmpty())
                }
                added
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

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionFor(lang)) {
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
            }

            Spacer(Modifier.height(12.dp))

            Row(Modifier.weight(1f).fillMaxWidth()) {
                // Categories stacked vertically on the left.
                Column(Modifier.width(160.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    // Online sources used by auto search (M3U or JSON links), kept on the device.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newSource,
                            onValueChange = { newSource = it },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("https://…/list.m3u") },
                        )
                        TextButton(onClick = {
                            val u = newSource.trim()
                            if (u.toHttpUrlOrNull() != null) {
                                sources = (sources + u).distinct()
                                store.saveScanSources(sources)
                                newSource = ""
                            }
                        }) {
                            Text(tr(lang, "إضافة رابط", "Ajouter", "Add link"))
                        }
                        if (sources.isNotEmpty()) {
                            TextButton(onClick = {
                                sources = emptyList()
                                store.saveScanSources(emptyList())
                            }) {
                                Text(tr(lang, "مسح (${sources.size})", "Effacer", "Clear"))
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // Manual add: search the loaded channels and tap + to add the ones you choose.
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

                    LazyColumn(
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
                                items(addedNow, key = { "new_" + it.favKey }) { ch ->
                                    ChannelRow(ch) {
                                        IconButton(onClick = { removeFav(ch) }) {
                                            Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFC107))
                                        }
                                    }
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
                                            "لا توجد قنوات بعد. اضغط «بحث تلقائي» أو ابحث يدوياً.",
                                            "Aucune chaîne. Appuyez sur « Recherche auto » ou cherchez.",
                                            "No channels yet. Tap “Auto search” or search manually.",
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                            items(saved, key = { "saved_" + it.favKey }) { ch ->
                                ChannelRow(ch) {
                                    IconButton(onClick = { removeFav(ch) }) {
                                        Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFC107))
                                    }
                                }
                            }
                        } else {
                            item {
                                Text(tr(lang, "نتائج البحث", "Résultats", "Results"), style = MaterialTheme.typography.titleSmall)
                            }
                            items(manualResults, key = { "res_" + it.favKey }) { ch ->
                                val on = ch.favKey in savedKeys
                                ChannelRow(ch) {
                                    IconButton(
                                        onClick = {
                                            favs.merge(category, listOf(ch))
                                            version++
                                        },
                                        enabled = !on,
                                    ) {
                                        Icon(
                                            if (on) Icons.Default.Star else Icons.Default.Add,
                                            contentDescription = null,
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
private fun ChannelRow(ch: Channel, trailing: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    ch.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    ch.group,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            LanguageBadge(ch.language)
            Spacer(Modifier.width(4.dp))
            trailing()
        }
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
