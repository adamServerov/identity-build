package com.identity.build.data

import android.content.Context
import kotlinx.serialization.json.Json
import java.io.File

/** Stores everything in one JSON file in the app's private folder. */
class Repo(private val ctx: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }
    private val file = File(ctx.filesDir, "data.json")

    fun load(): AppData {
        if (file.exists()) {
            try {
                return decode(file.readText())
            } catch (e: Exception) {
                // Keep the unreadable file instead of overwriting it.
                file.copyTo(File(ctx.filesDir, "data.unreadable.json"), overwrite = true)
            }
        }
        return seed()
    }

    private fun seed(): AppData = try {
        ctx.assets.open("seed.json").bufferedReader().use { decode(it.readText()) }
    } catch (e: Exception) {
        AppData()
    }

    @Synchronized
    fun save(data: AppData) {
        val tmp = File(ctx.filesDir, "data.tmp")
        tmp.writeText(encode(data))
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
    }

    fun encode(data: AppData): String = json.encodeToString(AppData.serializer(), data)
    fun decode(text: String): AppData = json.decodeFromString(AppData.serializer(), text)
}
