package app.sobran.data

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate

class PersonalUpdateTest {
    @Test fun journal() {
        val json = Json { ignoreUnknownKeys = true }
        fun read(path: String) = json.decodeFromString<Store>(File("src/$path").readText())
        val seed = read("personal/assets/seed.json")
        val journal = read("personalUltra/assets/history.json")
        val updated = seed.withJournal(seed, journal)
        assertEquals(54, updated.days.size)
        assertEquals(3065, updated.days.sumOf { it.focusMin })
        val weekly = Engine(updated,LocalDate.parse("2026-12-27")).weekLog()
        assertEquals(5880,weekly.last().target)
        assertEquals(3,weekly.count { it.actual >= 600 })
        val prior = updated.copy(journalRevision=0,days=updated.days.take(43).map { if(it.date=="2026-12-16") it.copy(focusMin=99) else it })
        assertEquals(99,prior.withJournal(seed,journal).days[42].focusMin)
        val engine = Engine(updated, LocalDate.parse("2026-12-17"))
        for (day in journal.days) assertEquals(day.importedColour, engine.result(LocalDate.parse(day.date)).final.name)
        assertEquals("Operation Mist V2", engine.missionFor(LocalDate.parse("2026-12-16"))?.name)
        val edited = seed.copy(days = listOf(seed.days.first().copy(note = "keep")))
        assertEquals("keep", edited.withJournal(seed, journal).days.first().note)
        val removed = updated.copy(days = updated.days.drop(1))
        assertEquals(removed, removed.withJournal(seed, journal))
    }
    /** A phone that already has the 23 December update: only the new days arrive, own edits stay. */
    @Test fun journalToTwentySeventh() {
        val json = Json { ignoreUnknownKeys = true }
        fun read(path: String) = json.decodeFromString<Store>(File("src/$path").readText())
        val seed = read("personal/assets/seed.json")
        val journal = read("personalUltra/assets/history.json")
        val old = Day("2026-12-23", importedColour = "RED", marks = mapOf("h_wake" to Mark.DONE))
        val mine = Day("2026-12-25", focusMin = 15, note = "mine", upd = 5)
        val phone = seed.copy(journalImported = true, journalRevision = 2, missions = listOf(Mission("dust-20261221", "Operation Dust", start = "2026-12-21", end = "2026-12-28")),
            days = journal.days.filter { it.date < "2026-12-23" && it.date != "2026-12-22" } + old + mine)
        val now = phone.withJournal(seed, journal)
        assertEquals(60, now.days.first { it.date == "2026-12-23" }.focusMin)
        assertEquals(mine, now.days.first { it.date == "2026-12-25" })
        assertTrue(now.days.none { it.date == "2026-12-22" }) // deleted by hand stays deleted
        assertTrue(now.days.any { it.date == "2026-12-27" })
        assertEquals(listOf("2026-12-27", "2027-01-03"), now.missions.map { it.end })
        val edited = phone.copy(days = phone.days.map { if (it.date == "2026-12-23") it.copy(upd = 9) else it }).withJournal(seed, journal)
        assertEquals(0, edited.days.first { it.date == "2026-12-23" }.focusMin)
        assertEquals(now, now.withJournal(seed, journal))
    }
    @Test fun noHeadingOrLabels() {
        val p = ScanFields.parse("СИДОРОВА\nЕЛЕНА\nПЕТРОВНА\n45 09 1 2 3 4 5 6", passport = true)
        assertEquals("Паспорт РФ", p.title)
        assertEquals("Сидорова Елена Петровна", p.holder)
        assertEquals("45 09 123456", p.number)
    }
}
