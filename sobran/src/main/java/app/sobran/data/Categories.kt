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
