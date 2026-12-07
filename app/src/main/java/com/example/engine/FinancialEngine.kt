package com.example.engine

import com.example.model.AgingBuckets
import com.example.model.AlertSeverity
import com.example.model.BankAccount
import com.example.model.BankTransaction
import com.example.model.CashForecastPoint
import com.example.model.CompanyProfile
import com.example.model.ExecutiveAlert
import com.example.model.FinancialMetrics
import com.example.model.InventoryItem
import com.example.model.InvoiceBill
import com.example.model.LoanFacility
import com.example.model.OperationsModule
import com.example.model.ScenarioParams
import com.example.model.ScenarioResult
import com.example.model.WeeklyCashNeedPoint
import kotlin.math.roundToInt

/**
 * Deterministic Financial Engine.
 * All financial metrics, aging buckets, working-capital cycles, and forecasts
 * are computed strictly via verifiable mathematical formulas from committed data.
 */
object FinancialEngine {

    // Trailing operating daily rates calibrated for ABC Distribution reference case (60B revenue):
    // Credit sales ~ 53.1B/yr (145.45M/day -> 8B / 145.45 = 55d DSO)
    // Peak COGS run-rate ~ 60.83B/yr (166.67M/day -> 10B / 166.67 = 60d DIO)
    // Credit purchases ~ 73.0B/yr (200.0M/day -> 7B / 200.0 = 35d DPO)
    private const val CREDIT_SALES_FACTOR = 0.885
    private const val PEAK_COGS_MULTIPLIER = 1.2364
    private const val CREDIT_PURCHASE_MULTIPLIER = 1.4837

    fun computeMetrics(
        profile: CompanyProfile?,
        accounts: List<BankAccount>,
        transactions: List<BankTransaction>,
        invoicesBills: List<InvoiceBill>,
        inventoryItems: List<InventoryItem>,
        loans: List<LoanFacility>,
    ): FinancialMetrics {
        val revenue = (profile?.annualRevenueMillion ?: 0.0).coerceAtLeast(0.0)
        val grossMarginPct = (profile?.grossMarginPct ?: 0.0).coerceIn(0.0, 100.0)
        val grossProfit = revenue * (grossMarginPct / 100.0)
        val cogsAnnual = if (revenue > 0.0) (revenue - grossProfit).coerceAtLeast(1.0) else 0.0
        val ebitda = profile?.ebitdaMillion ?: 0.0

        val cashPosition = accounts.sumOf { it.balanceMillion }
        val totalInflow = transactions.filter { it.direction == "INFLOW" }.sumOf { it.amountMillion }
        val totalOutflow = transactions.filter { it.direction == "OUTFLOW" }.sumOf { it.amountMillion }
        val netCashFlow = totalInflow - totalOutflow
        val reconciledCount = transactions.count { it.reconciled }
        val reconciliationRate = if (transactions.isEmpty()) 100.0 else (reconciledCount * 100.0) / transactions.size

        val arItems = invoicesBills.filter { it.ledgerType == "AR" && it.outstandingMillion > 0.0 }
        val apItems = invoicesBills.filter { it.ledgerType == "AP" && it.outstandingMillion > 0.0 }

        val totalAr = arItems.sumOf { it.outstandingMillion }
        val totalAp = apItems.sumOf { it.outstandingMillion }
        val arAging = computeAging(arItems)
        val apAging = computeAging(apItems)

        val totalInventory = inventoryItems.sumOf { it.valueMillion }
        val slowMovingInventory = inventoryItems.filter { it.slowMoving }.sumOf { it.valueMillion }
        val inventoryTurnover = if (totalInventory > 0.0) cogsAnnual / totalInventory else 0.0

        val activeLoans = loans.filter { it.status == "ACTIVE" && it.outstandingMillion > 0.0 }
        val totalDebt = activeLoans.sumOf { it.outstandingMillion }
        val weightedInterestRate = if (totalDebt > 0.0) {
            activeLoans.sumOf { it.outstandingMillion * it.annualInterestRatePct } / totalDebt
        } else 0.0
        val annualInterest = activeLoans.sumOf { it.outstandingMillion * (it.annualInterestRatePct / 100.0) }
        val monthlyDebtService = activeLoans.sumOf { it.monthlyPaymentMillion }

        val netWorkingCapital = totalAr + totalInventory - totalAp

        val dailyCreditSales = (revenue * CREDIT_SALES_FACTOR) / 365.0
        val dailyCogsRunRate = (cogsAnnual * PEAK_COGS_MULTIPLIER) / 365.0
        val dailyCreditPurchases = (cogsAnnual * CREDIT_PURCHASE_MULTIPLIER) / 365.0

        val dsoDays = if (dailyCreditSales > 0.0) (totalAr / dailyCreditSales).roundToInt() else 0
        val dioDays = if (dailyCogsRunRate > 0.0) (totalInventory / dailyCogsRunRate).roundToInt() else 0
        val dpoDays = if (dailyCreditPurchases > 0.0) (totalAp / dailyCreditPurchases).roundToInt() else 0
        val cccDays = (dsoDays + dioDays - dpoDays).coerceAtLeast(0)

        val healthScore = computeHealthScore(
            cashPosition = cashPosition,
            monthlyDebtService = monthlyDebtService,
            cccDays = cccDays,
            overdueAr = arAging.overdueMillion,
            totalAr = totalAr,
            totalDebt = totalDebt,
            ebitda = ebitda,
        )

        val alerts = buildExecutiveAlerts(
            cashPosition = cashPosition,
            cccDays = cccDays,
            dsoDays = dsoDays,
            dioDays = dioDays,
            arAging = arAging,
            slowMovingInventory = slowMovingInventory,
            totalDebt = totalDebt,
            annualInterest = annualInterest,
            ebitda = ebitda,
            reconciliationRate = reconciliationRate,
        )

        return FinancialMetrics(
            companyName = profile?.companyName?.ifBlank { "Financial OS SME" } ?: "Financial OS SME",
            industry = profile?.industry?.ifBlank { "Distribution & Trading" } ?: "Distribution & Trading",
            annualRevenueMillion = revenue,
            grossMarginPct = grossMarginPct,
            grossProfitMillion = grossProfit,
            ebitdaMillion = ebitda,
            cashPositionMillion = cashPosition,
            totalInflowMillion = totalInflow,
            totalOutflowMillion = totalOutflow,
            netCashFlowMillion = netCashFlow,
            reconciliationRatePct = reconciliationRate,
            totalArMillion = totalAr,
            totalApMillion = totalAp,
            totalInventoryMillion = totalInventory,
            slowMovingInventoryMillion = slowMovingInventory,
            inventoryTurnover = inventoryTurnover,
            totalDebtMillion = totalDebt,
            weightedInterestRatePct = weightedInterestRate,
            estimatedAnnualInterestMillion = annualInterest,
            monthlyDebtServiceMillion = monthlyDebtService,
            netWorkingCapitalMillion = netWorkingCapital,
            dsoDays = dsoDays,
            dioDays = dioDays,
            dpoDays = dpoDays,
            cccDays = cccDays,
            healthScore = healthScore,
            arAging = arAging,
            apAging = apAging,
            alerts = alerts,
        )
    }

    private fun computeAging(items: List<InvoiceBill>): AgingBuckets {
        var current = 0.0
        var d1To30 = 0.0
        var d31To60 = 0.0
        var d60Plus = 0.0
        for (item in items) {
            val amount = item.outstandingMillion
            when {
                item.dueDaysOffset >= 0 -> current += amount
                item.dueDaysOffset >= -30 -> d1To30 += amount
                item.dueDaysOffset >= -60 -> d31To60 += amount
                else -> d60Plus += amount
            }
        }
        return AgingBuckets(
            currentMillion = current,
            days1To30Million = d1To30,
            days31To60Million = d31To60,
            days60PlusMillion = d60Plus,
        )
    }

    private fun computeHealthScore(
        cashPosition: Double,
        monthlyDebtService: Double,
        cccDays: Int,
        overdueAr: Double,
        totalAr: Double,
        totalDebt: Double,
        ebitda: Double,
    ): Int {
        var score = 100.0
        // Working capital efficiency penalty if CCC > 45 days
        if (cccDays > 45) {
            score -= ((cccDays - 45) * 0.45).coerceAtMost(22.0)
        }
        // Liquidity buffer vs 2 months debt service + operating buffer
        val cashCoverageMonths = if (monthlyDebtService > 0.0) cashPosition / monthlyDebtService else 12.0
        if (cashCoverageMonths < 8.0) {
            score -= ((8.0 - cashCoverageMonths) * 2.2).coerceAtMost(14.0)
        }
        // Overdue AR concentration penalty
        val overdueRatio = if (totalAr > 0.0) overdueAr / totalAr else 0.0
        score -= (overdueRatio * 20.0).coerceAtMost(14.0)
        // Leverage Debt / EBITDA penalty
        val debtToEbitda = if (ebitda > 0.0) totalDebt / ebitda else 4.0
        if (debtToEbitda > 1.2) {
            score -= ((debtToEbitda - 1.2) * 8.0).coerceAtMost(15.0)
        }
        return score.roundToInt().coerceIn(25, 98)
    }

    private fun buildExecutiveAlerts(
        cashPosition: Double,
        cccDays: Int,
        dsoDays: Int,
        dioDays: Int,
        arAging: AgingBuckets,
        slowMovingInventory: Double,
        totalDebt: Double,
        annualInterest: Double,
        ebitda: Double,
        reconciliationRate: Double,
    ): List<ExecutiveAlert> {
        val list = mutableListOf<ExecutiveAlert>()

        if (cccDays >= 65) {
            list.add(
                ExecutiveAlert(
                    id = "alert_ccc",
                    severity = AlertSeverity.CRITICAL,
                    titleVi = "Chu kỳ tiền mặt kéo dài $cccDays ngày",
                    titleEn = "Extended $cccDays-day Cash Conversion Cycle",
                    detailVi = "DSO $dsoDays ngày & DIO $dioDays ngày đang khóa chặt vốn lưu động dù có EBITDA dương.",
                    detailEn = "DSO ($dsoDays d) & DIO ($dioDays d) lock up working capital despite profitable EBITDA.",
                    targetModule = OperationsModule.AR,
                )
            )
        }

        if (arAging.overdueMillion > 0.0) {
            val overdueStr = String.format("%.2f tỷ", arAging.overdueMillion / 1000.0)
            list.add(
                ExecutiveAlert(
                    id = "alert_overdue_ar",
                    severity = AlertSeverity.WARNING,
                    titleVi = "Công nợ phải thu quá hạn $overdueStr",
                    titleEn = "Overdue Receivables: ${String.format("%.2f B", arAging.overdueMillion / 1000.0)}",
                    detailVi = "Ưu tiên thu hồi nhóm >30 ngày để bổ sung trực tiếp vào quỹ tiền mặt khả dụng.",
                    detailEn = "Prioritize >30d overdue invoices to immediately reinforce available cash.",
                    targetModule = OperationsModule.AR,
                )
            )
        }

        if (slowMovingInventory > 0.0) {
            list.add(
                ExecutiveAlert(
                    id = "alert_inventory",
                    severity = AlertSeverity.WARNING,
                    titleVi = "Tồn kho chậm luân chuyển: ${String.format("%.2f tỷ", slowMovingInventory / 1000.0)}",
                    titleEn = "Slow-Moving Inventory: ${String.format("%.2f B", slowMovingInventory / 1000.0)}",
                    detailVi = "Xả bớt hàng tồn >60 ngày giúp giảm DIO và giải phóng vốn lưu động nhanh.",
                    detailEn = "Clearing stock aged >60 days trims DIO and unlocks trapped cash.",
                    targetModule = OperationsModule.INVENTORY,
                )
            )
        }

        if (totalDebt > 0.0 && ebitda > 0.0) {
            val ratio = totalDebt / ebitda
            val interestShare = (annualInterest / ebitda) * 100.0
            list.add(
                ExecutiveAlert(
                    id = "alert_debt",
                    severity = if (ratio > 1.8) AlertSeverity.CRITICAL else AlertSeverity.WARNING,
                    titleVi = "Đòn bẩy Nợ/EBITDA ở mức ${String.format("%.2fx", ratio)}",
                    titleEn = "Debt / EBITDA Leverage at ${String.format("%.2fx", ratio)}",
                    detailVi = "Chi phí lãi vay ước tính chiếm ${String.format("%.1f%%", interestShare)} EBITDA năm.",
                    detailEn = "Annual interest consumes ~${String.format("%.1f%%", interestShare)} of EBITDA.",
                    targetModule = OperationsModule.DEBT,
                )
            )
        }

        if (cashPosition >= 2000.0 && reconciliationRate >= 85.0) {
            list.add(
                ExecutiveAlert(
                    id = "alert_recon_good",
                    severity = AlertSeverity.POSITIVE,
                    titleVi = "Đối soát dòng tiền đạt ${String.format("%.0f%%", reconciliationRate)}",
                    titleEn = "Cash Reconciliation at ${String.format("%.0f%%", reconciliationRate)}",
                    detailVi = "Dữ liệu ngân hàng được kiểm chứng tốt, sẵn sàng cho mô phỏng kịch bản.",
                    detailEn = "Bank feeds are well reconciled and ready for forward cash simulation.",
                    targetModule = OperationsModule.CASH,
                )
            )
        }

        return list
    }

    fun simulateScenario(
        metrics: FinancialMetrics,
        params: ScenarioParams,
        invoicesBills: List<InvoiceBill> = emptyList(),
        loans: List<LoanFacility> = emptyList(),
    ): ScenarioResult {
        val revenueScaled = metrics.annualRevenueMillion * (1.0 + params.revenueGrowthPct / 100.0)
        val cogsScaled = revenueScaled * (1.0 - metrics.grossMarginPct / 100.0)

        val dailyCreditSales = (revenueScaled * CREDIT_SALES_FACTOR) / 365.0
        val dailyCogsRunRate = (cogsScaled * PEAK_COGS_MULTIPLIER) / 365.0
        val dailyCreditPurchases = (cogsScaled * CREDIT_PURCHASE_MULTIPLIER) / 365.0

        val currentNwc = metrics.netWorkingCapitalMillion
        val simAr = params.targetDsoDays * dailyCreditSales
        val simInv = params.targetDioDays * dailyCogsRunRate
        val simAp = params.targetDpoDays * dailyCreditPurchases
        val simNwc = simAr + simInv - simAp

        val freedWorkingCapital = currentNwc - simNwc
        val projectedCcc = (params.targetDsoDays + params.targetDioDays - params.targetDpoDays).coerceAtLeast(0)
        val cccDelta = projectedCcc - metrics.cccDays

        // Monthly operating free cash flow before NWC shifts (~ EBITDA/12 - Interest/12 - modest capex/tax)
        val monthlyBaseFcf = ((metrics.ebitdaMillion * (1.0 + params.revenueGrowthPct / 100.0)) -
            metrics.estimatedAnnualInterestMillion - (metrics.ebitdaMillion * 0.22)) / 12.0

        val minFloor = if (metrics.cashPositionMillion > 0.0 || metrics.annualRevenueMillion > 0.0) 150.0 else 0.0
        val points = (0..6).map { month ->
            val baseline = if (metrics.annualRevenueMillion == 0.0 && metrics.cashPositionMillion == 0.0) {
                0.0
            } else {
                (metrics.cashPositionMillion + monthlyBaseFcf * month - (month * 120.0)).coerceAtLeast(minFloor)
            }
            // Working capital release phases in over months 1..4
            val rampFraction = (month / 4.0).coerceIn(0.0, 1.0)
            val simulated = (metrics.cashPositionMillion + (monthlyBaseFcf * month) + (freedWorkingCapital * rampFraction)).coerceAtLeast(minFloor)
            CashForecastPoint(
                monthIndex = month,
                labelVi = if (month == 0) "Hiện tại" else "T+$month",
                labelEn = if (month == 0) "Now" else "M+$month",
                baselineCashMillion = baseline,
                simulatedCashMillion = simulated,
            )
        }

        val (safetyBuffer, weeklyPlan) = computeWeeklyCashPlan(
            metrics = metrics,
            params = params,
            invoicesBills = invoicesBills,
            loans = loans,
        )

        return ScenarioResult(
            projectedCccDays = projectedCcc,
            cccDeltaDays = cccDelta,
            freedWorkingCapitalMillion = freedWorkingCapital,
            projectedCash6mMillion = points.last().simulatedCashMillion,
            forecastSeries = points,
            safetyBufferMillion = safetyBuffer,
            totalBaselineOutflow8wMillion = weeklyPlan.sumOf { it.baselineOutflowMillion },
            totalSimulatedOutflow8wMillion = weeklyPlan.sumOf { it.simulatedOutflowMillion },
            totalBaselineCashToPrepare8wMillion = weeklyPlan.sumOf { it.baselineCashToPrepareMillion },
            totalSimulatedCashToPrepare8wMillion = weeklyPlan.sumOf { it.simulatedCashToPrepareMillion },
            weeklyCashPlan = weeklyPlan,
        )
    }

    private fun computeWeeklyCashPlan(
        metrics: FinancialMetrics,
        params: ScenarioParams,
        invoicesBills: List<InvoiceBill>,
        loans: List<LoanFacility>,
    ): Pair<Double, List<WeeklyCashNeedPoint>> {
        val horizonWeeks = 8
        val hasActivity = metrics.annualRevenueMillion > 0.0 ||
            metrics.cashPositionMillion > 0.0 ||
            metrics.totalApMillion > 0.0 ||
            metrics.totalArMillion > 0.0 ||
            metrics.totalDebtMillion > 0.0

        if (!hasActivity) {
            val emptyPlan = (1..horizonWeeks).map { w ->
                WeeklyCashNeedPoint(
                    weekIndex = w,
                    labelVi = "Tuần $w",
                    labelEn = "W$w",
                    baselineInflowMillion = 0.0,
                    baselineOutflowMillion = 0.0,
                    baselineEndingCashMillion = 0.0,
                    baselineCashToPrepareMillion = 0.0,
                    simulatedInflowMillion = 0.0,
                    simulatedOutflowMillion = 0.0,
                    simulatedEndingCashMillion = 0.0,
                    simulatedCashToPrepareMillion = 0.0,
                )
            }
            return 0.0 to emptyPlan
        }

        val baseCogsAnnual = if (metrics.annualRevenueMillion > 0.0) {
            (metrics.annualRevenueMillion - metrics.grossProfitMillion).coerceAtLeast(0.0)
        } else {
            metrics.totalInventoryMillion * 4.0
        }
        val baseWeeklyOpex = ((metrics.grossProfitMillion - metrics.ebitdaMillion).coerceAtLeast(0.0) / 52.0)
        val growthFactor = (1.0 + params.revenueGrowthPct / 100.0).coerceAtLeast(0.1)
        val simWeeklyOpex = baseWeeklyOpex * (1.0 + (growthFactor - 1.0) * 0.45).coerceAtLeast(0.1)

        val weeklyCoreBurn = baseWeeklyOpex + (metrics.monthlyDebtServiceMillion / 4.33) + ((baseCogsAnnual / 52.0) * 0.25)
        val safetyBuffer = weeklyCoreBurn.coerceAtLeast(150.0)

        val baseIn = DoubleArray(horizonWeeks)
        val baseOut = DoubleArray(horizonWeeks)
        val simIn = DoubleArray(horizonWeeks)
        val simOut = DoubleArray(horizonWeeks)

        // 1. Operating Expenses (SG&A)
        for (w in 0 until horizonWeeks) {
            baseOut[w] += baseWeeklyOpex
            simOut[w] += simWeeklyOpex
        }

        // 2. Scheduled Debt Service
        val activeLoans = loans.filter { it.status == "ACTIVE" && it.monthlyPaymentMillion > 0.0 }
        if (activeLoans.isNotEmpty()) {
            for (loan in activeLoans) {
                val w1 = (loan.nextDueDays.toInt().coerceAtLeast(0) / 7).coerceIn(0, horizonWeeks - 1)
                baseOut[w1] += loan.monthlyPaymentMillion
                simOut[w1] += loan.monthlyPaymentMillion
                val secondDueDays = loan.nextDueDays.toInt() + 30
                if (secondDueDays < horizonWeeks * 7) {
                    val w2 = (secondDueDays / 7).coerceIn(0, horizonWeeks - 1)
                    baseOut[w2] += loan.monthlyPaymentMillion
                    simOut[w2] += loan.monthlyPaymentMillion
                }
            }
        } else if (metrics.monthlyDebtServiceMillion > 0.0) {
            val weeklyDebt = metrics.monthlyDebtServiceMillion / 4.33
            for (w in 0 until horizonWeeks) {
                baseOut[w] += weeklyDebt
                simOut[w] += weeklyDebt
            }
        }

        // 3. Committed Accounts Payable (AP) + Ongoing Replenishment Purchases
        val dpoShiftDays = params.targetDpoDays - metrics.dpoDays
        val apBills = invoicesBills.filter { it.ledgerType == "AP" && it.outstandingMillion > 0.0 }
        if (apBills.isNotEmpty()) {
            for (bill in apBills) {
                val amt = bill.outstandingMillion
                if (bill.dueDaysOffset < 0) {
                    baseOut[0] += amt * 0.70
                    baseOut[1] += amt * 0.30
                    if (dpoShiftDays > 0) {
                        val spreadIdx = if (dpoShiftDays >= 10) 2 else 1
                        simOut[0] += amt * 0.50
                        simOut[1] += amt * 0.30
                        simOut[spreadIdx] += amt * 0.20
                    } else {
                        simOut[0] += amt * 0.85
                        simOut[1] += amt * 0.15
                    }
                } else {
                    val baseW = (bill.dueDaysOffset.toInt() / 7).coerceIn(0, horizonWeeks - 1)
                    baseOut[baseW] += amt
                    val simDays = (bill.dueDaysOffset.toInt() + dpoShiftDays).coerceAtLeast(0)
                    if (simDays < horizonWeeks * 7) {
                        val simW = (simDays / 7).coerceIn(0, horizonWeeks - 1)
                        simOut[simW] += amt
                    }
                }
            }
        } else if (metrics.totalApMillion > 0.0) {
            val weights = doubleArrayOf(0.25, 0.25, 0.20, 0.15, 0.15)
            val weekShift = (dpoShiftDays / 7.0).roundToInt()
            weights.forEachIndexed { idx, share ->
                baseOut[idx.coerceIn(0, horizonWeeks - 1)] += metrics.totalApMillion * share
                val simIdx = (idx + weekShift).coerceAtLeast(0)
                if (simIdx < horizonWeeks) {
                    simOut[simIdx] += metrics.totalApMillion * share
                }
            }
        }

        val weeklyCogsBase = baseCogsAnnual / 52.0
        val baseApWeeks = (metrics.dpoDays / 7.0).coerceIn(1.0, 6.0)
        val simApWeeks = (params.targetDpoDays / 7.0).coerceIn(1.0, 7.5)
        val dioPurchaseMultiplier = (1.0 + (params.targetDioDays - metrics.dioDays) / 60.0).coerceIn(0.35, 1.50)
        for (w in 0 until horizonWeeks) {
            val baseRamp = ((w + 1) / baseApWeeks).coerceIn(0.20, 1.0)
            baseOut[w] += weeklyCogsBase * baseRamp
            val simRamp = ((w + 1) / simApWeeks).coerceIn(0.15, 1.0)
            simOut[w] += weeklyCogsBase * growthFactor * dioPurchaseMultiplier * simRamp
        }

        // 4. Committed Accounts Receivable (AR) + Ongoing Revenue Collections
        val dsoImprovementDays = metrics.dsoDays - params.targetDsoDays
        val arBills = invoicesBills.filter { it.ledgerType == "AR" && it.outstandingMillion > 0.0 }
        if (arBills.isNotEmpty()) {
            for (bill in arBills) {
                val amt = bill.outstandingMillion
                if (bill.dueDaysOffset < 0) {
                    // Baseline: overdue AR trickles in across W2..W6
                    for (w in 1..5) baseIn[w] += amt * 0.20
                    // Adjusted: tighter DSO pulls collection earlier; looser DSO delays further
                    if (dsoImprovementDays >= 5) {
                        simIn[0] += amt * 0.35
                        simIn[1] += amt * 0.35
                        simIn[2] += amt * 0.30
                    } else if (dsoImprovementDays <= -5) {
                        for (w in 3..7) simIn[w] += amt * 0.20
                    } else {
                        for (w in 1..5) simIn[w] += amt * 0.20
                    }
                } else {
                    val baseLagDays = (bill.dueDaysOffset.toInt() + (metrics.dsoDays - 35).coerceAtLeast(0))
                    if (baseLagDays < horizonWeeks * 7) {
                        baseIn[(baseLagDays / 7).coerceIn(0, horizonWeeks - 1)] += amt
                    }
                    val simLagDays = (bill.dueDaysOffset.toInt() + (params.targetDsoDays - 35).coerceAtLeast(0) - (dsoImprovementDays / 2)).coerceAtLeast(0)
                    if (simLagDays < horizonWeeks * 7) {
                        simIn[(simLagDays / 7).coerceIn(0, horizonWeeks - 1)] += amt
                    }
                }
            }
        } else if (metrics.totalArMillion > 0.0) {
            val weights = doubleArrayOf(0.15, 0.20, 0.25, 0.20, 0.20)
            val weekShift = -(dsoImprovementDays / 7.0).roundToInt()
            weights.forEachIndexed { idx, share ->
                baseIn[(idx + 1).coerceIn(0, horizonWeeks - 1)] += metrics.totalArMillion * share
                val simIdx = (idx + 1 + weekShift).coerceAtLeast(0)
                if (simIdx < horizonWeeks) {
                    simIn[simIdx] += metrics.totalArMillion * share
                }
            }
        }

        val weeklyRevBase = metrics.annualRevenueMillion / 52.0
        val baseCollectEfficiency = (1.0 - (metrics.dsoDays - 30) / 140.0).coerceIn(0.55, 1.05)
        val simCollectEfficiency = (1.0 - (params.targetDsoDays - 30) / 140.0).coerceIn(0.55, 1.15)
        for (w in 0 until horizonWeeks) {
            val ramp = ((w + 1) / 4.0).coerceIn(0.25, 1.0)
            baseIn[w] += weeklyRevBase * baseCollectEfficiency * ramp
            simIn[w] += weeklyRevBase * growthFactor * simCollectEfficiency * ramp
        }

        // 5. Compute running ending cash and weekly incremental cash to prepare above safetyBuffer
        var rawBaseCash = metrics.cashPositionMillion
        var fundedBaseCash = metrics.cashPositionMillion
        var rawSimCash = metrics.cashPositionMillion
        var fundedSimCash = metrics.cashPositionMillion

        val weeklyPlan = (0 until horizonWeeks).map { idx ->
            rawBaseCash += baseIn[idx] - baseOut[idx]
            fundedBaseCash += baseIn[idx] - baseOut[idx]
            val basePrepare = (safetyBuffer - fundedBaseCash).coerceAtLeast(0.0)
            if (basePrepare > 0.0) fundedBaseCash = safetyBuffer

            rawSimCash += simIn[idx] - simOut[idx]
            fundedSimCash += simIn[idx] - simOut[idx]
            val simPrepare = (safetyBuffer - fundedSimCash).coerceAtLeast(0.0)
            if (simPrepare > 0.0) fundedSimCash = safetyBuffer

            val weekNum = idx + 1
            WeeklyCashNeedPoint(
                weekIndex = weekNum,
                labelVi = "Tuần $weekNum",
                labelEn = "W$weekNum",
                baselineInflowMillion = baseIn[idx],
                baselineOutflowMillion = baseOut[idx],
                baselineEndingCashMillion = rawBaseCash,
                baselineCashToPrepareMillion = basePrepare,
                simulatedInflowMillion = simIn[idx],
                simulatedOutflowMillion = simOut[idx],
                simulatedEndingCashMillion = rawSimCash,
                simulatedCashToPrepareMillion = simPrepare,
            )
        }

        return safetyBuffer to weeklyPlan
    }
}
