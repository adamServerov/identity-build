@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.sobran.ui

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

fun resultColour(r: String): Color = when (r) {
    "Победа" -> Palette.green
    "Поражение", "Не завершена" -> Palette.red
    "Идёт" -> Palette.violet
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
                                "${mission.name} · день $n из $all",
                                color = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.clickable { open(Route.MissionR(mission.id)) },
                            )
                            if (mission.motto.isNotBlank()) Text("«${mission.motto}»", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text("Миссия не запущена", color = Color.White.copy(alpha = 0.85f))
                        }
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.2f))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        ) {
                            Text(
                                if (r.final == Colour.OPEN) "День не начат" else r.final.ru,
                                color = Color.White, fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Ring(if (total == 0) 0f else doneCount.toFloat() / total, "$doneCount/$total", "сделано")
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile("Серия", "${eng.streak()}", Modifier.weight(1f), "дней · цель ${t.streakGoal}", Palette.lime)
                val bal = eng.latest?.let { eng.windowBalance(it) }
                Tile(t.focusName + " за 7 дней", bal?.let { signed(it) } ?: "—", Modifier.weight(1f), "мин к плану", Palette.violet)
                if (t.freeLabel.isNotBlank() && t.freeSince != null) {
                    val n = Dates.parse(t.freeSince)?.let { ChronoUnit.DAYS.between(it, today) } ?: 0
                    Tile(t.freeLabel, "$n", Modifier.weight(1f), "дней", Palette.pink)
                }
            }
        }
        item { FocusTimer(vm, store, day) }
        if (alerts.isNotEmpty()) {
            item {
                Card(Modifier.fillMaxWidth().clickable { open(Route.Archive) }, shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Требует внимания: ${alerts.size}", fontWeight = FontWeight.Bold, color = Palette.orange)
                        alerts.take(3).forEach { a ->
                            Text("${Logic.displayTitle(a.rec)} — ${a.text}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        item { SectionTitle("Мой день") }
        item { DayEditor(eng, day, r) { vm.saveDay(it) } }
        if (eng.habits.isEmpty()) {
            item { OutlinedButton(onClick = { open(Route.Habits) }) { Text("Добавить привычки") } }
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
                    Text("${day.focusMin} мин сегодня", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("план ${store.tracker.focusPlanMin} мин", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (start != null) {
                TextButton(onClick = { vm.cancelTimer() }) { Text("Сброс") }
                Button(onClick = { vm.stopTimer() }) { Text("Стоп") }
            } else {
                Button(
                    onClick = { vm.startTimer() },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.lime, contentColor = Color(0xFF14161B)),
                ) { Text("Старт", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
fun DayEditor(eng: Engine, day: Day, r: DayResult, onChange: (Day) -> Unit) {
    val d = LocalDate.parse(day.date)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusPill(r)
        ChipChoice(DayType.entries.map { it.ru }, day.type.ordinal, { i ->
            onChange(day.copy(type = DayType.entries[i.coerceAtLeast(0)]))
        }, allowNone = false)
        if (eng.anchors.isNotEmpty()) Text("Якоря", style = MaterialTheme.typography.labelLarge, color = Palette.lime)
        eng.anchors.forEach { h -> AnchorRow(h, day.marks[h.id], eng.anchorMet(h, d, day)) { m -> onChange(day.copy(marks = setMark(day.marks, h.id, m))) } }
        if (eng.core.isNotEmpty()) Text("Задачи", style = MaterialTheme.typography.labelLarge, color = Palette.violet)
        eng.core.forEach { h ->
            val need = day.type != DayType.LIGHT || h.lightOk
            HabitCheck(h.name + if (!need) " (не нужно сегодня)" else "", day.marks[h.id] == Mark.DONE) { c ->
                onChange(day.copy(marks = setMark(day.marks, h.id, if (c) Mark.DONE else null)))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IntIn("${eng.t.focusName}, мин", day.focusMin, { onChange(day.copy(focusMin = it)) }, Modifier.weight(1f))
            if (eng.t.phoneLimit > 0) IntIn("Телефон утром, мин", day.phoneMin, { onChange(day.copy(phoneMin = it)) }, Modifier.weight(1f))
        }
        SwitchRow("Нарушение правил", day.breach) { onChange(day.copy(breach = it)) }
        OutlinedTextField(value = day.note, onValueChange = { onChange(day.copy(note = it)) }, label = { Text("Заметка") }, modifier = Modifier.fillMaxWidth())
    }
}

private fun setMark(marks: Map<String, Mark>, id: String, m: Mark?): Map<String, Mark> =
    if (m == null) marks - id else marks + (id to m)

@Composable
private fun AnchorRow(h: Habit, mark: Mark?, met: Boolean, onMark: (Mark?) -> Unit) {
    Card(shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (met) Palette.green else if (mark != null) Palette.red else Palette.grey))
                Spacer(Modifier.width(8.dp))
                Text(h.name, fontWeight = FontWeight.SemiBold)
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
private fun HabitCheck(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = checked, onCheckedChange = onChange)
            Text(label, color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
        }
    }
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
                    Text("12 недель", fontWeight = FontWeight.Bold)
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
            item { Text("Дневник пуст. Отметьте сегодняшний день на вкладке «Сегодня».", modifier = Modifier.padding(8.dp)) }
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
                        r.day?.focusMin?.takeIf { it > 0 }?.let { "$it мин" },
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
        item { OutlinedButton(onClick = { confirm = true }) { Text("Очистить день") } }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Очистить ${Dates.fmt(date)}?") },
            text = { Text("Все отметки за этот день будут удалены.") },
            confirmButton = { TextButton(onClick = { vm.clearDay(date); confirm = false }) { Text("Очистить") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Отмена") } },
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
                            Text("Миссии", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                            Text("Неделя с названием, девизом и целями. Победа — если 5 из 7 дней не красные и выполнено 70% целей.", color = Color.White)
                            Text("Неудачная неделя — это одна проигранная миссия, а не провал всего плана.", color = Color.White.copy(alpha = 0.85f))
                            Button(
                                onClick = { open(Route.MissionR(vm.newMission().id)) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Palette.violet),
                            ) { Text("Начать первую миссию", fontWeight = FontWeight.Bold) }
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
                            Badge(st.result, resultColour(st.result))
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
                        Text("Цели: ${st.done} из ${st.total} · ${eng.t.focusName}: ${st.focusMin / 60} ч ${st.focusMin % 60} мин")
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
        ExtendedFloatingActionButton(
            onClick = { open(Route.MissionR(vm.newMission().id)) },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("Новая миссия") },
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
                Text("Итог", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Badge(st.result, resultColour(st.result))
            }
        }
        item {
            Text(
                "Зелёных ${st.green} · синих ${st.blue} · красных ${st.red} · нейтральных ${st.neutral}\n" +
                    "Победа: ${(store.tracker.daysThreshold * 7).roundToInt()} из 7 дней не красные и ${pct(store.tracker.objectivesThreshold)} целей",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        item { TextIn("Название", m.name, { save(m.copy(name = it)) }) }
        item { TextIn("Девиз", m.motto, { save(m.copy(motto = it)) }) }
        item { DateIn("Первый день", m.start, { v -> v?.let { save(m.copy(start = it)) } }, clearable = false) }
        item {
            DateIn("Последний день", LocalDate.parse(m.end).minusDays(1).toString(), { v ->
                v?.let { save(m.copy(end = LocalDate.parse(it).plusDays(1).toString())) }
            }, clearable = false)
        }
        item { SectionTitle("Цели (${st.done} из ${st.total})") }
        items(m.objectives, key = { it.id }) { ob ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = ob.done, onCheckedChange = { c ->
                    save(m.copy(objectives = m.objectives.map { if (it.id == ob.id) it.copy(done = c, doneDate = if (c) Dates.today() else null) else it }))
                })
                OutlinedTextField(
                    value = ob.text,
                    onValueChange = { tx -> save(m.copy(objectives = m.objectives.map { if (it.id == ob.id) it.copy(text = tx) else it })) },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Цель, которую можно проверить") },
                )
                IconButton(onClick = { save(m.copy(objectives = m.objectives.filter { it.id != ob.id })) }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Удалить цель")
                }
            }
        }
        item {
            FilledTonalButton(onClick = { save(m.copy(objectives = m.objectives + Objective(UUID.randomUUID().toString(), ""))) }) {
                Text("Добавить цель")
            }
        }
        item { TextIn("Заметки", m.notes, { save(m.copy(notes = it)) }, singleLine = false) }
        item { OutlinedButton(onClick = { confirm = true }) { Text("Удалить миссию") } }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Удалить «${m.name}»?") },
            text = { Text("Отметки дней останутся.") },
            confirmButton = { TextButton(onClick = { confirm = false; back(); vm.deleteMission(m.id) }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Отмена") } },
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
                Tile("Серия", "${eng.streak()}", Modifier.weight(1f), "сейчас", Palette.lime)
                Tile("Рекорд", "${eng.bestStreak()}", Modifier.weight(1f), "дней подряд", Palette.violet)
                val mins = store.days.sumOf { it.focusMin }
                Tile(eng.t.focusName, "${mins / 60}", Modifier.weight(1f), "часов всего", Palette.pink)
            }
        }
        item { SectionTitle("Дни") }
        items(eng.overall().entries.toList()) { (k, v) -> KeyValue(k, v.toString()) }
        item { SectionTitle("Привычки: эта неделя · прошлая") }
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
        item { SectionTitle("Миссии") }
        items(store.missions.reversed()) { m ->
            val st = eng.missionStats(m)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(m.name, fontWeight = FontWeight.SemiBold)
                    Text("${st.green + st.blue} из ${st.days - st.neutral} дней · цели ${st.done}/${st.total}", style = MaterialTheme.typography.bodySmall)
                }
                Badge(st.result, resultColour(st.result))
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
                "Якоря — то, без чего день красный (подъём, спорт). Задачи — то, что делает день зелёным.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        items(store.habits, key = { it.id }) { h ->
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { TextIn("Название", h.name, { vm.saveHabit(h.copy(name = it)) }) }
                        Column {
                            IconButton(onClick = { vm.moveHabit(h.id, -1) }) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Выше") }
                            IconButton(onClick = { vm.moveHabit(h.id, 1) }) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Ниже") }
                        }
                    }
                    ChipChoice(listOf("Якорь", "Задача"), h.type.ordinal, { i ->
                        vm.saveHabit(h.copy(type = if (i == 0) HabitType.ANCHOR else HabitType.CORE))
                    }, allowNone = false)
                    if (h.type == HabitType.ANCHOR) {
                        SwitchRow("Можно «Отдых» (как у спорта)", h.allowRest) { vm.saveHabit(h.copy(allowRest = it)) }
                    } else {
                        SwitchRow("Нужно и в лёгкий день", h.lightOk) { vm.saveHabit(h.copy(lightOk = it)) }
                    }
                    Row {
                        SwitchRow("На паузе", h.archived) { vm.saveHabit(h.copy(archived = it)) }
                    }
                    TextButton(onClick = { deleting = h }) { Text("Удалить") }
                }
            }
        }
        item { Button(onClick = { vm.newHabit() }) { Text("Добавить привычку") } }
    }
    deleting?.let { h ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Удалить «${h.name}»?") },
            text = { Text("Отметки этой привычки в прошлых днях перестанут учитываться. Чтобы сохранить историю, поставьте её на паузу.") },
            confirmButton = { TextButton(onClick = { vm.deleteHabit(h.id); deleting = null }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Отмена") } },
        )
    }
}

@Composable
fun RulesScreen(vm: AppVm, store: Store) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Ваши правила. Меняйте их между миссиями, а не посреди.", style = MaterialTheme.typography.bodySmall) }
        items(store.rules.indices.toList()) { i ->
            Row(verticalAlignment = Alignment.Top) {
                Text("${i + 1}.", fontWeight = FontWeight.Bold, color = Palette.violet, modifier = Modifier.padding(top = 18.dp, end = 8.dp))
                OutlinedTextField(
                    value = store.rules[i],
                    onValueChange = { tx -> vm.setRules(store.rules.toMutableList().also { it[i] = tx }) },
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { vm.setRules(store.rules.filterIndexed { j, _ -> j != i }) }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Удалить правило")
                }
            }
        }
        item { FilledTonalButton(onClick = { vm.setRules(store.rules + "") }) { Text("Добавить правило") } }
    }
}

@Composable
fun TrackerSettingsScreen(vm: AppVm, store: Store) {
    val t = store.tracker
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { SectionTitle("Фокус") }
        item { TextIn("Как называется ваше главное дело", t.focusName, { vm.setTracker(t.copy(focusName = it.take(24))) }) }
        item { IntIn("План на обычный день, мин", t.focusPlanMin, { vm.setTracker(t.copy(focusPlanMin = it)) }, Modifier.fillMaxWidth()) }
        item { IntIn("Окно погашения недобора, дней", t.debtWindow, { vm.setTracker(t.copy(debtWindow = it.coerceAtLeast(1))) }, Modifier.fillMaxWidth()) }
        item { SectionTitle("Дни") }
        item { IntIn("Отдых для якорей: не больше раз за 7 дней", t.restCap, { vm.setTracker(t.copy(restCap = it)) }, Modifier.fillMaxWidth()) }
        item { IntIn("Лимит телефона утром, мин (0 — не следить)", t.phoneLimit, { vm.setTracker(t.copy(phoneLimit = it)) }, Modifier.fillMaxWidth()) }
        item {
            Column {
                Text("Что делает нарушение", style = MaterialTheme.typography.labelLarge)
                ChipChoice(BreachMode.entries.map { it.ru }, t.breachMode.ordinal, { i ->
                    vm.setTracker(t.copy(breachMode = BreachMode.entries[i.coerceAtLeast(0)]))
                }, allowNone = false)
            }
        }
        item { IntIn("Цель серии, дней", t.streakGoal, { vm.setTracker(t.copy(streakGoal = it)) }, Modifier.fillMaxWidth()) }
        item { SectionTitle("Миссии") }
        item {
            IntIn("Не красных дней из 7 для победы", (t.daysThreshold * 7).roundToInt(), {
                vm.setTracker(t.copy(daysThreshold = it.coerceIn(0, 7) / 7.0))
            }, Modifier.fillMaxWidth())
        }
        item {
            IntIn("Выполнить целей, %", (t.objectivesThreshold * 100).roundToInt(), {
                vm.setTracker(t.copy(objectivesThreshold = it.coerceIn(0, 100) / 100.0))
            }, Modifier.fillMaxWidth())
        }
        item { SectionTitle("Счётчик «без…»") }
        item { TextIn("Например: Без сигарет, Без сахара", t.freeLabel, { vm.setTracker(t.copy(freeLabel = it.take(20))) }) }
        item { DateIn("С какого дня", t.freeSince, { vm.setTracker(t.copy(freeSince = it)) }) }
    }
}
