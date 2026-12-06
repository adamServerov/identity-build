package app.sobran.ui

import app.sobran.data.L

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import app.sobran.data.Attachment
import app.sobran.data.Dates
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

object Files {
    private val stamp = DateTimeFormatter.ofPattern("dd.MM.yyyy HH-mm")

    fun file(ctx: Context, rel: String): File = File(ctx.filesDir, rel)
    fun uriFor(ctx: Context, f: File): Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)

    fun safe(s: String): String = s.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").trim().ifEmpty { L("файл", "file") }.take(60)

    /** A new empty file in the attachments folder. */
    fun newAttachmentFile(ctx: Context, ext: String): Pair<String, File> {
        val rel = "att/${UUID.randomUUID()}.$ext"
        val f = file(ctx, rel)
        f.parentFile?.mkdirs()
        return rel to f
    }

    fun stampName(prefix: String): String = prefix + " " + LocalDateTime.now().format(stamp)

    fun attachment(rel: String, name: String, mime: String) = Attachment(rel, name, mime, Dates.today())

    /** Copies a picked file into the app and describes it. */
    fun importUri(ctx: Context, uri: Uri): Attachment? {
        val cr = ctx.contentResolver
        val mime = cr.getType(uri) ?: "application/octet-stream"
        var name = L("Файл", "File")
        cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) name = c.getString(0) ?: name
        }
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: name.substringAfterLast('.', "bin")
        val (rel, f) = newAttachmentFile(ctx, ext)
        cr.openInputStream(uri)?.use { input -> f.outputStream().use { input.copyTo(it) } } ?: return null
        return attachment(rel, name, mime)
    }

    fun open(ctx: Context, a: Attachment) {
        val f = file(ctx, a.path)
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uriFor(ctx, f), a.mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            ctx.startActivity(view)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, L("Нет приложения, чтобы открыть этот файл", "No app can open this file"), Toast.LENGTH_LONG).show()
        }
    }

    /** Opens the share sheet for one or several attachments. */
    fun share(ctx: Context, items: List<Attachment>, subject: String) {
        val existing = items.filter { file(ctx, it.path).exists() }
        if (existing.isEmpty()) {
            Toast.makeText(ctx, L("Нет файлов для отправки", "No files to send"), Toast.LENGTH_SHORT).show()
            return
        }
        val uris = ArrayList(existing.map { uriFor(ctx, file(ctx, it.path)) })
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = existing[0].mime
                putExtra(Intent.EXTRA_STREAM, uris[0])
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = if (existing.all { it.mime == existing[0].mime }) existing[0].mime else "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
        }
        send.putExtra(Intent.EXTRA_SUBJECT, subject)
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, L("Отправить: $subject", "Send: $subject")))
    }

    fun shareFile(ctx: Context, f: File, mime: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uriFor(ctx, f))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, L("Отправить ${f.name}", "Send ${f.name}")))
    }

    fun thumb(ctx: Context, a: Attachment): ImageBitmap? {
        if (!a.mime.startsWith("image/")) return null
        val f = file(ctx, a.path)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 400) sample *= 2
        return BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    }
}

tailrec fun Context.findActivity(): Activity = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> throw IllegalStateException("No activity")
}

/** The three ways to add a file: document scanner (PDF), camera photo, any file. */
class Adders(val scan: () -> Unit, val photo: () -> Unit, val file: () -> Unit)

@Composable
fun rememberAdders(onAdded: (Attachment) -> Unit): Adders {
    val ctx = LocalContext.current
    val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val pdf = GmsDocumentScanningResult.fromActivityResultIntent(res.data)?.pdf
            if (pdf != null) {
                val (rel, f) = Files.newAttachmentFile(ctx, "pdf")
                ctx.contentResolver.openInputStream(pdf.uri)?.use { input -> f.outputStream().use { input.copyTo(it) } }
                val pages = pdf.pageCount
                onAdded(Files.attachment(rel, Files.stampName(L("Скан", "Scan")) + L(" ($pages стр.)", " ($pages pages)"), "application/pdf"))
            }
        }
    }
    val pending = remember { arrayOfNulls<Pair<String, File>>(1) }
    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val p = pending[0]
        if (ok && p != null) onAdded(Files.attachment(p.first, Files.stampName(L("Фото", "Photo")), "image/jpeg"))
        else p?.second?.delete()
        pending[0] = null
    }
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) Files.importUri(ctx, uri)?.let(onAdded)
    }
    return Adders(
        scan = {
            val options = GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build()
            GmsDocumentScanning.getClient(options)
                .getStartScanIntent(ctx.findActivity())
                .addOnSuccessListener { sender -> scanLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
                .addOnFailureListener { e ->
                    Toast.makeText(ctx, L("Сканер недоступен: ${e.message}", "Scanner unavailable: ${e.message}"), Toast.LENGTH_LONG).show()
                }
        },
        photo = {
            val p = Files.newAttachmentFile(ctx, "jpg")
            pending[0] = p
            photoLauncher.launch(Files.uriFor(ctx, p.second))
        },
        file = { fileLauncher.launch(arrayOf("*/*")) },
    )
}
