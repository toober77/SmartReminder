package com.github.toober77.smartreminder.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.github.toober77.smartreminder.Nav
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 鬧鐘觸發、通知上的「完成」、通知被滑掉。 */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        if (intent.action == ACTION_ADD_DISMISSED) {
            // 「＋ 新增提醒」被滑掉（Android 14+）：還有進行中提醒就安靜地補回去
            val p = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    Engine.syncAddNotification(app)
                } finally {
                    p.finish()
                }
            }
            return
        }
        if (intent.action == ACTION_CLOSE_ALL) {
            val p = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    Engine.hideAllNotifications(app)
                } finally {
                    p.finish()
                }
            }
            return
        }
        if (intent.action == ACTION_CLEANUP) {
            val p = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    Engine.purgeExpiredDone(app)
                } finally {
                    p.finish()
                }
            }
            return
        }
        val id = intent.getLongExtra(Nav.EXTRA_ID, -1L)
        if (id <= 0) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_FIRE -> Engine.fire(app, id)
                    ACTION_DONE -> Engine.complete(app, id)
                    ACTION_DISMISSED -> Engine.onDismissed(app, id)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.github.toober77.smartreminder.action.FIRE"
        const val ACTION_DONE = "com.github.toober77.smartreminder.action.DONE"
        const val ACTION_DISMISSED = "com.github.toober77.smartreminder.action.DISMISSED"
        const val ACTION_CLEANUP = "com.github.toober77.smartreminder.action.CLEANUP"
        const val ACTION_ADD_DISMISSED = "com.github.toober77.smartreminder.action.ADD_DISMISSED"
        const val ACTION_CLOSE_ALL = "com.github.toober77.smartreminder.action.CLOSE_ALL"
    }
}
