package com.example.batterystorage.practice6.media

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import com.example.batterystorage.practice6.files.MessageBanner
import com.example.batterystorage.practice6.files.StationCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/** Практичне заняття №23 — фото та документи енергетичних об’єктів. */
@Composable
fun MediaScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    val vm: MediaViewModel = viewModel(factory = viewModelFactory {
        initializer { MediaViewModel(MediaRepository(File(app.filesDir, "media"))) }
    })
    val all by vm.items.collectAsStateWithLifecycle()
    val filtered by vm.filtered.collectAsStateWithLifecycle()
    val stationItems by vm.stationItems.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val station by vm.station.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val viewer by vm.viewer.collectAsStateWithLifecycle()
    LaunchedEffect(message) { if (message != null) { delay(4000); vm.consumeMessage() } }

    // ---- Джерела файлів (Activity Result API) ----
    // Photo Picker: системний вибір фото, дозволи READ_MEDIA_* не потрібні.
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        vm.import(uris.map { sourceFromUri(app, it) })
    }
    // Storage Access Framework: документи PDF / DOCX з будь-якого сховища (пам’ять, Google Drive тощо).
    val pickDocs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.import(uris.map { sourceFromUri(app, it) })
    }
    // Камера: системний застосунок пише фото у наш файл через FileProvider-URI (дозвіл CAMERA не потрібен).
    val cameraFile = remember { File(app.cacheDir, "camera/shot.jpg") }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok && cameraFile.length() > 0) {
            val name = "Фото_${DateFormats.human(System.currentTimeMillis()).replace(' ', '_').replace(':', '-')}.jpg"
            vm.import(listOf(ImportSource(name, "image/jpeg", cameraFile.length()) { cameraFile.inputStream() }))
        }
    }
    val actions = MediaActions(
        onAddPhotos = { pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onAddDocs = { pickDocs.launch(arrayOf("application/pdf", "application/vnd.openxmlformats-officedocument.wordprocessingml.document")) },
        onCamera = {
            cameraFile.parentFile?.mkdirs()
            takePhoto.launch(FileSharing.uriFor(app, cameraFile))
        },
        onOpen = vm::open, onRename = vm::rename, onDelete = vm::delete,
        onKind = vm::toggleKind, onSort = vm::setSort, onStation = vm::setStation
    )
    val thumb: @Composable (MediaItem, Modifier) -> Unit = { item, m -> MediaThumb(item, vm.thumbOf(item), m) }

    P6Scaffold("№23 Фото й документи", onBack) { tab ->
        Column(Modifier.fillMaxSize()) {
            progress?.let {
                LinearProgressIndicator({ (it.done + 0.5f) / it.total }, Modifier.fillMaxWidth())
                Hint("Обробка файлів: ${it.done + 1} з ${it.total}…", Modifier.padding(horizontal = 16.dp))
            }
            MessageBanner(message)
            when (tab) {
                0 -> BasicGalleryContent(all.filter { it.kind == MediaKind.PHOTO }.sortedByDescending { it.addedAt }, station, actions, thumb)
                1 -> MediumMediaContent(filtered, filter, station, actions, thumb)
                else -> AdvancedMediaContent(stationItems, filter, station, actions, thumb)
            }
        }
    }
    viewer?.let { MediaViewer(it, vm.fileOf(it), onClose = { vm.open(null) }, onRename = vm::rename) }
}

private fun sourceFromUri(context: Context, uri: Uri): ImportSource {
    val (name, size) = FileSharing.queryNameAndSize(context, uri)
    val mime = context.contentResolver.getType(uri)
    return ImportSource(name, mime, size) {
        context.contentResolver.openInputStream(uri) ?: throw java.io.FileNotFoundException("Немає доступу до $uri")
    }
}

data class MediaActions(
    val onAddPhotos: () -> Unit,
    val onAddDocs: () -> Unit,
    val onCamera: () -> Unit,
    val onOpen: (MediaItem) -> Unit,
    val onRename: (String, String) -> Unit,
    val onDelete: (String) -> Unit,
    val onKind: (MediaKind) -> Unit,
    val onSort: (MediaSort) -> Unit,
    val onStation: (Int) -> Unit
)

private fun stationName(id: Int) = StationCatalog.byId(id)?.name ?: "Станція $id"

// ------------------------------ Базовий: галерея фото ------------------------------

@Composable
fun BasicGalleryContent(photos: List<MediaItem>, station: Int, a: MediaActions, thumb: @Composable (MediaItem, Modifier) -> Unit) {
    LazyVerticalGrid(
        GridCells.Adaptive(108.dp), Modifier.fillMaxSize().testTag("gallery"),
        contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            P6Card("Галерея фото об’єктів") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(a.onAddPhotos, Modifier.testTag("add_photos")) { Text("Додати фото") }
                    OutlinedButton(a.onCamera) { Text("Камера") }
                }
                val saved = photos.sumOf { it.originalBytes - it.sizeBytes }.coerceAtLeast(0)
                Hint("Фото стискаються до ${ImageProcessor.MAX_SIDE} px (JPEG ${ImageProcessor.QUALITY}%). " +
                    "Збережено місця: ${formatBytes(saved)}. Нові фото прив’язуються до: ${stationName(station)}.")
            }
        }
        if (photos.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Hint("Фото ще немає.", Modifier.padding(8.dp)) }
        items(photos, key = { it.id }) { p ->
            Column(Modifier.clickable { a.onOpen(p) }.testTag("photo_${p.title}")) {
                thumb(p, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)))
                Text(p.title, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${p.width}×${p.height} · ${formatBytes(p.sizeBytes)} (−${p.savedPercent}%)",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ------------------------------ Середній: документи, фільтр, сортування ------------------------------

@Composable
fun MediumMediaContent(items: List<MediaItem>, f: MediaFilter, station: Int, a: MediaActions, thumb: @Composable (MediaItem, Modifier) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().testTag("media_list"), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            P6Card("Медіафайли всіх об’єктів") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(a.onAddPhotos) { Text("Фото") }
                    Button(a.onAddDocs, Modifier.testTag("add_docs")) { Text("Документ PDF/DOCX") }
                }
                FilterRow(f, a)
                Hint("Нові файли прив’язуються до: ${stationName(station)} (змінюється на вкладці «Просунутий»).")
            }
        }
        if (items.isEmpty()) item { Hint("Немає файлів за обраними фільтрами.") }
        items(items, key = { it.id }) { MediaRow(it, a, thumb, showStation = true) }
    }
}

@Composable
private fun FilterRow(f: MediaFilter, a: MediaActions) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MediaKind.entries.forEach { k -> FilterChip(k in f.kinds, { a.onKind(k) }, { Text(k.label) }, Modifier.testTag("kind_${k.name}")) }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MediaSort.entries.forEach { s -> FilterChip(f.sort == s, { a.onSort(s) }, { Text(s.label) }, Modifier.testTag("sort_${s.name}")) }
    }
}

@Composable
fun MediaRow(item: MediaItem, a: MediaActions, thumb: @Composable (MediaItem, Modifier) -> Unit, showStation: Boolean, onRenameClick: (() -> Unit)? = null) {
    Card(
        Modifier.fillMaxWidth().clickable { a.onOpen(item) }.testTag("media_${item.title}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            thumb(item, Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)))
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(item.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val details = listOfNotNull(
                    item.kind.label, formatBytes(item.sizeBytes),
                    item.pages?.let { "$it стор." }, item.width?.let { "${it}×${item.height}" },
                    DateFormats.human(item.addedAt)
                ).joinToString(" · ")
                Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (showStation) Text(stationName(item.stationId), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            onRenameClick?.let { TextButton(it, Modifier.testTag("rename_${item.title}")) { Text("✎") } }
            TextButton({ a.onDelete(item.id) }) { Text("✕") }
        }
    }
}

// ------------------------------ Просунутий: файли обраного об’єкта ------------------------------

@Composable
fun AdvancedMediaContent(items: List<MediaItem>, f: MediaFilter, station: Int, a: MediaActions, thumb: @Composable (MediaItem, Modifier) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<MediaItem?>(null) }
    LazyColumn(Modifier.fillMaxSize().testTag("station_media"), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            P6Card("Об’єкт") {
                Box {
                    OutlinedButton({ menu = true }, Modifier.fillMaxWidth().testTag("media_station")) { Text(stationName(station)) }
                    DropdownMenu(menu, { menu = false }) {
                        StationCatalog.stations.forEach { s -> DropdownMenuItem({ Text(s.name) }, { a.onStation(s.id); menu = false }) }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(a.onCamera) { Text("Камера") }
                    OutlinedButton(a.onAddPhotos) { Text("Фото") }
                    OutlinedButton(a.onAddDocs) { Text("Документ") }
                }
                FilterRow(f, a)
                Hint("${items.size} файлів · ${formatBytes(items.sumOf { it.sizeBytes })} · ${ThumbnailCache.stats()}")
            }
        }
        if (items.isEmpty()) item { Hint("У цього об’єкта ще немає файлів. Сфотографуйте обладнання або додайте паспорт/акт у PDF.") }
        items(items, key = { it.id }) { MediaRow(it, a, thumb, showStation = false, onRenameClick = { renaming = it }) }
    }
    renaming?.let { item -> RenameDialog(item.title, onDismiss = { renaming = null }) { a.onRename(item.id, it); renaming = null } }
}

/** Діалог перейменування з перевіркою назви «на льоту». */
@Composable
fun RenameDialog(current: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    Dialog(onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), tonalElevation = 6.dp) { RenameForm(current, onDismiss, onConfirm) }
    }
}

/** Вміст діалогу окремо від вікна — його можна перевіряти UI-тестом без Dialog. */
@Composable
fun RenameForm(current: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    val error = MediaNames.validate(text)
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Нова назва файлу", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().testTag("rename_field"), singleLine = true, isError = error != null,
            supportingText = { Text(error ?: "${text.length}/${MediaNames.MAX}") })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onDismiss) { Text("Скасувати") }
            TextButton({ onConfirm(text) }, enabled = error == null, modifier = Modifier.testTag("rename_ok")) { Text("Зберегти") }
        }
    }
}

// ------------------------------ Мініатюри та перегляд ------------------------------

/** Мініатюра: спершу LruCache у пам’яті, далі дисковий файл thumbs/<id>.jpg; для DOCX — значок. */
@Composable
fun MediaThumb(item: MediaItem, thumbFile: File, modifier: Modifier) {
    val img by produceState(ThumbnailCache.peek(item.id), item.id) { if (value == null) value = ThumbnailCache.load(item.id, thumbFile) }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        val bmp = img
        if (bmp != null) Image(bmp, item.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else KindBadge(item.kind)
    }
}

@Composable
fun KindBadge(kind: MediaKind) {
    val color = when (kind) { MediaKind.PHOTO -> Color(0xFF00897B); MediaKind.PDF -> Color(0xFFC62828); MediaKind.DOCX -> Color(0xFF1565C0) }
    Surface(color = color, shape = RoundedCornerShape(6.dp)) {
        Text(kind.label, Modifier.padding(horizontal = 6.dp, vertical = 3.dp), color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

/** Повноекранний перегляд: фото з масштабуванням, PDF — PdfRenderer, DOCX — текст документа. */
@Composable
fun MediaViewer(item: MediaItem, file: File, onClose: () -> Unit, onRename: (String, String) -> Unit) {
    val context = LocalContext.current
    var renaming by remember { mutableStateOf(false) }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${stationName(item.stationId)} · ${item.kind.label} · ${formatBytes(item.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClose) { Text("Закрити") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ renaming = true }) { Text("Перейменувати") }
                    OutlinedButton({ FileSharing.openExternally(context, file, item.mime) }) { Text("Відкрити в…") }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (item.kind) {
                        MediaKind.PHOTO -> ZoomablePhoto(file)
                        MediaKind.PDF -> PdfPreview(file, Modifier.fillMaxSize().verticalScroll(rememberScrollState()))
                        MediaKind.DOCX -> DocxPreview(file)
                    }
                }
            }
        }
    }
    if (renaming) RenameDialog(item.title, { renaming = false }) { onRename(item.id, it); renaming = false }
}

@Composable
private fun ZoomablePhoto(file: File) {
    val img by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { android.graphics.BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val state = rememberTransformableState { z, pan, _ ->
        scale = (scale * z).coerceIn(1f, 6f)
        offset = if (scale == 1f) androidx.compose.ui.geometry.Offset.Zero else offset + pan
    }
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        img?.let {
            Image(it, null, Modifier.fillMaxSize().transformable(state)
                .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
                contentScale = ContentScale.Fit)
        } ?: CircularProgressIndicator()
    }
}

@Composable
private fun DocxPreview(file: File) {
    val text by produceState<String?>(null, file) {
        value = withContext(Dispatchers.IO) { runCatching { file.inputStream().use { DocxText.extract(it) } }.getOrNull() ?: "Не вдалося прочитати документ" }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Hint("Попередній перегляд тексту DOCX (без форматування). Для повного вигляду — «Відкрити в…».")
        Text(text ?: "Завантаження…", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
    }
}
