package com.example.batterystorage.practice6.media

import com.google.gson.Gson
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.UUID

/** Помилка імпорту з повідомленням для користувача. */
class MediaException(message: String) : Exception(message)

/** Джерело імпорту: назва, MIME, розмір і спосіб відкрити потік (з content:// URI або файлу камери). */
class ImportSource(val name: String, val mime: String?, val size: Long, val open: () -> InputStream)

/**
 * Сховище фото та документів енергетичних об’єктів.
 *
 * Структура у filesDir/media:
 *   photo/…jpg, pdf/…pdf, docx/…docx — самі файли (копії, а не посилання на
 *   галерею: доступ до чужого URI може зникнути після перезапуску);
 *   thumbs/<id>.jpg — мініатюри (дисковий кеш);
 *   media_index.json — метадані (Gson).
 * Внутрішнє сховище не потребує жодних дозволів на пам’ять.
 */
class MediaRepository(
    private val root: File,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis
) {
    companion object {
        const val MAX_DOC_BYTES = 25L * 1024 * 1024
    }

    private val gson = Gson()
    private val mutex = Mutex()
    private val indexFile get() = File(root, "media_index.json")
    private val _items = MutableStateFlow<List<MediaItem>>(emptyList())
    val items: StateFlow<List<MediaItem>> = _items.asStateFlow()

    fun fileOf(item: MediaItem) = File(root, "${item.kind.name.lowercase()}/${item.fileName}")
    fun thumbOf(item: MediaItem) = File(root, "thumbs/${item.id}.jpg")

    suspend fun load() = withContext(io) {
        mutex.withLock {
            _items.value = runCatching {
                if (!indexFile.exists()) emptyList()
                else gson.fromJson(indexFile.readText(), Array<MediaItem>::class.java)?.toList().orEmpty()
                    .filter { fileOf(it).exists() }          // файл видалили поза застосунком — прибираємо з індексу
            }.getOrDefault(emptyList())
        }
    }

    /** Імпорт файлу: перевірка типу за вмістом → оптимізація/копіювання → мініатюра → запис в індекс. */
    suspend fun import(src: ImportSource, stationId: Int): MediaItem = withContext(io) {
        val header = src.open().use { s -> ByteArray(16).let { b -> val n = s.read(b); if (n <= 0) ByteArray(0) else b.copyOf(n) } }
        val kind = FileTypeDetector.detect(header, src.mime, src.name)
            ?: throw MediaException("Непідтримуваний тип файлу «${src.name}». Дозволено: JPEG/PNG/WebP/HEIC, PDF, DOCX")
        if (kind != MediaKind.PHOTO && src.size > MAX_DOC_BYTES) throw MediaException("Документ більший за 25 МБ")
        val id = UUID.randomUUID().toString()
        val title = MediaNames.withoutExtension(src.name).take(MediaNames.MAX).ifBlank { kind.label }
        val fileName = MediaNames.safeFileName(title, id, kind.ext)
        val target = File(root, "${kind.name.lowercase()}/$fileName").apply { parentFile?.mkdirs() }
        val thumb = File(root, "thumbs/$id.jpg").apply { parentFile?.mkdirs() }
        var w: Int? = null; var h: Int? = null; var pages: Int? = null
        var original = src.size
        when (kind) {
            MediaKind.PHOTO -> {
                val opt = ImageProcessor.optimize(src.open) ?: throw MediaException("Не вдалося декодувати зображення")
                if (original <= 0) original = src.open().use { it.skip(Long.MAX_VALUE) }
                target.writeBytes(opt.bytes)
                w = opt.width; h = opt.height
                ImageProcessor.thumbnail(target)?.let(thumb::writeBytes)
            }
            MediaKind.PDF -> {
                src.open().use { input -> target.outputStream().use { input.copyTo(it) } }
                try {
                    val (count, preview) = ImageProcessor.pdfInfo(target)
                    pages = count
                    preview?.let(thumb::writeBytes)
                } catch (e: Exception) {
                    target.delete(); throw MediaException("PDF пошкоджений або захищений паролем")
                }
            }
            MediaKind.DOCX -> {
                src.open().use { input -> target.outputStream().use { input.copyTo(it) } }
                if (target.inputStream().use { DocxText.extract(it, 10) } == null) {
                    target.delete(); throw MediaException("ZIP-архів не є документом Word (немає word/document.xml)")
                }
            }
        }
        val item = MediaItem(
            id, stationId, kind, title, fileName,
            if (kind == MediaKind.PHOTO) "image/jpeg" else src.mime ?: "application/octet-stream",
            target.length(), if (original > 0) original else target.length(), clock(), w, h, pages
        )
        mutex.withLock { _items.value = _items.value + item; saveIndex() }
        item
    }

    /** Перейменування: змінюється назва в індексі та ім’я файлу на диску (розширення зберігається). */
    suspend fun rename(id: String, newTitle: String): MediaItem = withContext(io) {
        MediaNames.validate(newTitle)?.let { throw MediaException(it) }
        mutex.withLock {
            val item = _items.value.firstOrNull { it.id == id } ?: throw MediaException("Файл не знайдено")
            val newName = MediaNames.safeFileName(newTitle, id, item.kind.ext)
            val from = fileOf(item)
            val to = File(from.parentFile, newName)
            if (from != to && !from.renameTo(to)) throw MediaException("Не вдалося перейменувати файл")
            val updated = item.copy(title = newTitle.trim(), fileName = newName)
            _items.value = _items.value.map { if (it.id == id) updated else it }
            saveIndex()
            updated
        }
    }

    suspend fun delete(id: String) = withContext(io) {
        mutex.withLock {
            val item = _items.value.firstOrNull { it.id == id } ?: return@withLock
            fileOf(item).delete(); thumbOf(item).delete()
            ThumbnailCache.invalidate(item.id)
            _items.value = _items.value - item
            saveIndex()
        }
    }

    /** Загальний обсяг медіа станції (для підсумку на екрані). */
    fun totalBytes(items: List<MediaItem>) = items.sumOf { it.sizeBytes }

    private fun saveIndex() {
        root.mkdirs()
        val tmp = File(root, "media_index.json.tmp")
        tmp.writeText(gson.toJson(_items.value.toTypedArray()))
        if (!tmp.renameTo(indexFile)) { indexFile.delete(); tmp.renameTo(indexFile) }
    }
}

/** Чиста функція сортування й фільтрації для екрана (тестується без Android). */
object MediaQuery {
    fun apply(items: List<MediaItem>, kinds: Set<MediaKind>, sort: MediaSort, stationId: Int? = null): List<MediaItem> {
        val f = items.filter { (kinds.isEmpty() || it.kind in kinds) && (stationId == null || it.stationId == stationId) }
        return when (sort) {
            MediaSort.DATE_DESC -> f.sortedByDescending { it.addedAt }
            MediaSort.DATE_ASC -> f.sortedBy { it.addedAt }
            MediaSort.NAME -> f.sortedBy { it.title.lowercase() }
            MediaSort.TYPE -> f.sortedWith(compareBy<MediaItem> { it.kind.ordinal }.thenByDescending { it.addedAt })
            MediaSort.SIZE -> f.sortedByDescending { it.sizeBytes }
        }
    }
}
