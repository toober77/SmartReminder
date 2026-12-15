package com.github.toober77.smartreminder.ui

import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import com.github.toober77.smartreminder.R
import com.github.toober77.smartreminder.alarm.AlarmScheduler
import com.github.toober77.smartreminder.notify.Notifier
import com.github.toober77.smartreminder.tile.ReminderTileService

data class PermStatus(val notifications: Boolean, val exactAlarm: Boolean, val batteryUnrestricted: Boolean) {
    val allGood: Boolean get() = notifications && exactAlarm && batteryUnrestricted
}

object Permissions {
    fun status(ctx: Context): PermStatus {
        val pm = ctx.getSystemService(PowerManager::class.java)
        return PermStatus(
            notifications = NotificationManagerCompat.from(ctx).areNotificationsEnabled() && Notifier.channelEnabled(ctx),
            exactAlarm = AlarmScheduler.canExact(ctx),
            batteryUnrestricted = pm.isIgnoringBatteryOptimizations(ctx.packageName),
        )
    }

    private fun start(ctx: Context, intent: Intent, fallback: Intent? = null) {
        try {
            ctx.startActivity(intent)
        } catch (e: Exception) {
            if (fallback != null) {
                try { ctx.startActivity(fallback) } catch (_: Exception) { }
            }
        }
    }

    private fun appDetails(ctx: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))

    fun openNotificationSettings(ctx: Context) = start(
        ctx,
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName),
        appDetails(ctx),
    )

    fun openChannelSettings(ctx: Context) {
        Notifier.ensureChannel(ctx)
        start(
            ctx,
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, Notifier.CHANNEL_ALERT),
            appDetails(ctx),
        )
    }

    fun openExactAlarmSettings(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            start(ctx, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName)), appDetails(ctx))
        } else {
            start(ctx, appDetails(ctx))
        }
    }

    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimizations(ctx: Context) = start(
        ctx,
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName)),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
    )

    fun canRequestAddTile(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun requestAddTile(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val sbm = ctx.getSystemService(StatusBarManager::class.java) ?: return
        sbm.requestAddTileService(
            ComponentName(ctx, ReminderTileService::class.java),
            ctx.getString(R.string.tile_label),
            Icon.createWithResource(ctx, R.drawable.ic_tile),
            ctx.mainExecutor,
        ) { result ->
            val msg = when (result) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "已加入快速設定"
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "快速設定裡已經有了"
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> "沒有加入"
                else -> "無法自動加入，請手動從快速設定編輯畫面加入"
            }
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
        }
    }
}
