package com.example

import com.example.data.AbcSampleDataset
import com.example.engine.FinancialReportCalculator
import com.example.model.ImportedMonthlyReport
import com.example.model.MonthlyFinancialReport
import org.junit.Assert.assertEquals
import org.junit.Test

class FinancialReportCalculatorTest {

    @Test
    fun `monthly imports automatically accumulate YTD cumulative totals across months`() {
        val m1 = ImportedMonthlyReport(
            id = "r1",
            reportYear = 2026,
            reportMonth = 1,
            monthlyRevenueMillion = 4500.0,
            monthlyGrossMarginPct = 20.0,
            monthlyEbitdaMillion = 400.0,
            monthlyNetProfitMillion = 250.0,
        )
        val m2 = ImportedMonthlyReport(
            id = "r2",
            reportYear = 2026,
            reportMonth = 2,
            monthlyRevenueMillion = 5500.0,
            monthlyGrossMarginPct = 20.0,
            monthlyEbitdaMillion = 500.0,
            monthlyNetProfitMillion = 350.0,
        )

        val merged = FinancialReportCalculator.mergeAndRecalculateYtd(
            existingReports = emptyList(),
            incomingReports = listOf(m1, m2),
            userId = "u1",
            sourceFile = "P_L_Q1_2026.xlsx",
            sourceType = "XLSX_IMPORT",
        )

        assertEquals(2, merged.size)
        assertEquals("pnl_2026_01", merged[0].id)
        assertEquals(4500.0, merged[0].ytdRevenueMillion, 0.01)
        assertEquals("COMPUTED", merged[0].ytdSource)

        assertEquals("pnl_2026_02", merged[1].id)
        assertEquals(10000.0, merged[1].ytdRevenueMillion, 0.01)
        assertEquals(2000.0, merged[1].ytdGrossProfitMillion, 0.01)
        assertEquals(900.0, merged[1].ytdEbitdaMillion, 0.01)
        assertEquals(600.0, merged[1].ytdNetProfitMillion, 0.01)
        assertEquals("COMPUTED", merged[1].ytdSource)
    }

    @Test
    fun `updating an earlier month recalculates downstream computed YTD months`() {
        val existing = listOf(
            MonthlyFinancialReport(
                id = "pnl_2026_01",
                userId = "u1",
                reportYear = 2026,
                reportMonth = 1,
                periodKey = "2026-01",
                monthlyRevenueMillion = 4000.0,
                monthlyGrossProfitMillion = 800.0,
                monthlyGrossMarginPct = 20.0,
                monthlyEbitdaMillion = 300.0,
                monthlyNetProfitMillion = 200.0,
                ytdRevenueMillion = 4000.0,
                ytdGrossProfitMillion = 800.0,
                ytdGrossMarginPct = 20.0,
                ytdEbitdaMillion = 300.0,
                ytdNetProfitMillion = 200.0,
                ytdSource = "COMPUTED",
            ),
            MonthlyFinancialReport(
                id = "pnl_2026_02",
                userId = "u1",
                reportYear = 2026,
                reportMonth = 2,
                periodKey = "2026-02",
                monthlyRevenueMillion = 5000.0,
                monthlyGrossProfitMillion = 1000.0,
                monthlyGrossMarginPct = 20.0,
                monthlyEbitdaMillion = 400.0,
                monthlyNetProfitMillion = 250.0,
                ytdRevenueMillion = 9000.0,
                ytdGrossProfitMillion = 1800.0,
                ytdGrossMarginPct = 20.0,
                ytdEbitdaMillion = 700.0,
                ytdNetProfitMillion = 450.0,
                ytdSource = "COMPUTED",
            ),
        )

        val revisedJan = ImportedMonthlyReport(
            id = "r_jan_rev",
            reportYear = 2026,
            reportMonth = 1,
            monthlyRevenueMillion = 4500.0,
            monthlyGrossMarginPct = 20.0,
            monthlyEbitdaMillion = 350.0,
            monthlyNetProfitMillion = 220.0,
        )

        val recalculated = FinancialReportCalculator.mergeAndRecalculateYtd(
            existingReports = existing,
            incomingReports = listOf(revisedJan),
            userId = "u1",
            sourceFile = "T01_revised.pdf",
            sourceType = "PDF_IMPORT",
        )

        val feb = recalculated.first { it.periodKey == "2026-02" }
        assertEquals(9500.0, feb.ytdRevenueMillion, 0.01)
        assertEquals(750.0, feb.ytdEbitdaMillion, 0.01)
        assertEquals(470.0, feb.ytdNetProfitMillion, 0.01)
    }

    @Test
    fun `explicit YTD-only import preserves extracted YTD and derives monthly delta from prior month`() {
        val existingJan = MonthlyFinancialReport(
            id = "pnl_2026_01",
            userId = "u1",
            reportYear = 2026,
            reportMonth = 1,
            periodKey = "2026-01",
            monthlyRevenueMillion = 4800.0,
            monthlyGrossProfitMillion = 864.0,
            monthlyGrossMarginPct = 18.0,
            monthlyEbitdaMillion = 336.0,
            monthlyNetProfitMillion = 216.0,
            ytdRevenueMillion = 4800.0,
            ytdGrossProfitMillion = 864.0,
            ytdGrossMarginPct = 18.0,
            ytdEbitdaMillion = 336.0,
            ytdNetProfitMillion = 216.0,
            ytdSource = "COMPUTED",
        )

        val febYtdOnly = ImportedMonthlyReport(
            id = "r_feb_ytd",
            reportYear = 2026,
            reportMonth = 2,
            monthlyRevenueMillion = 0.0,
            hasExplicitYtd = true,
            ytdRevenueMillion = 10000.0,
            ytdGrossProfitMillion = 1864.0,
            ytdGrossMarginPct = 18.64,
            ytdEbitdaMillion = 736.0,
            ytdNetProfitMillion = 450.0,
        )

        val merged = FinancialReportCalculator.mergeAndRecalculateYtd(
            existingReports = listOf(existingJan),
            incomingReports = listOf(febYtdOnly),
            userId = "u1",
            sourceFile = "LuyKe_T2_2026.pdf",
            sourceType = "PDF_IMPORT",
        )

        val feb = merged.first { it.periodKey == "2026-02" }
        assertEquals("EXTRACTED", feb.ytdSource)
        assertEquals(10000.0, feb.ytdRevenueMillion, 0.01)
        assertEquals(5200.0, feb.monthlyRevenueMillion, 0.01)
        assertEquals(400.0, feb.monthlyEbitdaMillion, 0.01)
    }

    @Test
    fun `ABC sample monthly reports reconcile to 60B annual revenue and 4_2B EBITDA`() {
        val reports = AbcSampleDataset.monthlyReports
        assertEquals(12, reports.size)
        assertEquals(60000.0, reports.last().ytdRevenueMillion, 0.01)
        assertEquals(10800.0, reports.last().ytdGrossProfitMillion, 0.01)
        assertEquals(4200.0, reports.last().ytdEbitdaMillion, 0.01)
    }
}
