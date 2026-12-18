package com.anes.tv.matches

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.anes.tv.R
import com.anes.tv.data.Store
import com.anes.tv.i18n.tr

private const val PREFS = "match_alarms"
private const val CHANNEL_ID = "match_reminders"
private const val EXTRA_ID = "match_id"
private const val EXTRA_TITLE = "match_title"
private const val EXTRA_LEAGUE = "match_league"

/**
 * Reminder bell: one AlarmManager alarm per match, 15 minutes before kick-off.
 * Alarms are lost on reboot; the schedule is rebuilt the next time the screen opens.
 */
object MatchAlarms {

    fun isSet(ctx: Context, m: SimpleMatch): Boolean = prefs(ctx).getBoolean(m.id, false)

    /** @return true when the reminder was set; false when it is too late (the match is about to start or started). */
    fun schedule(ctx: Context, m: SimpleMatch): Boolean {
        val triggerAt = m.startTimeMs - REMINDER_LEAD_MS
        if (triggerAt <= System.currentTimeMillis()) return false

        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = pendingIntent(ctx, m)
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
            // No exact-alarm permission: still fires, possibly a little later.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
        prefs(ctx).edit().putBoolean(m.id, true).apply()
        return true
    }

    fun cancel(ctx: Context, m: SimpleMatch) {
        ctx.getSystemService(AlarmManager::class.java).cancel(pendingIntent(ctx, m))
        prefs(ctx).edit().remove(m.id).apply()
    }

    private fun pendingIntent(ctx: Context, m: SimpleMatch): PendingIntent {
        val intent = Intent(ctx, MatchAlarmReceiver::class.java)
            .putExtra(EXTRA_ID, m.id)
            .putExtra(EXTRA_TITLE, "${m.homeTeam} × ${m.awayTeam}")
            .putExtra(EXTRA_LEAGUE, m.league)
        return PendingIntent.getBroadcast(
            ctx,
            m.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** Shows the reminder notification. Must be declared in AndroidManifest.xml. */
class MatchAlarmReceiver : BroadcastReceiver() {

    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_ID).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val league = intent.getStringExtra(EXTRA_LEAGUE).orEmpty()
        val lang = Store(context).language

        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(id).apply()
        ensureChannel(context)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(
                tr(
                    lang,
                    "تبدأ بعد 15 دقيقة • $league",
                    "Commence dans 15 min • $league",
                    "Starts in 15 min • $league",
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(id.hashCode(), notification)
        } catch (_: SecurityException) {
            // Notification permission was revoked: nothing to show.
        }
    }

    private fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Match reminders", NotificationManager.IMPORTANCE_HIGH)
            )
        }
    }
}
