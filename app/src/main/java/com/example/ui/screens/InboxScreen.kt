package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.i18n.AppLanguage
import com.example.i18n.CurrencyFormatter
import com.example.i18n.stringsFor
import com.example.model.AiActionState
import com.example.model.FinancialImportPreview
import com.example.model.ImportedMonthlyReport
import com.example.model.InboxProposal
import com.example.ui.components.FintechCard
import com.example.ui.components.ImportPreviewDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.validationColors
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
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.TabularMetricStyle
import com.example.viewmodel.WorkspaceData
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun InboxScreen(
    data: WorkspaceData,
    lang: AppLanguage,
    aiState: AiActionState,
    pendingImportPreview: FinancialImportPreview?,
    onProcessBitmap: (Bitmap, String) -> Unit,
    onProcessRawText: (String, String) -> Unit,
    onImportDocumentUri: (Uri) -> Unit,
    onCommitImportPreview: (Set<String>, Set<String>, Boolean, List<ImportedMonthlyReport>) -> Unit,
    onQueueImportPreview: (Set<String>) -> Unit,
    onDismissImportPreview: () -> Unit,
    onSubmitQuickDraft: (String, String, String, String, Double, Long, String) -> Unit,
    onApprove: (InboxProposal) -> Unit,
    onReject: (InboxProposal) -> Unit,
    onClearAiState: () -> Unit,
) {
    val context = LocalContext.current
    val strings = stringsFor(lang)
    val isVi = lang == AppLanguage.VI

    var showCsvDialog by remember { mutableStateOf(false) }
    var showDraftDialog by remember { mutableStateOf(false) }
    var permissionMessage by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            uri?.let {
                decodeScaledBitmap(context, it)?.let { bmp ->
                    onProcessBitmap(bmp, "PHOTO_SCAN")
                }
            }
        }
    )

    val documentFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            uri?.let { onImportDocumentUri(it) }
        }
    )

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
        onResult = { success ->
            val uri = pendingCameraUri
            if (success && uri != null) {
                decodeScaledBitmap(context, uri)?.let { bmp ->
                    onProcessBitmap(bmp, "CAMERA_SCAN")
                }
            }
        }
    )

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                val uri = createTempScanUri(context)
                pendingCameraUri = uri
                cameraLauncher.launch(uri)
            } else {
                permissionMessage = strings.cameraPermissionRequired
            }
        }
    )

    val pendingProposals = data.proposals.filter { it.status == "PENDING" }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text(strings.inboxTitle, style = MaterialTheme.typography.headlineSmall, color = IvoryText)
                    Text(strings.inboxSubtitle, style = MaterialTheme.typography.bodySmall, color = SlateTextSecondary)
                }
            }

            // Primary PDF / XLSX Local & Cloud Import + 4 Quick Entry Points
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            documentFilePicker.launch(
                                arrayOf(
                                    "application/pdf",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "application/vnd.ms-excel",
                                    "text/csv",
                                    "text/comma-separated-values",
                                    "text/plain"
                                )
                            )
                        },
                        enabled = aiState !is AiActionState.Processing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("inbox_import_pdf_xlsx"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldPrimary,
                            contentColor = OnEmerald
                        )
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = if (isVi) "AI Nhập PDF / Excel (Thiết bị & Cloud)" else "AI Import PDF / XLSX (Local & Cloud)",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IngestionButton(
                            label = strings.scanReceiptPhoto,
                            icon = Icons.Default.PhotoLibrary,
                            testTag = "inbox_pick_photo",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                        IngestionButton(
                            label = strings.captureCamera,
                            icon = Icons.Default.CameraAlt,
                            testTag = "inbox_camera_scan",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val hasCam = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasCam) {
                                    val uri = createTempScanUri(context)
                                    pendingCameraUri = uri
                                    cameraLauncher.launch(uri)
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IngestionButton(
                            label = strings.importCsvText,
                            icon = Icons.Default.Description,
                            testTag = "inbox_import_csv",
                            modifier = Modifier.weight(1f),
                            onClick = { showCsvDialog = true }
                        )
                        IngestionButton(
                            label = strings.quickDraft,
                            icon = Icons.Default.EditNote,
                            testTag = "inbox_quick_draft",
                            modifier = Modifier.weight(1f),
                            onClick = { showDraftDialog = true }
                        )
                    }
                }
            }

            if (permissionMessage != null) {
                item {
                    FintechCard(containerColor = CoralMutedBg, borderColor = CoralAlert.copy(alpha = 0.5f)) {
                        Text(permissionMessage.orEmpty(), style = MaterialTheme.typography.bodySmall, color = IvoryText)
                    }
                }
            }

            when (aiState) {
                is AiActionState.Processing -> {
                    item {
                        FintechCard(containerColor = CyanMutedBg, borderColor = CyanInfo.copy(alpha = 0.5f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = CyanInfo, strokeWidth = 2.dp)
                                Text(
                                    if (lang == AppLanguage.VI) {
                                        "AI Document & Validation Agent đang trích xuất chứng từ..."
                                    } else {
                                        "AI Document & Validation Agent extracting canonical record..."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = IvoryText
                                )
                            }
                        }
                    }
                }
                is AiActionState.Success -> {
                    item {
                        FintechCard(containerColor = EmeraldMutedBg, borderColor = EmeraldPrimary.copy(alpha = 0.5f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(aiState.message, style = MaterialTheme.typography.bodySmall, color = EmeraldBright, modifier = Modifier.weight(1f))
                                TextButton(onClick = onClearAiState) { Text("OK", color = IvoryText) }
                            }
                        }
                    }
                }
                is AiActionState.Error -> {
                    item {
                        FintechCard(containerColor = CoralMutedBg, borderColor = CoralAlert.copy(alpha = 0.5f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(aiState.message, style = MaterialTheme.typography.bodySmall, color = IvoryText, modifier = Modifier.weight(1f))
                                TextButton(onClick = onClearAiState) { Text("OK", color = IvoryText) }
                            }
                        }
                    }
                }
                AiActionState.Idle -> Unit
            }

            // Pending Human Approval Queue
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.pendingApprovals, style = MaterialTheme.typography.titleMedium, color = IvoryText)
                    StatusPill(
                        label = "${pendingProposals.size}",
                        textColor = CyanInfo,
                        backgroundColor = CyanMutedBg
                    )
                }
            }

            if (pendingProposals.isEmpty()) {
                item {
                    FintechCard {
                        Text(strings.emptyInbox, style = MaterialTheme.typography.bodyMedium, color = SlateTextSecondary)
                    }
                }
            } else {
                items(pendingProposals, key = { it.id }) { proposal ->
                    val (valFg, valBg) = validationColors(proposal.validationStatus)
                    val valLabel = when (proposal.validationStatus) {
                        "VALID" -> strings.statusValid
                        "WARNING" -> strings.statusWarning
                        else -> strings.statusFlagged
                    }

                    FintechCard(borderColor = valFg.copy(alpha = 0.45f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusPill(label = proposal.targetModule, textColor = CyanInfo, backgroundColor = CyanMutedBg)
                                StatusPill(label = valLabel, textColor = valFg, backgroundColor = valBg)
                            }
                            Text(
                                text = "${strings.aiConfidence}: ${(proposal.aiConfidence * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = SlateTextSecondary
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(proposal.counterparty, style = MaterialTheme.typography.titleMedium, color = IvoryText)
                                Text(
                                    "${proposal.referenceNo} · ${proposal.sourceType}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SlateTextMuted
                                )
                            }
                            Text(
                                text = CurrencyFormatter.formatVndMillion(proposal.amountMillion, lang),
                                style = TabularMetricStyle,
                                color = EmeraldBright
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(proposal.summary, style = MaterialTheme.typography.bodySmall, color = IvoryText)
                        if (proposal.validationNotes.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(proposal.validationNotes, style = MaterialTheme.typography.labelMedium, color = valFg)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onReject(proposal) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("reject_proposal_${proposal.id}"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.6f))
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = CoralAlert, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(strings.rejectProposal, color = CoralAlert)
                            }
                            Button(
                                onClick = { onApprove(proposal) },
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(48.dp)
                                    .testTag("approve_proposal_${proposal.id}"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPrimary,
                                    contentColor = OnEmerald
                                )
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(strings.approveAndCommit, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Committed Events & Audit Trail
            item {
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.History, contentDescription = null, tint = SlateTextSecondary, modifier = Modifier.size(18.dp))
                    Text(strings.auditTrail, style = MaterialTheme.typography.titleMedium, color = IvoryText)
                }
            }

            items(data.auditLogs.take(10), key = { it.id }) { log ->
                FintechCard(containerColor = SlateContainer.copy(alpha = 0.6f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(label = log.action, textColor = EmeraldBright, backgroundColor = EmeraldMutedBg)
                        Text(log.entityType, style = MaterialTheme.typography.labelMedium, color = SlateTextMuted)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(log.summary, style = MaterialTheme.typography.bodySmall, color = IvoryText)
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    if (showCsvDialog) {
        var rawInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCsvDialog = false },
            modifier = Modifier.imePadding(),
            title = { Text(strings.importCsvText) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            showCsvDialog = false
                            documentFilePicker.launch(
                                arrayOf(
                                    "application/pdf",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "text/csv",
                                    "text/plain",
                                    "text/comma-separated-values"
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (lang == AppLanguage.VI) "Chọn tệp PDF / XLSX / CSV (Local & Cloud)" else "Pick PDF / XLSX / CSV (Local & Cloud)")
                    }
                    OutlinedTextField(
                        value = rawInput,
                        onValueChange = { rawInput = it },
                        label = { Text(strings.pasteCsvHint) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (rawInput.isNotBlank()) {
                            onProcessRawText(rawInput, "CSV_IMPORT")
                            showCsvDialog = false
                        }
                    }
                ) {
                    Text(strings.submit)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCsvDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showDraftDialog) {
        val focusManager = LocalFocusManager.current
        var selectedModule by remember { mutableStateOf("AR") }
        var counterparty by remember { mutableStateOf("") }
        var refNo by remember { mutableStateOf("") }
        var amountStr by remember { mutableStateOf("") }
        var summary by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showDraftDialog = false },
            modifier = Modifier.imePadding(),
            title = { Text(strings.quickDraft) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("AR", "AP", "CASH", "INVENTORY").forEach { mod ->
                            FilterChip(
                                selected = selectedModule == mod,
                                onClick = { selectedModule = mod },
                                label = { Text(mod) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = counterparty,
                        onValueChange = { counterparty = it },
                        label = { Text(strings.counterparty) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = refNo,
                        onValueChange = { refNo = it },
                        label = { Text(strings.referenceNo) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        label = { Text(strings.amountMillionHint) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = summary,
                        onValueChange = { summary = it },
                        label = { Text(strings.summaryHint) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = amountStr.toDoubleOrNull() ?: 0.0
                        if (counterparty.isNotBlank() && amt > 0.0) {
                            val dir = if (selectedModule == "AR" || selectedModule == "CASH") "INFLOW" else "OUTFLOW"
                            onSubmitQuickDraft(
                                selectedModule,
                                dir,
                                counterparty.trim(),
                                refNo.trim().ifBlank { "DRAFT-${System.currentTimeMillis() % 1000}" },
                                amt,
                                30L,
                                summary.trim().ifBlank { "$selectedModule entry" }
                            )
                            showDraftDialog = false
                        }
                    }
                ) {
                    Text(strings.submit)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDraftDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (pendingImportPreview != null) {
        ImportPreviewDialog(
            preview = pendingImportPreview,
            lang = lang,
            onDismiss = onDismissImportPreview,
            onCommitDirect = onCommitImportPreview,
            onQueueToInbox = onQueueImportPreview,
        )
    }
}

@Composable
private fun IngestionButton(
    label: String,
    icon: ImageVector,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .height(50.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SlateBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = SlateContainer,
            contentColor = IvoryText
        )
    ) {
        Icon(icon, contentDescription = label, tint = CyanInfo, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

private fun createTempScanUri(context: Context): Uri {
    val scanDir = File(context.cacheDir, "scans").apply { mkdirs() }
    val file = File(scanDir, "receipt_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int = 1280): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val largest = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sampleSize = 1
        while (largest / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    } catch (_: Exception) {
        null
    }
}

private fun readSmallTextFromUri(context: Context, uri: Uri): String {
    return try {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
            reader.readText().take(4000)
        }.orEmpty()
    } catch (_: Exception) {
        ""
    }
}
