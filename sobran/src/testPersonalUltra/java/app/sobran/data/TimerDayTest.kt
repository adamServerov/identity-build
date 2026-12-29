package app.sobran.data
import org.junit.Assert.*
import org.junit.Test
class TimerDayTest {
    private val habits = listOf(Habit("a","A",countsFocus=true), Habit("b","B",countsFocus=true), Habit("c","C"))
    private val d = Day("2026-12-01",focusMin=55,taskMin=mapOf("a" to 20,"b" to 30,"c" to 8),
        autoMin=mapOf("a" to 10),marks=mapOf("a" to Mark.DONE),
        sessions=listOf(Session("a",1,2,10),Session("b",2,3,30),Session(null,3,4,5)))
    @Test fun discard() {
        val x=d.discardMinutes("a",habits)
        assertEquals(35,x.focusMin)
        assertEquals(2,x.sessions.size)
        assertTrue(x.autoMin.isEmpty() && x.marks.isEmpty() && "a" !in x.taskMin)
        assertEquals(50,d.discardMinutes(null,habits).focusMin)
        assertEquals(55,d.discardMinutes("c",habits).focusMin)
        assertEquals(x,x.discardMinutes("a",habits))
    }
    @Test fun midnight() {
        val end=java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val t=RunningTimer(firstStart=end-1000,startedAt=end-1000)
        assertTrue(t.belongsTo(end-1))
        assertFalse(t.belongsTo(end))
        assertFalse(t.copy(startedAt=null).belongsTo(end))
    }
}
