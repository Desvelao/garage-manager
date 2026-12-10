package app.garage_manager.core.maintenance

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.Numbers
import app.garage_manager.core.settings.UnitSystem
import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.model.MaintenanceRule
import app.garage_manager.core.model.Money
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate

enum class MaintenanceField { CATEGORY, DATE, ODOMETER, COST, NEXT_DUE_DATE, NEXT_DUE_KM }

/** A service record as typed. Only the category and date are required. */
data class MaintenanceForm(
    val category: MaintenanceCategory? = null,
    val description: String = "",
    val date: LocalDate,
    val odometer: String = "",
    val workshop: String = "",
    val cost: String = "",
    val parts: String = "",
    val nextDueDate: LocalDate? = null,
    val nextDue: String = "",
    val notes: String = "",
    val currency: String = Money.DEFAULT_CURRENCY,
    /** How [odometer] and [nextDue] are typed: km or miles. */
    val units: UnitSystem = UnitSystem.METRIC,
) : Serializable {
    fun validate(today: LocalDate): Map<MaintenanceField, FieldError> = buildMap {
        if (category == null) put(MaintenanceField.CATEGORY, FieldError.REQUIRED)
        if (date.isAfter(today)) put(MaintenanceField.DATE, FieldError.DATE_IN_FUTURE)
        Numbers.distanceError(odometer, units)?.let { put(MaintenanceField.ODOMETER, it) }
        if (cost.isNotBlank()) {
            val money = Numbers.parseMoney(cost, currency)
            when {
                money == null -> put(MaintenanceField.COST, FieldError.INVALID_AMOUNT)
                money.minorUnits == 0L -> put(MaintenanceField.COST, FieldError.MUST_BE_POSITIVE)
            }
        }
        if (nextDueDate != null && !nextDueDate.isAfter(date)) put(MaintenanceField.NEXT_DUE_DATE, FieldError.NEXT_DUE_BEFORE_SERVICE)
        val nextDueError = Numbers.distanceError(nextDue, units)
        if (nextDueError != null) {
            put(MaintenanceField.NEXT_DUE_KM, nextDueError)
        } else if (nextDue.isNotBlank() && Numbers.distanceError(odometer, units) == null) {
            val next = Numbers.parseDistance(nextDue, units)
            val at = odometerValue()
            if (next != null && at != null && next <= at) put(MaintenanceField.NEXT_DUE_KM, FieldError.NEXT_DUE_BEFORE_SERVICE)
        }
    }

    fun odometerValue(): Long? = odometer.takeIf { it.isNotBlank() }?.let { Numbers.parseDistance(it, units) }

    /** Applies the form to [base] (a new or existing record). Call only after [validate] returned no errors. */
    fun applyTo(base: MaintenanceRecord, updatedAt: Instant) = base.copy(
        category = checkNotNull(category),
        description = description.clean(),
        date = date,
        odometerM = odometerValue(),
        workshop = workshop.clean(),
        cost = cost.takeIf { it.isNotBlank() }?.let { Numbers.parseMoney(it, currency) },
        parts = parts.clean(),
        nextDueDate = nextDueDate,
        nextDueM = nextDue.takeIf { it.isNotBlank() }?.let { Numbers.parseDistance(it, units) },
        notes = notes.clean(),
        updatedAt = updatedAt,
    )

    companion object {
        fun from(record: MaintenanceRecord, units: UnitSystem = UnitSystem.METRIC) = MaintenanceForm(
            category = record.category,
            description = record.description.orEmpty(),
            date = record.date,
            odometer = Numbers.distanceInputText(record.odometerM, units),
            workshop = record.workshop.orEmpty(),
            cost = record.cost?.toDecimal()?.toPlainString().orEmpty(),
            parts = record.parts.orEmpty(),
            nextDueDate = record.nextDueDate,
            nextDue = Numbers.distanceInputText(record.nextDueM, units),
            notes = record.notes.orEmpty(),
            currency = record.cost?.currency ?: Money.DEFAULT_CURRENCY,
            units = units,
        )
    }
}

enum class RuleField { CATEGORY, INTERVAL_MONTHS, INTERVAL_KM }

/** A schedule as typed: a category and at least one interval. */
data class RuleForm(
    val category: MaintenanceCategory? = null,
    val name: String = "",
    val intervalMonths: String = "",
    val interval: String = "",
    val notes: String = "",
    /** How [interval] is typed: km or miles. */
    val units: UnitSystem = UnitSystem.METRIC,
) : Serializable {
    fun validate(): Map<RuleField, FieldError> = buildMap {
        if (category == null) put(RuleField.CATEGORY, FieldError.REQUIRED)
        positiveOrBlank(intervalMonths, maxValue = 1_200)?.let { put(RuleField.INTERVAL_MONTHS, it) }
        positiveOrBlank(interval, maxValue = units.metresToDisplay(Numbers.MAX_METRES))?.let { put(RuleField.INTERVAL_KM, it) }
        if (intervalMonths.isBlank() && interval.isBlank()) put(RuleField.INTERVAL_MONTHS, FieldError.INTERVAL_REQUIRED)
    }

    fun applyTo(base: MaintenanceRule, updatedAt: Instant) = base.copy(
        category = checkNotNull(category),
        name = name.clean(),
        intervalMonths = intervalMonths.takeIf { it.isNotBlank() }?.let(Numbers::parseWholeNumber)?.toInt(),
        intervalM = interval.takeIf { it.isNotBlank() }?.let(Numbers::parseWholeNumber)?.let(units::metresFromInput),
        notes = notes.clean(),
        updatedAt = updatedAt,
    )

    companion object {
        fun from(rule: MaintenanceRule, units: UnitSystem = UnitSystem.METRIC) = RuleForm(
            category = rule.category,
            name = rule.name.orEmpty(),
            intervalMonths = rule.intervalMonths?.toString().orEmpty(),
            interval = Numbers.distanceInputText(rule.intervalM, units),
            notes = rule.notes.orEmpty(),
            units = units,
        )
    }
}

private fun String.clean(): String? = trim().ifEmpty { null }

private fun positiveOrBlank(text: String, maxValue: Long): FieldError? {
    if (text.isBlank()) return null
    val value = Numbers.parseWholeNumber(text) ?: return FieldError.INVALID_NUMBER
    return when {
        value == 0L -> FieldError.MUST_BE_POSITIVE
        value > maxValue -> FieldError.INVALID_NUMBER
        else -> null
    }
}
