package com.example.model

enum class MainTab {
    OVERVIEW,
    INBOX,
    OPERATIONS,
    FORECAST,
    AI_CFO
}

enum class OperationsModule {
    CASH,
    AR,
    AP,
    INVENTORY,
    DEBT
}

enum class AlertSeverity {
    CRITICAL,
    WARNING,
    POSITIVE
}

data class AgingBuckets(
    val currentMillion: Double = 0.0,
    val days1To30Million: Double = 0.0,
    val days31To60Million: Double = 0.0,
    val days60PlusMillion: Double = 0.0,
) {
    val totalMillion: Double
        get() = currentMillion + days1To30Million + days31To60Million + days60PlusMillion

    val overdueMillion: Double
        get() = days1To30Million + days31To60Million + days60PlusMillion
}

data class ExecutiveAlert(
    val id: String,
    val severity: AlertSeverity,
    val titleVi: String,
    val titleEn: String,
    val detailVi: String,
    val detailEn: String,
    val targetModule: OperationsModule,
)

data class CashForecastPoint(
    val monthIndex: Int,
    val labelVi: String,
    val labelEn: String,
    val baselineCashMillion: Double,
    val simulatedCashMillion: Double,
)

data class ScenarioParams(
    val targetDsoDays: Int = 55,
    val targetDioDays: Int = 60,
    val targetDpoDays: Int = 35,
    val revenueGrowthPct: Double = 0.0,
)

data class WeeklyCashNeedPoint(
    val weekIndex: Int,
    val labelVi: String,
    val labelEn: String,
    val baselineInflowMillion: Double,
    val baselineOutflowMillion: Double,
    val baselineEndingCashMillion: Double,
    val baselineCashToPrepareMillion: Double,
    val simulatedInflowMillion: Double,
    val simulatedOutflowMillion: Double,
    val simulatedEndingCashMillion: Double,
    val simulatedCashToPrepareMillion: Double,
)

data class ScenarioResult(
    val projectedCccDays: Int,
    val cccDeltaDays: Int,
    val freedWorkingCapitalMillion: Double,
    val projectedCash6mMillion: Double,
    val forecastSeries: List<CashForecastPoint>,
    val safetyBufferMillion: Double = 0.0,
    val totalBaselineOutflow8wMillion: Double = 0.0,
    val totalSimulatedOutflow8wMillion: Double = 0.0,
    val totalBaselineCashToPrepare8wMillion: Double = 0.0,
    val totalSimulatedCashToPrepare8wMillion: Double = 0.0,
    val weeklyCashPlan: List<WeeklyCashNeedPoint> = emptyList(),
)

data class FinancialMetrics(
    val companyName: String = "ABC Distribution",
    val industry: String = "Distribution & Trading",
    val annualRevenueMillion: Double = 60000.0,
    val grossMarginPct: Double = 18.0,
    val grossProfitMillion: Double = 10800.0,
    val ebitdaMillion: Double = 4200.0,
    val cashPositionMillion: Double = 2500.0,
    val totalInflowMillion: Double = 0.0,
    val totalOutflowMillion: Double = 0.0,
    val netCashFlowMillion: Double = 0.0,
    val reconciliationRatePct: Double = 100.0,
    val totalArMillion: Double = 8000.0,
    val totalApMillion: Double = 7000.0,
    val totalInventoryMillion: Double = 10000.0,
    val slowMovingInventoryMillion: Double = 0.0,
    val inventoryTurnover: Double = 4.9,
    val totalDebtMillion: Double = 8000.0,
    val weightedInterestRatePct: Double = 9.0,
    val estimatedAnnualInterestMillion: Double = 720.0,
    val monthlyDebtServiceMillion: Double = 0.0,
    val netWorkingCapitalMillion: Double = 11000.0,
    val dsoDays: Int = 55,
    val dioDays: Int = 60,
    val dpoDays: Int = 35,
    val cccDays: Int = 80,
    val healthScore: Int = 68,
    val arAging: AgingBuckets = AgingBuckets(),
    val apAging: AgingBuckets = AgingBuckets(),
    val alerts: List<ExecutiveAlert> = emptyList(),
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
    val statusLabel: String? = null,
    val validatedRecommendation: ValidatedCfoRecommendation? = null,
)

sealed interface AiActionState {
    data object Idle : AiActionState
    data object Processing : AiActionState
    data class Success(val message: String) : AiActionState
    data class Error(val message: String) : AiActionState
}
