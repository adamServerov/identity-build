package app.sobran.data

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ScanFieldsTest {
    private fun scan(text: String) = ScanFields.parse(text.trimIndent(), LocalDate.of(2026, 1, 1))

    @Test fun splitSeriesAndMixedAlphabet() {
        val result = scan("""
            ПACПOPT РФ
            Фамилия ПЕТРOВА
            Имя АННА
            Отчество СЕРГЕЕВНА
            Серия 45 15
            Номер 123 456
            Дата выдачи 02.03.2020
            Дата рождения 01.01.1990
        """)
        assertEquals("Паспорт РФ", result.title)
        assertEquals("45 15 123456", result.number)
        assertEquals("Петрова Анна Сергеевна", result.holder)
        assertEquals("2020-03-02", result.date)
        val (r, keys) = DocParse.applyTo(Rec("test"), result)
        assertEquals(result.holder, r.holder)
        assertTrue(keys.containsAll(listOf("title", "holder", "number")))
        assertEquals("Manual", DocParse.applyTo(r.copy(holder = "Manual"), result).first.holder)
    }

    @Test fun passportWithoutIssueLabel() {
        val r = scan("ПАСПОРТ РФ\nФИО: Иванов Иван Иванович\n45 1О № 123456\nДата рождения 09.09.1991")
        assertEquals("45 10 123456", r.number)
        assertEquals("Иванов Иван Иванович", r.holder)
        assertNull(r.date)
    }

    @Test fun contract() {
        val r = scan("CONTRACT No. AB-47\nCustomer: Alice Brown\nValid until 30.12.2030\nSigned 11.02.2024\nTotal 12 300.50 RUB")
        assertEquals(Kind.CONTRACT, r.kind)
        assertEquals("AB-47", r.number)
        assertEquals("Alice Brown", r.holder)
        assertEquals("2024-02-11", r.date)
        assertEquals("2030-12-30", r.dueDate)
        assertEquals(1230050L, r.amountKop)
    }

    @Test fun simpleReceipt() {
        val r = scan("ЧЕК\n22.12.2025\nИТОГО 1 054,20 ₽")
        assertEquals("Чек от 22.12.2025", r.title)
        assertEquals(105420L, r.amountKop)
    }

    @Test fun cleanupPreservesNumbersAndMachineLines() {
        val mrz = "PNRUSIVANOV<<IVAN<<<<<<<<<<<<<<<<<<<<<<"
        assertEquals(listOf("№ АА-213", "ИТОГО 500 ₽", mrz),
            OcrClean.text("!!!\n№ АА-213\nИТОГО  ◆   あ  500 ₽\n$mrz"))
        assertNull(ScanFields.passportNumber("Дата 31.12.2020 Код 123-456"))
    }

    @Test fun englishPassportDoesNotUseBirthAsIssueDate() {
        val r = scan("""
            PASSPORT No. X1234567
            Surname BROWN
            Given names ALICE
            Date of birth 21.01.1990
            Date of issue 04.03.2022
            Valid until 04.03.2032
        """)
        assertEquals("Passport", r.title)
        assertEquals("Alice Brown", r.holder)
        assertEquals("X1234567", r.number)
        assertEquals("2022-03-04", r.date)
        assertEquals("2032-03-04", r.dueDate)
    }

    @Test fun labelledHolderAndExplicitExpiry() {
        val r = scan("""
            СВИДЕТЕЛЬСТВО № А-123
            Владелец
            Анна Петрова
            12.08.2022
            Действителен до 22.09.2025
        """)
        assertEquals("Анна Петрова", r.holder)
        assertEquals("2022-08-12", r.date)
        assertEquals("2025-09-22", r.dueDate)
    }
}
