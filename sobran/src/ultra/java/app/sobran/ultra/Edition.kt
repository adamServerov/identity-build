package app.sobran.ultra

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import app.sobran.data.Lab
import app.sobran.data.OcrClean
import app.sobran.data.ScanFields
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
    private fun dataDir(ctx: Context, name: String = "tess"): File {
        val base = File(ctx.filesDir, name)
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
    fun recognize(ctx: Context, f: File, mime: String, maxPages: Int = 5, passport: Boolean = false): String {
        if (Lab.on) return Fine.read(ctx, f, mime, maxPages, passport)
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

/**
 * Sobran Ultra · мой: cleaner recognition. Turns the page the right way up, evens out glare and shadow,
 * uses the accurate language models, and drops lines Tesseract itself is unsure of.
 */
private object Fine {
    private var api: TessBaseAPI? = null

    private var quick: TessBaseAPI? = null
    private fun api(ctx: Context, fast:Boolean=false): TessBaseAPI? {
        (if(fast) quick else api)?.let { return it }
        val a = TessBaseAPI()
        // a separate folder, so phones that already have the fast models get the accurate ones
        val dir = File(ctx.filesDir, if(fast) "quick1" else "tess2").also { base ->
            val td = File(base, "tessdata").apply { mkdirs() }
            for (lang in listOf("rus", "eng")) {
                val f = File(td, "$lang.traineddata")
                if (!f.exists() || f.length() == 0L) ctx.assets.open((if(fast) "fast/" else "tessdata/")+"$lang.traineddata").use { i -> f.outputStream().use { i.copyTo(it) } }
            }
        }
        if (!a.init(dir.absolutePath, "rus+eng", TessBaseAPI.OEM_LSTM_ONLY)) { a.recycle(); return null }
        if(fast) quick = a else api = a
        return a
    }

    @Synchronized
    fun read(ctx: Context, f: File, mime: String, maxPages: Int, passport: Boolean): String {
        val fast = if (app.sobran.data.personalUltra && !passport) runCatching { api(ctx,true) }.getOrNull() else null
        val output = mutableListOf<String>()
        fun recognizePage(page: Bitmap) {
            // Avoid orientation probes and full contrast processing for legible upright pages.
            if (fast != null) {
                val rows = runCatching { lines(fast,page) }.getOrDefault(emptyList())
                val text = rows.joinToString("\n")
                if (text.length >= 35 && fast.meanConfidence() >= 82 &&
                    rows.count(app.sobran.data.DocumentReader::readable) >= 2 &&
                    !ScanFields.looksRussian(text) && !text.contains("passport",true) &&
                    rows.none { OcrClean.isMrz(it) }) {
                    output += text
                    return
                }
            }
            val a = api(ctx) ?: return
            val upright = upright(a, page)
            val clean = flatten(upright)
            try {
                val first = lines(a, clean)
                val raw = first.joinToString("\n")
                val identity = passport || ScanFields.looksRussian(raw) ||
                    listOf("ФАМИЛИЯ", "ОТЧЕСТВО", "ДАТА РОЖДЕНИЯ").count { raw.contains(it, true) } >= 2
                val result = first.toMutableList()
                val personal = app.sobran.data.personalUltra
                fun quality(rows: List<String>) = rows.filter(app.sobran.data.DocumentReader::readable).sumOf { it.length }
                if (identity || raw.length < 45 || (personal && (quality(first) < raw.length / 3 || a.meanConfidence() < 55))) {
                    val mode = a.pageSegMode
                    try {
                        a.pageSegMode = 11 // PSM_SPARSE_TEXT on the original, before contrast correction
                        a.setImage(upright)
                        val sparse = a.utF8Text.orEmpty().lines().map(ScanFields::cleanLine)
                        if (personal) {
                            val alternative = OcrClean.text(sparse.joinToString("\n"))
                            if (identity) { result.clear(); result.addAll(ScanFields.mergePasses(first,alternative)) }
                            else if (quality(alternative) > quality(first)) {
                                result.clear()
                                result.addAll(alternative)
                            }
                        } else result += sparse.filter { it.isNotBlank() && it !in result }
                        if (identity) {
                            // Read the machine-readable lines separately. Ignore unchecked serials.
                            val top = clean.height * 3 / 4
                            val band = Bitmap.createBitmap(clean, 0, top, clean.width, clean.height - top)
                            try {
                                a.pageSegMode = 6
                                a.setVariable("tessedit_char_whitelist", "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789<")
                                a.setImage(band)
                                val mrz = a.utF8Text.orEmpty().lines().map { it.replace(" ", "") }
                                if (app.sobran.data.DocParse.Mrz.find(mrz)?.valid == true)
                                    result.addAll(0, mrz.filter { OcrClean.isMrz(it) && it !in result })
                            } finally {
                                a.setVariable("tessedit_char_whitelist", "")
                                if (band !== clean) band.recycle()
                            }
                        }
                    } finally { a.pageSegMode = mode }
                }
                if ((identity || ScanFields.looksRussian(result.joinToString("\n"))) &&
                    ScanFields.passportNumber(result.joinToString("\n")) == null)
                    runCatching { marginNumber(a, clean) }.getOrNull()?.let { result += it }
                output += result.joinToString("\n")
            } finally {
                if (upright !== page) upright.recycle()
                clean.recycle()
            }
        }
        try {
            // Render a single page at a time so long scans don't exhaust the phone's heap.
            if (mime == "application/pdf" || f.extension.equals("pdf", true)) {
                ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    PdfRenderer(fd).use { pdf ->
                        for (i in 0 until minOf(pdf.pageCount, maxPages)) {
                            pdf.openPage(i).use { page ->
                                val scale = minOf(1800f / page.width, 3200f / page.height)
                                val bitmap = Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1),
                                    (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                                try {
                                    bitmap.eraseColor(Color.WHITE)
                                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                    recognizePage(bitmap)
                                } finally { bitmap.recycle() }
                            }
                        }
                    }
                }
            } else {
                Pages.bitmaps(f, mime, maxPages = 1, width = 1800).forEach { page ->
                    try { recognizePage(page) } finally { page.recycle() }
                }
            }
        } catch (e: Exception) {
            // Keep any pages that were readable.
        }
        return output.joinToString("\n\n").trim()
    }

    // The series and number often run vertically down the passport margin.
    private fun marginNumber(a: TessBaseAPI, page: Bitmap): String? {
        val width = (page.width / 7).coerceAtLeast(1)
        val mode = a.pageSegMode
        try {
            a.pageSegMode = 6 // Tesseract PSM_SINGLE_BLOCK
            a.setVariable("tessedit_char_whitelist", "0123456789")
            for (x in listOf(page.width - width, 0)) {
                for (degrees in listOf(-90f, 90f)) {
                    val strip = Bitmap.createBitmap(page, x, 0, width, page.height,
                        Matrix().apply { postRotate(degrees) }, true)
                    try {
                        a.setImage(strip)
                        val raw = a.utF8Text.orEmpty()
                        if (a.meanConfidence() >= 55) {
                            raw.lines().firstNotNullOfOrNull { line ->
                                if (line.count(Char::isDigit) == 10) ScanFields.passportNumber(line) else null
                            }?.let { return it }
                        }
                    } finally {
                        strip.recycle()
                    }
                }
            }
        } finally {
            a.setVariable("tessedit_char_whitelist", "")
            a.pageSegMode = mode
        }
        return null
    }

    /** Tries the page as it is; if Tesseract is unsure, tries it turned 90°, 270° and 180° and keeps the best. */
    private fun upright(a: TessBaseAPI, page: Bitmap): Bitmap {
        fun scaled(b: Bitmap): Bitmap { val w = 900; return if (b.width <= w) b else Bitmap.createScaledBitmap(b, w, (b.height.toLong() * w / b.width).toInt().coerceAtLeast(1), true) }
        fun score(b: Bitmap): Int { val s = scaled(b); a.setImage(s); a.utF8Text; val c = a.meanConfidence(); if (s !== b) s.recycle(); return c }
        val first = score(page)
        if (first >= 65) return page
        var best = page to first
        for (deg in listOf(90f, 270f, 180f)) {
            val r = Bitmap.createBitmap(page, 0, 0, page.width, page.height, Matrix().apply { postRotate(deg) }, true)
            val c = score(r)
            if (c > best.second + 5) { if (best.first !== page) best.first.recycle(); best = r to c } else r.recycle()
            if (best.second >= 80) break
        }
        return best.first
    }

    /** Grey, glare and shadow evened out by dividing by a blurred copy, then contrast stretched. */
    private fun flatten(src: Bitmap): Bitmap {
        val w = src.width; val h = src.height
        var bg = src
        while (bg.width > 48) {
            val n = Bitmap.createScaledBitmap(bg, (bg.width / 2).coerceAtLeast(1), (bg.height / 2).coerceAtLeast(1), true)
            if (bg !== src) bg.recycle()
            bg = n
        }
        val big = Bitmap.createScaledBitmap(bg, w, h, true)
        if (bg !== src) bg.recycle()
        val row = IntArray(w); val brow = IntArray(w)
        val hist = IntArray(256)
        val out = ByteArray(w * h)
        for (y in 0 until h) {
            src.getPixels(row, 0, w, 0, y, w, 1)
            big.getPixels(brow, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                val p = row[x]; val q = brow[x]
                val g = (Color.red(p) * 299 + Color.green(p) * 587 + Color.blue(p) * 114) / 1000
                val b = (Color.red(q) * 299 + Color.green(q) * 587 + Color.blue(q) * 114) / 1000 + 1
                val v = (g * 235 / b).coerceIn(0, 255)
                out[y * w + x] = v.toByte(); hist[v]++
            }
        }
        big.recycle()
        val total = w.toLong() * h
        var lo = 0; var acc = 0L
        while (lo < 255 && acc + hist[lo] < total / 100) { acc += hist[lo]; lo++ }
        var hi = 255; acc = 0L
        while (hi > lo + 1 && acc + hist[hi] < total / 100) { acc += hist[hi]; hi-- }
        val span = (hi - lo).coerceAtLeast(1)
        val res = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val v = (((out[y * w + x].toInt() and 0xFF) - lo) * 255 / span).coerceIn(0, 255)
                row[x] = Color.rgb(v, v, v)
            }
            res.setPixels(row, 0, w, 0, y, w, 1)
        }
        // small scans are read better a bit larger
        if (w >= 1500) return res
        val up = Bitmap.createScaledBitmap(res, 1800, (h.toLong() * 1800 / w).toInt(), true)
        res.recycle()
        return up
    }

    /** Words with Tesseract's confidence, grouped into lines, then cleaned. */
    private fun lines(a: TessBaseAPI, img: Bitmap): List<String> {
        a.setImage(img)
        val plain = a.utF8Text ?: ""
        val ri = a.resultIterator ?: return OcrClean.text(plain)
        val raw = mutableListOf<MutableList<OcrClean.Word>>()
        val mrz = mutableListOf<String>()
        var last: Rect? = null
        try {
            ri.begin()
            do {
                val w = ri.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD) ?: continue
                val lr = ri.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)
                if (lr != last || raw.isEmpty()) { raw += mutableListOf<OcrClean.Word>(); last = lr }
                val confidence = ri.confidence(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                if (app.sobran.data.personalUltra && confidence < 30 && w.none(Char::isDigit) &&
                    w !in setOf("№","#","₽") && !OcrClean.isMrz(w)) continue
                raw.last() += OcrClean.Word(w, confidence)
            } while (ri.next(TessBaseAPI.PageIteratorLevel.RIL_WORD))
        } finally {
            ri.delete()
        }
        // machine-readable lines are mostly '<' and would be dropped as noise: keep them as they are
        val out = mutableListOf<String>()
        for (l in raw) {
            val t = l.joinToString(" ") { w -> w.text }
            if (OcrClean.isMrz(t)) out += t.replace(" ", "") else out += OcrClean.lines(listOf(l))
        }
        return out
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
