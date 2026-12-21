package com.github.toober77.smartreminder

import com.github.toober77.smartreminder.notify.Notifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V106Test {
    @Test fun legacyIds_coverAllRemovedNotifications() {
        assertEquals(listOf(0, 900_000, 900_001, Int.MAX_VALUE - 1, Int.MAX_VALUE), Notifier.LEGACY_NOTIFICATION_IDS.toList())
    }

    @Test fun legacyIds_areDistinctAndNotReminderRange() {
        val ids = Notifier.LEGACY_NOTIFICATION_IDS.toList()
        assertEquals(ids.size, ids.toSet().size)
        // 0 不是合法的提醒 id（自動遞增從 1 開始）；其餘都遠大於一般提醒數量
        for (id in ids) assertTrue(id == 0 || id >= 900_000)
    }
}
