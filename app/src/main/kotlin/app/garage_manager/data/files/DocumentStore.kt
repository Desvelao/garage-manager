package app.garage_manager.data.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import app.garage_manager.core.common.IdGenerator
import app.garage_manager.core.model.DocumentFileType
import app.garage_manager.core.model.StoredFile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The document files, in app storage under files/documents/. A file is named "<random id>.<extension>": names from
 * outside (a picked file's name, a backup's entries) are never used as paths. The type is taken from the file's
 * first bytes, not from its declared MIME type, so a renamed file of another kind is refused.
 */
@Singleton
class DocumentStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ids: IdGenerator,
) {
    /** Outlives any screen: file clean-up that must finish even when the caller is gone. */
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    sealed interface ImportResult {
        data class Stored(val file: StoredFile) : ImportResult
        data object Unsupported : ImportResult
        data object TooLarge : ImportResult
        data object Failed : ImportResult
    }

    val directory: File get() = File(context.filesDir, DIR).apply { mkdirs() }

    private val cameraDirectory: File get() = File(context.cacheDir, CAMERA_DIR).apply { mkdirs() }

    fun file(fileName: String): File = File(directory, requireSafeName(fileName))

    fun exists(fileName: String): Boolean = isSafeName(fileName) && file(fileName).isFile

    /** A content:// URI other apps can open (with the read permission granted on the intent). */
    fun shareUri(fileName: String): Uri = FileProvider.getUriForFile(context, authority(context), file(fileName))

    /** Copies a picked file into storage. */
    suspend fun import(uri: Uri): ImportResult = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use { store(it) } ?: ImportResult.Failed
        } catch (e: IOException) {
            ImportResult.Failed
        } catch (e: SecurityException) {
            ImportResult.Failed
        }
    }

    /** The picked file's name without its extension, to suggest a document name; never used as a path. */
    suspend fun displayName(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.substringBeforeLast('.')?.take(120)?.ifBlank { null } else null
            }
        } catch (e: Exception) {
            null
        }
    }

    /** A new, empty file for the camera to write to, and the URI to hand to it. */
    fun newCameraTarget(): Pair<File, Uri> {
        val file = File(cameraDirectory, "${ids.newId()}.jpg")
        return file to FileProvider.getUriForFile(context, authority(context), file)
    }

    /** Moves a photo the camera wrote into storage; the camera file is removed either way. */
    suspend fun importCameraPhoto(file: File): ImportResult = withContext(Dispatchers.IO) {
        try {
            if (!file.isFile || file.length() == 0L) return@withContext ImportResult.Failed
            file.inputStream().use { store(it) }
        } catch (e: IOException) {
            ImportResult.Failed
        } finally {
            file.delete()
        }
    }

    /** Copies [input] into a new file, hashing it on the way; refused when too large or not a supported type. */
    suspend fun store(input: InputStream): ImportResult = withContext(Dispatchers.IO) {
        val head = ByteArray(HEAD_BYTES)
        val headLength = input.readNBytesCompat(head)
        val type = sniff(head, headLength) ?: return@withContext ImportResult.Unsupported
        val name = "${ids.newId()}.${type.extension}"
        val target = File(directory, name)
        val digest = MessageDigest.getInstance("SHA-256")
        var size = 0L
        try {
            target.outputStream().use { out ->
                out.write(head, 0, headLength)
                digest.update(head, 0, headLength)
                size += headLength
                val buffer = ByteArray(BUFFER)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    size += n
                    if (size > MAX_BYTES) throw TooLargeException()
                    out.write(buffer, 0, n)
                    digest.update(buffer, 0, n)
                }
            }
        } catch (e: TooLargeException) {
            target.delete()
            return@withContext ImportResult.TooLarge
        } catch (e: IOException) {
            target.delete()
            return@withContext ImportResult.Failed
        }
        ImportResult.Stored(StoredFile(name, type, size, digest.digest().toHex()))
    }

    /**
     * Writes a file restored from a backup under the name its row gives, replacing any file with that name. With
     * [sha256], the content must match it: otherwise nothing is replaced and the file already there is kept.
     */
    suspend fun restore(
        fileName: String,
        input: InputStream,
        maxBytes: Long = MAX_BYTES,
        sha256: String? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        if (!isSafeName(fileName)) return@withContext false
        val target = file(fileName)
        val temp = File(directory, "$fileName.part")
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            var size = 0L
            temp.outputStream().use { out ->
                val buffer = ByteArray(BUFFER)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    size += n
                    if (size > maxBytes) throw TooLargeException()
                    digest.update(buffer, 0, n)
                    out.write(buffer, 0, n)
                }
            }
            if (sha256 != null && digest.digest().toHex() != sha256) {
                temp.delete()
                return@withContext false
            }
            temp.renameTo(target) || run { temp.copyTo(target, overwrite = true); temp.delete() }
        } catch (e: Exception) {
            temp.delete()
            false
        }
    }

    fun delete(fileName: String) {
        if (isSafeName(fileName)) file(fileName).delete()
    }

    /** [delete] off the main thread, for callers that cannot wait (a screen being closed). */
    fun deleteInBackground(fileName: String) {
        background.launch { delete(fileName) }
    }

    /** Whether the file is there, checked off the main thread. */
    suspend fun existsAsync(fileName: String): Boolean = withContext(Dispatchers.IO) { exists(fileName) }

    /** Removes files no row refers to (left by an interrupted save or restore). */
    fun deleteOrphans(liveNames: Set<String>) {
        directory.listFiles()?.forEach { if (it.name !in liveNames) it.delete() }
        // A camera file may still be in use (the app restored while the camera was open): only old ones go.
        val cutoff = System.currentTimeMillis() - CAMERA_FILE_MAX_AGE_MS
        cameraDirectory.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
    }

    fun deleteAll() {
        directory.listFiles()?.forEach { it.delete() }
    }

    private class TooLargeException : IOException()

    companion object {
        const val DIR = "documents"
        const val CAMERA_DIR = "camera"
        const val MAX_BYTES = 50L * 1024 * 1024
        private const val CAMERA_FILE_MAX_AGE_MS = 24L * 60 * 60 * 1000
        private const val HEAD_BYTES = 16
        private const val BUFFER = 64 * 1024
        private val SAFE_NAME = Regex("[A-Za-z0-9-]{1,64}\\.(pdf|jpg|png|heic)")

        fun authority(context: Context) = "${context.packageName}.files"

        fun isSafeName(name: String) = SAFE_NAME.matches(name)

        private fun requireSafeName(name: String): String {
            require(isSafeName(name)) { "Unexpected document file name" }
            return name
        }

        /** The file type from its first bytes (magic numbers), or null when it is not one the app stores. */
        fun sniff(head: ByteArray, length: Int): DocumentFileType? {
            fun at(offset: Int, vararg bytes: Int) =
                length >= offset + bytes.size && bytes.indices.all { head[offset + it].toInt() and 0xFF == bytes[it] }
            return when {
                at(0, 0x25, 0x50, 0x44, 0x46) -> DocumentFileType.PDF // %PDF
                at(0, 0xFF, 0xD8, 0xFF) -> DocumentFileType.JPEG
                at(0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> DocumentFileType.PNG
                at(4, 0x66, 0x74, 0x79, 0x70) && length >= 12 -> { // ....ftyp<brand>
                    val brand = String(head, 8, 4, Charsets.US_ASCII)
                    if (brand in HEIF_BRANDS) DocumentFileType.HEIC else null
                }
                else -> null
            }
        }

        private val HEIF_BRANDS = setOf("heic", "heix", "hevc", "hevx", "heim", "heis", "mif1", "msf1")

        private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

        /** Reads until [buffer] is full or the stream ends; returns the count. */
        private fun InputStream.readNBytesCompat(buffer: ByteArray): Int {
            var total = 0
            while (total < buffer.size) {
                val n = read(buffer, total, buffer.size - total)
                if (n < 0) break
                total += n
            }
            return total
        }
    }
}
