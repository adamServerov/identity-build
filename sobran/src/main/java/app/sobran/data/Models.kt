package app.sobran.data

import kotlinx.serialization.Serializable

@Serializable
enum class Kind(private val ruL: String, private val enL: String, private val ruM: String, private val enM: String, private val ruH: String, private val enH: String) {
    DOCUMENT("Документ", "Document", "Документы", "Documents", "Паспорт, СНИЛС, свидетельство, справка, полис", "Passport, ID, certificate, policy"),
    CONTRACT("Договор", "Contract", "Договоры и основания", "Contracts and bases", "То, из-за чего вы платите: договор, уведомление, решение", "What makes you pay: a contract, a notice, a decision"),
    PAYMENT("Платёж", "Payment", "Платежи", "Payments", "Квитанция, чек об оплате, счёт к оплате", "Receipt, proof of payment, bill to pay"),
    WARRANTY("Гарантия", "Warranty", "Гарантии и чеки", "Warranties and receipts", "Чек на покупку, гарантийный талон, заказ-наряд", "Purchase receipt, warranty card, work order"),
    THING("Вещь", "Item", "Вещи", "Items", "То, что у вас есть и что стоит учитывать", "Something you own and want to keep track of");

    val ru: String get() = L(ruL, enL)
    val ruMany: String get() = L(ruM, enM)
    val hint: String get() = L(ruH, enH)
}

@Serializable
enum class Repeat(private val ruL: String, private val enL: String, val months: Int) {
    NONE("Разово", "One-off", 0),
    MONTHLY("Каждый месяц", "Monthly", 1),
    QUARTERLY("Раз в квартал", "Quarterly", 3),
    HALF_YEAR("Раз в полгода", "Every 6 months", 6),
    YEARLY("Раз в год", "Yearly", 12);

    val ru: String get() = L(ruL, enL)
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
    /** Ultra: text recognised in the scans (searchable). */
    val ocr: String = "",
    val holder: String = "",
    val scanDescription: String = "",
    val scanSources: Map<String,String> = emptyMap(),
    val scanIssues: List<String> = emptyList(),
    val scanType: String = "",
    /** Ultra: who has this thing right now, and since when. */
    val lentTo: String = "",
    val lentSince: String? = null,
    /** Ultra: private record, shown only after unlocking. */
    val hidden: Boolean = false,
    /** When this was last edited, epoch ms (newest edit wins when the computer syncs). */
    val upd: Long = 0,
)

@Serializable
enum class PlaceKind(private val ruL: String, private val enL: String) {
    ROOM("Комната", "Room"),
    FURNITURE("Шкаф / мебель", "Wardrobe / furniture"),
    SHELF("Полка", "Shelf"),
    DRAWER("Ящик", "Drawer"),
    BOX("Коробка", "Box"),
    FOLDER("Папка с документами", "Document folder"),
    OTHER("Другое", "Other");

    val ru: String get() = L(ruL, enL)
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
    /** When this was last edited, epoch ms (newest edit wins when the computer syncs). */
    val upd: Long = 0,
)

@Serializable
data class Settings(
    val remindersOn: Boolean = true,
    val expiryWarnDays: Int = 30,
    /** "ru", "en" or "" (the build's default). */
    val language: String = "",
    /** Ultra: app lock with fingerprint / face, PIN as a fallback (SHA-256 of the PIN). */
    val lockOn: Boolean = false,
    val lockPin: String = "",
    /** Ultra: the first-run introduction was shown. */
    val onboarded: Boolean = false,
    /** Sobran Pro licence key (signed; checked offline). */
    val license: String = "",
)

/** Ultra: a weekly review (Sunday). */
@Serializable
data class Review(val weekEnd: String, val good: String = "", val improve: String = "", val focus: String = "", val upd: Long = 0)

@Serializable
data class Store(
    val version: Int = 1,
    val records: List<Rec> = emptyList(),
    val categories: List<String> = Defaults.categories,
    val places: List<Place> = emptyList(),
    val settings: Settings = Settings(),
    // ----- tracker -----
    val habits: List<Habit> = Defaults.habits,
    val journalImported: Boolean = false,
    val journalRevision: Int = 0,
    val habitHistory: Map<String, List<Habit>> = emptyMap(),
    val days: List<Day> = emptyList(),
    val missions: List<Mission> = emptyList(),
    val rules: List<String> = Defaults.rules,
    val tracker: TrackerSettings = TrackerSettings(),
    val reviews: List<Review> = emptyList(),
)

object Defaults {
    /** Stored decisions are always the Russian words; [decisionLabel] shows them in the current language. */
    val decisions = listOf("Оставить", "Отдать", "Продать", "Выбросить")
    private val decisionsEn = mapOf("Оставить" to "Keep", "Отдать" to "Give away", "Продать" to "Sell", "Выбросить" to "Throw away")
    fun decisionLabel(d: String): String = if (I18n.en) decisionsEn[d] ?: d else d

    val habits: List<Habit> get() = if (I18n.en) listOf(
        Habit("h_wake", "Wake up on time", HabitType.ANCHOR),
        Habit("h_sport", "Sport 15 min", HabitType.ANCHOR, allowRest = true, minutes = 15),
        Habit("h_skill", "Main skill 30 min", HabitType.CORE, minutes = 30, countsFocus = true),
        Habit("h_read", "Reading 20 min", HabitType.CORE, lightOk = true, minutes = 20),
        Habit("h_lang", "Foreign language 15 min", HabitType.CORE, lightOk = true, minutes = 15),
    ) else listOf(
        Habit("h_wake", "Подъём вовремя", HabitType.ANCHOR),
        Habit("h_sport", "Спорт 15 минут", HabitType.ANCHOR, allowRest = true, minutes = 15),
        Habit("h_skill", "Главный навык 30 минут", HabitType.CORE, minutes = 30, countsFocus = true),
        Habit("h_read", "Чтение 20 минут", HabitType.CORE, lightOk = true, minutes = 20),
        Habit("h_lang", "Иностранный язык 15 минут", HabitType.CORE, lightOk = true, minutes = 15),
    )

    val rules: List<String> get() = if (I18n.en) listOf(
        "Anchors are the base of the day: without them the day is Red. Everything else can be caught up.",
        "Green day: all anchors and all tasks. Blue: the anchors are done. Red: an anchor was missed.",
        "If a Blue day missed exactly one task and the next day is Green, it becomes Green too.",
        "A Neutral day is declared in the morning: it isn't scored and doesn't break the streak.",
        "Light day (no computer, travelling): only the tasks marked «also on a light day» are needed.",
        "Rest counts for sport, but no more than 3 times in any 7 days. Being sick always counts.",
        "Focus time above the plan pays back shortfalls, but only from the last 7 days.",
        "A mission is won when 5 of 7 days are not Red and 70% of the objectives are done.",
        "Rules don't change in the middle of a mission, only between missions.",
    ) else listOf(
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

    val categories: List<String> get() = if (I18n.en) listOf(
        "Utilities and bills", "Taxes and fees", "Car", "Home and property", "Health", "Electronics and purchases",
        "Bank and loans", "Insurance", "Personal documents", "Work", "Education", "Family and children", "Other",
    ) else listOf(
        "ЖКХ и коммунальные услуги", "Налоги и госпошлины", "Автомобиль", "Дом и недвижимость", "Здоровье",
        "Техника и покупки", "Банк и кредиты", "Страхование", "Личные документы", "Работа", "Образование",
        "Семья и дети", "Прочее",
    )
}

/**
 * Switching the language also renames the texts the app created itself (built-in sections,
 * default tasks and rules, "Focus", "Mission N"). Anything the user typed stays as it was.
 */
object LangSwap {
    private fun <T> both(get: () -> T): Pair<T, T> {
        val old = I18n.en
        try {
            I18n.en = false; val ru = get()
            I18n.en = true; val en = get()
            return ru to en
        } finally { I18n.en = old }
    }

    fun apply(s: Store, toEn: Boolean): Store {
        val map = HashMap<String, String>()
        fun add(ru: List<String>, en: List<String>) = ru.zip(en).forEach { (r, e) -> if (toEn) map[r] = e else map[e] = r }
        both { Defaults.categories }.let { add(it.first, it.second) }
        both { Defaults.rules }.let { add(it.first, it.second) }
        both { Defaults.habits.map { h -> h.name } }.let { add(it.first, it.second) }
        add(listOf("Фокус"), listOf("Focus"))
        fun t(x: String) = map[x] ?: x
        val mission = if (toEn) Regex("^Миссия (\\d+)$") else Regex("^Mission (\\d+)$")
        fun tm(x: String) = mission.find(x)?.let { (if (toEn) "Mission " else "Миссия ") + it.groupValues[1] } ?: x
        return s.copy(
            categories = s.categories.map(::t).distinct(),
            records = s.records.map { r -> if (map.containsKey(r.category)) r.copy(category = t(r.category)) else r },
            rules = s.rules.map(::t),
            habits = s.habits.map { h -> if (map.containsKey(h.name)) h.copy(name = t(h.name)) else h },
            missions = s.missions.map { m -> tm(m.name).let { n -> if (n != m.name) m.copy(name = n) else m } },
            tracker = s.tracker.copy(focusName = t(s.tracker.focusName)),
        )
    }
}
