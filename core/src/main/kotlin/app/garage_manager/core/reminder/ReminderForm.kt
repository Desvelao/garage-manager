package app.garage_manager.core.reminder

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.Numbers
import app.garage_manager.core.settings.UnitSystem
import app.garage_manager.core.common.trimToNull
import app.garage_manager.core.model.Reminder
import app.garage_manager.core.model.ReminderCategory
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate

enum class ReminderField { CATEGORY, TITLE, DUE, DUE_KM, REPEAT_MONTHS, REPEAT_KM, LEAD_DAYS }

/** A reminder as typed: a category, a title and a date or a mileage (or both). */
data class ReminderForm(
    val category: ReminderCategory? = ReminderCategory.CUSTOM,
    val title: String = "",
    val dueDate: LocalDate? = null,
    val dueDistance: String = "",
    val repeatMonths: String = "",
    val repeatDistance: String = "",
    val leadDays: String = "",
    val notes: String = "",
    /** How [dueDistance] and [repeatDistance] are typed: km or miles. */
    val units: UnitSystem = UnitSystem.METRIC,
) : Serializable {
    fun validate(): Map<ReminderField, FieldError> = buildMap {
        if (category == null) put(ReminderField.CATEGORY, FieldError.REQUIRED)
        if (title.isBlank()) put(ReminderField.TITLE, FieldError.REQUIRED)
        Numbers.distanceError(dueDistance, units)?.let { put(ReminderField.DUE_KM, it) }
        number(repeatMonths, allowZero = false, max = 1_200)?.let { put(ReminderField.REPEAT_MONTHS, it) }
        number(repeatDistance, allowZero = false, max = units.metresToDisplay(Numbers.MAX_METRES))?.let { put(ReminderField.REPEAT_KM, it) }
        number(leadDays, allowZero = true, max = 365)?.let { put(ReminderField.LEAD_DAYS, it) }
        if (dueDate == null && dueDistance.isBlank()) put(ReminderField.DUE, FieldError.DUE_REQUIRED)
    }

    fun applyTo(base: Reminder, updatedAt: Instant) = base.copy(
        category = checkNotNull(category),
        title = title.trim(),
        dueDate = dueDate,
        dueM = dueDistance.takeIf { it.isNotBlank() }?.let { Numbers.parseDistance(it, units) },
        repeatMonths = repeatMonths.whole()?.toInt(),
        repeatM = repeatDistance.whole()?.let(units::metresFromInput),
        leadDays = leadDays.whole()?.toInt(),
        notes = notes.trimToNull(),
        updatedAt = updatedAt,
    )

    companion object {
        fun from(reminder: Reminder, units: UnitSystem = UnitSystem.METRIC) = ReminderForm(
            category = reminder.category,
            title = reminder.title,
            dueDate = reminder.dueDate,
            dueDistance = Numbers.distanceInputText(reminder.dueM, units),
            repeatMonths = reminder.repeatMonths?.toString().orEmpty(),
            repeatDistance = Numbers.distanceInputText(reminder.repeatM, units),
            leadDays = reminder.leadDays?.toString().orEmpty(),
            notes = reminder.notes.orEmpty(),
            units = units,
        )
    }
}

private fun String.whole(): Long? = takeIf { it.isNotBlank() }?.let(Numbers::parseWholeNumber)

private fun number(text: String, allowZero: Boolean, max: Long): FieldError? {
    if (text.isBlank()) return null
    val value = Numbers.parseWholeNumber(text) ?: return FieldError.INVALID_NUMBER
    return when {
        value == 0L && !allowZero -> FieldError.MUST_BE_POSITIVE
        value > max -> FieldError.INVALID_NUMBER
        else -> null
    }
}
