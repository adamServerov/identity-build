package app.sobran.data

/** Keep registration numbers separate from the printed credential number. */
internal object Diploma {
    private fun rx(s:String)=Regex(s,RegexOption.IGNORE_CASE)
    private val heading=rx("""^(диплом(?:\s+(?:бакалавра|магистра|специалиста|о профессиональной переподготовке|о высшем образовании))?|(?:bachelor's |master's )?diploma)(?!\p{L})""")
    private val college=rx("университет|институт|академи[яи]|колледж|техникум|university|college|academy|institute")
    private val recipient=rx("""^(?:получатель|фио|выдан[ао]?|вручен|присужд[её]н|awarded to|issued to|recipient|presented to|name|настоящий диплом свидетельствует о том,? что)(?!\p{L})""")
    private val issuer=rx("""^(?:кем выдан|выдано организацией|учебное заведение|issued by|issuer)(?!\p{L})""")
    private val serial=rx("""(?<!\d)(?:серия\s*[:№]?\s*)?(\d{6}|[А-ЯA-Z]{2,4})\s*(?:№|номер|no\.?|#)?\s*([0-9]{6,8})(?!\d)""")
    private val number=rx("""^(?:номер(?: диплома)?|number|diploma no\.?|№|serial number)[: №#]*([\p{L}\d/-]{4,24})$""")
    private val name=Regex("""(?:[А-ЯЁ][а-яёА-ЯЁ-]+|[A-Z][a-zA-Z'-]+)(?: (?:[А-ЯЁ][а-яёА-ЯЁ-]+|[A-Z][a-zA-Z'-]+)){1,4}""")
    fun read(lines:List<String>): DocumentReader.Report? {
        val head=lines.take(24).firstOrNull { heading.containsMatchIn(it) && it.length<90 } ?: return null
        val title=heading.find(head)!!.value.lowercase().replaceFirstChar { it.uppercase() }
        val sources=linkedMapOf("title" to head)
        val warnings=mutableListOf<String>()
        fun choose(key:String, values:List<Pair<String,String>>):String {
            val options=values.distinctBy { it.first.lowercase() }
            if(options.size>1) warnings+=L("Проверьте разные значения","Check conflicting values")+" · "+key
            val v=options.singleOrNull() ?: return ""
            sources[key]=v.second.take(160)
            return v.first
        }
        fun labelled(label:Regex)=lines.mapIndexedNotNull { i,l ->
            val m=label.find(l) ?: return@mapIndexedNotNull null
            val v=l.drop(m.value.length).trim(' ',':','-','—',',').ifBlank { lines.getOrNull(i+1).orEmpty() }
            v to if(l.contains(v)) l else "$l $v"
        }
        fun person(v:String)=name.matches(v) && DocumentReader.readable(v) && !college.containsMatchIn(v) &&
            !rx("диплом|серия|номер|выдачи|директор|ректор|подпись|degree|diploma|issued").containsMatchIn(v)
        val names=labelled(recipient).filter { person(it.first) }.ifEmpty {
            lines.filter { person(it) && rx("(вич|вна|ична|оглы|кызы)$").containsMatchIn(it) }.map { it to it }
        }
        val holder=choose("holder",names)
        val org=choose("counterparty",labelled(issuer).ifEmpty {
            lines.take(20).filter { college.containsMatchIn(it) }.map { it to it }
        }.filter { it.first.length in 4..140 && DocumentReader.readable(it.first) })
        val ids=lines.mapIndexedNotNull { i,l ->
            if(l.contains("регистрац",true)) return@mapIndexedNotNull null
            val block=if(l.matches(rx("""(?:серия\s*)?\d{6}"""))) "$l "+lines.getOrNull(i+1).orEmpty() else l
            val m=serial.find(block)
            val id=if(m!=null && (m.groupValues[1].all(Char::isDigit) || "№" in block || block.contains("серия",true)))
                m.groupValues[1]+" "+m.groupValues[2] else number.matchEntire(l)?.groupValues?.get(1)
            id?.takeIf { it.any(Char::isDigit) }?.let { it to block }
        }
        val num=choose("number",ids.filter { " " in it.first }.ifEmpty { ids })
        val date=choose("date",lines.mapIndexedNotNull { i,l ->
            if(!rx("выдачи|issue date|date of issue|awarded on").containsMatchIn(l)) return@mapIndexedNotNull null
            val block=if(l.none(Char::isDigit)) "$l "+lines.getOrNull(i+1).orEmpty() else l
            DocParse.dates(block).singleOrNull()?.let { it.toString() to block }
        })
        if(holder.isBlank() || num.isBlank() || org.isBlank()) warnings+=L("Сверьте реквизиты диплома с оригиналом","Check missing diploma details against the original")
        return DocumentReader.Report(DocParse.Result(kind=Kind.DOCUMENT,type=title,title=title,holder=holder,
            counterparty=org,number=num,date=date.ifBlank { null }),listOf(title,holder,org).filter { it.isNotBlank() }.joinToString(" · "),sources,warnings)
    }
}
