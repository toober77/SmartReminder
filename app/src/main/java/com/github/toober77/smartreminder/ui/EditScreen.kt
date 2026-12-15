package com.github.toober77.smartreminder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
    var rulesText by rememberSaveable(id) { mutableStateOf<String?>(null) }
    var nextAt by rememberSaveable(id) { mutableStateOf<Long?>(null) }
    LaunchedEffect(id, loaded) {
        if (id != 0L) {
            AppDatabase.get(app).reminderDao().get(id)?.let {
                rulesText = ScheduleText.describeRules(it.ruleList(), zone)
                nextAt = it.nextTriggerAt
            }
        } else {
            rulesText = "新提醒預設：單次，下一個整點提醒一次"
        }
    }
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
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
