package com.github.toober77.smartreminder.schedule

import java.time.Instant
import java.time.ZoneId

enum class RuleType { AT, TIMES, INTERVAL }

/**
 * 一條排程規則。一則提醒可以有多條規則，下次提醒 = 所有規則中最早的下一次。
 * - AT：指定日期時間（onceAt）提醒一次
 * - TIMES：每天（或指定星期）在 times（當日分鐘數）提醒
 * - INTERVAL：從 anchorAt 起每隔 intervalMinutes 分鐘，可限定生效時段（可跨午夜）
 * repeat=false 表示「單次」：TIMES 的每個時間點只在下一次出現時提醒一次；INTERVAL 只提醒下一次就停止。
 * weekdays：bit0=週一 … bit6=週日；endEpochDay 含當天。
 * 執行狀態（會存進資料庫，重開機後保留）：firedTimes＝單次 TIMES 已提醒過的時間點；done＝規則已結束；

 */
data class ScheduleRule(
    val id: Long,
    val type: RuleType,
    val repeat: Boolean = false,
    val onceAt: Long? = null,
    val times: List<Int> = emptyList(),
    val intervalMinutes: Int = 30,
    val weekdays: Int = Schedule.ALL_DAYS,
    val windowStart: Int? = null,
    val windowEnd: Int? = null,
    val endEpochDay: Long? = null,
    val anchorAt: Long = 0L,
    val firedTimes: Set<Int> = emptySet(),
    val done: Boolean = false,
) {
    val hasWindow: Boolean
        get() = windowStart != null && windowEnd != null && windowStart != windowEnd

    fun cleanTimes(): List<Int> = times.filter { it in 0 until 24 * 60 }.distinct().sorted()

    /** 存檔時保留執行狀態以外的設定是否相同（相同就不重設已提醒紀錄）。 */
    fun sameConfig(o: ScheduleRule): Boolean =
        type == o.type && repeat == o.repeat && onceAt == o.onceAt && cleanTimes() == o.cleanTimes() &&
            intervalMinutes == o.intervalMinutes && weekdays == o.weekdays && windowStart == o.windowStart &&
            windowEnd == o.windowEnd && endEpochDay == o.endEpochDay
}

object RuleCalculator {
    private const val MIN = 60_000L

    fun tod(t: Long, zone: ZoneId): Int = Instant.ofEpochMilli(t).atZone(zone).let { it.hour * 60 + it.minute }

    /** 這條規則在 now 之後的下一次（epoch millis）；已結束或沒有下一次則 null。 */
    fun next(r: ScheduleRule, now: Long, zone: ZoneId): Long? {
        if (r.done) return null
        return when (r.type) {
            RuleType.AT -> r.onceAt?.takeIf { it > now }
            RuleType.TIMES -> if (r.repeat) {
                ScheduleCalculator.nextTrigger(asSchedule(r, ScheduleMode.DAILY_TIMES), r.anchorAt, now, zone)
            } else {
                nextOnceTimes(r, now, zone)
            }
            RuleType.INTERVAL -> {
                val n = ScheduleCalculator.nextTrigger(asSchedule(r, ScheduleMode.INTERVAL), r.anchorAt, now, zone) ?: return null
                // 單次間隔：第一次提醒之後就停止
                if (!r.repeat && r.firedTimes.isNotEmpty()) null else n
            }
        }
    }

    fun nextAll(rules: List<ScheduleRule>, now: Long, zone: ZoneId): Long? =
        rules.mapNotNull { next(it, now, zone) }.minOrNull()

    /** 接下來最多 count 次提醒（跨規則合併，同一時間只列一次），用於預覽。 */
    fun upcoming(rules: List<ScheduleRule>, now: Long, zone: ZoneId, count: Int): List<Long> {
        var rs = rules
        var n = now
        val out = ArrayList<Long>()
        while (out.size < count) {
            val t = nextAll(rs, n, zone) ?: break
            out += t
            rs = rs.map { r -> if (next(r, n, zone) == t) afterOccurrence(r, t, zone) else r }
            n = t
        }
        return out
    }

    /** 這一次（時間點 t）提醒過之後的狀態。 */
    fun afterOccurrence(r: ScheduleRule, t: Long, zone: ZoneId): ScheduleRule = when (r.type) {
        RuleType.AT -> r.copy(done = true)
        RuleType.TIMES -> if (r.repeat) r else {
            val fired = r.firedTimes + tod(t, zone)
            r.copy(firedTimes = fired, done = r.cleanTimes().all { it in fired })
        }
        RuleType.INTERVAL -> if (r.repeat) r else r.copy(firedTimes = setOf(0), done = true)
    }

    private fun nextOnceTimes(r: ScheduleRule, now: Long, zone: ZoneId): Long? {
        val remaining = r.cleanTimes().filter { it !in r.firedTimes }
        if (remaining.isEmpty()) return null
        return remaining.mapNotNull { m ->
            ScheduleCalculator.nextTrigger(asSchedule(r, ScheduleMode.DAILY_TIMES).copy(dailyTimes = listOf(m)), 0, now, zone)
        }.minOrNull()
    }

    private fun asSchedule(r: ScheduleRule, mode: ScheduleMode) = Schedule(
        mode = mode,
        intervalMinutes = r.intervalMinutes,
        dailyTimes = r.cleanTimes(),
        weekdays = r.weekdays,
        windowStart = if (r.type == RuleType.INTERVAL) r.windowStart else null,
        windowEnd = if (r.type == RuleType.INTERVAL) r.windowEnd else null,
        endEpochDay = r.endEpochDay,
    )
}

/**
 * v1.0.2：單次規則響過的時間直接移除，不再保留 fired 紀錄。
 * - 單次 TIMES：拿掉已響的時間點；全部響完（或已結束）就移除整條規則
 * - 單次 INTERVAL、AT：響過（done）就移除整條規則
 * - 重複規則不變
 * 另外：單次規則若已經沒有下一次（例如超過結束日期、指定時間已過），也視為結束並移除。
 */
object RuleCleanup {
    fun prune(rules: List<ScheduleRule>, now: Long, zone: ZoneId): List<ScheduleRule> = rules.mapNotNull { r ->
        if (r.repeat && r.type != RuleType.AT) return@mapNotNull r.copy(firedTimes = emptySet(), done = false)
        val c = when {
            r.type == RuleType.TIMES -> {
                val left = r.cleanTimes().filter { it !in r.firedTimes }
                if (r.done || left.isEmpty()) null else r.copy(times = left, firedTimes = emptySet())
            }
            r.done -> null
            else -> r.copy(firedTimes = emptySet())
        } ?: return@mapNotNull null
        if (RuleCalculator.next(c, now, zone) == null) null else c
    }

    /**
     * 排程畫面儲存時，避免把「畫面開著時剛好響掉」的單次時間又存回去。
     * @param base 畫面載入（或上次同步）時的規則
     * @param db 目前資料庫裡的規則
     * @param edited 畫面上的規則
     */
    fun reconcile(base: List<ScheduleRule>, db: List<ScheduleRule>, edited: List<ScheduleRule>): List<ScheduleRule> =
        edited.mapNotNull { e ->
            val b = base.firstOrNull { it.id == e.id } ?: return@mapNotNull e
            val d = db.firstOrNull { it.id == e.id }
            if (d == null) {
                // 規則在畫面開著時整個響完被移除：使用者沒改就跟著移除，有改就保留使用者的版本
                return@mapNotNull if (e.sameConfig(b)) null else e
            }
            if (e.type == RuleType.TIMES && !e.repeat) {
                val removed = b.cleanTimes().toSet() - d.cleanTimes().toSet()
                if (removed.isEmpty()) return@mapNotNull e
                val left = e.cleanTimes().filter { it !in removed }
                if (left.isEmpty()) null else e.copy(times = left)
            } else {
                e
            }
        }
}

/** 規則清單的文字編碼，存在 Room 的一個欄位裡（不需要額外的 JSON 函式庫，單元測試也能直接跑）。 */
object RuleCodec {
    private const val RS = "\u001E"
    private const val FS = "\u001F"

    fun encode(rules: List<ScheduleRule>): String = rules.joinToString(RS) { r ->
        listOf(
            r.id, r.type.name, if (r.repeat) 1 else 0, r.onceAt ?: "", r.times.joinToString(","), r.intervalMinutes,
            r.weekdays, r.windowStart ?: "", r.windowEnd ?: "", r.endEpochDay ?: "", r.anchorAt,
            r.firedTimes.joinToString(","), if (r.done) 1 else 0, "",
        ).joinToString(FS)
    }

    fun decode(s: String?): List<ScheduleRule> {
        if (s.isNullOrBlank()) return emptyList()
        return s.split(RS).mapNotNull { line ->
            val f = line.split(FS)
            if (f.size < 14) return@mapNotNull null
            val type = runCatching { RuleType.valueOf(f[1]) }.getOrNull() ?: return@mapNotNull null
            fun ints(x: String) = x.split(',').mapNotNull { it.trim().toIntOrNull() }
            ScheduleRule(
                id = f[0].toLongOrNull() ?: 0L,
                type = type,
                repeat = f[2] == "1",
                onceAt = f[3].toLongOrNull(),
                times = ints(f[4]),
                intervalMinutes = f[5].toIntOrNull() ?: 30,
                weekdays = f[6].toIntOrNull() ?: Schedule.ALL_DAYS,
                windowStart = f[7].toIntOrNull(),
                windowEnd = f[8].toIntOrNull(),
                endEpochDay = f[9].toLongOrNull(),
                anchorAt = f[10].toLongOrNull() ?: 0L,
                firedTimes = ints(f[11]).toSet(),
                done = f[12] == "1",
            )
        }
    }
}
