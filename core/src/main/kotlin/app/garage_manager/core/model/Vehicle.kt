package app.garage_manager.core.model

import java.time.Instant
import java.time.LocalDate

enum class VehicleType { CAR, MOTORCYCLE, VAN, OTHER }

enum class FuelType { PETROL, DIESEL, HYBRID, PLUG_IN_HYBRID, ELECTRIC, LPG, CNG, OTHER }

enum class Transmission { MANUAL, AUTOMATIC }

enum class VehicleStatus { ACTIVE, SOLD, ARCHIVED }

/** A vehicle. Its current mileage is not stored here: it is the latest [OdometerReading]. */
data class Vehicle(
    val id: String,
    val nickname: String,
    val type: VehicleType,
    val manufacturer: String? = null,
    val model: String? = null,
    /** The trim or version name, e.g. "FR" or "1.0 TSI Style". */
    val trim: String? = null,
    val registrationNumber: String? = null,
    val vin: String? = null,
    val registrationDate: LocalDate? = null,
    val purchaseDate: LocalDate? = null,
    val purchasePrice: Money? = null,
    val fuelType: FuelType? = null,
    val engineCapacityCc: Int? = null,
    val powerHp: Int? = null,
    val transmission: Transmission? = null,
    val color: String? = null,
    val notes: String? = null,
    val status: VehicleStatus = VehicleStatus.ACTIVE,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    /** "Seat Ibiza FR", or null when make, model and trim are all empty. */
    val displayName: String?
        get() = listOfNotNull(manufacturer, model, trim).joinToString(" ").ifBlank { null }
}

/** A vehicle with its latest odometer value, or null when it has no readings. */
data class VehicleSummary(val vehicle: Vehicle, val currentOdometerM: Long?)
