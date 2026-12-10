package app.garage_manager.core.fuel

import app.garage_manager.core.model.FuelType
import app.garage_manager.core.settings.UnitSystem
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EnergyUnitTest {
    @Test
    fun theUnitFollowsTheFuelType() {
        assertEquals(EnergyUnit.KWH, FuelType.ELECTRIC.unit())
        assertEquals(EnergyUnit.KG, FuelType.CNG.unit())
        listOf(null, FuelType.PETROL, FuelType.DIESEL, FuelType.LPG, FuelType.HYBRID, FuelType.PLUG_IN_HYBRID, FuelType.OTHER)
            .forEach { assertEquals(EnergyUnit.LIQUID, it.unit(), "$it") }
    }

    @Test
    fun aVehicleOffersItsOwnFuelOrTheOnesThatWorkWithIt() {
        assertEquals(listOf(FuelType.PETROL), FuelType.PETROL.fillUpTypes())
        assertEquals(listOf(FuelType.DIESEL), FuelType.DIESEL.fillUpTypes())
        assertEquals(listOf(FuelType.ELECTRIC), FuelType.ELECTRIC.fillUpTypes())
        assertEquals(listOf(FuelType.PETROL, FuelType.DIESEL), FuelType.HYBRID.fillUpTypes())
        assertEquals(listOf(FuelType.PETROL, FuelType.DIESEL, FuelType.ELECTRIC), FuelType.PLUG_IN_HYBRID.fillUpTypes())
        assertEquals(listOf(FuelType.LPG, FuelType.PETROL), FuelType.LPG.fillUpTypes())
        assertEquals(listOf(FuelType.CNG, FuelType.PETROL), FuelType.CNG.fillUpTypes())
        assertEquals(FILL_UP_TYPES, FuelType.OTHER.fillUpTypes())
        assertEquals(FILL_UP_TYPES, (null as FuelType?).fillUpTypes())
        FuelType.entries.forEach { type ->
            assertFalse(FuelType.HYBRID in type.fillUpTypes() || FuelType.PLUG_IN_HYBRID in type.fillUpTypes(), "$type")
        }
    }

    @Test
    fun aNewFillUpStartsWithTheVehiclesUsualEnergy() {
        assertEquals(FuelType.PETROL, FuelType.PLUG_IN_HYBRID.defaultFillUpType())
        assertEquals(FuelType.ELECTRIC, FuelType.ELECTRIC.defaultFillUpType())
        assertEquals(FuelType.LPG, FuelType.LPG.defaultFillUpType())
        assertNull(FuelType.OTHER.defaultFillUpType())
        assertNull((null as FuelType?).defaultFillUpType())
    }

    @Test
    fun consumptionIsShownInTheUsersUnits() {
        // 60 L over 1000 km.
        assertEquals(BigDecimal("6.0"), EnergyUnit.LIQUID.consumption(60_000, 1_000_000, UnitSystem.METRIC))
        assertEquals(BigDecimal("39.2"), EnergyUnit.LIQUID.consumption(60_000, 1_000_000, UnitSystem.US)) // 235.215 / 6.0
        // 15 kWh over 100 km is 24.1 kWh per 100 mi.
        assertEquals(BigDecimal("15.0"), EnergyUnit.KWH.consumption(15_000, 100_000, UnitSystem.METRIC))
        assertEquals(BigDecimal("24.1"), EnergyUnit.KWH.consumption(15_000, 100_000, UnitSystem.US))
        assertEquals(BigDecimal("4.0"), EnergyUnit.KG.consumption(4_000, 100_000, UnitSystem.METRIC))
        assertNull(EnergyUnit.LIQUID.consumption(0, 100, UnitSystem.METRIC))
        assertNull(EnergyUnit.LIQUID.consumption(100, 0, UnitSystem.US))
        assertTrue(EnergyUnit.LIQUID.higherIsBetter(UnitSystem.US))
        assertFalse(EnergyUnit.KWH.higherIsBetter(UnitSystem.US))
    }

    @Test
    fun pricesConvertBetweenGallonsAndLitres() {
        assertEquals(1_559_000, EnergyUnit.LIQUID.priceMicroFromInput(BigDecimal("1.559"), UnitSystem.METRIC))
        assertEquals(BigDecimal("1.559"), EnergyUnit.LIQUID.priceMicroToDisplay(1_559_000, UnitSystem.METRIC))
        assertEquals(250_000, EnergyUnit.KWH.priceMicroFromInput(BigDecimal("0.25"), UnitSystem.US))
        // Every price per gallon up to $9.999 comes back unchanged.
        for (milli in 1..9_999) {
            val price = BigDecimal.valueOf(milli.toLong(), 3)
            val stored = EnergyUnit.LIQUID.priceMicroFromInput(price, UnitSystem.US)
            assertEquals(0, price.compareTo(EnergyUnit.LIQUID.priceMicroToDisplay(stored, UnitSystem.US)), "$price")
        }
    }
}
