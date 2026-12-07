package com.example

import com.example.engine.RecommendationValidationEngine
import com.example.i18n.AppLanguage
import com.example.model.CfoFormulaItem
import com.example.model.CfoKpiItem
import com.example.model.DataProvenanceItem
import com.example.model.InventoryClearanceItem
import com.example.model.StructuredAiCfoResponse
import com.example.model.WeeklyCashRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationValidationEngineTest {

    private fun baseDraft(
        targetCash: Double = 2000.0,
        weekly: List<WeeklyCashRow>,
        clearance: List<InventoryClearanceItem> = emptyList(),
        headline: String = "### **Kế hoạch 2 tỷ**",
        summary: String = "**AR** $\\rightarrow$ Cash",
    ) = StructuredAiCfoResponse(
        headline = headline,
        executiveSummary = summary,
        targetCashMillion = targetCash,
        horizonLabel = "60 Days",
        kpiHighlights = listOf(CfoKpiItem("Target", "2.0 tỷ", "INFO")),
        formulas = listOf(CfoFormulaItem("CCC", "DSO + DIO - DPO -> 80d", "80d")),
        inventoryClearance = clearance,
        weeklySchedule = weekly,
        assumptions = listOf("15% wholesale clearance discount on slow-moving FMCG stock"),
        dataSources = listOf(DataProvenanceItem("AR Ledger", "INV-2026-104", 95)),
        missingDataRequests = listOf("Confirm exact buyer payment term with WinCommerce"),
        confidenceScore = 0.91,
    )

    @Test
    fun defect1_detectsUnallocated200MGapBetweenTargetAndWeeklySchedule() {
        val draft = baseDraft(
            targetCash = 2000.0,
            weekly = listOf(
                WeeklyCashRow("Week 3-4", "Saigon Co.op (INV-2026-104)", "AR", 500.0, 500.0, 0.0),
                WeeklyCashRow("Week 5-6", "WinCommerce (INV-2026-119)", "AR", 700.0, 700.0, 0.0),
                WeeklyCashRow("Week 3-4", "FMCG-BEV-01", "INVENTORY", 300.0, 300.0, 0.0),
                WeeklyCashRow("Week 5-6", "FMCG-HPC-03", "INVENTORY", 300.0, 300.0, 0.0),
            )
        )
        val result = RecommendationValidationEngine.validateAndNormalize(draft, AppLanguage.VI)
        val r1 = result.checks.first { it.ruleId == "R1_TARGET_MATCH" }

        assertFalse(r1.passed)
        assertFalse(result.allRulesPassed)
        assertEquals(1800.0, result.totalExpectedCashMillion, 0.01)
        assertEquals(200.0, result.allocationGapMillion, 0.01)
        assertTrue(RecommendationValidationEngine.buildRepairPromptHint(result, AppLanguage.EN).contains("200"))
    }

    @Test
    fun defect1_passesWhenWeeklyScheduleReconcilesWith2BTarget() {
        val draft = baseDraft(
            targetCash = 2000.0,
            weekly = listOf(
                WeeklyCashRow("Week 1-2", "Saigon Co.op (INV-2026-104)", "AR", 700.0, 700.0, 0.0),
                WeeklyCashRow("Week 3-4", "WinCommerce (INV-2026-119)", "AR", 500.0, 500.0, 0.0),
                WeeklyCashRow("Week 5-6", "FMCG-BEV-01 + HPC-03", "INVENTORY", 942.0, 800.0, 0.0),
            )
        )
        val result = RecommendationValidationEngine.validateAndNormalize(draft, AppLanguage.EN)
        val r1 = result.checks.first { it.ruleId == "R1_TARGET_MATCH" }

        assertTrue(r1.passed)
        assertEquals(2000.0, result.totalExpectedCashMillion, 0.01)
        assertEquals(0.0, result.allocationGapMillion, 0.01)
    }

    @Test
    fun defect2_separatesBookValueFromClearanceProceedsAndFlagsConflation() {
        // 800M book value at 15% discount yields 680M net proceeds and -120M clearance loss
        val conflatedItem = InventoryClearanceItem(
            skuOrGroup = "FMCG-BEV-01",
            bookValueReleasedMillion = 800.0,
            discountPct = 15.0,
            sellingAndTaxCostMillion = 0.0,
            salesProceedsMillion = 800.0, // Wrong: AI conflated book value with proceeds
            cashCollectedMillion = 0.0,
            grossProfitLossMillion = 0.0,
            paymentTermNote = "COD on delivery",
        )
        val draft = baseDraft(
            targetCash = 680.0,
            weekly = listOf(
                WeeklyCashRow("Week 3-4", "FMCG-BEV-01", "INVENTORY", 800.0, 680.0, 0.0),
            ),
            clearance = listOf(conflatedItem)
        )
        val result = RecommendationValidationEngine.validateAndNormalize(draft, AppLanguage.EN)
        val r2 = result.checks.first { it.ruleId == "R2_BOOK_VS_CASH" }

        assertFalse(r2.passed)
        assertEquals(680.0, result.totalSalesProceedsMillion, 0.01)
        assertEquals(-120.0, result.totalClearancePnlMillion, 0.01)
        assertEquals(0.0, result.totalCashCollectedMillion, 0.01)
    }

    @Test
    fun defect3And4_computesWeeklyCumulativeShortfallAndStripsRawMarkdown() {
        val draft = baseDraft(
            targetCash = 2000.0,
            weekly = listOf(
                WeeklyCashRow("Week 1-2", "Saigon Co.op", "AR", 600.0, 600.0, 900.0), // Wrong collected > expected
                WeeklyCashRow("Week 3-4", "WinCommerce", "AR", 600.0, 600.0, 0.0),
                WeeklyCashRow("Week 5-6", "FMCG-BEV-01", "INVENTORY", 942.0, 800.0, 0.0),
            )
        )
        val result = RecommendationValidationEngine.validateAndNormalize(draft, AppLanguage.VI)
        val r3 = result.checks.first { it.ruleId == "R3_REALIZED_CASH" }

        assertFalse(r3.passed)
        // Clamped realized cash to expected (600M) instead of inflated 900M
        assertEquals(600.0, result.totalCashCollectedMillion, 0.01)
        assertEquals(1400.0, result.cashShortfallMillion, 0.01)
        assertEquals(600.0, result.response.weeklySchedule[0].cumulativeExpectedMillion, 0.01)
        assertEquals(1400.0, result.response.weeklySchedule[0].cashShortfallMillion, 0.01)
        assertEquals(2000.0, result.response.weeklySchedule[2].cumulativeExpectedMillion, 0.01)
        assertEquals(0.0, result.response.weeklySchedule[2].cashShortfallMillion, 0.01)

        // Markdown & LaTeX sanitized
        assertEquals("Kế hoạch 2 tỷ", result.response.headline)
        assertEquals("AR → Cash", result.response.executiveSummary)
        assertEquals("DSO + DIO - DPO → 80d", result.response.formulas[0].expression)
    }
}
