package app.sobran.ultra

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File

/** Pages as pictures (for text recognition and for one merged PDF), QR codes and label sheets. */
object Pages {
    private const val A4_W = 595
    private const val A4_H = 842

    /** Photos from the gallery keep their rotation in a tag (EXIF): turn the picture the way it was taken. */
    private fun upright(f: File, b: Bitmap): Bitmap {
        val deg = runCatching {
            when (android.media.ExifInterface(f.path).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        if (deg == 0f) return b
        val r = Bitmap.createBitmap(b, 0, 0, b.width, b.height, android.graphics.Matrix().apply { postRotate(deg) }, true)
        if (r !== b) b.recycle()
        return r
    }

    /** Each page of a PDF, or the image itself, as a bitmap about [width] pixels wide. */
    fun bitmaps(f: File, mime: String, maxPages: Int = 20, width: Int = 2000): List<Bitmap> {
        if (!f.exists()) return emptyList()
        return try {
            when {
                mime == "application/pdf" || f.name.endsWith(".pdf", true) -> {
                    val out = mutableListOf<Bitmap>()
                    ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                        PdfRenderer(fd).use { r ->
                            for (i in 0 until minOf(r.pageCount, maxPages)) {
                                r.openPage(i).use { p ->
                                    val h = (width.toFloat() * p.height / p.width).toInt().coerceAtLeast(1)
                                    val b = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888)
                                    b.eraseColor(Color.WHITE)
                                    p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                    out += b
                                }
                            }
                        }
                    }
                    out
                }
                mime.startsWith("image/") -> {
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(f.path, o)
                    var sample = 1
                    while (o.outWidth / (sample * 2) >= width) sample *= 2
                    val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
                    listOfNotNull(if (b != null && app.sobran.data.Lab.on) upright(f, b) else b)
                }
                else -> emptyList()
            }
        } catch (e: Throwable) {
            emptyList()
        }
    }

    /** All pages of the given files (images and PDFs) in one A4 PDF. Returns the number of pages written. */
    fun mergeToPdf(files: List<Pair<File, String>>, out: File): Int {
        val doc = PdfDocument()
        var n = 0
        try {
            for ((f, mime) in files) {
                for (b in bitmaps(f, mime, maxPages = 50, width = 1240)) {
                    n++
                    val page = doc.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, n).create())
                    val c = page.canvas
                    val scale = minOf(A4_W.toFloat() / b.width, A4_H.toFloat() / b.height)
                    val w = (b.width * scale).toInt(); val h = (b.height * scale).toInt()
                    val x = (A4_W - w) / 2; val y = (A4_H - h) / 2
                    c.drawBitmap(b, null, Rect(x, y, x + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
                    doc.finishPage(page)
                    b.recycle()
                }
            }
            if (n > 0) out.outputStream().use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
        return n
    }

    fun qr(text: String, size: Int): Bitmap {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (y in 0 until size) for (x in 0 until size) b.setPixel(x, y, if (m[x, y]) Color.BLACK else Color.WHITE)
        return b
    }

    /** What a place's QR label holds; scanning it opens the place in the app. */
    fun placeCode(id: String) = "sobran:place:$id"
    fun placeIdFrom(code: String?): String? = code?.takeIf { it.startsWith("sobran:place:") }?.removePrefix("sobran:place:")

    data class Label(val id: String, val number: String, val name: String, val path: String)

    /** A4 sheets of stickers: 3 × 6 labels, each with a QR code, the big number and the name. */
    fun labelsPdf(labels: List<Label>, out: File): Int {
        val doc = PdfDocument()
        val cols = 3; val rows = 6
        val cw = A4_W / cols; val ch = A4_H / rows
        val big = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 22f; typeface = Typeface.DEFAULT_BOLD; color = Color.BLACK }
        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; color = Color.DKGRAY }
        val line = Paint().apply { color = Color.LTGRAY; style = Paint.Style.STROKE; strokeWidth = 0.5f }
        var pages = 0
        labels.chunked(cols * rows).forEach { chunk ->
            pages++
            val page = doc.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, pages).create())
            val c: Canvas = page.canvas
            chunk.forEachIndexed { i, l ->
                val x = (i % cols) * cw; val y = (i / cols) * ch
                c.drawRect(x + 4f, y + 4f, x + cw - 4f, y + ch - 4f, line)
                val q = qr(placeCode(l.id), 240)
                c.drawBitmap(q, null, Rect(x + 10, y + 12, x + 10 + 100, y + 12 + 100), null)
                q.recycle()
                c.drawText(l.number, x + 118f, y + 44f, big)
                fit(l.name, cw - 126, small).forEachIndexed { k, s -> c.drawText(s, x + 118f, y + 62f + k * 12, small) }
                fit(l.path, cw - 20, small).take(2).forEachIndexed { k, s -> c.drawText(s, x + 10f, y + ch - 26f + k * 11, small) }
            }
            doc.finishPage(page)
        }
        if (pages > 0) out.outputStream().use { doc.writeTo(it) }
        doc.close()
        return pages
    }

    private fun fit(text: String, width: Int, p: Paint): List<String> {
        val lines = mutableListOf<String>(); var cur = ""
        for (w in text.split(' ')) {
            val t = if (cur.isEmpty()) w else "$cur $w"
            if (p.measureText(t) <= width) cur = t else { if (cur.isNotEmpty()) lines += cur; cur = w }
        }
        if (cur.isNotEmpty()) lines += cur
        return lines.take(3)
    }
}
