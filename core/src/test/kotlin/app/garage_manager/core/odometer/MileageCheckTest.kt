package app.garage_manager.core.odometer

import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.OdometerSource
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class MileageCheckTest {
    private fun reading(id: String, date: String, km: Long) = OdometerReading(
        id, "v1", LocalDate.parse(date), km, OdometerSource.MANUAL, null, Instant.EPOCH, Instant.EPOCH,
    )

    private val history = listOf(
        reading("a", "2026-09-01", 85_000),
        reading("b", "2026-11-15", 87_020),
        reading("c", "2026-11-28", 87_412),
    )

    @Test
    fun anIncreaseIsFine() = assertEquals(MileageCheck.Ok, MileageCheck.of(history, LocalDate.parse("2026-12-03"), 87_804))

    @Test
    fun theSameValueIsFine() = assertEquals(MileageCheck.Ok, MileageCheck.of(history, LocalDate.parse("2026-12-03"), 87_412))

    @Test
    fun anEmptyHistoryIsFine() = assertEquals(MileageCheck.Ok, MileageCheck.of(emptyList(), LocalDate.parse("2026-12-03"), 5))

    @Test
    fun aDecreaseIsFlaggedAgainstTheHighestEarlierReading() = assertEquals(
        MileageCheck.LowerThanEarlier(history[2]),
        MileageCheck.of(history, LocalDate.parse("2026-12-03"), 80_000),
    )

    @Test
    fun aBackdatedValueAboveALaterReadingIsFlagged() = assertEquals(
        MileageCheck.HigherThanLater(history[1]),
        MileageCheck.of(history, LocalDate.parse("2026-10-01"), 87_100),
    )

    @Test
    fun aBackdatedValueThatFitsIsFine() =
        assertEquals(MileageCheck.Ok, MileageCheck.of(history, LocalDate.parse("2026-10-01"), 86_000))
}
