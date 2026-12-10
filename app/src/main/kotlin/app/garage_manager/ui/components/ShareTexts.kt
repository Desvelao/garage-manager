package app.garage_manager.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import app.garage_manager.R
import app.garage_manager.core.analytics.AnalyticsReport
import app.garage_manager.core.expense.CostEntry
import app.garage_manager.core.model.FuelRecord
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.Reminder
import app.garage_manager.ui.format.consumptionFormat
import app.garage_manager.ui.format.formatDecimal
import app.garage_manager.ui.format.perDistanceText
import app.garage_manager.ui.format.pricePerUnitText
import app.garage_manager.ui.format.quantityText
import app.garage_manager.core.model.Inspection
import app.garage_manager.core.model.InsurancePolicy
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.share.ShareText
import app.garage_manager.labels.label
import app.garage_manager.ui.format.currentLocale
import app.garage_manager.ui.format.formatDate
import app.garage_manager.ui.format.formatDistance
import app.garage_manager.ui.format.formatMoney
import app.garage_manager.ui.format.LocalUnitSystem

/** A shareable card: a title and label/value fields, shown on a detail screen and sent as plain text. */
class ShareCard(val title: String, val fields: List<Pair<String, String?>>) {
    val text: String get() = ShareText.card(title, fields)
}

@Composable
fun policyCard(p: InsurancePolicy): ShareCard {
    val locale = currentLocale()
    val r = LocalResources.current
    return ShareCard(
        title = r.getString(R.string.share_policy_title, p.provider),
        fields = listOf(
            r.getString(R.string.share_policy_number) to p.policyNumber,
            r.getString(R.string.share_policy_start) to formatDate(p.startDate, locale),
            r.getString(R.string.share_policy_expiry) to formatDate(p.expiryDate, locale),
            r.getString(R.string.share_premium) to p.premium?.let { formatMoney(it, locale) },
            r.getString(R.string.share_notes) to p.notes,
        ),
    )
}

@Composable
fun inspectionCard(i: Inspection): ShareCard {
    val locale = currentLocale()
    val units = LocalUnitSystem.current
    val r = LocalResources.current
    return ShareCard(
        title = r.getString(R.string.share_itv_title, r.getString(i.result.label)),
        fields = listOf(
            r.getString(R.string.share_date) to formatDate(i.date, locale),
            r.getString(R.string.share_itv_expiry) to i.expiryDate?.let { formatDate(it, locale) },
            r.getString(R.string.share_odometer) to i.odometerM?.let { formatDistance(it, locale, units, r) },
            r.getString(R.string.share_station) to i.station,
            r.getString(R.string.share_cost) to i.cost?.let { formatMoney(it, locale) },
            r.getString(R.string.share_notes) to i.advisoryNotes,
        ),
    )
}

@Composable
fun recordCard(rec: MaintenanceRecord): ShareCard {
    val locale = currentLocale()
    val units = LocalUnitSystem.current
    val r = LocalResources.current
    return ShareCard(
        title = r.getString(R.string.share_service_title, r.getString(rec.category.label)),
        fields = listOf(
            r.getString(R.string.share_work) to rec.description,
            r.getString(R.string.share_date) to formatDate(rec.date, locale),
            r.getString(R.string.share_odometer) to rec.odometerM?.let { formatDistance(it, locale, units, r) },
            r.getString(R.string.share_workshop) to rec.workshop,
            r.getString(R.string.share_parts) to rec.parts,
            r.getString(R.string.share_cost) to rec.cost?.let { formatMoney(it, locale) },
            r.getString(R.string.share_next_date) to rec.nextDueDate?.let { formatDate(it, locale) },
            r.getString(R.string.share_next_odometer) to rec.nextDueM?.let { formatDistance(it, locale, units, r) },
            r.getString(R.string.share_notes) to rec.notes,
        ),
    )
}

@Composable
fun costCard(e: CostEntry, notes: String? = null): ShareCard {
    val locale = currentLocale()
    val r = LocalResources.current
    return ShareCard(
        title = r.getString(R.string.share_expense_title, r.getString(e.category.label)),
        fields = listOf(
            r.getString(R.string.share_description) to e.title,
            r.getString(R.string.share_date) to formatDate(e.date, locale),
            r.getString(R.string.share_amount) to formatMoney(e.amount, locale),
            r.getString(R.string.share_source) to r.getString(e.source.label),
            r.getString(R.string.share_notes) to notes,
        ),
    )
}

@Composable
fun fuelCard(f: FuelRecord): ShareCard {
    val locale = currentLocale()
    val units = LocalUnitSystem.current
    val r = LocalResources.current
    return ShareCard(
        title = r.getString(R.string.share_fuel_title, formatDate(f.date, locale)),
        fields = listOf(
            r.getString(R.string.share_fuel_quantity) to quantityText(f.volumeMl, f.unit),
            r.getString(R.string.share_fuel_price) to pricePerUnitText(f.pricePerUnit, f.unit, f.total.currency),
            r.getString(R.string.share_fuel_total) to formatMoney(f.total, locale),
            r.getString(R.string.share_fuel_type) to f.fuelType?.let { r.getString(it.label) },
            r.getString(R.string.share_odometer) to formatDistance(f.odometerM, locale, units, r),
            r.getString(R.string.share_fuel_full) to r.getString(if (f.fullTank) R.string.share_yes else R.string.share_no),
            r.getString(R.string.share_station) to f.station,
            r.getString(R.string.share_notes) to f.notes,
        ),
    )
}

@Composable
fun reminderCard(rem: Reminder): ShareCard {
    val locale = currentLocale()
    val units = LocalUnitSystem.current
    val r = LocalResources.current
    return ShareCard(
        title = r.getString(R.string.share_reminder_title, rem.title),
        fields = listOf(
            r.getString(R.string.share_reminder_category) to r.getString(rem.category.label),
            r.getString(R.string.share_reminder_due_date) to rem.dueDate?.let { formatDate(it, locale) },
            r.getString(R.string.share_reminder_due_odometer) to rem.dueM?.let { formatDistance(it, locale, units, r) },
            r.getString(R.string.share_notes) to rem.notes,
        ),
    )
}

@Composable
fun policyShareText(p: InsurancePolicy): String = policyCard(p).text

@Composable
fun inspectionShareText(i: Inspection): String = inspectionCard(i).text

@Composable
fun recordShareText(rec: MaintenanceRecord): String = recordCard(rec).text

@Composable
fun costShareText(e: CostEntry): String = costCard(e).text

@Composable
fun fuelShareText(f: FuelRecord): String = fuelCard(f).text

@Composable
fun reminderShareText(rem: Reminder): String = reminderCard(rem).text

/** A short summary of the statistics screen: period, spending, distance, cost per distance, top categories and consumption. */
@Composable
fun statisticsShareText(report: AnalyticsReport, scope: String): String {
    val locale = currentLocale()
    val units = LocalUnitSystem.current
    val r = LocalResources.current
    val spent = report.totals.ifEmpty { listOf(Money(0, report.currency)) }.joinToString(" + ") { formatMoney(it, locale) }
    val top = report.byCategory.take(5).joinToString(", ") {
        r.getString(R.string.share_stats_category_item, r.getString(it.category.label), formatMoney(it.amount, locale))
    }
    val consumption = report.averageConsumption.entries.joinToString(", ") { (unit, m) ->
        r.getString(consumptionFormat(unit, units), formatDecimal(m.value(units), locale, 1))
    }
    return ShareText.card(
        title = r.getString(R.string.share_stats_title, scope),
        fields = listOf(
            r.getString(R.string.share_stats_period) to
                r.getString(R.string.stats_period, formatDate(report.period.from, locale), formatDate(report.period.to, locale)),
            r.getString(R.string.stats_spent) to spent,
            r.getString(R.string.stats_driven) to report.distanceM?.let { formatDistance(it, locale, units, r) },
            r.getString(R.string.share_stats_cost_per_distance) to report.costPerKm?.let { perDistanceText(it, report.currency) },
            r.getString(R.string.stats_by_category) to top,
            r.getString(R.string.share_stats_consumption) to consumption,
        ),
    )
}
