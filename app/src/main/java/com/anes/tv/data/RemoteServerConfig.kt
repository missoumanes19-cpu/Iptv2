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

        val arr = root.optJSONArray("xtream_servers")
            ?: throw MessageError("ملف JSON لا يحتوي على xtream_servers")
        val result = ArrayList<Profile>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val name = item.optString("server_name").trim().ifBlank { "Server ${i + 1}" }
            val host = item.optString("host").trim()
            val user = item.optString("username").trim()
            val pass = item.optString("password")
            val pin = item.optString("pin").trim()
            val m3u = item.optString("m3u_url").trim()
            if (host.isNotBlank() && user.isNotBlank() && pass.isNotBlank()) {
                val normalizedHost = host.trimEnd('/')
                if (normalizedHost.toHttpUrlOrNull() != null) {
                    result += Profile(ProfileType.XTREAM, name, host = normalizedHost, user = user, pass = pass, pin = pin)
                }
            } else if (m3u.isNotBlank() && (m3u.startsWith("https://") || m3u.startsWith("http://"))) {
                result += Profile(ProfileType.M3U_URL, name, url = m3u, pin = pin)
            }
        }
        if (result.isEmpty()) throw MessageError("لم يتم العثور على سيرفرات صالحة داخل الملف")
        return Result(root.optString("server_name", "ANES TV"), root.optString("message"), result)
    }
}
