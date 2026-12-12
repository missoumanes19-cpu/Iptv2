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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Context
import android.net.Uri
import android.widget.Toast
import com.anes.tv.R
import com.anes.tv.data.Channel
import com.anes.tv.data.Kind
import com.anes.tv.data.Store
import com.anes.tv.startPlayback
import java.io.File
import com.anes.tv.features.DownloadItem
import com.anes.tv.features.DownloadQueue

private val subtitleLanguages = listOf(
    "العربية" to "ar", "English" to "en", "Français" to "fr", "Türkçe" to "tr", "Deutsch" to "de",
    "Español" to "es", "Italiano" to "it", "Português" to "pt", "Русский" to "ru", "فارسی" to "fa",
)

/** Downloads list: progress, pause, resume and delete. Playing offline is added in the next step. */
@Composable
fun DownloadsScreen(onBack: () -> Unit) {
    val items by DownloadQueue.items.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var pickFor by remember { mutableStateOf<DownloadItem?>(null) }
    BackHandler { onBack() }

    pickFor?.let { d ->
        AlertDialog(
            onDismissRequest = { pickFor = null },
            title = { Text(stringResource(R.string.dl_pick_lang)) },
            text = {
                Column {
                    subtitleLanguages.forEach { (label, code) ->
                        TextButton(onClick = {
                            DownloadQueue.attachSubtitle(d.id, code, store.osApiKey, store.osUser, store.osPass)
                            pickFor = null
                        }) { Text(label) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickFor = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    Column(Modifier.fillMaxSize().padding(LocalResponsiveMetrics.current.contentPadding)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(responsiveDp(48.dp, 52.dp, 64.dp, 72.dp)).clip(RoundedCornerShape(22.dp)).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { SkinIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
            Spacer(Modifier.size(10.dp))
            Text(stringResource(R.string.downloads_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.size(8.dp))
        val store = remember { Store(ctx) }
        var subLang by remember { mutableStateOf(store.downloadSubLang) }
        TextButton(onClick = {
            subLang = nextSubLang(subLang)
            store.downloadSubLang = subLang
        }) { Text(stringResource(R.string.dl_sub_label, subLangName(subLang))) }
        Spacer(Modifier.size(8.dp))

        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.downloads_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(items, key = { it.id }) { d ->
                    DownloadRow(d, onPlay = { playDownload(ctx, d) }, onSubs = { pickFor = d })
                }
            }
        }
    }
}

@Composable
private fun DownloadRow(d: DownloadItem, onPlay: () -> Unit, onSubs: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF1B1F2A)).padding(12.dp),
    ) {
        Text(d.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        Text(
            statusText(d), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (d.status == "downloading" || d.status == "paused" || d.status == "queued") {
            Spacer(Modifier.size(6.dp))
            LinearProgressIndicator(progress = d.progress, modifier = Modifier.fillMaxWidth())
        }
        if (d.subtitles.isNotEmpty()) {
            Text(
                stringResource(R.string.dl_subs_count, d.subtitles.size),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        d.subNote?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFFE5484D), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (d.status == "done") {
                TextButton(onClick = onPlay) { Text(stringResource(R.string.play)) }
                TextButton(onClick = onSubs) { Text(stringResource(R.string.dl_subs)) }
            }
            if (d.status == "downloading" || d.status == "queued") {
                TextButton(onClick = { DownloadQueue.pause(d.id) }) { Text(stringResource(R.string.dl_pause)) }
            }
            if (d.status == "paused" || d.status == "error") {
                TextButton(onClick = { DownloadQueue.resume(d.id) }) { Text(stringResource(R.string.dl_resume)) }
            }
            TextButton(onClick = { DownloadQueue.delete(d.id) }) { Text(stringResource(R.string.delete)) }
        }
    }
}

@Composable
private fun statusText(d: DownloadItem): String = when (d.status) {
    "done" -> stringResource(R.string.dl_done, fmtSize(d.total.takeIf { it > 0 } ?: d.received))
    "downloading" -> stringResource(
        R.string.dl_progress,
        (d.progress * 100).toInt(),
        fmtSize(d.received),
        if (d.total > 0) fmtSize(d.total) else "?",
    )
    "queued" -> stringResource(R.string.dl_queued)
    "paused" -> stringResource(R.string.dl_paused, fmtSize(d.received))
    else -> stringResource(R.string.dl_failed, d.error ?: "—")
}

private fun fmtSize(bytes: Long): String =
    if (bytes >= 1L shl 30) "%.2f GB".format(java.util.Locale.US, bytes / (1L shl 30).toDouble())
    else "%d MB".format(java.util.Locale.US, bytes shr 20)

/** Plays a finished download from its local file, without the network. */
private fun playDownload(ctx: Context, d: DownloadItem) {
    val file = File(d.path)
    if (!file.exists()) {
        Toast.makeText(ctx, ctx.getString(R.string.dl_missing), Toast.LENGTH_SHORT).show()
        return
    }
    val channel = Channel(
        id = d.id, name = d.name, group = "", logo = "",
        url = Uri.fromFile(file).toString(), kind = Kind.VOD,
    )
    startPlayback(ctx, listOf(channel), 0)
}

private val subLangs = listOf("off", "ar", "en", "fr", "tr", "de", "es")

private fun nextSubLang(current: String): String = subLangs[(subLangs.indexOf(current) + 1).mod(subLangs.size)]

@Composable
private fun subLangName(code: String): String = when (code) {
    "ar" -> "العربية"
    "en" -> "English"
    "fr" -> "Français"
    "tr" -> "Türkçe"
    "de" -> "Deutsch"
    "es" -> "Español"
    else -> stringResource(R.string.dl_sub_off)
}
