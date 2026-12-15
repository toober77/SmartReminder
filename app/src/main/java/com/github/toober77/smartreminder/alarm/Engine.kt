package com.github.toober77.smartreminder.alarm

import android.content.Context
import com.github.toober77.smartreminder.data.AppDatabase
import com.github.toober77.smartreminder.data.Reminder
import com.github.toober77.smartreminder.data.ruleList
import com.github.toober77.smartreminder.notify.Notifier
import com.github.toober77.smartreminder.schedule.DefaultTimes
import com.github.toober77.smartreminder.schedule.RuleCalculator
import com.github.toober77.smartreminder.schedule.RuleCodec
import com.github.toober77.smartreminder.schedule.RuleType
import com.github.toober77.smartreminder.schedule.ScheduleRule
import java.time.Instant
import java.time.ZoneId

/** 提醒的狀態變更：資料庫、鬧鐘、通知三者同步。 */
object Engine {
    private fun dao(ctx: Context) = AppDatabase.get(ctx).reminderDao()
    private val zone: ZoneId get() = ZoneId.systemDefault()

    /** 超過排定時間這麼久才觸發，視為「錯過」（關機、系統延遲）。 */

    suspend fun create(ctx: Context, title: String, note: String): Long {
        val now = System.currentTimeMillis()
        // 新提醒預設一條「單次」的固定時間規則，時間為下一個整點
        val t = Instant.ofEpochMilli(DefaultTimes.nextRoundHour(now, zone)).atZone(zone)
        val rule = ScheduleRule(id = 1, type = RuleType.TIMES, repeat = false, times = listOf(t.hour * 60 + t.minute), anchorAt = now)
        val id = dao(ctx).insert(
            Reminder(
                title = title.trim(), note = note.trim(), createdAt = now, anchorAt = now,
                rules = RuleCodec.encode(listOf(rule)), nextTriggerAt = RuleCalculator.nextAll(listOf(rule), now, zone),
            ),
        )
        dao(ctx).get(id)?.let { apply(ctx, it) }
        return id
    }

    suspend fun updateContent(ctx: Context, id: Long, title: String, note: String) {
        val r = dao(ctx).get(id) ?: return
        val u = r.copy(title = title.trim(), note = note.trim())
        dao(ctx).update(u)
        if (u.active) Notifier.show(ctx, u, alert = false)
    }

    /** 儲存排程。設定沒變的規則保留已提醒紀錄；有改的規則重新計算。 */
    suspend fun updateRules(ctx: Context, id: Long, newRules: List<ScheduleRule>) {
        val r = dao(ctx).get(id) ?: return
        val now = System.currentTimeMillis()
        val old = r.ruleList()
        val merged = newRules.mapIndexed { i, n ->
            val prev = old.firstOrNull { it.id == n.id }
            val base = n.copy(id = n.id.takeIf { it > 0 } ?: (old.maxOfOrNull { it.id } ?: 0L) + i + 1)
            if (prev != null && prev.sameConfig(n)) {
                base.copy(firedTimes = prev.firedTimes, done = prev.done, anchorAt = prev.anchorAt)
            } else {
                base.copy(firedTimes = emptySet(), done = false, anchorAt = now)
            }
        }
        val next = if (r.active) RuleCalculator.nextAll(merged, now, zone) else null
        val u = r.copy(rules = RuleCodec.encode(merged), anchorAt = now, nextTriggerAt = next)
        dao(ctx).update(u)
        apply(ctx, u)
    }

    /**
     * 鬧鐘觸發（或開機後發現已過期）：重新發出會響鈴/震動的通知，並排下一次。
     * 錯過的提醒照樣立刻補響一次；同一時段錯過好幾次也只響一次。單次規則錯過的時間點算成已提醒。
     */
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
        if (scheduled == null) {
            apply(ctx, r)
            return
        }
        val updated = r.ruleList().map { consumeDue(it, now) }
        val next = RuleCalculator.nextAll(updated, now, zone)
        val u = r.copy(rules = RuleCodec.encode(updated), lastAlertAt = now, nextTriggerAt = next)
        dao(ctx).update(u)
        Notifier.show(ctx, u, alert = true)
        AlarmScheduler.cancel(ctx, id)
        if (next != null) AlarmScheduler.schedule(ctx, id, next)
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

    suspend fun complete(ctx: Context, id: Long) {
        val r = dao(ctx).get(id) ?: return
        AlarmScheduler.cancel(ctx, id)
        Notifier.cancel(ctx, id)
        dao(ctx).update(r.copy(active = false, doneAt = System.currentTimeMillis(), nextTriggerAt = null))
    }

    /** 重新啟用：所有規則的已提醒紀錄歸零，重新開始。 */
    suspend fun reactivate(ctx: Context, id: Long) {
        val r = dao(ctx).get(id) ?: return
        val now = System.currentTimeMillis()
        val rules = r.ruleList().map { it.copy(firedTimes = emptySet(), done = false, anchorAt = now) }
        val next = RuleCalculator.nextAll(rules, now, zone)
        val u = r.copy(active = true, doneAt = null, anchorAt = now, rules = RuleCodec.encode(rules), nextTriggerAt = next)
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

    /**
     * 開機、更新 App、改時間/時區、權限變更、開啟 App 時：補回通知與鬧鐘。
     * 錯過的提醒會立刻補提醒一次。
     */
    suspend fun restoreAll(ctx: Context) {
        val now = System.currentTimeMillis()
        for (r in dao(ctx).getActive()) {
            val due = r.nextTriggerAt
            if (due != null && due <= now) {
                fire(ctx, r.id)
                continue
            }
            // 重新計算（例如時區改變）
            val next = RuleCalculator.nextAll(r.ruleList(), now, zone) ?: due?.takeIf { it > now }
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
