package app.sobran

import app.sobran.data.L

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import app.sobran.data.Dates
import app.sobran.data.Day
import app.sobran.data.Habit
import app.sobran.data.HabitType
import app.sobran.data.Kind
import app.sobran.data.Mission
import app.sobran.data.RunningTimer
import app.sobran.data.Mark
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
    init { Hub.init(app) }
    val repo: Repo get() = Hub.repo()
    private val _store: MutableStateFlow<Store> get() = Hub.state
    val store: StateFlow<Store> = Hub.state

    private fun now(): String = LocalDateTime.now().withNano(0).toString()

    fun update(f: (Store) -> Store) = Hub.update(f)

    fun flush() = Hub.flush()

    fun get(id: String): Rec? = _store.value.records.firstOrNull { it.id == id }

    fun newRec(kind: Kind = Kind.DOCUMENT, category: String = "", placeId: String? = null): Rec {
        val r = Rec(id = UUID.randomUUID().toString(), kind = kind, category = category, placeId = placeId, created = now(), updated = now(),
            date = if (kind == Kind.PAYMENT) Dates.today() else null)
        update { s -> s.copy(records = s.records + r) }
        return r
    }

    private fun ms() = System.currentTimeMillis()

    /** [at]: edit time sent by the computer; edits made on the phone get the current time. */
    fun save(r: Rec, at: Long? = null) = update { s ->
        val x = r.copy(updated = now(), upd = at ?: ms())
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
            title = L("Оплата: ", "Payment: ") + Logic.displayTitle(c),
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
            name = if (kind == PlaceKind.ROOM) L("Моя комната", "My room") else "${kind.ru} №$code",
        )
        update { st -> st.copy(places = st.places + p) }
        return p
    }

    fun savePlace(p0: Place, at: Long? = null) = update { s ->
        val p = p0.copy(upd = at ?: ms())
        if (s.places.any { it.id == p.id }) s.copy(places = s.places.map { if (it.id == p.id) p else it })
        else s.copy(places = s.places + p) // a place made on the computer while the phone was away
    }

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

    fun saveDay(d0: Day, at: Long? = null) = update { s ->
        val d = d0.copy(upd = at ?: ms())
        val tr = if (s.tracker.trackStart == null) s.tracker.copy(trackStart = d.date) else s.tracker
        val old = s.days.firstOrNull { it.date == d.date } ?: Day(d.date)
        val dayHabits = s.habits.map { h ->
            if (h.cadence != app.sobran.data.TaskCadence.ONE_OFF) h
            else when {
                d.marks[h.id] == Mark.DONE && h.completedOn == null -> h.copy(completedOn = d.date, upd = at ?: ms())
                d.marks[h.id] != Mark.DONE && h.completedOn == d.date -> h.copy(completedOn = null, upd = at ?: ms())
                else -> h
            }
        }
        s.copy(habits = dayHabits, days = s.days.filter { it.date != d.date } + creditTicked(old, d, s.habits), tracker = tr)
    }

    /**
     * Ticking a task that has minutes and counts as focus (e.g. LeetCode 30 min) adds its minutes
     * to the day's focus, minus what the timer already logged. Unticking takes back only those minutes.
     */
    private fun creditTicked(old: Day, d: Day, habits: List<Habit>): Day {
        var x = d
        for (h in habits) {
            if (!h.countsFocus || h.minutes <= 0) continue
            val was = old.marks[h.id] == Mark.DONE
            val now = d.marks[h.id] == Mark.DONE
            if (now && !was) {
                val have = x.taskMin[h.id] ?: 0
                val add = (h.minutes - have).coerceAtLeast(0)
                if (add > 0) x = x.copy(
                    focusMin = x.focusMin + add,
                    taskMin = x.taskMin + (h.id to have + add),
                    autoMin = x.autoMin + (h.id to add),
                )
            } else if (was && !now) {
                val c = x.autoMin[h.id] ?: 0
                if (c > 0) x = x.copy(
                    focusMin = (x.focusMin - c).coerceAtLeast(0),
                    taskMin = x.taskMin + (h.id to ((x.taskMin[h.id] ?: 0) - c).coerceAtLeast(0)),
                    autoMin = x.autoMin - h.id,
                )
            }
        }
        return x
    }

    fun clearDay(date: String) = update { s -> s.copy(days = s.days.filter { it.date != date }, habits = s.habits.map { h -> if (h.completedOn == date) h.copy(completedOn = null, upd = ms()) else h }) }

    fun setTracker(t: TrackerSettings) = update { s -> s.copy(tracker = t) }

    fun setLanguage(lang: String) {
        val en = lang == "en"
        app.sobran.data.I18n.en = en
        update { s -> app.sobran.data.LangSwap.apply(s, en).copy(settings = s.settings.copy(language = lang)) }
    }

    // ----- timer -----
    private fun ctx(): Application = getApplication<Application>()
    private fun habit(id: String?) = id?.let { hid -> _store.value.habits.firstOrNull { it.id == hid } }
    private fun timerName(id: String?) = habit(id)?.name ?: _store.value.tracker.focusName

    /** Minutes still to do today for a task (its target minus what's already logged). */
    fun taskLeftMin(habitId: String): Int {
        val h = habit(habitId) ?: return 0
        val done = day(java.time.LocalDate.now().toString()).taskMin[habitId] ?: 0
        return (h.minutes - done).coerceAtLeast(0)
    }

    /** Starts a timer for a task (or free focus when [habitId] is null). Another running timer is saved first. */
    /** [at]: when it happened (the computer sends its own time when it replays actions made offline). */
    fun timerStart(habitId: String?, targetMin: Int? = null, at: Long? = null) {
        val cur = _store.value.tracker.timer
        if (cur != null && cur.habitId != habitId) timerStop(at)
        if (cur != null && cur.habitId == habitId) { if (!cur.running) timerResume(at); return }
        val target = targetMin ?: if (habitId != null) taskLeftMin(habitId) else 0
        val now = at ?: System.currentTimeMillis()
        val t = RunningTimer(habitId = habitId, targetMin = target, startedAt = now, firstStart = now)
        update { s -> s.copy(tracker = s.tracker.copy(timer = t)) }
        afterChange(t)
    }

    fun timerPause(at: Long? = null) {
        val t = _store.value.tracker.timer ?: return
        if (!t.running) return
        val p = t.copy(accumulatedMs = t.elapsedMs(at ?: System.currentTimeMillis()), startedAt = null)
        update { s -> s.copy(tracker = s.tracker.copy(timer = p)) }
        afterChange(p)
    }

    fun timerResume(at: Long? = null) {
        val t = _store.value.tracker.timer ?: return
        if (t.running) return
        val r = t.copy(startedAt = at ?: System.currentTimeMillis())
        update { s -> s.copy(tracker = s.tracker.copy(timer = r)) }
        afterChange(r)
    }

    fun timerAdd(minutes: Int) {
        val t = _store.value.tracker.timer ?: return
        val base = if (t.targetMin == 0) (t.elapsedMs() / 60_000L).toInt() else t.targetMin
        val n = t.copy(targetMin = (base + minutes).coerceAtLeast(1))
        update { s -> s.copy(tracker = s.tracker.copy(timer = n)) }
        afterChange(n)
    }

    /** −N (Sobran Ultra · мой only): with a target, lowers it (never below the time already done + 1 min);
     *  with no target, takes N minutes off the time counted so far. */
    fun timerTake(minutes: Int) {
        val t = _store.value.tracker.timer ?: return
        val now = System.currentTimeMillis()
        val n = if (t.targetMin > 0) {
            val done = (t.elapsedMs(now) / 60_000L).toInt()
            t.copy(targetMin = (t.targetMin - minutes).coerceAtLeast(done + 1))
        } else {
            val live = t.startedAt?.let { now - it } ?: 0L
            t.copy(accumulatedMs = (t.accumulatedMs - minutes * 60_000L).coerceAtLeast(-live))
        }
        if (n == t) return
        update { s -> s.copy(tracker = s.tracker.copy(timer = n)) }
        afterChange(n)
    }

    /** ± any minutes (Sobran Ultra · мой). With a target: moves the time set for the session (never below what's
     *  already done + 1 min). Without one: moves the time counted so far (never below zero). */
    fun timerShift(minutes: Int) {
        val t = _store.value.tracker.timer ?: return
        val now = System.currentTimeMillis()
        val n = if (t.targetMin > 0) {
            val done = (t.elapsedMs(now) / 60_000L).toInt()
            t.copy(targetMin = (t.targetMin + minutes).coerceAtLeast(done + 1))
        } else {
            val live = t.startedAt?.let { now - it } ?: 0L
            t.copy(accumulatedMs = (t.accumulatedMs + minutes * 60_000L).coerceAtLeast(-live))
        }
        if (n == t) return
        update { s -> s.copy(tracker = s.tracker.copy(timer = n)) }
        afterChange(n)
    }

    /** Exactly [minutes] left on the running timer. */
    fun timerSetLeft(minutes: Int) {
        val t = _store.value.tracker.timer ?: return
        val now = System.currentTimeMillis()
        val elapsedMs = t.elapsedMs(now)
        // keep the seconds: target becomes "time done so far + minutes", in whole minutes, by moving the clock
        val doneMin = (elapsedMs / 60_000L).toInt()
        val n = t.copy(targetMin = doneMin + minutes.coerceAtLeast(1), accumulatedMs = t.accumulatedMs - (elapsedMs - doneMin * 60_000L))
        update { s -> s.copy(tracker = s.tracker.copy(timer = n)) }
        afterChange(n)
    }

    /** Exactly [minutes] counted on the running timer. */
    fun timerSetDone(minutes: Int) {
        val t = _store.value.tracker.timer ?: return
        val now = System.currentTimeMillis()
        val live = t.startedAt?.let { now - it } ?: 0L
        val m = minutes.coerceAtLeast(0)
        val n = t.copy(accumulatedMs = m * 60_000L - live, targetMin = if (t.targetMin > 0) maxOf(t.targetMin, m + 1) else 0)
        update { s -> s.copy(tracker = s.tracker.copy(timer = n)) }
        afterChange(n)
    }

    /** Corrects today's logged minutes for a task (or free focus when [habitId] is null): ± [delta], or exactly [exact]. */
    fun logAdjust(habitId: String?, delta: Int = 0, exact: Int? = null) {
        val d = day(java.time.LocalDate.now().toString())
        val h = habit(habitId)
        var nd = d
        if (h == null) {
            val v = (exact ?: (d.focusMin + delta)).coerceAtLeast(0)
            nd = nd.copy(focusMin = v)
        } else {
            val have = d.taskMin[h.id] ?: 0
            val v = (exact ?: (have + delta)).coerceAtLeast(0)
            nd = nd.copy(taskMin = nd.taskMin + (h.id to v))
            if (h.countsFocus) nd = nd.copy(focusMin = (nd.focusMin + (v - have)).coerceAtLeast(0))
            if (h.minutes > 0 && v >= h.minutes) nd = nd.copy(marks = nd.marks + (h.id to app.sobran.data.Mark.DONE))
        }
        if (nd != d) saveDay(nd)
    }

    /** Sets the target before or while timing (presets). */
    fun timerSetTarget(minutes: Int) {
        val t = _store.value.tracker.timer ?: return
        val n = t.copy(targetMin = minutes.coerceAtLeast(0))
        update { s -> s.copy(tracker = s.tracker.copy(timer = n)) }
        afterChange(n)
    }

    /** Stops and saves: logs the session, adds the minutes, ticks the task once its time is reached. */
    fun timerStop(at: Long? = null): Int {
        val t = _store.value.tracker.timer ?: return 0
        val now = at ?: System.currentTimeMillis()
        var ms = t.elapsedMs(now)
        if (t.targetMin > 0) ms = ms.coerceAtMost(t.targetMin * 60_000L)
        val mins = ((ms + 30_000L) / 60_000L).toInt()
        update { s -> s.copy(tracker = s.tracker.copy(timer = null)) }
        TimerNotice.clear(ctx())
        TaskAlarm.cancel(ctx())
        if (mins <= 0) return 0
        val d = day(java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString())
        val h = habit(t.habitId)
        val end = now - (t.elapsedMs(now) - ms).coerceAtLeast(0)
        var nd = d.copy(sessions = d.sessions + app.sobran.data.Session(t.habitId, t.firstStart, end, mins))
        if (h == null) {
            nd = nd.copy(focusMin = nd.focusMin + mins)
        } else {
            val total = (d.taskMin[h.id] ?: 0) + mins
            nd = nd.copy(taskMin = nd.taskMin + (h.id to total))
            if (h.countsFocus) nd = nd.copy(focusMin = nd.focusMin + mins)
            if (h.minutes > 0 && total >= h.minutes) nd = nd.copy(marks = nd.marks + (h.id to app.sobran.data.Mark.DONE))
        }
        saveDay(nd)
        return mins
    }

    fun timerCancel() {
        update { s -> s.copy(tracker = s.tracker.copy(timer = null)) }
        TimerNotice.clear(ctx())
        TaskAlarm.cancel(ctx())
    }

    fun deleteSession(date: String, session: app.sobran.data.Session) {
        val d = day(date)
        saveDay(d.copy(sessions = d.sessions - session))
    }

    /** Keeps the live notification and the "time is up" reminder in step with the timer. */
    private fun afterChange(t: RunningTimer) {
        val name = timerName(t.habitId)
        if (t.running) {
            TimerNotice.show(ctx(), name, t)
            if (t.targetMin > 0) TaskAlarm.schedule(ctx(), name, t.remainingMs().coerceAtLeast(0)) else TaskAlarm.cancel(ctx())
        } else {
            TimerNotice.showPaused(ctx(), name, t)
            TaskAlarm.cancel(ctx())
        }
    }


    fun saveHabit(h0: Habit, at: Long? = null) = update { s ->
        val stamp = at ?: ms()
        val i = s.habits.indexOfFirst { it.id == h0.id }
        val old = s.habits.getOrNull(i)
        val personalUltra = app.sobran.BuildConfig.PERSONAL && app.sobran.BuildConfig.ULTRA
        val h = if (old == null) h0.copy(since = if (personalUltra) h0.since ?: Dates.today() else h0.since, upd = stamp)
        else if (!personalUltra) h0.copy(upd = stamp)
        else h0.copy(type = old.type, typeChanges = if (h0.typeChanges != old.typeChanges) h0.typeChanges else old.typeChanges, since = old.since, upd = stamp)
        s.copy(habits = if (i >= 0) s.habits.toMutableList().also { it[i] = h } else s.habits + h)
    }

    fun setHabitType(id: String, type: app.sobran.data.HabitType) = update { s ->
        val today = Dates.today()
        val personalUltra = app.sobran.BuildConfig.PERSONAL && app.sobran.BuildConfig.ULTRA
        s.copy(habits = s.habits.map { h ->
            if (h.id != id) h
            else if (!personalUltra) h.copy(type = type, upd = ms())
            else if (h.typeAt(java.time.LocalDate.now()) == type) h
            else h.copy(typeChanges = h.typeChanges.filterNot { it.effectiveFrom == today } +
                app.sobran.data.HabitTypeChange(today, type), upd = ms())
        })
    }

    fun saveTaskCategory(c0: app.sobran.data.TaskCategory, at: Long? = null) = update { s ->
        val stamp = at ?: ms()
        val i = s.taskCategories.indexOfFirst { it.id == c0.id }
        val old = s.taskCategories.getOrNull(i)
        val c = if (old == null) c0.copy(since = c0.since ?: Dates.today(), upd = stamp)
        else c0.copy(type = old.type, typeChanges = old.typeChanges, since = old.since, upd = stamp)
        s.copy(taskCategories = if (i >= 0) s.taskCategories.toMutableList().also { it[i] = c } else s.taskCategories + c)
    }

    fun setTaskCategoryType(id: String, type: app.sobran.data.HabitType) = update { s ->
        val today = Dates.today()
        val personalUltra = app.sobran.BuildConfig.PERSONAL && app.sobran.BuildConfig.ULTRA
        s.copy(taskCategories = s.taskCategories.map { category ->
            if (category.id != id) category
            else if (!personalUltra) category.copy(type = type, upd = ms())
            else if (category.typeAt(java.time.LocalDate.now()) == type) category
            else category.copy(typeChanges = category.typeChanges.filterNot { it.effectiveFrom == today } +
                app.sobran.data.HabitTypeChange(today, type), upd = ms())
        })
    }

    fun newTaskCategory(name: String, type: app.sobran.data.HabitType): app.sobran.data.TaskCategory {
        val c = app.sobran.data.TaskCategory(UUID.randomUUID().toString(), name.trim(), type, since = Dates.today())
        saveTaskCategory(c)
        return c
    }

    fun newHabit(categoryId: String? = null, cadence: app.sobran.data.TaskCadence = app.sobran.data.TaskCadence.RECURRING): Habit {
        val personalUltra = app.sobran.BuildConfig.PERSONAL && app.sobran.BuildConfig.ULTRA
        val type = categoryId?.let { id -> _store.value.taskCategories.firstOrNull { it.id == id }?.typeAt(java.time.LocalDate.now()) } ?: HabitType.CORE
        val h = Habit(id = "h_" + UUID.randomUUID().toString().take(8), name = L("Новая задача", "New task"),
            type = type, since = if (personalUltra) Dates.today() else null, categoryId = categoryId, cadence = cadence, lightOk = categoryId != null)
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

    fun saveMission(m0: Mission, at: Long? = null) = update { s ->
        val m = m0.copy(upd = at ?: ms())
        val i = s.missions.indexOfFirst { it.id == m.id }
        val list = if (i >= 0) s.missions.toMutableList().also { it[i] = m } else s.missions + m
        s.copy(missions = list.sortedBy { it.start })
    }

    fun newMission(): Mission {
        val start = java.time.LocalDate.now()
        val n = _store.value.missions.size + 1
        val m = Mission(id = UUID.randomUUID().toString(), name = L("Миссия $n", "Mission $n"), start = start.toString(), end = start.plusDays(7).toString())
        saveMission(m)
        return m
    }

    fun deleteMission(id: String) = update { s -> s.copy(missions = s.missions.filter { it.id != id }) }

    fun setSettings(x: Settings) = update { s -> s.copy(settings = x) }
    fun replaceAll(s: Store) = update { s }
}
