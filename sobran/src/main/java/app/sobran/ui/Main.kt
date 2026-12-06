@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package app.sobran.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sobran.AppVm
import app.sobran.data.Logic
import app.sobran.data.Store

sealed interface Route {
    data class RecR(val id: String) : Route
    data class Folder(val name: String) : Route
    data class PlaceR(val id: String) : Route
    data class DayR(val date: String) : Route
    data class MissionR(val id: String) : Route
    data object Stats : Route
    data object Habits : Route
    data object Rules : Route
    data object TrackerSettingsR : Route
    data object Backup : Route
    data object Pc : Route
    /** Not a screen: switches to the Archive tab. */
    data object Archive : Route
}

private data class TabDef(val title: String, val icon: ImageVector)

private val tabs = listOf(
    TabDef("Сегодня", Icons.Filled.Home),
    TabDef("Дневник", Icons.Filled.DateRange),
    TabDef("Миссии", Icons.Filled.Star),
    TabDef("Архив", Icons.AutoMirrored.Filled.List),
    TabDef("Ещё", Icons.Filled.Menu),
)

private val archiveTabs = listOf("Документы", "Места", "Разделы", "Платежи")

@Composable
fun MainScreen(vm: AppVm) {
    val store by vm.store.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var archiveTab by rememberSaveable { mutableIntStateOf(0) }
    val stack = remember { mutableStateListOf<Route>() }
    val open: (Route) -> Unit = { r ->
        if (r == Route.Archive) { stack.clear(); tab = 3; archiveTab = 0 } else stack.add(r)
    }
    val back: () -> Unit = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    BackHandler(enabled = stack.isNotEmpty()) { back() }

    val current = stack.lastOrNull()
    val title = when (current) {
        null -> if (tab == 0) "Собран" else tabs[tab].title
        is Route.RecR -> store.records.firstOrNull { it.id == current.id }?.let { Logic.displayTitle(it) } ?: "Запись"
        is Route.Folder -> current.name.ifBlank { "Без раздела" }
        is Route.PlaceR -> Logic.place(store, current.id)?.let { Logic.placeLabel(it) } ?: "Место"
        is Route.DayR -> "День"
        is Route.MissionR -> store.missions.firstOrNull { it.id == current.id }?.name ?: "Миссия"
        Route.Stats -> "Статистика"
        Route.Habits -> "Привычки"
        Route.Rules -> "Правила"
        Route.TrackerSettingsR -> "Настройки дня и миссий"
        Route.Backup -> "Напоминания и копия"
        Route.Pc -> "ПК-версия"
        Route.Archive -> "Архив"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontWeight = if (current == null) FontWeight.Black else FontWeight.SemiBold,
                    )
                },
                navigationIcon = {
                    if (current != null) {
                        IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (current == null) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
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
        containerColor = MaterialTheme.colorScheme.background,
    ) { pad ->
        Box(Modifier.padding(pad).consumeWindowInsets(pad).imePadding()) {
            when (current) {
                null -> when (tab) {
                    0 -> TodayScreen(vm, store, open)
                    1 -> JournalScreen(store, open)
                    2 -> MissionsScreen(vm, store, open)
                    3 -> Column(Modifier.fillMaxSize()) {
                        TabRow(selectedTabIndex = archiveTab, containerColor = MaterialTheme.colorScheme.background) {
                            archiveTabs.forEachIndexed { i, name ->
                                Tab(selected = archiveTab == i, onClick = { archiveTab = i }, text = { Text(name, maxLines = 1) })
                            }
                        }
                        when (archiveTab) {
                            0 -> ArchiveHome(vm, store, open)
                            1 -> PlacesScreen(vm, store, open)
                            2 -> FoldersScreen(vm, store, open)
                            else -> PaymentsScreen(vm, store, open)
                        }
                    }
                    else -> MoreMenu(store, open)
                }
                is Route.RecR -> key(current.id) { RecordScreen(vm, store, current.id, open, back) }
                is Route.Folder -> key(current.name) { FolderScreen(vm, store, current.name, open, back) }
                is Route.PlaceR -> key(current.id) { PlaceScreen(vm, store, current.id, open, back) }
                is Route.DayR -> key(current.date) { DayScreen(vm, store, current.date) }
                is Route.MissionR -> key(current.id) { MissionScreen(vm, store, current.id, back) }
                Route.Stats -> StatsScreen(store)
                Route.Habits -> HabitsScreen(vm, store)
                Route.Rules -> RulesScreen(vm, store)
                Route.TrackerSettingsR -> TrackerSettingsScreen(vm, store)
                Route.Backup -> BackupScreen(vm, store)
                Route.Pc -> PcScreen()
                Route.Archive -> {}
            }
        }
    }
}

@Composable
private fun MoreMenu(store: Store, open: (Route) -> Unit) {
    val rows = listOf(
        Triple("ПК-версия", "Таблица на компьютере, синхронно с телефоном", Route.Pc),
        Triple("Статистика", "Серии, привычки, миссии", Route.Stats),
        Triple("Привычки", "Якоря и задачи дня: ${store.habits.count { !it.archived }}", Route.Habits),
        Triple("Правила", "Ваш свод правил: ${store.rules.size}", Route.Rules),
        Triple("Настройки дня и миссий", "Фокус, лимиты, условия победы, счётчик «без…»", Route.TrackerSettingsR),
        Triple("Напоминания и резервная копия", "Уведомления, копия всего в одном архиве", Route.Backup),
    )
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
        items(rows) { (title, sub, route) ->
            Card(Modifier.fillMaxWidth().clickable { open(route) }, shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
