package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.i18n.AppLanguage
import com.example.i18n.CurrencyFormatter
import com.example.i18n.stringsFor
import com.example.model.BankTransaction
import com.example.model.InvoiceBill
import com.example.model.LoanFacility
import com.example.model.OperationsModule
import com.example.ui.components.AgingDistributionBar
import com.example.ui.components.FinancialConcept
import com.example.ui.components.FinancialConceptTipDialog
import com.example.ui.components.FintechCard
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
import com.example.ui.theme.OnEmerald
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateContainer
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.TabularHeroStyle
import com.example.ui.theme.TabularMetricStyle
import com.example.viewmodel.WorkspaceData

@Composable
fun OperationsScreen(
    data: WorkspaceData,
    selectedModule: OperationsModule,
    lang: AppLanguage,
    onSelectModule: (OperationsModule) -> Unit,
    onToggleReconciled: (BankTransaction) -> Unit,
    onSettleInvoiceOrBill: (InvoiceBill, Double) -> Unit,
    onRepayLoan: (LoanFacility, Double) -> Unit,
) {
    val strings = stringsFor(lang)
    var settleTarget by remember { mutableStateOf<InvoiceBill?>(null) }
    var repayTarget by remember { mutableStateOf<LoanFacility?>(null) }
    var activeTip by remember { mutableStateOf<FinancialConcept?>(null) }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Segmented pill bar across Cash, AR, AP, Inventory, Debt
        Row(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val pills = listOf(
                OperationsModule.CASH to strings.modCash,
                OperationsModule.AR to strings.modAr,
                OperationsModule.AP to strings.modAp,
                OperationsModule.INVENTORY to strings.modInventory,
                OperationsModule.DEBT to strings.modDebt,
            )
            pills.forEach { (module, title) ->
                val active = module == selectedModule
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (active) EmeraldPrimary else SlateContainer)
                        .border(1.dp, if (active) EmeraldPrimary else SlateBorder, RoundedCornerShape(999.dp))
                        .testTag("ops_tab_${module.name.lowercase()}")
                        .clickable { onSelectModule(module) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) OnEmerald else IvoryText
                    )
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedModule) {
                    OperationsModule.CASH -> {
                        item {
                            FintechCard(containerColor = SlateContainer) {
                                Text(strings.availableCash, style = MaterialTheme.typography.labelLarge, color = SlateTextSecondary)
                                Text(
                                    CurrencyFormatter.formatVndMillion(data.metrics.cashPositionMillion, lang),
                                    style = TabularHeroStyle,
                                    color = EmeraldBright
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "+${CurrencyFormatter.formatVndMillion(data.metrics.totalInflowMillion, lang)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EmeraldBright
                                    )
                                    Text(
                                        "-${CurrencyFormatter.formatVndMillion(data.metrics.totalOutflowMillion, lang)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CoralAlert
                                    )
                                    Text(
                                        "${strings.reconciled}: ${CurrencyFormatter.formatPercent(data.metrics.reconciliationRatePct)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CyanInfo
                                    )
                                }
                            }
                        }

                        item {
                            Text(strings.bankAccounts, style = MaterialTheme.typography.titleMedium, color = IvoryText)
                        }

                        items(data.accounts, key = { it.id }) { acc ->
                            FintechCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(acc.bankName, style = MaterialTheme.typography.titleMedium, color = IvoryText)
                                        Text("${acc.accountNumberMasked} · ${acc.accountType}", style = MaterialTheme.typography.labelMedium, color = SlateTextMuted)
                                    }
                                    Text(
                                        CurrencyFormatter.formatVndMillion(acc.balanceMillion, lang),
                                        style = TabularMetricStyle,
                                        color = EmeraldBright
                                    )
                                }
                            }
                        }

                        item {
                            Text(strings.recentTransactions, style = MaterialTheme.typography.titleMedium, color = IvoryText)
                        }

                        items(data.transactions, key = { it.id }) { tx ->
                            val isInflow = tx.direction == "INFLOW"
                            FintechCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tx.counterparty, style = MaterialTheme.typography.titleSmall, color = IvoryText)
                                        Text(tx.note ?: tx.category, style = MaterialTheme.typography.bodySmall, color = SlateTextSecondary)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "${if (isInflow) "+" else "-"}${CurrencyFormatter.formatVndMillion(tx.amountMillion, lang)}",
                                            style = TabularMetricStyle,
                                            color = if (isInflow) EmeraldBright else CoralAlert
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        StatusPill(
                                            label = if (tx.reconciled) strings.reconciled else strings.unreconciled,
                                            textColor = if (tx.reconciled) EmeraldBright else AmberWarning,
                                            backgroundColor = if (tx.reconciled) EmeraldMutedBg else AmberMutedBg,
                                            modifier = Modifier.clickable { onToggleReconciled(tx) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OperationsModule.AR, OperationsModule.AP -> {
                        val isAr = selectedModule == OperationsModule.AR
                        val total = if (isAr) data.metrics.totalArMillion else data.metrics.totalApMillion
                        val aging = if (isAr) data.metrics.arAging else data.metrics.apAging
                        val daysMetric = if (isAr) data.metrics.dsoDays else data.metrics.dpoDays
                        val docs = data.invoicesBills
                            .filter { it.ledgerType == if (isAr) "AR" else "AP" }
                            .sortedBy { it.dueDaysOffset }

                        item {
                            FintechCard(containerColor = SlateContainer) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            if (isAr) strings.accountsReceivable else strings.accountsPayable,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = SlateTextSecondary
                                        )
                                        Text(
                                            CurrencyFormatter.formatVndMillion(total, lang),
                                            style = TabularHeroStyle,
                                            color = if (isAr) CyanInfo else AmberWarning
                                        )
                                    }
                                    val arApConcept = if (isAr) FinancialConcept.DSO else FinancialConcept.DPO
                                    Row(
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .testTag("ops_tip_${arApConcept.name.lowercase()}")
                                            .clickable { activeTip = arApConcept },
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        StatusPill(
                                            label = "${if (isAr) "DSO" else "DPO"} ${CurrencyFormatter.formatDays(daysMetric.toDouble(), lang)}",
                                            textColor = IvoryText,
                                            backgroundColor = SlateElevated
                                        )
                                        Icon(
                                            imageVector = Icons.Outlined.Info,
                                            contentDescription = if (lang == AppLanguage.VI) "Giải thích ${if (isAr) "DSO" else "DPO"}" else "Explain ${if (isAr) "DSO" else "DPO"}",
                                            tint = CyanInfo,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(strings.agingBreakdown, style = MaterialTheme.typography.labelMedium, color = SlateTextSecondary)
                                Spacer(Modifier.height(6.dp))
                                AgingDistributionBar(aging = aging, lang = lang)
                            }
                        }

                        items(docs, key = { it.id }) { doc ->
                            val isOverdue = doc.dueDaysOffset < 0 && doc.outstandingMillion > 0.0
                            FintechCard(
                                borderColor = if (isOverdue) CoralAlert.copy(alpha = 0.5f) else SlateBorder
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(doc.counterparty, style = MaterialTheme.typography.titleMedium, color = IvoryText)
                                        Text(
                                            "${doc.referenceNo} · ${doc.provenance}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SlateTextMuted
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            CurrencyFormatter.formatVndMillion(doc.outstandingMillion, lang),
                                            style = TabularMetricStyle,
                                            color = if (doc.outstandingMillion <= 0.01) EmeraldBright else IvoryText
                                        )
                                        if (isOverdue) {
                                            StatusPill(
                                                label = "${strings.overdueTag} ${-doc.dueDaysOffset}d",
                                                textColor = CoralAlert,
                                                backgroundColor = CoralMutedBg
                                            )
                                        } else if (doc.status == "PAID") {
                                            StatusPill(
                                                label = "PAID",
                                                textColor = EmeraldBright,
                                                backgroundColor = EmeraldMutedBg
                                            )
                                        }
                                    }
                                }
                                if (doc.outstandingMillion > 0.01) {
                                    Spacer(Modifier.height(10.dp))
                                    OutlinedButton(
                                        onClick = { settleTarget = doc },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(44.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.6f))
                                    ) {
                                        Text(
                                            if (isAr) strings.collectPayment else strings.payBill,
                                            color = EmeraldBright,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OperationsModule.INVENTORY -> {
                        item {
                            FintechCard(containerColor = SlateContainer) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(strings.inventory, style = MaterialTheme.typography.labelLarge, color = SlateTextSecondary)
                                        Text(
                                            CurrencyFormatter.formatVndMillion(data.metrics.totalInventoryMillion, lang),
                                            style = TabularHeroStyle,
                                            color = AmberWarning
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Row(
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .testTag("ops_tip_dio")
                                                .clickable { activeTip = FinancialConcept.DIO },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            StatusPill(
                                                label = "DIO ${CurrencyFormatter.formatDays(data.metrics.dioDays.toDouble(), lang)}",
                                                textColor = AmberWarning,
                                                backgroundColor = AmberMutedBg
                                            )
                                            Icon(
                                                imageVector = Icons.Outlined.Info,
                                                contentDescription = if (lang == AppLanguage.VI) "Giải thích DIO" else "Explain DIO",
                                                tint = CyanInfo,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 40.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .testTag("ops_tip_turnover")
                                                .clickable { activeTip = FinancialConcept.INVENTORY_TURNOVER },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                "${strings.inventoryTurnover}: ${String.format("%.1fx", data.metrics.inventoryTurnover)}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = SlateTextSecondary
                                            )
                                            Icon(
                                                imageVector = Icons.Outlined.Info,
                                                contentDescription = strings.inventoryTurnover,
                                                tint = CyanInfo,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        items(data.inventory, key = { it.id }) { sku ->
                            FintechCard(
                                borderColor = if (sku.slowMoving) AmberWarning.copy(alpha = 0.5f) else SlateBorder
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sku.name, style = MaterialTheme.typography.titleMedium, color = IvoryText)
                                        Text(
                                            "${sku.skuCode} · ${sku.category} · ${sku.quantityUnits} units",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SlateTextMuted
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            CurrencyFormatter.formatVndMillion(sku.valueMillion, lang),
                                            style = TabularMetricStyle,
                                            color = IvoryText
                                        )
                                        if (sku.slowMoving) {
                                            StatusPill(
                                                label = "${strings.slowMovingTag} (${sku.daysInStock}d)",
                                                textColor = AmberWarning,
                                                backgroundColor = AmberMutedBg
                                            )
                                        } else {
                                            StatusPill(
                                                label = "${sku.daysInStock}d",
                                                textColor = EmeraldBright,
                                                backgroundColor = EmeraldMutedBg
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OperationsModule.DEBT -> {
                        item {
                            FintechCard(containerColor = SlateContainer) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(strings.bankDebt, style = MaterialTheme.typography.labelLarge, color = SlateTextSecondary)
                                        Text(
                                            CurrencyFormatter.formatVndMillion(data.metrics.totalDebtMillion, lang),
                                            style = TabularHeroStyle,
                                            color = CoralAlert
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Row(
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .testTag("ops_tip_debt")
                                                .clickable { activeTip = FinancialConcept.DEBT_LEVERAGE },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            StatusPill(
                                                label = "${strings.interestRate}: ${CurrencyFormatter.formatPercent(data.metrics.weightedInterestRatePct)}",
                                                textColor = CoralAlert,
                                                backgroundColor = CoralMutedBg
                                            )
                                            Icon(
                                                imageVector = Icons.Outlined.Info,
                                                contentDescription = if (lang == AppLanguage.VI) "Giải thích Đòn bẩy nợ" else "Explain Debt Leverage",
                                                tint = CyanInfo,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "${strings.monthlyDebtService}: ${CurrencyFormatter.formatVndMillion(data.metrics.monthlyDebtServiceMillion, lang)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SlateTextSecondary
                                        )
                                    }
                                }
                            }
                        }

                        items(data.loans, key = { it.id }) { loan ->
                            FintechCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(loan.lenderName, style = MaterialTheme.typography.titleMedium, color = IvoryText)
                                        Text(
                                            "${loan.facilityType} · ${CurrencyFormatter.formatPercent(loan.annualInterestRatePct)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SlateTextMuted
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            CurrencyFormatter.formatVndMillion(loan.outstandingMillion, lang),
                                            style = TabularMetricStyle,
                                            color = if (loan.outstandingMillion <= 0.01) EmeraldBright else CoralAlert
                                        )
                                        StatusPill(
                                            label = if (loan.status == "SETTLED") "SETTLED" else "Due ${loan.nextDueDays}d",
                                            textColor = if (loan.status == "SETTLED") EmeraldBright else CyanInfo,
                                            backgroundColor = if (loan.status == "SETTLED") EmeraldMutedBg else CyanMutedBg
                                        )
                                    }
                                }
                                if (loan.outstandingMillion > 0.01) {
                                    Spacer(Modifier.height(10.dp))
                                    OutlinedButton(
                                        onClick = { repayTarget = loan },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(44.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, CyanInfo.copy(alpha = 0.6f))
                                    ) {
                                        Text(strings.recordRepayment, color = CyanInfo, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }

    settleTarget?.let { doc ->
        val focusManager = LocalFocusManager.current
        var amountText by remember(doc.id) { mutableStateOf(doc.outstandingMillion.toInt().toString()) }
        AlertDialog(
            onDismissRequest = { settleTarget = null },
            modifier = Modifier.imePadding(),
            title = { Text("${if (doc.ledgerType == "AR") strings.collectPayment else strings.payBill} · ${doc.referenceNo}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(doc.counterparty, style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text(strings.amountMillionHint) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = amountText.toDoubleOrNull() ?: 0.0
                        if (amt > 0.0) {
                            onSettleInvoiceOrBill(doc, amt)
                            settleTarget = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmerald)
                ) {
                    Text(strings.submit)
                }
            },
            dismissButton = {
                TextButton(onClick = { settleTarget = null }) { Text(strings.cancel) }
            }
        )
    }

    repayTarget?.let { loan ->
        val focusManager = LocalFocusManager.current
        var repayText by remember(loan.id) { mutableStateOf(loan.monthlyPaymentMillion.toInt().toString()) }
        AlertDialog(
            onDismissRequest = { repayTarget = null },
            modifier = Modifier.imePadding(),
            title = { Text("${strings.recordRepayment} · ${loan.lenderName}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = repayText,
                        onValueChange = { repayText = it },
                        label = { Text(strings.amountMillionHint) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = repayText.toDoubleOrNull() ?: 0.0
                        if (amt > 0.0) {
                            onRepayLoan(loan, amt)
                            repayTarget = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmerald)
                ) {
                    Text(strings.submit)
                }
            },
            dismissButton = {
                TextButton(onClick = { repayTarget = null }) { Text(strings.cancel) }
            }
        )
    }

    activeTip?.let { concept ->
        FinancialConceptTipDialog(
            concept = concept,
            lang = lang,
            onDismiss = { activeTip = null }
        )
    }
}
