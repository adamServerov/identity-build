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
        assertEquals(43, updated.days.size)
        assertEquals(2765, updated.days.sumOf { it.focusMin })
        val engine = Engine(updated, LocalDate.parse("2026-12-17"))
        for (day in journal.days) assertEquals(day.importedColour, engine.result(LocalDate.parse(day.date)).final.name)
        assertEquals("Operation Mist V2", engine.missionFor(LocalDate.parse("2026-12-16"))?.name)
        val edited = seed.copy(days = listOf(seed.days.first().copy(note = "keep")))
        assertEquals("keep", edited.withJournal(seed, journal).days.first().note)
        val removed = updated.copy(days = updated.days.drop(1))
        assertEquals(removed, removed.withJournal(seed, journal))
    }
    @Test fun noHeadingOrLabels() {
        val p = ScanFields.parse("СИДОРОВА\nЕЛЕНА\nПЕТРОВНА\n45 09 1 2 3 4 5 6", passport = true)
        assertEquals("Паспорт РФ", p.title)
        assertEquals("Сидорова Елена Петровна", p.holder)
        assertEquals("45 09 123456", p.number)
    }
}
