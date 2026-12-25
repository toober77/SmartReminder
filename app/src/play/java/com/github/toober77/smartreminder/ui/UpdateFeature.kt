package com.github.toober77.smartreminder.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable

/**
 * play 發行版：不含自我更新功能的空實作。
 * 主畫面只顯示設定圖示（沒有小紅點），設定頁沒有「檢查更新」區塊。
 */
object UpdateFeature {
    @Composable
    fun SettingsIcon(resumeTick: Int) {
        Icon(Icons.Filled.Settings, contentDescription = "設定與權限")
    }

    @Composable
    fun SettingsSection(resumeTick: Int) {
        // Google Play 版由 Play 商店更新，這裡不顯示任何內容
    }
}
