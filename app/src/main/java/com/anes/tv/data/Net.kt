package com.anes.tv.data

import com.anes.tv.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Many IPTV servers reject unknown User-Agents, so the (configurable) VLC identity is sent by default. */
fun buildHttpClient(store: Store): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(20, TimeUnit.SECONDS)
    .readTimeout(90, TimeUnit.SECONDS)
    .retryOnConnectionFailure(true)
    .addInterceptor { chain ->
        chain.proceed(
            chain.request().newBuilder()
                .header("User-Agent", store.userAgent)
                .header("Accept", "*/*")
                .build()
        )
    }
    .build()

suspend fun OkHttpClient.fetchText(url: HttpUrl, onProgress: ((Int) -> Unit)? = null): String = withContext(Dispatchers.IO) {
    withRetry {
        newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (r.code == 401 || r.code == 403) throw UserError(R.string.err_auth)
            if (r.code == 408 || r.code == 425 || r.code == 429 || r.code in 500..504 || r.code in 520..524) {
                val wait = (r.header("Retry-After")?.trim()?.toLongOrNull() ?: 0L) * 1000L
                throw HttpStatusException(r.code, wait)
            }
            if (!r.isSuccessful) throw UserError(R.string.err_http, r.code.toString())
            val body = r.body
            val total = body?.contentLength() ?: -1L
            val text = if (body == null) "" else if (onProgress == null || total <= 0L) {
                body.string()
            } else {
                val input = body.byteStream()
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var read: Int
                var received = 0L
                while (input.read(buffer).also { read = it } != -1) {
                    out.write(buffer, 0, read)
                    received += read
                    onProgress(((received * 100L) / total).toInt().coerceIn(0, 99))
                }
                onProgress(100)
                out.toString(Charsets.UTF_8.name())
            }
            if (text.isBlank()) throw UserError(R.string.err_empty_response)
            text
        }
    }
}
