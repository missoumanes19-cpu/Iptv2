package com.anes.tv

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
import com.anes.tv.data.normalizeHost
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
)

data class SeriesState(
    val series: Channel,
    val loading: Boolean = true,
    val error: String? = null,
    val episodes: List<Channel> = emptyList(),
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val repo = Repository(app, Store(app))
    private val store get() = repo.store
    private val ctx get() = getApplication<Application>()

    val profiles = MutableStateFlow(store.profiles())

    /** A server waiting for its PIN; the dialog in AnesApp reads it. */
    val pinRequest = MutableStateFlow<PinRequest?>(null)
    /** PINs entered this session (server key -> PIN); a PIN changed in the JSON is asked again. */
    private val unlocked = HashMap<String, String>()

    class PinRequest(val profile: Profile, val onDone: () -> Unit)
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
    val searchQuery = MutableStateFlow("")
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
        profiles.value.firstOrNull { it.key == key }?.let { requestActivate(it) }
    }

    fun clearMessage() { message.value = null }

    /** Clears the active source. Saved servers stay in the list. */
    fun disconnect() {
        active.value = null
        store.activeKey = null
        sections.value = emptyMap()
        seriesState.value = null
    }

    // ---------------- servers ----------------

    fun activate(p: Profile) {
        active.value = p
        store.activeKey = p.key
        sections.value = emptyMap()
        seriesState.value = null
        load(Kind.LIVE)
    }

    /** Opens a server now, or asks for its PIN first when the JSON gives it one and it is not unlocked yet. */
    fun requestActivate(p: Profile, onDone: () -> Unit = {}) {
        if (p.pin.isBlank() || unlocked[p.key] == p.pin) {
            activate(p)
            onDone()
        } else {
            pinRequest.value = PinRequest(p, onDone)
        }
    }

    /** True when the PIN is right; the server then opens for this session. */
    fun submitPin(input: String): Boolean {
        val req = pinRequest.value ?: return true
        if (input.trim() != req.profile.pin) return false
        unlocked[req.profile.key] = req.profile.pin
        pinRequest.value = null
        activate(req.profile)
        req.onDone()
        return true
    }

    fun cancelPin() {
        pinRequest.value = null
    }

    private fun saveAndActivate(p: Profile) {
        store.saveProfile(p)
        profiles.value = store.profiles()
        activate(p)
    }

    fun addXtream(name: String, host: String, user: String, pass: String, onSuccess: () -> Unit) = launchBusy {
        repo.store.serverType = "custom"
        val h = normalizeHost(host)
        val u = user.trim()
        if (u.isEmpty()) throw UserError(R.string.err_user_empty)
        repo.verifyXtream(h, u, pass)
        val label = name.trim().ifEmpty { h.removePrefix("http://").removePrefix("https://") }
        saveAndActivate(Profile(ProfileType.XTREAM, label, host = h, user = u, pass = pass))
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
            com.anes.tv.features.StalkerClient(portal, address).handshake()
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
        val json = repo.client.fetchText(httpUrl)
        val parsed = RemoteServerConfig.parse(json, source)
        // Servers removed or changed in the JSON leave the list; manual servers are never touched.
        val wanted = parsed.profiles.map { it.key }.toSet()
        val previous = store.remoteKeys(source)
        store.profiles().filter { it.key in previous && it.key !in wanted }.forEach { deleteProfile(it) }
        parsed.profiles.forEach { store.saveProfile(it) }
        store.setRemoteKeys(source, wanted)
        profiles.value = store.profiles()
        if (active.value == null) {
            val first = parsed.profiles.firstOrNull()
            if (first != null) requestActivate(first)
        }
        message.value = "تم تحميل ${parsed.profiles.size} سيرفر من ${parsed.serverName}"
        onSuccess()
    }

    fun deleteProfile(p: Profile) {
        repo.deleteProfile(p)
        profiles.value = store.profiles()
        if (active.value?.key == p.key) {
            active.value = null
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
        } catch (ignored: Exception) {
        }
        return name?.substringBeforeLast('.') ?: "M3U"
    }

    // ---------------- content ----------------

    fun load(kind: Kind, force: Boolean = false) {
        val p = active.value ?: return
        val cur = sections.value[kind]
        if (!force && cur != null && (cur.loading || cur.loaded)) return
        sections.update { it + (kind to Section(loading = true, items = if (force) cur?.items.orEmpty() else emptyList())) }
        viewModelScope.launch {
            try {
                val items = repo.load(p, kind, force)
                if (active.value?.key == p.key) {
                    sections.update { it + (kind to Section(loaded = true, items = items)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (active.value?.key == p.key) {
                    sections.update { it + (kind to Section(error = e.userMessage(ctx))) }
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
                val eps = repo.episodes(p, series.id)
                seriesState.update { it?.copy(loading = false, episodes = eps) }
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

    /** Re-download everything that was loaded (or at least the live list), bypassing the cache. */
    fun reload() {
        if (active.value == null) return
        val kinds = sections.value.keys.ifEmpty { setOf(Kind.LIVE) }
        sections.value = emptyMap()
        kinds.forEach { load(it, force = true) }
    }

    fun loadEpg(ch: Channel) {
        val p = active.value
        if (p == null || p.type != ProfileType.XTREAM || ch.kind != Kind.LIVE) {
            epg.value = ch.favKey to emptyList()
            return
        }
        viewModelScope.launch {
            try {
                epg.value = ch.favKey to repo.xtream.shortEpg(p.host, p.user, p.pass, ch.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                epg.value = ch.favKey to emptyList()
            }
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
