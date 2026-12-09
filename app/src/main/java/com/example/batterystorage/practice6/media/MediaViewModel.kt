package com.example.batterystorage.practice6.media

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Фільтри й сортування медіа. stationId = null — усі станції. */
data class MediaFilter(
    val kinds: Set<MediaKind> = emptySet(),
    val sort: MediaSort = MediaSort.DATE_DESC
)

data class ImportProgress(val done: Int, val total: Int)

/**
 * ViewModel заняття №23. Імпорт виконується послідовно у фоні (репозиторій
 * перемикається на Dispatchers.IO), прогрес і повідомлення — у StateFlow.
 */
class MediaViewModel(private val repo: MediaRepository) : ViewModel() {

    val items: StateFlow<List<MediaItem>> = repo.items

    private val _filter = MutableStateFlow(MediaFilter())
    val filter: StateFlow<MediaFilter> = _filter.asStateFlow()

    /** Станція, до якої прив’язуються нові файли і яку показує просунутий рівень. */
    private val _station = MutableStateFlow(1)
    val station: StateFlow<Int> = _station.asStateFlow()

    private val _progress = MutableStateFlow<ImportProgress?>(null)
    val progress: StateFlow<ImportProgress?> = _progress.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val _viewer = MutableStateFlow<MediaItem?>(null)
    val viewer: StateFlow<MediaItem?> = _viewer.asStateFlow()

    /** Медіа для середнього рівня (усі станції, з фільтром типу). */
    val filtered: StateFlow<List<MediaItem>> = combine(repo.items, _filter) { list, f -> MediaQuery.apply(list, f.kinds, f.sort) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Медіа обраної станції для просунутого рівня. */
    val stationItems: StateFlow<List<MediaItem>> = combine(repo.items, _filter, _station) { list, f, st ->
        MediaQuery.apply(list, f.kinds, f.sort, st)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init { viewModelScope.launch { repo.load() } }

    fun import(sources: List<ImportSource>) {
        if (sources.isEmpty()) return
        viewModelScope.launch {
            var ok = 0
            val failed = ArrayList<String>()
            sources.forEachIndexed { i, s ->
                _progress.value = ImportProgress(i, sources.size)
                try { repo.import(s, _station.value); ok++ } catch (e: MediaException) { failed += e.message.orEmpty() }
                catch (e: java.io.IOException) { failed += "${s.name}: ${e.message}" }
            }
            _progress.value = null
            _message.value = buildString {
                append("Додано файлів: $ok")
                if (failed.isNotEmpty()) append(". Помилки: ").append(failed.joinToString("; "))
            }
        }
    }

    fun rename(id: String, title: String) = viewModelScope.launch {
        try {
            val updated = repo.rename(id, title)
            if (_viewer.value?.id == id) _viewer.value = updated
            _message.value = "Перейменовано: ${updated.title}"
        } catch (e: MediaException) { _message.value = e.message }
    }

    fun delete(id: String) = viewModelScope.launch {
        repo.delete(id)
        if (_viewer.value?.id == id) _viewer.value = null
    }

    fun open(item: MediaItem?) { _viewer.value = item }
    fun setStation(id: Int) { _station.value = id }
    fun setSort(s: MediaSort) = _filter.update { it.copy(sort = s) }
    fun toggleKind(k: MediaKind) = _filter.update { it.copy(kinds = if (k in it.kinds) it.kinds - k else it.kinds + k) }
    fun consumeMessage() { _message.value = null }
    fun fileOf(item: MediaItem) = repo.fileOf(item)
    fun thumbOf(item: MediaItem) = repo.thumbOf(item)
}
