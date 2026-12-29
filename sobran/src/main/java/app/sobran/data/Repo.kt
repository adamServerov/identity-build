package app.sobran.data

import android.content.Context
import kotlinx.serialization.json.Json
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class Repo(private val ctx: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }
    private val file = File(ctx.filesDir, "sobran.json")

    fun load(): Store {
        val current = loadExisting()
        if (!personalUltra || current.journalRevision >= 2) return current
        fun asset(name: String) = ctx.assets.open(name).bufferedReader().use { decode(it.readText()) }
        val updated = current.withJournal(asset("seed.json"), asset("history.json"))
        save(updated)
        return updated
    }

    private fun loadExisting(): Store {
        if (file.exists()) {
            try {
                return decode(file.readText())
            } catch (e: Exception) {
                file.copyTo(File(ctx.filesDir, "sobran.unreadable.json"), overwrite = true)
            }
        }
        // A build can ship starting data (the personal version does); the empty version has none.
        return try {
            ctx.assets.open("seed.json").bufferedReader().use { decode(it.readText()) }
        } catch (e: Exception) {
            Store()
        }
    }

    @Synchronized
    fun save(store: Store) {
        val tmp = File(ctx.filesDir, "sobran.tmp")
        tmp.writeText(encode(store))
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
    }

    fun encode(store: Store): String = json.encodeToString(Store.serializer(), store)
    fun decode(text: String): Store = json.decodeFromString(Store.serializer(), text)

    /** One zip with the data and every attached file. */
    fun writeBackup(store: Store, dest: File) {
        dest.parentFile?.mkdirs()
        ZipOutputStream(dest.outputStream().buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("sobran.json"))
            zip.write(encode(store).toByteArray())
            zip.closeEntry()
            store.records.flatMap { it.files }.map { it.path }.distinct().forEach { rel ->
                val f = File(ctx.filesDir, rel)
                if (f.exists()) {
                    zip.putNextEntry(ZipEntry("files/$rel"))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }

    /** Reads a backup zip; files are restored, the data is returned (not yet applied). */
    fun readBackup(input: java.io.InputStream): Store {
        var data: Store? = null
        val base = ctx.filesDir.canonicalPath
        ZipInputStream(input.buffered()).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                if (e.name == "sobran.json") {
                    data = decode(zip.readBytes().decodeToString())
                } else if (e.name.startsWith("files/") && !e.isDirectory) {
                    val out = File(ctx.filesDir, e.name.removePrefix("files/"))
                    if (out.canonicalPath.startsWith(base)) {
                        out.parentFile?.mkdirs()
                        out.outputStream().use { zip.copyTo(it) }
                    }
                }
                e = zip.nextEntry
            }
        }
        return data ?: throw IllegalArgumentException("not a backup")
    }
}
