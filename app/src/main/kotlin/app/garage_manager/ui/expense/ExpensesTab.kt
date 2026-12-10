package app.garage_manager.ui.expense

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.garage_manager.R
import app.garage_manager.ui.components.RowDelete
import app.garage_manager.ui.components.RowMenuButton
import app.garage_manager.ui.components.costShareText
import app.garage_manager.core.expense.CategoryTotal
import app.garage_manager.core.expense.CostEntry
import app.garage_manager.core.expense.CostSource
import app.garage_manager.core.model.Money
import app.garage_manager.ui.components.Caption
import app.garage_manager.ui.components.Hint
import app.garage_manager.ui.components.Panel
import app.garage_manager.ui.components.SectionLabel
import app.garage_manager.ui.components.panelItems
import app.garage_manager.ui.format.currentLocale
import app.garage_manager.ui.format.dateText
import app.garage_manager.ui.format.formatMoney
import app.garage_manager.ui.format.formatPercent
import app.garage_manager.ui.format.distanceText
import app.garage_manager.ui.format.monthName
import app.garage_manager.ui.format.moneyText
import app.garage_manager.ui.format.distanceUnitLabel
import app.garage_manager.ui.format.perDistanceText
import app.garage_manager.labels.label
import app.garage_manager.ui.theme.NumberStyles
import java.math.BigDecimal
import java.time.Month

/** Everything the Expenses tab shows; built from all cost sources in the view model. */
data class ExpenseOverview(
    val entries: List<CostEntry>,
    /** Per currency, largest first. */
    val thisMonth: List<Money>,
    val thisYear: List<Money>,
    val byCategory: List<CategoryTotal>,
    /** Months of this year with costs, in calendar order. */
    val byMonth: List<Pair<Month, Money>>,
    val costPerKm: BigDecimal?,
    val distanceM: Long,
    /** The currency of the breakdowns and cost per km. */
    val currency: String = Money.DEFAULT_CURRENCY,
    /** Some costs are in another currency: they appear in the totals and the list but not in the breakdowns. */
    val mixedCurrencies: Boolean = false,
)

class ExpenseActions(
    val add: () -> Unit,
    /** Opens the read-only detail of the entry. */
    val view: (CostEntry) -> Unit,
    /** Opens the editor that owns the entry: the expense, the fill-up or the service. */
    val open: (CostEntry) -> Unit,
)

fun LazyListScope.expensesTab(overview: ExpenseOverview?, actions: ExpenseActions, onDelete: (CostEntry) -> Unit) {
    item {
        Button(onClick = actions.add, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Add, contentDescription = null, Modifier.size(18.dp))
            Text(stringResource(R.string.expense_add), Modifier.padding(start = 8.dp))
        }
    }
    item { Hint(stringResource(R.string.expense_hint_auto)) }
    if (overview == null) return
    if (overview.entries.isEmpty()) {
        item { Hint(stringResource(R.string.expense_none)) }
        return
    }

    item { Figures(overview) }
    if (overview.mixedCurrencies) item { Hint(stringResource(R.string.stats_currency_note, overview.currency)) }

    item { SectionLabel(R.string.expense_by_category) }
    item {
        if (overview.byCategory.isEmpty()) {
            Hint(stringResource(R.string.expense_none_this_year))
        } else {
            Panel {
                Column {
                    overview.byCategory.forEachIndexed { index, total ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        CategoryRow(total)
                    }
                }
            }
        }
    }

    if (overview.byMonth.isNotEmpty()) {
        item { SectionLabel(R.string.expense_by_month) }
        item {
            Panel {
                Column {
                    overview.byMonth.forEachIndexed { index, (month, amount) ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        LabelValueRow(monthName(month, currentLocale()), moneyText(amount))
                    }
                }
            }
        }
    }

    item { SectionLabel(R.string.expense_all) }
    panelItems(overview.entries, key = { "${it.source}:${it.sourceId}" }) { entry ->
        CostRow(entry, onClick = { actions.view(entry) }, onEdit = { actions.open(entry) }, onDelete = { onDelete(entry) })
    }
}

@Composable
private fun Figures(overview: ExpenseOverview) {
    val locale = currentLocale()
    Panel {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Totals(stringResource(R.string.fuel_stat_this_month), overview.thisMonth, Modifier.weight(1f))
                Totals(stringResource(R.string.fuel_stat_this_year), overview.thisYear, Modifier.weight(1f))
            }
            overview.costPerKm?.let { perKm ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Caption(stringResource(R.string.expense_cost_per_km, distanceUnitLabel()))
                    Text(perDistanceText(perKm, overview.currency), style = NumberStyles.large)
                    Text(
                        stringResource(R.string.expense_cost_per_km_basis, distanceText(overview.distanceM)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** One line per currency; amounts in different currencies are never added together. */
@Composable
private fun Totals(label: String, amounts: List<Money>, modifier: Modifier) {
    val locale = currentLocale()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Caption(label)
        if (amounts.isEmpty()) {
            Text(formatMoney(Money(0), locale), style = NumberStyles.large)
        } else {
            amounts.forEach { Text(formatMoney(it, locale), style = NumberStyles.large) }
        }
    }
}

@Composable
private fun CategoryRow(total: CategoryTotal) {
    LabelValueRow(
        stringResource(total.category.label),
        moneyText(total.amount),
        detail = formatPercent(total.percent, currentLocale()),
    )
}

@Composable
private fun LabelValueRow(label: String, value: String, detail: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        detail?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(value, style = NumberStyles.medium)
    }
}

/** One cost: category, optional title, date and source in words, amount. [prefix] goes before the date line. */
@Composable
fun CostRow(entry: CostEntry, onClick: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, prefix: String? = null) {
    val source = stringResource(entry.source.label)
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(entry.category.label), style = MaterialTheme.typography.titleSmall)
                entry.title?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Text(
                    listOfNotNull(prefix, dateText(entry.date), source).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(moneyText(entry.amount), style = NumberStyles.medium)
            val (deleteTitle, deleteBody) = when (entry.source) {
                CostSource.MANUAL -> R.string.expense_delete_title to R.string.expense_delete_body
                CostSource.FUEL -> R.string.fuel_delete_title to R.string.fuel_delete_body
                CostSource.MAINTENANCE -> R.string.service_delete_title to R.string.service_delete_body
                CostSource.INSURANCE -> R.string.policy_delete_title to R.string.policy_delete_body
                CostSource.INSPECTION -> R.string.inspection_delete_title to R.string.inspection_delete_body
            }
            RowMenuButton(onEdit, stringResource(entry.category.label), costShareText(entry), RowDelete(deleteTitle, deleteBody, onDelete))
        }
    }
}
