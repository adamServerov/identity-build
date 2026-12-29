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

// Import once, replacing only unchanged starter rows. A later deletion must stay deleted.
fun Store.withJournal(original: Store, journal: Store): Store {
    if (!personalUltra || journalRevision >= 2) return this
    val starter = original.days.associateBy { it.date }
    val merged = days.associateBy { it.date }.toMutableMap()
    for (row in journal.days) {
        val existing = merged[row.date]
        if (!journalImported && existing == starter[row.date]) merged[row.date] = row
        if (journalImported && row.date > "2026-12-16" && existing == null) merged[row.date] = row
        if (journalImported && row.date == "2026-12-16" &&
            existing == Day(row.date, importedColour="RED", focusMin=60,
                marks=listOf("h_wake","h_sport","h_core","h_leet").associateWith { Mark.DONE })) merged[row.date]=row
    }
    val extra = journal.missions.filter { m ->
        (!journalImported || m.id=="dust-20261221") && missions.none { it.id == m.id || it.start < m.end && m.start < it.end }
    }
    return copy(days = merged.values.sortedBy { it.date }, missions = missions + extra, journalImported = true, journalRevision = 2)
}
