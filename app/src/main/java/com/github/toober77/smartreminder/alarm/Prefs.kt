package com.github.toober77.smartreminder.alarm

import android.content.Context

object Prefs {
    private const val FILE = "settings"
    private const val KEY_ALARM_CLOCK = "alarm_clock_mode"

    fun alarmClockMode(ctx: Context): Boolean =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_ALARM_CLOCK, false)

    fun setAlarmClockMode(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_ALARM_CLOCK, on).apply()
    }
}
