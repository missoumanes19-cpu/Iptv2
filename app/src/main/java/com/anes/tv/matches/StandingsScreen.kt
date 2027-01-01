package com.anes.tv.matches

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anes.tv.i18n.layoutDirectionFor
import com.anes.tv.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URL

private const val STANDINGS_URL = "https://raw.githubusercontent.com/missoumanes19-cpu/Iptv2/main/standings.json"

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

/** Tables of the five big leagues and the Champions League from ESPN; scorers stay from the file. */
private fun withEspnTables(saved: List<JSONObject>): List<JSONObject> {
    val byId = LinkedHashMap<String, JSONObject>()
    saved.forEach { byId[it.optString("id")] = it }
    listOf(
        Triple("PL", "eng.1", "الدوري الإنجليزي"), Triple("PD", "esp.1", "الدوري الإسباني"),
        Triple("SA", "ita.1", "الدوري الإيطالي"), Triple("BL1", "ger.1", "الدوري الألماني"),
        Triple("FL1", "fra.1", "الدوري الفرنسي"), Triple("CL", "uefa.champions", "دوري أبطال أوروبا"),
    ).forEach { (id, slug, name) ->
        runCatching {
            val connection = URL("https://site.api.espn.com/apis/v2/sports/soccer/$slug/standings").openConnection()
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            val board = JSONObject(connection.getInputStream().bufferedReader().use { it.readText() })
            val groups = board.getJSONArray("children").objects().map { child ->
                val rows = child.getJSONObject("standings").getJSONArray("entries").objects().map { entry ->
                    val team = entry.getJSONObject("team")
                    val stats = entry.getJSONArray("stats").objects().associateBy { it.optString("name") }
                    fun stat(key: String) = stats[key]?.optString("displayValue").orEmpty()
                    JSONObject().put("rank", stat("rank")).put("team", team.optString("displayName"))
                        .put("logo", team.optJSONArray("logos")?.optJSONObject(0)?.optString("href").orEmpty())
                        .put("played", stat("gamesPlayed")).put("diff", stat("pointDifferential")).put("points", stat("points"))
                }.sortedBy { it.optString("rank").toIntOrNull() ?: 999 }
                JSONObject().put("name", "").put("rows", JSONArray(rows))
            }
            val league = byId[id] ?: JSONObject().put("id", id).put("name", name)
            league.put("groups", JSONArray(groups)).put("error", "")
            if (league.optString("logo").isEmpty()) {
                league.put("logo", board.optJSONArray("logos")?.optJSONObject(0)?.optString("href").orEmpty())
            }
            byId[id] = league
        }
    }
    return byId.values.toList()
}

/** Club crests may be SVG files. */
@Composable
internal fun crest(url: String) = coil.request.ImageRequest.Builder(LocalContext.current)
    .data(url)
    .decoderFactory(coil.decode.SvgDecoder.Factory())
    .build()

@Composable
internal fun StandingsScreen(lang: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var leagues by remember { mutableStateOf<List<JSONObject>?>(null) }
    var picked by remember { mutableStateOf<JSONObject?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    val back = { if (picked != null) picked = null else onBack() }
    BackHandler(onBack = back)

    LaunchedEffect(Unit) {
        leagues = withContext(Dispatchers.IO) {
            val cache = File(ctx.filesDir, "standings.json")
            fun parse(t: String) = JSONObject(t).optJSONArray("leagues").objects()
            val saved = try {
                val text = URL(STANDINGS_URL).readText()
                parse(text).also { cache.writeText(text) }
            } catch (_: Exception) {
                runCatching { parse(cache.readText()) }.getOrDefault(emptyList())
            }
            withEspnTables(saved)
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionFor(lang)) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            // League name and its three buttons stay on top.
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                Text(picked?.optString("name") ?: tr(lang, "الترتيب", "Classement", "Standings"), style = MaterialTheme.typography.titleMedium)
                if (picked != null) {
                    listOf(
                        tr(lang, "الترتيب", "Classement", "Table"),
                        tr(lang, "الهدافون", "Buteurs", "Scorers"),
                        tr(lang, "صانعو الأهداف", "Passeurs", "Assists"),
                    ).forEachIndexed { i, label ->
                        FilterChip(selected = tab == i, onClick = { tab = i }, label = { Text(label) })
                    }
                }
            }
            val league = picked
            val list = leagues
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (league == null) {
                    if (list.isNullOrEmpty()) {
                        item { Text(if (list == null) "…" else tr(lang, "لا توجد بيانات بعد", "Pas encore de données", "No data yet")) }
                    } else {
                        items(list) { l ->
                            LeagueRow(Modifier.fillMaxWidth(), l) { picked = l; tab = 0 }
                        }
                    }
                } else {
                    if (league.optString("error").isNotEmpty()) item { Text(league.optString("error"), color = MaterialTheme.colorScheme.error) }
                    if (tab == 0) {
                        league.optJSONArray("groups").objects().forEach { group ->
                            item {
                                Line("#", "", group.optString("name"), tr(lang, "لعب", "J", "P"), tr(lang, "فارق", "Diff", "GD"), tr(lang, "نقاط", "Pts", "Pts"))
                            }
                            items(group.optJSONArray("rows").objects()) { r ->
                                Line(r.optString("rank"), r.optString("logo"), r.optString("team"), r.optString("played"), r.optString("diff"), r.optString("points"))
                            }
                        }
                    } else {
                        val players = league.optJSONArray(if (tab == 1) "scorers" else "assists").objects()
                        items(players.size) { i ->
                            val p = players[i]
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("${i + 1}", Modifier.width(28.dp))
                                if (p.optString("photo").isNotEmpty()) {
                                    AsyncImage(p.optString("photo"), null, Modifier.size(40.dp).clip(CircleShape))
                                }
                                Text(p.optString("name"), Modifier.weight(1f))
                                AsyncImage(crest(p.optString("teamLogo")), null, Modifier.size(28.dp))
                                Text(p.optString("value"), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LeagueRow(modifier: Modifier, league: JSONObject, onClick: () -> Unit) {
    androidx.compose.material3.Card(onClick = onClick, modifier = modifier) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(crest(league.optString("logo")), null, Modifier.size(32.dp))
            Spacer(Modifier.width(10.dp))
            Text(league.optString("name"))
        }
    }
}

@Composable
private fun Line(rank: String, logo: String, team: String, played: String, diff: String, points: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(rank, Modifier.width(28.dp))
        AsyncImage(crest(logo), null, Modifier.size(26.dp))
        Spacer(Modifier.width(8.dp))
        Text(team, Modifier.weight(1f), maxLines = 1)
        Text(played, Modifier.width(40.dp))
        Text(diff, Modifier.width(44.dp))
        Text(points, Modifier.width(40.dp))
    }
}
