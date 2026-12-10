package app.garage_manager.data.backup

import app.garage_manager.data.local.DocumentEntity
import app.garage_manager.data.local.DocumentFileEntity
import app.garage_manager.data.local.ExpenseEntity
import app.garage_manager.data.local.FuelRecordEntity
import app.garage_manager.data.local.InspectionEntity
import app.garage_manager.data.local.InsurancePolicyEntity
import app.garage_manager.data.local.MaintenanceRecordEntity
import app.garage_manager.data.local.MaintenanceRuleEntity
import app.garage_manager.data.local.OdometerRecordEntity
import app.garage_manager.data.local.ReminderEntity
import app.garage_manager.data.local.VehicleEntity
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable

/**
 * The backup file format. These classes ARE the file: renaming a field changes the file. A field added later must have
 * a default so older files still read; bump [CURRENT_VERSION] only when the meaning of existing data changes (see
 * docs/BACKUP.md). Dates are epoch days, instants epoch milliseconds (UTC), enums their constant names, amounts
 * integers in minor units. Every table is written whole, deleted rows (tombstones) included.
 *
 * Version 1: the ZIP holds `backup.json` (this class) and `documents/<file name>` for every file of every live document.
 * A document lists its files in `files`; the older single-file fields stay, filled from the first file.
 */
@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val version: Int = CURRENT_VERSION,
    val exportedAt: Long = 0,
    val vehicles: List<BVehicle> = emptyList(),
    val odometer: List<BReading> = emptyList(),
    val fuel: List<BFuel> = emptyList(),
    val maintenanceRecords: List<BService> = emptyList(),
    val maintenanceRules: List<BRule> = emptyList(),
    val expenses: List<BExpense> = emptyList(),
    val documents: List<BDocument> = emptyList(),
    val policies: List<BPolicy> = emptyList(),
    val inspections: List<BInspection> = emptyList(),
    val reminders: List<BReminder> = emptyList(),
) {
    val rowCount: Int
        get() = vehicles.size + odometer.size + fuel.size + maintenanceRecords.size + maintenanceRules.size + expenses.size +
            documents.size + policies.size + inspections.size + reminders.size

    companion object {
        const val FORMAT = "garage-manager-backup"
        const val CURRENT_VERSION = 1
    }
}

/** Sync fields every row carries. */
interface BRow {
    val id: String
    val createdAt: Long
    val updatedAt: Long
    val deletedAt: Long?
    val version: Long
}

@Serializable data class BVehicle(
    override val id: String, val nickname: String, val type: String, val manufacturer: String? = null, val model: String? = null,
    val trim: String? = null, val registrationNumber: String? = null, val vin: String? = null, val registrationDate: Long? = null,
    val purchaseDate: Long? = null, val purchasePriceMinor: Long? = null, val purchasePriceCurrency: String? = null,
    val fuelType: String? = null, val engineCapacityCc: Int? = null, val powerHp: Int? = null, val transmission: String? = null,
    val color: String? = null, val notes: String? = null, val status: String = "ACTIVE",
    override val createdAt: Long, override val updatedAt: Long, override val deletedAt: Long? = null, override val version: Long = 1,
) : BRow

@Serializable data class BReading(
    override val id: String, val vehicleId: String, val date: Long, val odometerM: Long, val source: String, val notes: String? = null,
    override val createdAt: Long, override val updatedAt: Long, override val deletedAt: Long? = null, override val version: Long = 1,
) : BRow

@Serializable data class BFuel(
    override val id: String, val vehicleId: String, val date: Long, val odometerM: Long, val volumeMl: Long,
    val pricePerUnitMicro: Long, val totalCostMinor: Long, val currency: String, val fuelType: String? = null,
    val fullTank: Boolean = true, val missedPrevious: Boolean = false, val station: String? = null, val notes: String? = null,
    val odometerRecordId: String? = null,
    override val createdAt: Long, override val updatedAt: Long, override val deletedAt: Long? = null, override val version: Long = 1,
) : BRow

@Serializable data class BService(
    override val id: String, val vehicleId: String, val category: String, val description: String? = null, val date: Long,
    val odometerM: Long? = null, val workshop: String? = null, val costMinor: Long? = null, val costCurrency: String? = null,
    val parts: String? = null, val nextDueDate: Long? = null, val nextDueM: Long? = null, val notes: String? = null,
    val odometerRecordId: String? = null,
    override val createdAt: Long, override val updatedAt: Long, override val deletedAt: Long? = null, override val version: Long = 1,
) : BRow

@Serializable data class BRule(
    override val id: String, val vehicleId: String, val category: String, val name: String? = null, val intervalMonths: Int? = null,
    val intervalM: Long? = null, val notes: String? = null,
    override val createdAt: Long, override val updatedAt: Long, override val deletedAt: Long? = null, override val version: Long = 1,
) : BRow

@Serializable data class BExpense(
    override val id: String, val vehicleId: String, val category: String, val date: Long, val amountMinor: Long, val currency: String,
    val description: String? = null, val notes: String? = null,
    override val createdAt: Long, override val updatedAt: Long, override val deletedAt: Long? = null, override val version: Long = 1,
) : BRow

@Serializable data class BDocument(
    override val id: String, val vehicleId: String, val category: String, val name: String, val issueDate: Long? = null,
    val expiryDate: Long? = null, val issuer: String? = null, val tags: String? = null, val notes: String? = null,
    val files: List<BDocumentFile> = emptyList(),
    // The first file again, as older versions of the app wrote and read it. [files] wins when present.
    val fileName: String = "", val fileType: String = "", val sizeBytes: Long = 0, val sha256: String = "",
    val ownerType: String? = null, val ownerId: String? = null,
    override val createdAt: Long, override val updatedAt: Long, override val deletedAt: Long? = null, override val version: Long = 1,
) : BRow

/** One file of a document: stored in the ZIP as `documents/<fileName>`. */
@Serializable data class BDocumentFile(val id: String, val fileName: String, val fileType: String, val sizeBytes: Long, val sha256: String)

@Serializable data class BPolicy(
    override val id: String, val vehicleId: String, val provider: String, val policyNumber: String? = null, val startDate: Long,
    val expiryDate: Long, val premiumMinor: Long? = null, val premiumCurrency: String? = null, val notes: String? = null,
    override val createdAt: Long, override val updatedAt: Long, override val deletedAt: Long? = null, override val version: Long = 1,
) : BRow

@Serializable data class BInspection(
    override val id: String, val vehicleId: String, val date: Long, val result: String, val expiryDate: Long? = null,
    val odometerM: Long? = null, val station: String? = null, val advisoryNotes: String? = null, val costMinor: Long? = null,
    val costCurrency: String? = null, val odometerRecordId: String? = null,
    override val createdAt: Long, override val updatedAt: Long, override val deletedAt: Long? = null, override val version: Long = 1,
) : BRow

@Serializable data class BReminder(
    override val id: String, val vehicleId: String, val category: String, val title: String, val dueDate: Long? = null,
    val dueM: Long? = null, val repeatMonths: Int? = null, val repeatM: Long? = null, val leadDays: Int? = null,
    val completedAt: Long? = null, val notes: String? = null,
    override val createdAt: Long, override val updatedAt: Long, override val deletedAt: Long? = null, override val version: Long = 1,
) : BRow

// Entity ↔ file row. Enum names are looked up with valueOf: rows with an unknown name are dropped before this runs.

private fun Instant.ms() = toEpochMilli()
private fun Instant?.ms() = this?.toEpochMilli()
private fun LocalDate.day() = toEpochDay()
private fun LocalDate?.day() = this?.toEpochDay()
private fun ms(v: Long) = Instant.ofEpochMilli(v)
private fun ms(v: Long?) = v?.let(Instant::ofEpochMilli)
private fun day(v: Long) = LocalDate.ofEpochDay(v)
private fun day(v: Long?) = v?.let(LocalDate::ofEpochDay)
private inline fun <reified E : Enum<E>> enumOrNull(name: String?): E? = name?.let { enumValueOf<E>(it) }

internal fun VehicleEntity.toBackup() = BVehicle(
    id, nickname, type.name, manufacturer, model, trim, registrationNumber, vin, registrationDate.day(), purchaseDate.day(),
    purchasePriceMinor, purchasePriceCurrency, fuelType?.name, engineCapacityCc, powerHp, transmission?.name, color, notes,
    status.name, createdAt.ms(), updatedAt.ms(), deletedAt.ms(), version,
)

internal fun BVehicle.toEntity() = VehicleEntity(
    id, nickname, enumValueOf(type), manufacturer, model, trim, registrationNumber, vin, day(registrationDate), day(purchaseDate),
    purchasePriceMinor, purchasePriceCurrency, enumOrNull(fuelType), engineCapacityCc, powerHp, enumOrNull(transmission), color,
    notes, enumValueOf(status), ms(createdAt), ms(updatedAt), ms(deletedAt), version,
)

internal fun OdometerRecordEntity.toBackup() =
    BReading(id, vehicleId, date.day(), odometerM, source.name, notes, createdAt.ms(), updatedAt.ms(), deletedAt.ms(), version)

internal fun BReading.toEntity() =
    OdometerRecordEntity(id, vehicleId, day(date), odometerM, enumValueOf(source), notes, ms(createdAt), ms(updatedAt), ms(deletedAt), version)

internal fun FuelRecordEntity.toBackup() = BFuel(
    id, vehicleId, date.day(), odometerM, volumeMl, pricePerUnitMicro, totalCostMinor, currency, fuelType?.name, fullTank,
    missedPrevious, station, notes, odometerRecordId, createdAt.ms(), updatedAt.ms(), deletedAt.ms(), version,
)

internal fun BFuel.toEntity() = FuelRecordEntity(
    id, vehicleId, day(date), odometerM, volumeMl, pricePerUnitMicro, totalCostMinor, currency, enumOrNull(fuelType), fullTank,
    missedPrevious, station, notes, odometerRecordId, ms(createdAt), ms(updatedAt), ms(deletedAt), version,
)

internal fun MaintenanceRecordEntity.toBackup() = BService(
    id, vehicleId, category.name, description, date.day(), odometerM, workshop, costMinor, costCurrency, parts, nextDueDate.day(),
    nextDueM, notes, odometerRecordId, createdAt.ms(), updatedAt.ms(), deletedAt.ms(), version,
)

internal fun BService.toEntity() = MaintenanceRecordEntity(
    id, vehicleId, enumValueOf(category), description, day(date), odometerM, workshop, costMinor, costCurrency, parts,
    day(nextDueDate), nextDueM, notes, odometerRecordId, ms(createdAt), ms(updatedAt), ms(deletedAt), version,
)

internal fun MaintenanceRuleEntity.toBackup() = BRule(
    id, vehicleId, category.name, name, intervalMonths, intervalM, notes, createdAt.ms(), updatedAt.ms(), deletedAt.ms(), version,
)

internal fun BRule.toEntity() = MaintenanceRuleEntity(
    id, vehicleId, enumValueOf(category), name, intervalMonths, intervalM, notes, ms(createdAt), ms(updatedAt), ms(deletedAt), version,
)

internal fun ExpenseEntity.toBackup() = BExpense(
    id, vehicleId, category.name, date.day(), amountMinor, currency, description, notes, createdAt.ms(), updatedAt.ms(), deletedAt.ms(),
    version,
)

internal fun BExpense.toEntity() = ExpenseEntity(
    id, vehicleId, enumValueOf(category), day(date), amountMinor, currency, description, notes, ms(createdAt), ms(updatedAt),
    ms(deletedAt), version,
)

internal fun DocumentEntity.toBackup(files: List<DocumentFileEntity>): BDocument {
    val ordered = files.sortedBy { it.position }
    val first = ordered.firstOrNull()
    return BDocument(
        id, vehicleId, category.name, name, issueDate.day(), expiryDate.day(), issuer, tags, notes,
        ordered.map { BDocumentFile(it.id, it.fileName, it.fileType.name, it.sizeBytes, it.sha256) },
        first?.fileName.orEmpty(), first?.fileType?.name.orEmpty(), first?.sizeBytes ?: 0, first?.sha256.orEmpty(),
        ownerType?.name, ownerId, createdAt.ms(), updatedAt.ms(), deletedAt.ms(), version,
    )
}

internal fun BDocument.toEntity() = DocumentEntity(
    id, vehicleId, enumValueOf(category), name, day(issueDate), day(expiryDate), issuer, tags, notes,
    enumOrNull(ownerType), ownerId, ms(createdAt), ms(updatedAt), ms(deletedAt), version,
)

/** The files of a cleaned document, in order. */
internal fun BDocument.toFileEntities() = files.mapIndexed { index, f ->
    DocumentFileEntity(f.id, id, f.fileName, enumValueOf(f.fileType), f.sizeBytes, f.sha256, index)
}

/**
 * The files a document lists: [BDocument.files], or for a backup written before a document could have several, the
 * single file in its own fields.
 */
internal fun BDocument.listedFiles(): List<BDocumentFile> =
    files.ifEmpty { if (fileName.isBlank()) emptyList() else listOf(BDocumentFile("$id-0", fileName, fileType, sizeBytes, sha256)) }

internal fun InsurancePolicyEntity.toBackup() = BPolicy(
    id, vehicleId, provider, policyNumber, startDate.day(), expiryDate.day(), premiumMinor, premiumCurrency, notes, createdAt.ms(),
    updatedAt.ms(), deletedAt.ms(), version,
)

internal fun BPolicy.toEntity() = InsurancePolicyEntity(
    id, vehicleId, provider, policyNumber, day(startDate), day(expiryDate), premiumMinor, premiumCurrency, notes, ms(createdAt),
    ms(updatedAt), ms(deletedAt), version,
)

internal fun InspectionEntity.toBackup() = BInspection(
    id, vehicleId, date.day(), result.name, expiryDate.day(), odometerM, station, advisoryNotes, costMinor, costCurrency,
    odometerRecordId, createdAt.ms(), updatedAt.ms(), deletedAt.ms(), version,
)

internal fun BInspection.toEntity() = InspectionEntity(
    id, vehicleId, day(date), enumValueOf(result), day(expiryDate), odometerM, station, advisoryNotes, costMinor, costCurrency,
    odometerRecordId, ms(createdAt), ms(updatedAt), ms(deletedAt), version,
)

internal fun ReminderEntity.toBackup() = BReminder(
    id, vehicleId, category.name, title, dueDate.day(), dueM, repeatMonths, repeatM, leadDays, completedAt.ms(), notes,
    createdAt.ms(), updatedAt.ms(), deletedAt.ms(), version,
)

internal fun BReminder.toEntity() = ReminderEntity(
    id, vehicleId, enumValueOf(category), title, day(dueDate), dueM, repeatMonths, repeatM, leadDays, ms(completedAt), notes,
    ms(createdAt), ms(updatedAt), ms(deletedAt), version,
)
