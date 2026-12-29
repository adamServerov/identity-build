package app.sobran.data

import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** All interpretation is local. Model output is a proposal, never a command. */
interface LocalReader {
    suspend fun suggest(prompt: String): String?
}

@Serializable
data class Proposal(
    val title: String = "", val number: String = "", val holder: String = "",
    val summary: String = ""
)

object DocumentReader {
    data class Report(val fields: DocParse.Result, val description: String,
        val sources: Map<String, String>, val issues: List<String>)

    private data class Rule(val pattern: Regex, val kind: Kind, val ru: String, val en: String)
    private fun rule(re: String, kind: Kind, ru: String, en: String) =
        Rule(Regex("^(?:$re)(?![\\p{L}])", RegexOption.IGNORE_CASE), kind, ru, en)
    private val rules = listOf(
        rule("договор (?:найма|аренды)|(?:residential )?(?:lease|rental) agreement", Kind.CONTRACT,
            "Условия найма или аренды", "Sets out the terms of a rental or lease"),
        rule("трудовой договор|employment (?:contract|agreement)", Kind.CONTRACT,
            "Условия работы по трудовому договору", "Sets out employment terms"),
        rule("договор оказания услуг|service agreement", Kind.CONTRACT,
            "Условия оказания услуг", "Sets out the terms of a service"),
        rule("сч[её]т[- ]фактура|tax invoice", Kind.DOCUMENT,
            "Сведения о поставке и налогах", "Records a supply and its tax details"),
        rule("сч[её]т(?: на оплату)?|инвойс|invoice|payment request", Kind.PAYMENT,
            "Счёт за товары или услуги", "Requests payment for goods or services"),
        rule("банковская выписка|выписка по сч[её]ту|bank statement|account statement", Kind.DOCUMENT,
            "Операции по банковскому счёту", "Lists transactions on a bank account"),
        rule("доверенность|power of attorney", Kind.DOCUMENT,
            "Указывает полномочия представителя", "Describes authority granted to a representative"),
        rule("акт (?:при[её]ма|выполненных)|acceptance (?:certificate|report)", Kind.DOCUMENT,
            "Фиксирует приёмку работ или передачу имущества", "Records acceptance of work or a handover"),
        rule("страховой полис|insurance policy", Kind.DOCUMENT,
            "Сведения о страховом покрытии", "Describes insurance coverage"),
        rule("свидетельство о рождении|birth certificate", Kind.DOCUMENT,
            "Сведения о регистрации рождения", "Records a registered birth"),
        rule("диплом|diploma|academic transcript", Kind.DOCUMENT,
            "Сведения об образовании", "Records academic qualifications or results"),
        rule("справка о доходах|income certificate|pay slip|payslip", Kind.DOCUMENT,
            "Сведения о доходах", "Reports earnings"),
        rule("электронный билет|boarding pass|e-ticket", Kind.DOCUMENT,
            "Данные поездки", "Provides travel details")
    )
    private val identifier = Regex("""(?:№|#|(?<!\p{L})(?:no\.?|number|номер|ref\.?|id)(?!\p{L}))\s*[:#-]?\s*([A-ZА-ЯЁ0-9][A-ZА-ЯЁ0-9/-]{1,34})""", RegexOption.IGNORE_CASE)
    private val otherId = Regex("""(?:ИНН|КПП|БИК|tax id|телефон|phone|account|IBAN|р/с|лицевой сч[её]т|заказ №|order no)""", RegexOption.IGNORE_CASE)
    private val issueDate = Regex("""(?:дата (?:выдачи|составления|заключения|документа)|выдан[ао]?|date of issue|issued(?: on)?|invoice date|issue date|signed|(?<!\p{L})от(?!\p{L}))""", RegexOption.IGNORE_CASE)
    private val deadline = Regex("""(?:действ[а-яё]* до|год[а-яё]* до|оплатить до|срок оплаты|pay by|due date|valid (?:until|through)|expires|expiry|expiration)""", RegexOption.IGNORE_CASE)
    private val total = Regex("""^(?:итого(?: к оплате)?|к оплате|всего к оплате|grand total|total(?: due)?|amount due|balance due)(?!\p{L})""",RegexOption.IGNORE_CASE)
    private val bad = Regex("""(\p{L})\1{4,}|[!?_=+*/]{3,}|[БВГДЖЗЙКЛМНПРСТФХЦЧШЩЬЪBCDFGHJKLMNPQRSTVWXZ]{7}""",RegexOption.IGNORE_CASE)
    fun readable(s: String): Boolean {
        val letters = s.count(Char::isLetter)
        return letters >= 3 && !bad.containsMatchIn(s) && s.any { it.lowercaseChar() in "аеёиоуыэюяaeiouy" } &&
            s.count { it.isLetterOrDigit() || it.isWhitespace() } >= s.length * 0.72 &&
            !OcrClean.isMrz(s) && s.split(' ').none { w ->
                w.count { it in 'А'..'я' } >= 2 && w.count { it.lowercaseChar() in 'a'..'z' } >= 2
            }
    }

    fun analyse(text: String, passport: Boolean = false, today: LocalDate = LocalDate.now()): Report {
        val lines = text.lineSequence().map(ScanFields::normalizeDate).map(ScanFields::cleanLine).filter { it.isNotBlank() }.take(500).toList()
        if (!passport) Diploma.read(lines)?.let { return it }
        val body = lines.joinToString("\n")
        val initial = ScanFields.parse(body, today, passport)
        val warnings = mutableListOf<String>()
        val sources = linkedMapOf<String,String>()
        val head = lines.take(12)
        val match = head.firstNotNullOfOrNull { line ->
            rules.firstOrNull { it.pattern.containsMatchIn(line) && readable(line) }?.let { it to line }
        }
        val identity = initial.type.contains("паспорт",true) || initial.type == "Passport"
        val rule = if (identity) null else match?.first
        val kind = rule?.kind ?: initial.kind
        val heading = if (rule != null) match?.second else DocParse.documentTitle(head)
        val type = rule?.pattern?.find(heading.orEmpty())?.value ?: initial.type
        val title = when {
            rule != null -> type
            initial.kind != null -> initial.title.takeIf(::readable) ?: type
            else -> heading?.takeIf(::readable).orEmpty()
        }.take(96)
        if (title.isBlank()) warnings += L("Не удалось определить заголовок", "Heading unclear")
        fun source(key: String, line: String?) {
            if (!line.isNullOrBlank()) sources[key] = line.take(140)
        }
        source("title", head.firstOrNull { type.isNotEmpty() && it.contains(type,true) } ?: heading)
        fun <V> unique(key: String, candidates: List<Pair<V,String>>): V? {
            val distinct = candidates.distinctBy { it.first }
            if (distinct.size > 1) warnings += L("Разные значения", "Conflicting values") + " · " + key
            val only = distinct.singleOrNull() ?: return null
            source(key, only.second)
            return only.first
        }
        val contextual = kind == Kind.CONTRACT || kind == Kind.PAYMENT || rule != null || initial.kind == null
        val number = when {
            identity -> {
                val mrz = DocParse.Mrz.find(lines)
                val candidates = mutableListOf<Pair<String,String>>()
                if (mrz?.valid == true && mrz.number.all { it.isLetterOrDigit() || it == ' ' })
                    candidates += mrz.number to L("Машиночитаемая строка · проверка номера", "Machine-readable line · number checksum")
                if (initial.type == "Паспорт РФ") {
                    candidates.addAll(ScanFields.labelledSerial(lines))
                    for ((i,l) in lines.withIndex()) {
                        if (otherId.containsMatchIn(l) || OcrClean.isMrz(l)) continue
                        val block = listOfNotNull(l,lines.getOrNull(i+1)).joinToString(" ")
                        val serial = ScanFields.passportNumber(l) ?: ScanFields.passportNumber(block)
                        if (serial != null && (ScanFields.passportNumber(l)!=null || !otherId.containsMatchIn(block)))
                            candidates += serial to block
                    }
                } else if (mrz == null && initial.number.isNotBlank()) {
                    lines.firstOrNull { it.contains(initial.number) }?.let { candidates += initial.number to it }
                }
                unique("number",candidates).orEmpty().also {
                    if (it.isBlank()) warnings += L("Проверьте серию и номер по оригиналу", "Check the number against the original")
                }
            }
            contextual -> {
                val ids = lines.mapIndexedNotNull { i,l ->
                    if (otherId.containsMatchIn(l)) return@mapIndexedNotNull null
                    val block = if (l.endsWith("№") || l.endsWith("#") || l.endsWith("номер",true) || l.endsWith("number",true)) "$l "+lines.getOrNull(i+1).orEmpty() else l
                    val value = identifier.find(block)?.groupValues?.get(1)?.takeIf { it.any(Char::isDigit) } ?: return@mapIndexedNotNull null
                    value to block
                }
                val named = ids.filter { type.isNotEmpty() && it.second.contains(type,true) }
                unique("number",named.ifEmpty { ids }).orEmpty()
            }
            else -> initial.number
        }
        fun datesAfter(label: Regex) = lines.mapIndexedNotNull { i,l ->
            val m = label.find(l) ?: return@mapIndexedNotNull null
            val tail = l.drop(m.range.last+1).trim(' ',':','-')
            val next = if (tail.isEmpty()) lines.getOrNull(i+1).orEmpty() else tail
            DocParse.dates(next).firstOrNull()?.toString()?.let { it to if (tail.isEmpty()) "$l $next" else l }
        }
        val issued = datesAfter(issueDate)
        val due = datesAfter(deadline)
        val date = if (issued.isNotEmpty()) unique("date",issued) else if (contextual && lines.any {
                it.contains("birth",true) || it.contains("рожд",true) || deadline.containsMatchIn(it)
            }) null else initial.date
        var expiry = if (due.isNotEmpty()) unique("dueDate",due) else if (initial.type=="Паспорт РФ" || contextual) null else initial.dueDate
        if (date != null && expiry != null && expiry < date) {
            warnings += L("Срок раньше даты выдачи", "Expiry precedes issue date")
            expiry = null
            sources.remove("dueDate")
        }
        val totals = lines.mapIndexedNotNull { i,l ->
            val prefix = total.find(l)?.value ?: return@mapIndexedNotNull null
            val block = if (l.none(Char::isDigit)) "$l "+lines.getOrNull(i+1).orEmpty() else l
            if (DocParse.dates(block).isNotEmpty() || Regex("USD|EUR|€|[$]", RegexOption.IGNORE_CASE).containsMatchIn(block)) return@mapIndexedNotNull null
            DocParse.amount(listOf(block),listOf(prefix.lowercase()))?.takeIf { it in 0..9999999999999L }?.let { it to block }
        }
        val money = when {
            identity || kind == Kind.DOCUMENT -> null
            totals.isNotEmpty() -> unique("amountKop",totals)
            body.contains(Regex("USD|EUR|€|[$]",RegexOption.IGNORE_CASE)) -> null
            else -> initial.amountKop?.takeIf { it in 0..9999999999999L }
        }
        val holder = initial.holder.takeIf(::readable).orEmpty()
        val party = initial.counterparty.takeIf { readable(it) && it.length <= 110 }.orEmpty()
        for ((key,value) in listOf("number" to number,"holder" to holder,"counterparty" to party)) {
            if (value.isNotEmpty() && key !in sources) source(key,lines.firstOrNull { it.contains(value,true) })
        }
        for ((key,value) in listOf("date" to date,"dueDate" to expiry)) if (value != null && key !in sources)
            source(key,lines.firstOrNull { DocParse.dates(it).any { d -> d.toString()==value } })
        val purpose = when {
            rule != null -> L(rule.ru,rule.en)
            identity -> L("Паспорт удостоверяет личность владельца", "A passport identifies its holder")
            kind == Kind.CONTRACT -> L("Договор определяет условия сторон", "Agreement setting out the parties’ terms")
            kind == Kind.PAYMENT -> L("Сведения о платеже", "Payment details")
            type in listOf("Чек","Receipt") -> L("Подтверждение покупки", "Proof of purchase")
            type.contains("водительск",true) || type == "Driving licence" -> L("Подтверждает право управления транспортом", "Records driving privileges")
            else -> lines.firstOrNull { it.length in 28..145 && it != title && readable(it) &&
                it.count(Char::isWhitespace)>=4 && it.none(Char::isDigit) }.orEmpty().ifBlank { title }
        }
        val description = listOfNotNull(purpose.takeIf { it.isNotBlank() },
            money?.let { "%.2f ₽".format(it/100.0) },
            expiry?.let { (if (kind==Kind.PAYMENT) L("оплатить до ", "due ") else L("до ", "until ")) + it }
        ).joinToString(" · ")
        if (lines.none(::readable)) warnings += L("Мало текста. Повторите снимок без бликов.", "Too little readable text. Retake without glare.")
        val fields = initial.copy(kind=kind, type=type, title=title, number=number, holder=holder,
            date=date, dueDate=expiry, amountKop=money, counterparty=party,
            paid=if (rule?.kind==Kind.PAYMENT) false else initial.paid,
            extra=initial.extra.filter { (_,v) -> readable(v) || v.matches(Regex("""[\d. -]{3,16}""")) })
        return Report(fields,description,sources,warnings)
    }
}

fun validatedProposal(raw: String, text: String): Proposal? {
    val p = runCatching { Json { ignoreUnknownKeys=true }.decodeFromString<Proposal>(
        raw.substring(raw.indexOf('{'),raw.lastIndexOf('}')+1)) }.getOrNull() ?: return null
    val body = text.replace(Regex("\\s+")," ")
    fun quote(s:String) = s.isNotBlank() && s.length<=90 && body.contains(s,true) && DocumentReader.readable(s)
    val clean = Proposal(
        title=p.title.takeIf(::quote).orEmpty(),
        holder=p.holder.takeIf(::quote).orEmpty(),
        number=p.number.takeIf { it.matches(Regex("""[A-Za-zА-Яа-я0-9 /-]{2,36}""")) && it.any(Char::isDigit) &&
            Regex("""(?<![\p{L}\d])${Regex.escape(it)}(?![\p{L}\d])""").containsMatchIn(body) }.orEmpty(),
        summary=p.summary.takeIf { it.length<=240 && DocumentReader.readable(it) && !it.contains("://") &&
            Regex("""\d+""").findAll(it).all { n -> body.contains(n.value) } }.orEmpty())
    return clean.takeUnless { it==Proposal() }
}
