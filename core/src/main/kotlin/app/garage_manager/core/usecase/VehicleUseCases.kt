package app.garage_manager.core.usecase

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.IdGenerator
import app.garage_manager.core.common.Numbers
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.odometer.MileageCheck
import app.garage_manager.core.repository.OdometerRepository
import app.garage_manager.core.repository.VehicleRepository
import app.garage_manager.core.settings.UnitSystem
import app.garage_manager.core.vehicle.VehicleField
import app.garage_manager.core.vehicle.VehicleForm
import java.time.Clock
import java.time.LocalDate

/** Creates or updates a vehicle from its form. A new vehicle's starting mileage becomes its first reading. */
class SaveVehicle(
    private val vehicles: VehicleRepository,
    private val ids: IdGenerator,
    private val clock: Clock,
) {
    sealed interface Result {
        data class Saved(val id: String) : Result
        data class Invalid(val errors: Map<VehicleField, FieldError>) : Result
        data object NotFound : Result
    }

    suspend operator fun invoke(form: VehicleForm, existingId: String? = null): Result {
        val errors = form.validate()
        if (errors.isNotEmpty()) return Result.Invalid(errors)
        val now = clock.instant()

        if (existingId == null) {
            val id = ids.newId()
            val initial = form.initialM()?.let { metres ->
                OdometerReading(ids.newId(), id, LocalDate.now(clock), metres, OdometerSource.INITIAL, null, now, now)
            }
            vehicles.create(form.toVehicle(id, createdAt = now, updatedAt = now), initial)
            return Result.Saved(id)
        }

        val existing = vehicles.getVehicle(existingId) ?: return Result.NotFound
        vehicles.update(form.toVehicle(existingId, createdAt = existing.createdAt, updatedAt = now))
        return Result.Saved(existingId)
    }
}

/**
 * Adds a manual odometer reading, or changes one typed by hand ([existingId]), asking for confirmation when it does not
 * fit the history. Readings owned by a fill-up, service or inspection change only through that record.
 */
class AddOdometerReading(
    private val odometer: OdometerRepository,
    private val ids: IdGenerator,
    private val clock: Clock,
) {
    sealed interface Result {
        data object Saved : Result
        data class NeedsConfirmation(val check: MileageCheck) : Result
        data class Invalid(val error: FieldError) : Result

        /** The reading to change is gone or belongs to another record. */
        data object NotEditable : Result
    }

    suspend operator fun invoke(
        vehicleId: String,
        date: LocalDate,
        distanceText: String,
        notes: String,
        confirmed: Boolean,
        existingId: String? = null,
        units: UnitSystem = UnitSystem.METRIC,
    ): Result {
        if (distanceText.isBlank()) return Result.Invalid(FieldError.REQUIRED)
        Numbers.distanceError(distanceText, units)?.let { return Result.Invalid(it) }
        val metres = Numbers.parseDistance(distanceText, units) ?: return Result.Invalid(FieldError.INVALID_NUMBER)
        if (date.isAfter(LocalDate.now(clock))) return Result.Invalid(FieldError.DATE_IN_FUTURE)

        val readings = odometer.getReadings(vehicleId)
        val existing = existingId?.let { id -> readings.find { it.id == id }?.takeIf { it.isEditable } ?: return Result.NotEditable }
        // The reading being changed is not compared with itself.
        val check = MileageCheck.of(readings.filter { it.id != existingId }, date, metres)
        if (check != MileageCheck.Ok && !confirmed) return Result.NeedsConfirmation(check)

        val now = clock.instant()
        val cleanNotes = notes.trim().ifEmpty { null }
        if (existing != null) {
            odometer.updateReading(existing.copy(date = date, odometerM = metres, notes = cleanNotes, updatedAt = now))
        } else {
            odometer.add(OdometerReading(ids.newId(), vehicleId, date, metres, OdometerSource.MANUAL, cleanNotes, now, now))
        }
        return Result.Saved
    }
}

/** Deletes a reading typed by hand. Readings owned by a fill-up, service or inspection are refused (false). */
class DeleteOdometerReading(
    private val odometer: OdometerRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(vehicleId: String, id: String): Boolean {
        val reading = odometer.getReadings(vehicleId).find { it.id == id }?.takeIf { it.isEditable } ?: return false
        odometer.deleteReading(reading.id, clock.instant())
        return true
    }
}
