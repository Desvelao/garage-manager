package app.garage_manager.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.model.DocumentFileType
import app.garage_manager.core.model.DocumentOwnerType
import app.garage_manager.core.model.ExpenseCategory
import app.garage_manager.core.model.InspectionResult
import app.garage_manager.core.model.ReminderCategory
import app.garage_manager.core.model.FuelType
import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.model.Transmission
import app.garage_manager.core.model.VehicleStatus
import app.garage_manager.core.model.VehicleType
import java.time.Instant
import java.time.LocalDate

// Every table carries the sync fields from the start: UUID id, created/updated/deleted timestamps and a
// version counter. Rows are soft-deleted (deleted_at set) so deletions can later be synchronised as tombstones.
// Enums are stored by name: never rename an enum constant without a migration.

@Entity(tableName = "vehicles", indices = [Index("deleted_at")])
data class VehicleEntity(
    @PrimaryKey val id: String,
    val nickname: String,
    val type: VehicleType,
    val manufacturer: String?,
    val model: String?,
    val trim: String?,
    @ColumnInfo(name = "registration_number") val registrationNumber: String?,
    val vin: String?,
    @ColumnInfo(name = "registration_date") val registrationDate: LocalDate?,
    @ColumnInfo(name = "purchase_date") val purchaseDate: LocalDate?,
    @ColumnInfo(name = "purchase_price_minor") val purchasePriceMinor: Long?,
    @ColumnInfo(name = "purchase_price_currency") val purchasePriceCurrency: String?,
    @ColumnInfo(name = "fuel_type") val fuelType: FuelType?,
    @ColumnInfo(name = "engine_capacity_cc") val engineCapacityCc: Int?,
    @ColumnInfo(name = "power_hp") val powerHp: Int?,
    val transmission: Transmission?,
    val color: String?,
    val notes: String?,
    val status: VehicleStatus,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
    @ColumnInfo(name = "deleted_at") val deletedAt: Instant?,
    val version: Long,
)

@Entity(
    tableName = "odometer_records",
    foreignKeys = [
        ForeignKey(
            entity = VehicleEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehicle_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["vehicle_id", "date"])],
)
data class OdometerRecordEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "vehicle_id") val vehicleId: String,
    val date: LocalDate,
    @ColumnInfo(name = "odometer_m") val odometerM: Long,
    val source: OdometerSource,
    val notes: String?,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
    @ColumnInfo(name = "deleted_at") val deletedAt: Instant?,
    val version: Long,
)

/** A vehicle row with its latest odometer value (query result, not a table). */
data class VehicleWithOdometer(
    @Embedded val vehicle: VehicleEntity,
    @ColumnInfo(name = "current_odometer_m") val currentOdometerM: Long?,
)

/** A fill-up. Amounts are exact integers (see FuelRecord). odometer_record_id links the reading it created. */
@Entity(
    tableName = "fuel_records",
    foreignKeys = [
        ForeignKey(
            entity = VehicleEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehicle_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["vehicle_id", "date"])],
)
data class FuelRecordEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "vehicle_id") val vehicleId: String,
    val date: LocalDate,
    @ColumnInfo(name = "odometer_m") val odometerM: Long,
    @ColumnInfo(name = "volume_ml") val volumeMl: Long,
    @ColumnInfo(name = "price_per_unit_micro") val pricePerUnitMicro: Long,
    @ColumnInfo(name = "total_cost_minor") val totalCostMinor: Long,
    val currency: String,
    @ColumnInfo(name = "fuel_type") val fuelType: FuelType?,
    @ColumnInfo(name = "full_tank") val fullTank: Boolean,
    @ColumnInfo(name = "missed_previous") val missedPrevious: Boolean,
    val station: String?,
    val notes: String?,
    @ColumnInfo(name = "odometer_record_id") val odometerRecordId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
    @ColumnInfo(name = "deleted_at") val deletedAt: Instant?,
    val version: Long,
)

/** A service record. odometer_record_id links the reading it created, when it has an odometer value. */
@Entity(
    tableName = "maintenance_records",
    foreignKeys = [
        ForeignKey(
            entity = VehicleEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehicle_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["vehicle_id", "category", "date"])],
)
data class MaintenanceRecordEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "vehicle_id") val vehicleId: String,
    val category: MaintenanceCategory,
    val description: String?,
    val date: LocalDate,
    @ColumnInfo(name = "odometer_m") val odometerM: Long?,
    val workshop: String?,
    @ColumnInfo(name = "cost_minor") val costMinor: Long?,
    @ColumnInfo(name = "cost_currency") val costCurrency: String?,
    val parts: String?,
    @ColumnInfo(name = "next_due_date") val nextDueDate: LocalDate?,
    @ColumnInfo(name = "next_due_m") val nextDueM: Long?,
    val notes: String?,
    @ColumnInfo(name = "odometer_record_id") val odometerRecordId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
    @ColumnInfo(name = "deleted_at") val deletedAt: Instant?,
    val version: Long,
)

/** A user-defined maintenance schedule (one per vehicle and category, enforced by the use case). */
@Entity(
    tableName = "maintenance_rules",
    foreignKeys = [
        ForeignKey(
            entity = VehicleEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehicle_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["vehicle_id", "category"])],
)
data class MaintenanceRuleEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "vehicle_id") val vehicleId: String,
    val category: MaintenanceCategory,
    val name: String?,
    @ColumnInfo(name = "interval_months") val intervalMonths: Int?,
    @ColumnInfo(name = "interval_m") val intervalM: Long?,
    val notes: String?,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
    @ColumnInfo(name = "deleted_at") val deletedAt: Instant?,
    val version: Long,
)

/** A manual expense. Fill-ups and services are not duplicated here. */
@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(
            entity = VehicleEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehicle_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["vehicle_id", "date"])],
)
data class ExpenseEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "vehicle_id") val vehicleId: String,
    val category: ExpenseCategory,
    val date: LocalDate,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    val currency: String,
    val description: String?,
    val notes: String?,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
    @ColumnInfo(name = "deleted_at") val deletedAt: Instant?,
    val version: Long,
)

/** A document's details. Its files are [DocumentFileEntity] rows. Tags are comma-separated. */
@Entity(
    tableName = "documents",
    foreignKeys = [
        ForeignKey(
            entity = VehicleEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehicle_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["vehicle_id", "category"]), Index(value = ["owner_type", "owner_id"])],
)
data class DocumentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "vehicle_id") val vehicleId: String,
    val category: DocumentCategory,
    val name: String,
    @ColumnInfo(name = "issue_date") val issueDate: LocalDate?,
    @ColumnInfo(name = "expiry_date") val expiryDate: LocalDate?,
    val issuer: String?,
    val tags: String?,
    val notes: String?,
    @ColumnInfo(name = "owner_type") val ownerType: DocumentOwnerType?,
    @ColumnInfo(name = "owner_id") val ownerId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
    @ColumnInfo(name = "deleted_at") val deletedAt: Instant?,
    val version: Long,
)

/** One file of a document, kept in app storage as documents/<file_name>. [position] orders them; 0 is the primary. */
@Entity(
    tableName = "document_files",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["document_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("document_id"), Index("sha256")],
)
data class DocumentFileEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "document_id") val documentId: String,
    @ColumnInfo(name = "file_name") val fileName: String,
    @ColumnInfo(name = "file_type") val fileType: DocumentFileType,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    val sha256: String,
    val position: Int,
)

@Entity(
    tableName = "insurance_policies",
    foreignKeys = [
        ForeignKey(
            entity = VehicleEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehicle_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["vehicle_id", "expiry_date"])],
)
data class InsurancePolicyEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "vehicle_id") val vehicleId: String,
    val provider: String,
    @ColumnInfo(name = "policy_number") val policyNumber: String?,
    @ColumnInfo(name = "start_date") val startDate: LocalDate,
    @ColumnInfo(name = "expiry_date") val expiryDate: LocalDate,
    @ColumnInfo(name = "premium_minor") val premiumMinor: Long?,
    @ColumnInfo(name = "premium_currency") val premiumCurrency: String?,
    val notes: String?,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
    @ColumnInfo(name = "deleted_at") val deletedAt: Instant?,
    val version: Long,
)

/** An ITV inspection. odometer_record_id links the reading it created, when it has an odometer value. */
@Entity(
    tableName = "inspections",
    foreignKeys = [
        ForeignKey(
            entity = VehicleEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehicle_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["vehicle_id", "date"])],
)
data class InspectionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "vehicle_id") val vehicleId: String,
    val date: LocalDate,
    val result: InspectionResult,
    @ColumnInfo(name = "expiry_date") val expiryDate: LocalDate?,
    @ColumnInfo(name = "odometer_m") val odometerM: Long?,
    val station: String?,
    @ColumnInfo(name = "advisory_notes") val advisoryNotes: String?,
    @ColumnInfo(name = "cost_minor") val costMinor: Long?,
    @ColumnInfo(name = "cost_currency") val costCurrency: String?,
    @ColumnInfo(name = "odometer_record_id") val odometerRecordId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
    @ColumnInfo(name = "deleted_at") val deletedAt: Instant?,
    val version: Long,
)

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = VehicleEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehicle_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["vehicle_id", "due_date"])],
)
data class ReminderEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "vehicle_id") val vehicleId: String,
    val category: ReminderCategory,
    val title: String,
    @ColumnInfo(name = "due_date") val dueDate: LocalDate?,
    @ColumnInfo(name = "due_m") val dueM: Long?,
    @ColumnInfo(name = "repeat_months") val repeatMonths: Int?,
    @ColumnInfo(name = "repeat_m") val repeatM: Long?,
    @ColumnInfo(name = "lead_days") val leadDays: Int?,
    @ColumnInfo(name = "completed_at") val completedAt: Instant?,
    val notes: String?,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
    @ColumnInfo(name = "deleted_at") val deletedAt: Instant?,
    val version: Long,
)
