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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.github.toober77.smartreminder.data.toSchedule
import com.github.toober77.smartreminder.schedule.Schedule
import com.github.toober77.smartreminder.schedule.ScheduleCalculator
import com.github.toober77.smartreminder.schedule.ScheduleMode
import com.github.toober77.smartreminder.schedule.ScheduleText
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@Composable
fun ScheduleScreen(id: Long, nav: (Route) -> Unit) {
    val ctx = LocalContext.current
    var reminder by remember(id) { mutableStateOf<Reminder?>(null) }
    LaunchedEffect(id) {
        val r = AppDatabase.get(ctx.applicationContext).reminderDao().get(id)
        if (r == null) nav(Route.Home) else reminder = r
    }
    val r = reminder
    if (r == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else {
        ScheduleEditor(r, nav)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ScheduleEditor(r: Reminder, nav: (Route) -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    val init = remember(r.id) { r.toSchedule() }
    val initHours = init.intervalMinutes >= 60 && init.intervalMinutes % 60 == 0

    var mode by remember { mutableStateOf(init.mode) }
    var onceAt by remember { mutableLongStateOf(init.onceAt?.takeIf { it > System.currentTimeMillis() } ?: defaultOnce(zone)) }
    var intervalText by remember { mutableStateOf((if (initHours) init.intervalMinutes / 60 else init.intervalMinutes).toString()) }
    var hours by remember { mutableStateOf(initHours) }
    var times by remember { mutableStateOf(init.dailyTimes.distinct().sorted().ifEmpty { listOf(9 * 60) }) }
    var weekdays by remember { mutableIntStateOf(init.weekdays) }
    var useWindow by remember { mutableStateOf(init.hasWindow) }
    var wStart by remember { mutableIntStateOf(init.windowStart ?: (9 * 60)) }
    var wEnd by remember { mutableIntStateOf(init.windowEnd ?: (18 * 60)) }
    var useEnd by remember { mutableStateOf(init.endEpochDay != null) }
    var endDay by remember { mutableStateOf(init.endEpochDay?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now(zone).plusDays(7)) }
    var saving by remember { mutableStateOf(false) }

    val intervalMinutes = (intervalText.toIntOrNull() ?: 0) * (if (hours) 60 else 1)
    val repeating = mode == ScheduleMode.INTERVAL || mode == ScheduleMode.DAILY_TIMES
    val schedule = Schedule(
        mode = mode,
        onceAt = if (mode == ScheduleMode.ONCE) onceAt else null,
        intervalMinutes = intervalMinutes.coerceAtLeast(Schedule.MIN_INTERVAL_MINUTES),
        dailyTimes = times,
        weekdays = weekdays,
        windowStart = if (mode == ScheduleMode.INTERVAL && useWindow) wStart else null,
        windowEnd = if (mode == ScheduleMode.INTERVAL && useWindow) wEnd else null,
        endEpochDay = if (repeating && useEnd) endDay.toEpochDay() else null,
    )
    val now = System.currentTimeMillis()
    val error: String? = when {
        mode == ScheduleMode.ONCE && onceAt <= now -> "這個時間已經過了，請選未來的時間。"
        mode == ScheduleMode.INTERVAL && intervalMinutes < Schedule.MIN_INTERVAL_MINUTES -> "間隔至少 1 分鐘。"
        mode == ScheduleMode.DAILY_TIMES && times.isEmpty() -> "請至少加一個時間點。"
        repeating && (weekdays and Schedule.ALL_DAYS) == 0 -> "請至少選一天。"
        else -> null
    }
    val preview = remember(schedule, error) {
        if (error != null) emptyList() else ScheduleCalculator.upcoming(schedule, now, now, zone, 5)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("重新提醒排程") },
                navigationIcon = { BackButton { nav(Route.Home) } },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(r.title.ifBlank { "提醒" }, style = MaterialTheme.typography.titleMedium)

            SectionCard("重新提醒方式") {
                ModeOption("不自動重新提醒", "只常駐在通知列", mode == ScheduleMode.NONE) { mode = ScheduleMode.NONE }
                ModeOption("單次", "在指定的日期時間提醒一次", mode == ScheduleMode.ONCE) { mode = ScheduleMode.ONCE }
                ModeOption("每隔一段時間", "例如每 30 分鐘、每 2 小時", mode == ScheduleMode.INTERVAL) { mode = ScheduleMode.INTERVAL }
                ModeOption("每天固定時間", "例如 09:00、13:00、20:00", mode == ScheduleMode.DAILY_TIMES) { mode = ScheduleMode.DAILY_TIMES }
            }

            when (mode) {
                ScheduleMode.ONCE -> SectionCard("提醒時間") {
                    val odt = Instant.ofEpochMilli(onceAt).atZone(zone)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            pickDate(ctx, odt.toLocalDate()) { d ->
                                onceAt = d.atTime(odt.toLocalTime()).atZone(zone).toInstant().toEpochMilli()
                            }
                        }) { Text(ScheduleText.date(odt.toLocalDate().toEpochDay())) }
                        OutlinedButton(onClick = {
                            pickTime(ctx, odt.hour * 60 + odt.minute) { m ->
                                onceAt = odt.toLocalDate().atTime(m / 60, m % 60).atZone(zone).toInstant().toEpochMilli()
                            }
                        }) { Text(ScheduleText.tod(odt.hour * 60 + odt.minute)) }
                    }
                }

                ScheduleMode.INTERVAL -> SectionCard("間隔") {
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
                        listOf(5 to "5 分", 10 to "10 分", 15 to "15 分", 30 to "30 分", 60 to "1 小時", 120 to "2 小時", 180 to "3 小時")
                            .forEach { (m, label) ->
                                AssistChip(onClick = {
                                    if (m >= 60) {
                                        hours = true; intervalText = (m / 60).toString()
                                    } else {
                                        hours = false; intervalText = m.toString()
                                    }
                                }, label = { Text(label) })
                            }
                    }
                    Hint("從儲存當下開始計時。手機休眠時系統可能把短間隔延到約 9 分鐘一次；需要更準請在設定開「鬧鐘模式」。")
                }

                ScheduleMode.DAILY_TIMES -> SectionCard("時間點") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        times.forEach { t ->
                            InputChip(
                                selected = false,
                                onClick = { pickTime(ctx, t) { nt -> times = (times - t + nt).distinct().sorted() } },
                                label = { Text(ScheduleText.tod(t)) },
                                trailingIcon = {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "移除",
                                        modifier = Modifier.size(18.dp).clickable { times = times - t },
                                    )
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

                ScheduleMode.NONE -> Unit
            }

            if (repeating) {
                SectionCard("星期") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (0..6).forEach { i ->
                            val bit = 1 shl i
                            FilterChip(
                                selected = (weekdays and bit) != 0,
                                onClick = { weekdays = weekdays xor bit },
                                label = { Text(ScheduleText.DAY_NAMES[i]) },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(onClick = { weekdays = Schedule.ALL_DAYS }, label = { Text("每天") })
                        AssistChip(onClick = { weekdays = Schedule.WEEKDAYS }, label = { Text("平日") })
                        AssistChip(onClick = { weekdays = Schedule.WEEKEND }, label = { Text("週末") })
                    }
                }
                if (mode == ScheduleMode.INTERVAL) {
                    SectionCard("生效時段") {
                        SwitchRow("只在特定時段內提醒", useWindow) { useWindow = it }
                        if (useWindow) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { pickTime(ctx, wStart) { wStart = it } }) { Text("從 " + ScheduleText.tod(wStart)) }
                                OutlinedButton(onClick = { pickTime(ctx, wEnd) { wEnd = it } }) { Text("到 " + ScheduleText.tod(wEnd)) }
                            }
                            Hint("可跨午夜（例如 22:00 到 06:00）。進入時段時會先提醒一次，之後照間隔提醒。")
                        }
                    }
                }
                SectionCard("結束日期") {
                    SwitchRow("設定結束日期", useEnd) { useEnd = it }
                    if (useEnd) {
                        OutlinedButton(onClick = { pickDate(ctx, endDay) { endDay = it } }) {
                            Text("到 " + ScheduleText.date(endDay.toEpochDay()) + "（含當天）")
                        }
                    }
                }
            }

            SectionCard("預覽") {
                when {
                    error != null -> Text(error, color = MaterialTheme.colorScheme.error)
                    mode == ScheduleMode.NONE -> Text("不會自動重新提醒；通知會一直常駐，直到你按「完成」。")
                    preview.isEmpty() -> Text("依目前設定沒有下一次提醒（可能已超過結束日期）。")
                    else -> {
                        Text(ScheduleText.describe(schedule, zone), style = MaterialTheme.typography.bodySmall)
                        preview.forEach { Text("• " + ScheduleText.dateTime(it, zone)) }
                    }
                }
            }

            Button(
                onClick = {
                    saving = true
                    scope.launch {
                        Engine.updateSchedule(app, r.id, schedule)
                        nav(Route.Home)
                    }
                },
                enabled = error == null && !saving,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("儲存排程") }

            if (mode != ScheduleMode.NONE && !Permissions.status(ctx).exactAlarm) {
                Text(
                    "尚未允許「精準鬧鐘」，提醒可能延遲。可到主畫面右上角的設定開啟。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun ModeOption(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick, role = Role.RadioButton).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun defaultOnce(zone: ZoneId): Long {
    val t = LocalDateTime.now(zone).plusHours(1).withSecond(0).withNano(0)
    val rounded = t.withMinute(0).plusMinutes(((t.minute + 4) / 5 * 5).toLong())
    return rounded.atZone(zone).toInstant().toEpochMilli()
}

private fun pickTime(ctx: Context, initial: Int, onPick: (Int) -> Unit) {
    TimePickerDialog(ctx, { _, h, m -> onPick(h * 60 + m) }, initial / 60, initial % 60, true).show()
}

private fun pickDate(ctx: Context, initial: LocalDate, onPick: (LocalDate) -> Unit) {
    DatePickerDialog(ctx, { _, y, mo, d -> onPick(LocalDate.of(y, mo + 1, d)) }, initial.year, initial.monthValue - 1, initial.dayOfMonth)
        .apply { datePicker.minDate = System.currentTimeMillis() - 1000 }
        .show()
}
