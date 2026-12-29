package com.github.toober77.smartreminder.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.toober77.appupdater.ReleaseNotes
import com.github.toober77.appupdater.Updater
import com.github.toober77.smartreminder.R

/**
 * v1.0.9：更新功能改用共用 lib AppUpdater。
 * github 版由 updater-github 提供實作（GitHub Releases + 下載 APK 安裝），
 * play 版由 updater-play 提供實作（Play 應用程式內更新）。畫面兩邊相同。
 * 只有主畫面與設定頁會呼叫，通知、捷徑、背景排程都不會連網或跳視窗。
 */
object UpdateFeature {
    /** 主畫面右上角設定圖示：開主畫面時安靜檢查（每天最多一次），有新版本時顯示小紅點。 */
    @Composable
    fun SettingsIcon(resumeTick: Int) {
        val ctx = LocalContext.current
        var hasUpdate by remember { mutableStateOf(Updater.get(ctx).hasUpdate()) }
        LaunchedEffect(resumeTick) {
            Updater.get(ctx).checkQuietly { hasUpdate = it }
        }
        BadgedBox(badge = { if (hasUpdate) Badge() }) {
            Icon(Icons.Filled.Settings, contentDescription = if (hasUpdate) "設定與權限（有新版本）" else "設定與權限")
        }
    }

    /** 設定頁：「檢查更新」（點了才顯示 lib 的更新視窗）與「查看更新說明」。 */
    @Composable
    fun SettingsSection(resumeTick: Int) {
        val ctx = LocalContext.current
        val activity = remember(ctx) { ctx.findActivity() }
        var hasUpdate by remember { mutableStateOf(Updater.get(ctx).hasUpdate()) }
        val lifecycleOwner = LocalLifecycleOwner.current
        // 從更新視窗或系統安裝畫面回來後，重新讀快取更新小紅點狀態（不連網）
        DisposableEffect(lifecycleOwner) {
            val obs = LifecycleEventObserver { _, e ->
                if (e == Lifecycle.Event.ON_RESUME) hasUpdate = Updater.get(ctx).hasUpdate()
            }
            lifecycleOwner.lifecycle.addObserver(obs)
            onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
        }
        LaunchedEffect(resumeTick) {
            Updater.get(ctx).checkQuietly { hasUpdate = it }
        }
        SectionCard("更新") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BadgedBox(badge = { if (hasUpdate) Badge() }) {
                    OutlinedButton(
                        enabled = activity != null,
                        onClick = { activity?.let { Updater.get(it).showDialog(it) } },
                    ) { Text("檢查更新") }
                }
                OutlinedButton(
                    enabled = activity != null,
                    onClick = { activity?.let { ReleaseNotes.show(it, R.string.release_notes) } },
                ) { Text("查看更新說明") }
            }
        }
    }

    private fun Context.findActivity(): Activity? {
        var c: Context? = this
        while (c is ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }
}
