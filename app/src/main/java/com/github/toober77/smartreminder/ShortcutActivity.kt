package com.github.toober77.smartreminder

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * v1.0.7：傳統捷徑（舊式 ACTION_CREATE_SHORTCUT）。
 * QuickMenu 的「傳統捷徑」會列出有回應 ACTION_CREATE_SHORTCUT 的 activity，啟動它並取回
 * EXTRA_SHORTCUT_INTENT / EXTRA_SHORTCUT_NAME，之後用 startActivity 執行該 Intent。
 * 這裡直接回傳「開啟空白新增提醒頁」的 Intent，不顯示畫面。
 */
class CreateShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action != Intent.ACTION_CREATE_SHORTCUT) {
            setResult(RESULT_CANCELED)
            finish()
            return
        }
        val shortcut = Intent(this, AddReminderShortcutActivity::class.java)
            .setAction(ShortcutIntents.ACTION_ADD_REMINDER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val result = Intent()
            .putExtra(Intent.EXTRA_SHORTCUT_INTENT, shortcut)
            .putExtra(Intent.EXTRA_SHORTCUT_NAME, getString(R.string.shortcut_add_label))
            .putExtra(
                Intent.EXTRA_SHORTCUT_ICON_RESOURCE,
                Intent.ShortcutIconResource.fromContext(this, R.mipmap.ic_launcher),
            )
        setResult(RESULT_OK, result)
        finish()
    }
}

/**
 * 捷徑開啟的空白「新增提醒」編輯頁。行為比照從通知開啟的編輯頁：儲存或返回直接離開 App。
 * 對外開放（exported）但只會開空白新增頁，忽略外部傳入的路由與提醒 id。
 */
class AddReminderShortcutActivity : MainActivity() {
    override val fromNotification = true
    override val forceNewReminder = true

    override fun onNewIntent(intent: Intent) {
        // 捷徑再次被點、或畫面還留在背景時：重新開一個乾淨的空白新增頁
        super.onNewIntent(intent)
        if (ShortcutIntents.isAddReminder(intent.action)) recreate()
    }
}

/** 捷徑相關的純邏輯（可單元測試）。 */
object ShortcutIntents {
    const val ACTION_ADD_REMINDER = "com.github.toober77.smartreminder.action.SHORTCUT_ADD_REMINDER"

    fun isAddReminder(action: String?): Boolean = action == ACTION_ADD_REMINDER

    /** 捷徑畫面一律是空白新增提醒（id 0），不接受外部指定的提醒 id。 */
    fun shortcutRoute(): Long = 0L
}
