package app.sobran.data

import org.junit.Assert.*
import org.junit.Test

class DocumentReaderTest {
    @Test fun invoice() {
        val x=DocumentReader.analyse("Tax ID 1234567890\nInvoice No. AX-77\nInvoice date: 04.03.2026\nDue date: 05.04.2026\nTotal due: 1 234,56 RUB")
        assertEquals("AX-77",x.fields.number)
        assertEquals("2026-03-04",x.fields.date)
        assertEquals("2026-04-05",x.fields.dueDate)
        assertEquals(123456L,x.fields.amountKop)
        assertTrue(x.sources.containsKey("number"))
    }
    @Test fun conflict() {
        val x=DocumentReader.analyse("Договор аренды\nНомер: 5544\nНомер: 6633")
        assertEquals("",x.fields.number)
        assertTrue(x.issues.isNotEmpty())
        assertEquals(Kind.CONTRACT,x.fields.kind)
    }
    @Test fun passport() {
        val x=DocumentReader.analyse("ПАСПОРТ РФ\nДата рождения 02.03.1980\nДата выдачи 04.05.2025\n45 11\n123456")
        assertEquals("45 11 123456",x.fields.number)
        assertEquals("2025-05-04",x.fields.date)
        assertNull(x.fields.dueDate)
    }
    @Test fun noise() {
        val x=DocumentReader.analyse("!!!!\n@@@\nБББББББББ")
        assertTrue(x.issues.isNotEmpty())
        assertEquals("",x.fields.title)
    }
    @Test fun unsupportedClaims() {
        val p=validatedProposal("""{"number":"441","title":"Invoice","holder":"Invented Name","summary":"Payment of 913 RUB"}""","Invoice 4412")
        assertEquals(Proposal(title="Invoice"),p)
        assertNull(validatedProposal("invalid",""))
    }
}
