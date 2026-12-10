package app.garage_manager.core.usecase

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.IdGenerator
import app.garage_manager.core.model.Document
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.model.DocumentFileType
import app.garage_manager.core.model.DocumentOwnerType
import app.garage_manager.core.model.Inspection
import app.garage_manager.core.model.InspectionResult
import app.garage_manager.core.model.InsurancePolicy
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.model.Reminder
import app.garage_manager.core.model.ReminderCategory
import app.garage_manager.core.model.StoredFile
import app.garage_manager.core.odometer.MileageCheck
import app.garage_manager.core.papers.DocumentField
import app.garage_manager.core.papers.DocumentForm
import app.garage_manager.core.papers.InspectionForm
import app.garage_manager.core.papers.PolicyField
import app.garage_manager.core.papers.PolicyForm
import app.garage_manager.core.reminder.ReminderField
import app.garage_manager.core.reminder.ReminderForm
import app.garage_manager.core.repository.DocumentRepository
import app.garage_manager.core.repository.InsuranceRepository
import app.garage_manager.core.repository.OdometerRepository
import app.garage_manager.core.repository.ReminderRepository
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest

private class FakePapers : DocumentRepository, InsuranceRepository, OdometerRepository, ReminderRepository {
    val documents = mutableMapOf<String, Document>()
    val policies = mutableMapOf<String, InsurancePolicy>()
    val inspections = mutableMapOf<String, Inspection>()
    val readings = mutableMapOf<String, OdometerReading>()
    val reminders = mutableMapOf<String, Reminder>()

    override fun observeForVehicle(vehicleId: String): Flow<Nothing> = error("unused")
    override fun observeAll(): Flow<Nothing> = error("unused")
    override suspend fun get(id: String): Nothing? = error("ambiguous: use getDocument/getReminder")
    override suspend fun findByHash(vehicleId: String, sha256: String) = documents.values.filter { it.sha256 == sha256 }
    override suspend fun save(document: Document) { documents[document.id] = document }
    override suspend fun delete(id: String, at: Instant) { documents.remove(id) }

    override fun observePolicies(vehicleId: String): Flow<List<InsurancePolicy>> = MutableStateFlow(policies.values.toList())
    override fun observeAllPolicies(): Flow<List<InsurancePolicy>> = MutableStateFlow(policies.values.toList())
    override suspend fun getPolicy(id: String) = policies[id]
    override suspend fun savePolicy(policy: InsurancePolicy) { policies[policy.id] = policy }
    override suspend fun deletePolicy(id: String, at: Instant) { policies.remove(id) }
    override fun observeInspections(vehicleId: String): Flow<List<Inspection>> = MutableStateFlow(inspections.values.toList())
    override fun observeAllInspections(): Flow<List<Inspection>> = MutableStateFlow(inspections.values.toList())
    override suspend fun getInspection(id: String) = inspections[id]
    override suspend fun saveInspection(inspection: Inspection) { inspections[inspection.id] = inspection }
    override suspend fun deleteInspection(id: String, at: Instant) { inspections.remove(id) }

    override fun observeReadings(vehicleId: String): Flow<List<OdometerReading>> = MutableStateFlow(readings.values.toList())
    override fun observeAllReadings(): Flow<List<OdometerReading>> = MutableStateFlow(readings.values.toList())
    override suspend fun getReadings(vehicleId: String) = readings.values.filter { it.vehicleId == vehicleId }
    override suspend fun add(reading: OdometerReading) { readings[reading.id] = reading }
    override suspend fun updateReading(reading: OdometerReading) { readings[reading.id] = reading }
    override suspend fun deleteReading(id: String, at: Instant) { readings.remove(id) }

    override suspend fun save(reminder: Reminder) { reminders[reminder.id] = reminder }
    override suspend fun complete(completed: Reminder, next: Reminder?) {
        reminders[completed.id] = completed
        next?.let { reminders[it.id] = it }
    }
}

/** The two repositories share `get`, so each use case gets a thin view that routes it. */
private class DocumentsView(private val store: FakePapers) : DocumentRepository by store {
    override suspend fun get(id: String) = store.documents[id]
}

private class RemindersView(private val store: FakePapers) : ReminderRepository by store {
    override suspend fun get(id: String) = store.reminders[id]
    override fun observeForVehicle(vehicleId: String): Flow<List<Reminder>> = MutableStateFlow(store.reminders.values.toList())
    override fun observeAll(): Flow<List<Reminder>> = MutableStateFlow(store.reminders.values.toList())
    override suspend fun delete(id: String, at: Instant) { store.reminders.remove(id) }
}

class PaperUseCasesTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneOffset.UTC)
    private val today = LocalDate.parse("2026-12-04")
    private var counter = 0
    private val ids = IdGenerator { "id-${++counter}" }
    private val store = FakePapers()
    private val saveDocument = SaveDocument(DocumentsView(store), ids, clock)
    private val savePolicy = SaveInsurancePolicy(store, ids, clock)
    private val saveInspection = SaveInspection(store, store, ids, clock)
    private val saveReminder = SaveReminder(RemindersView(store), ids, clock)

    private val pdf = StoredFile("a.pdf", DocumentFileType.PDF, 100, "hash-a")
    private val form = DocumentForm(category = DocumentCategory.WARRANTY, name = " Battery ")

    @Test
    fun aNewDocumentNeedsAFile() = runTest {
        val result = saveDocument("v", form, added = emptyList())
        assertEquals(FieldError.FILE_REQUIRED, assertIs<SaveDocument.Result.Invalid>(result).errors[DocumentField.FILE])
        assertEquals(0, store.documents.size)
    }

    @Test
    fun aNewDocumentKeepsItsFilesAndOwner() = runTest {
        val png = StoredFile("b.png", DocumentFileType.PNG, 5, "hash-b")
        val result = saveDocument("v", form, listOf(pdf, png), owner = DocumentOwnerType.MAINTENANCE to "service-1")
        assertEquals(SaveDocument.Result.Saved("id-1", removedFiles = emptyList()), result)
        val doc = store.documents.getValue("id-1")
        assertEquals("Battery", doc.name)
        assertEquals(listOf("a.pdf", "b.png"), doc.files.map { it.fileName })
        assertEquals("a.pdf", doc.fileName)
        assertEquals(DocumentOwnerType.MAINTENANCE, doc.ownerType)
        assertEquals("service-1", doc.ownerId)
        assertEquals(clock.instant(), doc.createdAt)
    }

    @Test
    fun editingWithoutNewFilesKeepsTheCurrentOnesAndTheOwner() = runTest {
        saveDocument("v", form, listOf(pdf), owner = DocumentOwnerType.MAINTENANCE to "service-1")
        // The owner passed on an edit is ignored: it is only set when the document is created.
        val result = saveDocument("v", form.copy(name = "Renamed"), emptyList(), existingId = "id-1", owner = DocumentOwnerType.INSURANCE to "p")
        assertEquals(SaveDocument.Result.Saved("id-1", removedFiles = emptyList()), result)
        val doc = store.documents.getValue("id-1")
        assertEquals("Renamed", doc.name)
        assertEquals("a.pdf", doc.fileName)
        assertEquals(DocumentOwnerType.MAINTENANCE, doc.ownerType)
    }

    @Test
    fun addingAndRemovingFilesNamesTheRemovedOnesForDeletion() = runTest {
        saveDocument("v", form, listOf(pdf))
        val pdfId = store.documents.getValue("id-1").files.single().id
        val png = StoredFile("b.png", DocumentFileType.PNG, 5, "hash-b")
        assertEquals(
            SaveDocument.Result.Saved("id-1", removedFiles = listOf("a.pdf")),
            saveDocument("v", form, listOf(png), existingId = "id-1", removedFileIds = setOf(pdfId)),
        )
        assertEquals(listOf("b.png"), store.documents.getValue("id-1").files.map { it.fileName })
    }

    @Test
    fun aDocumentCannotLoseItsLastFile() = runTest {
        saveDocument("v", form, listOf(pdf))
        val pdfId = store.documents.getValue("id-1").files.single().id
        val result = saveDocument("v", form, emptyList(), existingId = "id-1", removedFileIds = setOf(pdfId))
        assertIs<SaveDocument.Result.Invalid>(result)
        assertEquals(1, store.documents.getValue("id-1").files.size)
    }

    @Test
    fun editingAMissingDocumentIsNotFound() = runTest {
        assertEquals(SaveDocument.Result.NotFound, saveDocument("v", form, listOf(pdf), existingId = "gone"))
    }

    @Test
    fun policiesAreValidatedSavedAndEdited() = runTest {
        val invalid = savePolicy("v", PolicyForm(startDate = today, expiryDate = today.minusDays(1)))
        assertEquals(FieldError.REQUIRED, assertIs<SaveInsurancePolicy.Result.Invalid>(invalid).errors[PolicyField.PROVIDER])

        val saved = savePolicy("v", PolicyForm.new(today).copy(provider = " Mapfre ", premium = "320"))
        assertEquals(SaveInsurancePolicy.Result.Saved("id-1"), saved)
        val policy = store.policies.getValue("id-1")
        assertEquals("Mapfre", policy.provider)
        assertEquals(Money(32_000), policy.premium)
        assertEquals(today.plusYears(1), policy.expiryDate)

        savePolicy("v", PolicyForm.from(policy).copy(policyNumber = "P-9"), existingId = "id-1")
        assertEquals("P-9", store.policies.getValue("id-1").policyNumber)
        assertEquals(SaveInsurancePolicy.Result.NotFound, savePolicy("v", PolicyForm.new(today).copy(provider = "X"), existingId = "gone"))
    }

    @Test
    fun renewalStartsWhenThePolicyExpiresAndKeepsTheCurrency() {
        val policy = InsurancePolicy(
            "p", "v", "Mapfre", policyNumber = "P-1", startDate = LocalDate.parse("2026-03-01"),
            expiryDate = LocalDate.parse("2027-03-01"), premium = Money(30_000, "CHF"), createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
        )
        val renewal = PolicyForm.renewal(policy)
        assertEquals("Mapfre", renewal.provider)
        assertEquals("P-1", renewal.policyNumber)
        assertEquals(LocalDate.parse("2027-03-01"), renewal.startDate)
        assertEquals(LocalDate.parse("2028-03-01"), renewal.expiryDate)
        assertEquals("CHF", renewal.currency)
        assertEquals("", renewal.premium)
    }

    @Test
    fun anInspectionWithMileageOwnsAReadingThatIsKeptAndCleared() = runTest {
        val form = InspectionForm(date = today.minusDays(1), expiryDate = today.plusYears(2), odometer = "50000")
        assertEquals(SaveInspection.Result.Saved("id-1"), saveInspection("v", form))
        val readingId = store.inspections.getValue("id-1").odometerReadingId
        assertEquals("id-2", readingId)

        // Editing keeps the same reading id.
        saveInspection("v", form.copy(odometer = "50100"), existingId = "id-1")
        assertEquals(readingId, store.inspections.getValue("id-1").odometerReadingId)

        // Without mileage it no longer owns a reading.
        saveInspection("v", form.copy(odometer = ""), existingId = "id-1")
        assertNull(store.inspections.getValue("id-1").odometerReadingId)
    }

    @Test
    fun anInspectionIsNotComparedWithItsOwnReading() = runTest {
        store.readings["r1"] = OdometerReading("r1", "v", today.minusDays(1), 50_000_000, OdometerSource.INSPECTION, createdAt = clock.instant(), updatedAt = clock.instant())
        store.inspections["i1"] = Inspection(
            "i1", "v", today.minusDays(1), InspectionResult.FAVOURABLE, odometerM = 50_000_000, odometerReadingId = "r1",
            createdAt = clock.instant(), updatedAt = clock.instant(),
        )
        val lower = InspectionForm(date = today.minusDays(1), odometer = "49000")
        // Lowering its own value is fine; a new inspection with that value conflicts with r1.
        assertEquals(SaveInspection.Result.Saved("i1"), saveInspection("v", lower, existingId = "i1"))
        val check = assertIs<SaveInspection.Result.NeedsConfirmation>(saveInspection("v", lower)).check
        assertIs<MileageCheck.LowerThanEarlier>(check)
        assertEquals(SaveInspection.Result.Saved("id-1"), saveInspection("v", lower, confirmed = true))
    }

    @Test
    fun remindersAreValidatedSavedAndEdited() = runTest {
        assertEquals(
            FieldError.REQUIRED,
            assertIs<SaveReminder.Result.Invalid>(saveReminder("v", ReminderForm(title = " ", dueDate = today))).errors[ReminderField.TITLE],
        )
        val form = ReminderForm(category = ReminderCategory.VEHICLE_TAX, title = " Road tax ", dueDate = today.plusDays(30), repeatMonths = "12")
        assertEquals(SaveReminder.Result.Saved("id-1"), saveReminder("v", form))
        val reminder = store.reminders.getValue("id-1")
        assertEquals("Road tax", reminder.title)
        assertEquals(12, reminder.repeatMonths)
        assertEquals("v", reminder.vehicleId)

        saveReminder("v", form.copy(title = "Tax"), existingId = "id-1")
        assertEquals("Tax", store.reminders.getValue("id-1").title)
        assertEquals(SaveReminder.Result.NotFound, saveReminder("v", form, existingId = "gone"))
    }
}
