package com.anes.tv.features

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment

class DownloadService(context: Context) {
    private val app = context.applicationContext
    fun enqueue(url: String, fileName: String, title: String = fileName): Long {
        require(url.startsWith("https://") || url.startsWith("http://")) { "رابط التنزيل غير صالح" }
        val safeName = fileName.substringAfterLast('/').substringAfterLast('\\').trim()
            .replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").trimStart('.').ifEmpty { "download" }
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(title.ifBlank { safeName })
            .setDescription("ANES TV")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "ANES-TV/$safeName")
            .setAllowedOverMetered(true).setAllowedOverRoaming(false)
        val manager = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        return manager.enqueue(request)
    }
}
