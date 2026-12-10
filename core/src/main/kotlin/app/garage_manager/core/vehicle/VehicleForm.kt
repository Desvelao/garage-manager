package app.garage_manager.core.vehicle

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.Numbers
import app.garage_manager.core.settings.UnitSystem
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.FuelType
import app.garage_manager.core.model.Transmission
import app.garage_manager.core.model.Vehicle
import app.garage_manager.core.model.VehicleStatus
import app.garage_manager.core.model.VehicleType
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate

enum class VehicleField { NICKNAME, PURCHASE_PRICE, ENGINE_CAPACITY, POWER, INITIAL_ODOMETER }

/** The vehicle form as typed. Numbers stay text until [validate] accepts them. */
data class VehicleForm(
    val nickname: String = "",
    val type: VehicleType = VehicleType.CAR,
    val manufacturer: String = "",
    val model: String = "",
    val trim: String = "",
    val registrationNumber: String = "",
    val vin: String = "",
    val registrationDate: LocalDate? = null,
    val purchaseDate: LocalDate? = null,
    val purchasePrice: String = "",
    val fuelType: FuelType? = null,
    val engineCapacityCc: String = "",
    val powerHp: String = "",
    val transmission: Transmission? = null,
    val color: String = "",
    val notes: String = "",
    val status: VehicleStatus = VehicleStatus.ACTIVE,
    /** Only used when creating a vehicle: becomes its first odometer reading. */
    val initialOdometer: String = "",
    /** The purchase price's currency. */
    val currency: String = Money.DEFAULT_CURRENCY,
    /** How [initialOdometer] is typed: km or miles. */
    val units: UnitSystem = UnitSystem.METRIC,
) : Serializable {
    fun validate(): Map<VehicleField, FieldError> = buildMap {
        if (nickname.isBlank()) put(VehicleField.NICKNAME, FieldError.REQUIRED)
        if (purchasePrice.isNotBlank() && Numbers.parseMoney(purchasePrice, currency) == null) {
            put(VehicleField.PURCHASE_PRICE, FieldError.INVALID_AMOUNT)
        }
        if (!isOptionalInt(engineCapacityCc)) put(VehicleField.ENGINE_CAPACITY, FieldError.INVALID_NUMBER)
        if (!isOptionalInt(powerHp)) put(VehicleField.POWER, FieldError.INVALID_NUMBER)
        Numbers.distanceError(initialOdometer, units)?.let { put(VehicleField.INITIAL_ODOMETER, it) }
    }

    /** The parsed starting mileage, or null when left empty. Call after [validate] passes. */
    fun initialM(): Long? = initialOdometer.takeIf { it.isNotBlank() }?.let { Numbers.parseDistance(it, units) }

    /** Builds the vehicle. Call only after [validate] returned no errors. */
    fun toVehicle(id: String, createdAt: Instant, updatedAt: Instant) = Vehicle(
        id = id,
        nickname = nickname.trim(),
        type = type,
        manufacturer = manufacturer.clean(),
        model = model.clean(),
        trim = trim.clean(),
        registrationNumber = registrationNumber.clean()?.uppercase(),
        vin = vin.clean()?.uppercase(),
        registrationDate = registrationDate,
        purchaseDate = purchaseDate,
        purchasePrice = purchasePrice.takeIf { it.isNotBlank() }?.let { Numbers.parseMoney(it, currency) },
        fuelType = fuelType,
        engineCapacityCc = engineCapacityCc.toOptionalInt(),
        powerHp = powerHp.toOptionalInt(),
        transmission = transmission,
        color = color.clean(),
        notes = notes.clean(),
        status = status,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    companion object {
        /** The form for editing an existing vehicle. */
        fun from(vehicle: Vehicle, units: UnitSystem = UnitSystem.METRIC) = VehicleForm(
            nickname = vehicle.nickname,
            type = vehicle.type,
            manufacturer = vehicle.manufacturer.orEmpty(),
            model = vehicle.model.orEmpty(),
            trim = vehicle.trim.orEmpty(),
            registrationNumber = vehicle.registrationNumber.orEmpty(),
            vin = vehicle.vin.orEmpty(),
            registrationDate = vehicle.registrationDate,
            purchaseDate = vehicle.purchaseDate,
            purchasePrice = vehicle.purchasePrice?.toDecimal()?.toPlainString().orEmpty(),
            fuelType = vehicle.fuelType,
            engineCapacityCc = vehicle.engineCapacityCc?.toString().orEmpty(),
            powerHp = vehicle.powerHp?.toString().orEmpty(),
            transmission = vehicle.transmission,
            color = vehicle.color.orEmpty(),
            notes = vehicle.notes.orEmpty(),
            status = vehicle.status,
            currency = vehicle.purchasePrice?.currency ?: Money.DEFAULT_CURRENCY,
            units = units,
        )
    }
}

private fun String.clean(): String? = trim().ifEmpty { null }

private fun String.toOptionalInt(): Int? =
    takeIf { it.isNotBlank() }?.let(Numbers::parseWholeNumber)?.takeIf { it <= Int.MAX_VALUE }?.toInt()

private fun isOptionalInt(text: String): Boolean = text.isBlank() || text.toOptionalInt() != null
