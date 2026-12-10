package app.garage_manager.core.vehicle

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.model.Money
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VehicleFormTest {
    private val now = Instant.parse("2026-12-03T10:00:00Z")

    @Test
    fun nicknameIsRequired() =
        assertEquals(mapOf(VehicleField.NICKNAME to FieldError.REQUIRED), VehicleForm(nickname = "  ").validate())

    @Test
    fun badNumbersAreReportedPerField() {
        val errors = VehicleForm(
            nickname = "Ibiza",
            purchasePrice = "lots",
            engineCapacityCc = "1.0",
            powerHp = "-110",
            initialOdometer = "87,5",
        ).validate()
        assertEquals(
            mapOf(
                VehicleField.PURCHASE_PRICE to FieldError.INVALID_AMOUNT,
                VehicleField.ENGINE_CAPACITY to FieldError.INVALID_NUMBER,
                VehicleField.POWER to FieldError.INVALID_NUMBER,
                VehicleField.INITIAL_ODOMETER to FieldError.INVALID_NUMBER,
            ),
            errors,
        )
    }

    @Test
    fun toVehicleTrimsAndParses() {
        val vehicle = VehicleForm(
            nickname = " Ibiza ",
            manufacturer = "Seat",
            model = "Ibiza",
            trim = "",
            registrationNumber = "1234 klm",
            vin = " vsszzz6jzkr000000 ",
            purchasePrice = "12.500,50",
            engineCapacityCc = "999",
            powerHp = "110",
        ).toVehicle("v1", now, now)

        assertEquals("Ibiza", vehicle.nickname)
        assertNull(vehicle.trim)
        assertEquals("1234 KLM", vehicle.registrationNumber)
        assertEquals("VSSZZZ6JZKR000000", vehicle.vin)
        assertEquals(Money(1_250_050), vehicle.purchasePrice)
        assertEquals(999, vehicle.engineCapacityCc)
        assertEquals("Seat Ibiza", vehicle.displayName)
    }

    @Test
    fun editingRoundTrips() {
        val original = VehicleForm(nickname = "Ibiza", purchasePrice = "12500.50", powerHp = "110").toVehicle("v1", now, now)
        val again = VehicleForm.from(original)
        assertTrue(again.validate().isEmpty())
        assertEquals(original, again.toVehicle("v1", now, now))
    }

    @Test
    fun purchasePriceKeepsItsCurrency() {
        val original = VehicleForm(nickname = "Civic", purchasePrice = "1500000", currency = "JPY").toVehicle("v1", now, now)
        // Yen have no decimals: the amount is stored as 1,500,000 units, not cents.
        assertEquals(Money(1_500_000, "JPY"), original.purchasePrice)
        val again = VehicleForm.from(original)
        assertEquals("JPY", again.currency)
        assertEquals(original, again.toVehicle("v1", now, now))
    }
}
