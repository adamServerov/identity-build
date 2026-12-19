@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package app.sobran.ui

import app.sobran.data.L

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
import androidx.compose.runtime.LaunchedEffect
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

/** Pro-only screens: in the free sale app their menu rows open the Pro screen instead. */
val PRO_ROUTES = setOf<Any>(Route.ReviewR, Route.PayChartsR, Route.LentR, Route.LabelsR, Route.LockR)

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
    data object Lang : Route
    data class TimerR(val habitId: String) : Route
    data object ReviewR : Route
    data object PayChartsR : Route
    data object LentR : Route
    data object LabelsR : Route
    data object LockR : Route
    data object ProR : Route
    /** Not a screen: switches to the Archive tab. */
    data object Archive : Route
}

private data class TabDef(val title: String, val icon: ImageVector)

private val tabs = listOf(
    TabDef(L("Сегодня", "Today"), Icons.Filled.Home),
    TabDef(L("Дневник", "Journal"), Icons.Filled.DateRange),
    TabDef(L("Миссии", "Missions"), Icons.Filled.Star),
    TabDef(L("Архив", "Archive"), Icons.AutoMirrored.Filled.List),
    TabDef(L("Ещё", "More"), Icons.Filled.Menu),
)

private val archiveTabs = listOf(L("Документы", "Documents"), L("Места", "Places"), L("Разделы", "Sections"), L("Платежи", "Payments"))

@Composable
fun MainScreen(vm: AppVm) {
    val full by vm.store.collectAsStateWithLifecycle()
    // Ultra: private records stay out of every list until they are shown
    val reveal = UltraState.reveal
    val store = remember(full, reveal) { if (app.sobran.BuildConfig.ULTRA && !reveal && full.records.any { it.hidden }) full.copy(records = full.records.filter { !it.hidden }) else full }
    if (app.sobran.BuildConfig.ULTRA && !full.settings.onboarded) { OnboardingScreen(vm, full); return }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var archiveTab by rememberSaveable { mutableIntStateOf(0) }
    val stack = remember { mutableStateListOf<Route>() }
    val open: (Route) -> Unit = { r ->
        if (r == Route.Archive) { stack.clear(); tab = 3; archiveTab = 0 } else stack.add(r)
    }
    val back: () -> Unit = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    // a timer that ran out while the app was closed gets saved as soon as the app is open again
    val tm = store.tracker.timer
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(tm) {
        var first = true
        while (true) {
            val x = vm.store.value.tracker.timer ?: break
            if (!x.running || x.targetMin <= 0) break
            if (x.remainingMs() <= 0) { if (!first) app.sobran.Buzz.timeUp(ctx); vm.timerStop(); break }
            first = false
            kotlinx.coroutines.delay(x.remainingMs().coerceIn(500, 30_000))
        }
    }
    BackHandler(enabled = stack.isNotEmpty()) { back() }

    val current = stack.lastOrNull()
    val title = when (current) {
        null -> if (tab != 0) tabs[tab].title else if (app.sobran.BuildConfig.VERSION_NAME == "1.0.1-beta") L("Собран Ultra · β", "Sobran Ultra · β") else L("Собран", "Sobran")
        is Route.RecR -> store.records.firstOrNull { it.id == current.id }?.let { Logic.displayTitle(it) } ?: L("Запись", "Record")
        is Route.Folder -> current.name.ifBlank { L("Без раздела", "No section") }
        is Route.PlaceR -> Logic.place(store, current.id)?.let { Logic.placeLabel(it) } ?: L("Место", "Place")
        is Route.DayR -> L("День", "Day")
        is Route.MissionR -> store.missions.firstOrNull { it.id == current.id }?.name ?: L("Миссия", "Mission")
        Route.Stats -> L("Статистика", "Stats")
        Route.Habits -> L("Привычки", "Habits")
        Route.Rules -> L("Правила", "Rules")
        Route.TrackerSettingsR -> L("Настройки дня и миссий", "Day and mission settings")
        Route.Backup -> L("Напоминания и копия", "Reminders and backup")
        Route.Pc -> L("ПК-версия", "PC version")
        Route.Lang -> "Язык / Language"
        is Route.TimerR -> L("Таймер", "Timer")
        Route.ReviewR -> L("Обзор недели", "Weekly review")
        Route.PayChartsR -> L("Графики платежей", "Payment charts")
        Route.LentR -> L("Отдано на время", "Lent out")
        Route.LabelsR -> L("QR-наклейки мест", "Place QR labels")
        Route.LockR -> L("Замок и скрытые записи", "Lock and private records")
        Route.ProR -> L("Собран Ultra", "Sobran Ultra")
        Route.Archive -> L("Архив", "Archive")
    }

    key(store.settings.language) {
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
                        IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = L("Назад", "Back")) }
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
                Route.Stats -> StatsScreen(store, open)
                Route.Habits -> HabitsScreen(vm, store)
                Route.Rules -> RulesScreen(vm, store)
                Route.TrackerSettingsR -> TrackerSettingsScreen(vm, store)
                Route.Backup -> BackupScreen(vm, store)
                Route.Pc -> PcScreen()
                Route.Lang -> LanguageScreen(vm, store)
                is Route.TimerR -> key(current.habitId) { TimerScreen(vm, store, current.habitId) }
                Route.ReviewR -> ReviewScreen(vm, store)
                Route.PayChartsR -> PayChartsScreen(store)
                Route.LentR -> LentScreen(vm, store, open)
                Route.LabelsR -> LabelsScreen(store, open)
                Route.LockR -> LockSettingsScreen(vm, full)
                Route.ProR -> ProScreen(vm, full)
                Route.Archive -> {}
            }
        }
    }
    }
}

@Composable
private fun LanguageScreen(vm: AppVm, store: Store) {
    val en = app.sobran.data.I18n.en
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
        items(listOf("ru" to "Русский", "en" to "English")) { (code, name) ->
            val on = (code == "en") == en
            Card(
                Modifier.fillMaxWidth().clickable { vm.setLanguage(code) },
                shape = RoundedCornerShape(22.dp),
                colors = androidx.compose.material3.CardDefaults.cardColors(
                    containerColor = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                ),
            ) {
                Row(Modifier.padding(18.dp)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (on) Text("✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Black)
                }
            }
        }
        item {
            Text(
                if (app.sobran.BuildConfig.PLAY) L("Меняется язык приложения. Ваши записи остаются как есть.", "Changes the language of the app. Your own entries stay as they are.") else L("Меняется язык приложения и ПК-версии. Ваши записи остаются как есть.", "Changes the language of the app and the PC version. Your own entries stay as they are."),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun MoreMenu(store: Store, open: (Route) -> Unit) {
    val rows: List<Triple<String, String, Route>> = listOf<Triple<String, String, Route>>(
        Triple("Язык / Language", if (app.sobran.data.I18n.en) "English" else "Русский", Route.Lang),
    ) + (if (app.sobran.BuildConfig.PLAY) emptyList() else listOf(
        Triple(L("ПК-версия", "PC version"),
            if (app.sobran.data.License.full(store)) L("Таблица на компьютере, синхронно с телефоном", "A spreadsheet on your computer, in sync with the phone")
            else L("🔒 Собран Ultra: программа для Windows и синхронизация", "🔒 Sobran Ultra: Windows app and sync"), Route.Pc),
    )) + listOf(
        Triple(L("Статистика", "Stats"), L("Серии, привычки, миссии", "Streaks, habits, missions"), Route.Stats),
        Triple(L("Привычки", "Habits"), L("Якоря и задачи дня: ${store.habits.count { !it.archived }}", "Anchors and tasks: ${store.habits.count { !it.archived }}"), Route.Habits),
        Triple(L("Правила", "Rules"), L("Ваш свод правил: ${store.rules.size}", "Your rules: ${store.rules.size}"), Route.Rules),
        Triple(L("Настройки дня и миссий", "Day and mission settings"), L("Фокус, лимиты, условия победы, счётчик «без…»", "Focus, limits, win conditions, «free from» counter"), Route.TrackerSettingsR),
        Triple(L("Напоминания и резервная копия", "Reminders and backup"), L("Уведомления, копия всего в одном архиве", "Notifications, a backup of everything in one archive"), Route.Backup),
    ) + if (!app.sobran.BuildConfig.REQUIRE_LICENSE) emptyList() else listOf(
        Triple(L("Собран Ultra", "Sobran Ultra"), if (app.sobran.data.License.pro(store)) L("Включён · ключ и лицензия", "On · key and licence") else L("Бесплатная версия · ввести или купить ключ", "Free version · enter or buy a key"), Route.ProR),
    ) + if (!app.sobran.BuildConfig.ULTRA) emptyList() else listOf(
        Triple(L("Обзор недели", "Weekly review"), L("Итоги 7 дней и фокус на следующую неделю", "The last 7 days and the focus for next week"), Route.ReviewR),
        Triple(L("Графики платежей", "Payment charts"), L("По месяцам и разделам, сравнение с прошлым годом", "By month and section, compared with last year"), Route.PayChartsR),
        Triple(L("Отдано на время", "Lent out"), L("Кому и когда вы что-то дали: ${store.records.count { it.lentTo.isNotBlank() }}", "What you lent and to whom: ${store.records.count { it.lentTo.isNotBlank() }}"), Route.LentR),
        Triple(L("QR-наклейки мест", "Place QR labels"), L("Печать наклеек и поиск места сканированием", "Print labels, find a place by scanning"), Route.LabelsR),
        Triple(L("Замок и скрытые записи", "Lock and private records"), L("Отпечаток, лицо или PIN", "Fingerprint, face or PIN"), Route.LockR),
    )
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
        if (app.sobran.BuildConfig.VERSION_NAME == "1.0.1-beta") item {
            Text(L("Открытая бета · Все функции Ultra доступны бесплатно. В следующих версиях часть функций может стать платной. Оставить отзыв можно в RuStore.",
                "Open beta · All Ultra features are free. Some may become paid in future versions. Leave feedback in RuStore."),
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
        }
        items(rows) { (title, sub, route) ->
            Card(Modifier.fillMaxWidth().clickable { open(if ((route in PRO_ROUTES && !app.sobran.data.License.pro(store)) || (route == Route.Pc && !app.sobran.data.License.full(store))) Route.ProR else route) }, shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
