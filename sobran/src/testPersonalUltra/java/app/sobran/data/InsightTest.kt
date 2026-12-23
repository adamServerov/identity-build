package app.sobran.data
import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate

class InsightTest {
    @Test fun splitPassport(){
        val x=DocumentReader.analyse("ПАСПОРТ РФ\nФамилия\nАлиев\nИмя: Амир\nСерия 45 12\nНомер\n123456\nДата выдачи 1О. О5. 2021").fields
        assertEquals("45 12 123456",x.number)
        assertEquals("Алиев Амир",x.holder)
        assertEquals("2021-05-10",x.date)
    }
    @Test fun conflict(){
        assertEquals("",DocumentReader.analyse("ПАСПОРТ РФ\nСерия 45 12 Номер 123456\nСерия 45 12 Номер 832471").fields.number)
        assertEquals(listOf("Иванов","45 11"),ScanFields.mergePasses(listOf("Иванов"),listOf("ИВАНОВ.","45 11","???")))
    }
    @Test fun weekly(){
        val s=Store(tracker=TrackerSettings(focusPlanMin=120,priorPlans=mapOf("2026-12-09" to 60)),
            days=listOf(Day("2026-12-01",focusMin=600),Day("2026-12-08",type=DayType.NEUTRAL),Day("2026-12-10",focusMin=100,businessMin=70)))
        val rows=Engine(s,LocalDate.parse("2026-12-11")).weekLog()
        assertTrue(rows.first().complete)
        assertEquals(420,rows.first().plan)
        assertEquals(240,rows.last().plan)
        assertEquals(70,rows.last().business)
        assertEquals(700,rows.last().total)
        assertFalse(rows.last().complete)
    }
}
