package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CompanyProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyName: String = "",
    val industry: String = "",
    val currency: String = "VND",
    val annualRevenueMillion: Double = 0.0,
    val grossMarginPct: Double = 0.0,
    val ebitdaMillion: Double = 0.0,
    val seeded: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BankAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val bankName: String = "",
    val accountNumberMasked: String = "",
    val balanceMillion: Double = 0.0,
    val accountType: String = "CHECKING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BankTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val accountId: String = "",
    val counterparty: String = "",
    val direction: String = "INFLOW",
    val amountMillion: Double = 0.0,
    val category: String = "OTHER",
    val reconciled: Boolean = false,
    val txDateMillis: Long = 0L,
    val note: String? = null,
    val eventId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class InvoiceBill(
    @DocumentId val id: String = "",
    val userId: String = "",
    val ledgerType: String = "AR", // AR or AP
    val counterparty: String = "",
    val referenceNo: String = "",
    val totalMillion: Double = 0.0,
    val paidMillion: Double = 0.0,
    val dueDaysOffset: Long = 0L, // negative = overdue days
    val status: String = "OPEN", // OPEN, PARTIAL, PAID, OVERDUE
    val provenance: String = "Manual",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val outstandingMillion: Double
        get() = (totalMillion - paidMillion).coerceAtLeast(0.0)
}

@Keep
@IgnoreExtraProperties
data class InventoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val skuCode: String = "",
    val name: String = "",
    val category: String = "",
    val quantityUnits: Long = 0L,
    val valueMillion: Double = 0.0,
    val daysInStock: Long = 0L,
    val annualCogsMillion: Double = 0.0,
    val slowMoving: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class LoanFacility(
    @DocumentId val id: String = "",
    val userId: String = "",
    val lenderName: String = "",
    val facilityType: String = "WORKING_CAPITAL",
    val principalMillion: Double = 0.0,
    val outstandingMillion: Double = 0.0,
    val annualInterestRatePct: Double = 0.0,
    val monthlyPaymentMillion: Double = 0.0,
    val nextDueDays: Long = 0L,
    val status: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class InboxProposal(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sourceType: String = "MANUAL_DRAFT",
    val targetModule: String = "AP",
    val direction: String = "OUTFLOW",
    val counterparty: String = "",
    val referenceNo: String = "",
    val amountMillion: Double = 0.0,
    val dueDaysOffset: Long = 30L,
    val summary: String = "",
    val aiConfidence: Double = 0.9,
    val validationStatus: String = "VALID",
    val validationNotes: String = "",
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FinancialEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val eventType: String = "CASH_TX_COMMIT",
    val targetModule: String = "CASH",
    val title: String = "",
    val amountMillion: Double = 0.0,
    val sourceProposalId: String? = null,
    val provenance: String = "",
    val actorEmail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val action: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val summary: String = "",
    val actorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MonthlyFinancialReport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val reportYear: Long = 2026L,
    val reportMonth: Long = 1L,
    val periodKey: String = "2026-01",
    val monthlyRevenueMillion: Double = 0.0,
    val monthlyCogsMillion: Double = 0.0,
    val monthlyGrossProfitMillion: Double = 0.0,
    val monthlyGrossMarginPct: Double = 0.0,
    val monthlyOpexMillion: Double = 0.0,
    val monthlyEbitdaMillion: Double = 0.0,
    val monthlyNetProfitMillion: Double = 0.0,
    val ytdRevenueMillion: Double = 0.0,
    val ytdGrossProfitMillion: Double = 0.0,
    val ytdGrossMarginPct: Double = 0.0,
    val ytdEbitdaMillion: Double = 0.0,
    val ytdNetProfitMillion: Double = 0.0,
    val ytdSource: String = "COMPUTED", // EXTRACTED or COMPUTED
    val sourceFile: String = "",
    val provenance: String = "IMPORT",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

