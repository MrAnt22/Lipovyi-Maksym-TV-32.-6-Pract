package com.example.batterystorage.practice6.files

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.batterystorage.practice4.data.StationStatus
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.TimeZone

/** Поля форми введення — рядки, як їх набрав користувач. */
data class RecordForm(
    val stationId: Int = 1,
    val dateTime: String = "",
    val powerKw: String = "",
    val energyKwh: String = "",
    val socPercent: String = "",
    val temperatureC: String = "",
    /** null — статус визначається автоматично за знаком потужності. */
    val status: StationStatus? = null,
    val note: String = ""
)

/** Перевірка форми: або помилки по полях, або готовий запис. */
object RecordFormValidator {
    sealed interface Result {
        data class Ok(val record: EnergyRecord) : Result
        data class Invalid(val errors: Map<String, String>) : Result
    }

    fun validate(f: RecordForm, id: Long, now: Long, tz: TimeZone = TimeZone.getDefault()): Result {
        val e = LinkedHashMap<String, String>()
        val station = StationCatalog.byId(f.stationId)
        if (station == null) e["station"] = "Оберіть станцію"
        val ts = if (f.dateTime.isBlank()) now else DateFormats.parseHuman(f.dateTime, tz)
        if (ts == null) e["dateTime"] = "Формат: дд.мм.рррр гг:хх"
        else if (ts > now + 60_000) e["dateTime"] = "Дата не може бути в майбутньому"
        fun num(key: String, s: String) = s.trim().replace(',', '.').toDoubleOrNull().also { if (it == null) e[key] = "Введіть число" }
        val power = num("powerKw", f.powerKw)
        val limit = (station?.powerKw ?: 10_000) * 1.2
        if (power != null && kotlin.math.abs(power) > limit) e["powerKw"] = "Більше за номінал станції (±${limit.toInt()} кВт)"
        val energy = num("energyKwh", f.energyKwh)
        if (power != null && energy != null && power * energy < 0) e["energyKwh"] = "Знак енергії має збігатися зі знаком потужності"
        val soc = f.socPercent.trim().toIntOrNull()
        if (soc == null || soc !in 0..100) e["socPercent"] = "Ціле число 0…100"
        val temp = if (f.temperatureC.isBlank()) null else f.temperatureC.trim().replace(',', '.').toDoubleOrNull()
        if (f.temperatureC.isNotBlank() && (temp == null || temp !in -40.0..80.0)) e["temperatureC"] = "Число від −40 до 80 або порожньо"
        if (f.note.length > 200) e["note"] = "Не більше 200 символів"
        if (e.isNotEmpty() || station == null || ts == null || power == null || energy == null || soc == null) return Result.Invalid(e)
        val status = f.status ?: when {
            power > 0.5 -> StationStatus.CHARGING
            power < -0.5 -> StationStatus.DISCHARGING
            else -> StationStatus.IDLE
        }
        return Result.Ok(EnergyRecord(id, station.id, station.name, station.type, ts, power, energy, soc, status, temp, f.note.trim()))
    }
}

/** Готові для UI результати аналітики просунутого рівня. */
data class AnalyticsState(
    val filtered: List<EnergyRecord> = emptyList(),
    val days: List<DayBucket> = emptyList(),
    val stations: List<StationSummary> = emptyList(),
    val totalRecords: Int = 0
) {
    val chargedKwh get() = days.sumOf { it.chargedKwh }
    val dischargedKwh get() = days.sumOf { it.dischargedKwh }
}

/**
 * ViewModel заняття №22. Тримає стан обох файлів у StateFlow, а
 * аналітику (фільтр + сортування + агрегація) обчислює реактивно:
 * будь-яка зміна файлу, фільтра чи джерела перераховує результат на
 * фоновому диспетчері [compute] (mapLatest скасовує застарілий розрахунок).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FilesViewModel(
    private val store: EnergyFileStore,
    private val now: () -> Long = System::currentTimeMillis,
    compute: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val _files = MutableStateFlow(FileFormat.entries.associateWith { LoadResult(it) })
    val files: StateFlow<Map<FileFormat, LoadResult>> = _files.asStateFlow()

    private val _form = MutableStateFlow(RecordForm())
    val form: StateFlow<RecordForm> = _form.asStateFlow()
    private val _formErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val formErrors: StateFlow<Map<String, String>> = _formErrors.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val _raw = MutableStateFlow<String?>(null)
    val raw: StateFlow<String?> = _raw.asStateFlow()

    private val _query = MutableStateFlow(RecordQuery(period = Period.WEEK))
    val query: StateFlow<RecordQuery> = _query.asStateFlow()
    private val _source = MutableStateFlow(FileFormat.JSON)
    val source: StateFlow<FileFormat> = _source.asStateFlow()

    val analytics: StateFlow<AnalyticsState> = combine(_files, _query, _source) { files, q, src -> Triple(files[src], q, src) }
        .mapLatest { (res, q, _) ->
            val all = res?.records.orEmpty()
            val filtered = RecordAnalytics.apply(all, q, now())
            AnalyticsState(filtered, RecordAnalytics.byDay(filtered), RecordAnalytics.byStation(filtered), all.size)
        }
        .flowOn(compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnalyticsState())

    init { reload() }

    fun reload() = io {
        FileFormat.entries.forEach { f -> val r = store.load(f); _files.update { it + (f to r) } }
    }

    fun updateForm(transform: (RecordForm) -> RecordForm) {
        _form.update(transform)
        if (_formErrors.value.isNotEmpty()) _formErrors.value = emptyMap()
    }

    /** Зберегти запис з форми у файл обраного формату. */
    fun submit(format: FileFormat) {
        val id = RecordAnalytics.nextId(_files.value[format]?.records.orEmpty())
        when (val r = RecordFormValidator.validate(_form.value, id, now())) {
            is RecordFormValidator.Result.Invalid -> _formErrors.value = r.errors
            is RecordFormValidator.Result.Ok -> io {
                val res = store.append(format, r.record)
                _files.update { it + (format to res) }
                _form.update { RecordForm(stationId = it.stationId) }
                _message.value = "Запис #${r.record.id} збережено у ${format.label}"
            }
        }
    }

    fun generateDemo(format: FileFormat) = io {
        store.save(format, EnergyDemoData.generate(now()))
        _files.update { it + (format to store.load(format)) }
        _message.value = "Згенеровано демо-дані за 30 днів (${format.label})"
    }

    fun clear(format: FileFormat) = io {
        store.clear(format)
        _files.update { it + (format to store.load(format)) }
        _message.value = "Файл ${format.fileName} видалено"
    }

    fun delete(format: FileFormat, id: Long) = io { _files.update { it + (format to store.delete(format, id)) } }

    fun corrupt(format: FileFormat) = io {
        store.corrupt(format)
        _files.update { it + (format to store.load(format)) }
    }

    fun showRaw(format: FileFormat?) = io { _raw.value = format?.let { store.rawText(it) } }

    /** Імпорт тексту з файлу, обраного користувачем: коректні записи додаються з новими id. */
    fun import(format: FileFormat, text: String) = io {
        val parsed = store.decode(format, text)
        val existing = _files.value[format]?.records.orEmpty()
        var next = RecordAnalytics.nextId(existing)
        store.save(format, existing + parsed.records.map { it.copy(id = next++) })
        _files.update { it + (format to store.load(format)) }
        _message.value = "Імпортовано ${parsed.records.size} записів" +
            if (parsed.errors.isNotEmpty()) ", пропущено з помилками: ${parsed.errors.size}" else ""
    }

    /** Текст для експорту у файл, обраний користувачем (Storage Access Framework). */
    fun exportText(format: FileFormat): String = store.encode(format, _files.value[format]?.records.orEmpty())

    fun consumeMessage() { _message.value = null }
    fun setSource(f: FileFormat) { _source.value = f }
    fun setPeriod(p: Period) = _query.update { it.copy(period = p) }
    fun toggleType(t: String) = _query.update { it.copy(types = it.types.toggle(t)) }
    fun toggleStatus(s: StationStatus) = _query.update { it.copy(statuses = it.statuses.toggle(s)) }
    fun setSort(s: SortField) = _query.update { if (it.sort == s) it.copy(ascending = !it.ascending) else it.copy(sort = s) }

    private fun <T> Set<T>.toggle(v: T) = if (v in this) this - v else this + v

    /** Запуск файлової операції з індикатором зайнятості та перехопленням помилок вводу/виводу. */
    private fun io(block: suspend () -> Unit) = viewModelScope.launch {
        _busy.value = true
        try { block() } catch (e: java.io.IOException) { _message.value = "Помилка файлу: ${e.message}" }
        finally { _busy.value = false }
    }
}
