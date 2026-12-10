package app.garage_manager.core.odometer

import app.garage_manager.core.model.OdometerReading
import java.time.LocalDate

/** How a new reading fits the vehicle's history. Anything but [Ok] needs the user's confirmation. */
sealed interface MileageCheck {
    data object Ok : MileageCheck

    /** The new value is below a reading taken on the same day or earlier: odometers do not usually go down. */
    data class LowerThanEarlier(val earlier: OdometerReading) : MileageCheck

    /** The new value is above a reading taken later. */
    data class HigherThanLater(val later: OdometerReading) : MileageCheck

    companion object {
        fun of(existing: List<OdometerReading>, date: LocalDate, km: Long): MileageCheck {
            existing.filter { !it.date.isAfter(date) && it.odometerM > km }
                .maxByOrNull { it.odometerM }
                ?.let { return LowerThanEarlier(it) }
            existing.filter { it.date.isAfter(date) && it.odometerM < km }
                .minByOrNull { it.odometerM }
                ?.let { return HigherThanLater(it) }
            return Ok
        }
    }
}
