package app.garage_manager.core.deadline

import app.garage_manager.core.maintenance.DueStatus
import app.garage_manager.core.maintenance.DueThresholds
import app.garage_manager.core.model.Document
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.model.DocumentFile
import app.garage_manager.core.model.DocumentFileType
import app.garage_manager.core.model.DocumentOwnerType
import app.garage_manager.core.model.Inspection
import app.garage_manager.core.model.InspectionResult
import app.garage_manager.core.model.InsurancePolicy
import app.garage_manager.core.model.Reminder
import app.garage_manager.core.model.ReminderCategory
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeadlinesTest {
    private val today = LocalDate.parse("2026-12-04")
    private val t0 = Instant.EPOCH

    private fun policy(id: String, expiry: String) = InsurancePolicy(
        id, "v", "Mapfre", startDate = LocalDate.parse(expiry).minusYears(1), expiryDate = LocalDate.parse(expiry),
        createdAt = t0, updatedAt = t0,
    )

    private fun doc(id: String, category: DocumentCategory, expiry: String, owner: DocumentOwnerType? = null, name: String = id) = Document(
        id = id, vehicleId = "v", category = category, name = name, expiryDate = LocalDate.parse(expiry), files = listOf(DocumentFile(id, "$id.pdf", DocumentFileType.PDF, 1, id)), ownerType = owner, ownerId = owner?.let { "x" },
        createdAt = t0, updatedAt = t0,
    )

    @Test
    fun onlyTheLatestPolicyCounts() {
        val deadlines = Deadlines.forVehicle(
            "v", null, today, policies = listOf(policy("old", "2026-06-01"), policy("new", "2027-06-01")),
        )
        assertEquals(listOf("new"), deadlines.map { it.sourceId })
        assertEquals(DueStatus.OK, deadlines.single().status)
    }

    @Test
    fun itvUsesTheDateTypedOnTheLatestInspection() {
        val inspections = listOf(
            Inspection("i1", "v", LocalDate.parse("2024-12-20"), InspectionResult.FAVOURABLE, LocalDate.parse("2026-12-20"), createdAt = t0, updatedAt = t0),
            Inspection("i0", "v", LocalDate.parse("2022-12-20"), InspectionResult.FAVOURABLE, LocalDate.parse("2024-12-20"), createdAt = t0, updatedAt = t0),
        )
        val itv = Deadlines.forVehicle("v", null, today, inspections = inspections).single()
        assertEquals(DeadlineKind.ITV, itv.kind)
        assertEquals(16, itv.daysLeft)
        assertEquals(DueStatus.DUE_SOON, itv.status)
    }

    @Test
    fun aLaterInspectionWithoutADateKeepsThePreviousDeadline() {
        val inspections = listOf(
            Inspection("ok", "v", LocalDate.parse("2024-11-20"), InspectionResult.FAVOURABLE, LocalDate.parse("2026-11-20"), createdAt = t0, updatedAt = t0),
            Inspection("failed", "v", LocalDate.parse("2026-11-25"), InspectionResult.UNFAVOURABLE, null, createdAt = t0, updatedAt = t0),
        )
        val itv = Deadlines.forVehicle("v", null, today, inspections = inspections).single()
        assertEquals("ok", itv.sourceId)
        assertEquals(DueStatus.OVERDUE, itv.status)
    }

    @Test
    fun documentsAttachedToPapersAreNotRepeatedAndRenewalsReplace() {
        val docs = listOf(
            doc("old-tax", DocumentCategory.OTHER, "2026-01-01", name = "Road tax"),
            doc("new-tax", DocumentCategory.OTHER, "2027-01-01", name = "road tax "),
            doc("old-reg", DocumentCategory.REGISTRATION, "2026-01-01", name = "Permit"),
            doc("new-reg", DocumentCategory.REGISTRATION, "2028-01-01", name = "Registration"),
            doc("policy-pdf", DocumentCategory.INSURANCE, "2026-12-10", DocumentOwnerType.INSURANCE),
        )
        assertEquals(setOf("new-tax", "new-reg"), Deadlines.forVehicle("v", null, today, documents = docs).map { it.sourceId }.toSet())
    }

    @Test
    fun unrelatedDocumentsInOneCategoryEachKeepTheirDeadline() {
        val docs = listOf(
            doc("battery", DocumentCategory.WARRANTY, "2026-12-20", name = "Battery warranty"),
            doc("tyres", DocumentCategory.WARRANTY, "2028-06-01", name = "Tyre warranty"),
        )
        val deadlines = Deadlines.forVehicle("v", null, today, documents = docs)
        assertEquals(listOf("battery", "tyres"), deadlines.map { it.sourceId })
        assertEquals(DueStatus.DUE_SOON, deadlines.first().status)
    }

    @Test
    fun remindersUseTheirOwnLeadAndMileage() {
        val reminder = Reminder(
            "r", "v", ReminderCategory.VEHICLE_TAX, "Tax", dueDate = today.plusDays(50), leadDays = 60,
            createdAt = t0, updatedAt = t0,
        )
        val byKm = reminder.copy(id = "k", dueDate = null, dueM = 100_500_000, leadDays = null)
        val done = reminder.copy(id = "d", completedAt = t0)
        val deadlines = Deadlines.forVehicle("v", 100_000_000, today, DueThresholds(30, 1_000_000), reminders = listOf(reminder, byKm, done))
        assertEquals(setOf("r", "k"), deadlines.map { it.sourceId }.toSet())
        assertTrue(deadlines.all { it.status == DueStatus.DUE_SOON })
    }

    @Test
    fun notifiedOnceWhenSoonAndAgainWhenOverdue() {
        val soon = Deadlines.forVehicle("v", null, today, policies = listOf(policy("p", "2026-12-10"))).single()
        val first = NotificationPlanner.plan(listOf(soon), emptySet())
        assertEquals(1, first.toNotify.size)
        assertEquals(emptyList(), NotificationPlanner.plan(listOf(soon), first.keep).toNotify)

        val overdue = Deadlines.forVehicle("v", null, today.plusDays(10), policies = listOf(policy("p", "2026-12-10"))).single()
        assertEquals(DueStatus.OVERDUE, overdue.status)
        assertEquals(1, NotificationPlanner.plan(listOf(overdue), first.keep).toNotify.size)
    }

    @Test
    fun keysOfDealtWithDeadlinesAreDropped() {
        val ok = Deadlines.forVehicle("v", null, today, policies = listOf(policy("p", "2027-12-10"))).single()
        assertEquals(emptySet(), NotificationPlanner.plan(listOf(ok), setOf("stale")).keep)
    }
}
