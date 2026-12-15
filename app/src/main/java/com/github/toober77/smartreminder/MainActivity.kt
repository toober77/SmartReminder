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

class MainActivity : ComponentActivity() {
    private val route = mutableStateOf<Route>(Route.Home)
    private val resumeTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleIntent(intent)
            lifecycleScope.launch { Engine.restoreAll(applicationContext) }
        }
        setContent {
            SmartReminderTheme {
                AppRoot(route.value, { route.value = it }, resumeTick.intValue)
            }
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
    }

    private fun handleIntent(i: Intent?) {
        val id = i?.getLongExtra(Nav.EXTRA_ID, -1L) ?: -1L
        route.value = when (i?.getStringExtra(Nav.EXTRA_ROUTE)) {
            Nav.ROUTE_EDIT -> if (id > 0) Route.Edit(id) else Route.Home
            Nav.ROUTE_SCHEDULE -> if (id > 0) Route.ScheduleEdit(id) else Route.Home
            else -> Route.Home
        }
    }
}

@Composable
private fun AppRoot(route: Route, nav: (Route) -> Unit, resumeTick: Int) {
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
    BackHandler(enabled = route != Route.Home) { nav(Route.Home) }
    when (route) {
        Route.Home -> ListScreen(nav, resumeTick)
        is Route.Edit -> EditScreen(route.id, nav)
        is Route.ScheduleEdit -> ScheduleScreen(route.id, nav)
        Route.Settings -> SettingsScreen(nav, resumeTick)
    }
}
