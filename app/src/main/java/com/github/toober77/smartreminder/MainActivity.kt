package com.github.toober77.smartreminder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.github.toober77.smartreminder.alarm.Engine
import com.github.toober77.smartreminder.ui.EditScreen
import com.github.toober77.smartreminder.ui.ListScreen
import com.github.toober77.smartreminder.ui.Route
import com.github.toober77.smartreminder.ui.ScheduleScreen
import com.github.toober77.smartreminder.ui.SettingsScreen
import com.github.toober77.smartreminder.ui.SmartReminderTheme
import kotlinx.coroutines.launch

open class MainActivity : ComponentActivity() {
    /** 從通知開啟時為 true：儲存或返回就直接離開 App，不回到列表。 */
    protected open val fromNotification = false
    /** 系統捷徑開啟時為 true：一律顯示空白的新增提醒頁，忽略 intent 內的路由與 id。 */
    protected open val forceNewReminder = false
    private val route = mutableStateOf<Route>(Route.Home)
    private val resumeTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleIntent(intent)
            // v1.0.5：冷啟動後的 onResume() 會補回通知，這裡不再重複呼叫，避免短時間內連貼兩輪通知被系統限流丟掉
        }
        setContent {
            SmartReminderTheme {
                AppRoot(route.value, { route.value = it }, resumeTick.intValue, fromNotification) { finishAndRemoveTask() }
            }
        }
        // v1.0.9：更新說明。只在 MainActivity 本身（從桌面圖示開啟）呼叫；
        // 從通知開啟的 NotificationEditActivity、捷徑開啟的 AddReminderShortcutActivity 是子類別，不顯示。
        // lib 另外只在 ACTION_MAIN + CATEGORY_LAUNCHER 且更新後第一次開啟時才顯示。
        if (javaClass == MainActivity::class.java) {
            // 只在從桌面圖示開啟主畫面時安靜檢查更新（每天最多一次），不在通知、捷徑或背景檢查
            if (savedInstanceState == null && !fromNotification &&
                intent?.action == Intent.ACTION_MAIN && intent?.hasCategory(Intent.CATEGORY_LAUNCHER) == true) {
                com.github.toober77.appupdater.Updater.get(this).checkQuietly { }
            }
            com.github.toober77.appupdater.ReleaseNotes.showIfLaunchedFromLauncher(this, savedInstanceState, R.string.release_notes)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        resumeTick.intValue++
        // 回到前景時安靜地補回通知（alert = false 不重新響鈴），確保通知都在
        lifecycleScope.launch { Engine.restoreAll(applicationContext) }
    }

    private fun handleIntent(i: Intent?) {
        if (forceNewReminder) {
            route.value = Route.Edit(ShortcutIntents.shortcutRoute())
            return
        }
        val id = i?.getLongExtra(Nav.EXTRA_ID, -1L) ?: -1L
        route.value = when (i?.getStringExtra(Nav.EXTRA_ROUTE)) {
            Nav.ROUTE_EDIT -> if (id > 0) Route.Edit(id) else Route.Home
            Nav.ROUTE_SCHEDULE -> if (id > 0) Route.ScheduleEdit(id) else Route.Home
            else -> Route.Home
        }
    }
}

@Composable
private fun AppRoot(route: Route, nav: (Route) -> Unit, resumeTick: Int, fromNotification: Boolean, exitApp: () -> Unit) {
    val exitToList: () -> Unit = if (fromNotification) exitApp else ({ nav(Route.Home) })
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scope.launch { Engine.restoreAll(ctx.applicationContext) }
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    BackHandler(enabled = fromNotification || route != Route.Home) { exitToList() }
    when (route) {
        Route.Home -> ListScreen(nav, resumeTick)
        is Route.Edit -> EditScreen(route.id, nav, exitToList)
        is Route.ScheduleEdit -> ScheduleScreen(route.id, nav, exitToList)
        Route.Settings -> SettingsScreen(nav, resumeTick)
    }
}
