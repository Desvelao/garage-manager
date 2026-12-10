package app.garage_manager.core.fuel

import app.garage_manager.core.model.FuelRecord
import app.garage_manager.core.model.FuelType
import app.garage_manager.core.model.Money
import app.garage_manager.core.settings.UnitSystem
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FuelStatsTest {
    private fun fill(
        id: String,
        date: String,
        km: Long,
        litres: Long,
        cents: Long,
        full: Boolean = true,
        currency: String = "EUR",
        type: FuelType? = null,
    ) = FuelRecord(
        id = id, vehicleId = "v", date = LocalDate.parse(date), odometerM = km * 1000, volumeMl = litres * 1000,
        pricePerUnitMicro = 1_500_000, total = Money(cents, currency), fuelType = type, fullTank = full,
        createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
    )

    private fun FuelSummary.liquid() = byUnit.getValue(EnergyUnit.LIQUID)
    private fun FuelSummary.average() = byUnit[EnergyUnit.LIQUID]?.average(EnergyUnit.LIQUID)

    @Test
    fun aPlugInHybridsChargesAndFillsAreSeparateChains() {
        val summary = FuelStats.summarize(
            listOf(
                fill("p1", "2026-11-01", 10_000, 40, 6_000, type = FuelType.PETROL),
                fill("e1", "2026-11-02", 10_050, 10, 300, type = FuelType.ELECTRIC),
                fill("e2", "2026-11-05", 10_150, 15, 450, type = FuelType.ELECTRIC), // 15 kWh / 100 km
                fill("p2", "2026-11-20", 11_000, 50, 7_500, type = FuelType.PETROL), // 50 L / 1000 km
            ),
            preferred = EnergyUnit.LIQUID,
        )
        assertEquals(Consumption.Measured(50_000, 1_000_000, EnergyUnit.LIQUID), summary.consumption["p2"])
        assertEquals(Consumption.Measured(15_000, 100_000, EnergyUnit.KWH), summary.consumption["e2"])
        assertEquals(listOf(EnergyUnit.LIQUID, EnergyUnit.KWH), summary.byUnit.keys.toList())
        assertEquals(BigDecimal("5.0"), summary.average())
        assertEquals(BigDecimal("15.0"), summary.byUnit.getValue(EnergyUnit.KWH).average(EnergyUnit.KWH))
        assertEquals(EnergyUnit.LIQUID, summary.primary)
        // €75.00 / 1000 km + €4.50 / 100 km
        assertEquals(BigDecimal("0.120000"), summary.costPerKm)
    }

    @Test
    fun averagesInMilesAndGallonsAreRoundedOnlyOnce() {
        // Found on the emulator: two fills typed at $3.459/gal showed an average of 3.460, and a cost per mile one cent
        // off, because the per-litre and per-km figures were rounded to three decimals before converting.
        val gallon = UnitSystem.US.mlFromInput(BigDecimal("10")) // 37 854 mL
        val price = EnergyUnit.LIQUID.priceMicroFromInput(BigDecimal("3.459"), UnitSystem.US)
        val records = listOf(
            fill("a", "2026-12-05", 0, 0, 3_459)
                .copy(odometerM = UnitSystem.US.metresFromInput(20_000), volumeMl = gallon, pricePerUnitMicro = price),
            fill("b", "2026-12-05", 0, 0, 3_459)
                .copy(odometerM = UnitSystem.US.metresFromInput(20_300), volumeMl = gallon, pricePerUnitMicro = price),
        )
        val liquid = FuelStats.summarize(records).liquid()
        assertEquals(BigDecimal("3.459"), EnergyUnit.LIQUID.priceToDisplay(checkNotNull(liquid.averagePricePerUnit), UnitSystem.US))
        // €34.59 over exactly 300 mi = €0.1153 per mile.
        assertEquals(BigDecimal("0.115"), UnitSystem.US.perKmToDisplay(checkNotNull(liquid.costPerKm)))
        assertEquals(BigDecimal("30.0"), liquid.average(EnergyUnit.LIQUID, UnitSystem.US))
    }

    @Test
    fun aShortStretchInMilesIsMeasuredExactly() {
        // Found on the emulator while odometers were whole km: 15 kWh over 50 typed miles showed 30.2 kWh/100 mi.
        fun charge(id: String, miles: Long, kwh: Long) =
            fill(id, "2026-12-05", 0, kwh, 300, type = FuelType.ELECTRIC).copy(odometerM = UnitSystem.US.metresFromInput(miles))
        val summary = FuelStats.summarize(listOf(charge("a", 10_000, 20), charge("b", 10_050, 15)))
        assertEquals(BigDecimal("30.0"), summary.byUnit.getValue(EnergyUnit.KWH).average(EnergyUnit.KWH, UnitSystem.US))
    }

    @Test
    fun theHeadlineUnitIsAMeasuredOne() {
        val records = listOf(
            fill("p1", "2026-11-01", 10_000, 40, 6_000, type = FuelType.PETROL),
            fill("e1", "2026-11-02", 10_050, 10, 300, type = FuelType.ELECTRIC),
            fill("e2", "2026-11-05", 10_150, 15, 450, type = FuelType.ELECTRIC),
        )
        assertEquals(EnergyUnit.KWH, FuelStats.summarize(records, preferred = EnergyUnit.LIQUID).primary)
        assertNull(FuelStats.summarize(emptyList()).primary)
    }

    @Test
    fun fullToFullGivesAMeasurement() {
        val summary = FuelStats.summarize(
            listOf(
                fill("a", "2026-11-01", 10_000, 40, 6_000),
                fill("b", "2026-11-15", 10_700, 42, 6_300),
            ),
        )
        assertEquals(Consumption.NoStartingPoint, summary.consumption["a"])
        assertEquals(Consumption.Measured(42_000, 700_000, EnergyUnit.LIQUID), summary.consumption["b"])
        assertEquals(BigDecimal("6.0"), summary.average())
        assertEquals(BigDecimal("0.090000"), summary.costPerKm) // €63.00 / 700 km
        assertEquals(700_000, summary.liquid().measuredDistanceM)
    }

    @Test
    fun partialFillsAreCountedWhenTheNextFullTankCloses() {
        val summary = FuelStats.summarize(
            listOf(
                fill("a", "2026-11-01", 10_000, 40, 6_000),
                fill("b", "2026-11-08", 10_300, 20, 3_000, full = false),
                fill("c", "2026-11-15", 10_800, 25, 3_750),
            ),
        )
        assertEquals(Consumption.CountedInNextFullTank, summary.consumption["b"])
        // (20 + 25) L / 800 km = 5.625 → 5.6
        assertEquals(Consumption.Measured(45_000, 800_000, EnergyUnit.LIQUID), summary.consumption["c"])
    }

    @Test
    fun anOpenPartialFillIsNeverANumber() {
        val summary = FuelStats.summarize(
            listOf(
                fill("a", "2026-11-01", 10_000, 40, 6_000),
                fill("b", "2026-11-08", 10_300, 20, 3_000, full = false),
            ),
        )
        assertEquals(Consumption.WaitingForFullTank, summary.consumption["b"])
        assertNull(summary.average())
        assertNull(summary.costPerKm)
    }

    @Test
    fun partialFillsBeforeTheFirstFullTankHaveNoStartingPoint() {
        val summary = FuelStats.summarize(
            listOf(
                fill("a", "2026-10-20", 9_800, 10, 1_500, full = false),
                fill("b", "2026-11-01", 10_000, 40, 6_000),
            ),
        )
        assertEquals(Consumption.NoStartingPoint, summary.consumption["a"])
        assertEquals(Consumption.NoStartingPoint, summary.consumption["b"])
    }

    @Test
    fun orderComesFromTheOdometerNotTheInputOrder() {
        val summary = FuelStats.summarize(
            listOf(
                fill("b", "2026-11-15", 10_700, 42, 6_300),
                fill("a", "2026-11-01", 10_000, 40, 6_000),
            ),
        )
        assertEquals(Consumption.Measured(42_000, 700_000, EnergyUnit.LIQUID), summary.consumption["b"])
    }

    @Test
    fun aZeroDistanceStretchIsNotMeasured() {
        val summary = FuelStats.summarize(
            listOf(
                fill("a", "2026-11-01", 10_000, 40, 6_000),
                fill("b", "2026-11-02", 10_000, 5, 750),
            ),
        )
        assertEquals(Consumption.InvalidDistance, summary.consumption["b"])
        assertNull(summary.average())
    }

    @Test
    fun averageAcrossStretchesIsWeightedByDistance() {
        val summary = FuelStats.summarize(
            listOf(
                fill("a", "2026-10-01", 10_000, 40, 6_000),
                fill("b", "2026-10-15", 10_500, 30, 4_500), // 6.0 over 500 km
                fill("c", "2026-11-01", 11_500, 50, 7_500), // 5.0 over 1000 km
            ),
        )
        assertEquals(BigDecimal("5.3"), summary.average()) // 80 L / 1500 km = 5.33
    }

    @Test
    fun averagePriceIsWeightedByVolume() {
        val summary = FuelStats.summarize(
            listOf(
                fill("a", "2026-11-01", 10_000, 10, 1_500), // 1.50 /L
                fill("b", "2026-11-15", 10_700, 30, 4_800), // 1.60 /L
            ),
        )
        assertEquals(BigDecimal("1.575000"), summary.liquid().averagePricePerUnit) // 63.00 / 40
    }

    @Test
    fun costsInAnotherCurrencyAreNeverMixedIn() {
        val summary = FuelStats.summarize(
            listOf(
                fill("a", "2026-11-01", 10_000, 40, 6_000),
                fill("b", "2026-11-15", 10_700, 42, 6_300), // EUR stretch: 700 km, €63.00
                fill("c", "2026-11-20", 11_200, 30, 9_000, currency = "USD"), // USD stretch: 500 km
            ),
        )
        // Consumption still uses every fill-up: 72 L / 1200 km = 6.0.
        assertEquals(BigDecimal("6.0"), summary.average())
        assertEquals(1_200_000, summary.liquid().measuredDistanceM)
        assertEquals(BigDecimal("0.090000"), summary.costPerKm) // only the EUR stretch: €63.00 / 700 km
        assertEquals(BigDecimal("1.500000"), summary.liquid().averagePricePerUnit) // €123.00 / 82 L; the USD fill (3.00/L) left out
        assertEquals(BigDecimal("3.000000"), FuelStats.summarize(listOf(fill("x", "2026-11-20", 1, 30, 9_000, currency = "USD")), "USD").liquid().averagePricePerUnit)
    }

    @Test
    fun consumptionPointsFollowTheOdometerAndSkipUnmeasuredFills() {
        val points = FuelStats.consumptionPoints(
            listOf(
                fill("c", "2026-11-20", 11_500, 50, 7_500), // 5.0 over 1000 km
                fill("a", "2026-10-01", 10_000, 40, 6_000),
                fill("p", "2026-10-08", 10_200, 10, 1_500, full = false),
                fill("b", "2026-10-15", 10_500, 20, 3_000), // (10 + 20) L over 500 km = 6.0
            ),
        )
        assertEquals(
            listOf(LocalDate.parse("2026-10-15") to BigDecimal("6.0"), LocalDate.parse("2026-11-20") to BigDecimal("5.0")),
            points.getValue(EnergyUnit.LIQUID).map { (date, m) -> date to m.value() },
        )
    }

    @Test
    fun spentCountsBothEndsOfThePeriod() {
        val records = listOf(
            fill("a", "2026-11-30", 1, 1, 1_000),
            fill("b", "2026-12-01", 2, 1, 2_000),
            fill("c", "2026-12-31", 3, 1, 4_000),
            fill("d", "2027-01-01", 4, 1, 8_000),
        )
        assertEquals(Money(6_000), FuelStats.spent(records, LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31")))
    }
}
