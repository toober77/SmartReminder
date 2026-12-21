package com.github.toober77.smartreminder.notify

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.github.toober77.smartreminder.MainActivity
import com.github.toober77.smartreminder.Nav
import com.github.toober77.smartreminder.NotificationEditActivity
import com.github.toober77.smartreminder.R
import com.github.toober77.smartreminder.alarm.ActionReceiver
import com.github.toober77.smartreminder.data.Reminder
import com.github.toober77.smartreminder.schedule.ScheduleText
import java.time.ZoneId

object Notifier {
    const val CHANNEL_ALERT = "reminder_alert"
    private val VIBRATION = longArrayOf(0, 500, 250, 500)

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ALERT) != null) return
        val ch = NotificationChannel(CHANNEL_ALERT, "提醒通知", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "智慧提醒的常駐通知；每次重新提醒都會響鈴並震動（配對的手錶也會跟著震）。"
            enableVibration(true)
            vibrationPattern = VIBRATION
            enableLights(true)
            setShowBadge(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(
                Settings.System.DEFAULT_NOTIFICATION_URI,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
        }
        nm.createNotificationChannel(ch)
    }

    fun channelEnabled(ctx: Context): Boolean {
        val ch = ctx.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL_ALERT)
        return ch == null || ch.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun activityPi(ctx: Context, id: Long, route: String): PendingIntent {
        val i = Intent(ctx, NotificationEditActivity::class.java)
            .setAction("com.github.toober77.smartreminder.open.$route")
            .putExtra(Nav.EXTRA_ROUTE, route)
            .putExtra(Nav.EXTRA_ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(ctx, id.toInt(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun broadcastPi(ctx: Context, id: Long, action: String): PendingIntent = PendingIntent.getBroadcast(
        ctx,
        id.toInt(),
        Intent(ctx, ActionReceiver::class.java).setAction(action).putExtra(Nav.EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * @param alert true：先取消再重新發出，讓手機與同步通知的手錶重新響鈴/震動（不使用 setOnlyAlertOnce）。
     *              false：原地安靜更新（例如改內容）。
     */
    @SuppressLint("MissingPermission")
    fun show(ctx: Context, r: Reminder, alert: Boolean) {
        val nmc = NotificationManagerCompat.from(ctx)
        if (!nmc.areNotificationsEnabled()) return
        ensureChannel(ctx)
        val id = r.id.toInt()
        val title = r.title.ifBlank { "提醒" }
        val b = NotificationCompat.Builder(ctx, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(false)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setVibrate(VIBRATION)
            .setDefaults(NotificationCompat.DEFAULT_SOUND)
            .setShowWhen(true)
            .setWhen(r.lastAlertAt ?: r.createdAt)
            .setContentIntent(activityPi(ctx, r.id, Nav.ROUTE_EDIT))
            .setDeleteIntent(broadcastPi(ctx, r.id, ActionReceiver.ACTION_DISMISSED))
            .addAction(0, "完成", broadcastPi(ctx, r.id, ActionReceiver.ACTION_DONE))
            .setSilent(!alert)
        if (r.note.isNotBlank()) {
            b.setContentText(r.note)
            b.setStyle(NotificationCompat.BigTextStyle().bigText(r.note))
        }
        r.nextTriggerAt?.let { b.setSubText("下次 " + ScheduleText.short(it, ZoneId.systemDefault())) }
        try {
            if (alert) nmc.cancel(id)
            nmc.notify(id, b.build())
        } catch (e: SecurityException) {
            // 通知權限被撤銷
        }
    }

    fun cancel(ctx: Context, id: Long) {
        NotificationManagerCompat.from(ctx).cancel(id.toInt())
    }

    /**
     * v1.0.3～v1.0.5 用過的固定通知 id：「＋ 新增提醒」（0、Int.MAX_VALUE - 1、900001）與群組摘要（Int.MAX_VALUE、900000）。
     * 提醒的通知 id 是資料庫自動遞增的正整數，正常不會用到這些值。
     */
    val LEGACY_NOTIFICATION_IDS = intArrayOf(0, 900_000, 900_001, Int.MAX_VALUE - 1, Int.MAX_VALUE)

    /** 清掉舊版可能殘留在通知列的通知：只在 activeNotifications 裡真的看得到時才取消。 */
    fun cancelLegacyNotifications(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val active = try {
            nm.activeNotifications.filter { it.tag == null }.map { it.id }.toSet()
        } catch (e: Exception) {
            return
        }
        for (id in LEGACY_NOTIFICATION_IDS) if (id in active) nm.cancel(id)
    }
}
