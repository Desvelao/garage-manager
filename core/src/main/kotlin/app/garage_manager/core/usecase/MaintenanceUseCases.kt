package app.garage_manager.core.usecase

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.IdGenerator
import app.garage_manager.core.maintenance.MaintenanceField
import app.garage_manager.core.maintenance.MaintenanceForm
import app.garage_manager.core.maintenance.RuleField
import app.garage_manager.core.maintenance.RuleForm
import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.model.MaintenanceRule
import app.garage_manager.core.odometer.MileageCheck
import app.garage_manager.core.repository.MaintenanceRepository
import app.garage_manager.core.repository.OdometerRepository
import java.time.Clock
import java.time.LocalDate

/**
 * Adds or edits a service record. With an odometer value, the record owns an odometer reading (created, moved or
 * removed with it), checked against the history like a manual reading.
 */
class SaveMaintenance(
    private val maintenance: MaintenanceRepository,
    private val odometer: OdometerRepository,
    private val ids: IdGenerator,
    private val clock: Clock,
) {
    sealed interface Result {
        data class Saved(val id: String) : Result
        data class NeedsConfirmation(val check: MileageCheck) : Result
        data class Invalid(val errors: Map<MaintenanceField, FieldError>) : Result
        data object NotFound : Result
    }

    suspend operator fun invoke(
        vehicleId: String,
        form: MaintenanceForm,
        existingId: String? = null,
        confirmed: Boolean = false,
    ): Result {
        val errors = form.validate(LocalDate.now(clock))
        if (errors.isNotEmpty()) return Result.Invalid(errors)

        val existing = existingId?.let { maintenance.getRecord(it) ?: return Result.NotFound }
        val metres = form.odometerValue()
        if (metres != null) {
            val history = odometer.getReadings(vehicleId).filter { it.id != existing?.odometerReadingId }
            val check = MileageCheck.of(history, form.date, metres)
            if (check != MileageCheck.Ok && !confirmed) return Result.NeedsConfirmation(check)
        }

        val now = clock.instant()
        val base = existing ?: MaintenanceRecord(
            id = ids.newId(),
            vehicleId = vehicleId,
            category = checkNotNull(form.category),
            date = form.date,
            createdAt = now,
            updatedAt = now,
        )
        val readingId = when {
            metres == null -> null
            else -> base.odometerReadingId ?: ids.newId()
        }
        val record = form.applyTo(base, updatedAt = now).copy(odometerReadingId = readingId)
        maintenance.saveRecord(record)
        return Result.Saved(record.id)
    }
}

/** Adds or edits a maintenance schedule. A vehicle has at most one schedule per category. */
class SaveMaintenanceRule(
    private val maintenance: MaintenanceRepository,
    private val ids: IdGenerator,
    private val clock: Clock,
) {
    sealed interface Result {
        data class Saved(val id: String) : Result
        data class Invalid(val errors: Map<RuleField, FieldError>) : Result
        data object NotFound : Result
    }

    suspend operator fun invoke(vehicleId: String, form: RuleForm, existingId: String? = null): Result {
        val errors = form.validate()
        if (errors.isNotEmpty()) return Result.Invalid(errors)
        val category: MaintenanceCategory = checkNotNull(form.category)

        val existing = existingId?.let { maintenance.getRule(it) ?: return Result.NotFound }
        val clash = maintenance.getRules(vehicleId).any { it.category == category && it.id != existingId }
        if (clash) return Result.Invalid(mapOf(RuleField.CATEGORY to FieldError.ALREADY_SCHEDULED))

        val now = clock.instant()
        val base = existing ?: MaintenanceRule(
            id = ids.newId(),
            vehicleId = vehicleId,
            category = category,
            createdAt = now,
            updatedAt = now,
        )
        val rule = form.applyTo(base, updatedAt = now)
        maintenance.saveRule(rule)
        return Result.Saved(rule.id)
    }
}
