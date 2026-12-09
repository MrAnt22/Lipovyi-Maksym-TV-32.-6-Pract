package com.example.batterystorage.practice6.release

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.batterystorage.practice6.common.Hint
import com.example.batterystorage.practice6.common.P6Card
import com.example.batterystorage.practice6.common.P6Scaffold
import com.example.batterystorage.practice6.common.formatBytes
import kotlinx.coroutines.launch

/** Практичне заняття №27 — підготовка до релізу: відомості про збірку, оптимізація, самоперевірка. */
@Composable
fun ReleaseScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val info = remember { BuildInfo.read(context) }
    var results by remember { mutableStateOf<List<CheckResult>?>(null) }
    var running by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    P6Scaffold("№27 Збірка та реліз", onBack) { tab ->
        when (tab) {
            0 -> BuildSigningContent(info)
            1 -> OptimizationContent(info)
            else -> ReleaseCheckContent(results, running) {
                running = true
                scope.launch { results = SelfCheck.runAll(context); running = false }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, mono: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, Modifier.width(130.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
            fontFamily = if (mono) FontFamily.Monospace else null, fontSize = if (mono) 10.sp else MaterialTheme.typography.bodySmall.fontSize)
    }
}

@Composable
fun BuildSigningContent(i: BuildInfo) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        P6Card("Ця збірка") {
            InfoRow("Пакет", i.applicationId)
            InfoRow("Версія", "${i.versionName} (versionCode ${i.versionCode})")
            InfoRow("Тип / flavor", "${i.buildType} / ${i.flavor}")
            InfoRow("Налагодження", if (i.debuggable) "так (debuggable)" else "ні — release")
            InfoRow("min / target SDK", "${i.minSdk} / ${i.targetSdk}")
            InfoRow("Розмір APK", formatBytes(i.apkBytes))
            InfoRow("Встановлено з", i.installer ?: "adb / файл APK")
        }
        P6Card("Підпис (сертифікат SHA-256)") {
            Text(i.signerSha256 ?: "—", fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.testTag("sha256"))
            Hint(
                "Debug-збірки підписуються автоматичним debug-ключем. Release підписується ключем з keystore/batterystorage-release.jks " +
                    "(параметри — у keystore.properties). Відбиток має збігатися з виводом «keytool -list -v»."
            )
        }
        P6Card("Команди збірки") {
            Text(
                "./gradlew assembleDemoRelease   # APK для тестових пристроїв\n" +
                    "./gradlew bundleProdRelease    # AAB для Google Play\n" +
                    "adb install -r app/build/outputs/apk/demo/release/app-demo-release.apk",
                fontFamily = FontFamily.Monospace, fontSize = 10.sp
            )
        }
    }
}

@Composable
fun OptimizationContent(i: BuildInfo) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        P6Card("R8: зменшення та обфускація") {
            InfoRow("Мініфікація", if (i.minified) "увімкнена (R8 + shrinkResources)" else "вимкнена (debug)")
            InfoRow("Ім’я класу в рантаймі", i.runtimeClassName, mono = true)
            Text(
                if (i.obfuscated) "✔ Ім’я класу змінене — код обфускований" else "Ім’я класу оригінальне (debug-збірка без R8)",
                color = if (i.obfuscated) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("obfuscation")
            )
            Hint("R8 видаляє невикористаний код і ресурси, скорочує імена класів і методів. Моделі для Gson захищені анотаціями @Keep/@SerializedName та proguard-rules.pro.")
        }
        P6Card("Build flavors") {
            InfoRow("demo", "applicationId …batterystorage.demo, меню практичних робіт, назва «BatteryStorage Demo»")
            InfoRow("prod", "applicationId …batterystorage, лише продукт (без екранів для розробника)")
            InfoRow("Поточний", i.flavor)
            Hint("Обидва варіанти можна встановити на один пристрій одночасно — у них різні applicationId.")
        }
    }
}

@Composable
fun ReleaseCheckContent(results: List<CheckResult>?, running: Boolean, onRun: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        P6Card("Перевірка ключових функцій на пристрої") {
            Hint("Запускає CSV/JSON, індекс медіа, генерацію PDF, FileProvider, DataStore, моніторинг і сенсори. Запустіть у release-збірці після R8.")
            Button(onRun, Modifier.fillMaxWidth().testTag("run_checks"), enabled = !running) { Text(if (running) "Перевірка…" else "Запустити перевірку") }
            if (running) LinearProgressIndicator(Modifier.fillMaxWidth())
            results?.let { list ->
                val passed = list.count { it.ok }
                Text("Пройдено $passed з ${list.size}", fontWeight = FontWeight.Bold,
                    color = if (passed == list.size) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error, modifier = Modifier.testTag("checks_summary"))
                list.forEach { r ->
                    Text("${if (r.ok) "✔" else "✘"} ${r.name} — ${r.details} (${r.millis} мс)", style = MaterialTheme.typography.bodySmall,
                        color = if (r.ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
                }
            }
        }
        P6Card("Готовність до Google Play") {
            listOf(
                "Підписаний AAB (bundleProdRelease)", "versionCode збільшено (6), versionName 1.6.0",
                "targetSdk відповідає вимогам Play", "Іконка 512×512 і feature graphic 1024×500 (release/store/)",
                "Короткий і повний опис українською (release/store/uk-UA/)", "Скріншоти телефону (release/store/screenshots/)",
                "Політика конфіденційності: дані лише локально, без передачі третім особам", "Анкета Data safety та вікова категорія — у Play Console"
            ).forEach { Text("☐ $it", style = MaterialTheme.typography.bodySmall) }
        }
    }
}
