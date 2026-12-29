@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.sobran.ui
import app.sobran.data.freeMinutes

import app.sobran.data.L
import app.sobran.data.Subtask
import app.sobran.data.due
import app.sobran.data.personalUltra
import app.sobran.data.withCategoryMarks

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.luminance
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
import app.sobran.data.HabitLine
import app.sobran.data.outlook
import app.sobran.data.reviewText
import app.sobran.data.scorecard
import app.sobran.data.describe
import app.sobran.data.weekLog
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

private val RU get() = java.util.Locale.forLanguageTag(if (app.sobran.data.I18n.en) "en-GB" else "ru-RU")
private val dayFmt get() = DateTimeFormatter.ofPattern("EEEE, d MMMM", RU)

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

@Composable
private fun streakColour(): Color = if (MaterialTheme.colorScheme.background.luminance() > 0.5f) Color(0xFF3E7D00) else Palette.lime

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
    val date by app.sobran.Hub.today.collectAsState()
    val today = LocalDate.parse(date)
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
            HeroCard(Modifier.clickable { open(Route.DayR(today.toString())) }) {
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
        if (app.sobran.data.personalUltra) item {
            FilledTonalButton(onClick = { open(Route.Stats) }, modifier = Modifier.fillMaxWidth()) {
                Text(L("Моя статистика  ·  7 дней", "My stats  ·  7 days"))
            }
        }
        if (personalUltra && mission != null) item { OutlookCard(eng, mission) { open(Route.MissionR(mission.id)) } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(L("Серия", "Streak"), "${eng.streak()}", Modifier.weight(1f).clickable { open(Route.Stats) }, L("дней · цель ${t.streakGoal}", "days · goal ${t.streakGoal}"), streakColour())
                val bal = eng.latest?.let { eng.windowBalance(it) }
                Tile(t.focusName + L(" за 7 дней", ", 7 days"), bal?.let { signed(it) } ?: "—", Modifier.weight(1f).clickable { open(Route.DayR(today.toString())) }, L("мин к плану", "min vs plan"), Palette.violet)
                if (t.freeLabel.isNotBlank() && t.freeSince != null) {
                    val n = Dates.parse(t.freeSince)?.let { ChronoUnit.DAYS.between(it, today) } ?: 0
                    Tile(t.freeLabel, "$n", Modifier.weight(1f).clickable { open(Route.TrackerSettingsR) }, L("дней", "days"), Palette.pink)
                }
            }
        }
        item { FocusTimer(vm, store, day, open) }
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
        item { DayEditor(eng, day, r, timer = { h -> TaskTimer(store, h, day, open) }) { vm.saveDay(it) } }
        if (personalUltra) item { TodayCategories(vm, store, day) }
        if (eng.habits.isEmpty()) {
            item { OutlinedButton(onClick = { open(Route.Habits) }) { Text(L("Добавить привычки", "Add habits")) } }
        }
    }
}

@Composable
private fun FocusTimer(vm: AppVm, store: Store, day: Day, open: (Route) -> Unit) {
    val t = store.tracker.timer
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(t?.running) { while (t?.running == true) { now = System.currentTimeMillis(); delay(1000) } }
    val name = t?.habitId?.let { id -> store.habits.firstOrNull { it.id == id }?.name } ?: store.tracker.focusName
    Card(
        Modifier.fillMaxWidth().clickable { open(Route.TimerR(t?.habitId ?: "")) },
        shape = RoundedCornerShape(22.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = if (t != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (t != null) {
                    Text(
                        (if (t.running) L("Идёт: ", "Running: ") else L("Пауза: ", "Paused: ")) + name,
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(clock(if (t.targetMin > 0) t.remainingMs(now) else t.elapsedMs(now)), fontSize = 30.sp, fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                } else if (app.sobran.data.Lab.on) {
                    val plan = store.tracker.focusPlanMin
                    val rest = (plan - day.focusMin).coerceAtLeast(0)
                    Text(store.tracker.focusName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(L("${hm(day.focusMin)} сегодня", "${hm(day.focusMin)} today"), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (plan <= 0) L("нажмите для деталей", "tap for details")
                        else if (rest > 0) L("цель ${hm(plan)} · осталось ${hm(rest)}", "target ${hm(plan)} · ${hm(rest)} to go")
                        else L("цель ${hm(plan)} выполнена ✓", "target ${hm(plan)} reached ✓"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Text(store.tracker.focusName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(L("${day.focusMin} мин сегодня", "${day.focusMin} min today"), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(L("план ${store.tracker.focusPlanMin} мин · нажмите для деталей", "plan ${store.tracker.focusPlanMin} min · tap for details"), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (t != null) {
                Button(onClick = { if (t.running) vm.timerPause() else vm.timerResume() }) {
                    Text(if (t.running) L("Пауза", "Pause") else L("Дальше", "Resume"), fontWeight = FontWeight.Bold)
                }
            } else {
                val lab = app.sobran.data.Lab.on
                val rest = (store.tracker.focusPlanMin - day.focusMin).coerceAtLeast(0)
                Button(
                    onClick = { vm.timerStart(null, if (lab) rest else store.tracker.focusPlanMin); open(Route.TimerR("")) },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.lime, contentColor = Color(0xFF14161B)),
                ) { Text(if (lab && rest > 0) "▶ ${hm(rest)}" else if (lab) L("▶ Ещё", "▶ More") else L("Старт", "Start"), fontWeight = FontWeight.Bold) }
            }
        }
    }
}

fun clock(ms: Long): String {
    val neg = ms < 0
    val sec = kotlin.math.abs(ms) / 1000
    val body = if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, (sec % 3600) / 60, sec % 60) else "%d:%02d".format(sec / 60, sec % 60)
    return (if (neg) "+" else "") + body
}

@Composable
fun DayEditor(eng: Engine, day: Day, r: DayResult, timer: (@Composable (Habit) -> Unit)? = null, onChange: (Day) -> Unit) {
    val d = LocalDate.parse(day.date)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusPill(r)
        ChipChoice(DayType.entries.map { it.ru }, day.type.ordinal, { i ->
            onChange(day.copy(type = DayType.entries[i.coerceAtLeast(0)]))
        }, allowNone = false)
        val active = eng.habitsOn(day.date).filter { timer == null || it.subtasks == null }
        val anchors = active.filter { it.type == HabitType.ANCHOR }
        val core = active.filter { it.type == HabitType.CORE }
        if (anchors.isNotEmpty()) Text(L("Якоря", "Anchors"), style = MaterialTheme.typography.labelLarge, color = Palette.lime)
        anchors.forEach { h ->
            if (h.subtasks != null) CategoryChecklist(h, day, onChange)
            else AnchorRow(h, day.marks[h.id], eng.anchorMet(h, d, day), timer) { m ->
                onChange(day.copy(marks = setMark(day.marks, h.id, m)))
            }
        }
        if (core.isNotEmpty()) Text(L("Задачи", "Tasks"), style = MaterialTheme.typography.labelLarge, color = Palette.violet)
        core.forEach { h ->
            if (h.subtasks != null) {
                CategoryChecklist(h, day, onChange)
                return@forEach
            }
            val need = day.type != DayType.LIGHT || h.lightOk
            HabitCheck(h.name + if (!need) L(" (не нужно сегодня)", " (not needed today)") else "", day.marks[h.id] == Mark.DONE, { timer?.invoke(h) }) { c ->
                onChange(day.copy(marks = setMark(day.marks, h.id, if (c) Mark.DONE else null)))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IntIn(L("${eng.t.focusName}, мин", "${eng.t.focusName}, min"), day.focusMin, { onChange(day.copy(focusMin = it)) }, Modifier.weight(1f))
            if (eng.t.phoneLimit > 0) IntIn(L("Телефон утром, мин", "Phone in the morning, min"), day.phoneMin, { onChange(day.copy(phoneMin = it)) }, Modifier.weight(1f))
        }
        if (personalUltra) IntIn(L("Из общего времени — бизнес, мин", "Business minutes within total"), day.businessMin, { onChange(day.copy(businessMin=it.coerceIn(0,day.focusMin.coerceAtLeast(0)))) }, Modifier.fillMaxWidth())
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

/** The small timer chip on a task: progress, or the live time when this task's timer runs. Tap opens the timer. */
@Composable
fun TaskTimer(store: Store, h: Habit, day: Day, open: (Route) -> Unit) {
    if (h.minutes <= 0) return
    val t = store.tracker.timer
    val mine = t != null && t.habitId == h.id
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(mine && t?.running == true) { while (mine && t?.running == true) { now = System.currentTimeMillis(); delay(1000) } }
    val label = if (mine && t != null) (if (t.running) "● " else "‖ ") + clock(t.remainingMs(now))
    else "▶ ${day.taskMin[h.id] ?: 0}/${h.minutes}"
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer)
            .clickable { open(Route.TimerR(h.id)) }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(label, fontWeight = FontWeight.Bold,
            color = if (mine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

/** Full-screen timer for a task, or for free focus time when [habitId] is empty. */
@Composable
fun TimerScreen(vm: AppVm, store: Store, habitId: String) {
    val hid = habitId.ifBlank { null }
    val h = hid?.let { id -> store.habits.firstOrNull { it.id == id } }
    val name = h?.name ?: store.tracker.focusName
    val t = store.tracker.timer
    val mine = t != null && t.habitId == hid
    val other = t != null && !mine
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(mine && t?.running == true) { while (mine && t?.running == true) { now = System.currentTimeMillis(); delay(250) } }

    val today = java.time.LocalDate.now().toString()
    val day = store.days.firstOrNull { it.date == today } ?: Day(today)
    val doneMin = if (h != null) day.taskMin[h.id] ?: 0 else if (app.sobran.data.personalUltra) day.freeMinutes(store.habits) else day.focusMin
    val sessions = day.sessions.filter { it.habitId == hid }.sortedByDescending { it.start }
    val lab = app.sobran.data.Lab.on
    val planMin = h?.minutes ?: store.tracker.focusPlanMin
    var preset by remember(if (lab) doneMin else 0) {
        mutableStateOf(
            if (lab) (planMin - doneMin).takeIf { it > 0 } ?: 0
            else if (h != null) vm.taskLeftMin(h.id).takeIf { it > 0 } ?: h.minutes else store.tracker.focusPlanMin,
        )
    }
    var adjusting by remember { mutableStateOf(false) }
    if (adjusting) TimerAdjustDialog(
        running = mine, hasTarget = mine && (t?.targetMin ?: 0) > 0,
        onShift = { d -> if (mine) vm.timerShift(d) else vm.logAdjust(hid, delta = d) },
        onSetLeft = { m -> vm.timerSetLeft(m) },
        onSetDone = { m -> if (mine) vm.timerSetDone(m) else vm.logAdjust(hid, exact = m) },
        onClose = { adjusting = false },
    )

    LazyColumn(contentPadding = PaddingValues(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text(name, fontSize = 24.sp, fontWeight = FontWeight.Black) }
        item {
            val target = if (mine && t != null) t.targetMin else preset
            val elapsed = if (mine && t != null) t.elapsedMs(now) else 0L
            val progress = if (target > 0) (elapsed.toFloat() / (target * 60_000f)) else ((elapsed / 1000) % 60) / 60f
            if (lab) Box(Modifier.clickable { adjusting = true }) {
                if (!mine) BigRing(
                    progress = if (planMin > 0) doneMin.toFloat() / planMin else 0f,
                    big = clock(doneMin * 60_000L),
                    small = L("сегодня", "today") + (if (planMin > 0) L(" · цель ${hm(planMin)}", " · target ${hm(planMin)}") else "") + L(" · ✎", " · ✎"),
                    running = false,
                ) else BigRing(
                    progress = progress,
                    big = if (target > 0) clock(target * 60_000L - elapsed) else clock(elapsed),
                    small = (if (t?.running == true) L("идёт", "running") else L("пауза", "paused")) +
                        (if (target > 0) L(" · цель $target мин", " · target $target min") else "") + L(" · ✎", " · ✎"),
                    running = t?.running == true,
                )
            } else BigRing(
                progress = progress,
                big = if (target > 0) clock(target * 60_000L - elapsed) else clock(elapsed),
                small = when {
                    !mine -> if (target > 0) L("цель $target мин", "target $target min") else L("без цели", "no target")
                    t?.running == true -> L("идёт · цель $target мин", "running · target $target min")
                    else -> L("пауза", "paused")
                },
                running = mine && t?.running == true,
            )
        }
        if (other) {
            item {
                Text(
                    L("Сейчас идёт другой таймер. Старт здесь сохранит его и начнёт этот.", "Another timer is running. Starting here saves it and starts this one."),
                    style = MaterialTheme.typography.bodySmall, color = Palette.orange,
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!mine) {
                    Button(
                        onClick = { vm.timerStart(hid, preset) },
                        modifier = Modifier.height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.lime, contentColor = Color(0xFF14161B)),
                    ) { Text(L("Старт", "Start"), fontSize = 18.sp, fontWeight = FontWeight.Black) }
                } else if (t != null) {
                    Button(onClick = { if (t.running) vm.timerPause() else vm.timerResume() }, modifier = Modifier.height(56.dp)) {
                        Text(if (t.running) L("Пауза", "Pause") else L("Продолжить", "Resume"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    FilledTonalButton(onClick = { vm.timerStop() }, modifier = Modifier.height(56.dp)) {
                        Text(L("Готово", "Done"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (mine && lab) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
                    for (row in listOf(listOf(-15, -5, -1), listOf(1, 5, 15))) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (d in row) {
                                OutlinedButton(onClick = { vm.timerShift(d) }, contentPadding = pad, modifier = Modifier.width(76.dp)) {
                                    Text(if (d < 0) "−${-d}" else "+$d", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { adjusting = true }) { Text(L("Своё время…", "Custom…")) }
                        TextButton(onClick = { vm.discardToday(hid) }) { Text(L("Сбросить", "Discard")) }
                    }
                    Text(
                        if ((t?.targetMin ?: 0) > 0) L("Кнопки меняют отведённое время. Нажмите на круг, чтобы ввести точное.", "Buttons change the time set. Tap the ring to enter an exact value.")
                        else L("Кнопки меняют уже засчитанное время.", "Buttons change the time counted so far."),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        } else if (mine) {
            item {
                val minus = app.sobran.BuildConfig.PERSONAL && app.sobran.BuildConfig.ULTRA
                val pad = if (minus) androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp) else ButtonDefaults.ContentPadding
                Row(horizontalArrangement = Arrangement.spacedBy(if (minus) 6.dp else 8.dp)) {
                    if (minus) OutlinedButton(onClick = { vm.timerTake(5) }, contentPadding = pad) { Text("−5") }
                    OutlinedButton(onClick = { vm.timerAdd(1) }, contentPadding = pad) { Text("+1") }
                    OutlinedButton(onClick = { vm.timerAdd(5) }, contentPadding = pad) { Text("+5") }
                    OutlinedButton(onClick = { vm.timerAdd(10) }, contentPadding = pad) { Text("+10") }
                    TextButton(onClick = { vm.discardToday(hid) }) { Text(L("Сбросить", "Discard")) }
                }
            }
        } else {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(L("Сколько минут", "How many minutes"), style = MaterialTheme.typography.labelLarge)
                    val presets = (listOf(0, 15, 25, 30, 45, 60, 90) + listOfNotNull(h?.minutes) +
                        listOfNotNull(if (lab) (planMin - doneMin).takeIf { it > 0 } else null)).distinct().sorted()
                    ChipChoice(presets.map { if (it == 0) L("∞ без цели", "∞ no target") else "$it" }, presets.indexOf(preset), { i ->
                        preset = presets.getOrElse(i) { preset }
                    }, allowNone = false)
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(L("Сегодня: $doneMin мин", "Today: $doneMin min") + if (h != null && h.minutes > 0) " / ${h.minutes}" else "", fontWeight = FontWeight.Bold)
                    if (h != null && h.minutes > 0) {
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                            Box(Modifier.fillMaxWidth((doneMin.toFloat() / h.minutes).coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Palette.violet))
                        }
                    }
                    if (sessions.isEmpty()) Text(L("Сессий пока нет.", "No sessions yet."), style = MaterialTheme.typography.bodySmall)
                    sessions.forEach { se -> SessionRow(se, null) }
                    Text(L("Когда время выйдет, телефон позвонит и завибрирует, а задача отметится.", "When time is up the phone rings and vibrates, and the task gets ticked off."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun BigRing(progress: Float, big: String, small: String, running: Boolean) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val arcColor = if (running) Palette.violet else MaterialTheme.colorScheme.outline
    Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 18.dp.toPx()
            val inset = w / 2
            val arc = Size(size.width - w, size.height - w)
            drawArc(track, -90f, 360f, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
            drawArc(
                Brush.sweepGradient(listOf(Palette.violet, Palette.pink, Palette.violet)), -90f, 360f * progress.coerceIn(0f, 1f), false,
                Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(big, fontSize = 52.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurface)
            Text(small, style = MaterialTheme.typography.bodyMedium, color = arcColor)
        }
    }
}

private val hm = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun SessionRow(se: app.sobran.data.Session, onDelete: (() -> Unit)?, name: String = "") {
    val z = java.time.ZoneId.systemDefault()
    val a = java.time.Instant.ofEpochMilli(se.start).atZone(z).format(hm)
    val b = java.time.Instant.ofEpochMilli(se.end).atZone(z).format(hm)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(Palette.violet))
        Spacer(Modifier.width(8.dp))
        Text("$a–$b", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(8.dp))
        Text((if (name.isNotBlank()) "$name · " else "") + L("${se.minutes} мин", "${se.minutes} min"), modifier = Modifier.weight(1f))
        if (onDelete != null) IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = L("Удалить сессию", "Delete session")) }
    }
}

// ---------------- Дневник ----------------

@Composable
fun JournalScreen(store: Store, open: (Route) -> Unit) {
    val eng = Engine(store)
    val today = LocalDate.now()
    val firstDate = (eng.dates().minOrNull() ?: today).let { if (it.isAfter(today)) today else it }
    // newest month first, scroll down for older ones
    val months = generateSequence(java.time.YearMonth.from(today)) { it.minusMonths(1) }
        .takeWhile { !it.isBefore(java.time.YearMonth.from(firstDate)) }
        .toList()
        .ifEmpty { listOf(java.time.YearMonth.from(today)) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(Colour.GREEN, Colour.BLUE, Colour.RED, Colour.NEUTRAL, Colour.PROGRESS).forEach { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(colourOf(c)))
                        Spacer(Modifier.width(4.dp))
                        Text(c.ru, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        if (eng.latest == null) {
            item { Text(L("Дневник пуст. Отметьте сегодняшний день на вкладке «Сегодня».", "The journal is empty. Mark today on the «Today» tab."), modifier = Modifier.padding(8.dp)) }
        }
        items(months, key = { it.toString() }) { ym -> MonthCard(eng, ym, today, open) }
    }
}

/** One month as a classic 7-column calendar; each day coloured by its result, tap opens the day. */
@Composable
private fun MonthCard(eng: Engine, ym: java.time.YearMonth, today: LocalDate, open: (Route) -> Unit) {
    val loc = if (app.sobran.data.I18n.en) java.util.Locale.ENGLISH else java.util.Locale("ru")
    val name = ym.month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, loc).replaceFirstChar { it.uppercase() } + " " + ym.year
    val dates = (1..ym.lengthOfMonth()).map { ym.atDay(it) }
    val results = dates.filter { !it.isAfter(today) }.associateWith { eng.result(it) }
    val count = { c: Colour -> results.values.count { r -> r.final == c || (c == Colour.GREEN && r.final == Colour.GREEN_R) } }
    val focus = results.values.sumOf { it.day?.focusMin ?: 0 }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                listOf(Colour.GREEN, Colour.BLUE, Colour.RED).forEach { c ->
                    val n = count(c)
                    if (n > 0) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(colourOf(c)))
                        Text(" $n  ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (focus > 0) Text(
                L("${eng.t.focusName}: ${focus / 60} ч ${focus % 60} мин", "${eng.t.focusName}: ${focus / 60} h ${focus % 60} min"),
                style = MaterialTheme.typography.bodySmall, color = Palette.violet,
            )
            val wk = java.time.DayOfWeek.entries
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                wk.forEach { d ->
                    Text(
                        d.getDisplayName(java.time.format.TextStyle.SHORT_STANDALONE, loc).take(2).replaceFirstChar { it.uppercase() },
                        modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val lead = ym.atDay(1).dayOfWeek.value - 1 // Monday first
            val cells: List<LocalDate?> = List(lead) { null } + dates
            cells.chunked(7).forEach { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (0 until 7).forEach { i ->
                        val d = week.getOrNull(i)
                        Box(Modifier.weight(1f).aspectRatio(1f)) {
                            if (d != null) DayCell(d, results[d], d == today) { open(Route.DayR(d.toString())) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(d: LocalDate, r: DayResult?, isToday: Boolean, onTap: () -> Unit) {
    val c = r?.final
    val filled = c != null && c != Colour.OPEN && c != Colour.MISSING
    val bg = if (filled) colourOf(c!!) else Color.Transparent
    val fg = when {
        !filled -> if (r == null) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurfaceVariant
        bg.luminance() > 0.5f -> Color(0xFF14161B)
        else -> Color.White
    }
    Box(
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .then(
                when {
                    isToday -> Modifier.border(2.dp, Palette.violet, RoundedCornerShape(8.dp))
                    !filled -> Modifier.border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                    else -> Modifier
                }
            )
            .clickable(enabled = r != null, onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        Text("${d.dayOfMonth}", color = fg, fontWeight = if (filled || isToday) FontWeight.Bold else FontWeight.Normal, fontSize = 14.sp)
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
        item {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(L("Работа за день", "Work done that day"), fontWeight = FontWeight.Bold)
                    Text(
                        L("${eng.t.focusName}: ${day.focusMin} мин", "${eng.t.focusName}: ${day.focusMin} min") +
                            (eng.planned(d, day)?.let { L(" из ${it} по плану", " of $it planned") } ?: ""),
                        color = Palette.violet, fontWeight = FontWeight.SemiBold,
                    )
                    eng.habitsOn(day.date).filter { (day.taskMin[it.id] ?: 0) > 0 }.forEach { h ->
                        Text("• ${h.name}: " + L("${day.taskMin[h.id]} мин", "${day.taskMin[h.id]} min") + if (h.minutes > 0) " / ${h.minutes}" else "")
                    }
                    if (day.sessions.isEmpty()) {
                        Text(L("Сессий таймера нет. Минуты можно вписать вручную ниже.", "No timer sessions. You can type minutes in below."), style = MaterialTheme.typography.bodySmall)
                    }
                    day.sessions.sortedBy { it.start }.forEach { se ->
                        val nm = se.habitId?.let { id -> store.habits.firstOrNull { it.id == id }?.name } ?: eng.t.focusName
                        SessionRow(se, { vm.deleteSession(date, se) }, nm)
                    }
                }
            }
        }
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
    val eng = Engine(store)
    val st = eng.missionStats(m)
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
        if (personalUltra) item { OutlookCard(eng, m) {} }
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
        if (personalUltra && st.result in listOf(MissionResult.WON, MissionResult.LOST, MissionResult.UNFINISHED, MissionResult.NO_GOALS)) item {
            FilledTonalButton(onClick = { save(m.copy(notes = listOf(m.notes.trim(), eng.reviewText(m)).filter { it.isNotEmpty() }.joinToString("\n\n"))) }) {
                Text(L("Добавить разбор (OODA)", "Add a review (OODA)"))
            }
        }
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

/** Short "where am I heading" summary; the full charts are in the PC version. */
@Composable
private fun TrajectoryCard(eng: Engine, store: Store) {
    val today = LocalDate.now()
    val good = setOf(Colour.GREEN, Colour.GREEN_R, Colour.BLUE)
    val counted = good + setOf(Colour.RED, Colour.MISSING)
    fun consistency(n: Int): Int? {
        val rs = (0 until n).map { eng.result(today.minusDays(it.toLong())).final }.filter { it in counted }
        return if (rs.isEmpty()) null else rs.count { it in good } * 100 / rs.size
    }
    val week = (0 until 7).map { today.minusDays(it.toLong()) }
    val focus = week.sumOf { eng.day(it)?.focusMin ?: 0 }
    val plan = week.sumOf { eng.planned(it, eng.day(it)) ?: 0 }
    // which task is most often undone on red / blue days (last 30 days)
    val blame = mutableMapOf<String, Int>()
    val names = mutableMapOf<String, String>()
    (0 until 30).map { today.minusDays(it.toLong()) }.forEach { d ->
        val c = eng.result(d).final
        if (c == Colour.RED || c == Colour.BLUE) {
            val day = eng.day(d)
            eng.habitsOn(d.toString()).forEach { h ->
                if (day?.type == DayType.LIGHT && !h.lightOk) return@forEach
                names.putIfAbsent(h.id, h.name)
                val m = day?.marks?.get(h.id)
                if (m != Mark.DONE && m != Mark.REST) blame[h.id] = (blame[h.id] ?: 0) + if (c == Colour.RED) 2 else 1
            }
        }
    }
    val worst = blame.maxByOrNull { it.value }?.key?.let { names[it] }
    val cur = store.missions.firstOrNull { it.start <= today.toString() && today.toString() < it.end }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(L("Траектория", "Trajectory"), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            val c7 = consistency(7); val c30 = consistency(30)
            Text(L("Стабильность: ${c7?.let { "$it%" } ?: "—"} за 7 дней · ${c30?.let { "$it%" } ?: "—"} за 30", "Consistency: ${c7?.let { "$it%" } ?: "—"} over 7 days · ${c30?.let { "$it%" } ?: "—"} over 30"))
            Text(
                L("${eng.t.focusName} за 7 дней: ${focus / 60} ч ${focus % 60} мин из минимума ${plan / 60} ч ${plan % 60} мин",
                    "${eng.t.focusName}, 7 days: ${focus / 60} h ${focus % 60} min of the ${plan / 60} h ${plan % 60} min minimum"),
                color = if (focus >= plan) Palette.green else Palette.orange,
            )
            worst?.let { Text(L("Чаще всего тянет вниз: $it", "Pulls days down most: $it")) }
            cur?.let { m ->
                val len = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(m.start), LocalDate.parse(m.end)).coerceAtLeast(1)
                val gone = (java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(m.start), today) + 1).coerceIn(1, len)
                val done = m.objectives.count { it.done }
                val proj = done.toDouble() / gone * len
                Text(L("${m.name}: $done из ${m.objectives.size} целей, в этом темпе к концу ≈ ${"%.1f".format(proj)}",
                    "${m.name}: $done of ${m.objectives.size} objectives; at this pace ≈ ${"%.1f".format(proj)} by the end"))
            }
            Text(L("Графики — в ПК-версии, вкладка «Статистика».", "Charts are in the PC version, Stats tab."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun StatsScreen(store: Store, open: (Route) -> Unit = {}) {
    val eng = Engine(store)
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (app.sobran.data.personalUltra) item { CurrentStats(eng, open) }
        if (personalUltra) item { WorkInsights(eng, open) }
        if (personalUltra) item { ScorecardCard(eng) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(L("Серия", "Streak"), "${eng.streak()}", Modifier.weight(1f), L("сейчас", "now"), Palette.lime)
                Tile(L("Рекорд", "Best"), "${eng.bestStreak()}", Modifier.weight(1f), L("дней подряд", "days in a row"), Palette.violet)
                val mins = store.days.sumOf { it.focusMin }
                Tile(eng.t.focusName, "${mins / 60}", Modifier.weight(1f), L("часов всего", "hours total"), Palette.pink)
            }
        }
        if (app.sobran.data.License.full(store)) item { TrajectoryCard(eng, store) }
        else if (app.sobran.BuildConfig.REQUIRE_LICENSE) item { ProLocked(L("Траектория: стабильность, часы фокуса, прогноз миссии", "Trajectory: consistency, focus hours, mission forecast"), open) }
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
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
        if (personalUltra) item {
            var name by remember { mutableStateOf("") }
            TextIn(L("Название категории", "Category name"), name, { name = it })
            OutlinedButton(enabled = name.isNotBlank(), onClick = {
                vm.saveHabit(Habit("category_" + java.util.UUID.randomUUID(), name.trim(), subtasks = emptyList()))
                name = ""
            }) { Text(L("Добавить категорию", "Add category")) }
            Text(L("Изменения действуют с сегодняшнего дня.", "Changes apply from today onward."),
                style = MaterialTheme.typography.bodySmall)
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
                    if (personalUltra && h.subtasks != null) {
                        CategoryTasks(h) { vm.saveHabit(it) }
                    } else {
                        IntIn(L("Таймер, мин (0 — без таймера)", "Timer, min (0 = no timer)"), h.minutes, { vm.saveHabit(h.copy(minutes = it.coerceIn(0, 600))) }, Modifier.fillMaxWidth())
                        SwitchRow(L("Время идёт в фокус", "Time counts as focus"), h.countsFocus) { vm.saveHabit(h.copy(countsFocus = it)) }
                    }
                    if (h.type == HabitType.ANCHOR) {
                        if (h.subtasks == null) SwitchRow(L("Можно «Отдых» (как у спорта)", "«Rest» allowed (like sport)"), h.allowRest) { vm.saveHabit(h.copy(allowRest = it)) }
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
            text = { Text(if (personalUltra) L("Прошлые дни не изменятся.", "Previous days will keep their marks.") else L("Отметки этой привычки в прошлых днях перестанут учитываться. Чтобы сохранить историю, поставьте её на паузу.", "Past marks of this habit will stop counting. To keep the history, pause it instead.")) },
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

@Composable
private fun CategoryChecklist(h: Habit, day: Day, onChange: (Day) -> Unit) {
    val due = h.due(day.date)
    val done = due.count { day.marks[it.id] == Mark.DONE }
    val optional = h.type == HabitType.CORE && day.type == DayType.LIGHT && !h.lightOk
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("${h.name} · $done/${due.size}" + if (optional) L(" (не нужно сегодня)", " (optional today)") else "",
            fontWeight = FontWeight.Bold)
        due.forEach { task ->
            HabitCheck(task.name, day.marks[task.id] == Mark.DONE, {}) { checked ->
                val marks = setMark(day.marks, task.id, if (checked) Mark.DONE else null)
                onChange(day.copy(marks = marks).withCategoryMarks(listOf(h)))
            }
        }
    }
}

@Composable
private fun CategoryTasks(h: Habit, showList: Boolean = true, save: (Habit) -> Unit) {
    var name by remember(h.id) { mutableStateOf("") }
    var repeat by remember(h.id) { mutableStateOf(true) }
    val today = LocalDate.now().toString()
    val tasks = h.subtasks.orEmpty().filter { it.date == null || it.date >= today }
    Text(L("Категория выполнена, когда отмечены все задачи дня.",
        "Check every task due that day to complete the category."), style = MaterialTheme.typography.bodySmall)
    if (showList) tasks.forEach { task ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(task.name)
                Text(task.date ?: L("Каждый день", "Every day"), style = MaterialTheme.typography.labelSmall)
            }
            TextButton(onClick = { save(h.copy(subtasks = tasks - task)) }) {
                Text(L("Убрать", "Remove"))
            }
        }
    }
    TextIn(L("Новая задача", "New task"), name, { name = it })
    ChipChoice(listOf(L("Каждый день", "Every day"), L("Только сегодня", "Today only")),
        if (repeat) 0 else 1, { repeat = it == 0 }, allowNone = false)
    OutlinedButton(enabled = name.isNotBlank(), onClick = {
        val task = Subtask(java.util.UUID.randomUUID().toString(), name.trim(),
            if (repeat) null else LocalDate.now().toString())
        save(h.copy(subtasks = tasks + task))
        name = ""
    }) { Text(L("Добавить задачу", "Add task")) }
}

@Composable
private fun TodayCategories(vm: AppVm, store: Store, day: Day) {
    var selected by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    val groups = store.habits.filter { it.subtasks != null && !it.archived }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(L("Мои задачи", "My tasks"), style = MaterialTheme.typography.titleLarge)
        groups.forEach { h ->
            val due = h.due(day.date)
            val done = due.count { day.marks[it.id] == Mark.DONE }
            Card(Modifier.fillMaxWidth().clickable { selected = h.id }) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(h.name, fontWeight = FontWeight.Bold)
                        Text(if (h.type == HabitType.ANCHOR) L("Якорь", "Anchor") else L("Задача", "Core task"),
                            style = MaterialTheme.typography.labelMedium)
                    }
                    Text(if (due.isEmpty()) L("Добавить  ›", "Add task  ›") else "$done/${due.size}  ›")
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val personal = groups.firstOrNull { it.id == "category_personal" }
                    ?: store.habits.firstOrNull { it.id == "category_personal" }?.copy(archived = false)
                    ?: Habit("category_personal", L("Личные задачи", "Personal tasks"), subtasks = emptyList())
                if (personal !in groups) vm.saveHabit(personal)
                selected = personal.id
            }) { Text(L("+ Задача", "+ Add task")) }
            OutlinedButton(onClick = { creating = true }) { Text(L("+ Категория", "+ Category")) }
        }
    }
    if (creating) {
        var name by remember { mutableStateOf("") }
        var anchor by remember { mutableStateOf(false) }
        AlertDialog(onDismissRequest = { creating = false },
            title = { Text(L("Новая категория", "New category")) },
            text = { Column {
                TextIn(L("Название", "Name"), name, { name = it })
                SwitchRow(L("Якорь", "Anchor"), anchor) { anchor = it }
            } },
            confirmButton = {
                Button(enabled = name.isNotBlank(), onClick = {
                    val h = Habit("category_" + java.util.UUID.randomUUID(), name.trim(),
                        if (anchor) HabitType.ANCHOR else HabitType.CORE, subtasks = emptyList())
                    vm.saveHabit(h)
                    selected = h.id
                    creating = false
                }) { Text(L("Создать", "Create")) }
            }, dismissButton = { TextButton(onClick = { creating = false }) { Text(L("Отмена", "Cancel")) } })
    }
    groups.firstOrNull { it.id == selected }?.let { h ->
        var remove by remember(h.id) { mutableStateOf<Pair<String, String?>?>(null) }
        remove?.let { (name, taskId) ->
            AlertDialog(onDismissRequest = { remove = null },
                title = { Text(L("Удалить «$name»?", "Delete “$name”?")) },
                text = { Text(L("Прошлые дни сохранятся.", "Previous days will stay unchanged.")) },
                confirmButton = { TextButton(onClick = {
                    if (taskId == null) {
                        selected = null
                        vm.deleteHabit(h.id)
                    } else vm.saveHabit(h.copy(subtasks = h.subtasks.orEmpty().filterNot { it.id == taskId }))
                    remove = null
                }) { Text(L("Удалить", "Delete")) } },
                dismissButton = { TextButton(onClick = { remove = null }) { Text(L("Отмена", "Cancel")) } })
        }
        if (remove == null) Dialog(onDismissRequest = { selected = null }) {
            Card(Modifier.fillMaxWidth()) {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(h.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                            IconButton(onClick = { remove = h.name to null }) {
                                Icon(Icons.Filled.Delete, contentDescription = L("Удалить категорию", "Delete category"))
                            }
                        }
                        SwitchRow(L("Якорь", "Anchor"), h.type == HabitType.ANCHOR) {
                            vm.saveHabit(h.copy(type = if (it) HabitType.ANCHOR else HabitType.CORE))
                        }
                        CategoryTasks(h, showList = false) { vm.saveHabit(it) }
                    }
                    items(h.due(day.date), key = { it.id }) { task ->
                        HabitCheck(task.name, day.marks[task.id] == Mark.DONE, {
                            Text(if (task.date == null) L("Ежедн.", "Daily") else L("Сегодня", "Today"),
                                style = MaterialTheme.typography.labelSmall)
                            IconButton(onClick = { remove = task.name to task.id }) {
                                Icon(Icons.Filled.Delete, contentDescription = L("Удалить задачу", "Delete task"))
                            }
                        }) { checked ->
                            val marks = setMark(day.marks, task.id, if (checked) Mark.DONE else null)
                            vm.saveDay(day.copy(marks = marks).withCategoryMarks(listOf(h)))
                        }
                    }
                    item { TextButton(onClick = { selected = null }) { Text(L("Закрыть", "Close")) } }
                }
            }
        }
    }
}

@Composable
private fun CurrentStats(eng: Engine, open: (Route) -> Unit) {
    val now = LocalDate.now()
    val days = (6 downTo 0).map { eng.result(now.minusDays(it.toLong())) }
    val total = days.sumOf { it.day?.focusMin ?: 0 }
    val prev = (7..13).sumOf { eng.day(now.minusDays(it.toLong()))?.focusMin ?: 0 }
    val peak = days.maxOf { it.day?.focusMin ?: 0 }.coerceAtLeast(1)
    val good = days.count { it.final in listOf(Colour.GREEN, Colour.GREEN_R, Colour.BLUE) }
    val scored = good + days.count { it.final == Colour.RED }
    val mission = eng.missionFor(now)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HeroCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(L("ФОКУС · 7 ДНЕЙ", "FOCUS · 7 DAYS"), color = Color.White, fontSize = 12.sp)
                    Text(L("${total/60}ч ${total%60}м", "${total/60}h ${total%60}m"), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
                    Text(signed(total-prev) + L(" мин к прошлым 7 дням", " min vs prior 7 days"), color = Color.White, fontSize = 13.sp)
                }
                Ring(if (scored == 0) 0f else good.toFloat()/scored, if (scored == 0) "—" else "$good/$scored", L("без красных", "non-red"))
            }
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(12.dp)) {
                if (mission != null) {
                    val m = eng.missionStats(mission)
                    Text(mission.name + "  ·  " + L("цели", "goals") + " ${m.done}/${m.total}", fontWeight = FontWeight.Bold)
                }
                Text(L("Минуты фокуса · нажмите на дату", "Focus minutes · tap a date"), style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth().padding(top=8.dp)) {
                    days.forEach { result ->
                        val minutes = result.day?.focusMin ?: 0
                        val tint = colourOf(result.final)
                        Column(Modifier.weight(1f).clickable { open(Route.DayR(result.date.toString())) }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if(result.day == null) "—" else minutes.toString(), fontSize=12.sp)
                            Box(Modifier.height(58.dp), contentAlignment=Alignment.BottomCenter) {
                                Box(Modifier.size(18.dp, (5+50f*minutes.coerceAtLeast(0)/peak).dp).clip(RoundedCornerShape(6.dp)).background(tint))
                            }
                            Text(result.date.dayOfMonth.toString(),fontWeight=if(result.date==now) FontWeight.Black else FontWeight.Normal)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkInsights(eng:Engine, open:(Route)->Unit) {
    val rows=remember(eng.store,eng.today){ eng.weekLog() }
    val last=rows.lastOrNull() ?: return
    var selected by remember(last.start){ mutableStateOf(rows.lastIndex) }
    var expanded by remember { mutableStateOf(false) }
    var horizon by remember { mutableStateOf(4) }
    val i=selected.coerceIn(rows.indices)
    val w=rows[i]
    val hours={ m:Int -> "%.1f".format(m/60.0) }
    val business=rows.sumOf { it.business }
    val rate=if(last.target>0) last.total.toDouble()/last.target else 0.0
    val paths=listOf(98,75,50)
    val nearest=paths.minByOrNull { kotlin.math.abs(it-rate*100) }
    val closed=rows.filter { it.complete }
    val dateFmt=DateTimeFormatter.ofPattern("dd.MM.yy")
    val marks=listOf(Color(0xFF0DA891), Color(0xFF9372E8),Color(0xFF5288EB),Color(0xFFE39834),Color(0xFFDC6379))
    val aim=eng.t.focusPlanMin.coerceIn(0,1440)*7
    val future=last.total+rate*horizon*aim
    Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(22.dp)) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
            Text(L("Рабочий ритм","Work rhythm"),fontSize=20.sp,fontWeight=FontWeight.Bold)
            Text(L("По ","Through ")+last.days.last().date.format(dateFmt)+"   ·   "+L("недель ≥ 10 ч","weeks ≥ 10h")+"  ${closed.count { it.actual>=600 }}/${closed.size}",fontSize=12.sp)
            Text("${last.total/60}h ${last.total%60}m / ${hours(last.target)}h   ·   "+if(last.target>0)"%.1f%%".format(rate*100) else "—",fontWeight=FontWeight.Black,fontSize=20.sp)
            Text(L("Код / бизнес","Code / business")+"   ${hours(last.total-business)}h  /  ${hours(business)}h   ·   Ø ${hours(last.total/rows.sumOf{it.active})}h")
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(L("Прогноз","Projection"),Modifier.weight(1f),fontWeight=FontWeight.Bold)
                listOf(0,4,12).forEach { n -> Text(if(n==0)L("Сейчас","Now") else "+$n",Modifier.clickable{horizon=n}.padding(9.dp),color=if(n==horizon)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,fontWeight=if(n==horizon)FontWeight.Black else FontWeight.Normal) }
            }
            Canvas(Modifier.fillMaxWidth().height(126.dp)){
                val n=rows.size+horizon
                val peak=maxOf(1f,future.toFloat(),(last.target+horizon*aim).toFloat(),n*600f)
                fun pos(k:Int,v:Float)=Offset(size.width*k/n,size.height*(1-v/peak))
                for(g in 0..4) drawLine(Color.Gray.copy(alpha=.2f),pos(0,g*peak/4),pos(n,g*peak/4))
                for(j in 4 downTo 0){
                    var from=pos(0,0f)
                    for(k in 1..n){
                        val p=if(k<=rows.size)rows[k-1].target else last.target+(k-rows.size)*aim
                        val y=when(j){
                            0->if(k<=rows.size) rows[k-1].total.toFloat() else last.total+((k-rows.size)*rate*aim).toFloat()
                            4->k*600f
                            else->p*paths[j-1]/100f
                        }
                        val to=pos(k,y)
                        drawLine(marks[j].copy(alpha=if(k>rows.size).52f else 1f),from,to,if(j==0)3.dp.toPx() else 1.4.dp.toPx())
                        if(j==0 && k==i+1)drawCircle(marks[j],5.dp.toPx(),to)
                        from=to
                    }
                }
            }
            FlowRow(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                listOf(L("Факт","Actual"),"98%","75%","50%","10h").forEachIndexed { j,label ->
                    Text("● $label",color=marks[j],fontSize=12.sp,fontWeight=FontWeight.Bold)
                }
            }
            Text(L("Ближайший план","Nearest plan")+" ${if(last.target>0) "$nearest%" else "—"}  ·  +$horizon "+L("нед.","wk")+" ≈ ${hours(future.roundToInt())}h",fontSize=13.sp)
            HorizontalDivider()
            Row(verticalAlignment=Alignment.CenterVertically){
                OutlinedButton({selected=i-1},enabled=i>0){Text("‹")}
                Column(Modifier.weight(1f).padding(horizontal=8.dp)){
                    Text(w.label.ifBlank { L("Неделя","Week")+" ${i+1}" },fontWeight=FontWeight.Bold)
                    Text("#${i+1}  ·  ${w.start.format(dateFmt)}",fontSize=12.sp)
                }
                OutlinedButton({selected=i+1},enabled=i<rows.lastIndex){Text("›")}
            }
            Text("${hours(w.actual)} / ${hours(w.plan)}h   ·   ${w.ratio?.let { "%.1f%%".format(it*100) } ?: "—"}   ·   "+when { w.actual>=600->"✓ 10h"; !w.complete->L("В работе","Open");else->"< 10h" },fontWeight=FontWeight.Bold)
            Text(L("Код / бизнес","Code / business")+"  ${hours(w.actual-w.business)}h / ${hours(w.business)}h  ·  ${w.green} 🟢  ${w.blue} 🔵  ${w.red} 🔴")
            Text(L("Нарушения","Breaches")+" ${w.breaches}  ·  Σ ${hours(w.total)}h  ·  "+L("Порог","Floor")+" ${(i+1)*10}h")
            Text(paths.joinToString("   ") { "$it%  ${hours((w.target*it/100.0).roundToInt())}h" },fontSize=12.sp)
            val prev=rows.getOrNull(i-1)
            if(prev!=null)Text(L("К прошлой неделе","vs previous week")+"  %+.1fh".format((w.actual-prev.actual)/60.0))
            TextButton(onClick={expanded=!expanded}){ Text(L("Сравнить недели · календарь","Compare weeks · heatmap")+if(expanded)" −" else " +") }
            if(expanded) {
                val ranked=closed.filter { it.ratio!=null }.sortedBy{it.ratio}
                if(ranked.isNotEmpty()) Text(L("Лучший / низший план","Highest / lowest adherence")+"  #${rows.indexOf(ranked.last())+1} / #${rows.indexOf(ranked.first())+1}")
                rows.asReversed().forEachIndexed { j,row ->
                    Row(Modifier.fillMaxWidth().clickable { selected=rows.lastIndex-j }.padding(vertical=4.dp)){
                        Text(row.start.format(dateFmt),Modifier.weight(1f),fontWeight=if(row==w)FontWeight.Bold else FontWeight.Normal)
                        Text("${hours(row.actual)}h  ",fontSize=13.sp)
                        row.days.forEach { day ->
                            Box(Modifier.padding(1.dp).size(18.dp).clip(RoundedCornerShape(4.dp)).background(colourOf(day.final)).clickable {open(Route.DayR(day.date.toString()))})
                        }
                    }
                }
                Text(L("Дата — выбрать неделю. Цвет — открыть день. Бизнес входит в общий фокус, остальное — код. Прогноз по текущему плану без перерывов.","Tap a date to select a week or a color to open a day. Business is part of total focus, the rest counts as code. Forecast assumes no breaks."),fontSize=12.sp)
            }
        }
    }
}

/** What it still takes to win the running operation. */
@Composable
private fun OutlookCard(eng: Engine, m: Mission, onClick: () -> Unit) {
    val o = eng.outlook(m) ?: return
    val tint = if (o.lost) Palette.red else if (o.won) Palette.green else if (o.tight || o.total == 0) Palette.orange else Palette.violet
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(22.dp)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(tint))
            Text(o.describe(), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** The Scorecard sheet of the spreadsheet: which habits hold, which slip, and what costs the most red days. */
@Composable
private fun ScorecardCard(eng: Engine) {
    val s = remember(eng.store, eng.today) { eng.scorecard() } ?: return
    val fmt = DateTimeFormatter.ofPattern("dd.MM.yy")
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(L("Какие привычки держатся", "Which habits are holding"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(L("7 дней по ${s.last.format(fmt)} · неделя до этого · все дни", "7 days to ${s.last.format(fmt)} · the week before · all days"), style = MaterialTheme.typography.bodySmall)
            s.lines.forEach { HabitScore(it) }
            HorizontalDivider()
            s.weakest?.let { KeyValue(L("Самое слабое место", "Weakest right now"), "${it.habit.name} · ${pct(it.last7)}") }
            s.costliest?.let { (h, n) -> KeyValue(L("Чаще всего красит дни в красный", "Costs the most red days"), "${h.name} · $n/${s.reds}") }
            KeyValue(L("Дней с последнего красного", "Days since the last red"), s.sinceRed?.toString() ?: "—")
            s.rest.forEach { (h, n) -> KeyValue(L("Отдых: ", "Rest: ") + h.name, "$n / ${eng.t.restCap}") }
            KeyValue(L("Синие дни, где работы меньше 20 мин", "Blue days under 20 min of work"), "${s.blueUnderFloor}")
        }
    }
}

@Composable
private fun HabitScore(x: HabitLine) {
    val (word, tint) = when (x.level) {
        2 -> L("держится", "holding") to Palette.green
        1 -> L("проседает", "slipping") to Palette.orange
        0 -> L("не происходит", "not happening") to Palette.red
        else -> "—" to Palette.grey
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row {
            Text(x.habit.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${pct(x.last7)} · ${pct(x.prev7)} · ${pct(x.all)}", fontWeight = FontWeight.SemiBold)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxWidth((x.last7 ?: 0.0).toFloat()).height(6.dp).clip(RoundedCornerShape(3.dp)).background(tint))
        }
        Text(word + when (x.trend) { 1 -> L(", растёт", ", improving"); -1 -> L(", падает", ", getting worse"); else -> "" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
