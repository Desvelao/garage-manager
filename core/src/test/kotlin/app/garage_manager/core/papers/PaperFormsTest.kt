package app.garage_manager.core.papers

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.model.DocumentFileType
import app.garage_manager.core.model.Money
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PaperFormsTest {
    private val today = LocalDate.parse("2026-12-04")

    @Test
    fun onlySupportedFileTypesAreAccepted() {
        assertEquals(DocumentFileType.PDF, DocumentFileType.fromMime("application/pdf"))
        assertEquals(DocumentFileType.JPEG, DocumentFileType.fromMime("image/JPEG"))
        assertEquals(DocumentFileType.HEIC, DocumentFileType.fromMime("image/heif"))
        assertNull(DocumentFileType.fromMime("image/gif"))
        assertNull(DocumentFileType.fromMime("application/zip"))
        assertNull(DocumentFileType.fromMime(null))
    }

    @Test
    fun documentNeedsCategoryNameAndFile() {
        val errors = DocumentForm().validate(fileCount = 0)
        assertEquals(setOf(DocumentField.CATEGORY, DocumentField.NAME, DocumentField.FILE), errors.keys)
        val dated = DocumentForm(DocumentCategory.WARRANTY, "Battery", issueDate = today, expiryDate = today.minusDays(1))
        assertEquals(FieldError.END_BEFORE_START, dated.validate(fileCount = 1)[DocumentField.EXPIRY_DATE])
    }

    @Test
    fun tagsAreTrimmedLowerCasedAndUnique() =
        assertEquals(listOf("itv", "2026"), DocumentForm.parseTags(" ITV, 2026 ,, itv "))

    @Test
    fun policyNeedsProviderAndAnExpiryAfterTheStart() {
        val form = PolicyForm.new(today)
        assertEquals(FieldError.REQUIRED, form.validate()[PolicyField.PROVIDER])
        assertEquals(FieldError.END_BEFORE_START, form.copy(provider = "X", expiryDate = today).validate()[PolicyField.EXPIRY_DATE])
        assertEquals(Money(41_050), form.copy(premium = "410,50").premiumValue())
    }

    @Test
    fun inspectionDueDateMustFollowTheInspection() {
        val form = InspectionForm(date = today, expiryDate = today)
        assertEquals(FieldError.END_BEFORE_START, form.validate(today)[InspectionField.EXPIRY_DATE])
        assertEquals(emptyMap(), form.copy(expiryDate = today.plusYears(2), odometer = "87.412").validate(today))
        assertEquals(87_412_000L, form.copy(odometer = "87.412").odometerValue())
        assertEquals(FieldError.KM_TOO_LARGE, form.copy(expiryDate = null, odometer = "8880234000").validate(today)[InspectionField.ODOMETER])
    }
}
