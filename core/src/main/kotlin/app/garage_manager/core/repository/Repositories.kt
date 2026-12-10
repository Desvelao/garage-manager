package app.garage_manager.core.repository

import app.garage_manager.core.model.Document
import app.garage_manager.core.model.Expense
import app.garage_manager.core.model.FuelRecord
import app.garage_manager.core.model.Inspection
import app.garage_manager.core.model.InsurancePolicy
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.model.MaintenanceRule
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.Reminder
import app.garage_manager.core.model.Vehicle
import app.garage_manager.core.model.VehicleSummary
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/** Vehicles, stored locally first. Deleted vehicles are never returned. */
interface VehicleRepository {
    fun observeVehicles(): Flow<List<VehicleSummary>>

    /** Emits null when the vehicle does not exist or was deleted. */
    fun observeVehicle(id: String): Flow<VehicleSummary?>

    suspend fun getVehicle(id: String): Vehicle?

    /** Saves the vehicle and, when given, its first odometer reading, in one transaction. */
    suspend fun create(vehicle: Vehicle, initialReading: OdometerReading?)

    suspend fun update(vehicle: Vehicle)

    /** Marks the vehicle and its records deleted (tombstones, for future sync). */
    suspend fun delete(id: String, at: Instant)
}

interface FuelRepository {
    /** Fill-ups, newest first. */
    fun observeForVehicle(vehicleId: String): Flow<List<FuelRecord>>

    /** Every vehicle's fill-ups (for the dashboard). */
    fun observeAll(): Flow<List<FuelRecord>>

    suspend fun get(id: String): FuelRecord?

    /** Saves the fill-up and the odometer reading it creates, in one transaction. */
    suspend fun add(record: FuelRecord, reading: OdometerReading)

    /** Updates the fill-up and moves its odometer reading to the same date and value, in one transaction. */
    suspend fun update(record: FuelRecord)

    /** Marks the fill-up and its odometer reading deleted. */
    suspend fun delete(id: String, at: Instant)
}

interface MaintenanceRepository {
    /** A vehicle's service records, newest first. */
    fun observeRecords(vehicleId: String): Flow<List<MaintenanceRecord>>

    /** Every vehicle's service records (for the Service overview). */
    fun observeAllRecords(): Flow<List<MaintenanceRecord>>

    suspend fun getRecord(id: String): MaintenanceRecord?

    /**
     * Inserts or updates the record, and keeps its odometer reading in step, in one transaction: a record with an
     * odometer value and a reading id gets that reading created or moved; a reading it no longer has is deleted.
     */
    suspend fun saveRecord(record: MaintenanceRecord)

    /** Marks the record and its odometer reading deleted. */
    suspend fun deleteRecord(id: String, at: Instant)

    fun observeRules(vehicleId: String): Flow<List<MaintenanceRule>>

    fun observeAllRules(): Flow<List<MaintenanceRule>>

    suspend fun getRule(id: String): MaintenanceRule?

    suspend fun getRules(vehicleId: String): List<MaintenanceRule>

    suspend fun saveRule(rule: MaintenanceRule)

    suspend fun deleteRule(id: String, at: Instant)
}

interface ExpenseRepository {
    /** A vehicle's manual expenses, newest first. */
    fun observeForVehicle(vehicleId: String): Flow<List<Expense>>

    /** Every vehicle's manual expenses (for the dashboard). */
    fun observeAll(): Flow<List<Expense>>

    suspend fun get(id: String): Expense?

    /** Inserts or updates. */
    suspend fun save(expense: Expense)

    suspend fun delete(id: String, at: Instant)
}

interface OdometerRepository {
    /** Readings, newest first. */
    fun observeReadings(vehicleId: String): Flow<List<OdometerReading>>

    /** Every vehicle's readings (for the dashboard, statistics and timeline). */
    fun observeAllReadings(): Flow<List<OdometerReading>>

    suspend fun getReadings(vehicleId: String): List<OdometerReading>

    suspend fun add(reading: OdometerReading)

    /** Changes a reading's date, value and notes. */
    suspend fun updateReading(reading: OdometerReading)

    /** Soft-deletes a reading. */
    suspend fun deleteReading(id: String, at: Instant)
}

interface DocumentRepository {
    /** A vehicle's documents, newest first. */
    fun observeForVehicle(vehicleId: String): Flow<List<Document>>

    /** Every vehicle's documents. */
    fun observeAll(): Flow<List<Document>>

    suspend fun get(id: String): Document?

    /** The vehicle's documents with this content hash (to warn about duplicates). */
    suspend fun findByHash(vehicleId: String, sha256: String): List<Document>

    /** Inserts or updates. */
    suspend fun save(document: Document)

    /** Marks the document deleted. The caller removes the file. */
    suspend fun delete(id: String, at: Instant)
}

interface InsuranceRepository {
    /** A vehicle's policies, latest expiry first. */
    fun observePolicies(vehicleId: String): Flow<List<InsurancePolicy>>

    fun observeAllPolicies(): Flow<List<InsurancePolicy>>

    suspend fun getPolicy(id: String): InsurancePolicy?

    suspend fun savePolicy(policy: InsurancePolicy)

    suspend fun deletePolicy(id: String, at: Instant)

    /** A vehicle's inspections, newest first. */
    fun observeInspections(vehicleId: String): Flow<List<Inspection>>

    fun observeAllInspections(): Flow<List<Inspection>>

    suspend fun getInspection(id: String): Inspection?

    /** Inserts or updates, keeping its odometer reading in step in one transaction (as for service records). */
    suspend fun saveInspection(inspection: Inspection)

    /** Marks the inspection and its odometer reading deleted. */
    suspend fun deleteInspection(id: String, at: Instant)
}

interface ReminderRepository {
    /** A vehicle's reminders: open ones first by due date, then completed ones. */
    fun observeForVehicle(vehicleId: String): Flow<List<Reminder>>

    fun observeAll(): Flow<List<Reminder>>

    suspend fun get(id: String): Reminder?

    suspend fun save(reminder: Reminder)

    /** Saves the completed reminder and, for a recurring one, its next occurrence, in one transaction. */
    suspend fun complete(completed: Reminder, next: Reminder?)

    suspend fun delete(id: String, at: Instant)
}
