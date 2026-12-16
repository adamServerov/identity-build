package app.sobran.ultra

import android.content.Context
import java.io.File

/** Standard Sobran: no text recognition, no widget. Sobran Ultra has the real versions in src/ultra. */
object Ocr {
    const val AVAILABLE = false
    fun recognize(ctx: Context, f: File, mime: String, maxPages: Int = 5, passport: Boolean = false): String = ""
}

object UltraHooks {
    fun storeChanged(ctx: Context) {}
}
