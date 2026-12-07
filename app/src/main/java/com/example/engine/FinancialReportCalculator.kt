package com.example.engine

import com.example.model.ImportedFinancialReportUpdate
import com.example.model.ImportedMonthlyReport
import com.example.model.MonthlyFinancialReport

/**
 * Deterministic calculator that normalizes imported Monthly P&L statements and
 * automatically computes or reconciles Year-To-Date (YTD / Lũy kế năm) cumulative totals.
 */
object FinancialReportCalculator {

    fun reportDocId(year: Int, month: Int): String {
        val y = year.coerceIn(2000, 2100)
        val m = month.coerceIn(1, 12).toString().padStart(2, '0')
        return "pnl_${y}_${m}"
    }

    fun periodKey(year: Int, month: Int): String {
        val y = year.coerceIn(2000, 2100)
        val m = month.coerceIn(1, 12).toString().padStart(2, '0')
        return "${y}-${m}"
    }

    /**
     * Merges incoming monthly/YTD reports with already persisted reports and returns
     * all reports for impacted years with updated monthly figures and YTD cumulative totals.
     */
    fun mergeAndRecalculateYtd(
        existingReports: List<MonthlyFinancialReport>,
        incomingReports: List<ImportedMonthlyReport>,
        userId: String,
        sourceFile: String,
        sourceType: String,
    ): List<MonthlyFinancialReport> {
        if (incomingReports.isEmpty()) return emptyList()

        val byPeriod = existingReports.associateBy {
            periodKey(it.reportYear.toInt(), it.reportMonth.toInt())
        }.toMutableMap()

        val touchedYears = mutableSetOf<Int>()
        val cleanSourceFile = sourceFile.trim().ifBlank { "Imported Report" }.take(120)
        val cleanProvenance = sourceType.trim().ifBlank { "IMPORT" }.take(120)

        for (inc in incomingReports) {
            val year = inc.reportYear.coerceIn(2000, 2100)
            val month = inc.reportMonth.coerceIn(1, 12)
            val key = periodKey(year, month)
            touchedYears += year

            var rev = inc.monthlyRevenueMillion.coerceAtLeast(0.0)
            var cogs = inc.monthlyCogsMillion.coerceAtLeast(0.0)
            var gp = inc.monthlyGrossProfitMillion
            var margin = inc.monthlyGrossMarginPct.coerceIn(0.0, 100.0)
            var opex = inc.monthlyOpexMillion.coerceAtLeast(0.0)
            var ebitda = inc.monthlyEbitdaMillion
            var netProfit = inc.monthlyNetProfitMillion

            val ytdRev = inc.ytdRevenueMillion.coerceAtLeast(0.0)
            val hasExplicitYtd = inc.hasExplicitYtd && ytdRev > 0.0
            var ytdGp = inc.ytdGrossProfitMillion
            var ytdMargin = inc.ytdGrossMarginPct.coerceIn(0.0, 100.0)
            val ytdEbitda = inc.ytdEbitdaMillion
            val ytdNet = inc.ytdNetProfitMillion

            if (hasExplicitYtd) {
                if (ytdGp == 0.0 && ytdMargin > 0.0) {
                    ytdGp = ytdRev * (ytdMargin / 100.0)
                }
                if (ytdMargin == 0.0 && ytdRev > 0.0 && ytdGp != 0.0) {
                    ytdMargin = ((ytdGp / ytdRev) * 100.0).coerceIn(0.0, 100.0)
                }
            }

            // If file only gave YTD cumulative figures (no standalone monthly column), derive month = YTD(M) - YTD(M-1)
            if (rev == 0.0 && hasExplicitYtd) {
                if (month == 1) {
                    rev = ytdRev
                    gp = ytdGp
                    margin = ytdMargin
                    ebitda = ytdEbitda
                    netProfit = ytdNet
                    cogs = (rev - gp).coerceAtLeast(0.0)
                } else {
                    val prevMonth = byPeriod.values
                        .filter { it.reportYear.toInt() == year && it.reportMonth.toInt() < month && it.ytdRevenueMillion > 0.0 }
                        .maxByOrNull { it.reportMonth }
                    if (prevMonth != null && ytdRev >= prevMonth.ytdRevenueMillion) {
                        rev = (ytdRev - prevMonth.ytdRevenueMillion).coerceAtLeast(0.0)
                        gp = ytdGp - prevMonth.ytdGrossProfitMillion
                        margin = if (rev > 0.0) ((gp / rev) * 100.0).coerceIn(0.0, 100.0) else ytdMargin
                        ebitda = ytdEbitda - prevMonth.ytdEbitdaMillion
                        netProfit = ytdNet - prevMonth.ytdNetProfitMillion
                        cogs = (rev - gp).coerceAtLeast(0.0)
                    }
                }
            } else {
                // Reconcile monthly GP / COGS / Margin / OpEx
                if (rev > 0.0) {
                    when {
                        gp != 0.0 && cogs == 0.0 -> cogs = (rev - gp).coerceAtLeast(0.0)
                        gp == 0.0 && cogs > 0.0 -> gp = rev - cogs
                        gp == 0.0 && margin > 0.0 -> {
                            gp = rev * (margin / 100.0)
                            cogs = (rev - gp).coerceAtLeast(0.0)
                        }
                    }
                    if (margin == 0.0 && gp != 0.0) {
                        margin = ((gp / rev) * 100.0).coerceIn(0.0, 100.0)
                    }
                    if (opex == 0.0 && gp > ebitda && ebitda != 0.0) {
                        opex = (gp - ebitda).coerceAtLeast(0.0)
                    }
                }
            }

            byPeriod[key] = MonthlyFinancialReport(
                id = reportDocId(year, month),
                userId = userId,
                reportYear = year.toLong(),
                reportMonth = month.toLong(),
                periodKey = key,
                monthlyRevenueMillion = rev,
                monthlyCogsMillion = cogs,
                monthlyGrossProfitMillion = gp,
                monthlyGrossMarginPct = margin,
                monthlyOpexMillion = opex,
                monthlyEbitdaMillion = ebitda,
                monthlyNetProfitMillion = netProfit,
                ytdRevenueMillion = if (hasExplicitYtd) ytdRev else 0.0,
                ytdGrossProfitMillion = if (hasExplicitYtd) ytdGp else 0.0,
                ytdGrossMarginPct = if (hasExplicitYtd) ytdMargin else 0.0,
                ytdEbitdaMillion = if (hasExplicitYtd) ytdEbitda else 0.0,
                ytdNetProfitMillion = if (hasExplicitYtd) ytdNet else 0.0,
                ytdSource = if (hasExplicitYtd) "EXTRACTED" else "COMPUTED",
                sourceFile = cleanSourceFile,
                provenance = cleanProvenance,
                createdAt = byPeriod[key]?.createdAt,
            )
        }

        val updatedReports = mutableListOf<MonthlyFinancialReport>()

        for (year in touchedYears.sorted()) {
            val yearReports = byPeriod.values
                .filter { it.reportYear.toInt() == year }
                .sortedBy { it.reportMonth }

            var accRev = 0.0
            var accGp = 0.0
            var accEbitda = 0.0
            var accNet = 0.0

            for (rep in yearReports) {
                val useExtractedYtd = rep.ytdSource == "EXTRACTED" && rep.ytdRevenueMillion > 0.0
                if (useExtractedYtd) {
                    accRev = rep.ytdRevenueMillion
                    accGp = rep.ytdGrossProfitMillion
                    accEbitda = rep.ytdEbitdaMillion
                    accNet = rep.ytdNetProfitMillion
                    val ytdMargin = if (accRev > 0.0) {
                        if (rep.ytdGrossMarginPct > 0.0) rep.ytdGrossMarginPct
                        else ((accGp / accRev) * 100.0).coerceIn(0.0, 100.0)
                    } else 0.0
                    updatedReports += rep.copy(ytdGrossMarginPct = ytdMargin)
                } else {
                    accRev += rep.monthlyRevenueMillion
                    accGp += rep.monthlyGrossProfitMillion
                    accEbitda += rep.monthlyEbitdaMillion
                    accNet += rep.monthlyNetProfitMillion
                    val ytdMargin = if (accRev > 0.0) {
                        ((accGp / accRev) * 100.0).coerceIn(0.0, 100.0)
                    } else rep.monthlyGrossMarginPct
                    updatedReports += rep.copy(
                        ytdRevenueMillion = accRev,
                        ytdGrossProfitMillion = accGp,
                        ytdGrossMarginPct = ytdMargin,
                        ytdEbitdaMillion = accEbitda,
                        ytdNetProfitMillion = accNet,
                        ytdSource = "COMPUTED",
                    )
                }
            }
        }

        return updatedReports
    }

    /**
     * Derives annualized company baseline metrics from the latest stored period report
     * so FinancialEngine working-capital ratios stay calibrated.
     */
    fun deriveProfileBaseline(
        reports: List<MonthlyFinancialReport>,
        explicitReportUpdate: ImportedFinancialReportUpdate?,
    ): Triple<Double?, Double?, Double?> {
        val latest = reports.maxWithOrNull(compareBy<MonthlyFinancialReport> { it.reportYear }.thenBy { it.reportMonth })
            ?: return Triple(
                explicitReportUpdate?.annualRevenueMillion,
                explicitReportUpdate?.grossMarginPct,
                explicitReportUpdate?.ebitdaMillion
            )

        val monthCount = latest.reportMonth.coerceIn(1L, 12L).toDouble()
        val annualizedRev = when {
            explicitReportUpdate?.annualRevenueMillion != null && explicitReportUpdate.annualRevenueMillion > 0.0 ->
                explicitReportUpdate.annualRevenueMillion
            latest.ytdRevenueMillion > 0.0 -> latest.ytdRevenueMillion * (12.0 / monthCount)
            latest.monthlyRevenueMillion > 0.0 -> latest.monthlyRevenueMillion * 12.0
            else -> null
        }
        val margin = explicitReportUpdate?.grossMarginPct
            ?: latest.ytdGrossMarginPct.takeIf { it > 0.0 }
            ?: latest.monthlyGrossMarginPct.takeIf { it > 0.0 }
        val annualizedEbitda = when {
            explicitReportUpdate?.ebitdaMillion != null -> explicitReportUpdate.ebitdaMillion
            latest.ytdRevenueMillion > 0.0 -> latest.ytdEbitdaMillion * (12.0 / monthCount)
            latest.monthlyRevenueMillion > 0.0 -> latest.monthlyEbitdaMillion * 12.0
            else -> null
        }
        return Triple(annualizedRev, margin, annualizedEbitda)
    }
}
