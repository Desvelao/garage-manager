package app.garage_manager.core.fuel

import app.garage_manager.core.model.FuelType
import app.garage_manager.core.settings.UnitSystem
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * What a fill-up is measured in. Stored quantities are thousandths of the canonical unit (mL, Wh, g) and prices are
 * millionths of the currency per canonical unit (litre, kWh, kg). [LIQUID] is shown in litres or US gallons, following
 * the [UnitSystem]; [KWH] and [KG] are the same in every system.
 */
enum class EnergyUnit {
    LIQUID,
    KWH,
    KG,
    ;

    /** A typed quantity (litres or gallons, kWh, kg) as stored thousandths. */
    fun milliFromInput(value: BigDecimal, units: UnitSystem): Long = when (this) {
        LIQUID -> units.mlFromInput(value)
        else -> value.movePointRight(3).setScale(0, RoundingMode.HALF_UP).longValueExact()
    }

    /** Stored thousandths as the quantity to show, three decimals. */
    fun milliToDisplay(milli: Long, units: UnitSystem): BigDecimal = when (this) {
        LIQUID -> units.mlToDisplay(milli)
        else -> BigDecimal.valueOf(milli, 3)
    }

    /** Thousandths of the canonical unit in one display unit (1000 for a litre, 3785.41 for a US gallon). */
    fun milliPerDisplayUnit(units: UnitSystem): BigDecimal = if (this == LIQUID) units.mlPerVolumeUnit else BigDecimal(1000)

    /** A typed price per display unit as stored millionths per canonical unit. */
    fun priceMicroFromInput(price: BigDecimal, units: UnitSystem): Long =
        price.movePointRight(9).divide(milliPerDisplayUnit(units), 0, RoundingMode.HALF_UP).longValueExact()

    /** A stored price as the price per display unit, three decimals. */
    fun priceMicroToDisplay(micro: Long, units: UnitSystem): BigDecimal =
        BigDecimal.valueOf(micro).multiply(milliPerDisplayUnit(units)).movePointLeft(9).setScale(3, RoundingMode.HALF_UP)

    /** A price per canonical unit (e.g. an average per litre) as the price per display unit, three decimals. */
    fun priceToDisplay(perCanonical: BigDecimal, units: UnitSystem): BigDecimal =
        perCanonical.multiply(milliPerDisplayUnit(units)).movePointLeft(3).setScale(3, RoundingMode.HALF_UP)

    /**
     * Consumption over [quantityMilli] used for [distanceM], in the display form: L/100 km or mpg (US) for liquids,
     * kWh or kg per 100 km (per 100 mi in US) otherwise. Null when the distance or quantity is not positive.
     */
    fun consumption(quantityMilli: Long, distanceM: Long, units: UnitSystem): BigDecimal? {
        if (quantityMilli <= 0 || distanceM <= 0) return null
        val distance = BigDecimal.valueOf(distanceM).divide(units.metresPerDistanceUnit, 10, RoundingMode.HALF_UP)
        val quantity = BigDecimal.valueOf(quantityMilli).divide(milliPerDisplayUnit(units), 10, RoundingMode.HALF_UP)
        return if (this == LIQUID && units == UnitSystem.US) {
            distance.divide(quantity, 1, RoundingMode.HALF_UP)
        } else {
            quantity.multiply(BigDecimal(100)).divide(distance, 1, RoundingMode.HALF_UP)
        }
    }

    /** Whether a higher [consumption] value is better (mpg), rather than worse (per 100 km). */
    fun higherIsBetter(units: UnitSystem): Boolean = this == LIQUID && units == UnitSystem.US
}

/** The unit a fill-up of this fuel is measured in; no type means a liquid. */
fun FuelType?.unit(): EnergyUnit = when (this) {
    FuelType.ELECTRIC -> EnergyUnit.KWH
    FuelType.CNG -> EnergyUnit.KG
    else -> EnergyUnit.LIQUID
}

/** Every energy a fill-up can be (hybrid and plug-in hybrid are kinds of vehicle, not of energy). */
val FILL_UP_TYPES: List<FuelType> =
    listOf(FuelType.PETROL, FuelType.DIESEL, FuelType.ELECTRIC, FuelType.LPG, FuelType.CNG, FuelType.OTHER)

/** The fill-up types a vehicle of this fuel type can log, most usual first. */
fun FuelType?.fillUpTypes(): List<FuelType> = when (this) {
    FuelType.PETROL -> listOf(FuelType.PETROL)
    FuelType.DIESEL -> listOf(FuelType.DIESEL)
    FuelType.ELECTRIC -> listOf(FuelType.ELECTRIC)
    FuelType.HYBRID -> listOf(FuelType.PETROL, FuelType.DIESEL)
    FuelType.PLUG_IN_HYBRID -> listOf(FuelType.PETROL, FuelType.DIESEL, FuelType.ELECTRIC)
    FuelType.LPG -> listOf(FuelType.LPG, FuelType.PETROL)
    FuelType.CNG -> listOf(FuelType.CNG, FuelType.PETROL)
    FuelType.OTHER, null -> FILL_UP_TYPES
}

/** The type a new fill-up starts with: the vehicle's usual energy, or none when the vehicle does not say. */
fun FuelType?.defaultFillUpType(): FuelType? = when (this) {
    FuelType.OTHER, null -> null
    else -> fillUpTypes().first()
}
