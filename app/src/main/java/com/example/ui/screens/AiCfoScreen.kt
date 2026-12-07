package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.i18n.AppLanguage
import com.example.i18n.CurrencyFormatter
import com.example.i18n.stringsFor
import com.example.model.AiChatMessage
import com.example.model.FinancialMetrics
import com.example.model.GeminiModelTier
import com.example.ui.components.FintechCard
import com.example.ui.components.ValidatedCfoRecommendationCard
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
import com.example.viewmodel.QuotaRecoveryPrompt

@Composable
fun AiCfoScreen(
    metrics: FinancialMetrics,
    messages: List<AiChatMessage>,
    isThinking: Boolean,
    errorMessage: String?,
    activeModel: GeminiModelTier = GeminiModelTier.GEMINI_4_HYDROGEN,
    quotaRecoveryPrompt: QuotaRecoveryPrompt? = null,
    lang: AppLanguage,
    onResetDefaultModel: () -> Unit = {},
    onRetryWithLowerModel: (GeminiModelTier) -> Unit = {},
    onDismissQuotaRecovery: () -> Unit = {},
    onClearHistory: () -> Unit = {},
    onSendMessage: (String) -> Unit,
) {
    val strings = stringsFor(lang)
    val isVi = lang == AppLanguage.VI
    var inputText by remember { mutableStateOf("") }
    var isInputFocused by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val submitMessage = {
        val q = inputText.trim()
        if (q.isNotEmpty() && !isThinking) {
            inputText = ""
            onSendMessage(q)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val isCompactHeight = maxHeight < 420.dp

        LaunchedEffect(
            messages.size,
            messages.lastOrNull()?.isStreaming,
            messages.lastOrNull()?.statusLabel,
            quotaRecoveryPrompt,
            isCompactHeight,
            isInputFocused
        ) {
            if (messages.isNotEmpty()) {
                listState.animateScrollToItem(messages.lastIndex)
            }
        }

        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = if (isCompactHeight) 8.dp else 12.dp)
        ) {
            // AI CFO Header Card (Gemini default, no external agent switcher)
            FintechCard(containerColor = SlateContainer) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_ai_cfo_badge_1796266655273),
                        contentDescription = "AI CFO emblem",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(if (isCompactHeight) 34.dp else 48.dp)
                            .clip(CircleShape)
                            .border(1.dp, EmeraldPrimary.copy(alpha = 0.5f), CircleShape)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.aiCfoTitle, style = MaterialTheme.typography.titleMedium, color = IvoryText)
                        if (!isCompactHeight) {
                            Text(strings.aiCfoSubtitle, style = MaterialTheme.typography.bodySmall, color = EmeraldBright)
                        }
                        Text(
                            "${metrics.companyName} · ${CurrencyFormatter.formatVndMillion(metrics.cashPositionMillion, lang)} Cash · CCC ${metrics.cccDays}d",
                            style = MaterialTheme.typography.labelMedium,
                            color = SlateTextSecondary,
                            maxLines = 1
                        )
                    }

                    // Show compact reset pill only when currently running on a lower fallback Gemini model
                    if (activeModel != GeminiModelTier.GEMINI_4_HYDROGEN) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = CyanMutedBg,
                            border = BorderStroke(1.dp, CyanInfo.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("ai_cfo_reset_default_model")
                                .clickable(enabled = !isThinking) { onResetDefaultModel() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = if (isVi) "Quay về Gemini mặc định" else "Reset to default Gemini model",
                                    tint = CyanInfo,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = activeModel.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = IvoryText
                                )
                            }
                        }
                    }

                    if (messages.isNotEmpty()) {
                        IconButton(
                            onClick = { showClearHistoryDialog = true },
                            enabled = !isThinking,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("ai_cfo_clear_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = if (isVi) "Xóa lịch sử trò chuyện AI CFO" else "Clear AI CFO chat history",
                                tint = SlateTextSecondary
                            )
                        }
                    }
                }
            }

            if (!isCompactHeight) {
                Spacer(Modifier.height(10.dp))

                // Quick Executive Prompts
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(strings.quickPrompt1, strings.quickPrompt2, strings.quickPrompt3, strings.quickPrompt4).forEachIndexed { idx, prompt ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = SlateElevated,
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .testTag("ai_cfo_prompt_$idx")
                                .clickable(enabled = !isThinking) { onSendMessage(prompt) }
                        ) {
                            Text(
                                text = prompt,
                                style = MaterialTheme.typography.labelMedium,
                                color = CyanInfo,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(if (isCompactHeight) 6.dp else 10.dp))

            if (errorMessage != null) {
                FintechCard(containerColor = CoralMutedBg, borderColor = CoralAlert.copy(alpha = 0.5f)) {
                    Text(errorMessage, style = MaterialTheme.typography.bodySmall, color = IvoryText)
                }
                Spacer(Modifier.height(8.dp))
            }

            // Chat Message List
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        FintechCard(containerColor = SlateElevated) {
                            Text(
                                text = if (isVi) {
                                    "Xin chào! Tôi là AI CFO của ${metrics.companyName} (mặc định dùng Gemini). Mọi khuyến nghị đều đi qua quy trình Financial Engine → Tra cứu thông tư/thị trường → AI CFO → Bộ kiểm định 6 quy tắc (Doanh thu ${CurrencyFormatter.formatVndMillion(metrics.annualRevenueMillion, lang)}, Tiền mặt ${CurrencyFormatter.formatVndMillion(metrics.cashPositionMillion, lang)}, Chu kỳ CCC ${metrics.cccDays} ngày)."
                                } else {
                                    "Hello! I am ${metrics.companyName}'s AI CFO (powered by Gemini). Every recommendation flows through Financial Engine → Search Grounding → AI CFO → 6-Rule Validation Engine (Revenue ${CurrencyFormatter.formatVndMillion(metrics.annualRevenueMillion, lang)}, Cash ${CurrencyFormatter.formatVndMillion(metrics.cashPositionMillion, lang)}, CCC ${metrics.cccDays} days)."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = IvoryText
                            )
                        }
                    }
                } else {
                    items(messages, key = { it.id }) { msg ->
                        when {
                            msg.isUser -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Surface(
                                        modifier = Modifier.widthIn(max = 560.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        color = EmeraldMutedBg,
                                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f))
                                    ) {
                                        Text(
                                            text = msg.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = IvoryText,
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                }
                            }

                            msg.isStreaming -> {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = SlateElevated,
                                    border = BorderStroke(1.dp, SlateBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = EmeraldBright,
                                            strokeWidth = 2.dp
                                        )
                                        Text(
                                            text = msg.statusLabel ?: if (isVi) {
                                                "AI CFO & Validation Engine đang xử lý..."
                                            } else {
                                                "AI CFO & Validation Engine processing..."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CyanInfo
                                        )
                                    }
                                }
                            }

                            msg.validatedRecommendation != null -> {
                                ValidatedCfoRecommendationCard(
                                    validated = msg.validatedRecommendation,
                                    lang = lang,
                                )
                            }

                            else -> {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = SlateElevated,
                                    border = BorderStroke(1.dp, SlateBorder)
                                ) {
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = IvoryText,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quota Limit Lower-Model Picker Card (shown automatically on QuotaExceeded / 429)
            if (quotaRecoveryPrompt != null) {
                Spacer(Modifier.height(6.dp))
                QuotaLimitModelSwitcherCard(
                    prompt = quotaRecoveryPrompt,
                    lang = lang,
                    isBusy = isThinking,
                    onSelectModel = onRetryWithLowerModel,
                    onDismiss = onDismissQuotaRecovery,
                )
            }

            Spacer(Modifier.height(8.dp))

            // Composer Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text(strings.askAiCfoHint, color = SlateTextMuted) },
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { isInputFocused = it.isFocused }
                        .testTag("ai_cfo_input"),
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submitMessage() }),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldPrimary,
                        unfocusedBorderColor = SlateBorder,
                        focusedContainerColor = SlateContainer,
                        unfocusedContainerColor = SlateContainer,
                        focusedTextColor = IvoryText,
                        unfocusedTextColor = IvoryText,
                    )
                )
                IconButton(
                    onClick = { submitMessage() },
                    enabled = inputText.isNotBlank() && !isThinking,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (inputText.isNotBlank() && !isThinking) EmeraldPrimary else SlateContainer)
                        .testTag("ai_cfo_send_button")
                ) {
                    if (isThinking) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = EmeraldBright, strokeWidth = 2.dp)
                    } else {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = strings.send,
                            tint = if (inputText.isNotBlank()) OnEmerald else SlateTextMuted
                        )
                    }
                }
            }
        }
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            containerColor = SlateContainer,
            titleContentColor = IvoryText,
            textContentColor = SlateTextSecondary,
            title = {
                Text(
                    text = if (isVi) "Xóa lịch sử AI CFO?" else "Clear AI CFO history?",
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Text(
                    text = if (isVi) {
                        "Toàn bộ các câu hỏi và khuyến nghị đã lưu với AI CFO sẽ bị xóa khỏi tài khoản của bạn."
                    } else {
                        "All saved questions and recommendations with AI CFO will be permanently deleted from your account."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearHistoryDialog = false
                        onClearHistory()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralAlert, contentColor = IvoryText),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(if (isVi) "Xóa lịch sử" else "Clear")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearHistoryDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(if (isVi) "Hủy" else "Cancel", color = SlateTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun QuotaLimitModelSwitcherCard(
    prompt: QuotaRecoveryPrompt,
    lang: AppLanguage,
    isBusy: Boolean,
    onSelectModel: (GeminiModelTier) -> Unit,
    onDismiss: () -> Unit,
) {
    val isVi = lang == AppLanguage.VI
    val lowerModels = prompt.failedModel.lowerAlternatives()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cfo_quota_switcher_card"),
        shape = RoundedCornerShape(16.dp),
        color = AmberMutedBg,
        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f))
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
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = AmberWarning,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isVi) {
                            "Hết Quota (${prompt.failedModel.displayName}) — Chọn model thấp hơn"
                        } else {
                            "Quota Limit (${prompt.failedModel.displayName}) — Choose Lower Model"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = AmberWarning
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                ) {
                    Text(
                        text = if (isVi) "Đóng" else "Dismiss",
                        style = MaterialTheme.typography.labelMedium,
                        color = SlateTextSecondary
                    )
                }
            }

            Text(
                text = prompt.detailMessage,
                style = MaterialTheme.typography.bodySmall,
                color = IvoryText
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                lowerModels.forEach { tier ->
                    Button(
                        onClick = { onSelectModel(tier) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("quota_switch_${tier.name.lowercase()}"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldPrimary,
                            contentColor = OnEmerald
                        )
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = tier.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isVi) tier.descVi else tier.descEn,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = { onSelectModel(prompt.failedModel) },
                    enabled = !isBusy,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("quota_retry_${prompt.failedModel.name.lowercase()}"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SlateBorder)
                ) {
                    Text(
                        text = if (isVi) "Thử lại ${prompt.failedModel.displayName}" else "Retry ${prompt.failedModel.displayName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = IvoryText
                    )
                }
            }
        }
    }
}
