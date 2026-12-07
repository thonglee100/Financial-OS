package com.example.model

enum class GeminiModelTier(
    val modelId: String,
    val displayName: String,
    val descVi: String,
    val descEn: String,
) {
    GEMINI_4_HYDROGEN(
        modelId = "gemini-4-hydrogen",
        displayName = "Gemini 4 Hydrogen",
        descVi = "Mặc định · Phân tích chuyên sâu",
        descEn = "Default · Flagship Reasoning",
    ),
    GEMINI_3_8_FLASH(
        modelId = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        descVi = "Model thấp hơn · Cân bằng tốc độ",
        descEn = "Lower tier · Balanced Speed",
    ),
    GEMINI_3_5_FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        descVi = "Model nhẹ nhất · Tiết kiệm quota",
        descEn = "Lightest · Quota Saver",
    );

    fun lowerAlternatives(): List<GeminiModelTier> = entries.filter { it.ordinal > this.ordinal }
}

data class CfoKpiItem(
    val label: String,
    val valueText: String,
    val tone: String = "NEUTRAL", // POSITIVE, WARNING, CRITICAL, INFO, NEUTRAL
)

data class CfoFormulaItem(
    val name: String,
    val expression: String,
    val result: String,
)

data class InventoryClearanceItem(
    val skuOrGroup: String,
    val bookValueReleasedMillion: Double,
    val discountPct: Double,
    val sellingAndTaxCostMillion: Double,
    val salesProceedsMillion: Double,
    val cashCollectedMillion: Double,
    val grossProfitLossMillion: Double,
    val paymentTermNote: String,
)

data class WeeklyCashRow(
    val weekLabel: String,
    val sourceEntity: String,
    val sourceCategory: String, // AR, INVENTORY, AP, FINANCING
    val bookReleaseMillion: Double,
    val expectedCashMillion: Double,
    val cashCollectedMillion: Double,
    val cumulativeExpectedMillion: Double = 0.0,
    val cashShortfallMillion: Double = 0.0,
    val note: String = "",
)

data class DataProvenanceItem(
    val sourceName: String,
    val metricOrRecord: String,
    val confidencePct: Int,
)

data class GroundedWebSource(
    val title: String,
    val uri: String,
)

data class StructuredAiCfoResponse(
    val headline: String,
    val executiveSummary: String,
    val targetCashMillion: Double,
    val horizonLabel: String,
    val kpiHighlights: List<CfoKpiItem>,
    val formulas: List<CfoFormulaItem>,
    val inventoryClearance: List<InventoryClearanceItem>,
    val weeklySchedule: List<WeeklyCashRow>,
    val assumptions: List<String>,
    val dataSources: List<DataProvenanceItem>,
    val missingDataRequests: List<String>,
    val confidenceScore: Double,
    val regulatoryNotes: List<String> = emptyList(),
)

data class ValidationCheckResult(
    val ruleId: String,
    val passed: Boolean,
    val titleVi: String,
    val titleEn: String,
    val detailVi: String,
    val detailEn: String,
)

data class ValidatedCfoRecommendation(
    val response: StructuredAiCfoResponse,
    val totalBookReleaseMillion: Double,
    val totalSalesProceedsMillion: Double,
    val totalExpectedCashMillion: Double,
    val totalCashCollectedMillion: Double,
    val totalClearancePnlMillion: Double,
    val allocationGapMillion: Double,
    val cashShortfallMillion: Double,
    val allRulesPassed: Boolean,
    val checks: List<ValidationCheckResult>,
    val regulatoryMarketBrief: String = "",
    val groundedSources: List<GroundedWebSource> = emptyList(),
    val searchQueriesUsed: List<String> = emptyList(),
    val modelUsed: GeminiModelTier = GeminiModelTier.GEMINI_4_HYDROGEN,
)
