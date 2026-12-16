package com.github.toober77.smartreminder.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DoneRetentionTest {
    private val h = 3_600_000L
    private val t0 = 1_800_000_000_000L

    @Test fun notExpiredBefore24Hours() {
        val s = DoneRetention.complete(t0)
        assertFalse(DoneRetention.isExpired(s.active, s.completedAt, t0 + 24 * h - 1))
    }

    @Test fun expiredAt24Hours() {
        val s = DoneRetention.complete(t0)
        assertTrue(DoneRetention.isExpired(s.active, s.completedAt, t0 + 24 * h))
    }

    @Test fun completeThenRestore_isNeverPurged() {
        val done = DoneRetention.complete(t0)
        assertEquals(t0, done.completedAt)
        val restored = DoneRetention.restore()
        assertTrue(restored.active)
        assertNull(restored.completedAt)
        assertFalse(DoneRetention.isExpired(restored.active, restored.completedAt, t0 + 100 * 24 * h))
        // 即使資料異常殘留完成時間，進行中的提醒也不會被刪
        assertFalse(DoneRetention.isExpired(true, t0, t0 + 100 * 24 * h))
    }

    @Test fun activeReminderNeverExpires() {
        assertFalse(DoneRetention.isExpired(true, null, t0))
    }

    @Test fun hoursLeftRoundsUp() {
        assertEquals(24, DoneRetention.hoursLeft(t0, t0))
        assertEquals(1, DoneRetention.hoursLeft(t0, t0 + 23 * h + 30 * 60_000L))
        assertEquals(0, DoneRetention.hoursLeft(t0, t0 + 24 * h))
    }
}
