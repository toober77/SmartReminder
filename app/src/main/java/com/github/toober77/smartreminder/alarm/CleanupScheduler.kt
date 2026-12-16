package com.github.toober77.smartreminder.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** 已完成項目的自動刪除：一個非精確、可在休眠時觸發的鬧鐘，到期時清除並排下一次。 */
object CleanupScheduler {
    private fun pi(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx,
        -2,
        Intent(ctx, ActionReceiver::class.java).setAction(ActionReceiver.ACTION_CLEANUP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(ctx: Context, at: Long) {
        ctx.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(ctx))
    }

    fun cancel(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java).cancel(pi(ctx))
    }
}
