package com.github.toober77.smartreminder

import com.github.toober77.smartreminder.notify.NotificationSyncPolicy
import com.github.toober77.smartreminder.notify.Notifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V104Test {
    @Test fun groupKey_isFixed() {
        assertEquals("com.github.toober77.smartreminder.GROUP_REMINDERS", Notifier.GROUP_KEY)
    }

    @Test fun sortKey_remindersAlwaysBeforeAddNotification() {
        val times = listOf(0L, 1L, 1_700_000_000_000L, 1_798_000_000_000L, Long.MAX_VALUE - 1, Long.MAX_VALUE)
        for (t in times) {
            val k = Notifier.reminderSortKey(t)
            assertTrue(k.startsWith("0_"))
            assertTrue(k < Notifier.ADD_SORT_KEY)
        }
    }

    @Test fun sortKey_newerReminderSortsHigher() {
        val older = Notifier.reminderSortKey(1_700_000_000_000L)
        val newer = Notifier.reminderSortKey(1_700_000_060_000L)
        assertTrue(newer < older)
        // 固定長度，字串比較等於數字比較
        assertEquals(older.length, newer.length)
        assertEquals(older.length, Notifier.reminderSortKey(Long.MAX_VALUE).length)
    }

    @Test fun sortKey_handlesOutOfRangeTimes() {
        assertTrue(Notifier.reminderSortKey(-5L) < Notifier.ADD_SORT_KEY)
        assertEquals(Notifier.reminderSortKey(0L), Notifier.reminderSortKey(-5L))
    }

    @Test fun notificationIds_distinctAndNotZero() {
        val add = Notifier.ADD_NOTIFICATION_ID
        val summary = Notifier.SUMMARY_NOTIFICATION_ID
        assertNotEquals(0, add)
        assertNotEquals(0, summary)
        assertNotEquals(add, summary)
        assertTrue(Notifier.LEGACY_IDS.contains(0))
        // 提醒的通知 id 是資料庫自動遞增的正整數，遠小於這兩個固定 id
        assertTrue(add > NotificationSyncPolicy.MAX_REMINDER_ID && summary > NotificationSyncPolicy.MAX_REMINDER_ID)
    }

    @Test fun summary_syncsWithAddNotification() {
        for (count in 0..3) for (hidden in listOf(false, true)) {
            assertEquals(Notifier.shouldShowAddNotification(count, hidden), Notifier.shouldShowSummary(count, hidden))
        }
        assertTrue(Notifier.shouldShowSummary(1, hidden = false))
        assertFalse(Notifier.shouldShowSummary(1, hidden = true))
        assertFalse(Notifier.shouldShowSummary(0, hidden = false))
    }

    @Test fun summaryText_showsActiveCount() {
        assertEquals("共 3 項提醒", Notifier.summaryText(3))
    }
}
