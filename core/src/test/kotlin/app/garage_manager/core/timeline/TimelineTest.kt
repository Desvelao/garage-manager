package app.garage_manager.core.timeline

import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.model.Vehicle
import app.garage_manager.core.model.VehicleType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TimelineTest {
    private val t0 = Instant.EPOCH
    private fun d(s: String) = LocalDate.parse(s)

    private val vehicle = Vehicle(
        "v", "Ibiza", VehicleType.CAR, purchaseDate = d("2020-05-01"), purchasePrice = Money(1_500_000), createdAt = t0, updatedAt = t0,
    )
    private fun reading(id: String, date: String, km: Long, source: OdometerSource) =
        OdometerReading(id, "v", d(date), km, source, createdAt = t0, updatedAt = t0)

    private val events = TimelineBuilder.build(
        vehicles = listOf(vehicle),
        maintenance = listOf(
            MaintenanceRecord("s", "v", MaintenanceCategory.ENGINE_OIL, date = d("2026-02-01"), odometerM = 80_000, createdAt = t0, updatedAt = t0),
            MaintenanceRecord("rep", "v", MaintenanceCategory.REPAIR, date = d("2026-03-01"), createdAt = t0, updatedAt = t0),
        ),
        readings = listOf(
            reading("init", "2020-05-01", 10, OdometerSource.INITIAL),
            reading("owned", "2026-02-01", 80_000, OdometerSource.MAINTENANCE),
            reading("man", "2026-04-01", 81_000, OdometerSource.MANUAL),
        ),
        zone = ZoneOffset.UTC,
    )

    @Test
    fun newestFirstWithoutOwnedReadings() {
        assertEquals(listOf("man", "rep", "s", "init", "v"), events.map { it.sourceId })
        assertEquals(TimelineKind.REPAIR, events[1].kind)
    }

    @Test
    fun filterByKindAndDate() {
        val filter = TimelineFilter(kinds = setOf(TimelineKind.MAINTENANCE, TimelineKind.MILEAGE), from = d("2026-01-01"))
        assertEquals(listOf("man", "s"), events.filter(filter::matches).map { it.sourceId })
        assertTrue(events.filter(TimelineFilter()::matches).size == events.size)
    }
}
