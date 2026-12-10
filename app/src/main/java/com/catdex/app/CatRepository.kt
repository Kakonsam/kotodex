package com.catdex.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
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
    val color: Int,
    val number: Int,
    val cutout: Boolean,
)

/** Хранит котов в памяти приложения: PNG-картинки + index.json. */
class CatRepository(private val context: Context) {
    private val dir = File(context.filesDir, "cats").apply { mkdirs() }
    private val indexFile = File(dir, "index.json")

    fun imageFile(cat: CatEntry) = File(dir, cat.file)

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
                    color = o.optInt("color", Color.rgb(255, 159, 67)),
                    number = o.optInt("number", i + 1),
                    cutout = o.optBoolean("cutout", true),
                )
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun persist(list: List<CatEntry>) = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(JSONObject().apply {
                put("id", c.id); put("name", c.name); put("file", c.file)
                put("createdAt", c.createdAt); put("color", c.color)
                put("number", c.number); put("cutout", c.cutout)
            })
        }
        val tmp = File(dir, "index.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(indexFile)
    }

    suspend fun add(current: List<CatEntry>, bitmap: Bitmap, name: String, cutout: Boolean): List<CatEntry> {
        val id = UUID.randomUUID().toString()
        val fileName = "$id.png"
        val color = withContext(Dispatchers.IO) {
            File(dir, fileName).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            averageColor(bitmap)
        }
        val number = (current.maxOfOrNull { it.number } ?: 0) + 1
        val entry = CatEntry(id, name.trim().ifEmpty { "Безымянный" }, fileName, System.currentTimeMillis(), color, number, cutout)
        val updated = listOf(entry) + current
        persist(updated)
        return updated
    }

    suspend fun rename(current: List<CatEntry>, id: String, name: String): List<CatEntry> {
        val updated = current.map { if (it.id == id) it.copy(name = name.trim().ifEmpty { it.name }) else it }
        persist(updated)
        return updated
    }

    suspend fun delete(current: List<CatEntry>, id: String): List<CatEntry> {
        current.find { it.id == id }?.let { withContext(Dispatchers.IO) { imageFile(it).delete() } }
        val updated = current.filterNot { it.id == id }
        persist(updated)
        return updated
    }

    /** Сохраняет PNG кота в Галерею (Pictures/Котодекс). */
    suspend fun exportToGallery(cat: CatEntry): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = BitmapFactory.decodeFile(imageFile(cat).path) ?: return@runCatching false
            val safe = cat.name.replace(Regex("[^\\p{L}\\p{N} _-]"), "").ifBlank { "cat" }
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "${safe}_${cat.number}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Котодекс")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
            resolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            true
        }.getOrDefault(false)
    }

    private fun averageColor(bmp: Bitmap): Int {
        var r = 0L; var g = 0L; var b = 0L; var n = 0L
        val step = maxOf(1, minOf(bmp.width, bmp.height) / 60)
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                val p = bmp.getPixel(x, y)
                if (Color.alpha(p) > 200) {
                    r += Color.red(p); g += Color.green(p); b += Color.blue(p); n++
                }
                x += step
            }
            y += step
        }
        if (n == 0L) return Color.rgb(255, 159, 67)
        val hsv = FloatArray(3)
        Color.RGBToHSV((r / n).toInt(), (g / n).toInt(), (b / n).toInt(), hsv)
        // Делаем цвет карточки чуть сочнее и светлее
        hsv[1] = (hsv[1] * 1.4f + 0.15f).coerceIn(0.2f, 0.75f)
        hsv[2] = hsv[2].coerceIn(0.55f, 0.95f)
        return Color.HSVToColor(hsv)
    }
}
