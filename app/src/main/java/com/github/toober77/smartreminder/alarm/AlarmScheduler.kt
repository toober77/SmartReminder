package com.github.toober77.smartreminder.alarm

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.github.toober77.smartreminder.Nav
import com.github.toober77.smartreminder.notify.Notifier

object AlarmScheduler {
    private fun am(ctx: Context): AlarmManager = ctx.getSystemService(AlarmManager::class.java)

    private fun firePi(ctx: Context, id: Long): PendingIntent = PendingIntent.getBroadcast(
        ctx,
        id.toInt(),
        Intent(ctx, ActionReceiver::class.java).setAction(ActionReceiver.ACTION_FIRE).putExtra(Nav.EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun canExact(ctx: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am(ctx).canScheduleExactAlarms()

    /**
     * 預設用 setExactAndAllowWhileIdle（休眠時系統可能限制同一 App 約 9 分鐘最多一次）；
     * 開啟「鬧鐘模式」改用 setAlarmClock，不受休眠節流，短間隔最準。
     * 沒有精準鬧鐘權限時退回 setAndAllowWhileIdle（可能延遲）。
     */
    @SuppressLint("ScheduleExactAlarm", "MissingPermission")
    fun schedule(ctx: Context, id: Long, at: Long) {
        val am = am(ctx)
        val pi = firePi(ctx, id)
        try {
            when {
                canExact(ctx) && Prefs.alarmClockMode(ctx) ->
                    am.setAlarmClock(AlarmManager.AlarmClockInfo(at, Notifier.activityPi(ctx, id, Nav.ROUTE_EDIT)), pi)
                canExact(ctx) -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                else -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun cancel(ctx: Context, id: Long) {
        am(ctx).cancel(firePi(ctx, id))
    }
}
