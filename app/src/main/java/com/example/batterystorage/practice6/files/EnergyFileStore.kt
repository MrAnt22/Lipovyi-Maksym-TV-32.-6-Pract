package com.example.batterystorage.practice6.files

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

enum class FileFormat(val label: String, val fileName: String, val mime: String) {
    CSV("CSV", "energy_records.csv", "text/csv"),
    JSON("JSON", "energy_history.json", "application/json")
}

/** Стан файлу після читання: записи, помилки та службова інформація для UI. */
data class LoadResult(
    val format: FileFormat,
    val records: List<EnergyRecord> = emptyList(),
    val errors: List<ParseError> = emptyList(),
    val exists: Boolean = false,
    val sizeBytes: Long = 0,
    val path: String = "",
    val ioError: String? = null
)

/**
 * Сховище файлів у ВНУТРІШНЬОМУ сховищі застосунку (context.filesDir):
 * інші застосунки до нього доступу не мають, дозволи не потрібні,
 * файли видаляються разом із застосунком.
 *
 * Усі операції — suspend і виконуються на [io]-диспетчері, тому не
 * блокують UI. Mutex не дає двом записам перетнутися.
 * Запис атомарний: спочатку тимчасовий файл, потім rename — якщо
 * застосунок упаде під час запису, старий файл залишиться цілим.
 */
class EnergyFileStore(
    private val dir: File,
    private val io: CoroutineDispatcher = Dispatchers.IO
) {
    private val mutex = Mutex()

    fun file(format: FileFormat) = File(dir, format.fileName)

    fun encode(format: FileFormat, records: List<EnergyRecord>): String = when (format) {
        FileFormat.CSV -> CsvCodec.encode(records)
        FileFormat.JSON -> JsonCodec.encode(records)
    }

    fun decode(format: FileFormat, text: String): ParseResult = when (format) {
        FileFormat.CSV -> CsvCodec.decode(text)
        FileFormat.JSON -> JsonCodec.decode(text)
    }

    suspend fun load(format: FileFormat): LoadResult = withContext(io) { mutex.withLock { loadUnlocked(format) } }

    suspend fun save(format: FileFormat, records: List<EnergyRecord>) = withContext(io) {
        mutex.withLock { writeAtomic(file(format), encode(format, records)) }
    }

    /**
     * Додати запис: прочитати наявні коректні записи, дописати новий, зберегти.
     * Уся послідовність «читання → зміна → запис» виконується під ОДНИМ
     * блокуванням: інакше два паралельні додавання прочитають той самий стан
     * і другий запис затре перший (цю гонку виявив інтеграційний тест №25).
     */
    suspend fun append(format: FileFormat, record: EnergyRecord): LoadResult = modify(format) { it + record }

    suspend fun delete(format: FileFormat, id: Long): LoadResult = modify(format) { list -> list.filterNot { it.id == id } }

    private suspend fun modify(format: FileFormat, change: (List<EnergyRecord>) -> List<EnergyRecord>): LoadResult = withContext(io) {
        mutex.withLock {
            val current = loadUnlocked(format)
            writeAtomic(file(format), encode(format, change(current.records)))
            loadUnlocked(format)
        }
    }

    private fun loadUnlocked(format: FileFormat): LoadResult {
        val f = file(format)
        if (!f.exists()) return LoadResult(format, path = f.absolutePath)
        return try {
            val parsed = decode(format, f.readText(Charsets.UTF_8))
            LoadResult(format, parsed.records, parsed.errors, true, f.length(), f.absolutePath)
        } catch (e: IOException) {
            LoadResult(format, exists = true, path = f.absolutePath, ioError = "Не вдалося прочитати файл: ${e.message}")
        }
    }

    suspend fun clear(format: FileFormat) = withContext(io) { mutex.withLock { file(format).delete() } }

    suspend fun rawText(format: FileFormat, maxChars: Int = 4000): String = withContext(io) {
        val f = file(format)
        if (!f.exists()) "" else f.readText(Charsets.UTF_8).let { if (it.length > maxChars) it.take(maxChars) + "\n…" else it }
    }

    /** Для демонстрації обробки помилок: дописує у файл свідомо некоректні дані. */
    suspend fun corrupt(format: FileFormat) = withContext(io) {
        mutex.withLock {
            val f = file(format)
            when (format) {
                FileFormat.CSV -> f.appendText("999,1,Пошкоджений рядок,abc\n999,1,Станція,Тип,не_число,,1,1,150,CHARGING,,\n")
                FileFormat.JSON -> f.writeText(f.takeIf { it.exists() }?.readText().orEmpty().dropLast(3) + "{ зламано")
            }
        }
    }

    private fun writeAtomic(target: File, text: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(text, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            // На деяких файлових системах rename поверх існуючого файлу не працює
            target.delete()
            if (!tmp.renameTo(target)) throw IOException("rename ${tmp.name} → ${target.name} не вдався")
        }
    }
}
