package com.example.batterystorage.practice4.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.batterystorage.practice4.data.StationStatus
import com.example.batterystorage.practice4.viewmodel.PowerFilter
import com.example.batterystorage.practice4.viewmodel.SortOption
import com.example.batterystorage.practice4.viewmodel.StationFilterViewModel

// Набір окремих елементів керування. Екрани різних рівнів складності
// комбінують їх по-різному.

/** Поле пошуку за назвою. */
@Composable
fun SearchField(viewModel: StationFilterViewModel) {
    val query by viewModel.query.collectAsState()
    OutlinedTextField(
        value = query,
        onValueChange = viewModel::onQueryChange,
        label = { Text("Пошук за назвою") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

/** Чипи фільтра за типом технології. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TypeChips(viewModel: StationFilterViewModel) {
    val filters by viewModel.filters.collectAsState()
    val types by viewModel.availableTypes.collectAsState()
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                selected = filters.type == null,
                onClick = { viewModel.onTypeFilter(null) },
                label = { Text("Усі типи") }
            )
        }
        items(types) { type ->
            FilterChip(
                selected = filters.type == type,
                onClick = { viewModel.onTypeFilter(if (filters.type == type) null else type) },
                label = { Text(type) }
            )
        }
    }
}

/** Чипи фільтра за статусом роботи. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusChips(viewModel: StationFilterViewModel) {
    val filters by viewModel.filters.collectAsState()
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                selected = filters.status == null,
                onClick = { viewModel.onStatusFilter(null) },
                label = { Text("Усі статуси") }
            )
        }
        items(StationStatus.values().toList()) { status ->
            FilterChip(
                selected = filters.status == status,
                onClick = {
                    viewModel.onStatusFilter(if (filters.status == status) null else status)
                },
                label = { Text(status.label) }
            )
        }
    }
}

/** Чипи фільтра за мінімальною потужністю. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PowerChips(viewModel: StationFilterViewModel) {
    val filters by viewModel.filters.collectAsState()
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(PowerFilter.values().toList()) { power ->
            FilterChip(
                selected = filters.power == power,
                onClick = { viewModel.onPowerFilter(power) },
                label = { Text("Потужність: ${power.label}") }
            )
        }
    }
}

/** Швидкий вибір сортування чипами (для невеликої кількості варіантів). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortChips(viewModel: StationFilterViewModel, options: List<SortOption>) {
    val filters by viewModel.filters.collectAsState()
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { option ->
            FilterChip(
                selected = filters.sort == option,
                onClick = { viewModel.onSortChange(option) },
                label = { Text(option.label) }
            )
        }
    }
}

/** Випадаюче меню сортування (для більшої кількості варіантів). */
@Composable
fun SortMenu(viewModel: StationFilterViewModel, options: List<SortOption>) {
    val filters by viewModel.filters.collectAsState()
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) {
            Text("Сортування: ${filters.sort.label}")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        viewModel.onSortChange(option)
                        open = false
                    }
                )
            }
        }
    }
}

/** Лічильник результатів: «Показано X з Y». */
@Composable
fun ResultCounter(shown: Int, total: Int) {
    Text("Показано $shown з $total", style = MaterialTheme.typography.labelLarge)
}
