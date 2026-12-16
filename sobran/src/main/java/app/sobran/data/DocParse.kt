package app.sobran.data

import java.time.LocalDate

/** Sobran Ultra · мой: the new scanner features are tried here first. */
/** Word boundary that knows Cyrillic on every Java version (\\b is Latin-only on new JVMs; Android's is Unicode). */
private const val WB = "(?:(?<![\\p{L}\\p{N}])(?=[\\p{L}\\p{N}])|(?<=[\\p{L}\\p{N}])(?![\\p{L}\\p{N}]))"

object Lab {
    val on: Boolean get() = app.sobran.BuildConfig.PERSONAL && app.sobran.BuildConfig.ULTRA
}

/**
 * Cleans recognised text: drops lines that are noise (security patterns, photo edges, stray symbols),
 * trims junk at line ends and fixes a few common misreadings. Pure Kotlin, so it is unit-tested.
 */
object OcrClean {
    data class Word(val text: String, val conf: Float)

    private val ALNUM = Regex("[0-9A-Za-zА-Яа-яЁё]")
    private val KEEP_END = setOf("»", "\"", ")", "”")

    /** Lines of words with Tesseract's confidence (0–100) → clean lines. */
    fun lines(raw: List<List<Word>>): List<String> {
        val out = mutableListOf<String>()
        for (line in raw) {
            val original = line.joinToString(" ") { it.text }
            if (isMrz(original)) {
                out += original.replace(" ", "")
                continue
            }
            var ws = line.filter { it.text.isNotBlank() }
            while (ws.isNotEmpty() && ws.first().text !in setOf("№", "#", "₽") && !ALNUM.containsMatchIn(ws.first().text)) ws = ws.drop(1)
            while (ws.isNotEmpty() && !ALNUM.containsMatchIn(ws.last().text) && ws.last().text != "₽" && ws.last().text !in KEEP_END) ws = ws.dropLast(1)
            ws = ws.filter { !(it.conf < 35f && it.text !in setOf("№", "₽", "#") && !it.text.matches(Regex("[0-9]{2}")) && ALNUM.findAll(it.text).count() <= 2) }
            if (ws.isEmpty()) continue
            val t = ws.joinToString(" ") { it.text }
            val conf = ws.map { it.conf }.average().toFloat()
            if (t == "№" || (t.matches(Regex("[0-9]{2}")) && conf >= 30f)) {
                out += t
                continue
            }
            if (!keep(t, conf)) continue
            ScanFields.cleanLine(fix(t)).takeIf { it.isNotBlank() }?.let { out += it }
        }
        return out
    }

    /** Plain text (older scans, no confidences) → clean lines, by the same rules without confidence. */
    fun text(plain: String): List<String> = plain.lines()
        .map { l -> l.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.map { Word(it, 90f) } }
        .let { lines(it) }

    private fun keep(t: String, conf: Float): Boolean {
        val al = ALNUM.findAll(t).count()
        val chars = t.count { !it.isWhitespace() }
        if (al < 2 || chars == 0) return false
        if (al.toFloat() / chars < 0.5f) return false
        if (conf < 55f && al <= 5) return false
        if (conf < 30f) return false
        // MRZ lines are mostly "<": keep them even though they are not letters
        return true
    }

    private fun fix(t: String): String = t
        .replace(Regex("${WB}000(?=\\s*[«\"“„])"), "ООО")
        .replace(Regex("\\s{2,}"), " ")
        .trim()

    /** MRZ lines are mostly '<': the ratio rule above would drop them, so recognise them first. */
    fun isMrz(t: String): Boolean {
        val s = t.replace(" ", "")
        return s.length >= 30 && s.count { it == '<' || it == '«' } >= 3
    }
}

/**
 * Reads recognised text of a scan and works out what document it is and what goes in which field.
 * Russian documents first: internal and foreign passport, driving licence, СНИЛС, ИНН, ОМС, certificates,
 * contracts, shop receipts, bills, warranty cards. Pure Kotlin, so it is unit-tested.
 */
object DocParse {

    data class Result(
        val kind: Kind?,
        val type: String = "",
        val title: String = "",
        val number: String = "",
        val holder: String = "",
        val counterparty: String = "",
        val date: String? = null,
        val dueDate: String? = null,
        val amountKop: Long? = null,
        val paid: Boolean? = null,
        val extra: List<Pair<String, String>> = emptyList(),
    )

    private val MONTHS = listOf("января", "февраля", "марта", "апреля", "мая", "июня", "июля", "августа", "сентября", "октября", "ноября", "декабря")
    private val NUM_DATE = Regex("""(?<!\d)(\d{1,2})\s?[.,/-]\s?(\d{1,2})\s?[.,/-]\s?(\d{4}|\d{2})(?!\d)""")
    private val WORD_DATE = Regex("""(?<!\d)(\d{1,2})\s+(${MONTHS.joinToString("|")})\s+(\d{4})""", RegexOption.IGNORE_CASE)
    private val ORG = Regex("""${WB}(ООО|АО|ПАО|ЗАО|ОАО|НКО|ГУП|МУП|ФГУП|ГБУ|МБУ)\s*[«"“„]([^»"”\n]{2,60})[»"”]""")
    private val IP = Regex("""${WB}ИП\s+([А-ЯЁ][а-яё]+(?:\s+[А-ЯЁ]\.\s?[А-ЯЁ]\.|\s+[А-ЯЁ][а-яё]+\s+[А-ЯЁ][а-яё]+))""")
    private val PATRONYMIC = "(?:вич|вича|вичу|вичем|вна|вны|вне|вной|ична|ичны|ьич|ьича)"
    private val FIO_NOM = Regex("""${WB}([А-ЯЁ][а-яё]+(?:-[А-ЯЁ][а-яё]+)?)\s+([А-ЯЁ][а-яё]+)\s+([А-ЯЁ][а-яё]+(?:вич|вна|ична|ьич))${WB}""")
    private val FIO = Regex("""${WB}([А-ЯЁ][а-яё]+(?:-[А-ЯЁ][а-яё]+)?)\s+([А-ЯЁ][а-яё]+)\s+([А-ЯЁ][а-яё]+$PATRONYMIC)${WB}""")
    private val FIO_UP = Regex("""${WB}([А-ЯЁ]{2,}(?:-[А-ЯЁ]{2,})?)\s+([А-ЯЁ]{2,})\s+([А-ЯЁ]{2,}(?:ВИЧ|ВНА|ИЧНА|ЬИЧ))${WB}""")
    private val NUMBER = Regex("""(?:№|N[o°º]\.?|No\.?)\s*([A-ZА-ЯЁ0-9][A-ZА-ЯЁ0-9\-/.]{0,30})""")
    private val SERIES_NUM = Regex("""(?<!\d)(\d{2})\s?(\d{2})\s{0,3}(\d{6})(?!\d)""")

    fun parse(text: String, today: LocalDate = LocalDate.now()): Result {
        val lines = text.replace('\u00A0', ' ').replace(Regex("(?<![\\p{L}\\d])000(?=\\s*[«\"“„])"), "ООО").lines().map { it.trim() }.filter { it.isNotEmpty() }
        val all = lines.joinToString("\n")
        val up = all.uppercase()
        val mrz = Mrz.find(lines)
        val head = lines.take(4).joinToString(" ").uppercase()
        val top8 = lines.take(8).joinToString(" ").uppercase()
        return when {
            Regex("""${WB}АКТ\s+СВЕРК""").containsMatchIn(top8) && mrz == null -> reconciliation(lines, all, today)
            head.contains("ДОГОВОР") && mrz == null -> contract(lines, all, today)
            (head.contains("СЧЕТ НА ОПЛАТУ") || head.contains("СЧЁТ НА ОПЛАТУ")) && mrz == null -> bill(lines, all, today)
            mrz != null && !mrz.internal -> foreignPassport(lines, all, mrz)
            mrz?.internal == true || (has(up, "ПАСПОРТ") && (has(up, "КОД ПОДРАЗДЕЛЕНИЯ") || has(up, "ПАСПОРТ ВЫДАН") || has(up, "ДАТА ВЫДАЧИ")) && !has(up, "ЗАГРАН")) ->
                passport(lines, all, mrz?.takeIf { it.internal }, today)
            mrz != null -> foreignPassport(lines, all, mrz)
            has(up, "ВОДИТЕЛЬСК") && has(up, "УДОСТОВЕРЕН") -> licence(lines, all)
            has(up, "СНИЛС") || has(up, "СТРАХОВОЕ СВИДЕТЕЛЬСТВО") || Regex("""${WB}\d{3}-\d{3}-\d{3}[ -]\d{2}${WB}""").containsMatchIn(all) -> snils(lines, all)
            has(up, "ПОЛИС") && (has(up, "ОМС") || has(up, "ОБЯЗАТЕЛЬНОГО МЕДИЦИНСКОГО")) -> oms(lines, all)
            has(up, "ИНН") && (has(up, "ПОСТАНОВКЕ НА УЧ") || has(up, "ИДЕНТИФИКАЦИОНН")) -> inn(lines, all)
            has(up, "КАССОВЫЙ ЧЕК") || (has(up, "ИТОГ") && (has(up, "ФН") || has(up, "ФД") || has(up, "ЧЕК") || has(up, "КАССИР"))) -> receipt(lines, all, today)
            has(up, "ДОГОВОР") && !has(up, "ГАРАНТИЙН") -> contract(lines, all, today)
            has(up, "СЧЕТ НА ОПЛАТУ") || has(up, "СЧЁТ НА ОПЛАТУ") || has(up, "КВИТАНЦИЯ") || has(up, "ЕДИНЫЙ ПЛАТЕЖНЫЙ") || has(up, "К ОПЛАТЕ") -> bill(lines, all, today)
            has(up, "ГАРАНТИЙН") -> warranty(lines, all, today)
            has(up, "СВИДЕТЕЛЬСТВО") -> certificate(lines, all)
            else -> generic(lines, all, today)
        }
    }

    // ---------- documents ----------

    internal fun passport(lines: List<String>, all: String, m: Mrz.Data?, today: LocalDate): Result {
        val sur = labelValue(lines, "фамилия")?.let(::firstName)
        val name = labelValue(lines, "имя")?.let(::firstName)
        val pat = labelValue(lines, "отчество")?.let(::firstName)
        val holder = listOfNotNull(sur ?: m?.surname, name ?: m?.name, pat ?: m?.patronymic).filter { it.isNotBlank() }.joinToString(" ")
        val number = m?.number ?: SERIES_NUM.findAll(digitsFix(all)).map { "${it.groupValues[1]} ${it.groupValues[2]} ${it.groupValues[3]}" }.firstOrNull() ?: ""
        val issued = labelValue(lines, "дата выдачи")?.let(::firstDate) ?: m?.issued
        val birth = labelValue(lines, "дата рождения")?.let(::firstDate) ?: m?.birth
        val by = labelValue(lines, "паспорт выдан", maxLines = 2)?.let { it.trim(' ', ':', '.') }?.takeIf { it.length >= 4 }
            ?: lines.firstOrNull { l -> Regex("""${WB}(МВД|УФМС|ОУФМС|ОВД|ОТДЕЛ|ОТДЕЛЕНИЕМ|УВД)${WB}""").containsMatchIn(l.uppercase()) && !looksLabel(l) }
            ?: ""
        val code = Regex("""(?<!\d)(\d{3})\s?[-–—]\s?(\d{3})(?!\d)""").find(digitsFix(labelValue(lines, "код подразделения") ?: all))
            ?.let { "${it.groupValues[1]}-${it.groupValues[2]}" } ?: m?.code
        val place = labelValue(lines, "место рождения", maxLines = 2)
        val sex = labelValue(lines, "пол")?.let { if (it.uppercase().startsWith("Ж")) "женский" else if (it.uppercase().startsWith("М")) "мужской" else null }
            ?: m?.sex?.let { if (it == 'F') "женский" else if (it == 'M') "мужской" else null }
        // An internal passport is replaced at 20 and at 45.
        val due = run {
            val b = birth?.let { LocalDate.parse(it) } ?: return@run null
            val i = issued?.let { LocalDate.parse(it) } ?: today
            when {
                i.isBefore(b.plusYears(20)) -> b.plusYears(20)
                i.isBefore(b.plusYears(45)) -> b.plusYears(45)
                else -> null
            }?.toString()
        }
        return Result(
            kind = Kind.DOCUMENT, type = "Паспорт РФ",
            title = "Паспорт РФ" + short(holder)?.let { " · $it" }.orEmpty(),
            number = number, holder = holder, counterparty = by, date = issued, dueDate = due,
            extra = listOfNotNull(
                holder.takeIf { it.isNotBlank() }?.let { "Владелец" to it },
                birth?.let { "Дата рождения" to fmt(it) },
                place?.takeIf { it.length >= 3 }?.let { "Место рождения" to it },
                sex?.let { "Пол" to it },
                code?.let { "Код подразделения" to it },
            ),
        )
    }

    private fun foreignPassport(lines: List<String>, all: String, m: Mrz.Data): Result {
        val holder = listOf(m.surname, m.name).filter { it.isNotBlank() }.joinToString(" ")
        val issued = labelValue(lines, "дата выдачи")?.let(::firstDate)
        return Result(
            kind = Kind.DOCUMENT, type = "Заграничный паспорт",
            title = "Загранпаспорт" + short(holder)?.let { " · $it" }.orEmpty(),
            number = m.number, holder = holder, date = issued ?: m.issued, dueDate = m.expiry,
            extra = listOfNotNull(
                holder.takeIf { it.isNotBlank() }?.let { "Владелец" to it },
                m.birth?.let { "Дата рождения" to fmt(it) },
                m.sex?.let { "Пол" to if (it == 'F') "женский" else "мужской" },
            ),
        )
    }

    private fun licence(lines: List<String>, all: String): Result {
        fun field(n: String): String? = lines.firstNotNullOfOrNull { l ->
            Regex("""^\s*$n\s*[.,)]\s*(.+)$""").find(l)?.groupValues?.get(1)?.trim()
        }
        val sur = field("1")?.let(::firstName)
        val np = field("2")?.split(Regex("\\s+"))?.filter { cyr(it) && plausibleName(it) }?.joinToString(" ") { nameWord(it) }
        val holder = listOfNotNull(sur, np).filter { it.isNotBlank() }.joinToString(" ")
        val d = digitsFix(all)
        val issued = Regex("""4\s*[aаa]\s*\)?\s*([0-9.,/ -]{8,12})""", RegexOption.IGNORE_CASE).find(d)?.groupValues?.get(1)?.let(::firstDate)
        val until = Regex("""4\s*[bбвь]\s*\)?\s*([0-9.,/ -]{8,12})""", RegexOption.IGNORE_CASE).find(d)?.groupValues?.get(1)?.let(::firstDate)
        val by = lines.firstNotNullOfOrNull { l -> Regex("""^\s*4\s*[cсс]\s*\)?\s*(.+)$""", RegexOption.IGNORE_CASE).find(l)?.groupValues?.get(1)?.trim() }
        val num = (field("5")?.let { SERIES_NUM.find(digitsFix(it)) } ?: SERIES_NUM.find(d))?.let { "${it.groupValues[1]} ${it.groupValues[2]} ${it.groupValues[3]}" } ?: ""
        val birth = field("3")?.let(::firstDate)
        return Result(
            kind = Kind.DOCUMENT, type = "Водительское удостоверение",
            title = "Водительское удостоверение" + short(holder)?.let { " · $it" }.orEmpty(),
            number = num, holder = holder, counterparty = by ?: "", date = issued, dueDate = until,
            extra = listOfNotNull(
                holder.takeIf { it.isNotBlank() }?.let { "Владелец" to it },
                birth?.let { "Дата рождения" to fmt(it) },
                Regex("""(?m)^\s*9\s*[.,)]\s*([ABCDEMТАВСDЕМ1 ,]+)$""").find(all)?.groupValues?.get(1)?.trim()?.let { "Категории" to it },
            ),
        )
    }

    private fun snils(lines: List<String>, all: String): Result {
        val n = Regex("""(?<!\d)(\d{3})\s?-\s?(\d{3})\s?-\s?(\d{3})[ -]{1,2}(\d{2})(?!\d)""").find(digitsFix(all))
            ?.let { "${it.groupValues[1]}-${it.groupValues[2]}-${it.groupValues[3]} ${it.groupValues[4]}" } ?: ""
        val holder = person(lines, all)
        return Result(
            kind = Kind.DOCUMENT, type = "СНИЛС", title = "СНИЛС" + short(holder)?.let { " · $it" }.orEmpty(),
            number = n, holder = holder, date = labelValue(lines, "дата регистрации")?.let(::firstDate),
            extra = listOfNotNull(holder.takeIf { it.isNotBlank() }?.let { "Владелец" to it }),
        )
    }

    private fun oms(lines: List<String>, all: String): Result {
        val n = Regex("""(?<!\d)(\d{4})\s?(\d{4})\s?(\d{4})\s?(\d{4})(?!\d)""").find(digitsFix(all))?.groupValues?.drop(1)?.joinToString("") ?: ""
        val holder = person(lines, all)
        return Result(
            kind = Kind.DOCUMENT, type = "Полис ОМС", title = "Полис ОМС" + short(holder)?.let { " · $it" }.orEmpty(),
            number = n, holder = holder, counterparty = org(all) ?: "", date = labelValue(lines, "дата выдачи")?.let(::firstDate),
            extra = listOfNotNull(holder.takeIf { it.isNotBlank() }?.let { "Владелец" to it }),
        )
    }

    private fun inn(lines: List<String>, all: String): Result {
        val n = Regex("""(?<!\d)(\d{12}|\d{10})(?!\d)""").find(digitsFix(all.substringAfter("ИНН", all)))?.value ?: ""
        val holder = person(lines, all)
        return Result(
            kind = Kind.DOCUMENT, type = "ИНН", title = "ИНН" + short(holder)?.let { " · $it" }.orEmpty(),
            number = n, holder = holder, date = dates(all).firstOrNull()?.toString(),
            extra = listOfNotNull(holder.takeIf { it.isNotBlank() }?.let { "Владелец" to it }),
        )
    }

    private fun certificate(lines: List<String>, all: String): Result {
        val head = lines.firstOrNull { it.uppercase().contains("СВИДЕТЕЛЬСТВО") } ?: "Свидетельство"
        val name = sentence(head.uppercase().substringAfter("СВИДЕТЕЛЬСТВО", "").let { "СВИДЕТЕЛЬСТВО$it" }.take(60))
        val num = Regex("""${WB}([IVXLСХ]{1,4})\s?-\s?([А-ЯЁ]{2})\s*№?\s*(\d{6})${WB}""").find(all)
            ?.let { "${it.groupValues[1]}-${it.groupValues[2]} № ${it.groupValues[3]}" }
            ?: NUMBER.find(all)?.groupValues?.get(1)?.trimEnd('.') ?: ""
        val holder = person(lines, all)
        val d = dates(all)
        return Result(
            kind = Kind.DOCUMENT, type = "Свидетельство", title = name + short(holder)?.let { " · $it" }.orEmpty(),
            number = num, holder = holder, date = d.lastOrNull()?.toString(),
            extra = listOfNotNull(holder.takeIf { it.isNotBlank() }?.let { "Владелец" to it }),
        )
    }

    private fun contract(lines: List<String>, all: String, today: LocalDate): Result {
        val head = lines.firstOrNull { it.uppercase().contains("ДОГОВОР") } ?: "Договор"
        val num = NUMBER.find(head)?.groupValues?.get(1)?.trimEnd('.') ?: NUMBER.find(all)?.groupValues?.get(1)?.trimEnd('.') ?: ""
        val kindWords = head.uppercase().substringAfter("ДОГОВОР", "").substringBefore("№").trim().trim('.', ',', ':')
        val title = sentence("ДОГОВОР " + kindWords).trim() + if (num.isNotBlank()) " № $num" else ""
        val top = lines.take(6).joinToString("\n")
        val date = (dates(top).firstOrNull() ?: dates(all).minOrNull())?.toString()
        val due = dueAfter(all, listOf("действует до", "срок действия", "действителен до", "по ")) ?: dates(all).filter { it.isAfter(today) }.maxOrNull()?.toString()
        val holder = person(lines, all)
        return Result(
            kind = Kind.CONTRACT, type = "Договор", title = title,
            number = num, holder = holder, counterparty = org(all) ?: "", date = date, dueDate = due,
            amountKop = amount(lines, listOf("стоимость", "сумма", "цена", "итого", "к оплате", "всего")),
            extra = listOfNotNull(holder.takeIf { it.isNotBlank() }?.let { "Сторона" to it }),
        )
    }

    private fun receipt(lines: List<String>, all: String, today: LocalDate): Result {
        val shop = org(all)?.let { sentence(stripOrg(it)) } ?: lines.firstOrNull { l -> l.count { it.isLetter() } >= 3 }?.let { sentence(it) } ?: ""
        val date = dates(all).firstOrNull { !it.isAfter(today.plusDays(1)) }?.toString()
        val fd = Regex("""ФД\s*[:№]?\s*(\d{1,10})""").find(all)?.groupValues?.get(1)
        val sum = amount(lines, listOf("итог", "итого", "к оплате", "сумма"))
        return Result(
            kind = Kind.WARRANTY, type = "Чек",
            title = "Чек" + (if (shop.isNotBlank()) " «$shop»" else "") + (date?.let { " от ${fmt(it)}" } ?: ""),
            number = fd ?: "", counterparty = shop, date = date, amountKop = sum,
        )
    }

    private fun bill(lines: List<String>, all: String, today: LocalDate): Result {
        val up = all.uppercase()
        val type = when {
            up.contains("ЕДИНЫЙ ПЛАТЕЖНЫЙ") -> "ЕПД"
            up.contains("КВИТАНЦИЯ") -> "Квитанция"
            else -> "Счёт на оплату"
        }
        val num = NUMBER.find(all)?.groupValues?.get(1)?.trimEnd('.') ?: labelValue(lines, "лицевой счет")?.let { Regex("\\d{5,}").find(it)?.value } ?: ""
        val to = labelValue(lines, "получатель")?.takeIf { it.length > 2 } ?: org(all) ?: ""
        val due = dueAfter(all, listOf("оплатить до", "срок оплаты", "оплата до"))
        val period = Regex("""(?:за|период)\s+((?:${MONTHS.joinToString("|") { m -> m.dropLast(1) + "[ья]" }}|январ\S*|феврал\S*|март\S*|апрел\S*|ма[йя]\S*|июн\S*|июл\S*|август\S*|сентябр\S*|октябр\S*|ноябр\S*|декабр\S*)\s+\d{4})""", RegexOption.IGNORE_CASE)
            .find(all)?.groupValues?.get(1)
        return Result(
            kind = Kind.PAYMENT, type = type,
            title = type + (if (to.isNotBlank()) " · ${stripOrg(to)}" else "") + (period?.let { " за $it" } ?: ""),
            number = num, counterparty = to, date = dates(all).firstOrNull { !it.isAfter(today) }?.toString(), dueDate = due,
            amountKop = amount(lines, listOf("к оплате", "итого", "сумма", "всего")), paid = false,
        )
    }

    private fun warranty(lines: List<String>, all: String, today: LocalDate): Result {
        val date = dates(all).firstOrNull { !it.isAfter(today) }
        val months = Regex("""(\d{1,2})\s*(мес|год|лет)""", RegexOption.IGNORE_CASE).find(all.substringAfter("гаранти", all).take(200))
            ?.let { val n = it.groupValues[1].toLong(); if (it.groupValues[2].lowercase().startsWith("мес")) n else n * 12 }
        val item = labelValue(lines, "наименование") ?: labelValue(lines, "модель") ?: labelValue(lines, "изделие")
        return Result(
            kind = Kind.WARRANTY, type = "Гарантийный талон",
            title = "Гарантийный талон" + (item?.takeIf { it.length > 2 }?.let { " · ${it.take(40)}" } ?: ""),
            number = NUMBER.find(all)?.groupValues?.get(1)?.trimEnd('.') ?: labelValue(lines, "серийный номер") ?: "",
            counterparty = org(all)?.let { stripOrg(it) } ?: "", date = date?.toString(),
            dueDate = if (date != null && months != null) date.plusMonths(months).toString() else dates(all).filter { it.isAfter(today) }.maxOrNull()?.toString(),
            amountKop = amount(lines, listOf("цена", "стоимость", "сумма")),
        )
    }

    /** Акт сверки расчетов: the title, the two parties, the date the balance is stated for, and the balance. */
    private fun reconciliation(lines: List<String>, all: String, today: LocalDate): Result {
        val title = documentTitle(lines) ?: "Акт сверки расчетов"
        val parties = ORG.findAll(all).map { "${it.groupValues[1]} «${it.groupValues[2].trim()}»" }.distinct().take(2).toList()
        val date = dueAfter(all, listOf("по состоянию на", "по состоянию за"))
            ?: dates(lines.take(10).joinToString("\n")).firstOrNull { !it.isAfter(today.plusDays(1)) }?.toString()
        return Result(
            kind = Kind.DOCUMENT, type = "Акт сверки", title = title,
            counterparty = parties.getOrNull(1) ?: parties.firstOrNull() ?: "", date = date,
            amountKop = amount(lines, listOf("сальдо", "задолженность", "остаток", "итого", "к оплате")),
            extra = listOfNotNull(parties.takeIf { it.isNotEmpty() }?.let { "Стороны" to it.joinToString(" и ") }),
        )
    }

    /** Words that name a document. A line with one of them, near the top, is almost always its title. */
    private val TITLE_WORDS = listOf(
        "АКТ", "СЧЕТ-ФАКТУРА", "СЧЁТ-ФАКТУРА", "НАКЛАДНАЯ", "УПД", "СПРАВКА", "ЗАЯВЛЕНИЕ", "ДОВЕРЕННОСТЬ",
        "ПРИКАЗ", "ПРОТОКОЛ", "ПРЕТЕНЗИЯ", "ВЫПИСКА", "УВЕДОМЛЕНИЕ", "СОГЛАШЕНИЕ", "РЕШЕНИЕ", "ОТЧЕТ", "ОТЧЁТ",
        "РЕЕСТР", "СМЕТА", "КОММЕРЧЕСКОЕ ПРЕДЛОЖЕНИЕ", "ЗАЯВКА", "РАСПИСКА", "ВЕДОМОСТЬ", "ОПИСЬ",
        "ТЕХНИЧЕСКОЕ ЗАДАНИЕ", "РЕЗЮМЕ", "ПОЛОЖЕНИЕ", "ИНСТРУКЦИЯ", "ДОКЛАД", "СЧЕТ", "СЧЁТ",
    )
    private val TITLE_RX = Regex("${WB}(${TITLE_WORDS.joinToString("|")})${WB}", RegexOption.IGNORE_CASE)
    private val LETTERHEAD = Regex("^(ООО|АО|ПАО|ЗАО|ОАО|ИП|НКО|ГУП|МУП)${WB}", RegexOption.IGNORE_CASE)

    /**
     * The document's own title ("АКТ СВЕРКИ РАСЧЕТОВ", "Счет-фактура"): the best line among the first ten that names a
     * document, is short, and is not a letterhead. Higher lines and all-capitals score better, since titles are centred and bold.
     */
    fun documentTitle(lines: List<String>): String? {
        var best: Pair<Int, String>? = null
        for ((i, raw) in lines.take(10).withIndex()) {
            val t = raw.trim()
            val letters = t.count { it.isLetter() }
            val words = t.split(Regex("\\s+")).size
            if (letters < 3 || t.length > 90 || words > 8) continue
            if (t.count { it.isDigit() } > letters / 2) continue
            if (LETTERHEAD.containsMatchIn(t) || !TITLE_RX.containsMatchIn(t)) continue
            val upper = t.filter { it.isLetter() }.all { it.isUpperCase() }
            val score = 10 + (if (upper) 3 else 0) + (if (words <= 4) 2 else 0) - i
            if (best == null || score > best.first) best = score to sentence(t)
        }
        return best?.second
    }

    private fun generic(lines: List<String>, all: String, today: LocalDate): Result {
        val head = lines.firstOrNull { l -> l.split(Regex("\\s+")).count { w -> w.count { it.isLetter() } >= 3 } >= 1 && l.length <= 80 }
        val ds = dates(all)
        val holder = person(lines, all)
        return Result(
            kind = null, title = documentTitle(lines) ?: head?.let { sentence(it) } ?: "",
            number = NUMBER.find(all)?.groupValues?.get(1)?.trimEnd('.') ?: "",
            holder = holder, counterparty = org(all) ?: "",
            date = ds.firstOrNull { !it.isAfter(today) }?.toString(),
            dueDate = dueAfter(all, listOf("действителен до", "действует до", "годен до", "срок действия", "до ")) ?: ds.filter { it.isAfter(today) }.maxOrNull()?.toString(),
            amountKop = amount(lines, listOf("итого", "к оплате", "сумма", "стоимость")),
            extra = listOfNotNull(holder.takeIf { it.isNotBlank() }?.let { "ФИО" to it }),
        )
    }

    // ---------- applying to a record ----------

    /**
     * Puts what was found into the record. A new, empty record takes everything; an existing one only gets
     * fields that are still empty. Returns the record and the names of the fields that were filled.
     */
    fun applyTo(r: Rec, x: Result): Pair<Rec, Set<String>> {
        val fresh = r.title.isBlank() && r.number.isBlank() && r.counterparty.isBlank() && r.date == null
        val keys = mutableSetOf<String>()
        var n = r
        if (x.kind != null && fresh && x.kind != r.kind) { n = n.copy(kind = x.kind); keys += "kind" }
        if (x.title.isNotBlank() && (fresh || r.title.isBlank())) { n = n.copy(title = x.title); keys += "title" }
        if (x.number.isNotBlank() && r.number.isBlank()) { n = n.copy(number = x.number); keys += "number" }
        if (personalUltra && x.holder.isNotBlank() && r.holder.isBlank()) {
            n = n.copy(holder = x.holder)
            keys += "holder"
        }
        if (x.counterparty.isNotBlank() && r.counterparty.isBlank()) { n = n.copy(counterparty = x.counterparty); keys += "counterparty" }
        if (x.date != null && r.date == null) { n = n.copy(date = x.date); keys += "date" }
        if (x.dueDate != null && r.dueDate == null) {
            n = n.copy(dueDate = x.dueDate, remindDays = if (n.kind == Kind.DOCUMENT) 30 else n.remindDays); keys += "dueDate"
        }
        if (x.amountKop != null && r.amountKop == null) { n = n.copy(amountKop = x.amountKop); keys += "amountKop" }
        if (x.paid != null && fresh) n = n.copy(paid = x.paid)
        val add = x.extra.filter { (k, v) -> (!personalUltra || k !in setOf("Владелец", "ФИО", "Сторона")) && v.isNotBlank() && !r.notes.contains("$k: $v") }.joinToString("\n") { (k, v) -> "$k: $v" }
        if (add.isNotBlank()) { n = n.copy(notes = listOf(r.notes.trim(), add).filter { it.isNotBlank() }.joinToString("\n")); keys += "notes" }
        return n to keys
    }

    // ---------- helpers ----------

    private fun has(up: String, s: String) = up.contains(s)
    private fun cyr(w: String) = w.any { it in 'А'..'я' || it == 'Ё' || it == 'ё' }

    /** Digits that OCR often reads as letters, inside number-like runs only. */
    fun digitsFix(s: String): String = Regex("""(?<=[\d\s-])[OОoо](?=[\d\s-])|(?<=\d)[ЗзB](?=\d)|(?<=\d)[lI|](?=\d)""").replace(s) { m ->
        when (m.value) { "O", "О", "o", "о" -> "0"; "З", "з" -> "3"; "B" -> "8"; else -> "1" }
    }

    fun dates(s: String): List<LocalDate> {
        val out = mutableListOf<Pair<Int, LocalDate>>()
        for (m in NUM_DATE.findAll(digitsFix(s))) {
            val y = m.groupValues[3].toInt().let { if (it < 100) (if (it > 50) 1900 + it else 2000 + it) else it }
            runCatching { LocalDate.of(y, m.groupValues[2].toInt(), m.groupValues[1].toInt()) }.getOrNull()
                ?.takeIf { it.year in 1900..2100 }?.let { out += m.range.first to it }
        }
        for (m in WORD_DATE.findAll(s)) {
            val mo = MONTHS.indexOf(m.groupValues[2].lowercase()) + 1
            runCatching { LocalDate.of(m.groupValues[3].toInt(), mo, m.groupValues[1].toInt()) }.getOrNull()?.let { out += m.range.first to it }
        }
        return out.sortedBy { it.first }.map { it.second }.distinct()
    }

    private fun firstDate(s: String): String? = dates(s).firstOrNull()?.toString()
    private fun fmt(iso: String) = runCatching { LocalDate.parse(iso).let { "%02d.%02d.%d".format(it.dayOfMonth, it.monthValue, it.year) } }.getOrDefault(iso)

    /** The date right after one of the words ("действует до 31.12.2026"). */
    private fun dueAfter(all: String, words: List<String>): String? {
        val low = all.lowercase()
        for (w in words) {
            var i = low.indexOf(w)
            while (i >= 0) {
                dates(all.substring(i + w.length, minOf(all.length, i + w.length + 30))).firstOrNull()?.let { return it.toString() }
                i = low.indexOf(w, i + 1)
            }
        }
        return null
    }

    /** A sum near a keyword: "ИТОГ =682.80", "Стоимость работ составляет 185 000,00 руб." */
    fun amount(lines: List<String>, keys: List<String>): Long? {
        val money = Regex("""(?<![\d.,])(\d{1,3}(?:[  ]\d{3})+|\d+)(?:[.,](\d{2}))?(?![\d])""")
        for (k in keys) for (l in lines) {
            val i = l.lowercase().indexOf(k)
            if (i < 0) continue
            val rest = l.substring(i + k.length)
            val m = money.findAll(rest).firstOrNull { it.value.replace(Regex("\\s"), "").length >= 2 || it.groupValues[2].isNotEmpty() } ?: continue
            val whole = m.groupValues[1].replace(Regex("\\s"), "").toLongOrNull() ?: continue
            val kop = m.groupValues[2].ifBlank { "0" }.toLong()
            return whole * 100 + kop
        }
        val cur = Regex("""(\d{1,3}(?:[  ]\d{3})+|\d+)(?:[.,](\d{2}))?\s*(?:₽|руб|р\.|RUB)""", RegexOption.IGNORE_CASE)
        for (l in lines) cur.find(l)?.let { m ->
            val whole = m.groupValues[1].replace(Regex("\\s"), "").toLongOrNull() ?: return@let
            return whole * 100 + m.groupValues[2].ifBlank { "0" }.toLong()
        }
        return null
    }

    private fun org(all: String): String? = ORG.find(all)?.let { "${it.groupValues[1]} «${it.groupValues[2].trim()}»" }
        ?: IP.find(all)?.let { "ИП ${it.groupValues[1]}" }

    private fun stripOrg(s: String) = s.replace(Regex("""^(ООО|АО|ПАО|ЗАО|ОАО|ИП)\s*"""), "").trim('«', '»', '"', ' ')

    /** A person's full name: after ФИО/Владелец/Заказчик, or any "Surname Name Patronymic". */
    private fun person(lines: List<String>, all: String): String {
        for (lab in listOf("ф.и.о.", "фио", "владелец", "заказчик", "плательщик", "покупатель", "застрахованное лицо")) {
            labelValue(lines, lab)?.let { v ->
                (fioOf(FIO_NOM.find(v)) ?: fioOf(FIO_UP.find(v)) ?: fioOf(FIO.find(v)))?.let { return it }
            }
        }
        return fioOf(FIO_NOM.find(all)) ?: fioOf(FIO_UP.find(all)) ?: fioOf(FIO.find(all)) ?: ""
    }

    private fun short(full: String): String? {
        val p = full.split(" ").filter { it.isNotBlank() }
        if (p.isEmpty()) return null
        return p[0] + p.drop(1).joinToString("") { " ${it.first()}." }
    }

    /** The first Cyrillic word of a field ("ПЕТРОВА 45" → "Петрова"). */
    private fun firstName(s: String): String? = s.split(Regex("\\s+")).firstOrNull { w -> w.count { it.isLetter() } >= 2 && cyr(w) && plausibleName(w) }?.let(::nameWord)

    /**
     * Does a word look like a name? Letters only, a vowel, no long run of consonants, one script, and no capital
     * inside a word ("ФеМиЛиЯ" is a misread). OCR soup such as "ЬЫЪЭХЮ" or "Пetrov" fails here, so it is not written to a field.
     */
    fun plausibleName(w: String): Boolean {
        val core = w.trim('.', ',', ':')
        if (core.length !in 2..25) return false
        if (!core.all { it.isLetter() || it == '-' }) return false
        val letters = core.filter { it.isLetter() }
        if (letters.none { it in NAME_VOWELS }) return false
        if (letters.first() in "ЬЪЫьъы") return false   // no Russian name starts with a sign or Ы
        if (Regex("[^аеёиоуыэюяaeiouy\\-]{5,}", RegexOption.IGNORE_CASE).containsMatchIn(core)) return false
        val cyrillic = letters.any { it in 'А'..'я' || it == 'Ё' || it == 'ё' }
        val latin = letters.any { it in 'A'..'Z' || it in 'a'..'z' }
        if (cyrillic && latin) return false
        val allCaps = letters.all { it.isUpperCase() }
        return allCaps || core.split('-').all { part -> part.drop(1).none { it.isUpperCase() } }
    }

    private const val NAME_VOWELS = "аеёиоуыэюяaeiouyАЕЁИОУЫЭЮЯAEIOUY"

    /** A name from a FIO match, or null if any word of it is not plausible. */
    private fun fioOf(m: MatchResult?): String? {
        val g = m?.groupValues?.drop(1) ?: return null
        return if (g.all(::plausibleName)) g.joinToString(" ") { nameWord(it) } else null
    }

    private fun nameWord(s: String): String = s.trim().trim('.', ',', ':').split("-").joinToString("-") { w ->
        w.lowercase().replaceFirstChar { it.uppercase() }
    }

    /** "ДОГОВОР ОКАЗАНИЯ УСЛУГ" → "Договор оказания услуг"; mixed case stays as it is. */
    private fun sentence(s: String): String {
        val t = s.trim().trim('.', ',', ':')
        val letters = t.filter { it.isLetter() }
        return if (letters.isNotEmpty() && letters.all { it.isUpperCase() }) t.lowercase().replaceFirstChar { it.uppercase() }
            .replace(Regex("${WB}рф${WB}"), "РФ") else t
    }

    /**
     * The text after a label ("Фамилия ПЕТРОВА" → "ПЕТРОВА"), or on the next line when the label stands alone.
     * Allows one misread letter in longer labels ("Дета рождения").
     */
    fun labelValue(lines: List<String>, label: String, maxLines: Int = 1): String? {
        val lw = label.split(" ")
        for ((li, line) in lines.withIndex()) {
            val words = line.split(Regex("\\s+")).filter { it.isNotBlank() }
            for (i in 0..(words.size - lw.size).coerceAtLeast(-1)) {
                if (i < 0) break
                val cand = words.subList(i, i + lw.size).joinToString(" ") { it.trim(':', '.', ',').lowercase() }
                val tol = if (label.length >= 6) 1 else 0
                if (dist(cand, label) > tol) continue
                val rest = words.drop(i + lw.size).joinToString(" ").trim(' ', ':', '—', '-')
                if (rest.isNotBlank()) {
                    if (maxLines > 1 && li + 1 < lines.size && !looksLabel(lines[li + 1])) {
                        val next = lines[li + 1]
                        if (next.uppercase() == next && cyr(next) && next.length < 40 && !OcrClean.isMrz(next)) return "$rest $next"
                    }
                    return rest
                }
                val next = lines.getOrNull(li + 1) ?: return null
                return if (looksLabel(next)) null else next
            }
        }
        return null
    }

    private val LABELS = listOf("фамилия", "имя", "отчество", "пол", "дата рождения", "место рождения", "паспорт выдан", "дата выдачи", "код подразделения")
    private fun looksLabel(l: String) = LABELS.any { l.lowercase().startsWith(it) }

    private fun dist(a: String, b: String): Int {
        if (kotlin.math.abs(a.length - b.length) > 2) return 99
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]; d[0] = i
            for (j in 1..b.length) {
                val cur = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = cur
            }
        }
        return d[b.length]
    }

    // ---------- machine-readable zone ----------

    object Mrz {
        data class Data(
            val internal: Boolean, val number: String, val surname: String, val name: String, val patronymic: String,
            val birth: String?, val sex: Char?, val issued: String?, val expiry: String?, val code: String?, val valid: Boolean,
        )

        /** Russian internal passports write names in Latin letters by this table (Ё=2, Ч=3, Ш=4, Ь=9 …). */
        private val RU = mapOf(
            'A' to "А", 'B' to "Б", 'V' to "В", 'G' to "Г", 'D' to "Д", 'E' to "Е", '2' to "Ё", 'J' to "Ж", 'Z' to "З", 'I' to "И",
            'Q' to "Й", 'K' to "К", 'L' to "Л", 'M' to "М", 'N' to "Н", 'O' to "О", 'P' to "П", 'R' to "Р", 'S' to "С", 'T' to "Т",
            'U' to "У", 'F' to "Ф", 'H' to "Х", 'C' to "Ц", '3' to "Ч", '4' to "Ш", 'W' to "Щ", 'X' to "Ъ", 'Y' to "Ы", '9' to "Ь",
            '6' to "Э", '7' to "Ю", '8' to "Я",
        )

        private fun norm(l: String) = l.uppercase().replace(" ", "").replace('«', '<').replace('‹', '<').replace("&LT;", "<")
            .replace('К', 'K').replace('С', 'C').replace('Е', 'E').replace('Р', 'P').replace('О', 'O').replace('А', 'A')
            .replace('Т', 'T').replace('Н', 'H').replace('М', 'M').replace('В', 'B').replace('Х', 'X')

        fun find(lines: List<String>): Data? {
            val cand = lines.map(::norm).filter { it.length >= 28 && it.count { c -> c == '<' } >= 2 && it.all { c -> c in 'A'..'Z' || c in '0'..'9' || c == '<' } }
            val i = cand.indexOfFirst { it.startsWith("P") && it.length >= 30 && (it.startsWith("PN") || it[1] == '<') }
            if (i < 0) return null
            val l1 = cand[i]
            val l2 = cand.getOrNull(i + 1)?.padEnd(44, '<') ?: return null
            return if (l1.startsWith("PN")) internal(l1, l2) else foreign(l1, l2)
        }

        private fun digits(s: String) = s.map { when (it) { 'O', 'D', 'Q' -> '0'; 'I', 'L' -> '1'; 'Z' -> '2'; 'S' -> '5'; 'B' -> '8'; 'G' -> '6'; else -> it } }.joinToString("")

        fun check(s: String): Char {
            val w = intArrayOf(7, 3, 1)
            var v = 0
            s.forEachIndexed { i, c -> v += (if (c == '<') 0 else if (c.isDigit()) c - '0' else c - 'A' + 10) * w[i % 3] }
            return '0' + v % 10
        }

        private fun yymmdd(s: String, past: Boolean): String? {
            val d = digits(s)
            if (d.length != 6 || !d.all { it.isDigit() }) return null
            val yy = d.take(2).toInt()
            val nowYy = LocalDate.now().year % 100
            val year = if (past) (if (yy > nowYy) 1900 + yy else 2000 + yy) else 2000 + yy
            return runCatching { LocalDate.of(year, d.substring(2, 4).toInt(), d.substring(4, 6).toInt()).toString() }.getOrNull()
        }

        private fun names(l1: String, from: Int, decode: Boolean): List<String> {
            val body = l1.drop(from).trimEnd('<')
            val parts = body.split("<<", limit = 2)
            val sur = parts[0].replace('<', ' ').trim()
            val rest = parts.getOrNull(1)?.split('<')?.filter { it.isNotBlank() } ?: emptyList()
            fun dec(w: String) = if (decode) w.map { c -> RU[c] ?: c.toString() }.joinToString("") else w
            return (listOf(sur) + rest).map { w -> dec(w).lowercase().replaceFirstChar { it.uppercase() } }
        }

        private fun internal(l1: String, l2: String): Data {
            val doc = digits(l2.take(9))
            val n = names(l1, 5, decode = true)
            val series = doc.take(3) + digits(l2.substring(28, 29))
            return Data(
                internal = true,
                number = "${series.take(2)} ${series.drop(2)} ${doc.drop(3)}",
                surname = n.getOrElse(0) { "" }, name = n.getOrElse(1) { "" }, patronymic = n.getOrElse(2) { "" },
                birth = yymmdd(l2.substring(13, 19), past = true), sex = l2[20].takeIf { it == 'M' || it == 'F' },
                issued = yymmdd(l2.substring(29, 35), past = true), expiry = null,
                code = digits(l2.substring(35, 41)).takeIf { it.all(Char::isDigit) }?.let { "${it.take(3)}-${it.drop(3)}" },
                valid = check(l2.take(9)) == l2[9],
            )
        }

        private fun foreign(l1: String, l2: String): Data {
            val doc = if (personalUltra) l2.take(9).trimEnd('<') else digits(l2.take(9)).trimEnd('<')
            val n = names(l1, 5, decode = false)
            return Data(
                internal = false, number = if (doc.length == 9 && (!personalUltra || l1.startsWith("P<RUS"))) "${doc.take(2)} ${doc.drop(2)}" else doc,
                surname = n.getOrElse(0) { "" }, name = n.drop(1).joinToString(" "), patronymic = "",
                birth = yymmdd(l2.substring(13, 19), past = true), sex = l2[20].takeIf { it == 'M' || it == 'F' },
                issued = null, expiry = yymmdd(l2.substring(21, 27), past = false), code = null,
                valid = check(l2.take(9)) == l2[9],
            )
        }
    }
}
