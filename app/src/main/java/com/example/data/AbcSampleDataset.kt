package com.example.data

/**
 * Pre-built, deterministic starter financial dataset ("ABC Distribution") stored locally
 * inside the application so users can clear their workspace for real data imports or
 * restore the reference SME case study at any time.
 */
object AbcSampleDataset {

    const val COMPANY_NAME = "ABC Distribution"
    const val INDUSTRY = "Distribution & FMCG"
    const val CURRENCY = "VND"
    const val ANNUAL_REVENUE_MILLION = 60000.0
    const val GROSS_MARGIN_PCT = 18.0
    const val EBITDA_MILLION = 4200.0

    data class SampleAccount(
        val id: String,
        val bankName: String,
        val accountNumberMasked: String,
        val balanceMillion: Double,
        val accountType: String,
    )

    data class SampleTransaction(
        val id: String,
        val accountId: String,
        val counterparty: String,
        val direction: String,
        val amountMillion: Double,
        val category: String,
        val reconciled: Boolean,
        val daysAgo: Long,
        val note: String,
    )

    data class SampleInvoiceBill(
        val id: String,
        val ledgerType: String,
        val counterparty: String,
        val referenceNo: String,
        val totalMillion: Double,
        val paidMillion: Double,
        val dueDaysOffset: Long,
        val status: String,
    )

    data class SampleInventoryItem(
        val id: String,
        val skuCode: String,
        val name: String,
        val category: String,
        val quantityUnits: Long,
        val valueMillion: Double,
        val daysInStock: Long,
        val annualCogsMillion: Double,
        val slowMoving: Boolean,
    )

    data class SampleLoan(
        val id: String,
        val lenderName: String,
        val facilityType: String,
        val principalMillion: Double,
        val outstandingMillion: Double,
        val annualInterestRatePct: Double,
        val monthlyPaymentMillion: Double,
        val nextDueDays: Long,
        val status: String,
    )

    data class SampleProposal(
        val id: String,
        val sourceType: String,
        val targetModule: String,
        val direction: String,
        val counterparty: String,
        val referenceNo: String,
        val amountMillion: Double,
        val dueDaysOffset: Long,
        val summary: String,
        val aiConfidence: Double,
        val validationStatus: String,
        val validationNotes: String,
    )

    val bankAccounts = listOf(
        SampleAccount("acc_vcb", "Vietcombank SME", "**** 8821", 1650.0, "CHECKING"),
        SampleAccount("acc_tcb", "Techcombank Reserve", "**** 3104", 850.0, "RESERVE"),
    )

    val bankTransactions = listOf(
        SampleTransaction(
            id = "tx_1",
            accountId = "acc_vcb",
            counterparty = "WinCommerce North",
            direction = "INFLOW",
            amountMillion = 400.0,
            category = "AR_COLLECTION",
            reconciled = true,
            daysAgo = 2L,
            note = "Partial settlement INV-2026-119",
        ),
        SampleTransaction(
            id = "tx_2",
            accountId = "acc_vcb",
            counterparty = "BIDV Debt Service",
            direction = "OUTFLOW",
            amountMillion = 190.0,
            category = "LOAN_SERVICE",
            reconciled = true,
            daysAgo = 4L,
            note = "Monthly working capital interest & principal",
        ),
        SampleTransaction(
            id = "tx_3",
            accountId = "acc_vcb",
            counterparty = "Mega Market Vietnam",
            direction = "INFLOW",
            amountMillion = 720.0,
            category = "AR_COLLECTION",
            reconciled = true,
            daysAgo = 6L,
            note = "Q4 distributor batch payment",
        ),
        SampleTransaction(
            id = "tx_4",
            accountId = "acc_tcb",
            counterparty = "Logistics Cold-Chain VN",
            direction = "OUTFLOW",
            amountMillion = 145.0,
            category = "OPERATING_EXPENSE",
            reconciled = false,
            daysAgo = 1L,
            note = "Pending freight invoice match",
        ),
    )

    val invoicesBills = listOf(
        SampleInvoiceBill("ar_1", "AR", "Saigon Co.op Distribution", "INV-2026-104", 2800.0, 0.0, -42L, "OVERDUE"),
        SampleInvoiceBill("ar_2", "AR", "WinCommerce North", "INV-2026-119", 2200.0, 400.0, -18L, "OVERDUE"),
        SampleInvoiceBill("ar_3", "AR", "Bach Hoa Xanh Logistics", "INV-2026-132", 1900.0, 0.0, 14L, "OPEN"),
        SampleInvoiceBill("ar_4", "AR", "Mega Market Vietnam", "INV-2026-141", 1500.0, 0.0, 25L, "OPEN"),
        SampleInvoiceBill("ap_1", "AP", "Vinamilk Wholesale Supply", "BILL-2026-088", 3100.0, 0.0, 12L, "OPEN"),
        SampleInvoiceBill("ap_2", "AP", "Masan Consumer Trading", "BILL-2026-094", 2400.0, 0.0, 22L, "OPEN"),
        SampleInvoiceBill("ap_3", "AP", "Suntory PepsiCo VN", "BILL-2026-102", 1500.0, 0.0, -9L, "OVERDUE"),
    )

    val inventoryItems = listOf(
        SampleInventoryItem("sku_1", "FMCG-BEV-01", "Beverage Cartons 24x330ml", "Beverages", 14500L, 3600.0, 78L, 16800.0, true),
        SampleInventoryItem("sku_2", "FMCG-DRY-02", "Packaged Dry Foods & Noodles", "Dry Foods", 22000L, 3400.0, 42L, 21400.0, false),
        SampleInventoryItem("sku_3", "FMCG-HPC-03", "Home & Personal Care Cases", "HPC", 9200L, 3000.0, 64L, 11000.0, true),
    )

    val loans = listOf(
        SampleLoan("loan_1", "BIDV Working Capital", "WORKING_CAPITAL", 5000.0, 5000.0, 8.8, 190.0, 11L, "ACTIVE"),
        SampleLoan("loan_2", "VPBank Warehouse Term", "TERM_LOAN", 3600.0, 3000.0, 9.6, 145.0, 19L, "ACTIVE"),
    )

    val starterProposals = listOf(
        SampleProposal(
            id = "prop_seed_1",
            sourceType = "PHOTO_SCAN",
            targetModule = "AR",
            direction = "INFLOW",
            counterparty = "AEON Mall Vietnam",
            referenceNo = "INV-2026-155",
            amountMillion = 650.0,
            dueDaysOffset = 30L,
            summary = "Hóa đơn bán hàng lô FMCG / December FMCG retail supply invoice",
            aiConfidence = 0.96,
            validationStatus = "VALID",
            validationNotes = "Tax ID & 10% VAT verified against customer registry.",
        ),
        SampleProposal(
            id = "prop_seed_2",
            sourceType = "CSV_IMPORT",
            targetModule = "AP",
            direction = "OUTFLOW",
            counterparty = "Unilever Vietnam",
            referenceNo = "BILL-2026-117",
            amountMillion = 420.0,
            dueDaysOffset = 15L,
            summary = "Nhập hàng chăm sóc cá nhân / Personal care restock payable",
            aiConfidence = 0.89,
            validationStatus = "WARNING",
            validationNotes = "Due in 15 days — overlaps BIDV monthly installment window.",
        ),
    )

    data class SampleMonthlyReport(
        val id: String,
        val year: Long,
        val month: Long,
        val periodKey: String,
        val monthlyRevenueMillion: Double,
        val monthlyCogsMillion: Double,
        val monthlyGrossProfitMillion: Double,
        val monthlyGrossMarginPct: Double,
        val monthlyOpexMillion: Double,
        val monthlyEbitdaMillion: Double,
        val monthlyNetProfitMillion: Double,
        val ytdRevenueMillion: Double,
        val ytdGrossProfitMillion: Double,
        val ytdGrossMarginPct: Double,
        val ytdEbitdaMillion: Double,
        val ytdNetProfitMillion: Double,
    )

    val monthlyReports: List<SampleMonthlyReport> = run {
        val monthlyRevenues = listOf(
            4800.0, 4200.0, 4700.0, 4900.0, 5000.0, 5100.0,
            5000.0, 5100.0, 5200.0, 5200.0, 5300.0, 5500.0
        ) // Sum = 60,000M VND
        var ytdRev = 0.0
        var ytdGp = 0.0
        var ytdEbitda = 0.0
        var ytdNet = 0.0
        monthlyRevenues.mapIndexed { idx, rev ->
            val month = (idx + 1).toLong()
            val gp = rev * 0.18
            val cogs = rev - gp
            val ebitda = rev * 0.07 // Sum = 4,200M VND
            val opex = gp - ebitda
            val netProfit = rev * 0.045
            ytdRev += rev
            ytdGp += gp
            ytdEbitda += ebitda
            ytdNet += netProfit
            SampleMonthlyReport(
                id = "pnl_2026_${month.toString().padStart(2, '0')}",
                year = 2026L,
                month = month,
                periodKey = "2026-${month.toString().padStart(2, '0')}",
                monthlyRevenueMillion = rev,
                monthlyCogsMillion = cogs,
                monthlyGrossProfitMillion = gp,
                monthlyGrossMarginPct = 18.0,
                monthlyOpexMillion = opex,
                monthlyEbitdaMillion = ebitda,
                monthlyNetProfitMillion = netProfit,
                ytdRevenueMillion = ytdRev,
                ytdGrossProfitMillion = ytdGp,
                ytdGrossMarginPct = 18.0,
                ytdEbitdaMillion = ytdEbitda,
                ytdNetProfitMillion = ytdNet,
            )
        }
    }
}

