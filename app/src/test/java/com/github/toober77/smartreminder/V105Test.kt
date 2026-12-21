package com.github.toober77.smartreminder

import com.github.toober77.smartreminder.notify.NotificationSyncPolicy
import com.github.toober77.smartreminder.notify.Notifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V105Test {
    private val g = Notifier.GROUP_KEY

    @Test fun ids_areCleanAndDistinct() {
        assertEquals(900_000, Notifier.SUMMARY_NOTIFICATION_ID)
        assertEquals(900_001, Notifier.ADD_NOTIFICATION_ID)
        assertTrue(Notifier.SUMMARY_NOTIFICATION_ID > NotificationSyncPolicy.MAX_REMINDER_ID)
        assertTrue(Notifier.ADD_NOTIFICATION_ID > NotificationSyncPolicy.MAX_REMINDER_ID)
        assertEquals(listOf(0, Int.MAX_VALUE - 1, Int.MAX_VALUE), Notifier.LEGACY_IDS.toList())
        // 新 id 不會和舊版殘留 id 相同
        for (legacy in Notifier.LEGACY_IDS) {
            assertTrue(legacy != Notifier.SUMMARY_NOTIFICATION_ID && legacy != Notifier.ADD_NOTIFICATION_ID)
        }
    }

    @Test fun reminder_skipWhenShownInGroupAndUnchanged() {
        assertTrue(NotificationSyncPolicy.reminderUpToDate(shown = true, shownGroup = g, changed = false))
    }

    @Test fun reminder_repostWhenMissingChangedOrNotGrouped() {
        assertFalse(NotificationSyncPolicy.reminderUpToDate(shown = false, shownGroup = null, changed = false))
        assertFalse(NotificationSyncPolicy.reminderUpToDate(shown = true, shownGroup = g, changed = true))
        // 從 v1.0.3 升級：舊通知沒有群組
        assertFalse(NotificationSyncPolicy.reminderUpToDate(shown = true, shownGroup = null, changed = false))
        assertFalse(NotificationSyncPolicy.reminderUpToDate(shown = true, shownGroup = "other", changed = false))
    }

    @Test fun add_repostOnlyWhenMissingOrNotGrouped() {
        assertTrue(NotificationSyncPolicy.addUpToDate(true, g))
        assertFalse(NotificationSyncPolicy.addUpToDate(false, null))
        assertFalse(NotificationSyncPolicy.addUpToDate(true, null))
    }

    @Test fun summary_repostWhenCountTextChanged() {
        val expected = Notifier.summaryText(3)
        assertTrue(NotificationSyncPolicy.summaryUpToDate(true, g, "共 3 項提醒", expected))
        assertFalse(NotificationSyncPolicy.summaryUpToDate(true, g, "共 2 項提醒", expected))
        assertFalse(NotificationSyncPolicy.summaryUpToDate(false, null, null, expected))
        assertFalse(NotificationSyncPolicy.summaryUpToDate(true, null, "共 3 項提醒", expected))
    }

    @Test fun pacing_atMostFourPerSecond_andBounded() {
        assertEquals(0L, NotificationSyncPolicy.intervalMs(0))
        assertEquals(0L, NotificationSyncPolicy.intervalMs(1))
        for (posts in 2..200) {
            val interval = NotificationSyncPolicy.intervalMs(posts)
            // 不短於 200ms（每秒不超過 5 則），一般情況 250ms（每秒 4 則）
            assertTrue("posts=$posts interval=$interval", interval in 200L..250L)
            if (posts <= 31) assertEquals(250L, interval)
            // 總節流時間不超過上限太多（200ms 下限時除外）
            if (interval > 200L) assertTrue((posts - 1) * interval <= NotificationSyncPolicy.MAX_PACING_MS)
        }
    }

    @Test fun pacing_twentyRemindersStaysWithinReceiverLimit() {
        // 20 則提醒 + 摘要 + 新增 = 22 則
        val posts = 22
        assertTrue((posts - 1) * NotificationSyncPolicy.intervalMs(posts) <= 8_000L)
    }
}
