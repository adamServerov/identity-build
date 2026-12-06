package app.sobran.data

import kotlinx.serialization.Serializable

@Serializable
enum class Kind(val ru: String, val ruMany: String, val hint: String) {
    DOCUMENT("Документ", "Документы", "Паспорт, СНИЛС, свидетельство, справка, полис"),
    CONTRACT("Договор", "Договоры и основания", "То, из-за чего вы платите: договор, уведомление, решение"),
    PAYMENT("Платёж", "Платежи", "Квитанция, чек об оплате, счёт к оплате"),
    WARRANTY("Гарантия", "Гарантии и чеки", "Чек на покупку, гарантийный талон, заказ-наряд"),
    THING("Вещь", "Вещи", "То, что у вас есть и что стоит учитывать"),
}

@Serializable
enum class Repeat(val ru: String, val months: Int) {
    NONE("Разово", 0),
    MONTHLY("Каждый месяц", 1),
    QUARTERLY("Раз в квартал", 3),
    HALF_YEAR("Раз в полгода", 6),
    YEARLY("Раз в год", 12),
}

/** A file attached to a record. [path] is relative to the app's files folder. */
@Serializable
data class Attachment(
    val path: String,
    val name: String,
    val mime: String,
    val added: String,
)

/** One entry: a document, contract, payment, warranty or thing. Dates are ISO (yyyy-MM-dd). */
@Serializable
data class Rec(
    val id: String,
    val kind: Kind = Kind.DOCUMENT,
    val title: String = "",
    val category: String = "",
    /** Date of the document, of the contract, of the payment or of the purchase. */
    val date: String? = null,
    /** Money in kopecks. For a contract: the usual payment amount. */
    val amountKop: Long? = null,
    /** Who issued it / whom you pay / shop or service. */
    val counterparty: String = "",
    /** Document number, contract number or personal account number. */
    val number: String = "",
    /** For payments: the period paid for ("ноябрь 2026", "2025 год"). */
    val period: String = "",
    /** For payments: paid or still to pay. */
    val paid: Boolean = true,
    /** Expiry date, warranty end, "pay by" date, or the contract's next payment date. */
    val dueDate: String? = null,
    val repeat: Repeat = Repeat.NONE,
    val remindDays: Int = 3,
    /** For things and paper originals: where it is kept. */
    val location: String = "",
    /** The physical place where it is kept (see [Place]). */
    val placeId: String? = null,
    /** For things when sorting a room: Оставить / Отдать / Продать / Выбросить. */
    val decision: String = "",
    val links: List<String> = emptyList(),
    val files: List<Attachment> = emptyList(),
    val notes: String = "",
    val archived: Boolean = false,
    val created: String = "",
    val updated: String = "",
)

@Serializable
enum class PlaceKind(val ru: String) {
    ROOM("Комната"),
    FURNITURE("Шкаф / мебель"),
    SHELF("Полка"),
    DRAWER("Ящик"),
    BOX("Коробка"),
    FOLDER("Папка с документами"),
    OTHER("Другое"),
}

/** A physical place: a room, a wardrobe, a shelf, a drawer, a box, a paper folder. Places nest. */
@Serializable
data class Place(
    val id: String,
    val parentId: String? = null,
    val name: String = "",
    val kind: PlaceKind = PlaceKind.OTHER,
    /** The number written on the sticker. */
    val code: String = "",
    val notes: String = "",
)

@Serializable
data class Settings(
    val remindersOn: Boolean = true,
    val expiryWarnDays: Int = 30,
)

@Serializable
data class Store(
    val version: Int = 1,
    val records: List<Rec> = emptyList(),
    val categories: List<String> = Defaults.categories,
    val places: List<Place> = emptyList(),
    val settings: Settings = Settings(),
    // ----- tracker -----
    val habits: List<Habit> = Defaults.habits,
    val days: List<Day> = emptyList(),
    val missions: List<Mission> = emptyList(),
    val rules: List<String> = Defaults.rules,
    val tracker: TrackerSettings = TrackerSettings(),
)

object Defaults {
    val habits = listOf(
        Habit("h_wake", "Подъём вовремя", HabitType.ANCHOR),
        Habit("h_sport", "Спорт 15 минут", HabitType.ANCHOR, allowRest = true),
        Habit("h_skill", "Главный навык 30 минут", HabitType.CORE),
        Habit("h_read", "Чтение 20 минут", HabitType.CORE, lightOk = true),
        Habit("h_lang", "Иностранный язык 15 минут", HabitType.CORE, lightOk = true),
    )
    val rules = listOf(
        "Якоря — основа дня: без них день красный. Остальное можно догнать.",
        "Зелёный день — все якоря и все задачи. Синий — якоря выполнены. Красный — пропущен якорь.",
        "Если в синем дне не хватило одной задачи, а следующий день зелёный — он тоже становится зелёным.",
        "Нейтральный день объявляется утром: он не оценивается и не прерывает серию.",
        "Лёгкий день: без компьютера или в дороге — нужны только задачи с пометкой «и в лёгкий день».",
        "Отдых засчитывает спорт, но не больше 3 раз за любые 7 дней. Болезнь — засчитывает всегда.",
        "Время фокуса сверх плана погашает недобор, но только за последние 7 дней.",
        "Миссия выиграна, если 5 из 7 дней не красные и выполнено 70% целей.",
        "Правила не меняются посреди миссии — только между миссиями.",
    )

    val decisions = listOf("Оставить", "Отдать", "Продать", "Выбросить")

    val categories = listOf(
        "ЖКХ и коммунальные услуги",
        "Налоги и госпошлины",
        "Автомобиль",
        "Дом и недвижимость",
        "Здоровье",
        "Техника и покупки",
        "Банк и кредиты",
        "Страхование",
        "Личные документы",
        "Работа",
        "Образование",
        "Семья и дети",
        "Прочее",
    )
}
