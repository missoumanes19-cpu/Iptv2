package com.anes.tv.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import com.anes.tv.matches.MatchScheduleScreen
import com.anes.tv.startPlayback

enum class Dest { HOME, SERVERS, SETTINGS, SERIES, FEATURES, SEARCH, DOWNLOADS, DIAGNOSTICS, FFMPEG, RADIO, MATCHES, CATEGORIES }

@Composable
fun AnesApp(vm: MainViewModel) {
    val ctx = LocalContext.current
    val stack = remember { mutableStateListOf(Dest.HOME) }
    val dest = stack.last()

    fun push(d: Dest) { stack.add(d) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    BackHandler(enabled = stack.size > 1) {
        if (dest == Dest.SERIES) vm.closeSeries()
        pop()
    }

    val sections by vm.sections.collectAsStateWithLifecycle()
    val allChannels = remember(sections) { sections.values.flatMap { it.items } }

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
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (dest) {
                Dest.HOME -> HomeScreen(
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
                    onFavLists = { push(Dest.CATEGORIES) },
                )
                Dest.SERVERS -> ServersScreen(
                    vm,
                    onBack = { pop() },
                    onConnected = { while (stack.size > 1) pop() },
                    onFeatures = { push(Dest.FEATURES) },
                )
                Dest.SETTINGS -> SettingsScreen(vm, onBack = { pop() }, onFeatures = { push(Dest.FEATURES) }, onFfmpeg = { push(Dest.FFMPEG) })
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
                Dest.RADIO -> RadioScreen(onBack = { pop() })
                Dest.MATCHES -> MatchScheduleScreen(onBack = { pop() })
                Dest.CATEGORIES -> CategoriesScreen(
                    channels = allChannels, onBack = { pop() }, onPlay = play, onOpenSeries = openSeries,
                )
                Dest.SERIES -> SeriesScreen(vm, onBack = { vm.closeSeries(); pop() }, onPlay = play)
            }
        }
    }
}
