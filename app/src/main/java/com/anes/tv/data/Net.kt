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
    .readTimeout(60, TimeUnit.SECONDS)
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

suspend fun OkHttpClient.fetchText(url: HttpUrl): String = withContext(Dispatchers.IO) {
    withRetry {
        newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (r.code == 401 || r.code == 403) throw UserError(R.string.err_auth)
            if (!r.isSuccessful) throw UserError(R.string.err_http, r.code.toString())
            val text = r.body?.string().orEmpty()
            if (text.isBlank()) throw UserError(R.string.err_empty_response)
            text
        }
    }
}
