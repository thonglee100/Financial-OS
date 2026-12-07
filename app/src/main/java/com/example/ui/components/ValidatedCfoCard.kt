package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.AppLanguage
import com.example.i18n.CurrencyFormatter
import com.example.model.CfoFormulaItem
import com.example.model.CfoKpiItem
import com.example.model.GeminiModelTier
import com.example.model.GroundedWebSource
import com.example.model.InventoryClearanceItem
import com.example.model.ValidatedCfoRecommendation
import com.example.model.WeeklyCashRow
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
import com.example.ui.theme.SlateCardHighest
import com.example.ui.theme.SlateContainer
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.TabularCompactStyle
import com.example.ui.theme.TabularMetricStyle
import kotlin.math.abs

@Composable
fun ValidatedCfoRecommendationCard(
    validated: ValidatedCfoRecommendation,
    lang: AppLanguage,
    modifier: Modifier = Modifier,
) {
    val resp = validated.response
    val isVi = lang == AppLanguage.VI

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("validated_cfo_card"),
        shape = RoundedCornerShape(18.dp),
        color = SlateElevated,
        border = BorderStroke(
            1.dp,
            if (validated.allRulesPassed) EmeraldPrimary.copy(alpha = 0.45f) else AmberWarning.copy(alpha = 0.5f)
        ),
        tonalElevation = 3.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Pipeline & Validation Badge Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val pipelineLabel = if (validated.modelUsed == GeminiModelTier.GEMINI_4_HYDROGEN) {
                    if (isVi) "Engine → Tra cứu → Gemini → Kiểm định" else "Engine → Search → Gemini → Validator"
                } else {
                    val modelName = validated.modelUsed.displayName
                    if (isVi) "Engine → $modelName → Kiểm định" else "Engine → $modelName → Validator"
                }
                StatusPill(
                    label = pipelineLabel,
                    textColor = CyanInfo,
                    backgroundColor = CyanMutedBg,
                )
                StatusPill(
                    label = if (validated.allRulesPassed) {
                        if (isVi) "ĐẠT 6/6 QUY TẮC" else "6/6 RULES PASSED"
                    } else {
                        val passed = validated.checks.count { it.passed }
                        if (isVi) "CẦN RÀ SOÁT ($passed/6)" else "REVIEW ($passed/6)"
                    },
                    textColor = if (validated.allRulesPassed) EmeraldBright else AmberWarning,
                    backgroundColor = if (validated.allRulesPassed) EmeraldMutedBg else AmberMutedBg,
                    modifier = Modifier.testTag("cfo_validation_badge")
                )
            }

            // Headline + Horizon + Confidence
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = resp.headline,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = IvoryText
                )
                val metaParts = buildList {
                    if (resp.horizonLabel.isNotBlank()) add(resp.horizonLabel)
                    add(
                        if (isVi) "Độ tin cậy ${(resp.confidenceScore * 100).toInt()}%"
                        else "Confidence ${(resp.confidenceScore * 100).toInt()}%"
                    )
                }
                Text(
                    text = metaParts.joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldBright
                )
            }

            // 2. Concise Executive Summary
            if (resp.executiveSummary.isNotBlank()) {
                Text(
                    text = resp.executiveSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = IvoryText
                )
            }

            // 3. KPI Cards Grid (Canonical metrics + AI highlights)
            val kpiTiles = remember(validated, lang) {
                buildKpiTiles(validated, lang)
            }
            if (kpiTiles.isNotEmpty()) {
                Column(
                    modifier = Modifier.testTag("cfo_kpi_grid"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    kpiTiles.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { kpi ->
                                CfoKpiTile(
                                    kpi = kpi,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // 4. Allocation Gap / Missing Data Alert Box
            val hasGap = resp.targetCashMillion > 0.0 && abs(validated.allocationGapMillion) > 1.0
            if (hasGap || resp.missingDataRequests.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = AmberMutedBg,
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = if (isVi) "Cảnh báo kiểm soát" else "Validation warning",
                                tint = AmberWarning,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isVi) "Cảnh báo Sai lệch & Dữ liệu thiếu" else "Reconciliation & Missing Data Notice",
                                style = MaterialTheme.typography.labelLarge,
                                color = AmberWarning
                            )
                        }
                        if (hasGap) {
                            val gapFormatted = CurrencyFormatter.formatVndMillion(abs(validated.allocationGapMillion), lang)
                            Text(
                                text = if (validated.allocationGapMillion > 0) {
                                    if (isVi) "• Còn thiếu $gapFormatted chưa phân bổ đủ vào kế hoạch hành động so với mục tiêu."
                                    else "• $gapFormatted remains unallocated against the stated cash target."
                                } else {
                                    if (isVi) "• Tổng kế hoạch phân bổ vượt mục tiêu $gapFormatted."
                                    else "• Allocated schedule exceeds target by $gapFormatted."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = IvoryText
                            )
                        }
                        resp.missingDataRequests.forEach { req ->
                            Text(
                                text = "• $req",
                                style = MaterialTheme.typography.bodySmall,
                                color = IvoryText
                            )
                        }
                    }
                }
            }

            // 5. Collapsible Weekly Cashflow Schedule
            if (resp.weeklySchedule.isNotEmpty()) {
                ExpandableCfoSection(
                    title = if (isVi) "Kế hoạch Dòng tiền Theo tuần (${resp.weeklySchedule.size})" else "Weekly Cashflow Schedule (${resp.weeklySchedule.size})",
                    icon = Icons.Default.CalendarMonth,
                    initiallyExpanded = true,
                    testTag = "cfo_section_weekly"
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        resp.weeklySchedule.forEach { row ->
                            WeeklyCashRowItem(row = row, lang = lang)
                        }
                    }
                }
            }

            // 6. Collapsible Inventory Clearance Economics
            if (resp.inventoryClearance.isNotEmpty()) {
                ExpandableCfoSection(
                    title = if (isVi) "Kinh tế học Thanh lý Tồn kho (${resp.inventoryClearance.size})" else "Inventory Clearance Economics (${resp.inventoryClearance.size})",
                    icon = Icons.Default.Inventory2,
                    initiallyExpanded = true,
                    testTag = "cfo_section_clearance"
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        resp.inventoryClearance.forEach { item ->
                            InventoryClearanceCard(item = item, lang = lang)
                        }
                    }
                }
            }

            // 7. Grounded Regulatory, Circulars & Market Intelligence
            val hasRegulatorySection = resp.regulatoryNotes.isNotEmpty() ||
                validated.regulatoryMarketBrief.isNotBlank() ||
                validated.groundedSources.isNotEmpty()
            if (hasRegulatorySection) {
                val uriHandler = LocalUriHandler.current
                ExpandableCfoSection(
                    title = if (isVi) {
                        "Thông tư, Quy định & Thị trường (${validated.groundedSources.size})"
                    } else {
                        "Regulations, Circulars & Market (${validated.groundedSources.size})"
                    },
                    icon = Icons.Default.Public,
                    initiallyExpanded = true,
                    testTag = "cfo_section_regulatory"
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (validated.groundedSources.isNotEmpty()) {
                            StatusPill(
                                label = if (isVi) "Đối chiếu trực tuyến Google Search" else "Verified via Google Search Grounding",
                                textColor = EmeraldBright,
                                backgroundColor = EmeraldMutedBg
                            )
                        }
                        if (resp.regulatoryNotes.isNotEmpty()) {
                            resp.regulatoryNotes.forEach { note ->
                                Text(
                                    text = "• $note",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IvoryText
                                )
                            }
                        } else if (validated.regulatoryMarketBrief.isNotBlank()) {
                            Text(
                                text = validated.regulatoryMarketBrief,
                                style = MaterialTheme.typography.bodySmall,
                                color = IvoryText
                            )
                        }
                        if (validated.searchQueriesUsed.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                validated.searchQueriesUsed.forEach { q ->
                                    StatusPill(
                                        label = q,
                                        textColor = SlateTextSecondary,
                                        backgroundColor = SlateContainer
                                    )
                                }
                            }
                        }
                        if (validated.groundedSources.isNotEmpty()) {
                            HorizontalDivider(color = SlateBorder)
                            Text(
                                text = if (isVi) "Nguồn tham khảo tin cậy" else "Trusted Web Sources",
                                style = MaterialTheme.typography.labelLarge,
                                color = CyanInfo
                            )
                            validated.groundedSources.forEachIndexed { idx, src ->
                                GroundedSourceRow(
                                    source = src,
                                    testTag = "cfo_grounded_source_$idx",
                                    onClick = {
                                        if (src.uri.startsWith("https://") || src.uri.startsWith("http://")) {
                                            runCatching { uriHandler.openUri(src.uri) }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 8. Collapsible Formulas & Assumptions
            if (resp.formulas.isNotEmpty() || resp.assumptions.isNotEmpty()) {
                ExpandableCfoSection(
                    title = if (isVi) "Công thức & Giả định (${resp.formulas.size + resp.assumptions.size})" else "Formulas & Assumptions (${resp.formulas.size + resp.assumptions.size})",
                    icon = Icons.Default.Calculate,
                    initiallyExpanded = false,
                    testTag = "cfo_section_formulas"
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        resp.formulas.forEach { formula ->
                            FormulaCard(formula = formula)
                        }
                        if (resp.assumptions.isNotEmpty()) {
                            Text(
                                text = if (isVi) "Giả định mô hình" else "Explicit Modeling Assumptions",
                                style = MaterialTheme.typography.labelLarge,
                                color = CyanInfo
                            )
                            resp.assumptions.forEach { assumption ->
                                Text(
                                    text = "• $assumption",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // 8. Collapsible Validation Audit & Data Sources
            ExpandableCfoSection(
                title = if (isVi) "Kiểm định 6 Quy tắc & Nguồn dữ liệu" else "6-Rule Validation & Data Provenance",
                icon = Icons.Default.VerifiedUser,
                initiallyExpanded = !validated.allRulesPassed,
                testTag = "cfo_section_audit"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    validated.checks.forEach { check ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (check.passed) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                                contentDescription = if (check.passed) "Rule passed" else "Rule warning",
                                tint = if (check.passed) EmeraldBright else AmberWarning,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isVi) check.titleVi else check.titleEn,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = IvoryText
                                )
                                Text(
                                    text = if (isVi) check.detailVi else check.detailEn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            }
                        }
                    }

                    if (resp.dataSources.isNotEmpty()) {
                        HorizontalDivider(color = SlateBorder)
                        Text(
                            text = if (isVi) "Nguồn dữ liệu đối soát" else "Verified Data Provenance",
                            style = MaterialTheme.typography.labelLarge,
                            color = CyanInfo
                        )
                        resp.dataSources.forEach { src ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SlateContainer)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(src.sourceName, style = MaterialTheme.typography.labelLarge, color = IvoryText)
                                    if (src.metricOrRecord.isNotBlank()) {
                                        Text(src.metricOrRecord, style = MaterialTheme.typography.bodySmall, color = SlateTextSecondary)
                                    }
                                }
                                Text(
                                    text = "${src.confidencePct}%",
                                    style = TabularCompactStyle,
                                    color = EmeraldBright
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildKpiTiles(
    validated: ValidatedCfoRecommendation,
    lang: AppLanguage,
): List<CfoKpiItem> {
    val isVi = lang == AppLanguage.VI
    val resp = validated.response
    val tiles = mutableListOf<CfoKpiItem>()

    if (resp.targetCashMillion > 0.0) {
        tiles += CfoKpiItem(
            label = if (isVi) "Mục tiêu tiền mặt" else "Cash Target",
            valueText = CurrencyFormatter.formatVndMillion(resp.targetCashMillion, lang),
            tone = "INFO"
        )
        tiles += CfoKpiItem(
            label = if (isVi) "Tiền dự kiến thu" else "Expected Cash",
            valueText = CurrencyFormatter.formatVndMillion(validated.totalExpectedCashMillion, lang),
            tone = if (abs(validated.allocationGapMillion) <= 5.0) "POSITIVE" else "WARNING"
        )
        tiles += CfoKpiItem(
            label = if (isVi) "Tiền đã thực nhận" else "Cash Collected",
            valueText = CurrencyFormatter.formatVndMillion(validated.totalCashCollectedMillion, lang),
            tone = if (validated.totalCashCollectedMillion > 0.0) "POSITIVE" else "NEUTRAL"
        )
        tiles += CfoKpiItem(
            label = if (isVi) "Còn thiếu mục tiêu" else "Cash Shortfall",
            valueText = CurrencyFormatter.formatVndMillion(validated.cashShortfallMillion, lang),
            tone = if (validated.cashShortfallMillion > 0.0) "WARNING" else "POSITIVE"
        )
        if (validated.totalBookReleaseMillion > 0.0) {
            tiles += CfoKpiItem(
                label = if (isVi) "Giảm tài sản sổ" else "Book Release",
                valueText = CurrencyFormatter.formatVndMillion(validated.totalBookReleaseMillion, lang),
                tone = "NEUTRAL"
            )
        }
        if (resp.inventoryClearance.isNotEmpty()) {
            tiles += CfoKpiItem(
                label = if (isVi) "Lãi/Lỗ thanh lý" else "Clearance P&L",
                valueText = CurrencyFormatter.formatVndMillion(validated.totalClearancePnlMillion, lang),
                tone = if (validated.totalClearancePnlMillion < 0.0) "CRITICAL" else "POSITIVE"
            )
        }
    } else {
        tiles.addAll(resp.kpiHighlights.take(4))
    }
    return tiles
}

@Composable
private fun CfoKpiTile(
    kpi: CfoKpiItem,
    modifier: Modifier = Modifier,
) {
    val (accentColor, bgColor) = when (kpi.tone.uppercase()) {
        "POSITIVE" -> EmeraldBright to EmeraldMutedBg
        "WARNING" -> AmberWarning to AmberMutedBg
        "CRITICAL" -> CoralAlert to CoralMutedBg
        "INFO" -> CyanInfo to CyanMutedBg
        else -> IvoryText to SlateContainer
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = kpi.label,
                style = MaterialTheme.typography.labelMedium,
                color = SlateTextSecondary,
                maxLines = 1
            )
            Text(
                text = kpi.valueText,
                style = TabularMetricStyle,
                color = accentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WeeklyCashRowItem(
    row: WeeklyCashRow,
    lang: AppLanguage,
) {
    val isVi = lang == AppLanguage.VI
    val catColor = when (row.sourceCategory.uppercase()) {
        "AR" -> CyanInfo
        "INVENTORY" -> AmberWarning
        "AP" -> CoralAlert
        else -> EmeraldBright
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = SlateContainer,
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = row.weekLabel,
                        textColor = IvoryText,
                        backgroundColor = SlateCardHighest
                    )
                    StatusPill(
                        label = row.sourceCategory,
                        textColor = catColor,
                        backgroundColor = SlateElevated
                    )
                }
                Text(
                    text = "+${CurrencyFormatter.formatVndMillion(row.expectedCashMillion, lang)}",
                    style = TabularCompactStyle,
                    fontWeight = FontWeight.Bold,
                    color = EmeraldBright
                )
            }
            Text(
                text = row.sourceEntity,
                style = MaterialTheme.typography.titleSmall,
                color = IvoryText
            )
            if (row.note.isNotBlank()) {
                Text(
                    text = row.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricMiniLabel(
                    label = if (isVi) "Giảm sổ" else "Book Rel.",
                    value = CurrencyFormatter.formatVndMillion(row.bookReleaseMillion, lang),
                    valueColor = SlateTextSecondary
                )
                MetricMiniLabel(
                    label = if (isVi) "Thực nhận" else "Collected",
                    value = CurrencyFormatter.formatVndMillion(row.cashCollectedMillion, lang),
                    valueColor = if (row.cashCollectedMillion > 0.0) EmeraldBright else SlateTextMuted
                )
                MetricMiniLabel(
                    label = if (isVi) "Lũy kế" else "Cumul.",
                    value = CurrencyFormatter.formatVndMillion(row.cumulativeExpectedMillion, lang),
                    valueColor = CyanInfo
                )
                MetricMiniLabel(
                    label = if (isVi) "Còn thiếu" else "Shortfall",
                    value = CurrencyFormatter.formatVndMillion(row.cashShortfallMillion, lang),
                    valueColor = if (row.cashShortfallMillion > 0.0) AmberWarning else EmeraldBright
                )
            }
        }
    }
}

@Composable
private fun InventoryClearanceCard(
    item: InventoryClearanceItem,
    lang: AppLanguage,
) {
    val isVi = lang == AppLanguage.VI
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = SlateContainer,
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = item.skuOrGroup,
                style = MaterialTheme.typography.titleSmall,
                color = IvoryText
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricMiniLabel(
                    label = if (isVi) "Giá sổ xuất" else "Book Value",
                    value = CurrencyFormatter.formatVndMillion(item.bookValueReleasedMillion, lang),
                    valueColor = IvoryText
                )
                MetricMiniLabel(
                    label = if (isVi) "Chiết khấu & phí" else "Disc. & Cost",
                    value = "${CurrencyFormatter.formatPercent(item.discountPct)} / ${CurrencyFormatter.formatVndMillion(item.sellingAndTaxCostMillion, lang)}",
                    valueColor = AmberWarning
                )
                MetricMiniLabel(
                    label = if (isVi) "Thu thuần" else "Net Proceeds",
                    value = CurrencyFormatter.formatVndMillion(item.salesProceedsMillion, lang),
                    valueColor = CyanInfo
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricMiniLabel(
                    label = if (isVi) "Thực nhận" else "Cash Collected",
                    value = CurrencyFormatter.formatVndMillion(item.cashCollectedMillion, lang),
                    valueColor = EmeraldBright
                )
                MetricMiniLabel(
                    label = if (isVi) "Lãi/Lỗ thanh lý" else "Clearance P&L",
                    value = CurrencyFormatter.formatVndMillion(item.grossProfitLossMillion, lang),
                    valueColor = if (item.grossProfitLossMillion < 0.0) CoralAlert else EmeraldBright
                )
            }
            if (item.paymentTermNote.isNotBlank()) {
                Text(
                    text = item.paymentTermNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )
            }
        }
    }
}

@Composable
private fun FormulaCard(formula: CfoFormulaItem) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = SlateContainer,
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(formula.name, style = MaterialTheme.typography.labelLarge, color = IvoryText)
                if (formula.result.isNotBlank()) {
                    StatusPill(
                        label = formula.result,
                        textColor = EmeraldBright,
                        backgroundColor = EmeraldMutedBg
                    )
                }
            }
            Text(
                text = formula.expression,
                style = TabularCompactStyle,
                color = CyanInfo
            )
        }
    }
}

@Composable
private fun GroundedSourceRow(
    source: GroundedWebSource,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .testTag(testTag)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = SlateContainer,
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = source.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = IvoryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = source.uri,
                    style = MaterialTheme.typography.bodySmall,
                    color = CyanInfo,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = source.title,
                tint = CyanInfo,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun MetricMiniLabel(
    label: String,
    value: String,
    valueColor: Color,
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = SlateTextMuted)
        Text(value, style = TabularCompactStyle, color = valueColor)
    }
}

@Composable
private fun ExpandableCfoSection(
    title: String,
    icon: ImageVector,
    initiallyExpanded: Boolean,
    testTag: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by remember(initiallyExpanded) { mutableStateOf(initiallyExpanded) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SlateCardHighest.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag(testTag)
                .clickable { expanded = !expanded }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = EmeraldBright,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = IvoryText
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = SlateTextSecondary
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                content = content
            )
        }
    }
}
