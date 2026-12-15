package com.github.toober77.smartreminder.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** 2026-12-14 是星期一。 */
class ScheduleCalculatorTest {
    private val zone = ZoneId.of("Asia/Taipei")
    private fun t(d: Int, h: Int, mi: Int) = LocalDateTime.of(2026, 12, d, h, mi).atZone(zone).toInstant().toEpochMilli()
    private fun next(s: Schedule, anchor: Long, now: Long) = ScheduleCalculator.nextTrigger(s, anchor, now, zone)
    private fun days(vararg d: DayOfWeek) = d.fold(0) { a, x -> a or Schedule.dayBit(x) }
    private fun epochDay(d: Int) = LocalDate.of(2026, 12, d).toEpochDay()
    private fun m(h: Int, mi: Int = 0) = h * 60 + mi

    private val interval30 = Schedule(ScheduleMode.INTERVAL, intervalMinutes = 30)

    @Test fun none_hasNoTrigger() {
        assertNull(next(Schedule(ScheduleMode.NONE), t(14, 9, 0), t(14, 9, 0)))
    }

    @Test fun once_futureAndPast() {
        val s = Schedule(ScheduleMode.ONCE, onceAt = t(14, 18, 0))
        assertEquals(t(14, 18, 0), next(s, 0, t(14, 9, 0)))
        assertNull(next(s, 0, t(14, 18, 0)))
        assertNull(next(s, 0, t(15, 9, 0)))
    }

    @Test fun interval_minutesFromAnchor() {
        assertEquals(t(14, 9, 30), next(interval30, t(14, 9, 0), t(14, 9, 10)))
    }

    @Test fun interval_exactlyOnGridGoesToNextSlot() {
        assertEquals(t(14, 10, 0), next(interval30, t(14, 9, 0), t(14, 9, 30)))
    }

    @Test fun interval_catchesUpAfterMissedSlots() {
        assertEquals(t(14, 11, 30), next(interval30, t(14, 9, 0), t(14, 11, 5)))
    }

    @Test fun interval_anchorInFutureUsesNow() {
        assertEquals(t(14, 9, 30), next(interval30, t(14, 12, 0), t(14, 9, 0)))
    }

    @Test fun interval_hours() {
        val s = Schedule(ScheduleMode.INTERVAL, intervalMinutes = 120)
        assertEquals(t(14, 11, 0), next(s, t(14, 9, 0), t(14, 9, 0)))
    }

    @Test fun interval_oneMinuteMinimum() {
        val s = Schedule(ScheduleMode.INTERVAL, intervalMinutes = 0)
        assertEquals(t(14, 9, 1), next(s, t(14, 9, 0), t(14, 9, 0)))
    }

    @Test fun interval_windowJumpsToNextDayStart() {
        val s = Schedule(ScheduleMode.INTERVAL, intervalMinutes = 60, windowStart = m(9), windowEnd = m(18))
        assertEquals(t(14, 17, 30), next(s, t(14, 16, 30), t(14, 16, 31)))
        assertEquals(t(15, 9, 0), next(s, t(14, 17, 30), t(14, 17, 31)))
    }

    @Test fun interval_windowEndIsExclusive() {
        val s = Schedule(ScheduleMode.INTERVAL, intervalMinutes = 60, windowStart = m(9), windowEnd = m(18))
        assertEquals(t(15, 9, 0), next(s, t(14, 17, 0), t(14, 17, 0)))
    }

    @Test fun interval_beforeWindowWaitsForStart() {
        val s = Schedule(ScheduleMode.INTERVAL, intervalMinutes = 60, windowStart = m(9), windowEnd = m(18))
        assertEquals(t(14, 9, 0), next(s, t(14, 6, 0), t(14, 6, 0)))
    }

    @Test fun interval_windowCrossingMidnight() {
        val s = Schedule(ScheduleMode.INTERVAL, intervalMinutes = 60, windowStart = m(22), windowEnd = m(6))
        assertEquals(t(14, 22, 0), next(s, t(14, 21, 0), t(14, 21, 0)))
        assertEquals(t(15, 0, 30), next(s, t(14, 23, 30), t(14, 23, 30)))
        assertEquals(t(14, 22, 0), next(s, t(14, 5, 30), t(14, 5, 30)))
    }

    @Test fun interval_weekdaysWithWindow() {
        val s = Schedule(
            ScheduleMode.INTERVAL, intervalMinutes = 60,
            weekdays = days(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), windowStart = m(9), windowEnd = m(18),
        )
        assertEquals(t(16, 9, 0), next(s, t(14, 17, 30), t(14, 17, 30)))
    }

    @Test fun interval_weekdaysWithoutWindowStartsAtMidnight() {
        val s = Schedule(ScheduleMode.INTERVAL, intervalMinutes = 60, weekdays = days(DayOfWeek.WEDNESDAY))
        assertEquals(t(16, 0, 0), next(s, t(14, 10, 0), t(14, 10, 0)))
    }

    @Test fun interval_endDateStopsSchedule() {
        val s = Schedule(ScheduleMode.INTERVAL, intervalMinutes = 60, endEpochDay = epochDay(14))
        assertEquals(t(14, 23, 0), next(s, t(14, 22, 0), t(14, 22, 0)))
        assertNull(next(s, t(14, 23, 30), t(14, 23, 30)))
    }

    @Test fun interval_noWeekdaySelectedHasNoTrigger() {
        val s = Schedule(ScheduleMode.INTERVAL, intervalMinutes = 60, weekdays = 0)
        assertNull(next(s, t(14, 9, 0), t(14, 9, 0)))
    }

    @Test fun daily_multipleTimesSameDay() {
        val s = Schedule(ScheduleMode.DAILY_TIMES, dailyTimes = listOf(m(9), m(13), m(20)))
        assertEquals(t(14, 13, 0), next(s, 0, t(14, 10, 0)))
    }

    @Test fun daily_exactlyAtTimeIsNotRepeated() {
        val s = Schedule(ScheduleMode.DAILY_TIMES, dailyTimes = listOf(m(9), m(13), m(20)))
        assertEquals(t(14, 20, 0), next(s, 0, t(14, 13, 0)))
    }

    @Test fun daily_unsortedAndDuplicateTimes() {
        val s = Schedule(ScheduleMode.DAILY_TIMES, dailyTimes = listOf(m(20), m(9), m(13), m(9)))
        assertEquals(t(14, 9, 0), next(s, 0, t(14, 8, 0)))
    }

    @Test fun daily_rollsToNextDay() {
        val s = Schedule(ScheduleMode.DAILY_TIMES, dailyTimes = listOf(m(9), m(13), m(20)))
        assertEquals(t(15, 9, 0), next(s, 0, t(14, 21, 0)))
    }

    @Test fun daily_weekdays() {
        val s = Schedule(ScheduleMode.DAILY_TIMES, dailyTimes = listOf(m(9)), weekdays = days(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        assertEquals(t(16, 9, 0), next(s, 0, t(14, 21, 0)))
    }

    @Test fun daily_weekendOnlyFromMonday() {
        val s = Schedule(ScheduleMode.DAILY_TIMES, dailyTimes = listOf(m(10)), weekdays = Schedule.WEEKEND)
        assertEquals(t(19, 10, 0), next(s, 0, t(14, 9, 0)))
    }

    @Test fun daily_endDate() {
        val s = Schedule(ScheduleMode.DAILY_TIMES, dailyTimes = listOf(m(9), m(20)), endEpochDay = epochDay(14))
        assertEquals(t(14, 9, 0), next(s, 0, t(14, 8, 0)))
        assertNull(next(s, 0, t(14, 21, 0)))
    }

    @Test fun daily_emptyTimesHasNoTrigger() {
        assertNull(next(Schedule(ScheduleMode.DAILY_TIMES), 0, t(14, 8, 0)))
    }

    @Test fun upcoming_intervalWithWindow() {
        val s = Schedule(ScheduleMode.INTERVAL, intervalMinutes = 60, windowStart = m(9), windowEnd = m(12))
        assertEquals(
            listOf(t(14, 11, 30), t(15, 9, 0), t(15, 10, 0), t(15, 11, 0), t(16, 9, 0)),
            ScheduleCalculator.upcoming(s, t(14, 10, 30), t(14, 10, 30), zone, 5),
        )
    }

    @Test fun upcoming_stopsAtEndDate() {
        val s = Schedule(ScheduleMode.DAILY_TIMES, dailyTimes = listOf(m(9)), endEpochDay = epochDay(16))
        assertEquals(listOf(t(15, 9, 0), t(16, 9, 0)), ScheduleCalculator.upcoming(s, 0, t(14, 10, 0), zone, 5))
    }

    @Test fun inWindow_handlesBothDirections() {
        assertEquals(true, ScheduleCalculator.inWindow(m(9), m(9), m(18)))
        assertEquals(false, ScheduleCalculator.inWindow(m(18), m(9), m(18)))
        assertEquals(true, ScheduleCalculator.inWindow(m(23), m(22), m(6)))
        assertEquals(true, ScheduleCalculator.inWindow(m(5, 59), m(22), m(6)))
        assertEquals(false, ScheduleCalculator.inWindow(m(12), m(22), m(6)))
    }

    @Test fun defaultOnce_nextRoundHour() {
        assertEquals(t(14, 11, 0), DefaultTimes.nextRoundHour(t(14, 10, 20), zone))
    }

    @Test fun defaultOnce_skipsHourLessThanFiveMinutesAway() {
        assertEquals(t(14, 12, 0), DefaultTimes.nextRoundHour(t(14, 10, 57), zone))
        assertEquals(t(14, 11, 0), DefaultTimes.nextRoundHour(t(14, 10, 0), zone))
    }

    @Test fun defaultOnce_crossesMidnight() {
        assertEquals(t(15, 1, 0), DefaultTimes.nextRoundHour(t(14, 23, 58), zone))
    }
}
