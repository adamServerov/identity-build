package app.sobran.data

import java.time.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class CategoriesTest {
    private val today = LocalDate.of(2026, 6, 10)
    private val date = today.toString()
    private val yesterday = today.minusDays(1)
    private val anchor = Habit("a", "Wake", HabitType.ANCHOR)
    private val category = Habit("b", "Home", HabitType.ANCHOR, subtasks = listOf(
        Subtask("x", "Clean"), Subtask("y", "Shop", date)
    ))

    @Test fun changingRulesKeepsPreviousDays() {
        val old = Day(yesterday.toString(), marks = mapOf("a" to Mark.DONE))
        val s = Store(habits = listOf(anchor), days = listOf(old, old.copy(date = date)))
            .withHabits(listOf(anchor, category), date)
            .withHabits(listOf(anchor, category.copy(name = "Work")), date)
            .withHabits(emptyList(), today.plusDays(1).toString())
        val engine = Engine(s, today.plusDays(1))
        assertEquals(Colour.GREEN, engine.rawStatus(yesterday))
        assertEquals(Colour.RED, engine.rawStatus(today))
        assertTrue(engine.result(today).why.contains("Work"))
        assertTrue(engine.habits.isEmpty())
    }

    @Test fun partialAnchorCannotBeCheckedDirectly() {
        val day = Day(date, marks = mapOf("x" to Mark.DONE, "b" to Mark.DONE))
        val s = Store(habits = listOf(category), days = listOf(day))
        assertEquals(Colour.PROGRESS, Engine(s, today).rawStatus(today))
        val done = day.copy(marks = day.marks + ("y" to Mark.DONE))
        assertEquals(Colour.GREEN, Engine(s.copy(days = listOf(done)), today).rawStatus(today))
    }

    @Test fun eachCoreCategoryCountsOnceAndResetsDaily() {
        val day = Day(date, marks = mapOf("a" to Mark.DONE))
        val tomorrow = today.plusDays(1)
        val next = day.copy(date = tomorrow.toString(), marks = day.marks + ("x" to Mark.DONE))
        val s = Store(habits = listOf(anchor, category.copy(type = HabitType.CORE),
            category.copy(id = "empty", subtasks = emptyList())), days = listOf(day, next))
        val engine = Engine(s, tomorrow)
        assertEquals(1, engine.left(day))
        assertEquals(Colour.BLUE, engine.rawStatus(today))
        assertEquals(Colour.GREEN, engine.rawStatus(tomorrow))
    }

    @Test fun legacyAndCurrentSavesLoad() {
        val json = Json { encodeDefaults = true }
        val legacy = json.decodeFromString<Store>("""{"habits":[{"id":"a","name":"Wake","type":"ANCHOR"}]}""")
        assertEquals(listOf(anchor), legacy.habits)
        val edited = legacy.withHabits(listOf(category), date)
        assertEquals(edited, json.decodeFromString<Store>(json.encodeToString(edited)))
    }

    @Test fun addingAnchorDoesNotRevokeYesterdayBonus() {
        val core = Habit("read", "Read")
        val old = Day(yesterday.toString(), marks = mapOf("a" to Mark.DONE))
        val now = Day(date, marks = old.marks + ("read" to Mark.DONE))
        val s = Store(habits = listOf(anchor, core), days = listOf(old, now))
        assertEquals(Colour.GREEN_R, Engine(s, today).result(yesterday).final)
        val edited = Engine(s.withHabits(s.habits + category, date), today)
        assertEquals(Colour.PROGRESS, edited.rawStatus(today))
        assertEquals(Colour.GREEN_R, edited.result(yesterday).final)
    }
}
