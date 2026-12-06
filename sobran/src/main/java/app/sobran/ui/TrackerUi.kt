@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.sobran.ui

import app.sobran.data.L

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sobran.AppVm
import app.sobran.data.BreachMode
import app.sobran.data.Colour
import app.sobran.data.Dates
import app.sobran.data.Day
import app.sobran.data.DayResult
import app.sobran.data.DayType
import app.sobran.data.Engine
import app.sobran.data.Habit
import app.sobran.data.HabitType
import app.sobran.data.Logic
import app.sobran.data.Mark
import app.sobran.data.Mission
import app.sobran.data.MissionResult
import app.sobran.data.Objective
import app.sobran.data.Store
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.math.roundToInt

private val RU = java.util.Locale.forLanguageTag("ru-RU")
private val dayFmt = DateTimeFormatter.ofPattern("EEEE, d MMMM", RU)

fun colourOf(c: Colour): Color = when (c) {
    Colour.GREEN, Colour.GREEN_R -> Palette.green
    Colour.BLUE -> Palette.blue
    Colour.RED -> Palette.red
    Colour.NEUTRAL -> Palette.grey
    Colour.MISSING -> Palette.orange
    Colour.OPEN -> Color(0x33FFFFFF)
    Colour.PROGRESS -> Palette.violet
}

fun resultColour(r: MissionResult): Color = when (r) {
    MissionResult.WON -> Palette.green
    MissionResult.LOST, MissionResult.UNFINISHED -> Palette.red
    MissionResult.RUNNING -> Palette.violet
    else -> Palette.grey
}

fun pct(x: Double?): String = if (x == null) "—" else "${(x * 100).roundToInt()}%"
fun signed(n: Int): String = if (n > 0) "+$n" else "$n"
fun fmtDay(d: LocalDate): String = d.format(dayFmt).replaceFirstChar { it.titlecase(RU) }

@Composable
fun HeroCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Palette.violet, Palette.pink)))
            .padding(20.dp),
    ) { content() }
}

@Composable
fun Tile(label: String, value: String, modifier: Modifier = Modifier, sub: String = "", accent: Color = MaterialTheme.colorScheme.primary) {
    Card(modifier, shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = 26.sp, fontWeight = FontWeight.Black, color = accent)
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun Ring(progress: Float, label: String, sub: String, modifier: Modifier = Modifier) {
    Box(modifier.size(132.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 14.dp.toPx()
            val inset = w / 2
            val arc = Size(size.width - w, size.height - w)
            drawArc(Color.White.copy(alpha = 0.25f), -90f, 360f, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
            drawArc(Color.White, -90f, 360f * progress.coerceIn(0f, 1f), false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
            Text(sub, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** Last [weeks] weeks as a grid of coloured squares, Monday at the top. */
@Composable
fun Heatmap(eng: Engine, weeks: Int = 12, onDay: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    val lastMonday = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val firstMonday = lastMonday.minusWeeks((weeks - 1).toLong())
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            DayOfWeek.values().forEach { dw ->
                Box(Modifier.height(18.dp), contentAlignment = Alignment.Center) {
                    Text(dw.getDisplayName(TextStyle.NARROW, RU), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        for (w in 0 until weeks) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (dIdx in 0 until 7) {
                    val d = firstMonday.plusWeeks(w.toLong()).plusDays(dIdx.toLong())
                    val c = if (d.isAfter(today)) Color.Transparent else colourOf(eng.result(d).final)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(18.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (d.isAfter(today)) Color.Transparent else c.copy(alpha = if (c == colourOf(Colour.OPEN)) 1f else 0.9f))
                            .clickable(enabled = !d.isAfter(today)) { onDay(d) },
                    )
                }
            }
        }
    }
}

@Composable
fun StatusPill(r: DayResult) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Badge(r.final.ru, colourOf(r.final))
        if (r.why.isNotBlank()) Text(r.why, style = MaterialTheme.typography.bodySmall)
    }
}

// ---------------- Сегодня ----------------

@Composable
fun TodayScreen(vm: AppVm, store: Store, open: (Route) -> Unit) {
    val today = LocalDate.now()
    val eng = Engine(store, today)
    val r = eng.result(today)
    val day = eng.day(today) ?: Day(today.toString())
    val mission = eng.missionFor(today)
    val t = store.tracker
    val alerts = Logic.alerts(store)

    val total = eng.anchors.size + (if (day.type == DayType.LIGHT) eng.core.count { it.lightOk } else eng.core.size)
    val doneCount = eng.anchors.count { eng.anchorMet(it, today, day) } +
        (if (day.type == DayType.LIGHT) eng.core.filter { it.lightOk } else eng.core).count { day.marks[it.id] == Mark.DONE }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            HeroCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(fmtDay(today), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        if (mission != null) {
                            val first = LocalDate.parse(mission.start)
                            val n = ChronoUnit.DAYS.between(first, today) + 1
                            val all = ChronoUnit.DAYS.between(first, LocalDate.parse(mission.end))
                            Text(
                                L("${mission.name} · день $n из $all", "${mission.name} · day $n of $all"),
                                color = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.clickable { open(Route.MissionR(mission.id)) },
                            )
                            if (mission.motto.isNotBlank()) Text("«${mission.motto}»", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text(L("Миссия не запущена", "No mission running"), color = Color.White.copy(alpha = 0.85f))
                        }
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.2f))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        ) {
                            Text(
                                if (r.final == Colour.OPEN) L("День не начат", "Day not started") else r.final.ru,
                                color = Color.White, fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Ring(if (total == 0) 0f else doneCount.toFloat() / total, "$doneCount/$total", L("сделано", "done"))
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(L("Серия", "Streak"), "${eng.streak()}", Modifier.weight(1f), L("дней · цель ${t.streakGoal}", "days · goal ${t.streakGoal}"), Palette.lime)
                val bal = eng.latest?.let { eng.windowBalance(it) }
                Tile(t.focusName + L(" за 7 дней", ", 7 days"), bal?.let { signed(it) } ?: "—", Modifier.weight(1f), L("мин к плану", "min vs plan"), Palette.violet)
                if (t.freeLabel.isNotBlank() && t.freeSince != null) {
                    val n = Dates.parse(t.freeSince)?.let { ChronoUnit.DAYS.between(it, today) } ?: 0
                    Tile(t.freeLabel, "$n", Modifier.weight(1f), L("дней", "days"), Palette.pink)
                }
            }
        }
        item { FocusTimer(vm, store, day) }
        if (alerts.isNotEmpty()) {
            item {
                Card(Modifier.fillMaxWidth().clickable { open(Route.Archive) }, shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(L("Требует внимания: ${alerts.size}", "Needs attention: ${alerts.size}"), fontWeight = FontWeight.Bold, color = Palette.orange)
                        alerts.take(3).forEach { a ->
                            Text("${Logic.displayTitle(a.rec)} — ${a.text}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        item { SectionTitle(L("Мой день", "My day")) }
        item { DayEditor(eng, day, r, timer = { h -> TaskTimer(vm, store, h, day) }) { vm.saveDay(it) } }
        if (eng.habits.isEmpty()) {
            item { OutlinedButton(onClick = { open(Route.Habits) }) { Text(L("Добавить привычки", "Add habits")) } }
        }
    }
}

@Composable
private fun FocusTimer(vm: AppVm, store: Store, day: Day) {
    val start = store.tracker.timerStart
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(start) {
        while (start != null) { now = System.currentTimeMillis(); delay(1000) }
    }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(store.tracker.focusName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (start != null) {
                    val sec = ((now - start) / 1000).coerceAtLeast(0)
                    Text("%d:%02d:%02d".format(sec / 3600, (sec % 3600) / 60, sec % 60), fontSize = 30.sp, fontWeight = FontWeight.Black, color = Palette.lime)
                } else {
                    Text(L("${day.focusMin} мин сегодня", "${day.focusMin} min today"), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(L("план ${store.tracker.focusPlanMin} мин", "plan ${store.tracker.focusPlanMin} min"), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (start != null) {
                TextButton(onClick = { vm.cancelTimer() }) { Text(L("Сброс", "Reset")) }
                Button(onClick = { vm.stopTimer() }) { Text(L("Стоп", "Stop")) }
            } else {
                Button(
                    onClick = { vm.startTimer() },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.lime, contentColor = Color(0xFF14161B)),
                ) { Text(L("Старт", "Start"), fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
fun DayEditor(eng: Engine, day: Day, r: DayResult, timer: (@Composable (Habit) -> Unit)? = null, onChange: (Day) -> Unit) {
    val d = LocalDate.parse(day.date)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusPill(r)
        ChipChoice(DayType.entries.map { it.ru }, day.type.ordinal, { i ->
            onChange(day.copy(type = DayType.entries[i.coerceAtLeast(0)]))
        }, allowNone = false)
        if (eng.anchors.isNotEmpty()) Text(L("Якоря", "Anchors"), style = MaterialTheme.typography.labelLarge, color = Palette.lime)
        eng.anchors.forEach { h -> AnchorRow(h, day.marks[h.id], eng.anchorMet(h, d, day), timer) { m -> onChange(day.copy(marks = setMark(day.marks, h.id, m))) } }
        if (eng.core.isNotEmpty()) Text(L("Задачи", "Tasks"), style = MaterialTheme.typography.labelLarge, color = Palette.violet)
        eng.core.forEach { h ->
            val need = day.type != DayType.LIGHT || h.lightOk
            HabitCheck(h.name + if (!need) L(" (не нужно сегодня)", " (not needed today)") else "", day.marks[h.id] == Mark.DONE, { timer?.invoke(h) }) { c ->
                onChange(day.copy(marks = setMark(day.marks, h.id, if (c) Mark.DONE else null)))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IntIn(L("${eng.t.focusName}, мин", "${eng.t.focusName}, min"), day.focusMin, { onChange(day.copy(focusMin = it)) }, Modifier.weight(1f))
            if (eng.t.phoneLimit > 0) IntIn(L("Телефон утром, мин", "Phone in the morning, min"), day.phoneMin, { onChange(day.copy(phoneMin = it)) }, Modifier.weight(1f))
        }
        SwitchRow(L("Нарушение правил", "Rule breach"), day.breach) { onChange(day.copy(breach = it)) }
        OutlinedTextField(value = day.note, onValueChange = { onChange(day.copy(note = it)) }, label = { Text(L("Заметка", "Note")) }, modifier = Modifier.fillMaxWidth())
    }
}

private fun setMark(marks: Map<String, Mark>, id: String, m: Mark?): Map<String, Mark> =
    if (m == null) marks - id else marks + (id to m)

@Composable
private fun AnchorRow(h: Habit, mark: Mark?, met: Boolean, timer: (@Composable (Habit) -> Unit)?, onMark: (Mark?) -> Unit) {
    Card(shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (met) Palette.green else if (mark != null) Palette.red else Palette.grey))
                Spacer(Modifier.width(8.dp))
                Text(h.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                timer?.invoke(h)
            }
            val options = buildList {
                add(Mark.DONE); add(Mark.MISSED)
                if (h.allowRest) add(Mark.REST)
                add(Mark.SICK)
            }
            ChipChoice(options.map { it.ru }, options.indexOf(mark), { i -> onMark(options.getOrNull(i)) })
        }
    }
}

@Composable
private fun HabitCheck(label: String, checked: Boolean, trailing: @Composable () -> Unit, onChange: (Boolean) -> Unit) {
    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = checked, onCheckedChange = onChange)
            Text(label, color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            trailing()
        }
    }
}

/** Countdown for one task. Runs from the task's target time; stops itself and ticks the task off at zero. */
@Composable
fun TaskTimer(vm: AppVm, store: Store, h: Habit, day: Day) {
    if (h.minutes <= 0) return
    val t = store.tracker
    val start = t.taskTimerStart
    val running = t.taskTimerHabit == h.id && start != null
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(running) { while (running) { now = System.currentTimeMillis(); delay(1000) } }
    val spent = (day.taskMin[h.id] ?: 0) * 60L
    val elapsed = if (running && start != null) ((now - start) / 1000).coerceAtLeast(0) else 0L
    val left = h.minutes * 60L - spent - elapsed
    val timeUp = running && left <= 0
    LaunchedEffect(timeUp) { if (timeUp) vm.stopTaskTimer() }
    val label = if (running) "■ %d:%02d".format(left.coerceAtLeast(0) / 60, left.coerceAtLeast(0) % 60)
    else "▶ ${day.taskMin[h.id] ?: 0}/${h.minutes}"
    TextButton(
        onClick = { if (running) vm.stopTaskTimer() else vm.startTaskTimer(h.id) },
        colors = ButtonDefaults.textButtonColors(contentColor = if (running) Palette.lime else MaterialTheme.colorScheme.primary),
    ) { Text(label, fontWeight = FontWeight.Bold) }
}

// ---------------- Дневник ----------------

@Composable
fun JournalScreen(store: Store, open: (Route) -> Unit) {
    val eng = Engine(store)
    val days = eng.dates().reversed()
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Card(shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(L("12 недель", "12 weeks"), fontWeight = FontWeight.Bold)
                    Heatmap(eng) { open(Route.DayR(it.toString())) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(Colour.GREEN, Colour.BLUE, Colour.RED, Colour.NEUTRAL).forEach { c ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(colourOf(c)))
                                Spacer(Modifier.width(4.dp))
                                Text(c.ru, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
        if (eng.latest == null) {
            item { Text(L("Дневник пуст. Отметьте сегодняшний день на вкладке «Сегодня».", "The journal is empty. Mark today on the «Today» tab."), modifier = Modifier.padding(8.dp)) }
        }
        items(days, key = { it.toString() }) { d ->
            val r = eng.result(d)
            if (r.final == Colour.OPEN && d != LocalDate.now()) return@items
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { open(Route.DayR(d.toString())) }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            ) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(colourOf(r.final)))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(fmtDay(d), fontWeight = FontWeight.SemiBold)
                    val sub = listOfNotNull(
                        eng.missionFor(d)?.name,
                        r.day?.focusMin?.takeIf { it > 0 }?.let { L("$it мин", "$it min") },
                        r.why.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun DayScreen(vm: AppVm, store: Store, date: String) {
    val d = LocalDate.parse(date)
    val eng = Engine(store)
    val day = eng.day(d) ?: Day(date)
    var confirm by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text(fmtDay(d), fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        item { DayEditor(eng, day, eng.result(d)) { vm.saveDay(it) } }
        item { OutlinedButton(onClick = { confirm = true }) { Text(L("Очистить день", "Clear day")) } }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(L("Очистить ${Dates.fmt(date)}?", "Clear ${Dates.fmt(date)}?")) },
            text = { Text(L("Все отметки за этот день будут удалены.", "Everything marked for this day will be removed.")) },
            confirmButton = { TextButton(onClick = { vm.clearDay(date); confirm = false }) { Text(L("Очистить", "Clear")) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(L("Отмена", "Cancel")) } },
        )
    }
}

// ---------------- Миссии ----------------

@Composable
fun MissionsScreen(vm: AppVm, store: Store, open: (Route) -> Unit) {
    val eng = Engine(store)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (store.missions.isEmpty()) {
                item {
                    HeroCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(L("Миссии", "Missions"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                            Text(L("Неделя с названием, девизом и целями. Победа — если 5 из 7 дней не красные и выполнено 70% целей.", "A week with a name, a motto and objectives. You win if 5 of 7 days are not Red and 70% of the objectives are done."), color = Color.White)
                            Text(L("Неудачная неделя — это одна проигранная миссия, а не провал всего плана.", "A bad week is one lost mission, not the end of the whole plan."), color = Color.White.copy(alpha = 0.85f))
                            Button(
                                onClick = { open(Route.MissionR(vm.newMission().id)) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Palette.violet),
                            ) { Text(L("Начать первую миссию", "Start the first mission"), fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
            items(store.missions.reversed(), key = { it.id }) { m ->
                val st = eng.missionStats(m)
                Card(Modifier.fillMaxWidth().clickable { open(Route.MissionR(m.id)) }, shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(m.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Badge(st.result.ru, resultColour(st.result))
                        }
                        if (m.motto.isNotBlank()) Text("«${m.motto}»", style = MaterialTheme.typography.bodySmall)
                        Text("${Dates.fmt(st.first.toString())} – ${Dates.fmt(st.last.toString())}", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            var d = st.first
                            while (!d.isAfter(st.last)) {
                                val c = eng.result(d).final
                                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(colourOf(c)))
                                d = d.plusDays(1)
                            }
                        }
                        Text(L("Цели: ${st.done} из ${st.total} · ${eng.t.focusName}: ${st.focusMin / 60} ч ${st.focusMin % 60} мин", "Objectives: ${st.done} of ${st.total} · ${eng.t.focusName}: ${st.focusMin / 60} h ${st.focusMin % 60} min"))
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
        ExtendedFloatingActionButton(
            onClick = { open(Route.MissionR(vm.newMission().id)) },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text(L("Новая миссия", "New mission")) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}

@Composable
fun MissionScreen(vm: AppVm, store: Store, id: String, back: () -> Unit) {
    val m = store.missions.firstOrNull { it.id == id } ?: return
    val st = Engine(store).missionStats(m)
    var confirm by remember { mutableStateOf(false) }
    fun save(x: Mission) = vm.saveMission(x)
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(L("Итог", "Result"), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Badge(st.result.ru, resultColour(st.result))
            }
        }
        item {
            Text(
                L("Зелёных ${st.green} · синих ${st.blue} · красных ${st.red} · нейтральных ${st.neutral}\n", "Green ${st.green} · Blue ${st.blue} · Red ${st.red} · Neutral ${st.neutral}\n") +
                    L("Победа: ${(store.tracker.daysThreshold * 7).roundToInt()} из 7 дней не красные и ${pct(store.tracker.objectivesThreshold)} целей", "Win: ${(store.tracker.daysThreshold * 7).roundToInt()} of 7 days not Red and ${pct(store.tracker.objectivesThreshold)} of objectives"),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        item { TextIn(L("Название", "Name"), m.name, { save(m.copy(name = it)) }) }
        item { TextIn(L("Девиз", "Motto"), m.motto, { save(m.copy(motto = it)) }) }
        item { DateIn(L("Первый день", "First day"), m.start, { v -> v?.let { save(m.copy(start = it)) } }, clearable = false) }
        item {
            DateIn(L("Последний день", "Last day"), LocalDate.parse(m.end).minusDays(1).toString(), { v ->
                v?.let { save(m.copy(end = LocalDate.parse(it).plusDays(1).toString())) }
            }, clearable = false)
        }
        item { SectionTitle(L("Цели (${st.done} из ${st.total})", "Objectives (${st.done} of ${st.total})")) }
        items(m.objectives, key = { it.id }) { ob ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = ob.done, onCheckedChange = { c ->
                    save(m.copy(objectives = m.objectives.map { if (it.id == ob.id) it.copy(done = c, doneDate = if (c) Dates.today() else null) else it }))
                })
                OutlinedTextField(
                    value = ob.text,
                    onValueChange = { tx -> save(m.copy(objectives = m.objectives.map { if (it.id == ob.id) it.copy(text = tx) else it })) },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(L("Цель, которую можно проверить", "An objective you can check")) },
                )
                IconButton(onClick = { save(m.copy(objectives = m.objectives.filter { it.id != ob.id })) }) {
                    Icon(Icons.Filled.Delete, contentDescription = L("Удалить цель", "Delete objective"))
                }
            }
        }
        item {
            FilledTonalButton(onClick = { save(m.copy(objectives = m.objectives + Objective(UUID.randomUUID().toString(), ""))) }) {
                Text(L("Добавить цель", "Add objective"))
            }
        }
        item { TextIn(L("Заметки", "Notes"), m.notes, { save(m.copy(notes = it)) }, singleLine = false) }
        item { OutlinedButton(onClick = { confirm = true }) { Text(L("Удалить миссию", "Delete mission")) } }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(L("Удалить «${m.name}»?", "Delete «${m.name}»?")) },
            text = { Text(L("Отметки дней останутся.", "Day entries will stay.")) },
            confirmButton = { TextButton(onClick = { confirm = false; back(); vm.deleteMission(m.id) }) { Text(L("Удалить", "Delete")) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(L("Отмена", "Cancel")) } },
        )
    }
}

// ---------------- Ещё: статистика, привычки, правила, настройки ----------------

@Composable
fun StatsScreen(store: Store) {
    val eng = Engine(store)
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(L("Серия", "Streak"), "${eng.streak()}", Modifier.weight(1f), L("сейчас", "now"), Palette.lime)
                Tile(L("Рекорд", "Best"), "${eng.bestStreak()}", Modifier.weight(1f), L("дней подряд", "days in a row"), Palette.violet)
                val mins = store.days.sumOf { it.focusMin }
                Tile(eng.t.focusName, "${mins / 60}", Modifier.weight(1f), L("часов всего", "hours total"), Palette.pink)
            }
        }
        item { SectionTitle(L("Дни", "Days")) }
        items(eng.overall().entries.toList()) { (k, v) -> KeyValue(k, v.toString()) }
        item { SectionTitle(L("Привычки: эта неделя · прошлая", "Habits: this week · last week")) }
        items(eng.habitRates()) { h ->
            Column {
                Row {
                    Text(h.habit.name, modifier = Modifier.weight(1f))
                    Text("${pct(h.last7)} · ${pct(h.prev7)}", fontWeight = FontWeight.SemiBold)
                }
                val p = (h.last7 ?: 0.0).toFloat()
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    Box(Modifier.fillMaxWidth(p).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (h.habit.type == HabitType.ANCHOR) Palette.lime else Palette.violet))
                }
            }
        }
        item { SectionTitle(L("Миссии", "Missions")) }
        items(store.missions.reversed()) { m ->
            val st = eng.missionStats(m)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(m.name, fontWeight = FontWeight.SemiBold)
                    Text(L("${st.green + st.blue} из ${st.days - st.neutral} дней · цели ${st.done}/${st.total}", "${st.green + st.blue} of ${st.days - st.neutral} days · objectives ${st.done}/${st.total}"), style = MaterialTheme.typography.bodySmall)
                }
                Badge(st.result.ru, resultColour(st.result))
            }
        }
    }
}

@Composable
private fun KeyValue(k: String, v: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(k, modifier = Modifier.weight(1f))
        Text(v, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun HabitsScreen(vm: AppVm, store: Store) {
    var deleting by remember { mutableStateOf<Habit?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(
                L("Якоря — то, без чего день красный (подъём, спорт). Задачи — то, что делает день зелёным.", "Anchors: without them the day is Red (waking up, sport). Tasks: what makes the day Green."),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        items(store.habits, key = { it.id }) { h ->
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { TextIn(L("Название", "Name"), h.name, { vm.saveHabit(h.copy(name = it)) }) }
                        Column {
                            IconButton(onClick = { vm.moveHabit(h.id, -1) }) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = L("Выше", "Up")) }
                            IconButton(onClick = { vm.moveHabit(h.id, 1) }) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = L("Ниже", "Down")) }
                        }
                    }
                    ChipChoice(listOf(L("Якорь", "Anchor"), L("Задача", "Task")), h.type.ordinal, { i ->
                        vm.saveHabit(h.copy(type = if (i == 0) HabitType.ANCHOR else HabitType.CORE))
                    }, allowNone = false)
                    IntIn(L("Таймер, мин (0 — без таймера)", "Timer, min (0 = no timer)"), h.minutes, { vm.saveHabit(h.copy(minutes = it.coerceIn(0, 600))) }, Modifier.fillMaxWidth())
                    SwitchRow(L("Время идёт в фокус", "Time counts as focus"), h.countsFocus) { vm.saveHabit(h.copy(countsFocus = it)) }
                    if (h.type == HabitType.ANCHOR) {
                        SwitchRow(L("Можно «Отдых» (как у спорта)", "«Rest» allowed (like sport)"), h.allowRest) { vm.saveHabit(h.copy(allowRest = it)) }
                    } else {
                        SwitchRow(L("Нужно и в лёгкий день", "Also needed on a light day"), h.lightOk) { vm.saveHabit(h.copy(lightOk = it)) }
                    }
                    Row {
                        SwitchRow(L("На паузе", "Paused"), h.archived) { vm.saveHabit(h.copy(archived = it)) }
                    }
                    TextButton(onClick = { deleting = h }) { Text(L("Удалить", "Delete")) }
                }
            }
        }
        item { Button(onClick = { vm.newHabit() }) { Text(L("Добавить привычку", "Add habit")) } }
    }
    deleting?.let { h ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(L("Удалить «${h.name}»?", "Delete «${h.name}»?")) },
            text = { Text(L("Отметки этой привычки в прошлых днях перестанут учитываться. Чтобы сохранить историю, поставьте её на паузу.", "Past marks of this habit will stop counting. To keep the history, pause it instead.")) },
            confirmButton = { TextButton(onClick = { vm.deleteHabit(h.id); deleting = null }) { Text(L("Удалить", "Delete")) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(L("Отмена", "Cancel")) } },
        )
    }
}

@Composable
fun RulesScreen(vm: AppVm, store: Store) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text(L("Ваши правила. Меняйте их между миссиями, а не посреди.", "Your rules. Change them between missions, not in the middle of one."), style = MaterialTheme.typography.bodySmall) }
        items(store.rules.indices.toList()) { i ->
            Row(verticalAlignment = Alignment.Top) {
                Text("${i + 1}.", fontWeight = FontWeight.Bold, color = Palette.violet, modifier = Modifier.padding(top = 18.dp, end = 8.dp))
                OutlinedTextField(
                    value = store.rules[i],
                    onValueChange = { tx -> vm.setRules(store.rules.toMutableList().also { it[i] = tx }) },
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { vm.setRules(store.rules.filterIndexed { j, _ -> j != i }) }) {
                    Icon(Icons.Filled.Delete, contentDescription = L("Удалить правило", "Delete rule"))
                }
            }
        }
        item { FilledTonalButton(onClick = { vm.setRules(store.rules + "") }) { Text(L("Добавить правило", "Add rule")) } }
    }
}

@Composable
fun TrackerSettingsScreen(vm: AppVm, store: Store) {
    val t = store.tracker
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { SectionTitle(L("Фокус", "Focus")) }
        item { TextIn(L("Как называется ваше главное дело", "What your main work is called"), t.focusName, { vm.setTracker(t.copy(focusName = it.take(24))) }) }
        item { IntIn(L("План на обычный день, мин", "Plan for a normal day, min"), t.focusPlanMin, { vm.setTracker(t.copy(focusPlanMin = it)) }, Modifier.fillMaxWidth()) }
        item { IntIn(L("Окно погашения недобора, дней", "Shortfall payback window, days"), t.debtWindow, { vm.setTracker(t.copy(debtWindow = it.coerceAtLeast(1))) }, Modifier.fillMaxWidth()) }
        item { SectionTitle(L("Дни", "Days")) }
        item { IntIn(L("Отдых для якорей: не больше раз за 7 дней", "Rest for anchors: at most times in 7 days"), t.restCap, { vm.setTracker(t.copy(restCap = it)) }, Modifier.fillMaxWidth()) }
        item { IntIn(L("Лимит телефона утром, мин (0 — не следить)", "Morning phone limit, min (0 = off)"), t.phoneLimit, { vm.setTracker(t.copy(phoneLimit = it)) }, Modifier.fillMaxWidth()) }
        item {
            Column {
                Text(L("Что делает нарушение", "What a breach does"), style = MaterialTheme.typography.labelLarge)
                ChipChoice(BreachMode.entries.map { it.ru }, t.breachMode.ordinal, { i ->
                    vm.setTracker(t.copy(breachMode = BreachMode.entries[i.coerceAtLeast(0)]))
                }, allowNone = false)
            }
        }
        item { IntIn(L("Цель серии, дней", "Streak goal, days"), t.streakGoal, { vm.setTracker(t.copy(streakGoal = it)) }, Modifier.fillMaxWidth()) }
        item { SectionTitle(L("Миссии", "Missions")) }
        item {
            IntIn(L("Не красных дней из 7 для победы", "Non-Red days out of 7 to win"), (t.daysThreshold * 7).roundToInt(), {
                vm.setTracker(t.copy(daysThreshold = it.coerceIn(0, 7) / 7.0))
            }, Modifier.fillMaxWidth())
        }
        item {
            IntIn(L("Выполнить целей, %", "Objectives to complete, %"), (t.objectivesThreshold * 100).roundToInt(), {
                vm.setTracker(t.copy(objectivesThreshold = it.coerceIn(0, 100) / 100.0))
            }, Modifier.fillMaxWidth())
        }
        item { SectionTitle(L("Счётчик «без…»", "«Free from…» counter")) }
        item { TextIn(L("Например: Без сигарет, Без сахара", "For example: No cigarettes, No sugar"), t.freeLabel, { vm.setTracker(t.copy(freeLabel = it.take(20))) }) }
        item { DateIn(L("С какого дня", "Since"), t.freeSince, { vm.setTracker(t.copy(freeSince = it)) }) }
    }
}
