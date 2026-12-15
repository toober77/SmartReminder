package com.github.toober77.smartreminder.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** 2026-12-14 是星期一。 */
class RuleCalculatorTest {
    private val zone = ZoneId.of("Asia/Taipei")
    private fun t(d: Int, h: Int, mi: Int) = LocalDateTime.of(2026, 12, d, h, mi).atZone(zone).toInstant().toEpochMilli()
    private fun m(h: Int, mi: Int = 0) = h * 60 + mi
    private fun epochDay(d: Int) = LocalDate.of(2026, 12, d).toEpochDay()
    private fun times(vararg hm: Int, repeat: Boolean = false, id: Long = 1) =
        ScheduleRule(id = id, type = RuleType.TIMES, repeat = repeat, times = hm.toList(), anchorAt = t(14, 0, 0))

    /** 模擬鬧鐘觸發：與 Engine.consumeDue 相同，把 now 以前（含）應發生的單次次數算成已提醒。 */
    private fun fireOnTime(rules: List<ScheduleRule>, now: Long): List<ScheduleRule> = rules.map { r ->
        if (r.repeat && r.type != RuleType.AT) return@map r
        var u = r
        var guard = 0
        while (!u.done && guard++ < 64) {
            val x = RuleCalculator.next(u, u.anchorAt - 1, zone) ?: break
            if (x > now) break
            val after = RuleCalculator.afterOccurrence(u, x, zone)
            if (after == u) break
            u = after
        }
        u
    }

    @Test fun onceTimes_example_2200_and_0900_setAt1830() {
        val setAt = t(14, 18, 30)
        var rules = listOf(times(m(22), m(9)).copy(anchorAt = setAt))
        assertEquals(listOf(t(14, 22, 0), t(15, 9, 0)), RuleCalculator.upcoming(rules, setAt, zone, 5))
        assertEquals(t(14, 22, 0), RuleCalculator.nextAll(rules, setAt, zone))
        rules = fireOnTime(rules, t(14, 22, 0))
        assertEquals(t(15, 9, 0), RuleCalculator.nextAll(rules, t(14, 22, 0), zone))
        rules = fireOnTime(rules, t(15, 9, 0))
        assertNull(RuleCalculator.nextAll(rules, t(15, 9, 0), zone))
        assertTrue(rules[0].done)
    }

    @Test fun onceTimes_missedWhileOff_isConsumedAndDoesNotRefire() {
        // 22:00 錯過，隔天 07:00 開機：22:00 算已提醒，只剩 09:00
        var rules = listOf(times(m(22), m(9)).copy(anchorAt = t(14, 18, 30)))
        rules = fireOnTime(rules, t(15, 7, 0))
        assertEquals(setOf(m(22)), rules[0].firedTimes)
        assertEquals(t(15, 9, 0), RuleCalculator.nextAll(rules, t(15, 7, 0), zone))
    }

    @Test fun onceTimes_bothMissed_finishes() {
        var rules = listOf(times(m(22), m(9)).copy(anchorAt = t(14, 18, 30)))
        rules = fireOnTime(rules, t(15, 10, 0))
        assertTrue(rules[0].done)
        assertNull(RuleCalculator.nextAll(rules, t(15, 10, 0), zone))
    }

    @Test fun repeatTimes_keepsRepeating() {
        var rules = listOf(times(m(22), m(9), repeat = true).copy(anchorAt = t(14, 18, 30)))
        assertEquals(listOf(t(14, 22, 0), t(15, 9, 0), t(15, 22, 0), t(16, 9, 0)), RuleCalculator.upcoming(rules, t(14, 18, 30), zone, 4))
        rules = fireOnTime(rules, t(14, 22, 0))
        assertEquals(t(15, 9, 0), RuleCalculator.nextAll(rules, t(14, 22, 0), zone))
    }

    @Test fun repeatTimes_weekdaysAndEndDate() {
        val r = times(m(9), repeat = true).copy(weekdays = Schedule.dayBit(DayOfWeek.MONDAY) or Schedule.dayBit(DayOfWeek.WEDNESDAY))
        assertEquals(t(16, 9, 0), RuleCalculator.next(r, t(14, 21, 0), zone))
        val e = times(m(9), repeat = true).copy(endEpochDay = epochDay(15))
        assertEquals(t(15, 9, 0), RuleCalculator.next(e, t(14, 21, 0), zone))
        assertNull(RuleCalculator.next(e, t(15, 9, 0), zone))
    }

    @Test fun onceTimes_respectsWeekdays() {
        val fri = Schedule.dayBit(DayOfWeek.FRIDAY)
        val r = times(m(9)).copy(weekdays = fri, anchorAt = t(14, 10, 0))
        assertEquals(t(18, 9, 0), RuleCalculator.next(r, t(14, 10, 0), zone))
    }

    @Test fun interval_once_firesOnlyOnce() {
        var rules = listOf(ScheduleRule(id = 1, type = RuleType.INTERVAL, repeat = false, intervalMinutes = 30, anchorAt = t(14, 9, 0)))
        assertEquals(listOf(t(14, 9, 30)), RuleCalculator.upcoming(rules, t(14, 9, 0), zone, 5))
        rules = fireOnTime(rules, t(14, 9, 30))
        assertNull(RuleCalculator.nextAll(rules, t(14, 9, 30), zone))
    }

    @Test fun interval_repeat_withWindow() {
        val r = ScheduleRule(
            id = 1, type = RuleType.INTERVAL, repeat = true, intervalMinutes = 60,
            windowStart = m(9), windowEnd = m(18), anchorAt = t(14, 16, 30),
        )
        assertEquals(t(14, 17, 30), RuleCalculator.next(r, t(14, 16, 31), zone))
        assertEquals(t(15, 9, 0), RuleCalculator.next(r, t(14, 17, 31), zone))
    }

    @Test fun at_specificDateTime() {
        val r = ScheduleRule(id = 1, type = RuleType.AT, onceAt = t(20, 8, 0))
        assertEquals(t(20, 8, 0), RuleCalculator.next(r, t(14, 0, 0), zone))
        assertNull(RuleCalculator.next(r.copy(done = true), t(14, 0, 0), zone))
    }

    @Test fun multiRule_nextIsEarliestAcrossRules() {
        val rules = listOf(
            times(m(22), m(9), id = 1).copy(anchorAt = t(14, 18, 30)),
            ScheduleRule(id = 2, type = RuleType.INTERVAL, repeat = true, intervalMinutes = 120, anchorAt = t(14, 18, 30)),
            ScheduleRule(id = 3, type = RuleType.AT, onceAt = t(14, 19, 0)),
        )
        assertEquals(t(14, 19, 0), RuleCalculator.nextAll(rules, t(14, 18, 30), zone))
    }

    @Test fun multiRule_previewMergesAndDeduplicates() {
        val rules = listOf(
            times(m(22), m(9), id = 1).copy(anchorAt = t(14, 18, 30)),
            times(m(22), repeat = true, id = 2).copy(anchorAt = t(14, 18, 30)),
            ScheduleRule(id = 3, type = RuleType.AT, onceAt = t(14, 20, 0)),
        )
        assertEquals(
            listOf(t(14, 20, 0), t(14, 22, 0), t(15, 9, 0), t(15, 22, 0), t(16, 22, 0)),
            RuleCalculator.upcoming(rules, t(14, 18, 30), zone, 5),
        )
    }

    @Test fun multiRule_firingOneRuleDoesNotConsumeOthers() {
        var rules = listOf(
            times(m(22), m(9), id = 1).copy(anchorAt = t(14, 18, 30)),
            times(m(22), repeat = true, id = 2).copy(anchorAt = t(14, 18, 30)),
        )
        rules = fireOnTime(rules, t(14, 22, 0))
        assertEquals(setOf(m(22)), rules[0].firedTimes)
        assertTrue(rules[1].firedTimes.isEmpty())
        assertEquals(t(15, 9, 0), RuleCalculator.nextAll(rules, t(14, 22, 0), zone))
    }

    @Test fun firedState_survivesEncodeDecode_likeReboot() {
        var rules = listOf(times(m(22), m(9)).copy(anchorAt = t(14, 18, 30)))
        rules = fireOnTime(rules, t(14, 22, 0))
        val restored = RuleCodec.decode(RuleCodec.encode(rules))
        assertEquals(rules, restored)
        assertEquals(setOf(m(22)), restored[0].firedTimes)
        assertEquals(t(15, 9, 0), RuleCalculator.nextAll(restored, t(14, 22, 5), zone))
    }

    @Test fun codec_roundTripAllFields() {
        val rules = listOf(
            ScheduleRule(
                id = 7, type = RuleType.INTERVAL, repeat = true, intervalMinutes = 45, weekdays = Schedule.WEEKDAYS,
                windowStart = m(22), windowEnd = m(6), endEpochDay = epochDay(31), anchorAt = t(14, 1, 2),
            ),
            ScheduleRule(id = 8, type = RuleType.AT, onceAt = t(25, 12, 0), done = true),
            times(m(8), m(12, 30), id = 9).copy(firedTimes = setOf(m(8))),
        )
        assertEquals(rules, RuleCodec.decode(RuleCodec.encode(rules)))
        assertEquals(emptyList<ScheduleRule>(), RuleCodec.decode(""))
        assertEquals(emptyList<ScheduleRule>(), RuleCodec.decode(null))
    }

    @Test fun sameConfig_ignoresRuntimeState() {
        val a = times(m(9))
        assertTrue(a.sameConfig(a.copy(firedTimes = setOf(m(9)), done = true, anchorAt = 5)))
        assertTrue(!a.sameConfig(a.copy(repeat = true)))
    }
}
