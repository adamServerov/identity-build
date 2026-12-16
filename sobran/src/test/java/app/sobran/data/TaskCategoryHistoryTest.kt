package app.sobran.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TaskCategoryHistoryTest {
    private val jan1 = LocalDate.parse("2026-01-01")
    private val jan2 = LocalDate.parse("2026-01-02")

    @Test fun categoryRoleChangesOnlyFromEffectiveDate() {
        val category = TaskCategory(
            id = "work", name = "Work", type = HabitType.CORE,
            typeChanges = listOf(HabitTypeChange("2026-01-02", HabitType.ANCHOR)),
        )
        assertEquals(HabitType.CORE, category.typeAt(jan1))
        assertEquals(HabitType.ANCHOR, category.typeAt(jan2))
    }

    @Test fun habitRoleChangesOnlyFromEffectiveDate() {
        val habit = Habit(
            id = "task", name = "Task", type = HabitType.ANCHOR,
            typeChanges = listOf(HabitTypeChange("2026-01-02", HabitType.CORE)),
        )
        assertEquals(HabitType.ANCHOR, habit.typeAt(jan1))
        assertEquals(HabitType.CORE, habit.typeAt(jan2))
    }

    @Test fun categoryAnchorRequiresEverySubtask() {
        val category = TaskCategory("work", "Work", HabitType.CORE,
            typeChanges = listOf(HabitTypeChange("2026-01-02", HabitType.ANCHOR)))
        val a = Habit("a", "A", categoryId = "work", since = "2026-01-01")
        val b = Habit("b", "B", categoryId = "work", since = "2026-01-01")
        val store = Store(
            taskCategories = listOf(category),
            habits = listOf(a, b),
            tracker = TrackerSettings(trackStart = "2026-01-01"),
            days = listOf(
                Day("2026-01-01", marks = mapOf("a" to Mark.DONE, "b" to Mark.DONE)),
                Day("2026-01-02", marks = mapOf("a" to Mark.DONE, "b" to Mark.MISSED)),
            ),
        )
        val engine = Engine(store, LocalDate.parse("2026-01-03"))
        assertEquals(Colour.GREEN, engine.rawStatus(jan1))
        assertEquals(Colour.RED, engine.rawStatus(jan2))
    }

    @Test fun oneOffTaskStopsAppearingAfterCompletionDate() {
        val task = Habit("once", "One-off", since = "2026-01-01",
            cadence = TaskCadence.ONE_OFF, completedOn = "2026-01-02")
        assertTrue(task.activeOn(jan1))
        assertTrue(task.activeOn(jan2))
        assertFalse(task.activeOn(LocalDate.parse("2026-01-03")))
    }
    @Test fun coreCategoryCountsCompleteOnlyWhenEverySubtaskIsDone() {
        val category = TaskCategory("home", "Home", HabitType.CORE)
        val a = Habit("a", "A", categoryId = "home", since = "2026-01-01", lightOk = true)
        val b = Habit("b", "B", categoryId = "home", since = "2026-01-01", lightOk = true)
        val store = Store(
            taskCategories = listOf(category),
            habits = listOf(a, b),
            tracker = TrackerSettings(trackStart = "2026-01-01"),
            days = listOf(
                Day("2026-01-01", marks = mapOf("a" to Mark.DONE)),
            ),
        )
        val engine = Engine(store, LocalDate.parse("2026-01-02"))
        assertEquals(1, engine.left(engine.day(jan1)))
        assertEquals(Colour.BLUE, engine.rawStatus(jan1))
    }

}
