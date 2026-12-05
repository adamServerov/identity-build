@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.identity.build.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.identity.build.AppViewModel

sealed interface Route {
    data class Day(val date: String) : Route
    data class Op(val id: String) : Route
    data class ItemR(val id: String) : Route
    data class DocR(val id: String) : Route
    data object Stats : Route
    data object Rules : Route
    data object SettingsR : Route
}

private data class TabDef(val title: String, val icon: ImageVector)

private val tabs = listOf(
    TabDef("Today", Icons.Filled.Home),
    TabDef("Log", Icons.AutoMirrored.Filled.List),
    TabDef("Operations", Icons.Filled.Star),
    TabDef("Things", Icons.Filled.Place),
    TabDef("More", Icons.Filled.Menu),
)

@Composable
fun MainScreen(vm: AppViewModel) {
    val data by vm.data.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val stack = remember { mutableStateListOf<Route>() }
    val open: (Route) -> Unit = { stack.add(it) }
    val back: () -> Unit = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }

    BackHandler(enabled = stack.isNotEmpty()) { back() }

    val current = stack.lastOrNull()
    val title = when (current) {
        null -> if (tab == 0) "Identity Build" else tabs[tab].title
        is Route.Day -> "Day"
        is Route.Op -> data.operations.firstOrNull { it.id == current.id }?.name ?: "Operation"
        is Route.ItemR -> data.items.firstOrNull { it.id == current.id }?.name?.ifBlank { "New item" } ?: "Item"
        is Route.DocR -> data.docs.firstOrNull { it.id == current.id }?.name?.ifBlank { "New document" } ?: "Document"
        Route.Stats -> "Stats"
        Route.Rules -> "Rules"
        Route.SettingsR -> "Settings"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    if (current != null) {
                        IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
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
                    0 -> TodayScreen(vm, data, open)
                    1 -> LogScreen(data, open)
                    2 -> OpsScreen(vm, data, open)
                    3 -> ThingsScreen(vm, data, open)
                    else -> MoreScreen(vm, data, open)
                }
                is Route.Day -> DayScreen(vm, data, current.date)
                is Route.Op -> OpScreen(vm, data, current.id, back)
                is Route.ItemR -> ItemScreen(vm, data, current.id, back)
                is Route.DocR -> DocScreen(vm, data, current.id, back)
                Route.Stats -> StatsScreen(data)
                Route.Rules -> RulesScreen()
                Route.SettingsR -> SettingsScreen(vm, data)
            }
        }
    }
}
