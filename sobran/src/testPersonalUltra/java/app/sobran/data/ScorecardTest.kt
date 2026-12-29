package app.sobran.data

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** The numbers of the spreadsheet of 27.12.2026 (Scorecard and Battle plans sheets). */
class ScorecardTest {
    private val json = Json { ignoreUnknownKeys = true }
    private fun read(path: String) = json.decodeFromString<Store>(File("src/$path").readText())
    private val store = read("personal/assets/seed.json").let { it.withJournal(it, read("personalUltra/assets/history.json")) }

    @Test fun matchesTheSpreadsheet() {
        val s = Engine(store, LocalDate.parse("2026-12-29")).scorecard()!!
        assertEquals(LocalDate.parse("2026-12-27"), s.last)
        assertEquals(7, s.counted)
        val want = mapOf("h_wake" to Triple(2 / 7.0, 1.0, .7551020408), "h_sport" to Triple(2 / 7.0, 1 / 3.0, .3061224490), "h_core" to Triple(0.0, 1.0, .6530612245),
            "h_leet" to Triple(0.0, 1.0, .5714285714), "h_proj" to Triple(3 / 7.0, 1 / 3.0, .3265306122), "h_gread" to Triple(1 / 7.0, 1.0, .4285714286))
        for ((id, w) in want) s.lines.first { it.habit.id == id }.let {
            assertEquals(id, w.first, it.last7!!, 1e-6); assertEquals(id, w.second, it.prev7!!, 1e-6); assertEquals(id, w.third, it.all!!, 1e-6)
        }
        assertEquals("h_core", s.weakest?.habit?.id)
        assertEquals(19, s.reds)
        assertEquals("h_wake" to 12, s.costliest?.let { it.first.id to it.second })
        assertEquals(0, s.sinceRed)
        assertEquals(1, s.rest.single().second)
        assertEquals(2, s.blueUnderFloor)
    }

    @Test fun outlook() {
        fun at(reds: Int, done: Int, date: String = "2026-12-03") = Store(habits = listOf(Habit("a", "A", HabitType.ANCHOR)),
            days = (0 until reds).map { Day("2026-12-0${it + 1}", marks = mapOf("a" to Mark.MISSED)) },
            missions = listOf(Mission("m", "M", start = "2026-12-01", end = "2026-12-08", objectives = (1..7).map { Objective("$it", "g$it", it <= done) })),
            tracker = TrackerSettings(trackStart = "2026-12-01")).let { Engine(it, LocalDate.parse(date)).run { outlook(it.missions[0]) } }
        assertEquals(Outlook(5, 1, 5, 7), at(2, 4))
        assertTrue(at(2, 4)!!.tight)
        assertTrue(at(3, 7, "2026-12-04")!!.lost)
        assertEquals(0, at(1, 5, "2026-12-02")!!.needGoals)
    }

    @Test fun review() {
        val e = Engine(store, LocalDate.parse("2026-12-29"))
        val text = e.reviewText(store.missions.first { it.name == "Operation Dawn" })
        assertTrue(text.contains("2/7") && text.contains("5/7") && text.contains("[[2026-11-06]]"))
        assertNull(e.outlook(store.missions.first { it.name == "Operation Dawn" }))
    }
}
