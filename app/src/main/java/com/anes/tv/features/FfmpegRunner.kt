package com.anes.tv.features

import android.content.Context
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode

/**
 * FFmpeg runtime bundled in the APK through the LGPL-only Android AAR.
 * Commands are passed as an argument array (not a shell string), so paths with spaces
 * remain safe and are not interpreted by a shell.
 */
class FfmpegRunner(@Suppress("UNUSED_PARAMETER") context: Context) {
    /** The native runtime is packaged with the app for the supported 64-bit ABIs. */
    val isAvailable: Boolean = true

    /** Blocking call: run it from Dispatchers.IO, never from the UI thread. */
    fun run(arguments: List<String>, onLine: (String) -> Unit = {}): Int {
        require(arguments.isNotEmpty()) { "أدخل أمراً صالحاً لـ FFmpeg" }
        require(arguments.none { it.contains('\u0000') }) { "وسيط غير صالح" }
        val session = FFmpegKit.executeWithArguments(arguments.toTypedArray())
        session.logs.forEach { log ->
            val message = log.message
            if (!message.isNullOrBlank()) onLine(message)
        }
        val code = session.returnCode
        return if (ReturnCode.isSuccess(code)) 0 else (code?.value ?: 1)
    }
}
