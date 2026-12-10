package app.garage_manager.core.model

import java.time.Instant
import java.time.LocalDate

/**
 * Where a reading came from. FUEL, MAINTENANCE and INSPECTION readings belong to a fill-up, service record or ITV
 * inspection and change with it.
 */
enum class OdometerSource { INITIAL, MANUAL, FUEL, MAINTENANCE, INSPECTION }

data class OdometerReading(
    val id: String,
    val vehicleId: String,
    val date: LocalDate,
    val odometerM: Long,
    val source: OdometerSource,
    val notes: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    /** Typed by hand (the first or a later manual reading). The others belong to a fill-up, service or inspection and
     * change only through that record. */
    val isEditable: Boolean get() = source == OdometerSource.INITIAL || source == OdometerSource.MANUAL
}
