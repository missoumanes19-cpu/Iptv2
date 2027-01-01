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

private val LightBlue = Color(0xFFA5C8FF)
private val CardBlue = Brush.linearGradient(listOf(Color(0xFF3B82F6), Color(0xFF1E40AF)))
private val HeroBlue = Brush.horizontalGradient(listOf(Color(0xFF0C2340), Color(0xFF07122A)))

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
    if (LocalUiStyle.current != "classic") {
        Text(stringResource(R.string.source_current, activeName ?: stringResource(R.string.source_none)), color = MaterialTheme.colorScheme.primary)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SourceCard(Modifier.width(190.dp), Icons.Default.AccountTree, "Xtream Codes", "Host • User • Password", onXtream)
            SourceCard(Modifier.width(190.dp), Icons.Default.Link, "M3U", "Link / File", onM3u)
            SourceCard(Modifier.width(190.dp), Icons.Default.Router, "Stalker Portal", "Portal • MAC", onStalker)
            SourceCard(Modifier.width(190.dp), Icons.Default.CloudDone, stringResource(R.string.card_online), "Auto update", onOnline)
            SourceCard(Modifier.width(190.dp), Icons.Default.Dns, "EPG", "TV Guide", onEpg)
        }
        return
    }
    SourceHero(
        title = stringResource(R.string.source_pick),
        subtitle = stringResource(R.string.source_current, activeName ?: stringResource(R.string.source_none)),
        icon = Icons.Default.CloudDone,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        SourceCard(Modifier.weight(1f), Icons.Default.AccountTree, "Xtream Codes", "Host • User • Password", onXtream)
        SourceCard(Modifier.weight(1f), Icons.Default.Link, "M3U", "Link / File", onM3u)
        SourceCard(Modifier.weight(1f), Icons.Default.Router, "Stalker Portal", "Portal • MAC", onStalker)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        SourceCard(Modifier.weight(1f), Icons.Default.CloudDone, stringResource(R.string.card_online), "Auto update", onOnline)
        SourceCard(Modifier.weight(1f), Icons.Default.Dns, "EPG", "TV Guide", onEpg)
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun SourceHero(title: String, subtitle: String, icon: ImageVector) {
    val cinema = LocalUiStyle.current == "cinema"
    val heroBrush = if (cinema) Brush.horizontalGradient(listOf(cinemaBg, Color(0xFF351014))) else HeroBlue
    val iconBrush = if (cinema) Brush.linearGradient(listOf(cinemaRed, Color(0xFF8D1118))) else CardBlue
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(heroBrush).padding(horizontal = 18.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(iconBrush),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(icon, null, modifier = Modifier.size(28.dp), tint = Color.White)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFB8C7DD), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SourceCard(
    modifier: Modifier,
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val iconBrush = if (LocalUiStyle.current == "cinema") Brush.linearGradient(listOf(cinemaRed, Color(0xFF8D1118))) else CardBlue
    TvCard(onClick, modifier.height(150.dp), shape = RoundedCornerShape(if (LocalUiStyle.current == "cinema") 20.dp else 16.dp)) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(iconBrush),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(icon, null, modifier = Modifier.size(22.dp), tint = Color.White)
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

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

    SourceHero(title = "Xtream Codes", subtitle = "Host • Username • Password", icon = Icons.Default.AccountTree)
    FormField(name, { name = it }, stringResource(R.string.field_name))
    FormField(host, { host = it }, stringResource(R.string.field_host), uri = true)
    FormField(user, { user = it }, stringResource(R.string.field_user))
    FormField(pass, { pass = it }, stringResource(R.string.field_pass), password = true)

    WideButton(stringResource(R.string.connect_load), Icons.Default.Link, filled = true, enabled = !busy) {
        vm.addXtream(name, host, user, pass, onConnected)
    }
    WideButton(stringResource(R.string.save_add_another), Icons.Default.Add, filled = false, enabled = !busy) {
        vm.addXtream(name, host, user, pass) { clear() }
    }
    TextButton(onClick = onSavedList, modifier = Modifier.fillMaxWidth()) {
        AppIcon(Icons.Default.Dns, null, tint = LightBlue)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.saved_servers_fmt, savedCount), color = LightBlue)
    }
}

// ---------------- Stalker / MAG ----------------

@Composable
private fun StalkerPage(vm: MainViewModel, busy: Boolean, onConnected: () -> Unit, savedCount: Int, onSavedList: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var portal by remember { mutableStateOf("") }
    var mac by remember { mutableStateOf("") }
    SourceHero("Stalker Portal / MAG", "Portal URL • MAC Address", Icons.Default.Router)
    FormField(name, { name = it }, stringResource(R.string.field_name))
    FormField(portal, { portal = it }, "Portal URL", uri = true)
    FormField(mac, { mac = it.uppercase() }, "MAC Address (00:1A:79:XX:XX:XX)")
    Text("بعض مزودي Stalker يحتاجون Serial Number أو Device ID أو إعدادات إضافية؛ نجاح المصافحة لا يضمن توافق كل Portal.",
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    WideButton(stringResource(R.string.connect_load), Icons.Default.Link, filled = true, enabled = !busy) {
        vm.addStalker(name, portal, mac, onConnected)
    }
    TextButton(onClick = onSavedList, modifier = Modifier.fillMaxWidth()) {
        AppIcon(Icons.Default.Dns, null, tint = LightBlue)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.saved_servers_fmt, savedCount), color = LightBlue)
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

    SourceHero(title = stringResource(R.string.add_m3u_url), subtitle = "Link / File", icon = Icons.Default.Link)
    FormField(name, { name = it }, stringResource(R.string.field_name))
    FormField(url, { url = it }, stringResource(R.string.field_m3u_url), uri = true)

    WideButton(stringResource(R.string.connect_load), Icons.Default.Link, filled = true, enabled = !busy) {
        vm.addM3uUrl(name, url, onConnected)
    }
    WideButton(stringResource(R.string.m3u_pick_file), Icons.Default.FolderOpen, filled = false, enabled = !busy) {
        pickFile.launch(arrayOf("*/*"))
    }
    TextButton(onClick = onSavedList, modifier = Modifier.fillMaxWidth()) {
        AppIcon(Icons.Default.Dns, null, tint = LightBlue)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.saved_servers_fmt, savedCount), color = LightBlue)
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

    SourceHero(title = stringResource(R.string.card_online), subtitle = "Auto update", icon = Icons.Default.CloudDone)

    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(when (LocalUiStyle.current) { "premium" -> slatePanel; "cinema" -> cinemaPanel; else -> Color(0xFF15181F) })
            .border(1.5.dp, if (connected) Color(0xFF19B37A) else Color(0x33FFFFFF), RoundedCornerShape(16.dp))
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(
            Icons.Default.CloudDone, null,
            modifier = Modifier.size(32.dp),
            tint = if (connected) Color(0xFF19B37A) else Color(0xFF8A94A6),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (connected) stringResource(R.string.badge_active) else stringResource(R.string.online_disconnected),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            )
            active?.let {
                Text(it.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        profiles.forEachIndexed { i, p ->
            val selected = p.key == active?.key
            TvCard({ vm.activate(p) }, shape = RoundedCornerShape(12.dp), selected = selected) {
                Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (selected) {
                        AppIcon(Icons.Default.Check, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(stringResource(R.string.online_server_fmt, i + 1), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.online_auto_update), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = autoUpdate, onCheckedChange = { autoUpdate = it; store.autoUpdate = it })
    }

    WideButton(stringResource(R.string.online_refresh), Icons.Default.Refresh, filled = true, enabled = !busy) {
        vm.loadBuiltInOnlineServers()
    }
    WideButton(stringResource(R.string.online_disconnect), Icons.Default.LinkOff, filled = false, enabled = connected) {
        vm.disconnect()
    }
    WideButton(stringResource(R.string.add_raw_config), Icons.Default.Add, filled = false, enabled = !busy) {
        onAddRaw()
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
    if (LocalUiStyle.current != "classic") {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            profiles.forEach { p ->
                Column(Modifier.width(310.dp)) { ProfileRow(p, isActive = p.key == activeKey, onClick = { onPick(p) }, onDelete = { onDelete(p) }, onRefresh = { onRefresh(p) }) }
            }
        }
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
    uri: Boolean = false,
    password: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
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

/** Full-width pill button: filled (light blue) for the main action, outlined for the others. */
@Composable
private fun WideButton(
    text: String,
    icon: ImageVector,
    filled: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val fg = if (filled) Color(0xFF0B2545) else LightBlue
    val base = Modifier.fillMaxWidth().height(52.dp).alpha(if (enabled) 1f else 0.4f)
    TvCard(
        onClick = { if (enabled) onClick() },
        modifier = if (filled) base else base.border(1.5.dp, Color(0x66FFFFFF), RoundedCornerShape(50)),
        shape = RoundedCornerShape(50),
        background = if (filled) LightBlue else Color(0xFF0A0E14),
    ) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            AppIcon(icon, null, Modifier.size(20.dp), tint = fg)
            Spacer(Modifier.width(8.dp))
            Text(text, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun ProfileRow(p: Profile, isActive: Boolean, onClick: () -> Unit, onDelete: () -> Unit, onRefresh: () -> Unit) {
    val hideDetails = Store(LocalContext.current).serverType == "github"
    TvCard(onClick, Modifier.fillMaxWidth(), onLongClick = onDelete, selected = isActive) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(Icons.Default.Dns, null, tint = Accent)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                val kind = when (p.type) {
                    ProfileType.XTREAM -> if (hideDetails) stringResource(R.string.type_xtream) else stringResource(R.string.type_xtream) + " • " + p.user
                    ProfileType.M3U_URL -> stringResource(R.string.type_m3u_url)
                    ProfileType.M3U_FILE -> stringResource(R.string.type_m3u_file)
                    ProfileType.STALKER -> "Stalker • ${p.mac}"
                }
                Text(kind, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text(Store(LocalContext.current).inventorySummary(p), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary, maxLines = 1)
            }
            if (isActive) Text(stringResource(R.string.badge_active), color = Accent, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.width(8.dp))
            TvCard(onRefresh, shape = CircleShape) {
                AppIcon(Icons.Default.Refresh, "تحديث المخزون", Modifier.padding(8.dp).size(20.dp))
            }
            Spacer(Modifier.width(4.dp))
            TvCard(onDelete, shape = CircleShape) {
                AppIcon(Icons.Default.Delete, stringResource(R.string.delete), Modifier.padding(8.dp).size(20.dp))
            }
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
