package app.sobran.data

import app.sobran.BuildConfig
import kotlinx.serialization.Serializable

val personalUltra get() = BuildConfig.FLAVOR == "personalUltra"

@Serializable
data class Subtask(
    val id: String,
    val name: String,
    /** null repeats daily, otherwise due only on this ISO date. */
    val date: String? = null,
)

// Each boundary holds the rules immediately BEFORE the first edit on that date.
fun Store.withHabits(next: List<Habit>, date: String): Store {
    if (!personalUltra || date in habitHistory || next == habits) return copy(habits = next)
    return copy(habits = next, habitHistory = habitHistory + (date to habits))
}

fun Habit.due(date: String) = subtasks.orEmpty().filter { it.date == null || it.date == date }

fun Day.withCategoryMarks(active: List<Habit>): Day {
    val categories = active.filter { it.subtasks != null }
    if (categories.isEmpty()) return this
    val updated = marks.toMutableMap()
    for (category in categories) {
        val due = category.due(date)
        if (due.isNotEmpty() && due.all { marks[it.id] == Mark.DONE }) updated[category.id] = Mark.DONE
        else updated.remove(category.id)
    }
    return copy(marks = updated)
}

/** The journal rows shipped with revision 2 that differ from the spreadsheet; only untouched copies are corrected. */
private fun Day.isOldRow(): Boolean = when (date) {
    "2026-11-09" -> phoneMin == 40 && focusMin == 120
    "2026-12-06", "2026-12-15" -> importedColour != null
    "2026-12-23" -> marks == mapOf("h_wake" to Mark.DONE) && focusMin == 0
    else -> false
} && upd == 0L && note.isEmpty() && sessions.isEmpty()

// Import once, replacing only unchanged starter rows. A later deletion must stay deleted.
fun Store.withJournal(original: Store, journal: Store): Store {
    if (!personalUltra || journalRevision >= 3) return this
    val starter = original.days.associateBy { it.date }
    val merged = days.associateBy { it.date }.toMutableMap()
    val known = if (journalRevision >= 2) "2026-12-23" else "2026-12-16" // what the last import already covered
    for (row in journal.days) {
        val existing = merged[row.date]
        if (!journalImported && existing == starter[row.date]) merged[row.date] = row
        if (journalImported && row.date > known && existing == null) merged[row.date] = row
        if (journalImported && journalRevision >= 2 && existing?.isOldRow() == true) merged[row.date] = row
        if (journalImported && row.date == "2026-12-16" &&
            existing == Day(row.date, importedColour="RED", focusMin=60,
                marks=listOf("h_wake","h_sport","h_core","h_leet").associateWith { Mark.DONE })) merged[row.date]=row
    }
    // Operation Dust closed on 26.12, a day before its planned end; Operation Switch followed
    val closed = missions.map { m ->
        val now = journal.missions.firstOrNull { it.id == m.id }
        if (m.id == "dust-20261221" && m.upd == 0L && m.end == "2026-12-28" && now != null) m.copy(end = now.end) else m
    }
    val fresh = if (journalRevision >= 2) setOf("switch-20261227") else setOf("dust-20261221", "switch-20261227")
    val extra = journal.missions.filter { m ->
        (!journalImported || m.id in fresh) && closed.none { it.id == m.id || it.start < m.end && m.start < it.end }
    }
    return copy(days = merged.values.sortedBy { it.date }, missions = (closed + extra).sortedBy { it.start }, journalImported = true, journalRevision = 3)
}
