package com.example.data

import android.content.Context
import com.example.R
import com.example.engine.FinancialReportCalculator
import com.example.model.AiChatMessage
import com.example.model.AuditLog
import com.example.model.BankAccount
import com.example.model.BankTransaction
import com.example.model.CompanyProfile
import com.example.model.FinancialEvent
import com.example.model.FinancialImportPreview
import com.example.model.GeminiModelTier
import com.example.model.ImportedMonthlyReport
import com.example.model.InboxProposal
import com.example.model.InventoryItem
import com.example.model.InvoiceBill
import com.example.model.LoanFacility
import com.example.model.MonthlyFinancialReport
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class FinancialRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    fun observeCompanyProfile(uid: String): Flow<CompanyProfile?> {
        val path = "users/$uid"
        return userDoc(uid).snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(CompanyProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
            }
            .catch { error -> logStreamErrorIfActive(uid, OperationType.GET, path, error) }
    }

    fun observeBankAccounts(uid: String): Flow<List<BankAccount>> =
        observeCollection(uid, "bank_accounts", BankAccount::class.java)

    fun observeBankTransactions(uid: String): Flow<List<BankTransaction>> =
        observeCollection(uid, "bank_transactions", BankTransaction::class.java)

    fun observeInvoicesBills(uid: String): Flow<List<InvoiceBill>> =
        observeCollection(uid, "invoices_bills", InvoiceBill::class.java)

    fun observeInventoryItems(uid: String): Flow<List<InventoryItem>> =
        observeCollection(uid, "inventory_items", InventoryItem::class.java)

    fun observeLoans(uid: String): Flow<List<LoanFacility>> =
        observeCollection(uid, "loans", LoanFacility::class.java)

    fun observeInboxProposals(uid: String): Flow<List<InboxProposal>> =
        observeCollection(uid, "inbox_proposals", InboxProposal::class.java)

    fun observeFinancialEvents(uid: String): Flow<List<FinancialEvent>> =
        observeCollection(uid, "financial_events", FinancialEvent::class.java)

    fun observeAuditLogs(uid: String): Flow<List<AuditLog>> =
        observeCollection(uid, "audit_logs", AuditLog::class.java)

    fun observeMonthlyReports(uid: String): Flow<List<MonthlyFinancialReport>> =
        observeCollection(uid, "financial_reports", MonthlyFinancialReport::class.java)

    fun observeAiCfoMessages(uid: String): Flow<List<AiChatMessage>> {
        val path = "users/$uid/ai_cfo_messages"
        return userDoc(uid).collection("ai_cfo_messages")
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val data = doc.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return@mapNotNull null
                    val message = AiCfoMessageMapper.fromFirestoreMap(doc.id, data) ?: return@mapNotNull null
                    val clientMillis = AiCfoMessageMapper.extractClientTimestampMillis(data)
                    val serverSeconds = (data["createdAt"] as? com.google.firebase.Timestamp)?.seconds ?: 0L
                    Triple(clientMillis, serverSeconds, message)
                }.sortedWith(
                    compareBy<Triple<Long, Long, AiChatMessage>> { it.first }
                        .thenBy { it.second }
                        .thenBy { if (it.third.isUser) 0 else 1 }
                        .thenBy { it.third.id }
                ).map { it.third }
            }
            .catch { error -> logStreamErrorIfActive(uid, OperationType.LIST, path, error) }
    }

    suspend fun saveAiCfoMessage(
        message: AiChatMessage,
        clientTimestampMillis: Long,
        modelUsed: GeminiModelTier,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/ai_cfo_messages/${message.id}"
        return try {
            val uid = requireUserId()
            val cleanId = message.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
            val docRef = userDoc(uid).collection("ai_cfo_messages").document(cleanId)
            docPath = docRef.path
            val payload = AiCfoMessageMapper.toFirestoreMap(
                userId = uid,
                message = message.copy(id = cleanId),
                clientTimestampMillis = clientTimestampMillis,
                modelUsed = modelUsed,
                createdAtValue = FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearAiCfoMessages(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val collectionPath = "users/$uid/ai_cfo_messages"
        return try {
            val docs = userDoc(uid).collection("ai_cfo_messages").get().await()
            if (!docs.isEmpty) {
                docs.documents.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, collectionPath)
            Result.failure(e)
        }
    }

    private fun <T : Any> observeCollection(
        uid: String,
        subcollection: String,
        clazz: Class<T>,
    ): Flow<List<T>> {
        val path = "users/$uid/$subcollection"
        return userDoc(uid).collection(subcollection)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error -> logStreamErrorIfActive(uid, OperationType.LIST, path, error) }
    }

    private suspend fun logStreamErrorIfActive(
        uid: String,
        op: OperationType,
        path: String,
        error: Throwable,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }

    suspend fun ensureAbcDistributionSeeded(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val email = auth.currentUser?.email ?: "owner@abcdistribution.vn"
        val profilePath = "users/$uid"
        return try {
            val snap = userDoc(uid).get().await()
            // Once user profile exists (seeded OR intentionally cleared), never overwrite automatically
            if (snap.exists()) {
                return Result.success(Unit)
            }
            seedAbcDistributionInternal(uid, email)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, profilePath)
            Result.failure(e)
        }
    }

    suspend fun clearAllWorkspaceData(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            deleteMutableSubcollections(uid)
            val uRef = userDoc(uid)
            val snap = uRef.get().await()
            val batch = db.batch()
            if (!snap.exists()) {
                batch.set(
                    uRef,
                    mapOf(
                        "userId" to uid,
                        "companyName" to "Financial OS SME",
                        "industry" to "Distribution & Trading",
                        "currency" to "VND",
                        "annualRevenueMillion" to 0.0,
                        "grossMarginPct" to 0.0,
                        "ebitdaMillion" to 0.0,
                        "seeded" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            } else {
                batch.update(
                    uRef,
                    mapOf(
                        "annualRevenueMillion" to 0.0,
                        "grossMarginPct" to 0.0,
                        "ebitdaMillion" to 0.0,
                        "seeded" to false,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            val clearLogId = "log_clear_${UUID.randomUUID().toString().replace("-", "").take(10)}"
            batch.set(
                uRef.collection("audit_logs").document(clearLogId),
                mapOf(
                    "userId" to uid,
                    "action" to "WORKSPACE_CLEARED",
                    "entityType" to "CompanyProfile",
                    "entityId" to uid,
                    "summary" to "Cleared all ledgers and metrics for fresh financial import",
                    "actorUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun resetToAbcDistribution(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val email = auth.currentUser?.email ?: "owner@abcdistribution.vn"
        return try {
            deleteMutableSubcollections(uid)
            seedAbcDistributionInternal(uid, email)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    private suspend fun deleteMutableSubcollections(uid: String) {
        val mutableSubcollections = listOf(
            "bank_accounts",
            "bank_transactions",
            "invoices_bills",
            "inventory_items",
            "loans",
            "inbox_proposals",
            "financial_reports",
            "ai_cfo_messages",
        )
        for (sub in mutableSubcollections) {
            val docs = userDoc(uid).collection(sub).get().await()
            if (!docs.isEmpty) {
                docs.documents.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
        }
    }

    private suspend fun seedAbcDistributionInternal(uid: String, email: String) {
        val batch = db.batch()
        val nowMillis = System.currentTimeMillis()
        val uRef = userDoc(uid)

        val existingProfile = uRef.get().await()
        if (!existingProfile.exists()) {
            batch.set(
                uRef,
                mapOf(
                    "userId" to uid,
                    "companyName" to AbcSampleDataset.COMPANY_NAME,
                    "industry" to AbcSampleDataset.INDUSTRY,
                    "currency" to AbcSampleDataset.CURRENCY,
                    "annualRevenueMillion" to AbcSampleDataset.ANNUAL_REVENUE_MILLION,
                    "grossMarginPct" to AbcSampleDataset.GROSS_MARGIN_PCT,
                    "ebitdaMillion" to AbcSampleDataset.EBITDA_MILLION,
                    "seeded" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
        } else {
            batch.update(
                uRef,
                mapOf(
                    "companyName" to AbcSampleDataset.COMPANY_NAME,
                    "industry" to AbcSampleDataset.INDUSTRY,
                    "annualRevenueMillion" to AbcSampleDataset.ANNUAL_REVENUE_MILLION,
                    "grossMarginPct" to AbcSampleDataset.GROSS_MARGIN_PCT,
                    "ebitdaMillion" to AbcSampleDataset.EBITDA_MILLION,
                    "seeded" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
        }

        AbcSampleDataset.bankAccounts.forEach { acc ->
            batch.set(
                uRef.collection("bank_accounts").document(acc.id),
                mapOf(
                    "userId" to uid,
                    "bankName" to acc.bankName,
                    "accountNumberMasked" to acc.accountNumberMasked,
                    "balanceMillion" to acc.balanceMillion,
                    "accountType" to acc.accountType,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
        }

        AbcSampleDataset.bankTransactions.forEach { tx ->
            batch.set(
                uRef.collection("bank_transactions").document(tx.id),
                mapOf(
                    "userId" to uid,
                    "accountId" to tx.accountId,
                    "counterparty" to tx.counterparty,
                    "direction" to tx.direction,
                    "amountMillion" to tx.amountMillion,
                    "category" to tx.category,
                    "reconciled" to tx.reconciled,
                    "txDateMillis" to (nowMillis - 86_400_000L * tx.daysAgo),
                    "note" to tx.note,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
        }

        AbcSampleDataset.invoicesBills.forEach { doc ->
            batch.set(
                uRef.collection("invoices_bills").document(doc.id),
                mapOf(
                    "userId" to uid,
                    "ledgerType" to doc.ledgerType,
                    "counterparty" to doc.counterparty,
                    "referenceNo" to doc.referenceNo,
                    "totalMillion" to doc.totalMillion,
                    "paidMillion" to doc.paidMillion,
                    "dueDaysOffset" to doc.dueDaysOffset,
                    "status" to doc.status,
                    "provenance" to "ABC Distribution Baseline",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
        }

        AbcSampleDataset.inventoryItems.forEach { item ->
            batch.set(
                uRef.collection("inventory_items").document(item.id),
                mapOf(
                    "userId" to uid,
                    "skuCode" to item.skuCode,
                    "name" to item.name,
                    "category" to item.category,
                    "quantityUnits" to item.quantityUnits,
                    "valueMillion" to item.valueMillion,
                    "daysInStock" to item.daysInStock,
                    "annualCogsMillion" to item.annualCogsMillion,
                    "slowMoving" to item.slowMoving,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
        }

        AbcSampleDataset.loans.forEach { loan ->
            batch.set(
                uRef.collection("loans").document(loan.id),
                mapOf(
                    "userId" to uid,
                    "lenderName" to loan.lenderName,
                    "facilityType" to loan.facilityType,
                    "principalMillion" to loan.principalMillion,
                    "outstandingMillion" to loan.outstandingMillion,
                    "annualInterestRatePct" to loan.annualInterestRatePct,
                    "monthlyPaymentMillion" to loan.monthlyPaymentMillion,
                    "nextDueDays" to loan.nextDueDays,
                    "status" to loan.status,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
        }

        AbcSampleDataset.starterProposals.forEach { prop ->
            batch.set(
                uRef.collection("inbox_proposals").document(prop.id),
                mapOf(
                    "userId" to uid,
                    "sourceType" to prop.sourceType,
                    "targetModule" to prop.targetModule,
                    "direction" to prop.direction,
                    "counterparty" to prop.counterparty,
                    "referenceNo" to prop.referenceNo,
                    "amountMillion" to prop.amountMillion,
                    "dueDaysOffset" to prop.dueDaysOffset,
                    "summary" to prop.summary,
                    "aiConfidence" to prop.aiConfidence,
                    "validationStatus" to prop.validationStatus,
                    "validationNotes" to prop.validationNotes,
                    "status" to "PENDING",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
        }

        AbcSampleDataset.monthlyReports.forEach { rep ->
            batch.set(
                uRef.collection("financial_reports").document(rep.id),
                mapOf(
                    "userId" to uid,
                    "reportYear" to rep.year,
                    "reportMonth" to rep.month,
                    "periodKey" to rep.periodKey,
                    "monthlyRevenueMillion" to rep.monthlyRevenueMillion,
                    "monthlyCogsMillion" to rep.monthlyCogsMillion,
                    "monthlyGrossProfitMillion" to rep.monthlyGrossProfitMillion,
                    "monthlyGrossMarginPct" to rep.monthlyGrossMarginPct,
                    "monthlyOpexMillion" to rep.monthlyOpexMillion,
                    "monthlyEbitdaMillion" to rep.monthlyEbitdaMillion,
                    "monthlyNetProfitMillion" to rep.monthlyNetProfitMillion,
                    "ytdRevenueMillion" to rep.ytdRevenueMillion,
                    "ytdGrossProfitMillion" to rep.ytdGrossProfitMillion,
                    "ytdGrossMarginPct" to rep.ytdGrossMarginPct,
                    "ytdEbitdaMillion" to rep.ytdEbitdaMillion,
                    "ytdNetProfitMillion" to rep.ytdNetProfitMillion,
                    "ytdSource" to "COMPUTED",
                    "sourceFile" to "ABC Distribution Baseline",
                    "provenance" to "ABC_SAMPLE",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
        }

        val seedEvtId = "evt_seed_${UUID.randomUUID().toString().take(8)}"
        batch.set(
            uRef.collection("financial_events").document(seedEvtId),
            mapOf(
                "userId" to uid,
                "eventType" to "RECONCILIATION",
                "targetModule" to "CASH",
                "title" to "ABC Distribution Baseline Synchronized",
                "amountMillion" to 2500.0,
                "provenance" to "Pre-built Sample Dataset",
                "actorEmail" to email,
                "createdAt" to FieldValue.serverTimestamp(),
            )
        )
        val seedLogId = "log_seed_${UUID.randomUUID().toString().take(8)}"
        batch.set(
            uRef.collection("audit_logs").document(seedLogId),
            mapOf(
                "userId" to uid,
                "action" to "WORKSPACE_SEEDED",
                "entityType" to "CompanyProfile",
                "entityId" to uid,
                "summary" to "Restored pre-built ABC Distribution sample data (60B VND revenue, 80d CCC)",
                "actorUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
            )
        )

        batch.commit().await()
    }

    suspend fun createInboxProposal(proposal: InboxProposal): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/inbox_proposals"
        return try {
            val uid = requireUserId()
            val cleanId = "prop_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val docRef = userDoc(uid).collection("inbox_proposals").document(cleanId)
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "sourceType" to proposal.sourceType,
                "targetModule" to proposal.targetModule,
                "direction" to proposal.direction,
                "counterparty" to proposal.counterparty.trim().take(120).ifBlank { "SME Counterparty" },
                "referenceNo" to proposal.referenceNo.trim().take(60).ifBlank { "DOC-${cleanId.takeLast(4).uppercase()}" },
                "amountMillion" to proposal.amountMillion.coerceAtLeast(1.0),
                "dueDaysOffset" to proposal.dueDaysOffset,
                "summary" to proposal.summary.trim().take(400).ifBlank { "AI extracted transaction" },
                "aiConfidence" to proposal.aiConfidence.coerceIn(0.0, 1.0),
                "validationStatus" to proposal.validationStatus,
                "validationNotes" to proposal.validationNotes.trim().take(500),
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val batch = db.batch()
            batch.set(docRef, payload)
            batch.set(
                userDoc(uid).collection("audit_logs").document(logId),
                mapOf(
                    "userId" to uid,
                    "action" to "PROPOSAL_CREATED",
                    "entityType" to "InboxProposal",
                    "entityId" to cleanId,
                    "summary" to "AI Agent proposed ${proposal.targetModule}: ${proposal.counterparty} (${proposal.amountMillion.toInt()}M VND)",
                    "actorUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun approveInboxProposal(
        proposal: InboxProposal,
        accounts: List<BankAccount>,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/inbox_proposals/${proposal.id}"
        return try {
            val uid = requireUserId()
            val email = auth.currentUser?.email ?: "owner@sme.vn"
            require(proposal.id.isNotBlank()) { "Proposal ID cannot be blank" }
            val uRef = userDoc(uid)
            val propRef = uRef.collection("inbox_proposals").document(proposal.id)
            docPath = propRef.path

            val batch = db.batch()
            // 1. Lock proposal to APPROVED
            batch.update(
                propRef,
                mapOf(
                    "status" to "APPROVED",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )

            val eventId = "evt_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val newDocId = "doc_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val eventType: String

            // 2. Commit canonical entity
            when (proposal.targetModule) {
                "AR", "AP" -> {
                    eventType = if (proposal.targetModule == "AR") "INVOICE_COMMIT" else "BILL_COMMIT"
                    val status = if (proposal.dueDaysOffset < 0) "OVERDUE" else "OPEN"
                    batch.set(
                        uRef.collection("invoices_bills").document(newDocId),
                        mapOf(
                            "userId" to uid,
                            "ledgerType" to proposal.targetModule,
                            "counterparty" to proposal.counterparty,
                            "referenceNo" to proposal.referenceNo,
                            "totalMillion" to proposal.amountMillion,
                            "paidMillion" to 0.0,
                            "dueDaysOffset" to proposal.dueDaysOffset,
                            "status" to status,
                            "provenance" to "Inbox (${proposal.sourceType})",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
                "CASH" -> {
                    eventType = "CASH_TX_COMMIT"
                    val primaryAcc = accounts.firstOrNull()
                    val accId = primaryAcc?.id ?: "acc_vcb"
                    val dir = if (proposal.direction == "INFLOW") "INFLOW" else "OUTFLOW"
                    batch.set(
                        uRef.collection("bank_transactions").document(newDocId),
                        mapOf(
                            "userId" to uid,
                            "accountId" to accId,
                            "counterparty" to proposal.counterparty,
                            "direction" to dir,
                            "amountMillion" to proposal.amountMillion,
                            "category" to if (dir == "INFLOW") "AR_COLLECTION" else "OPERATING_EXPENSE",
                            "reconciled" to true,
                            "txDateMillis" to System.currentTimeMillis(),
                            "note" to proposal.summary.take(300),
                            "eventId" to eventId,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                    if (primaryAcc != null) {
                        val delta = if (dir == "INFLOW") proposal.amountMillion else -proposal.amountMillion
                        val newBal = (primaryAcc.balanceMillion + delta).coerceAtLeast(0.0)
                        batch.update(
                            uRef.collection("bank_accounts").document(primaryAcc.id),
                            mapOf(
                                "balanceMillion" to newBal,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }
                }
                "INVENTORY" -> {
                    eventType = "INVENTORY_ADJUST"
                    batch.set(
                        uRef.collection("inventory_items").document(newDocId),
                        mapOf(
                            "userId" to uid,
                            "skuCode" to proposal.referenceNo.take(60),
                            "name" to proposal.counterparty.take(120),
                            "category" to "Restock Batch",
                            "quantityUnits" to 1000L,
                            "valueMillion" to proposal.amountMillion,
                            "daysInStock" to 15L,
                            "annualCogsMillion" to (proposal.amountMillion * 4.0),
                            "slowMoving" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
                else -> {
                    eventType = "LOAN_REPAYMENT"
                    batch.set(
                        uRef.collection("loans").document(newDocId),
                        mapOf(
                            "userId" to uid,
                            "lenderName" to proposal.counterparty,
                            "facilityType" to "CREDIT_LINE",
                            "principalMillion" to proposal.amountMillion,
                            "outstandingMillion" to proposal.amountMillion,
                            "annualInterestRatePct" to 9.2,
                            "monthlyPaymentMillion" to (proposal.amountMillion * 0.03),
                            "nextDueDays" to proposal.dueDaysOffset.coerceAtLeast(1L),
                            "status" to "ACTIVE",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
            }

            // 3. Immutable FinancialEvent
            batch.set(
                uRef.collection("financial_events").document(eventId),
                mapOf(
                    "userId" to uid,
                    "eventType" to eventType,
                    "targetModule" to proposal.targetModule,
                    "title" to "${proposal.counterparty} (${proposal.referenceNo})".take(140),
                    "amountMillion" to proposal.amountMillion,
                    "sourceProposalId" to proposal.id,
                    "provenance" to "Approved Inbox Proposal",
                    "actorEmail" to email,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )

            // 4. Immutable AuditLog
            val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            batch.set(
                uRef.collection("audit_logs").document(logId),
                mapOf(
                    "userId" to uid,
                    "action" to "EVENT_APPROVED",
                    "entityType" to "FinancialEvent",
                    "entityId" to eventId,
                    "summary" to "Committed ${proposal.targetModule} ${proposal.referenceNo}: ${proposal.amountMillion.toInt()}M VND",
                    "actorUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun rejectInboxProposal(proposal: InboxProposal): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/inbox_proposals/${proposal.id}"
        return try {
            val uid = requireUserId()
            require(proposal.id.isNotBlank()) { "Proposal ID cannot be blank" }
            val uRef = userDoc(uid)
            val propRef = uRef.collection("inbox_proposals").document(proposal.id)
            docPath = propRef.path

            val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val batch = db.batch()
            batch.update(
                propRef,
                mapOf(
                    "status" to "REJECTED",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.set(
                uRef.collection("audit_logs").document(logId),
                mapOf(
                    "userId" to uid,
                    "action" to "EVENT_REJECTED",
                    "entityType" to "InboxProposal",
                    "entityId" to proposal.id,
                    "summary" to "Rejected proposal ${proposal.referenceNo} (${proposal.counterparty})",
                    "actorUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun settleInvoiceOrBill(
        doc: InvoiceBill,
        paymentMillion: Double,
        accounts: List<BankAccount>,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/invoices_bills/${doc.id}"
        return try {
            val uid = requireUserId()
            val email = auth.currentUser?.email ?: "owner@sme.vn"
            val uRef = userDoc(uid)
            val invRef = uRef.collection("invoices_bills").document(doc.id)
            docPath = invRef.path

            val applied = paymentMillion.coerceIn(0.01, doc.outstandingMillion)
            val newPaid = (doc.paidMillion + applied).coerceAtMost(doc.totalMillion)
            val newStatus = if (newPaid >= doc.totalMillion - 0.01) "PAID" else "PARTIAL"
            val primaryAcc = accounts.firstOrNull()
            val isAr = doc.ledgerType == "AR"

            val batch = db.batch()
            batch.update(
                invRef,
                mapOf(
                    "paidMillion" to newPaid,
                    "status" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )

            val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val eventId = "evt_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(12)}"

            if (primaryAcc != null) {
                val delta = if (isAr) applied else -applied
                batch.update(
                    uRef.collection("bank_accounts").document(primaryAcc.id),
                    mapOf(
                        "balanceMillion" to (primaryAcc.balanceMillion + delta).coerceAtLeast(0.0),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                batch.set(
                    uRef.collection("bank_transactions").document(txId),
                    mapOf(
                        "userId" to uid,
                        "accountId" to primaryAcc.id,
                        "counterparty" to doc.counterparty,
                        "direction" to if (isAr) "INFLOW" else "OUTFLOW",
                        "amountMillion" to applied,
                        "category" to if (isAr) "AR_COLLECTION" else "AP_PAYMENT",
                        "reconciled" to true,
                        "txDateMillis" to System.currentTimeMillis(),
                        "note" to "Settlement for ${doc.referenceNo}",
                        "eventId" to eventId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            batch.set(
                uRef.collection("financial_events").document(eventId),
                mapOf(
                    "userId" to uid,
                    "eventType" to "RECONCILIATION",
                    "targetModule" to doc.ledgerType,
                    "title" to "${if (isAr) "Collected" else "Paid"} ${doc.referenceNo} - ${doc.counterparty}".take(140),
                    "amountMillion" to applied,
                    "provenance" to "Operations Settlement",
                    "actorEmail" to email,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )

            batch.set(
                uRef.collection("audit_logs").document(logId),
                mapOf(
                    "userId" to uid,
                    "action" to if (isAr) "INVOICE_COLLECTED" else "BILL_PAID",
                    "entityType" to "InvoiceBill",
                    "entityId" to doc.id,
                    "summary" to "${if (isAr) "Collected" else "Paid"} ${applied.toInt()}M VND on ${doc.referenceNo}",
                    "actorUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun repayLoanPrincipal(
        loan: LoanFacility,
        repayMillion: Double,
        accounts: List<BankAccount>,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/loans/${loan.id}"
        return try {
            val uid = requireUserId()
            val email = auth.currentUser?.email ?: "owner@sme.vn"
            val uRef = userDoc(uid)
            val loanRef = uRef.collection("loans").document(loan.id)
            docPath = loanRef.path

            val applied = repayMillion.coerceIn(0.01, loan.outstandingMillion)
            val remaining = (loan.outstandingMillion - applied).coerceAtLeast(0.0)
            val status = if (remaining <= 0.01) "SETTLED" else "ACTIVE"
            val primaryAcc = accounts.firstOrNull()

            val batch = db.batch()
            batch.update(
                loanRef,
                mapOf(
                    "outstandingMillion" to remaining,
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )

            val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val eventId = "evt_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(12)}"

            if (primaryAcc != null) {
                batch.update(
                    uRef.collection("bank_accounts").document(primaryAcc.id),
                    mapOf(
                        "balanceMillion" to (primaryAcc.balanceMillion - applied).coerceAtLeast(0.0),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                batch.set(
                    uRef.collection("bank_transactions").document(txId),
                    mapOf(
                        "userId" to uid,
                        "accountId" to primaryAcc.id,
                        "counterparty" to loan.lenderName,
                        "direction" to "OUTFLOW",
                        "amountMillion" to applied,
                        "category" to "LOAN_SERVICE",
                        "reconciled" to true,
                        "txDateMillis" to System.currentTimeMillis(),
                        "note" to "Loan principal repayment",
                        "eventId" to eventId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            batch.set(
                uRef.collection("financial_events").document(eventId),
                mapOf(
                    "userId" to uid,
                    "eventType" to "LOAN_REPAYMENT",
                    "targetModule" to "DEBT",
                    "title" to "Repaid ${loan.lenderName}".take(140),
                    "amountMillion" to applied,
                    "provenance" to "Debt Management",
                    "actorEmail" to email,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )

            batch.set(
                uRef.collection("audit_logs").document(logId),
                mapOf(
                    "userId" to uid,
                    "action" to "LOAN_PAYMENT",
                    "entityType" to "LoanFacility",
                    "entityId" to loan.id,
                    "summary" to "Repaid ${applied.toInt()}M VND principal to ${loan.lenderName}",
                    "actorUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleTransactionReconciled(tx: BankTransaction): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bank_transactions/${tx.id}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("bank_transactions").document(tx.id)
            docPath = ref.path
            ref.update(
                mapOf(
                    "reconciled" to !tx.reconciled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun queueBatchImportProposals(
        preview: FinancialImportPreview,
        selectedIds: Set<String>,
    ): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/inbox_proposals"
        return try {
            val uid = requireUserId()
            val uRef = userDoc(uid)
            val chosen = preview.entries.filter { it.id in selectedIds }
            if (chosen.isEmpty()) return Result.success(0)

            chosen.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { entry ->
                    val propId = "prop_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    val ref = uRef.collection("inbox_proposals").document(propId)
                    docPath = ref.path
                    batch.set(
                        ref,
                        mapOf(
                            "userId" to uid,
                            "sourceType" to preview.sourceType,
                            "targetModule" to entry.targetModule,
                            "direction" to entry.direction,
                            "counterparty" to entry.counterparty.trim().take(120).ifBlank { "SME Partner" },
                            "referenceNo" to entry.referenceNo.trim().take(60).ifBlank { "IMP-001" },
                            "amountMillion" to entry.amountMillion.coerceAtLeast(0.1),
                            "dueDaysOffset" to entry.dueDaysOffset,
                            "summary" to entry.summary.trim().take(400).ifBlank { "${entry.targetModule} import" },
                            "aiConfidence" to entry.aiConfidence.coerceIn(0.0, 1.0),
                            "validationStatus" to entry.validationStatus,
                            "validationNotes" to entry.validationNotes.trim().take(500),
                            "status" to "PENDING",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
                batch.commit().await()
            }

            val logId = "log_imp_${UUID.randomUUID().toString().replace("-", "").take(10)}"
            uRef.collection("audit_logs").document(logId).set(
                mapOf(
                    "userId" to uid,
                    "action" to "PROPOSAL_CREATED",
                    "entityType" to "InboxProposal",
                    "entityId" to preview.fileName.take(100).ifBlank { "batch_import" },
                    "summary" to "AI queued ${chosen.size} items from ${preview.fileName.take(80)} into Financial Inbox",
                    "actorUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            Result.success(chosen.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun commitBatchFinancialImport(
        preview: FinancialImportPreview,
        selectedIds: Set<String>,
        selectedReportIds: Set<String>,
        applyReportUpdate: Boolean,
        accounts: List<BankAccount>,
        existingReports: List<MonthlyFinancialReport>,
        currentProfile: CompanyProfile?,
        editedReports: List<ImportedMonthlyReport>? = null,
    ): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val email = auth.currentUser?.email ?: "owner@sme.vn"
            val uRef = userDoc(uid)
            val chosen = preview.entries.filter { it.id in selectedIds }
            val sourceReports = editedReports ?: preview.monthlyReports
            val chosenReports = sourceReports.filter { it.id in selectedReportIds }

            val batch = db.batch()

            val mergedReports = if (chosenReports.isNotEmpty()) {
                FinancialReportCalculator.mergeAndRecalculateYtd(
                    existingReports = existingReports,
                    incomingReports = chosenReports,
                    userId = uid,
                    sourceFile = preview.fileName,
                    sourceType = preview.sourceType,
                )
            } else emptyList()

            val existingById = existingReports.associateBy { it.id }
            mergedReports.forEach { rep ->
                val repRef = uRef.collection("financial_reports").document(rep.id)
                docPath = repRef.path
                if (existingById.containsKey(rep.id)) {
                    batch.update(
                        repRef,
                        mapOf(
                            "monthlyRevenueMillion" to rep.monthlyRevenueMillion,
                            "monthlyCogsMillion" to rep.monthlyCogsMillion,
                            "monthlyGrossProfitMillion" to rep.monthlyGrossProfitMillion,
                            "monthlyGrossMarginPct" to rep.monthlyGrossMarginPct,
                            "monthlyOpexMillion" to rep.monthlyOpexMillion,
                            "monthlyEbitdaMillion" to rep.monthlyEbitdaMillion,
                            "monthlyNetProfitMillion" to rep.monthlyNetProfitMillion,
                            "ytdRevenueMillion" to rep.ytdRevenueMillion,
                            "ytdGrossProfitMillion" to rep.ytdGrossProfitMillion,
                            "ytdGrossMarginPct" to rep.ytdGrossMarginPct,
                            "ytdEbitdaMillion" to rep.ytdEbitdaMillion,
                            "ytdNetProfitMillion" to rep.ytdNetProfitMillion,
                            "ytdSource" to rep.ytdSource,
                            "sourceFile" to rep.sourceFile,
                            "provenance" to rep.provenance,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                } else {
                    batch.set(
                        repRef,
                        mapOf(
                            "userId" to uid,
                            "reportYear" to rep.reportYear,
                            "reportMonth" to rep.reportMonth,
                            "periodKey" to rep.periodKey,
                            "monthlyRevenueMillion" to rep.monthlyRevenueMillion,
                            "monthlyCogsMillion" to rep.monthlyCogsMillion,
                            "monthlyGrossProfitMillion" to rep.monthlyGrossProfitMillion,
                            "monthlyGrossMarginPct" to rep.monthlyGrossMarginPct,
                            "monthlyOpexMillion" to rep.monthlyOpexMillion,
                            "monthlyEbitdaMillion" to rep.monthlyEbitdaMillion,
                            "monthlyNetProfitMillion" to rep.monthlyNetProfitMillion,
                            "ytdRevenueMillion" to rep.ytdRevenueMillion,
                            "ytdGrossProfitMillion" to rep.ytdGrossProfitMillion,
                            "ytdGrossMarginPct" to rep.ytdGrossMarginPct,
                            "ytdEbitdaMillion" to rep.ytdEbitdaMillion,
                            "ytdNetProfitMillion" to rep.ytdNetProfitMillion,
                            "ytdSource" to rep.ytdSource,
                            "sourceFile" to rep.sourceFile,
                            "provenance" to rep.provenance,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
            }

            val report = if (applyReportUpdate) preview.reportUpdate else null
            val allCombinedReports = (existingReports.associateBy { it.id } + mergedReports.associateBy { it.id }).values.toList()
            val (derivedRev, derivedMargin, derivedEbitda) = if (chosenReports.isNotEmpty() || report != null) {
                FinancialReportCalculator.deriveProfileBaseline(allCombinedReports, report)
            } else {
                Triple(null, null, null)
            }
            if (report != null || chosenReports.isNotEmpty()) {
                val updates = mutableMapOf<String, Any>(
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "seeded" to (currentProfile?.seeded ?: false),
                )
                if (report != null && report.companyName.isNotBlank()) updates["companyName"] = report.companyName.take(100)
                if (derivedRev != null) updates["annualRevenueMillion"] = derivedRev.coerceAtLeast(0.0)
                if (derivedMargin != null) updates["grossMarginPct"] = derivedMargin.coerceIn(0.0, 100.0)
                if (derivedEbitda != null) updates["ebitdaMillion"] = derivedEbitda
                batch.update(uRef, updates)
            }

            val existingPrimaryAcc = accounts.firstOrNull()
            var cashAccountId = existingPrimaryAcc?.id
            var runningCashBalance = existingPrimaryAcc?.balanceMillion ?: 0.0
            val hasCashEntry = chosen.any { it.targetModule == "CASH" }
            if (hasCashEntry && cashAccountId == null) {
                cashAccountId = "acc_imp_main"
            }

            val allowedTxCategories = setOf(
                "AR_COLLECTION", "AP_PAYMENT", "OPERATING_EXPENSE", "LOAN_SERVICE", "INVENTORY_PURCHASE", "OTHER"
            )

            chosen.take(350).forEach { entry ->
                val newDocId = "imp_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                when (entry.targetModule) {
                    "AR", "AP" -> {
                        val ref = uRef.collection("invoices_bills").document(newDocId)
                        docPath = ref.path
                        val status = if (entry.dueDaysOffset < 0L) "OVERDUE" else "OPEN"
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "ledgerType" to entry.targetModule,
                                "counterparty" to entry.counterparty.trim().take(120).ifBlank { "SME Partner" },
                                "referenceNo" to entry.referenceNo.trim().take(60).ifBlank { "DOC-001" },
                                "totalMillion" to entry.amountMillion.coerceAtLeast(0.1),
                                "paidMillion" to 0.0,
                                "dueDaysOffset" to entry.dueDaysOffset,
                                "status" to status,
                                "provenance" to "${preview.sourceType}: ${preview.fileName}".take(120),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }
                    "INVENTORY" -> {
                        val ref = uRef.collection("inventory_items").document(newDocId)
                        docPath = ref.path
                        val cogs = if (entry.annualCogsMillion > 0.0) entry.annualCogsMillion else entry.amountMillion * 4.0
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "skuCode" to entry.referenceNo.trim().take(60).ifBlank { "SKU-001" },
                                "name" to entry.counterparty.trim().take(120).ifBlank { "Imported SKU" },
                                "category" to entry.category.trim().take(80).ifBlank { "General" },
                                "quantityUnits" to entry.quantityUnits.coerceAtLeast(1L),
                                "valueMillion" to entry.amountMillion.coerceAtLeast(0.0),
                                "daysInStock" to entry.daysInStock.coerceAtLeast(0L),
                                "annualCogsMillion" to cogs.coerceAtLeast(0.0),
                                "slowMoving" to (entry.daysInStock > 60L),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }
                    "CASH" -> {
                        val ref = uRef.collection("bank_transactions").document(newDocId)
                        docPath = ref.path
                        val dir = if (entry.direction == "OUTFLOW") "OUTFLOW" else "INFLOW"
                        val txCat = entry.category.uppercase().let {
                            if (it in allowedTxCategories) it else if (dir == "INFLOW") "AR_COLLECTION" else "OPERATING_EXPENSE"
                        }
                        val delta = if (dir == "INFLOW") entry.amountMillion else -entry.amountMillion
                        runningCashBalance = (runningCashBalance + delta).coerceAtLeast(0.0)
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "accountId" to (cashAccountId ?: "acc_imp_main"),
                                "counterparty" to entry.counterparty.trim().take(120).ifBlank { "Bank Entry" },
                                "direction" to dir,
                                "amountMillion" to entry.amountMillion.coerceAtLeast(0.1),
                                "category" to txCat,
                                "reconciled" to true,
                                "txDateMillis" to System.currentTimeMillis(),
                                "note" to entry.summary.take(300),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }
                    else -> {
                        val ref = uRef.collection("loans").document(newDocId)
                        docPath = ref.path
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "lenderName" to entry.counterparty.trim().take(100).ifBlank { "Bank Lender" },
                                "facilityType" to "WORKING_CAPITAL",
                                "principalMillion" to entry.amountMillion.coerceAtLeast(0.1),
                                "outstandingMillion" to entry.amountMillion.coerceAtLeast(0.1),
                                "annualInterestRatePct" to entry.interestRatePct.coerceIn(0.0, 100.0),
                                "monthlyPaymentMillion" to (if (entry.monthlyPaymentMillion > 0.0) entry.monthlyPaymentMillion else entry.amountMillion * 0.03),
                                "nextDueDays" to entry.dueDaysOffset.coerceAtLeast(1L),
                                "status" to "ACTIVE",
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }
                }
            }

            if (hasCashEntry && cashAccountId != null) {
                val accRef = uRef.collection("bank_accounts").document(cashAccountId)
                if (existingPrimaryAcc == null) {
                    batch.set(
                        accRef,
                        mapOf(
                            "userId" to uid,
                            "bankName" to "Imported Primary Bank",
                            "accountNumberMasked" to "**** 0001",
                            "balanceMillion" to runningCashBalance,
                            "accountType" to "CHECKING",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                } else {
                    batch.update(
                        accRef,
                        mapOf(
                            "balanceMillion" to runningCashBalance,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
            }

            val totalAmount = if (chosen.isNotEmpty()) {
                chosen.sumOf { it.amountMillion }
            } else {
                chosenReports.maxByOrNull { it.reportYear * 100 + it.reportMonth }?.let {
                    if (it.ytdRevenueMillion > 0.0) it.ytdRevenueMillion else it.monthlyRevenueMillion
                } ?: 0.0
            }
            val totalCommittedCount = chosen.size + chosenReports.size
            val primaryModule = if (chosen.isNotEmpty()) chosen.first().targetModule else "REPORT"
            val evtType = if (chosen.isEmpty() && chosenReports.isNotEmpty()) "REPORT_COMMIT" else "BATCH_IMPORT"
            val evtId = "evt_imp_${UUID.randomUUID().toString().replace("-", "").take(10)}"
            batch.set(
                uRef.collection("financial_events").document(evtId),
                mapOf(
                    "userId" to uid,
                    "eventType" to evtType,
                    "targetModule" to primaryModule,
                    "title" to "Imported ${chosenReports.size} P&L + ${chosen.size} ledger (${preview.fileName})".take(140),
                    "amountMillion" to totalAmount,
                    "provenance" to preview.sourceType,
                    "actorEmail" to email,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )

            val logId = "log_imp_${UUID.randomUUID().toString().replace("-", "").take(10)}"
            batch.set(
                uRef.collection("audit_logs").document(logId),
                mapOf(
                    "userId" to uid,
                    "action" to "BATCH_IMPORTED",
                    "entityType" to "FinancialEvent",
                    "entityId" to evtId,
                    "summary" to "Committed ${chosenReports.size} Monthly/YTD P&L & ${chosen.size} ledger items from ${preview.fileName.take(70)}",
                    "actorUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )

            batch.commit().await()
            Result.success(totalCommittedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
