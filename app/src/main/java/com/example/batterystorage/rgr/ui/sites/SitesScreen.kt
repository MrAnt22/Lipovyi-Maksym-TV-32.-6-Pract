package com.example.batterystorage.rgr.ui.sites

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.batterystorage.practice4.data.StationStatus
import com.example.batterystorage.practice4.ui.StationMap
import com.example.batterystorage.practice4.ui.rememberStationCamera
import com.example.batterystorage.practice4.ui.rememberUserLocation
import com.example.batterystorage.rgr.ui.components.EssColors
import com.example.batterystorage.rgr.ui.components.EssTheme
import com.example.batterystorage.rgr.ui.components.LevelBar
import com.example.batterystorage.rgr.ui.components.StatusPill
import com.example.batterystorage.rgr.ui.components.fmt

@Composable
fun SitesScreen(
    viewModel: SitesViewModel,
    userName: String,
    onOpenSite: (Int) -> Unit,
    onOpenPassport: (Int) -> Unit,
    onSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Геолокація (практична № 4) запитується лише тоді, коли вона справді потрібна:
    // на мапі або для сортування за відстанню.
    var wantLocation by rememberSaveable { mutableStateOf(false) }
    if (wantLocation || state.view == SitesView.MAP) {
        val location = rememberUserLocation()
        LaunchedEffect(location.position) { location.position?.let { viewModel.setLocation(it.latitude, it.longitude) } }
    }
    LaunchedEffect(Unit) { viewModel.refresh() }
    SitesContent(
        state, userName,
        SitesActions(
            onQuery = viewModel::setQuery, onFilter = viewModel::setFilter, onView = viewModel::setView,
            onSortByDistance = { on -> wantLocation = wantLocation || on; viewModel.setSortByDistance(on) },
            onSelect = viewModel::select, onOpenSite = onOpenSite, onOpenPassport = onOpenPassport, onSettings = onSettings
        ),
        map = { modifier ->
            val camera = rememberStationCamera()
            StationMap(
                modifier = modifier,
                stations = state.items.map { it.site.toStation(it.soc) },
                selectedId = state.selectedId,
                cameraPositionState = camera,
                hasPermission = state.hasLocation,
                onMarkerClick = { viewModel.select(it.id) }
            )
        }
    )
}

data class SitesActions(
    val onQuery: (String) -> Unit = {},
    val onFilter: (SiteFilter) -> Unit = {},
    val onView: (SitesView) -> Unit = {},
    val onSortByDistance: (Boolean) -> Unit = {},
    val onSelect: (Int?) -> Unit = {},
    val onOpenSite: (Int) -> Unit = {},
    val onOpenPassport: (Int) -> Unit = {},
    val onSettings: () -> Unit = {}
)

/** Безстанова частина екрана «Об'єкти». [map] передається окремо, бо Google Maps недоступна в тестах. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SitesContent(
    state: SitesUiState,
    userName: String,
    actions: SitesActions = SitesActions(),
    map: @Composable (Modifier) -> Unit = { Box(it) }
) {
    EssTheme {
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Об'єкти СНЕ")
                            if (userName.isNotBlank()) Text(userName, style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    actions = {
                        IconButton(onClick = actions.onSettings, modifier = Modifier.testTag("open_settings")) {
                            Icon(Icons.Filled.Settings, contentDescription = "Налаштування")
                        }
                    }
                )
            }
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize().testTag("sites")) {
                Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.query, onValueChange = actions.onQuery, singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, null) },
                        placeholder = { Text("Пошук за назвою, технологією, описом") },
                        modifier = Modifier.fillMaxWidth().testTag("site_search")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SiteFilter.entries.forEach { f ->
                            FilterChip(state.filter == f, { actions.onFilter(f) }, label = { Text(f.title) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                            SitesView.entries.forEachIndexed { i, v ->
                                SegmentedButton(state.view == v, { actions.onView(v) }, SegmentedButtonDefaults.itemShape(i, SitesView.entries.size),
                                    modifier = Modifier.testTag("view_${v.name}")) { Text(v.title) }
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        FilterChip(state.sortByDistance, { actions.onSortByDistance(!state.sortByDistance) }, label = { Text("Найближчі") })
                    }
                }
                if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                when (state.view) {
                    SitesView.LIST -> LazyColumn(
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("site_list")
                    ) {
                        if (state.items.isEmpty()) item { Text("Об'єктів, що відповідають умовам, немає", Modifier.padding(8.dp)) }
                        items(state.items, key = { it.site.id }) { item ->
                            SiteCard(item, onClick = { if (item.site.monitored) actions.onOpenSite(item.site.id) else actions.onOpenPassport(item.site.id) })
                        }
                    }
                    SitesView.MAP -> Column(Modifier.fillMaxSize()) {
                        map(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp))
                        state.items.firstOrNull { it.site.id == state.selectedId }?.let { sel ->
                            Column(Modifier.padding(12.dp)) {
                                SiteCard(sel, onClick = {})
                                Spacer(Modifier.padding(4.dp))
                                Button(onClick = {
                                    if (sel.site.monitored) actions.onOpenSite(sel.site.id) else actions.onOpenPassport(sel.site.id)
                                }, modifier = Modifier.fillMaxWidth()) {
                                    Text(if (sel.site.monitored) "Відкрити моніторинг" else "Паспорт об'єкта")
                                }
                            }
                        } ?: Text("Торкніться маркера, щоб вибрати об'єкт", Modifier.padding(12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun SiteCard(item: SiteItem, onClick: () -> Unit) {
    val s = item.site
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("site_${s.id}"),
        colors = CardDefaults.cardColors(
            containerColor = if (s.primary) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (s.monitored) StatusPill("Моніторинг", EssColors.Ok) else StatusPill("Лише паспорт", EssColors.forState(com.example.batterystorage.rgr.domain.UnitState.OFFLINE))
            }
            Text(
                "${s.technology} · ${s.ratedPowerKw} кВт" + (if (s.monitored) " · ${(s.energyKwh / 1000).fmt(2)} МВт·год" else "") +
                    " · ${s.status.label}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (item.soc != null) Row(verticalAlignment = Alignment.CenterVertically) {
                LevelBar((item.soc / 100).toFloat(), EssColors.forSoc(item.soc), Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text("SoC ${item.soc.fmt(0)} %" + if (item.socIsLive) "" else " (паспорт)", style = MaterialTheme.typography.labelMedium)
            }
            Row {
                Text(s.description, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 2)
                item.distanceKm?.let { Text("  ${it.fmt(1)} км", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
            }
            if (s.status == StationStatus.MAINTENANCE) Text("Об'єкт на обслуговуванні: стійки виведено з роботи",
                style = MaterialTheme.typography.labelMedium, color = EssColors.Discharge)
        }
    }
}
