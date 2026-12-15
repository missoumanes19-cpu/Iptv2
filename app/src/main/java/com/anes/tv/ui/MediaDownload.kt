package com.anes.tv.ui

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anes.tv.data.Channel
import com.anes.tv.data.Kind
import com.anes.tv.features.DownloadQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun String.word(ar: String, en: String, fr: String) = when (this) {
    "ar" -> ar
    "fr" -> fr
    else -> en
}

@Composable
internal fun SeasonDownload(season: String, episodes: List<Channel>) {
    val context = LocalContext.current
    val lang = context.resources.configuration.locale.language
    val scope = rememberCoroutineScope()
    var confirm by remember(season, episodes) { mutableStateOf(false) }
    val title = lang.word("تحميل الموسم", "Download season", "Télécharger la saison")
    Button(onClick = { confirm = true }, contentPadding = PaddingValues(horizontal = 10.dp)) {
        AppIcon(Icons.Outlined.FileDownload, null, Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(title, fontSize = 13.sp, maxLines = 1)
    }
    if (!confirm) return
    val queue by DownloadQueue.items.collectAsStateWithLifecycle()
    val pending = remember(episodes, queue) {
        val seen = queue.mapTo(hashSetOf()) { it.url }
        episodes.filter { it.kind != Kind.LIVE }.map { it.name to it.url.trim() }
            .filter { (_, url) -> (url.startsWith("https://") || url.startsWith("http://")) && seen.add(url) }
    }
    val n = pending.size
    AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("$title • $season") },
        text = { Text(if (n == 0) lang.word("لا توجد حلقات جديدة متاحة للتحميل.", "No new episodes available.", "Aucun nouvel épisode disponible.")
            else lang.word("عدد الحلقات الجديدة: $n. ستُحمّل بالتتابع، وقد تستهلك بيانات ومساحة تخزين كبيرة.", "Queue $n new episodes? Downloads may use significant data and storage.", "Ajouter $n épisodes ? Les téléchargements peuvent utiliser beaucoup de données et d’espace.")) },
        confirmButton = {
            if (n > 0) TextButton(onClick = {
                confirm = false
                scope.launch {
                    val added = withContext(Dispatchers.IO) { DownloadQueue.enqueueBatch(pending) }
                    Toast.makeText(context, lang.word("أُضيفت حلقات إلى التحميلات: $added", "Episodes added: $added", "Épisodes ajoutés : $added"), Toast.LENGTH_SHORT).show()
                }
            }) { Text(lang.word("تحميل", "Download", "Télécharger")) }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(lang.word("إغلاق", "Close", "Fermer")) } },
    )
}

@Composable
internal fun MediaDownload(item: Channel, expanded: Boolean) {
    if (item.kind == Kind.LIVE) return
    val context = LocalContext.current
    val lang = context.resources.configuration.locale.language
    val downloads by DownloadQueue.items.collectAsStateWithLifecycle()
    val url = item.url.trim()
    val file = downloads.firstOrNull { it.url == url }
    val percent = if (file != null && file.total > 0) "${(file.progress * 100).toInt().coerceAtMost(99)}%" else null
    val action = when (file?.status) {
        "done" -> lang.word("مكتمل", "Complete", "Terminé")
        "queued" -> lang.word("انتظار", "Queued", "En attente")
        "paused" -> lang.word("استئناف", "Resume", "Reprendre")
        "error" -> lang.word("إعادة", "Retry", "Réessayer")
        "downloading" -> lang.word("إيقاف مؤقت", "Pause", "Pause")
        else -> lang.word("تحميل", "Download", "Télécharger")
    }
    val badge = when (file?.status) {
        "done" -> "100%"
        "downloading" -> percent ?: "${file.received / 1024} KB"
        "paused", "error" -> percent ?: action
        else -> action
    }
    val icon = when (file?.status) {
        "done" -> Icons.Outlined.CheckCircle
        "queued" -> Icons.Outlined.Schedule
        "paused", "error" -> Icons.Outlined.PlayArrow
        "downloading" -> Icons.Outlined.Pause
        else -> Icons.Outlined.FileDownload
    }
    TvCard(
        onClick = {
            val message = when (file?.status) {
                "paused", "error" -> { DownloadQueue.resume(file.id); null }
                "downloading" -> { DownloadQueue.pause(file.id); null }
                "done", "queued" -> action
                else -> try {
                    if (DownloadQueue.enqueue(item.name, url)) lang.word("أُضيف إلى التحميلات", "Added to downloads", "Ajouté aux téléchargements")
                    else lang.word("موجود في التحميلات", "Already in downloads", "Déjà dans les téléchargements")
                } catch (_: Exception) { lang.word("تعذّر بدء التحميل", "Could not start download", "Téléchargement impossible") }
            }
            if (message != null) Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        },
        modifier = Modifier.height(48.dp).widthIn(min = 48.dp, max = if (expanded) 140.dp else 86.dp),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(Modifier.align(Alignment.Center).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(icon, "$action: ${item.name}", Modifier.size(19.dp))
            if (expanded || file != null) {
                Spacer(Modifier.width(4.dp))
                Text(badge, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (file?.status == "downloading") {
            val bar = Modifier.align(Alignment.BottomCenter).width(if (expanded) 84.dp else 62.dp).height(3.dp)
            if (file.total > 0) LinearProgressIndicator(progress = { file.progress }, modifier = bar)
            else LinearProgressIndicator(modifier = bar)
        }
    }
}
