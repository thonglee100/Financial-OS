package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import com.example.data.AbcSampleDataset
import com.example.i18n.AppLanguage
import com.example.i18n.CurrencyFormatter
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
import com.example.ui.theme.SlateTextSecondary
import com.example.viewmodel.WorkspaceData

@Composable
fun SystemDataDialog(
    data: WorkspaceData?,
    isBusy: Boolean,
    lang: AppLanguage,
    onClearAllData: () -> Unit,
    onRestoreSampleData: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isVi = lang == AppLanguage.VI
    var confirmClearStep by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = SlateElevated,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Storage, contentDescription = null, tint = CyanInfo)
                Text(
                    text = if (isVi) "Hệ thống & Quản trị Dữ liệu" else "System & Workspace Data",
                    style = MaterialTheme.typography.titleLarge,
                    color = IvoryText
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Current live state summary
                if (data != null) {
                    val m = data.metrics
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
                            Text(
                                text = if (isVi) "Trạng thái hiện tại: ${m.companyName}" else "Current Workspace: ${m.companyName}",
                                style = MaterialTheme.typography.labelLarge,
                                color = IvoryText
                            )
                            Text(
                                text = if (isVi) {
                                    "Doanh thu: ${CurrencyFormatter.formatVndMillion(m.annualRevenueMillion, lang)} · BC tháng: ${data.monthlyReports.size} · Tiền: ${CurrencyFormatter.formatVndMillion(m.cashPositionMillion, lang)} · AR/AP: ${data.invoicesBills.size} · Kho: ${data.inventory.size}"
                                } else {
                                    "Rev: ${CurrencyFormatter.formatVndMillion(m.annualRevenueMillion, lang)} · P&L mos: ${data.monthlyReports.size} · Cash: ${CurrencyFormatter.formatVndMillion(m.cashPositionMillion, lang)} · AR/AP: ${data.invoicesBills.size} · Stock: ${data.inventory.size}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextSecondary
                            )
                        }
                    }
                }

                // Pre-built Sample Dataset Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = EmeraldMutedBg,
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f))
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
                            Text(
                                text = AbcSampleDataset.COMPANY_NAME,
                                style = MaterialTheme.typography.labelLarge,
                                color = IvoryText
                            )
                            StatusPill(
                                label = if (isVi) "Dữ liệu mẫu lưu sẵn" else "Pre-built Sample",
                                textColor = CyanInfo,
                                backgroundColor = CyanMutedBg
                            )
                        }
                        Text(
                            text = if (isVi) {
                                "Doanh thu 60 tỷ · Biên gộp 18% · AR 8 tỷ · Tồn kho 10 tỷ · AP 7 tỷ · Nợ 8 tỷ · Tiền 2.5 tỷ (CCC 80 ngày)."
                            } else {
                                "60B Revenue · 18% Margin · 8B AR · 10B Stock · 7B AP · 8B Debt · 2.5B Cash (80d CCC)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldBright
                        )
                        Button(
                            onClick = {
                                confirmClearStep = false
                                onRestoreSampleData()
                                onDismiss()
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("system_restore_sample_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldPrimary,
                                contentColor = OnEmerald
                            )
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = if (isVi) "Khôi phục dữ liệu mẫu" else "Restore Sample Data",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Clear Data Section with explicit 2-step confirmation
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = CoralMutedBg,
                    border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (isVi) "Làm sạch hệ thống (Clear Data)" else "Clear All Financial Data",
                            style = MaterialTheme.typography.labelLarge,
                            color = CoralAlert
                        )
                        Text(
                            text = if (isVi) {
                                "Xóa toàn bộ công nợ AR/AP, tồn kho, tài khoản tiền mặt, nợ vay và đưa chỉ số về 0 để nhập dữ liệu thực tế từ PDF/Excel."
                            } else {
                                "Wipes all AR/AP ledgers, inventory, bank balances, loans, and resets metrics to 0 for clean PDF/XLSX imports."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )

                        if (!confirmClearStep) {
                            OutlinedButton(
                                onClick = { confirmClearStep = true },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("system_clear_data_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CoralAlert)
                            ) {
                                Icon(Icons.Default.DeleteForever, contentDescription = null, tint = CoralAlert, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    text = if (isVi) "Xóa toàn bộ dữ liệu" else "Clear All Data",
                                    color = CoralAlert,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = CoralAlert, modifier = Modifier.size(18.dp))
                                Text(
                                    text = if (isVi) "Xác nhận xóa trắng toàn bộ dữ liệu?" else "Confirm clearing all workspace records?",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = IvoryText
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { confirmClearStep = false },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(if (isVi) "Hủy" else "Cancel", color = SlateTextSecondary)
                                }
                                Button(
                                    onClick = {
                                        confirmClearStep = false
                                        onClearAllData()
                                        onDismiss()
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("system_confirm_clear_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CoralAlert,
                                        contentColor = IvoryText
                                    )
                                ) {
                                    Text(if (isVi) "Xác nhận xóa" else "Confirm Wipe", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                if (isBusy) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = EmeraldBright, strokeWidth = 2.dp)
                        Text(
                            text = if (isVi) "Đang đồng bộ hệ thống..." else "Updating workspace...",
                            style = MaterialTheme.typography.bodySmall,
                            color = CyanInfo
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) {
                Text(if (isVi) "Đóng" else "Close", color = IvoryText)
            }
        }
    )
}
