package app.garage_manager.core.csv

import app.garage_manager.core.expense.CostEntry
import app.garage_manager.core.fuel.EnergyUnit
import app.garage_manager.core.model.FuelRecord
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.model.Money
import java.math.BigDecimal

/**
 * Writes RFC 4180 CSV: comma-separated, CRLF line ends, fields with a comma, quote or line break are quoted and their
 * quotes doubled. A text cell that a spreadsheet would read as a formula (starting with = + - @, tab or CR) gets a
 * leading apostrophe, so opening the file never runs anything. Numbers are written by [number] and [money] with a
 * decimal point, never as formulas.
 */
class CsvWriter(private val out: Appendable) {

    fun row(vararg cells: Cell) = row(cells.toList())

    fun row(cells: List<Cell>) {
        cells.forEachIndexed { index, cell ->
            if (index > 0) out.append(',')
            out.append(escape(cell))
        }
        out.append("\r\n")
    }

    sealed interface Cell {
        data class Text(val value: String?) : Cell
        data class Number(val value: String) : Cell
    }

    companion object {
        fun text(value: String?): Cell = Cell.Text(value)
        fun number(value: Long?): Cell = Cell.Number(value?.toString().orEmpty())
        fun number(value: BigDecimal?): Cell = Cell.Number(value?.toPlainString().orEmpty())
        fun money(value: Money?): Cell = number(value?.toDecimal())

        fun escape(cell: Cell): String {
            val raw = when (cell) {
                is Cell.Number -> return cell.value
                is Cell.Text -> cell.value ?: return ""
            }
            val safe = if (raw.isNotEmpty() && raw[0] in FORMULA_START) "'$raw" else raw
            return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
                "\"" + safe.replace("\"", "\"\"") + "\""
            } else {
                safe
            }
        }

        private val FORMULA_START = setOf('=', '+', '-', '@', '\t', '\r')
    }
}

/**
 * The CSV files the app exports. Columns are named in English and values are machine-readable (ISO dates, enum names,
 * decimal points), so the files import the same way in any spreadsheet language.
 */
object CsvExport {
    private fun t(v: String?) = CsvWriter.text(v)

    /** A stored distance (metres) as km with up to three decimals: "87412.5". */
    private fun km(metres: Long?) = CsvWriter.number(metres?.let { BigDecimal.valueOf(it, 3).stripTrailingZeros().let { k -> if (k.scale() < 0) k.setScale(0) else k } })

    /** Fill-ups are exported metric whatever the app's unit system: litres, kWh or kg. */
    private fun unitSymbol(unit: EnergyUnit) = when (unit) {
        EnergyUnit.LIQUID -> "L"
        EnergyUnit.KWH -> "kWh"
        EnergyUnit.KG -> "kg"
    }

    /** Every cost, newest first (the expense ledger: manual expenses, fill-ups, services, insurance, ITV). */
    fun costs(out: Appendable, entries: List<CostEntry>, vehicleNames: Map<String, String>) {
        val w = CsvWriter(out)
        w.row(t("date"), t("vehicle"), t("category"), t("source"), t("description"), t("amount"), t("currency"))
        entries.forEach {
            w.row(
                t(it.date.toString()), t(vehicleNames[it.vehicleId]), t(it.category.name), t(it.source.name), t(it.title),
                CsvWriter.money(it.amount), t(it.amount.currency),
            )
        }
    }

    fun fuel(out: Appendable, records: List<FuelRecord>, vehicleNames: Map<String, String>) {
        val w = CsvWriter(out)
        w.row(
            t("date"), t("vehicle"), t("odometer_km"), t("quantity"), t("unit"), t("price_per_unit"), t("total"), t("currency"),
            t("full_tank"), t("missed_previous"), t("fuel_type"), t("station"), t("notes"),
        )
        records.sortedWith(compareBy({ it.vehicleId }, { it.date }, { it.odometerM })).forEach {
            w.row(
                t(it.date.toString()), t(vehicleNames[it.vehicleId]), km(it.odometerM), CsvWriter.number(it.quantity),
                t(unitSymbol(it.unit)), CsvWriter.number(it.pricePerUnit.stripTrailingZeros()), CsvWriter.money(it.total), t(it.total.currency), t(it.fullTank.toString()),
                t(it.missedPrevious.toString()), t(it.fuelType?.name), t(it.station), t(it.notes),
            )
        }
    }

    fun services(out: Appendable, records: List<MaintenanceRecord>, vehicleNames: Map<String, String>) {
        val w = CsvWriter(out)
        w.row(
            t("date"), t("vehicle"), t("category"), t("description"), t("odometer_km"), t("workshop"), t("cost"),
            t("currency"), t("parts"), t("next_due_date"), t("next_due_km"), t("notes"),
        )
        records.sortedWith(compareBy({ it.vehicleId }, { it.date })).forEach {
            w.row(
                t(it.date.toString()), t(vehicleNames[it.vehicleId]), t(it.category.name), t(it.description),
                km(it.odometerM), t(it.workshop), CsvWriter.money(it.cost), t(it.cost?.currency), t(it.parts),
                t(it.nextDueDate?.toString()), km(it.nextDueM), t(it.notes),
            )
        }
    }
}
