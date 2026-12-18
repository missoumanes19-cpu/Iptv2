package com.anes.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anes.tv.data.CategoryFavorites
import com.anes.tv.data.CategoryScanner
import com.anes.tv.data.Channel
import com.anes.tv.data.ChannelCategory
import com.anes.tv.data.ChannelLanguage
import com.anes.tv.data.LanguageSorter
import com.anes.tv.data.Store
import com.anes.tv.data.buildHttpClient
import com.anes.tv.i18n.layoutDirectionFor
import com.anes.tv.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private const val SOURCES_KEY = "category_scan_sources"

private val CATEGORY_ORDER = listOf(
    ChannelCategory.SPORTS,
    ChannelCategory.MOVIES,
    ChannelCategory.MUSIC,
    ChannelCategory.KIDS,
    ChannelCategory.QURAN,
    ChannelCategory.NEWS,
    ChannelCategory.DOCUMENTARY,
)

private sealed interface ScanState {
    data object Idle : ScanState
    data object Scanning : ScanState
    data class Done(val count: Int) : ScanState
}

private sealed interface OnlineState {
    data object Idle : OnlineState
    data object Loading : OnlineState
    data class Ready(val items: List<Channel>, val failed: Int) : OnlineState
}

private fun ChannelCategory.label(lang: String): String = when (this) {
    ChannelCategory.SPORTS -> tr(lang, "الرياضة", "Sport", "Sports")
    ChannelCategory.MOVIES -> tr(lang, "الأفلام والمسلسلات", "Films & séries", "Movies & Series")
    ChannelCategory.MUSIC -> tr(lang, "الموسيقى", "Musique", "Music")
    ChannelCategory.KIDS -> tr(lang, "الأطفال", "Enfants", "Kids")
    ChannelCategory.QURAN -> tr(lang, "القرآن والدين", "Coran & religion", "Quran & Islamic")
    ChannelCategory.NEWS -> tr(lang, "الأخبار", "Actualités", "News")
    ChannelCategory.DOCUMENTARY -> tr(lang, "الوثائقيات", "Documentaires", "Documentary")
    ChannelCategory.OTHER -> tr(lang, "أخرى", "Autres", "Other")
}

private fun scanLabel(s: ScanState, lang: String): String = when (s) {
    ScanState.Idle -> tr(lang, "فحص القسم", "Analyser", "Scan")
    ScanState.Scanning -> tr(lang, "جارٍ الفحص…", "Analyse…", "Scanning…")
    is ScanState.Done -> tr(lang, "أُضيف ${s.count}", "Ajoutés : ${s.count}", "Added: ${s.count}")
}

private fun Store.scanSources(): List<String> =
    getJson(SOURCES_KEY)?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

private fun Store.saveScanSources(list: List<String>) {
    putJson(SOURCES_KEY, list.distinct().joinToString("\n").ifEmpty { null })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(channels: List<Channel>, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val favs = remember { CategoryFavorites(store) }
    val lang = remember { store.language }
    val client = remember { buildHttpClient(store) }
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(0) }
    var version by remember { mutableIntStateOf(0) }
    val scanStates = remember { mutableStateMapOf<ChannelCategory, ScanState>() }
    var online by remember { mutableStateOf<OnlineState>(OnlineState.Idle) }
    var sources by remember { mutableStateOf(store.scanSources()) }
    var newSource by remember { mutableStateOf("") }

    val category = CATEGORY_ORDER[tab]

    LaunchedEffect(tab) { online = OnlineState.Idle }

    // Re-read when the tab changes or a merge bumps `version`.
    val saved = remember(version, tab) { LanguageSorter.sort(favs.load(category), lang) }

    fun runScan(c: ChannelCategory) {
        scope.launch {
            scanStates[c] = ScanState.Scanning
            val added = withContext(Dispatchers.Default) {
                favs.merge(c, CategoryScanner.localScan(channels, c, lang))
            }
            scanStates[c] = ScanState.Done(added)
            version++
        }
    }

    fun runOnline(c: ChannelCategory) {
        scope.launch {
            online = OnlineState.Loading
            val res = withContext(Dispatchers.IO) {
                CategoryScanner.onlineScan(client, sources, c, lang)
            }
            online = OnlineState.Ready(res.items, res.failedSources)
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionFor(lang)) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                }
                Text(
                    tr(lang, "الأقسام التلقائية", "Sections automatiques", "Auto-scan sections"),
                    style = MaterialTheme.typography.titleLarge,
                )
            }

            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
                CATEGORY_ORDER.forEachIndexed { i, c ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(c.label(lang)) })
                }
            }

            Spacer(Modifier.height(12.dp))

            val scan = scanStates[category] ?: ScanState.Idle
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { runScan(category) }, enabled = scan != ScanState.Scanning) {
                    if (scan == ScanState.Scanning) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(scanLabel(scan, lang))
                }
                OutlinedButton(onClick = { runOnline(category) }) {
                    Icon(Icons.Default.Search, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(tr(lang, "بحث من الإنترنت", "Recherche en ligne", "Online scan"))
                }
            }

            // Online sources: M3U or JSON links, kept on the device.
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

            when (val o = online) {
                OnlineState.Idle -> Unit
                OnlineState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
                is OnlineState.Ready -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        tr(lang, "${o.items.size} قناة مطابقة", "${o.items.size} chaînes trouvées", "${o.items.size} matching channels") +
                            if (o.failed > 0) tr(lang, " • ${o.failed} مصدر فشل", " • ${o.failed} source(s) en échec", " • ${o.failed} source(s) failed") else "",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    if (o.items.isNotEmpty()) {
                        TextButton(onClick = {
                            favs.merge(category, o.items)
                            version++
                        }) {
                            Text(tr(lang, "إضافة الكل", "Tout ajouter", "Add all"))
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Preview list (after an online scan) or the saved auto-favorites of this category.
            val preview = (online as? OnlineState.Ready)?.items
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                if (preview != null) {
                    items(preview, key = { it.favKey }) { ch ->
                        val already = saved.any { it.favKey == ch.favKey }
                        ChannelRow(ch, lang) {
                            IconButton(
                                onClick = {
                                    favs.merge(category, listOf(ch))
                                    version++
                                },
                                enabled = !already,
                            ) {
                                Icon(
                                    if (already) Icons.Default.Star else Icons.Default.Add,
                                    contentDescription = null,
                                    tint = if (already) Color(0xFFFFC107) else MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                } else if (saved.isEmpty()) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(top = 32.dp), contentAlignment = Alignment.Center) {
                            Text(
                                tr(
                                    lang,
                                    "لا توجد قنوات في هذا القسم بعد. اضغط «فحص القسم».",
                                    "Aucune chaîne pour l'instant. Appuyez sur « Analyser ».",
                                    "No channels yet. Press “Scan”.",
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                } else {
                    items(saved, key = { it.favKey }) { ch ->
                        ChannelRow(ch, lang) {
                            IconButton(onClick = {
                                favs.remove(category, ch.favKey)
                                version++
                            }) {
                                Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFC107))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelRow(ch: Channel, lang: String, trailing: @Composable () -> Unit) {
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
