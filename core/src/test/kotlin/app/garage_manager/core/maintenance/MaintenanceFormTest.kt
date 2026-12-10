package app.garage_manager.core.maintenance

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.papers.InspectionField
import app.garage_manager.core.papers.InspectionForm
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MaintenanceFormTest {
    private val today = LocalDate.parse("2026-12-04")
    private val form = MaintenanceForm(category = MaintenanceCategory.ENGINE_OIL, date = today, odometer = "50000")

    @Test
    fun aZeroCostIsRefused() {
        assertEquals(FieldError.MUST_BE_POSITIVE, form.copy(cost = "0").validate(today)[MaintenanceField.COST])
        assertEquals(FieldError.MUST_BE_POSITIVE, InspectionForm(date = today, cost = "0,00").validate(today)[InspectionField.COST])
        assertTrue(form.copy(cost = "45").validate(today).isEmpty())
    }

    @Test
    fun nextDueValuesMustComeAfterTheService() {
        val errors = form.copy(nextDueDate = today, nextDue = "50000").validate(today)
        assertEquals(FieldError.NEXT_DUE_BEFORE_SERVICE, errors[MaintenanceField.NEXT_DUE_DATE])
        assertEquals(FieldError.NEXT_DUE_BEFORE_SERVICE, errors[MaintenanceField.NEXT_DUE_KM])
        assertTrue(form.copy(nextDueDate = today.plusYears(1), nextDue = "65000").validate(today).isEmpty())
        // Without the service's own mileage there is nothing to compare the next one with.
        assertTrue(form.copy(odometer = "", nextDue = "100").validate(today).isEmpty())
    }
}
