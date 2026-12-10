package app.garage_manager.di

import android.content.Context
import androidx.room.Room
import app.garage_manager.core.common.IdGenerator
import app.garage_manager.core.repository.DocumentRepository
import app.garage_manager.core.repository.ExpenseRepository
import app.garage_manager.core.repository.InsuranceRepository
import app.garage_manager.core.repository.ReminderRepository
import app.garage_manager.core.repository.FuelRepository
import app.garage_manager.core.repository.MaintenanceRepository
import app.garage_manager.core.repository.OdometerRepository
import app.garage_manager.core.repository.VehicleRepository
import app.garage_manager.core.usecase.AddOdometerReading
import app.garage_manager.core.usecase.DeleteOdometerReading
import app.garage_manager.core.usecase.CompleteReminder
import app.garage_manager.core.usecase.SaveDocument
import app.garage_manager.core.usecase.SaveInspection
import app.garage_manager.core.usecase.SaveInsurancePolicy
import app.garage_manager.core.usecase.SaveReminder
import app.garage_manager.core.usecase.SaveExpense
import app.garage_manager.core.usecase.SaveFuelEntry
import app.garage_manager.core.usecase.SaveMaintenance
import app.garage_manager.core.usecase.SaveMaintenanceRule
import app.garage_manager.core.usecase.SaveVehicle
import app.garage_manager.data.local.BackupDao
import app.garage_manager.data.local.DocumentDao
import app.garage_manager.data.local.ExpenseDao
import app.garage_manager.data.local.InsuranceDao
import app.garage_manager.data.local.ReminderDao
import app.garage_manager.data.local.FuelDao
import app.garage_manager.data.local.GarageDatabase
import app.garage_manager.data.local.MIGRATION_1_2
import app.garage_manager.data.local.MaintenanceDao
import app.garage_manager.data.local.OdometerDao
import app.garage_manager.data.local.VehicleDao
import app.garage_manager.data.repository.RoomDocumentRepository
import app.garage_manager.data.repository.RoomExpenseRepository
import app.garage_manager.data.repository.RoomInsuranceRepository
import app.garage_manager.data.repository.RoomReminderRepository
import app.garage_manager.data.repository.RoomFuelRepository
import app.garage_manager.data.repository.RoomMaintenanceRepository
import app.garage_manager.data.repository.RoomOdometerRepository
import app.garage_manager.data.repository.RoomVehicleRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.util.UUID
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): GarageDatabase =
        // No fallbackToDestructiveMigration: a missing migration must fail loudly, never wipe user data.
        Room.databaseBuilder(context, GarageDatabase::class.java, GarageDatabase.NAME).addMigrations(MIGRATION_1_2).build()

    @Provides
    fun provideVehicleDao(db: GarageDatabase): VehicleDao = db.vehicleDao()

    @Provides
    fun provideOdometerDao(db: GarageDatabase): OdometerDao = db.odometerDao()

    @Provides
    fun provideFuelDao(db: GarageDatabase): FuelDao = db.fuelDao()

    @Provides
    fun provideMaintenanceDao(db: GarageDatabase): MaintenanceDao = db.maintenanceDao()

    @Provides
    fun provideExpenseDao(db: GarageDatabase): ExpenseDao = db.expenseDao()

    @Provides
    fun provideDocumentDao(db: GarageDatabase): DocumentDao = db.documentDao()

    @Provides
    fun provideInsuranceDao(db: GarageDatabase): InsuranceDao = db.insuranceDao()

    @Provides
    fun provideReminderDao(db: GarageDatabase): ReminderDao = db.reminderDao()

    @Provides
    fun provideBackupDao(db: GarageDatabase): BackupDao = db.backupDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    abstract fun bindVehicleRepository(impl: RoomVehicleRepository): VehicleRepository

    @Binds
    abstract fun bindOdometerRepository(impl: RoomOdometerRepository): OdometerRepository

    @Binds
    abstract fun bindFuelRepository(impl: RoomFuelRepository): FuelRepository

    @Binds
    abstract fun bindMaintenanceRepository(impl: RoomMaintenanceRepository): MaintenanceRepository

    @Binds
    abstract fun bindExpenseRepository(impl: RoomExpenseRepository): ExpenseRepository

    @Binds
    abstract fun bindDocumentRepository(impl: RoomDocumentRepository): DocumentRepository

    @Binds
    abstract fun bindInsuranceRepository(impl: RoomInsuranceRepository): InsuranceRepository

    @Binds
    abstract fun bindReminderRepository(impl: RoomReminderRepository): ReminderRepository
}

/** Time, ids and the domain use cases (core has no DI annotations, so they are built here). */
@Module
@InstallIn(SingletonComponent::class)
object DomainModule {
    @Provides
    @Singleton
    fun provideClock(): Clock = Clock.systemDefaultZone()

    @Provides
    fun provideIdGenerator(): IdGenerator = IdGenerator { UUID.randomUUID().toString() }

    @Provides
    fun provideSaveVehicle(vehicles: VehicleRepository, ids: IdGenerator, clock: Clock) = SaveVehicle(vehicles, ids, clock)

    @Provides
    fun provideAddOdometerReading(odometer: OdometerRepository, ids: IdGenerator, clock: Clock) =
        AddOdometerReading(odometer, ids, clock)

    @Provides
    fun provideDeleteOdometerReading(odometer: OdometerRepository, clock: Clock) = DeleteOdometerReading(odometer, clock)

    @Provides
    fun provideSaveFuelEntry(fuel: FuelRepository, odometer: OdometerRepository, ids: IdGenerator, clock: Clock) =
        SaveFuelEntry(fuel, odometer, ids, clock)

    @Provides
    fun provideSaveMaintenance(maintenance: MaintenanceRepository, odometer: OdometerRepository, ids: IdGenerator, clock: Clock) =
        SaveMaintenance(maintenance, odometer, ids, clock)

    @Provides
    fun provideSaveMaintenanceRule(maintenance: MaintenanceRepository, ids: IdGenerator, clock: Clock) =
        SaveMaintenanceRule(maintenance, ids, clock)

    @Provides
    fun provideSaveExpense(expenses: ExpenseRepository, ids: IdGenerator, clock: Clock) = SaveExpense(expenses, ids, clock)

    @Provides
    fun provideSaveDocument(documents: DocumentRepository, ids: IdGenerator, clock: Clock) = SaveDocument(documents, ids, clock)

    @Provides
    fun provideSavePolicy(insurance: InsuranceRepository, ids: IdGenerator, clock: Clock) = SaveInsurancePolicy(insurance, ids, clock)

    @Provides
    fun provideSaveInspection(insurance: InsuranceRepository, odometer: OdometerRepository, ids: IdGenerator, clock: Clock) =
        SaveInspection(insurance, odometer, ids, clock)

    @Provides
    fun provideSaveReminder(reminders: ReminderRepository, ids: IdGenerator, clock: Clock) = SaveReminder(reminders, ids, clock)

    @Provides
    fun provideCompleteReminder(reminders: ReminderRepository, ids: IdGenerator, clock: Clock) = CompleteReminder(reminders, ids, clock)
}
