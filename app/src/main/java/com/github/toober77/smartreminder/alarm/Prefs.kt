package com.github.toober77.smartreminder.alarm

import android.content.Context
import com.github.toober77.smartreminder.update.ReleaseInfo

object Prefs {
    private const val FILE = "settings"
    private const val KEY_ALARM_CLOCK = "alarm_clock_mode"

    fun alarmClockMode(ctx: Context): Boolean =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_ALARM_CLOCK, false)

    fun setAlarmClockMode(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_ALARM_CLOCK, on).apply()
    }

    // ---- v1.0.8：檢查更新的快取 ----
    private fun p(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun lastAutoUpdateCheck(ctx: Context): Long = p(ctx).getLong("update_last_auto_check", 0L)
    fun setLastAutoUpdateCheck(ctx: Context, t: Long) = p(ctx).edit().putLong("update_last_auto_check", t).apply()

    fun cachedRelease(ctx: Context): ReleaseInfo? {
        val tag = p(ctx).getString("update_latest_tag", null) ?: return null
        return ReleaseInfo(tag, p(ctx).getString("update_apk_url", null), p(ctx).getString("update_page_url", null))
    }

    fun cacheRelease(ctx: Context, r: ReleaseInfo, checkedAt: Long) {
        p(ctx).edit()
            .putString("update_latest_tag", r.tag)
            .putString("update_apk_url", r.apkUrl)
            .putString("update_page_url", r.pageUrl)
            .putLong("update_cached_at", checkedAt)
            .apply()
    }
}
