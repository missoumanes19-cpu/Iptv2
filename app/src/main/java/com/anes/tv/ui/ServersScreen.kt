package com.anes.tv.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anes.tv.MainViewModel
import com.anes.tv.R
import com.anes.tv.data.Profile
import com.anes.tv.data.ProfileType
import com.anes.tv.data.Store

/** Pages inside the servers screen; [SrvPage.HOME] is the source picker. */
private enum class SrvPage { HOME, XTREAM, M3U, STALKER, ONLINE, SAVED_XTREAM, SAVED_M3U, SAVED_STALKER, EPG }


@Composable
fun ServersScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onConnected: () -> Unit,
    onFeatures: () -> Unit = {},
) {
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val active by vm.active.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val stack = remember { mutableStateListOf(SrvPage.HOME) }
    val page = stack.last()
    var toDelete by remember { mutableStateOf<Profile?>(null) }
    var rawDialog by remember { mutableStateOf(false) }

    fun go(p: SrvPage) { stack.add(p) }
    fun goBack() { if (stack.size > 1) stack.removeAt(stack.lastIndex) else onBack() }
    BackHandler(enabled = stack.size > 1) { goBack() }

    val title = when (page) {
        SrvPage.HOME -> stringResource(R.string.servers_header)
        SrvPage.XTREAM -> stringResource(R.string.add_xtream)
        SrvPage.M3U -> stringResource(R.string.add_m3u_url)
        SrvPage.STALKER -> "Stalker Portal"
        SrvPage.ONLINE -> stringResource(R.string.card_online)
        SrvPage.SAVED_XTREAM, SrvPage.SAVED_M3U, SrvPage.SAVED_STALKER -> stringResource(R.string.saved_servers_title)
        SrvPage.EPG -> "EPG"
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title) { goBack() }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
            when (page) {
                SrvPage.HOME -> HomePage(
                    activeName = active?.name,
                    onXtream = { go(SrvPage.XTREAM) },
                    onM3u = { go(SrvPage.M3U) },
                    onStalker = { go(SrvPage.STALKER) },
                    onOnline = { go(SrvPage.ONLINE) },
                    onEpg = { go(SrvPage.EPG) },
                )
                SrvPage.EPG -> EpgPage(vm)
                SrvPage.XTREAM -> XtreamPage(vm, busy, profiles.count { it.type == ProfileType.XTREAM && vm.onlineProfiles().none { online -> online.key == it.key } }, onConnected) { go(SrvPage.SAVED_XTREAM) }
                SrvPage.M3U -> M3uPage(vm, busy, onConnected, profiles.count { it.type == ProfileType.M3U_URL || it.type == ProfileType.M3U_FILE }) { go(SrvPage.SAVED_M3U) }
                SrvPage.STALKER -> StalkerPage(vm, busy, onConnected, profiles.count { it.type == ProfileType.STALKER }) { go(SrvPage.SAVED_STALKER) }
                SrvPage.ONLINE -> OnlinePage(
                    vm = vm,
                    profiles = vm.onlineProfiles(),
                    active = active?.takeIf { candidate -> vm.onlineProfiles().any { it.key == candidate.key } },
                    busy = busy,
                    onAddRaw = { rawDialog = true },
                )
                SrvPage.SAVED_XTREAM, SrvPage.SAVED_M3U, SrvPage.SAVED_STALKER -> SavedPage(
                    profiles = when (page) {
                        SrvPage.SAVED_XTREAM -> profiles.filter { it.type == ProfileType.XTREAM && vm.onlineProfiles().none { online -> online.key == it.key } }
                        SrvPage.SAVED_M3U -> profiles.filter { it.type == ProfileType.M3U_URL || it.type == ProfileType.M3U_FILE }
                        else -> profiles.filter { it.type == ProfileType.STALKER }
                    },
                    activeKey = active?.key,
                    onPick = { p -> vm.activate(p); onConnected() },
                    onDelete = { toDelete = it },
                    onRefresh = { vm.refreshInventory(it) },
                )
            }
        }
    }

    if (rawDialog) {
        RawConfigDialog(busy, onDismiss = { rawDialog = false }) { url ->
            vm.loadManualRawServers(url) { rawDialog = false }
        }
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

// ---------------- source picker ----------------

@Composable
private fun HomePage(
    activeName: String?,
    onXtream: () -> Unit,
    onM3u: () -> Unit,
    onStalker: () -> Unit,
    onOnline: () -> Unit,
    onEpg: () -> Unit,
) {
    Text(stringResource(R.string.source_current, activeName ?: stringResource(R.string.source_none)), color = MaterialTheme.colorScheme.primary)
    val cards = listOf(
        SourceItem(Icons.Default.AccountTree, "Xtream Codes", "Host • User • Password", onXtream),
        SourceItem(Icons.Default.Link, "M3U", "Link / File", onM3u),
        SourceItem(Icons.Default.Router, "Stalker Portal", "Portal • MAC", onStalker),
        SourceItem(Icons.Default.CloudDone, stringResource(R.string.card_online), "Auto update", onOnline),
        SourceItem(Icons.Default.Dns, "EPG", "TV Guide", onEpg),
    )
    SrvGrid(cards, minCell = 150, maxColumns = 5) { item, cell ->
        TvCard(item.open, cell.height(170.dp), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxSize().padding(10.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                SrvIconBox(item.icon, 64)
                Spacer(Modifier.height(12.dp))
                Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private class SourceItem(val icon: ImageVector, val title: String, val subtitle: String, val open: () -> Unit)

@Composable
private fun readyText() = pick(Store(LocalContext.current).language, "● جاهز للإدخال", "● Ready", "● Prêt")

@Composable
private fun SavedButton(count: Int, onClick: () -> Unit) =
    SrvButton(stringResource(R.string.saved_servers_fmt, count), Icons.Default.Dns, onClick = onClick)

// ---------------- Xtream ----------------

@Composable
private fun XtreamPage(
    vm: MainViewModel,
    busy: Boolean,
    savedCount: Int,
    onConnected: () -> Unit,
    onSavedList: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    fun clear() { name = ""; host = ""; user = ""; pass = "" }

    val ready = readyText()
    SrvSplit(.55f, side = {
        SrvTitle("Xtream Codes", "Host • Username • Password", ready)
        SrvButton(stringResource(R.string.connect_load), Icons.Default.Link, filled = true, enabled = !busy) {
            vm.addXtream(name, host, user, pass, onConnected)
        }
        SrvButton(stringResource(R.string.save_add_another), Icons.Default.Add, enabled = !busy) {
            vm.addXtream(name, host, user, pass) { clear() }
        }
        SavedButton(savedCount, onSavedList)
    }) {
        FormField(name, { name = it }, stringResource(R.string.field_name), Icons.Default.Dns)
        FormField(host, { host = it }, stringResource(R.string.field_host), Icons.Default.Link, uri = true)
        FormField(user, { user = it }, stringResource(R.string.field_user), Icons.Default.AccountTree)
        FormField(pass, { pass = it }, stringResource(R.string.field_pass), Icons.Default.Check, password = true)
    }
}

// ---------------- Stalker / MAG ----------------

@Composable
private fun StalkerPage(vm: MainViewModel, busy: Boolean, onConnected: () -> Unit, savedCount: Int, onSavedList: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var portal by remember { mutableStateOf("") }
    var mac by remember { mutableStateOf("") }
    val ready = readyText()
    SrvSplit(.55f, side = {
        SrvTitle("Stalker Portal", "Portal URL • MAC Address", ready)
        SrvButton(stringResource(R.string.connect_load), Icons.Default.Link, filled = true, enabled = !busy) {
            vm.addStalker(name, portal, mac, onConnected)
        }
        SrvButton(stringResource(R.string.save_add_another), Icons.Default.Add, enabled = !busy) {
            vm.addStalker(name, portal, mac) { name = ""; portal = ""; mac = "" }
        }
        SavedButton(savedCount, onSavedList)
    }) {
        FormField(name, { name = it }, stringResource(R.string.field_name), Icons.Default.Dns)
        FormField(portal, { portal = it }, "Portal URL", Icons.Default.Link, uri = true)
        FormField(mac, { mac = it.uppercase() }, "MAC Address (00:1A:79:XX:XX:XX)", Icons.Default.Router)
        Text("بعض مزودي Stalker يحتاجون Serial Number أو Device ID أو إعدادات إضافية؛ نجاح المصافحة لا يضمن توافق كل Portal.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

// ---------------- M3U ----------------

@Composable
private fun M3uPage(vm: MainViewModel, busy: Boolean, onConnected: () -> Unit, savedCount: Int, onSavedList: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) vm.addM3uFile(uri, onConnected)
    }

    val ready = readyText()
    SrvSplit(.55f, side = {
        SrvTitle("M3U / GitHub", "Link / File", ready)
        SrvButton(stringResource(R.string.connect_load), Icons.Default.Link, filled = true, enabled = !busy) {
            vm.addM3uUrl(name, url, onConnected)
        }
        SrvButton(stringResource(R.string.m3u_pick_file), Icons.Default.FolderOpen, enabled = !busy) {
            pickFile.launch(arrayOf("*/*"))
        }
        SavedButton(savedCount, onSavedList)
    }) {
        FormField(name, { name = it }, stringResource(R.string.field_name), Icons.Default.Dns)
        FormField(url, { url = it }, stringResource(R.string.field_m3u_url), Icons.Default.Link, uri = true)
    }
}

// ---------------- Online server ----------------

@Composable
private fun OnlinePage(
    vm: MainViewModel,
    profiles: List<Profile>,
    active: Profile?,
    busy: Boolean,
    onAddRaw: () -> Unit,
) {
    val context = LocalContext.current
    val store = remember { Store(context) }
    var autoUpdate by remember { mutableStateOf(store.autoUpdate) }
    val connected = active != null

    val onlineTitle = stringResource(R.string.card_online)
    SrvSplit(1f, side = {
        SrvButton(stringResource(R.string.online_refresh), Icons.Default.Refresh, filled = true, enabled = !busy) {
            vm.loadBuiltInOnlineServers()
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.online_auto_update), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(checked = autoUpdate, onCheckedChange = { autoUpdate = it; store.autoUpdate = it })
        }
        SrvButton(stringResource(R.string.online_disconnect), Icons.Default.LinkOff, tint = SrvRed, enabled = connected) {
            vm.disconnect()
        }
        SrvButton(stringResource(R.string.add_raw_config), Icons.Default.Add, enabled = !busy, onClick = onAddRaw)
    }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            SrvIconBox(Icons.Default.CloudDone)
            Column {
                Text(onlineTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Auto update / Cloud Server", style = MaterialTheme.typography.bodySmall, color = SrvAccent)
            }
        }
        Column(Modifier.fillMaxWidth().srvPanel(if (connected) SrvGreen else Color(0x26FFFFFF))) {
            Text(
                if (connected) stringResource(R.string.badge_active) else stringResource(R.string.online_disconnected),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                color = if (connected) SrvGreen else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            active?.let {
                Text(it.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(store.inventorySummary(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        SrvGrid(profiles.indices.toList(), minCell = 110, maxColumns = 3) { i, cell ->
            val p = profiles[i]
            val selected = p.key == active?.key
            SrvButton(
                stringResource(R.string.online_server_fmt, i + 1), if (selected) Icons.Default.Check else Icons.Default.Dns,
                cell, tint = if (selected) SrvGreen else Color.White,
            ) { vm.activate(p) }
        }
    }
}

// ---------------- Saved servers ----------------

@Composable
private fun SavedPage(
    profiles: List<Profile>,
    activeKey: String?,
    onPick: (Profile) -> Unit,
    onDelete: (Profile) -> Unit,
    onRefresh: (Profile) -> Unit,
) {
    if (profiles.isEmpty()) {
        Text(stringResource(R.string.servers_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    profiles.forEach { p ->
        ProfileRow(p, isActive = p.key == activeKey, onClick = { onPick(p) }, onDelete = { onDelete(p) }, onRefresh = { onRefresh(p) })
    }
}

// ---------------- shared pieces ----------------

@Composable
fun ScreenHeader(title: String, onBack: () -> Unit) {
    if (LocalUiStyle.current != "classic") {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HorizonTab(stringResource(R.string.action_back), false, Icons.AutoMirrored.Filled.ArrowBack, onBack)
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Text("ANES TV", color = MaterialTheme.colorScheme.primary)
        }
        return
    }
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        TvCard(onBack, shape = CircleShape) {
            AppIcon(
                Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back),
                Modifier.padding(10.dp).size(24.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun FormField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    icon: ImageVector,
    uri: Boolean = false,
    password: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        leadingIcon = { AppIcon(icon, null, tint = SrvAccent) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(
            keyboardType = when {
                password -> KeyboardType.Password
                uri -> KeyboardType.Uri
                else -> KeyboardType.Text
            },
        ),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
    )
}

@Composable
private fun ProfileRow(p: Profile, isActive: Boolean, onClick: () -> Unit, onDelete: () -> Unit, onRefresh: () -> Unit) {
    val store = Store(LocalContext.current)
    val hideDetails = store.serverType == "github"
    val lang = store.language
    val kind = when (p.type) {
        ProfileType.XTREAM -> if (hideDetails) stringResource(R.string.type_xtream) else stringResource(R.string.type_xtream) + " • " + p.user
        ProfileType.M3U_URL -> stringResource(R.string.type_m3u_url)
        ProfileType.M3U_FILE -> stringResource(R.string.type_m3u_file)
        ProfileType.STALKER -> "Stalker • ${p.mac}"
    }
    Column(Modifier.fillMaxWidth().srvPanel(if (isActive) SrvAccent else Color(0x26FFFFFF)), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            SrvIconBox(Icons.Default.Dns)
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(kind, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(store.inventorySummary(p), style = MaterialTheme.typography.labelSmall, color = SrvAccent, maxLines = 1)
            }
            if (isActive) SrvChip(stringResource(R.string.badge_active), SrvGreen)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SrvButton(pick(lang, "اتصال سريع", "Connect", "Connexion"), Icons.Default.Link, Modifier.weight(1.4f), filled = true, onClick = onClick)
            SrvButton(pick(lang, "تحديث", "Refresh", "Actualiser"), Icons.Default.Refresh, Modifier.weight(1f), onClick = onRefresh)
            SrvButton(stringResource(R.string.delete), Icons.Default.Delete, Modifier.weight(1f), tint = SrvRed, onClick = onDelete)
        }
    }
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
