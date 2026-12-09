package com.example.batterystorage.practice6.pdf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.batterystorage.practice6.files.EnergyDemoData
import com.example.batterystorage.practice6.files.EnergyFileStore
import com.example.batterystorage.practice6.files.FileFormat
import com.example.batterystorage.practice6.files.Period
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Стан генерації для UI. */
sealed interface GenState {
    data object Idle : GenState
    data class Running(val level: ReportLevel, val progress: Float, val stage: String) : GenState
    data class Done(val level: ReportLevel, val report: GeneratedReport) : GenState
    data class Failed(val message: String) : GenState
}

/** Збережений файл звіту для списку. */
data class SavedReport(val file: File, val sizeBytes: Long, val modified: Long)

/**
 * ViewModel заняття №24: збирає дані (файл №22 або демо), запускає
 * асинхронну генерацію PDF і публікує прогрес у StateFlow. Одночасно
 * виконується лише одна генерація; попередню можна скасувати.
 */
class PdfViewModel(
    private val store: EnergyFileStore,
    private val reportsDir: File,
    private val now: () -> Long = System::currentTimeMillis,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val _request = MutableStateFlow(ReportRequest())
    val request: StateFlow<ReportRequest> = _request.asStateFlow()

    private val _state = MutableStateFlow<GenState>(GenState.Idle)
    val state: StateFlow<GenState> = _state.asStateFlow()

    private val _reports = MutableStateFlow<List<SavedReport>>(emptyList())
    val reports: StateFlow<List<SavedReport>> = _reports.asStateFlow()

    /** Останній згенерований файл для кожного рівня — його показує вкладка. */
    private val _latest = MutableStateFlow<Map<ReportLevel, GeneratedReport>>(emptyMap())
    val latest: StateFlow<Map<ReportLevel, GeneratedReport>> = _latest.asStateFlow()

    private var job: Job? = null

    init { refreshList() }

    fun update(transform: (ReportRequest) -> ReportRequest) = _request.update(transform)

    /** Звіт рівня [level]: базовий і середній мають фіксований склад, просунутий — з форми. */
    fun generate(level: ReportLevel) {
        job?.cancel()
        val req = when (level) {
            ReportLevel.BASIC -> ReportRequest(title = "Базовий звіт: об’єкти накопичення енергії", period = Period.WEEK, level = level, titlePage = false)
            ReportLevel.MEDIUM -> ReportRequest(title = "Аналітичний звіт BESS з графіками", period = Period.WEEK, level = level, titlePage = false)
            ReportLevel.ADVANCED -> _request.value.copy(level = level)
        }
        job = viewModelScope.launch {
            _state.value = GenState.Running(level, 0f, "Підготовка даних")
            try {
                val (records, demo) = loadRecords(req)
                val data = withContext(dispatcher) { ReportDataBuilder.build(records, req, now(), demo) }
                val file = File(reportsDir, PdfReportGenerator.fileName(level, now()))
                val result = PdfReportGenerator.generate(data, file, dispatcher) { p, stage ->
                    _state.value = GenState.Running(level, p, stage)
                }
                _latest.update { it + (level to result) }
                _state.value = GenState.Done(level, result)
                refreshList()
            } catch (e: CancellationException) {
                _state.value = GenState.Idle
                throw e
            } catch (e: Exception) {
                _state.value = GenState.Failed("Не вдалося створити PDF: ${e.message}")
            }
        }
    }

    fun cancel() { job?.cancel(); _state.value = GenState.Idle }

    /** Дані з файлу заняття №22; якщо файл порожній — демо-генератор (і позначка у звіті). */
    private suspend fun loadRecords(req: ReportRequest): Pair<List<com.example.batterystorage.practice6.files.EnergyRecord>, Boolean> {
        val fromFile = when (req.source) {
            DataSource.JSON_FILE -> store.load(FileFormat.JSON).records
            DataSource.CSV_FILE -> store.load(FileFormat.CSV).records
            DataSource.DEMO -> emptyList()
        }
        return if (fromFile.isNotEmpty()) fromFile to false
        else withContext(dispatcher) { EnergyDemoData.generate(now()) } to true
    }

    fun refreshList() = viewModelScope.launch {
        _reports.value = withContext(Dispatchers.IO) {
            reportsDir.listFiles { f -> f.extension == "pdf" }.orEmpty()
                .map { SavedReport(it, it.length(), it.lastModified()) }.sortedByDescending { it.modified }
        }
    }

    fun delete(r: SavedReport) = viewModelScope.launch {
        withContext(Dispatchers.IO) { r.file.delete() }
        _latest.update { m -> m.filterValues { it.file != r.file } }
        refreshList()
    }
}
