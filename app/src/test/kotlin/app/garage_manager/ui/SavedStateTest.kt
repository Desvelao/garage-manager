package app.garage_manager.ui

import androidx.lifecycle.SavedStateHandle
import app.garage_manager.core.fuel.FuelForm
import app.garage_manager.core.settings.UnitSystem
import app.garage_manager.ui.components.FORM_KEY
import app.garage_manager.ui.components.SavedState
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedStateTest {
    private val day = LocalDate.parse("2026-12-04")

    @Test
    fun aFormTypedBeforeProcessDeathComesBack() {
        val handle = SavedStateHandle()
        val first = SavedState(handle, FORM_KEY, FuelForm(date = day))
        assertFalse(first.restored)
        first.value = first.value.copy(quantity = "42,5", units = UnitSystem.US, station = "Repsol")

        // Android keeps the handle's values in a Bundle, which serializes them.
        val revived = SavedStateHandle(mapOf(FORM_KEY to roundTrip(handle.get<FuelForm>(FORM_KEY))))
        val second = SavedState(revived, FORM_KEY, FuelForm(date = day.plusDays(1)))
        assertTrue(second.restored)
        assertEquals(first.value, second.value)
    }

    private fun roundTrip(value: Any?): Any? {
        val bytes = ByteArrayOutputStream().also { ObjectOutputStream(it).use { out -> out.writeObject(value) } }.toByteArray()
        return ObjectInputStream(ByteArrayInputStream(bytes)).use { it.readObject() }
    }
}
