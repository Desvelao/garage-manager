package app.garage_manager.data.repository

import androidx.room.withTransaction
import app.garage_manager.core.model.Document
import app.garage_manager.core.model.DocumentFile
import app.garage_manager.core.model.Expense
import app.garage_manager.core.model.Inspection
import app.garage_manager.core.model.InsurancePolicy
import app.garage_manager.core.model.Reminder
import app.garage_manager.core.model.FuelRecord
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.model.MaintenanceRule
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.model.Vehicle
import app.garage_manager.core.model.VehicleSummary
import app.garage_manager.core.repository.DocumentRepository
import app.garage_manager.core.repository.ExpenseRepository
import app.garage_manager.core.repository.InsuranceRepository
import app.garage_manager.core.repository.ReminderRepository
import app.garage_manager.core.repository.FuelRepository
import app.garage_manager.core.repository.MaintenanceRepository
import app.garage_manager.core.repository.OdometerRepository
import app.garage_manager.core.repository.VehicleRepository
import app.garage_manager.data.local.DocumentDao
import app.garage_manager.data.local.DocumentEntity
import app.garage_manager.data.local.DocumentFileEntity
import app.garage_manager.data.local.DocumentWithFiles
import app.garage_manager.data.local.ExpenseDao
import app.garage_manager.data.local.InspectionEntity
import app.garage_manager.data.local.InsuranceDao
import app.garage_manager.data.local.InsurancePolicyEntity
import app.garage_manager.data.local.ReminderDao
import app.garage_manager.data.local.ReminderEntity
import app.garage_manager.data.local.ExpenseEntity
import app.garage_manager.data.local.FuelDao
import app.garage_manager.data.local.FuelRecordEntity
import app.garage_manager.data.local.GarageDatabase
import app.garage_manager.data.local.MaintenanceDao
import app.garage_manager.data.local.MaintenanceRecordEntity
import app.garage_manager.data.local.MaintenanceRuleEntity
import app.garage_manager.data.local.OdometerDao
import app.garage_manager.data.local.OdometerRecordEntity
import app.garage_manager.data.local.VehicleDao
import app.garage_manager.data.local.VehicleEntity
import app.garage_manager.data.local.VehicleWithOdometer
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomVehicleRepository @Inject constructor(
    private val db: GarageDatabase,
    private val vehicleDao: VehicleDao,
    private val odometerDao: OdometerDao,
    private val fuelDao: FuelDao,
    private val maintenanceDao: MaintenanceDao,
    private val expenseDao: ExpenseDao,
    private val documentDao: DocumentDao,
    private val insuranceDao: InsuranceDao,
    private val reminderDao: ReminderDao,
) : VehicleRepository {

    override fun observeVehicles(): Flow<List<VehicleSummary>> =
        vehicleDao.observeAll().map { rows -> rows.map { it.toSummary() } }

    override fun observeVehicle(id: String): Flow<VehicleSummary?> = vehicleDao.observeById(id).map { it?.toSummary() }

    override suspend fun getVehicle(id: String): Vehicle? = vehicleDao.getById(id)?.toDomain()

    override suspend fun create(vehicle: Vehicle, initialReading: OdometerReading?) {
        db.withTransaction {
            vehicleDao.insert(vehicle.toEntity(version = 1))
            initialReading?.let { odometerDao.insert(it.toEntity()) }
        }
    }

    override suspend fun update(vehicle: Vehicle) {
        db.withTransaction {
            val current = vehicleDao.getById(vehicle.id) ?: return@withTransaction
            vehicleDao.update(vehicle.toEntity(version = current.version + 1))
        }
    }

    override suspend fun delete(id: String, at: Instant) {
        db.withTransaction {
            reminderDao.softDeleteForVehicle(id, at)
            documentDao.softDeleteForVehicle(id, at)
            insuranceDao.softDeleteInspectionsForVehicle(id, at)
            insuranceDao.softDeletePoliciesForVehicle(id, at)
            expenseDao.softDeleteForVehicle(id, at)
            maintenanceDao.softDeleteRulesForVehicle(id, at)
            maintenanceDao.softDeleteRecordsForVehicle(id, at)
            fuelDao.softDeleteForVehicle(id, at)
            odometerDao.softDeleteForVehicle(id, at)
            vehicleDao.softDelete(id, at)
        }
    }
}

class RoomOdometerRepository @Inject constructor(private val dao: OdometerDao) : OdometerRepository {

    override fun observeReadings(vehicleId: String): Flow<List<OdometerReading>> =
        dao.observeForVehicle(vehicleId).map { rows -> rows.map { it.toDomain() } }

    override fun observeAllReadings(): Flow<List<OdometerReading>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getReadings(vehicleId: String): List<OdometerReading> =
        dao.getForVehicle(vehicleId).map { it.toDomain() }

    override suspend fun add(reading: OdometerReading) = dao.insert(reading.toEntity())

    override suspend fun updateReading(reading: OdometerReading) =
        dao.edit(reading.id, reading.date, reading.odometerM, reading.notes, reading.updatedAt)

    override suspend fun deleteReading(id: String, at: Instant) = dao.softDelete(id, at)
}

class RoomFuelRepository @Inject constructor(
    private val db: GarageDatabase,
    private val fuelDao: FuelDao,
    private val odometerDao: OdometerDao,
) : FuelRepository {

    override fun observeForVehicle(vehicleId: String): Flow<List<FuelRecord>> =
        fuelDao.observeForVehicle(vehicleId).map { rows -> rows.map { it.toDomain() } }

    override fun observeAll(): Flow<List<FuelRecord>> = fuelDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun get(id: String): FuelRecord? = fuelDao.getById(id)?.toDomain()

    override suspend fun add(record: FuelRecord, reading: OdometerReading) {
        db.withTransaction {
            odometerDao.insert(reading.toEntity())
            fuelDao.insert(record.toEntity(version = 1))
        }
    }

    override suspend fun update(record: FuelRecord) {
        db.withTransaction {
            val current = fuelDao.getById(record.id) ?: return@withTransaction
            fuelDao.update(record.toEntity(version = current.version + 1))
            record.odometerReadingId?.let { odometerDao.move(it, record.date, record.odometerM, record.updatedAt) }
        }
    }

    override suspend fun delete(id: String, at: Instant) {
        db.withTransaction {
            val current = fuelDao.getById(id) ?: return@withTransaction
            fuelDao.softDelete(id, at)
            current.odometerRecordId?.let { odometerDao.softDelete(it, at) }
        }
    }
}

class RoomMaintenanceRepository @Inject constructor(
    private val db: GarageDatabase,
    private val dao: MaintenanceDao,
    private val odometerDao: OdometerDao,
) : MaintenanceRepository {

    override fun observeRecords(vehicleId: String): Flow<List<MaintenanceRecord>> =
        dao.observeRecords(vehicleId).map { rows -> rows.map { it.toDomain() } }

    override fun observeAllRecords(): Flow<List<MaintenanceRecord>> = dao.observeAllRecords().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getRecord(id: String): MaintenanceRecord? = dao.getRecord(id)?.toDomain()

    override suspend fun saveRecord(record: MaintenanceRecord) {
        db.withTransaction {
            val current = dao.getRecord(record.id)
            if (current == null) {
                dao.insertRecord(record.toEntity(version = 1))
            } else {
                dao.updateRecord(record.toEntity(version = current.version + 1))
            }

            // Keep the owned odometer reading in step with the record.
            syncOwnedReading(
                odometerDao, current?.odometerRecordId, record.odometerReadingId, record.vehicleId, record.date,
                record.odometerM, OdometerSource.MAINTENANCE, record.updatedAt,
            )
        }
    }

    override suspend fun deleteRecord(id: String, at: Instant) {
        db.withTransaction {
            val current = dao.getRecord(id) ?: return@withTransaction
            dao.softDeleteRecord(id, at)
            current.odometerRecordId?.let { odometerDao.softDelete(it, at) }
        }
    }

    override fun observeRules(vehicleId: String): Flow<List<MaintenanceRule>> =
        dao.observeRules(vehicleId).map { rows -> rows.map { it.toDomain() } }

    override fun observeAllRules(): Flow<List<MaintenanceRule>> = dao.observeAllRules().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getRule(id: String): MaintenanceRule? = dao.getRule(id)?.toDomain()

    override suspend fun getRules(vehicleId: String): List<MaintenanceRule> = dao.getRules(vehicleId).map { it.toDomain() }

    override suspend fun saveRule(rule: MaintenanceRule) {
        db.withTransaction {
            val current = dao.getRule(rule.id)
            if (current == null) dao.insertRule(rule.toEntity(version = 1)) else dao.updateRule(rule.toEntity(version = current.version + 1))
        }
    }

    override suspend fun deleteRule(id: String, at: Instant) = dao.softDeleteRule(id, at)
}

class RoomExpenseRepository @Inject constructor(
    private val db: GarageDatabase,
    private val dao: ExpenseDao,
) : ExpenseRepository {

    override fun observeForVehicle(vehicleId: String): Flow<List<Expense>> =
        dao.observeForVehicle(vehicleId).map { rows -> rows.map { it.toDomain() } }

    override fun observeAll(): Flow<List<Expense>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun get(id: String): Expense? = dao.getById(id)?.toDomain()

    override suspend fun save(expense: Expense) {
        db.withTransaction {
            val current = dao.getById(expense.id)
            if (current == null) dao.insert(expense.toEntity(version = 1)) else dao.update(expense.toEntity(version = current.version + 1))
        }
    }

    override suspend fun delete(id: String, at: Instant) = dao.softDelete(id, at)
}

class RoomDocumentRepository @Inject constructor(
    private val db: GarageDatabase,
    private val dao: DocumentDao,
) : DocumentRepository {
    override fun observeForVehicle(vehicleId: String): Flow<List<Document>> =
        dao.observeForVehicle(vehicleId).map { rows -> rows.map { it.toDomain() } }

    override fun observeAll(): Flow<List<Document>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun get(id: String): Document? = dao.getById(id)?.toDomain()

    override suspend fun findByHash(vehicleId: String, sha256: String): List<Document> =
        dao.findByHash(vehicleId, sha256).map { it.toDomain() }

    override suspend fun save(document: Document) {
        db.withTransaction {
            val current = dao.getById(document.id)?.document
            if (current == null) dao.insert(document.toEntity(1)) else dao.update(document.toEntity(current.version + 1))
            dao.deleteFiles(document.id)
            dao.insertFiles(document.files.mapIndexed { index, file -> file.toEntity(document.id, index) })
        }
    }

    override suspend fun delete(id: String, at: Instant) = dao.softDelete(id, at)
}

class RoomInsuranceRepository @Inject constructor(
    private val db: GarageDatabase,
    private val dao: InsuranceDao,
    private val odometerDao: OdometerDao,
) : InsuranceRepository {
    override fun observePolicies(vehicleId: String): Flow<List<InsurancePolicy>> =
        dao.observePolicies(vehicleId).map { rows -> rows.map { it.toDomain() } }

    override fun observeAllPolicies(): Flow<List<InsurancePolicy>> = dao.observeAllPolicies().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getPolicy(id: String): InsurancePolicy? = dao.getPolicy(id)?.toDomain()

    override suspend fun savePolicy(policy: InsurancePolicy) {
        db.withTransaction {
            val current = dao.getPolicy(policy.id)
            if (current == null) dao.insertPolicy(policy.toEntity(1)) else dao.updatePolicy(policy.toEntity(current.version + 1))
        }
    }

    override suspend fun deletePolicy(id: String, at: Instant) = dao.softDeletePolicy(id, at)

    override fun observeInspections(vehicleId: String): Flow<List<Inspection>> =
        dao.observeInspections(vehicleId).map { rows -> rows.map { it.toDomain() } }

    override fun observeAllInspections(): Flow<List<Inspection>> = dao.observeAllInspections().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getInspection(id: String): Inspection? = dao.getInspection(id)?.toDomain()

    override suspend fun saveInspection(inspection: Inspection) {
        db.withTransaction {
            val current = dao.getInspection(inspection.id)
            if (current == null) {
                dao.insertInspection(inspection.toEntity(1))
            } else {
                dao.updateInspection(inspection.toEntity(current.version + 1))
            }
            syncOwnedReading(
                odometerDao, current?.odometerRecordId, inspection.odometerReadingId, inspection.vehicleId, inspection.date,
                inspection.odometerM, OdometerSource.INSPECTION, inspection.updatedAt,
            )
        }
    }

    override suspend fun deleteInspection(id: String, at: Instant) {
        db.withTransaction {
            val current = dao.getInspection(id) ?: return@withTransaction
            dao.softDeleteInspection(id, at)
            current.odometerRecordId?.let { odometerDao.softDelete(it, at) }
        }
    }
}

class RoomReminderRepository @Inject constructor(
    private val db: GarageDatabase,
    private val dao: ReminderDao,
) : ReminderRepository {
    override fun observeForVehicle(vehicleId: String): Flow<List<Reminder>> =
        dao.observeForVehicle(vehicleId).map { rows -> rows.map { it.toDomain() } }

    override fun observeAll(): Flow<List<Reminder>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun get(id: String): Reminder? = dao.getById(id)?.toDomain()

    override suspend fun save(reminder: Reminder) {
        db.withTransaction { upsert(reminder) }
    }

    override suspend fun complete(completed: Reminder, next: Reminder?) {
        db.withTransaction {
            upsert(completed)
            next?.let { upsert(it) }
        }
    }

    private suspend fun upsert(reminder: Reminder) {
        val current = dao.getById(reminder.id)
        if (current == null) dao.insert(reminder.toEntity(1)) else dao.update(reminder.toEntity(current.version + 1))
    }

    override suspend fun delete(id: String, at: Instant) = dao.softDelete(id, at)
}

/**
 * Keeps a reading owned by a record (service, inspection) in step with it: the old one is deleted when the record no
 * longer has it, and the current one is created or moved to the record's date and value.
 */
internal suspend fun syncOwnedReading(
    odometerDao: OdometerDao,
    previousId: String?,
    readingId: String?,
    vehicleId: String,
    date: java.time.LocalDate,
    metres: Long?,
    source: OdometerSource,
    at: Instant,
) {
    if (previousId != null && previousId != readingId) odometerDao.softDelete(previousId, at)
    if (readingId == null || metres == null) return
    if (odometerDao.getById(readingId) == null) {
        odometerDao.insert(
            OdometerRecordEntity(
                id = readingId, vehicleId = vehicleId, date = date, odometerM = metres, source = source, notes = null,
                createdAt = at, updatedAt = at, deletedAt = null, version = 1,
            ),
        )
    } else {
        odometerDao.move(readingId, date, metres, at)
    }
}

// Mappers between Room rows and domain models.

private fun VehicleWithOdometer.toSummary() = VehicleSummary(vehicle.toDomain(), currentOdometerM)

private fun VehicleEntity.toDomain() = Vehicle(
    id = id,
    nickname = nickname,
    type = type,
    manufacturer = manufacturer,
    model = model,
    trim = trim,
    registrationNumber = registrationNumber,
    vin = vin,
    registrationDate = registrationDate,
    purchaseDate = purchaseDate,
    purchasePrice = purchasePriceMinor?.let { Money(it, purchasePriceCurrency ?: Money.DEFAULT_CURRENCY) },
    fuelType = fuelType,
    engineCapacityCc = engineCapacityCc,
    powerHp = powerHp,
    transmission = transmission,
    color = color,
    notes = notes,
    status = status,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

private fun Vehicle.toEntity(version: Long) = VehicleEntity(
    id = id,
    nickname = nickname,
    type = type,
    manufacturer = manufacturer,
    model = model,
    trim = trim,
    registrationNumber = registrationNumber,
    vin = vin,
    registrationDate = registrationDate,
    purchaseDate = purchaseDate,
    purchasePriceMinor = purchasePrice?.minorUnits,
    purchasePriceCurrency = purchasePrice?.currency,
    fuelType = fuelType,
    engineCapacityCc = engineCapacityCc,
    powerHp = powerHp,
    transmission = transmission,
    color = color,
    notes = notes,
    status = status,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = null,
    version = version,
)

private fun OdometerRecordEntity.toDomain() =
    OdometerReading(id, vehicleId, date, odometerM, source, notes, createdAt, updatedAt)

private fun OdometerReading.toEntity() = OdometerRecordEntity(
    id = id,
    vehicleId = vehicleId,
    date = date,
    odometerM = odometerM,
    source = source,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = null,
    version = 1,
)

private fun FuelRecordEntity.toDomain() = FuelRecord(
    id = id,
    vehicleId = vehicleId,
    date = date,
    odometerM = odometerM,
    volumeMl = volumeMl,
    pricePerUnitMicro = pricePerUnitMicro,
    total = Money(totalCostMinor, currency),
    fuelType = fuelType,
    fullTank = fullTank,
    missedPrevious = missedPrevious,
    station = station,
    notes = notes,
    odometerReadingId = odometerRecordId,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

private fun FuelRecord.toEntity(version: Long) = FuelRecordEntity(
    id = id,
    vehicleId = vehicleId,
    date = date,
    odometerM = odometerM,
    volumeMl = volumeMl,
    pricePerUnitMicro = pricePerUnitMicro,
    totalCostMinor = total.minorUnits,
    currency = total.currency,
    fuelType = fuelType,
    fullTank = fullTank,
    missedPrevious = missedPrevious,
    station = station,
    notes = notes,
    odometerRecordId = odometerReadingId,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = null,
    version = version,
)

private fun MaintenanceRecordEntity.toDomain() = MaintenanceRecord(
    id = id,
    vehicleId = vehicleId,
    category = category,
    description = description,
    date = date,
    odometerM = odometerM,
    workshop = workshop,
    cost = costMinor?.let { Money(it, costCurrency ?: Money.DEFAULT_CURRENCY) },
    parts = parts,
    nextDueDate = nextDueDate,
    nextDueM = nextDueM,
    notes = notes,
    odometerReadingId = odometerRecordId,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

private fun MaintenanceRecord.toEntity(version: Long) = MaintenanceRecordEntity(
    id = id,
    vehicleId = vehicleId,
    category = category,
    description = description,
    date = date,
    odometerM = odometerM,
    workshop = workshop,
    costMinor = cost?.minorUnits,
    costCurrency = cost?.currency,
    parts = parts,
    nextDueDate = nextDueDate,
    nextDueM = nextDueM,
    notes = notes,
    odometerRecordId = odometerReadingId,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = null,
    version = version,
)

private fun MaintenanceRuleEntity.toDomain() = MaintenanceRule(
    id = id,
    vehicleId = vehicleId,
    category = category,
    name = name,
    intervalMonths = intervalMonths,
    intervalM = intervalM,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

private fun MaintenanceRule.toEntity(version: Long) = MaintenanceRuleEntity(
    id = id,
    vehicleId = vehicleId,
    category = category,
    name = name,
    intervalMonths = intervalMonths,
    intervalM = intervalM,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = null,
    version = version,
)

private fun ExpenseEntity.toDomain() = Expense(
    id = id,
    vehicleId = vehicleId,
    category = category,
    date = date,
    amount = Money(amountMinor, currency),
    description = description,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

private fun Expense.toEntity(version: Long) = ExpenseEntity(
    id = id,
    vehicleId = vehicleId,
    category = category,
    date = date,
    amountMinor = amount.minorUnits,
    currency = amount.currency,
    description = description,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = null,
    version = version,
)

private fun DocumentFile.toEntity(documentId: String, position: Int) = DocumentFileEntity(
    id = id,
    documentId = documentId,
    fileName = fileName,
    fileType = fileType,
    sizeBytes = sizeBytes,
    sha256 = sha256,
    position = position,
)

private fun DocumentFileEntity.toDomain() = DocumentFile(id, fileName, fileType, sizeBytes, sha256)

private fun DocumentWithFiles.toDomain() = Document(
    id = document.id,
    vehicleId = document.vehicleId,
    category = document.category,
    name = document.name,
    issueDate = document.issueDate,
    expiryDate = document.expiryDate,
    issuer = document.issuer,
    tags = document.tags?.split(',')?.filter { it.isNotBlank() }.orEmpty(),
    notes = document.notes,
    files = files.sortedBy { it.position }.map { it.toDomain() },
    ownerType = document.ownerType,
    ownerId = document.ownerId,
    createdAt = document.createdAt,
    updatedAt = document.updatedAt,
)

private fun Document.toEntity(version: Long) = DocumentEntity(
    id = id,
    vehicleId = vehicleId,
    category = category,
    name = name,
    issueDate = issueDate,
    expiryDate = expiryDate,
    issuer = issuer,
    tags = tags.takeIf { it.isNotEmpty() }?.joinToString(","),
    notes = notes,
    ownerType = ownerType,
    ownerId = ownerId,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = null,
    version = version,
)

private fun InsurancePolicyEntity.toDomain() = InsurancePolicy(
    id = id,
    vehicleId = vehicleId,
    provider = provider,
    policyNumber = policyNumber,
    startDate = startDate,
    expiryDate = expiryDate,
    premium = premiumMinor?.let { Money(it, premiumCurrency ?: Money.DEFAULT_CURRENCY) },
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

private fun InsurancePolicy.toEntity(version: Long) = InsurancePolicyEntity(
    id = id,
    vehicleId = vehicleId,
    provider = provider,
    policyNumber = policyNumber,
    startDate = startDate,
    expiryDate = expiryDate,
    premiumMinor = premium?.minorUnits,
    premiumCurrency = premium?.currency,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = null,
    version = version,
)

private fun InspectionEntity.toDomain() = Inspection(
    id = id,
    vehicleId = vehicleId,
    date = date,
    result = result,
    expiryDate = expiryDate,
    odometerM = odometerM,
    station = station,
    advisoryNotes = advisoryNotes,
    cost = costMinor?.let { Money(it, costCurrency ?: Money.DEFAULT_CURRENCY) },
    odometerReadingId = odometerRecordId,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

private fun Inspection.toEntity(version: Long) = InspectionEntity(
    id = id,
    vehicleId = vehicleId,
    date = date,
    result = result,
    expiryDate = expiryDate,
    odometerM = odometerM,
    station = station,
    advisoryNotes = advisoryNotes,
    costMinor = cost?.minorUnits,
    costCurrency = cost?.currency,
    odometerRecordId = odometerReadingId,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = null,
    version = version,
)

private fun ReminderEntity.toDomain() = Reminder(
    id = id,
    vehicleId = vehicleId,
    category = category,
    title = title,
    dueDate = dueDate,
    dueM = dueM,
    repeatMonths = repeatMonths,
    repeatM = repeatM,
    leadDays = leadDays,
    completedAt = completedAt,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

private fun Reminder.toEntity(version: Long) = ReminderEntity(
    id = id,
    vehicleId = vehicleId,
    category = category,
    title = title,
    dueDate = dueDate,
    dueM = dueM,
    repeatMonths = repeatMonths,
    repeatM = repeatM,
    leadDays = leadDays,
    completedAt = completedAt,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = null,
    version = version,
)
