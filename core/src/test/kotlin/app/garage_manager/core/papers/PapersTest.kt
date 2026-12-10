package app.garage_manager.core.papers

import app.garage_manager.core.maintenance.MaintenanceSchedule
import app.garage_manager.core.model.InsurancePolicy
import app.garage_manager.core.model.Reminder
import app.garage_manager.core.model.ReminderCategory
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PapersTest {
    private val t0 = Instant.EPOCH

    private fun policy(id: String, expiry: String) = InsurancePolicy(
        id, "v", "Mapfre", startDate = LocalDate.parse(expiry).minusYears(1), expiryDate = LocalDate.parse(expiry), createdAt = t0, updatedAt = t0,
    )

    private fun reminder(id: String, done: Boolean) =
        Reminder(id, "v", ReminderCategory.CUSTOM, id, completedAt = if (done) t0 else null, createdAt = t0, updatedAt = t0)

    @Test
    fun theCurrentPolicyRunsTheLongest() {
        assertEquals("new", Papers.currentPolicy(listOf(policy("old", "2026-01-01"), policy("new", "2027-01-01")))?.id)
        assertNull(Papers.currentPolicy(emptyList()))
    }

    @Test
    fun remindersSplitIntoOpenAndTheLastFewDone() {
        val list = listOf(reminder("o1", false), reminder("d1", true), reminder("d2", true), reminder("o2", false), reminder("d3", true))
        val (open, done) = Papers.openAndDone(list, doneLimit = 2)
        assertEquals(listOf("o1", "o2"), open.map { it.id })
        assertEquals(listOf("d1", "d2"), done.map { it.id })
    }

    @Test
    fun kilometresAreShownWhenTheyAreTheNearerLimit() {
        assertTrue(MaintenanceSchedule.distanceIsNearer(metresLeft = 400_000, daysLeft = 30)) // 400 km ≈ 8 days
        assertFalse(MaintenanceSchedule.distanceIsNearer(metresLeft = 5_000_000, daysLeft = 30)) // ≈ 100 days
        assertTrue(MaintenanceSchedule.distanceIsNearer(metresLeft = 5_000_000, daysLeft = null))
        assertFalse(MaintenanceSchedule.distanceIsNearer(metresLeft = null, daysLeft = 30))
    }
}
