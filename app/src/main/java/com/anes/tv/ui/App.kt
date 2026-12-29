package com.anes.tv.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.vector.ImageVector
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

enum class Dest { HOME, SERVERS, SETTINGS, SERIES, FEATURES, SEARCH, DOWNLOADS, DIAGNOSTICS, RADIO, MATCHES, CATEGORIES }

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

    val guide = LocalUiStyle.current == "guide"
    var guideSection by rememberSaveable { mutableStateOf(HomeSection.LIVE) }
    BackHandler(enabled = guide && stack.size == 1 && guideSection != HomeSection.LIVE) { guideSection = HomeSection.LIVE }
    val lang = vm.repo.store.language
    fun open(d: Dest) {
        if (dest == Dest.SERIES) vm.closeSeries()
        while (stack.size > 1) pop()
        if (d != Dest.HOME) push(d)
    }
    fun section(label: String, icon: ImageVector, s: HomeSection) =
        RailItem(label, icon, dest == Dest.HOME && guideSection == s) { LastSection.value = s; guideSection = s; open(Dest.HOME) }
    fun screen(label: String, icon: ImageVector, d: Dest) = RailItem(label, icon, dest == d) { open(d) }
    val rail = if (!guide) emptyList() else listOf(
        section(pick(lang, "مباشر", "Live TV", "Direct"), Icons.Default.LiveTv, HomeSection.LIVE),
        section(pick(lang, "أفلام", "Movies", "Films"), Icons.Default.Movie, HomeSection.MOVIES),
        section(pick(lang, "مسلسلات", "Series", "Séries"), Icons.Default.VideoLibrary, HomeSection.SERIES),
        screen(pick(lang, "راديو", "Radio", "Radio"), Icons.Default.Radio, Dest.RADIO),
        screen(pick(lang, "المباريات", "Matches", "Matchs"), Icons.Default.SportsSoccer, Dest.MATCHES),
        screen(pick(lang, "المفضلة", "Favorites", "Favoris"), Icons.Default.Star, Dest.CATEGORIES),
        screen(pick(lang, "التنزيلات", "Downloads", "Téléchargements"), Icons.Default.FileDownload, Dest.DOWNLOADS),
        screen(pick(lang, "بحث", "Search", "Recherche"), Icons.Default.Search, Dest.SEARCH),
        screen(pick(lang, "السيرفر", "Server", "Serveur"), Icons.Default.Storage, Dest.SERVERS),
        screen(pick(lang, "الإعدادات", "Settings", "Réglages"), Icons.Default.Settings, Dest.SETTINGS),
        screen(pick(lang, "التشخيص", "Diagnostics", "Diagnostic"), Icons.Default.MonitorHeart, Dest.DIAGNOSTICS),
        RailItem(pick(lang, "تحديث", "Update", "Actualiser"), Icons.Default.Sync) { vm.reload() },
        RailItem(pick(lang, "خروج", "Exit", "Quitter"), Icons.Default.PowerSettingsNew) { (ctx as? Activity)?.finishAffinity() },
    )

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Row(Modifier.fillMaxSize().padding(padding)) {
            if (guide) GuideRail(rail, if (dest == Dest.HOME) guideSection.ordinalInRail() else -1)
            Box(Modifier.weight(1f).fillMaxHeight()) {
            when (dest) {
                Dest.HOME -> androidx.compose.runtime.CompositionLocalProvider(LocalOpenMatches provides { push(Dest.MATCHES) }) { HomeScreen(
                    vm,
                    onServers = { push(Dest.SERVERS) },
                    onSettings = { push(Dest.SETTINGS) },
                    onExit = { (ctx as? Activity)?.finishAffinity() },
                    onOpenSeries = openSeries,
                    onPlay = play,
                    onSearch = { push(Dest.SEARCH) },
                    onDownloads = { push(Dest.DOWNLOADS) },
                    onDiagnostics = { push(Dest.DIAGNOSTICS) },
                    onRadio = { push(Dest.RADIO) },
                    onFavLists = { push(Dest.CATEGORIES) },
                    forced = if (guide) guideSection else null,
                ) }
                Dest.SERVERS -> ServersScreen(
                    vm,
                    onBack = { pop() },
                    onConnected = { while (stack.size > 1) pop() },
                    onFeatures = { push(Dest.FEATURES) },
                )
                Dest.SETTINGS -> SettingsScreen(vm, onBack = { pop() }, onFeatures = { push(Dest.FEATURES) })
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
}

/** Position of a section in the guide side rail. */
private fun HomeSection.ordinalInRail() = when (this) {
    HomeSection.MOVIES -> 1
    HomeSection.SERIES -> 2
    else -> 0
}
