package com.anes.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anes.tv.MainViewModel
import com.anes.tv.R
import com.anes.tv.data.ProfileType
import com.anes.tv.features.Privacy
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Full connection and playback check: latency, Xtream account status, EPG and app info. */
@Composable
fun DiagnosticsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val epg by vm.epg.collectAsStateWithLifecycle()
    val store = vm.repo.store
    var busy by remember { mutableStateOf(false) }
    var latency by remember { mutableStateOf<Long?>(null) }
    var info by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    BackHandler { onBack() }

    fun run() {
        val p = store.profiles().firstOrNull { it.key == store.activeKey && it.type == ProfileType.XTREAM }
        if (p == null) {
            error = ctx.getString(R.string.diag_no_server)
            return
        }
        busy = true
        error = null
        scope.launch {
            val t0 = System.nanoTime()
            try {
                val data = vm.repo.xtream.login(p.host, p.user, p.pass)
                latency = (System.nanoTime() - t0) / 1_000_000
                info = data
            } catch (e: Exception) {
                error = e.message ?: ctx.getString(R.string.diag_failed)
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) { run() }

    val user = info?.optJSONObject("user_info")
    val exp = user?.optString("exp_date")?.toLongOrNull()
    val expText = when {
        user == null -> "—"
        exp == null -> stringResource(R.string.diag_unlimited)
        else -> SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(exp * 1000))
    }
    val status = user?.optString("status").orEmpty()
    // The built-in online server keeps its expiry date private.
    val activeKey = store.activeKey.orEmpty()
    val onlineServer = store.serverType == "github" || runCatching {
        val keys = org.json.JSONArray(store.getJson("online_profile_keys") ?: "[]")
        (0 until keys.length()).any { keys.optString(it) == activeKey }
    }.getOrDefault(false)
    val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrDefault("—")

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { AppIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
            Spacer(Modifier.size(10.dp))
            Text(stringResource(R.string.diag_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { if (!busy) run() }) { Text(stringResource(R.string.diag_refresh)) }
        }
        Spacer(Modifier.size(10.dp))

        if (busy) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
        error?.let { Text(Privacy.stripUrls(it), color = Color(0xFFFF6B6B), modifier = Modifier.padding(vertical = 6.dp)) }

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF1B1F2A)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DiagRow(stringResource(R.string.diag_latency), latency?.let { "$it ms" } ?: "—", bad = (latency ?: 0L) > 3000)
            DiagRow(stringResource(R.string.diag_status), status.ifBlank { "—" }, bad = user != null && status.lowercase() != "active")
            if (!onlineServer) DiagRow(stringResource(R.string.diag_expiry), expText)
            DiagRow(
                stringResource(R.string.diag_connections),
                user?.let { "${it.optString("active_cons", "-")} / ${it.optString("max_connections", "-")}" } ?: "—",
            )
            DiagRow(stringResource(R.string.diag_epg), epg.second.size.toString())
            DiagRow(stringResource(R.string.diag_engine), store.playerEngine)
            DiagRow(stringResource(R.string.diag_version), version ?: "—")
        }
    }
}

@Composable
private fun DiagRow(label: String, value: String, bad: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, fontWeight = FontWeight.SemiBold, color = if (bad) Color(0xFFFF6B6B) else Color.White)
    }
}
