package app.sobran.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Texts as Tesseract really read them from test photos (clean and raw, with its misreadings). */
class DocParseTest {
    private val today = LocalDate.of(2026, 12, 8)
    private fun p(s: String) = DocParse.parse(s.trimIndent(), today)

    @Test fun readPassportClean() {
        val r = p("""
РОССИЙСКАЯ ФЕДЕРАЦИЯ
Паспорт выдан ГУ МВД РОССИИ ПО Г. МОСКВЕ
Дата выдачи 20.05.2015
Код подразделения 770-001
Фамилия ПЕТРОВА
имя АННА
отчество СЕРГЕЕВНА
ФОТО Пол ЖЕН.
Дета рождения 12.05.1990
Место рождения ГОР. КАЗАНЬ
PNRUSPETROVA<<ANNA<SERGEEVNA<<<<<<<<<<<<<<<<
4511234569RUS9005123F<<<<<<<5150520770001<3
45 15 123456
45 15 123456
""")
        assertEquals(Kind.DOCUMENT, r.kind)
        assertEquals("45 15 123456", r.number)
        assertEquals("Петрова Анна Сергеевна", r.holder)
        assertEquals("2015-05-20", r.date)
        assertEquals("2035-05-12", r.dueDate)
        assertEquals("ГУ МВД РОССИИ ПО Г. МОСКВЕ", r.counterparty)
    }

    @Test fun readPassportRaw() {
        val r = p("""
Паспорт выдан
Дата выдачи
Код подразделения
MOTO
PNRUSPETROVA<<ANNA<SERGEEVNA<<<<<<<<<<<<<<<<
4511234569RUS9005123F<<<<<<<5150520770001<3
РОССИЙСКАЯ ФЕДЕРАЦИЯ
ГУ МВД РОССИИ ПО Г. МОСКВЕ
20.05.2015
770-001
Фамилия ПЕТРОВА
Имя АННА
Отчество СЕРГЕЕВНА
Пол ЖЕН.
Дата рождения 12.05.1990
Место рожденя ГОР. КАЗАНЬ
45 15 123456
45 15 123456
""")
        assertEquals("45 15 123456", r.number)
        assertEquals("Петрова Анна Сергеевна", r.holder)
        assertEquals("2015-05-20", r.date)
    }

    @Test fun readPassportNoisy() {
        val r = p("""
| РОССИЙСКАЯ ФЕДЕРАЦИЯ
Паспорт выдан ОТДЕЛОМ УФМС РОССИИ
ПО РЕСП. ТАТАРСТАН В ГОР. КАЗАНИ
Дата выдачи 2О.05.2О15 Код подразделения 16О-005
Фемилия ПЕТРОВА
Имя АННА
Отчество СЕРГЕЕВНА
Дота рождения 12.05.1990
PNRUSPETROVA«<ANNA<SERGEEVNA««<<<<<<<<<<<<<<
4511234569RUS9005123F<<<<<<<5150520160005<3
""")
        assertEquals("45 15 123456", r.number)
        assertEquals("Петрова Анна Сергеевна", r.holder)
        assertEquals("2015-05-20", r.date)
    }

    @Test fun readForeign() {
        val r = p("""
РОССИЙСКАЯ ФЕДЕРАЦИЯ/RUSSIAN FEDERATION
ПАСПОРТ/PASSPORT
Фамилия/Surname ПЕТРОВА/PETROVA
Дата выдачи/Date of issue 14.07.2022
P<RUSPETROVA<<ANNA<<<<<<<<<<<<<<<<<<<<<<<<<<
7512345671RUS9005125F3207141<<<<<<<<<<<<<<04
""")
        assertEquals("Заграничный паспорт", r.type)
        assertEquals("75 1234567", r.number)
        assertEquals("2032-07-14", r.dueDate)
    }

    @Test fun readLicenceClean() {
        val r = p("""
ВОДИТЕЛЬСКОЕ УДОСТОВЕРЕНИЕ
RUS ОБРАЗЕЦ
1. ПЕТРОВА
PETROVA
2. АННА СЕРГЕЕВНА
ANNA SERGEEVNA
12.05.1990
Г. КАЗАНЬ
4a) 10.06.2020 4b) 10.06.2030
4с) ГИБДД 1601
5. 99 12 345678
8. РЕСПУБЛИКА ТАТАРСТАН
""")
        assertEquals("Водительское удостоверение", r.type)
        assertEquals("99 12 345678", r.number)
        assertEquals("Петрова Анна Сергеевна", r.holder)
        assertEquals("2020-06-10", r.date)
        assertEquals("2030-06-10", r.dueDate)
    }

    @Test fun readLicenceRaw() {
        val r = p("""
ВОДИТЕЛЬСКОЕ УДОСТОВЕРЕНИЕ
RUS ОБРАЗЕЦ
1. ПЕТРОВА
PETROVA
2. АННА СЕРГЕЕВНА
ANNA SERGEEVNA
3. 12.05.1990
Г. КАЗАНЬ
4a) 10.06.2020 4b) 10.06.2030
4c) ГИБДД 1601
5. 99 12 345678
8. РЕСПУБЛИКА ТАТАРСТАН
""")
        assertEquals("99 12 345678", r.number)
        assertEquals("2030-06-10", r.dueDate)
    }

    @Test fun readContractClean() {
        val r = p("""
ДОГОВОР ОКАЗАНИЯ УСЛУГ № 47/2026
г. Москва 01 марта 2026 г.
ООО «Ремстрой-Сервис», именуемое в дальнейшем «Исполнитель», в лице
генерального директора Смирнова Олега Викторовича, с одной стороны, и
Петрова Анна Сергеевна, именуемая в дальнейшем «Заказчик», с другой стороны,
заключили настоящий договор о нижеследующем:
1. Исполнитель обязуется выполнить ремонт ванной комнаты.
2. Стоимость работ составляет 185 000,00 руб, (сто восемьдесят пять тысяч).
3. Срок выполнения работ: до 15.04.2026.
4. Договор действует до 31.12.2026.
Заказчик: Петрова А. С. Исполнитель: Смирнов О. В.
""")
        assertEquals(Kind.CONTRACT, r.kind)
        assertEquals("Договор оказания услуг № 47/2026", r.title)
        assertEquals("47/2026", r.number)
        assertEquals("ООО «Ремстрой-Сервис»", r.counterparty)
        assertEquals("Петрова Анна Сергеевна", r.holder)
        assertEquals("2026-03-01", r.date)
        assertEquals("2026-12-31", r.dueDate)
        assertEquals(18500000L, r.amountKop)
    }

    @Test fun readContractRaw() {
        val r = p("""
ДОГОВОР ОКАЗАНИЯ УСЛУГ № 47/2026
г. Москва 01 марта 2026 г.
000 «Ремстрой-Сервис», именуемое в дальнейшем «Исполнитель», в лице
генерального директора Смирнова Олега Викторовича, с одной стороны, и
Петрова Анна Сергеевна, именуемая в дальнейшем «Заказчик», с другой стороны,
заключили настоящий договор о нижеследующем:
1. Исполнитель обязуется выполнить ремонт ванной комнаты.
2. Стоимость работ составляет 185 000,00 руб. (сто восемьдесят пять тысяч).
3. Срок выполнения работ: до 15.04.2026.
4. Договор действует до 31.12.2026.
Заказчик: Петрова А. С. Исполнитель: Смирнов О. В.
""")
        assertEquals("47/2026", r.number)
        assertEquals(18500000L, r.amountKop)
    }

    @Test fun readReceiptClean() {
        val r = p("""
ООО "ЛЕНТА"
г. Казань, ул. Ленина, 5
КАССОВЫЙ ЧЕК
ПРИХОД
Молоко 3,2% 1n 2 x 89.90
Хлеб Бородинский «54.00
Кофе молотый 250r =449.00
ИТОГ „682.80
НАЛИЧНЫМИ -0.00
ЭЛЕКТРОННЫМИ =682.80
08.12.2026 14:32
OH 7380440700123456
ФД 45123 oN 3912345678
""")
        assertEquals(Kind.WARRANTY, r.kind)
        assertEquals("Чек «Лента» от 08.12.2026", r.title)
        assertEquals("2026-12-08", r.date)
        assertEquals(68280L, r.amountKop)
    }

    @Test fun readReceiptRaw() {
        val r = p("""
000 "ЛЕНТА"
г. Казань, ул. Ленина, 5
КАССОВЫЙ ЧЕК
ПРИХОД
Молоко 3,2% 1л
=179.80
Хлеб Бородинский
Кофе молотый 250г
итог
НАЛИЧНЫМИ
ЭЛЕКТРОННЫМИ
08.12.2026 14:32
ФН 7380440700123456
ФД 45123 on 3912345678
""")
        assertEquals("Лента", r.counterparty)
        assertEquals("2026-12-08", r.date)
    }

    @Test fun readSnils() {
        val r = p("""
СТРАХОВОЕ СВИДЕТЕЛЬСТВО
ОБЯЗАТЕЛЬНОГО ПЕНСИОННОГО СТРАХОВАНИЯ
112-233-445 95
Ф.И.О. ПЕТРОВА АННА СЕРГЕЕВНА
Дата и место рождения 12 мая 1990 года, г. Казань
Дата регистрации 03.09.2008
""")
        assertEquals("СНИЛС", r.type)
        assertEquals("112-233-445 95", r.number)
        assertEquals("Петрова Анна Сергеевна", r.holder)
    }

    @Test fun readOms() {
        val r = p("""
ПОЛИС
обязательного медицинского страхования
№ 1234 5678 9012 3456
Петрова Анна Сергеевна
Дата рождения 12.05.1990
АО «Страховая компания СОГАЗ-Мед»
Дата выдачи 15.02.2021
""")
        assertEquals("Полис ОМС", r.type)
        assertEquals("1234567890123456", r.number)
        assertEquals("Петрова Анна Сергеевна", r.holder)
    }

    @Test fun readBill() {
        val r = p("""
ЕДИНЫЙ ПЛАТЕЖНЫЙ ДОКУМЕНТ
за ноябрь 2026
Плательщик: Петрова Анна Сергеевна
Лицевой счет 4500123987
Получатель: ООО «УК Комфорт»
Оплатить до 10.12.2026
Итого к оплате: 6 742,15 руб.
""")
        assertEquals(Kind.PAYMENT, r.kind)
        assertEquals(674215L, r.amountKop)
        assertEquals("2026-12-10", r.dueDate)
        assertEquals(false, r.paid)
    }

    @Test fun readBirth() {
        val r = p("""
СВИДЕТЕЛЬСТВО О РОЖДЕНИИ
Петров Иван Сергеевич
родился(лась) 02.03.2018
Место государственной регистрации отдел ЗАГС г. Казани
Дата выдачи 10.03.2018
II-КБ № 654321
""")
        assertEquals("II-КБ № 654321", r.number)
        assertEquals("Петров Иван Сергеевич", r.holder)
    }

    @Test fun fillsOnlyEmptyFields() {
        val r = Rec(id = "1", kind = Kind.DOCUMENT, title = "Мой паспорт", number = "11 11 111111")
        val (n, keys) = DocParse.applyTo(r, DocParse.Result(kind = Kind.DOCUMENT, title = "Паспорт РФ", number = "45 15 123456", date = "2015-05-20"))
        assertEquals("Мой паспорт", n.title)
        assertEquals("11 11 111111", n.number)
        assertEquals("2015-05-20", n.date)
        assertEquals(setOf("date"), keys)
    }

    @Test fun cleanDropsNoise() {
        val w = { t: String, c: Float -> OcrClean.Word(t, c) }
        val lines = OcrClean.lines(listOf(
            listOf(w("ОИ", 20f)),
            listOf(w("|", 40f), w("Фамилия", 92f), w("ПЕТРОВА", 95f)),
            listOf(w("™", 30f), w("]", 30f)),
            listOf(w("000", 80f), w("\"ЛЕНТА\"", 85f)),
        ))
        assertEquals(listOf("Фамилия ПЕТРОВА", "ООО \"ЛЕНТА\""), lines)
    }

    @Test fun readReconciliationAct() {
        val r = p("""
ООО «Вектор»
АКТ СВЕРКИ РАСЧЕТОВ
между ООО «Вектор» и ООО «Ромашка»
по состоянию на 30.11.2026
Сальдо на конец периода 125 400,00 руб.
""")
        assertEquals(Kind.DOCUMENT, r.kind)
        assertEquals("Акт сверки расчетов", r.title)
        assertEquals("ООО «Ромашка»", r.counterparty)
        assertEquals("2026-11-30", r.date)
        assertEquals(12540000L, r.amountKop)
    }

    @Test fun titleFromUnknownDocumentNotLetterhead() {
        val r = p("""
ООО «Вектор»
ДОВЕРЕННОСТЬ № 15
г. Москва 12.10.2026
Настоящей доверенностью ООО «Вектор» уполномочивает сотрудника получить товарно-материальные ценности.
""")
        assertEquals("Доверенность № 15", r.title)
    }

    @Test fun passportGarbageNameIsNotWritten() {
        val r = p("""
Паспорт выдан ГУ МВД РОССИИ ПО Г. МОСКВЕ
Дата выдачи 20.05.2015
Код подразделения 770-001
Фамилия ЬЫЪЭХЮ
имя АННА
отчество СЕРГЕЕВНА
""")
        assertEquals("Анна Сергеевна", r.holder)
    }

    @Test fun namePlausibility() {
        assertTrue(DocParse.plausibleName("Петрова"))
        assertTrue(DocParse.plausibleName("Анна-Мария"))
        assertTrue(DocParse.plausibleName("ПЕТРОВ"))
        assertFalse(DocParse.plausibleName("ЬЫЪЭХЮ"))
        assertFalse(DocParse.plausibleName("Пetrov"))
        assertFalse(DocParse.plausibleName("ФеМиЛиЯ"))
        assertFalse(DocParse.plausibleName("Ж4р"))
    }
}
