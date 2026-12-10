package app.garage_manager.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import java.time.Instant
import java.time.LocalDate

/**
 * The app's operational database. The schema was reset to version 1 before the first release (no installed data had
 * to be carried over); version 2 moved a document's file into `document_files`, so a document can have several. Any schema change needs a version bump, a real Migration (never destructive) and
 * the exported schema in app/schemas/ committed.
 */
@Database(
    entities = [
        VehicleEntity::class,
        OdometerRecordEntity::class,
        FuelRecordEntity::class,
        MaintenanceRecordEntity::class,
        MaintenanceRuleEntity::class,
        ExpenseEntity::class,
        DocumentEntity::class,
        DocumentFileEntity::class,
        InsurancePolicyEntity::class,
        InspectionEntity::class,
        ReminderEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class GarageDatabase : RoomDatabase() {
    abstract fun vehicleDao(): VehicleDao
    abstract fun odometerDao(): OdometerDao
    abstract fun fuelDao(): FuelDao
    abstract fun maintenanceDao(): MaintenanceDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun documentDao(): DocumentDao
    abstract fun insuranceDao(): InsuranceDao
    abstract fun reminderDao(): ReminderDao
    abstract fun backupDao(): BackupDao

    companion object {
        const val NAME = "garage.db"
    }
}

/** Dates are stored as epoch days, instants as epoch milliseconds (UTC). */
class Converters {
    @TypeConverter
    fun fromLocalDate(value: LocalDate?): Long? = value?.toEpochDay()

    @TypeConverter
    fun toLocalDate(value: Long?): LocalDate? = value?.let(LocalDate::ofEpochDay)

    @TypeConverter
    fun fromInstant(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun toInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)
}
