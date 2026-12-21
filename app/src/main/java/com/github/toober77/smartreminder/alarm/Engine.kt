package com.github.toober77.smartreminder.alarm

import android.content.Context
import com.github.toober77.smartreminder.notify.NotificationSyncPolicy
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.github.toober77.smartreminder.data.AppDatabase
import com.github.toober77.smartreminder.data.Reminder
import com.github.toober77.smartreminder.data.ruleList
import com.github.toober77.smartreminder.notify.Notifier
import com.github.toober77.smartreminder.schedule.DoneRetention
import com.github.toober77.smartreminder.schedule.RuleCalculator
import com.github.toober77.smartreminder.schedule.RuleCleanup
import com.github.toober77.smartreminder.schedule.RuleCodec
import com.github.toober77.smartreminder.schedule.RuleType
import com.github.toober77.smartreminder.schedule.ScheduleRule
import java.time.Instant
import java.time.ZoneId

/** 提醒的狀態變更：資料庫、鬧鐘、通知三者同步。 */
object Engine {
    private fun dao(ctx: Context) = AppDatabase.get(ctx).reminderDao()
    private val zone: ZoneId get() = ZoneId.systemDefault()

    /**
     * v1.0.5：所有狀態變更共用一把鎖，避免開機／更新／回到前景／權限回呼同時觸發時併發、連續貼通知。
     * 公開函式取得鎖後呼叫對應的 *Locked；內部互相呼叫一律用 *Locked，避免不可重入的 Mutex 死鎖。
     */
    private val mutex = Mutex()

    suspend fun create(ctx: Context, title: String, note: String): Long = mutex.withLock { createLocked(ctx, title, note) }
    suspend fun updateContent(ctx: Context, id: Long, title: String, note: String) = mutex.withLock { updateContentLocked(ctx, id, title, note) }
    suspend fun updateRules(ctx: Context, id: Long, newRules: List<ScheduleRule>, base: List<ScheduleRule> = newRules) =
        mutex.withLock { updateRulesLocked(ctx, id, newRules, base) }
    suspend fun fire(ctx: Context, id: Long) = mutex.withLock { fireLocked(ctx, id) }
    suspend fun complete(ctx: Context, id: Long) = mutex.withLock { completeLocked(ctx, id) }
    suspend fun purgeExpiredDone(ctx: Context) = mutex.withLock { purgeExpiredDoneLocked(ctx) }
    suspend fun reactivate(ctx: Context, id: Long) = mutex.withLock { reactivateLocked(ctx, id) }
    suspend fun delete(ctx: Context, id: Long) = mutex.withLock { deleteLocked(ctx, id) }
    suspend fun onDismissed(ctx: Context, id: Long) = mutex.withLock { onDismissedLocked(ctx, id) }
    suspend fun restoreAll(ctx: Context) = mutex.withLock { restoreAllLocked(ctx) }
    suspend fun syncAddNotification(ctx: Context) = mutex.withLock { syncAddNotificationLocked(ctx) }
    suspend fun hideAllNotifications(ctx: Context) = mutex.withLock { hideAllNotificationsLocked(ctx) }


    private suspend fun createLocked(ctx: Context, title: String, note: String): Long {
        val now = System.currentTimeMillis()
        // v1.0.3：新提醒預設沒有排程（只常駐通知，不會定時重響）
        val id = dao(ctx).insert(
            Reminder(title = title.trim(), note = note.trim(), createdAt = now, anchorAt = now, rules = "", nextTriggerAt = null),
        )
        Prefs.setNotificationsHidden(ctx, false)
        dao(ctx).get(id)?.let { apply(ctx, it) }
        syncAddNotificationLocked(ctx)
        return id
    }

    private suspend fun updateContentLocked(ctx: Context, id: Long, title: String, note: String) {
        val r = dao(ctx).get(id) ?: return
        val u = r.copy(title = title.trim(), note = note.trim())
        dao(ctx).update(u)
        if (u.active) {
            Prefs.setNotificationsHidden(ctx, false)
            Notifier.show(ctx, u, alert = false)
            syncAddNotificationLocked(ctx)
        }
    }

    /**
     * 儲存排程。
     * @param base 畫面載入（或上次同步）時的規則，用來判斷畫面開著時是否有單次時間剛好響掉
     */
    private suspend fun updateRulesLocked(ctx: Context, id: Long, newRules: List<ScheduleRule>, base: List<ScheduleRule> = newRules) {
        val r = dao(ctx).get(id) ?: return
        val now = System.currentTimeMillis()
        val db = r.ruleList()
        val reconciled = RuleCleanup.reconcile(base, db, newRules)
        val merged = reconciled.mapIndexed { i, n ->
            val prev = db.firstOrNull { it.id == n.id }
            val nid = n.id.takeIf { it > 0 } ?: ((db + base + newRules).maxOfOrNull { it.id } ?: 0L) + i + 1
            if (prev != null && prev.sameConfig(n)) n.copy(id = nid, anchorAt = prev.anchorAt) else n.copy(id = nid, anchorAt = now)
        }
        val pruned = RuleCleanup.prune(merged, now, zone)
        val next = RuleCalculator.nextAll(pruned, now, zone)
        val u = r.copy(rules = RuleCodec.encode(pruned), anchorAt = now, nextTriggerAt = next)
        dao(ctx).update(u)
        if (u.active) Prefs.setNotificationsHidden(ctx, false)
        apply(ctx, u)
        syncAddNotificationLocked(ctx)
    }

    /**
     * 鬧鐘觸發（或開機後發現已過期）：重新發出會響鈴/震動的通知，並排下一次。
     * 錯過的提醒照樣立刻補響一次；同一時段錯過好幾次也只響一次。單次規則錯過的時間點算成已提醒。
     */
    private suspend fun fireLocked(ctx: Context, id: Long, syncGroup: Boolean = true) {
        val r = dao(ctx).get(id) ?: return
        if (!r.active) return
        val now = System.currentTimeMillis()
        val scheduled = r.nextTriggerAt
        if (scheduled != null && scheduled > now + 60_000L) {
            // 過期的鬧鐘（排程已被改過）：只補排正確的時間
            AlarmScheduler.schedule(ctx, id, scheduled)
            return
        }
        if (scheduled == null) {
            apply(ctx, r)
            if (syncGroup) syncAddNotificationLocked(ctx)
            return
        }
        val updated = RuleCleanup.prune(r.ruleList().map { consumeDue(it, now) }, now, zone)
        val next = RuleCalculator.nextAll(updated, now, zone)
        val u = r.copy(rules = RuleCodec.encode(updated), lastAlertAt = now, nextTriggerAt = next)
        dao(ctx).update(u)
        Prefs.setNotificationsHidden(ctx, false)
        Notifier.show(ctx, u, alert = true)
        AlarmScheduler.cancel(ctx, id)
        if (next != null) AlarmScheduler.schedule(ctx, id, next)
        if (syncGroup) syncAddNotificationLocked(ctx)
    }

    /**
     * 把這條規則在 now 以前（含）應發生、但還沒提醒的次數算成已提醒。
     * 重複規則不記錄；單次規則只看設定之後（anchorAt）的發生時間。
     */
    private fun consumeDue(rule: ScheduleRule, now: Long): ScheduleRule {
        if (rule.repeat && rule.type != RuleType.AT) return rule
        var u = rule
        var guard = 0
        while (!u.done && guard++ < 64) {
            val t = RuleCalculator.next(u, u.anchorAt - 1, zone) ?: break
            if (t > now) break
            val after = RuleCalculator.afterOccurrence(u, t, zone)
            if (after == u) break
            u = after
        }
        return u
    }

    /** 按「完成」：取消鬧鐘、清除通知，移到「已完成」並記錄完成時間；滿 24 小時後自動刪除。 */
    private suspend fun completeLocked(ctx: Context, id: Long) {
        val r = dao(ctx).get(id) ?: return
        AlarmScheduler.cancel(ctx, id)
        Notifier.cancel(ctx, id)
        dao(ctx).update(r.copy(active = false, doneAt = System.currentTimeMillis(), nextTriggerAt = null))
        scheduleCleanup(ctx)
        syncAddNotificationLocked(ctx)
    }

    /** 刪除已完成滿 24 小時的提醒，並排下一次清除。 */
    private suspend fun purgeExpiredDoneLocked(ctx: Context) {
        dao(ctx).deleteExpiredDone(System.currentTimeMillis() - DoneRetention.RETENTION_MS)
        scheduleCleanup(ctx)
    }

    /** 下一次有已完成項目到期時，用非精確鬧鐘（不需精準鬧鐘權限、省電）叫醒來清除。沒有已完成項目就不排。 */
    private suspend fun scheduleCleanup(ctx: Context) {
        val oldest = dao(ctx).oldestDoneAt()
        if (oldest == null) CleanupScheduler.cancel(ctx)
        else CleanupScheduler.schedule(ctx, maxOf(DoneRetention.deleteAt(oldest), System.currentTimeMillis() + 60_000L))
    }

    /** 重新啟用（復原）：清掉完成時間，回到進行中，所有規則重新開始並重新掛通知與排程。 */
    private suspend fun reactivateLocked(ctx: Context, id: Long) {
        val r = dao(ctx).get(id) ?: return
        val now = System.currentTimeMillis()
        val rules = r.ruleList().map { it.copy(firedTimes = emptySet(), done = false, anchorAt = now) }
        val next = RuleCalculator.nextAll(rules, now, zone)
        val u = r.copy(active = true, doneAt = null, anchorAt = now, rules = RuleCodec.encode(rules), nextTriggerAt = next)
        dao(ctx).update(u)
        Prefs.setNotificationsHidden(ctx, false)
        apply(ctx, u)
        scheduleCleanup(ctx)
        syncAddNotificationLocked(ctx)
    }

    private suspend fun deleteLocked(ctx: Context, id: Long) {
        AlarmScheduler.cancel(ctx, id)
        Notifier.cancel(ctx, id)
        dao(ctx).delete(id)
        scheduleCleanup(ctx)
        syncAddNotificationLocked(ctx)
    }

    /** Android 14+ 使用者仍可滑掉常駐通知：還沒完成就安靜地補回去。 */
    private suspend fun onDismissedLocked(ctx: Context, id: Long) {
        val r = dao(ctx).get(id) ?: return
        if (r.active && !Prefs.notificationsHidden(ctx)) Notifier.show(ctx, r, alert = false)
    }

    /**
     * 開機、更新 App、改時間/時區、權限變更、開啟 App 時：補回通知與鬧鐘。
     * 錯過的提醒會立刻補提醒一次。
     */
    private suspend fun restoreAllLocked(ctx: Context) {
        purgeExpiredDoneLocked(ctx)
        val now = System.currentTimeMillis()
        val active = dao(ctx).getActive()
        val shown = Notifier.activeById(ctx)
        val hidden = Prefs.notificationsHidden(ctx)

        // 先算出每則提醒要做什麼，估計這次要貼幾則通知，決定節流間隔
        data class Plan(val r: Reminder, val due: Boolean, val changed: Boolean, val repost: Boolean)
        val plans = active.map { r ->
            val dueAt = r.nextTriggerAt
            val due = dueAt != null && dueAt <= now
            val stored = r.ruleList()
            val pruned = RuleCleanup.prune(stored, now, zone)
            val next = RuleCalculator.nextAll(pruned, now, zone)
            val changed = pruned != stored || next != dueAt
            val sbn = shown[r.id.toInt()]
            val upToDate = NotificationSyncPolicy.reminderUpToDate(sbn != null, sbn?.notification?.group, changed)
            // 隱藏中：通知本來就不該在，不必重貼；但若還看得到就要取消
            val repost = if (hidden) sbn != null else (due || !upToDate)
            Plan(r, due, changed, repost)
        }
        val groupShown = Notifier.shouldShowAddNotification(active.size, hidden)
        val summary = shown[Notifier.SUMMARY_NOTIFICATION_ID]
        val add = shown[Notifier.ADD_NOTIFICATION_ID]
        val summaryNeeds = groupShown && !NotificationSyncPolicy.summaryUpToDate(
            summary != null, summary?.notification?.group,
            summary?.notification?.extras?.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString(),
            Notifier.summaryText(active.size),
        )
        val addNeeds = groupShown && !NotificationSyncPolicy.addUpToDate(add != null, add?.notification?.group)
        val posts = plans.count { it.repost } + (if (summaryNeeds) 1 else 0) + (if (addNeeds) 1 else 0)
        val interval = NotificationSyncPolicy.intervalMs(posts)
        var posted = 0
        val pace: suspend () -> Unit = {
            if (posted > 0 && interval > 0) delay(interval)
            posted++
        }

        // 先確保群組摘要與「＋ 新增提醒」存在（缺少時一定補上），再處理提醒
        syncAddNotificationLocked(ctx, skipUpToDate = true, pace = pace)

        for (p in plans) {
            val r = p.r
            if (p.due) {
                if (!hidden) pace()
                fireLocked(ctx, r.id, syncGroup = false)
                continue
            }
            // 重新計算（例如時區改變）；順便清掉已響完的單次規則（舊資料或已過期的指定時間）
            val stored = r.ruleList()
            val pruned = RuleCleanup.prune(stored, now, zone)
            val next = RuleCalculator.nextAll(pruned, now, zone)
            val u = if (pruned != stored) {
                r.copy(rules = RuleCodec.encode(pruned), nextTriggerAt = next).also { dao(ctx).update(it) }
            } else if (next != r.nextTriggerAt) {
                r.copy(nextTriggerAt = next).also { dao(ctx).update(it) }
            } else r
            if (p.repost && !hidden) pace()
            apply(ctx, u, showNotification = p.repost || hidden)
        }
        // 最後再確認一次群組通知（例如剛剛補響或清除後數量改變）
        syncAddNotificationLocked(ctx, skipUpToDate = true, pace = pace)
    }

    private suspend fun syncAddNotificationLocked(ctx: Context, skipUpToDate: Boolean = false, pace: suspend () -> Unit = {}) {
        val active = dao(ctx).countActive()
        if (active == 0) {
            // 沒有進行中提醒：移除群組通知，並清掉隱藏狀態
            Prefs.setNotificationsHidden(ctx, false)
            Notifier.syncGroupNotifications(ctx, 0, hidden = false, skipUpToDate = skipUpToDate, pace = pace)
            return
        }
        // 隱藏中就不顯示，避免「＋ 新增提醒」或摘要單獨跳出來
        Notifier.syncGroupNotifications(ctx, active, Prefs.notificationsHidden(ctx), skipUpToDate = skipUpToDate, pace = pace)
    }

    /**
     * 「＋ 新增提醒」上的「關閉通知」：清除所有 SmartReminder 通知（提醒、「＋ 新增提醒」、群組摘要）。
     * 提醒、資料庫與排程鬧鐘都不動；之後排程時間到、或新增／編輯／重新啟用時會再顯示。
     */
    private suspend fun hideAllNotificationsLocked(ctx: Context) {
        Prefs.setNotificationsHidden(ctx, true)
        for (r in dao(ctx).getActive()) Notifier.cancel(ctx, r.id)
        Notifier.cancelAddNotification(ctx)
    }

    /** @param showNotification false：只重新排鬧鐘，通知已經正確顯示就不重貼（v1.0.5 補回通知時用）。 */
    private fun apply(ctx: Context, r: Reminder, showNotification: Boolean = true) {
        AlarmScheduler.cancel(ctx, r.id)
        if (!r.active) {
            Notifier.cancel(ctx, r.id)
            return
        }
        r.nextTriggerAt?.let { AlarmScheduler.schedule(ctx, r.id, it) }
        if (!showNotification) return
        if (Prefs.notificationsHidden(ctx)) Notifier.cancel(ctx, r.id) else Notifier.show(ctx, r, alert = false)
    }
}
