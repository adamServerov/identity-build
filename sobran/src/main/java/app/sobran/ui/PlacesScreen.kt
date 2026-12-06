@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.sobran.ui

import app.sobran.data.L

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
                text = { Text(if (parent == null) L("Новое место", "New place") else L("Добавить внутрь", "Add inside")) },
            )
        } else {
            FilledTonalButton(onClick = { menu = true }) { Text(L("Добавить внутрь", "Add inside")) }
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
            if (direct > 0) parts += L("лежит здесь: $direct", "kept here: $direct")
            if (inner > 0) parts += L("внутри мест: $inner", "places inside: $inner")
            if (all > direct) parts += L("всего: $all", "total: $all")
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
                        Text(L("Где что лежит", "Where things are"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(L("Опишите свои места хранения: комнату, шкаф, полки, ящики, коробки, папки с документами.", "Describe your storage places: room, wardrobe, shelves, drawers, boxes, document folders."))
                        Text(L("Каждому месту даётся номер — напишите его на стикере и наклейте на ящик или папку.", "Each place gets a number: write it on a sticker and put it on the drawer or folder."))
                        Text(L("Потом в каждое место кладите вещи и документы. Поиск ответит, например: «Диплом — Моя комната → Ящик №1».", "Then put items and documents into each place. Search will answer, for example: «Diploma: My room → Drawer #1»."))
                        Button(onClick = {
                            val room = vm.addPlace(null, PlaceKind.ROOM)
                            open(Route.PlaceR(room.id))
                        }) { Text(L("Создать «Моя комната»", "Create «My room»")) }
                    }
                }
            }
            items(top, key = { it.id }) { p -> PlaceRow(store, p) { open(Route.PlaceR(p.id)) }; HorizontalDivider() }
            val nowhere = store.records.count { it.kind == Kind.THING && it.placeId == null }
            if (nowhere > 0) {
                item {
                    Text(
                        L("Вещей без места: $nowhere. Откройте вещь и укажите «Где лежит».", "Items without a place: $nowhere. Open an item and set «Where it is kept»."),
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
        item { TextIn(L("Название", "Name"), p.name, { vm.savePlace(p.copy(name = it)) }) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { TextIn(L("Номер на стикере", "Sticker number"), p.code, { vm.savePlace(p.copy(code = it.take(8))) }) }
                if (p.code.isNotBlank()) Badge("№" + p.code, PlaceColour)
            }
        }
        item {
            Column {
                Text(L("Что это", "What it is"), style = MaterialTheme.typography.labelLarge)
                ChipChoice(PlaceKind.entries.map { it.ru }, p.kind.ordinal, { i ->
                    vm.savePlace(p.copy(kind = PlaceKind.entries[i.coerceAtLeast(0)]))
                }, allowNone = false)
            }
        }

        // --- places inside ---
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(L("Внутри (${kids.size})", "Inside (${kids.size})"))
                Spacer(Modifier.weight(1f))
                AddPlaceButton(p.kind, { k -> open(Route.PlaceR(vm.addPlace(id, k).id)) }, extended = false)
            }
        }
        items(kids, key = { "k_" + it.id }) { c -> PlaceRow(store, c) { open(Route.PlaceR(c.id)) }; HorizontalDivider() }

        // --- what is kept here ---
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle(L("Содержимое (${recs.size})", "Contents (${recs.size})") + if (undecided > 0) L(" · без решения: $undecided", " · undecided: $undecided") else "")
                if (kids.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = nested, onClick = { nested = true }, label = { Text(L("Со всем вложенным", "Including everything inside")) })
                        FilterChip(selected = !nested, onClick = { nested = false }, label = { Text(L("Только здесь", "Only here")) })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { open(Route.RecR(vm.newRec(Kind.THING, placeId = id).id)) }) { Text(L("Вещь сюда", "Item here")) }
                    FilledTonalButton(onClick = adders.scan) { Text(L("Скан сюда", "Scan here")) }
                    FilledTonalButton(onClick = adders.photo) { Text(L("Фото сюда", "Photo here")) }
                    OutlinedButton(onClick = { putting = true }) { Text(L("Положить запись", "Put a record here")) }
                }
            }
        }
        items(recs, key = { "r_" + it.id }) { r ->
            val where = if (r.placeId != id) Logic.placeChain(store, r.placeId).drop(chain.size).joinToString(" → ") { Logic.placeLabel(it) } else ""
            RecRow(r, { open(Route.RecR(r.id)) }, where)
            HorizontalDivider()
        }
        if (recs.isEmpty()) item { Text(L("Здесь пока ничего нет.", "Nothing here yet."), style = MaterialTheme.typography.bodySmall) }

        item { TextIn(L("Заметки", "Notes"), p.notes, { vm.savePlace(p.copy(notes = it)) }, singleLine = false) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { moving = true }) { Text(L("Переместить", "Move")) }
                OutlinedButton(onClick = { deleting = true }) { Text(L("Удалить место", "Delete place")) }
            }
        }
    }

    if (putting) RecordPicker(store, id, onPick = { vm.setPlace(it, id) }, onDone = { putting = false })
    if (moving) {
        val blocked = Logic.subtree(store, id)
        PlacePicker(store, title = L("Куда переместить «${Logic.placeLabel(p)}»", "Move «${Logic.placeLabel(p)}» to"), exclude = blocked, allowNone = true, noneLabel = L("На верхний уровень", "To the top level"),
            onPick = { target -> vm.savePlace(p.copy(parentId = target)) }, onDone = { moving = false })
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(L("Удалить «${Logic.placeLabel(p)}»?", "Delete «${Logic.placeLabel(p)}»?")) },
            text = { Text(L("Вещи, документы и вложенные места не удаляются — они переместятся уровнем выше.", "Items, documents and places inside are not deleted: they move one level up.")) },
            confirmButton = { TextButton(onClick = { deleting = false; back(); vm.deletePlace(id) }) { Text(L("Удалить", "Delete")) } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(L("Отмена", "Cancel")) } },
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
    noneLabel: String = L("Не указано", "Not set"),
    onPick: (String?) -> Unit,
    onDone: () -> Unit,
) {
    val tree = Logic.placeTree(store).filter { it.first.id !in exclude }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(title) },
        text = {
            Column {
                if (tree.isEmpty()) Text(L("Мест пока нет. Создайте их на вкладке «Места».", "No places yet. Create them on the «Places» tab."))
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
        confirmButton = { TextButton(onClick = onDone) { Text(L("Закрыть", "Close")) } },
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
        title = { Text(L("Положить сюда", "Put here")) },
        text = {
            Column {
                OutlinedTextField(value = q, onValueChange = { q = it }, singleLine = true, placeholder = { Text(L("Поиск", "Search")) }, modifier = Modifier.fillMaxWidth())
                if (list.isEmpty()) Text(L("Нет подходящих записей.", "No matching records."), modifier = Modifier.padding(top = 8.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(list, key = { it.id }) { r ->
                        RecRow(r, { onPick(r.id); onDone() }, Logic.placePath(store, r.placeId).let { if (it.isBlank()) L("без места", "no place") else L("сейчас: $it", "now: $it") })
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text(L("Закрыть", "Close")) } },
    )
}

/** The decision chips used when sorting things. */
@Composable
fun DecisionChips(value: String, onChange: (String) -> Unit) {
    Column {
        Text(L("Решение (при разборе)", "Decision (when sorting)"), style = MaterialTheme.typography.labelLarge)
        ChipChoice(Defaults.decisions.map { Defaults.decisionLabel(it) }, Defaults.decisions.indexOf(value), { i -> onChange(Defaults.decisions.getOrElse(i) { "" }) })
    }
}
