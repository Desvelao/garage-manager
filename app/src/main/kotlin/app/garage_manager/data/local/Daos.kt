package app.garage_manager.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

// The latest reading: the most recent date, and on the same date the highest value.
private const val CURRENT_KM =
    "(SELECT r.odometer_m FROM odometer_records r WHERE r.vehicle_id = v.id AND r.deleted_at IS NULL " +
        "ORDER BY r.date DESC, r.odometer_m DESC LIMIT 1) AS current_odometer_m"

@Dao
interface VehicleDao {
    @Query(
        "SELECT v.*, $CURRENT_KM FROM vehicles v WHERE v.deleted_at IS NULL " +
            "ORDER BY CASE v.status WHEN 'ACTIVE' THEN 0 ELSE 1 END, v.nickname COLLATE NOCASE",
    )
    fun observeAll(): Flow<List<VehicleWithOdometer>>

    @Query("SELECT v.*, $CURRENT_KM FROM vehicles v WHERE v.id = :id AND v.deleted_at IS NULL")
    fun observeById(id: String): Flow<VehicleWithOdometer?>

    @Query("SELECT * FROM vehicles WHERE id = :id AND deleted_at IS NULL")
    suspend fun getById(id: String): VehicleEntity?

    @Insert
    suspend fun insert(vehicle: VehicleEntity)

    @Update
    suspend fun update(vehicle: VehicleEntity)

    @Query("UPDATE vehicles SET deleted_at = :at, updated_at = :at, version = version + 1 WHERE id = :id AND deleted_at IS NULL")
    suspend fun softDelete(id: String, at: Instant)
}

@Dao
interface OdometerDao {
    @Query(
        "SELECT * FROM odometer_records WHERE vehicle_id = :vehicleId AND deleted_at IS NULL " +
            "ORDER BY date DESC, odometer_m DESC",
    )
    fun observeForVehicle(vehicleId: String): Flow<List<OdometerRecordEntity>>

    @Query("SELECT * FROM odometer_records WHERE deleted_at IS NULL ORDER BY date DESC, odometer_m DESC")
    fun observeAll(): Flow<List<OdometerRecordEntity>>

    @Query("SELECT * FROM odometer_records WHERE vehicle_id = :vehicleId AND deleted_at IS NULL")
    suspend fun getForVehicle(vehicleId: String): List<OdometerRecordEntity>

    @Insert
    suspend fun insert(record: OdometerRecordEntity)

    @Query("SELECT * FROM odometer_records WHERE id = :id AND deleted_at IS NULL")
    suspend fun getById(id: String): OdometerRecordEntity?

    @Query(
        "UPDATE odometer_records SET deleted_at = :at, updated_at = :at, version = version + 1 " +
            "WHERE vehicle_id = :vehicleId AND deleted_at IS NULL",
    )
    suspend fun softDeleteForVehicle(vehicleId: String, at: Instant)

    /** Moves a reading (one owned by a fill-up) to a new date and value. */
    @Query(
        "UPDATE odometer_records SET date = :date, odometer_m = :metres, updated_at = :at, version = version + 1 " +
            "WHERE id = :id AND deleted_at IS NULL",
    )
    suspend fun move(id: String, date: LocalDate, metres: Long, at: Instant)

    /** Changes a reading typed by hand. */
    @Query(
        "UPDATE odometer_records SET date = :date, odometer_m = :metres, notes = :notes, updated_at = :at, version = version + 1 " +
            "WHERE id = :id AND deleted_at IS NULL",
    )
    suspend fun edit(id: String, date: LocalDate, metres: Long, notes: String?, at: Instant)

    @Query("UPDATE odometer_records SET deleted_at = :at, updated_at = :at, version = version + 1 WHERE id = :id AND deleted_at IS NULL")
    suspend fun softDelete(id: String, at: Instant)
}

@Dao
interface FuelDao {
    @Query(
        "SELECT * FROM fuel_records WHERE vehicle_id = :vehicleId AND deleted_at IS NULL " +
            "ORDER BY date DESC, odometer_m DESC",
    )
    fun observeForVehicle(vehicleId: String): Flow<List<FuelRecordEntity>>

    @Query("SELECT * FROM fuel_records WHERE deleted_at IS NULL ORDER BY date DESC, odometer_m DESC")
    fun observeAll(): Flow<List<FuelRecordEntity>>

    @Query("SELECT * FROM fuel_records WHERE id = :id AND deleted_at IS NULL")
    suspend fun getById(id: String): FuelRecordEntity?

    @Insert
    suspend fun insert(record: FuelRecordEntity)

    @Update
    suspend fun update(record: FuelRecordEntity)

    @Query("UPDATE fuel_records SET deleted_at = :at, updated_at = :at, version = version + 1 WHERE id = :id AND deleted_at IS NULL")
    suspend fun softDelete(id: String, at: Instant)

    @Query(
        "UPDATE fuel_records SET deleted_at = :at, updated_at = :at, version = version + 1 " +
            "WHERE vehicle_id = :vehicleId AND deleted_at IS NULL",
    )
    suspend fun softDeleteForVehicle(vehicleId: String, at: Instant)
}

@Dao
interface MaintenanceDao {
    @Query(
        "SELECT * FROM maintenance_records WHERE vehicle_id = :vehicleId AND deleted_at IS NULL " +
            "ORDER BY date DESC, odometer_m DESC, created_at DESC",
    )
    fun observeRecords(vehicleId: String): Flow<List<MaintenanceRecordEntity>>

    @Query("SELECT * FROM maintenance_records WHERE deleted_at IS NULL ORDER BY date DESC")
    fun observeAllRecords(): Flow<List<MaintenanceRecordEntity>>

    @Query("SELECT * FROM maintenance_records WHERE id = :id AND deleted_at IS NULL")
    suspend fun getRecord(id: String): MaintenanceRecordEntity?

    @Insert
    suspend fun insertRecord(record: MaintenanceRecordEntity)

    @Update
    suspend fun updateRecord(record: MaintenanceRecordEntity)

    @Query("UPDATE maintenance_records SET deleted_at = :at, updated_at = :at, version = version + 1 WHERE id = :id AND deleted_at IS NULL")
    suspend fun softDeleteRecord(id: String, at: Instant)

    @Query("SELECT * FROM maintenance_rules WHERE vehicle_id = :vehicleId AND deleted_at IS NULL ORDER BY category")
    fun observeRules(vehicleId: String): Flow<List<MaintenanceRuleEntity>>

    @Query("SELECT * FROM maintenance_rules WHERE deleted_at IS NULL")
    fun observeAllRules(): Flow<List<MaintenanceRuleEntity>>

    @Query("SELECT * FROM maintenance_rules WHERE vehicle_id = :vehicleId AND deleted_at IS NULL")
    suspend fun getRules(vehicleId: String): List<MaintenanceRuleEntity>

    @Query("SELECT * FROM maintenance_rules WHERE id = :id AND deleted_at IS NULL")
    suspend fun getRule(id: String): MaintenanceRuleEntity?

    @Insert
    suspend fun insertRule(rule: MaintenanceRuleEntity)

    @Update
    suspend fun updateRule(rule: MaintenanceRuleEntity)

    @Query("UPDATE maintenance_rules SET deleted_at = :at, updated_at = :at, version = version + 1 WHERE id = :id AND deleted_at IS NULL")
    suspend fun softDeleteRule(id: String, at: Instant)

    @Query(
        "UPDATE maintenance_records SET deleted_at = :at, updated_at = :at, version = version + 1 " +
            "WHERE vehicle_id = :vehicleId AND deleted_at IS NULL",
    )
    suspend fun softDeleteRecordsForVehicle(vehicleId: String, at: Instant)

    @Query(
        "UPDATE maintenance_rules SET deleted_at = :at, updated_at = :at, version = version + 1 " +
            "WHERE vehicle_id = :vehicleId AND deleted_at IS NULL",
    )
    suspend fun softDeleteRulesForVehicle(vehicleId: String, at: Instant)
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses WHERE vehicle_id = :vehicleId AND deleted_at IS NULL ORDER BY date DESC, created_at DESC")
    fun observeForVehicle(vehicleId: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE deleted_at IS NULL ORDER BY date DESC, created_at DESC")
    fun observeAll(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE id = :id AND deleted_at IS NULL")
    suspend fun getById(id: String): ExpenseEntity?

    @Insert
    suspend fun insert(expense: ExpenseEntity)

    @Update
    suspend fun update(expense: ExpenseEntity)

    @Query("UPDATE expenses SET deleted_at = :at, updated_at = :at, version = version + 1 WHERE id = :id AND deleted_at IS NULL")
    suspend fun softDelete(id: String, at: Instant)

    @Query(
        "UPDATE expenses SET deleted_at = :at, updated_at = :at, version = version + 1 " +
            "WHERE vehicle_id = :vehicleId AND deleted_at IS NULL",
    )
    suspend fun softDeleteForVehicle(vehicleId: String, at: Instant)
}

/** A document row with its files (ordered by the caller via [DocumentFileEntity.position]). */
data class DocumentWithFiles(
    @Embedded val document: DocumentEntity,
    @Relation(parentColumn = "id", entityColumn = "document_id") val files: List<DocumentFileEntity>,
)

@Dao
interface DocumentDao {
    @Transaction
    @Query("SELECT * FROM documents WHERE vehicle_id = :vehicleId AND deleted_at IS NULL ORDER BY created_at DESC")
    fun observeForVehicle(vehicleId: String): Flow<List<DocumentWithFiles>>

    @Transaction
    @Query("SELECT * FROM documents WHERE deleted_at IS NULL ORDER BY created_at DESC")
    fun observeAll(): Flow<List<DocumentWithFiles>>

    @Transaction
    @Query("SELECT * FROM documents WHERE id = :id AND deleted_at IS NULL")
    suspend fun getById(id: String): DocumentWithFiles?

    @Transaction
    @Query(
        "SELECT * FROM documents WHERE vehicle_id = :vehicleId AND deleted_at IS NULL AND id IN " +
            "(SELECT document_id FROM document_files WHERE sha256 = :sha256)",
    )
    suspend fun findByHash(vehicleId: String, sha256: String): List<DocumentWithFiles>

    /** File names still in use (for clean-up of orphaned files). */
    @Query(
        "SELECT f.file_name FROM document_files f JOIN documents d ON d.id = f.document_id WHERE d.deleted_at IS NULL",
    )
    suspend fun liveFileNames(): List<String>

    @Insert
    suspend fun insert(document: DocumentEntity)

    @Update
    suspend fun update(document: DocumentEntity)

    @Insert
    suspend fun insertFiles(files: List<DocumentFileEntity>)

    @Query("DELETE FROM document_files WHERE document_id = :documentId")
    suspend fun deleteFiles(documentId: String)

    @Query("UPDATE documents SET deleted_at = :at, updated_at = :at, version = version + 1 WHERE id = :id AND deleted_at IS NULL")
    suspend fun softDelete(id: String, at: Instant)

    @Query(
        "UPDATE documents SET deleted_at = :at, updated_at = :at, version = version + 1 " +
            "WHERE vehicle_id = :vehicleId AND deleted_at IS NULL",
    )
    suspend fun softDeleteForVehicle(vehicleId: String, at: Instant)
}

@Dao
interface InsuranceDao {
    @Query("SELECT * FROM insurance_policies WHERE vehicle_id = :vehicleId AND deleted_at IS NULL ORDER BY expiry_date DESC")
    fun observePolicies(vehicleId: String): Flow<List<InsurancePolicyEntity>>

    @Query("SELECT * FROM insurance_policies WHERE deleted_at IS NULL ORDER BY expiry_date DESC")
    fun observeAllPolicies(): Flow<List<InsurancePolicyEntity>>

    @Query("SELECT * FROM insurance_policies WHERE id = :id AND deleted_at IS NULL")
    suspend fun getPolicy(id: String): InsurancePolicyEntity?

    @Insert
    suspend fun insertPolicy(policy: InsurancePolicyEntity)

    @Update
    suspend fun updatePolicy(policy: InsurancePolicyEntity)

    @Query("UPDATE insurance_policies SET deleted_at = :at, updated_at = :at, version = version + 1 WHERE id = :id AND deleted_at IS NULL")
    suspend fun softDeletePolicy(id: String, at: Instant)

    @Query(
        "UPDATE insurance_policies SET deleted_at = :at, updated_at = :at, version = version + 1 " +
            "WHERE vehicle_id = :vehicleId AND deleted_at IS NULL",
    )
    suspend fun softDeletePoliciesForVehicle(vehicleId: String, at: Instant)

    @Query("SELECT * FROM inspections WHERE vehicle_id = :vehicleId AND deleted_at IS NULL ORDER BY date DESC, created_at DESC")
    fun observeInspections(vehicleId: String): Flow<List<InspectionEntity>>

    @Query("SELECT * FROM inspections WHERE deleted_at IS NULL ORDER BY date DESC, created_at DESC")
    fun observeAllInspections(): Flow<List<InspectionEntity>>

    @Query("SELECT * FROM inspections WHERE id = :id AND deleted_at IS NULL")
    suspend fun getInspection(id: String): InspectionEntity?

    @Insert
    suspend fun insertInspection(inspection: InspectionEntity)

    @Update
    suspend fun updateInspection(inspection: InspectionEntity)

    @Query("UPDATE inspections SET deleted_at = :at, updated_at = :at, version = version + 1 WHERE id = :id AND deleted_at IS NULL")
    suspend fun softDeleteInspection(id: String, at: Instant)

    @Query(
        "UPDATE inspections SET deleted_at = :at, updated_at = :at, version = version + 1 " +
            "WHERE vehicle_id = :vehicleId AND deleted_at IS NULL",
    )
    suspend fun softDeleteInspectionsForVehicle(vehicleId: String, at: Instant)
}

@Dao
interface ReminderDao {
    // Open reminders first (by due date, undated last), then completed ones, latest first.
    @Query(
        "SELECT * FROM reminders WHERE vehicle_id = :vehicleId AND deleted_at IS NULL " +
            "ORDER BY completed_at IS NOT NULL, due_date IS NULL, due_date, completed_at DESC",
    )
    fun observeForVehicle(vehicleId: String): Flow<List<ReminderEntity>>

    @Query(
        "SELECT * FROM reminders WHERE deleted_at IS NULL " +
            "ORDER BY completed_at IS NOT NULL, due_date IS NULL, due_date, completed_at DESC",
    )
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE id = :id AND deleted_at IS NULL")
    suspend fun getById(id: String): ReminderEntity?

    @Insert
    suspend fun insert(reminder: ReminderEntity)

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Query("UPDATE reminders SET deleted_at = :at, updated_at = :at, version = version + 1 WHERE id = :id AND deleted_at IS NULL")
    suspend fun softDelete(id: String, at: Instant)

    @Query(
        "UPDATE reminders SET deleted_at = :at, updated_at = :at, version = version + 1 " +
            "WHERE vehicle_id = :vehicleId AND deleted_at IS NULL",
    )
    suspend fun softDeleteForVehicle(vehicleId: String, at: Instant)
}

/** Every row of every table, deleted ones (tombstones) included, for backup and restore. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM vehicles") suspend fun vehicles(): List<VehicleEntity>
    @Query("SELECT * FROM odometer_records") suspend fun odometer(): List<OdometerRecordEntity>
    @Query("SELECT * FROM fuel_records") suspend fun fuel(): List<FuelRecordEntity>
    @Query("SELECT * FROM maintenance_records") suspend fun maintenanceRecords(): List<MaintenanceRecordEntity>
    @Query("SELECT * FROM maintenance_rules") suspend fun maintenanceRules(): List<MaintenanceRuleEntity>
    @Query("SELECT * FROM expenses") suspend fun expenses(): List<ExpenseEntity>
    @Query("SELECT * FROM documents") suspend fun documents(): List<DocumentEntity>
    @Query("SELECT * FROM document_files ORDER BY document_id, position") suspend fun documentFiles(): List<DocumentFileEntity>
    @Query("SELECT * FROM insurance_policies") suspend fun policies(): List<InsurancePolicyEntity>
    @Query("SELECT * FROM inspections") suspend fun inspections(): List<InspectionEntity>
    @Query("SELECT * FROM reminders") suspend fun reminders(): List<ReminderEntity>

    @Upsert suspend fun upsertVehicles(rows: List<VehicleEntity>)
    @Upsert suspend fun upsertOdometer(rows: List<OdometerRecordEntity>)
    @Upsert suspend fun upsertFuel(rows: List<FuelRecordEntity>)
    @Upsert suspend fun upsertMaintenanceRecords(rows: List<MaintenanceRecordEntity>)
    @Upsert suspend fun upsertMaintenanceRules(rows: List<MaintenanceRuleEntity>)
    @Upsert suspend fun upsertExpenses(rows: List<ExpenseEntity>)
    @Upsert suspend fun upsertDocuments(rows: List<DocumentEntity>)
    @Upsert suspend fun upsertDocumentFiles(rows: List<DocumentFileEntity>)
    @Upsert suspend fun upsertPolicies(rows: List<InsurancePolicyEntity>)
    @Upsert suspend fun upsertInspections(rows: List<InspectionEntity>)
    @Upsert suspend fun upsertReminders(rows: List<ReminderEntity>)

    // Children before vehicles, so no foreign key is left dangling at any step.
    @Query("DELETE FROM reminders") suspend fun deleteReminders()
    @Query("DELETE FROM document_files") suspend fun deleteDocumentFiles()
    @Query("DELETE FROM documents") suspend fun deleteDocuments()
    @Query("DELETE FROM inspections") suspend fun deleteInspections()
    @Query("DELETE FROM insurance_policies") suspend fun deletePolicies()
    @Query("DELETE FROM expenses") suspend fun deleteExpenses()
    @Query("DELETE FROM maintenance_rules") suspend fun deleteMaintenanceRules()
    @Query("DELETE FROM maintenance_records") suspend fun deleteMaintenanceRecords()
    @Query("DELETE FROM fuel_records") suspend fun deleteFuel()
    @Query("DELETE FROM odometer_records") suspend fun deleteOdometer()
    @Query("DELETE FROM vehicles") suspend fun deleteVehicles()

    suspend fun deleteAll() {
        deleteReminders()
        deleteDocumentFiles()
        deleteDocuments()
        deleteInspections()
        deletePolicies()
        deleteExpenses()
        deleteMaintenanceRules()
        deleteMaintenanceRecords()
        deleteFuel()
        deleteOdometer()
        deleteVehicles()
    }
}
