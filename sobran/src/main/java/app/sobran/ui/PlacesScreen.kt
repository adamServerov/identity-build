@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.sobran.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.sobran.AppVm
import app.sobran.data.Defaults
import app.sobran.data.Kind
import app.sobran.data.Logic
import app.sobran.data.Place
import app.sobran.data.PlaceKind
import app.sobran.data.Rec
import app.sobran.data.Store

private val PlaceColour = Color(0xFF0F5C4D)

/** Which kinds make sense inside a given kind (the first one is the usual choice). */
private fun childKinds(parent: PlaceKind?): List<PlaceKind> = when (parent) {
    null -> listOf(PlaceKind.ROOM, PlaceKind.FURNITURE, PlaceKind.BOX, PlaceKind.OTHER)
    PlaceKind.ROOM -> listOf(PlaceKind.FURNITURE, PlaceKind.DRAWER, PlaceKind.SHELF, PlaceKind.BOX, PlaceKind.FOLDER, PlaceKind.OTHER)
    PlaceKind.FURNITURE -> listOf(PlaceKind.SHELF, PlaceKind.DRAWER, PlaceKind.BOX, PlaceKind.FOLDER, PlaceKind.OTHER)
    PlaceKind.SHELF, PlaceKind.DRAWER -> listOf(PlaceKind.FOLDER, PlaceKind.BOX, PlaceKind.OTHER)
    PlaceKind.BOX -> listOf(PlaceKind.FOLDER, PlaceKind.BOX, PlaceKind.OTHER)
    PlaceKind.FOLDER, PlaceKind.OTHER -> listOf(PlaceKind.FOLDER, PlaceKind.OTHER)
}

@Composable
private fun AddPlaceButton(parent: PlaceKind?, onAdd: (PlaceKind) -> Unit, extended: Boolean, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        if (extended) {
            ExtendedFloatingActionButton(
                onClick = { menu = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(if (parent == null) "Новое место" else "Добавить внутрь") },
            )
        } else {
            FilledTonalButton(onClick = { menu = true }) { Text("Добавить внутрь") }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            childKinds(parent).forEach { k ->
                DropdownMenuItem(text = { Text(k.ru) }, onClick = { menu = false; onAdd(k) })
            }
        }
    }
}

@Composable
private fun PlaceRow(store: Store, p: Place, onClick: () -> Unit) {
    val direct = store.records.count { it.placeId == p.id }
    val inner = Logic.subtree(store, p.id).size - 1
    val all = Logic.recordsIn(store, p.id, nested = true).size
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(Logic.placeLabel(p), fontWeight = FontWeight.SemiBold)
            val parts = mutableListOf(p.kind.ru)
            if (direct > 0) parts += "лежит здесь: $direct"
            if (inner > 0) parts += "внутри мест: $inner"
            if (all > direct) parts += "всего: $all"
            Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
        }
        if (p.code.isNotBlank()) Badge("№" + p.code, PlaceColour)
    }
}

// ---------------- Места (tab) ----------------

@Composable
fun PlacesScreen(vm: AppVm, store: Store, open: (Route) -> Unit) {
    val top = Logic.children(store, null)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
            if (top.isEmpty()) {
                item {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Где что лежит", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Опишите свои места хранения: комнату, шкаф, полки, ящики, коробки, папки с документами.")
                        Text("Каждому месту даётся номер — напишите его на стикере и наклейте на ящик или папку.")
                        Text("Потом в каждое место кладите вещи и документы. Поиск ответит, например: «Диплом — Моя комната → Ящик №1».")
                        Button(onClick = {
                            val room = vm.addPlace(null, PlaceKind.ROOM)
                            open(Route.PlaceR(room.id))
                        }) { Text("Создать «Моя комната»") }
                    }
                }
            }
            items(top, key = { it.id }) { p -> PlaceRow(store, p) { open(Route.PlaceR(p.id)) }; HorizontalDivider() }
            val nowhere = store.records.count { it.kind == Kind.THING && it.placeId == null }
            if (nowhere > 0) {
                item {
                    Text(
                        "Вещей без места: $nowhere. Откройте вещь и укажите «Где лежит».",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
        AddPlaceButton(null, { k -> open(Route.PlaceR(vm.addPlace(null, k).id)) }, extended = true,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp))
    }
}

// ---------------- One place ----------------

@Composable
fun PlaceScreen(vm: AppVm, store: Store, id: String, open: (Route) -> Unit, back: () -> Unit) {
    val p = Logic.place(store, id) ?: return
    var nested by rememberSaveable { mutableStateOf(true) }
    var putting by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val chain = Logic.placeChain(store, id)
    val kids = Logic.children(store, id)
    val recs = Logic.recordsIn(store, id, nested).sortedWith(compareBy<Rec>({ it.kind.ordinal }, { Logic.displayTitle(it) }))
    val undecided = recs.count { it.kind == Kind.THING && it.decision.isBlank() }

    val adders = rememberAdders { a ->
        val r = vm.newRec(Kind.DOCUMENT, placeId = id)
        vm.save(r.copy(files = listOf(a)))
        open(Route.RecR(r.id))
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (chain.size > 1) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    chain.dropLast(1).forEach { c ->
                        Text(
                            Logic.placeLabel(c) + " →",
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { open(Route.PlaceR(c.id)) },
                        )
                    }
                }
            }
        }
        item { TextIn("Название", p.name, { vm.savePlace(p.copy(name = it)) }) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { TextIn("Номер на стикере", p.code, { vm.savePlace(p.copy(code = it.take(8))) }) }
                if (p.code.isNotBlank()) Badge("№" + p.code, PlaceColour)
            }
        }
        item {
            Column {
                Text("Что это", style = MaterialTheme.typography.labelLarge)
                ChipChoice(PlaceKind.entries.map { it.ru }, p.kind.ordinal, { i ->
                    vm.savePlace(p.copy(kind = PlaceKind.entries[i.coerceAtLeast(0)]))
                }, allowNone = false)
            }
        }

        // --- places inside ---
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Внутри (${kids.size})")
                Spacer(Modifier.weight(1f))
                AddPlaceButton(p.kind, { k -> open(Route.PlaceR(vm.addPlace(id, k).id)) }, extended = false)
            }
        }
        items(kids, key = { "k_" + it.id }) { c -> PlaceRow(store, c) { open(Route.PlaceR(c.id)) }; HorizontalDivider() }

        // --- what is kept here ---
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("Содержимое (${recs.size})" + if (undecided > 0) " · без решения: $undecided" else "")
                if (kids.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = nested, onClick = { nested = true }, label = { Text("Со всем вложенным") })
                        FilterChip(selected = !nested, onClick = { nested = false }, label = { Text("Только здесь") })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { open(Route.RecR(vm.newRec(Kind.THING, placeId = id).id)) }) { Text("Вещь сюда") }
                    FilledTonalButton(onClick = adders.scan) { Text("Скан сюда") }
                    FilledTonalButton(onClick = adders.photo) { Text("Фото сюда") }
                    OutlinedButton(onClick = { putting = true }) { Text("Положить запись") }
                }
            }
        }
        items(recs, key = { "r_" + it.id }) { r ->
            val where = if (r.placeId != id) Logic.placeChain(store, r.placeId).drop(chain.size).joinToString(" → ") { Logic.placeLabel(it) } else ""
            RecRow(r, { open(Route.RecR(r.id)) }, where)
            HorizontalDivider()
        }
        if (recs.isEmpty()) item { Text("Здесь пока ничего нет.", style = MaterialTheme.typography.bodySmall) }

        item { TextIn("Заметки", p.notes, { vm.savePlace(p.copy(notes = it)) }, singleLine = false) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { moving = true }) { Text("Переместить") }
                OutlinedButton(onClick = { deleting = true }) { Text("Удалить место") }
            }
        }
    }

    if (putting) RecordPicker(store, id, onPick = { vm.setPlace(it, id) }, onDone = { putting = false })
    if (moving) {
        val blocked = Logic.subtree(store, id)
        PlacePicker(store, title = "Куда переместить «${Logic.placeLabel(p)}»", exclude = blocked, allowNone = true, noneLabel = "На верхний уровень",
            onPick = { target -> vm.savePlace(p.copy(parentId = target)) }, onDone = { moving = false })
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Удалить «${Logic.placeLabel(p)}»?") },
            text = { Text("Вещи, документы и вложенные места не удаляются — они переместятся уровнем выше.") },
            confirmButton = { TextButton(onClick = { deleting = false; back(); vm.deletePlace(id) }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Отмена") } },
        )
    }
}

/** Choose a place from the whole tree. */
@Composable
fun PlacePicker(
    store: Store,
    title: String,
    exclude: Set<String> = emptySet(),
    allowNone: Boolean,
    noneLabel: String = "Не указано",
    onPick: (String?) -> Unit,
    onDone: () -> Unit,
) {
    val tree = Logic.placeTree(store).filter { it.first.id !in exclude }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(title) },
        text = {
            Column {
                if (tree.isEmpty()) Text("Мест пока нет. Создайте их на вкладке «Места».")
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    if (allowNone) {
                        item {
                            Text(
                                noneLabel,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPick(null); onDone() }
                                    .padding(vertical = 12.dp),
                            )
                            HorizontalDivider()
                        }
                    }
                    items(tree, key = { it.first.id }) { (pl, depth) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(pl.id); onDone() }
                                .padding(start = (depth * 16).dp, top = 10.dp, bottom = 10.dp),
                        ) {
                            Text(Logic.placeLabel(pl), modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(6.dp))
                            Text(pl.kind.ru, style = MaterialTheme.typography.bodySmall)
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("Закрыть") } },
    )
}

/** Choose an existing record to put into a place. */
@Composable
private fun RecordPicker(store: Store, placeId: String, onPick: (String) -> Unit, onDone: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val list = store.records
        .filter { it.placeId != placeId }
        .filter { q.isBlank() || Logic.displayTitle(it).contains(q, true) || it.number.contains(q, true) }
        .sortedWith(compareBy<Rec> { it.placeId != null }.thenByDescending { it.updated })
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Положить сюда") },
        text = {
            Column {
                OutlinedTextField(value = q, onValueChange = { q = it }, singleLine = true, placeholder = { Text("Поиск") }, modifier = Modifier.fillMaxWidth())
                if (list.isEmpty()) Text("Нет подходящих записей.", modifier = Modifier.padding(top = 8.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(list, key = { it.id }) { r ->
                        RecRow(r, { onPick(r.id); onDone() }, Logic.placePath(store, r.placeId).let { if (it.isBlank()) "без места" else "сейчас: $it" })
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("Закрыть") } },
    )
}

/** The decision chips used when sorting things. */
@Composable
fun DecisionChips(value: String, onChange: (String) -> Unit) {
    Column {
        Text("Решение (при разборе)", style = MaterialTheme.typography.labelLarge)
        ChipChoice(Defaults.decisions, Defaults.decisions.indexOf(value), { i -> onChange(Defaults.decisions.getOrElse(i) { "" }) })
    }
}
