package app.sobran.data

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Serializable
enum class HabitType { ANCHOR, CORE }

/** A daily habit. Anchors decide whether the day counts; core tasks decide Green vs Blue. */
@Serializable
data class Habit(
    val id: String,
    val name: String,
    val type: HabitType = HabitType.CORE,
    /** "Rest" is allowed for this anchor (e.g. sports), within the rest-day cap. */
    val allowRest: Boolean = false,
    /** Also required on a light day. */
    val lightOk: Boolean = false,
    val archived: Boolean = false,
    /** Target time for the task timer, minutes (0 = no timer). */
    val minutes: Int = 0,
    /** Time spent on this task also counts as focus time. */
    val countsFocus: Boolean = false,
    /** When this was last edited, epoch ms (newest edit wins when the computer syncs). */
    val upd: Long = 0,
    val subtasks: List<Subtask>? = null,
)

@Serializable
enum class Mark(private val ruL: String, private val enL: String) {
    DONE("Сделано", "Done"), MISSED("Пропуск", "Missed"), REST("Отдых", "Rest"), SICK("Болезнь", "Sick");
    val ru: String get() = L(ruL, enL)
}

@Serializable
enum class DayType(private val ruL: String, private val enL: String) {
    NORMAL("Обычный", "Normal"), NEUTRAL("Нейтральный", "Neutral"), LIGHT("Лёгкий", "Light");
    val ru: String get() = L(ruL, enL)
}

@Serializable
enum class BreachMode(private val ruL: String, private val enL: String) {
    RED("День красный", "Day turns Red"), CAP_AT_BLUE("Не выше синего", "No better than Blue"), COUNT_ONLY("Только учитывать", "Only count it");
    val ru: String get() = L(ruL, enL)
}

@Serializable
data class Day(
    val date: String,
    val type: DayType = DayType.NORMAL,
    val importedColour: String? = null,
    val marks: Map<String, Mark> = emptyMap(),
    val focusMin: Int = 0,
    val businessMin: Int = 0,
    val phoneMin: Int = 0,
    val breach: Boolean = false,
    val note: String = "",
    /** Minutes spent on each task with the timer. */
    val taskMin: Map<String, Int> = emptyMap(),
    /** Every timer session of the day. */
    val sessions: List<Session> = emptyList(),
    /** Minutes added by ticking a task by hand (not timed), so unticking can take back exactly these. */
    val autoMin: Map<String, Int> = emptyMap(),
    /** When this was last edited, epoch ms (newest edit wins when the computer syncs). */
    val upd: Long = 0,
)

/** One stretch of work timed with the timer. [habitId] null = free focus time. Times are epoch millis. */
@Serializable
data class Session(
    val habitId: String? = null,
    val start: Long,
    val end: Long,
    val minutes: Int,
)

/** The timer that is running or paused. [startedAt] null = paused. */
@Serializable
data class RunningTimer(
    val habitId: String? = null,
    /** 0 = counts up with no target. */
    val targetMin: Int = 0,
    val startedAt: Long? = null,
    val accumulatedMs: Long = 0,
    val firstStart: Long = 0,
    /** Local date on which this timer was started. Timers never carry progress across dates. */
    val dayDate: String = "",
) {
    fun elapsedMs(now: Long = System.currentTimeMillis()): Long = accumulatedMs + (startedAt?.let { now - it } ?: 0L)
    fun remainingMs(now: Long = System.currentTimeMillis()): Long = targetMin * 60_000L - elapsedMs(now)
    val running: Boolean get() = startedAt != null
}

@Serializable
data class Objective(val id: String, val text: String, val done: Boolean = false, val doneDate: String? = null)

/** A mission (sprint). [end] is the first day after it. */
@Serializable
data class Mission(
    val id: String,
    val name: String,
    val motto: String = "",
    val start: String,
    val end: String,
    val objectives: List<Objective> = emptyList(),
    val notes: String = "",
    /** When this was last edited, epoch ms (newest edit wins when the computer syncs). */
    val upd: Long = 0,
)

@Serializable
data class TrackerSettings(
    val focusName: String = L("Фокус", "Focus"),
    val focusPlanMin: Int = 60,
    val priorPlans: Map<String, Int> = emptyMap(),
    /** 0 = no limit. */
    val phoneLimit: Int = 0,
    val breachMode: BreachMode = BreachMode.RED,
    val daysThreshold: Double = 5.0 / 7.0,
    val objectivesThreshold: Double = 0.7,
    val restCap: Int = 3,
    /** The rest cap counts from this day; earlier days keep their colours. null = always. */
    val restCapFrom: String? = null,
    val debtWindow: Int = 7,
    val streakGoal: Int = 30,
    val trackStart: String? = null,
    /** Optional "free from" counter, e.g. «Без сигарет». */
    val freeLabel: String = "",
    val freeSince: String? = null,
    /** The running or paused timer, if any. */
    val timer: RunningTimer? = null,
)

enum class Colour(private val ruL: String, private val enL: String) {
    GREEN("Зелёный", "Green"), GREEN_R("Зелёный (правило)", "Green (rule)"), BLUE("Синий", "Blue"), RED("Красный", "Red"),
    NEUTRAL("Нейтральный", "Neutral"), MISSING("Нет записи", "No entry"), OPEN("Не начат", "Not started"), PROGRESS("В процессе", "In progress");
    val ru: String get() = L(ruL, enL)
}

enum class MissionResult(private val ruL: String, private val enL: String) {
    SOON("Скоро", "Upcoming"), RUNNING("Идёт", "Running"), UNFINISHED("Не завершена", "Unfinished"),
    NO_GOALS("Нет целей", "No objectives"), WON("Победа", "Won"), LOST("Поражение", "Lost");
    val ru: String get() = L(ruL, enL)
}

data class DayResult(
    val date: LocalDate,
    val day: Day?,
    val left: Int?,
    val breaches: Int,
    val status: Colour,
    val final: Colour,
    val why: String,
    val planned: Int?,
)

data class MissionStats(
    val m: Mission, val first: LocalDate, val last: LocalDate, val days: Int,
    val green: Int, val blue: Int, val red: Int, val neutral: Int,
    val focusMin: Int, val done: Int, val total: Int, val result: MissionResult,
)

data class HabitRate(val habit: Habit, val last7: Double?, val prev7: Double?)

/** The day-scoring rules, generalised from the original spreadsheet. */
class Engine(val store: Store, val today: LocalDate = LocalDate.now()) {
    val t = store.tracker
    private val history = if (personalUltra) java.util.TreeMap(store.habitHistory) else null
    fun habitsOn(date: String): List<Habit> {
        val rules = history?.higherEntry(date)?.value ?: store.habits
        return rules.filter { !it.archived && (it.subtasks == null || personalUltra && it.due(date).isNotEmpty()) }
    }

    private fun anchorsOn(date: String) = habitsOn(date).filter { it.type == HabitType.ANCHOR }
    val habits = habitsOn(today.toString())
    val anchors = habits.filter { it.type == HabitType.ANCHOR }
    val core = habits.filter { it.type == HabitType.CORE }
    private val days = if (personalUltra) store.days.map { it.withCategoryMarks(habitsOn(it.date)) } else store.days
    private val byDate = days.associateBy { LocalDate.parse(it.date) }

    fun opened(d: Day?): Boolean {
        if (d == null) return false
        val required = anchorsOn(d.date)
        return d.type == DayType.NEUTRAL || required.any { d.marks[it.id] != null } ||
            (required.isEmpty() && d.marks.isNotEmpty()) ||
            required.any { h -> h.due(d.date).any { d.marks[it.id] == Mark.DONE } }
    }

    val latest: LocalDate? = days.filter { opened(it) }.maxOfOrNull { LocalDate.parse(it.date) }
    val start: LocalDate = t.trackStart?.let { Dates.parse(it) } ?: store.days.minOfOrNull { LocalDate.parse(it.date) } ?: today
    val lastDate: LocalDate = if (latest != null && latest.isAfter(today)) latest else today

    private val restCapStart: LocalDate? = Dates.parse(t.restCapFrom)
    private val raw = HashMap<LocalDate, Colour>()
    private val results = HashMap<LocalDate, DayResult>()

    fun day(d: LocalDate): Day? = byDate[d]

    private fun restCount(h: Habit, d: LocalDate): Int = (0..6).count { byDate[d.minusDays(it.toLong())]?.marks?.get(h.id) == Mark.REST }

    fun anchorMet(h: Habit, d: LocalDate, day: Day?): Boolean = when (day?.marks?.get(h.id)) {
        Mark.DONE, Mark.SICK -> true
        Mark.REST -> h.allowRest && (restCapStart?.let { d.isBefore(it) } == true || restCount(h, d) <= t.restCap)
        else -> false
    }

    fun left(day: Day?): Int? {
        if (!opened(day) || day == null || day.type == DayType.NEUTRAL) return null
        val core = habitsOn(day.date).filter { it.type == HabitType.CORE }
        val need = if (day.type == DayType.LIGHT) core.filter { it.lightOk } else core
        return need.count { day.marks[it.id] != Mark.DONE }
    }

    fun breaches(day: Day?): Int {
        if (day == null || !opened(day)) return 0
        var b = 0
        if (t.phoneLimit > 0 && day.phoneMin > t.phoneLimit) b++
        if (day.breach) b++
        return b
    }

    fun rawStatus(d: LocalDate): Colour = raw.getOrPut(d) {
        val day = byDate[d]
        if (personalUltra && day?.importedColour != null) {
            Colour.entries.firstOrNull { it.name == day.importedColour }?.let { return@getOrPut it }
        }
        val anchors = anchorsOn(d.toString())
        when {
            day != null && day.type == DayType.NEUTRAL -> Colour.NEUTRAL
            !opened(day) -> if (latest != null && d.isBefore(latest) && !d.isBefore(start)) Colour.MISSING else Colour.OPEN
            // Today, with an anchor not marked yet and none marked as missed: the day is still going.
            !d.isBefore(today) && day != null && anchors.any { day.marks[it.id] == null } &&
                anchors.none { day.marks[it.id] == Mark.MISSED } -> Colour.PROGRESS
            else -> {
                val l = left(day) ?: 0
                val b = breaches(day)
                if (anchors.all { anchorMet(it, d, day) }) {
                    if (l == 0) {
                        if (b > 0) when (t.breachMode) {
                            BreachMode.RED -> Colour.RED
                            BreachMode.CAP_AT_BLUE -> Colour.BLUE
                            BreachMode.COUNT_ONLY -> Colour.GREEN
                        } else Colour.GREEN
                    } else if (b > 0 && t.breachMode == BreachMode.RED) Colour.RED else Colour.BLUE
                } else Colour.RED
            }
        }
    }

    // A Green next day can upgrade a Blue day. At a rule boundary, check
    // eligibility with the earlier rules so changing anchors cannot undo it.
    private fun greenForBonus(next: LocalDate): Boolean {
        val prior = history?.get(next.toString()) ?: return rawStatus(next) == Colour.GREEN
        val week = (0L..6L).mapNotNull { byDate[next.minusDays(it)] }
        val before = store.copy(habits = prior, habitHistory = emptyMap(), days = week)
        return Engine(before, today).rawStatus(next) == Colour.GREEN
    }

    fun result(d: LocalDate): DayResult = results.getOrPut(d) {
        val day = byDate[d]
        val st = rawStatus(d)
        val l = left(day)
        val b = breaches(day)
        val fin = if ((!personalUltra || day?.importedColour == null) && st == Colour.BLUE && l == 1 && greenForBonus(d.plusDays(1)) &&
            !(b > 0 && t.breachMode == BreachMode.CAP_AT_BLUE)) Colour.GREEN_R else st
        DayResult(d, day, l, b, st, fin, why(d, day, st, fin, l ?: 0, b), planned(d, day))
    }

    private fun why(d: LocalDate, day: Day?, st: Colour, fin: Colour, l: Int, b: Int): String {
        if (personalUltra && day?.importedColour == "RED" && !day.breach && day.phoneMin == 0 &&
            anchorsOn(day.date).all { anchorMet(it, d, day) }) return L("Цвет из журнала", "Colour from imported journal")
        if (fin == Colour.GREEN_R) return L("Засчитан по правилу: не хватило одной задачи, следующий день зелёный", "Counted by the rule: one task short, next day Green")
        return when (st) {
            Colour.GREEN, Colour.OPEN -> ""
            Colour.PROGRESS -> L("Отметьте все якоря", "Mark all anchors") + (if (l > 0) L(" · задач осталось: $l", " · tasks left: $l") else "")
            Colour.NEUTRAL -> L("Нейтральный день", "Neutral day")
            Colour.MISSING -> L("Нет записи за этот день", "No entry for this day")
            else -> {
                val missed = anchorsOn(d.toString()).filter { !anchorMet(it, d, day) }
                val breach = buildList {
                    if (day != null && t.phoneLimit > 0 && day.phoneMin > t.phoneLimit) add(L("телефон ${day.phoneMin} > ${t.phoneLimit} мин", "phone ${day.phoneMin} > ${t.phoneLimit} min"))
                    if (day?.breach == true) add(L("отмечено вручную", "marked by hand"))
                }.joinToString("; ")
                when {
                    missed.isNotEmpty() -> L("Пропущен якорь: ", "Missed anchor: ") + missed.joinToString(", ") {
                        if (day?.marks?.get(it.id) == Mark.REST) it.name + L(" (лимит отдыха)", " (rest limit)") else it.name
                    }
                    b > 0 && st == Colour.RED -> L("Нарушение: $breach", "Breach: $breach")
                    b > 0 && st == Colour.BLUE && l == 0 -> L("Нарушение, не выше синего: $breach", "Breach, capped at Blue: $breach")
                    else -> L("Осталось задач: $l", "Tasks left: $l") + if (b > 0) L("; нарушение: $breach", "; breach: $breach") else ""
                }
            }
        }
    }

    fun planned(d: LocalDate, day: Day?): Int? {
        val l = latest ?: return null
        if (d.isAfter(l) || d.isBefore(start)) return null
        return if (day != null && day.type != DayType.NORMAL) 0 else if (personalUltra) t.planOn(d) else t.focusPlanMin
    }

    fun windowBalance(d: LocalDate): Int? {
        if (planned(d, byDate[d]) == null) return null
        var sum = 0
        for (k in 0 until t.debtWindow) {
            val x = d.minusDays(k.toLong())
            if (x.isBefore(start)) break
            sum += (byDate[x]?.focusMin ?: 0) - (planned(x, byDate[x]) ?: 0)
        }
        return sum
    }

    /** Non-Red days in a row up to the latest opened day (neutral days don't break it). */
    fun streak(): Int {
        var d = latest ?: return 0
        var n = 0
        while (!d.isBefore(start)) {
            when (result(d).final) {
                Colour.GREEN, Colour.GREEN_R, Colour.BLUE -> n++
                Colour.NEUTRAL, Colour.PROGRESS -> {}
                else -> return n
            }
            d = d.minusDays(1)
        }
        return n
    }

    fun bestStreak(): Int {
        val l = latest ?: return 0
        var best = 0; var cur = 0
        var d = start
        while (!d.isAfter(l)) {
            when (result(d).final) {
                Colour.GREEN, Colour.GREEN_R, Colour.BLUE -> { cur++; if (cur > best) best = cur }
                Colour.NEUTRAL, Colour.PROGRESS -> {}
                else -> cur = 0
            }
            d = d.plusDays(1)
        }
        return best
    }

    fun dates(): List<LocalDate> {
        val out = mutableListOf<LocalDate>()
        var d = start
        while (!d.isAfter(lastDate)) { out += d; d = d.plusDays(1) }
        return out
    }

    fun missionFor(d: LocalDate): Mission? = store.missions.lastOrNull {
        !d.isBefore(LocalDate.parse(it.start)) && d.isBefore(LocalDate.parse(it.end))
    }

    fun missionStats(m: Mission): MissionStats {
        val first = LocalDate.parse(m.start)
        val end = LocalDate.parse(m.end)
        val days = ChronoUnit.DAYS.between(first, end).toInt()
        var g = 0; var b = 0; var r = 0; var n = 0; var mins = 0
        var d = first
        while (d.isBefore(end)) {
            when (result(d).final) {
                Colour.GREEN, Colour.GREEN_R -> g++
                Colour.BLUE -> b++
                Colour.RED -> r++
                Colour.NEUTRAL -> n++
                else -> {}
            }
            mins += byDate[d]?.focusMin ?: 0
            d = d.plusDays(1)
        }
        val done = m.objectives.count { it.done }
        val total = m.objectives.size
        val l = latest
        val res = when {
            today.isBefore(first) -> MissionResult.SOON
            l == null || l.isBefore(end.minusDays(1)) -> if (today.isBefore(end)) MissionResult.RUNNING else MissionResult.UNFINISHED
            total == 0 -> MissionResult.NO_GOALS
            (g + b).toDouble() / maxOf(1, days - n) >= t.daysThreshold - 1e-9 &&
                done.toDouble() / total >= t.objectivesThreshold - 1e-9 -> MissionResult.WON
            else -> MissionResult.LOST
        }
        return MissionStats(m, first, end.minusDays(1), days, g, b, r, n, mins, done, total, res)
    }

    fun habitRates(): List<HabitRate> {
        val l = latest ?: return emptyList()
        fun window(lo: LocalDate, hi: LocalDate) = days.filter {
            val d = LocalDate.parse(it.date); d.isAfter(lo) && !d.isAfter(hi) && opened(it) && it.type != DayType.NEUTRAL
        }
        val w1 = window(l.minusDays(7), l)
        val w2 = window(l.minusDays(14), l.minusDays(7))
        fun rate(w: List<Day>, h: Habit): Double? {
            val due = w.filter { day -> habitsOn(day.date).any { it.id == h.id } }
            return if (due.isEmpty()) null else due.count { it.marks[h.id] == Mark.DONE }.toDouble() / due.size
        }
        return habits.map { HabitRate(it, rate(w1, it), rate(w2, it)) }
    }

    fun overall(): Map<String, Int> {
        val l = latest ?: return emptyMap()
        var g = 0; var b = 0; var r = 0; var n = 0
        var d = start
        while (!d.isAfter(l)) {
            when (result(d).final) {
                Colour.GREEN, Colour.GREEN_R -> g++
                Colour.BLUE -> b++
                Colour.RED -> r++
                Colour.NEUTRAL -> n++
                else -> {}
            }
            d = d.plusDays(1)
        }
        return linkedMapOf(L("Дней в дневнике", "Days in journal") to g + b + r + n, L("Зелёных", "Green") to g, L("Синих", "Blue") to b, L("Красных", "Red") to r, L("Нейтральных", "Neutral") to n)
    }
}
