package app.garage_manager.core.model

import java.io.Serializable
import java.time.Instant
import java.time.LocalDate

enum class DocumentCategory {
    REGISTRATION,
    ITV,
    INSURANCE,
    PURCHASE_CONTRACT,
    MAINTENANCE_INVOICE,
    REPAIR_INVOICE,
    MANUAL,
    WARRANTY,

    /** A picture of the vehicle; the newest one is shown as its photo. */
    PHOTO,
    OTHER,
}

/** The record a document is attached to, besides its vehicle. */
enum class DocumentOwnerType { MAINTENANCE, INSURANCE, INSPECTION }

/** File types the app stores. Anything else is refused when a file is added. */
enum class DocumentFileType(val mimeType: String, val extension: String) {
    PDF("application/pdf", "pdf"),
    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png"),
    HEIC("image/heic", "heic"),
    ;

    val isImage: Boolean get() = this != PDF

    companion object {
        /** The type for a MIME type, or null when the app does not support it. "image/heif" counts as HEIC. */
        fun fromMime(mime: String?): DocumentFileType? {
            val m = mime?.lowercase()?.substringBefore(';')?.trim() ?: return null
            return when (m) {
                "image/jpg", "image/pjpeg" -> JPEG
                "image/heif", "image/heic-sequence", "image/heif-sequence" -> HEIC
                else -> entries.firstOrNull { it.mimeType == m }
            }
        }
    }
}

/**
 * One file attached to a document. The file lives in app storage under [fileName]; [sha256] identifies identical
 * content (duplicate warning now, skipped uploads with sync later).
 */
data class DocumentFile(
    val id: String,
    val fileName: String,
    val fileType: DocumentFileType,
    val sizeBytes: Long,
    val sha256: String,
)

/** A document: its details plus one or more [files] (never empty once saved; the first is the primary one). */
data class Document(
    val id: String,
    val vehicleId: String,
    val category: DocumentCategory,
    val name: String,
    val issueDate: LocalDate? = null,
    val expiryDate: LocalDate? = null,
    val issuer: String? = null,
    val tags: List<String> = emptyList(),
    val notes: String? = null,
    val files: List<DocumentFile>,
    val ownerType: DocumentOwnerType? = null,
    val ownerId: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    /** The first file: the one shown as thumbnail and photo. */
    val primaryFile: DocumentFile get() = files.first()
    val fileName: String get() = primaryFile.fileName
    val fileType: DocumentFileType get() = primaryFile.fileType
    val sizeBytes: Long get() = primaryFile.sizeBytes
    val sha256: String get() = primaryFile.sha256
}

/** A file copied into app storage, before (or while) its metadata is saved. */
data class StoredFile(val fileName: String, val fileType: DocumentFileType, val sizeBytes: Long, val sha256: String) : Serializable
