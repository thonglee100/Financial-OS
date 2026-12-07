package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.i18n.AppLanguage
import com.example.i18n.CurrencyFormatter
import com.example.model.FinancialImportPreview
import com.example.model.ImportedMonthlyReport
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
import com.example.ui.theme.TabularCompactStyle

@Composable
fun ImportPreviewDialog(
    preview: FinancialImportPreview,
    lang: AppLanguage,
    onDismiss: () -> Unit,
    onCommitDirect: (Set<String>, Set<String>, Boolean, List<ImportedMonthlyReport>) -> Unit,
    onQueueToInbox: (Set<String>) -> Unit,
) {
    val isVi = lang == AppLanguage.VI
    var selectedIds by remember(preview) {
        mutableStateOf(preview.entries.map { it.id }.toSet())
    }
    var editableReports by remember(preview) {
        mutableStateOf(preview.monthlyReports)
    }
    var selectedReportIds by remember(preview) {
        mutableStateOf(preview.monthlyReports.map { it.id }.toSet())
    }
    var applyReportUpdate by remember(preview) {
        mutableStateOf(preview.reportUpdate != null)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateElevated,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isVi) "Xem trước dữ liệu AI trích xuất" else "AI Import Review",
                        style = MaterialTheme.typography.titleLarge,
                        color = IvoryText,
                        modifier = Modifier.weight(1f)
                    )
                    StatusPill(
                        label = preview.sourceType,
                        textColor = CyanInfo,
                        backgroundColor = CyanMutedBg
                    )
                }
                Text(
                    text = preview.fileName,
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldBright
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (preview.summaryNotes.isNotBlank()) {
                    Text(
                        text = preview.summaryNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                }

                if (editableReports.isNotEmpty()) {
                    Text(
                        text = if (isVi) {
                            "Báo cáo KQKD theo Tháng & Lũy kế Năm (${selectedReportIds.size}/${editableReports.size})"
                        } else {
                            "Monthly & YTD P&L Reports (${selectedReportIds.size}/${editableReports.size})"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = IvoryText
                    )

                    editableReports.forEachIndexed { idx, rep ->
                        val isRepSelected = rep.id in selectedReportIds
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedReportIds = if (isRepSelected) {
                                        selectedReportIds - rep.id
                                    } else {
                                        selectedReportIds + rep.id
                                    }
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = EmeraldMutedBg.copy(alpha = if (isRepSelected) 0.9f else 0.45f),
                            border = BorderStroke(
                                1.dp,
                                if (isRepSelected) EmeraldPrimary.copy(alpha = 0.65f) else SlateBorder
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Checkbox(
                                        checked = isRepSelected,
                                        onCheckedChange = { checked ->
                                            selectedReportIds = if (checked) {
                                                selectedReportIds + rep.id
                                            } else {
                                                selectedReportIds - rep.id
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = EmeraldPrimary)
                                    )
                                    Text(
                                        text = if (isVi) {
                                            "Tháng ${rep.reportMonth.toString().padStart(2, '0')}/${rep.reportYear}"
                                        } else {
                                            "Month ${rep.reportMonth.toString().padStart(2, '0')}/${rep.reportYear}"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = IvoryText,
                                        modifier = Modifier.weight(1f)
                                    )
                                    // Month stepper
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                val prevMonth = if (rep.reportMonth <= 1) 12 else rep.reportMonth - 1
                                                val prevYear = if (rep.reportMonth <= 1) rep.reportYear - 1 else rep.reportYear
                                                editableReports = editableReports.toMutableList().also {
                                                    it[idx] = rep.copy(reportMonth = prevMonth, reportYear = prevYear)
                                                }
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Default.Remove, contentDescription = "Previous month", tint = CyanInfo, modifier = Modifier.size(16.dp))
                                        }
                                        Text(
                                            text = "T${rep.reportMonth}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = CyanInfo
                                        )
                                        IconButton(
                                            onClick = {
                                                val nextMonth = if (rep.reportMonth >= 12) 1 else rep.reportMonth + 1
                                                val nextYear = if (rep.reportMonth >= 12) rep.reportYear + 1 else rep.reportYear
                                                editableReports = editableReports.toMutableList().also {
                                                    it[idx] = rep.copy(reportMonth = nextMonth, reportYear = nextYear)
                                                }
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = "Next month", tint = CyanInfo, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }

                                if (rep.monthlyRevenueMillion > 0.0 || rep.monthlyEbitdaMillion != 0.0) {
                                    Text(
                                        text = (if (isVi) "• Trong tháng: DT " else "• Monthly: Rev ") +
                                            CurrencyFormatter.formatVndMillion(rep.monthlyRevenueMillion, lang) +
                                            " · EBITDA " + CurrencyFormatter.formatVndMillion(rep.monthlyEbitdaMillion, lang) +
                                            " · " + CurrencyFormatter.formatPercent(rep.monthlyGrossMarginPct),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = IvoryText
                                    )
                                }

                                Text(
                                    text = if (rep.hasExplicitYtd && rep.ytdRevenueMillion > 0.0) {
                                        (if (isVi) "• Lũy kế năm (từ BC): DT " else "• YTD (from report): Rev ") +
                                            CurrencyFormatter.formatVndMillion(rep.ytdRevenueMillion, lang) +
                                            " · EBITDA " + CurrencyFormatter.formatVndMillion(rep.ytdEbitdaMillion, lang)
                                    } else {
                                        if (isVi) {
                                            "• Lũy kế năm: Tự động cộng dồn từ T01→T${rep.reportMonth.toString().padStart(2, '0')}/${rep.reportYear} khi lưu"
                                        } else {
                                            "• YTD Cumulative: Auto-summed M01→M${rep.reportMonth.toString().padStart(2, '0')}/${rep.reportYear} on commit"
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmeraldBright
                                )
                            }
                        }
                    }
                } else {
                    preview.reportUpdate?.let { report ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { applyReportUpdate = !applyReportUpdate },
                            shape = RoundedCornerShape(12.dp),
                            color = EmeraldMutedBg,
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = applyReportUpdate,
                                    onCheckedChange = { applyReportUpdate = it },
                                    colors = CheckboxDefaults.colors(checkedColor = EmeraldPrimary)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isVi) "Cập nhật Báo cáo KQKD (P&L)" else "Update P&L Financial Report",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = IvoryText
                                    )
                                    val parts = buildList {
                                        if (report.companyName.isNotBlank()) add(report.companyName)
                                        report.annualRevenueMillion?.let {
                                            add((if (isVi) "DT " else "Rev ") + CurrencyFormatter.formatVndMillion(it, lang))
                                        }
                                        report.grossMarginPct?.let {
                                            add((if (isVi) "Biên gộp " else "Margin ") + CurrencyFormatter.formatPercent(it))
                                        }
                                        report.ebitdaMillion?.let {
                                            add("EBITDA " + CurrencyFormatter.formatVndMillion(it, lang))
                                        }
                                    }
                                    Text(
                                        text = parts.joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EmeraldBright
                                    )
                                }
                            }
                        }
                    }
                }

                if (preview.entries.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isVi) "Khoản mục (${selectedIds.size}/${preview.entries.size})" else "Line Items (${selectedIds.size}/${preview.entries.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = IvoryText
                        )
                        TextButton(
                            onClick = {
                                selectedIds = if (selectedIds.size == preview.entries.size) {
                                    emptySet()
                                } else {
                                    preview.entries.map { it.id }.toSet()
                                }
                            }
                        ) {
                            Text(
                                text = if (selectedIds.size == preview.entries.size) {
                                    if (isVi) "Bỏ chọn hết" else "Deselect all"
                                } else {
                                    if (isVi) "Chọn tất cả" else "Select all"
                                },
                                color = CyanInfo
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(preview.entries, key = { it.id }) { entry ->
                            val isSelected = entry.id in selectedIds
                            val (valFg, valBg) = validationColors(entry.validationStatus)
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedIds = if (isSelected) selectedIds - entry.id else selectedIds + entry.id
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = SlateContainer,
                                border = BorderStroke(1.dp, if (isSelected) EmeraldPrimary.copy(alpha = 0.5f) else SlateBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            selectedIds = if (checked) selectedIds + entry.id else selectedIds - entry.id
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = EmeraldPrimary)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            StatusPill(label = entry.targetModule, textColor = CyanInfo, backgroundColor = CyanMutedBg)
                                            StatusPill(label = entry.validationStatus, textColor = valFg, backgroundColor = valBg)
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(entry.counterparty, style = MaterialTheme.typography.labelLarge, color = IvoryText)
                                        Text(
                                            text = "${entry.referenceNo} · ${entry.summary}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SlateTextMuted,
                                            maxLines = 2
                                        )
                                    }
                                    Text(
                                        text = CurrencyFormatter.formatVndMillion(entry.amountMillion, lang),
                                        style = TabularCompactStyle,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldBright
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val canCommit = selectedIds.isNotEmpty() ||
                selectedReportIds.isNotEmpty() ||
                (applyReportUpdate && preview.reportUpdate != null)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (preview.entries.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { onQueueToInbox(selectedIds) },
                            enabled = selectedIds.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("import_queue_inbox_btn"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CyanInfo.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = if (isVi) "Vào Hộp thư" else "Queue Inbox",
                                color = CyanInfo,
                                maxLines = 1
                            )
                        }
                    }
                    Button(
                        onClick = {
                            onCommitDirect(
                                selectedIds,
                                selectedReportIds,
                                applyReportUpdate,
                                editableReports
                            )
                        },
                        enabled = canCommit,
                        modifier = Modifier
                            .weight(1.2f)
                            .height(48.dp)
                            .testTag("import_commit_direct_btn"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldPrimary,
                            contentColor = OnEmerald
                        )
                    ) {
                        Text(
                            text = if (isVi) "Nhập vào OS" else "Import Now",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(if (isVi) "Hủy" else "Cancel", color = SlateTextSecondary)
                }
            }
        }
    )
}
