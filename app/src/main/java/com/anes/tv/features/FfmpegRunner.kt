package com.anes.tv.features

import android.content.Context
import java.io.File

/**
 * FFmpeg integration point. The app does not ship an unlicensed or placeholder binary.
 * Place a legally distributable Android FFmpeg executable in filesDir/ffmpeg/ffmpeg and
 * grant execute permission before invoking run().
 */
class FfmpegRunner(context: Context) {
    private val executable = File(context.applicationContext.filesDir, "ffmpeg/ffmpeg")
    val isAvailable: Boolean get() = executable.isFile && executable.canExecute()

    fun run(arguments: List<String>, onLine: (String) -> Unit = {}): Int {
        check(isAvailable) { "محرك FFmpeg غير مثبت. أضف نسخة Android مرخصة إلى مجلد ffmpeg." }
        require(arguments.none { it.contains('\u0000') }) { "وسيط غير صالح" }
        val process = ProcessBuilder(listOf(executable.absolutePath) + arguments)
            .redirectErrorStream(true).start()
        process.inputStream.bufferedReader().useLines { lines -> lines.forEach(onLine) }
        return process.waitFor()
    }
}
