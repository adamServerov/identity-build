package app.papka.data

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
    private val month = DateTimeFormatter.ofPattern("LLLL yyyy", RU)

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
                    if (!r.paid && days <= maxOf(r.remindDays, 7)) Alert(r, payText(days, "Оплатить"), days) else null
                Kind.CONTRACT ->
                    if (r.repeat != Repeat.NONE) {
                        if (days <= maxOf(r.remindDays, 1)) Alert(r, payText(days, "Платёж"), days) else null
                    } else if (days <= warn) Alert(r, expiryText(days, "Договор"), days) else null
                Kind.WARRANTY ->
                    if (days in 0..warn || days in -30L..-1L) Alert(r, expiryText(days, "Гарантия"), days) else null
                else ->
                    if (days <= warn) Alert(r, expiryText(days, "Срок"), days) else null
            }
        }.sortedBy { it.days }
    }

    private fun payText(days: Long, what: String): String = when {
        days < 0 -> "$what просрочен на ${-days} дн."
        days == 0L -> "$what сегодня"
        days == 1L -> "$what завтра"
        else -> "$what через $days дн."
    }

    private fun expiryText(days: Long, what: String): String = when {
        days < 0 -> "$what истёк ${-days} дн. назад"
        days == 0L -> "$what истекает сегодня"
        else -> "$what истекает через $days дн."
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
            listOf(r.title, r.counterparty, r.number, r.period, r.notes, r.category, r.location, r.kind.ru)
                .any { it.contains(t, ignoreCase = true) } || r.files.any { it.name.contains(t, ignoreCase = true) }
        }.sortedByDescending { it.updated }
    }

    fun linked(store: Store, r: Rec): List<Rec> {
        val ids = r.links.toSet()
        return store.records.filter { it.id in ids }
    }

    /** Sum of paid payments linked to a contract in a given year. */
    fun paidInYear(store: Store, contract: Rec, year: Int): Long =
        linked(store, contract).filter { it.kind == Kind.PAYMENT && it.paid && Dates.parse(it.date)?.year == year }
            .sumOf { it.amountKop ?: 0L }

    fun displayTitle(r: Rec): String = r.title.ifBlank { "${r.kind.ru} без названия" }

    fun subtitle(r: Rec): String {
        val parts = mutableListOf<String>()
        if (r.counterparty.isNotBlank()) parts += r.counterparty
        if (r.kind == Kind.PAYMENT && r.period.isNotBlank()) parts += r.period
        if (r.amountKop != null) parts += Money.fmt(r.amountKop)
        if (r.kind == Kind.PAYMENT) parts += if (r.paid) "оплачено ${Dates.fmt(r.date)}".trim() else "к оплате"
        else if (r.date != null) parts += Dates.fmt(r.date)
        if (r.files.isNotEmpty()) parts += "файлов: ${r.files.size}"
        return parts.joinToString(" · ")
    }
}
