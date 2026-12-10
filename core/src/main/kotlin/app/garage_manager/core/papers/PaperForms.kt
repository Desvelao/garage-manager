package app.garage_manager.core.papers

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.Numbers
import app.garage_manager.core.common.trimToNull
import app.garage_manager.core.model.Document
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.model.Inspection
import app.garage_manager.core.model.InspectionResult
import app.garage_manager.core.model.InsurancePolicy
import app.garage_manager.core.model.Money
import app.garage_manager.core.settings.UnitSystem
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate

enum class DocumentField { CATEGORY, NAME, FILE, EXPIRY_DATE }

/** A document's details as typed. The files are chosen separately (see [validate]). */
data class DocumentForm(
    val category: DocumentCategory? = null,
    val name: String = "",
    val issueDate: LocalDate? = null,
    val expiryDate: LocalDate? = null,
    val issuer: String = "",
    val tags: String = "",
    val notes: String = "",
) : Serializable {
    fun validate(fileCount: Int): Map<DocumentField, FieldError> = buildMap {
        if (category == null) put(DocumentField.CATEGORY, FieldError.REQUIRED)
        if (name.isBlank()) put(DocumentField.NAME, FieldError.REQUIRED)
        if (fileCount < 1) put(DocumentField.FILE, FieldError.FILE_REQUIRED)
        if (issueDate != null && expiryDate != null && expiryDate.isBefore(issueDate)) {
            put(DocumentField.EXPIRY_DATE, FieldError.END_BEFORE_START)
        }
    }

    fun tagList(): List<String> = parseTags(tags)

    fun applyTo(base: Document, updatedAt: Instant) = base.copy(
        category = checkNotNull(category),
        name = name.trim(),
        issueDate = issueDate,
        expiryDate = expiryDate,
        issuer = issuer.trimToNull(),
        tags = tagList(),
        notes = notes.trimToNull(),
        updatedAt = updatedAt,
    )

    companion object {
        /** Comma-separated, trimmed, lower case, without blanks or repeats. */
        fun parseTags(text: String): List<String> =
            text.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()

        fun from(document: Document) = DocumentForm(
            category = document.category,
            name = document.name,
            issueDate = document.issueDate,
            expiryDate = document.expiryDate,
            issuer = document.issuer.orEmpty(),
            tags = document.tags.joinToString(", "),
            notes = document.notes.orEmpty(),
        )
    }
}

enum class PolicyField { PROVIDER, START_DATE, EXPIRY_DATE, PREMIUM }

/** An insurance policy as typed: provider, start and expiry are required. */
data class PolicyForm(
    val provider: String = "",
    val policyNumber: String = "",
    val startDate: LocalDate,
    val expiryDate: LocalDate? = null,
    val premium: String = "",
    val currency: String = Money.DEFAULT_CURRENCY,
    val notes: String = "",
) : Serializable {
    fun validate(): Map<PolicyField, FieldError> = buildMap {
        if (provider.isBlank()) put(PolicyField.PROVIDER, FieldError.REQUIRED)
        when {
            expiryDate == null -> put(PolicyField.EXPIRY_DATE, FieldError.REQUIRED)
            !expiryDate.isAfter(startDate) -> put(PolicyField.EXPIRY_DATE, FieldError.END_BEFORE_START)
        }
        if (premium.isNotBlank()) {
            val money = premiumValue()
            when {
                money == null -> put(PolicyField.PREMIUM, FieldError.INVALID_AMOUNT)
                money.minorUnits == 0L -> put(PolicyField.PREMIUM, FieldError.MUST_BE_POSITIVE)
            }
        }
    }

    fun premiumValue(): Money? = premium.takeIf { it.isNotBlank() }?.let { Numbers.parseMoney(it, currency) }

    fun applyTo(base: InsurancePolicy, updatedAt: Instant) = base.copy(
        provider = provider.trim(),
        policyNumber = policyNumber.trimToNull(),
        startDate = startDate,
        expiryDate = checkNotNull(expiryDate),
        premium = premiumValue(),
        notes = notes.trimToNull(),
        updatedAt = updatedAt,
    )

    companion object {
        /** A new policy starting [today] and running one year: the usual case, editable. */
        fun new(today: LocalDate) = PolicyForm(startDate = today, expiryDate = today.plusYears(1))

        /** The next period of [policy]: same provider and number, starting when it expires. */
        fun renewal(policy: InsurancePolicy) = PolicyForm(
            provider = policy.provider,
            policyNumber = policy.policyNumber.orEmpty(),
            startDate = policy.expiryDate,
            expiryDate = policy.expiryDate.plusYears(1),
            currency = policy.premium?.currency ?: Money.DEFAULT_CURRENCY,
        )

        fun from(policy: InsurancePolicy) = PolicyForm(
            provider = policy.provider,
            policyNumber = policy.policyNumber.orEmpty(),
            startDate = policy.startDate,
            expiryDate = policy.expiryDate,
            premium = policy.premium?.toDecimal()?.toPlainString().orEmpty(),
            currency = policy.premium?.currency ?: Money.DEFAULT_CURRENCY,
            notes = policy.notes.orEmpty(),
        )
    }
}

enum class InspectionField { DATE, RESULT, EXPIRY_DATE, ODOMETER, COST }

/**
 * An ITV inspection as typed. The next due date is typed from the report, never calculated: the app does not know
 * the rules that apply to the vehicle.
 */
data class InspectionForm(
    val date: LocalDate,
    val result: InspectionResult? = InspectionResult.FAVOURABLE,
    val expiryDate: LocalDate? = null,
    val odometer: String = "",
    val station: String = "",
    val advisoryNotes: String = "",
    val cost: String = "",
    val currency: String = Money.DEFAULT_CURRENCY,
    /** How [odometer] is typed: km or miles. */
    val units: UnitSystem = UnitSystem.METRIC,
) : Serializable {
    fun validate(today: LocalDate): Map<InspectionField, FieldError> = buildMap {
        if (date.isAfter(today)) put(InspectionField.DATE, FieldError.DATE_IN_FUTURE)
        if (result == null) put(InspectionField.RESULT, FieldError.REQUIRED)
        if (expiryDate != null && !expiryDate.isAfter(date)) put(InspectionField.EXPIRY_DATE, FieldError.END_BEFORE_START)
        Numbers.distanceError(odometer, units)?.let { put(InspectionField.ODOMETER, it) }
        if (cost.isNotBlank()) {
            val money = Numbers.parseMoney(cost, currency)
            when {
                money == null -> put(InspectionField.COST, FieldError.INVALID_AMOUNT)
                money.minorUnits == 0L -> put(InspectionField.COST, FieldError.MUST_BE_POSITIVE)
            }
        }
    }

    fun odometerValue(): Long? = odometer.takeIf { it.isNotBlank() }?.let { Numbers.parseDistance(it, units) }

    fun applyTo(base: Inspection, updatedAt: Instant) = base.copy(
        date = date,
        result = checkNotNull(result),
        expiryDate = expiryDate,
        odometerM = odometerValue(),
        station = station.trimToNull(),
        advisoryNotes = advisoryNotes.trimToNull(),
        cost = cost.takeIf { it.isNotBlank() }?.let { Numbers.parseMoney(it, currency) },
        updatedAt = updatedAt,
    )

    companion object {
        fun from(inspection: Inspection, units: UnitSystem = UnitSystem.METRIC) = InspectionForm(
            date = inspection.date,
            result = inspection.result,
            expiryDate = inspection.expiryDate,
            odometer = Numbers.distanceInputText(inspection.odometerM, units),
            station = inspection.station.orEmpty(),
            advisoryNotes = inspection.advisoryNotes.orEmpty(),
            cost = inspection.cost?.toDecimal()?.toPlainString().orEmpty(),
            currency = inspection.cost?.currency ?: Money.DEFAULT_CURRENCY,
            units = units,
        )
    }
}
