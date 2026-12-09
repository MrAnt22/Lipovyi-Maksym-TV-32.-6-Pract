package com.example.batterystorage.practice6.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

/** Результат оптимізації фото: стиснений JPEG і його розміри. */
class OptimizedImage(val bytes: ByteArray, val width: Int, val height: Int)

/**
 * Обробка зображень (базова оптимізація розмірів):
 * 1) спершу читаємо лише розміри (inJustDecodeBounds) — пам’ять не виділяється;
 * 2) декодуємо зі зменшенням inSampleSize (у 2, 4, 8… разів) — фото 4000×3000
 *    не займає 48 МБ у пам’яті;
 * 3) повертаємо за EXIF-орієнтацією (фото з камери часто «лежать на боці»);
 * 4) масштабуємо до [maxSide] і стискаємо в JPEG.
 */
object ImageProcessor {
    const val MAX_SIDE = 1600
    const val THUMB_SIDE = 320
    const val QUALITY = 85

    fun optimize(open: () -> InputStream, maxSide: Int = MAX_SIDE, quality: Int = QUALITY): OptimizedImage? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply { inSampleSize = ImageMath.inSampleSize(bounds.outWidth, bounds.outHeight, maxSide) }
        var bmp = open().use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val rotation = runCatching { open().use { exifRotation(it) } }.getOrDefault(0)
        if (rotation != 0) bmp = rotate(bmp, rotation)
        val (w, h) = ImageMath.fit(bmp.width, bmp.height, maxSide)
        if (w != bmp.width || h != bmp.height) bmp = Bitmap.createScaledBitmap(bmp, w, h, true).also { if (it != bmp) bmp.recycle() }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
        val result = OptimizedImage(out.toByteArray(), bmp.width, bmp.height)
        bmp.recycle()
        return result
    }

    private fun exifRotation(input: InputStream): Int = when (
        ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    ) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90
        ExifInterface.ORIENTATION_ROTATE_180 -> 180
        ExifInterface.ORIENTATION_ROTATE_270 -> 270
        else -> 0
    }

    private fun rotate(src: Bitmap, deg: Int): Bitmap {
        val m = Matrix().apply { postRotate(deg.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true).also { if (it != src) src.recycle() }
    }

    /** Мініатюра для сітки галереї (зберігається на диску в thumbs/ — дисковий кеш). */
    fun thumbnail(file: File, side: Int = THUMB_SIDE): ByteArray? =
        optimize({ file.inputStream() }, side, 80)?.bytes

    /** Кількість сторінок PDF і мініатюра першої сторінки (PdfRenderer — вбудований у Android). */
    fun pdfInfo(file: File, side: Int = THUMB_SIDE): Pair<Int, ByteArray?> =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { r ->
                val thumb = if (r.pageCount > 0) r.openPage(0).use { page ->
                    val k = side.toFloat() / maxOf(page.width, page.height)
                    val bmp = Bitmap.createBitmap((page.width * k).toInt().coerceAtLeast(1), (page.height * k).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)    // PDF-сторінки прозорі — підкладаємо білий фон
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it); bmp.recycle() }.toByteArray()
                } else null
                r.pageCount to thumb
            }
        }
}

/**
 * Кеш мініатюр у пам’яті (LruCache): розмір обмежено 1/16 доступної
 * застосунку пам’яті, найдавніше використані зображення витісняються.
 * Разом із дисковими мініатюрами це дає швидку прокрутку галереї без
 * повторного декодування великих файлів.
 */
object ThumbnailCache {
    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024 / 16).toInt()
    private val cache = object : LruCache<String, ImageBitmap>(maxKb) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4 / 1024
    }

    @Volatile var hits = 0; private set
    @Volatile var misses = 0; private set

    fun peek(key: String): ImageBitmap? = cache.get(key)?.also { hits++ }

    suspend fun load(key: String, file: File): ImageBitmap? {
        peek(key)?.let { return it }
        misses++
        return withContext(Dispatchers.IO) {
            if (!file.exists()) return@withContext null
            BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()?.also { cache.put(key, it) }
        }
    }

    fun invalidate(key: String) { cache.remove(key) }
    fun stats(): String = "кеш: ${cache.size()} / $maxKb КБ · влучань $hits · промахів $misses"
}
