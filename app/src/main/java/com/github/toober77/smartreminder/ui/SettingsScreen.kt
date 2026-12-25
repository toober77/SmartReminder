package com.github.toober77.smartreminder.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.github.toober77.smartreminder.BuildConfig
import com.github.toober77.smartreminder.alarm.Engine
import com.github.toober77.smartreminder.alarm.Prefs
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(nav: (Route) -> Unit, resumeTick: Int) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    val status = remember(resumeTick, tick) { Permissions.status(ctx) }
    var alarmClock by remember { mutableStateOf(Prefs.alarmClockMode(ctx)) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        tick++
        if (granted) scope.launch { Engine.restoreAll(app) } else Permissions.openNotificationSettings(ctx)
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("設定與權限") }, navigationIcon = { BackButton { nav(Route.Home) } })
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PermRow("通知權限", "需要允許通知，提醒才會出現在通知列。", status.notifications, "開啟") {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    Permissions.openNotificationSettings(ctx)
                }
            }
            PermRow("精準鬧鐘", "讓重新提醒準時觸發（Android 12 以上需要）。", status.exactAlarm, "允許") {
                Permissions.openExactAlarmSettings(ctx)
            }
            PermRow(
                "不受電池最佳化限制",
                "避免系統省電時延遲或略過提醒。小米、OPPO、vivo、華為等品牌可能還要在系統設定允許「自動啟動」或「背景執行」。",
                status.batteryUnrestricted,
                "設定",
            ) { Permissions.requestIgnoreBatteryOptimizations(ctx) }

            SectionCard("鬧鐘模式（最準時）") {
                SwitchRow("用系統鬧鐘排程", alarmClock) {
                    alarmClock = it
                    Prefs.setAlarmClockMode(app, it)
                    scope.launch { Engine.restoreAll(app) }
                }
                Text(
                    "一般模式在手機休眠時，系統可能把同一 App 的提醒限制成約 9 分鐘一次。開啟後改用系統鬧鐘，短間隔也準時，但狀態列會顯示鬧鐘圖示。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionCard("聲音、震動與手錶") {
                Text(
                    "每次重新提醒都會重新發出通知（響鈴＋震動），配對的手錶會跟著震。若手錶沒震，請在手錶的配套 App（Galaxy Wearable、Wear OS、小米運動健康等）允許「智慧提醒」的通知。",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(onClick = { Permissions.openChannelSettings(ctx) }) { Text("開啟「提醒通知」類別設定") }
            }

            SectionCard("快速設定磚") {
                Text(
                    "下拉通知欄 → 展開快速設定 → 點編輯（鉛筆）→ 把「智慧提醒」拖進面板。點這個磚就會打開提醒列表。",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (Permissions.canRequestAddTile()) {
                    OutlinedButton(onClick = { Permissions.requestAddTile(ctx) }) { Text("一鍵加入快速設定") }
                }
            }

            UpdateFeature.SettingsSection(resumeTick)

            Text(
                "版本 " + BuildConfig.VERSION_NAME,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PermRow(title: String, desc: String, ok: Boolean, action: String, onFix: () -> Unit) {
    SectionCard(title) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (ok) "✅ 已允許" else "⚠️ 尚未允許",
                Modifier.weight(1f),
                color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            if (!ok) FilledTonalButton(onClick = onFix) { Text(action) }
        }
        Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
