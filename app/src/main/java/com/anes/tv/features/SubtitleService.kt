package com.anes.tv.features

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/** Downloads a subtitle from a direct URL. Search providers requiring API keys are intentionally separate. */
class SubtitleService {
    private val client = OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build()

    fun download(url: String, target: File): File {
        require(url.startsWith("https://") || url.startsWith("http://")) { "رابط الترجمة غير صالح" }
        val request = Request.Builder().url(url).header("User-Agent", "ANES-TV/2").build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "فشل تحميل الترجمة (${response.code})" }
            val bytes = response.body?.bytes() ?: error("ملف الترجمة فارغ")
            require(bytes.size <= 8 * 1024 * 1024) { "حجم ملف الترجمة كبير جداً" }
            target.parentFile?.mkdirs()
            target.writeBytes(bytes)
        }
        return target
    }

    fun normalizeSrt(text: String): String = text.replace("\r\n", "\n").replace('\r', '\n').trim() + "\n"
}
