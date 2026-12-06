package app.sobran.data

/** Current interface language. Russian by default; English when chosen (or in the personal build). */
object I18n {
    @Volatile var en: Boolean = false
}

/** Picks the Russian or English text. Both are written side by side in the code. */
fun L(ru: String, en: String): String = if (I18n.en) en else ru
