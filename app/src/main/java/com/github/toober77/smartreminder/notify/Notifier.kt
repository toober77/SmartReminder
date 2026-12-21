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

    /** 「＋ 新增提醒」常駐通知的固定 id（提醒的通知 id 是資料庫正整數，不會是 0）。 */
    const val ADD_NOTIFICATION_ID = 0
    const val CLOSE_ALL_REQUEST_CODE = -3

    /** 至少有一則進行中提醒時，才顯示「＋ 新增提醒」通知。 */
    fun shouldShowAddNotification(activeCount: Int, hidden: Boolean = false): Boolean = activeCount > 0 && !hidden

    suspend fun syncAddNotification(ctx: Context, activeCount: Int) {
        if (shouldShowAddNotification(activeCount)) showAddNotification(ctx) else cancelAddNotification(ctx)
    }

    /**
     * 「＋ 新增提醒」：獨立的常駐通知。與提醒同一個高重要性 channel（不會被歸到 Android 11+ 的靜音區），
     * 但靜默發出：不響、不震、不跳 heads-up；setLocalOnly 不推到手錶。原地更新，不影響提醒通知的重新提醒。
     * 排序：when 設為 1（最早），在同一個 channel 內會排在所有提醒通知之後（最下面）。不使用群組。
     */
    @SuppressLint("MissingPermission")
    fun showAddNotification(ctx: Context) {
        val nmc = NotificationManagerCompat.from(ctx)
        if (!nmc.areNotificationsEnabled()) return
        ensureChannel(ctx)
        val pi = addPi(ctx)
        val n = NotificationCompat.Builder(ctx, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle("＋ 新增提醒")
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setLocalOnly(true)
            .setShowWhen(false)
            .setWhen(1L)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pi)
            .setDeleteIntent(addDismissedPi(ctx))
            .addAction(0, "關閉通知", closeAllPi(ctx))
            .build()
        try {
            nmc.notify(ADD_NOTIFICATION_ID, n)
        } catch (e: SecurityException) {
            // 通知權限被撤銷
        }
    }

    /** 「關閉通知」：獨立 action 與 requestCode -3（-1 是新增、-2 是已完成清理鬧鐘）。 */
    private fun closeAllPi(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx,
        CLOSE_ALL_REQUEST_CODE,
        Intent(ctx, ActionReceiver::class.java).setAction(ActionReceiver.ACTION_CLOSE_ALL),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun cancelAddNotification(ctx: Context) {
        NotificationManagerCompat.from(ctx).cancel(ADD_NOTIFICATION_ID)
    }

    /** 開啟空白的「新增提醒」編輯頁（NotificationEditActivity：獨立 task，儲存或返回直接離開 App）。requestCode -1 不會和提醒的正整數 id 衝突。 */
    private fun addPi(ctx: Context): PendingIntent {
        val i = Intent(ctx, NotificationEditActivity::class.java)
            .setAction("com.github.toober77.smartreminder.open.new")
            .putExtra(Nav.EXTRA_ROUTE, Nav.ROUTE_EDIT)
            .putExtra(Nav.EXTRA_ID, 0L)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(ctx, -1, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun addDismissedPi(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx,
        -1,
        Intent(ctx, ActionReceiver::class.java).setAction(ActionReceiver.ACTION_ADD_DISMISSED),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
