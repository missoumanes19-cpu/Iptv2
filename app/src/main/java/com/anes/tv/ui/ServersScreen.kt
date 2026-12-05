package com.anes.tv.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anes.tv.MainViewModel
import com.anes.tv.R
import com.anes.tv.data.Profile
import com.anes.tv.data.ProfileType

private enum class AddDialog { XTREAM, M3U_URL, RAW_CONFIG }

@Composable
fun ServersScreen(vm: MainViewModel, onBack: () -> Unit, onConnected: () -> Unit) {
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val active by vm.active.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<AddDialog?>(null) }
    var toDelete by remember { mutableStateOf<Profile?>(null) }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) vm.addM3uFile(uri, onConnected)
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(stringResource(R.string.servers_title), onBack)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NavChip(stringResource(R.string.online_servers), Icons.Default.Dns, false) {
                vm.loadBuiltInOnlineServers()
            }
            NavChip(stringResource(R.string.add_raw_config), Icons.Default.Link, false) { dialog = AddDialog.RAW_CONFIG }
            NavChip(stringResource(R.string.add_xtream), Icons.Default.Add, false) { dialog = AddDialog.XTREAM }
            NavChip(stringResource(R.string.add_m3u_url), Icons.Default.Link, false) { dialog = AddDialog.M3U_URL }
            NavChip(stringResource(R.string.add_m3u_file), Icons.Default.FolderOpen, false) {
                pickFile.launch(arrayOf("*/*"))
            }
            if (busy) CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
        }
        if (profiles.isEmpty()) {
            MessageBox(stringResource(R.string.servers_empty))
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(profiles) { p ->
                    ProfileRow(
                        p, isActive = p.key == active?.key,
                        onClick = { vm.activate(p); onConnected() },
                        onDelete = { toDelete = p },
                    )
                }
            }
        }
    }

    when (dialog) {
        AddDialog.XTREAM -> XtreamDialog(busy, onDismiss = { dialog = null }) { n, h, u, p ->
            vm.addXtream(n, h, u, p) { dialog = null; onConnected() }
        }
        AddDialog.M3U_URL -> M3uUrlDialog(busy, onDismiss = { dialog = null }) { n, url ->
            vm.addM3uUrl(n, url) { dialog = null; onConnected() }
        }
        AddDialog.RAW_CONFIG -> RawConfigDialog(busy, onDismiss = { dialog = null }) { url ->
            vm.loadManualRawServers(url) { dialog = null }
        }
        null -> Unit
    }

    toDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.confirm_delete_title)) },
            text = { Text(p.name) },
            confirmButton = { TextButton({ vm.deleteProfile(p); toDelete = null }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton({ toDelete = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
fun ScreenHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        TvCard(onBack, shape = CircleShape) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back),
                Modifier.padding(10.dp).size(24.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun ProfileRow(p: Profile, isActive: Boolean, onClick: () -> Unit, onDelete: () -> Unit) {
    TvCard(onClick, Modifier.fillMaxWidth(), onLongClick = onDelete, selected = isActive) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Dns, null, tint = Accent)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                val kind = when (p.type) {
                    ProfileType.XTREAM -> stringResource(R.string.type_xtream) + " • " + p.user
                    ProfileType.M3U_URL -> stringResource(R.string.type_m3u_url)
                    ProfileType.M3U_FILE -> stringResource(R.string.type_m3u_file)
                }
                Text(kind, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            if (isActive) Text(stringResource(R.string.badge_active), color = Accent, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.width(8.dp))
            TvCard(onDelete, shape = CircleShape) {
                Icon(Icons.Default.Delete, stringResource(R.string.delete), Modifier.padding(8.dp).size(20.dp))
            }
        }
    }
}

@Composable
private fun XtreamDialog(busy: Boolean, onDismiss: () -> Unit, onSubmit: (String, String, String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.add_xtream)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.field_name)) }, singleLine = true)
                OutlinedTextField(
                    host, { host = it }, label = { Text(stringResource(R.string.field_host)) },
                    placeholder = { Text("http://server.example:8080") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(user, { user = it }, label = { Text(stringResource(R.string.field_user)) }, singleLine = true)
                OutlinedTextField(
                    pass, { pass = it }, label = { Text(stringResource(R.string.field_pass)) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
        },
        confirmButton = {
            TextButton({ onSubmit(name, host, user, pass) }, enabled = !busy) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.connect))
            }
        },
        dismissButton = { TextButton(onDismiss, enabled = !busy) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun M3uUrlDialog(busy: Boolean, onDismiss: () -> Unit, onSubmit: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.add_m3u_url)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.field_name)) }, singleLine = true)
                OutlinedTextField(
                    url, { url = it }, label = { Text(stringResource(R.string.field_m3u_url)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }
        },
        confirmButton = {
            TextButton({ onSubmit(name, url) }, enabled = !busy) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.connect))
            }
        },
        dismissButton = { TextButton(onDismiss, enabled = !busy) { Text(stringResource(R.string.cancel)) } },
    )
}


@Composable
private fun RawConfigDialog(busy: Boolean, onDismiss: () -> Unit, onSubmit: (String) -> Unit) {
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.add_raw_config)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.raw_config_help), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = url, onValueChange = { url = it },
                    label = { Text(stringResource(R.string.raw_config_url)) },
                    placeholder = { Text("https://raw.githubusercontent.com/...") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }
        },
        confirmButton = {
            TextButton({ onSubmit(url) }, enabled = !busy && url.startsWith("https://")) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.connect))
            }
        },
        dismissButton = { TextButton(onDismiss, enabled = !busy) { Text(stringResource(R.string.cancel)) } },
    )
}
