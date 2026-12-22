package com.anes.tv.ui

import android.content.Context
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.anes.tv.R
import com.anes.tv.features.FfmpegCommands
import com.anes.tv.features.FfmpegRunner
import com.anes.tv.features.Privacy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class FfTool(val labelRes: Int, val ext: String, val needsRange: Boolean) {
    INFO(R.string.ffm_tool_info, "", false),
    REMUX(R.string.ffm_tool_remux, "mkv", false),
    AUDIO(R.string.ffm_tool_audio, "m4a", false),
    SUBTITLE(R.string.ffm_tool_sub, "srt", false),
    TRIM(R.string.ffm_tool_trim, "mkv", true),
    RECORD(R.string.ffm_tool_rec, "mkv", true),
}

private const val MAX_LOG = 40_000

/** FFmpeg tools (info, remux, audio, subtitle, cut, record). Uses the FFmpeg LGPL runtime bundled with the APK. */
@Composable
fun FfmpegToolsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val available = remember { FfmpegRunner(ctx).isAvailable }
    var tool by remember { mutableStateOf(FfTool.INFO) }
    var input by remember { mutableStateOf("") }
    var start by remember { mutableStateOf("0") }
    var duration by remember { mutableStateOf("60") }
    var running by remember { mutableStateOf(false) }
    var log by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }

    BackHandler { onBack() }

    fun run() {
        val src = input.trim()
        if (src.isEmpty() || running) return
        val outDir = outputDir(ctx)
        val base = src.substringAfterLast('/').substringBeforeLast('.').ifBlank { "output" }
            .replace(Regex("[^\\p{L}\\p{N}._-]"), "_").take(60)
        val out = File(outDir, "${base}_${tool.name.lowercase()}_${System.currentTimeMillis()}.${tool.ext}").absolutePath
        val s = start.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val d = duration.toLongOrNull()?.coerceAtLeast(1L) ?: 60L
        val args = when (tool) {
            FfTool.INFO -> FfmpegCommands.probe(src)
            FfTool.REMUX -> FfmpegCommands.convert(src, out)
            FfTool.AUDIO -> FfmpegCommands.extractAudio(src, out)
            FfTool.SUBTITLE -> FfmpegCommands.convertSubtitle(src, out)
            FfTool.TRIM -> FfmpegCommands.trim(src, out, s, d)
            FfTool.RECORD -> FfmpegCommands.record(src, out, d)
        }
        running = true
        log = ""
        result = null
        scope.launch {
            try {
                val outputLines = mutableListOf<String>()
                val code = withContext(Dispatchers.IO) {
                    FfmpegRunner(ctx).run(args) { line ->
                        if (outputLines.sumOf { it.length } < MAX_LOG) outputLines += Privacy.stripUrls(line)
                    }
                }
                log = outputLines.joinToString("\n").takeLast(MAX_LOG)
                result = when {
                    tool == FfTool.INFO -> null
                    code == 0 -> out
                    else -> null
                }
                if (code != 0) log += "\n(exit $code)"
            } catch (e: Exception) {
                log = e.message ?: "تعذر تشغيل FFmpeg"
                result = null
            } finally {
                running = false
            }
        }
    }

    Column(
        Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { AppIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.ffm_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }

        if (!available) {
            Text(stringResource(R.string.ffm_unavailable), color = Color(0xFFFFB86B))
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FfTool.values().forEach { t ->
                val selected = t == tool
                TextButton(onClick = { tool = t }) {
                    Text(
                        stringResource(t.labelRes),
                        color = if (selected) Color(0xFFA5C8FF) else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }

        OutlinedTextField(
            value = input, onValueChange = { input = it }, singleLine = true,
            label = { Text(stringResource(R.string.ffm_input)) }, modifier = Modifier.fillMaxWidth(),
        )

        if (tool.needsRange) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = start, onValueChange = { start = it.filter { c -> c.isDigit() } }, singleLine = true,
                    label = { Text(stringResource(R.string.ffm_start)) }, modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = duration, onValueChange = { duration = it.filter { c -> c.isDigit() } }, singleLine = true,
                    label = { Text(stringResource(R.string.ffm_duration)) }, modifier = Modifier.weight(1f),
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(onClick = { run() }, enabled = available && !running && input.isNotBlank()) {
                Text(stringResource(R.string.ffm_run))
            }
            if (running) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        }

        result?.let { Text(stringResource(R.string.ffm_done, it), color = Color(0xFF19B37A)) }

        if (log.isNotEmpty()) {
            Text(
                log.takeLast(4000),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF12151D)).padding(10.dp),
            )
        }
    }
}

/** Output folder: the app's Movies folder if available, otherwise the app's own folder. */
private fun outputDir(ctx: Context): File {
    val dir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "ANES_Tools")
    dir.mkdirs()
    return dir
}
