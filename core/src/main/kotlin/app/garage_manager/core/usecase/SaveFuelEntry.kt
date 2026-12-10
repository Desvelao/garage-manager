package app.garage_manager.core.usecase

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.IdGenerator
import app.garage_manager.core.fuel.FuelField
import app.garage_manager.core.fuel.FuelForm
import app.garage_manager.core.model.FuelRecord
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.odometer.MileageCheck
import app.garage_manager.core.repository.FuelRepository
import app.garage_manager.core.repository.OdometerRepository
import java.time.Clock
import java.time.LocalDate

/** Adds or edits a fill-up. Its odometer value is checked against the history like a manual reading. */
class SaveFuelEntry(
    private val fuel: FuelRepository,
    private val odometer: OdometerRepository,
    private val ids: IdGenerator,
    private val clock: Clock,
) {
    sealed interface Result {
        data class Saved(val id: String) : Result
        data class NeedsConfirmation(val check: MileageCheck) : Result
        data class Invalid(val errors: Map<FuelField, FieldError>) : Result
        data object NotFound : Result
    }

    suspend operator fun invoke(
        vehicleId: String,
        form: FuelForm,
        existingId: String? = null,
        confirmed: Boolean = false,
    ): Result {
        val errors = form.validate(LocalDate.now(clock))
        if (errors.isNotEmpty()) return Result.Invalid(errors)
        val figures = form.figures() ?: return Result.Invalid(mapOf(FuelField.QUANTITY to FieldError.INVALID_DECIMAL))

        val existing = existingId?.let { fuel.get(it) ?: return Result.NotFound }
        // When editing, the fill-up's own reading must not count against it.
        val history = odometer.getReadings(vehicleId).filter { it.id != existing?.odometerReadingId }
        val check = MileageCheck.of(history, form.date, figures.odometerM)
        if (check != MileageCheck.Ok && !confirmed) return Result.NeedsConfirmation(check)

        val now = clock.instant()
        val fields = { base: FuelRecord ->
            base.copy(
                date = form.date,
                odometerM = figures.odometerM,
                volumeMl = figures.volumeMl,
                pricePerUnitMicro = figures.pricePerUnitMicro,
                total = figures.total,
                fuelType = form.fuelType,
                fullTank = form.fullTank,
                missedPrevious = form.missedPrevious,
                station = form.station.trim().ifEmpty { null },
                notes = form.notes.trim().ifEmpty { null },
                updatedAt = now,
            )
        }

        if (existing != null) {
            fuel.update(fields(existing))
            return Result.Saved(existing.id)
        }

        val id = ids.newId()
        val readingId = ids.newId()
        val record = fields(
            FuelRecord(
                id = id,
                vehicleId = vehicleId,
                date = form.date,
                odometerM = figures.odometerM,
                volumeMl = figures.volumeMl,
                pricePerUnitMicro = figures.pricePerUnitMicro,
                total = figures.total,
                fullTank = form.fullTank,
                missedPrevious = form.missedPrevious,
                odometerReadingId = readingId,
                createdAt = now,
                updatedAt = now,
            ),
        )
        fuel.add(record, OdometerReading(readingId, vehicleId, form.date, figures.odometerM, OdometerSource.FUEL, null, now, now))
        return Result.Saved(id)
    }
}
