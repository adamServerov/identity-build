package app.sobran.data

import java.time.Instant
import java.time.ZoneId

internal fun localDay(time: Long) = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate()
internal fun RunningTimer.belongsTo(time: Long) = localDay(firstStart.takeIf { it > 0 } ?: startedAt ?: 0L) == localDay(time)

internal fun Day.freeMinutes(habits: List<Habit>) =
    (focusMin - habits.filter { it.countsFocus }.sumOf { taskMin[it.id] ?: 0 }).coerceAtLeast(0)

internal fun Day.discardMinutes(id: String?, habits: List<Habit>): Day {
    val remove = when {
        id == null -> freeMinutes(habits)
        habits.any { it.id == id && it.countsFocus } -> taskMin[id] ?: 0
        else -> 0
    }
    val focus = (focusMin - remove).coerceAtLeast(0)
    return copy(focusMin = focus, businessMin = businessMin.coerceAtMost(focus),
        taskMin = if (id == null) taskMin else taskMin - id,
        autoMin = if (id == null) autoMin else autoMin - id,
        marks = if (id != null && marks[id] == Mark.DONE) marks - id else marks,
        sessions = sessions.filterNot { it.habitId == id })
}
