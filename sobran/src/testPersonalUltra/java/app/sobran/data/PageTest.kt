package app.sobran.data
import org.junit.Test
import org.junit.Assert.*

class PageTest {
    @Test fun compareModels() {
        val pages=javaClass.getResourceAsStream("/pages.tsv")!!.bufferedReader().readLines()
        assertEquals(50,pages.size)
        for(model in 5..6) {
            var total=0
            var correct=0
            var filled=0
            val misses=mutableListOf<String>()
            pages.forEachIndexed { index,line ->
                val row=line.split('\t')
                val parsed=DocumentReader.analyse(OcrClean.text(row[model].replace('|','\n')).joinToString("\n")).fields
                listOf(parsed.title,parsed.holder,parsed.counterparty,parsed.number,parsed.date.orEmpty()).forEachIndexed { j,v ->
                    if(row[j].isNotEmpty()) {
                        total++
                        if(v.isNotEmpty()) filled++
                        if(v.equals(row[j],true)) correct++ else misses.add("$index/$j=$v")
                    }
                }
            }
            println("model $model: $correct correct, $filled filled of $total. $misses")
            assertTrue(misses.toString(),correct>=total*.90 && correct>=filled*.95)
        }
    }
    @Test fun ambiguousDiploma() {
        val x=DocumentReader.analyse("Диплом магистра\nРегистрационный номер 123456\nПолучатель: Иванов Иван Иванович\nФИО: Орлов Пётр Сергеевич")
        assertTrue(x.fields.holder.isBlank() && x.fields.number.isBlank())
        assertTrue(x.issues.isNotEmpty())
    }
}
