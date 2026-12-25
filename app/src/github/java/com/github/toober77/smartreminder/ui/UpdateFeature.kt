package com.github.toober77.smartreminder.ui

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.github.toober77.smartreminder.update.UpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * github 發行版的更新功能入口（v1.0.8）。play 發行版在 src/play 提供相同簽章的空實作。
 * main 的畫面只呼叫這裡，不含任何更新邏輯。
 */
object UpdateFeature {
    /** 主畫面右上角設定圖示：背景靜默自動檢查（每天最多一次），有新版本時顯示小紅點。 */
    @Composable
    fun SettingsIcon(resumeTick: Int) {
        val app = LocalContext.current.applicationContext
        var hasUpdate by remember { mutableStateOf(UpdateChecker.hasUpdate(app)) }
        LaunchedEffect(resumeTick) {
            withContext(Dispatchers.IO) { UpdateChecker.autoCheck(app) }
            hasUpdate = UpdateChecker.hasUpdate(app)
        }
        BadgedBox(badge = { if (hasUpdate) Badge() }) {
            Icon(Icons.Filled.Settings, contentDescription = if (hasUpdate) "設定與權限（有新版本）" else "設定與權限")
        }
    }

    /** 設定頁的「檢查更新」區塊。 */
    @Composable
    fun SettingsSection(resumeTick: Int) {
        UpdateSection(resumeTick)
    }
}
