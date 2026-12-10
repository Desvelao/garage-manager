package app.garage_manager.core.maintenance

import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.model.MaintenanceCategory.BRAKE_FLUID
import app.garage_manager.core.model.MaintenanceCategory.ENGINE_OIL
import app.garage_manager.core.model.MaintenanceCategory.TIMING_BELT
import app.garage_manager.core.model.MaintenanceCategory.TIRES
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.model.MaintenanceRule
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MaintenanceScheduleTest {
    private val today = LocalDate.parse("2026-12-03")

    private fun rule(category: MaintenanceCategory, months: Int? = null, km: Long? = null) = MaintenanceRule(
        id = "rule-$category", vehicleId = "v", category = category, intervalMonths = months, intervalM = km?.times(1000),
        createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
    )

    private fun done(
        category: MaintenanceCategory,
        date: String,
        km: Long? = null,
        nextDate: String? = null,
        nextM: Long? = null,
        id: String = "rec-$category-$date",
    ) = MaintenanceRecord(
        id = id, vehicleId = "v", category = category, date = LocalDate.parse(date), odometerM = km?.times(1000),
        nextDueDate = nextDate?.let(LocalDate::parse), nextDueM = nextM?.times(1000), createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
    )

    private fun due(rules: List<MaintenanceRule>, records: List<MaintenanceRecord>, km: Long? = 87_412) =
        MaintenanceSchedule.dueItems("v", rules, records, today, km?.times(1000))

    @Test
    fun timeAndDistanceWhicheverComesFirst() {
        // Oil every 12 months or 15,000 km; last done 12 Feb 2026 at 74,000 km → 89,000 km or 12 Feb 2027.
        val item = due(listOf(rule(ENGINE_OIL, months = 12, km = 15_000)), listOf(done(ENGINE_OIL, "2026-02-12", 74_000))).single()
        assertEquals(LocalDate.parse("2027-02-12"), item.dueDate)
        assertEquals(89_000_000L, item.dueM)
        assertEquals(1_588_000L, item.metresLeft)
        assertEquals(71L, item.daysLeft)
        assertEquals(DueStatus.OK, item.status)
    }

    @Test
    fun distanceCloseMakesItDueSoon() {
        val item = due(listOf(rule(ENGINE_OIL, km = 15_000)), listOf(done(ENGINE_OIL, "2026-02-12", 73_000))).single()
        assertEquals(588_000L, item.metresLeft)
        assertEquals(DueStatus.DUE_SOON, item.status)
    }

    @Test
    fun passedDateMakesItOverdue() {
        val item = due(listOf(rule(BRAKE_FLUID, months = 24)), listOf(done(BRAKE_FLUID, "2024-11-01"))).single()
        assertEquals(DueStatus.OVERDUE, item.status)
        assertEquals(-32L, item.daysLeft)
    }

    @Test
    fun reachedMileageMakesItOverdue() {
        val item = due(listOf(rule(TIMING_BELT, km = 10_000)), listOf(done(TIMING_BELT, "2026-01-01", 77_412))).single()
        assertEquals(0L, item.metresLeft)
        assertEquals(DueStatus.OVERDUE, item.status)
    }

    @Test
    fun aScheduleWithoutAnyServiceHasNoHistory() {
        val item = due(listOf(rule(TIRES, months = 48)), emptyList()).single()
        assertEquals(DueStatus.NO_HISTORY, item.status)
        assertNull(item.dueDate)
    }

    @Test
    fun aDistanceScheduleNeedsTheLastOdometerValue() {
        val item = due(listOf(rule(TIRES, km = 40_000)), listOf(done(TIRES, "2026-01-01", km = null))).single()
        assertEquals(DueStatus.NO_HISTORY, item.status)
    }

    @Test
    fun theLatestRecordCounts() {
        val item = due(
            listOf(rule(ENGINE_OIL, months = 12)),
            listOf(done(ENGINE_OIL, "2024-02-01"), done(ENGINE_OIL, "2026-02-12"), done(ENGINE_OIL, "2025-02-01")),
        ).single()
        assertEquals(LocalDate.parse("2027-02-12"), item.dueDate)
    }

    @Test
    fun theUsersOwnNextServiceOverridesTheSchedule() {
        val item = due(
            listOf(rule(ENGINE_OIL, months = 12, km = 15_000)),
            listOf(done(ENGINE_OIL, "2026-02-12", 74_000, nextDate = "2026-12-20", nextM = 88_000)),
        ).single()
        assertEquals(LocalDate.parse("2026-12-20"), item.dueDate)
        assertEquals(88_000_000L, item.dueM)
        assertEquals(DueStatus.DUE_SOON, item.status)
    }

    @Test
    fun anUnscheduledRecordWithItsOwnNextServiceIsListed() {
        val items = due(emptyList(), listOf(done(TIRES, "2026-06-01", nextDate = "2027-06-01"), done(BRAKE_FLUID, "2026-06-01")))
        assertEquals(listOf(TIRES), items.map { it.category })
        assertNull(items.single().rule)
    }

    @Test
    fun withoutAnOdometerOnlyTheDateCounts() {
        val item = due(listOf(rule(ENGINE_OIL, months = 12, km = 15_000)), listOf(done(ENGINE_OIL, "2026-02-12", 74_000)), km = null).single()
        assertNull(item.metresLeft)
        assertEquals(DueStatus.OK, item.status)
    }

    @Test
    fun mostUrgentFirst() {
        val items = due(
            listOf(rule(ENGINE_OIL, km = 15_000), rule(BRAKE_FLUID, months = 24), rule(TIRES, months = 48), rule(TIMING_BELT, months = 60)),
            listOf(
                done(ENGINE_OIL, "2026-02-12", 73_000), // due soon
                done(BRAKE_FLUID, "2024-11-01"), // overdue
                done(TIMING_BELT, "2025-01-01"), // ok
            ),
        )
        assertEquals(listOf(BRAKE_FLUID, ENGINE_OIL, TIMING_BELT, TIRES), items.map { it.category })
    }
}
