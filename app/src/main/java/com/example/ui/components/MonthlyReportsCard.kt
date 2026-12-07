package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.model.MonthlyFinancialReport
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

@Composable
fun MonthlyReportsCard(
    reports: List<MonthlyFinancialReport>,
    lang: AppLanguage,
) {
    val isVi = lang == AppLanguage.VI

    val years = remember(reports) {
        reports.map { it.reportYear.toInt() }.distinct().sortedDescending()
    }
    var selectedYear by remember(years) { mutableStateOf(years.firstOrNull() ?: 2026) }
    LaunchedEffect(years) {
        if (years.isNotEmpty() && selectedYear !in years) {
            selectedYear = years.first()
        }
    }

    val yearReports = remember(reports, selectedYear) {
        reports.filter { it.reportYear.toInt() == selectedYear }.sortedBy { it.reportMonth }
    }
    var selectedMonth by remember(selectedYear, yearReports) {
        mutableStateOf(yearReports.lastOrNull()?.reportMonth?.toInt() ?: 1)
    }
    LaunchedEffect(yearReports) {
        if (yearReports.isNotEmpty() && yearReports.none { it.reportMonth.toInt() == selectedMonth }) {
            selectedMonth = yearReports.last().reportMonth.toInt()
        }
    }

    val activeReport = yearReports.firstOrNull { it.reportMonth.toInt() == selectedMonth }
        ?: yearReports.lastOrNull()
    var showAllMonthsTable by remember { mutableStateOf(false) }
    var activeTip by remember { mutableStateOf<FinancialConcept?>(null) }

    FintechCard(
        containerColor = SlateContainer,
        borderColor = SlateBorder,
        modifier = Modifier.testTag("monthly_ytd_reports_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = CyanInfo, modifier = Modifier.size(20.dp))
                Text(
                    text = if (isVi) "Báo cáo KQKD: Tháng & Lũy kế Năm" else "Monthly & YTD P&L Reports",
                    style = MaterialTheme.typography.titleMedium,
                    color = IvoryText
                )
            }
            if (activeReport != null) {
                StatusPill(
                    label = activeReport.periodKey,
                    textColor = EmeraldBright,
                    backgroundColor = EmeraldMutedBg
                )
            }
        }

        if (reports.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (isVi) {
                    "Chưa có báo cáo tháng. Hãy nhập file PDF/Excel KQKD từ Hộp thư để tự động lưu số liệu theo tháng và cộng dồn lũy kế năm."
                } else {
                    "No monthly P&L reports stored yet. Import a PDF/XLSX financial report in Inbox to track Monthly and YTD cumulative results."
                },
                style = MaterialTheme.typography.bodySmall,
                color = SlateTextSecondary
            )
            return@FintechCard
        }

        Spacer(Modifier.height(10.dp))

        // Year pills (if > 1 year or show current fiscal year)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            years.forEach { yr ->
                val isYearSel = yr == selectedYear
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isYearSel) CyanMutedBg else SlateElevated,
                    border = BorderStroke(1.dp, if (isYearSel) CyanInfo else SlateBorder),
                    modifier = Modifier.clickable { selectedYear = yr }
                ) {
                    Text(
                        text = if (isVi) "Năm $yr" else "FY $yr",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isYearSel) FontWeight.Bold else FontWeight.Normal,
                        color = if (isYearSel) CyanInfo else SlateTextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Month selector pills for the chosen year
            yearReports.forEach { rep ->
                val mo = rep.reportMonth.toInt()
                val isMoSel = mo == activeReport?.reportMonth?.toInt()
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isMoSel) EmeraldMutedBg else SlateElevated,
                    border = BorderStroke(1.dp, if (isMoSel) EmeraldPrimary else SlateBorder),
                    modifier = Modifier
                        .testTag("report_month_pill_${rep.periodKey}")
                        .clickable { selectedMonth = mo }
                ) {
                    Text(
                        text = "T${mo.toString().padStart(2, '0')}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isMoSel) FontWeight.Bold else FontWeight.Normal,
                        color = if (isMoSel) EmeraldBright else SlateTextSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        if (activeReport != null) {
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Monthly Column
                PeriodMetricBox(
                    title = if (isVi) "Trong Tháng ${activeReport.reportMonth.toString().padStart(2, '0')}" else "Month ${activeReport.reportMonth.toString().padStart(2, '0')}",
                    badge = activeReport.provenance.take(12),
                    badgeColor = CyanInfo,
                    revenue = activeReport.monthlyRevenueMillion,
                    grossProfit = activeReport.monthlyGrossProfitMillion,
                    marginPct = activeReport.monthlyGrossMarginPct,
                    ebitda = activeReport.monthlyEbitdaMillion,
                    netProfit = activeReport.monthlyNetProfitMillion,
                    lang = lang,
                    accent = CyanInfo,
                    onConceptTipClick = { activeTip = it },
                    modifier = Modifier.weight(1f)
                )

                // YTD Cumulative Column
                PeriodMetricBox(
                    title = if (isVi) "Lũy kế T01–T${activeReport.reportMonth.toString().padStart(2, '0')}" else "YTD M01–M${activeReport.reportMonth.toString().padStart(2, '0')}",
                    badge = if (activeReport.ytdSource == "EXTRACTED") {
                        if (isVi) "Từ BC" else "Report"
                    } else {
                        if (isVi) "Cộng dồn" else "Auto YTD"
                    },
                    badgeColor = EmeraldBright,
                    revenue = activeReport.ytdRevenueMillion,
                    grossProfit = activeReport.ytdGrossProfitMillion,
                    marginPct = activeReport.ytdGrossMarginPct,
                    ebitda = activeReport.ytdEbitdaMillion,
                    netProfit = activeReport.ytdNetProfitMillion,
                    lang = lang,
                    accent = EmeraldBright,
                    headerConcept = FinancialConcept.YTD,
                    onConceptTipClick = { activeTip = it },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = (if (isVi) "Nguồn: " else "Source: ") + activeReport.sourceFile,
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextMuted,
                maxLines = 1
            )

            if (yearReports.size > 1) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showAllMonthsTable = !showAllMonthsTable }
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isVi) {
                            "Bảng chi tiết ${yearReports.size} tháng & lũy kế năm $selectedYear"
                        } else {
                            "View all ${yearReports.size} months & YTD progression ($selectedYear)"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = CyanInfo
                    )
                    Icon(
                        imageVector = if (showAllMonthsTable) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = CyanInfo
                    )
                }

                AnimatedVisibility(visible = showAllMonthsTable) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SlateElevated)
                            .border(1.dp, SlateBorder, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = if (isVi) "Kỳ" else "Mo",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextMuted,
                                modifier = Modifier.weight(0.7f)
                            )
                            Text(
                                text = if (isVi) "DT Tháng" else "Monthly Rev",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextMuted,
                                modifier = Modifier.weight(1.2f)
                            )
                            Text(
                                text = "EBITDA",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextMuted,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (isVi) "Lũy kế DT" else "YTD Rev",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldBright,
                                modifier = Modifier.weight(1.3f)
                            )
                        }
                        HorizontalDivider(color = SlateBorder)
                        yearReports.forEach { row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedMonth = row.reportMonth.toInt() }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "T${row.reportMonth.toString().padStart(2, '0')}",
                                    style = TabularCompactStyle,
                                    color = if (row.reportMonth.toInt() == activeReport.reportMonth.toInt()) CyanInfo else IvoryText,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(0.7f)
                                )
                                Text(
                                    text = CurrencyFormatter.formatVndMillion(row.monthlyRevenueMillion, lang),
                                    style = TabularCompactStyle,
                                    color = IvoryText,
                                    modifier = Modifier.weight(1.2f)
                                )
                                Text(
                                    text = CurrencyFormatter.formatVndMillion(row.monthlyEbitdaMillion, lang),
                                    style = TabularCompactStyle,
                                    color = SlateTextSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = CurrencyFormatter.formatVndMillion(row.ytdRevenueMillion, lang),
                                    style = TabularCompactStyle,
                                    color = EmeraldBright,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1.3f)
                                )
                            }
                        }
                    }
                }
            }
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
private fun PeriodMetricBox(
    title: String,
    badge: String,
    badgeColor: Color,
    revenue: Double,
    grossProfit: Double,
    marginPct: Double,
    ebitda: Double,
    netProfit: Double,
    lang: AppLanguage,
    accent: Color,
    modifier: Modifier = Modifier,
    headerConcept: FinancialConcept? = null,
    onConceptTipClick: ((FinancialConcept) -> Unit)? = null,
) {
    val isVi = lang == AppLanguage.VI
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(SlateElevated)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (headerConcept != null && onConceptTipClick != null) {
                        Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onConceptTipClick(headerConcept) }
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
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 1
                )
                if (headerConcept != null && onConceptTipClick != null) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = title,
                        tint = CyanInfo,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                maxLines = 1
            )
        }
        ReportStatLine(if (isVi) "Doanh thu" else "Revenue", CurrencyFormatter.formatVndMillion(revenue, lang), IvoryText)
        ReportStatLine(
            if (isVi) "LN gộp" else "Gross Profit",
            "${CurrencyFormatter.formatVndMillion(grossProfit, lang)} (${CurrencyFormatter.formatPercent(marginPct)})",
            SlateTextSecondary
        )
        ReportStatLine(
            label = "EBITDA",
            value = CurrencyFormatter.formatVndMillion(ebitda, lang),
            valueColor = accent,
            onTipClick = onConceptTipClick?.let { cb -> { cb(FinancialConcept.EBITDA) } }
        )
        ReportStatLine(if (isVi) "LN ròng" else "Net Profit", CurrencyFormatter.formatVndMillion(netProfit, lang), IvoryText)
    }
}

@Composable
private fun ReportStatLine(
    label: String,
    value: String,
    valueColor: Color,
    onTipClick: (() -> Unit)? = null,
) {
    Column(
        modifier = if (onTipClick != null) {
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onTipClick)
        } else Modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = SlateTextMuted, maxLines = 1)
            if (onTipClick != null) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = label,
                    tint = CyanInfo,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
        Text(text = value, style = TabularCompactStyle, color = valueColor, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
