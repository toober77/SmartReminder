package com.github.toober77.smartreminder.alarm

import android.content.Context

object Prefs {
    private const val FILE = "settings"
    private const val KEY_ALARM_CLOCK = "alarm_clock_mode"

    fun alarmClockMode(ctx: Context): Boolean =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_ALARM_CLOCK, false)

    private const val KEY_HIDDEN = "notifications_hidden"

    /** 使用者按了「＋ 新增提醒」上的「關閉通知」：通知全部隱藏，直到下一次排程提醒或新增／編輯／重新啟用。 */
    fun notificationsHidden(ctx: Context): Boolean =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_HIDDEN, false)

    fun setNotificationsHidden(ctx: Context, hidden: Boolean) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_HIDDEN, hidden).apply()
    }

    fun setAlarmClockMode(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_ALARM_CLOCK, on).apply()
    }
}
