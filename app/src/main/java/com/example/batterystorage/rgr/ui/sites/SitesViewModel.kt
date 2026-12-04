package com.example.batterystorage.rgr.ui.sites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.batterystorage.practice4.data.StationStatus
import com.example.batterystorage.rgr.sites.EssSite
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class SiteFilter(val title: String) {
    ALL("Усі"),
    MONITORED("З моніторингом"),
    ATTENTION("Потребують уваги")
}

enum class SitesView(val title: String) { LIST("Список"), MAP("Мапа") }

/** Рядок списку: об'єкт, останній відомий SoC і відстань до користувача. */
data class SiteItem(val site: EssSite, val soc: Double?, val socIsLive: Boolean, val distanceKm: Double?)

data class SitesUiState(
    val loading: Boolean = true,
    val query: String = "",
    val filter: SiteFilter = SiteFilter.ALL,
    val view: SitesView = SitesView.LIST,
    val sortByDistance: Boolean = false,
    val hasLocation: Boolean = false,
    val items: List<SiteItem> = emptyList(),
    val selectedId: Int? = null
)

/**
 * Перелік об'єктів СНЕ (розвиток практичної № 4: пошук, фільтри, сортування, мапа, GPS).
 * @param lastSoc повертає останній SoC з бази об'єкта або null, якщо даних ще немає.
 */
class SitesViewModel(
    private val sites: List<EssSite>,
    private val lastSoc: suspend (EssSite) -> Double?
) : ViewModel() {

    private data class Options(
        val query: String = "", val filter: SiteFilter = SiteFilter.ALL, val view: SitesView = SitesView.LIST,
        val sortByDistance: Boolean = false, val location: Pair<Double, Double>? = null, val selectedId: Int? = null
    )

    private val options = MutableStateFlow(Options())
    private val socs = MutableStateFlow<Map<Int, Double>?>(null)

    val uiState: StateFlow<SitesUiState> = combine(options, socs) { o, s ->
        val items = sites.map { site ->
            val live = s?.get(site.id)
            SiteItem(
                site, live ?: site.initialSoc.takeIf { site.monitored }, live != null,
                o.location?.let { (lat, lon) -> haversineKm(lat, lon, site.latitude, site.longitude) }
            )
        }
        SitesUiState(
            loading = s == null, query = o.query, filter = o.filter, view = o.view,
            sortByDistance = o.sortByDistance && o.location != null, hasLocation = o.location != null,
            items = apply(items, o.query, o.filter, o.sortByDistance && o.location != null), selectedId = o.selectedId
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SitesUiState())

    init { refresh() }

    /** Перечитує останній SoC об'єктів (після повернення з екрана СНЕ). */
    fun refresh() {
        viewModelScope.launch {
            socs.value = sites.filter { it.monitored }.mapNotNull { site -> lastSoc(site)?.let { site.id to it } }.toMap()
        }
    }

    fun setQuery(q: String) = options.update { it.copy(query = q) }
    fun setFilter(f: SiteFilter) = options.update { it.copy(filter = f) }
    fun setView(v: SitesView) = options.update { it.copy(view = v) }
    fun setSortByDistance(on: Boolean) = options.update { it.copy(sortByDistance = on) }
    fun setLocation(lat: Double, lon: Double) = options.update { it.copy(location = lat to lon) }
    fun select(id: Int?) = options.update { it.copy(selectedId = id) }

    companion object {
        const val LOW_SOC = 20.0

        fun needsAttention(i: SiteItem) =
            i.site.status == StationStatus.MAINTENANCE || (i.soc != null && i.soc < LOW_SOC)

        /** Пошук за назвою, технологією та описом без урахування регістру; фільтр; сортування. */
        fun apply(items: List<SiteItem>, query: String, filter: SiteFilter, byDistance: Boolean): List<SiteItem> {
            val q = query.trim().lowercase()
            val found = items.filter { i ->
                (q.isEmpty() || listOf(i.site.name, i.site.technology, i.site.description).any { it.lowercase().contains(q) }) &&
                    when (filter) {
                        SiteFilter.ALL -> true
                        SiteFilter.MONITORED -> i.site.monitored
                        SiteFilter.ATTENTION -> needsAttention(i)
                    }
            }
            return if (byDistance) found.sortedBy { it.distanceKm ?: Double.MAX_VALUE }
            else found.sortedWith(compareByDescending<SiteItem> { it.site.primary }.thenByDescending { it.site.monitored }.thenBy { it.site.name })
        }

        /** Відстань по великому колу (формула гаверсинусів), км. */
        fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6371.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
            return 2 * r * asin(sqrt(a))
        }
    }
}
