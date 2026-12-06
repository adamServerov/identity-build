package app.sobran

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.sobran.data.Dates
import app.sobran.data.Day
import app.sobran.data.Habit
import app.sobran.data.Kind
import app.sobran.data.Mission
import app.sobran.data.TrackerSettings
import app.sobran.data.Logic
import app.sobran.data.Place
import app.sobran.data.PlaceKind
import app.sobran.data.Rec
import app.sobran.data.Repo
import app.sobran.data.Settings
import app.sobran.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDateTime
import java.util.UUID

class AppVm(app: Application) : AndroidViewModel(app) {
    val repo = Repo(app)
    private val _store = MutableStateFlow(repo.load())
    val store: StateFlow<Store> = _store
    private var saveJob: Job? = null

    private fun now(): String = LocalDateTime.now().withNano(0).toString()

    fun update(f: (Store) -> Store) {
        _store.value = f(_store.value)
        saveJob?.cancel()
        saveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(400)
            repo.save(_store.value)
        }
    }

    fun flush() {
        saveJob?.cancel()
        val snapshot = _store.value
        viewModelScope.launch(Dispatchers.IO) { repo.save(snapshot) }
    }

    fun get(id: String): Rec? = _store.value.records.firstOrNull { it.id == id }

    fun newRec(kind: Kind = Kind.DOCUMENT, category: String = "", placeId: String? = null): Rec {
        val r = Rec(id = UUID.randomUUID().toString(), kind = kind, category = category, placeId = placeId, created = now(), updated = now(),
            date = if (kind == Kind.PAYMENT) Dates.today() else null)
        update { s -> s.copy(records = s.records + r) }
        return r
    }

    fun save(r: Rec) = update { s ->
        val x = r.copy(updated = now())
        val i = s.records.indexOfFirst { it.id == r.id }
        s.copy(records = if (i >= 0) s.records.toMutableList().also { it[i] = x } else s.records + x)
    }

    /** Deletes a record, its links from other records, and its files. */
    fun delete(id: String) {
        val r = get(id) ?: return
        r.files.forEach { File(getApplication<Application>().filesDir, it.path).delete() }
        update { s ->
            s.copy(records = s.records.filter { it.id != id }.map { o ->
                if (id in o.links) o.copy(links = o.links - id) else o
            })
        }
    }

    fun link(a: String, b: String) {
        if (a == b) return
        update { s ->
            s.copy(records = s.records.map { r ->
                when (r.id) {
                    a -> if (b in r.links) r else r.copy(links = r.links + b, updated = now())
                    b -> if (a in r.links) r else r.copy(links = r.links + a, updated = now())
                    else -> r
                }
            })
        }
    }

    fun unlink(a: String, b: String) = update { s ->
        s.copy(records = s.records.map { r ->
            when (r.id) {
                a -> r.copy(links = r.links - b)
                b -> r.copy(links = r.links - a)
                else -> r
            }
        })
    }

    /**
     * Records a payment under a contract: creates a paid payment linked to it,
     * with the contract's usual amount, and moves the contract's next payment date forward.
     */
    fun recordPayment(contractId: String): Rec? {
        val c = get(contractId) ?: return null
        val periodDate = Dates.parse(c.dueDate) ?: java.time.LocalDate.now()
        val p = Rec(
            id = UUID.randomUUID().toString(),
            kind = Kind.PAYMENT,
            title = "Оплата: " + Logic.displayTitle(c),
            category = c.category,
            date = Dates.today(),
            amountKop = c.amountKop,
            counterparty = c.counterparty,
            number = c.number,
            period = Dates.monthPeriod(periodDate),
            paid = true,
            links = listOf(c.id),
            created = now(),
            updated = now(),
        )
        update { s ->
            s.copy(records = s.records.map { r ->
                if (r.id == c.id) r.copy(links = r.links + p.id, dueDate = Logic.nextDue(r.dueDate, r.repeat), updated = now()) else r
            } + p)
        }
        return p
    }

    fun addCategory(name: String) {
        val n = name.trim()
        if (n.isEmpty()) return
        update { s -> if (n in s.categories) s else s.copy(categories = s.categories + n) }
    }

    fun renameCategory(old: String, new: String) {
        val n = new.trim()
        if (n.isEmpty() || n == old) return
        update { s ->
            s.copy(
                categories = s.categories.map { if (it == old) n else it }.distinct(),
                records = s.records.map { if (it.category == old) it.copy(category = n) else it },
            )
        }
    }

    fun deleteCategory(name: String) = update { s ->
        s.copy(categories = s.categories - name, records = s.records.map { if (it.category == name) it.copy(category = "") else it })
    }

    // ----- places -----
    fun addPlace(parentId: String?, kind: PlaceKind): Place {
        val s = _store.value
        val code = Logic.nextCode(s, parentId, kind)
        val p = Place(
            id = UUID.randomUUID().toString(),
            parentId = parentId,
            kind = kind,
            code = if (kind == PlaceKind.ROOM) "" else code,
            name = if (kind == PlaceKind.ROOM) "Моя комната" else "${kind.ru} №$code",
        )
        update { st -> st.copy(places = st.places + p) }
        return p
    }

    fun savePlace(p: Place) = update { s -> s.copy(places = s.places.map { if (it.id == p.id) p else it }) }

    /** Deletes a place; what was inside moves up to its parent. */
    fun deletePlace(id: String) = update { s ->
        val p = s.places.firstOrNull { it.id == id } ?: return@update s
        s.copy(
            places = s.places.filter { it.id != id }.map { if (it.parentId == id) it.copy(parentId = p.parentId) else it },
            records = s.records.map { if (it.placeId == id) it.copy(placeId = p.parentId) else it },
        )
    }

    fun setPlace(recId: String, placeId: String?) = update { s ->
        s.copy(records = s.records.map { if (it.id == recId) it.copy(placeId = placeId, updated = now()) else it })
    }

    // ----- tracker -----
    fun day(date: String): Day = _store.value.days.firstOrNull { it.date == date } ?: Day(date)

    fun saveDay(d: Day) = update { s ->
        val tr = if (s.tracker.trackStart == null) s.tracker.copy(trackStart = d.date) else s.tracker
        s.copy(days = s.days.filter { it.date != d.date } + d, tracker = tr)
    }

    fun clearDay(date: String) = update { s -> s.copy(days = s.days.filter { it.date != date }) }

    fun setTracker(t: TrackerSettings) = update { s -> s.copy(tracker = t) }

    fun startTimer() = update { s -> s.copy(tracker = s.tracker.copy(timerStart = System.currentTimeMillis())) }

    /** Stops the focus timer and adds the elapsed minutes to today. Returns the minutes added. */
    fun stopTimer(): Int {
        val st = _store.value.tracker.timerStart ?: return 0
        val mins = ((System.currentTimeMillis() - st) / 60000L).toInt().coerceAtLeast(0)
        val today = java.time.LocalDate.now().toString()
        val d = day(today)
        update { s -> s.copy(tracker = s.tracker.copy(timerStart = null)) }
        if (mins > 0) saveDay(d.copy(focusMin = d.focusMin + mins))
        return mins
    }

    fun cancelTimer() = update { s -> s.copy(tracker = s.tracker.copy(timerStart = null)) }

    fun saveHabit(h: Habit) = update { s ->
        val i = s.habits.indexOfFirst { it.id == h.id }
        s.copy(habits = if (i >= 0) s.habits.toMutableList().also { it[i] = h } else s.habits + h)
    }

    fun newHabit(): Habit {
        val h = Habit(id = "h_" + UUID.randomUUID().toString().take(8), name = "Новая привычка")
        saveHabit(h)
        return h
    }

    fun deleteHabit(id: String) = update { s -> s.copy(habits = s.habits.filter { it.id != id }) }

    fun moveHabit(id: String, delta: Int) = update { s ->
        val list = s.habits.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j < 0 || j >= list.size) s else {
            val x = list.removeAt(i); list.add(j, x); s.copy(habits = list)
        }
    }

    fun setRules(rules: List<String>) = update { s -> s.copy(rules = rules) }

    fun saveMission(m: Mission) = update { s ->
        val i = s.missions.indexOfFirst { it.id == m.id }
        val list = if (i >= 0) s.missions.toMutableList().also { it[i] = m } else s.missions + m
        s.copy(missions = list.sortedBy { it.start })
    }

    fun newMission(): Mission {
        val start = java.time.LocalDate.now()
        val n = _store.value.missions.size + 1
        val m = Mission(id = UUID.randomUUID().toString(), name = "Миссия $n", start = start.toString(), end = start.plusDays(7).toString())
        saveMission(m)
        return m
    }

    fun deleteMission(id: String) = update { s -> s.copy(missions = s.missions.filter { it.id != id }) }

    fun setSettings(x: Settings) = update { s -> s.copy(settings = x) }
    fun replaceAll(s: Store) = update { s }
}
