package app.garage_manager.data.backup

import androidx.room.withTransaction
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.model.DocumentFileType
import app.garage_manager.core.model.DocumentOwnerType
import app.garage_manager.core.model.ExpenseCategory
import app.garage_manager.core.model.FuelType
import app.garage_manager.core.model.InspectionResult
import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.model.ReminderCategory
import app.garage_manager.core.model.Transmission
import app.garage_manager.core.model.VehicleStatus
import app.garage_manager.core.model.VehicleType
import app.garage_manager.data.files.DocumentStore
import app.garage_manager.data.local.BackupDao
import app.garage_manager.data.local.DocumentDao
import app.garage_manager.data.local.GarageDatabase
import app.garage_manager.data.local.MaintenanceRuleEntity
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock
import java.util.Currency
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class BackupException(val reason: Reason) : Exception(reason.name) {
    /** Lets the UI explain the failure in the app's language. */
    enum class Reason { NOT_BACKUP, TOO_NEW, TOO_LARGE }
}

/** An opened and cleaned backup, and the ZIP its files come from (kept until the import is done). */
class LoadedBackup(val data: BackupFile, val archive: File) {
    val vehicles: Int get() = data.vehicles.count { it.deletedAt == null }
    val records: Int get() = data.rowCount - data.vehicles.size
    val documents: Int get() = data.documents.count { it.deletedAt == null }
}

/**
 * Exports everything to a ZIP and imports it back. A backup is treated as untrusted input: the ZIP's entry names are
 * never used as paths (files are looked up by the names of document rows that passed [clean]), sizes are capped, and
 * rows that could corrupt the database are dropped.
 */
@Singleton
class BackupRepository @Inject constructor(
    private val db: GarageDatabase,
    private val dao: BackupDao,
    private val documentDao: DocumentDao,
    private val store: DocumentStore,
    private val clock: Clock,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** Writes the whole garage to [out] as a ZIP. Files are written one at a time and not compressed again. */
    suspend fun export(out: OutputStream) = withContext(Dispatchers.IO) {
        val data = snapshot()
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(JSON_ENTRY))
            zip.write(json.encodeToString(BackupFile.serializer(), data).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.setLevel(Deflater.NO_COMPRESSION)
            data.documents.filter { it.deletedAt == null }.flatMap { it.files }.filter { store.exists(it.fileName) }.forEach { f ->
                zip.putNextEntry(ZipEntry(documentEntry(f.fileName)))
                store.file(f.fileName).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            zip.finish()
        }
    }

    /** Every row, as the backup's [BackupFile]. */
    suspend fun snapshot(): BackupFile = db.withTransaction {
        val filesByDocument = dao.documentFiles().groupBy { it.documentId }
        BackupFile(
            exportedAt = clock.millis(),
            vehicles = dao.vehicles().map { it.toBackup() },
            odometer = dao.odometer().map { it.toBackup() },
            fuel = dao.fuel().map { it.toBackup() },
            maintenanceRecords = dao.maintenanceRecords().map { it.toBackup() },
            maintenanceRules = dao.maintenanceRules().map { it.toBackup() },
            expenses = dao.expenses().map { it.toBackup() },
            documents = dao.documents().map { it.toBackup(filesByDocument[it.id].orEmpty()) },
            policies = dao.policies().map { it.toBackup() },
            inspections = dao.inspections().map { it.toBackup() },
            reminders = dao.reminders().map { it.toBackup() },
        )
    }

    /** Reads and cleans a backup ZIP. Nothing is changed. Throws [BackupException] when the file cannot be used. */
    suspend fun open(file: File): LoadedBackup = withContext(Dispatchers.IO) {
        if (!isZip(file)) throw BackupException(BackupException.Reason.NOT_BACKUP)
        val text = try {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry(JSON_ENTRY) ?: throw BackupException(BackupException.Reason.NOT_BACKUP)
                zip.getInputStream(entry).use { readCapped(it, MAX_JSON_BYTES) }
                    ?: throw BackupException(BackupException.Reason.TOO_LARGE)
            }.toString(Charsets.UTF_8)
        } catch (e: IOException) { // includes ZipException: damaged or truncated
            throw BackupException(BackupException.Reason.NOT_BACKUP)
        }
        LoadedBackup(parse(text), file)
    }

    /** Parses and cleans the JSON part. */
    fun parse(text: String): BackupFile {
        val file = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (e: Exception) {
            throw BackupException(BackupException.Reason.NOT_BACKUP)
        }
        if (file.format != BackupFile.FORMAT || file.version < 1) throw BackupException(BackupException.Reason.NOT_BACKUP)
        if (file.version > BackupFile.CURRENT_VERSION) throw BackupException(BackupException.Reason.TOO_NEW)
        return clean(file, clock.millis() + TIME_TOLERANCE_MS)
    }

    /** Erases everything on the device and loads the backup. Files are written first, so a failure erases nothing. */
    suspend fun importReplace(backup: LoadedBackup) = withContext(Dispatchers.IO) {
        val data = backup.data
        ZipFile(backup.archive).use { zip ->
            data.documents.filter { it.deletedAt == null }.flatMap { it.files }.forEach { restoreFile(zip, it) }
        }
        try {
            db.withTransaction {
                dao.deleteAll()
                insertAll(data)
            }
        } finally {
            store.deleteOrphans(documentDao.liveFileNames().toSet())
        }
    }

    /**
     * Adds the backup to what is on the device. Rows are matched by id and the one changed last wins; a deletion is a
     * change, so it beats an older edit. A document's file is restored when its row won and the file is missing.
     */
    suspend fun importMerge(backup: LoadedBackup) = withContext(Dispatchers.IO) {
        val data = backup.data
        db.withTransaction {
            dao.upsertVehicles(winners(data.vehicles, dao.vehicles().associate { it.id to it.updatedAt.toEpochMilli() }).map { it.toEntity() })
            dao.upsertOdometer(winners(data.odometer, dao.odometer().associate { it.id to it.updatedAt.toEpochMilli() }).map { it.toEntity() })
            dao.upsertFuel(winners(data.fuel, dao.fuel().associate { it.id to it.updatedAt.toEpochMilli() }).map { it.toEntity() })
            dao.upsertMaintenanceRecords(
                winners(data.maintenanceRecords, dao.maintenanceRecords().associate { it.id to it.updatedAt.toEpochMilli() }).map { it.toEntity() },
            )
            val localRules = dao.maintenanceRules()
            val incomingRules = winners(data.maintenanceRules, localRules.associate { it.id to it.updatedAt.toEpochMilli() })
            // One live schedule per vehicle and category: when the file brings another device's schedule for a category
            // this device already has under another id, the one changed last stays and the other is deleted.
            val liveLocal = localRules.filter { it.deletedAt == null }.associateBy { it.vehicleId to it.category.name }
            val now = clock.instant()
            val replacedLocal = mutableListOf<MaintenanceRuleEntity>()
            val acceptedRules = incomingRules.filter { row ->
                val other = liveLocal[row.vehicleId to row.category]?.takeIf { it.id != row.id && row.deletedAt == null }
                    ?: return@filter true
                if (row.updatedAt > other.updatedAt.toEpochMilli()) {
                    replacedLocal += other.copy(deletedAt = now, updatedAt = now, version = other.version + 1)
                    true
                } else {
                    false
                }
            }
            dao.upsertMaintenanceRules(acceptedRules.map { it.toEntity() } + replacedLocal)
            dao.upsertExpenses(winners(data.expenses, dao.expenses().associate { it.id to it.updatedAt.toEpochMilli() }).map { it.toEntity() })
            // A file belongs to one row: an incoming document naming a file that another local row uses is left out, or
            // deleting either document later would take the other's file with it.
            val localDocuments = dao.documents()
            val liveIds = localDocuments.filter { it.deletedAt == null }.map { it.id }.toSet()
            val localFiles = dao.documentFiles().filter { it.documentId in liveIds }
            val fileNameOwners = localFiles.associate { it.fileName to it.documentId }
            val fileIdOwners = dao.documentFiles().associate { it.id to it.documentId }
            val acceptedDocuments = winners(data.documents, localDocuments.associate { it.id to it.updatedAt.toEpochMilli() })
                .filter { row ->
                    row.files.all { f ->
                        fileNameOwners[f.fileName].let { it == null || it == row.id } && fileIdOwners[f.id].let { it == null || it == row.id }
                    }
                }
            dao.upsertDocuments(acceptedDocuments.map { it.toEntity() })
            // The winning row's files replace the local ones.
            acceptedDocuments.forEach { documentDao.deleteFiles(it.id) }
            dao.upsertDocumentFiles(acceptedDocuments.flatMap { it.toFileEntities() })
            dao.upsertPolicies(winners(data.policies, dao.policies().associate { it.id to it.updatedAt.toEpochMilli() }).map { it.toEntity() })
            dao.upsertInspections(winners(data.inspections, dao.inspections().associate { it.id to it.updatedAt.toEpochMilli() }).map { it.toEntity() })
            dao.upsertReminders(winners(data.reminders, dao.reminders().associate { it.id to it.updatedAt.toEpochMilli() }).map { it.toEntity() })
        }
        // A row of the file can only win against an older local row, so its vehicle may have stayed deleted locally:
        // that is the newer state and is kept. Files: restore those the live rows need and do not have.
        val live = dao.documents().filter { it.deletedAt == null }.associateBy { it.id }
        ZipFile(backup.archive).use { zip ->
            data.documents.filter { row ->
                val local = live[row.id]
                local != null && local.updatedAt.toEpochMilli() == row.updatedAt
            }.flatMap { it.files }.filter { !store.exists(it.fileName) }.forEach { restoreFile(zip, it) }
        }
        store.deleteOrphans(documentDao.liveFileNames().toSet())
    }

    /** File rows that are new here, or changed later than the local row. */
    private fun <T : BRow> winners(rows: List<T>, local: Map<String, Long>): List<T> =
        rows.filter { row -> local[row.id]?.let { row.updatedAt > it } ?: true }

    private suspend fun insertAll(data: BackupFile) {
        dao.upsertVehicles(data.vehicles.map { it.toEntity() })
        dao.upsertOdometer(data.odometer.map { it.toEntity() })
        dao.upsertFuel(data.fuel.map { it.toEntity() })
        dao.upsertMaintenanceRecords(data.maintenanceRecords.map { it.toEntity() })
        dao.upsertMaintenanceRules(data.maintenanceRules.map { it.toEntity() })
        dao.upsertExpenses(data.expenses.map { it.toEntity() })
        dao.upsertDocuments(data.documents.map { it.toEntity() })
        dao.upsertDocumentFiles(data.documents.flatMap { it.toFileEntities() })
        dao.upsertPolicies(data.policies.map { it.toEntity() })
        dao.upsertInspections(data.inspections.map { it.toEntity() })
        dao.upsertReminders(data.reminders.map { it.toEntity() })
    }

    /**
     * Writes one document file from the ZIP, only when its content matches the row's hash. A copy that does not match
     * never replaces the file already on the device.
     */
    private suspend fun restoreFile(zip: ZipFile, row: BDocumentFile) {
        val entry = zip.getEntry(documentEntry(row.fileName)) ?: return
        try {
            zip.getInputStream(entry).use { store.restore(row.fileName, it, sha256 = row.sha256) }
        } catch (e: IOException) {
            // Not restored: the row shows its file as missing, and any file already there is kept.
        }
    }

    private fun isZip(file: File): Boolean = file.length() >= 4 && file.inputStream().use { s -> ZIP_MAGIC.all { s.read() == it } }

    /** At most [max] bytes of [input], or null when it holds more. The size an entry declares is not trusted. */
    private fun readCapped(input: InputStream, max: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return out.toByteArray()
            if (out.size() + n > max) return null
            out.write(buffer, 0, n)
        }
    }

    companion object {
        const val JSON_ENTRY = "backup.json"
        private const val MAX_JSON_BYTES = 64 * 1024 * 1024
        private const val TIME_TOLERANCE_MS = 24L * 60 * 60 * 1000
        private val ZIP_MAGIC = listOf(0x50, 0x4B, 0x03, 0x04)
        fun documentEntry(fileName: String) = "documents/$fileName"

        private val SAFE_ID = Regex("[A-Za-z0-9_-]{1,64}")
        private val SHA256 = Regex("[0-9a-f]{64}")
        private const val MAX_TEXT = 4_000
        const val MAX_FILES_PER_DOCUMENT = 50
        private const val MAX_AMOUNT = 1_000_000_000_000L // ten billion in cents
        private const val MAX_METRES = 100_000_000_000L // 100 million km: distances are stored in metres
        private const val MAX_ENGINE_CC = 100_000
        private const val MAX_POWER_HP = 10_000
        private val DAYS = -25_567L..84_000L // 1900 to about 2200

        /**
         * Drops rows that would corrupt data: bad ids, times in the future, unknown enum names, impossible dates or
         * amounts, unknown currencies, unsafe file names, and rows whose vehicle is not in the file. Text is capped.
         */
        fun clean(f: BackupFile, maxTime: Long): BackupFile {
            fun ok(r: BRow) = SAFE_ID.matches(r.id) && r.createdAt in 0..maxTime && r.updatedAt in 0..maxTime &&
                (r.deletedAt == null || r.deletedAt in 0..maxTime) && r.version >= 0
            fun day(v: Long?) = v == null || v in DAYS
            fun amount(v: Long?) = v == null || v in 0..MAX_AMOUNT
            fun metres(v: Long?) = v == null || v in 0..MAX_METRES
            fun currency(code: String?) = code == null || (code.length == 3 && runCatching { Currency.getInstance(code) }.isSuccess)
            fun cap(t: String?) = t?.take(MAX_TEXT)
            fun <T : BRow> List<T>.rows(valid: (T) -> Boolean) = filter { ok(it) && valid(it) }.distinctBy { it.id }

            val vehicles = f.vehicles.rows {
                it.nickname.isNotBlank() && enumOk<VehicleType>(it.type) && enumOk<VehicleStatus>(it.status) &&
                    enumOkOrNull<FuelType>(it.fuelType) && enumOkOrNull<Transmission>(it.transmission) &&
                    day(it.registrationDate) && day(it.purchaseDate) && amount(it.purchasePriceMinor) && currency(it.purchasePriceCurrency) &&
                    (it.engineCapacityCc == null || it.engineCapacityCc in 0..MAX_ENGINE_CC) && (it.powerHp == null || it.powerHp in 0..MAX_POWER_HP)
            }.map {
                it.copy(
                    nickname = it.nickname.take(200), manufacturer = cap(it.manufacturer), model = cap(it.model), trim = cap(it.trim),
                    registrationNumber = cap(it.registrationNumber), vin = cap(it.vin), color = cap(it.color), notes = cap(it.notes),
                )
            }
            val vehicleIds = vehicles.map { it.id }.toSet()
            fun owned(vehicleId: String) = vehicleId in vehicleIds

            val readings = f.odometer.rows {
                owned(it.vehicleId) && day(it.date) && metres(it.odometerM) && enumOk<OdometerSource>(it.source)
            }.map { it.copy(notes = cap(it.notes)) }
            val readingIds = readings.map { it.id }.toSet()
            fun reading(id: String?) = id?.takeIf { it in readingIds }

            // A file's extension must match its type, or it would open in the wrong viewer. A file name or id is used once
            // in the whole backup: a file belongs to one document.
            val usedFileNames = mutableSetOf<String>()
            val usedFileIds = mutableSetOf<String>()
            fun fileOk(f: BDocumentFile) = SAFE_ID.matches(f.id) && enumOk<DocumentFileType>(f.fileType) &&
                DocumentStore.isSafeName(f.fileName) && SHA256.matches(f.sha256) && f.sizeBytes in 0..DocumentStore.MAX_BYTES &&
                f.fileName.substringAfterLast('.') == enumValues<DocumentFileType>().first { t -> t.name == f.fileType }.extension
            val documents = f.documents.rows {
                owned(it.vehicleId) && enumOk<DocumentCategory>(it.category) && enumOkOrNull<DocumentOwnerType>(it.ownerType) &&
                    it.name.isNotBlank() && day(it.issueDate) && day(it.expiryDate) && (it.ownerId == null || SAFE_ID.matches(it.ownerId))
            }.mapNotNull { doc ->
                val files = doc.listedFiles().filter { fileOk(it) }.filter { usedFileNames.add(it.fileName) && usedFileIds.add(it.id) }
                    .take(MAX_FILES_PER_DOCUMENT)
                if (files.isEmpty()) return@mapNotNull null
                doc.copy(
                    name = doc.name.take(200), issuer = cap(doc.issuer), tags = cap(doc.tags), notes = cap(doc.notes),
                    files = files, fileName = files.first().fileName, fileType = files.first().fileType,
                    sizeBytes = files.first().sizeBytes, sha256 = files.first().sha256,
                )
            }

            return f.copy(
                vehicles = vehicles,
                odometer = readings,
                fuel = f.fuel.rows {
                    owned(it.vehicleId) && day(it.date) && metres(it.odometerM) && it.volumeMl in 1..10_000_000 &&
                        amount(it.pricePerUnitMicro) && amount(it.totalCostMinor) && currency(it.currency) &&
                        enumOkOrNull<FuelType>(it.fuelType)
                }.map { it.copy(station = cap(it.station), notes = cap(it.notes), odometerRecordId = reading(it.odometerRecordId)) },
                maintenanceRecords = f.maintenanceRecords.rows {
                    owned(it.vehicleId) && enumOk<MaintenanceCategory>(it.category) && day(it.date) && metres(it.odometerM) &&
                        amount(it.costMinor) && currency(it.costCurrency) && day(it.nextDueDate) && metres(it.nextDueM)
                }.map {
                    it.copy(
                        description = cap(it.description), workshop = cap(it.workshop), parts = cap(it.parts), notes = cap(it.notes),
                        odometerRecordId = reading(it.odometerRecordId),
                    )
                },
                maintenanceRules = f.maintenanceRules.rows {
                    owned(it.vehicleId) && enumOk<MaintenanceCategory>(it.category) && (it.intervalMonths == null || it.intervalMonths in 1..1_200) &&
                        (it.intervalM == null || it.intervalM in 1..MAX_METRES)
                }.let(::oneRulePerCategory).map { it.copy(name = cap(it.name), notes = cap(it.notes)) },
                expenses = f.expenses.rows {
                    owned(it.vehicleId) && enumOk<ExpenseCategory>(it.category) && day(it.date) && amount(it.amountMinor) && currency(it.currency)
                }.map { it.copy(description = cap(it.description), notes = cap(it.notes)) },
                documents = documents,
                policies = f.policies.rows {
                    owned(it.vehicleId) && it.provider.isNotBlank() && day(it.startDate) && day(it.expiryDate) &&
                        it.expiryDate > it.startDate && amount(it.premiumMinor) && currency(it.premiumCurrency)
                }.map { it.copy(provider = it.provider.take(200), policyNumber = cap(it.policyNumber), notes = cap(it.notes)) },
                inspections = f.inspections.rows {
                    owned(it.vehicleId) && enumOk<InspectionResult>(it.result) && day(it.date) && day(it.expiryDate) && metres(it.odometerM) &&
                        amount(it.costMinor) && currency(it.costCurrency)
                }.map {
                    it.copy(station = cap(it.station), advisoryNotes = cap(it.advisoryNotes), odometerRecordId = reading(it.odometerRecordId))
                },
                reminders = f.reminders.rows {
                    owned(it.vehicleId) && enumOk<ReminderCategory>(it.category) && it.title.isNotBlank() && day(it.dueDate) && metres(it.dueM) &&
                        (it.repeatMonths == null || it.repeatMonths in 1..1_200) && (it.repeatM == null || it.repeatM in 1..MAX_METRES) &&
                        (it.leadDays == null || it.leadDays in 0..365) && (it.completedAt == null || it.completedAt in 0..maxTime)
                }.map { it.copy(title = it.title.take(200), notes = cap(it.notes)) },
            )
        }

        /** A vehicle has one live schedule per category: of several, the one changed last is kept. */
        private fun oneRulePerCategory(rules: List<BRule>): List<BRule> {
            val keep = rules.filter { it.deletedAt == null }.groupBy { it.vehicleId to it.category }
                .values.map { list -> list.maxBy { it.updatedAt }.id }.toSet()
            return rules.filter { it.deletedAt != null || it.id in keep }
        }

        private inline fun <reified E : Enum<E>> enumOk(name: String) = enumValues<E>().any { it.name == name }
        private inline fun <reified E : Enum<E>> enumOkOrNull(name: String?) = name == null || enumOk<E>(name)
    }
}
