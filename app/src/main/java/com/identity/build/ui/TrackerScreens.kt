package com.identity.build.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.identity.build.AppViewModel
import com.identity.build.data.AppData
import com.identity.build.data.DayEntry
import com.identity.build.data.DayType
import com.identity.build.data.Objective
import com.identity.build.data.Operation
import com.identity.build.data.Sports
import com.identity.build.logic.Colour
import com.identity.build.logic.DayResult
import com.identity.build.logic.Engine
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.math.roundToInt

// ---------------- Today ----------------

@Composable
fun TodayScreen(vm: AppViewModel, data: AppData, open: (Route) -> Unit) {
    val today = LocalDate.now()
    val eng = Engine(data, today)
    val r = eng.result(today)
    val op = eng.operationFor(today)
    val entry = eng.entry(today) ?: DayEntry(today.toString())
    val s = data.settings

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Column {
            Text(fmtDay(today), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (op != null) {
                val first = LocalDate.parse(op.start)
                val total = ChronoUnit.DAYS.between(first, LocalDate.parse(op.end))
                val day = ChronoUnit.DAYS.between(first, today) + 1
                Text(
                    "${op.name} · Day $day of $total" + if (op.motto.isNotBlank()) " · ${op.motto}" else "",
                    modifier = Modifier.clickable { open(Route.Op(op.id)) },
                )
            } else {
                Text("No active operation. Start one under Operations.")
            }
        } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard("5 AM streak", "${eng.currentStreak()}", Modifier.weight(1f), "goal ${s.streakGoal}")
                val bal = eng.latest?.let { eng.windowBalance(it) } ?: 0
                StatCard("Coding, last ${s.debtWindow} days", signed(bal) + " min", Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val nf = s.nicotineFreeSince?.let { runCatching { ChronoUnit.DAYS.between(LocalDate.parse(it), today) }.getOrNull() }
                StatCard("Nicotine-free", nf?.let { "$it days" } ?: "-", Modifier.weight(1f))
                val weak = eng.weakestTask()
                StatCard(
                    "Weakest task (7 days)",
                    weak?.let { pct(it.last7) } ?: "-",
                    Modifier.weight(1f),
                    weak?.name ?: "",
                )
            }
        }
        item { SectionTitle("Today's entry") }
        item { DayEditor(entry, r) { vm.upsertDay(it) } }
    }
}

fun signed(n: Int): String = if (n > 0) "+$n" else "$n"
fun pct(x: Double?): String = if (x == null) "-" else "${(x * 100).roundToInt()}%"

@Composable
fun StatusLine(r: DayResult) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Badge(if (r.final == Colour.OPEN) "Not opened yet" else r.final.label, colourOf(r.final))
        if (r.why.isNotBlank()) Text(r.why, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun DayEditor(e: DayEntry, r: DayResult, onChange: (DayEntry) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        StatusLine(r)
        Text("Day type", style = MaterialTheme.typography.labelLarge)
        ChipChoice(
            listOf("Normal", "Neutral", "Non-PC"),
            when (e.dayType) { DayType.NORMAL -> 0; DayType.NEUTRAL -> 1; DayType.NON_PC -> 2 },
            { i -> onChange(e.copy(dayType = when (i) { 1 -> DayType.NEUTRAL; 2 -> DayType.NON_PC; else -> DayType.NORMAL })) },
            allowNone = false,
        )
        Text("Woke 5:00–5:35 (anchor)", style = MaterialTheme.typography.labelLarge)
        ChipChoice(
            listOf("Yes", "No"),
            when (e.woke) { true -> 0; false -> 1; null -> -1 },
            { i -> onChange(e.copy(woke = when (i) { 0 -> true; 1 -> false; else -> null })) },
        )
        Text("Sports 15 min (anchor)", style = MaterialTheme.typography.labelLarge)
        ChipChoice(
            listOf("Done", "Missed", "Rest", "Sick"),
            when (e.sports) { Sports.Y -> 0; Sports.N -> 1; Sports.REST -> 2; Sports.SICK -> 3; null -> -1 },
            { i -> onChange(e.copy(sports = when (i) { 0 -> Sports.Y; 1 -> Sports.N; 2 -> Sports.REST; 3 -> Sports.SICK; else -> null })) },
        )
        Text("Core tasks", style = MaterialTheme.typography.labelLarge)
        CheckRow("Code core 30m", e.codeCore) { onChange(e.copy(codeCore = it)) }
        CheckRow("LeetCode 30m", e.leetCode) { onChange(e.copy(leetCode = it)) }
        CheckRow("Project 1h", e.project) { onChange(e.copy(project = it)) }
        CheckRow("German read 20m", e.germanRead) { onChange(e.copy(germanRead = it)) }
        CheckRow("German words 10m", e.germanWords) { onChange(e.copy(germanWords = it)) }
        CheckRow("English read 15m", e.englishRead) { onChange(e.copy(englishRead = it)) }
        Text("Minutes", style = MaterialTheme.typography.labelLarge)
        IntIn("Coding minutes", e.codingMin, { onChange(e.copy(codingMin = it)) }, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IntIn("Social before minimum (rule 7)", e.socialMin, { onChange(e.copy(socialMin = it)) }, Modifier.weight(1f))
            IntIn("Phone after waking (rule 8)", e.phoneMin, { onChange(e.copy(phoneMin = it)) }, Modifier.weight(1f))
        }
        SwitchRow("Other breach, e.g. bedtime (rule 10)", e.manualBreach) { onChange(e.copy(manualBreach = it)) }
        OutlinedTextField(
            value = e.note,
            onValueChange = { onChange(e.copy(note = it)) },
            label = { Text("Note") },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun DayScreen(vm: AppViewModel, data: AppData, date: String) {
    val d = LocalDate.parse(date)
    val eng = Engine(data)
    val entry = eng.entry(d) ?: DayEntry(date)
    var confirm by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(16.dp)) {
        item { Column {
            Text(fmtDay(d), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            eng.operationFor(d)?.let { Text(it.name) }
            Spacer(Modifier.height(8.dp))
            DayEditor(entry, eng.result(d)) { vm.upsertDay(it) }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { confirm = true }) { Text("Clear this day") }
        } }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Clear ${fmtDate(date)}?") },
            text = { Text("Everything entered for this day is removed.") },
            confirmButton = { TextButton(onClick = { vm.clearDay(date); confirm = false }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

// ---------------- Log ----------------

@Composable
fun LogScreen(data: AppData, open: (Route) -> Unit) {
    val eng = Engine(data)
    val days = eng.dates().reversed()
    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
        items(days, key = { it.toString() }) { d ->
            val r = eng.result(d)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { open(Route.Day(d.toString())) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(fmtDay(d), fontWeight = FontWeight.SemiBold)
                    val sub = listOfNotNull(
                        eng.operationFor(d)?.name,
                        r.entry?.codingMin?.takeIf { it > 0 }?.let { "$it min coding" },
                        r.why.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    if (sub.isNotEmpty()) {
                        Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.width(8.dp))
                Badge(if (r.final == Colour.OPEN) "Open" else r.final.label, colourOf(r.final))
            }
            HorizontalDivider()
        }
    }
}

// ---------------- Operations ----------------

@Composable
fun OpsScreen(vm: AppViewModel, data: AppData, open: (Route) -> Unit) {
    val eng = Engine(data)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(data.operations.reversed(), key = { it.id }) { op ->
                val st = eng.opStats(op)
                Card(Modifier.fillMaxWidth().clickable { open(Route.Op(op.id)) }) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(op.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Badge(st.result, stateColour(st.result))
                        }
                        if (op.motto.isNotBlank()) Text(op.motto, style = MaterialTheme.typography.bodySmall)
                        Text("${fmtDate(st.first.toString())} – ${fmtDate(st.last.toString())} (${st.plannedDays} days)")
                        Text("Green ${st.green} · Blue ${st.blue} · Red ${st.red} · Neutral ${st.neutral}")
                        Text("Coding ${"%.1f".format(st.codingHours)} h · Objectives ${st.done} of ${st.total}")
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
        ExtendedFloatingActionButton(
            onClick = {
                val start = LocalDate.now()
                val op = Operation(
                    id = UUID.randomUUID().toString(),
                    name = "New operation",
                    start = start.toString(),
                    end = start.plusDays(7).toString(),
                )
                vm.upsertOp(op)
                open(Route.Op(op.id))
            },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("New operation") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}

@Composable
fun OpScreen(vm: AppViewModel, data: AppData, id: String, back: () -> Unit) {
    val op = data.operations.firstOrNull { it.id == id } ?: return
    val st = Engine(data).opStats(op)
    var confirm by remember { mutableStateOf(false) }
    fun save(o: Operation) = vm.upsertOp(o)

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Result", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Badge(st.result, stateColour(st.result))
            }
            Text("Green ${st.green} · Blue ${st.blue} · Red ${st.red} · Neutral ${st.neutral} · Coding ${"%.1f".format(st.codingHours)} h")
            Text(
                "Win (rule 9): ${(data.settings.daysThreshold * 7).roundToInt()} of 7 days non-Red and " +
                    "${pct(data.settings.objectivesThreshold)} of objectives.",
                style = MaterialTheme.typography.bodySmall,
            )
        } }
        item { TextIn("Name", op.name, { save(op.copy(name = it)) }) }
        item { TextIn("Motto", op.motto, { save(op.copy(motto = it)) }) }
        item {
            DateIn("First day", op.start, { v -> v?.let { save(op.copy(start = it)) } }, clearable = false)
        }
        item {
            DateIn(
                "Last day",
                LocalDate.parse(op.end).minusDays(1).toString(),
                { v -> v?.let { save(op.copy(end = LocalDate.parse(it).plusDays(1).toString())) } },
                clearable = false,
            )
        }
        item { SectionTitle("Objectives (${st.done} of ${st.total} done)") }
        if (op.objectives.isEmpty() && (op.totalOverride ?: 0) > 0) {
            item { Column {
                Text("Recorded as counts only:", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IntIn("Done", op.doneOverride ?: 0, { save(op.copy(doneOverride = it)) }, Modifier.weight(1f))
                    IntIn("Total", op.totalOverride ?: 0, { save(op.copy(totalOverride = it)) }, Modifier.weight(1f))
                }
            } }
        }
        items(op.objectives, key = { it.id }) { ob ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = ob.done,
                    onCheckedChange = { c ->
                        save(op.copy(objectives = op.objectives.map {
                            if (it.id == ob.id) it.copy(done = c, doneDate = if (c) LocalDate.now().toString() else null) else it
                        }))
                    },
                )
                OutlinedTextField(
                    value = ob.text,
                    onValueChange = { t -> save(op.copy(objectives = op.objectives.map { if (it.id == ob.id) it.copy(text = t) else it })) },
                    modifier = Modifier.weight(1f),
                    supportingText = if (ob.doneDate != null) { { Text("Done ${fmtDate(ob.doneDate)}") } } else null,
                )
                IconButton(onClick = { save(op.copy(objectives = op.objectives.filter { it.id != ob.id })) }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Remove objective")
                }
            }
        }
        item {
            OutlinedButton(onClick = {
                save(op.copy(objectives = op.objectives + Objective(UUID.randomUUID().toString(), "")))
            }) { Text("Add objective") }
        }
        item { TextIn("Notes", op.notes, { save(op.copy(notes = it)) }, singleLine = false) }
        item { Column {
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { confirm = true }) { Text("Delete operation") }
        } }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete ${op.name}?") },
            text = { Text("The operation and its objectives are removed. Day entries stay.") },
            confirmButton = { TextButton(onClick = { confirm = false; back(); vm.deleteOp(op.id) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}
