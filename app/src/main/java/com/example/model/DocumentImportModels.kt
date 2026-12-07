package com.example.model

data class ImportedFinancialReportUpdate(
    val companyName: String = "",
    val annualRevenueMillion: Double? = null,
    val grossMarginPct: Double? = null,
    val ebitdaMillion: Double? = null,
)

data class ImportedMonthlyReport(
    val id: String,
    val reportYear: Int,
    val reportMonth: Int,
    val monthlyRevenueMillion: Double = 0.0,
    val monthlyCogsMillion: Double = 0.0,
    val monthlyGrossProfitMillion: Double = 0.0,
    val monthlyGrossMarginPct: Double = 0.0,
    val monthlyOpexMillion: Double = 0.0,
    val monthlyEbitdaMillion: Double = 0.0,
    val monthlyNetProfitMillion: Double = 0.0,
    val hasExplicitYtd: Boolean = false,
    val ytdRevenueMillion: Double = 0.0,
    val ytdGrossProfitMillion: Double = 0.0,
    val ytdGrossMarginPct: Double = 0.0,
    val ytdEbitdaMillion: Double = 0.0,
    val ytdNetProfitMillion: Double = 0.0,
    val validationNotes: String = "",
)

data class ImportedLedgerEntry(
    val id: String,
    val targetModule: String, // CASH, AR, AP, INVENTORY, DEBT
    val direction: String, // INFLOW, OUTFLOW, ASSET, LIABILITY
    val counterparty: String,
    val referenceNo: String,
    val amountMillion: Double,
    val dueDaysOffset: Long = 30L,
    val quantityUnits: Long = 0L,
    val daysInStock: Long = 30L,
    val annualCogsMillion: Double = 0.0,
    val category: String = "General",
    val interestRatePct: Double = 9.0,
    val monthlyPaymentMillion: Double = 0.0,
    val summary: String = "",
    val aiConfidence: Double = 0.9,
    val validationStatus: String = "VALID", // VALID, WARNING, FLAGGED
    val validationNotes: String = "",
)

data class FinancialImportPreview(
    val fileName: String,
    val sourceType: String, // PDF_IMPORT, XLSX_IMPORT, CSV_IMPORT
    val summaryNotes: String,
    val reportUpdate: ImportedFinancialReportUpdate?,
    val monthlyReports: List<ImportedMonthlyReport> = emptyList(),
    val entries: List<ImportedLedgerEntry>,
)
