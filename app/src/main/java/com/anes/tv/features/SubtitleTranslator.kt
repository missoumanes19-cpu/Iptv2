package com.anes.tv.features

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class SubtitleTranslator(
    private val email: String = "",
    timeout: Long = 15L,
    private val client: OkHttpClient = OkHttpClient.Builder().callTimeout(timeout, TimeUnit.SECONDS).build()
) {
    companion object {
        private val tags = Regex("""<[^>]*>|\{[^}]*\}""")
        private val whitespace = Regex("""\s+""")
        fun clean(raw: String) = raw.replace(tags, "").replace(whitespace, " ").trim()
    }

    private fun request(text: String, source: String, target: String, google: Boolean): Call {
        require(text.isNotBlank() && text.length <= 4500)
        val url = if (google) {
            "https://translate.googleapis.com/translate_a/single".toHttpUrl().newBuilder()
                .addQueryParameter("client", "gtx").addQueryParameter("sl", "auto")
                .addQueryParameter("tl", target).addQueryParameter("dt", "t")
        } else {
            require(text.toByteArray().size <= 500)
            val from = if (source == "auto") "Autodetect" else source
            "https://api.mymemory.translated.net/get".toHttpUrl().newBuilder()
                .addQueryParameter("langpair", "$from|$target")
                .apply { if (email.isNotBlank()) addQueryParameter("de", email) }
        }
        return client.newCall(Request.Builder().url(url.addQueryParameter("q", text).build())
            .header("User-Agent", "ANES-TV/2").build())
    }

    private fun parse(response: Response, google: Boolean): String = response.use {
        check(it.isSuccessful) { "HTTP ${it.code}" }
        val body = it.body?.string().orEmpty()
        val value = if (google) {
            val parts = JSONArray(body).getJSONArray(0)
            buildString {
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONArray(i) ?: continue
                    if (!part.isNull(0)) append(part.getString(0))
                }
            }
        } else {
            val obj = JSONObject(body)
            check(obj.optInt("responseStatus", 0) == 200)
            val data = obj.getJSONObject("responseData")
            check(!data.isNull("translatedText"))
            data.getString("translatedText").also { result ->
                check(!result.startsWith("MYMEMORY WARNING", ignoreCase = true))
            }
        }
        value.trim().also { result -> check(result.isNotEmpty()) }
    }

    private suspend fun await(call: Call, google: Boolean): String = suspendCancellableCoroutine { pending ->
        pending.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = pending.resumeWith(Result.failure(e))
            override fun onResponse(call: Call, response: Response) {
                pending.resumeWith(runCatching { parse(response, google) })
            }
        })
    }

    suspend fun translateLive(text: String, source: String, target: String): String {
        val line = clean(text)
        return try {
            await(request(line, source, target, true), true)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            await(request(line, source, target, false), false)
        }
    }

    fun translate(text: String, source: String, target: String): String = try {
        parse(request(text, source, target, true).execute(), true)
    } catch (_: Exception) {
        parse(request(text, source, target, false).execute(), false)
    }

    fun batch(lines: List<String>, target: String): List<String> {
        val input = lines.map(::clean)
        require(input.none { it.isEmpty() })
        val result = parse(request(input.joinToString("\n"), "auto", target, true).execute(), true)
            .lines().map { it.trim() }
        check(result.size == lines.size && result.none { it.isBlank() })
        return result
    }

    fun translateSrtBlocks(srt: String, source: String, target: String): String =
        srt.replace("\r\n", "\n").trim().split(Regex("""\n\s*\n""")).joinToString("\n\n") { block ->
            val lines = block.lines()
            val i = lines.indexOfFirst { it.contains("-->") } + 1
            if (i == 0 || i >= lines.size) block else
                lines.take(i).joinToString("\n") + "\n" + translate(clean(lines.drop(i).joinToString(" ")), source, target)
        } + "\n"
}
