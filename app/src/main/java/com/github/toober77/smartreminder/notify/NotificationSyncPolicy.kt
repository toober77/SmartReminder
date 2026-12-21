package com.github.toober77.smartreminder.notify

/**
 * v1.0.5：補回通知時的去重與節流規則（純邏輯，方便單元測試）。
 *
 * Android 的 NotificationManagerService 對同一個 App 有每秒約 5 則的發出上限，超過的 notify() 會被靜默丟棄。
 * 所以補回時：已經正確顯示的通知不再重貼；真的要連續貼多則時，每則之間至少間隔 [MIN_INTERVAL_MS]。
 */
object NotificationSyncPolicy {
    /** 連續貼通知的最小間隔：每秒最多 4 則，低於系統每秒 5 則的上限。 */
    const val MIN_INTERVAL_MS = 250L

    /** 節流總時間上限（保守留在 BroadcastReceiver 約 10 秒限制內）。 */
    const val MAX_PACING_MS = 7_500L

    /** 進行中提醒的通知 id 上限：900_000 以上保留給「＋ 新增提醒」與群組摘要。 */
    const val MAX_REMINDER_ID = 899_999L

    /** 提醒通知已經在通知列上、而且已經在我們的群組裡、內容也沒變：不必重貼。 */
    fun reminderUpToDate(shown: Boolean, shownGroup: String?, changed: Boolean): Boolean =
        shown && shownGroup == Notifier.GROUP_KEY && !changed

    /** 「＋ 新增提醒」已經在通知列上且在群組裡：不必重貼。 */
    fun addUpToDate(shown: Boolean, shownGroup: String?): Boolean =
        shown && shownGroup == Notifier.GROUP_KEY

    /** 群組摘要已經在通知列上、在群組裡、而且顯示的數量文字相同：不必重貼。 */
    fun summaryUpToDate(shown: Boolean, shownGroup: String?, shownText: String?, expectedText: String): Boolean =
        shown && shownGroup == Notifier.GROUP_KEY && shownText == expectedText

    /**
     * 連續貼 [posts] 則通知時，每兩則之間的間隔。
     * 只有 0 或 1 則不需要等；超過 20 則左右時縮短間隔，但不低於 200ms（每秒 5 則）。
     */
    fun intervalMs(posts: Int): Long {
        if (posts <= 1) return 0L
        val even = MAX_PACING_MS / (posts - 1)
        return even.coerceIn(200L, MIN_INTERVAL_MS)
    }
}
