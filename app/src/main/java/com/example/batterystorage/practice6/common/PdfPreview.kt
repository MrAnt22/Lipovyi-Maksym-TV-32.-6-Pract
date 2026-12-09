package com.example.batterystorage.practice6.common

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Відрендерена сторінка PDF і загальна кількість сторінок. */
private class RenderedPage(val image: ImageBitmap?, val count: Int, val error: String? = null)

/**
 * Перегляд PDF усередині застосунку через вбудований PdfRenderer:
 * сторінка рендериться в Bitmap на Dispatchers.IO, гортання кнопками,
 * масштабування жестом «щипок» (transformable). Використовується і для
 * документів об’єктів (№23), і для згенерованих звітів (№24).
 */
@Composable
fun PdfPreview(file: File, modifier: Modifier = Modifier, widthPx: Int = 1080) {
    var page by remember(file) { mutableIntStateOf(0) }
    var scale by remember(file) { mutableFloatStateOf(1f) }
    var offset by remember(file) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val rendered by produceState<RenderedPage?>(null, file, page, file.lastModified()) {
        value = withContext(Dispatchers.IO) { renderPage(file, page, widthPx) }
    }
    val zoom = rememberTransformableState { z, pan, _ ->
        scale = (scale * z).coerceIn(1f, 5f)
        offset = if (scale == 1f) androidx.compose.ui.geometry.Offset.Zero else offset + pan
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val r = rendered
        Box(Modifier.fillMaxWidth().background(Color(0xFFE0E0E0)).padding(6.dp), contentAlignment = Alignment.Center) {
            when {
                r == null -> CircularProgressIndicator()
                r.error != null -> Text(r.error, color = MaterialTheme.colorScheme.error)
                r.image != null -> Image(
                    r.image, "Сторінка ${page + 1}",
                    Modifier.fillMaxWidth().transformable(zoom).testTag("pdf_page")
                        .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
                    contentScale = ContentScale.FillWidth
                )
            }
        }
        if (r != null && r.count > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton({ page--; scale = 1f; offset = androidx.compose.ui.geometry.Offset.Zero }, enabled = page > 0) { Text("‹") }
            Text("Сторінка ${page + 1} з ${r.count}")
            OutlinedButton({ page++; scale = 1f; offset = androidx.compose.ui.geometry.Offset.Zero }, enabled = page < r.count - 1) { Text("›") }
        }
    }
}

private fun renderPage(file: File, index: Int, widthPx: Int): RenderedPage = try {
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
        PdfRenderer(pfd).use { renderer ->
            val i = index.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
            if (renderer.pageCount == 0) RenderedPage(null, 0, "Документ не містить сторінок")
            else renderer.openPage(i).use { p ->
                val k = widthPx.toFloat() / p.width
                val bmp = Bitmap.createBitmap(widthPx, (p.height * k).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                bmp.eraseColor(android.graphics.Color.WHITE)
                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                RenderedPage(bmp.asImageBitmap(), renderer.pageCount)
            }
        }
    }
} catch (e: Exception) {
    RenderedPage(null, 0, "Не вдалося відкрити PDF: ${e.message}")
}
