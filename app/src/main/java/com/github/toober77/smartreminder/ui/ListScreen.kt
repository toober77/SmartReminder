package com.github.toober77.smartreminder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.toober77.appupdater.compose.UpdateIconButton
import com.github.toober77.smartreminder.alarm.Engine
import com.github.toober77.smartreminder.data.AppDatabase
import com.github.toober77.smartreminder.data.Reminder
import com.github.toober77.smartreminder.data.ruleList
import com.github.toober77.smartreminder.schedule.DoneRetention
import com.github.toober77.smartreminder.schedule.ScheduleText
import kotlinx.coroutines.launch
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListScreen(nav: (Route) -> Unit, resumeTick: Int) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext
    val scope = rememberCoroutineScope()
    val flow = remember { AppDatabase.get(ctx).reminderDao().observeAll() }
    val items by flow.collectAsStateWithLifecycle(initialValue = null)
    val status = remember(resumeTick) { Permissions.status(ctx) }
    val zone = remember { ZoneId.systemDefault() }
    var confirmDelete by remember { mutableStateOf<Reminder?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("智慧提醒") },
                actions = {
                    IconButton(onClick = { nav(Route.Settings) }) {
                        Icon(Icons.Filled.Settings, contentDescription = "設定與權限")
                    }
                    // v1.0.10：AppUpdater 的更新入口（system_update 圖示，有新版時右上角小紅點），點擊開啟更新視窗
                    UpdateIconButton()
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { nav(Route.Edit(0)) },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("新增提醒") },
            )
        },
    ) { pad ->
        val list = items
        val active = list.orEmpty().filter { it.active }
        val done = list.orEmpty().filterNot { it.active }
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!status.allGood) item { PermissionWarning(status) { nav(Route.Settings) } }
            if (list != null && list.isEmpty()) {
                item {
                    Text(
                        "還沒有提醒。按右下角「新增提醒」建立第一則，它會常駐在通知列，直到你按「完成」。",
                        Modifier.padding(top = 24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(active, key = { it.id }) { r ->
                ReminderCard(
                    r, zone,
                    onEdit = { nav(Route.Edit(r.id)) },
                    onSchedule = { nav(Route.ScheduleEdit(r.id)) },
                    onDone = { scope.launch { Engine.complete(app, r.id) } },
                    onReactivate = {},
                    onDelete = { confirmDelete = r },
                )
            }
            if (done.isNotEmpty()) {
                item {
                    Text("已完成", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                }
                items(done, key = { it.id }) { r ->
                    ReminderCard(
                        r, zone,
                        onEdit = { nav(Route.Edit(r.id)) },
                        onSchedule = { nav(Route.ScheduleEdit(r.id)) },
                        onDone = {},
                        onReactivate = { scope.launch { Engine.reactivate(app, r.id) } },
                        onDelete = { confirmDelete = r },
                    )
                }
            }
        }
    }

    confirmDelete?.let { r ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("刪除提醒？") },
            text = { Text("「" + r.title.ifBlank { "提醒" } + "」會被永久刪除。") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { Engine.delete(app, r.id) }
                    confirmDelete = null
                }) { Text("刪除") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun PermissionWarning(status: PermStatus, onFix: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp).fillMaxWidth()) {
            Text("提醒可能無法準時出現", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
            val issues = buildList {
                if (!status.notifications) add("通知權限未開啟")
                if (!status.exactAlarm) add("未允許精準鬧鐘")
                if (!status.batteryUnrestricted) add("仍受電池最佳化限制")
            }
            Text(issues.joinToString("、"), color = MaterialTheme.colorScheme.onErrorContainer)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onFix) { Text("前往設定") }
            }
        }
    }
}

@Composable
private fun ReminderCard(
    r: Reminder,
    zone: ZoneId,
    onEdit: () -> Unit,
    onSchedule: () -> Unit,
    onDone: () -> Unit,
    onReactivate: () -> Unit,
    onDelete: () -> Unit,
) {
    ElevatedCard(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                r.title.ifBlank { "提醒" },
                style = MaterialTheme.typography.titleMedium,
                color = if (r.active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (r.note.isNotBlank()) {
                Text(r.note, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(6.dp))
            Text(ScheduleText.describeRules(r.ruleList(), zone), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            if (r.active) {
                r.nextTriggerAt?.let {
                    Text("下次提醒：" + ScheduleText.dateTime(it, zone), style = MaterialTheme.typography.bodySmall)
                }
            } else {
                r.doneAt?.let {
                    Text("完成於 " + ScheduleText.dateTime(it, zone), style = MaterialTheme.typography.bodySmall)
                }
                r.doneAt?.let {
                    val h = DoneRetention.hoursLeft(it, System.currentTimeMillis())
                    Text(
                        if (h > 0) "約 " + h + " 小時後自動刪除" else "即將自動刪除",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (r.active) {
                    TextButton(onClick = onDelete) { Text("刪除") }
                    TextButton(onClick = onSchedule) { Text("排程") }
                    TextButton(onClick = onEdit) { Text("編輯") }
                    FilledTonalButton(onClick = onDone) { Text("完成") }
                } else {
                    TextButton(onClick = onDelete) { Text("刪除") }
                    FilledTonalButton(onClick = onReactivate) { Text("重新啟用") }
                }
            }
        }
    }
}
