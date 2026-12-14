package com.anes.tv.features

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Keeps the report of the last crash on disk, so it can be read and sent after the app restarts. */
object CrashLog {
    private const val FILE_NAME = "last_crash.txt"

    /** Writes a report on any uncaught crash, then lets the normal crash handling run (the app still closes). */
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull()
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val report = buildString {
                    append("time: ").append(stamp).append('\n')
                    append("app: ").append(version ?: "?").append('\n')
                    append("device: ").append(android.os.Build.MANUFACTURER).append(' ').append(android.os.Build.MODEL)
                    append(", Android ").append(android.os.Build.VERSION.RELEASE).append('\n')
                    append("thread: ").append(thread.name).append("\n\n")
                    append(error.stackTraceToString())
                }
                File(app.filesDir, FILE_NAME).writeText(report.take(60_000))
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun read(context: Context): String? = runCatching {
        File(context.applicationContext.filesDir, FILE_NAME).takeIf { it.exists() }?.readText()
    }.getOrNull()

    fun clear(context: Context) {
        runCatching { File(context.applicationContext.filesDir, FILE_NAME).delete() }
    }
}
