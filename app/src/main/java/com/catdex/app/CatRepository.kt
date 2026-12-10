package com.catdex.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class CatEntry(
    val id: String,
    val name: String,
    val file: String,
    val createdAt: Long,
    val number: Int,
    val cutout: Boolean,
    val points: Int,
    val fromCamera: Boolean,
    val hash: Long,
    val frame: String,
    val published: Boolean,
)

/** Хранит котов на телефоне: PNG-файлы + index.json. */
class CatRepository(private val context: Context) {
    private val dir = File(context.filesDir, "cats").apply { mkdirs() }
    private val indexFile = File(dir, "index.json")

    fun imageFile(cat: CatEntry) = File(dir, cat.file)

    suspend fun pngBytes(cat: CatEntry): ByteArray = withContext(Dispatchers.IO) { imageFile(cat).readBytes() }

    suspend fun load(): List<CatEntry> = withContext(Dispatchers.IO) {
        if (!indexFile.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(indexFile.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                CatEntry(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    file = o.getString("file"),
                    createdAt = o.getLong("createdAt"),
                    number = o.optInt("number", i + 1),
                    cutout = o.optBoolean("cutout", true),
                    points = o.optInt("points", 0),
                    fromCamera = o.optBoolean("fromCamera", true),
                    hash = o.optLong("hash", 0L),
                    frame = o.optString("frame", ""),
                    published = o.optBoolean("published", false),
                )
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun persist(list: List<CatEntry>) = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        list.forEach { c ->
            val o = JSONObject()
            o.put("id", c.id)
            o.put("name", c.name)
            o.put("file", c.file)
            o.put("createdAt", c.createdAt)
            o.put("number", c.number)
            o.put("cutout", c.cutout)
            o.put("points", c.points)
            o.put("fromCamera", c.fromCamera)
            o.put("hash", c.hash)
            o.put("frame", c.frame)
            o.put("published", c.published)
            arr.put(o)
        }
        val tmp = File(dir, "index.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(indexFile)
    }

    suspend fun add(
        current: List<CatEntry>,
        bitmap: Bitmap,
        name: String,
        cutout: Boolean,
        points: Int,
        fromCamera: Boolean,
        hash: Long,
    ): List<CatEntry> {
        val id = UUID.randomUUID().toString()
        val fileName = "$id.png"
        withContext(Dispatchers.IO) {
            File(dir, fileName).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val number = (current.maxOfOrNull { it.number } ?: 0) + 1
        val entry = CatEntry(
            id = id,
            name = name.trim().ifEmpty { "Кот №$number" },
            file = fileName,
            createdAt = System.currentTimeMillis(),
            number = number,
            cutout = cutout,
            points = points,
            fromCamera = fromCamera,
            hash = hash,
            frame = "",
            published = false,
        )
        val updated = listOf(entry) + current
        persist(updated)
        return updated
    }

    suspend fun update(current: List<CatEntry>, id: String, change: (CatEntry) -> CatEntry): List<CatEntry> {
        val updated = current.map { if (it.id == id) change(it) else it }
        persist(updated)
        return updated
    }

    suspend fun delete(current: List<CatEntry>, id: String): List<CatEntry> {
        current.find { it.id == id }?.let { withContext(Dispatchers.IO) { imageFile(it).delete() } }
        val updated = current.filterNot { it.id == id }
        persist(updated)
        return updated
    }

    suspend fun clear(current: List<CatEntry>): List<CatEntry> {
        withContext(Dispatchers.IO) { current.forEach { imageFile(it).delete() } }
        persist(emptyList())
        return emptyList()
    }

    /** Сохраняет PNG кота в Галерею телефона (Pictures/MatkizScanner). */
    suspend fun exportToGallery(cat: CatEntry): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = BitmapFactory.decodeFile(imageFile(cat).path) ?: return@runCatching false
            val safe = cat.name.replace(Regex("[^\\p{L}\\p{N} _-]"), "").ifBlank { "cat" }
            val values = ContentValues()
            values.put(MediaStore.Images.Media.DISPLAY_NAME, "${safe}_${cat.number}.png")
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/MatkizScanner")
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
            resolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            true
        }.getOrDefault(false)
    }
}
