package com.github.toober77.smartreminder.schedule

/** 已完成的提醒保留 24 小時後自動刪除。 */
object DoneRetention {
    const val RETENTION_MS = 24 * 60 * 60 * 1000L

    /** 完成時間為 completedAt 的項目，到這個時間就該刪除。 */
    fun deleteAt(completedAt: Long): Long = completedAt + RETENTION_MS

    fun isExpired(active: Boolean, completedAt: Long?, now: Long): Boolean =
        !active && completedAt != null && now >= deleteAt(completedAt)

    /** 距離自動刪除還有幾小時（無條件進位，最少 1）；已到期回傳 0。 */
    fun hoursLeft(completedAt: Long, now: Long): Int {
        val left = deleteAt(completedAt) - now
        if (left <= 0) return 0
        return ((left + 3_599_999L) / 3_600_000L).toInt()
    }

    /**
     * 完成 → 復原 的狀態變化（純函式，供測試）：
     * 完成時記錄完成時間；復原時清掉完成時間，因此不會再被 24 小時清除。
     */
    data class State(val active: Boolean, val completedAt: Long?)

    fun complete(now: Long) = State(active = false, completedAt = now)
    fun restore() = State(active = true, completedAt = null)
}
