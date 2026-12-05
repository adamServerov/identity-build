package com.identity.build.logic

import com.identity.build.data.AppData
import com.identity.build.data.BreachMode
import com.identity.build.data.DayEntry
import com.identity.build.data.DayType
import com.identity.build.data.Operation
import com.identity.build.data.Sports
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class Colour(val label: String) {
    GREEN("Green"),
    GREEN_RULE1("Green (rule 1)"),
    BLUE("Blue"),
    RED("Red"),
    NEUTRAL("Neutral"),
    NOT_LOGGED("Not logged"),
    OPEN("Open"),
}

data class DayResult(
    val date: LocalDate,
    val entry: DayEntry?,
    val tasksLeft: Int?,
    val breaches: Int,
    val sportsMet: Boolean,
    val status: Colour,
    val final: Colour,
    val why: String,
    val plannedMin: Int?,
    val streak: Int?,
)

data class OpStats(
    val op: Operation,
    val first: LocalDate,
    val last: LocalDate,
    val plannedDays: Int,
    val green: Int,
    val blue: Int,
    val red: Int,
    val neutral: Int,
    val codingHours: Double,
    val done: Int,
    val total: Int,
    val result: String,
)

data class TaskRate(val name: String, val last7: Double?, val prev7: Double?, val all: Double?)

/** Re-implements the spreadsheet's Day log, Battle plans and Scorecard formulas. */
class Engine(val data: AppData, val today: LocalDate = LocalDate.now()) {
    val s = data.settings
    private val byDate: Map<LocalDate, DayEntry> = data.days.associateBy { LocalDate.parse(it.date) }
    val start: LocalDate = LocalDate.parse(s.trackStart)
    private val restCapFrom: LocalDate = LocalDate.parse(s.restCapFrom)

    /** Latest day that was opened (woke entered) or marked Neutral. */
    val latest: LocalDate? = data.days
        .filter { it.woke != null || it.dayType == DayType.NEUTRAL }
        .maxOfOrNull { LocalDate.parse(it.date) }

    val lastDate: LocalDate = if (latest != null && latest.isAfter(today)) latest else today

    private val rawCache = HashMap<LocalDate, Colour>()
    private val resultCache = HashMap<LocalDate, DayResult>()
    private val streaks: Map<LocalDate, Int?> = computeStreaks()

    fun entry(d: LocalDate): DayEntry? = byDate[d]

    fun tasksLeft(e: DayEntry?): Int? {
        if (e == null || e.woke == null || e.dayType == DayType.NEUTRAL) return null
        return if (e.dayType == DayType.NON_PC) {
            3 - listOf(e.germanRead, e.germanWords, e.englishRead).count { it }
        } else {
            6 - listOf(e.codeCore, e.leetCode, e.project, e.germanRead, e.germanWords, e.englishRead).count { it }
        }
    }

    fun breaches(e: DayEntry?): Int {
        if (e == null || e.woke == null) return 0
        var b = 0
        if (e.socialMin > s.socialLimit) b++
        if (e.phoneMin > s.phoneLimit) b++
        if (e.manualBreach) b++
        return b
    }

    /** Rest entries in the 7 days ending on [d]. */
    fun restCount(d: LocalDate): Int = (0..6).count { byDate[d.minusDays(it.toLong())]?.sports == Sports.REST }

    fun sportsMet(d: LocalDate, e: DayEntry?): Boolean = when (e?.sports) {
        Sports.Y, Sports.SICK -> true
        Sports.REST -> d.isBefore(restCapFrom) || restCount(d) <= s.restCap
        else -> false
    }

    fun rawStatus(d: LocalDate): Colour = rawCache.getOrPut(d) { computeRaw(d) }

    private fun computeRaw(d: LocalDate): Colour {
        val e = byDate[d]
        if (e != null && e.dayType == DayType.NEUTRAL) return Colour.NEUTRAL
        if (e == null || e.woke == null) {
            return if (latest != null && d.isBefore(latest)) Colour.NOT_LOGGED else Colour.OPEN
        }
        val left = tasksLeft(e) ?: 0
        val b = breaches(e)
        return if (e.woke == true && sportsMet(d, e)) {
            if (left == 0) {
                if (b > 0) {
                    when (s.breachMode) {
                        BreachMode.RED -> Colour.RED
                        BreachMode.CAP_AT_BLUE -> Colour.BLUE
                        BreachMode.COUNT_ONLY -> Colour.GREEN
                    }
                } else {
                    Colour.GREEN
                }
            } else if (b > 0 && s.breachMode == BreachMode.RED) {
                Colour.RED
            } else {
                Colour.BLUE
            }
        } else {
            Colour.RED
        }
    }

    fun result(d: LocalDate): DayResult = resultCache.getOrPut(d) {
        val e = byDate[d]
        val st = rawStatus(d)
        val left = tasksLeft(e)
        val b = breaches(e)
        val fin = if (st == Colour.BLUE && left == 1 && rawStatus(d.plusDays(1)) == Colour.GREEN &&
            !(b > 0 && s.breachMode == BreachMode.CAP_AT_BLUE)
        ) Colour.GREEN_RULE1 else st
        DayResult(d, e, left, b, sportsMet(d, e), st, fin, why(d, e, st, fin, left ?: 0, b), planned(d, e), streaks[d])
    }

    private fun breachDetail(e: DayEntry): String {
        val parts = mutableListOf<String>()
        if (e.socialMin > s.socialLimit) parts += "social ${e.socialMin} > ${s.socialLimit} min"
        if (e.phoneMin > s.phoneLimit) parts += "phone ${e.phoneMin} > ${s.phoneLimit} min"
        if (e.manualBreach) parts += "entered by hand"
        return parts.joinToString("; ")
    }

    private fun why(d: LocalDate, e: DayEntry?, st: Colour, fin: Colour, left: Int, b: Int): String {
        if (fin == Colour.GREEN_RULE1) return "Upgraded by rule 1: one core task left, next day Green"
        return when (st) {
            Colour.GREEN, Colour.OPEN -> ""
            Colour.NEUTRAL -> "Neutral day"
            Colour.NOT_LOGGED -> "No entry for this day"
            else -> {
                val entry = e ?: return ""
                val sportsOk = sportsMet(d, entry)
                if (entry.woke != true || !sportsOk) {
                    val parts = mutableListOf<String>()
                    if (entry.woke != true) parts += "wake at 5"
                    if (!sportsOk) parts += if (entry.sports == Sports.REST) "sports (over the rest-day cap)" else "sports"
                    "Missed anchor: " + parts.joinToString(" and ")
                } else if (b > 0 && st == Colour.RED) {
                    "Rule breach: " + breachDetail(entry)
                } else if (b > 0 && st == Colour.BLUE && left == 0) {
                    "Rule breach, capped at Blue: " + breachDetail(entry)
                } else {
                    "Core tasks left: $left" + if (b > 0) "; also a rule breach: " + breachDetail(entry) else ""
                }
            }
        }
    }

    /** Planned coding minutes; only for days up to the latest logged day. */
    fun planned(d: LocalDate, e: DayEntry?): Int? {
        val l = latest ?: return null
        if (d.isAfter(l) || d.isBefore(start)) return null
        return if (e != null && (e.dayType == DayType.NEUTRAL || e.dayType == DayType.NON_PC)) 0 else s.codingPlanMin
    }

    private fun computeStreaks(): Map<LocalDate, Int?> {
        val map = HashMap<LocalDate, Int?>()
        var prev: Int? = null
        var d = start
        while (!d.isAfter(lastDate)) {
            val e = byDate[d]
            val v: Int? = when {
                e != null && e.dayType == DayType.NEUTRAL -> prev ?: 0
                e?.woke == true -> (prev ?: 0) + 1
                e?.woke == false -> 0
                else -> null
            }
            map[d] = v
            prev = v
            d = d.plusDays(1)
        }
        return map
    }

    fun currentStreak(): Int = latest?.let { streaks[it] } ?: 0
    fun longestStreak(): Int = streaks.values.filterNotNull().maxOrNull() ?: 0

    fun dates(): List<LocalDate> {
        val out = mutableListOf<LocalDate>()
        var d = start
        while (!d.isAfter(lastDate)) { out += d; d = d.plusDays(1) }
        return out
    }

    /** Coding balance over the debt window ending on [d] (rule 2). */
    fun windowBalance(d: LocalDate): Int? {
        if (planned(d, byDate[d]) == null) return null
        var sum = 0
        for (k in 0 until s.debtWindow) {
            val x = d.minusDays(k.toLong())
            if (x.isBefore(start)) break
            sum += (byDate[x]?.codingMin ?: 0) - (planned(x, byDate[x]) ?: 0)
        }
        return sum
    }

    fun allTimeBalance(): Int {
        val l = latest ?: return 0
        var sum = 0
        var d = start
        while (!d.isAfter(l)) {
            sum += (byDate[d]?.codingMin ?: 0) - (planned(d, byDate[d]) ?: 0)
            d = d.plusDays(1)
        }
        return sum
    }

    fun codingHours(): Double = data.days.sumOf { it.codingMin } / 60.0

    fun plannedHours(): Double {
        val l = latest ?: return 0.0
        var sum = 0
        var d = start
        while (!d.isAfter(l)) { sum += planned(d, byDate[d]) ?: 0; d = d.plusDays(1) }
        return sum / 60.0
    }

    fun operationFor(d: LocalDate): Operation? = data.operations.lastOrNull {
        !d.isBefore(LocalDate.parse(it.start)) && d.isBefore(LocalDate.parse(it.end))
    }

    fun opStats(op: Operation): OpStats {
        val first = LocalDate.parse(op.start)
        val end = LocalDate.parse(op.end)
        val plannedDays = ChronoUnit.DAYS.between(first, end).toInt()
        var g = 0; var b = 0; var r = 0; var n = 0; var mins = 0
        var d = first
        while (d.isBefore(end)) {
            when (result(d).final) {
                Colour.GREEN, Colour.GREEN_RULE1 -> g++
                Colour.BLUE -> b++
                Colour.RED -> r++
                Colour.NEUTRAL -> n++
                else -> {}
            }
            mins += byDate[d]?.codingMin ?: 0
            d = d.plusDays(1)
        }
        val done: Int
        val total: Int
        if (op.objectives.isNotEmpty()) {
            done = op.objectives.count { it.done }
            total = op.objectives.size
        } else {
            done = op.doneOverride ?: 0
            total = op.totalOverride ?: 0
        }
        val l = latest
        val result = when {
            l == null || l.isBefore(first) -> "Not started"
            l.isBefore(end.minusDays(1)) -> "In progress"
            total == 0 -> "Add objectives"
            else -> {
                val share = (g + b).toDouble() / maxOf(1, plannedDays - n)
                val objShare = done.toDouble() / total
                if (share >= s.daysThreshold - 1e-9 && objShare >= s.objectivesThreshold - 1e-9) "Won" else "Lost"
            }
        }
        return OpStats(op, first, end.minusDays(1), plannedDays, g, b, r, n, mins / 60.0, done, total, result)
    }

    // ----- Scorecard -----
    private fun countedDays(lo: LocalDate, hi: LocalDate): List<DayEntry> =
        data.days.filter {
            val d = LocalDate.parse(it.date)
            d.isAfter(lo) && !d.isAfter(hi) && it.woke != null && it.dayType != DayType.NEUTRAL
        }

    fun taskRates(): List<TaskRate> {
        val l = latest ?: return emptyList()
        val w1 = countedDays(l.minusDays(7), l)
        val w2 = countedDays(l.minusDays(14), l.minusDays(7))
        val all = countedDays(start.minusDays(1), l)
        val tasks: List<Pair<String, (DayEntry) -> Boolean>> = listOf(
            "Woke 5:00–5:35" to { e -> e.woke == true },
            "Sports done (not Rest)" to { e -> e.sports == Sports.Y },
            "Code core 30m" to { e -> e.codeCore },
            "LeetCode 30m" to { e -> e.leetCode },
            "Project 1h" to { e -> e.project },
            "German read 20m" to { e -> e.germanRead },
            "German words 10m" to { e -> e.germanWords },
            "English read 15m" to { e -> e.englishRead },
            "Rest instead of sports" to { e -> e.sports == Sports.REST },
        )
        fun rate(list: List<DayEntry>, f: (DayEntry) -> Boolean): Double? =
            if (list.isEmpty()) null else list.count(f).toDouble() / list.size
        return tasks.map { (name, f) -> TaskRate(name, rate(w1, f), rate(w2, f), rate(all, f)) }
    }

    fun weakestTask(): TaskRate? = taskRates().drop(2).take(6).filter { it.last7 != null }.minByOrNull { it.last7!! }

    fun overall(): Map<String, Int> {
        var g = 0; var b = 0; var r = 0; var n = 0; var nl = 0; var breaches = 0
        val l = latest ?: return emptyMap()
        var d = start
        while (!d.isAfter(l)) {
            val res = result(d)
            when (res.final) {
                Colour.GREEN, Colour.GREEN_RULE1 -> g++
                Colour.BLUE -> b++
                Colour.RED -> r++
                Colour.NEUTRAL -> n++
                Colour.NOT_LOGGED -> nl++
                else -> {}
            }
            breaches += res.breaches
            d = d.plusDays(1)
        }
        return linkedMapOf(
            "Days logged" to g + b + r + n, "Green" to g, "Blue" to b, "Red" to r, "Neutral" to n,
            "Not logged" to nl, "Rule breaches" to breaches,
        )
    }

    companion object {
        fun expiryState(expires: String?, warnDays: Int, today: LocalDate = LocalDate.now()): String {
            if (expires.isNullOrBlank()) return ""
            val d = try { LocalDate.parse(expires) } catch (e: Exception) { return "" }
            return when {
                d.isBefore(today) -> "Expired"
                !d.isAfter(today.plusDays(warnDays.toLong())) -> "Soon"
                else -> "OK"
            }
        }
    }
}
