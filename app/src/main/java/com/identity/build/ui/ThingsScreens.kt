@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.identity.build.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.identity.build.AppViewModel
import com.identity.build.data.AppData
import com.identity.build.data.Doc
import com.identity.build.data.Item
import com.identity.build.data.Lists
import com.identity.build.logic.Engine
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

@Composable
fun ThingsScreen(vm: AppViewModel, data: AppData, open: (Route) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Items (${data.items.count { it.status != "Gone" }})") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Documents (${data.docs.size})") })
        }
        if (tab == 0) ItemsList(vm, data, open) else DocsList(vm, data, open)
    }
}

@Composable
private fun SearchBox(q: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = q,
        onValueChange = onChange,
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        placeholder = { Text("Search") },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun Filters(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEachIndexed { i, o ->
            FilterChip(selected = i == selected, onClick = { onSelect(i) }, label = { Text(o) })
        }
    }
}

// ---------------- Items ----------------

@Composable
private fun ItemsList(vm: AppViewModel, data: AppData, open: (Route) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val warn = data.settings.itemWarnDays
    val filters = listOf("By place", "By category", "Undecided", "To get rid of", "Expiring / restock", "Gone")
    val list = data.items.filter { x ->
        val match = q.isBlank() || listOf(x.name, x.details, x.category, x.location, x.notes).any { it.contains(q, ignoreCase = true) }
        val exp = Engine.expiryState(x.expires, warn)
        match && when (filter) {
            2 -> x.status != "Gone" && x.decision.isBlank()
            3 -> x.status != "Gone" && x.decision in Lists.removeDecisions
            4 -> x.status != "Gone" && (exp == "Expired" || exp == "Soon" || x.status == "Almost finished" || x.status == "Needs fixing")
            5 -> x.status == "Gone"
            else -> x.status != "Gone"
        }
    }
    val groupKey: (Item) -> String = when (filter) {
        1 -> { x -> x.category.ifBlank { "(no category)" } }
        3 -> { x -> x.decision }
        else -> { x -> x.location.ifBlank { "(no place)" } }
    }
    val grouped = list.sortedBy { it.name.lowercase() }.groupBy(groupKey).toSortedMap()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
            item { SearchBox(q) { q = it } }
            item { Filters(filters, filter) { filter = it } }
            item {
                val decided = data.items.count { it.status != "Gone" && it.decision.isNotBlank() }
                val inRoom = data.items.count { it.status != "Gone" }
                Text(
                    "$inRoom items in the room · $decided decided · ${data.items.count { it.status == "Gone" }} gone",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            if (list.isEmpty()) {
                item {
                    Text(
                        "Nothing here yet. Tap + to add an item, or sort one place at a time: empty it, add each thing, decide on each.",
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            grouped.forEach { (group, rows) ->
                item(key = "g_$group") {
                    Text(
                        "$group (${rows.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp),
                    )
                }
                items(rows, key = { it.id }) { x ->
                    val exp = Engine.expiryState(x.expires, warn)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { open(Route.ItemR(x.id)) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(x.name + if (x.quantity > 1) " ×${x.quantity}" else "", fontWeight = FontWeight.SemiBold)
                            val sub = listOf(x.category, x.status, x.details).filter { it.isNotBlank() }.joinToString(" · ")
                            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall)
                        }
                        if (exp == "Expired" || exp == "Soon") { Badge(exp, stateColour(exp)); Spacer(Modifier.width(6.dp)) }
                        Badge(x.decision.ifBlank { "Undecided" }, if (x.decision.isBlank()) stateColour("") else stateColour(if (x.decision == "Keep") "OK" else "Soon"))
                    }
                    HorizontalDivider()
                }
            }
        }
        FloatingActionButton(
            onClick = {
                val x = Item(id = UUID.randomUUID().toString(), name = "")
                vm.upsertItem(x)
                open(Route.ItemR(x.id))
            },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) { Icon(Icons.Filled.Add, contentDescription = "Add item") }
    }
}

@Composable
fun ItemScreen(vm: AppViewModel, data: AppData, id: String, back: () -> Unit) {
    val x = data.items.firstOrNull { it.id == id } ?: return
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    var photoVersion by remember { mutableIntStateOf(0) }
    val photoRel = "photos/${x.id}.jpg"
    val photoFile = remember(x.id) { File(Files.dir(ctx, "photos"), "${x.id}.jpg") }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) { vm.upsertItem(x.copy(photoPath = photoRel)); photoVersion++ }
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            Files.copyUri(ctx, uri, photoFile)
            vm.upsertItem(x.copy(photoPath = photoRel)); photoVersion++
        }
    }
    val thumb = remember(x.photoPath, photoVersion) { Files.loadThumb(ctx, x.photoPath) }
    fun save(n: Item) = vm.upsertItem(n)

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (thumb != null) {
                    Image(
                        thumb, contentDescription = "Photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { takePhoto.launch(Files.uriFor(ctx, photoFile)) }) { Text("Take photo") }
                    OutlinedButton(onClick = {
                        pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text("From gallery") }
                }
            }
        }
        item { TextIn("Name", x.name, { save(x.copy(name = it)) }) }
        item { TextIn("Details (brand, type, model)", x.details, { save(x.copy(details = it)) }) }
        item { ChoiceIn("Category", x.category, Lists.categories, { save(x.copy(category = it)) }) }
        item { ChoiceIn("Place", x.location, Lists.locations, { save(x.copy(location = it)) }) }
        item { IntIn("Quantity", x.quantity, { save(x.copy(quantity = it)) }, Modifier.fillMaxWidth()) }
        item {
            Column {
                Text("Status", style = MaterialTheme.typography.labelLarge)
                ChipChoice(Lists.itemStatuses, Lists.itemStatuses.indexOf(x.status), { i ->
                    save(x.copy(status = Lists.itemStatuses.getOrElse(i) { "In use" }))
                }, allowNone = false)
            }
        }
        item {
            Column {
                Text("Decision", style = MaterialTheme.typography.labelLarge)
                ChipChoice(Lists.itemDecisions, Lists.itemDecisions.indexOf(x.decision), { i ->
                    save(x.copy(decision = Lists.itemDecisions.getOrElse(i) { "" }))
                })
            }
        }
        item { DateIn("Expires / replace by", x.expires, { save(x.copy(expires = it)) }) }
        item { TextIn("Goes with", x.goesWith, { save(x.copy(goesWith = it)) }) }
        item { TextIn("Notes", x.notes, { save(x.copy(notes = it)) }, singleLine = false) }
        item {
            Column {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { confirm = true }) { Text("Delete item") }
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete ${x.name.ifBlank { "this item" }}?") },
            text = { Text("To keep a record that it left, set the status to Gone instead.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false; back(); photoFile.delete(); vm.deleteItem(x.id)
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

// ---------------- Documents ----------------

private val stampFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy HH-mm")

@Composable
private fun DocsList(vm: AppViewModel, data: AppData, open: (Route) -> Unit) {
    val ctx = LocalContext.current
    var q by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val warn = data.settings.docWarnDays
    val filters = listOf("All", "Expiring", "Needs scan", "Shred / hand over")
    val list = data.docs.filter { x ->
        val match = q.isBlank() || listOf(x.name, x.docType, x.issuer, x.keyInfo, x.keptIn).any { it.contains(q, ignoreCase = true) }
        val exp = Engine.expiryState(x.expires, warn)
        match && when (filter) {
            1 -> exp == "Expired" || exp == "Soon"
            2 -> x.scanStatus == "Needs scan"
            3 -> x.decision in Lists.docLeaveDecisions
            else -> true
        }
    }
    val grouped = list.sortedBy { it.name.lowercase() }.groupBy { it.docType.ifBlank { "(no type)" } }.toSortedMap()

    // Scan a new document, save it, then open the share sheet right away.
    val scanAndSend = rememberScanner { uri ->
        val name = "Scan " + LocalDateTime.now().format(stampFmt)
        val rel = "scans/${Files.safeName(name)}.pdf"
        val f = Files.file(ctx, rel)
        Files.copyUri(ctx, uri, f)
        val doc = Doc(id = UUID.randomUUID().toString(), name = name, scanStatus = "Scanned", scanPath = rel)
        vm.upsertDoc(doc)
        open(Route.DocR(doc.id))
        Files.share(ctx, f, "application/pdf", name)
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
            item { SearchBox(q) { q = it } }
            item { Filters(filters, filter) { filter = it } }
            if (list.isEmpty()) {
                item {
                    Text(
                        "No documents yet. Tap Scan & send to scan a paper: the phone finds the edges, makes a PDF, and you choose where to send it.",
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            grouped.forEach { (group, rows) ->
                item(key = "dg_$group") {
                    Text(
                        "$group (${rows.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp),
                    )
                }
                items(rows, key = { it.id }) { x ->
                    val exp = Engine.expiryState(x.expires, warn)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { open(Route.DocR(x.id)) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(x.name, fontWeight = FontWeight.SemiBold)
                            val sub = listOfNotNull(
                                x.issuer.takeIf { it.isNotBlank() },
                                x.expires?.let { "expires ${fmtDate(it)}" },
                                x.scanStatus,
                            ).joinToString(" · ")
                            Text(sub, style = MaterialTheme.typography.bodySmall)
                        }
                        if (exp == "Expired" || exp == "Soon") Badge(exp, stateColour(exp))
                    }
                    HorizontalDivider()
                }
            }
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) {
            FloatingActionButton(onClick = {
                val doc = Doc(id = UUID.randomUUID().toString(), name = "")
                vm.upsertDoc(doc)
                open(Route.DocR(doc.id))
            }) { Icon(Icons.Filled.Add, contentDescription = "Add document") }
            ExtendedFloatingActionButton(
                onClick = scanAndSend,
                text = { Text("Scan & send") },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            )
        }
    }
}

@Composable
fun DocScreen(vm: AppViewModel, data: AppData, id: String, back: () -> Unit) {
    val x = data.docs.firstOrNull { it.id == id } ?: return
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    fun save(n: Doc) = vm.upsertDoc(n)
    val scanFile = x.scanPath?.let { Files.file(ctx, it) }?.takeIf { it.exists() }

    val scan = rememberScanner { uri ->
        val base = Files.safeName(x.name.ifBlank { "Scan " + LocalDateTime.now().format(stampFmt) })
        val rel = "scans/${base}_${x.id.take(4)}.pdf"
        val f = Files.file(ctx, rel)
        Files.copyUri(ctx, uri, f)
        x.scanPath?.takeIf { it != rel }?.let { Files.file(ctx, it).delete() }
        save(x.copy(scanPath = rel, scanStatus = "Scanned"))
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (scanFile != null) "Scan: ${scanFile.name}" else "No scan yet",
                    style = MaterialTheme.typography.bodyMedium,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = scan) { Text(if (scanFile != null) "Scan again" else "Scan") }
                    if (scanFile != null) {
                        OutlinedButton(onClick = { Files.open(ctx, scanFile, "application/pdf") }) { Text("Open") }
                        OutlinedButton(onClick = {
                            Files.share(ctx, scanFile, "application/pdf", x.name.ifBlank { scanFile.nameWithoutExtension })
                        }) { Text("Send") }
                    }
                }
            }
        }
        item { TextIn("Document", x.name, { save(x.copy(name = it)) }) }
        item { ChoiceIn("Type", x.docType, Lists.docTypes, { save(x.copy(docType = it)) }) }
        item { TextIn("Issuer / with whom", x.issuer, { save(x.copy(issuer = it)) }) }
        item { DateIn("Document date", x.docDate, { save(x.copy(docDate = it)) }) }
        item { DateIn("Expiry / renewal date", x.expires, { save(x.copy(expires = it)) }) }
        item { TextIn("Reference (last 4 only)", x.reference, { save(x.copy(reference = it)) }) }
        item {
            Column {
                Text("Format", style = MaterialTheme.typography.labelLarge)
                ChipChoice(Lists.formats, Lists.formats.indexOf(x.format), { i ->
                    save(x.copy(format = Lists.formats.getOrElse(i) { "Original" }))
                }, allowNone = false)
            }
        }
        item { ChoiceIn("Kept in", x.keptIn, Lists.locations, { save(x.copy(keptIn = it)) }) }
        item { TextIn("Folder / binder", x.folder, { save(x.copy(folder = it)) }) }
        item {
            Column {
                Text("Scan status", style = MaterialTheme.typography.labelLarge)
                ChipChoice(Lists.scanStatuses, Lists.scanStatuses.indexOf(x.scanStatus), { i ->
                    save(x.copy(scanStatus = Lists.scanStatuses.getOrElse(i) { "Needs scan" }))
                }, allowNone = false)
            }
        }
        item {
            Column {
                Text("Decision", style = MaterialTheme.typography.labelLarge)
                ChipChoice(Lists.docDecisions, Lists.docDecisions.indexOf(x.decision), { i ->
                    save(x.copy(decision = Lists.docDecisions.getOrElse(i) { "" }))
                })
            }
        }
        item {
            ChoiceIn(
                "Related item",
                x.relatedItem,
                data.items.map { it.name }.filter { it.isNotBlank() }.sorted(),
                { save(x.copy(relatedItem = it)) },
            )
        }
        item { TextIn("Key information", x.keyInfo, { save(x.copy(keyInfo = it)) }, singleLine = false) }
        item {
            Column {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { confirm = true }) { Text("Delete document") }
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete ${x.name.ifBlank { "this document" }}?") },
            text = { Text("The record and its scan are removed from the app.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false; back(); scanFile?.delete(); vm.deleteDoc(x.id)
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}
