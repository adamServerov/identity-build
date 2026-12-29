package app.sobran.ui

import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import app.sobran.AppVm
import app.sobran.data.Colour
import app.sobran.data.Dates
import app.sobran.data.Engine
import app.sobran.data.Kind
import app.sobran.data.L
import app.sobran.data.Logic
import app.sobran.data.Money
import app.sobran.data.Place
import app.sobran.data.PlaceKind
import app.sobran.data.Rec
import app.sobran.data.Repeat
import app.sobran.data.Review
import app.sobran.data.Store
import app.sobran.ultra.Ocr
import app.sobran.ultra.Pages
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Session-only Ultra state: hidden records are shown only after unlocking. */
object UltraState {
    var reveal by mutableStateOf(false)
}

fun sha256(s: String): String = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

private fun toast(ctx: android.content.Context, s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()

/** Asks for fingerprint / face / the phone's own screen lock. Calls [onFail] when none is set up. */
fun authenticate(act: FragmentActivity, title: String, onOk: () -> Unit, onFail: () -> Unit = {}) {
    val how = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    if (BiometricManager.from(act).canAuthenticate(how) != BiometricManager.BIOMETRIC_SUCCESS) { onFail(); return }
    val prompt = BiometricPrompt(act, ContextCompat.getMainExecutor(act), object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onOk()
    })
    prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(title).setAllowedAuthenticators(how).build())
}

// ---------------- reading scans ----------------

data class Hint(val label: String, val apply: (Rec) -> Rec)

/** Dates, amounts and numbers found in the recognised text, offered as one-tap fills. */
fun hints(r: Rec): List<Hint> {
    val t = r.ocr
    if (t.isBlank()) return emptyList()
    val out = mutableListOf<Hint>()
    val dates = Regex("""\b(\d{1,2})[./](\d{1,2})[./](\d{4})\b""").findAll(t).mapNotNull { m ->
        runCatching { LocalDate.of(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt()) }.getOrNull()
    }.distinct().sorted().toList()
    dates.firstOrNull()?.let { d -> out += Hint(L("Дата: ", "Date: ") + fmtDate(d.toString())) { it.copy(date = d.toString()) } }
    if (dates.size > 1) dates.last().let { d -> out += Hint(L("Срок: ", "Valid until: ") + fmtDate(d.toString())) { it.copy(dueDate = d.toString()) } }
    Regex("""(\d[\d  ]{0,9}[.,]\d{2})\s*(₽|руб|р\.|RUB)""", RegexOption.IGNORE_CASE).findAll(t).map { it.groupValues[1] }.firstOrNull()?.let { a ->
        Money.parse(a)?.let { kop -> out += Hint(L("Сумма: ", "Amount: ") + Money.fmt(kop)) { it.copy(amountKop = kop) } }
    }
    Regex("""(?:№|N[o°º]\.?|номер)\s*([A-ZА-Я0-9][A-ZА-Я0-9\-/]{2,})""", RegexOption.IGNORE_CASE).find(t)?.groupValues?.get(1)?.let { n ->
        out += Hint(L("Номер: ", "Number: ") + n) { it.copy(number = n) }
    }
    return out
}

private val PRESETS = listOf(
    Triple(L("+1 год", "+1 year"), 12L, ""), Triple(L("+2 года", "+2 years"), 24L, ""), Triple(L("+3 года", "+3 years"), 36L, ""),
    Triple(L("+5 лет", "+5 years"), 60L, ""), Triple(L("+10 лет", "+10 years"), 120L, ""),
)

/** Ultra additions on a record: read the scans, quick expiry dates, lent to, private, one PDF. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UltraRecord(vm: AppVm, r: Rec, save: (Rec) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(false) }
    var seenFiles by remember { mutableIntStateOf(r.files.size) }
    fun read() {
        if (reading || r.files.isEmpty()) return
        reading = true
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                r.files.joinToString("\n\n") { a -> Ocr.recognize(ctx, Files.file(ctx, a.path), a.mime, maxPages = if (app.sobran.data.personalUltra) Int.MAX_VALUE else 5) }.trim()
            }
            reading = false
            vm.get(r.id)?.let { cur ->
                if (!app.sobran.data.personalUltra) vm.save(cur.copy(ocr = text))
                else if (text.isNotBlank()) { vm.save(cur.copy(ocr = text)); ScanFill.fill(vm,cur,text,ctx) }
            }
            toast(ctx, if (text.isBlank()) L("Текст не найден", "No text found") else L("Текст распознан", "Text recognised"))
        }
    }
    // a new scan or photo: read it right away
    LaunchedEffect(r.files.size) {
        if (app.sobran.data.Lab.on && ScanFill.skipRead.remove(r.id)) { seenFiles = r.files.size; return@LaunchedEffect }
        if (Ocr.AVAILABLE && r.files.size > seenFiles) read()
        seenFiles = r.files.size
    }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(L("Ультра", "Ultra"), fontWeight = FontWeight.Bold, color = Palette.violet)
            if (Ocr.AVAILABLE && r.files.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(onClick = { read() }, enabled = !reading) {
                        Text(if (r.ocr.isBlank()) L("Распознать текст со сканов", "Read text from scans") else L("Распознать заново", "Read again"))
                    }
                    if (reading) { Spacer(Modifier.width(10.dp)); CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) }
                }
                if (app.sobran.data.Lab.on) {

                    val busy = r.id in ScanFill.busy
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(enabled = !busy && !reading, onClick = {
                            if (r.ocr.isBlank()) read()
                            sheet = true
                        }) { Text(L("Весь текст", "View Full Text")) }
                        FilledTonalButton(enabled = !busy && !reading, onClick = {
                            if (r.ocr.isNotBlank()) ScanFill.fill(vm, r, r.ocr, ctx)
                            else r.files.firstOrNull()?.let { a -> ScanFill.readAndFill(vm, ctx, r.id, Files.file(ctx, a.path), a.mime) }
                        }) { Text(L("Заполнить поля из скана", "Fill fields from the scan")) }
                        if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                    if (r.ocr.isNotBlank()) {
                        val prev = remember(r.ocr) { app.sobran.data.OcrClean.text(r.ocr).take(5) }
                        Text(prev.joinToString("\n") + if (prev.size >= 5) "\n…" else "", style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.clickable { sheet = true })
                    }
                    if (sheet && r.ocr.isNotBlank()) TextSheet(vm, r) { sheet = false }
                }
                if (r.ocr.isNotBlank() && !app.sobran.data.Lab.on) {
                    var all by remember { mutableStateOf(false) }
                    Text(if (all || r.ocr.length < 300) r.ocr else r.ocr.take(300) + "…", style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.clickable { all = !all })
                    val hs = hints(r)
                    if (hs.isNotEmpty()) {
                        Text(L("Найдено в тексте — нажмите, чтобы вписать:", "Found in the text — tap to fill in:"), style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            hs.forEach { h -> AssistChip(onClick = { save(h.apply(r)) }, label = { Text(h.label) }) }
                        }
                    }
                }
            }
            if (r.kind != Kind.PAYMENT) {
                Text(L("Срок действия от даты документа:", "Valid for, from the document date:"), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PRESETS.forEach { (label, months, _) ->
                        AssistChip(onClick = {
                            val from = Dates.parse(r.date) ?: LocalDate.now()
                            save(r.copy(dueDate = from.plusMonths(months).toString(), remindDays = 30))
                            toast(ctx, L("Напомню за 30 дней до срока", "I'll remind you 30 days before"))
                        }, label = { Text(label) })
                    }
                }
            }
            if (r.kind == Kind.THING || r.kind == Kind.DOCUMENT || r.kind == Kind.WARRANTY) {
                TextIn(L("Отдал(а) на время — кому", "Lent to"), r.lentTo, { v ->
                    save(r.copy(lentTo = v, lentSince = if (v.isBlank()) null else r.lentSince ?: Dates.today()))
                })
                if (r.lentTo.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                    val d = Dates.parse(r.lentSince)?.let { ChronoUnit.DAYS.between(it, LocalDate.now()) } ?: 0
                    Text(L("у ${r.lentTo} уже $d дн.", "with ${r.lentTo} for $d days"), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { save(r.copy(lentTo = "", lentSince = null)) }) { Text(L("Вернули", "Returned")) }
                }
            }
            SwitchRow(L("Скрытая запись — видна только после разблокировки", "Private — shown only after unlocking"), r.hidden) { save(r.copy(hidden = it)) }
            if (r.files.isNotEmpty()) {
                OutlinedButton(onClick = {
                    scope.launch {
                        val out = File(ctx.cacheDir, Files.safe(Logic.displayTitle(r)) + ".pdf")
                        val n = withContext(Dispatchers.IO) { Pages.mergeToPdf(r.files.map { Files.file(ctx, it.path) to it.mime }, out) }
                        if (n > 0) Files.shareFile(ctx, out, "application/pdf") else toast(ctx, L("Нечего собрать в PDF", "Nothing to put in a PDF"))
                    }
                }) { Text(L("Отправить одним PDF", "Share as one PDF")) }
            }
        }
    }
}

// ---------------- weekly review ----------------

@Composable
fun ReviewScreen(vm: AppVm, store: Store) {
    val today = LocalDate.now()
    val weekEnd = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).toString()
    val eng = Engine(store)
    val days = (0 until 7).map { today.minusDays(it.toLong()) }
    val res = days.map { eng.result(it).final }
    val focus = days.sumOf { eng.day(it)?.focusMin ?: 0 }
    val cur = store.missions.firstOrNull { it.start <= today.toString() && today.toString() < it.end }
    val rv = store.reviews.firstOrNull { it.weekEnd == weekEnd } ?: Review(weekEnd)
    fun put(x: Review) = vm.update { s -> s.copy(reviews = s.reviews.filter { it.weekEnd != x.weekEnd } + x.copy(upd = System.currentTimeMillis())) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(L("Неделя до ${fmtDate(weekEnd)}", "Week to ${fmtDate(weekEnd)}"), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        days.reversed().zip(res.reversed()).forEach { (d, c) ->
                            Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(colourOf(c)), contentAlignment = Alignment.Center) {
                                Text("${d.dayOfMonth}", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    val g = res.count { it == Colour.GREEN || it == Colour.GREEN_R }; val b = res.count { it == Colour.BLUE }; val red = res.count { it == Colour.RED }
                    Text(L("Зелёных $g · синих $b · красных $red", "Green $g · blue $b · red $red"))
                    Text(L("${eng.t.focusName}: ${focus / 60} ч ${focus % 60} мин", "${eng.t.focusName}: ${focus / 60} h ${focus % 60} min"), color = Palette.violet)
                    cur?.let { m -> Text(L("${m.name}: ${m.objectives.count { it.done }} из ${m.objectives.size} целей", "${m.name}: ${m.objectives.count { it.done }} of ${m.objectives.size} objectives")) }
                }
            }
        }
        item { TextIn(L("Что получилось", "What went well"), rv.good, { put(rv.copy(good = it)) }, singleLine = false) }
        item { TextIn(L("Что улучшить", "What to improve"), rv.improve, { put(rv.copy(improve = it)) }, singleLine = false) }
        item { TextIn(L("Главный фокус следующей недели", "Main focus for next week"), rv.focus, { put(rv.copy(focus = it)) }, singleLine = false) }
        val past = store.reviews.filter { it.weekEnd != weekEnd }.sortedByDescending { it.weekEnd }
        if (past.isNotEmpty()) item { SectionTitle(L("Прошлые недели", "Past weeks")) }
        items(past) { p ->
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(L("Неделя до ${fmtDate(p.weekEnd)}", "Week to ${fmtDate(p.weekEnd)}"), fontWeight = FontWeight.SemiBold)
                    if (p.focus.isNotBlank()) Text(L("Фокус: ", "Focus: ") + p.focus, style = MaterialTheme.typography.bodySmall)
                    if (p.good.isNotBlank()) Text("+ " + p.good, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

// ---------------- payment charts ----------------

private val SERIES = listOf(Color(0xFF7C5CFF), Color(0xFF2FD682), Color(0xFF4F8BFF), Color(0xFFFFA43A), Color(0xFF8A8F9C))

@Composable
fun PayChartsScreen(store: Store) {
    val paid = store.records.filter { it.kind == Kind.PAYMENT && it.paid && it.amountKop != null && Dates.parse(it.date) != null }
    val now = YearMonth.now()
    val months = (11 downTo 0).map { now.minusMonths(it.toLong()) }
    val cats = paid.groupBy { it.category.ifBlank { L("Без раздела", "No section") } }
        .mapValues { (_, v) -> v.sumOf { it.amountKop ?: 0 } }.entries.sortedByDescending { it.value }.map { it.key }
    val top = cats.take(4)
    fun catOf(r: Rec) = r.category.ifBlank { L("Без раздела", "No section") }.let { if (it in top) it else L("Другое", "Other") }
    val keys = top + if (cats.size > 4) listOf(L("Другое", "Other")) else emptyList()
    val byMonth = months.map { ym -> keys.map { k -> paid.filter { YearMonth.from(Dates.parse(it.date)) == ym && catOf(it) == k }.sumOf { it.amountKop ?: 0 } } }
    val max = (byMonth.maxOfOrNull { it.sum() } ?: 0L).coerceAtLeast(1)
    val loc = if (app.sobran.data.I18n.en) Locale.ENGLISH else Locale("ru")
    val year = now.year
    val who = paid.groupBy { it.counterparty.ifBlank { Logic.displayTitle(it) } }.map { (k, v) ->
        Triple(k, v.filter { Dates.parse(it.date)!!.year == year }.sumOf { it.amountKop ?: 0 }, v.filter { Dates.parse(it.date)!!.year == year - 1 }.sumOf { it.amountKop ?: 0 })
    }.filter { it.second > 0 || it.third > 0 }.sortedByDescending { it.second }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (paid.isEmpty()) {
            item { Text(L("Пока нет оплаченных платежей с суммой и датой.", "No paid payments with an amount and a date yet."), modifier = Modifier.padding(8.dp)) }
            return@LazyColumn
        }
        item {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(L("Оплачено по месяцам", "Paid per month"), fontWeight = FontWeight.Bold)
                    Text(L("Максимум: ", "Highest: ") + Money.fmt(max), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Canvas(Modifier.fillMaxWidth().height(180.dp)) {
                        val bw = size.width / months.size
                        byMonth.forEachIndexed { i, parts ->
                            var y = size.height
                            parts.forEachIndexed { k, v ->
                                val h = size.height * v / max
                                if (h > 0) drawRect(SERIES[k % SERIES.size], Offset(i * bw + bw * 0.15f, y - h), Size(bw * 0.7f, h))
                                y -= h
                            }
                        }
                    }
                    Row { months.forEach { m -> Text(m.month.getDisplayName(TextStyle.NARROW_STANDALONE, loc), Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 11.sp) } }
                    keys.forEachIndexed { k, name ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(SERIES[k % SERIES.size])); Spacer(Modifier.width(6.dp))
                            Text(name, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        item { SectionTitle(L("Кому и сколько: $year против ${year - 1}", "Who and how much: $year vs ${year - 1}")) }
        items(who) { (name, a, b) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), maxLines = 1)
                Text(Money.fmt(a), fontWeight = FontWeight.SemiBold)
                if (b > 0 && a > 0) {
                    val pct = (a - b) * 100 / b
                    Text("  " + (if (pct >= 0) "+" else "") + "$pct%", color = if (pct > 0) Palette.red else Palette.green, fontWeight = FontWeight.Bold)
                }
            }
        }
        item { Text(L("Сравнение с прошлым годом — за весь год; для текущего года это сумма с января.", "Compared with all of last year; the current year counts from January."), style = MaterialTheme.typography.bodySmall) }
    }
}

// ---------------- lent items ----------------

@Composable
fun LentScreen(vm: AppVm, store: Store, open: (Route) -> Unit) {
    val list = store.records.filter { it.lentTo.isNotBlank() }.sortedBy { it.lentSince ?: "" }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (list.isEmpty()) item {
            Text(L("Ничего не отдано. В карточке вещи или документа впишите, кому вы её дали — она появится здесь.",
                "Nothing is lent out. In a thing's or document's card, write whom you gave it to and it shows up here."), modifier = Modifier.padding(8.dp))
        }
        items(list, key = { it.id }) { r ->
            val d = Dates.parse(r.lentSince)?.let { ChronoUnit.DAYS.between(it, LocalDate.now()) } ?: 0
            Card(Modifier.fillMaxWidth().clickable { open(Route.RecR(r.id)) }, shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Logic.displayTitle(r), fontWeight = FontWeight.SemiBold)
                        Text(L("у ${r.lentTo} · $d дн.", "with ${r.lentTo} · $d days"), style = MaterialTheme.typography.bodySmall, color = if (d > 30) Palette.orange else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { vm.save(r.copy(lentTo = "", lentSince = null)) }) { Text(L("Вернули", "Returned")) }
                }
            }
        }
    }
}

// ---------------- QR labels for places ----------------

@Composable
fun LabelsScreen(store: Store, open: (Route) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val rooms = store.places.filter { it.parentId == null }
    fun labelsFor(ids: Collection<String>): List<Pages.Label> = store.places.filter { it.id in ids }.map { p ->
        Pages.Label(p.id, if (p.code.isNotBlank()) "№${p.code}" else "", Logic.placeLabel(p), Logic.placePath(store, p.parentId))
    }
    fun share(name: String, labels: List<Pages.Label>) = scope.launch {
        val out = File(ctx.cacheDir, Files.safe(name) + ".pdf")
        val n = withContext(Dispatchers.IO) { Pages.labelsPdf(labels, out) }
        if (n > 0) Files.shareFile(ctx, out, "application/pdf") else toast(ctx, L("Нет мест для наклеек", "No places for labels"))
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Button(onClick = {
                val opts = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
                GmsBarcodeScanning.getClient(ctx, opts).startScan()
                    .addOnSuccessListener { code ->
                        val id = Pages.placeIdFrom(code.rawValue)
                        if (id != null && store.places.any { it.id == id }) open(Route.PlaceR(id))
                        else toast(ctx, L("Это не наклейка Собрана", "That's not a Sobran label"))
                    }
                    .addOnFailureListener { toast(ctx, L("Сканер недоступен", "Scanner unavailable")) }
            }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(L("Найти место по наклейке", "Find a place by its label")) }
        }
        item {
            Text(L("Наклейки: QR-код, номер и название. Распечатайте лист, приклейте на ящики и полки — сканирование откроет место со всем, что в нём лежит.",
                "Labels: a QR code, the number and the name. Print the sheet and stick them on drawers and shelves; scanning one opens the place and everything in it."),
                style = MaterialTheme.typography.bodySmall)
        }
        if (store.places.isEmpty()) item { Text(L("Сначала добавьте места в Архиве → Места.", "Add places first in Archive → Places.")) }
        else item {
            OutlinedButton(onClick = { share(L("наклейки все", "labels all"), labelsFor(store.places.map { it.id })) }, modifier = Modifier.fillMaxWidth()) {
                Text(L("Наклейки для всех мест (${store.places.size})", "Labels for all places (${store.places.size})"))
            }
        }
        items(rooms, key = { it.id }) { room ->
            val ids = Logic.subtree(store, room.id)
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(Logic.placeLabel(room) + L(" · мест: ${ids.size}", " · places: ${ids.size}"), Modifier.weight(1f))
                    TextButton(onClick = { share(Logic.placeLabel(room), labelsFor(ids)) }) { Text(L("Наклейки", "Labels")) }
                }
            }
        }
    }
}

// ---------------- app lock ----------------

@Composable
fun LockSettingsScreen(vm: AppVm, store: Store) {
    val ctx = LocalContext.current
    val act = ctx.findActivity() as FragmentActivity
    val st = store.settings
    var pin by remember { mutableStateOf("") }
    val hidden = vm.store.value.records.count { it.hidden }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            SwitchRow(L("Замок при входе в приложение", "Lock the app on opening"), st.lockOn) { on ->
                if (!on) authenticate(act, L("Выключить замок", "Turn off the lock"), { vm.setSettings(st.copy(lockOn = false)) }, { vm.setSettings(st.copy(lockOn = false)) })
                else authenticate(act, L("Включить замок", "Turn on the lock"), { vm.setSettings(st.copy(lockOn = true)) }, {
                    if (st.lockPin.isNotBlank()) vm.setSettings(st.copy(lockOn = true))
                    else toast(ctx, L("На телефоне нет блокировки экрана — задайте PIN ниже", "This phone has no screen lock — set a PIN below"))
                })
            }
        }
        item { Text(L("Открывается отпечатком, лицом или блокировкой экрана телефона. Запирается, когда приложение свёрнуто дольше 30 секунд.", "Opens with fingerprint, face or the phone's screen lock. Locks when the app has been in the background for over 30 seconds."), style = MaterialTheme.typography.bodySmall) }
        item {
            OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8) }, label = { Text(L("Запасной PIN приложения (4–8 цифр)", "Backup app PIN (4–8 digits)")) },
                singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth())
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.setSettings(st.copy(lockPin = sha256(pin))); pin = ""; toast(ctx, L("PIN сохранён", "PIN saved")) }, enabled = pin.length >= 4) { Text(L("Сохранить PIN", "Save PIN")) }
                if (st.lockPin.isNotBlank()) TextButton(onClick = { vm.setSettings(st.copy(lockPin = "")) }) { Text(L("Убрать PIN", "Remove PIN")) }
            }
        }
        item { SectionTitle(L("Скрытые записи: $hidden", "Private records: $hidden")) }
        item {
            Text(L("В карточке записи включите «Скрытая запись». Такие записи не видны в списках, поиске и на главном экране, пока вы их не покажете.",
                "Turn on «Private» in a record's card. Such records stay out of lists, search and the home screen until you show them."), style = MaterialTheme.typography.bodySmall)
        }
        item {
            if (UltraState.reveal) FilledTonalButton(onClick = { UltraState.reveal = false }) { Text(L("Спрятать снова", "Hide again")) }
            else Button(onClick = {
                authenticate(act, L("Показать скрытые записи", "Show private records"), { UltraState.reveal = true }, {
                    if (st.lockPin.isBlank()) UltraState.reveal = true else toast(ctx, L("Откройте замком приложения", "Unlock with the app lock"))
                })
            }, enabled = hidden > 0) { Text(L("Показать скрытые", "Show private records")) }
        }
    }
}

/** Full-screen lock; fingerprint / face / screen lock, or the backup PIN. */
@Composable
fun LockScreen(pinHash: String, onUnlock: () -> Unit) {
    val ctx = LocalContext.current
    val act = ctx.findActivity() as FragmentActivity
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val ask = { authenticate(act, L("Собран", "Sobran"), onUnlock, {}) }
    LaunchedEffect(Unit) { ask() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("🔒", fontSize = 48.sp)
        Spacer(Modifier.height(12.dp))
        Text(L("Собран заперт", "Sobran is locked"), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(20.dp))
        Button(onClick = ask, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(L("Разблокировать", "Unlock")) }
        if (pinHash.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8); wrong = false }, label = { Text(L("или PIN приложения", "or the app PIN")) }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), isError = wrong,
                modifier = Modifier.fillMaxWidth())
            TextButton(onClick = { if (sha256(pin) == pinHash) onUnlock() else wrong = true }) { Text(L("Открыть по PIN", "Open with PIN")) }
        }
    }
}

// ---------------- first run ----------------

@Composable
fun OnboardingScreen(vm: AppVm, store: Store) {
    var page by remember { mutableIntStateOf(0) }
    val pages = listOf(
        Triple("📂", L("Все бумаги в одном месте", "All your papers in one place"),
            L("Сканируйте документы, договоры, чеки и гарантии. Ультра сама распознаёт текст: дату, сумму, номер — и ищет внутри сканов.",
                "Scan documents, contracts, receipts and warranties. Ultra reads the text by itself: date, amount, number — and searches inside the scans.")),
        Triple("📦", L("Каждая вещь знает своё место", "Every thing knows its place"),
            L("Комнаты, шкафы, ящики с номерами. Печатайте QR-наклейки: сканируете ящик — видите, что в нём.",
                "Rooms, wardrobes, numbered drawers. Print QR labels: scan a drawer and see what's inside.")),
        Triple("🎯", L("Дни, миссии, рост", "Days, missions, growth"),
            L("Якоря и задачи дня, таймер, недельные миссии, обзор недели и виджет на главном экране. ПК-версия — с графом связей.",
                "Daily anchors and tasks, a timer, weekly missions, a weekly review and a home-screen widget. The PC version has a link graph.")),
    )
    val (icon, title, text) = pages[page]
    fun finish(sample: Boolean) {
        if (sample) addSample(vm)
        vm.setSettings(vm.store.value.settings.copy(onboarded = true))
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(icon, fontSize = 64.sp)
        Spacer(Modifier.height(18.dp))
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pages.indices.forEach { i -> Box(Modifier.size(if (i == page) 10.dp else 8.dp).clip(CircleShape).background(if (i == page) Palette.violet else MaterialTheme.colorScheme.outlineVariant)) }
        }
        Spacer(Modifier.height(28.dp))
        if (page < pages.lastIndex) {
            Button(onClick = { page++ }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(L("Дальше", "Next")) }
            TextButton(onClick = { finish(false) }) { Text(L("Пропустить", "Skip")) }
        } else {
            Button(onClick = { finish(false) }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(L("Начать", "Start")) }
            if (store.records.isEmpty()) OutlinedButton(onClick = { finish(true) }, modifier = Modifier.fillMaxWidth()) { Text(L("Начать с примером", "Start with an example")) }
        }
    }
}

/** A small example to look around with: a room, a wardrobe, a drawer, a contract with a payment, a passport, a lent drill. */
private fun addSample(vm: AppVm) {
    val room = vm.addPlace(null, PlaceKind.ROOM)
    val wardrobe = vm.addPlace(room.id, PlaceKind.FURNITURE)
    val drawer = vm.addPlace(wardrobe.id, PlaceKind.DRAWER)
    val today = LocalDate.now()
    val power = vm.newRec(Kind.CONTRACT).copy(title = L("Электроэнергия", "Electricity"), counterparty = L("Энергосбыт", "Power company"), amountKop = 185000,
        repeat = Repeat.MONTHLY, dueDate = today.plusDays(10).toString())
    vm.save(power)
    vm.recordPayment(power.id)
    vm.save(vm.newRec(Kind.DOCUMENT, placeId = drawer.id).copy(title = L("Паспорт (пример)", "Passport (example)"), date = today.minusYears(5).toString(),
        dueDate = today.plusYears(5).toString(), notes = "#" + L("документы", "documents")))
    vm.save(vm.newRec(Kind.THING, placeId = wardrobe.id).copy(title = L("Дрель", "Drill"), lentTo = L("Сергей", "Sergey"), lentSince = today.minusDays(12).toString()))
}

// ---------------- Sobran Pro (the sale app) ----------------

private val PRO_FEATURES = listOf(
    L("Программа для Windows: работает без телефона и сама синхронизируется с ним по Wi-Fi за 3 секунды; граф связей и прогноз траектории",
        "Windows app: works without the phone and syncs with it over Wi-Fi within 3 seconds; link graph and trajectory forecast"),
    L("Умный сканер без интернета: читает русский и английский текст в договорах, чеках и счетах, ищет внутри сканов, заполняет дату, сумму и номер в одно касание",
        "Smart offline scanner: reads Russian and English in contracts, receipts and invoices, searches inside scans, fills in date, amount and number in one tap"),
    L("QR-наклейки для полок, ящиков и коробок — сканируете и сразу видите, что внутри; «Кому отдал»; напоминания о сроке документа на 1–10 лет",
        "QR stickers for shelves, drawers and boxes: scan to see what's inside; \"Lent to\"; document expiry reminders 1–10 years ahead"),
    L("Замок: отпечаток, лицо или PIN для личных записей; многостраничный скан — одним PDF",
        "Lock: fingerprint, face or PIN for private records; a multi-page scan as one PDF"),
    L("А также: обзор недели, графики платежей, виджет и плитка таймера",
        "Also: weekly review, payment charts, home-screen widget and focus tile"),
)

/** Status, key entry (also how a purchase is restored on a new phone), and what Pro adds. */
@Composable
fun ProScreen(vm: AppVm, store: Store) {
    val ctx = LocalContext.current
    val info = app.sobran.data.License.check(store.settings.license)
    val canBuy = app.sobran.BuildConfig.REQUIRE_LICENSE && !app.sobran.BuildConfig.PLAY &&
        info == null && app.sobran.BuildConfig.SUPPORT_EMAIL.isNotBlank()
    fun checkout(url: String) {
        if (!canBuy || url.isBlank()) return
        val open = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
        try {
            ctx.startActivity(open)
        } catch (_: android.content.ActivityNotFoundException) {
            toast(ctx, L("Установите браузер или напишите в поддержку", "Install a browser or contact support"))
        } catch (_: SecurityException) {
            toast(ctx, L("Не удалось открыть оплату. Напишите в поддержку", "Cannot open checkout. Contact support"))
        }
    }
    var key by remember { mutableStateOf("") }
    var err by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (info != null) L("Собран Ultra включён", "Sobran Ultra is on") else L("Сейчас: бесплатная версия", "Now: the free version"),
                        fontSize = 20.sp, fontWeight = FontWeight.Black, color = if (info != null) Palette.green else MaterialTheme.colorScheme.onSurface)
                    if (info != null) {
                        Text(L("Лицензия: ", "Licence: ") + info.email)
                        Text(info.until?.let { L("Действует до ${fmtDate(it)}", "Valid until ${fmtDate(it)}") } ?: L("Навсегда", "Forever"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { SectionTitle(L("Что даёт Ultra", "What Ultra adds")) }
        if (info == null) item {
            Text(L("290 ₽ в год или 690 ₽ навсегда", "290 ₽ a year or 690 ₽ forever"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Palette.violet)
        }
        items(PRO_FEATURES) { f -> Text("✓  $f") }
        if (canBuy) item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(L("Разовый платёж через ЮKassa, без автопродления. Укажите e-mail при оформлении. После подтверждения оплаты мы вручную отправим ключ и ссылку на версию для Windows.",
                    "One-time payment via YooKassa, no automatic renewal. Enter your email at checkout. Once payment is confirmed, we manually email your key and the Windows link."))
                if (app.sobran.BuildConfig.BUY_URL.isNotBlank()) {
                    Button(onClick = { checkout(app.sobran.BuildConfig.BUY_URL) },
                        modifier = Modifier.fillMaxWidth()) { Text(L("Выбрать тариф и оплатить", "Choose a plan and pay")) }
                } else {
                    Button(onClick = { checkout(app.sobran.BuildConfig.YEAR_URL) },
                        modifier = Modifier.fillMaxWidth()) { Text(L("Купить на год · 290 ₽", "Buy one year · 290 ₽")) }
                    Button(onClick = { checkout(app.sobran.BuildConfig.LIFETIME_URL) },
                        modifier = Modifier.fillMaxWidth()) { Text(L("Купить навсегда · 690 ₽", "Buy lifetime · 690 ₽")) }
                }
                Text(L("Если ключ не пришёл, напишите нам. Не оплачивайте повторно.",
                    "If your key is missing, contact us before paying again."), style = MaterialTheme.typography.bodySmall)
            }
        }
        item { SectionTitle(if (info == null) L("Ввести ключ", "Enter a key") else L("Заменить ключ", "Replace the key")) }
        item {
            Text(L("Ключ приходит на e-mail после покупки. На новом телефоне введите тот же ключ — Ultra восстановится.",
                "The key arrives by e-mail after purchase. On a new phone enter the same key and Ultra comes back."), style = MaterialTheme.typography.bodySmall)
        }
        item {
            OutlinedTextField(key, { key = it; err = false }, label = { Text("SOBRAN-…") }, isError = err, modifier = Modifier.fillMaxWidth(), minLines = 2)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val i = app.sobran.data.License.check(key)
                    if (i != null) { vm.setSettings(vm.store.value.settings.copy(license = key.filterNot { it.isWhitespace() })); key = ""; toast(ctx, L("Ultra включён. Спасибо!", "Ultra is on. Thank you!")) }
                    else err = true
                }, enabled = key.isNotBlank()) { Text(L("Активировать", "Activate")) }
                if (info != null) TextButton(onClick = { vm.setSettings(vm.store.value.settings.copy(license = "")); app.sobran.PcServer.stop(ctx) }) { Text(L("Убрать ключ", "Remove the key")) }
            }
        }
        if (err) item { Text(L("Ключ не подходит: проверьте, что он скопирован целиком.", "That key doesn't work: check it was copied whole."), color = Palette.red) }
        if (app.sobran.BuildConfig.SUPPORT_EMAIL.isNotBlank()) item {
            Text(L("Вопросы и потерянный ключ: ", "Questions or a lost key: ") + app.sobran.BuildConfig.SUPPORT_EMAIL, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Shown in place of a Pro feature in the free version. */
@Composable
fun ProLocked(what: String, open: (Route) -> Unit) {
    Card(Modifier.fillMaxWidth().clickable { open(Route.ProR) }, shape = RoundedCornerShape(22.dp)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🔒", fontSize = 22.sp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(what, fontWeight = FontWeight.SemiBold)
                Text(L("Доступно в Собран Ultra", "Available in Sobran Ultra"), style = MaterialTheme.typography.bodySmall, color = Palette.violet)
            }
        }
    }
}
