package com.example.batterystorage.practice6.media

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import java.io.InputStream
import java.util.zip.ZipInputStream

/** Тип медіафайлу енергетичного об’єкта. @Keep — імена констант зберігаються в JSON-індексі. */
@Keep
enum class MediaKind(val label: String, val ext: String) {
    PHOTO("Фото", "jpg"), PDF("PDF", "pdf"), DOCX("DOCX", "docx")
}

/**
 * Опис файлу в індексі (media_index.json). Сам файл лежить у filesDir/media,
 * а індекс зберігає метадані: прив’язку до станції, назву, розміри тощо.
 */
@Keep
data class MediaItem(
    @SerializedName("id") val id: String,
    @SerializedName("stationId") val stationId: Int,
    @SerializedName("kind") val kind: MediaKind,
    @SerializedName("title") val title: String,
    @SerializedName("fileName") val fileName: String,
    @SerializedName("mime") val mime: String,
    @SerializedName("sizeBytes") val sizeBytes: Long,
    @SerializedName("originalBytes") val originalBytes: Long,
    @SerializedName("addedAt") val addedAt: Long,
    @SerializedName("width") val width: Int? = null,
    @SerializedName("height") val height: Int? = null,
    @SerializedName("pages") val pages: Int? = null
) {
    /** Наскільки зменшено файл під час оптимізації, %. */
    val savedPercent: Int get() = if (originalBytes <= 0) 0 else ((1 - sizeBytes.toDouble() / originalBytes) * 100).toInt().coerceAtLeast(0)
}

enum class MediaSort(val label: String) {
    DATE_DESC("Нові"), DATE_ASC("Старі"), NAME("Назва"), TYPE("Тип"), SIZE("Розмір")
}

/** Визначення типу за «магічними» байтами заголовка + MIME/розширенням. */
object FileTypeDetector {
    private fun ByteArray.startsWith(vararg b: Int) = size >= b.size && b.indices.all { this[it] == b[it].toByte() }

    fun isJpeg(h: ByteArray) = h.startsWith(0xFF, 0xD8, 0xFF)
    fun isPng(h: ByteArray) = h.startsWith(0x89, 0x50, 0x4E, 0x47)
    fun isWebp(h: ByteArray) = h.size >= 12 && h.startsWith(0x52, 0x49, 0x46, 0x46) &&
        String(h.copyOfRange(8, 12), Charsets.US_ASCII) == "WEBP"
    fun isHeif(h: ByteArray) = h.size >= 12 && String(h.copyOfRange(4, 8), Charsets.US_ASCII) == "ftyp" &&
        String(h.copyOfRange(8, 12), Charsets.US_ASCII) in setOf("heic", "heix", "mif1", "msf1", "avif")
    fun isPdf(h: ByteArray) = h.startsWith(0x25, 0x50, 0x44, 0x46)          // %PDF
    fun isZip(h: ByteArray) = h.startsWith(0x50, 0x4B, 0x03, 0x04)          // PK.. (DOCX — це ZIP)

    /**
     * Повертає тип або null, якщо файл не підтримується. Довіряємо вмісту,
     * а не лише розширенню: файл «report.pdf» з JPEG усередині — це фото.
     */
    fun detect(header: ByteArray, mime: String?, name: String?): MediaKind? {
        val n = name.orEmpty().lowercase()
        return when {
            isJpeg(header) || isPng(header) || isWebp(header) || isHeif(header) -> MediaKind.PHOTO
            isPdf(header) -> MediaKind.PDF
            isZip(header) && (n.endsWith(".docx") ||
                mime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document") -> MediaKind.DOCX
            else -> null
        }
    }
}

/** Правила назв файлів, які вводить користувач. */
object MediaNames {
    const val MAX = 60
    private val FORBIDDEN = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

    /** Повертає текст помилки або null, якщо назва коректна. */
    fun validate(title: String): String? = when {
        title.isBlank() -> "Назва не може бути порожньою"
        title.length > MAX -> "Не більше $MAX символів"
        FORBIDDEN.containsMatchIn(title) -> "Недопустимі символи: \\ / : * ? \" < > |"
        title.trim().startsWith(".") -> "Назва не може починатися з крапки"
        else -> null
    }

    /** Безпечне ім’я файлу на диску: латиниця/кирилиця/цифри, решта — «_». */
    fun safeFileName(title: String, id: String, ext: String): String {
        val base = title.trim().replace(Regex("[^\\p{L}\\p{Nd}._-]+"), "_").trim('_').take(40).ifEmpty { "file" }
        return "${base}_${id.take(8)}.$ext"
    }

    /** Назва без розширення — для поля редагування. */
    fun withoutExtension(name: String): String = name.substringBeforeLast('.', name).ifBlank { name }
}

/** Підбір коефіцієнта inSampleSize (степінь двійки) для декодування великих фото без OutOfMemory. */
object ImageMath {
    fun inSampleSize(width: Int, height: Int, maxSide: Int): Int {
        var sample = 1
        if (width <= 0 || height <= 0) return 1
        while (maxOf(width, height) / (sample * 2) >= maxSide) sample *= 2
        return sample
    }

    /** Розміри після масштабування так, щоб більша сторона ≤ [maxSide] (пропорції зберігаються). */
    fun fit(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
        val big = maxOf(width, height)
        if (big <= maxSide) return width to height
        val k = maxSide.toDouble() / big
        return maxOf(1, (width * k).toInt()) to maxOf(1, (height * k).toInt())
    }
}

/**
 * Попередній перегляд DOCX без сторонніх бібліотек: DOCX — це ZIP-архів,
 * текст лежить у word/document.xml у тегах <w:t>, абзаци — <w:p>.
 */
object DocxText {
    private val TOKEN = Regex("<w:t(?:\\s[^>]*)?>([^<]*)</w:t>|</w:p>|<w:tab/>|<w:br/>")

    fun extract(input: InputStream, maxChars: Int = 20_000): String? {
        ZipInputStream(input).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: return null
                if (e.name == "word/document.xml") return fromXml(zip.readBytes().toString(Charsets.UTF_8), maxChars)
            }
        }
    }

    fun fromXml(xml: String, maxChars: Int = 20_000): String {
        val sb = StringBuilder()
        for (m in TOKEN.findAll(xml)) {
            when {
                m.value == "</w:p>" -> sb.append('\n')
                m.value == "<w:tab/>" -> sb.append('\t')
                m.value == "<w:br/>" -> sb.append('\n')
                else -> sb.append(unescape(m.groupValues[1]))
            }
            if (sb.length >= maxChars) break
        }
        return sb.toString().trim()
    }

    private fun unescape(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&apos;", "'").replace("&amp;", "&")
}
