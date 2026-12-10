package com.catdex.app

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

data class Analysis(
    /** Уверенность, что на фото кот, или null. */
    val catConfidence: Float?,
    /** Всё, что распознала модель, по убыванию уверенности. */
    val labels: List<Pair<String, Float>>,
    /** Похоже на экран, бумагу, рисунок или игрушку. */
    val looksLikePicture: Boolean,
)

/** Распознаёт кота и вырезает его из фона. Всё работает на телефоне. */
class CatProcessor {

    private val labeler = ImageLabeling.getClient(
        ImageLabelerOptions.Builder().setConfidenceThreshold(0.35f).build()
    )

    private val segmenter = SubjectSegmentation.getClient(
        SubjectSegmenterOptions.Builder().enableForegroundBitmap().build()
    )

    private val catWords = setOf("cat", "kitten")

    private val pictureWords = setOf(
        "monitor", "television", "screen", "computer", "laptop", "mobile phone", "tablet computer",
        "poster", "paper", "cartoon", "stuffed toy", "toy", "painting", "picture frame", "comics",
        "screenshot", "illustration", "drawing", "sketch", "doll", "statue", "sculpture", "figurine", "book",
    )

    suspend fun analyze(bitmap: Bitmap): Analysis {
        val result = labeler.process(InputImage.fromBitmap(bitmap, 0)).await()
        val labels = result.map { it.text to it.confidence }.sortedByDescending { it.second }
        val cat = result.filter { it.text.lowercase() in catWords }.maxOfOrNull { it.confidence }
        val picture = result.any { it.text.lowercase() in pictureWords && it.confidence >= 0.5f }
        return Analysis(cat, labels, picture)
    }

    /** Вырезанный объект или null, если не получилось. */
    suspend fun cutout(bitmap: Bitmap): Bitmap? = runCatching {
        val result = segmenter.process(InputImage.fromBitmap(bitmap, 0)).await()
        val fg = result.foregroundBitmap ?: return@runCatching null
        withContext(Dispatchers.Default) { cropToContent(fg) }
    }.getOrNull()

    private fun cropToContent(src: Bitmap): Bitmap? {
        val w = src.width
        val h = src.height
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
        if (area < (w.toLong() * h) / 100) return null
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
            val m = Matrix()
            m.postScale(scale, scale)
            m.postRotate(rotation.toFloat())
            val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
            return if (out.config == Bitmap.Config.ARGB_8888) out else out.copy(Bitmap.Config.ARGB_8888, false)
        }

        /** Короткий «отпечаток» снимка, чтобы ловить повторы одного и того же фото. */
        fun dHash(src: Bitmap): Long {
            val s = Bitmap.createScaledBitmap(src, 9, 8, true)
            var hash = 0L
            var bit = 0
            for (y in 0 until 8) {
                for (x in 0 until 8) {
                    if (lum(s.getPixel(x, y)) > lum(s.getPixel(x + 1, y))) hash = hash or (1L shl bit)
                    bit++
                }
            }
            return hash
        }

        private fun lum(p: Int) = Color.red(p) * 299 + Color.green(p) * 587 + Color.blue(p) * 114
    }
}
