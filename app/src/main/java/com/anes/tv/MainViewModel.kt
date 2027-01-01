package com.anes.tv

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.anes.tv.data.CategoryPrefs
import com.anes.tv.data.CategoryPrefsStore
import com.anes.tv.data.Channel
import com.anes.tv.data.EpgItem
import com.anes.tv.data.Kind
import com.anes.tv.data.MessageError
import com.anes.tv.data.Profile
import com.anes.tv.data.ProfileType
import com.anes.tv.data.Repository
import com.anes.tv.data.RemoteServerConfig
import com.anes.tv.data.Store
import com.anes.tv.data.UserError
import com.anes.tv.data.XtreamLink
import com.anes.tv.data.normalizeM3uUrl
import com.anes.tv.data.userMessage
import com.anes.tv.data.fetchText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

data class Section(
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val items: List<Channel> = emptyList(),
    val progress: Int? = null,
)

data class SeriesState(
    val series: Channel,
    val loading: Boolean = true,
    val error: String? = null,
    val episodes: List<Channel> = emptyList(),
    val progress: Int? = null,
)

private const val ONLINE_KEYS = "online_profile_keys"

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val repo = Repository(app, Store(app))
    private val store get() = repo.store
    private val ctx get() = getApplication<Application>()

    val profiles = MutableStateFlow(store.profiles())
    val active = MutableStateFlow<Profile?>(null)
    val sections = MutableStateFlow<Map<Kind, Section>>(emptyMap())
    val favorites = MutableStateFlow(store.favorites())
    val seriesState = MutableStateFlow<SeriesState?>(null)
    val message = MutableStateFlow<String?>(null)
    val busy = MutableStateFlow(false)
    val history = MutableStateFlow(store.history())
    val palette = MutableStateFlow(store.paletteId)
    val uiStyle = MutableStateFlow(store.uiStyle)
    /** (favKey of the channel the list belongs to, its short EPG) */
    val epg = MutableStateFlow<Pair<String, List<EpgItem>>>("" to emptyList())
    val downloadedEpg = MutableStateFlow<Map<String, List<EpgItem>>>(emptyMap())
    private val epgLoadedProfiles = mutableSetOf<String>()
    val searchQuery = MutableStateFlow("")
    private val categoryStore = CategoryPrefsStore(repo.store)
    /** The user's package edits (order, hidden, renamed, moved items) for the active server, per section. */
    val categoryPrefs = MutableStateFlow<Map<Kind, CategoryPrefs>>(emptyMap())
    private val failedOnline = mutableSetOf<String>()
    val customGroups = MutableStateFlow(com.anes.tv.features.CustomGroupStore(ctx).all())
    private val groupStore by lazy { com.anes.tv.features.CustomGroupStore(ctx) }

    fun searchAll(query: String): List<Channel> {
        searchQuery.value = query
        val all = sections.value.values.flatMap { it.items } + favorites.value + history.value
        val q = query.trim().lowercase()
        if (q.isBlank()) return emptyList()
        return all.distinctBy { it.favKey }.filter {
            it.name.lowercase().contains(q) || it.group.lowercase().contains(q)
        }
    }

    fun saveCustomGroup(group: com.anes.tv.features.CustomChannelGroup) {
        groupStore.save(group)
        customGroups.value = groupStore.all()
    }

    fun deleteCustomGroup(id: String) {
        groupStore.delete(id)
        customGroups.value = groupStore.all()
    }

    init {
        val key = store.activeKey
        profiles.value.firstOrNull { it.key == key }?.let { activate(it) }
    }

    fun clearMessage() { message.value = null }

    private fun tr(ar: String, en: String, fr: String): String = when (store.language) {
        "ar" -> ar
        "fr" -> fr
        else -> en
    }

    // ---------------- package editor ----------------

    private fun loadCategoryPrefs(p: Profile?) {
        categoryPrefs.value = if (p == null) emptyMap() else Kind.values().associateWith { categoryStore.load(p.key, it) }
    }

    /** Applies [change] to the edits of one section of the active server and saves them. */
    fun editCategories(kind: Kind, change: (CategoryPrefs) -> CategoryPrefs) {
        val p = active.value ?: return
        val next = change(categoryPrefs.value[kind] ?: categoryStore.load(p.key, kind))
        categoryStore.save(p.key, kind, next)
        categoryPrefs.update { it + (kind to next) }
    }

    /** Clears the active source. Saved servers stay in the list. */
    fun disconnect() {
        active.value = null
        loadCategoryPrefs(null)
        store.activeKey = null
        sections.value = emptyMap()
        seriesState.value = null
    }

    // ---------------- servers ----------------

    fun activate(p: Profile, automatic: Boolean = false) {
        if (!automatic) failedOnline.clear()
        active.value = p
        loadCategoryPrefs(p)
        store.activeKey = p.key
        sections.value = emptyMap()
        seriesState.value = null
        epg.value = "" to emptyList()
        downloadedEpg.value = emptyMap()
        com.anes.tv.features.EpgGuide.set(p.key, emptyMap())
        epgLoadedProfiles.remove(p.key)
        load(Kind.LIVE)
    }

    private fun saveAndActivate(p: Profile) {
        store.saveProfile(p)
        profiles.value = store.profiles()
        activate(p)
    }

    fun addXtream(name: String, host: String, user: String, pass: String, onSuccess: () -> Unit) = launchBusy {
        repo.store.serverType = "custom"
        val link = XtreamLink.parse(host)
        // A pasted playlist link already carries the account: use it when the fields are empty.
        val u = user.trim().ifEmpty { link.user.orEmpty() }
        val pw = pass.ifEmpty { link.pass.orEmpty() }
        if (u.isEmpty()) throw UserError(R.string.err_user_empty)
        var h = link.host
        var failure: Throwable? = null
        var verified = false
        for (candidate in XtreamLink.candidates(link)) {
            try {
                repo.verifyXtream(candidate, u, pw)
                h = candidate
                verified = true
                break
            } catch (e: CancellationException) {
                throw e
            } catch (e: UserError) {
                throw e // wrong account: the other scheme will not help
            } catch (e: Throwable) {
                if (failure == null) failure = e
            }
        }
        if (!verified) throw failure ?: UserError(R.string.err_network)
        val label = name.trim().ifEmpty { h.removePrefix("http://").removePrefix("https://") }
        saveAndActivate(Profile(ProfileType.XTREAM, label, host = h, user = u, pass = pw))
        onSuccess()
    }

    fun addM3uUrl(name: String, rawUrl: String, onSuccess: () -> Unit) = launchBusy {
        repo.store.serverType = "custom"
        val url = normalizeM3uUrl(rawUrl)
        if (!url.startsWith("http://") && !url.startsWith("https://")) throw UserError(R.string.err_url_invalid)
        val p = Profile(ProfileType.M3U_URL, name.trim().ifEmpty { url.substringAfter("://").substringBefore('/') }, url = url)
        repo.load(p, Kind.LIVE, force = true) // validates the playlist and fills the cache
        saveAndActivate(p)
        onSuccess()
    }

    fun addStalker(name: String, portalUrl: String, mac: String, onSuccess: () -> Unit) = launchBusy {
        repo.store.serverType = "custom"
        val portal = portalUrl.trim().trimEnd('/')
        val address = mac.trim().uppercase()
        if (portal.toHttpUrlOrNull() == null) throw UserError(R.string.err_url_invalid)
        if (!Regex("^([0-9A-F]{2}:){5}[0-9A-F]{2}$").matches(address)) {
            throw MessageError("عنوان MAC غير صالح؛ مثال: 00:1A:79:12:34:56")
        }
        val profile = Profile(ProfileType.STALKER, name.trim().ifBlank { "Stalker Portal" },
            url = portal, mac = address)
        // Validate the handshake before saving the profile.
        withContext(kotlinx.coroutines.Dispatchers.IO) {
            // Same shared client the channel list and the player will use (it remembers the API address it found).
            com.anes.tv.features.StalkerLinks.client(portal, address).handshake()
        }
        saveAndActivate(profile)
        onSuccess()
    }

    fun addM3uFile(uri: Uri, onSuccess: () -> Unit) = launchBusy {
        repo.store.serverType = "custom"
        val p = repo.importM3uFile(uri, displayName(uri))
        saveAndActivate(p)
        onSuccess()
    }

    /** Fetches the built-in online server list; its endpoint is never shown in the UI. */
    fun loadBuiltInOnlineServers(onSuccess: () -> Unit = {}) =
        loadRemoteServerConfig(RemoteServerConfig.BUILT_IN_CONFIG_URL, "online", onSuccess)

    /** Imports a JSON config from a user-provided raw URL. */
    fun loadManualRawServers(rawUrl: String, onSuccess: () -> Unit = {}) =
        loadRemoteServerConfig(rawUrl.trim(), "raw", onSuccess)

    private fun loadRemoteServerConfig(configUrl: String, source: String, onSuccess: () -> Unit) = launchBusy {
        repo.store.serverType = if (source == "online") "github" else "custom"
        val httpUrl = configUrl.toHttpUrlOrNull()
            ?: throw UserError(R.string.err_url_invalid)
        if (httpUrl.scheme != "https") throw MessageError("استخدم رابط HTTPS آمن لملف الإعدادات")
        val json = try {
            repo.client.fetchText(httpUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The list could not be refreshed: keep the servers saved earlier instead of failing empty-handed.
            val saved = onlineProfiles()
            if (source == "online" && saved.isNotEmpty()) {
                if (active.value == null) activate(saved.first())
                message.value = tr(
                    "تعذّر تحديث قائمة السيرفرات، تم استخدام النسخة المحفوظة",
                    "Could not refresh the server list; using the saved copy",
                    "Impossible d'actualiser la liste des serveurs ; copie enregistrée utilisée",
                )
                onSuccess()
                return@launchBusy
            }
            throw e
        }
        val parsed = RemoteServerConfig.parse(json, source)
        // Servers removed from the online list are removed here too; the user's own servers stay.
        val newKeys = parsed.profiles.map { it.key }.toSet()
        if (source == "online") {
            onlineProfiles().filter { it.key !in newKeys && it.key != active.value?.key }.forEach { store.deleteProfile(it) }
            store.putJson(ONLINE_KEYS, org.json.JSONArray(newKeys.toList()).toString())
        }
        parsed.profiles.forEach { store.saveProfile(it, online = source == "online") }
        profiles.value = store.profiles()
        if (active.value == null) {
            val first = parsed.profiles.firstOrNull()
            if (first != null) activate(first)
        }
        message.value = "تم تحميل ${parsed.profiles.size} سيرفر من ${parsed.serverName}"
        onSuccess()
    }

    /** Servers that came from the built-in online list (in saved order). */
    fun onlineProfiles(): List<Profile> {
        val keys = try {
            val a = org.json.JSONArray(store.getJson(ONLINE_KEYS) ?: "[]")
            (0 until a.length()).map { a.optString(it) }.toSet()
        } catch (e: org.json.JSONException) {
            emptySet()
        }
        val isolated = store.onlineProfiles()
        val legacy = store.profiles().filter { it.key in keys }
        return (isolated + legacy).distinctBy { it.key }
    }

    /** The active online server failed: switch to the next online server instead of leaving an empty screen. */
    private fun failover(failed: Profile): Boolean {
        if (store.serverType != "github") return false
        val online = onlineProfiles()
        if (online.none { it.key == failed.key }) return false
        failedOnline.add(failed.key)
        val next = online.firstOrNull { it.key !in failedOnline } ?: return false
        message.value = tr(
            "تعذّر الاتصال بالسيرفر، تم التحويل إلى: ${next.name}",
            "Server unreachable; switched to: ${next.name}",
            "Serveur injoignable ; bascule vers : ${next.name}",
        )
        activate(next, automatic = true)
        return true
    }

    fun deleteProfile(p: Profile) {
        repo.deleteProfile(p)
        profiles.value = store.profiles()
        if (active.value?.key == p.key) {
            active.value = null
            loadCategoryPrefs(null)
            sections.value = emptyMap()
            seriesState.value = null
        }
    }

    private fun displayName(uri: Uri): String {
        var name: String? = null
        try {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0)
            }
        } catch (_: Exception) {
        }
        return name?.substringBeforeLast('.') ?: "M3U"
    }

    // ---------------- content ----------------

    fun load(kind: Kind, force: Boolean = false) {
        val p = active.value ?: return
        val cur = sections.value[kind]
        if (!force && cur != null && (cur.loading || cur.loaded)) return
        if (force && kind == Kind.LIVE) epgLoadedProfiles.remove(p.key) // a manual refresh renews the guide too
        sections.update { it + (kind to Section(loading = true, items = if (force) cur?.items.orEmpty() else emptyList())) }
        viewModelScope.launch {
            try {
                val items = repo.load(p, kind, force) { percent ->
                    if (active.value?.key == p.key) sections.update { map -> map + (kind to (map[kind] ?: Section()).copy(progress = percent)) }
                }
                if (active.value?.key == p.key) {
                    store.recordInventory(p, kind, items.size)
                    sections.update { it + (kind to Section(loaded = true, items = items, progress = 100)) }
                    if (kind == Kind.LIVE) {
                        failedOnline.clear()
                        preloadEpg(p, items)
                    }
                    if (repo.takeStale()) {
                        message.value = tr(
                            "تعذّر الاتصال بالسيرفر؛ تم عرض آخر نسخة محفوظة من القائمة",
                            "Server unreachable; showing the last saved list",
                            "Serveur injoignable ; dernière liste enregistrée affichée",
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (active.value?.key == p.key) {
                    val keep = cur?.items.orEmpty()
                    if (keep.isEmpty() && kind == Kind.LIVE && failover(p)) return@launch
                    // A failed refresh must not wipe a list that is already on screen.
                    sections.update { it + (kind to Section(loaded = keep.isNotEmpty(), error = e.userMessage(ctx), items = keep)) }
                    if (keep.isNotEmpty()) message.value = e.userMessage(ctx)
                }
            }
        }
    }

    /** Forget a loaded section and reload it (served from the disk cache unless it expired). */
    fun invalidate(kind: Kind) {
        sections.update { it - kind }
        load(kind)
    }

    fun openSeries(series: Channel) {
        val p = active.value ?: return
        seriesState.value = SeriesState(series)
        viewModelScope.launch {
            try {
                val eps = repo.episodes(p, series.id) { percent ->
                    seriesState.update { it?.copy(progress = percent) }
                }
                seriesState.update { it?.copy(loading = false, episodes = eps, progress = 100) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                seriesState.update { it?.copy(loading = false, error = e.userMessage(ctx)) }
            }
        }
    }

    fun closeSeries() { seriesState.value = null }

    // ---------------- favorites / misc ----------------

    fun toggleFavorite(ch: Channel) {
        val added = store.toggleFavorite(ch)
        favorites.value = store.favorites()
        message.value = ctx.getString(if (added) R.string.fav_added else R.string.fav_removed)
    }

    fun refreshFavorites() {
        favorites.value = store.favorites()
        history.value = store.history()
    }

    fun addHistory(ch: Channel) {
        store.addHistory(ch)
        history.value = store.history()
    }

    fun setPalette(id: String) {
        store.paletteId = id
        palette.value = id
    }

    fun setUiStyle(style: String) {
        val safe = if (style in setOf("classic", "premium", "cinema", "guide")) style else "horizon"
        store.uiStyle = safe
        uiStyle.value = safe
    }

    /** Refresh all three inventories for one selected profile without touching other profiles. */
    fun refreshInventory(profile: Profile) {
        activate(profile)
        Kind.values().filter { it != Kind.LIVE }.forEach { load(it, force = true) }
        load(Kind.LIVE, force = true)
    }

    /** Re-download everything that was loaded (or at least the live list), bypassing the cache. */
    fun reload() {
        if (active.value == null) return
        val kinds = sections.value.keys.ifEmpty { setOf(Kind.LIVE) }
        // The lists stay on screen while they refresh, so a failed refresh loses nothing.
        kinds.forEach { load(it, force = true) }
    }

    private fun preloadEpg(profile: Profile, channels: List<Channel>) {
        if (!epgLoadedProfiles.add(profile.key)) return
        epgJob?.cancel()
        epgJob = viewModelScope.launch {
            fun publish(guide: Map<String, List<EpgItem>>) {
                if (active.value?.key == profile.key && guide.isNotEmpty()) {
                    downloadedEpg.value = guide
                    com.anes.tv.features.EpgGuide.set(profile.key, guide)
                }
            }
            try {
                val server = try {
                    repo.downloadEpg(profile).groupBy { it.channelId }.filterKeys { it.isNotBlank() }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    emptyMap() // Optional guide: do not interrupt connection or playback.
                }
                publish(server)

                val files = com.anes.tv.features.EpgSources.activeFiles(getApplication<Application>())
                if (files.isEmpty()) return@launch
                // An enabled guide replaces the server's one on every channel it matches.
                val all = HashMap(server)
                val linked = HashSet<String>()
                var failed = 0
                for (file in files) {
                    val pending = channels.filter { c -> (c.epgId?.takeIf { it.isNotBlank() } ?: c.id) !in linked }
                    try {
                        val now = System.currentTimeMillis() / 1000
                        val found = repo.fileEpg(file, pending).filterValues { list -> list.any { it.endSec > now } }
                        all.putAll(found)
                        linked.addAll(found.keys)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        failed++
                    }
                }
                publish(all)
                if (active.value?.key == profile.key) {
                    message.value = tr("الدليل الخارجي: رُبطت ${linked.size} قناة", "External guide: ${linked.size} channels linked", "Guide externe : ${linked.size} chaînes liées") +
                        if (failed > 0) tr("، وتعذر تحميل $failed مصدر", ", $failed source(s) failed", ", $failed source(s) en échec") else ""
                }
            } catch (e: CancellationException) {
                epgLoadedProfiles.remove(profile.key)
                throw e
            }
        }
    }

    private var epgJob: kotlinx.coroutines.Job? = null

    /** Ids of the built-in guides being downloaded now. */
    val epgDownloads = MutableStateFlow<Set<String>>(emptySet())

    fun downloadGuide(source: com.anes.tv.features.EpgSource) {
        if (source.id in epgDownloads.value) return
        epgDownloads.update { it + source.id }
        viewModelScope.launch {
            val context = getApplication<Application>()
            val file = com.anes.tv.features.EpgSources.file(context, source.id)
            val first = !file.exists()
            try {
                repo.downloadGuide(source.url, file)
                if (first) com.anes.tv.features.EpgSources.setEnabled(context, source.id, true)
                reloadGuide()
                message.value = tr("تم تحميل ", "Downloaded ", "Téléchargé : ") + source.name
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                message.value = tr("تعذر تحميل ", "Download failed: ", "Échec : ") + source.name
            } finally {
                epgDownloads.update { it - source.id }
            }
        }
    }

    fun setGuideEnabled(id: String, on: Boolean) {
        com.anes.tv.features.EpgSources.setEnabled(getApplication<Application>(), id, on)
        reloadGuide()
    }

    fun deleteGuide(id: String) {
        val context = getApplication<Application>()
        com.anes.tv.features.EpgSources.file(context, id).delete()
        setGuideEnabled(id, false)
    }

    /** Rebuilds the guide of the active server after the guide sources changed. */
    private fun reloadGuide() {
        val p = active.value ?: return
        epgJob?.cancel()
        epgLoadedProfiles.remove(p.key)
        downloadedEpg.value = emptyMap()
        epg.value = "" to emptyList()
        com.anes.tv.features.EpgGuide.set(p.key, emptyMap())
        sections.value[Kind.LIVE]?.takeIf { it.loaded }?.let { preloadEpg(p, it.items) }
    }

    fun loadEpg(ch: Channel) {
        val p = active.value
        if (p == null || ch.kind != Kind.LIVE) { epg.value = ch.favKey to emptyList(); return }
        val id = ch.epgId?.takeIf { it.isNotBlank() } ?: ch.id
        val saved = downloadedEpg.value[id].orEmpty().filter { it.endSec > System.currentTimeMillis() / 1000 }
        if (saved.isNotEmpty()) { epg.value = ch.favKey to saved; return }
        if (p.type == ProfileType.STALKER) {
            viewModelScope.launch {
                epg.value = ch.favKey to withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { com.anes.tv.features.StalkerLinks.client(p.url, p.mac).shortEpg(ch.id) }.getOrDefault(emptyList())
                }
            }
            return
        }
        if (p.type != ProfileType.XTREAM) { epg.value = ch.favKey to emptyList(); return }
        viewModelScope.launch {
            try { epg.value = ch.favKey to repo.xtream.shortEpg(p.host, p.user, p.pass, ch.id) }
            catch (e: CancellationException) { throw e }
            catch (_: Throwable) { epg.value = ch.favKey to emptyList() }
        }
    }

    fun clearCache() {
        repo.clearCache()
        message.value = ctx.getString(R.string.cache_cleared)
    }

    private fun launchBusy(block: suspend () -> Unit) {
        viewModelScope.launch {
            busy.value = true
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                message.value = e.userMessage(ctx)
            } finally {
                busy.value = false
            }
        }
    }
}
