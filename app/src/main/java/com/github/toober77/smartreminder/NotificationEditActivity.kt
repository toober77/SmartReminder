package com.github.toober77.smartreminder

/**
 * 從通知（點通知本體）開啟的編輯／排程畫面。
 * 用獨立的 taskAffinity，和 App 本身的列表分開；儲存或返回時 finishAndRemoveTask() 直接離開，回到原本的畫面。
 */
class NotificationEditActivity : MainActivity() {
    override val fromNotification = true
}
