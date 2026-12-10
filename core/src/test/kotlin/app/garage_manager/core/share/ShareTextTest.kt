package app.garage_manager.core.share

import kotlin.test.Test
import kotlin.test.assertEquals

class ShareTextTest {
    @Test
    fun skipsBlankAndNullValues() {
        val text = ShareText.card("Seat Ibiza", listOf("Plate" to "1234 ABC", "VIN" to null, "Colour" to "  ", "Fuel" to "Petrol"))
        assertEquals("Seat Ibiza\nPlate: 1234 ABC\nFuel: Petrol", text)
    }

    @Test
    fun titleOnlyWhenNoFields() {
        assertEquals("Title", ShareText.card(" Title ", emptyList()))
    }
}
