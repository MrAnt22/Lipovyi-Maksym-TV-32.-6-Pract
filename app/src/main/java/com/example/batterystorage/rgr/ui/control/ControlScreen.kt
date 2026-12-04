package com.example.batterystorage.rgr.ui.control

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.batterystorage.rgr.data.repository.ControlCommand
import com.example.batterystorage.rgr.domain.ControlSettings
import com.example.batterystorage.rgr.domain.OperatingMode
import com.example.batterystorage.rgr.domain.SettingsValidator
import com.example.batterystorage.rgr.domain.StorageUnit
import com.example.batterystorage.rgr.ui.components.EssColors
import com.example.batterystorage.rgr.ui.components.EssSection
import com.example.batterystorage.rgr.ui.components.fmt
import com.example.batterystorage.rgr.ui.components.timeLabel

@Composable
fun ControlScreen(viewModel: ControlViewModel) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val applied by viewModel.applied.collectAsStateWithLifecycle()
    val commands by viewModel.commands.collectAsStateWithLifecycle()
    val units by viewModel.units.collectAsStateWithLifecycle()
    ControlContent(
        form, applied, commands, units,
        ControlActions(
            onMode = viewModel::selectMode, onManual = viewModel::setManualPower,
            onThreshold = viewModel::setPeakThreshold, onSocMin = viewModel::setSocMin, onSocMax = viewModel::setSocMax,
            onApply = viewModel::apply, onReset = viewModel::reset, onUnitEnabled = viewModel::setUnitEnabled
        )
    )
}

data class ControlActions(
    val onMode: (OperatingMode) -> Unit = {},
    val onManual: (String) -> Unit = {},
    val onThreshold: (String) -> Unit = {},
    val onSocMin: (String) -> Unit = {},
    val onSocMax: (String) -> Unit = {},
    val onApply: () -> Unit = {},
    val onReset: () -> Unit = {},
    val onUnitEnabled: (Int, Boolean) -> Unit = { _, _ -> }
)

@Composable
fun ControlContent(
    form: ControlForm,
    applied: ControlSettings,
    commands: List<ControlCommand>,
    units: List<StorageUnit>,
    actions: ControlActions = ControlActions()
) {
    LazyColumn(
        Modifier.fillMaxSize().testTag("control"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            EssSection("Режим роботи") {
                OperatingMode.entries.forEach { m ->
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(form.mode == m, onClick = { actions.onMode(m) }, role = Role.RadioButton)
                            .testTag("mode_${m.name}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = form.mode == m, onClick = null)
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text(m.title, fontWeight = if (m == applied.mode) FontWeight.Bold else FontWeight.Normal)
                            Text(m.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item {
            EssSection("Параметри") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("Ручна потужність, кВт", form.manualPower, form.errors[SettingsValidator.FIELD_MANUAL], actions.onManual, Modifier.weight(1f), "field_manual")
                    NumberField("Поріг піку, кВт", form.peakThreshold, form.errors[SettingsValidator.FIELD_THRESHOLD], actions.onThreshold, Modifier.weight(1f), "field_threshold")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("SoC мін, %", form.socMin, form.errors[SettingsValidator.FIELD_SOC_MIN], actions.onSocMin, Modifier.weight(1f), "field_socmin")
                    NumberField("SoC макс, %", form.socMax, form.errors[SettingsValidator.FIELD_SOC_MAX], actions.onSocMax, Modifier.weight(1f), "field_socmax")
                }
                form.errors["general"]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = actions.onApply, enabled = form.dirty, modifier = Modifier.weight(1f).testTag("apply")) { Text("Застосувати") }
                    OutlinedButton(onClick = actions.onReset, modifier = Modifier.weight(1f)) { Text("Скасувати") }
                }
                form.message?.let { Text(it, color = EssColors.Ok, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("message")) }
                Text(
                    "Чинні: ${applied.mode.title}, ${applied.manualPowerKw.fmt(0)} кВт, поріг ${applied.peakThresholdKw.fmt(0)} кВт, " +
                        "SoC ${applied.socMin.fmt(0)}–${applied.socMax.fmt(0)} %",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            EssSection("Стійки в роботі") {
                units.forEach { u ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(u.name, fontWeight = FontWeight.Medium)
                            Text("${u.chemistry}, ${u.nominalCapacityKwh.fmt(0)} кВт·год, до ${u.maxPowerKw.fmt(0)} кВт",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = u.enabled, onCheckedChange = { actions.onUnitEnabled(u.id, it) })
                    }
                }
            }
        }
        item { Text("Журнал команд", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
        if (commands.isEmpty()) item { Text("Команд ще не було", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(commands, key = { it.id }) { c ->
            Column(Modifier.padding(vertical = 2.dp)) {
                Text("${c.timestamp.timeLabel("dd.MM HH:mm")} · ${c.mode.title}", fontWeight = FontWeight.Medium)
                Text("P = ${c.manualPowerKw.fmt(0)} кВт, поріг ${c.peakThresholdKw.fmt(0)} кВт, SoC ${c.socMin.fmt(0)}–${c.socMax.fmt(0)} %",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, error: String?, onChange: (String) -> Unit, modifier: Modifier, tag: String) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label, maxLines = 1) },
        isError = error != null, supportingText = error?.let { { Text(it) } },
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.testTag(tag)
    )
}
