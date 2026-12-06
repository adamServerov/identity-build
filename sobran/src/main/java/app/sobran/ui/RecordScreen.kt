@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.sobran.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import app.sobran.AppVm
import app.sobran.data.Attachment
import app.sobran.data.Dates
import app.sobran.data.Kind
import app.sobran.data.Logic
import app.sobran.data.Money
import app.sobran.data.Rec
import app.sobran.data.Repeat
import app.sobran.data.Store
import java.time.LocalDate

@Composable
fun RecordScreen(vm: AppVm, store: Store, id: String, open: (Route) -> Unit, back: () -> Unit) {
    val r = store.records.firstOrNull { it.id == id } ?: return
    val ctx = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf(false) }
    var fileToDelete by remember { mutableStateOf<Attachment?>(null) }
    var choosingPlace by remember { mutableStateOf(false) }
    fun save(x: Rec) = vm.save(x)
    val adders = rememberAdders { a ->
        val cur = vm.get(id) ?: return@rememberAdders
        vm.save(cur.copy(files = cur.files + a))
    }
    val linked = Logic.linked(store, r)

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // --- type ---
        item {
            Column {
                Text("Тип записи", style = MaterialTheme.typography.labelLarge)
                ChipChoice(Kind.entries.map { it.ru }, r.kind.ordinal, { i ->
                    val k = Kind.entries[i.coerceAtLeast(0)]
                    save(r.copy(kind = k, paid = if (k == Kind.PAYMENT) r.paid else true))
                }, allowNone = false)
                Text(r.kind.hint, style = MaterialTheme.typography.bodySmall)
            }
        }
        item { TextIn("Название", r.title, { save(r.copy(title = it)) }) }
        item { ChoiceIn("Раздел", r.category, store.categories, { save(r.copy(category = it)) }) }
        item {
            val where = Logic.placePath(store, r.placeId)
            Column {
                Text("Где лежит", style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        where.ifBlank { "Не указано" },
                        modifier = Modifier
                            .weight(1f)
                            .clickable(enabled = r.placeId != null) { r.placeId?.let { open(Route.PlaceR(it)) } },
                        color = if (r.placeId != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { choosingPlace = true }) { Text(if (r.placeId == null) "Указать" else "Изменить") }
                }
            }
        }

        // --- fields that depend on the type ---
        when (r.kind) {
            Kind.DOCUMENT -> {
                item { TextIn("Номер / серия", r.number, { save(r.copy(number = it)) }) }
                item { TextIn("Кем выдан", r.counterparty, { save(r.copy(counterparty = it)) }) }
                item { DateIn("Дата выдачи", r.date, { save(r.copy(date = it)) }) }
                item { DateIn("Действует до", r.dueDate, { save(r.copy(dueDate = it)) }) }
            }
            Kind.CONTRACT -> {
                item { TextIn("Номер договора / лицевой счёт", r.number, { save(r.copy(number = it)) }) }
                item { TextIn("С кем (организация)", r.counterparty, { save(r.copy(counterparty = it)) }) }
                item { DateIn("Дата заключения", r.date, { save(r.copy(date = it)) }) }
                item { MoneyIn("Сумма платежа", r.amountKop) { save(r.copy(amountKop = it)) } }
                item {
                    Column {
                        Text("Как часто платить", style = MaterialTheme.typography.labelLarge)
                        ChipChoice(Repeat.entries.map { it.ru }, r.repeat.ordinal, { i ->
                            save(r.copy(repeat = Repeat.entries[i.coerceAtLeast(0)]))
                        }, allowNone = false)
                    }
                }
                item {
                    DateIn(if (r.repeat == Repeat.NONE) "Срок действия / оплатить до" else "Следующий платёж", r.dueDate, { save(r.copy(dueDate = it)) })
                }
                item { IntIn("Напомнить за (дней)", r.remindDays, { save(r.copy(remindDays = it.coerceIn(0, 60))) }, Modifier.fillMaxWidth()) }
                item { ContractPayments(vm, store, r, open) }
            }
            Kind.PAYMENT -> {
                item { MoneyIn("Сумма", r.amountKop) { save(r.copy(amountKop = it)) } }
                item { TextIn("Кому (получатель)", r.counterparty, { save(r.copy(counterparty = it)) }) }
                item { TextIn("За какой период", r.period, { save(r.copy(period = it)) }) }
                item {
                    Column {
                        Text("Статус", style = MaterialTheme.typography.labelLarge)
                        ChipChoice(listOf("Оплачено", "К оплате"), if (r.paid) 0 else 1, { i ->
                            save(r.copy(paid = i == 0, date = if (i == 0 && r.date == null) Dates.today() else r.date))
                        }, allowNone = false)
                    }
                }
                if (r.paid) {
                    item { DateIn("Дата оплаты", r.date, { save(r.copy(date = it)) }) }
                } else {
                    item { DateIn("Оплатить до", r.dueDate, { save(r.copy(dueDate = it)) }) }
                }
                item { TextIn("Номер квитанции / лицевой счёт", r.number, { save(r.copy(number = it)) }) }
            }
            Kind.WARRANTY -> {
                item { TextIn("Магазин / сервис", r.counterparty, { save(r.copy(counterparty = it)) }) }
                item { DateIn("Дата покупки / работ", r.date, { save(r.copy(date = it)) }) }
                item { MoneyIn("Сумма", r.amountKop) { save(r.copy(amountKop = it)) } }
                item { DateIn("Гарантия до", r.dueDate, { save(r.copy(dueDate = it)) }) }
                item { TextIn("Номер чека / заказ-наряда", r.number, { save(r.copy(number = it)) }) }
            }
            Kind.THING -> {
                if (r.location.isNotBlank()) item { TextIn("Где находится (текстом)", r.location, { save(r.copy(location = it)) }) }
                item { DateIn("Дата покупки", r.date, { save(r.copy(date = it)) }) }
                item { MoneyIn("Стоимость", r.amountKop) { save(r.copy(amountKop = it)) } }
                item { TextIn("Серийный номер / модель", r.number, { save(r.copy(number = it)) }) }
                item { DateIn("Заменить / проверить до", r.dueDate, { save(r.copy(dueDate = it)) }) }
                item { DecisionChips(r.decision) { save(r.copy(decision = it)) } }
            }
        }

        // --- files ---
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("Файлы (${r.files.size})")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = adders.scan) { Text("Сканировать") }
                    FilledTonalButton(onClick = adders.photo) { Text("Фото") }
                    FilledTonalButton(onClick = adders.file) { Text("Файл") }
                    if (r.files.isNotEmpty()) {
                        OutlinedButton(onClick = { Files.share(ctx, r.files, Logic.displayTitle(r)) }) { Text("Отправить всё") }
                    }
                }
            }
        }
        items(r.files, key = { "f_" + it.path }) { a ->
            val thumb = remember(a.path) { Files.thumb(ctx, a) }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { Files.open(ctx, a) }
                    .padding(vertical = 4.dp),
            ) {
                if (thumb != null) {
                    Image(thumb, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(48.dp))
                } else {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Badge(if (a.mime == "application/pdf") "PDF" else a.name.substringAfterLast('.', "файл").take(4).uppercase(), kindColour(r.kind))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(a.name, maxLines = 2)
                    Text("добавлен ${Dates.fmt(a.added)}", style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = { Files.share(ctx, listOf(a), a.name) }) { Icon(Icons.Filled.Share, contentDescription = "Отправить") }
                IconButton(onClick = { fileToDelete = a }) { Icon(Icons.Filled.Delete, contentDescription = "Удалить файл") }
            }
        }

        // --- links ---
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("Связанные записи (${linked.size})")
                Text(
                    "Например: квитанция ↔ договор, из-за которого вы платите; чек ↔ гарантия; документ ↔ вещь.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(onClick = { linking = true }) { Text("Связать с записью") }
            }
        }
        items(linked, key = { "l_" + it.id }) { o ->
            Card(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { RecRow(o, { open(Route.RecR(o.id)) }) }
                    IconButton(onClick = { vm.unlink(r.id, o.id) }) { Icon(Icons.Filled.Close, contentDescription = "Убрать связь") }
                }
            }
        }

        item { TextIn("Заметки", r.notes, { save(r.copy(notes = it)) }, singleLine = false) }
        item {
            Column {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Создано ${Dates.fmt(r.created.take(10))}" + if (r.updated.isNotBlank()) ", изменено ${Dates.fmt(r.updated.take(10))}" else "",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { confirmDelete = true }) { Text("Удалить запись") }
            }
        }
    }

    if (choosingPlace) {
        PlacePicker(store, title = "Где лежит", allowNone = true, noneLabel = "Не указано",
            onPick = { vm.setPlace(r.id, it) }, onDone = { choosingPlace = false })
    }
    if (linking) LinkPicker(store, r, onPick = { vm.link(r.id, it) }, onDone = { linking = false })
    fileToDelete?.let { a ->
        AlertDialog(
            onDismissRequest = { fileToDelete = null },
            title = { Text("Удалить файл?") },
            text = { Text(a.name) },
            confirmButton = {
                TextButton(onClick = {
                    Files.file(ctx, a.path).delete()
                    val cur = vm.get(id)
                    if (cur != null) vm.save(cur.copy(files = cur.files.filter { it.path != a.path }))
                    fileToDelete = null
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { fileToDelete = null }) { Text("Отмена") } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить «${Logic.displayTitle(r)}»?") },
            text = { Text("Запись и её файлы будут удалены. Связи с другими записями исчезнут.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; back(); vm.delete(r.id) }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun ContractPayments(vm: AppVm, store: Store, c: Rec, open: (Route) -> Unit) {
    val year = LocalDate.now().year
    val pays = Logic.linked(store, c).filter { it.kind == Kind.PAYMENT }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Платежи по договору", fontWeight = FontWeight.SemiBold)
            Text("Оплачено в $year: ${Money.fmt(Logic.paidInYear(store, c, year)).ifBlank { "0 ₽" }} · платежей всего: ${pays.size}")
            Button(onClick = {
                val p = vm.recordPayment(c.id)
                if (p != null) open(Route.RecR(p.id))
            }) { Text("Записать оплату") }
            Text(
                "Создаст платёж" + (c.amountKop?.let { " на ${Money.fmt(it)}" } ?: "") + ", свяжет его с договором" +
                    (if (c.repeat != Repeat.NONE) " и перенесёт следующий платёж на ${c.repeat.ru.lowercase()} вперёд." else "."),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun LinkPicker(store: Store, r: Rec, onPick: (String) -> Unit, onDone: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val candidates = store.records
        .filter { it.id != r.id && it.id !in r.links }
        .filter { q.isBlank() || Logic.displayTitle(it).contains(q, true) || it.counterparty.contains(q, true) || it.number.contains(q, true) }
        .sortedWith(compareByDescending<Rec> { it.category == r.category }.thenByDescending { it.updated })
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Связать с…") },
        text = {
            Column {
                OutlinedTextField(value = q, onValueChange = { q = it }, singleLine = true, placeholder = { Text("Поиск") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                if (candidates.isEmpty()) Text("Нет подходящих записей.")
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(candidates, key = { it.id }) { o ->
                        RecRow(o, { onPick(o.id); onDone() }, o.category)
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("Закрыть") } },
    )
}

@Composable
fun MoneyIn(label: String, kop: Long?, onChange: (Long?) -> Unit) {
    var text by remember { mutableStateOf(Money.toInput(kop)) }
    // Follow changes made elsewhere, without fighting the user's typing ("12," stays "12,").
    LaunchedEffect(kop) { if (Money.parse(text) != kop) text = Money.toInput(kop) }
    OutlinedTextField(
        value = text,
        onValueChange = { t ->
            val f = t.filter { it.isDigit() || it == ',' || it == '.' }.take(14)
            text = f
            onChange(Money.parse(f))
        },
        label = { Text(label) },
        suffix = { Text("₽") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}
