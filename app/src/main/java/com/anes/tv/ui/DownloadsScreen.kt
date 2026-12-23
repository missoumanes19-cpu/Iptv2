package com.anes.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.LaunchedEffect
import com.anes.tv.features.Recorder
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

/** Downloads and recordings: a side panel with storage and options, and the list next to it. */
@Composable
fun DownloadsScreen(onBack: () -> Unit) {
    val items by DownloadQueue.items.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val ar = store.language == "ar"
    fun t(a: String, e: String) = if (ar) a else e
    var pickFor by remember { mutableStateOf<DownloadItem?>(null) }
    var showRecordings by remember { mutableStateOf(false) }
    var askDeleteAll by remember { mutableStateOf(false) }
    var subLang by remember { mutableStateOf(store.downloadSubLang) }
    var parts by remember { mutableStateOf(store.downloadParts) }

    fun recordings() = Recorder.folder(ctx).listFiles { f -> f.name.endsWith(".mp4") || f.name.endsWith(".ts") || f.name.endsWith(".mp3") }
        ?.sortedByDescending { it.lastModified() }.orEmpty()
    var files by remember { mutableStateOf(recordings()) }
    val converting = Recorder.converting
    LaunchedEffect(converting, showRecordings) { files = recordings() }

    BackHandler { if (showRecordings) showRecordings = false else onBack() }

    pickFor?.let { d ->
        AlertDialog(
            onDismissRequest = { pickFor = null },
            title = { Text(stringResource(R.string.dl_pick_lang)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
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
    if (askDeleteAll) {
        AlertDialog(
            onDismissRequest = { askDeleteAll = false },
            title = { Text(t("حذف كل التسجيلات؟", "Delete all recordings?")) },
            confirmButton = {
                TextButton(onClick = {
                    files.forEach { it.delete() }
                    files = recordings()
                    askDeleteAll = false
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { askDeleteAll = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { AppIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
            Text(
                if (showRecordings) t("التسجيلات", "Recordings") else stringResource(R.string.downloads_title),
                Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            )
            if (showRecordings) {
                Button(onClick = { askDeleteAll = true }, enabled = files.isNotEmpty()) { Text(t("حذف الكل", "Delete all")) }
            } else {
                Button(onClick = {
                    // Queued ones first, so pausing the running one does not start the next.
                    items.filter { it.status == "queued" }.forEach { DownloadQueue.pause(it.id) }
                    items.filter { it.status == "downloading" }.forEach { DownloadQueue.pause(it.id) }
                }) { Text(t("إيقاف الكل", "Pause all")) }
                Button(onClick = {
                    items.filter { it.status == "paused" || it.status == "error" }.forEach { DownloadQueue.resume(it.id) }
                }) { Text(t("استئناف الكل", "Resume all")) }
            }
        }

        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(
                Modifier.width(210.dp).fillMaxHeight().clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surface).verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val disk = remember(items, files) { Recorder.folder(ctx).let { it.usableSpace to it.totalSpace } }
                val used = if (disk.second > 0) 1f - disk.first.toFloat() / disk.second else 0f
                Text(t("مساحة الهاتف", "Phone storage"), fontWeight = FontWeight.Bold)
                LinearProgressIndicator(progress = used, modifier = Modifier.fillMaxWidth())
                Text(t("المتاح: ", "Free: ") + fmtSize(disk.first), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                SideButton(stringResource(R.string.downloads_title), !showRecordings) { showRecordings = false }
                SideButton(t("التسجيلات", "Recordings"), showRecordings) { showRecordings = true }
                SideButton(stringResource(R.string.dl_sub_label, subLangName(subLang)), false) {
                    subLang = nextSubLang(subLang)
                    store.downloadSubLang = subLang
                }
                SideButton(t("الاتصالات: $parts", "Connections: $parts"), false) {
                    parts = when (parts) { 1 -> 4; 4 -> 8; 8 -> 16; else -> 1 }
                    store.downloadParts = parts
                }
                Text("Download/ANES TV", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            LazyColumn(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (showRecordings) {
                    if (files.isEmpty()) item { Text(t("لا توجد تسجيلات", "No recordings")) }
                    items(files, key = { it.path }) { f ->
                        RecordingRow(
                            f, ar, busy = f.path in converting,
                            onConvert = { Recorder.toMp4(ctx, f) { files = recordings() } },
                            onDelete = { f.delete(); files = recordings() },
                        )
                    }
                } else {
                    if (items.isEmpty()) item { Text(stringResource(R.string.downloads_empty)) }
                    items(items, key = { it.id }) { d ->
                        DownloadRow(d, onPlay = { playDownload(ctx, d) }, onSubs = { pickFor = d })
                    }
                }
            }
        }
    }
}

@Composable
private fun SideButton(label: String, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = if (selected) ButtonDefaults.buttonColors()
        else ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) { Text(label, maxLines = 2) }
}

@Composable
private fun RecordingRow(f: File, ar: Boolean, busy: Boolean, onConvert: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(f.nameWithoutExtension, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text(
                if (busy) (if (ar) "جارٍ التحويل إلى MP4…" else "Converting to MP4…")
                else "${fmtSize(f.length())} • ${f.extension.uppercase(java.util.Locale.US)}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!busy) {
            TextButton(onClick = {
                val channel = Channel(id = f.path, name = f.nameWithoutExtension, group = "", logo = "",
                    url = Uri.fromFile(f).toString(), kind = Kind.VOD)
                startPlayback(ctx, listOf(channel), 0)
            }) { Text(stringResource(R.string.play)) }
            if (f.extension == "ts") TextButton(onClick = onConvert) { Text("MP4") }
            TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) }
        }
    }
}

@Composable
private fun DownloadRow(d: DownloadItem, onPlay: () -> Unit, onSubs: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp)) {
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
            Text(stringResource(R.string.dl_subs_count, d.subtitles.size), style = MaterialTheme.typography.bodySmall)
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
