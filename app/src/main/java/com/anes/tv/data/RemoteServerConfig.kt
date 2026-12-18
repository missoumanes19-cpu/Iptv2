package com.anes.tv.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject

/** Loads an Xtream/M3U server list from a JSON config document. */
object RemoteServerConfig {
    // Built-in endpoint: deliberately not displayed in the app's UI.
    const val BUILT_IN_CONFIG_URL = "https://raw.githubusercontent.com/missoumanes19-cpu/Live/refs/heads/main/xtream_config.json"

    data class Result(
        val serverName: String,
        val message: String,
        val profiles: List<Profile>,
    )

    fun parse(jsonText: String, origin: String): Result {
        val root = JSONObject(jsonText.trim().removePrefix("\uFEFF"))
        val status = root.optString("status", "active")
        if (!status.equals("active", ignoreCase = true)) {
            throw MessageError(root.optString("message").ifBlank { "الخدمة غير مفعلة حالياً" })
        }
        if (root.optBoolean("maintenance", false)) {
            throw MessageError(root.optString("message").ifBlank { "السيرفر تحت الصيانة حالياً" })
        }

        val xtream = root.optJSONArray("xtream_servers")
        val m3uList = root.optJSONArray("m3u_servers")
        val stalkerList = root.optJSONArray("stalker_servers") ?: root.optJSONArray("stalker_portals")
        if (xtream == null && m3uList == null && stalkerList == null) {
            throw MessageError("ملف JSON لا يحتوي على xtream_servers")
        }
        val result = ArrayList<Profile>()
        fun isHttp(v: String) = v.startsWith("https://", true) || v.startsWith("http://", true)

        for (i in 0 until (xtream?.length() ?: 0)) {
            val item = xtream?.optJSONObject(i) ?: continue
            val name = item.optString("server_name").trim().ifBlank { "Server ${i + 1}" }
            val host = item.optString("host").trim()
            val user = item.optString("username").trim()
            val pass = item.optString("password")
            val m3u = item.optString("m3u_url").trim()
            if (host.isNotBlank() && user.isNotBlank() && pass.isNotBlank()) {
                // Tolerate "host:port", a trailing /c/ or a pasted player_api.php link.
                val cleaned = runCatching { XtreamLink.parse(host).host }.getOrNull()
                if (cleaned != null && cleaned.toHttpUrlOrNull() != null) {
                    result += Profile(ProfileType.XTREAM, name, host = cleaned, user = user, pass = pass)
                }
            } else if (m3u.isNotBlank() && isHttp(m3u)) {
                result += Profile(ProfileType.M3U_URL, name, url = normalizeM3uUrl(m3u))
            }
        }
        for (i in 0 until (m3uList?.length() ?: 0)) {
            val item = m3uList?.optJSONObject(i) ?: continue
            val url = item.optString("m3u_url").ifBlank { item.optString("url") }.trim()
            if (isHttp(url)) {
                result += Profile(ProfileType.M3U_URL, item.optString("server_name").trim().ifBlank { "M3U ${i + 1}" }, url = normalizeM3uUrl(url))
            }
        }
        for (i in 0 until (stalkerList?.length() ?: 0)) {
            val item = stalkerList?.optJSONObject(i) ?: continue
            val portal = item.optString("portal").ifBlank { item.optString("portal_url") }.ifBlank { item.optString("url") }.trim()
            val mac = item.optString("mac").trim().uppercase()
            if (portal.toHttpUrlOrNull() != null && Regex("^([0-9A-F]{2}:){5}[0-9A-F]{2}$").matches(mac)) {
                result += Profile(ProfileType.STALKER, item.optString("server_name").trim().ifBlank { "Stalker ${i + 1}" },
                    url = portal.trimEnd('/'), mac = mac)
            }
        }
        if (result.isEmpty()) throw MessageError("لم يتم العثور على سيرفرات صالحة داخل الملف")
        return Result(root.optString("server_name", "ANES TV"), root.optString("message"), result)
    }
}
