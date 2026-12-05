package com.identity.build.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.identity.build.AppViewModel
import com.identity.build.data.AppData
import com.identity.build.data.BreachMode
import com.identity.build.data.Lists
import com.identity.build.logic.Engine
import java.io.File
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun MoreScreen(vm: AppViewModel, data: AppData, open: (Route) -> Unit) {
    val ctx = LocalContext.current
    var confirmImport by remember { mutableStateOf(false) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                vm.replaceAll(vm.repo.decode(text))
                Toast.makeText(ctx, "Backup restored", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(ctx, "That file isn't an Identity Build backup", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun exportBackup() {
        val f = File(Files.dir(ctx, "exports"), "identity-build-backup-${LocalDate.now()}.json")
        f.writeText(vm.repo.encode(data))
        Files.share(ctx, f, "application/json", f.name)
    }

    fun exportCsv() {
        val eng = Engine(data)
        val sb = StringBuilder()
        sb.append("Date,Operation,Day type,Woke,Sports,Code core,LeetCode,Project,German read,German words,English read,Coding min,Social min,Phone min,Manual breach,Status,Why\n")
        eng.dates().forEach { d ->
            val r = eng.result(d)
            val e = r.entry
            fun yn(b: Boolean?) = when (b) { true -> "Y"; false -> "N"; null -> "" }
            val cells = listOf(
                d.toString(), eng.operationFor(d)?.name ?: "", e?.dayType?.name ?: "",
                yn(e?.woke), e?.sports?.name ?: "",
                yn(e?.codeCore), yn(e?.leetCode), yn(e?.project), yn(e?.germanRead), yn(e?.germanWords), yn(e?.englishRead),
                (e?.codingMin ?: 0).toString(), (e?.socialMin ?: 0).toString(), (e?.phoneMin ?: 0).toString(),
                yn(e?.manualBreach), r.final.label, r.why,
            )
            sb.append(cells.joinToString(",") { "\"" + it.replace("\"", "\"\"") + "\"" }).append('\n')
        }
        val f = File(Files.dir(ctx, "exports"), "day-log-${LocalDate.now()}.csv")
        f.writeText(sb.toString())
        Files.share(ctx, f, "text/csv", f.name)
    }

    val rows: List<Triple<String, String, () -> Unit>> = listOf(
        Triple("Stats", "Record, task hit rates, operations", { open(Route.Stats) }),
        Triple("Rules", "Your 12 rules", { open(Route.Rules) }),
        Triple("Settings", "Limits, thresholds, dates", { open(Route.SettingsR) }),
        Triple("Export backup", "Everything in one file: send it to yourself", { exportBackup() }),
        Triple("Restore backup", "Replace the app's data with a backup file", { confirmImport = true }),
        Triple("Export day log (CSV)", "Opens in Excel or Google Sheets", { exportCsv() }),
    )
    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
        items(rows) { (title, sub, action) ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable { action() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(sub, style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider()
        }
        item {
            Text(
                "Scans and photos live inside the app. Export backup saves your records; send scans to yourself from each document.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
    if (confirmImport) {
        AlertDialog(
            onDismissRequest = { confirmImport = false },
            title = { Text("Restore a backup?") },
            text = { Text("Everything in the app is replaced by the backup. Export a backup first if you're unsure.") },
            confirmButton = {
                TextButton(onClick = { confirmImport = false; importer.launch(arrayOf("application/json", "*/*")) }) { Text("Choose file") }
            },
            dismissButton = { TextButton(onClick = { confirmImport = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun StatsScreen(data: AppData) {
    val eng = Engine(data)
    val overall = eng.overall()
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { SectionTitle("Overall record") }
        items(overall.entries.toList()) { (k, v) -> KeyVal(k, v.toString()) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                KeyVal("Current 5 AM streak", eng.currentStreak().toString())
                KeyVal("Longest 5 AM streak", "${eng.longestStreak()} (goal ${data.settings.streakGoal})")
                KeyVal("Coding hours", "%.1f".format(eng.codingHours()))
                val planned = eng.plannedHours()
                KeyVal("Coding vs plan", if (planned > 0) pct(eng.codingHours() / planned) else "-")
                KeyVal("Coding balance, last ${data.settings.debtWindow} days", eng.latest?.let { eng.windowBalance(it) }?.let { signed(it) + " min" } ?: "-")
                KeyVal("Coding balance, all time", signed(eng.allTimeBalance()) + " min")
            }
        }
        item { SectionTitle("Task hit rates (last 7 · previous 7 · all)") }
        items(eng.taskRates()) { t ->
            Row(Modifier.fillMaxWidth()) {
                Text(t.name, modifier = Modifier.weight(1f))
                Text("${pct(t.last7)} · ${pct(t.prev7)} · ${pct(t.all)}", fontWeight = FontWeight.SemiBold)
            }
        }
        item { SectionTitle("Operations") }
        items(data.operations.reversed()) { op ->
            val st = eng.opStats(op)
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(op.name, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${st.green + st.blue} of ${st.plannedDays - st.neutral} days non-Red · objectives ${st.done}/${st.total} · ${"%.1f".format(st.codingHours)} h",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Badge(st.result, stateColour(st.result))
            }
        }
    }
}

@Composable
private fun KeyVal(k: String, v: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(k, modifier = Modifier.weight(1f))
        Text(v, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun RulesScreen() {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(Lists.rules.withIndex().toList()) { (i, rule) ->
            Column {
                Text("${i + 1}. ${rule.first}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(rule.second)
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel, data: AppData) {
    val s = data.settings
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { SectionTitle("Daily limits") }
        item { IntIn("Planned coding minutes per normal day", s.codingPlanMin, { vm.setSettings(s.copy(codingPlanMin = it)) }, Modifier.fillMaxWidth()) }
        item { IntIn("Social minutes before the minimum (rule 7)", s.socialLimit, { vm.setSettings(s.copy(socialLimit = it)) }, Modifier.fillMaxWidth()) }
        item { IntIn("Phone minutes after waking (rule 8)", s.phoneLimit, { vm.setSettings(s.copy(phoneLimit = it)) }, Modifier.fillMaxWidth()) }
        item {
            Column {
                Text("What a breach does to the day (rule 12)", style = MaterialTheme.typography.labelLarge)
                ChipChoice(
                    listOf("Red", "Cap at Blue", "Count only"),
                    s.breachMode.ordinal,
                    { i -> vm.setSettings(s.copy(breachMode = BreachMode.entries[i.coerceAtLeast(0)])) },
                    allowNone = false,
                )
            }
        }
        item { SectionTitle("Operations (rule 9)") }
        item {
            IntIn("Non-Red days needed out of 7", (s.daysThreshold * 7).roundToInt(), {
                vm.setSettings(s.copy(daysThreshold = it.coerceIn(0, 7) / 7.0))
            }, Modifier.fillMaxWidth())
        }
        item {
            IntIn("Objectives needed (%)", (s.objectivesThreshold * 100).roundToInt(), {
                vm.setSettings(s.copy(objectivesThreshold = it.coerceIn(0, 100) / 100.0))
            }, Modifier.fillMaxWidth())
        }
        item { SectionTitle("Rest days and coding debt (rules 6 and 2)") }
        item { IntIn("Rest days allowed in any 7", s.restCap, { vm.setSettings(s.copy(restCap = it)) }, Modifier.fillMaxWidth()) }
        item { DateIn("Rest-day cap counts from", s.restCapFrom, { v -> v?.let { vm.setSettings(s.copy(restCapFrom = it)) } }, clearable = false) }
        item { IntIn("Coding debt window (days)", s.debtWindow, { vm.setSettings(s.copy(debtWindow = it.coerceAtLeast(1))) }, Modifier.fillMaxWidth()) }
        item { SectionTitle("Other") }
        item { IntIn("5 AM streak goal (days)", s.streakGoal, { vm.setSettings(s.copy(streakGoal = it)) }, Modifier.fillMaxWidth()) }
        item { DateIn("Nicotine-free since (reset it if you slip)", s.nicotineFreeSince, { vm.setSettings(s.copy(nicotineFreeSince = it)) }) }
        item { DateIn("Tracking started", s.trackStart, { v -> v?.let { vm.setSettings(s.copy(trackStart = it)) } }, clearable = false) }
        item { IntIn("Warn before an item expires (days)", s.itemWarnDays, { vm.setSettings(s.copy(itemWarnDays = it)) }, Modifier.fillMaxWidth()) }
        item { IntIn("Warn before a document expires (days)", s.docWarnDays, { vm.setSettings(s.copy(docWarnDays = it)) }, Modifier.fillMaxWidth()) }
    }
}
