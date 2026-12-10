package app.garage_manager.core.model

import java.time.Instant
import java.time.LocalDate

enum class MaintenanceCategory {
    ENGINE_OIL,
    OIL_FILTER,
    AIR_FILTER,
    FUEL_FILTER,
    CABIN_FILTER,
    BRAKE_PADS,
    BRAKE_DISCS,
    TIRES,
    BATTERY,
    TIMING_BELT,
    COOLANT,
    BRAKE_FLUID,
    TRANSMISSION_OIL,
    AIR_CONDITIONING,
    GENERAL_INSPECTION,
    REPAIR,
    OTHER,
}

/**
 * Work done on a vehicle. [nextDueDate] / [nextDueM] are the user's own "next service" values: when set on the
 * latest record of a category they take precedence over the schedule. [odometerReadingId] is the reading this record
 * created when it has an odometer value.
 */
data class MaintenanceRecord(
    val id: String,
    val vehicleId: String,
    val category: MaintenanceCategory,
    val description: String? = null,
    val date: LocalDate,
    val odometerM: Long? = null,
    val workshop: String? = null,
    val cost: Money? = null,
    val parts: String? = null,
    val nextDueDate: LocalDate? = null,
    val nextDueM: Long? = null,
    val notes: String? = null,
    val odometerReadingId: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/**
 * A user-defined schedule: service [category] every [intervalMonths], every [intervalM], or both (whichever comes
 * first). The intervals always come from the user (their manual or workshop), never from the app.
 */
data class MaintenanceRule(
    val id: String,
    val vehicleId: String,
    val category: MaintenanceCategory,
    /** Optional label, e.g. for OTHER ("Chain lubrication"). */
    val name: String? = null,
    val intervalMonths: Int? = null,
    val intervalM: Long? = null,
    val notes: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
)
