package app.garage_manager.core.settings

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.Numbers
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals

class UnitSystemTest {
    @Test
    fun metricIsUnchanged() {
        assertEquals(87_412_000, UnitSystem.METRIC.metresFromInput(87_412))
        assertEquals(87_412, UnitSystem.METRIC.metresToDisplay(87_412_000))
        assertEquals(87_412, UnitSystem.METRIC.metresToDisplay(87_411_600)) // a value converted from miles rounds to the km
        assertEquals(24_500, UnitSystem.METRIC.mlFromInput(BigDecimal("24.5")))
        assertEquals(BigDecimal("24.500"), UnitSystem.METRIC.mlToDisplay(24_500))
    }

    @Test
    fun milesAndGallonsConvert() {
        assertEquals(16_093_440, UnitSystem.US.metresFromInput(10_000))
        assertEquals(10_000, UnitSystem.US.metresToDisplay(16_093_440))
        assertEquals(37_854, UnitSystem.US.mlFromInput(BigDecimal("10")))
        assertEquals(BigDecimal("10.000"), UnitSystem.US.mlToDisplay(37_854))
    }

    @Test
    fun typedMilesAndGallonsComeBackUnchanged() {
        for (miles in 0L..200_000L) assertEquals(miles, UnitSystem.US.metresToDisplay(UnitSystem.US.metresFromInput(miles)))
        for (milli in 1L..30_000L) {
            val gallons = BigDecimal.valueOf(milli, 3)
            assertEquals(0, gallons.compareTo(UnitSystem.US.mlToDisplay(UnitSystem.US.mlFromInput(gallons))), "$gallons")
        }
    }

    @Test
    fun typedMilesAreStoredAsMetres() {
        assertEquals(160_934, Numbers.parseDistance("100", UnitSystem.US))
        assertEquals(null, Numbers.distanceError("6213711", UnitSystem.US)) // just under 9 999 999 km
        assertEquals(FieldError.KM_TOO_LARGE, Numbers.distanceError("6213712", UnitSystem.US))
        assertEquals("6214", Numbers.distanceInputText(10_000_000, UnitSystem.US))
    }

    @Test
    fun theDefaultIsMetric() {
        assertEquals(UnitSystem.METRIC, UnitSystem.DEFAULT)
        assertEquals(UnitSystem.METRIC, UnitSystem.fromStorage(null))
        assertEquals(UnitSystem.METRIC, UnitSystem.fromStorage("bogus"))
        assertEquals(UnitSystem.US, UnitSystem.fromStorage("US"))
    }

    @Test
    fun ratesPerKmBecomeRatesPerMile() {
        assertEquals(BigDecimal("0.090"), UnitSystem.METRIC.perKmToDisplay(BigDecimal("0.090")))
        assertEquals(BigDecimal("0.145"), UnitSystem.US.perKmToDisplay(BigDecimal("0.090")))
    }
}
