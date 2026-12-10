package app.garage_manager.core.settings

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * How distances and liquid volumes are typed and shown. Everything is stored metric (metres, mL); this only converts at
 * the edges. [US]: miles, US gallons and mpg.
 */
enum class UnitSystem {
    METRIC,
    US,
    ;

    /** A typed whole distance in this system (km or miles) as metres, the stored unit. */
    fun metresFromInput(value: Long): Long =
        BigDecimal.valueOf(value).multiply(metresPerDistanceUnit).setScale(0, RoundingMode.HALF_UP).longValueExact()

    /** Stored metres as a whole number of km or miles. A metre is far below half a mile, so typed values come back. */
    fun metresToDisplay(metres: Long): Long =
        BigDecimal.valueOf(metres).divide(metresPerDistanceUnit, 0, RoundingMode.HALF_UP).longValueExact()

    /** A typed liquid volume (litres or US gallons) as whole millilitres. */
    fun mlFromInput(volume: BigDecimal): Long = when (this) {
        METRIC -> volume.movePointRight(3)
        US -> volume.multiply(ML_PER_US_GALLON)
    }.setScale(0, RoundingMode.HALF_UP).longValueExact()

    /** Stored millilitres as litres or US gallons, three decimals. 0.001 gal is 3.785 mL, so typed values come back. */
    fun mlToDisplay(ml: Long): BigDecimal = when (this) {
        METRIC -> BigDecimal.valueOf(ml, 3)
        US -> BigDecimal.valueOf(ml).divide(ML_PER_US_GALLON, 3, RoundingMode.HALF_UP)
    }

    /** Millilitres in one display volume unit (litre or US gallon). */
    val mlPerVolumeUnit: BigDecimal get() = if (this == METRIC) BigDecimal(1000) else ML_PER_US_GALLON

    /** Metres in one display distance unit (km or mile). */
    val metresPerDistanceUnit: BigDecimal get() = if (this == METRIC) METRES_PER_KM else METRES_PER_MILE

    /** An amount per km (e.g. a cost per km) as the amount per km or per mile, three decimals. */
    fun perKmToDisplay(perKm: BigDecimal): BigDecimal =
        perKm.multiply(metresPerDistanceUnit).movePointLeft(3).setScale(3, RoundingMode.HALF_UP)

    companion object {
        val METRES_PER_KM = BigDecimal(1000)
        val METRES_PER_MILE = BigDecimal("1609.344")
        val ML_PER_US_GALLON = BigDecimal("3785.411784")

        /** The default before the user chooses. */
        val DEFAULT = METRIC

        /** Reads a stored value; missing or unknown falls back to [DEFAULT]. */
        fun fromStorage(value: String?): UnitSystem = entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}
