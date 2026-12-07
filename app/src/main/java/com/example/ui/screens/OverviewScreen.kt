package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.i18n.AppLanguage
import com.example.i18n.CurrencyFormatter
import com.example.i18n.stringsFor
import com.example.model.AlertSeverity
import com.example.model.MainTab
import com.example.model.OperationsModule
import com.example.ui.components.CccCycleBreakdownBar
import com.example.ui.components.FinancialConcept
import com.example.ui.components.FinancialConceptTipDialog
import com.example.ui.components.FintechCard
import com.example.ui.components.HealthScoreGauge
import com.example.ui.components.MonthlyReportsCard
import com.example.ui.components.StatusPill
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
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.TabularHeroStyle
import com.example.ui.theme.TabularMetricStyle
import com.example.viewmodel.WorkspaceData

@Composable
fun OverviewScreen(
    data: WorkspaceData,
    lang: AppLanguage,
    onOpenOperations: (OperationsModule) -> Unit,
    onOpenTab: (MainTab) -> Unit,
) {
    val strings = stringsFor(lang)
    val m = data.metrics
    val pendingInbox = data.proposals.count { it.status == "PENDING" }
    var activeTip by remember { mutableStateOf<FinancialConcept?>(null) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Hero Cash Position & Health Score Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(SlateContainer, EmeraldMutedBg.copy(alpha = 0.72f))
                            )
                        )
                        .border(1.dp, EmeraldPrimary.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                StatusPill(
                                    label = m.industry,
                                    textColor = EmeraldBright,
                                    backgroundColor = EmeraldMutedBg
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = strings.availableCash,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SlateTextSecondary
                                )
                                Text(
                                    text = CurrencyFormatter.formatVndMillion(m.cashPositionMillion, lang),
                                    style = TabularHeroStyle,
                                    color = IvoryText
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .testTag("overview_tip_health_score")
                                    .clickable { activeTip = FinancialConcept.HEALTH_SCORE }
                                    .padding(2.dp)
                            ) {
                                HealthScoreGauge(
                                    score = m.healthScore,
                                    label = strings.healthScore
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MiniStatTile(
                                label = strings.workingCapital,
                                value = CurrencyFormatter.formatVndMillion(m.netWorkingCapitalMillion, lang),
                                accent = CyanInfo,
                                modifier = Modifier.weight(1f),
                                onTipClick = { activeTip = FinancialConcept.WORKING_CAPITAL }
                            )
                            MiniStatTile(
                                label = strings.ebitda,
                                value = CurrencyFormatter.formatVndMillion(m.ebitdaMillion, lang),
                                accent = EmeraldBright,
                                modifier = Modifier.weight(1f),
                                onTipClick = { activeTip = FinancialConcept.EBITDA }
                            )
                            MiniStatTile(
                                label = strings.bankDebt,
                                value = CurrencyFormatter.formatVndMillion(m.totalDebtMillion, lang),
                                accent = CoralAlert,
                                modifier = Modifier.weight(1f),
                                onTipClick = { activeTip = FinancialConcept.DEBT_LEVERAGE }
                            )
                        }
                    }
                }
            }

            // 2. Cash Conversion Cycle (DSO / DIO / DPO / CCC)
            item {
                FintechCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { activeTip = FinancialConcept.CCC }
                                .padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = strings.cashConversionCycle,
                                style = MaterialTheme.typography.titleMedium,
                                color = IvoryText
                            )
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = if (lang == AppLanguage.VI) "Giải thích CCC" else "Explain CCC",
                                tint = CyanInfo,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        StatusPill(
                            label = CurrencyFormatter.formatDays(m.cccDays.toDouble(), lang),
                            textColor = if (m.cccDays > 65) CoralAlert else EmeraldBright,
                            backgroundColor = if (m.cccDays > 65) CoralMutedBg else EmeraldMutedBg,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable { activeTip = FinancialConcept.CCC }
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    CccCycleBreakdownBar(
                        dsoDays = m.dsoDays,
                        dioDays = m.dioDays,
                        dpoDays = m.dpoDays,
                        cccDays = m.cccDays,
                        lang = lang,
                        onConceptClick = { activeTip = it }
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.annualRevenue}: ${CurrencyFormatter.formatVndMillion(m.annualRevenueMillion, lang)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                        Row(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .testTag("overview_tip_gross_margin")
                                .clickable { activeTip = FinancialConcept.GROSS_MARGIN }
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${strings.grossMargin}: ${CurrencyFormatter.formatPercent(m.grossMarginPct)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldBright
                            )
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = if (lang == AppLanguage.VI) "Giải thích Biên LN gộp" else "Explain Gross Margin",
                                tint = CyanInfo,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // 2b. Monthly & YTD Cumulative P&L Reports
            item {
                MonthlyReportsCard(
                    reports = data.monthlyReports,
                    lang = lang,
                )
            }

            // 3. All 8 Modules Quick Access Grid
            item {
                Text(
                    text = strings.moduleShortcuts,
                    style = MaterialTheme.typography.titleMedium,
                    color = IvoryText
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ModuleShortcutCard(
                            title = strings.modCash,
                            value = CurrencyFormatter.formatVndMillion(m.cashPositionMillion, lang),
                            icon = Icons.Default.AccountBalanceWallet,
                            accent = EmeraldPrimary,
                            testTag = "shortcut_cash",
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenOperations(OperationsModule.CASH) }
                        )
                        ModuleShortcutCard(
                            title = strings.modAr,
                            value = CurrencyFormatter.formatVndMillion(m.totalArMillion, lang),
                            icon = Icons.AutoMirrored.Filled.ReceiptLong,
                            accent = CyanInfo,
                            testTag = "shortcut_ar",
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenOperations(OperationsModule.AR) }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ModuleShortcutCard(
                            title = strings.modAp,
                            value = CurrencyFormatter.formatVndMillion(m.totalApMillion, lang),
                            icon = Icons.Default.Payments,
                            accent = AmberWarning,
                            testTag = "shortcut_ap",
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenOperations(OperationsModule.AP) }
                        )
                        ModuleShortcutCard(
                            title = strings.modInventory,
                            value = CurrencyFormatter.formatVndMillion(m.totalInventoryMillion, lang),
                            icon = Icons.Default.Inventory2,
                            accent = AmberWarning,
                            testTag = "shortcut_inventory",
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenOperations(OperationsModule.INVENTORY) }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ModuleShortcutCard(
                            title = strings.modDebt,
                            value = CurrencyFormatter.formatVndMillion(m.totalDebtMillion, lang),
                            icon = Icons.Default.AccountBalance,
                            accent = CoralAlert,
                            testTag = "shortcut_debt",
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenOperations(OperationsModule.DEBT) }
                        )
                        ModuleShortcutCard(
                            title = strings.navInbox,
                            value = "$pendingInbox ${if (lang == AppLanguage.VI) "chờ duyệt" else "pending"}",
                            icon = Icons.Default.Inbox,
                            accent = CyanInfo,
                            testTag = "shortcut_inbox",
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenTab(MainTab.INBOX) }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ModuleShortcutCard(
                            title = strings.navForecast,
                            value = if (lang == AppLanguage.VI) "Mô phỏng 6T" else "6M Simulator",
                            icon = Icons.AutoMirrored.Filled.TrendingUp,
                            accent = EmeraldBright,
                            testTag = "shortcut_forecast",
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenTab(MainTab.FORECAST) }
                        )
                        ModuleShortcutCard(
                            title = strings.navAiCfo,
                            value = "Gemini CFO",
                            icon = Icons.Default.AutoAwesome,
                            accent = EmeraldPrimary,
                            testTag = "shortcut_aicfo",
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenTab(MainTab.AI_CFO) }
                        )
                    }
                }
            }

            // 4. Executive Alerts
            item {
                Text(
                    text = strings.executiveAlerts,
                    style = MaterialTheme.typography.titleMedium,
                    color = IvoryText
                )
            }

            items(m.alerts, key = { it.id }) { alert ->
                val (accent, bg) = when (alert.severity) {
                    AlertSeverity.CRITICAL -> CoralAlert to CoralMutedBg
                    AlertSeverity.WARNING -> AmberWarning to AmberMutedBg
                    AlertSeverity.POSITIVE -> EmeraldBright to EmeraldMutedBg
                }
                FintechCard(
                    containerColor = SlateElevated,
                    borderColor = accent.copy(alpha = 0.45f),
                    modifier = Modifier.clickable { onOpenOperations(alert.targetModule) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (lang == AppLanguage.VI) alert.titleVi else alert.titleEn,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = IvoryText
                                )
                                Text(
                                    text = if (lang == AppLanguage.VI) alert.detailVi else alert.detailEn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            }
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = strings.viewDetails,
                            tint = SlateTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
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
private fun MiniStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onTipClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SlateCardHighest.copy(alpha = 0.72f))
            .border(1.dp, SlateBorder, RoundedCornerShape(12.dp))
            .then(if (onTipClick != null) Modifier.clickable(onClick = onTipClick) else Modifier)
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = SlateTextSecondary,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            if (onTipClick != null) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = label,
                    tint = CyanInfo.copy(alpha = 0.85f),
                    modifier = Modifier.size(13.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = TabularMetricStyle,
            color = accent,
            maxLines = 1
        )
    }
}

@Composable
private fun ModuleShortcutCard(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    SurfaceCompatCard(
        modifier = modifier
            .testTag(testTag)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = SlateTextSecondary,
                    maxLines = 1
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = IvoryText,
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun SurfaceCompatCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(SlateElevated)
            .border(1.dp, SlateBorder, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        content()
    }
}
