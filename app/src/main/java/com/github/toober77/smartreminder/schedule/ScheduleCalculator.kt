package com.github.toober77.smartreminder.schedule

import java.time.Instant
import java.time.ZoneId

/** 純函式：計算下一次提醒時間（epoch millis）。沒有下一次則回傳 null。 */
object ScheduleCalculator {
    private const val SEARCH_DAYS = 8L

    /**
     * @param anchor INTERVAL 模式的計時起點（儲存排程或上次提醒的時間）
     * @param now 目前時間；回傳值一定 > now
     */
    fun nextTrigger(s: Schedule, anchor: Long, now: Long, zone: ZoneId): Long? = when (s.mode) {
        ScheduleMode.NONE -> null
        ScheduleMode.ONCE -> s.onceAt?.takeIf { it > now }
        ScheduleMode.INTERVAL -> nextInterval(s, anchor, now, zone)
        ScheduleMode.DAILY_TIMES -> nextDaily(s, now, zone)
    }

    /** 接下來最多 count 次提醒（用於預覽）。 */
    fun upcoming(s: Schedule, anchor: Long, now: Long, zone: ZoneId, count: Int): List<Long> {
        val out = ArrayList<Long>()
        var a = anchor
        var n = now
        while (out.size < count) {
            val t = nextTrigger(s, a, n, zone) ?: break
            out += t
            a = t
            n = t
        }
        return out
    }

    fun isAllowed(s: Schedule, t: Long, zone: ZoneId): Boolean {
        val z = Instant.ofEpochMilli(t).atZone(zone)
        if (s.endEpochDay != null && z.toLocalDate().toEpochDay() > s.endEpochDay) return false
        if ((s.weekdays and Schedule.dayBit(z.dayOfWeek)) == 0) return false
        if (s.hasWindow) return inWindow(z.hour * 60 + z.minute, s.windowStart!!, s.windowEnd!!)
        return true
    }

    fun inWindow(tod: Int, start: Int, end: Int): Boolean =
        if (start < end) tod in start until end else tod >= start || tod < end

    private fun nextInterval(s: Schedule, anchor: Long, now: Long, zone: ZoneId): Long? {
        val step = s.intervalMinutes.coerceAtLeast(Schedule.MIN_INTERVAL_MINUTES) * 60_000L
        val base = minOf(anchor, now)
        val k = (now - base) / step + 1
        val c = base + k * step
        if (isAllowed(s, c, zone)) return c
        // 不在允許範圍：跳到下一個允許時段的開頭（進入時段時先提醒一次）
        return nextAllowedStart(s, c, zone)
    }

    private fun nextAllowedStart(s: Schedule, after: Long, zone: ZoneId): Long? {
        val startDay = Instant.ofEpochMilli(after).atZone(zone).toLocalDate()
        val startMin = if (s.hasWindow) s.windowStart!! else 0
        for (i in 0..SEARCH_DAYS) {
            val day = startDay.plusDays(i)
            if (s.endEpochDay != null && day.toEpochDay() > s.endEpochDay) return null
            if ((s.weekdays and Schedule.dayBit(day.dayOfWeek)) == 0) continue
            val t = day.atTime(startMin / 60, startMin % 60).atZone(zone).toInstant().toEpochMilli()
            if (t > after && isAllowed(s, t, zone)) return t
        }
        return null
    }

    private fun nextDaily(s: Schedule, now: Long, zone: ZoneId): Long? {
        val times = s.dailyTimes.filter { it in 0 until 24 * 60 }.distinct().sorted()
        if (times.isEmpty()) return null
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        for (i in 0..SEARCH_DAYS) {
            val day = today.plusDays(i)
            if (s.endEpochDay != null && day.toEpochDay() > s.endEpochDay) return null
            for (m in times) {
                val t = day.atTime(m / 60, m % 60).atZone(zone).toInstant().toEpochMilli()
                if (t > now && isAllowed(s, t, zone)) return t
            }
        }
        return null
    }
}
