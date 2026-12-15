package com.github.toober77.smartreminder.schedule

import java.time.DayOfWeek

enum class ScheduleMode { NONE, ONCE, INTERVAL, DAILY_TIMES }

/**
 * 一則提醒的重新提醒排程。
 * - ONCE：onceAt 指定的時間提醒一次
 * - INTERVAL：從 anchor 起每隔 intervalMinutes 分鐘
 * - DAILY_TIMES：每天 dailyTimes（當日分鐘數）各提醒一次
 * weekdays（bit0=週一 … bit6=週日）、生效時段 windowStart/windowEnd（當日分鐘數，可跨午夜，結束不含）、
 * endEpochDay（含當天）可與 INTERVAL / DAILY_TIMES 組合使用。
 */
data class Schedule(
    val mode: ScheduleMode = ScheduleMode.NONE,
    val onceAt: Long? = null,
    val intervalMinutes: Int = 30,
    val dailyTimes: List<Int> = emptyList(),
    val weekdays: Int = ALL_DAYS,
    val windowStart: Int? = null,
    val windowEnd: Int? = null,
    val endEpochDay: Long? = null,
) {
    val hasWindow: Boolean
        get() = windowStart != null && windowEnd != null && windowStart != windowEnd

    companion object {
        const val ALL_DAYS = 0x7F
        const val WEEKDAYS = 0x1F
        const val WEEKEND = 0x60
        const val MIN_INTERVAL_MINUTES = 1
        fun dayBit(d: DayOfWeek): Int = 1 shl (d.value - 1)
    }
}
