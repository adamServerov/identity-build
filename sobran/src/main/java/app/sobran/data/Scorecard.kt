package app.sobran.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.max

/** The Scorecard sheet: which habits are holding. Last 7 days up to the latest logged day, the 7 before, and all days. */
data class HabitLine(val habit: Habit, val last7: Double?, val prev7: Double?, val all: Double?) {
    /** 80% and more holds, 50–79% slips, less is not happening. */
    val level: Int? get() = last7?.let { if (it >= .8) 2 else if (it >= .5) 1 else 0 }
    val trend: Int get() = if (last7 == null || prev7 == null) 0 else if (last7 - prev7 > 1e-9) 1 else if (prev7 - last7 > 1e-9) -1 else 0
}

data class Scorecard(
    val last: LocalDate, val counted: Int, val lines: List<HabitLine>, val sinceRed: Int?, val reds: Int,
    /** The missed anchor behind most red days. */
    val costliest: Pair<Habit, Int>?,
    val rest: List<Pair<Habit, Int>>, val blueUnderFloor: Int,
) {
    val weakest: HabitLine? get() = lines.filter { it.last7 != null }.minByOrNull { it.last7!! }
}

fun Engine.scorecard(): Scorecard? {
    val last = latest ?: return null
    fun LocalDate.colour() = result(this).final
    val scored = dates().filter { !it.isAfter(last) && it.colour() !in listOf(Colour.OPEN, Colour.MISSING, Colour.NEUTRAL) }
    if (scored.isEmpty()) return null
    val w1 = scored.filter { it.isAfter(last.minusDays(7)) }
    val w2 = scored.filter { it.isAfter(last.minusDays(14)) && !it.isAfter(last.minusDays(7)) }
    fun rate(ds: List<LocalDate>, h: Habit): Double? {
        val due = ds.filter { d -> habitsOn(d.toString()).any { it.id == h.id } }
        return if (due.isEmpty()) null else due.count { day(it)?.marks?.get(h.id) == Mark.DONE }.toDouble() / due.size
    }
    val now = habitsOn(last.toString())
    val reds = scored.filter { it.colour() == Colour.RED }
    val missed = reds.flatMap { d -> habitsOn(d.toString()).filter { it.type == HabitType.ANCHOR && !anchorMet(it, d, day(d)) } }.groupingBy { it.id }.eachCount()
    return Scorecard(
        last, w1.size, now.map { HabitLine(it, rate(w1, it), rate(w2, it), rate(scored, it)) },
        reds.lastOrNull()?.let { ChronoUnit.DAYS.between(it, last).toInt() }, reds.size,
        missed.maxByOrNull { it.value }?.let { (id, n) -> store.habits.firstOrNull { it.id == id }?.let { it to n } },
        now.filter { it.allowRest }.map { h -> h to w1.count { day(it)?.marks?.get(h.id) == Mark.REST } },
        scored.count { it.colour() == Colour.BLUE && (day(it)?.focusMin ?: 0) < 20 },
    )
}

/** What a mission still needs to be won. [open] counts today and the days ahead that are not decided yet. */
data class Outlook(val needDays: Int, val needGoals: Int, val open: Int, val total: Int) {
    val lost get() = needDays > open
    val won get() = total > 0 && needDays == 0 && needGoals == 0
    val tight get() = !lost && needDays == open && needDays > 0
}

fun Engine.outlook(m: Mission): Outlook? {
    val st = missionStats(m)
    if (st.result != MissionResult.RUNNING && st.result != MissionResult.SOON) return null
    var open = 0
    var d = st.first
    while (!d.isAfter(st.last)) {
        if (!d.isBefore(today) && result(d).final in listOf(Colour.OPEN, Colour.PROGRESS)) open++
        d = d.plusDays(1)
    }
    val needDays = ceil(t.daysThreshold * max(1, st.days - st.neutral) - 1e-9).toInt() - st.green - st.blue
    val needGoals = ceil(t.objectivesThreshold * st.total - 1e-9).toInt() - st.done
    return Outlook(max(0, needDays), max(0, needGoals), open, st.total)
}

fun Outlook.describe(): String {
    val days = L("ещё $needDays дн. без красного (осталось $open)", "$needDays more non-red ${if (needDays == 1) "day" else "days"} ($open left)")
    val goals = L("ещё целей: $needGoals", "$needGoals more ${if (needGoals == 1) "objective" else "objectives"}")
    return when {
        lost -> L("Победа уже недоступна: нужно $needDays дн. без красного, осталось $open. Дни всё равно идут в серию.", "Winning is out of reach: $needDays non-red days needed, $open left. The days still count for the streak.")
        total == 0 -> L("Задайте цели: без них операцию нельзя выиграть.", "Set the objectives: without them the operation cannot be won.")
        won -> L("Оба условия победы уже выполнены. Держите темп.", "Both win conditions are already met. Hold the line.")
        else -> L("До победы: ", "To win: ") + listOfNotNull(days.takeIf { needDays > 0 }, goals.takeIf { needGoals > 0 }).joinToString(L(" и ", " and ")) + "." +
            if (tight) L(" Ни одного красного дня в запасе.", " No red day can be spared.") else ""
    }
}

/** After-action review of a finished mission, by the OODA loop, with the facts already filled in. */
fun Engine.reviewText(m: Mission): String {
    val st = missionStats(m)
    val end = Engine(store.copy(days = store.days.filter { it.date < m.end }), minOf(today, st.last))
    val weak = end.scorecard()?.weakest
    val red = generateSequence(st.first) { it.plusDays(1) }.takeWhile { !it.isAfter(st.last) }.filter { result(it).final == Colour.RED }.joinToString(", ") { "[[$it]]" }
    return buildString {
        appendLine(L("НАБЛЮДЕНИЕ: что произошло", "OBSERVE: what happened"))
        appendLine(L("${st.result.ru}. Цели ${st.done}/${st.total}, дней без красного ${st.green + st.blue}/${st.days - st.neutral}, работы ${st.focusMin / 60} ч ${st.focusMin % 60} мин.",
            "${st.result.ru}. Objectives ${st.done}/${st.total}, non-red days ${st.green + st.blue}/${st.days - st.neutral}, work ${st.focusMin / 60}h ${st.focusMin % 60}m."))
        if (red.isNotEmpty()) appendLine(L("Красные дни: ", "Red days: ") + red)
        m.objectives.filter { !it.done && it.text.isNotBlank() }.forEach { appendLine(L("Не сделано: ", "Not done: ") + it.text) }
        appendLine()
        appendLine(L("ОРИЕНТАЦИЯ: почему", "ORIENT: why"))
        if (weak != null) appendLine(L("Самая слабая привычка к концу: ", "Weakest habit at the end: ") + weak.habit.name)
        appendLine("- ")
        appendLine()
        appendLine(L("РЕШЕНИЕ: что меняется в следующей операции", "DECIDE: what changes in the next operation"))
        appendLine("- ")
        appendLine()
        appendLine(L("ДЕЙСТВИЕ: первый шаг и дата", "ACT: the first step and its date"))
        append("- ")
    }
}
