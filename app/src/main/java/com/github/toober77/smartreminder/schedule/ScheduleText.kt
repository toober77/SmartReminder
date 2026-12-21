package com.github.toober77.smartreminder.schedule

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object ScheduleText {
    fun describeRule(r: ScheduleRule, zone: ZoneId): String {
        val end = r.endEpochDay?.let { "，到 " + date(it) } ?: ""
        val tag = if (r.repeat) "重複" else "單次"
        return when (r.type) {
            RuleType.AT -> "指定時間：" + (r.onceAt?.let { dateTime(it, zone) } ?: "未設定")
            RuleType.TIMES -> tag + "・" + (if (r.repeat || r.weekdays != Schedule.ALL_DAYS) weekdays(r.weekdays) + " " else "") +
                r.cleanTimes().joinToString("、") { tod(it) } + end
            RuleType.INTERVAL -> tag + "・" + weekdays(r.weekdays) + " 每 " + interval(r.intervalMinutes) +
                (if (r.hasWindow) "（" + tod(r.windowStart!!) + "–" + tod(r.windowEnd!!) + "）" else "") + end
        }
    }

    fun describeRules(rules: List<ScheduleRule>, zone: ZoneId): String =
        if (rules.isEmpty()) "無重新提醒排程" else rules.joinToString("；") { describeRule(it, zone) }

    val DAY_NAMES = listOf("一", "二", "三", "四", "五", "六", "日")

    /** 畫面顯示順序：日、一、二、三、四、五、六（值是 DAY_NAMES / bit 的索引）。 */
    val WEEK_ORDER = listOf(6, 0, 1, 2, 3, 4, 5)
    private val dateTimeFmt = DateTimeFormatter.ofPattern("M/d (E) HH:mm", Locale.TAIWAN)
    private val shortFmt = DateTimeFormatter.ofPattern("M/d HH:mm", Locale.TAIWAN)
    private val dateFmt = DateTimeFormatter.ofPattern("yyyy/M/d (E)", Locale.TAIWAN)

    fun tod(m: Int): String = String.format(Locale.US, "%02d:%02d", m / 60, m % 60)
    fun dateTime(ms: Long, zone: ZoneId): String = dateTimeFmt.format(Instant.ofEpochMilli(ms).atZone(zone))
    fun short(ms: Long, zone: ZoneId): String = shortFmt.format(Instant.ofEpochMilli(ms).atZone(zone))
    fun date(epochDay: Long): String = dateFmt.format(LocalDate.ofEpochDay(epochDay))

    fun weekdays(mask: Int): String = when (mask and Schedule.ALL_DAYS) {
        Schedule.ALL_DAYS -> "每天"
        Schedule.WEEKDAYS -> "平日"
        Schedule.WEEKEND -> "週末"
        0 -> "（未選星期）"
        else -> "週" + (0..6).filter { (mask and (1 shl it)) != 0 }.joinToString("、") { DAY_NAMES[it] }
    }

    fun interval(min: Int): String {
        val h = min / 60
        val m = min % 60
        return when {
            h == 0 -> "$m 分鐘"
            m == 0 -> "$h 小時"
            else -> "$h 小時 $m 分鐘"
        }
    }

    fun describe(s: Schedule, zone: ZoneId): String {
        val end = s.endEpochDay?.let { "，到 " + date(it) } ?: ""
        return when (s.mode) {
            ScheduleMode.NONE -> "不自動重新提醒"
            ScheduleMode.ONCE -> "單次：" + (s.onceAt?.let { dateTime(it, zone) } ?: "未設定")
            ScheduleMode.INTERVAL -> buildString {
                append(weekdays(s.weekdays)).append(" 每 ").append(interval(s.intervalMinutes))
                if (s.hasWindow) append("（").append(tod(s.windowStart!!)).append("–").append(tod(s.windowEnd!!)).append("）")
                append(end)
            }
            ScheduleMode.DAILY_TIMES -> weekdays(s.weekdays) + " " +
                s.dailyTimes.distinct().sorted().joinToString("、") { tod(it) } + end
        }
    }
}
