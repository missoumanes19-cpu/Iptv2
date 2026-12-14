package com.anes.tv.features

import android.content.Context
import android.content.Intent
import android.net.Uri

class ExternalPlayerService(private val context: Context) {
    fun open(url: String, mimeType: String = "video/*"): Boolean {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(url), mimeType)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try { context.startActivity(Intent.createChooser(intent, "تشغيل باستخدام")); true }
        catch (ignored: Exception) { false }
    }
}
