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
)

@Serializable
enum class Mark(val ru: String) { DONE("Сделано"), MISSED("Пропуск"), REST("Отдых"), SICK("Болезнь") }

@Serializable
enum class DayType(val ru: String) { NORMAL("Обычный"), NEUTRAL("Нейтральный"), LIGHT("Лёгкий") }

@Serializable
enum class BreachMode(val ru: String) { RED("День красный"), CAP_AT_BLUE("Не выше синего"), COUNT_ONLY("Только учитывать") }

@Serializable
data class Day(
    val date: String,
    val type: DayType = DayType.NORMAL,
    val marks: Map<String, Mark> = emptyMap(),
    val focusMin: Int = 0,
    val phoneMin: Int = 0,
    val breach: Boolean = false,
    val note: String = "",
)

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
)

@Serializable
data class TrackerSettings(
    val focusName: String = "Фокус",
    val focusPlanMin: Int = 60,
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
    /** A running focus timer: start time in epoch millis. */
    val timerStart: Long? = null,
)

enum class Colour(val ru: String) {
    GREEN("Зелёный"), GREEN_R("Зелёный (правило)"), BLUE("Синий"), RED("Красный"),
    NEUTRAL("Нейтральный"), MISSING("Нет записи"), OPEN("Не начат"), PROGRESS("В процессе"),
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
    val focusMin: Int, val done: Int, val total: Int, val result: String,
)

data class HabitRate(val habit: Habit, val last7: Double?, val prev7: Double?)

/** The day-scoring rules, generalised from the original spreadsheet. */
class Engine(val store: Store, val today: LocalDate = LocalDate.now()) {
    val t = store.tracker
    val habits = store.habits.filter { !it.archived }
    val anchors = habits.filter { it.type == HabitType.ANCHOR }
    val core = habits.filter { it.type == HabitType.CORE }
    private val byDate: Map<LocalDate, Day> = store.days.associateBy { LocalDate.parse(it.date) }

    fun opened(d: Day?): Boolean = d != null && (d.type == DayType.NEUTRAL || anchors.any { d.marks[it.id] != null } ||
        (anchors.isEmpty() && d.marks.isNotEmpty()))

    val latest: LocalDate? = store.days.filter { opened(it) }.maxOfOrNull { LocalDate.parse(it.date) }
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

    fun result(d: LocalDate): DayResult = results.getOrPut(d) {
        val day = byDate[d]
        val st = rawStatus(d)
        val l = left(day)
        val b = breaches(day)
        val fin = if (st == Colour.BLUE && l == 1 && rawStatus(d.plusDays(1)) == Colour.GREEN &&
            !(b > 0 && t.breachMode == BreachMode.CAP_AT_BLUE)) Colour.GREEN_R else st
        DayResult(d, day, l, b, st, fin, why(d, day, st, fin, l ?: 0, b), planned(d, day))
    }

    private fun why(d: LocalDate, day: Day?, st: Colour, fin: Colour, l: Int, b: Int): String {
        if (fin == Colour.GREEN_R) return "Засчитан по правилу: не хватило одной задачи, следующий день зелёный"
        return when (st) {
            Colour.GREEN, Colour.OPEN -> ""
            Colour.PROGRESS -> "Отметьте все якоря" + (if (l > 0) " · задач осталось: $l" else "")
            Colour.NEUTRAL -> "Нейтральный день"
            Colour.MISSING -> "Нет записи за этот день"
            else -> {
                val missed = anchors.filter { !anchorMet(it, d, day) }
                val breach = buildList {
                    if (day != null && t.phoneLimit > 0 && day.phoneMin > t.phoneLimit) add("телефон ${day.phoneMin} > ${t.phoneLimit} мин")
                    if (day?.breach == true) add("отмечено вручную")
                }.joinToString("; ")
                when {
                    missed.isNotEmpty() -> "Пропущен якорь: " + missed.joinToString(", ") {
                        if (day?.marks?.get(it.id) == Mark.REST) it.name + " (лимит отдыха)" else it.name
                    }
                    b > 0 && st == Colour.RED -> "Нарушение: $breach"
                    b > 0 && st == Colour.BLUE && l == 0 -> "Нарушение, не выше синего: $breach"
                    else -> "Осталось задач: $l" + if (b > 0) "; нарушение: $breach" else ""
                }
            }
        }
    }

    fun planned(d: LocalDate, day: Day?): Int? {
        val l = latest ?: return null
        if (d.isAfter(l) || d.isBefore(start)) return null
        return if (day != null && day.type != DayType.NORMAL) 0 else t.focusPlanMin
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
            today.isBefore(first) -> "Скоро"
            l == null || l.isBefore(end.minusDays(1)) -> if (today.isBefore(end)) "Идёт" else "Не завершена"
            total == 0 -> "Нет целей"
            (g + b).toDouble() / maxOf(1, days - n) >= t.daysThreshold - 1e-9 &&
                done.toDouble() / total >= t.objectivesThreshold - 1e-9 -> "Победа"
            else -> "Поражение"
        }
        return MissionStats(m, first, end.minusDays(1), days, g, b, r, n, mins, done, total, res)
    }

    fun habitRates(): List<HabitRate> {
        val l = latest ?: return emptyList()
        fun window(lo: LocalDate, hi: LocalDate) = store.days.filter {
            val d = LocalDate.parse(it.date); d.isAfter(lo) && !d.isAfter(hi) && opened(it) && it.type != DayType.NEUTRAL
        }
        val w1 = window(l.minusDays(7), l)
        val w2 = window(l.minusDays(14), l.minusDays(7))
        fun rate(w: List<Day>, h: Habit): Double? = if (w.isEmpty()) null else w.count { it.marks[h.id] == Mark.DONE }.toDouble() / w.size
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
        return linkedMapOf("Дней в дневнике" to g + b + r + n, "Зелёных" to g, "Синих" to b, "Красных" to r, "Нейтральных" to n)
    }
}
