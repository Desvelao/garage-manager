package app.garage_manager.core.csv

import app.garage_manager.core.expense.CostEntry
import app.garage_manager.core.expense.CostSource
import app.garage_manager.core.model.ExpenseCategory
import app.garage_manager.core.model.Money
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class CsvTest {
    private fun t(s: String?) = CsvWriter.escape(CsvWriter.text(s))

    @Test
    fun quotesOnlyWhenNeeded() {
        assertEquals("plain", t("plain"))
        assertEquals("\"a,b\"", t("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", t("say \"hi\""))
        assertEquals("\"two\nlines\"", t("two\nlines"))
        assertEquals("", t(null))
    }

    @Test
    fun formulasAreNeutralised() {
        assertEquals("'=SUM(A1)", t("=SUM(A1)"))
        assertEquals("'+34 600", t("+34 600"))
        assertEquals("'-5% off", t("-5% off"))
        assertEquals("\"'@cmd,x\"", t("@cmd,x"))
    }

    @Test
    fun numbersAreWrittenAsIs() {
        assertEquals("-12.50", CsvWriter.escape(CsvWriter.money(Money(-1_250))))
        assertEquals("", CsvWriter.escape(CsvWriter.number(null as Long?)))
    }

    @Test
    fun costsFile() {
        val out = StringBuilder()
        val entry = CostEntry(CostSource.MANUAL, "e1", "v1", ExpenseCategory.TOLLS, LocalDate.parse("2026-03-01"), Money(1_995), "AP-7, Barcelona")
        CsvExport.costs(out, listOf(entry), mapOf("v1" to "Ibiza"))
        assertEquals(
            "date,vehicle,category,source,description,amount,currency\r\n" +
                "2026-03-01,Ibiza,TOLLS,MANUAL,\"AP-7, Barcelona\",19.95,EUR\r\n",
            out.toString(),
        )
    }
}
