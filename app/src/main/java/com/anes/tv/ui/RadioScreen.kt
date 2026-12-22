package com.anes.tv.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anes.tv.R
import com.anes.tv.data.Store
import com.anes.tv.data.buildHttpClient
import com.anes.tv.features.RadioGarden
import com.anes.tv.features.RadioPlace
import com.anes.tv.features.RadioPlayer
import com.anes.tv.features.RadioStationItem
import com.anes.tv.features.arabCountries
import com.anes.tv.features.countryCentres
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

/** Radio: country and station discovery, favourites, and a premium now-playing dock. */
@Composable
fun RadioScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val api = remember {
        RadioGarden(buildHttpClient(Store(ctx)), ctx.getSharedPreferences("radio_prefs", Context.MODE_PRIVATE))
    }
    val scope = rememberCoroutineScope()
    val now by RadioPlayer.now.collectAsStateWithLifecycle()
    val isPlaying by RadioPlayer.playing.collectAsStateWithLifecycle()

    var places by remember { mutableStateOf<List<RadioPlace>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var country by remember { mutableStateOf<String?>(null) }
    var place by remember { mutableStateOf<RadioPlace?>(null) }
    var stations by remember { mutableStateOf<List<RadioStationItem>>(emptyList()) }
    var showFavs by remember { mutableStateOf(false) }
    var favs by remember { mutableStateOf(api.favorites()) }

    fun goBack() {
        when {
            place != null -> place = null
            country != null -> country = null
            showFavs -> showFavs = false
            else -> onBack()
        }
    }

    BackHandler { goBack() }

    LaunchedEffect(Unit) {
        try {
            places = withContext(Dispatchers.IO) { api.places() }
        } catch (e: Exception) {
            error = e.message ?: ctx.getString(R.string.radio_failed)
        } finally {
            loading = false
        }
    }

    LaunchedEffect(place) {
        val p = place ?: return@LaunchedEffect
        loading = true
        error = null
        try {
            stations = withContext(Dispatchers.IO) { api.channels(p.id) }
        } catch (e: Exception) {
            error = e.message ?: ctx.getString(R.string.radio_failed)
        } finally {
            loading = false
        }
    }

    // Countries: Arab countries first, each with its number of stations.
    val countries = remember(places) {
        places.groupBy { it.country }
            .map { (name, list) -> name to list.sumOf { it.size } }
            .sortedWith(compareBy({ !arabCountries.containsKey(it.first) }, { it.first }))
    }

    val globeLat = place?.lat ?: countryCentres[place?.country ?: country]?.first ?: countryCentres[country]?.first
    val globeLon = place?.lon ?: countryCentres[place?.country ?: country]?.second ?: countryCentres[country]?.second

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).clickable { goBack() },
                contentAlignment = Alignment.Center,
            ) { AppIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
            Spacer(Modifier.width(10.dp))
            Text(
                place?.title ?: country?.let { arabCountries[it] ?: it } ?: stringResource(R.string.radio_title),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { showFavs = !showFavs; place = null; country = null }) {
                Text(stringResource(R.string.radio_favorites))
            }
            Spacer(Modifier.width(8.dp))
            Globe(lat = globeLat, lon = globeLon, size = if (LocalUiStyle.current == "horizon") 44.dp else 96.dp)
        }
        Spacer(Modifier.height(10.dp))

        Box(Modifier.weight(1f).fillMaxWidth()) {
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            error != null -> Text(error!!, color = Color(0xFFFF6B6B))
            showFavs -> StationList(favs, api, favs = favs.map { it.id }.toSet(), onPlay = { RadioPlayer.play(ctx, it) }) {
                favs = api.favorites()
            }
            place != null -> StationList(stations, api, favs = favs.map { it.id }.toSet(), onPlay = { RadioPlayer.play(ctx, it) }) {
                favs = api.favorites()
            }
            country != null -> MediaRail(places.filter { it.country == country }, vertical = true) { _, p ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (LocalUiStyle.current == "premium") slatePanel else if (LocalUiStyle.current == "horizon") deck else Color(0xFF1B1F2A))
                            .clickable { place = p }.padding(12.dp),
                    ) {
                        Text(p.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${p.size}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
            }
            else -> MediaRail(countries, vertical = true) { _, (name, count) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (LocalUiStyle.current == "premium") slatePanel else if (LocalUiStyle.current == "horizon") deck else Color(0xFF1B1F2A))
                            .clickable { country = name }.padding(12.dp),
                    ) {
                        Text(arabCountries[name] ?: name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("$count", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
            }
        }

        }
        now?.let { item ->
            // Premium radio player dock: station artwork, live status and large remote-friendly controls.
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(22.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFF35151D), Color(0xFF171B25), Color(0xFF202938))))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(76.dp).clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFFFF514B), Color(0xFF8B1E2D), Color(0xFF311A29)))),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(Icons.Default.GraphicEq, "Radio station artwork", Modifier.size(42.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(if (isPlaying) Color(0xFF35D39A) else Color(0xFFFFB74D)))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isPlaying) "مباشر الآن" else "متوقف مؤقتاً", color = if (isPlaying) Color(0xFF62DDB1) else Color(0xFFFFC16B),
                            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                    Text(item.subtitle.ifBlank { "بث مباشر • Radio Garden" }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = Color(0xFFB8C0CE), style = MaterialTheme.typography.bodySmall)
                }
                Box(Modifier.size(54.dp).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFFFF514B), Color(0xFFC62828))))
                    .clickable { RadioPlayer.togglePlayback() }, contentAlignment = Alignment.Center) {
                    AppIcon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        if (isPlaying) "Pause" else "Play", Modifier.size(30.dp))
                }
                Spacer(Modifier.width(12.dp))
                Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0x22FFFFFF))
                    .clickable { RadioPlayer.stop() }, contentAlignment = Alignment.Center) {
                    AppIcon(Icons.Default.Stop, stringResource(R.string.radio_stop), Modifier.size(23.dp))
                }
            }
        }
    }
}

@Composable
private fun StationList(
    items: List<RadioStationItem>,
    api: RadioGarden,
    favs: Set<String>,
    onPlay: (RadioStationItem) -> Unit,
    onFavChanged: () -> Unit,
) {
    if (items.isEmpty()) {
        Text(stringResource(R.string.radio_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    MediaRail(items, vertical = true, key = { it.id }) { _, s ->
            val fav = s.id in favs
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (LocalUiStyle.current == "premium") slatePanel else if (LocalUiStyle.current == "horizon") deck else Color(0xFF1B1F2A))
                    .clickable { onPlay(s) }.padding(horizontal = 10.dp, vertical = if (LocalUiStyle.current == "horizon") 4.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Text(s.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                AppIcon(
                    if (fav) Icons.Default.Star else Icons.Default.StarBorder, null,
                    Modifier.size(48.dp).clickable { api.toggleFavorite(s); onFavChanged() }.padding(12.dp),
                    tint = if (fav) Color(0xFFF5B301) else Color.White,
                )
            }
    }
}

/**
 * Small rotating globe. [lat]/[lon] (degrees) are centred and marked; without them the globe just spins.
 */
@Composable
private fun Globe(lat: Double?, lon: Double?, size: Dp) {
    val spin by rememberInfiniteTransition(label = "globe").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(60_000, easing = LinearEasing), RepeatMode.Restart),
        label = "spin",
    )
    val centreLon = lon ?: spin.toDouble()
    val centreLat = 0.0
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val c = Offset(r, r)
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFF3B82F6), Color(0xFF0B1F3A)), center = Offset(r * 0.7f, r * 0.6f), radius = r * 1.4f),
            radius = r, center = c,
        )
        // project (lat, lon) orthographically around the centre; returns null when on the far side
        fun project(latDeg: Double, lonDeg: Double): Offset? {
            val la = Math.toRadians(latDeg)
            val dl = Math.toRadians(lonDeg - centreLon)
            val z = cos(la) * cos(dl)
            if (z < 0) return null
            val x = cos(la) * sin(dl)
            val y = sin(la) * cos(Math.toRadians(centreLat)) - cos(la) * cos(dl) * sin(Math.toRadians(centreLat))
            return Offset(c.x + r * x.toFloat(), c.y - r * y.toFloat())
        }
        val line = Stroke(width = 1f)
        val grid = Color(0x553FA9F5)
        // latitude lines
        for (la in -60..60 step 30) {
            val path = Path()
            var pen = false
            for (lo in -180..180 step 6) {
                val p = project(la.toDouble(), lo.toDouble())
                if (p == null) pen = false else if (!pen) { path.moveTo(p.x, p.y); pen = true } else path.lineTo(p.x, p.y)
            }
            drawPath(path, grid, style = line)
        }
        // longitude lines
        for (lo in -180 until 180 step 30) {
            val path = Path()
            var pen = false
            for (la in -90..90 step 6) {
                val p = project(la.toDouble(), lo.toDouble())
                if (p == null) pen = false else if (!pen) { path.moveTo(p.x, p.y); pen = true } else path.lineTo(p.x, p.y)
            }
            drawPath(path, grid, style = line)
        }
        if (lat != null && lon != null) {
            project(lat, lon)?.let { drawCircle(Color(0xFFE5484D), radius = r * 0.1f, center = it) }
        }
    }
}
