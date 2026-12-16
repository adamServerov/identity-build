package app.sobran.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.sobran.AppVm
import app.sobran.data.DocParse
import app.sobran.data.L
import app.sobran.data.Lab
import app.sobran.data.OcrClean
import app.sobran.data.Rec
import app.sobran.ultra.Ocr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Sobran Ultra · мой: scan-and-fill, the full text of a scan, and the flash on fields that were filled in. */
object ScanFill {
    /** Records whose new scan is being read by scan-and-fill: the usual auto-read skips them. */
    val skipRead = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /** Record id → fields just filled in (they flash for a moment). */
    val flash = androidx.compose.runtime.mutableStateMapOf<String, Set<String>>()

    /** Record ids being read right now (shows the spinner). */
    val busy = androidx.compose.runtime.mutableStateListOf<String>()

    /** Outlives the screen, so leaving the record while it reads still fills it in. */
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Main)

    private fun toast(ctx: Context, s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()

    /** Reads [a] (just attached to the record) and fills the record's fields from what it says. */
    fun readAndFill(vm: AppVm, context: Context, id: String, file: java.io.File, mime: String, passport: Boolean = false) {
        val ctx = context.applicationContext
        busy += id
        scope.launch {
            val t0 = System.currentTimeMillis()
            val text = withContext(Dispatchers.Default) { runCatching { Ocr.recognize(ctx, file, mime, maxPages = Int.MAX_VALUE, passport = passport) }.getOrDefault("") }
            busy -= id
            val cur = vm.get(id) ?: return@launch
            if (text.isBlank()) { toast(ctx, L("Текст на скане не найден", "No text found on the scan")); return@launch }
            vm.save(cur.copy(ocr = listOf(cur.ocr, text).filter { it.isNotBlank() }.joinToString("\n\n")))
            fill(vm, cur, text, ctx, System.currentTimeMillis() - t0, passport)
        }
    }

    /** Fills empty fields of [r] from [text] and saves. */
    fun fill(vm: AppVm, r: Rec, text: String, ctx: Context, ms: Long? = null, passport: Boolean = false) {
        if (!app.sobran.data.personalUltra) {
            applyScan(vm,r,ctx,ms,app.sobran.data.ScanFields.parse(text, passport = passport))
            return
        }
        busy += r.id
        scope.launch {
            val report = try {
                withContext(Dispatchers.Default) { app.sobran.data.DocumentReader.analyse(text,passport) }
            } catch (e: Exception) {
                toast(ctx,L("Не удалось разобрать текст","Could not analyse text"))
                return@launch
            } finally { busy -= r.id }
            val latest = vm.get(r.id) ?: return@launch
            applyScan(vm,latest.copy(scanType=report.fields.type, scanDescription=latest.scanDescription.ifBlank { report.description },
                scanSources=report.sources,scanIssues=report.issues),ctx,ms,report.fields)
        }
    }

    private fun applyScan(vm: AppVm,r: Rec,ctx: Context,ms: Long?,found: DocParse.Result) {
        val (n, keys) = DocParse.applyTo(r, found)
        vm.save(n)
        flash[r.id] = keys
        val what = keys.mapNotNull { FIELD_NAMES[it] }.joinToString(", ")
        val sec = ms?.let { L(" за %.1f с", " in %.1f s").format(it / 1000.0) }.orEmpty()
        toast(
            ctx,
            when {
                keys.isEmpty() -> L("Текст прочитан$sec, но новых полей для заполнения нет", "Text read$sec, but nothing new to fill in")
                found.type.isNotBlank() -> L("${found.type}$sec: заполнено — $what. Проверьте.", "${found.type}$sec: filled — $what. Please check.")
                else -> L("Заполнено$sec: $what. Проверьте.", "Filled$sec: $what. Please check.")
            },
        )
    }

    val FIELD_NAMES = mapOf(
        "holder" to L("владелец", "holder"), "kind" to L("тип", "type"), "title" to L("название", "name"), "number" to L("номер", "number"),
        "counterparty" to L("организация", "organisation"), "date" to L("дата", "date"), "dueDate" to L("срок", "valid until"),
        "amountKop" to L("сумма", "amount"), "notes" to L("заметки", "notes"),
    )
}

/** Wraps a field: when it has just been filled from a scan, it glows for a moment. Plain in other builds. */
@Composable
fun Hl(recId: String, key: String, content: @Composable () -> Unit) {
    if (!Lab.on) { content(); return }
    val on = ScanFill.flash[recId]?.contains(key) == true
    val c by animateColorAsState(if (on) Color(0x5584CC16) else Color.Transparent, tween(if (on) 200 else 1600), label = "hl")
    Box(Modifier.fillMaxWidth().background(c, RoundedCornerShape(12.dp)).padding(horizontal = if (on) 4.dp else 0.dp)) { content() }
}

/** The big button at the top of a new record: scan a document and fill the form from it. */
@Composable
fun ScanFillCard(vm: AppVm, r: Rec) {
    var passport by androidx.compose.runtime.saveable.rememberSaveable(r.id) { mutableStateOf(false) }
    val ctx = LocalContext.current
    val adders = rememberAdders { a ->
        val cur = vm.get(r.id) ?: return@rememberAdders
        ScanFill.skipRead += r.id
        vm.save(cur.copy(files = cur.files + a))
        ScanFill.readAndFill(vm, ctx, r.id, Files.file(ctx, a.path), a.mime, passport)
    }
    val busy = r.id in ScanFill.busy
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SwitchRow(L("Паспорт РФ", "Russian passport"), passport) { if (!busy) passport = it }
            if (passport) Text(L("Снимите разворот целиком, включая номер сбоку и две строки внизу.",
                "Include both pages, the side number and both lines at the bottom."), style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = adders.scan, enabled = !busy, modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Palette.lime, contentColor = Color(0xFF14161B)),
            ) { Text(L("📷  Сканировать и заполнить", "📷  Scan & Auto-Fill"), fontSize = 17.sp, fontWeight = FontWeight.Black) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = adders.photo, enabled = !busy) { Text(L("Фото", "Photo")) }
                OutlinedButton(onClick = adders.file, enabled = !busy) { Text(L("Из файла", "From a file")) }
                if (busy) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    Text(L("Читаю…", "Reading…"), style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(
                L("Паспорт, права, СНИЛС, полис, договор, чек, квитанция — тип, название, номер, владелец, даты и сумма впишутся сами.",
                    "Passport, licence, SNILS, policy, contract, receipt, bill: type, name, number, holder, dates and amount fill in by themselves."),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Full-screen, clean text of the scans: copy all, tap a line to copy it, or put it into a field. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TextSheet(vm: AppVm, r: Rec, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val lines = remember(r.ocr) {
        r.ocr.split(Regex("\n{2,}")).flatMap { block -> OcrClean.text(block).map { l -> l } + "" }.dropLastWhile { it.isBlank() }
    }
    fun copy(s: String, what: String) {
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Собран", s))
        Toast.makeText(ctx, what, Toast.LENGTH_SHORT).show()
    }
    var menuFor by remember { mutableStateOf(-1) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(L("Весь текст", "Full text"), fontSize = 22.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                    TextButton(onClick = onClose) { Text(L("Закрыть", "Close")) }
                }
                Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { copy(lines.joinToString("\n"), L("Весь текст скопирован", "All text copied")) }) { Text(L("Копировать всё", "Copy All")) }
                    FilledTonalButton(onClick = { ScanFill.fill(vm, vm.get(r.id) ?: r, r.ocr, ctx); onClose() }) { Text(L("Заполнить поля", "Fill fields")) }
                }
                Text(
                    L("Нажмите строку — скопируется. Долгое нажатие — вписать в поле.", "Tap a line to copy it. Long-press to put it into a field."),
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp, 8.dp),
                )
                HorizontalDivider()
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    itemsIndexed(lines) { i, l ->
                        if (l.isBlank()) { Spacer(Modifier.height(14.dp)); HorizontalDivider(); return@itemsIndexed }
                        Box {
                            Text(
                                l, fontSize = 17.sp, lineHeight = 23.sp,
                                modifier = Modifier.fillMaxWidth()
                                    .combinedClickable(onClick = { copy(l, L("Скопировано: ", "Copied: ") + l.take(40)) }, onLongClick = { menuFor = i })
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                            )
                            DropdownMenu(expanded = menuFor == i, onDismissRequest = { menuFor = -1 }) {
                                @Composable fun put(label: String, f: (Rec) -> Rec) = DropdownMenuItem(text = { Text(label) }, onClick = {
                                    vm.get(r.id)?.let { vm.save(f(it)) }
                                    menuFor = -1
                                    Toast.makeText(ctx, L("Вписано", "Done"), Toast.LENGTH_SHORT).show()
                                })
                                put(L("→ Владелец", "→ Holder")) { it.copy(holder = l) }
                                put(L("→ Название", "→ Name")) { it.copy(title = l) }
                                put(L("→ Номер", "→ Number")) { it.copy(number = l) }
                                put(L("→ Организация / кем выдан", "→ Organisation / issued by")) { it.copy(counterparty = l) }
                                put(L("→ Добавить в заметки", "→ Add to notes")) { it.copy(notes = listOf(it.notes, l).filter { s -> s.isNotBlank() }.joinToString("\n")) }
                                DocParse.dates(l).firstOrNull()?.let { d ->
                                    put(L("→ Дата: ", "→ Date: ") + d) { it.copy(date = d.toString()) }
                                    put(L("→ Срок: ", "→ Valid until: ") + d) { it.copy(dueDate = d.toString()) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Timer: add or take away any number of minutes, or set what's left / what's done exactly. */
@Composable
fun TimerAdjustDialog(
    running: Boolean,
    hasTarget: Boolean,
    onShift: (Int) -> Unit,
    onSetLeft: (Int) -> Unit,
    onSetDone: (Int) -> Unit,
    onClose: () -> Unit,
) {
    var v by remember { mutableStateOf("") }
    val n = v.filter { it.isDigit() }.take(4).toIntOrNull()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (running) L("Поправить таймер", "Adjust the timer") else L("Время за сегодня", "Today's time")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = v, onValueChange = { v = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text(L("Минуты", "Minutes")) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { n?.let { onShift(-it); onClose() } }, enabled = n != null, modifier = Modifier.weight(1f)) { Text(L("− Отнять", "− Take")) }
                    Button(onClick = { n?.let { onShift(it); onClose() } }, enabled = n != null, modifier = Modifier.weight(1f)) { Text(L("+ Добавить", "+ Add")) }
                }
                if (running && hasTarget) {
                    FilledTonalButton(onClick = { n?.let { onSetLeft(it); onClose() } }, enabled = n != null, modifier = Modifier.fillMaxWidth()) {
                        Text(L("Осталось ровно ${n ?: "…"} мин", "Exactly ${n ?: "…"} min left"))
                    }
                }
                FilledTonalButton(onClick = { n?.let { onSetDone(it); onClose() } }, enabled = n != null, modifier = Modifier.fillMaxWidth()) {
                    Text(if (running) L("Уже сделано ровно ${n ?: "…"} мин", "Exactly ${n ?: "…"} min done") else L("Сегодня сделано ровно ${n ?: "…"} мин", "Exactly ${n ?: "…"} min done today"))
                }
                Text(
                    if (running) (if (hasTarget) L("«Отнять» и «Добавить» меняют отведённое время.", "Take and Add change the time set for this session.")
                    else L("«Отнять» и «Добавить» меняют уже засчитанное время.", "Take and Add change the time counted so far."))
                    else L("Поправит минуты, записанные за сегодня.", "Corrects the minutes logged today."),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onClose) { Text(L("Отмена", "Cancel")) } },
    )
}

/** "1 ч 30 мин", "45 мин". */
fun hm(min: Int): String = when {
    min >= 60 && min % 60 == 0 -> L("${min / 60} ч", "${min / 60} h")
    min >= 60 -> L("${min / 60} ч ${min % 60} мин", "${min / 60} h ${min % 60} min")
    else -> L("$min мин", "$min min")
}
