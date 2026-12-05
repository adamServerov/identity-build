@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package app.papka.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.papka.PapkaVm
import app.papka.data.Logic

sealed interface Route {
    data class RecR(val id: String) : Route
    data class Folder(val name: String) : Route
    data class PlaceR(val id: String) : Route
}

private data class TabDef(val title: String, val icon: ImageVector)

private val tabs = listOf(
    TabDef("Главная", Icons.Filled.Home),
    TabDef("Места", Icons.Filled.Place),
    TabDef("Разделы", Icons.AutoMirrored.Filled.List),
    TabDef("Платежи", Icons.Filled.ShoppingCart),
    TabDef("Ещё", Icons.Filled.Menu),
)

@Composable
fun MainScreen(vm: PapkaVm) {
    val store by vm.store.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val stack = remember { mutableStateListOf<Route>() }
    val open: (Route) -> Unit = { stack.add(it) }
    val back: () -> Unit = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    BackHandler(enabled = stack.isNotEmpty()) { back() }

    val current = stack.lastOrNull()
    val title = when (current) {
        null -> if (tab == 0) "Папка" else tabs[tab].title
        is Route.RecR -> store.records.firstOrNull { it.id == current.id }?.let { Logic.displayTitle(it) } ?: "Запись"
        is Route.Folder -> current.name.ifBlank { "Без раздела" }
        is Route.PlaceR -> Logic.place(store, current.id)?.let { Logic.placeLabel(it) } ?: "Место"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (current != null) {
                        IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад") }
                    }
                },
            )
        },
        bottomBar = {
            if (current == null) {
                NavigationBar {
                    tabs.forEachIndexed { i, t ->
                        NavigationBarItem(
                            selected = tab == i,
                            onClick = { tab = i },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(t.title) },
                        )
                    }
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).consumeWindowInsets(pad).imePadding()) {
            when (current) {
                null -> when (tab) {
                    0 -> HomeScreen(vm, store, open)
                    1 -> PlacesScreen(vm, store, open)
                    2 -> FoldersScreen(vm, store, open)
                    3 -> PaymentsScreen(vm, store, open)
                    else -> MoreScreen(vm, store)
                }
                is Route.RecR -> key(current.id) { RecordScreen(vm, store, current.id, open, back) }
                is Route.Folder -> key(current.name) { FolderScreen(vm, store, current.name, open, back) }
                is Route.PlaceR -> key(current.id) { PlaceScreen(vm, store, current.id, open, back) }
            }
        }
    }
}
