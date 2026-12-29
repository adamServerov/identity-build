package app.sobran.data

import java.time.LocalDate

/** Additional extraction for personal Ultra. Preserve document-specific rules in DocParse. */
object ScanFields {
    // Repair numeric glyphs only inside complete date patterns. Never change names or IDs.
    private val dateGlyphs = Regex("""(?<![\p{L}\d])([\dOoОоIlЗ]{2})\s*([./-])\s*([\dOoОоIlЗ]{2})\s*\2\s*([12][\dOoОоIlЗ]{3})(?![\p{L}\d])""")
    fun normalizeDate(s:String) = dateGlyphs.replace(s) { m ->
        fun num(i:Int)=m.groupValues[i].uppercase().replace('О','0').replace('O','0').replace('I','1').replace('L','1').replace('З','3')
        val raw="${num(1)}.${num(3)}.${num(4)}"
        if(m.value.count(Char::isDigit)>=6 && DocParse.dates(raw).isNotEmpty())raw else m.value
    }
    fun labelledSerial(lines:List<String>):List<Pair<String,String>> {
        val re=Regex("""(?i)(?:серия|series)\s*[:№-]?\s*(\d{2}\s*\d{2})\s*(?:номер|number|№|no\.?)\s*[:№-]?\s*(\d{3}\s*\d{3})(?!\d)""",RegexOption.IGNORE_CASE)
        return lines.mapIndexedNotNull { i,row ->
            if(!row.contains("серия",true) && !row.contains("series",true))return@mapIndexedNotNull null
            val block=lines.subList(i,minOf(i+4,lines.size)).joinToString(" ")
            val m=re.find(block) ?: return@mapIndexedNotNull null
            passportNumber(m.groupValues[1]+" "+m.groupValues[2])?.let { it to m.value }
        }
    }
    private fun splitName(lines:List<String>):String? {
        fun field(label:String):String? {
            val re=Regex("""(?i)^$label(?:\s*[:—-]\s*|\s+|$)""",RegexOption.IGNORE_CASE)
            return lines.mapIndexedNotNull { i,s ->
                val m=re.find(s) ?: return@mapIndexedNotNull null
                s.drop(m.value.length).ifBlank {lines.getOrNull(i+1).orEmpty()}.trim()
                    .takeIf { it.matches(Regex("[А-ЯЁа-яё-]{2,36}")) && DocParse.plausibleName(it) }
            }.distinctBy { it.lowercase() }.singleOrNull()
        }
        return name(listOfNotNull(field("фамилия")?:return null,field("имя")?:return null,field("отч[её]ство")).joinToString(" "))
    }
    fun mergePasses(first:List<String>,second:List<String>):List<String>{
        val seen=hashSetOf<String>()
        return (first+second).filter { row ->
            val key=row.trimEnd('.').uppercase().filter { it.isLetterOrDigit() || it in "<№/-." }
            key.isNotEmpty() && seen.add(key) && (row in first || OcrClean.isMrz(row) ||
                DocumentReader.readable(row) || row.count(Char::isDigit)>=2)
        }
    }
    private val spaces = Regex("[\\s\\p{Z}]+")
    private val noise = Regex("""[^A-Za-zÀ-ÖØ-öø-ÿА-Яа-яЁё0-9 №₽$€%<>«».,:;!?'"()@&+/#=_–—-]""")
    private val labels = Regex("""^(?:Ф\.?\s*И\.?\s*О\.?|владелец|заказчик|плательщик|holder|full name|customer|payer|name)\s*[:–-]?\s*""", RegexOption.IGNORE_CASE)
    private val id = Regex("""(?:№|No\.?|number|номер|#)\s*[:#]?\s*([A-ZА-ЯЁ0-9][A-ZА-ЯЁ0-9/-]{1,30})""", RegexOption.IGNORE_CASE)
    private val passportWords = Regex("""ПАСПОРТ|КОД ПОДРАЗДЕЛЕНИЯ|PNRUS|РОССИЙСКАЯ ФЕДЕРАЦИЯ""", RegexOption.IGNORE_CASE)
    private val digits = Regex("""(?<![\p{L}\d])([0-9ОOЗIl]{2})[\s-]*([0-9ОOЗIl]{2})(?:\s*(?:№|НОМЕР|N[O°]?)\s*|[\s-]*)([0-9ОOЗIl]{3})[\s-]*([0-9ОOЗIl]{3})(?![\p{L}\d])""")
    private val lookalikes = "ABCEHKMOPTXYaecopxy"
    private val equivalents = "АВСЕНКМОРТХУаесорху"

    private val brokenDate = Regex("""^(?:[ДЦТT][аa][тtr][аa])(?= выдачи)""", RegexOption.IGNORE_CASE)
    private val brokenWord = Regex("""^[а-яёА-ЯЁA-Za-z]{4,}$""")
    fun cleanLine(line: String): String {
        val raw = line.replace(spaces, " ").trim()
        if (OcrClean.isMrz(raw)) return raw.replace(" ", "")
        val words = raw.replace(noise, " ").split(' ').filter {
            it.any(Char::isLetterOrDigit) || it in listOf("№", "₽", "$", "€", "%", "-", "—", "–", "#", "«", "»")
        }
        val clean = words.joinToString(" ") { word ->
            if (brokenWord.matches(word) && word.count { it in 'А'..'я' } >= 3) repair(word) else word
        }.replace(brokenDate,"Дата").trim(' ', '.', ',', ':', ';', '-', '_', '!', '?')
        return clean.takeIf { it.count(Char::isLetterOrDigit) >= 2 || it == "№" }.orEmpty()
    }

    private fun repair(word: String): String {
        if (word.none { it in 'А'..'я' || it == 'Ё' || it == 'ё' }) return word
        return word.map { c -> equivalents.getOrNull(lookalikes.indexOf(c)) ?: c }.joinToString("")
    }

    fun passportNumber(text: String): String? {
        for (m in digits.findAll(text.uppercase().replace('L', 'I'))) {
            if (m.value.count(Char::isDigit) < 8) continue
            val n = m.groupValues.drop(1).joinToString("").replace('О','0').replace('O','0').replace('З','3').replace('I','1')
            if (n.toSet().size > 1) return n.take(2) + " " + n.substring(2, 4) + " " + n.drop(4)
        }
        val separated = Regex("""(?m)^\s*(\d{2})\s+(\d{2})\s+(\d(?:\s*\d){5})\s*$""").find(text)
        return separated?.let { it.groupValues[1] + " " + it.groupValues[2] + " " + it.groupValues[3].filter(Char::isDigit) }
    }

    fun looksRussian(text: String) = passportWords.containsMatchIn(text.split(' ').joinToString(" ", transform = ::repair))

    private fun passportName(lines: List<String>): String? {
        // Sparse OCR often returns the field labels and values in different blocks.
        val labels = Regex("""(?:ф[ае]милия|имя|отч[её]ство|дата рождения|место рождения|пол)""", RegexOption.IGNORE_CASE)
        val candidates = lines.flatMap { line ->
            line.replace(labels, " ").split(spaces).map { it.trim(':', '.', ',', '-') }
        }.filter { word ->
            word.matches(Regex("[А-ЯЁа-яё-]{2,30}")) && DocParse.plausibleName(word) &&
                word.uppercase() !in setOf("ПАСПОРТ", "ВЫДАН", "РОССИЙСКАЯ", "ФЕДЕРАЦИЯ", "РОССИИ", "ДАТА", "ВЫДАЧИ", "КОД", "СЕРИЯ", "НОМЕР", "ПОДРАЗДЕЛЕНИЯ", "МУЖ", "ЖЕН")
        }
        val i = candidates.indexOfLast { Regex("(вич|вна|ична)$", RegexOption.IGNORE_CASE).containsMatchIn(it) }
        return if (i >= 2) name(candidates.subList(i - 2, i + 1).joinToString(" ")) else null
    }

    private fun name(value: String): String? {
        val words = value.trim().split(' ')
        if (words.size !in 2..4 || words.any { !DocParse.plausibleName(it) }) return null
        return words.joinToString(" ") { it.lowercase().replaceFirstChar(Char::uppercase) }
    }

    fun parse(text: String, today: LocalDate = LocalDate.now(), passport: Boolean = false): DocParse.Result {
        val lines = text.lines().map(::cleanLine).filter(String::isNotBlank).map { line ->
            if (OcrClean.isMrz(line)) line else line.split(' ').joinToString(" ", transform = ::repair)
        }
        val all = lines.joinToString("\n")
        val upper = all.uppercase()
        val head = lines.take(5).joinToString(" ").uppercase()
        val base = DocParse.parse(all, today)
        val labelled = lines.withIndex().firstNotNullOfOrNull { (i, l) ->
            val match = labels.find(l) ?: return@firstNotNullOfOrNull null
            name(l.drop(match.value.length).ifBlank { lines.getOrNull(i + 1).orEmpty() })
        }
        val fio = Regex("""(?<!\p{L})[А-ЯЁ-]{2,30}\s+[А-ЯЁ]{2,25}\s+[А-ЯЁ]{2,25}(?:ВИЧ|ВНА|ИЧНА)(?!\p{L})""", RegexOption.IGNORE_CASE)
            .find(all)?.value?.replace(spaces, " ")?.let(::name)
        val expiry = Regex("""(?:действител(?:ен|ьна|ьно) до|действует до|годен до|valid until|expir(?:es|y|ation)(?: date)?|date of expiry)\s*[:.-]?\s*([0-9./-]{8,10})""", RegexOption.IGNORE_CASE)
            .find(all)?.groupValues?.get(1)?.let { DocParse.dates(it).firstOrNull()?.toString() }
        val number = id.findAll(all).map { it.groupValues[1] }.firstOrNull { it.any(Char::isDigit) }.orEmpty()
        val identityFields = listOf("ФАМИЛИЯ", "ИМЯ", "ОТЧЕСТВО", "ДАТА РОЖДЕНИЯ", "МЕСТО РОЖДЕНИЯ").count { it in upper }
        val russian = base.type == "Паспорт РФ" || passport && base.type != "Заграничный паспорт" ||
            (base.kind == null && (head.contains("ПАСПОРТ") || identityFields >= 3 ||
            (identityFields >= 1 && passportNumber(all) != null) ||
            (looksRussian(all) && upper.contains("ФАМИЛИЯ") && upper.contains("ИМЯ"))))
        if (russian) {
            val p = if (base.type == "Паспорт РФ") base else DocParse.passport(lines, all, null, today)
            val mrz = DocParse.Mrz.find(lines)
            val serial = mrz?.takeIf { it.internal && it.valid }?.number?.let(::passportNumber)
                ?: passportNumber(all) ?: p.number.takeIf { mrz == null }.orEmpty()
            val holder = labelled ?: splitName(lines) ?: p.holder.takeIf { it.split(" ").size == 3 } ?: passportName(lines) ?: fio ?: p.holder
            return p.copy(kind = Kind.DOCUMENT, type = "Паспорт РФ", title = "Паспорт РФ",
                holder = holder, number = serial, dueDate = expiry ?: p.dueDate)
        }
        val dates = DocParse.dates(all)
        val date = dates.filter { !it.isAfter(today) && it.toString() != expiry }.minOrNull()?.toString()
        val due = expiry ?: dates.filter { it.isAfter(today) }.maxOrNull()?.toString()
        val amount = DocParse.amount(lines, listOf("итого", "к оплате", "grand total", "total", "amount due", "сумма", "amount"))
        val englishName = if ("PASSPORT" in head || "LICEN" in head) {
            val surname = DocParse.labelValue(lines, "surname")
            val given = DocParse.labelValue(lines, "given names") ?: DocParse.labelValue(lines, "given name")
            if (surname != null && given != null) name("$given $surname") else null
        } else null
        val holder = labelled ?: englishName ?: base.holder.ifBlank { fio.orEmpty() }
        if (base.kind != null) {
            val ordinary = base.kind == Kind.CONTRACT || base.type == "Свидетельство"
            val genericShop = base.type == "Чек" && base.counterparty.lowercase() in setOf("чек", "кассовый чек")
            return base.copy(holder = holder, number = base.number.ifBlank { number },
                counterparty = if (genericShop) "" else base.counterparty,
                title = if (genericShop) "Чек" + base.date?.let { " от " + it.split("-").reversed().joinToString(".") }.orEmpty() else base.title,
                date = if (ordinary) date ?: base.date else base.date,
                dueDate = expiry ?: base.dueDate ?: if (ordinary) due else null,
                amountKop = base.amountKop ?: if (base.kind != Kind.DOCUMENT) amount else null)
        }
        val type = when {
            "PASSPORT" in head -> "Passport"
            "DRIVING LICENCE" in head || "DRIVER'S LICENSE" in head || "DRIVING LICENSE" in head -> "Driving licence"
            "CERTIFICATE" in head -> "Certificate"
            "CONTRACT" in head || "AGREEMENT" in head -> "Contract"
            "RECEIPT" in head -> "Receipt"
            "ЧЕК" in head || "ИТОГО" in upper -> "Чек"
            else -> ""
        }
        val kind = when (type) {
            "Contract" -> Kind.CONTRACT
            "Receipt", "Чек" -> Kind.WARRANTY
            "" -> null
            else -> Kind.DOCUMENT
        }
        val title = when (kind) {
            Kind.CONTRACT -> type + if (number.isBlank()) "" else " № $number"
            Kind.WARRANTY -> type + date?.let { (if (type == "Чек") " от " else " · ") + it.split("-").reversed().joinToString(".") }.orEmpty()
            else -> type.ifBlank { base.title }
        }
        val issue = Regex("""(?:date of issue|issued|issue date)\s*:?\s*([0-9./-]{8,10})""", RegexOption.IGNORE_CASE).find(all)
            ?.groupValues?.get(1)?.let { DocParse.dates(it).firstOrNull()?.toString() }
        return base.copy(kind = kind, type = type, title = title, holder = holder,
            number = number.ifBlank { base.number }, date = if (type == "Passport") issue else date,
            dueDate = due, amountKop = amount ?: base.amountKop)
    }
}
