package com.anes.tv.features

import android.content.Context
import com.anes.tv.data.Store
import com.anes.tv.data.buildHttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * The "CC AI" button of a movie: downloads its subtitle and translates the whole file before playback.
 * Runs in an app-wide scope, so it keeps going when the user leaves the list, and the player picks up the
 * translated lines from the shared [TranslationCache] when the movie starts.
 */
object CcAi {
    const val DONE = 100
    const val FAILED = -1

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val _state = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** Running titles -> percent 0..99, finished -> [DONE], failed -> [FAILED]. */
    val state: StateFlow<Map<String, Int>> = _state

    fun key(rawTitle: String, lang: String): String = SmartSubtitles.cleanTitle(rawTitle).lowercase() + "|" + lang

    private fun set(key: String, value: Int) { _state.value = _state.value + (key to value) }
    private fun clear(key: String) { _state.value = _state.value - key }

    /** True when the title was translated completely in an earlier session. */
    fun isDone(context: Context, rawTitle: String, lang: String): Boolean =
        runCatching { SmartSubtitles.ccMarker(context, rawTitle, lang)?.takeIf { it.exists() }?.readText() == "done" }
            .getOrDefault(false)

    /** True when the user asked CC AI for this title, so the player should use its translation. */
    fun requested(context: Context, rawTitle: String, lang: String): Boolean =
        runCatching { SmartSubtitles.ccMarker(context, rawTitle, lang)?.exists() == true }.getOrDefault(false)

    fun start(context: Context, rawTitle: String) {
        val app = context.applicationContext
        val store = Store(app)
        val lang = store.translateLang
        val key = key(rawTitle, lang)
        if (jobs[key]?.isActive == true) return
        val marker = SmartSubtitles.ccMarker(app, rawTitle, lang) ?: return
        set(key, 0)
        jobs[key] = scope.launch {
            try {
                if (marker.readTextOrNull() != "done") marker.writeText("run")
                val file = SmartSubtitles.fetchSource(app, buildHttpClient(store), store, rawTitle)
                val cues = file?.let { SrtCues.parse(it.readText()) }.orEmpty()
                if (cues.isEmpty()) {
                    set(key, FAILED)
                    return@launch
                }
                if (lang == "en") {
                    marker.writeText("done")
                    set(key, DONE)
                    return@launch
                }
                val engine = ProgressiveTranslator(cues, TranslationCache.of(app, lang), SubtitleTranslator(store.translateEmail), lang)
                val complete = engine.translateAll { set(key, (it * 100).toInt().coerceAtMost(99)) }
                engine.close()
                if (complete) {
                    marker.writeText("done")
                    set(key, DONE)
                } else set(key, FAILED)
            } catch (e: CancellationException) {
                clear(key)
                throw e
            } catch (_: Exception) {
                set(key, FAILED)
            } finally {
                jobs.remove(key)
            }
        }
    }

    /** Stops the translation. Lines already translated stay saved. */
    fun cancel(context: Context, rawTitle: String) {
        val key = key(rawTitle, Store(context.applicationContext).translateLang)
        jobs[key]?.cancel()
    }

    private fun java.io.File.readTextOrNull(): String? = runCatching { if (exists()) readText() else null }.getOrNull()
}
