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
            // v1.0.4：所有通知收進同一個群組；sortKey 以 "0_" 開頭，最新／剛響的排上面
            .setGroup(GROUP_KEY)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setSortKey(reminderSortKey(r.lastAlertAt ?: r.createdAt))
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

    /** 所有智慧提醒通知（提醒、「＋ 新增提醒」、群組摘要）共用的群組鍵，收成同一個可收折群組。 */
    const val GROUP_KEY = "com.github.toober77.smartreminder.GROUP_REMINDERS"

    /** 「＋ 新增提醒」常駐通知的固定 id（v1.0.5 起）。 */
    const val ADD_NOTIFICATION_ID = 900_001

    /** 群組摘要通知的固定 id（v1.0.5 起）。 */
    const val SUMMARY_NOTIFICATION_ID = 900_000

    /** 舊版殘留的固定 id：v1.0.3 的「＋ 新增提醒」= 0；v1.0.4 的「＋ 新增提醒」= Int.MAX_VALUE - 1、摘要 = Int.MAX_VALUE。 */
    val LEGACY_IDS = intArrayOf(0, Int.MAX_VALUE - 1, Int.MAX_VALUE)
    const val CLOSE_ALL_REQUEST_CODE = -3
    private const val SUMMARY_REQUEST_CODE = -4

    /** 提醒通知的 sortKey：都以 "0_" 開頭；時間越新，數字越小，排在越上面。 */
    fun reminderSortKey(time: Long): String =
        "0_" + (Long.MAX_VALUE - time.coerceIn(0L, Long.MAX_VALUE)).toString().padStart(19, '0')

    /** 「＋ 新增提醒」的 sortKey：'z' > '0'，所以一定排在所有提醒通知之後（群組最下面）。 */
    const val ADD_SORT_KEY = "z_add"

    /** 至少有一則進行中提醒、且使用者沒有按「關閉通知」時，才顯示「＋ 新增提醒」與群組摘要。 */
    fun shouldShowAddNotification(activeCount: Int, hidden: Boolean = false): Boolean = activeCount > 0 && !hidden

    /** 群組摘要與「＋ 新增提醒」使用同一個顯示條件，兩者永遠一起出現或一起消失。 */
    fun shouldShowSummary(activeCount: Int, hidden: Boolean = false): Boolean = shouldShowAddNotification(activeCount, hidden)

    fun summaryText(activeCount: Int): String = "共 $activeCount 項提醒"

    /** 目前通知列上本 App 的通知（id → StatusBarNotification）。 */
    fun activeById(ctx: Context): Map<Int, android.service.notification.StatusBarNotification> =
        try {
            ctx.getSystemService(NotificationManager::class.java).activeNotifications
                .filter { it.tag == null }
                .associateBy { it.id }
        } catch (e: Exception) {
            emptyMap()
        }

    /** 只在通知列上真的看得到舊版殘留 id 時才取消它們。 */
    fun cancelLegacyIfPresent(ctx: Context, active: Map<Int, android.service.notification.StatusBarNotification> = activeById(ctx)) {
        val nmc = NotificationManagerCompat.from(ctx)
        for (id in LEGACY_IDS) if (active.containsKey(id)) nmc.cancel(id)
    }

    /**
     * 同步「＋ 新增提醒」與群組摘要通知。
     * @param skipUpToDate true（補回通知時）：已經正確顯示的就不重貼，避免撞到系統每秒通知上限。
     * @param pace 每貼一則通知前呼叫（用來節流）。
     */
    suspend fun syncGroupNotifications(
        ctx: Context,
        activeCount: Int,
        hidden: Boolean,
        skipUpToDate: Boolean = false,
        pace: suspend () -> Unit = {},
    ) {
        val nmc = NotificationManagerCompat.from(ctx)
        val active = activeById(ctx)
        cancelLegacyIfPresent(ctx, active)
        if (!shouldShowAddNotification(activeCount, hidden)) {
            if (active.containsKey(SUMMARY_NOTIFICATION_ID)) nmc.cancel(SUMMARY_NOTIFICATION_ID)
            if (active.containsKey(ADD_NOTIFICATION_ID)) nmc.cancel(ADD_NOTIFICATION_ID)
            if (!skipUpToDate) {
                // 一般同步維持原本行為：直接取消
                nmc.cancel(SUMMARY_NOTIFICATION_ID)
                nmc.cancel(ADD_NOTIFICATION_ID)
            }
            return
        }
        // 先貼群組摘要、再貼「＋ 新增提醒」，確保這兩則不會排在一大串提醒之後被丟掉
        val summary = active[SUMMARY_NOTIFICATION_ID]
        if (!(skipUpToDate && NotificationSyncPolicy.summaryUpToDate(
                summary != null, summary?.notification?.group, summary?.notification?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString(), summaryText(activeCount),
            ))
        ) {
            pace()
            showSummary(ctx, activeCount)
        }
        val add = active[ADD_NOTIFICATION_ID]
        if (!(skipUpToDate && NotificationSyncPolicy.addUpToDate(add != null, add?.notification?.group))) {
            pace()
            showAddNotification(ctx)
        }
    }

    /**
     * 「＋ 新增提醒」：群組內最下面的一列，常駐、靜默（不響、不震、不跳 heads-up），setLocalOnly 不推到手錶。
     * 原地更新，不影響提醒通知的重新提醒。
     */
    @SuppressLint("MissingPermission")
    fun showAddNotification(ctx: Context) {
        val nmc = NotificationManagerCompat.from(ctx)
        if (!nmc.areNotificationsEnabled()) return
        ensureChannel(ctx)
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
            .setGroup(GROUP_KEY)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setSortKey(ADD_SORT_KEY)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(addPi(ctx))
            .setDeleteIntent(addDismissedPi(ctx))
            .addAction(0, "關閉通知", closeAllPi(ctx))
            .build()
        try {
            nmc.notify(ADD_NOTIFICATION_ID, n)
        } catch (e: SecurityException) {
            // 通知權限被撤銷
        }
    }

    /** 群組摘要：收折時看到的那一則「智慧提醒」。靜默、不推到手錶，點擊開啟 App 主清單。 */
    @SuppressLint("MissingPermission")
    fun showSummary(ctx: Context, activeCount: Int) {
        val nmc = NotificationManagerCompat.from(ctx)
        if (!nmc.areNotificationsEnabled()) return
        ensureChannel(ctx)
        val open = Intent(ctx, MainActivity::class.java)
            .setAction("com.github.toober77.smartreminder.open.list")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(ctx, SUMMARY_REQUEST_CODE, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle("智慧提醒")
            .setContentText(summaryText(activeCount))
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setLocalOnly(true)
            .setShowWhen(false)
            .setGroup(GROUP_KEY)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pi)
            .build()
        try {
            nmc.notify(SUMMARY_NOTIFICATION_ID, n)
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

    /** 取消「＋ 新增提醒」與群組摘要，以及通知列上看得到的舊版殘留 id。 */
    fun cancelAddNotification(ctx: Context) {
        val nmc = NotificationManagerCompat.from(ctx)
        nmc.cancel(ADD_NOTIFICATION_ID)
        nmc.cancel(SUMMARY_NOTIFICATION_ID)
        cancelLegacyIfPresent(ctx)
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
