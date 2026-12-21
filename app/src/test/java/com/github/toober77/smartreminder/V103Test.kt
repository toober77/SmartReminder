package com.github.toober77.smartreminder

import com.github.toober77.smartreminder.notify.Notifier
import com.github.toober77.smartreminder.schedule.Schedule
import com.github.toober77.smartreminder.schedule.ScheduleText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

class V103Test {
    @Test fun weekOrder_startsOnSundayAndCoversAllDays() {
        assertEquals(listOf("日", "一", "二", "三", "四", "五", "六"), ScheduleText.WEEK_ORDER.map { ScheduleText.DAY_NAMES[it] })
        assertEquals((0..6).toSet(), ScheduleText.WEEK_ORDER.toSet())
    }

    @Test fun weekOrder_bitsUnchanged() {
        // 顯示順序改變不能動到底層 bit：bit0=週一 … bit6=週日
        assertEquals(1 shl 6, Schedule.dayBit(DayOfWeek.SUNDAY))
        assertEquals(1, Schedule.dayBit(DayOfWeek.MONDAY))
        assertEquals(1 shl 5, Schedule.dayBit(DayOfWeek.SATURDAY))
        // 顯示順序中的「日」對應週日 bit，「六」對應週六 bit
        assertEquals(Schedule.dayBit(DayOfWeek.SUNDAY), 1 shl ScheduleText.WEEK_ORDER[0])
        assertEquals(Schedule.dayBit(DayOfWeek.SATURDAY), 1 shl ScheduleText.WEEK_ORDER[6])
    }

    @Test fun existingWeekdayMasksKeepTheirMeaning() {
        assertEquals("平日", ScheduleText.weekdays(Schedule.WEEKDAYS))
        assertEquals("週末", ScheduleText.weekdays(Schedule.WEEKEND))
        assertEquals("每天", ScheduleText.weekdays(Schedule.ALL_DAYS))
        assertEquals("週日", ScheduleText.weekdays(Schedule.dayBit(DayOfWeek.SUNDAY)))
    }

    @Test fun emptyRulesDescribedAsNoSchedule() {
        assertEquals("無重新提醒排程", ScheduleText.describeRules(emptyList(), java.time.ZoneId.of("Asia/Taipei")))
    }
}
