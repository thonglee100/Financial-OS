package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.i18n.AppLanguage
import com.example.i18n.CurrencyFormatter
import com.example.i18n.stringsFor
import com.example.model.FinancialMetrics
import com.example.model.ScenarioParams
import com.example.model.ScenarioResult
import com.example.model.WeeklyCashNeedPoint
import com.example.ui.components.CashForecastChart
import com.example.ui.components.FinancialConcept
import com.example.ui.components.FinancialConceptTipDialog
import com.example.ui.components.FintechCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WeeklyCashPreparationChart
import com.example.ui.theme.AmberMutedBg
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CoralMutedBg
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.CyanMutedBg
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldMutedBg
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IvoryText
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateContainer
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.TabularCompactStyle
import com.example.ui.theme.TabularHeroStyle
import com.example.ui.theme.TabularMetricStyle
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ForecastScreen(
    metrics: FinancialMetrics,
    params: ScenarioParams,
    result: ScenarioResult,
    lang: AppLanguage,
    onUpdateParams: (ScenarioParams) -> Unit,
    onReset: () -> Unit,
) {
    val strings = stringsFor(lang)
    val positiveRelease = result.freedWorkingCapitalMillion >= 0.0
    var activeTip by remember { mutableStateOf<FinancialConcept?>(null) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(strings.forecastTitle, style = MaterialTheme.typography.headlineSmall, color = IvoryText)
            }

            // Freed Working Capital Hero Summary
            item {
                FintechCard(
                    containerColor = SlateContainer,
                    borderColor = if (positiveRelease) EmeraldPrimary.copy(alpha = 0.45f) else CoralAlert.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { activeTip = FinancialConcept.WORKING_CAPITAL }
                                .padding(end = 8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(strings.freedCapital, style = MaterialTheme.typography.labelLarge, color = SlateTextSecondary)
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = strings.freedCapital,
                                    tint = CyanInfo,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = (if (positiveRelease) "+" else "") +
                                    CurrencyFormatter.formatVndMillion(result.freedWorkingCapitalMillion, lang),
                                style = TabularHeroStyle,
                                color = if (positiveRelease) EmeraldBright else CoralAlert
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { activeTip = FinancialConcept.CCC }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(strings.projectedCcc, style = MaterialTheme.typography.labelMedium, color = SlateTextSecondary)
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = strings.projectedCcc,
                                    tint = CyanInfo,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            StatusPill(
                                label = "${CurrencyFormatter.formatDays(result.projectedCccDays.toDouble(), lang)} (${if (result.cccDeltaDays <= 0) "" else "+"}${result.cccDeltaDays}d)",
                                textColor = if (result.cccDeltaDays <= 0) EmeraldBright else CoralAlert,
                                backgroundColor = EmeraldMutedBg
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.projectedCash6m, style = MaterialTheme.typography.bodySmall, color = SlateTextSecondary)
                        Text(
                            CurrencyFormatter.formatVndMillion(result.projectedCash6mMillion, lang),
                            style = TabularMetricStyle,
                            color = CyanInfo
                        )
                    }
                }
            }

            // 6-Month Cash Trajectory Canvas Chart
            item {
                FintechCard {
                    CashForecastChart(points = result.forecastSeries, lang = lang)
                }
            }

            // Working Capital What-If Sliders
            item {
                FintechCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.scenarioControls, style = MaterialTheme.typography.titleMedium, color = IvoryText)
                        OutlinedButton(
                            onClick = onReset,
                            modifier = Modifier.testTag("reset_scenario_button"),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, SlateBorder)
                        ) {
                            Text(strings.resetScenario, style = MaterialTheme.typography.labelMedium, color = CyanInfo)
                        }
                    }
                    Spacer(Modifier.height(12.dp))

                    LeverSlider(
                        label = "${strings.targetDso} (Now: ${metrics.dsoDays}d)",
                        value = params.targetDsoDays.toFloat(),
                        valueRange = 20f..85f,
                        displayValue = CurrencyFormatter.formatDays(params.targetDsoDays.toDouble(), lang),
                        accent = CyanInfo,
                        concept = FinancialConcept.DSO,
                        lang = lang,
                        onTipClick = { activeTip = it },
                        onValueChange = { onUpdateParams(params.copy(targetDsoDays = it.roundToInt())) }
                    )

                    LeverSlider(
                        label = "${strings.targetDio} (Now: ${metrics.dioDays}d)",
                        value = params.targetDioDays.toFloat(),
                        valueRange = 20f..90f,
                        displayValue = CurrencyFormatter.formatDays(params.targetDioDays.toDouble(), lang),
                        accent = AmberWarning,
                        concept = FinancialConcept.DIO,
                        lang = lang,
                        onTipClick = { activeTip = it },
                        onValueChange = { onUpdateParams(params.copy(targetDioDays = it.roundToInt())) }
                    )

                    LeverSlider(
                        label = "${strings.targetDpo} (Now: ${metrics.dpoDays}d)",
                        value = params.targetDpoDays.toFloat(),
                        valueRange = 15f..75f,
                        displayValue = CurrencyFormatter.formatDays(params.targetDpoDays.toDouble(), lang),
                        accent = EmeraldPrimary,
                        concept = FinancialConcept.DPO,
                        lang = lang,
                        onTipClick = { activeTip = it },
                        onValueChange = { onUpdateParams(params.copy(targetDpoDays = it.roundToInt())) }
                    )

                    LeverSlider(
                        label = strings.revenueGrowth,
                        value = params.revenueGrowthPct.toFloat(),
                        valueRange = -20f..50f,
                        displayValue = "${params.revenueGrowthPct.roundToInt()}%",
                        accent = EmeraldBright,
                        concept = null,
                        lang = lang,
                        onTipClick = null,
                        onValueChange = { onUpdateParams(params.copy(revenueGrowthPct = it.roundToInt().toDouble())) }
                    )
                }
            }

            // Weekly Cash Needed / Preparation Plan (Baseline vs Adjusted)
            if (result.weeklyCashPlan.isNotEmpty()) {
                item {
                    WeeklyCashPreparationSection(
                        result = result,
                        startingCashMillion = metrics.cashPositionMillion,
                        lang = lang,
                    )
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    activeTip?.let { concept ->
        FinancialConceptTipDialog(
            concept = concept,
            lang = lang,
            onDismiss = { activeTip = null }
        )
    }
}

@Composable
private fun LeverSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    displayValue: String,
    accent: Color,
    concept: FinancialConcept?,
    lang: AppLanguage,
    onTipClick: ((FinancialConcept) -> Unit)?,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (concept != null && onTipClick != null) {
                        Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .testTag("forecast_tip_${concept.name.lowercase()}")
                            .clickable { onTipClick(concept) }
                    } else Modifier
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(label, style = MaterialTheme.typography.bodySmall, color = SlateTextSecondary)
                if (concept != null && onTipClick != null) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = if (lang == AppLanguage.VI) "Giải thích $label" else "Explain $label",
                        tint = CyanInfo,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Text(displayValue, style = MaterialTheme.typography.labelLarge, color = accent)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = SlateBorder
            )
        )
    }
}

@Composable
private fun WeeklyCashPreparationSection(
    result: ScenarioResult,
    startingCashMillion: Double,
    lang: AppLanguage,
) {
    val isVi = lang == AppLanguage.VI
    var showOutflowMode by remember {
        mutableStateOf(
            result.totalBaselineCashToPrepare8wMillion <= 0.0 &&
                result.totalSimulatedCashToPrepare8wMillion <= 0.0
        )
    }

    val prepDelta = result.totalSimulatedCashToPrepare8wMillion - result.totalBaselineCashToPrepare8wMillion
    val prepReduced = prepDelta <= 0.0

    FintechCard(
        modifier = Modifier.testTag("weekly_cash_prep_card"),
        containerColor = SlateElevated,
        borderColor = SlateBorder
    ) {
        Text(
            text = if (isVi) {
                "Tiền mặt cần chuẩn bị theo tuần (8 tuần)"
            } else {
                "Weekly Cash Preparation Plan (8 Weeks)"
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = IvoryText
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (isVi) {
                "Quỹ đầu kỳ ${CurrencyFormatter.formatVndMillion(startingCashMillion, lang)} · Đệm an toàn tối thiểu ${CurrencyFormatter.formatVndMillion(result.safetyBufferMillion, lang)}/tuần"
            } else {
                "Starting cash ${CurrencyFormatter.formatVndMillion(startingCashMillion, lang)} · Min safety buffer ${CurrencyFormatter.formatVndMillion(result.safetyBufferMillion, lang)}/wk"
            },
            style = MaterialTheme.typography.bodySmall,
            color = SlateTextSecondary
        )

        Spacer(Modifier.height(12.dp))

        // Summary comparison tiles: Baseline vs Adjusted
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            WeeklySummaryColumn(
                modifier = Modifier.weight(1f),
                title = if (isVi) "Hiện trạng (8 tuần)" else "Baseline (8W)",
                accent = AmberWarning,
                containerColor = AmberMutedBg.copy(alpha = 0.55f),
                totalOutflowMillion = result.totalBaselineOutflow8wMillion,
                totalToPrepareMillion = result.totalBaselineCashToPrepare8wMillion,
                lang = lang,
            )
            WeeklySummaryColumn(
                modifier = Modifier.weight(1f),
                title = if (isVi) "Sau điều chỉnh (8 tuần)" else "Adjusted (8W)",
                accent = EmeraldBright,
                containerColor = EmeraldMutedBg.copy(alpha = 0.65f),
                totalOutflowMillion = result.totalSimulatedOutflow8wMillion,
                totalToPrepareMillion = result.totalSimulatedCashToPrepare8wMillion,
                lang = lang,
            )
        }

        if (abs(prepDelta) >= 1.0) {
            Spacer(Modifier.height(10.dp))
            StatusPill(
                label = if (isVi) {
                    if (prepReduced) {
                        "Sau điều chỉnh giảm cần chuẩn bị thêm ${CurrencyFormatter.formatVndMillion(abs(prepDelta), lang)}"
                    } else {
                        "Sau điều chỉnh cần chuẩn bị thêm +${CurrencyFormatter.formatVndMillion(prepDelta, lang)}"
                    }
                } else {
                    if (prepReduced) {
                        "Adjusted plan reduces top-up needed by ${CurrencyFormatter.formatVndMillion(abs(prepDelta), lang)}"
                    } else {
                        "Adjusted plan increases top-up needed by +${CurrencyFormatter.formatVndMillion(prepDelta, lang)}"
                    }
                },
                textColor = if (prepReduced) EmeraldBright else CoralAlert,
                backgroundColor = if (prepReduced) EmeraldMutedBg else CoralMutedBg,
            )
        }

        Spacer(Modifier.height(12.dp))

        // Chart Metric Toggle (Top-up Needed vs Total Weekly Outflow)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val topupSelected = !showOutflowMode
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (topupSelected) CyanMutedBg else SlateContainer,
                border = BorderStroke(1.dp, if (topupSelected) CyanInfo else SlateBorder),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .testTag("weekly_cash_mode_topup")
                    .clickable { showOutflowMode = false }
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
                    Text(
                        text = if (isVi) "Cần chuẩn bị thêm" else "Top-up Needed",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (topupSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (topupSelected) CyanInfo else SlateTextSecondary,
                        maxLines = 1
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (showOutflowMode) CyanMutedBg else SlateContainer,
                border = BorderStroke(1.dp, if (showOutflowMode) CyanInfo else SlateBorder),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .testTag("weekly_cash_mode_outflow")
                    .clickable { showOutflowMode = true }
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
                    Text(
                        text = if (isVi) "Tổng chi tuần" else "Weekly Outflow",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (showOutflowMode) FontWeight.Bold else FontWeight.Medium,
                        color = if (showOutflowMode) CyanInfo else SlateTextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        WeeklyCashPreparationChart(
            weeks = result.weeklyCashPlan,
            showOutflowMode = showOutflowMode,
            lang = lang,
        )

        Spacer(Modifier.height(14.dp))

        Text(
            text = if (isVi) "Chi tiết từng tuần (Hiện trạng vs. Sau điều chỉnh)" else "Week-by-Week Detail (Baseline vs. Adjusted)",
            style = MaterialTheme.typography.labelLarge,
            color = IvoryText
        )
        Spacer(Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            result.weeklyCashPlan.forEach { week ->
                WeeklyCashRowCard(week = week, lang = lang)
            }
        }
    }
}

@Composable
private fun WeeklySummaryColumn(
    modifier: Modifier = Modifier,
    title: String,
    accent: Color,
    containerColor: Color,
    totalOutflowMillion: Double,
    totalToPrepareMillion: Double,
    lang: AppLanguage,
) {
    val isVi = lang == AppLanguage.VI
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = accent)
            Text(
                text = if (isVi) "Cần chuẩn bị thêm" else "Top-up needed",
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextSecondary
            )
            Text(
                text = CurrencyFormatter.formatVndMillion(totalToPrepareMillion, lang),
                style = TabularMetricStyle,
                color = if (totalToPrepareMillion > 0.0) IvoryText else EmeraldBright
            )
            Text(
                text = if (isVi) {
                    "Tổng chi: ${CurrencyFormatter.formatVndMillion(totalOutflowMillion, lang)}"
                } else {
                    "Outflow: ${CurrencyFormatter.formatVndMillion(totalOutflowMillion, lang)}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextMuted
            )
        }
    }
}

@Composable
private fun WeeklyCashRowCard(
    week: WeeklyCashNeedPoint,
    lang: AppLanguage,
) {
    val isVi = lang == AppLanguage.VI
    val hasGap = week.baselineCashToPrepareMillion > 0.0 || week.simulatedCashToPrepareMillion > 0.0

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("weekly_cash_row_${week.weekIndex}"),
        shape = RoundedCornerShape(12.dp),
        color = SlateContainer,
        border = BorderStroke(
            1.dp,
            if (week.simulatedCashToPrepareMillion > 0.0) CoralAlert.copy(alpha = 0.45f)
            else if (week.baselineCashToPrepareMillion > 0.0) AmberWarning.copy(alpha = 0.4f)
            else SlateBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isVi) week.labelVi else "Week ${week.weekIndex}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = IvoryText
                )
                StatusPill(
                    label = when {
                        week.simulatedCashToPrepareMillion > 0.0 -> if (isVi) {
                            "Cần thêm ${CurrencyFormatter.formatVndMillion(week.simulatedCashToPrepareMillion, lang)}"
                        } else {
                            "Need +${CurrencyFormatter.formatVndMillion(week.simulatedCashToPrepareMillion, lang)}"
                        }
                        week.baselineCashToPrepareMillion > 0.0 -> if (isVi) {
                            "Hết hụt sau ĐC"
                        } else {
                            "Gap resolved"
                        }
                        else -> if (isVi) "Đủ quỹ" else "Covered"
                    },
                    textColor = when {
                        week.simulatedCashToPrepareMillion > 0.0 -> CoralAlert
                        week.baselineCashToPrepareMillion > 0.0 -> EmeraldBright
                        else -> EmeraldBright
                    },
                    backgroundColor = if (week.simulatedCashToPrepareMillion > 0.0) CoralMutedBg else EmeraldMutedBg,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (isVi) "Hiện trạng" else "Baseline",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberWarning
                    )
                    Text(
                        text = if (isVi) {
                            "Chi: ${CurrencyFormatter.formatVndMillion(week.baselineOutflowMillion, lang)}"
                        } else {
                            "Out: ${CurrencyFormatter.formatVndMillion(week.baselineOutflowMillion, lang)}"
                        },
                        style = TabularCompactStyle,
                        color = IvoryText
                    )
                    Text(
                        text = if (isVi) {
                            "Thu: ${CurrencyFormatter.formatVndMillion(week.baselineInflowMillion, lang)}"
                        } else {
                            "In: ${CurrencyFormatter.formatVndMillion(week.baselineInflowMillion, lang)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                    Text(
                        text = if (isVi) {
                            "Chuẩn bị thêm: ${CurrencyFormatter.formatVndMillion(week.baselineCashToPrepareMillion, lang)}"
                        } else {
                            "Prep: ${CurrencyFormatter.formatVndMillion(week.baselineCashToPrepareMillion, lang)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (week.baselineCashToPrepareMillion > 0.0) AmberWarning else SlateTextMuted
                    )
                    Text(
                        text = if (isVi) {
                            "Dư cuối tuần: ${CurrencyFormatter.formatVndMillion(week.baselineEndingCashMillion, lang)}"
                        } else {
                            "End bal: ${CurrencyFormatter.formatVndMillion(week.baselineEndingCashMillion, lang)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (week.baselineEndingCashMillion < 0.0) CoralAlert else SlateTextMuted
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (isVi) "Sau điều chỉnh" else "Adjusted",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldBright
                    )
                    Text(
                        text = if (isVi) {
                            "Chi: ${CurrencyFormatter.formatVndMillion(week.simulatedOutflowMillion, lang)}"
                        } else {
                            "Out: ${CurrencyFormatter.formatVndMillion(week.simulatedOutflowMillion, lang)}"
                        },
                        style = TabularCompactStyle,
                        color = IvoryText
                    )
                    Text(
                        text = if (isVi) {
                            "Thu: ${CurrencyFormatter.formatVndMillion(week.simulatedInflowMillion, lang)}"
                        } else {
                            "In: ${CurrencyFormatter.formatVndMillion(week.simulatedInflowMillion, lang)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                    Text(
                        text = if (isVi) {
                            "Chuẩn bị thêm: ${CurrencyFormatter.formatVndMillion(week.simulatedCashToPrepareMillion, lang)}"
                        } else {
                            "Prep: ${CurrencyFormatter.formatVndMillion(week.simulatedCashToPrepareMillion, lang)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (week.simulatedCashToPrepareMillion > 0.0) CoralAlert else EmeraldBright
                    )
                    Text(
                        text = if (isVi) {
                            "Dư cuối tuần: ${CurrencyFormatter.formatVndMillion(week.simulatedEndingCashMillion, lang)}"
                        } else {
                            "End bal: ${CurrencyFormatter.formatVndMillion(week.simulatedEndingCashMillion, lang)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (week.simulatedEndingCashMillion < 0.0) CoralAlert else SlateTextMuted
                    )
                }
            }
        }
    }
}
