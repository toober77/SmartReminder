package com.github.toober77.smartreminder.alarm

import android.content.Context
import com.github.toober77.smartreminder.data.AppDatabase
import com.github.toober77.smartreminder.data.Reminder
import com.github.toober77.smartreminder.data.toSchedule
import com.github.toober77.smartreminder.data.withSchedule
import com.github.toober77.smartreminder.notify.Notifier
import com.github.toober77.smartreminder.schedule.Schedule
import com.github.toober77.smartreminder.schedule.ScheduleCalculator
import com.github.toober77.smartreminder.schedule.ScheduleMode
import java.time.ZoneId

/** 提醒的狀態變更：資料庫、鬧鐘、通知三者同步。 */
object Engine {
    private fun dao(ctx: Context) = AppDatabase.get(ctx).reminderDao()
    private val zone: ZoneId get() = ZoneId.systemDefault()

    suspend fun create(ctx: Context, title: String, note: String): Long {
        val now = System.currentTimeMillis()
        val id = dao(ctx).insert(Reminder(title = title.trim(), note = note.trim(), createdAt = now, anchorAt = now))
        dao(ctx).get(id)?.let { Notifier.show(ctx, it, alert = false) }
        return id
    }

    suspend fun updateContent(ctx: Context, id: Long, title: String, note: String) {
        val r = dao(ctx).get(id) ?: return
        val u = r.copy(title = title.trim(), note = note.trim())
        dao(ctx).update(u)
        if (u.active) Notifier.show(ctx, u, alert = false)
    }

    suspend fun updateSchedule(ctx: Context, id: Long, s: Schedule) {
        val r = dao(ctx).get(id) ?: return
        val now = System.currentTimeMillis()
        val next = if (r.active) ScheduleCalculator.nextTrigger(s, now, now, zone) else null
        val u = r.withSchedule(s).copy(anchorAt = now, nextTriggerAt = next)
        dao(ctx).update(u)
        apply(ctx, u)
    }

    /** 鬧鐘觸發：重新發出會響鈴/震動的通知，並排下一次。 */
    suspend fun fire(ctx: Context, id: Long) {
        val r = dao(ctx).get(id) ?: return
        if (!r.active) return
        val now = System.currentTimeMillis()
        val scheduled = r.nextTriggerAt
        if (scheduled != null && scheduled > now + 60_000L) {
            // 過期的鬧鐘（排程已被改過）：只補排正確的時間
            AlarmScheduler.schedule(ctx, id, scheduled)
            return
        }
        val anchor = minOf(scheduled ?: now, now)
        val next = ScheduleCalculator.nextTrigger(r.toSchedule(), anchor, now, zone)
        val u = r.copy(anchorAt = anchor, lastAlertAt = now, nextTriggerAt = next)
        dao(ctx).update(u)
        Notifier.show(ctx, u, alert = true)
        AlarmScheduler.cancel(ctx, id)
        if (next != null) AlarmScheduler.schedule(ctx, id, next)
    }

    suspend fun complete(ctx: Context, id: Long) {
        val r = dao(ctx).get(id) ?: return
        AlarmScheduler.cancel(ctx, id)
        Notifier.cancel(ctx, id)
        dao(ctx).update(r.copy(active = false, doneAt = System.currentTimeMillis(), nextTriggerAt = null))
    }

    suspend fun reactivate(ctx: Context, id: Long) {
        val r = dao(ctx).get(id) ?: return
        val now = System.currentTimeMillis()
        val next = ScheduleCalculator.nextTrigger(r.toSchedule(), now, now, zone)
        val u = r.copy(active = true, doneAt = null, anchorAt = now, nextTriggerAt = next)
        dao(ctx).update(u)
        apply(ctx, u)
    }

    suspend fun delete(ctx: Context, id: Long) {
        AlarmScheduler.cancel(ctx, id)
        Notifier.cancel(ctx, id)
        dao(ctx).delete(id)
    }

    /** Android 14+ 使用者仍可滑掉常駐通知：還沒完成就安靜地補回去。 */
    suspend fun onDismissed(ctx: Context, id: Long) {
        val r = dao(ctx).get(id) ?: return
        if (r.active) Notifier.show(ctx, r, alert = false)
    }

    /** 開機、更新 App、改時間/時區、權限變更、開啟 App 時：補回通知與鬧鐘。錯過的提醒會立刻補提醒一次。 */
    suspend fun restoreAll(ctx: Context) {
        val now = System.currentTimeMillis()
        for (r in dao(ctx).getActive()) {
            val due = r.nextTriggerAt
            if (due != null && due <= now) {
                fire(ctx, r.id)
                continue
            }
            val s = r.toSchedule()
            val next = when {
                due == null || s.mode == ScheduleMode.DAILY_TIMES -> ScheduleCalculator.nextTrigger(s, r.anchorAt, now, zone)
                else -> due
            }
            val u = if (next != due) r.copy(nextTriggerAt = next).also { dao(ctx).update(it) } else r
            apply(ctx, u)
        }
    }

    private fun apply(ctx: Context, r: Reminder) {
        AlarmScheduler.cancel(ctx, r.id)
        if (!r.active) {
            Notifier.cancel(ctx, r.id)
            return
        }
        r.nextTriggerAt?.let { AlarmScheduler.schedule(ctx, r.id, it) }
        Notifier.show(ctx, r, alert = false)
    }
}
