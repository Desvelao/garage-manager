package app.garage_manager.core.model

import java.time.Instant
import java.time.LocalDate

/** An insurance policy. [premium] is what the period costs; it appears in the expenses as INSURANCE. */
data class InsurancePolicy(
    val id: String,
    val vehicleId: String,
    val provider: String,
    val policyNumber: String? = null,
    val startDate: LocalDate,
    val expiryDate: LocalDate,
    val premium: Money? = null,
    val notes: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
)

enum class InspectionResult { FAVOURABLE, FAVOURABLE_WITH_DEFECTS, UNFAVOURABLE, NEGATIVE }

/**
 * A roadworthiness inspection (ITV). [expiryDate] is always what the user entered from the inspection report: the
 * app never calculates ITV deadlines. [odometerReadingId] is the reading created when [odometerM] is given.
 */
data class Inspection(
    val id: String,
    val vehicleId: String,
    val date: LocalDate,
    val result: InspectionResult,
    val expiryDate: LocalDate? = null,
    val odometerM: Long? = null,
    val station: String? = null,
    val advisoryNotes: String? = null,
    val cost: Money? = null,
    val odometerReadingId: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
)
