package app.garage_manager.ui.papers

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.garage_manager.R
import app.garage_manager.core.share.ShareFileName
import app.garage_manager.ui.components.RowDelete
import app.garage_manager.ui.components.RowMenuButton
import app.garage_manager.ui.components.shareFile
import app.garage_manager.core.model.Document
import app.garage_manager.core.model.DocumentFileType
import app.garage_manager.data.files.DocumentStore
import app.garage_manager.ui.format.currentLocale
import app.garage_manager.ui.format.dateText
import app.garage_manager.ui.format.formatDecimal
import app.garage_manager.labels.label
import java.io.File
import java.io.IOException
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun documentFile(context: Context, fileName: String): File =
    File(File(context.filesDir, DocumentStore.DIR), fileName)

/** Opens a stored document in a viewer app, granting it read access to that one file. */
fun openDocument(context: Context, fileName: String, type: DocumentFileType) {
    val file = documentFile(context, fileName)
    if (!DocumentStore.isSafeName(fileName) || !file.isFile) {
        Toast.makeText(context, R.string.document_file_missing, Toast.LENGTH_SHORT).show()
        return
    }
    val uri = FileProvider.getUriForFile(context, DocumentStore.authority(context), file)
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type.mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, R.string.document_no_viewer, Toast.LENGTH_SHORT).show()
    }
}

/**
 * Shares a stored document's file with another app. The file goes out under the document's name (a copy in the cache's
 * share folder, emptied first), not under its internal random name. [position] numbers the document's later files.
 */
suspend fun shareDocument(context: Context, fileName: String, type: DocumentFileType, documentName: String?, position: Int) {
    val source = documentFile(context, fileName)
    if (!DocumentStore.isSafeName(fileName) || !source.isFile) {
        Toast.makeText(context, R.string.document_file_missing, Toast.LENGTH_SHORT).show()
        return
    }
    val copy = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
            File(dir, ShareFileName.of(documentName, type.extension, position)).also { source.copyTo(it, overwrite = true) }
        } catch (e: IOException) {
            null
        }
    }
    if (copy == null) {
        Toast.makeText(context, R.string.document_file_missing, Toast.LENGTH_SHORT).show()
        return
    }
    shareFile(context, FileProvider.getUriForFile(context, DocumentStore.authority(context), copy), type.mimeType, documentName)
}

/** Decodes an image file scaled down to about [sizePx] on its shorter side, or null when it cannot be read. */
suspend fun decodeThumbnail(file: File, sizePx: Int): Bitmap? = withContext(Dispatchers.IO) {
    if (!file.isFile) return@withContext null
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // ImageDecoder reads HEIC and applies the EXIF rotation of camera photos.
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                val shorter = minOf(info.size.width, info.size.height).coerceAtLeast(1)
                val scale = (sizePx.toFloat() / shorter).coerceAtMost(1f)
                decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            var sample = 1
            while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= sizePx) sample *= 2
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    } catch (e: Exception) {
        null
    }
}

/** A stored image, cropped to fill [size]; a PDF (or an unreadable image) shows its type instead. */
@Composable
fun DocumentThumbnail(fileName: String, type: DocumentFileType, size: Dp, modifier: Modifier = Modifier, description: String? = null) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val bitmap by produceState<ImageBitmap?>(null, fileName, px) {
        value = if (type.isImage) decodeThumbnail(documentFile(context, fileName), px)?.asImageBitmap() else null
    }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier.size(size),
    ) {
        val image = bitmap
        if (image != null) {
            Image(image, contentDescription = description, contentScale = ContentScale.Crop, modifier = Modifier.clip(MaterialTheme.shapes.small))
        } else {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    type.extension.uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** "820 KB" / "3.4 MB". */
@Composable
fun fileSizeText(bytes: Long): String {
    val locale = currentLocale()
    return if (bytes < 1024 * 1024) {
        stringResource(R.string.document_size_kb, formatDecimal(BigDecimal.valueOf((bytes + 1023) / 1024), locale, 0))
    } else {
        stringResource(R.string.document_size_mb, formatDecimal(BigDecimal.valueOf(bytes).divide(BigDecimal(1024 * 1024), 1, java.math.RoundingMode.HALF_UP), locale, 1))
    }
}

/** What a document row's 3-dot menu does besides Edit (which is the row's click). */
class DocumentMenu(val onShareFile: () -> Unit, val onDelete: () -> Unit)

/** One document: thumbnail, name, category and date details, and its expiry (word and icon, not colour alone). */
@Composable
fun DocumentRow(document: Document, today: LocalDate, onClick: () -> Unit, menu: DocumentMenu? = null, onEdit: () -> Unit = onClick) {
    val context = LocalContext.current
    // A disk check: off the main thread, and only when the file changes, not on every recomposition.
    val missing by produceState(initialValue = false, document.files) {
        value = withContext(Dispatchers.IO) { document.files.any { !documentFile(context, it.fileName).isFile } }
    }
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DocumentThumbnail(document.fileName, document.fileType, 48.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(document.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    listOfNotNull(
                        stringResource(document.category.label),
                        document.issueDate?.let { dateText(it) },
                        document.files.size.takeIf { it > 1 }?.let { pluralStringResource(R.plurals.document_file_count, it, it) },
                        document.tags.takeIf { it.isNotEmpty() }?.joinToString(", "),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                document.expiryDate?.let { expiry ->
                    val expired = expiry.isBefore(today)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (expired) Icon(Icons.Default.Warning, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.error)
                        Text(
                            stringResource(if (expired) R.string.document_expired else R.string.document_expires, dateText(expiry)),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (expired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (missing) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.error)
                        Text(stringResource(R.string.document_file_missing), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            if (menu != null) {
                RowMenuButton(
                    onEdit = onEdit,
                    shareSubject = "",
                    shareText = "",
                    delete = RowDelete(R.string.document_delete_title, R.string.document_delete_body, menu.onDelete),
                    onShareFile = menu.onShareFile,
                )
            }
        }
    }
}
