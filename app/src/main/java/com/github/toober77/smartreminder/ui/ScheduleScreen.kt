package com.github.toober77.smartreminder.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.github.toober77.smartreminder.alarm.Engine
import com.github.toober77.smartreminder.data.AppDatabase
import com.github.toober77.smartreminder.data.Reminder
import com.github.toober77.smartreminder.data.ruleList
import com.github.toober77.smartreminder.schedule.DefaultTimes
import com.github.toober77.smartreminder.schedule.RuleCalculator
import com.github.toober77.smartreminder.schedule.RuleCleanup
import com.github.toober77.smartreminder.schedule.RuleType
import com.github.toober77.smartreminder.schedule.Schedule
import com.github.toober77.smartreminder.schedule.ScheduleRule
import com.github.toober77.smartreminder.schedule.ScheduleText
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun ScheduleScreen(id: Long, nav: (Route) -> Unit, exit: () -> Unit) {
    val ctx = LocalContext.current
    var reminder by remember(id) { mutableStateOf<Reminder?>(null) }
    LaunchedEffect(id) {
        val r = AppDatabase.get(ctx.applicationContext).reminderDao().get(id)
        if (r == null) exit() else reminder = r
    }
    val r = reminder
    if (r == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else {
        RuleListEditor(r, exit)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleListEditor(r: Reminder, exit: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    val rules = remember(r.id) { mutableStateListOf<ScheduleRule>().apply { addAll(r.ruleList()) } }
    var editing by rememberSaveable(r.id) { mutableStateOf<Long?>(null) } // 規則 id；-1 = 新增
    // 上次與資料庫同步時的規則，用來判斷畫面開著時是否有單次時間剛好響掉
    var baseRules by remember(r.id) { mutableStateOf(r.ruleList()) }
    val liveFlow = remember(r.id) { AppDatabase.get(app).reminderDao().observe(r.id) }
    val live by liveFlow.collectAsStateWithLifecycle(initialValue = r)
    LaunchedEffect(live?.rules) {
        val cur = live ?: return@LaunchedEffect
        val db = cur.ruleList()
        if (db == baseRules) return@LaunchedEffect
        val merged = RuleCleanup.reconcile(baseRules, db, rules.toList())
        rules.clear()
        rules.addAll(merged)
        baseRules = db
    }
    var seenLive by remember(r.id) { mutableStateOf(false) }
    LaunchedEffect(live) {
        if (live != null) seenLive = true
        else if (seenLive) exit() // 提醒已被完成（刪除）
    }
    var newType by rememberSaveable(r.id) { mutableStateOf(RuleType.TIMES.name) }
    var adding by rememberSaveable(r.id) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    val editKey = editing
    val editIndex = when {
        editKey == null -> null
        editKey == -1L -> -1
        else -> rules.indexOfFirst { it.id == editKey }.takeIf { it >= 0 }
    }
    LaunchedEffect(editKey, editIndex) { if (editKey != null && editIndex == null) editing = null } // 正在編輯的規則已響完被移除
    if (editIndex != null) {
        val initial = if (editIndex >= 0) rules[editIndex] else null
        RuleEditor(
            initial = initial,
            newType = RuleType.valueOf(newType),
            newId = ((rules + baseRules).maxOfOrNull { it.id } ?: 0L) + 1,
            onCancel = { editing = null },
            onSave = { rule ->
                if (editIndex >= 0) rules[editIndex] = rule else rules.add(rule)
                editing = null
            },
        )
        return
    }

    val now = System.currentTimeMillis()
    val preview = RuleCalculator.upcoming(rules.toList(), now, zone, 5)

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("重新提醒排程") }, navigationIcon = { BackButton(exit) })
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(r.title.ifBlank { "提醒" }, style = MaterialTheme.typography.titleMedium)
            if (rules.isEmpty()) {
                Text(
                    "無重新提醒排程：通知會一直常駐，但不會定時重新提醒，直到你按「完成」。按「＋ 新增排程」可加入。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            rules.forEachIndexed { i, rule ->
                RuleCard(rule, zone, onClick = { editing = rule.id }, onDelete = { rules.removeAt(i) })
            }
            OutlinedButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("新增排程")
            }

            SectionCard("預覽") {
                when {
                    rules.isEmpty() -> Text("無重新提醒排程，不會定時重新提醒。")
                    preview.isEmpty() -> Text("依目前設定沒有下一次提醒（可能已超過結束日期）。")
                    else -> preview.forEach { Text("• " + ScheduleText.dateTime(it, zone)) }
                }
            }

            Button(
                onClick = {
                    saving = true
                    scope.launch {
                        Engine.updateRules(app, r.id, rules.toList(), baseRules)
                        exit()
                    }
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("儲存排程") }

            if (rules.isNotEmpty() && !Permissions.status(ctx).exactAlarm) {
                Text(
                    "尚未允許「精準鬧鐘」，提醒可能延遲。可到主畫面右上角的設定開啟。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }

    if (adding) {
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("新增排程") },
            text = {
                Column {
                    TextButton(onClick = { adding = false; editing = -1L; newType = RuleType.TIMES.name }) { Text("固定時間（例如 09:00、22:00）") }
                    TextButton(onClick = { adding = false; editing = -1L; newType = RuleType.INTERVAL.name }) { Text("每隔一段時間（例如每 30 分鐘）") }
                    TextButton(onClick = { adding = false; editing = -1L; newType = RuleType.AT.name }) { Text("指定日期時間") }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { adding = false }) { Text("取消") } },
        )
    }
}


@Composable
private fun RuleCard(rule: ScheduleRule, zone: ZoneId, onClick: () -> Unit, onDelete: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(ScheduleText.describeRule(rule, zone), style = MaterialTheme.typography.bodyLarge)
                val next = RuleCalculator.next(rule, System.currentTimeMillis(), zone)
                Text(
                    when {
                        next == null -> "沒有下一次"
                        else -> "下次：" + ScheduleText.dateTime(next, zone)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "刪除這條排程") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RuleEditor(initial: ScheduleRule?, newType: RuleType, newId: Long, onCancel: () -> Unit, onSave: (ScheduleRule) -> Unit) {
    val ctx = LocalContext.current
    val zone = remember { ZoneId.systemDefault() }
    BackHandler(onBack = onCancel)
    val type = initial?.type ?: newType
    val defaultT = remember { Instant.ofEpochMilli(DefaultTimes.nextRoundHour(System.currentTimeMillis(), zone)).atZone(zone) }

    var repeat by rememberSaveable { mutableStateOf(initial?.repeat ?: false) }
    var times by rememberSaveable { mutableStateOf(initial?.cleanTimes()?.ifEmpty { null } ?: listOf(defaultT.hour * 60 + defaultT.minute)) }
    var onceAt by rememberSaveable {
        mutableStateOf(initial?.onceAt?.takeIf { it > System.currentTimeMillis() } ?: DefaultTimes.nextRoundHour(System.currentTimeMillis(), zone))
    }
    val initHours = initial != null && initial.intervalMinutes >= 60 && initial.intervalMinutes % 60 == 0
    var intervalText by rememberSaveable { mutableStateOf(initial?.let { (if (initHours) it.intervalMinutes / 60 else it.intervalMinutes).toString() } ?: "30") }
    var hours by rememberSaveable { mutableStateOf(initHours) }
    var weekdays by rememberSaveable { mutableStateOf(initial?.weekdays ?: Schedule.ALL_DAYS) }
    var useWindow by rememberSaveable { mutableStateOf(initial?.hasWindow ?: false) }
    var wStart by rememberSaveable { mutableStateOf(initial?.windowStart ?: (9 * 60)) }
    var wEnd by rememberSaveable { mutableStateOf(initial?.windowEnd ?: (18 * 60)) }
    var useEnd by rememberSaveable { mutableStateOf(initial?.endEpochDay != null) }
    var endDay by rememberSaveable { mutableStateOf(initial?.endEpochDay ?: LocalDate.now(zone).plusDays(7).toEpochDay()) }

    val intervalMinutes = (intervalText.toIntOrNull() ?: 0) * (if (hours) 60 else 1)
    val error: String? = when {
        type == RuleType.AT && onceAt <= System.currentTimeMillis() -> "這個時間已經過了，請選未來的時間。"
        type == RuleType.TIMES && times.isEmpty() -> "請至少加一個時間點。"
        type == RuleType.INTERVAL && intervalMinutes < Schedule.MIN_INTERVAL_MINUTES -> "間隔至少 1 分鐘。"
        type != RuleType.AT && (weekdays and Schedule.ALL_DAYS) == 0 -> "請至少選一天。"
        else -> null
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(if (initial == null) "新增排程" else "編輯排程") }, navigationIcon = { BackButton(onCancel) }) },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (type != RuleType.AT) {
                SectionCard("重複方式") {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(selected = !repeat, onClick = { repeat = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("單次") }
                        SegmentedButton(selected = repeat, onClick = { repeat = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("重複") }
                    }
                    Hint(
                        if (type == RuleType.TIMES) {
                            if (!repeat) "每個時間點只在下一次出現時提醒一次，全部提醒完就停止（通知仍會常駐，直到按「完成」）。"
                            else "每天（或指定的星期）在這些時間重複提醒。"
                        } else {
                            if (!repeat) "只在下一次間隔到時提醒一次，之後停止。"
                            else "一直每隔這段時間提醒。"
                        },
                    )
                }
            }

            when (type) {
                RuleType.TIMES -> SectionCard("時間點") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        times.forEach { t ->
                            InputChip(
                                selected = false,
                                onClick = { pickTime(ctx, t) { nt -> times = (times - t + nt).distinct().sorted() } },
                                label = { Text(ScheduleText.tod(t)) },
                                trailingIcon = {
                                    Icon(Icons.Filled.Close, contentDescription = "移除", modifier = Modifier.size(18.dp).clickable { times = times - t })
                                },
                            )
                        }
                    }
                    OutlinedButton(onClick = { pickTime(ctx, 12 * 60) { nt -> times = (times + nt).distinct().sorted() } }) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("新增時間點")
                    }
                }
                RuleType.INTERVAL -> SectionCard("間隔") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = intervalText,
                            onValueChange = { v -> intervalText = v.filter { it.isDigit() }.take(4) },
                            label = { Text("每") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(110.dp),
                        )
                        FilterChip(selected = !hours, onClick = { hours = false }, label = { Text("分鐘") })
                        FilterChip(selected = hours, onClick = { hours = true }, label = { Text("小時") })
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5 to "5 分", 10 to "10 分", 15 to "15 分", 30 to "30 分", 60 to "1 小時", 120 to "2 小時", 180 to "3 小時").forEach { (m, label) ->
                            AssistChip(onClick = {
                                if (m >= 60) { hours = true; intervalText = (m / 60).toString() } else { hours = false; intervalText = m.toString() }
                            }, label = { Text(label) })
                        }
                    }
                    SwitchRow("只在特定時段內提醒", useWindow) { useWindow = it }
                    if (useWindow) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { pickTime(ctx, wStart) { wStart = it } }) { Text("從 " + ScheduleText.tod(wStart)) }
                            OutlinedButton(onClick = { pickTime(ctx, wEnd) { wEnd = it } }) { Text("到 " + ScheduleText.tod(wEnd)) }
                        }
                        Hint("可跨午夜（例如 22:00 到 06:00）。")
                    }
                    Hint("從儲存當下開始計時。")
                }
                RuleType.AT -> SectionCard("提醒時間") {
                    val odt = Instant.ofEpochMilli(onceAt).atZone(zone)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            pickDate(ctx, odt.toLocalDate()) { d -> onceAt = d.atTime(odt.toLocalTime()).atZone(zone).toInstant().toEpochMilli() }
                        }) { Text(ScheduleText.date(odt.toLocalDate().toEpochDay())) }
                        OutlinedButton(onClick = {
                            pickTime(ctx, odt.hour * 60 + odt.minute) { m -> onceAt = odt.toLocalDate().atTime(m / 60, m % 60).atZone(zone).toInstant().toEpochMilli() }
                        }) { Text(ScheduleText.tod(odt.hour * 60 + odt.minute)) }
                    }
                }
            }

            if (type != RuleType.AT) {
                SectionCard("星期") {
                    // 由星期日開始：日、一、二、三、四、五、六。bit 仍是 bit0=週一 … bit6=週日，資料不變。
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ScheduleText.WEEK_ORDER.forEach { i ->
                            val bit = 1 shl i
                            DayToggle(
                                label = ScheduleText.DAY_NAMES[i],
                                selected = (weekdays and bit) != 0,
                                onClick = { weekdays = weekdays xor bit },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(onClick = { weekdays = Schedule.ALL_DAYS }, label = { Text("每天") })
                        AssistChip(onClick = { weekdays = Schedule.WEEKDAYS }, label = { Text("平日") })
                        AssistChip(onClick = { weekdays = Schedule.WEEKEND }, label = { Text("週末") })
                    }
                }
            }
            if (type != RuleType.AT) {
                SectionCard("結束日期") {
                    SwitchRow("設定結束日期", useEnd) { useEnd = it }
                    if (useEnd) {
                        OutlinedButton(onClick = { pickDate(ctx, LocalDate.ofEpochDay(endDay)) { endDay = it.toEpochDay() } }) {
                            Text("到 " + ScheduleText.date(endDay) + "（含當天）")
                        }
                    }
                }
            }

            if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
            Button(
                onClick = {
                    val base = initial ?: ScheduleRule(id = newId, type = type)
                    onSave(
                        base.copy(
                            type = type,
                            repeat = if (type == RuleType.AT) false else repeat,
                            times = if (type == RuleType.TIMES) times else emptyList(),
                            onceAt = if (type == RuleType.AT) onceAt else null,
                            intervalMinutes = intervalMinutes.coerceAtLeast(Schedule.MIN_INTERVAL_MINUTES),
                            weekdays = weekdays,
                            windowStart = if (type == RuleType.INTERVAL && useWindow) wStart else null,
                            windowEnd = if (type == RuleType.INTERVAL && useWindow) wEnd else null,
                            endEpochDay = if (type != RuleType.AT && useEnd) endDay else null,
                        ),
                    )
                },
                enabled = error == null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("確定") }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun pickTime(ctx: Context, initial: Int, onPick: (Int) -> Unit) {
    TimePickerDialog(ctx, { _, h, m -> onPick(h * 60 + m) }, initial / 60, initial % 60, true).show()
}

private fun pickDate(ctx: Context, initial: LocalDate, onPick: (LocalDate) -> Unit) {
    DatePickerDialog(ctx, { _, y, mo, d -> onPick(LocalDate.of(y, mo + 1, d)) }, initial.year, initial.monthValue - 1, initial.dayOfMonth)
        .apply { datePicker.minDate = System.currentTimeMillis() - 1000 }
        .show()
}

/** 小尺寸的星期切換鈕：等寬排在同一排，窄螢幕也不折行。 */
@Composable
private fun DayToggle(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val bg = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val border = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.outline
    Box(
        modifier
            .height(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(8.dp))
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() }),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = fg, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelLarge)
    }
}
