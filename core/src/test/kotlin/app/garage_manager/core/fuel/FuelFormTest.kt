package app.garage_manager.core.fuel

import app.garage_manager.core.common.FieldError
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

class FuelFormTest {
    private val today = LocalDate.parse("2026-12-03")
    private fun form(litres: String = "24,50", price: String = "", total: String = "") =
        FuelForm(date = today, odometer = "87.804", quantity = litres, pricePerUnit = price, total = total)

    @Test
    fun totalIsCalculatedFromLitresAndPrice() {
        // 24.50 × 1.559 = 38.1955 → €38.20
        assertEquals(FuelFigures(87_804_000, 24_500, 1_559_000, Money(3_820)), form(price = "1,559").figures())
    }

    @Test
    fun priceIsCalculatedFromLitresAndTotal() {
        // 38.20 / 24.50 = 1.5591836… → 1.559184
        assertEquals(1_559_184, form(total = "38,20").figures()?.pricePerUnitMicro)
    }

    @Test
    fun bothTypedAreKeptAsGiven() {
        val figures = form(price = "1.559", total = "38.19").figures()!!
        assertEquals(1_559_000, figures.pricePerUnitMicro)
        assertEquals(Money(3_819), figures.total)
    }

    @Test
    fun litresAcceptThreeDecimals() = assertEquals(40_123, form(litres = "40.123", price = "1.5").figures()?.volumeMl)

    @Test
    fun previewShowsTheCalculatedTotal() {
        assertEquals(Money(3_820), form(price = "1.559").previewTotal())
        assertEquals(BigDecimal("1.559"), form(total = "38.20").previewPricePerUnit())
        assertNull(form(litres = "").previewTotal())
    }

    @Test
    fun missingAndBadFieldsAreReported() {
        assertEquals(
            mapOf(
                FuelField.ODOMETER to FieldError.REQUIRED,
                FuelField.QUANTITY to FieldError.REQUIRED,
                FuelField.PRICE_PER_UNIT to FieldError.PRICE_OR_TOTAL_REQUIRED,
            ),
            FuelForm(date = today).validate(today),
        )
        assertEquals(
            mapOf(
                FuelField.DATE to FieldError.DATE_IN_FUTURE,
                FuelField.QUANTITY to FieldError.MUST_BE_POSITIVE,
                FuelField.TOTAL to FieldError.INVALID_AMOUNT,
            ),
            FuelForm(date = today.plusDays(1), odometer = "1", quantity = "0", total = "12,3,4").validate(today),
        )
    }

    @Test
    fun editingRoundTrips() {
        val record = FuelRecord(
            id = "f", vehicleId = "v", date = today, odometerM = 87_804_000, volumeMl = 24_500, pricePerUnitMicro = 1_559_000,
            total = Money(3_820), fullTank = false, station = "Km 12", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
        )
        val form = FuelForm.from(record)
        assertEquals("24.5", form.quantity)
        assertEquals("1.559", form.pricePerUnit)
        assertEquals("38.20", form.total)
        assertEquals(FuelFigures(87_804_000, 24_500, 1_559_000, Money(3_820)), form.figures())
    }

    @Test
    fun usGallonsAndMilesAreStoredMetric() {
        val us = FuelForm(date = today, odometer = "10,000", quantity = "10", pricePerUnit = "3.459", units = UnitSystem.US)
        // 10 000 mi = 16 093 440 m; 10 gal = 37 854 mL; $3.459/gal = 0.913771…/L; 10 × 3.459 = 34.59.
        assertEquals(FuelFigures(16_093_440, 37_854, 913_771, Money(3_459)), us.figures())
    }

    @Test
    fun aUsPricePerGallonComesBackUnchanged() {
        val figures = FuelForm(date = today, odometer = "54321", quantity = "12.345", pricePerUnit = "3.459", units = UnitSystem.US)
            .figures()!!
        val record = FuelRecord(
            id = "f", vehicleId = "v", date = today, odometerM = figures.odometerM, volumeMl = figures.volumeMl,
            pricePerUnitMicro = figures.pricePerUnitMicro, total = figures.total, fullTank = true,
            createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
        )
        val back = FuelForm.from(record, UnitSystem.US)
        assertEquals("54321", back.odometer)
        assertEquals("12.345", back.quantity)
        assertEquals("3.459", back.pricePerUnit)
    }

    @Test
    fun electricIsInKwhWhateverTheUnitSystem() {
        val charge = FuelForm(
            date = today, odometer = "100", quantity = "42,5", pricePerUnit = "0,25", fuelType = FuelType.ELECTRIC,
            units = UnitSystem.US,
        )
        assertEquals(EnergyUnit.KWH, charge.unit)
        // 42.5 kWh = 42 500 Wh at €0.25/kWh; 100 mi = 160 934 m.
        assertEquals(FuelFigures(160_934, 42_500, 250_000, Money(1_063)), charge.figures())
    }

    @Test
    fun tooManyMilesAreTooLarge() {
        // 9 999 999 is a valid odometer in km, but 9 999 999 mi is more than the limit once stored in km.
        val form = FuelForm(date = today, odometer = "9999999", quantity = "1", total = "1", units = UnitSystem.US)
        assertEquals(FieldError.KM_TOO_LARGE, form.validate(today)[FuelField.ODOMETER])
    }
}
