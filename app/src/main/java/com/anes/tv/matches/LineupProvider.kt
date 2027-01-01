package com.anes.tv.matches

import android.content.Context
import com.anes.tv.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/** Wires the real network, the saved keys and the source order together. One instance per process. */
object LineupProvider {
    @Volatile private var instance: LineupService? = null
    @Volatile private var espn: EspnSource? = null

    suspend fun expected(context: Context, q: MatchQuery): SideLineups? {
        get(context) // creates the sources
        return try {
            espn?.expected(q)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun get(context: Context): LineupService = instance ?: synchronized(this) {
        instance ?: create(context.applicationContext).also { instance = it }
    }

    private fun create(app: Context): LineupService {
        val store = Store(app)
        // Redirects are off so that an API key header can never follow one to another host.
        val client = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()
        val http = LineupHttp { url, headers ->
            withContext(Dispatchers.IO) {
                val request = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0 ANES-TV")
                headers.forEach { (name, value) -> request.header(name, value) }
                client.newCall(request.build()).execute().use { response ->
                    if (!response.isSuccessful) throw SourceHttpException(response.code)
                    response.body?.string().orEmpty()
                }
            }
        }
        val repo = MatchRepository(app, store)
        val feed = FeedSource {
            withContext(Dispatchers.IO) {
                // A failed refresh falls back to the copy on the device.
                val current = try {
                    repo.refresh()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    repo.cached()
                }
                val all = current + repo.lineupArchive()
                if (all.isEmpty()) throw java.io.IOException("feed unavailable")
                all
            }
        }
        return LineupService(
            listOf(
                ApiFootballSource({ store.apiFootballKey }, http),
                EspnSource(http).also { espn = it },
                SportApiSource({ store.sportApiKey }, http),
                FootballDataSource({ store.footballDataKey }, http),
                feed,
            ),
            File(app.filesDir, "lineups_verified.json"),
        )
    }
}
