package com.github.toober77.smartreminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V107Test {
    @Test fun shortcutAction_isRecognized() {
        assertTrue(ShortcutIntents.isAddReminder("com.github.toober77.smartreminder.action.SHORTCUT_ADD_REMINDER"))
        assertFalse(ShortcutIntents.isAddReminder(null))
        assertFalse(ShortcutIntents.isAddReminder("android.intent.action.MAIN"))
        assertFalse(ShortcutIntents.isAddReminder("android.intent.action.CREATE_SHORTCUT"))
    }

    @Test fun shortcutRoute_isBlankNewReminder() {
        assertEquals(0L, ShortcutIntents.shortcutRoute())
    }

    private fun manifest(): String {
        val candidates = listOf("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml")
        return File(candidates.first { File(it).exists() }).readText()
    }

    @Test fun manifest_declaresLegacyCreateShortcutActivity() {
        val m = manifest()
        val create = m.substringAfter("android:name=\".CreateShortcutActivity\"").substringBefore("</activity>")
        assertTrue(create.contains("android:exported=\"true\""))
        assertTrue(create.contains("android.intent.action.CREATE_SHORTCUT"))
        assertTrue(create.contains("@string/shortcut_add_label"))
    }

    @Test fun manifest_shortcutTargetIsExportedAndSeparateTask() {
        val m = manifest()
        val target = m.substringAfter("android:name=\".AddReminderShortcutActivity\"").substringBefore("/>")
        assertTrue(target.contains("android:exported=\"true\""))
        assertTrue(target.contains("android:launchMode=\"singleTask\""))
        assertTrue(target.contains("android:taskAffinity=\"com.github.toober77.smartreminder.shortcut\""))
        // 通知用的編輯頁維持不對外開放
        val notif = m.substringAfter("android:name=\".NotificationEditActivity\"").substringBefore("/>")
        assertTrue(notif.contains("android:exported=\"false\""))
    }
}
