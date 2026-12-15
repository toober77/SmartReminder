package com.github.toober77.smartreminder.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.github.toober77.smartreminder.schedule.RuleCodec
import com.github.toober77.smartreminder.schedule.Schedule
import com.github.toober77.smartreminder.schedule.ScheduleRule
import com.github.toober77.smartreminder.schedule.ScheduleMode

@Entity(tableName = "reminders")
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val note: String = "",
    val active: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val doneAt: Long? = null,
    val mode: String = ScheduleMode.NONE.name,
    val onceAt: Long? = null,
    val intervalMinutes: Int = 30,
    val dailyTimes: String = "",
    val weekdays: Int = Schedule.ALL_DAYS,
    val windowStart: Int? = null,
    val windowEnd: Int? = null,
    val endEpochDay: Long? = null,
    val anchorAt: Long = System.currentTimeMillis(),
    val nextTriggerAt: Long? = null,
    val lastAlertAt: Long? = null,
    /** v1.0.1 起：排程規則清單（RuleCodec 編碼）。 */
    @ColumnInfo(defaultValue = "") val rules: String = "",
)

fun Reminder.ruleList(): List<ScheduleRule> = RuleCodec.decode(rules)

fun Reminder.toSchedule(): Schedule = Schedule(
    mode = runCatching { ScheduleMode.valueOf(mode) }.getOrDefault(ScheduleMode.NONE),
    onceAt = onceAt,
    intervalMinutes = intervalMinutes,
    dailyTimes = dailyTimes.split(',').mapNotNull { it.trim().toIntOrNull() },
    weekdays = weekdays,
    windowStart = windowStart,
    windowEnd = windowEnd,
    endEpochDay = endEpochDay,
)

fun Reminder.withSchedule(s: Schedule): Reminder = copy(
    mode = s.mode.name,
    onceAt = s.onceAt,
    intervalMinutes = s.intervalMinutes,
    dailyTimes = s.dailyTimes.joinToString(","),
    weekdays = s.weekdays,
    windowStart = s.windowStart,
    windowEnd = s.windowEnd,
    endEpochDay = s.endEpochDay,
)
