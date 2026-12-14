package com.anes.tv.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anes.tv.MainViewModel
import com.anes.tv.data.Channel
import com.anes.tv.data.Kind
import com.anes.tv.startPlayback

enum class Dest { HOME, SERVERS, SETTINGS, SERIES, FEATURES, SEARCH, DOWNLOADS, DIAGNOSTICS, FFMPEG, RADIO, DESIGNS }

@Composable
fun AnesApp(vm: MainViewModel) {
    val ctx = LocalContext.current
    val fallbackPalette by vm.palette.collectAsStateWithLifecycle()
    val fallbackStyle by vm.uiStyle.collectAsStateWithLifecycle()
    val stack = remember { mutableStateListOf(Dest.HOME) }
    val dest = stack.last()

    fun push(d: Dest) { stack.add(d) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    // A PIN-protected server asks for its PIN before it opens; the dialog can appear over any screen.
    val pinReq by vm.pinRequest.collectAsStateWithLifecycle()
    if (pinReq != null) {
        PinDialog(onSubmit = { vm.submitPin(it) }, onDismiss = { vm.cancelPin() })
    }
    CrashReportDialog()

    BackHandler(enabled = stack.size > 1) {
        if (dest == Dest.SERIES) vm.closeSeries()
        pop()
    }

    val snack = remember { SnackbarHostState() }
    val msg by vm.message.collectAsStateWithLifecycle()
    LaunchedEffect(msg) {
        msg?.let {
            vm.clearMessage()
            snack.showSnackbar(it)
        }
    }

    val play: (List<Channel>, Int) -> Unit = { list, i ->
        if (list.isNotEmpty()) {
            vm.addHistory(list[i.coerceIn(0, list.lastIndex)])
            startPlayback(ctx, list, i)
        }
    }
    val openSeries: (Channel) -> Unit = { vm.openSeries(it); push(Dest.SERIES) }

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 2000.dp).fillMaxSize()) {
            when (dest) {
                Dest.HOME -> IndependentDesign("home", fallbackPalette, fallbackStyle) { HomeScreen(
                    vm,
                    onServers = { push(Dest.SERVERS) },
                    onSettings = { push(Dest.SETTINGS) },
                    onExit = { (ctx as? Activity)?.finishAffinity() },
                    onOpenSeries = openSeries,
                    onPlay = play,
                    onSearch = { push(Dest.SEARCH) },
                    onDownloads = { push(Dest.DOWNLOADS) },
                    onDiagnostics = { push(Dest.DIAGNOSTICS) },
                    onFfmpeg = { push(Dest.FFMPEG) },
                    onRadio = { push(Dest.RADIO) },
                ) }
                Dest.SERVERS -> IndependentDesign("servers", fallbackPalette, fallbackStyle) { ServersScreen(
                    vm,
                    onBack = { pop() },
                    onConnected = { while (stack.size > 1) pop() },
                    onFeatures = { push(Dest.FEATURES) },
                ) }
                Dest.SETTINGS -> IndependentDesign("settings", fallbackPalette, fallbackStyle) { SettingsScreen(vm, onBack = { pop() }, onFeatures = { push(Dest.FEATURES) }, onFfmpeg = { push(Dest.FFMPEG) }, onDesigns = { push(Dest.DESIGNS) }) }
                Dest.FEATURES -> FeatureCenterScreen(onBack = { pop() })
                Dest.SEARCH -> SearchScreen(
                    vm,
                    onBack = { pop() },
                    onPick = { ch ->
                        pop()
                        if (ch.kind == Kind.SERIES) openSeries(ch) else play(listOf(ch), 0)
                    },
                )
                Dest.DOWNLOADS -> DownloadsScreen(onBack = { pop() })
                Dest.DIAGNOSTICS -> DiagnosticsScreen(vm, onBack = { pop() })
                Dest.FFMPEG -> FfmpegToolsScreen(onBack = { pop() })
                Dest.RADIO -> IndependentDesign("radio", fallbackPalette, fallbackStyle) { RadioScreen(onBack = { pop() }) }
                Dest.SERIES -> IndependentDesign("series", fallbackPalette, fallbackStyle) { SeriesScreen(vm, onBack = { vm.closeSeries(); pop() }, onPlay = play) }
                Dest.DESIGNS -> DesignSettingsScreen(onBack = { pop() }, fallbackPalette = fallbackPalette, fallbackStyle = fallbackStyle)
            }
            }
        }
    }
}
