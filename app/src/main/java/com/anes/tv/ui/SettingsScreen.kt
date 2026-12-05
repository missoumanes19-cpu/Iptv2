package com.anes.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.anes.tv.MainViewModel
import com.anes.tv.R
import com.anes.tv.data.DEFAULT_UA
import com.anes.tv.data.Kind

@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val store = vm.repo.store
    val ctx = LocalContext.current
    var ua by remember { mutableStateOf(store.userAgent) }
    var format by remember { mutableStateOf(store.liveFormat) }
    var buffer by remember { mutableFloatStateOf(store.bufferSeconds.toFloat()) }
    val version = remember {
        try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty()
        } catch (e: Exception) {
            ""
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(stringResource(R.string.settings_title), onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            OutlinedTextField(
                value = ua,
                onValueChange = { ua = it; store.userAgent = it.trim().ifEmpty { DEFAULT_UA } },
                label = { Text(stringResource(R.string.settings_user_agent)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.settings_live_format), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ts", "m3u8").forEach { f ->
                        NavChip(f.uppercase(), null, format == f) {
                            if (format != f) {
                                format = f
                                store.liveFormat = f
                                vm.invalidate(Kind.LIVE)
                            }
                        }
                    }
                }
            }

            Column {
                Text(
                    stringResource(R.string.settings_buffer, buffer.toInt()),
                    style = MaterialTheme.typography.titleSmall,
                )
                Slider(
                    value = buffer,
                    onValueChange = { buffer = it },
                    onValueChangeFinished = { store.bufferSeconds = buffer.toInt() },
                    valueRange = 5f..120f,
                )
            }

            PrimaryButton(stringResource(R.string.settings_clear_cache), { vm.clearCache() })

            Text(
                stringResource(R.string.settings_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "ANES TV · " + stringResource(R.string.settings_version, version),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
