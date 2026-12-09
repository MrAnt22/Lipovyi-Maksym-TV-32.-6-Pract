package com.example.batterystorage.practice6.pdf

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.batterystorage.practice6.common.FileSharing
import com.example.batterystorage.practice6.common.Hint
import com.example.batterystorage.practice6.common.P6Card
import com.example.batterystorage.practice6.common.P6Scaffold
import com.example.batterystorage.practice6.common.PdfPreview
import com.example.batterystorage.practice6.common.formatBytes
import com.example.batterystorage.practice6.files.DateFormats
import com.example.batterystorage.practice6.files.EnergyFileStore
import com.example.batterystorage.practice6.files.Period
import com.example.batterystorage.practice6.files.StationCatalog
import java.io.File

/** Практичне заняття №24 — генерація PDF-звітів про стан мережі накопичувачів. */
@Composable
fun PdfScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext
    val vm: PdfViewModel = viewModel(factory = viewModelFactory {
        initializer { PdfViewModel(EnergyFileStore(File(app.filesDir, "energy")), File(app.filesDir, "reports")) }
    })
    val state by vm.state.collectAsStateWithLifecycle()
    val request by vm.request.collectAsStateWithLifecycle()
    val latest by vm.latest.collectAsStateWithLifecycle()
    val reports by vm.reports.collectAsStateWithLifecycle()
    val share: (File) -> Unit = { FileSharing.share(app, it, "application/pdf", "PDF-звіт Battery Storage") }
    val open: (File) -> Unit = { FileSharing.openExternally(app, it, "application/pdf") }

    P6Scaffold("№24 PDF-звіти", onBack) { tab ->
        val level = ReportLevel.entries[tab]
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (level) {
                ReportLevel.BASIC -> LevelIntro(
                    "Базовий звіт", "Одна–дві сторінки: текстовий опис системи, таблиця об’єктів і таблиця енергообміну за тиждень. " +
                        "Документ зберігається у внутрішньому сховищі (filesDir/reports)."
                )
                ReportLevel.MEDIUM -> LevelIntro(
                    "Звіт з графіками", "Додає плитки ключових показників, стилізовані таблиці з динамічних даних, стовпчикову, лінійну, " +
                        "кільцеву діаграми та діаграму по станціях."
                )
                ReportLevel.ADVANCED -> ReportForm(request, vm::update)
            }
            GenerationCard(state, level, onGenerate = { vm.generate(level) }, onCancel = vm::cancel)
            latest[level]?.let { rep ->
                P6Card("Результат: ${rep.file.name}") {
                    Text("${rep.pages} стор. · ${formatBytes(rep.file.length())} · згенеровано за ${rep.millis} мс", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ open(rep.file) }) { Text("Відкрити в…") }
                        OutlinedButton({ share(rep.file) }) { Text("Поділитися") }
                    }
                    PdfPreview(rep.file, Modifier.fillMaxWidth())
                }
            }
            if (level == ReportLevel.ADVANCED) SavedReportsCard(reports, open, share, vm::delete)
        }
    }
}

@Composable
private fun LevelIntro(title: String, text: String) = P6Card(title) { Hint(text) }

@Composable
fun GenerationCard(state: GenState, level: ReportLevel, onGenerate: () -> Unit, onCancel: () -> Unit) {
    P6Card("") {
        val running = state as? GenState.Running
        if (running != null && running.level == level) {
            Text("Генерація: ${running.stage}", style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator({ running.progress }, Modifier.fillMaxWidth().testTag("pdf_progress"))
            TextButton(onCancel) { Text("Скасувати") }
        } else {
            Button(onGenerate, Modifier.fillMaxWidth().testTag("generate_${level.name}"), enabled = running == null) { Text("Створити PDF") }
        }
        (state as? GenState.Failed)?.let { Text(it.message, color = MaterialTheme.colorScheme.error) }
    }
}

/** Форма просунутого рівня: користувач задає параметри та склад звіту. */
@Composable
fun ReportForm(r: ReportRequest, update: ((ReportRequest) -> ReportRequest) -> Unit) {
    P6Card("Параметри звіту") {
        OutlinedTextField(r.title, { v -> update { it.copy(title = v) } }, Modifier.fillMaxWidth().testTag("r_title"),
            label = { Text("Назва звіту") }, isError = r.title.isBlank(), singleLine = true)
        OutlinedTextField(r.author, { v -> update { it.copy(author = v) } }, Modifier.fillMaxWidth().testTag("r_author"),
            label = { Text("Підготував (ПІБ, посада)") }, singleLine = true)
        OutlinedTextField(r.organization, { v -> update { it.copy(organization = v) } }, Modifier.fillMaxWidth(),
            label = { Text("Організація") }, singleLine = true)
        OutlinedTextField(r.comment, { v -> update { it.copy(comment = v.take(500)) } }, Modifier.fillMaxWidth().testTag("r_comment"),
            label = { Text("Коментар до звіту") }, minLines = 2)
        Text("Період", style = MaterialTheme.typography.labelMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Period.entries.forEach { p -> FilterChip(r.period == p, { update { it.copy(period = p) } }, { Text(p.label) }) }
        }
        Text("Джерело даних", style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DataSource.entries.forEach { s -> FilterChip(r.source == s, { update { it.copy(source = s) } }, { Text(s.label) }) }
        }
        Text("Об’єкти (не обрано — усі)", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StationCatalog.stations.forEach { s ->
                FilterChip(s.id in r.stationIds, {
                    update { it.copy(stationIds = if (s.id in it.stationIds) it.stationIds - s.id else it.stationIds + s.id) }
                }, { Text(s.name) })
            }
        }
        Text("Розділи", style = MaterialTheme.typography.labelMedium)
        ReportSection.entries.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(s in r.sections, { on -> update { it.copy(sections = if (on) it.sections + s else it.sections - s) } },
                    Modifier.testTag("sec_${s.name}"))
                Text(s.title)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(r.titlePage, { v -> update { it.copy(titlePage = v) } })
            Text("Титульна сторінка")
        }
        if (r.sections.isEmpty()) Text("Оберіть хоча б один розділ", color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun SavedReportsCard(list: List<SavedReport>, open: (File) -> Unit, share: (File) -> Unit, delete: (SavedReport) -> Unit) {
    P6Card("Збережені звіти (${list.size})") {
        if (list.isEmpty()) Hint("Ще немає файлів.")
        list.take(12).forEach { r ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.file.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                    Text("${formatBytes(r.sizeBytes)} · ${DateFormats.human(r.modified)}", style = MaterialTheme.typography.labelSmall)
                }
                TextButton({ open(r.file) }) { Text("Відкрити") }
                TextButton({ share(r.file) }) { Text("↗") }
                TextButton({ delete(r) }) { Text("✕") }
            }
        }
    }
}
