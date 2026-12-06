@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.sobran.ui

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sobran.AppVm
import app.sobran.data.Alert
import app.sobran.data.Dates
import app.sobran.data.Kind
import app.sobran.data.Logic
import app.sobran.data.Money
import app.sobran.data.Rec
import app.sobran.data.Store
import java.io.File
import java.time.LocalDate

fun kindColour(k: Kind): Color = when (k) {
    Kind.DOCUMENT -> Color(0xFF2B6CB0)
    Kind.CONTRACT -> Color(0xFF6B46C1)
    Kind.PAYMENT -> Color(0xFF2F855A)
    Kind.WARRANTY -> Color(0xFFB7791F)
    Kind.THING -> Color(0xFF4A5568)
}

val Overdue = Color(0xFFC53030)
val Soon = Color(0xFFDD6B20)

@Composable
fun RecRow(r: Rec, onClick: () -> Unit, extra: String = "") {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(Logic.displayTitle(r), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOf(Logic.subtitle(r), extra).filter { it.isNotBlank() }.joinToString(" · ")
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Badge(r.kind.ru, kindColour(r.kind))
    }
}

@Composable
private fun AlertCard(a: Alert, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = (if (a.overdue) Overdue else Soon).copy(alpha = 0.12f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Logic.displayTitle(a.rec), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    a.text + (a.rec.amountKop?.let { " · " + Money.fmt(it) } ?: ""),
                    color = if (a.overdue) Overdue else Soon,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Badge(a.rec.kind.ru, kindColour(a.rec.kind))
        }
    }
}

// ---------------- Главная ----------------

@Composable
fun ArchiveHome(vm: AppVm, store: Store, open: (Route) -> Unit) {
    val ctx = LocalContext.current
    var q by rememberSaveable { mutableStateOf("") }
    val alerts = Logic.alerts(store)
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && store.settings.remindersOn &&
            !app.sobran.Notifier.canNotify(ctx) && store.records.isNotEmpty()
        ) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    // A new record with the first file already attached, then open it.
    fun createWith(a: app.sobran.data.Attachment) {
        val r = vm.newRec()
        vm.save(r.copy(files = listOf(a)))
        open(Route.RecR(r.id))
    }
    val adders = rememberAdders { a -> createWith(a) }

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            OutlinedTextField(
                value = q,
                onValueChange = { q = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Поиск: название, номер, организация") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            )
        }
        if (q.isNotBlank()) {
            val res = Logic.search(store, q)
            item { Text("Найдено: ${res.size}", modifier = Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.labelLarge) }
            items(res, key = { it.id }) { r ->
                val where = Logic.placePath(store, r.placeId)
                RecRow(r, { open(Route.RecR(r.id)) }, if (where.isNotBlank()) "лежит: $where" else r.category)
                HorizontalDivider()
            }
            return@LazyColumn
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = adders.scan, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("Сканировать документ", style = MaterialTheme.typography.titleMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = adders.photo, modifier = Modifier.weight(1f)) { Text("Фото") }
                    FilledTonalButton(onClick = adders.file, modifier = Modifier.weight(1f)) { Text("Файл") }
                    FilledTonalButton(onClick = { open(Route.RecR(vm.newRec().id)) }, modifier = Modifier.weight(1f)) { Text("Вручную") }
                }
            }
        }
        item {
            val now = LocalDate.now()
            val month = store.records.filter {
                it.kind == Kind.PAYMENT && it.paid && Dates.parse(it.date)?.let { d -> d.year == now.year && d.month == now.month } == true
            }.sumOf { it.amountKop ?: 0L }
            Text(
                "Записей: ${store.records.size} · Оплачено в этом месяце: ${Money.fmt(month).ifBlank { "0 ₽" }}",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        if (alerts.isNotEmpty()) {
            item { SectionHeader("Требует внимания (${alerts.size})") }
            items(alerts, key = { "a_" + it.rec.id }) { a ->
                Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { AlertCard(a) { open(Route.RecR(a.rec.id)) } }
            }
        }
        if (store.records.isEmpty()) {
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Здесь будут ваши документы", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Отсканируйте бумагу, и она сразу станет записью: укажите тип, раздел, где лежит оригинал, и свяжите с другими записями.")
                    Text("Например: квитанция за воду → связана с договором с водоканалом; чек за замену масла → раздел «Автомобиль».")
                    Text("На вкладке «Места» опишите комнату, шкаф, полки и ящики с номерами — и поиск подскажет, где что лежит.")
                    Text("У договора можно задать сумму и график платежей. Кнопка «Записать оплату» создаст платёж, свяжет его с договором и напомнит о следующем.")
                }
            }
        } else {
            val recent = store.records.sortedByDescending { it.updated }.take(15)
            item { SectionHeader("Недавние") }
            items(recent, key = { "r_" + it.id }) { r -> RecRow(r, { open(Route.RecR(r.id)) }, r.category); HorizontalDivider() }
        }
    }
}

@Composable
fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
    )
}

// ---------------- Папки ----------------

@Composable
fun FoldersScreen(vm: AppVm, store: Store, open: (Route) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    val year = LocalDate.now().year
    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
            val names = store.categories + (if (store.records.any { it.category.isBlank() }) listOf("") else emptyList())
            items(names, key = { "c_$it" }) { c ->
                val recs = store.records.filter { it.category == c }
                val paid = recs.filter { it.kind == Kind.PAYMENT && it.paid && Dates.parse(it.date)?.year == year }.sumOf { it.amountKop ?: 0L }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { open(Route.Folder(c)) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(c.ifBlank { "Без раздела" }, fontWeight = FontWeight.SemiBold)
                        val parts = mutableListOf("записей: ${recs.size}")
                        if (paid > 0) parts += "оплачено в $year: ${Money.fmt(paid)}"
                        Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    }
                }
                HorizontalDivider()
            }
        }
        FloatingActionButton(onClick = { adding = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
            Icon(Icons.Filled.Add, contentDescription = "Новый раздел")
        }
    }
    if (adding) NameDialog("Новый раздел", "") { name -> if (name != null) vm.addCategory(name); adding = false }
}

@Composable
fun NameDialog(title: String, initial: String, onDone: (String?) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, label = { Text("Название") }) },
        confirmButton = { TextButton(onClick = { onDone(text) }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Отмена") } },
    )
}

@Composable
fun FolderScreen(vm: AppVm, store: Store, name: String, open: (Route) -> Unit, back: () -> Unit) {
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val recs = store.records.filter { it.category == name }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
            if (name.isNotBlank()) {
                item {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { renaming = true }) { Text("Переименовать") }
                        OutlinedButton(onClick = { deleting = true }) { Text("Удалить раздел") }
                    }
                }
            }
            if (recs.isEmpty()) item { Text("В этом разделе пока ничего нет.", modifier = Modifier.padding(16.dp)) }
            Kind.entries.forEach { k ->
                val rows = recs.filter { it.kind == k }.sortedByDescending { it.date ?: it.updated }
                if (rows.isNotEmpty()) {
                    item(key = "k_$k") { SectionHeader("${k.ruMany} (${rows.size})") }
                    items(rows, key = { it.id }) { r -> RecRow(r, { open(Route.RecR(r.id)) }); HorizontalDivider() }
                }
            }
        }
        FloatingActionButton(
            onClick = { open(Route.RecR(vm.newRec(category = name).id)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) { Icon(Icons.Filled.Add, contentDescription = "Новая запись") }
    }
    if (renaming) NameDialog("Переименовать раздел", name) { n -> if (n != null) { vm.renameCategory(name, n); back() }; renaming = false }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Удалить раздел «$name»?") },
            text = { Text("Записи не удаляются: они попадут в «Без раздела».") },
            confirmButton = { TextButton(onClick = { deleting = false; back(); vm.deleteCategory(name) }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Отмена") } },
        )
    }
}

// ---------------- Платежи ----------------

@Composable
fun PaymentsScreen(vm: AppVm, store: Store, open: (Route) -> Unit) {
    var cat by rememberSaveable { mutableStateOf("") }
    val year = LocalDate.now().year
    val pays = store.records.filter { it.kind == Kind.PAYMENT && !it.archived && (cat.isBlank() || it.category == cat) }
    val unpaid = pays.filter { !it.paid }.sortedBy { it.dueDate ?: "9999" }
    val paid = pays.filter { it.paid }
    val byMonth = paid.groupBy { (Dates.parse(it.date) ?: LocalDate.MIN).withDayOfMonth(1) }.toSortedMap(compareByDescending<LocalDate> { it })
    val contracts = store.records.filter { it.kind == Kind.CONTRACT && it.repeat != app.sobran.data.Repeat.NONE && (cat.isBlank() || it.category == cat) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
            item {
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(selected = cat.isBlank(), onClick = { cat = "" }, label = { Text("Все") })
                    store.categories.filter { c -> store.records.any { it.kind == Kind.PAYMENT && it.category == c } }.forEach { c ->
                        FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) })
                    }
                }
            }
            item {
                val total = paid.filter { Dates.parse(it.date)?.year == year }.sumOf { it.amountKop ?: 0L }
                Text(
                    "Оплачено в $year году: ${Money.fmt(total).ifBlank { "0 ₽" }}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            if (contracts.isNotEmpty()) {
                item { SectionHeader("Регулярные платежи") }
                items(contracts, key = { "c_" + it.id }) { c ->
                    val next = Dates.fmt(c.dueDate)
                    RecRow(c, { open(Route.RecR(c.id)) }, (c.repeat.ru + if (next.isNotBlank()) ", следующий $next" else "").lowercase())
                    HorizontalDivider()
                }
            }
            if (unpaid.isNotEmpty()) {
                item { SectionHeader("К оплате (${unpaid.size})") }
                items(unpaid, key = { "u_" + it.id }) { r ->
                    RecRow(r, { open(Route.RecR(r.id)) }, r.dueDate?.let { "до " + Dates.fmt(it) } ?: "")
                    HorizontalDivider()
                }
            }
            byMonth.forEach { (m, list) ->
                item(key = "m_$m") {
                    SectionHeader(
                        (if (m == LocalDate.MIN) "Без даты" else Dates.monthTitle(m)) + " — " + Money.fmt(list.sumOf { it.amountKop ?: 0L }).ifBlank { "0 ₽" },
                    )
                }
                items(list.sortedByDescending { it.date }, key = { "p_" + it.id }) { r -> RecRow(r, { open(Route.RecR(r.id)) }, r.category); HorizontalDivider() }
            }
            if (pays.isEmpty() && contracts.isEmpty()) {
                item {
                    Text(
                        "Платежей пока нет. Добавьте договор с суммой и графиком (например, водоканал — каждый месяц), " +
                            "и записывайте оплаты одной кнопкой. Или добавьте разовый платёж через «+».",
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
        FloatingActionButton(
            onClick = { open(Route.RecR(vm.newRec(Kind.PAYMENT, cat).id)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) { Icon(Icons.Filled.Add, contentDescription = "Новый платёж") }
    }
}

// ---------------- Ещё ----------------

@Composable
fun BackupScreen(vm: AppVm, store: Store) {
    val ctx = LocalContext.current
    var confirmRestore by remember { mutableStateOf(false) }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val data = ctx.contentResolver.openInputStream(uri)?.use { vm.repo.readBackup(it) }
                    ?: throw IllegalArgumentException()
                vm.replaceAll(data)
                Toast.makeText(ctx, "Копия восстановлена: записей ${data.records.size}", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(ctx, "Это не резервная копия Собран", Toast.LENGTH_LONG).show()
            }
        }
    }
    val s = store.settings
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { SectionHeader("Напоминания") }
        item { SwitchRow("Уведомлять о платежах и сроках", s.remindersOn) { vm.setSettings(s.copy(remindersOn = it)) } }
        item {
            IntIn("Предупреждать об истечении документов за (дней)", s.expiryWarnDays, {
                vm.setSettings(s.copy(expiryWarnDays = it.coerceIn(0, 365)))
            }, Modifier.fillMaxWidth())
        }
        item { SectionHeader("Резервная копия") }
        item {
            Text("Всё: дневник, миссии, записи и файлы — в одном архиве. Отправьте его себе в Telegram или на почту, чтобы ничего не потерять.", style = MaterialTheme.typography.bodySmall)
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val f = File(File(ctx.cacheDir, "backup").apply { mkdirs() }, "sobran-${LocalDate.now()}.zip")
                    vm.repo.writeBackup(store, f)
                    Files.shareFile(ctx, f, "application/zip")
                }) { Text("Создать копию") }
                OutlinedButton(onClick = { confirmRestore = true }) { Text("Восстановить") }
            }
        }
        item { SectionHeader("Статистика") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Kind.entries.forEach { k -> Text("${k.ruMany}: ${store.records.count { it.kind == k }}") }
                Text("Файлов: ${store.records.sumOf { it.files.size }}")
            }
        }
        item { SectionHeader("О приложении") }
        item {
            Text(
                "Собран 1.0 — привычки, миссии и домашний архив документов. Все данные хранятся только на этом телефоне.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("Восстановить из копии?") },
            text = { Text("Все текущие записи будут заменены записями из архива.") },
            confirmButton = {
                TextButton(onClick = { confirmRestore = false; restore.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }) {
                    Text("Выбрать файл")
                }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Отмена") } },
        )
    }
}
