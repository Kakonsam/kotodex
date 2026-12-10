package com.catdex.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/** Распознаёт кота на фото и вырезает его без фона (всё на устройстве). */
class CatProcessor(private val context: Context) {

    private val labeler = ImageLabeling.getClient(
        ImageLabelerOptions.Builder().setConfidenceThreshold(0.35f).build()
    )

    private val segmenter = SubjectSegmentation.getClient(
        SubjectSegmenterOptions.Builder().enableForegroundBitmap().build()
    )

    /** Возвращает уверенность (0..1), что на фото кот, или null если кота нет. */
    suspend fun detectCat(bitmap: Bitmap): Float? {
        val labels = labeler.process(InputImage.fromBitmap(bitmap, 0)).await()
        val catWords = setOf("cat", "kitten")
        return labels.filter { it.text.lowercase() in catWords }.maxOfOrNull { it.confidence }
    }

    /** Вырезает объект с фото. null — если не получилось (например, модель ещё скачивается). */
    suspend fun cutout(bitmap: Bitmap): Bitmap? = runCatching {
        val result = segmenter.process(InputImage.fromBitmap(bitmap, 0)).await()
        val fg = result.foregroundBitmap ?: return@runCatching null
        withContext(Dispatchers.Default) { cropToContent(fg) }
    }.getOrNull()

    private fun cropToContent(src: Bitmap): Bitmap? {
        val w = src.width; val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        var minX = w; var minY = h; var maxX = -1; var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if (Color.alpha(px[row + x]) > 24) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < 0) return null
        val area = (maxX - minX + 1).toLong() * (maxY - minY + 1)
        if (area < (w.toLong() * h) / 100) return null // почти пусто — считаем неудачей
        val pad = (maxOf(maxX - minX, maxY - minY) * 0.04f).toInt()
        val l = (minX - pad).coerceAtLeast(0)
        val t = (minY - pad).coerceAtLeast(0)
        val r = (maxX + pad).coerceAtMost(w - 1)
        val b = (maxY + pad).coerceAtMost(h - 1)
        return Bitmap.createBitmap(src, l, t, r - l + 1, b - t + 1)
    }

    companion object {
        fun normalize(src: Bitmap, rotation: Int, maxSide: Int = 1600): Bitmap {
            val scale = minOf(1f, maxSide.toFloat() / maxOf(src.width, src.height))
            if (rotation == 0 && scale >= 1f && src.config == Bitmap.Config.ARGB_8888) return src
            val m = Matrix().apply {
                postScale(scale, scale)
                postRotate(rotation.toFloat())
            }
            val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
            return if (out.config == Bitmap.Config.ARGB_8888) out else out.copy(Bitmap.Config.ARGB_8888, false)
        }
    }
}
