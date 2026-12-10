package app.garage_manager.ui.format

import android.content.res.Resources
import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import app.garage_manager.R
import app.garage_manager.core.fuel.Consumption
import app.garage_manager.core.fuel.EnergyUnit
import app.garage_manager.core.model.Money
import app.garage_manager.core.settings.UnitSystem
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Currency
import java.util.Locale

/** The locale the UI is currently shown in (follows the per-app language). */
@Composable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

fun formatNumber(value: Long, locale: Locale): String = NumberFormat.getIntegerInstance(locale).format(value)

fun formatMoney(money: Money, locale: Locale): String =
    NumberFormat.getCurrencyInstance(locale).apply { currency = Currency.getInstance(money.currency) }
        .format(money.toDecimal())

fun formatDate(date: LocalDate, locale: Locale): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(date)

/** Metric or US units, from Settings; provided at the root by MainActivity. */
val LocalUnitSystem = staticCompositionLocalOf { UnitSystem.METRIC }

/** A stored distance in metres, shown in the user's units: "87,412 km" / "54,316 mi". */
@Composable
fun distanceText(metres: Long): String = formatDistance(metres, currentLocale(), LocalUnitSystem.current, LocalResources.current)

/** [distanceText] outside composition (notifications). */
fun formatDistance(metres: Long, locale: Locale, units: UnitSystem, resources: Resources): String =
    resources.getString(if (units == UnitSystem.US) R.string.unit_mi else R.string.unit_km, formatNumber(units.metresToDisplay(metres), locale))

/** "km" or "mi". */
@Composable
fun distanceUnitLabel(): String =
    stringResource(if (LocalUnitSystem.current == UnitSystem.US) R.string.unit_mi_label else R.string.unit_km_label)

/** A fill-up quantity in its unit, two decimals: "24.50 L", "6.47 gal", "42.50 kWh". */
@Composable
fun quantityText(milli: Long, unit: EnergyUnit): String {
    val units = LocalUnitSystem.current
    val res = when (unit) {
        EnergyUnit.LIQUID -> if (units == UnitSystem.US) R.string.fuel_gallons_value else R.string.fuel_litres_value
        EnergyUnit.KWH -> R.string.fuel_kwh_value
        EnergyUnit.KG -> R.string.fuel_kg_value
    }
    return stringResource(res, formatDecimal(unit.milliToDisplay(milli, units), currentLocale(), 2))
}

/** The format of a consumption figure: L/100 km or mpg, kWh or kg per 100 km or per 100 mi. */
@StringRes
fun consumptionFormat(unit: EnergyUnit, units: UnitSystem): Int = when (unit) {
    EnergyUnit.LIQUID -> if (units == UnitSystem.US) R.string.fuel_mpg_value else R.string.fuel_consumption_value
    EnergyUnit.KWH -> if (units == UnitSystem.US) R.string.fuel_kwh_per_100mi_value else R.string.fuel_kwh_per_100km_value
    EnergyUnit.KG -> if (units == UnitSystem.US) R.string.fuel_kg_per_100mi_value else R.string.fuel_kg_per_100km_value
}

/** A measured stretch (or stretches added up) in the user's units: "6.0 L/100 km", "39.2 mpg". */
@Composable
fun consumptionText(measured: Consumption.Measured): String {
    val units = LocalUnitSystem.current
    return stringResource(consumptionFormat(measured.unit, units), formatDecimal(measured.value(units), currentLocale(), 1))
}

/** An already converted consumption figure with its unit. */
@Composable
fun consumptionText(value: BigDecimal, unit: EnergyUnit): String =
    stringResource(consumptionFormat(unit, LocalUnitSystem.current), formatDecimal(value, currentLocale(), 1))

/** A price per litre (kWh, kg) shown per the display unit with its unit: "1,559 €/L", "$3.459/gal". */
@Composable
fun pricePerUnitText(perCanonical: BigDecimal, unit: EnergyUnit, currency: String = Money.DEFAULT_CURRENCY): String {
    val units = LocalUnitSystem.current
    val res = when (unit) {
        EnergyUnit.LIQUID -> if (units == UnitSystem.US) R.string.price_per_gallon_value else R.string.price_per_litre_value
        EnergyUnit.KWH -> R.string.price_per_kwh_value
        EnergyUnit.KG -> R.string.price_per_kg_value
    }
    return stringResource(res, formatPricePerUnit(unit.priceToDisplay(perCanonical, units), currentLocale(), currency))
}

/** An amount per km shown per km or per mile, three decimals: "0,090 €". */
@Composable
fun perDistanceText(perKm: BigDecimal, currency: String = Money.DEFAULT_CURRENCY): String =
    formatPricePerUnit(LocalUnitSystem.current.perKmToDisplay(perKm), currentLocale(), currency)

/** The label of the quantity field: Litres, Gallons (US), Energy (kWh), Quantity (kg). */
@Composable
fun quantityFieldLabel(unit: EnergyUnit): String = stringResource(
    when (unit) {
        EnergyUnit.LIQUID -> if (LocalUnitSystem.current == UnitSystem.US) R.string.field_gallons else R.string.field_litres
        EnergyUnit.KWH -> R.string.field_kwh
        EnergyUnit.KG -> R.string.field_kg
    },
)

/** The label of the price field: per litre, gallon, kWh or kg. */
@Composable
fun priceFieldLabel(unit: EnergyUnit): String = stringResource(
    when (unit) {
        EnergyUnit.LIQUID -> if (LocalUnitSystem.current == UnitSystem.US) R.string.field_price_per_gallon else R.string.field_price_per_litre
        EnergyUnit.KWH -> R.string.field_price_per_kwh
        EnergyUnit.KG -> R.string.field_price_per_kg
    },
)

@Composable
fun dateText(date: LocalDate): String = formatDate(date, currentLocale())

@Composable
fun moneyText(money: Money): String = formatMoney(money, currentLocale())

/** A unit price or a rate per km, always with three decimals: "1,559 €". */
fun formatPricePerUnit(value: BigDecimal, locale: Locale, currency: String = Money.DEFAULT_CURRENCY): String =
    NumberFormat.getCurrencyInstance(locale).apply {
        this.currency = Currency.getInstance(currency)
        minimumFractionDigits = 3
        maximumFractionDigits = 3
    }.format(value)

/** A decimal with a fixed number of decimals in the UI locale: "24,50". */
fun formatDecimal(value: BigDecimal, locale: Locale, fractionDigits: Int): String =
    NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = fractionDigits
        maximumFractionDigits = fractionDigits
    }.format(value)

/** A share given as 0–100 (e.g. 75.0), shown in the locale's percent style: "75.0%" / "75,0 %". */
fun formatPercent(percent: BigDecimal, locale: Locale): String =
    NumberFormat.getPercentInstance(locale).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }.format(percent.movePointLeft(2))

/** A short month and two-digit year in the locale's own order and style ("Jan 05", "ene 05"), for chart axes. */
fun shortMonthYear(month: YearMonth, locale: Locale): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMyy"), locale).format(month)

/** "December" / "Diciembre". */
fun monthName(month: Month, locale: Locale): String =
    month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }
