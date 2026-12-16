@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.sobran.ui

import app.sobran.data.L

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
        val auto = app.sobran.data.personalUltra && cur.files.isEmpty() && cur.ocr.isBlank()
        if (auto) ScanFill.skipRead += id
        vm.save(cur.copy(files = cur.files + a))
        if (auto) ScanFill.readAndFill(vm, ctx, id, Files.file(ctx, a.path), a.mime)
    }
    val linked = Logic.linked(store, r)
    if (app.sobran.data.Lab.on) {
        val fl = ScanFill.flash[r.id]
        androidx.compose.runtime.LaunchedEffect(fl) { if (fl != null) { kotlinx.coroutines.delay(3500); ScanFill.flash.remove(r.id) } }
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (app.sobran.data.Lab.on && app.sobran.data.License.pro(store) && app.sobran.ultra.Ocr.AVAILABLE &&
            (r.files.isEmpty() || r.id in ScanFill.busy)) {
            item { ScanFillCard(vm, r) }
        }
        if (app.sobran.data.personalUltra && r.ocr.isNotBlank()) item {
            var showText by remember(r.id) { mutableStateOf(false) }
            OutlinedButton(onClick = { showText = true }, modifier = Modifier.fillMaxWidth()) {
                Text(L("Весь текст", "View Full Text"))
            }
            DocumentReview(vm,r)
            if (showText) TextSheet(vm, r) { showText = false }
        }
        // --- type ---
        item { Hl(r.id, "kind") {
            Column {
                Text(L("Тип записи", "Record type"), style = MaterialTheme.typography.labelLarge)
                ChipChoice(Kind.entries.map { it.ru }, r.kind.ordinal, { i ->
                    val k = Kind.entries[i.coerceAtLeast(0)]
                    save(r.copy(kind = k, paid = if (k == Kind.PAYMENT) r.paid else true))
                }, allowNone = false)
                Text(r.kind.hint, style = MaterialTheme.typography.bodySmall)
            }
        } }
        item { Hl(r.id, "title") { TextIn(L("Название", "Name"), r.title, { save(r.copy(title = it)) }) } }
        if (app.sobran.data.personalUltra) item {
            Hl(r.id, "holder") {
                TextIn(L("Владелец / ФИО", "Holder / full name"), r.holder, { save(r.copy(holder = it)) })
            }
        }
        if (app.sobran.data.personalUltra && r.kind == Kind.DOCUMENT) item {
            Hl(r.id, "number") { TextIn(L("Серия и номер", "Series and number"), r.number, { save(r.copy(number = it)) }) }
        }
        item { ChoiceIn(L("Раздел", "Section"), r.category, store.categories, { save(r.copy(category = it)) }) }
        item {
            val where = Logic.placePath(store, r.placeId)
            Column {
                Text(L("Где лежит", "Where it is kept"), style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        where.ifBlank { L("Не указано", "Not set") },
                        modifier = Modifier
                            .weight(1f)
                            .clickable(enabled = r.placeId != null) { r.placeId?.let { open(Route.PlaceR(it)) } },
                        color = if (r.placeId != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { choosingPlace = true }) { Text(if (r.placeId == null) L("Указать", "Set") else L("Изменить", "Change")) }
                }
            }
        }

        // --- fields that depend on the type ---
        when (r.kind) {
            Kind.DOCUMENT -> {
                if (!app.sobran.data.personalUltra) item { Hl(r.id, "number") { TextIn(L("Номер / серия", "Number / series"), r.number, { save(r.copy(number = it)) }) } }
                item { Hl(r.id, "counterparty") { TextIn(L("Кем выдан", "Issued by"), r.counterparty, { save(r.copy(counterparty = it)) }) } }
                item { Hl(r.id, "date") { DateIn(L("Дата выдачи", "Date of issue"), r.date, { save(r.copy(date = it)) }) } }
                item { Hl(r.id, "dueDate") { DateIn(L("Действует до", "Valid until"), r.dueDate, { save(r.copy(dueDate = it)) }) } }
            }
            Kind.CONTRACT -> {
                item { Hl(r.id, "number") { TextIn(L("Номер договора / лицевой счёт", "Contract / account number"), r.number, { save(r.copy(number = it)) }) } }
                item { Hl(r.id, "counterparty") { TextIn(L("С кем (организация)", "With whom (organisation)"), r.counterparty, { save(r.copy(counterparty = it)) }) } }
                item { Hl(r.id, "date") { DateIn(L("Дата заключения", "Date signed"), r.date, { save(r.copy(date = it)) }) } }
                item { Hl(r.id, "amountKop") { MoneyIn(L("Сумма платежа", "Payment amount"), r.amountKop) { save(r.copy(amountKop = it)) } } }
                item {
                    Column {
                        Text(L("Как часто платить", "How often to pay"), style = MaterialTheme.typography.labelLarge)
                        ChipChoice(Repeat.entries.map { it.ru }, r.repeat.ordinal, { i ->
                            save(r.copy(repeat = Repeat.entries[i.coerceAtLeast(0)]))
                        }, allowNone = false)
                    }
                }
                item {
                    Hl(r.id, "dueDate") { DateIn(if (r.repeat == Repeat.NONE) L("Срок действия / оплатить до", "Valid until / pay by") else L("Следующий платёж", "Next payment"), r.dueDate, { save(r.copy(dueDate = it)) }) }
                }
                item { IntIn(L("Напомнить за (дней)", "Remind before (days)"), r.remindDays, { save(r.copy(remindDays = it.coerceIn(0, 60))) }, Modifier.fillMaxWidth()) }
                item { ContractPayments(vm, store, r, open) }
            }
            Kind.PAYMENT -> {
                item { Hl(r.id, "amountKop") { MoneyIn(L("Сумма", "Amount"), r.amountKop) { save(r.copy(amountKop = it)) } } }
                item { Hl(r.id, "counterparty") { TextIn(L("Кому (получатель)", "Paid to"), r.counterparty, { save(r.copy(counterparty = it)) }) } }
                item { TextIn(L("За какой период", "For which period"), r.period, { save(r.copy(period = it)) }) }
                item {
                    Column {
                        Text(L("Статус", "Status"), style = MaterialTheme.typography.labelLarge)
                        ChipChoice(listOf(L("Оплачено", "Paid"), L("К оплате", "To pay")), if (r.paid) 0 else 1, { i ->
                            save(r.copy(paid = i == 0, date = if (i == 0 && r.date == null) Dates.today() else r.date))
                        }, allowNone = false)
                    }
                }
                if (r.paid) {
                    item { Hl(r.id, "date") { DateIn(L("Дата оплаты", "Payment date"), r.date, { save(r.copy(date = it)) }) } }
                } else {
                    item { Hl(r.id, "dueDate") { DateIn(L("Оплатить до", "Pay by"), r.dueDate, { save(r.copy(dueDate = it)) }) } }
                }
                item { Hl(r.id, "number") { TextIn(L("Номер квитанции / лицевой счёт", "Receipt / account number"), r.number, { save(r.copy(number = it)) }) } }
            }
            Kind.WARRANTY -> {
                item { Hl(r.id, "counterparty") { TextIn(L("Магазин / сервис", "Shop / service"), r.counterparty, { save(r.copy(counterparty = it)) }) } }
                item { Hl(r.id, "date") { DateIn(L("Дата покупки / работ", "Date of purchase / work"), r.date, { save(r.copy(date = it)) }) } }
                item { Hl(r.id, "amountKop") { MoneyIn(L("Сумма", "Amount"), r.amountKop) { save(r.copy(amountKop = it)) } } }
                item { Hl(r.id, "dueDate") { DateIn(L("Гарантия до", "Warranty until"), r.dueDate, { save(r.copy(dueDate = it)) }) } }
                item { Hl(r.id, "number") { TextIn(L("Номер чека / заказ-наряда", "Receipt / work order number"), r.number, { save(r.copy(number = it)) }) } }
            }
            Kind.THING -> {
                if (r.location.isNotBlank()) item { TextIn(L("Где находится (текстом)", "Where it is (text)"), r.location, { save(r.copy(location = it)) }) }
                item { Hl(r.id, "date") { DateIn(L("Дата покупки", "Purchase date"), r.date, { save(r.copy(date = it)) }) } }
                item { Hl(r.id, "amountKop") { MoneyIn(L("Стоимость", "Value"), r.amountKop) { save(r.copy(amountKop = it)) } } }
                item { Hl(r.id, "number") { TextIn(L("Серийный номер / модель", "Serial number / model"), r.number, { save(r.copy(number = it)) }) } }
                item { Hl(r.id, "dueDate") { DateIn(L("Заменить / проверить до", "Replace / check by"), r.dueDate, { save(r.copy(dueDate = it)) }) } }
                item { DecisionChips(r.decision) { save(r.copy(decision = it)) } }
            }
        }

        // --- files ---
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle(L("Файлы (${r.files.size})", "Files (${r.files.size})"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = adders.scan) { Text(L("Сканировать", "Scan")) }
                    FilledTonalButton(onClick = adders.photo) { Text(L("Фото", "Photo")) }
                    FilledTonalButton(onClick = adders.file) { Text(L("Файл", "File")) }
                    if (r.files.isNotEmpty()) {
                        OutlinedButton(onClick = { Files.share(ctx, r.files, Logic.displayTitle(r)) }) { Text(L("Отправить всё", "Send all")) }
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
                        Badge(if (a.mime == "application/pdf") "PDF" else a.name.substringAfterLast('.', L("файл", "file")).take(4).uppercase(), kindColour(r.kind))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(a.name, maxLines = 2)
                    Text(L("добавлен ${Dates.fmt(a.added)}", "added ${Dates.fmt(a.added)}"), style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = { Files.share(ctx, listOf(a), a.name) }) { Icon(Icons.Filled.Share, contentDescription = L("Отправить", "Send")) }
                IconButton(onClick = { fileToDelete = a }) { Icon(Icons.Filled.Delete, contentDescription = L("Удалить файл", "Delete file")) }
            }
        }

        // --- links ---
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle(L("Связанные записи (${linked.size})", "Linked records (${linked.size})"))
                Text(
                    L("Например: квитанция ↔ договор, из-за которого вы платите; чек ↔ гарантия; документ ↔ вещь.", "For example: receipt ↔ the contract that makes you pay; receipt ↔ warranty; document ↔ item."),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(onClick = { linking = true }) { Text(L("Связать с записью", "Link to a record")) }
            }
        }
        items(linked, key = { "l_" + it.id }) { o ->
            Card(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { RecRow(o, { open(Route.RecR(o.id)) }) }
                    IconButton(onClick = { vm.unlink(r.id, o.id) }) { Icon(Icons.Filled.Close, contentDescription = L("Убрать связь", "Remove link")) }
                }
            }
        }

        if (app.sobran.BuildConfig.ULTRA) item {
            if (app.sobran.data.License.pro(store)) UltraRecord(vm, r) { save(it) }
            else ProLocked(L("Распознать текст скана, срок в одно касание, отправить одним PDF", "Read the scan's text, one-tap expiry, share as one PDF"), open)
        }
        item { Hl(r.id, "notes") { TextIn(L("Заметки", "Notes"), r.notes, { save(r.copy(notes = it)) }, singleLine = false) } }
        item {
            Column {
                Spacer(Modifier.height(8.dp))
                Text(
                    L("Создано ${Dates.fmt(r.created.take(10))}", "Created ${Dates.fmt(r.created.take(10))}") + if (r.updated.isNotBlank()) L(", изменено ${Dates.fmt(r.updated.take(10))}", ", changed ${Dates.fmt(r.updated.take(10))}") else "",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { confirmDelete = true }) { Text(L("Удалить запись", "Delete record")) }
            }
        }
    }

    if (choosingPlace) {
        PlacePicker(store, title = L("Где лежит", "Where it is kept"), allowNone = true, noneLabel = L("Не указано", "Not set"),
            onPick = { vm.setPlace(r.id, it) }, onDone = { choosingPlace = false })
    }
    if (linking) LinkPicker(store, r, onPick = { vm.link(r.id, it) }, onDone = { linking = false })
    fileToDelete?.let { a ->
        AlertDialog(
            onDismissRequest = { fileToDelete = null },
            title = { Text(L("Удалить файл?", "Delete file?")) },
            text = { Text(a.name) },
            confirmButton = {
                TextButton(onClick = {
                    Files.file(ctx, a.path).delete()
                    val cur = vm.get(id)
                    if (cur != null) vm.save(cur.copy(files = cur.files.filter { it.path != a.path }))
                    fileToDelete = null
                }) { Text(L("Удалить", "Delete")) }
            },
            dismissButton = { TextButton(onClick = { fileToDelete = null }) { Text(L("Отмена", "Cancel")) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(L("Удалить «${Logic.displayTitle(r)}»?", "Delete «${Logic.displayTitle(r)}»?")) },
            text = { Text(L("Запись и её файлы будут удалены. Связи с другими записями исчезнут.", "The record and its files will be deleted. Links to other records will disappear.")) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; back(); vm.delete(r.id) }) { Text(L("Удалить", "Delete")) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(L("Отмена", "Cancel")) } },
        )
    }
}

@Composable
private fun ContractPayments(vm: AppVm, store: Store, c: Rec, open: (Route) -> Unit) {
    val year = LocalDate.now().year
    val pays = Logic.linked(store, c).filter { it.kind == Kind.PAYMENT }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(L("Платежи по договору", "Payments under this contract"), fontWeight = FontWeight.SemiBold)
            Text(L("Оплачено в $year: ${Money.fmt(Logic.paidInYear(store, c, year)).ifBlank { "0 ₽" }} · платежей всего: ${pays.size}", "Paid in $year: ${Money.fmt(Logic.paidInYear(store, c, year)).ifBlank { "0 ₽" }} · payments total: ${pays.size}"))
            Button(onClick = {
                val p = vm.recordPayment(c.id)
                if (p != null) open(Route.RecR(p.id))
            }) { Text(L("Записать оплату", "Record payment")) }
            Text(
                L("Создаст платёж", "Creates a payment") + (c.amountKop?.let { L(" на ${Money.fmt(it)}", " of ${Money.fmt(it)}") } ?: "") + L(", свяжет его с договором", ", links it to the contract") +
                    (if (c.repeat != Repeat.NONE) L(" и перенесёт следующий платёж на ${c.repeat.ru.lowercase()} вперёд.", " and moves the next payment forward (${c.repeat.ru.lowercase()}).") else "."),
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
        title = { Text(L("Связать с…", "Link to…")) },
        text = {
            Column {
                OutlinedTextField(value = q, onValueChange = { q = it }, singleLine = true, placeholder = { Text(L("Поиск", "Search")) }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                if (candidates.isEmpty()) Text(L("Нет подходящих записей.", "No matching records."))
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(candidates, key = { it.id }) { o ->
                        RecRow(o, { onPick(o.id); onDone() }, o.category)
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text(L("Закрыть", "Close")) } },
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
