package com.example.batterystorage.practice6.files

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.batterystorage.practice4.data.StationStatus
import com.example.batterystorage.practice6.common.Hint
import com.example.batterystorage.practice6.common.MetricTile
import com.example.batterystorage.practice6.common.P6Card
import com.example.batterystorage.practice6.common.P6Scaffold
import com.example.batterystorage.practice6.common.f
import com.example.batterystorage.practice6.common.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Практичне заняття №22 — CSV і JSON для зберігання та аналізу даних станцій накопичення. */
@Composable
fun FilesScreen(onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val vm: FilesViewModel = viewModel(factory = viewModelFactory {
        initializer { FilesViewModel(EnergyFileStore(java.io.File(context.filesDir, "energy"))) }
    })
    val files by vm.files.collectAsStateWithLifecycle()
    val form by vm.form.collectAsStateWithLifecycle()
    val errors by vm.formErrors.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val raw by vm.raw.collectAsStateWithLifecycle()

    LaunchedEffect(message) { if (message != null) { delay(3500); vm.consumeMessage() } }

    P6Scaffold("№22 CSV і JSON", onBack) { tab ->
        Column(Modifier.fillMaxSize()) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            MessageBanner(message)
            val actions = FileActions(
                onForm = vm::updateForm, onSubmit = vm::submit, onDemo = vm::generateDemo, onClear = vm::clear,
                onDelete = vm::delete, onCorrupt = vm::corrupt, onRaw = { vm.showRaw(it) }
            )
            when (tab) {
                0 -> BasicCsvContent(form, errors, files.getValue(FileFormat.CSV), actions)
                1 -> MediumJsonContent(form, errors, files.getValue(FileFormat.JSON), actions)
                else -> {
                    val analytics by vm.analytics.collectAsStateWithLifecycle()
                    val query by vm.query.collectAsStateWithLifecycle()
                    val source by vm.source.collectAsStateWithLifecycle()
                    AdvancedAnalyticsScreen(vm, analytics, query, source, files.getValue(source))
                }
            }
        }
    }
    raw?.let { RawFileDialog(it) { vm.showRaw(null) } }
}

/** Набір дій над файлами, спільний для базового й середнього рівнів. */
data class FileActions(
    val onForm: ((RecordForm) -> RecordForm) -> Unit,
    val onSubmit: (FileFormat) -> Unit,
    val onDemo: (FileFormat) -> Unit,
    val onClear: (FileFormat) -> Unit,
    val onDelete: (FileFormat, Long) -> Unit,
    val onCorrupt: (FileFormat) -> Unit,
    val onRaw: (FileFormat) -> Unit
)

@Composable
fun MessageBanner(message: String?) {
    AnimatedVisibility(message != null) {
        Card(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).testTag("message"),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        ) { Text(message.orEmpty(), Modifier.padding(12.dp)) }
    }
}

// ------------------------------ Базовий рівень: CSV ------------------------------

@Composable
fun BasicCsvContent(form: RecordForm, errors: Map<String, String>, file: LoadResult, a: FileActions) {
    val newestFirst = remember(file.records) { file.records.sortedByDescending { it.timestamp } }
    LazyColumn(
        Modifier.fillMaxSize().testTag("csv_list"), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { RecordFormCard(form, errors, a.onForm) }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ a.onSubmit(FileFormat.CSV) }, Modifier.testTag("save_csv")) { Text("Зберегти у CSV") }
                OutlinedButton({ a.onDemo(FileFormat.CSV) }) { Text("Демо-дані") }
                OutlinedButton({ a.onRaw(FileFormat.CSV) }) { Text("Вміст файлу") }
            }
        }
        item { FileInfoCard(file, onCorrupt = { a.onCorrupt(FileFormat.CSV) }, onClear = { a.onClear(FileFormat.CSV) }) }
        if (newestFirst.isEmpty()) item { Hint("Записів ще немає — заповніть форму або згенеруйте демо-дані.") }
        items(newestFirst, key = { it.id }) { r -> RecordRow(r) { a.onDelete(FileFormat.CSV, r.id) } }
    }
}

// ------------------------------ Середній рівень: JSON ------------------------------

@Composable
fun MediumJsonContent(form: RecordForm, errors: Map<String, String>, file: LoadResult, a: FileActions) {
    val rows = remember(file.records) { file.records.sortedWith(compareBy({ it.stationId }, { -it.timestamp })) }
    LazyColumn(
        Modifier.fillMaxSize().testTag("json_list"), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { RecordFormCard(form, errors, a.onForm) }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ a.onSubmit(FileFormat.JSON) }, Modifier.testTag("save_json")) { Text("Зберегти у JSON") }
                OutlinedButton({ a.onDemo(FileFormat.JSON) }) { Text("Демо-дані") }
                OutlinedButton({ a.onRaw(FileFormat.JSON) }) { Text("Показати JSON") }
            }
        }
        item { FileInfoCard(file, onCorrupt = { a.onCorrupt(FileFormat.JSON) }, onClear = { a.onClear(FileFormat.JSON) }) }
        item {
            P6Card("Таблиця показників (${rows.size})") {
                if (rows.isEmpty()) Hint("JSON-файл порожній або ще не створений.")
                else RecordTable(rows.take(200))
                if (rows.size > 200) Hint("Показано перші 200 рядків.")
            }
        }
    }
}

private val TABLE_COLUMNS = listOf("Станція" to 150, "Дата" to 112, "P, кВт" to 70, "E, кВт·год" to 84, "SoC" to 46, "Статус" to 104, "T, °C" to 52)

/** Таблиця з фіксованими ширинами колонок; прокручується горизонтально на вузьких екранах. */
@Composable
fun RecordTable(records: List<EnergyRecord>) {
    Column(Modifier.horizontalScroll(rememberScrollState()).testTag("record_table")) {
        Row(Modifier.padding(vertical = 4.dp)) {
            TABLE_COLUMNS.forEach { (t, w) -> Text(t, Modifier.width(w.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium) }
        }
        HorizontalDivider()
        records.forEachIndexed { i, r ->
            val bg = if (i % 2 == 1) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent
            Row(Modifier.padding(vertical = 3.dp)) {
                val cells = listOf(
                    r.stationName, DateFormats.human(r.timestamp), r.powerKw.f(0), r.energyKwh.f(0),
                    "${r.socPercent}%", r.status.label, r.temperatureC?.f(1) ?: "—"
                )
                cells.forEachIndexed { c, v ->
                    Text(v, Modifier.width(TABLE_COLUMNS[c].second.dp), style = MaterialTheme.typography.bodySmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (c == 2) powerColor(r.powerKw) else MaterialTheme.colorScheme.onSurface)
                }
            }
            if (bg != Color.Transparent) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        }
    }
}

fun powerColor(p: Double): Color = when {
    p > 0.5 -> Color(0xFF2E7D32)
    p < -0.5 -> Color(0xFFE65100)
    else -> Color(0xFF757575)
}

// ------------------------------ Спільні елементи ------------------------------

@Composable
fun RecordFormCard(form: RecordForm, errors: Map<String, String>, onForm: ((RecordForm) -> RecordForm) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    P6Card("Новий показник") {
        Box {
            OutlinedButton({ menu = true }, Modifier.fillMaxWidth().testTag("station_picker")) {
                Text("Станція: " + (StationCatalog.byId(form.stationId)?.name ?: "—"))
            }
            DropdownMenu(menu, { menu = false }) {
                StationCatalog.stations.forEach { s ->
                    DropdownMenuItem({ Text("${s.name} (${s.type})") }, { onForm { f -> f.copy(stationId = s.id) }; menu = false })
                }
            }
        }
        Field("Дата і час (порожньо — зараз)", form.dateTime, errors["dateTime"], "f_date", KeyboardType.Text) { v -> onForm { it.copy(dateTime = v) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field("Потужність, кВт (±)", form.powerKw, errors["powerKw"], "f_power", modifier = Modifier.weight(1f)) { v -> onForm { it.copy(powerKw = v) } }
            Field("Енергія, кВт·год", form.energyKwh, errors["energyKwh"], "f_energy", modifier = Modifier.weight(1f)) { v -> onForm { it.copy(energyKwh = v) } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field("SoC, %", form.socPercent, errors["socPercent"], "f_soc", KeyboardType.Number, Modifier.weight(1f)) { v -> onForm { it.copy(socPercent = v) } }
            Field("Температура, °C", form.temperatureC, errors["temperatureC"], "f_temp", modifier = Modifier.weight(1f)) { v -> onForm { it.copy(temperatureC = v) } }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(form.status == null, { onForm { it.copy(status = null) } }, { Text("Статус: авто") })
            StationStatus.entries.forEach { s -> FilterChip(form.status == s, { onForm { it.copy(status = s) } }, { Text(s.label) }) }
        }
        Field("Примітка", form.note, errors["note"], "f_note", KeyboardType.Text) { v -> onForm { it.copy(note = v) } }
        Hint("«+» — заряджання (енергія з мережі), «−» — розряджання (віддача в мережу).")
    }
}

@Composable
private fun Field(
    label: String, value: String, error: String?, tag: String,
    keyboard: KeyboardType = KeyboardType.Decimal, modifier: Modifier = Modifier.fillMaxWidth(), onChange: (String) -> Unit
) {
    OutlinedTextField(
        value, onChange, modifier.testTag(tag), label = { Text(label) }, singleLine = true, isError = error != null,
        supportingText = error?.let { { Text(it) } }, keyboardOptions = KeyboardOptions(keyboardType = keyboard)
    )
}

@Composable
fun FileInfoCard(file: LoadResult, onCorrupt: () -> Unit, onClear: () -> Unit) {
    P6Card("Файл ${file.format.fileName}", Modifier.animateContentSize()) {
        if (!file.exists) Hint("Файл ще не створено (внутрішнє сховище: filesDir/energy).")
        else Text("${file.records.size} записів · ${formatBytes(file.sizeBytes)}", style = MaterialTheme.typography.bodyMedium)
        Text(file.path, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
        file.ioError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (file.errors.isNotEmpty()) {
            Text("Помилки читання: ${file.errors.size} (некоректні записи пропущено)", color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("parse_errors"))
            file.errors.take(4).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onCorrupt) { Text("Тест: пошкодити файл") }
            TextButton(onClear) { Text("Видалити файл") }
        }
    }
}

@Composable
fun RecordRow(r: EnergyRecord, onDelete: (() -> Unit)? = null) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${r.stationName} · ${DateFormats.human(r.timestamp)}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${r.status.label} · ${r.powerKw.f(0)} кВт · ${r.energyKwh.f(0)} кВт·год · SoC ${r.socPercent}%" +
                        (r.temperatureC?.let { " · ${it.f(1)} °C" } ?: "") + (if (r.note.isNotEmpty()) " · ${r.note}" else ""),
                    style = MaterialTheme.typography.bodySmall, color = powerColor(r.powerKw)
                )
            }
            onDelete?.let { TextButton(it) { Text("✕") } }
        }
    }
}

@Composable
fun RawFileDialog(text: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, confirmButton = { TextButton(onDismiss) { Text("Закрити") } },
        title = { Text("Вміст файлу") },
        text = {
            Text(
                text.ifEmpty { "(файл порожній або не існує)" },
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                fontFamily = FontFamily.Monospace, fontSize = 11.sp
            )
        }
    )
}

// ------------------------------ Просунутий рівень: аналітика ------------------------------

@Composable
private fun AdvancedAnalyticsScreen(vm: FilesViewModel, an: AnalyticsState, q: RecordQuery, source: FileFormat, file: LoadResult) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Storage Access Framework: користувач сам обирає, куди зберегти / звідки відкрити файл — дозволи не потрібні
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(source.mime)) { uri ->
        if (uri != null) scope.launch {
            val text = vm.exportText(source)
            withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            }
            if (text != null) vm.import(source, text)
        }
    }
    AdvancedAnalyticsContent(
        an, q, source, file,
        AnalyticsActions(
            onSource = vm::setSource, onPeriod = vm::setPeriod, onType = vm::toggleType, onStatus = vm::toggleStatus,
            onSort = vm::setSort, onDemo = { vm.generateDemo(source) },
            onExport = { exporter.launch(source.fileName) },
            onImport = { importer.launch(arrayOf(source.mime, "text/*", "application/json", "*/*")) }
        )
    )
}

data class AnalyticsActions(
    val onSource: (FileFormat) -> Unit,
    val onPeriod: (Period) -> Unit,
    val onType: (String) -> Unit,
    val onStatus: (StationStatus) -> Unit,
    val onSort: (SortField) -> Unit,
    val onDemo: () -> Unit,
    val onExport: () -> Unit,
    val onImport: () -> Unit
)

@Composable
fun AdvancedAnalyticsContent(an: AnalyticsState, q: RecordQuery, source: FileFormat, file: LoadResult, a: AnalyticsActions) {
    LazyColumn(
        Modifier.fillMaxSize().testTag("analytics"), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            P6Card("Джерело та фільтри") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FileFormat.entries.forEach { f -> FilterChip(source == f, { a.onSource(f) }, { Text(f.label) }, Modifier.testTag("src_${f.name}")) }
                    Box(Modifier.weight(1f))
                    TextButton(a.onImport) { Text("Імпорт") }
                    TextButton(a.onExport) { Text("Експорт") }
                }
                Text("Період", style = MaterialTheme.typography.labelMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Period.entries.forEach { p -> FilterChip(q.period == p, { a.onPeriod(p) }, { Text(p.label) }, Modifier.testTag("period_${p.name}")) }
                }
                Text("Тип станції", style = MaterialTheme.typography.labelMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StationCatalog.types.forEach { t -> FilterChip(t in q.types, { a.onType(t) }, { Text(t) }) }
                }
                Text("Статус", style = MaterialTheme.typography.labelMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StationStatus.entries.forEach { s -> FilterChip(s in q.statuses, { a.onStatus(s) }, { Text(s.label) }) }
                }
                Text("Сортування (повторний дотик — змінити напрямок)", style = MaterialTheme.typography.labelMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SortField.entries.forEach { s ->
                        FilterChip(q.sort == s, { a.onSort(s) }, { Text(s.label + if (q.sort == s) (if (q.ascending) " ↑" else " ↓") else "") },
                            Modifier.testTag("sort_${s.name}"))
                    }
                }
            }
        }
        if (file.records.isEmpty()) item {
            P6Card("Немає даних у файлі ${source.fileName}") {
                Hint("Згенеруйте демо-дані або додайте записи на вкладках «Базовий» / «Середній».")
                Button(a.onDemo, Modifier.testTag("demo_adv")) { Text("Згенерувати демо-дані (30 днів)") }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("записів у вибірці", "${an.filtered.size} / ${an.totalRecords}", Modifier.weight(1f))
                MetricTile("заряджено", "${(an.chargedKwh / 1000).f(1)} МВт·год", Modifier.weight(1f), Color(0xFF2E7D32))
                MetricTile("віддано", "${(an.dischargedKwh / 1000).f(1)} МВт·год", Modifier.weight(1f), Color(0xFFE65100))
            }
        }
        item {
            P6Card("Енергообмін по днях, МВт·год") {
                DailyEnergyChart(an.days, Modifier.fillMaxWidth().height(180.dp).testTag("daily_chart"))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("■ заряд", color = Color(0xFF2E7D32), style = MaterialTheme.typography.labelSmall)
                    Text("■ розряд", color = Color(0xFFE65100), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        item {
            P6Card("Підсумки по станціях") {
                if (an.stations.isEmpty()) Hint("Немає записів за обраними фільтрами.")
                an.stations.forEach { s ->
                    Column(Modifier.padding(vertical = 2.dp)) {
                        Text("${s.name} (${s.type})", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${s.records} зап. · +${(s.chargedKwh / 1000).f(1)} / −${(s.dischargedKwh / 1000).f(1)} МВт·год · " +
                                "сер. SoC ${s.avgSoc.f(0)}% · пік ${(s.peakPowerKw / 1000).f(2)} МВт" +
                                (s.roundTripPercent?.let { " · ККД циклу ${it.f(0)}%" } ?: ""),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
        item { Text("Записи (${q.sort.label}${if (q.ascending) " ↑" else " ↓"})", style = MaterialTheme.typography.titleSmall) }
        items(an.filtered.take(150), key = { "${it.stationId}_${it.id}" }) { RecordRow(it) }
        if (an.filtered.size > 150) item { Hint("Показано 150 з ${an.filtered.size} записів.") }
    }
}

/**
 * Стовпчикова діаграма на Canvas: для кожної доби — заряд (вгору) і
 * розряд (вниз) від нульової лінії. Висота стовпчиків анімується при зміні фільтра.
 */
@Composable
fun DailyEnergyChart(days: List<DayBucket>, modifier: Modifier = Modifier) {
    val maxV = (days.maxOfOrNull { maxOf(it.chargedKwh, it.dischargedKwh) } ?: 1.0).coerceAtLeast(1.0).toFloat()
    val grow by animateFloatAsState(if (days.isEmpty()) 0f else 1f, label = "grow")
    val axis = MaterialTheme.colorScheme.outline
    Canvas(modifier) {
        val mid = size.height / 2
        drawLine(axis, Offset(0f, mid), Offset(size.width, mid), 2f)
        if (days.isEmpty()) return@Canvas
        val slot = size.width / days.size
        val bw = (slot * 0.7f).coerceAtMost(28f)
        days.forEachIndexed { i, d ->
            val x = i * slot + (slot - bw) / 2
            val hc = (d.chargedKwh.toFloat() / maxV) * (mid - 4) * grow
            val hd = (d.dischargedKwh.toFloat() / maxV) * (mid - 4) * grow
            drawRect(Color(0xFF2E7D32), Offset(x, mid - hc), Size(bw, hc))
            drawRect(Color(0xFFE65100), Offset(x, mid), Size(bw, hd))
        }
    }
}
