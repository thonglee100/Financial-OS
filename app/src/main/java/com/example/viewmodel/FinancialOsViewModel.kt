package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiFinancialAgent
import com.example.data.FinancialRepository
import com.example.data.XlsxSpreadsheetReader
import com.example.engine.FinancialEngine
import com.example.i18n.AppLanguage
import com.example.i18n.LanguagePreferenceStore
import com.example.model.AiActionState
import com.example.model.AiChatMessage
import com.example.model.AuditLog
import com.example.model.BankAccount
import com.example.model.BankTransaction
import com.example.model.CompanyProfile
import com.example.model.FinancialEvent
import com.example.model.FinancialImportPreview
import com.example.model.FinancialMetrics
import com.example.model.GeminiModelTier
import com.example.model.ImportedMonthlyReport
import com.example.model.InboxProposal
import com.example.model.InventoryItem
import com.example.model.InvoiceBill
import com.example.model.LoanFacility
import com.example.model.MainTab
import com.example.model.MonthlyFinancialReport
import com.example.model.OperationsModule
import com.example.model.ScenarioParams
import com.example.model.ScenarioResult
import com.example.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

data class WorkspaceData(
    val profile: CompanyProfile?,
    val accounts: List<BankAccount>,
    val transactions: List<BankTransaction>,
    val invoicesBills: List<InvoiceBill>,
    val inventory: List<InventoryItem>,
    val loans: List<LoanFacility>,
    val proposals: List<InboxProposal>,
    val events: List<FinancialEvent>,
    val auditLogs: List<AuditLog>,
    val monthlyReports: List<MonthlyFinancialReport> = emptyList(),
    val metrics: FinancialMetrics,
)

data class QuotaRecoveryPrompt(
    val failedQuestion: String,
    val failedModel: GeminiModelTier,
    val detailMessage: String,
)

class FinancialOsViewModel(
    private val repository: FinancialRepository,
    private val aiAgent: AiFinancialAgent,
    private val languageStore: LanguagePreferenceStore,
    private val currentUserId: String,
) : ViewModel() {

    private companion object {
        const val TAG = "FinancialOsVM"
        const val STOP_TIMEOUT_MS = 5000L
    }

    val language: StateFlow<AppLanguage> = languageStore.languageFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AppLanguage.VI)

    private val _selectedTab = MutableStateFlow(MainTab.OVERVIEW)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _selectedOpsModule = MutableStateFlow(OperationsModule.CASH)
    val selectedOpsModule: StateFlow<OperationsModule> = _selectedOpsModule.asStateFlow()

    private val _scenarioParams = MutableStateFlow(ScenarioParams())
    val scenarioParams: StateFlow<ScenarioParams> = _scenarioParams.asStateFlow()

    private val _isSeeding = MutableStateFlow(false)
    val isSeeding: StateFlow<Boolean> = _isSeeding.asStateFlow()

    private val _inboxAiState = MutableStateFlow<AiActionState>(AiActionState.Idle)
    val inboxAiState: StateFlow<AiActionState> = _inboxAiState.asStateFlow()

    private val _mutationBanner = MutableStateFlow<String?>(null)
    val mutationBanner: StateFlow<String?> = _mutationBanner.asStateFlow()

    private val _pendingChatMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())

    private val persistedChatFlow: Flow<List<AiChatMessage>> =
        repository.observeAiCfoMessages(currentUserId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing AI CFO chat history", firestoreError ?: error)
                emit(emptyList())
            }

    val chatMessages: StateFlow<List<AiChatMessage>> = combine(
        persistedChatFlow,
        _pendingChatMessages
    ) { persisted, pending ->
        val persistedIds = persisted.mapTo(HashSet()) { it.id }
        val remainingPending = pending.filterNot { it.id in persistedIds }
        persisted + remainingPending
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = emptyList(),
    )

    private val _isCfoThinking = MutableStateFlow(false)
    val isCfoThinking: StateFlow<Boolean> = _isCfoThinking.asStateFlow()

    private val _cfoError = MutableStateFlow<String?>(null)
    val cfoError: StateFlow<String?> = _cfoError.asStateFlow()

    private val _activeGeminiModel = MutableStateFlow(GeminiModelTier.GEMINI_4_HYDROGEN)
    val activeGeminiModel: StateFlow<GeminiModelTier> = _activeGeminiModel.asStateFlow()

    private val _quotaRecoveryPrompt = MutableStateFlow<QuotaRecoveryPrompt?>(null)
    val quotaRecoveryPrompt: StateFlow<QuotaRecoveryPrompt?> = _quotaRecoveryPrompt.asStateFlow()

    private val _pendingImportPreview = MutableStateFlow<FinancialImportPreview?>(null)
    val pendingImportPreview: StateFlow<FinancialImportPreview?> = _pendingImportPreview.asStateFlow()

    private val _isSystemBusy = MutableStateFlow(false)
    val isSystemBusy: StateFlow<Boolean> = _isSystemBusy.asStateFlow()

    private val coreLedgerFlow: Flow<WorkspaceData> = combine(
        repository.observeCompanyProfile(currentUserId),
        repository.observeBankAccounts(currentUserId),
        repository.observeBankTransactions(currentUserId),
        repository.observeInvoicesBills(currentUserId),
        repository.observeInventoryItems(currentUserId),
    ) { profile, accounts, transactions, invoicesBills, inventory ->
        WorkspacePartialA(profile, accounts, transactions, invoicesBills, inventory)
    }.combine(
        combine(
            repository.observeLoans(currentUserId),
            repository.observeInboxProposals(currentUserId),
            repository.observeFinancialEvents(currentUserId),
            repository.observeAuditLogs(currentUserId),
            repository.observeMonthlyReports(currentUserId),
        ) { loans, proposals, events, logs, monthlyReports ->
            WorkspacePartialB(loans, proposals, events, logs, monthlyReports)
        }
    ) { a, b ->
        val metrics = FinancialEngine.computeMetrics(
            profile = a.profile,
            accounts = a.accounts,
            transactions = a.transactions,
            invoicesBills = a.invoicesBills,
            inventoryItems = a.inventory,
            loans = b.loans,
        )
        WorkspaceData(
            profile = a.profile,
            accounts = a.accounts,
            transactions = a.transactions.sortedByDescending { it.txDateMillis },
            invoicesBills = a.invoicesBills,
            inventory = a.inventory.sortedByDescending { it.valueMillion },
            loans = b.loans,
            proposals = b.proposals.sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
            events = b.events.sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
            auditLogs = b.auditLogs.sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
            monthlyReports = b.monthlyReports.sortedWith(
                compareBy<MonthlyFinancialReport> { it.reportYear }.thenBy { it.reportMonth }
            ),
            metrics = metrics,
        )
    }

    val workspaceState: StateFlow<UiState<WorkspaceData>> = coreLedgerFlow
        .combine(_isSeeding) { data, seeding -> Pair(data, seeding) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing Financial OS workspace", rootError)
            throw rootError
        }
        .let { flow ->
            flow.combine(MutableStateFlow(Unit)) { (data, seeding), _ ->
                if (seeding && data.profile == null) {
                    UiState.Loading
                } else {
                    UiState.Success(data)
                }
            }.catch { error ->
                if (error is CancellationException) throw error
                emit(UiState.Error(error.message ?: "Failed to sync Financial OS data."))
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    val scenarioResult: StateFlow<ScenarioResult> = combine(
        workspaceState,
        _scenarioParams
    ) { state, params ->
        val data = (state as? UiState.Success)?.data
        val metrics = data?.metrics ?: FinancialMetrics()
        FinancialEngine.simulateScenario(
            metrics = metrics,
            params = params,
            invoicesBills = data?.invoicesBills.orEmpty(),
            loans = data?.loans.orEmpty(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = FinancialEngine.simulateScenario(FinancialMetrics(), ScenarioParams()),
    )

    init {
        initializeWorkspace()
    }

    fun initializeWorkspace() {
        viewModelScope.launch {
            _isSeeding.value = true
            val result = repository.ensureAbcDistributionSeeded()
            _isSeeding.value = false
            result.onFailure { err ->
                _mutationBanner.value = err.localizedMessage ?: "Failed to initialize workspace."
            }
        }
    }

    fun clearAllWorkspaceData() {
        viewModelScope.launch {
            _isSystemBusy.value = true
            val result = repository.clearAllWorkspaceData()
            _isSystemBusy.value = false
            result.onSuccess {
                _pendingChatMessages.value = emptyList()
                _cfoError.value = null
                _quotaRecoveryPrompt.value = null
                _activeGeminiModel.value = GeminiModelTier.GEMINI_4_HYDROGEN
                _pendingImportPreview.value = null
                _scenarioParams.value = ScenarioParams(targetDsoDays = 30, targetDioDays = 30, targetDpoDays = 30, revenueGrowthPct = 0.0)
                val lang = language.value
                _mutationBanner.value = if (lang == AppLanguage.VI) {
                    "Đã xóa toàn bộ dữ liệu tài chính. Sẵn sàng nhập báo cáo mới."
                } else {
                    "All workspace data cleared. Ready for fresh financial imports."
                }
            }.onFailure { err ->
                _mutationBanner.value = err.localizedMessage ?: "Failed to clear workspace data."
            }
        }
    }

    fun resetWorkspaceToAbc() {
        viewModelScope.launch {
            _isSystemBusy.value = true
            val result = repository.resetToAbcDistribution()
            _isSystemBusy.value = false
            result.onSuccess {
                _pendingChatMessages.value = emptyList()
                _cfoError.value = null
                _quotaRecoveryPrompt.value = null
                _activeGeminiModel.value = GeminiModelTier.GEMINI_4_HYDROGEN
                _pendingImportPreview.value = null
                _scenarioParams.value = ScenarioParams()
                val lang = language.value
                _mutationBanner.value = if (lang == AppLanguage.VI) {
                    "Đã khôi phục dữ liệu mẫu ABC Distribution."
                } else {
                    "Restored pre-built ABC Distribution sample data."
                }
            }.onFailure { err ->
                _mutationBanner.value = err.localizedMessage ?: "Reset failed."
            }
        }
    }

    fun toggleLanguage() {
        viewModelScope.launch {
            val next = if (language.value == AppLanguage.VI) AppLanguage.EN else AppLanguage.VI
            languageStore.setLanguage(next)
        }
    }

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
    }

    fun openOperationsModule(module: OperationsModule) {
        _selectedOpsModule.value = module
        _selectedTab.value = MainTab.OPERATIONS
    }

    fun selectOperationsModule(module: OperationsModule) {
        _selectedOpsModule.value = module
    }

    fun updateScenarioParams(params: ScenarioParams) {
        _scenarioParams.value = params
    }

    fun resetScenario() {
        val currentMetrics = (workspaceState.value as? UiState.Success)?.data?.metrics
        _scenarioParams.value = if (currentMetrics != null) {
            ScenarioParams(
                targetDsoDays = currentMetrics.dsoDays.coerceIn(15, 90),
                targetDioDays = currentMetrics.dioDays.coerceIn(15, 90),
                targetDpoDays = currentMetrics.dpoDays.coerceIn(15, 90),
                revenueGrowthPct = 0.0,
            )
        } else {
            ScenarioParams()
        }
    }

    fun clearBanner() {
        _mutationBanner.value = null
    }

    fun clearInboxAiState() {
        _inboxAiState.value = AiActionState.Idle
    }

    fun processDocumentBitmap(bitmap: Bitmap, sourceType: String) {
        viewModelScope.launch {
            _inboxAiState.value = AiActionState.Processing
            try {
                val proposal = aiAgent.extractProposalFromBitmap(bitmap, sourceType, language.value)
                repository.createInboxProposal(proposal).fold(
                    onSuccess = {
                        _inboxAiState.value = AiActionState.Success(
                            if (language.value == AppLanguage.VI) {
                                "AI Agent đã trích xuất ${proposal.referenceNo} vào Hộp thư."
                            } else {
                                "AI Agent extracted ${proposal.referenceNo} into Financial Inbox."
                            }
                        )
                    },
                    onFailure = { err ->
                        _inboxAiState.value = AiActionState.Error(err.localizedMessage ?: "Failed to save proposal.")
                    }
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Document extraction timed out", e)
                _inboxAiState.value = AiActionState.Error("AI Document extraction timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Document extraction failed", e)
                _inboxAiState.value = AiActionState.Error(e.localizedMessage ?: "AI extraction failed.")
            }
        }
    }

    fun processRawTextProposal(rawText: String, sourceType: String) {
        if (rawText.isBlank()) return
        viewModelScope.launch {
            _inboxAiState.value = AiActionState.Processing
            try {
                val proposal = aiAgent.extractProposalFromText(rawText, sourceType, language.value)
                repository.createInboxProposal(proposal).fold(
                    onSuccess = {
                        _inboxAiState.value = AiActionState.Success(
                            if (language.value == AppLanguage.VI) {
                                "AI Agent đã chuẩn hóa đề xuất ${proposal.referenceNo}."
                            } else {
                                "AI Agent normalized proposal ${proposal.referenceNo}."
                            }
                        )
                    },
                    onFailure = { err ->
                        _inboxAiState.value = AiActionState.Error(err.localizedMessage ?: "Failed to save proposal.")
                    }
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Text extraction timed out", e)
                _inboxAiState.value = AiActionState.Error("AI extraction timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Text extraction failed", e)
                _inboxAiState.value = AiActionState.Error(e.localizedMessage ?: "AI extraction failed.")
            }
        }
    }

    fun importDocumentFromUri(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        val lang = language.value
        viewModelScope.launch {
            _inboxAiState.value = AiActionState.Processing
            try {
                val preview = withContext(Dispatchers.IO) {
                    val cr = appContext.contentResolver
                    val mime = cr.getType(uri)?.lowercase().orEmpty()
                    val fileName = queryDisplayName(cr, uri) ?: "financial_document"
                    val rawBytes = readUriBytesBounded(cr, uri, 15 * 1024 * 1024)
                    if (rawBytes.isEmpty()) {
                        throw IllegalArgumentException(
                            if (lang == AppLanguage.VI) "Tệp trống hoặc không đọc được từ thiết bị/cloud." else "Selected file is empty or unreadable."
                        )
                    }
                    val isPdf = mime.contains("pdf") ||
                        fileName.endsWith(".pdf", ignoreCase = true) ||
                        (rawBytes.size >= 4 && rawBytes[0] == '%'.code.toByte() && rawBytes[1] == 'P'.code.toByte() && rawBytes[2] == 'D'.code.toByte())

                    val isXlsx = mime.contains("spreadsheetml") ||
                        fileName.endsWith(".xlsx", ignoreCase = true) ||
                        (rawBytes.size >= 4 && rawBytes[0] == 0x50.toByte() && rawBytes[1] == 0x4B.toByte())

                    when {
                        isPdf -> aiAgent.extractFinancialImportFromPdf(rawBytes, fileName, lang)
                        isXlsx -> {
                            val tableText = XlsxSpreadsheetReader.extractWorkbookText(rawBytes.inputStream())
                            aiAgent.extractFinancialImportFromTableText(tableText, fileName, "XLSX_IMPORT", lang)
                        }
                        else -> {
                            val text = rawBytes.toString(Charsets.UTF_8).take(38_000)
                            aiAgent.extractFinancialImportFromTableText(text, fileName, "CSV_IMPORT", lang)
                        }
                    }
                }
                if (preview.entries.isEmpty() && preview.reportUpdate == null && preview.monthlyReports.isEmpty()) {
                    _inboxAiState.value = AiActionState.Error(
                        if (lang == AppLanguage.VI) {
                            "Không tìm thấy dữ liệu tài chính (P&L, AR/AP, Tồn kho) trong ${preview.fileName}."
                        } else {
                            "No financial metrics or ledger records found in ${preview.fileName}."
                        }
                    )
                } else {
                    _pendingImportPreview.value = preview
                    _inboxAiState.value = AiActionState.Idle
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Document batch import timed out", e)
                _inboxAiState.value = AiActionState.Error(
                    if (lang == AppLanguage.VI) "AI đọc tệp quá thời gian. Vui lòng thử lại." else "AI file import timed out. Please retry."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Document batch import failed", e)
                _inboxAiState.value = AiActionState.Error(e.localizedMessage ?: "Failed to read file.")
            }
        }
    }

    fun dismissImportPreview() {
        _pendingImportPreview.value = null
    }

    fun commitImportPreview(
        selectedIds: Set<String>,
        selectedReportIds: Set<String>,
        applyReportUpdate: Boolean,
        editedReports: List<ImportedMonthlyReport>? = null,
    ) {
        val preview = _pendingImportPreview.value ?: return
        val data = (workspaceState.value as? UiState.Success)?.data ?: return
        val lang = language.value
        viewModelScope.launch {
            _inboxAiState.value = AiActionState.Processing
            repository.commitBatchFinancialImport(
                preview = preview,
                selectedIds = selectedIds,
                selectedReportIds = selectedReportIds,
                applyReportUpdate = applyReportUpdate,
                accounts = data.accounts,
                existingReports = data.monthlyReports,
                currentProfile = data.profile,
                editedReports = editedReports,
            ).fold(
                onSuccess = { count ->
                    _pendingImportPreview.value = null
                    _inboxAiState.value = AiActionState.Success(
                        if (lang == AppLanguage.VI) {
                            "Đã lưu $count báo cáo/khoản mục từ ${preview.fileName} (theo tháng & lũy kế năm)."
                        } else {
                            "Committed $count P&L periods & ledger items from ${preview.fileName}."
                        }
                    )
                },
                onFailure = { err ->
                    _inboxAiState.value = AiActionState.Error(err.localizedMessage ?: "Batch import commit failed.")
                }
            )
        }
    }

    fun queueImportPreview(selectedIds: Set<String>) {
        val preview = _pendingImportPreview.value ?: return
        val lang = language.value
        viewModelScope.launch {
            _inboxAiState.value = AiActionState.Processing
            repository.queueBatchImportProposals(preview, selectedIds).fold(
                onSuccess = { count ->
                    _pendingImportPreview.value = null
                    _inboxAiState.value = AiActionState.Success(
                        if (lang == AppLanguage.VI) {
                            "Đã đưa $count đề xuất từ ${preview.fileName} vào Financial Inbox."
                        } else {
                            "Queued $count proposals from ${preview.fileName} into Financial Inbox."
                        }
                    )
                },
                onFailure = { err ->
                    _inboxAiState.value = AiActionState.Error(err.localizedMessage ?: "Failed to queue import proposals.")
                }
            )
        }
    }

    private fun queryDisplayName(cr: android.content.ContentResolver, uri: Uri): String? {
        return try {
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }

    private fun readUriBytesBounded(
        cr: android.content.ContentResolver,
        uri: Uri,
        maxBytes: Int,
    ): ByteArray {
        return cr.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw IllegalArgumentException("File exceeds maximum supported size (15MB).")
                }
                out.write(buf, 0, read)
            }
            out.toByteArray()
        } ?: ByteArray(0)
    }

    fun submitQuickDraftProposal(
        targetModule: String,
        direction: String,
        counterparty: String,
        referenceNo: String,
        amountMillion: Double,
        dueDaysOffset: Long,
        summary: String,
    ) {
        viewModelScope.launch {
            _inboxAiState.value = AiActionState.Processing
            val validationStatus = if (amountMillion >= 2000.0) "WARNING" else "VALID"
            val validationNotes = if (amountMillion >= 2000.0) {
                if (language.value == AppLanguage.VI) "Giá trị lớn (>= 2 tỷ), cần CFO phê duyệt." else "High-value transaction (>= 2B VND); CFO sign-off recommended."
            } else {
                if (language.value == AppLanguage.VI) "Đạt chuẩn đối soát dữ liệu Financial OS." else "Passed Financial OS canonical validation checks."
            }
            val proposal = InboxProposal(
                sourceType = "MANUAL_DRAFT",
                targetModule = targetModule,
                direction = direction,
                counterparty = counterparty,
                referenceNo = referenceNo,
                amountMillion = amountMillion,
                dueDaysOffset = dueDaysOffset,
                summary = summary,
                aiConfidence = 1.0,
                validationStatus = validationStatus,
                validationNotes = validationNotes,
                status = "PENDING",
            )
            repository.createInboxProposal(proposal).fold(
                onSuccess = {
                    _inboxAiState.value = AiActionState.Success(
                        if (language.value == AppLanguage.VI) "Đã đưa vào hàng chờ phê duyệt." else "Added to Financial Inbox queue."
                    )
                },
                onFailure = { err ->
                    _inboxAiState.value = AiActionState.Error(err.localizedMessage ?: "Failed to create draft.")
                }
            )
        }
    }

    fun approveProposal(proposal: InboxProposal) {
        val accounts = (workspaceState.value as? UiState.Success)?.data?.accounts.orEmpty()
        viewModelScope.launch {
            repository.approveInboxProposal(proposal, accounts).fold(
                onSuccess = {
                    _mutationBanner.value = if (language.value == AppLanguage.VI) {
                        "Đã phê duyệt & ghi sổ ${proposal.referenceNo}."
                    } else {
                        "Approved & committed ${proposal.referenceNo}."
                    }
                },
                onFailure = { err ->
                    _mutationBanner.value = err.localizedMessage ?: "Approval failed."
                }
            )
        }
    }

    fun rejectProposal(proposal: InboxProposal) {
        viewModelScope.launch {
            repository.rejectInboxProposal(proposal).fold(
                onSuccess = {
                    _mutationBanner.value = if (language.value == AppLanguage.VI) {
                        "Đã từ chối đề xuất ${proposal.referenceNo}."
                    } else {
                        "Rejected proposal ${proposal.referenceNo}."
                    }
                },
                onFailure = { err ->
                    _mutationBanner.value = err.localizedMessage ?: "Rejection failed."
                }
            )
        }
    }

    fun settleInvoiceOrBill(doc: InvoiceBill, paymentMillion: Double) {
        val accounts = (workspaceState.value as? UiState.Success)?.data?.accounts.orEmpty()
        viewModelScope.launch {
            repository.settleInvoiceOrBill(doc, paymentMillion, accounts).fold(
                onSuccess = {
                    _mutationBanner.value = if (language.value == AppLanguage.VI) {
                        "Đã cập nhật thanh toán ${doc.referenceNo}."
                    } else {
                        "Settled payment for ${doc.referenceNo}."
                    }
                },
                onFailure = { err ->
                    _mutationBanner.value = err.localizedMessage ?: "Settlement failed."
                }
            )
        }
    }

    fun repayLoan(loan: LoanFacility, repayMillion: Double) {
        val accounts = (workspaceState.value as? UiState.Success)?.data?.accounts.orEmpty()
        viewModelScope.launch {
            repository.repayLoanPrincipal(loan, repayMillion, accounts).fold(
                onSuccess = {
                    _mutationBanner.value = if (language.value == AppLanguage.VI) {
                        "Đã ghi nhận trả nợ gốc ${loan.lenderName}."
                    } else {
                        "Recorded principal repayment for ${loan.lenderName}."
                    }
                },
                onFailure = { err ->
                    _mutationBanner.value = err.localizedMessage ?: "Loan repayment failed."
                }
            )
        }
    }

    fun toggleTransactionReconciled(tx: BankTransaction) {
        viewModelScope.launch {
            repository.toggleTransactionReconciled(tx).onFailure { err ->
                _mutationBanner.value = err.localizedMessage ?: "Failed to update reconciliation."
            }
        }
    }

    fun resetToDefaultGeminiModel() {
        _activeGeminiModel.value = GeminiModelTier.GEMINI_4_HYDROGEN
        _quotaRecoveryPrompt.value = null
        _cfoError.value = null
    }

    fun dismissQuotaRecovery() {
        _quotaRecoveryPrompt.value = null
    }

    fun retryWithGeminiModel(modelTier: GeminiModelTier) {
        val pending = _quotaRecoveryPrompt.value ?: return
        _activeGeminiModel.value = modelTier
        _quotaRecoveryPrompt.value = null
        _cfoError.value = null
        sendAiCfoMessage(question = pending.failedQuestion, modelOverride = modelTier)
    }

    fun clearAiCfoHistory() {
        if (_isCfoThinking.value) return
        viewModelScope.launch {
            _pendingChatMessages.value = emptyList()
            _cfoError.value = null
            _quotaRecoveryPrompt.value = null
            repository.clearAiCfoMessages().fold(
                onSuccess = {
                    val lang = language.value
                    _mutationBanner.value = if (lang == AppLanguage.VI) {
                        "Đã xóa lịch sử trò chuyện AI CFO."
                    } else {
                        "AI CFO conversation history cleared."
                    }
                },
                onFailure = { err ->
                    _cfoError.value = err.localizedMessage ?: "Failed to clear AI CFO chat history."
                }
            )
        }
    }

    fun sendAiCfoMessage(
        question: String,
        modelOverride: GeminiModelTier? = null,
    ) {
        val trimmed = question.trim()
        if (trimmed.isEmpty() || _isCfoThinking.value) return
        val data = (workspaceState.value as? UiState.Success)?.data ?: return
        val pendingCount = data.proposals.count { it.status == "PENDING" }
        val lang = language.value
        val modelTier = modelOverride ?: _activeGeminiModel.value
        val nowMillis = System.currentTimeMillis()
        val idSuffix = UUID.randomUUID().toString().replace("-", "").take(10)

        val userMsg = AiChatMessage(
            id = "u_${nowMillis}_$idSuffix",
            isUser = true,
            text = trimmed,
        )
        val assistantMsgId = "ai_${nowMillis + 1}_$idSuffix"
        val initialStage = if (lang == AppLanguage.VI) {
            "1/4 Financial Engine đang tổng hợp sổ cái..."
        } else {
            "1/4 Financial Engine compiling ledger context..."
        }
        val streamingPlaceholder = AiChatMessage(
            id = assistantMsgId,
            isUser = false,
            text = "",
            isStreaming = true,
            statusLabel = initialStage,
        )

        val historySnapshot = chatMessages.value.filterNot { it.isStreaming }
        // Avoid duplicating the exact trailing user message if retrying after a quota recovery
        val shouldAppendUserMsg = historySnapshot.lastOrNull()?.let { !(it.isUser && it.text == trimmed) } ?: true
        _pendingChatMessages.value = if (shouldAppendUserMsg) {
            _pendingChatMessages.value + userMsg + streamingPlaceholder
        } else {
            _pendingChatMessages.value + streamingPlaceholder
        }
        _isCfoThinking.value = true
        _cfoError.value = null
        _quotaRecoveryPrompt.value = null

        if (shouldAppendUserMsg) {
            viewModelScope.launch {
                repository.saveAiCfoMessage(
                    message = userMsg,
                    clientTimestampMillis = nowMillis,
                    modelUsed = modelTier,
                ).onSuccess {
                    _pendingChatMessages.value = _pendingChatMessages.value.filterNot { it.id == userMsg.id }
                }
            }
        }

        viewModelScope.launch {
            try {
                val validated = aiAgent.generateValidatedCfoRecommendation(
                    historyMessages = historySnapshot,
                    userQuestion = trimmed,
                    metrics = data.metrics,
                    accounts = data.accounts,
                    invoicesBills = data.invoicesBills,
                    inventory = data.inventory,
                    loans = data.loans,
                    monthlyReports = data.monthlyReports,
                    pendingProposalsCount = pendingCount,
                    lang = lang,
                    modelTier = modelTier,
                    onStageChange = { stage ->
                        _pendingChatMessages.value = _pendingChatMessages.value.map { msg ->
                            if (msg.id == assistantMsgId) msg.copy(statusLabel = stage) else msg
                        }
                    }
                )
                val completedAssistantMsg = AiChatMessage(
                    id = assistantMsgId,
                    isUser = false,
                    text = validated.response.executiveSummary.ifBlank { validated.response.headline },
                    isStreaming = false,
                    statusLabel = null,
                    validatedRecommendation = validated,
                )
                _pendingChatMessages.value = _pendingChatMessages.value.map { msg ->
                    if (msg.id == assistantMsgId) completedAssistantMsg else msg
                }
                val assistantTimestampMillis = maxOf(nowMillis + 1L, System.currentTimeMillis())
                viewModelScope.launch {
                    repository.saveAiCfoMessage(
                        message = completedAssistantMsg,
                        clientTimestampMillis = assistantTimestampMillis,
                        modelUsed = validated.modelUsed,
                    ).onSuccess {
                        _pendingChatMessages.value = _pendingChatMessages.value.filterNot { it.id == assistantMsgId }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI CFO timed out", e)
                _pendingChatMessages.value = _pendingChatMessages.value.filterNot { it.id == assistantMsgId }
                _cfoError.value = if (lang == AppLanguage.VI) {
                    "AI CFO phản hồi quá thời gian. Vui lòng thử lại."
                } else {
                    "AI CFO request timed out. Please try again."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI CFO failed (model=${modelTier.modelId})", e)
                _pendingChatMessages.value = _pendingChatMessages.value.filterNot { it.id == assistantMsgId }
                if (aiAgent.isQuotaLimitError(e)) {
                    val hasLowerModels = modelTier.lowerAlternatives().isNotEmpty()
                    _quotaRecoveryPrompt.value = QuotaRecoveryPrompt(
                        failedQuestion = trimmed,
                        failedModel = modelTier,
                        detailMessage = if (lang == AppLanguage.VI) {
                            if (hasLowerModels) {
                                "${modelTier.displayName} đã đạt giới hạn quota. Bạn có thể chọn model Gemini thấp hơn bên dưới để tiếp tục ngay:"
                            } else {
                                "${modelTier.displayName} đã đạt giới hạn quota. Vui lòng chờ giây lát rồi thử lại:"
                            }
                        } else {
                            if (hasLowerModels) {
                                "${modelTier.displayName} reached its quota limit. Choose a lower Gemini model below to continue:"
                            } else {
                                "${modelTier.displayName} reached its quota limit. Please wait a moment and retry:"
                            }
                        }
                    )
                } else {
                    _cfoError.value = e.localizedMessage ?: "AI CFO request failed."
                }
            } finally {
                _isCfoThinking.value = false
            }
        }
    }

    private data class WorkspacePartialA(
        val profile: CompanyProfile?,
        val accounts: List<BankAccount>,
        val transactions: List<BankTransaction>,
        val invoicesBills: List<InvoiceBill>,
        val inventory: List<InventoryItem>,
    )

    private data class WorkspacePartialB(
        val loans: List<LoanFacility>,
        val proposals: List<InboxProposal>,
        val events: List<FinancialEvent>,
        val auditLogs: List<AuditLog>,
        val monthlyReports: List<MonthlyFinancialReport>,
    )
}
