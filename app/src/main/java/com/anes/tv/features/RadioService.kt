package com.anes.tv.features

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.TimeUnit

data class RadioStation(val name: String, val country: String, val language: String, val url: String, val homepage: String)

/** Uses the public Radio Browser directory API; no account or API key required. */
class RadioService {
    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()

    fun search(query: String, limit: Int = 30): List<RadioStation> {
        require(query.isNotBlank()) { "اكتب اسم محطة أو بلد" }
        val url = "https://de1.api.radio-browser.info/json/stations/search".toHttpUrl().newBuilder()
            .addQueryParameter("name", query.trim()).addQueryParameter("limit", limit.coerceIn(1, 100).toString())
            .addQueryParameter("hidebroken", "true").build()
        val request = Request.Builder().url(url).header("User-Agent", "ANES-TV/2 Android").build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "تعذر الاتصال بدليل الراديو (${response.code})" }
            val arr = JSONArray(response.body?.string().orEmpty())
            return (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val stream = o.optString("url_resolved").ifBlank { o.optString("url") }
                if (stream.isBlank()) null else RadioStation(o.optString("name"), o.optString("country"), o.optString("language"), stream, o.optString("homepage"))
            }
        }
    }
}
