package app.sobran.data

import java.time.LocalDate

fun TrackerSettings.planOn(d: LocalDate): Int {
    val key = d.toString()
    return (priorPlans.keys.filter { it > key }.minOrNull()?.let { priorPlans[it] } ?: focusPlanMin).coerceIn(0,1440)
}

data class WeekLog(val start:LocalDate, val label:String, val days:List<DayResult>, val actual:Int,
    val business:Int, val plan:Int, val total:Int, val target:Int, val active:Int, val complete:Boolean) {
    val green = days.count { it.final==Colour.GREEN || it.final==Colour.GREEN_R }
    val blue = days.count { it.final==Colour.BLUE }
    val red = days.count { it.final==Colour.RED }
    val breaches = days.sumOf { it.breaches }
    val ratio = if(plan==0) null else actual.toDouble()/plan
}

fun Engine.weekLog(): List<WeekLog> {
    val log = store.days.filter { it.date <= today.toString() }.sortedBy { it.date }
    val last = log.lastOrNull()?.let { LocalDate.parse(it.date) } ?: return emptyList()
    val starts = store.missions.mapNotNull { Dates.parse(it.start) }.toSet()
    var cursor = minOf(LocalDate.parse(log.first().date), starts.filter { it <= last }.minOrNull() ?: last)
    val rows = mutableListOf<WeekLog>()
    var total=0
    var target=0
    while(cursor<=last) {
        if(day(cursor)?.type==DayType.NEUTRAL && cursor !in starts) {cursor=cursor.plusDays(1);continue}
        val startDate=cursor
        val entries=mutableListOf<DayResult>()
        do {
            entries+=result(cursor)
            cursor=cursor.plusDays(1)
        } while (cursor<=last && entries.size<7 && cursor !in starts)
        val active=entries.filter { it.day?.type!=DayType.NEUTRAL }
        if(active.isEmpty()) continue
        val actual=active.sumOf { it.day?.focusMin ?: 0 }
        val plan=active.sumOf { if(it.day?.type==DayType.LIGHT) 0 else t.planOn(it.date) }
        total+=actual
        target+=plan
        rows+=WeekLog(startDate,missionFor(startDate)?.name.orEmpty(),entries,actual,
            active.sumOf { it.day?.businessMin ?: 0 },plan,total,target,active.size,entries.size==7 || cursor<=last)
    }
    return rows
}
