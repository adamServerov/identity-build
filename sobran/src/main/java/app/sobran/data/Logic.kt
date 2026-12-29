package app.sobran.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

val RU: Locale = Locale.forLanguageTag("ru-RU")

object Money {
    private val nf: NumberFormat = NumberFormat.getNumberInstance(RU).apply {
        minimumFractionDigits = 0
        maximumFractionDigits = 2
    }

    fun fmt(kop: Long?): String = if (kop == null) "" else nf.format(kop / 100.0) + " ₽"

    /** "1 234,50" -> 123450 kopecks; null if empty or not a number. */
    fun parse(s: String): Long? {
        val clean = s.replace(" ", "").replace(" ", "").replace(",", ".").trim()
        if (clean.isEmpty()) return null
        return clean.toBigDecimalOrNull()?.movePointRight(2)?.setScale(0, RoundingMode.HALF_UP)?.toLong()
    }

    fun toInput(kop: Long?): String =
        if (kop == null) "" else BigDecimal(kop).movePointLeft(2).stripTrailingZeros().toPlainString().replace('.', ',')
}

object Dates {
    private val short = DateTimeFormatter.ofPattern("dd.MM.yyyy", RU)
    private val month get() = DateTimeFormatter.ofPattern("LLLL yyyy", if (I18n.en) Locale.ENGLISH else RU)

    fun parse(iso: String?): LocalDate? = iso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    fun fmt(iso: String?): String = parse(iso)?.format(short) ?: ""
    fun monthTitle(d: LocalDate): String = d.format(month).replaceFirstChar { it.titlecase(RU) }
    fun monthPeriod(d: LocalDate): String = d.format(month)
    fun today(): String = LocalDate.now().toString()
}

data class Alert(val rec: Rec, val text: String, val days: Long) {
    val overdue: Boolean get() = days < 0
}

object Logic {
    /** Everything that needs attention: unpaid bills, upcoming contract payments, expiring documents. */
    fun alerts(store: Store, today: LocalDate = LocalDate.now()): List<Alert> {
        val warn = store.settings.expiryWarnDays.toLong()
        return store.records.filter { !it.archived }.mapNotNull { r ->
            val due = Dates.parse(r.dueDate) ?: return@mapNotNull null
            val days = ChronoUnit.DAYS.between(today, due)
            when (r.kind) {
                Kind.PAYMENT ->
                    if (!r.paid && days <= maxOf(r.remindDays, 7)) Alert(r, payText(days, L("Оплатить", "Payment due")), days) else null
                Kind.CONTRACT ->
                    if (r.repeat != Repeat.NONE) {
                        if (days <= maxOf(r.remindDays, 1)) Alert(r, payText(days, L("Платёж", "Payment")), days) else null
                    } else if (days <= warn) Alert(r, expiryText(days, L("Договор", "Contract")), days) else null
                Kind.WARRANTY ->
                    if (days in 0..warn || days in -30L..-1L) Alert(r, expiryText(days, L("Гарантия", "Warranty")), days) else null
                else ->
                    if (days <= warn) Alert(r, expiryText(days, L("Срок", "Validity")), days) else null
            }
        }.sortedBy { it.days }
    }

    private fun payText(days: Long, what: String): String = when {
        days < 0 -> L("$what просрочен на ${-days} дн.", "$what overdue by ${-days} d")
        days == 0L -> L("$what сегодня", "$what today")
        days == 1L -> L("$what завтра", "$what tomorrow")
        else -> L("$what через $days дн.", "$what in $days d")
    }

    private fun expiryText(days: Long, what: String): String = when {
        days < 0 -> L("$what истёк ${-days} дн. назад", "$what expired ${-days} d ago")
        days == 0L -> L("$what истекает сегодня", "$what expires today")
        else -> L("$what истекает через $days дн.", "$what expires in $days d")
    }

    fun nextDue(iso: String?, repeat: Repeat): String? {
        val d = Dates.parse(iso) ?: return null
        if (repeat == Repeat.NONE) return iso
        return d.plusMonths(repeat.months.toLong()).toString()
    }

    fun search(store: Store, q: String): List<Rec> {
        val t = q.trim()
        if (t.isEmpty()) return emptyList()
        return store.records.filter { r ->
            listOf(r.title, r.counterparty, r.number, r.period, r.notes, r.category, r.location, r.kind.ru, placePath(store, r.placeId), r.ocr, r.lentTo, r.holder, r.scanDescription, r.scanType)
                .any { it.contains(t, ignoreCase = true) } || r.files.any { it.name.contains(t, ignoreCase = true) }
        }.sortedByDescending { it.updated }
    }

    // ----- places -----
    fun place(store: Store, id: String?): Place? = id?.let { pid -> store.places.firstOrNull { it.id == pid } }

    fun placeLabel(p: Place): String {
        val name = p.name.ifBlank { p.kind.ru }
        return if (p.code.isNotBlank() && !name.contains(p.code)) "$name №${p.code}" else name
    }

    /** Places from the top down to [id]. */
    fun placeChain(store: Store, id: String?): List<Place> {
        val out = mutableListOf<Place>()
        var cur = place(store, id)
        var guard = 0
        while (cur != null && guard++ < 50) {
            out.add(0, cur)
            cur = place(store, cur.parentId)
        }
        return out
    }

    fun placePath(store: Store, id: String?): String = placeChain(store, id).joinToString(" → ") { placeLabel(it) }

    fun children(store: Store, id: String?): List<Place> =
        store.places.filter { it.parentId == id }.sortedWith(compareBy<Place>({ it.kind.ordinal }, { it.code.toIntOrNull() ?: Int.MAX_VALUE }, { it.name }))

    /** [id] and every place inside it. */
    fun subtree(store: Store, id: String): Set<String> {
        val out = mutableSetOf(id)
        var frontier = listOf(id)
        while (frontier.isNotEmpty()) {
            val next = store.places.filter { it.parentId in frontier && it.id !in out }.map { it.id }
            out += next
            frontier = next
        }
        return out
    }

    fun recordsIn(store: Store, placeId: String, nested: Boolean): List<Rec> {
        val ids = if (nested) subtree(store, placeId) else setOf(placeId)
        return store.records.filter { it.placeId in ids }
    }

    /** All places as a flat list, in tree order, with their depth. */
    fun placeTree(store: Store): List<Pair<Place, Int>> {
        val out = mutableListOf<Pair<Place, Int>>()
        fun walk(parent: String?, depth: Int) {
            children(store, parent).forEach { p ->
                out += p to depth
                if (depth < 20) walk(p.id, depth + 1)
            }
        }
        walk(null, 0)
        return out
    }

    /** Next free sticker number among the places of the same kind in the same parent. */
    fun nextCode(store: Store, parentId: String?, kind: PlaceKind): String {
        val used = store.places.filter { it.parentId == parentId && it.kind == kind }.mapNotNull { it.code.toIntOrNull() }
        return ((used.maxOrNull() ?: 0) + 1).toString()
    }

    fun linked(store: Store, r: Rec): List<Rec> {
        val ids = r.links.toSet()
        return store.records.filter { it.id in ids }
    }

    /** Sum of paid payments linked to a contract in a given year. */
    fun paidInYear(store: Store, contract: Rec, year: Int): Long =
        linked(store, contract).filter { it.kind == Kind.PAYMENT && it.paid && Dates.parse(it.date)?.year == year }
            .sumOf { it.amountKop ?: 0L }

    fun displayTitle(r: Rec): String = r.title.ifBlank { L("${r.kind.ru} без названия", "Untitled ${r.kind.ru.lowercase()}") }

    fun subtitle(r: Rec): String {
        val parts = mutableListOf<String>()
        if (r.counterparty.isNotBlank()) parts += r.counterparty
        if (r.kind == Kind.PAYMENT && r.period.isNotBlank()) parts += r.period
        if (r.amountKop != null) parts += Money.fmt(r.amountKop)
        if (r.kind == Kind.PAYMENT) parts += if (r.paid) L("оплачено ${Dates.fmt(r.date)}", "paid ${Dates.fmt(r.date)}").trim() else L("к оплате", "to pay")
        else if (r.date != null) parts += Dates.fmt(r.date)
        if (r.files.isNotEmpty()) parts += L("файлов: ${r.files.size}", "files: ${r.files.size}")
        if (r.decision.isNotBlank()) parts += Defaults.decisionLabel(r.decision).lowercase()
        return parts.joinToString(" · ")
    }
}
