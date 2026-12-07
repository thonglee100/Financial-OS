package com.example

import com.example.engine.FinancialEngine
import com.example.model.BankAccount
import com.example.model.CompanyProfile
import com.example.model.InventoryItem
import com.example.model.InvoiceBill
import com.example.model.LoanFacility
import com.example.model.ScenarioParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FinancialEngineTest {

    @Test
    fun abcDistributionBaselineMatchesMasterCaseStudy() {
        val profile = CompanyProfile(
            companyName = "ABC Distribution",
            annualRevenueMillion = 60000.0,
            grossMarginPct = 18.0,
            ebitdaMillion = 4200.0,
            seeded = true
        )
        val accounts = listOf(
            BankAccount(balanceMillion = 1650.0),
            BankAccount(balanceMillion = 850.0)
        )
        val invoicesBills = listOf(
            InvoiceBill(ledgerType = "AR", totalMillion = 2800.0, paidMillion = 0.0, dueDaysOffset = -42),
            InvoiceBill(ledgerType = "AR", totalMillion = 2200.0, paidMillion = 400.0, dueDaysOffset = -18),
            InvoiceBill(ledgerType = "AR", totalMillion = 1900.0, paidMillion = 0.0, dueDaysOffset = 14),
            InvoiceBill(ledgerType = "AR", totalMillion = 1500.0, paidMillion = 0.0, dueDaysOffset = 25),
            InvoiceBill(ledgerType = "AP", totalMillion = 3100.0, paidMillion = 0.0, dueDaysOffset = 12),
            InvoiceBill(ledgerType = "AP", totalMillion = 2400.0, paidMillion = 0.0, dueDaysOffset = 22),
            InvoiceBill(ledgerType = "AP", totalMillion = 1500.0, paidMillion = 0.0, dueDaysOffset = -9),
        )
        val inventory = listOf(
            InventoryItem(valueMillion = 3600.0, daysInStock = 78, slowMoving = true),
            InventoryItem(valueMillion = 3400.0, daysInStock = 42, slowMoving = false),
            InventoryItem(valueMillion = 3000.0, daysInStock = 64, slowMoving = true),
        )
        val loans = listOf(
            LoanFacility(outstandingMillion = 5000.0, annualInterestRatePct = 8.8, monthlyPaymentMillion = 190.0, status = "ACTIVE"),
            LoanFacility(outstandingMillion = 3000.0, annualInterestRatePct = 9.6, monthlyPaymentMillion = 145.0, status = "ACTIVE"),
        )

        val metrics = FinancialEngine.computeMetrics(
            profile = profile,
            accounts = accounts,
            transactions = emptyList(),
            invoicesBills = invoicesBills,
            inventoryItems = inventory,
            loans = loans
        )

        assertEquals(2500.0, metrics.cashPositionMillion, 0.01)
        assertEquals(8000.0, metrics.totalArMillion, 0.01)
        assertEquals(10000.0, metrics.totalInventoryMillion, 0.01)
        assertEquals(7000.0, metrics.totalApMillion, 0.01)
        assertEquals(8000.0, metrics.totalDebtMillion, 0.01)
        assertEquals(55, metrics.dsoDays)
        assertEquals(60, metrics.dioDays)
        assertEquals(35, metrics.dpoDays)
        assertEquals(80, metrics.cccDays)

        val sim = FinancialEngine.simulateScenario(
            metrics,
            ScenarioParams(targetDsoDays = 40, targetDioDays = 45, targetDpoDays = 45, revenueGrowthPct = 0.0),
            invoicesBills = invoicesBills,
            loans = loans,
        )
        assertEquals(40, sim.projectedCccDays)
        assertEquals(-40, sim.cccDeltaDays)
        assertTrue(sim.freedWorkingCapitalMillion > 6000.0)

        // Verify 8-week cash preparation plan
        assertEquals(8, sim.weeklyCashPlan.size)
        assertTrue(sim.safetyBufferMillion >= 150.0)
        assertTrue(sim.totalBaselineOutflow8wMillion > 0.0)
        assertTrue(sim.totalSimulatedOutflow8wMillion > 0.0)
        assertTrue(sim.totalSimulatedCashToPrepare8wMillion <= sim.totalBaselineCashToPrepare8wMillion)

        // Exact peak-deficit conservation identity: sum(weekly top-ups) == max(0, safetyBuffer - min(rawEndingCash))
        val minBaseBalance = sim.weeklyCashPlan.minOf { it.baselineEndingCashMillion }
        val expectedBasePrep = (sim.safetyBufferMillion - minBaseBalance).coerceAtLeast(0.0)
        assertEquals(expectedBasePrep, sim.totalBaselineCashToPrepare8wMillion, 0.01)

        val minSimBalance = sim.weeklyCashPlan.minOf { it.simulatedEndingCashMillion }
        val expectedSimPrep = (sim.safetyBufferMillion - minSimBalance).coerceAtLeast(0.0)
        assertEquals(expectedSimPrep, sim.totalSimulatedCashToPrepare8wMillion, 0.01)
    }

    @Test
    fun emptyWorkspace_producesZeroedWeeklyCashPreparationPlan() {
        val emptyMetrics = FinancialEngine.computeMetrics(
            profile = null,
            accounts = emptyList(),
            transactions = emptyList(),
            invoicesBills = emptyList(),
            inventoryItems = emptyList(),
            loans = emptyList(),
        )
        val sim = FinancialEngine.simulateScenario(emptyMetrics, ScenarioParams())
        assertEquals(8, sim.weeklyCashPlan.size)
        assertEquals(0.0, sim.safetyBufferMillion, 0.001)
        assertEquals(0.0, sim.totalBaselineOutflow8wMillion, 0.001)
        assertEquals(0.0, sim.totalSimulatedCashToPrepare8wMillion, 0.001)
    }
}
