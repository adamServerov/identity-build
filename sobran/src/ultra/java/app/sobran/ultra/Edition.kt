package app.sobran.ultra

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/** Offline text recognition (Russian + English) with Tesseract. */
object Ocr {
    const val AVAILABLE = true

    /** Tesseract reads its language files from disk: copy them out of the app once. */
    private fun dataDir(ctx: Context): File {
        val base = File(ctx.filesDir, "tess")
        val dir = File(base, "tessdata").apply { mkdirs() }
        for (lang in listOf("rus", "eng")) {
            val f = File(dir, "$lang.traineddata")
            if (!f.exists() || f.length() == 0L) {
                ctx.assets.open("tessdata/$lang.traineddata").use { input -> f.outputStream().use { input.copyTo(it) } }
            }
        }
        return base
    }

    /** Text of an image or of a PDF's first pages; "" when nothing could be read. */
    fun recognize(ctx: Context, f: File, mime: String): String {
        val pages = Pages.bitmaps(f, mime, maxPages = 5)
        if (pages.isEmpty()) return ""
        val api = TessBaseAPI()
        return try {
            if (!api.init(dataDir(ctx).absolutePath, "rus+eng")) return ""
            pages.joinToString("\n\n") { bmp ->
                api.setImage(bmp)
                val t = api.utF8Text ?: ""
                bmp.recycle()
                t.trim()
            }.trim()
        } catch (e: Throwable) {
            ""
        } finally {
            api.recycle()
        }
    }
}

/** Keeps the home-screen widget fresh (at most every few seconds). */
object UltraHooks {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var pending: Job? = null
    fun storeChanged(ctx: Context) {
        if (pending?.isActive == true) return
        val app = ctx.applicationContext
        pending = scope.launch {
            delay(3000)
            runCatching { SobranWidget().updateAll(app) }
        }
    }
}
