package com.github.toober77.smartreminder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.flowOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.github.toober77.smartreminder.alarm.Engine
import com.github.toober77.smartreminder.data.AppDatabase
import com.github.toober77.smartreminder.data.ruleList
import com.github.toober77.smartreminder.schedule.ScheduleText
import kotlinx.coroutines.launch
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditScreen(id: Long, nav: (Route) -> Unit, exit: () -> Unit) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val app = ctx.applicationContext
    val scope = rememberCoroutineScope()
    var title by rememberSaveable(id) { mutableStateOf("") }
    var note by rememberSaveable(id) { mutableStateOf("") }
    var loaded by rememberSaveable(id) { mutableStateOf(id == 0L) }
    var saving by rememberSaveable(id) { mutableStateOf(false) }
    var confirmDelete by rememberSaveable(id) { mutableStateOf(false) }

    LaunchedEffect(id) {
        if (!loaded) {
            val r = AppDatabase.get(app).reminderDao().get(id)
            if (r == null) {
                exit()
            } else {
                title = r.title
                note = r.note
                loaded = true
            }
        }
    }
    // 即時觀察資料庫：畫面開著時若有單次時間響掉，排程區會同步更新
    val liveFlow = remember(id) { if (id != 0L) AppDatabase.get(app).reminderDao().observe(id) else flowOf(null) }
    val live by liveFlow.collectAsStateWithLifecycle(initialValue = null)
    var seenLive by remember(id) { mutableStateOf(false) }
    LaunchedEffect(live) {
        if (live != null) seenLive = true
        else if (seenLive && id != 0L) exit() // 提醒已被完成（刪除）
    }
    val rulesText: String? = when {
        id == 0L -> "無重新提醒排程"
        live != null -> live!!.ruleList().let { if (it.isEmpty()) "沒有其他排程" else ScheduleText.describeRules(it, zone) }
        else -> null
    }
    val nextAt: Long? = live?.nextTriggerAt
    val canSave = loaded && !saving && (title.isNotBlank() || note.isNotBlank())

    fun save(then: (Long) -> Unit) {
        saving = true
        scope.launch {
            val t = title.trim().ifBlank { "提醒" }
            val rid = if (id == 0L) Engine.create(app, t, note) else {
                Engine.updateContent(app, id, t, note)
                id
            }
            then(rid)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (id == 0L) "新增提醒" else "編輯提醒") },
                navigationIcon = { BackButton { exit() } },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("標題") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("內容／備註") },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "儲存後會在通知列顯示一則常駐提醒；點通知可以回到這裡修改內容。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SectionCard("重新提醒排程") {
                if (rulesText != null) Text(rulesText!!, style = MaterialTheme.typography.bodyMedium)
                nextAt?.let { Text("下次提醒：" + ScheduleText.dateTime(it, zone), style = MaterialTheme.typography.bodySmall) }
                Button(onClick = { save { nav(Route.ScheduleEdit(it)) } }, enabled = canSave, modifier = Modifier.fillMaxWidth()) {
                    Text("設定重新提醒排程")
                }
                Hint("會先儲存上面的內容，再進入排程設定。")
            }
            OutlinedButton(onClick = { save { exit() } }, enabled = canSave, modifier = Modifier.fillMaxWidth()) {
                Text("儲存")
            }
            if (id != 0L && loaded) {
                TextButton(
                    onClick = { confirmDelete = true },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("刪除提醒") }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("刪除提醒？") },
            text = { Text("「" + title.ifBlank { "提醒" } + "」會被永久刪除，通知與排程也會一併移除。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    saving = true
                    scope.launch {
                        Engine.delete(app, id)
                        exit()
                    }
                }) { Text("刪除") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
