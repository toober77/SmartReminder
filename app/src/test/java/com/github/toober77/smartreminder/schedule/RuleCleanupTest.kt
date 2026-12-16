package com.github.toober77.smartreminder.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** 2026-12-14 是星期一。 */
class RuleCleanupTest {
    private val zone = ZoneId.of("Asia/Taipei")
    private fun t(d: Int, h: Int, mi: Int) = LocalDateTime.of(2026, 12, d, h, mi).atZone(zone).toInstant().toEpochMilli()
    private fun m(h: Int, mi: Int = 0) = h * 60 + mi
    private fun once(vararg hm: Int, id: Long = 1) =
        ScheduleRule(id = id, type = RuleType.TIMES, repeat = false, times = hm.toList(), anchorAt = t(14, 0, 0))

    @Test fun prune_removesFiredTimeFromOnceRule() {
        val r = once(m(9), m(22)).copy(firedTimes = setOf(m(22)))
        val out = RuleCleanup.prune(listOf(r), t(14, 22, 0), zone)
        assertEquals(1, out.size)
        assertEquals(listOf(m(9)), out[0].times)
        assertTrue(out[0].firedTimes.isEmpty())
    }

    @Test fun prune_removesOnceRuleWhenAllTimesFired() {
        val r = once(m(9), m(22)).copy(firedTimes = setOf(m(9), m(22)), done = true)
        assertEquals(emptyList<ScheduleRule>(), RuleCleanup.prune(listOf(r), t(15, 9, 0), zone))
    }

    @Test fun prune_removesFiredAtAndOnceInterval() {
        val at = ScheduleRule(id = 1, type = RuleType.AT, onceAt = t(14, 8, 0), done = true)
        val interval = ScheduleRule(id = 2, type = RuleType.INTERVAL, repeat = false, firedTimes = setOf(0), done = true, anchorAt = t(14, 0, 0))
        assertEquals(emptyList<ScheduleRule>(), RuleCleanup.prune(listOf(at, interval), t(14, 9, 0), zone))
    }

    @Test fun prune_removesPastAtThatNeverFired() {
        val at = ScheduleRule(id = 1, type = RuleType.AT, onceAt = t(13, 8, 0))
        assertEquals(emptyList<ScheduleRule>(), RuleCleanup.prune(listOf(at), t(14, 9, 0), zone))
        val future = at.copy(onceAt = t(15, 8, 0))
        assertEquals(listOf(future), RuleCleanup.prune(listOf(future), t(14, 9, 0), zone))
    }

    @Test fun prune_keepsRepeatRulesEvenIfMarkedDone() {
        val r = ScheduleRule(id = 1, type = RuleType.TIMES, repeat = true, times = listOf(m(9)), done = true, firedTimes = setOf(m(9)))
        val out = RuleCleanup.prune(listOf(r), t(14, 10, 0), zone)
        assertEquals(1, out.size)
        assertEquals(listOf(m(9)), out[0].times)
        assertTrue(!out[0].done)
    }

    @Test fun prune_removesOnceRulePastEndDate() {
        val r = once(m(9)).copy(endEpochDay = LocalDate.of(2026, 12, 13).toEpochDay())
        assertEquals(emptyList<ScheduleRule>(), RuleCleanup.prune(listOf(r), t(14, 8, 0), zone))
    }

    @Test fun reconcile_dropsTimeThatFiredWhileScreenOpen() {
        val base = listOf(once(m(9), m(22)))
        val db = listOf(once(m(9))) // 22:00 已響並被移除
        val edited = listOf(once(m(9), m(22))) // 畫面還是舊的
        val out = RuleCleanup.reconcile(base, db, edited)
        assertEquals(listOf(m(9)), out.single().times)
    }

    @Test fun reconcile_keepsUserAddedTime() {
        val base = listOf(once(m(9), m(22)))
        val db = listOf(once(m(9)))
        val edited = listOf(once(m(9), m(18), m(22)))
        val out = RuleCleanup.reconcile(base, db, edited)
        assertEquals(listOf(m(9), m(18)), out.single().times)
    }

    @Test fun reconcile_dropsRuleThatFinishedIfUnchanged() {
        val base = listOf(once(m(22), id = 1), once(m(7), id = 2))
        val db = listOf(once(m(7), id = 2))
        val out = RuleCleanup.reconcile(base, db, base)
        assertEquals(listOf(2L), out.map { it.id })
    }

    @Test fun reconcile_keepsFinishedRuleIfUserEditedIt() {
        val base = listOf(once(m(22), id = 1))
        val db = emptyList<ScheduleRule>()
        val edited = listOf(once(m(23), id = 1))
        val out = RuleCleanup.reconcile(base, db, edited)
        assertEquals(listOf(m(23)), out.single().times)
    }

    @Test fun reconcile_keepsNewRulesAndRepeatRules() {
        val rep = ScheduleRule(id = 3, type = RuleType.TIMES, repeat = true, times = listOf(m(8)))
        val base = listOf(once(m(22), id = 1), rep)
        val db = listOf(rep)
        val added = once(m(6), id = 9)
        val out = RuleCleanup.reconcile(base, db, base + added)
        assertEquals(listOf(3L, 9L), out.map { it.id })
    }

    @Test fun reconcile_userDeletedRuleStaysDeleted() {
        val base = listOf(once(m(9), id = 1), once(m(22), id = 2))
        val edited = listOf(once(m(22), id = 2))
        assertEquals(listOf(2L), RuleCleanup.reconcile(base, base, edited).map { it.id })
    }

    @Test fun oldFiredStateDecodesThenPrunes() {
        // v1.0.1 資料：單次 09:00、22:00，其中 22:00 已響
        val old = once(m(9), m(22)).copy(firedTimes = setOf(m(22)))
        val decoded = RuleCodec.decode(RuleCodec.encode(listOf(old)))
        val out = RuleCleanup.prune(decoded, t(14, 23, 0), zone)
        assertEquals(listOf(m(9)), out.single().times)
        assertTrue(RuleCodec.encode(out).let { RuleCodec.decode(it).single().firedTimes.isEmpty() })
    }
}
