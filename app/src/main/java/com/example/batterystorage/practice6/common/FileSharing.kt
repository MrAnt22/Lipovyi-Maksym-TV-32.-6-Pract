package com.example.batterystorage.practice6.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

/**
 * Передача внутрішніх файлів іншим застосункам через FileProvider:
 * замість шляху file:// (заборонено з Android 7) видається тимчасовий
 * content://-URI з правом лише на читання (FLAG_GRANT_READ_URI_PERMISSION).
 * Дозволені каталоги описано в res/xml/p6_file_paths.xml.
 */
object FileSharing {
    fun authority(context: Context) = context.packageName + ".p6files"

    fun uriFor(context: Context, file: File): Uri = FileProvider.getUriForFile(context, authority(context), file)

    fun openExternally(context: Context, file: File, mime: String) {
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uriFor(context, file), mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try { context.startActivity(intent) } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "Немає застосунку для відкриття $mime", Toast.LENGTH_SHORT).show()
        }
    }

    fun share(context: Context, file: File, mime: String, title: String) {
        val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uriFor(context, file))
            .putExtra(Intent.EXTRA_SUBJECT, title).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Назва та розмір файлу за content://-URI (OpenableColumns). */
    fun queryNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment ?: "file"
        var size = -1L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) ?: name }
                    c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let { size = c.getLong(it) }
                }
            }
        }
        return name to size
    }
}
