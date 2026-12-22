package com.anes.tv.features

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.anes.tv.MainActivity
import com.anes.tv.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Keeps the app process alive while the in-app resumable download queue is active. */
class DownloadForegroundService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var manager: NotificationManager

    override fun onCreate() {
        super.onCreate()
        manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "تنزيلات ANES TV", NotificationManager.IMPORTANCE_LOW).apply {
                description = "تقدم تنزيل الأفلام والمسلسلات في الخلفية"
                setShowBadge(false)
            })
        }
        startForeground(NOTIFICATION_ID, buildNotification("جارٍ تجهيز التنزيلات…", 0, false))
        scope.launch {
            DownloadQueue.items.collect { items ->
                val active = items.filter { it.status == "downloading" || it.status == "queued" }
                val item = active.firstOrNull()
                if (item == null) {
                    stopSelf()
                } else {
                    val percent = (item.progress * 100).toInt()
                    val detail = if (item.total > 0) "${item.name} • $percent%" else "${item.name} • جارٍ التنزيل"
                    manager.notify(NOTIFICATION_ID, buildNotification(detail, percent, item.total > 0))
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    private fun buildNotification(text: String, progress: Int, determinate: Boolean): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0))
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("ANES TV — التنزيلات")
            .setContentText(text)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(100, progress, !determinate)
            .build()
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL = "anes_downloads"
        const val NOTIFICATION_ID = 7210
    }
}
