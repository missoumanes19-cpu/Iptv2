package com.anes.tv.features

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Minimal MAG/Stalker portal handshake and channel-list client. Portal access is provider-dependent. */
class StalkerClient(portal: String, macAddress: String) {
    private val base = portal.trim().trimEnd('/')
    private val mac = macAddress.trim().uppercase()
    private val client = OkHttpClient.Builder().callTimeout(25, TimeUnit.SECONDS).build()
    private var token: String? = null

    init {
        require(base.toHttpUrlOrNull() != null) { "رابط Portal غير صالح" }
        require(Regex("^([0-9A-F]{2}:){5}[0-9A-F]{2}$").matches(mac)) { "عنوان MAC غير صالح" }
    }

    fun handshake(): String {
        val obj = call("/portal.php", mapOf("type" to "stb", "action" to "handshake", "token" to "", "JsHttpRequest" to "1-xml"))
        val value = obj.optJSONObject("js")?.optJSONObject("data")?.optString("token").orEmpty()
        check(value.isNotBlank()) { "لم يقبل Portal عملية المصافحة" }
        token = value
        return value
    }

    fun loadChannels(): List<JSONObject> {
        if (token.isNullOrBlank()) handshake()
        val obj = call("/portal.php", mapOf("type" to "itv", "action" to "get_all_channels", "JsHttpRequest" to "1-xml"))
        val data = obj.optJSONObject("js")?.optJSONArray("data") ?: return emptyList()
        return (0 until data.length()).mapNotNull { data.optJSONObject(it) }
    }

    private fun call(path: String, params: Map<String, String>): JSONObject {
        val url = (base + path).toHttpUrlOrNull() ?: error("Portal URL invalid")
        val full = url.newBuilder().apply { params.forEach { (k, v) -> addQueryParameter(k, v) } }.build()
        val request = Request.Builder().url(full).header("User-Agent", "Mozilla/5.0 (QtEmbedded; U; Linux; C)")
            .header("Cookie", "mac=$mac; stb_lang=en; timezone=GMT")
            .header("Authorization", "Bearer ${token.orEmpty()}").build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "Portal HTTP ${response.code}" }
            return JSONObject(response.body?.string().orEmpty())
        }
    }
}
