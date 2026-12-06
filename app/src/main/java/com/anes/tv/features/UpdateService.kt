package com.anes.tv.features

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ReleaseInfo(val tag: String, val title: String, val notes: String, val downloadUrl: String)

class UpdateService(private val owner: String = "missoumanes19-cpu", private val repo: String = "Iptv2") {
    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
    fun latest(): ReleaseInfo? {
        val request = Request.Builder().url("https://api.github.com/repos/$owner/$repo/releases/latest")
            .header("Accept", "application/vnd.github+json").header("User-Agent", "ANES-TV-Android").build()
        client.newCall(request).execute().use { response ->
            if (response.code == 404) return null
            check(response.isSuccessful) { "تعذر فحص التحديث (${response.code})" }
            val obj = JSONObject(response.body?.string().orEmpty())
            val assets = obj.optJSONArray("assets")
            var apk = ""
            if (assets != null) for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                if (a.optString("name").endsWith(".apk", true)) { apk = a.optString("browser_download_url"); break }
            }
            return ReleaseInfo(obj.optString("tag_name"), obj.optString("name"), obj.optString("body"), apk.ifBlank { obj.optString("html_url") })
        }
    }
}
