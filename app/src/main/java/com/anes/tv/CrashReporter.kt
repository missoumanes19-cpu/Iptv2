package com.anes.tv

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Keeps the last crash or freeze on this device, so the next start shows it on screen
 * (a photo of it can be sent). Nothing is sent anywhere.
 */
object CrashReporter {
    private const val FILE = "last_crash.txt"
    private const val FREEZE_MS = 6000L

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching { save(app, "CRASH in thread ${thread.name}", e.stackTraceToString()) }
            previous?.uncaughtException(thread, e)
        }
        watchForFreezes(app, Thread.currentThread())
    }

    /** The report waiting from the last run, or null. */
    fun pending(context: Context): String? =
        File(context.filesDir, FILE).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }

    fun clear(context: Context) {
        File(context.filesDir, FILE).delete()
    }

    private fun save(context: Context, title: String, body: String) {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        File(context.filesDir, FILE).writeText("$stamp  $title\n" + body.take(8000) + "\n")
    }

    /** A freeze: the main thread stops answering for several seconds; its stack is saved once per freeze. */
    private fun watchForFreezes(context: Context, mainThread: Thread) {
        val main = Handler(Looper.getMainLooper())
        val posted = AtomicLong(0)
        val answered = AtomicLong(0)
        val watcher = Thread {
            var pendingSince = 0L
            var reported = false
            while (true) {
                try {
                    Thread.sleep(500)
                } catch (_: InterruptedException) {
                    return@Thread
                }
                val now = System.currentTimeMillis()
                if (posted.get() == answered.get()) {
                    // The main thread answered the last ping: send a new one.
                    pendingSince = 0L
                    reported = false
                    posted.incrementAndGet()
                    main.post { answered.incrementAndGet() }
                } else {
                    if (pendingSince == 0L) pendingSince = now
                    if (!reported && now - pendingSince > FREEZE_MS) {
                        reported = true
                        val stack = mainThread.stackTrace.joinToString("\n") { "  at $it" }
                        runCatching {
                            save(context, "FREEZE: the screen did not respond for ${(now - pendingSince) / 1000}s", stack)
                        }
                    }
                }
            }
        }
        watcher.isDaemon = true
        watcher.name = "freeze-watch"
        watcher.start()
    }
}
