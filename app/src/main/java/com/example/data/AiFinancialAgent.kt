package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.engine.RecommendationValidationEngine
import com.example.i18n.AppLanguage
import com.example.model.AiChatMessage
import com.example.model.BankAccount
import com.example.model.CfoFormulaItem
import com.example.model.CfoKpiItem
import com.example.model.DataProvenanceItem
import com.example.model.FinancialImportPreview
import com.example.model.FinancialMetrics
import com.example.model.GeminiModelTier
import com.example.model.GroundedWebSource
import com.example.model.ImportedFinancialReportUpdate
import com.example.model.ImportedLedgerEntry
import com.example.model.ImportedMonthlyReport
import com.example.model.InboxProposal
import com.example.model.InventoryClearanceItem
import com.example.model.InventoryItem
import com.example.model.InvoiceBill
import com.example.model.LoanFacility
import com.example.model.MonthlyFinancialReport
import com.example.model.StructuredAiCfoResponse
import com.example.model.ValidatedCfoRecommendation
import com.example.model.WeeklyCashRow
import java.util.Calendar
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

class AiQuotaExceededException(
    val failedModel: GeminiModelTier,
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

class AiFinancialAgent {

    private companion object {
        const val TAG = "AiFinancialAgent"
        val PRIMARY_MODEL = GeminiModelTier.GEMINI_4_HYDROGEN.modelId
        val MID_MODEL = GeminiModelTier.GEMINI_3_8_FLASH.modelId
        val FALLBACK_MODEL = GeminiModelTier.GEMINI_3_5_FLASH_LITE.modelId
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        const val SEARCH_PRIMARY_TIMEOUT_MS = 14_000L
        const val SEARCH_FALLBACK_TIMEOUT_MS = 18_000L
        const val REPAIR_TIMEOUT_MS = 20_000L

        val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }

    private val proposalSchema = Schema.obj(
        properties = mapOf(
            "targetModule" to Schema.enumeration(
                values = listOf("CASH", "AR", "AP", "INVENTORY", "DEBT"),
                description = "Target Financial OS module"
            ),
            "direction" to Schema.enumeration(
                values = listOf("INFLOW", "OUTFLOW", "ASSET", "LIABILITY"),
                description = "Cashflow or balance sheet direction"
            ),
            "counterparty" to Schema.string(description = "Customer, supplier, bank, or vendor name"),
            "referenceNo" to Schema.string(description = "Invoice, bill, SKU, or transaction reference code"),
            "amountMillion" to Schema.double(description = "Amount in Million VND (e.g., 450.0 for 450 million VND)"),
            "dueDaysOffset" to Schema.integer(description = "Days until due (positive) or days overdue (negative)"),
            "summary" to Schema.string(description = "Concise one-line business summary"),
            "aiConfidence" to Schema.double(description = "Extraction confidence between 0.0 and 1.0"),
            "validationStatus" to Schema.enumeration(
                values = listOf("VALID", "WARNING", "FLAGGED"),
                description = "Validation Agent check result"
            ),
            "validationNotes" to Schema.string(description = "Concise explanation of validation checks or risks")
        )
    )

    private val cfoRecommendationSchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(description = "Crisp executive headline without markdown symbols"),
            "executiveSummary" to Schema.string(description = "Concise 2-3 sentence executive summary without markdown or LaTeX"),
            "targetCashMillion" to Schema.double(description = "Target cash to release or raise in Million VND (0.0 if purely diagnostic)"),
            "horizonLabel" to Schema.string(description = "Time horizon e.g. '60 Days (Weeks 1-8)'"),
            "kpiHighlights" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "label" to Schema.string(description = "Short metric label"),
                        "valueText" to Schema.string(description = "Formatted value e.g. '2,000 tr' or '80 ngày'"),
                        "tone" to Schema.enumeration(
                            values = listOf("POSITIVE", "WARNING", "CRITICAL", "INFO", "NEUTRAL"),
                            description = "Visual semantic tone"
                        )
                    )
                ),
                description = "3 to 4 executive KPI highlights"
            ),
            "formulas" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Formula name e.g. Cash Conversion Cycle"),
                        "expression" to Schema.string(description = "Clean math using Unicode operators (→ × ÷ − =), NO LaTeX or $"),
                        "result" to Schema.string(description = "Evaluated formula result")
                    )
                ),
                description = "Key financial formulas backing the recommendation"
            ),
            "inventoryClearance" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "skuOrGroup" to Schema.string(description = "SKU code or inventory group name"),
                        "bookValueReleasedMillion" to Schema.double(description = "Inventory book value released in Million VND"),
                        "discountPct" to Schema.double(description = "Clearance discount percentage (0.0 to 90.0)"),
                        "sellingAndTaxCostMillion" to Schema.double(description = "Direct selling, promo, or tax costs in Million VND"),
                        "salesProceedsMillion" to Schema.double(description = "Net proceeds = book * (1 - discount/100) - sellingCost"),
                        "cashCollectedMillion" to Schema.double(description = "Cash already collected today (0.0 for future sales)"),
                        "grossProfitLossMillion" to Schema.double(description = "salesProceedsMillion - bookValueReleasedMillion"),
                        "paymentTermNote" to Schema.string(description = "Buyer payment terms & settlement timing")
                    )
                ),
                description = "Clearance economics separating book value released from net cash proceeds"
            ),
            "weeklySchedule" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "weekLabel" to Schema.string(description = "Week window e.g. 'Tuần 1-2' or 'Week 1-2'"),
                        "sourceEntity" to Schema.string(description = "Real counterparty invoice or SKU from Financial Engine"),
                        "sourceCategory" to Schema.enumeration(
                            values = listOf("AR", "INVENTORY", "AP", "FINANCING"),
                            description = "Capital release source category"
                        ),
                        "bookReleaseMillion" to Schema.double(description = "Asset book value reduced in Million VND"),
                        "expectedCashMillion" to Schema.double(description = "Projected net cash inflow in Million VND"),
                        "cashCollectedMillion" to Schema.double(description = "Actual realized cash collected so far (0.0 for future plans)"),
                        "note" to Schema.string(description = "Concrete collection or liquidation action")
                    )
                ),
                description = "Week-by-week cashflow plan whose expectedCashMillion sums exactly to targetCashMillion"
            ),
            "assumptions" to Schema.array(
                items = Schema.string(description = "Explicit assumption with percentage, days, or counterparty condition"),
                description = "Explicit modeling assumptions"
            ),
            "dataSources" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "sourceName" to Schema.string(description = "Source module e.g. AR Ledger, Inventory Ledger, Debt Schedule"),
                        "metricOrRecord" to Schema.string(description = "Specific record IDs or metrics used"),
                        "confidencePct" to Schema.integer(description = "Confidence score 0 to 100")
                    )
                ),
                description = "Data provenance table"
            ),
            "missingDataRequests" to Schema.array(
                items = Schema.string(description = "Specific missing business input to confirm rather than guessing"),
                description = "Data gaps requiring user confirmation"
            ),
            "regulatoryNotes" to Schema.array(
                items = Schema.string(description = "Concise bullet linking current Vietnamese circulars, tax/credit policies, or market forecasts to this SME's financials"),
                description = "Regulatory, tax circular, and market forecast insights grounded via Google Search"
            ),
            "confidenceScore" to Schema.double(description = "Overall recommendation confidence from 0.0 to 1.0")
        )
    )

    private val financialImportSchema = Schema.obj(
        properties = mapOf(
            "summaryNotes" to Schema.string(description = "Brief summary of what was extracted from the document or spreadsheet"),
            "hasReportUpdate" to Schema.boolean(description = "True if file includes company Income Statement / P&L metrics"),
            "companyName" to Schema.string(description = "Company name if present, else empty string"),
            "annualRevenueMillion" to Schema.double(description = "Annualized revenue in Million VND, or 0.0 if absent"),
            "grossMarginPct" to Schema.double(description = "Gross margin % (0 to 100), or -1.0 if absent"),
            "ebitdaMillion" to Schema.double(description = "Annualized EBITDA in Million VND, or -999999.0 if absent"),
            "monthlyReports" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "reportYear" to Schema.integer(description = "4-digit fiscal year e.g. 2026"),
                        "reportMonth" to Schema.integer(description = "Fiscal month 1..12"),
                        "monthlyRevenueMillion" to Schema.double(description = "Revenue for that single month in Million VND, or 0.0 if only YTD is reported"),
                        "monthlyCogsMillion" to Schema.double(description = "COGS for that single month in Million VND, or 0.0"),
                        "monthlyGrossProfitMillion" to Schema.double(description = "Gross profit for that month in Million VND, or 0.0"),
                        "monthlyGrossMarginPct" to Schema.double(description = "Gross margin % (0..100) for that month"),
                        "monthlyOpexMillion" to Schema.double(description = "Operating expenses (SG&A) for that month in Million VND, or 0.0"),
                        "monthlyEbitdaMillion" to Schema.double(description = "EBITDA for that month in Million VND"),
                        "monthlyNetProfitMillion" to Schema.double(description = "Net profit after/before tax for that month in Million VND"),
                        "hasExplicitYtd" to Schema.boolean(description = "True if document explicitly contains a Year-To-Date / Lũy kế từ đầu năm column for this period"),
                        "ytdRevenueMillion" to Schema.double(description = "YTD cumulative revenue in Million VND if explicitly present, else 0.0"),
                        "ytdGrossProfitMillion" to Schema.double(description = "YTD cumulative gross profit in Million VND if explicitly present, else 0.0"),
                        "ytdGrossMarginPct" to Schema.double(description = "YTD gross margin % (0..100) if present, else 0.0"),
                        "ytdEbitdaMillion" to Schema.double(description = "YTD cumulative EBITDA in Million VND if present, else 0.0"),
                        "ytdNetProfitMillion" to Schema.double(description = "YTD cumulative net profit in Million VND if present, else 0.0"),
                        "validationNotes" to Schema.string(description = "Source period note or discrepancy check")
                    )
                ),
                description = "Monthly and YTD cumulative P&L periods extracted from the report (1..12 rows)"
            ),
            "entries" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "targetModule" to Schema.enumeration(
                            values = listOf("CASH", "AR", "AP", "INVENTORY", "DEBT"),
                            description = "Financial OS module"
                        ),
                        "direction" to Schema.enumeration(
                            values = listOf("INFLOW", "OUTFLOW", "ASSET", "LIABILITY"),
                            description = "Cashflow or balance sheet direction"
                        ),
                        "counterparty" to Schema.string(description = "Customer, supplier, bank, lender, or SKU name"),
                        "referenceNo" to Schema.string(description = "Invoice no, bill no, SKU code, or account ref"),
                        "amountMillion" to Schema.double(description = "Amount or book value in Million VND"),
                        "dueDaysOffset" to Schema.integer(description = "Days until due (positive) or overdue (negative)"),
                        "quantityUnits" to Schema.integer(description = "Quantity in units for INVENTORY, else 0"),
                        "daysInStock" to Schema.integer(description = "Age in days for INVENTORY, else 30"),
                        "annualCogsMillion" to Schema.double(description = "Annual COGS in Million VND for INVENTORY, else 0.0"),
                        "category" to Schema.string(description = "Product category or bank tx category"),
                        "interestRatePct" to Schema.double(description = "Annual interest rate % for DEBT, else 0.0"),
                        "monthlyPaymentMillion" to Schema.double(description = "Monthly installment in Million VND for DEBT, else 0.0"),
                        "summary" to Schema.string(description = "Concise one-line description"),
                        "aiConfidence" to Schema.double(description = "Confidence 0.0 to 1.0"),
                        "validationStatus" to Schema.enumeration(
                            values = listOf("VALID", "WARNING", "FLAGGED"),
                            description = "Data validation result"
                        ),
                        "validationNotes" to Schema.string(description = "Validation observation or discrepancy")
                    )
                ),
                description = "Extracted AR, AP, Inventory, Cash, or Debt entries (up to 40)"
            )
        )
    )

    private fun extractionConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = proposalSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun batchImportConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = financialImportSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun structuredCfoConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = cfoRecommendationSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryExtractionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = extractionConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackExtractionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = extractionConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val batchImportSystemInstruction = """
        You are the Financial OS Multi-Document Ingestion & Validation Agent for Vietnamese SMEs.
        Inspect uploaded financial reports (Income Statement / BCKQKD / P&L / Balance Sheet), AR aging tables, AP payable schedules, inventory stock sheets, bank statements, or loan schedules.
        CONVERSION RULES:
        - Convert EVERY monetary value into Million VND (1,000,000 VND = 1.0; 1.5 tỷ = 1500.0; 450,000,000 VND = 450.0).
        - MONTHLY & YEAR-TO-DATE (LŨY KẾ NĂM) P&L EXTRACTION:
          * Whenever the document has Income Statement / P&L / KQKD data (for 1 month, multiple months, or year-to-date), populate monthlyReports[] with one item per month (reportYear, reportMonth 1..12).
          * Carefully separate "Trong kỳ / Tháng này" (monthlyRevenueMillion, monthlyCogsMillion, monthlyGrossProfitMillion, monthlyOpexMillion, monthlyEbitdaMillion, monthlyNetProfitMillion) from "Lũy kế từ đầu năm / YTD" (set hasExplicitYtd = true and populate ytdRevenueMillion, ytdGrossProfitMillion, ytdGrossMarginPct, ytdEbitdaMillion, ytdNetProfitMillion).
          * If the document only reports monthly columns without a YTD column, set hasExplicitYtd = false and 0.0 for YTD fields (Financial OS will compute YTD cumulatively).
          * Infer reportYear and reportMonth from report headers, table columns, or the file name when possible.
        - Also set hasReportUpdate = true and populate annualRevenueMillion, grossMarginPct, ebitdaMillion if overall P&L metrics are present (else 0.0 / -1.0 / -999999.0).
        - Classify each ledger line accurately:
          * Customer receivables / invoices -> targetModule = "AR", direction = "INFLOW"
          * Supplier payables / vendor bills -> targetModule = "AP", direction = "OUTFLOW"
          * Inventory SKUs / stock valuation -> targetModule = "INVENTORY", direction = "ASSET"
          * Bank balances / cash inflows/outflows -> targetModule = "CASH", direction = "INFLOW" or "OUTFLOW"
          * Bank loans / credit facilities -> targetModule = "DEBT", direction = "LIABILITY"
        - Never invent numbers that are not in the document. Flag incomplete or ambiguous lines with validationStatus = "WARNING" or "FLAGGED".
    """.trimIndent()

    private val primaryBatchImportModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = batchImportConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(batchImportSystemInstruction) }
        )
    }

    private val fallbackBatchImportModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = batchImportConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content { text(batchImportSystemInstruction) }
        )
    }

    private fun searchGroundedConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val regulatorySearchSystemInstruction = """
        You are the Regulatory & Market Intelligence Researcher for Financial OS (Vietnamese SMEs).
        Use Google Search to retrieve verified, up-to-date facts from authoritative sources (Bộ Tài chính / mof.gov.vn, Ngân hàng Nhà nước / sbv.gov.vn, Tổng cục Thuế / gdt.gov.vn, Chính phủ / chinhphu.vn, Thư viện Pháp luật, VnEconomy, CafeF, Reuters/Bloomberg).
        Cover when relevant to the SME's question and industry:
        - Vietnamese accounting & e-invoice circulars/decrees (e.g., Thông tư 200/2014/TT-BTC, Thông tư 133/2016/TT-BTC, Thông tư 99/2025/TT-BTC, Nghị định 123/2020/NĐ-CP & 70/2025/NĐ-CP, Thông tư 32/2025/TT-BTC).
        - Corporate tax & interest deductibility rules (VAT reduction resolutions, CIT / thuế TNDN, Nghị định 132/2020/NĐ-CP & Nghị định 20/2025/NĐ-CP 30% EBITDA cap).
        - SBV monetary policy, SME VND lending rates, credit growth limits, FX, and Vietnam sector/FMCG market outlook.
        STRICT RULES:
        - Provide a crisp, high-signal 3-to-5 bullet summary without raw markdown (#, ##, ###, **) or LaTeX ($).
        - Cite exact circular/decree numbers, dates, or benchmark figures found in search results. Never fabricate circular numbers or statistics.
    """.trimIndent()

    private val regulatorySearchSystemInstructionVi = """
        Bạn là Chuyên viên Nghiên cứu Pháp lý, Thông tư & Thị trường của Financial OS dành cho doanh nghiệp SME Việt Nam.
        Sử dụng Google Search để tra cứu thông tin xác thực, cập nhật từ các nguồn uy tín (Bộ Tài chính mof.gov.vn, Ngân hàng Nhà nước sbv.gov.vn, Cục Thuế gdt.gov.vn, Cổng Thông tin Chính phủ chinhphu.vn, Thư viện Pháp luật, VnEconomy, CafeF).
        Trọng tâm tra cứu theo câu hỏi và ngành nghề của doanh nghiệp:
        - Thông tư, nghị định kế toán & hóa đơn điện tử Việt Nam (Thông tư 200/2014/TT-BTC, Thông tư 133/2016/TT-BTC, Thông tư 99/2025/TT-BTC, Nghị định 123/2020/NĐ-CP & 70/2025/NĐ-CP, Thông tư 32/2025/TT-BTC).
        - Quy định thuế GTGT, thuế TNDN và khống chế chi phí lãi vay 30% EBITDA (Nghị định 132/2020/NĐ-CP, Nghị định 20/2025/NĐ-CP).
        - Chính sách tiền tệ NHNN, mặt bằng lãi suất cho vay SME bằng VND, tăng trưởng tín dụng và dự báo thị trường ngành hàng tiêu dùng/phân phối Việt Nam.
        QUY TẮC BẮT BUỘC:
        - Tóm tắt súc tích 3 đến 5 gạch đầu dòng, không dùng ký tự markdown (#, ##, ###, **) hoặc LaTeX ($).
        - Trích dẫn đúng số hiệu thông tư, nghị định hoặc số liệu thực tế từ kết quả tìm kiếm; tuyệt đối không tự bịa số văn bản.
        - NGÔN NGỮ: Viết 100% bằng tiếng Việt CÓ DẤU chuẩn Unicode UTF-8 (ví dụ: "Theo Thông tư 99/2025/TT-BTC, doanh nghiệp cần..."). Tuyệt đối không viết không dấu.
    """.trimIndent()

    private val primarySearchGroundedModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = searchGroundedConfig(ThinkingLevel.LOW),
            tools = listOf(Tool.googleSearch()),
            systemInstruction = content { text(regulatorySearchSystemInstruction) }
        )
    }

    private val midSearchGroundedModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MID_MODEL,
            generationConfig = searchGroundedConfig(ThinkingLevel.LOW),
            tools = listOf(Tool.googleSearch()),
            systemInstruction = content { text(regulatorySearchSystemInstruction) }
        )
    }

    private val fallbackSearchGroundedModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = searchGroundedConfig(ThinkingLevel.MINIMAL),
            tools = listOf(Tool.googleSearch()),
            systemInstruction = content { text(regulatorySearchSystemInstruction) }
        )
    }

    private val primarySearchGroundedModelVi by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = searchGroundedConfig(ThinkingLevel.LOW),
            tools = listOf(Tool.googleSearch()),
            systemInstruction = content { text(regulatorySearchSystemInstructionVi) }
        )
    }

    private val midSearchGroundedModelVi by lazy {
        Firebase.ai.generativeModel(
            modelName = MID_MODEL,
            generationConfig = searchGroundedConfig(ThinkingLevel.LOW),
            tools = listOf(Tool.googleSearch()),
            systemInstruction = content { text(regulatorySearchSystemInstructionVi) }
        )
    }

    private val fallbackSearchGroundedModelVi by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = searchGroundedConfig(ThinkingLevel.MINIMAL),
            tools = listOf(Tool.googleSearch()),
            systemInstruction = content { text(regulatorySearchSystemInstructionVi) }
        )
    }

    private fun searchGroundedModelFor(tier: GeminiModelTier, lang: AppLanguage): GenerativeModel =
        if (lang == AppLanguage.VI) {
            when (tier) {
                GeminiModelTier.GEMINI_4_HYDROGEN -> primarySearchGroundedModelVi
                GeminiModelTier.GEMINI_3_8_FLASH -> midSearchGroundedModelVi
                GeminiModelTier.GEMINI_3_5_FLASH_LITE -> fallbackSearchGroundedModelVi
            }
        } else {
            when (tier) {
                GeminiModelTier.GEMINI_4_HYDROGEN -> primarySearchGroundedModel
                GeminiModelTier.GEMINI_3_8_FLASH -> midSearchGroundedModel
                GeminiModelTier.GEMINI_3_5_FLASH_LITE -> fallbackSearchGroundedModel
            }
        }

    private val cfoSystemInstructionText = """
        You are the AI CFO of Financial OS for Vietnamese SMEs.
        Architecture pipeline: Financial Engine -> Regulatory/Market Search Grounding -> AI CFO Agent -> Recommendation Validation Engine.
        STRICT MATHEMATICAL & GOVERNANCE RULES:
        1. Target vs Allocation Match: If the user asks for a cash target (e.g. 2 tỷ = 2000M VND), set targetCashMillion = 2000.0 and ensure the SUM of weeklySchedule[].expectedCashMillion equals targetCashMillion exactly (within 1M). Leave ZERO unallocated gap.
        2. Inventory Book Value vs Cash Proceeds: NEVER equate inventory book value released with cash collected when there is a discount or selling cost. Always compute: salesProceedsMillion = bookValueReleasedMillion * (1 - discountPct / 100) - sellingAndTaxCostMillion, and grossProfitLossMillion = salesProceedsMillion - bookValueReleasedMillion. Note: if 800M inventory is cleared at 15% discount, cash proceeds are only 680M (not 800M), so you must release higher book value or allocate extra AR collection to reach a 2000M cash target.
        3. Realized vs Expected Cash: Future planned collections/sales have cashCollectedMillion = 0.0 and place the projected amount in expectedCashMillion. Never mark future cash as already collected.
        4. Grounding & Weekly Timing: Cite actual customer AR invoices, AP bills, inventory SKUs, and loan facilities provided in the Financial Engine Ledger Context. Break actions down week by week. Integrate the retrieved Regulatory & Market Intelligence into regulatoryNotes[] and assumptions[] when relevant.
        5. Explicit Assumptions, Provenance & Missing Data: List every key assumption, populate dataSources with confidencePct, and if real-world details (e.g. confirmed buyer discount %, customer promise dates, bank covenant clauses) are missing, list them in missingDataRequests instead of fabricating facts.
        6. Formatting: NEVER output raw markdown (#, ##, ###, **) or LaTeX ($...$, \rightarrow). Use clean plain text and Unicode operators (→, ×, ÷, −, =) in formulas.
    """.trimIndent()

    private val cfoSystemInstructionVi = """
        Bạn là AI CFO (Giám đốc Tài chính AI) của hệ thống Financial OS dành cho doanh nghiệp SME Việt Nam.
        Quy trình xử lý: Financial Engine → Tra cứu Thông tư & Thị trường → AI CFO → Bộ kiểm định 6 quy tắc.

        QUY TẮC NGÔN NGỮ BẮT BUỘC (QUAN TRỌNG NHẤT):
        - MỌI chuỗi văn bản hiển thị trong JSON (`headline`, `executiveSummary`, `horizonLabel`, `kpiHighlights[].label`, `kpiHighlights[].valueText`, `formulas[].name`, `inventoryClearance[].paymentTermNote`, `weeklySchedule[].weekLabel`, `weeklySchedule[].note`, `assumptions[]`, `dataSources[].sourceName`, `missingDataRequests[]`, `regulatoryNotes[]`) BẮT BUỘC phải viết bằng TIẾNG VIỆT CÓ DẤU Unicode UTF-8 chuẩn xác 100%.
        - Ví dụ chuẩn định dạng tiếng Việt có dấu bắt buộc:
          * "headline": "Kế hoạch giải phóng 2 tỷ đồng tiền mặt trong 60 ngày"
          * "executiveSummary": "Ưu tiên thu hồi công nợ quá hạn và xả tồn kho chậm luân chuyển để bổ sung thanh khoản mà không phát sinh thêm nợ vay."
          * "horizonLabel": "60 ngày (Tuần 1–8)"
          * "weekLabel": "Tuần 1-2", "note": "Đôn đốc thu hồi 100% công nợ quá hạn từ khách hàng trọng điểm."
        - TUYỆT ĐỐI KHÔNG viết tiếng Việt không dấu (cấm viết "Ke hoach", "Thu hoi cong no", "Tien mat") và KHÔNG dùng markdown (#, ##, **) hay LaTeX ($). Dùng toán tử Unicode (→, ×, ÷, −, =).

        QUY TẮC TOÁN HỌC & KIỂM ĐỊNH 6 ĐIỀU KIỆN:
        1. Khớp mục tiêu tiền mặt: Nếu người dùng nêu mục tiêu tiền mặt (ví dụ 2 tỷ = 2000.0 triệu), đặt `targetCashMillion = 2000.0` và tổng `weeklySchedule[].expectedCashMillion` phải bằng đúng `targetCashMillion` (sai số tối đa 1 triệu).
        2. Tách biệt giá trị sổ sách và tiền thu thuần khi xả tồn kho: `salesProceedsMillion = bookValueReleasedMillion * (1 - discountPct / 100) - sellingAndTaxCostMillion`, và `grossProfitLossMillion = salesProceedsMillion - bookValueReleasedMillion`.
        3. Phân tách tiền đã thực thu và tiền dự kiến: Các khoản thu dự kiến trong tương lai đặt `cashCollectedMillion = 0.0` và ghi số tiền dự kiến vào `expectedCashMillion`.
        4. Bám sát sổ cái thực tế (khách hàng AR, nhà cung cấp AP, mã SKU tồn kho, hợp đồng vay) và chia rõ từng mốc tuần (`Tuần 1-2`, `Tuần 3-4`...).
        5. Nêu rõ giả định (`assumptions`), nguồn dữ liệu (`dataSources` kèm `confidencePct`), thông tư/thị trường liên quan (`regulatoryNotes`) và yêu cầu bổ sung dữ liệu còn thiếu (`missingDataRequests`) thay vì tự suy đoán.
    """.trimIndent()

    private val primaryStructuredCfoModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = structuredCfoConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(cfoSystemInstructionText) }
        )
    }

    private val midStructuredCfoModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MID_MODEL,
            generationConfig = structuredCfoConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(cfoSystemInstructionText) }
        )
    }

    private val fallbackStructuredCfoModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = structuredCfoConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content { text(cfoSystemInstructionText) }
        )
    }

    private val primaryStructuredCfoModelVi by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = structuredCfoConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(cfoSystemInstructionVi) }
        )
    }

    private val midStructuredCfoModelVi by lazy {
        Firebase.ai.generativeModel(
            modelName = MID_MODEL,
            generationConfig = structuredCfoConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(cfoSystemInstructionVi) }
        )
    }

    private val fallbackStructuredCfoModelVi by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = structuredCfoConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content { text(cfoSystemInstructionVi) }
        )
    }

    private fun structuredCfoModelFor(tier: GeminiModelTier, lang: AppLanguage): GenerativeModel =
        if (lang == AppLanguage.VI) {
            when (tier) {
                GeminiModelTier.GEMINI_4_HYDROGEN -> primaryStructuredCfoModelVi
                GeminiModelTier.GEMINI_3_8_FLASH -> midStructuredCfoModelVi
                GeminiModelTier.GEMINI_3_5_FLASH_LITE -> fallbackStructuredCfoModelVi
            }
        } else {
            when (tier) {
                GeminiModelTier.GEMINI_4_HYDROGEN -> primaryStructuredCfoModel
                GeminiModelTier.GEMINI_3_8_FLASH -> midStructuredCfoModel
                GeminiModelTier.GEMINI_3_5_FLASH_LITE -> fallbackStructuredCfoModel
            }
        }

    fun isQuotaLimitError(e: Throwable): Boolean {
        if (e is AiQuotaExceededException || e is QuotaExceededException) return true
        val msg = generateSequence(e) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase()
        if ("app check" in msg) return false
        return "\\b429\\b".toRegex().containsMatchIn(msg) ||
            "quota" in msg ||
            "resource_exhausted" in msg ||
            "resource exhausted" in msg ||
            "rate limit" in msg ||
            "rate_limit" in msg ||
            "too many requests" in msg ||
            "limit quota" in msg
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun extractProposalFromBitmap(
        bitmap: Bitmap,
        sourceType: String,
        lang: AppLanguage,
    ): InboxProposal {
        val langHint = if (lang == AppLanguage.VI) "standard accented Vietnamese (tiếng Việt có dấu Unicode UTF-8 đầy đủ, tuyệt đối không bỏ dấu)" else "English"
        val prompt = content {
            image(bitmap)
            text(
                "You are the Financial OS Document & Validation Agent. Analyze this invoice, receipt, or bank slip image. " +
                    "Convert monetary totals to Million VND (e.g. 250,000,000 VND = 250.0). " +
                    "Write summary and validationNotes in $langHint."
            )
        }
        val jsonStr = runWithFallback(primaryExtractionModel, fallbackExtractionModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        return parseProposalJson(jsonStr, sourceType)
    }

    suspend fun extractProposalFromText(
        rawText: String,
        sourceType: String,
        lang: AppLanguage,
    ): InboxProposal {
        val langHint = if (lang == AppLanguage.VI) "standard accented Vietnamese (tiếng Việt có dấu Unicode UTF-8 đầy đủ, tuyệt đối không bỏ dấu)" else "English"
        val promptText = "You are the Financial OS Document & Validation Agent. " +
            "Extract a canonical financial proposal from this raw SME input (bank statement line, CSV row, or draft note). " +
            "Convert amounts to Million VND (e.g. 1.2 tỷ = 1200.0; 450 triệu = 450.0). " +
            "Write summary and validationNotes in $langHint.\n\nInput:\n$rawText"

        val jsonStr = runWithFallback(primaryExtractionModel, fallbackExtractionModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        return parseProposalJson(jsonStr, sourceType)
    }

    private fun parseProposalJson(jsonString: String, sourceType: String): InboxProposal {
        if (jsonString.isBlank()) {
            throw IllegalStateException("AI Document Agent returned an empty response.")
        }
        val json = JSONObject(jsonString)
        val allowedModules = setOf("CASH", "AR", "AP", "INVENTORY", "DEBT")
        val allowedDirections = setOf("INFLOW", "OUTFLOW", "ASSET", "LIABILITY")
        val allowedValidation = setOf("VALID", "WARNING", "FLAGGED")

        val module = json.optString("targetModule", "AP").uppercase().let {
            if (it in allowedModules) it else "AP"
        }
        val direction = json.optString("direction", "OUTFLOW").uppercase().let {
            if (it in allowedDirections) it else "OUTFLOW"
        }
        val validationStatus = json.optString("validationStatus", "VALID").uppercase().let {
            if (it in allowedValidation) it else "WARNING"
        }

        return InboxProposal(
            sourceType = sourceType,
            targetModule = module,
            direction = direction,
            counterparty = json.optString("counterparty", "SME Partner").ifBlank { "SME Partner" },
            referenceNo = json.optString("referenceNo", "AI-DOC-001").ifBlank { "AI-DOC-001" },
            amountMillion = json.optDouble("amountMillion", 100.0).coerceAtLeast(1.0),
            dueDaysOffset = json.optLong("dueDaysOffset", 30L),
            summary = json.optString("summary", "Extracted financial record").ifBlank { "Extracted financial record" },
            aiConfidence = json.optDouble("aiConfidence", 0.88).coerceIn(0.0, 1.0),
            validationStatus = validationStatus,
            validationNotes = json.optString("validationNotes", "Checked by Validation Agent."),
            status = "PENDING",
        )
    }

    suspend fun extractFinancialImportFromPdf(
        pdfBytes: ByteArray,
        fileName: String,
        lang: AppLanguage,
    ): FinancialImportPreview {
        require(pdfBytes.isNotEmpty()) { "Selected PDF file is empty." }
        require(pdfBytes.size <= 15 * 1024 * 1024) {
            if (lang == AppLanguage.VI) "Tệp PDF vượt quá giới hạn 15MB." else "PDF file exceeds the 15MB AI payload limit."
        }
        val langHint = if (lang == AppLanguage.VI) "standard accented Vietnamese (tiếng Việt có dấu Unicode UTF-8 đầy đủ, tuyệt đối không bỏ dấu)" else "English"
        val prompt = content {
            inlineData(pdfBytes, "application/pdf")
            text(
                "Analyze this financial PDF file ('$fileName'). Extract any P&L report summary and all AR, AP, Inventory, Cash, or Debt rows into canonical Financial OS schema. " +
                    "Convert all amounts to Million VND. Write summaryNotes, summary, and validationNotes in $langHint."
            )
        }
        val jsonStr = runWithFallback(primaryBatchImportModel, fallbackBatchImportModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        return parseBatchImportJson(jsonStr, fileName, "PDF_IMPORT")
    }

    suspend fun extractFinancialImportFromTableText(
        tableText: String,
        fileName: String,
        sourceType: String,
        lang: AppLanguage,
    ): FinancialImportPreview {
        require(tableText.isNotBlank()) { "Spreadsheet or CSV content is empty." }
        val langHint = if (lang == AppLanguage.VI) "standard accented Vietnamese (tiếng Việt có dấu Unicode UTF-8 đầy đủ, tuyệt đối không bỏ dấu)" else "English"
        val promptText = "Analyze this spreadsheet/tabular financial export ('$fileName'). " +
            "Extract any P&L summary and all AR, AP, Inventory, Cash, or Debt rows into canonical Financial OS schema. " +
            "Convert all amounts to Million VND. Write summaryNotes, summary, and validationNotes in $langHint.\n\nData:\n$tableText"

        val jsonStr = runWithFallback(primaryBatchImportModel, fallbackBatchImportModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        return parseBatchImportJson(jsonStr, fileName, sourceType)
    }

    private fun parseBatchImportJson(
        rawJson: String,
        fileName: String,
        sourceType: String,
    ): FinancialImportPreview {
        if (rawJson.isBlank()) {
            throw IllegalStateException("AI Import Agent returned an empty response.")
        }
        val cleanJson = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val json = JSONObject(cleanJson)

        val hasReport = json.optBoolean("hasReportUpdate", false)
        val companyName = json.optString("companyName", "").trim()
        val rev = json.optDouble("annualRevenueMillion", 0.0).safeFinite()
        val margin = json.optDouble("grossMarginPct", -1.0).safeFinite()
        val ebitda = json.optDouble("ebitdaMillion", -999999.0).safeFinite()

        val reportUpdate = if (hasReport && (rev > 0.0 || margin >= 0.0 || ebitda > -999000.0)) {
            ImportedFinancialReportUpdate(
                companyName = companyName,
                annualRevenueMillion = rev.takeIf { it > 0.0 },
                grossMarginPct = margin.takeIf { it in 0.0..100.0 },
                ebitdaMillion = ebitda.takeIf { it > -999000.0 },
            )
        } else null

        val allowedModules = setOf("CASH", "AR", "AP", "INVENTORY", "DEBT")
        val allowedDirections = setOf("INFLOW", "OUTFLOW", "ASSET", "LIABILITY")
        val allowedValidation = setOf("VALID", "WARNING", "FLAGGED")

        val entries = parseObjectArray(json.optJSONArray("entries")) { obj ->
            val mod = obj.optString("targetModule", "AR").uppercase().let {
                if (it in allowedModules) it else "AR"
            }
            val defaultDir = when (mod) {
                "AR", "CASH" -> "INFLOW"
                "AP" -> "OUTFLOW"
                "INVENTORY" -> "ASSET"
                else -> "LIABILITY"
            }
            val dir = obj.optString("direction", defaultDir).uppercase().let {
                if (it in allowedDirections) it else defaultDir
            }
            val valStatus = obj.optString("validationStatus", "VALID").uppercase().let {
                if (it in allowedValidation) it else "WARNING"
            }
            val amt = obj.optDouble("amountMillion", 0.0).safeFinite().coerceAtLeast(0.0)
            ImportedLedgerEntry(
                id = "imp_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                targetModule = mod,
                direction = dir,
                counterparty = obj.optString("counterparty", "SME Partner").ifBlank { "SME Partner" }.take(120),
                referenceNo = obj.optString("referenceNo", "DOC-001").ifBlank { "DOC-001" }.take(60),
                amountMillion = amt,
                dueDaysOffset = obj.optLong("dueDaysOffset", 30L),
                quantityUnits = obj.optLong("quantityUnits", 0L).coerceAtLeast(0L),
                daysInStock = obj.optLong("daysInStock", 30L).coerceAtLeast(0L),
                annualCogsMillion = obj.optDouble("annualCogsMillion", 0.0).safeFinite().coerceAtLeast(0.0),
                category = obj.optString("category", "Imported").ifBlank { "Imported" }.take(80),
                interestRatePct = obj.optDouble("interestRatePct", 9.0).safeFinite().coerceIn(0.0, 100.0),
                monthlyPaymentMillion = obj.optDouble("monthlyPaymentMillion", 0.0).safeFinite().coerceAtLeast(0.0),
                summary = obj.optString("summary", "Imported financial record").ifBlank { "Imported financial record" }.take(350),
                aiConfidence = obj.optDouble("aiConfidence", 0.9).safeFinite().coerceIn(0.0, 1.0),
                validationStatus = valStatus,
                validationNotes = obj.optString("validationNotes", "").take(450),
            )
        }.filter { it.amountMillion > 0.0 }

        val currentCal = Calendar.getInstance()
        val defaultYear = currentCal.get(Calendar.YEAR)
        val defaultMonth = currentCal.get(Calendar.MONTH) + 1

        val monthlyReports = parseObjectArray(json.optJSONArray("monthlyReports")) { obj ->
            val yr = obj.optInt("reportYear", defaultYear).coerceIn(2000, 2100)
            val mo = obj.optInt("reportMonth", defaultMonth).coerceIn(1, 12)
            val mRev = obj.optDouble("monthlyRevenueMillion", 0.0).safeFinite().coerceAtLeast(0.0)
            val mCogs = obj.optDouble("monthlyCogsMillion", 0.0).safeFinite().coerceAtLeast(0.0)
            val mGp = obj.optDouble("monthlyGrossProfitMillion", 0.0).safeFinite()
            val mMargin = obj.optDouble("monthlyGrossMarginPct", 0.0).safeFinite().coerceIn(0.0, 100.0)
            val mOpex = obj.optDouble("monthlyOpexMillion", 0.0).safeFinite().coerceAtLeast(0.0)
            val mEbitda = obj.optDouble("monthlyEbitdaMillion", 0.0).safeFinite()
            val mNet = obj.optDouble("monthlyNetProfitMillion", 0.0).safeFinite()
            val ytdRev = obj.optDouble("ytdRevenueMillion", 0.0).safeFinite().coerceAtLeast(0.0)
            val hasYtd = obj.optBoolean("hasExplicitYtd", false) && ytdRev > 0.0

            ImportedMonthlyReport(
                id = "rep_${yr}_${mo}_${UUID.randomUUID().toString().replace("-", "").take(6)}",
                reportYear = yr,
                reportMonth = mo,
                monthlyRevenueMillion = mRev,
                monthlyCogsMillion = mCogs,
                monthlyGrossProfitMillion = mGp,
                monthlyGrossMarginPct = mMargin,
                monthlyOpexMillion = mOpex,
                monthlyEbitdaMillion = mEbitda,
                monthlyNetProfitMillion = mNet,
                hasExplicitYtd = hasYtd,
                ytdRevenueMillion = ytdRev,
                ytdGrossProfitMillion = obj.optDouble("ytdGrossProfitMillion", 0.0).safeFinite(),
                ytdGrossMarginPct = obj.optDouble("ytdGrossMarginPct", 0.0).safeFinite().coerceIn(0.0, 100.0),
                ytdEbitdaMillion = obj.optDouble("ytdEbitdaMillion", 0.0).safeFinite(),
                ytdNetProfitMillion = obj.optDouble("ytdNetProfitMillion", 0.0).safeFinite(),
                validationNotes = obj.optString("validationNotes", "").take(300),
            )
        }.filter {
            it.monthlyRevenueMillion > 0.0 || it.ytdRevenueMillion > 0.0 ||
                it.monthlyEbitdaMillion != 0.0 || it.monthlyNetProfitMillion != 0.0
        }.sortedWith(compareBy<ImportedMonthlyReport> { it.reportYear }.thenBy { it.reportMonth })

        val resolvedMonthlyReports = if (monthlyReports.isNotEmpty()) {
            monthlyReports
        } else if (reportUpdate != null && (reportUpdate.annualRevenueMillion ?: 0.0) > 0.0) {
            val rev = reportUpdate.annualRevenueMillion ?: 0.0
            val margin = reportUpdate.grossMarginPct ?: 0.0
            val gp = if (margin > 0.0) rev * (margin / 100.0) else 0.0
            val ebitda = reportUpdate.ebitdaMillion ?: 0.0
            listOf(
                ImportedMonthlyReport(
                    id = "rep_${defaultYear}_${defaultMonth}_fallback",
                    reportYear = defaultYear,
                    reportMonth = defaultMonth,
                    monthlyRevenueMillion = rev,
                    monthlyCogsMillion = (rev - gp).coerceAtLeast(0.0),
                    monthlyGrossProfitMillion = gp,
                    monthlyGrossMarginPct = margin,
                    monthlyEbitdaMillion = ebitda,
                    hasExplicitYtd = false,
                    validationNotes = "Confirm month/year if this represents full-year vs single-month figures.",
                )
            )
        } else {
            emptyList()
        }

        return FinancialImportPreview(
            fileName = fileName,
            sourceType = sourceType,
            summaryNotes = json.optString("summaryNotes", ""),
            reportUpdate = reportUpdate,
            monthlyReports = resolvedMonthlyReports,
            entries = entries,
        )
    }

    private data class RegulatorySearchResult(
        val briefText: String,
        val sources: List<GroundedWebSource>,
        val queries: List<String>,
    )

    private suspend fun fetchRegulatoryAndMarketIntelligence(
        userQuestion: String,
        metrics: FinancialMetrics,
        lang: AppLanguage,
        modelTier: GeminiModelTier,
    ): RegulatorySearchResult {
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val searchPrompt = if (lang == AppLanguage.VI) {
            """
            Doanh nghiệp: ${metrics.companyName} | Ngành: ${metrics.industry} | Quốc gia: Việt Nam | Năm: $currentYear
            Ngữ cảnh tài chính: Doanh thu=${String.format(Locale.US, "%.0f", metrics.annualRevenueMillion)} triệu VND, Nợ vay=${String.format(Locale.US, "%.0f", metrics.totalDebtMillion)} triệu VND (Lãi suất=${String.format(Locale.US, "%.2f", metrics.weightedInterestRatePct)}%), Chu kỳ tiền mặt CCC=${metrics.cccDays} ngày.
            Câu hỏi CFO: $userQuestion

            Hãy tìm kiếm Google các quy định pháp luật, thông tư/nghị định mới nhất của Bộ Tài chính (thuế GTGT, thuế TNDN, chế độ kế toán TT 200/133/99, hóa đơn điện tử), chính sách lãi suất/tín dụng của Ngân hàng Nhà nước và dự báo thị trường năm $currentYear cho ngành ${metrics.industry} tại Việt Nam tác động đến câu hỏi trên.
            YÊU CẦU: Trả lời 100% bằng tiếng Việt CÓ DẤU chuẩn Unicode UTF-8 (tuyệt đối không bỏ dấu).
            """.trimIndent()
        } else {
            """
            Company: ${metrics.companyName} | Industry: ${metrics.industry} | Country: Vietnam | Year: $currentYear
            Key financial context: Revenue=${String.format(Locale.US, "%.0f", metrics.annualRevenueMillion)}M VND, Debt=${String.format(Locale.US, "%.0f", metrics.totalDebtMillion)}M VND (Rate=${String.format(Locale.US, "%.2f", metrics.weightedInterestRatePct)}%), CCC=${metrics.cccDays}d.
            CFO Question: $userQuestion

            Search Google for the latest applicable Vietnamese laws, Ministry of Finance circulars (Thông tư/Nghị định thuế GTGT, TNDN, kế toán TT 200/133/99, hóa đơn điện tử), State Bank of Vietnam interest rate/credit regulations, and reliable $currentYear market forecasts for ${metrics.industry} in Vietnam that impact this executive question.
            Write in crisp executive English.
            """.trimIndent()
        }

        val primarySearchModel = searchGroundedModelFor(modelTier, lang)
        val fallbackSearchModel = searchGroundedModelFor(GeminiModelTier.GEMINI_3_5_FLASH_LITE, lang)
        return try {
            val response = try {
                withTimeout(SEARCH_PRIMARY_TIMEOUT_MS) {
                    primarySearchModel.generateContent(searchPrompt)
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                if (modelTier == GeminiModelTier.GEMINI_3_5_FLASH_LITE) throw e
                Log.w(TAG, "${modelTier.displayName} search grounding timed out; failing over to Flash-Lite", e)
                withTimeout(SEARCH_FALLBACK_TIMEOUT_MS) {
                    fallbackSearchModel.generateContent(searchPrompt)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e) || modelTier == GeminiModelTier.GEMINI_3_5_FLASH_LITE) throw e
                Log.w(TAG, "${modelTier.displayName} search grounding hit transient failure; failing over to Flash-Lite", e)
                withTimeout(SEARCH_FALLBACK_TIMEOUT_MS) {
                    fallbackSearchModel.generateContent(searchPrompt)
                }
            }

            val meta = response.candidates.firstOrNull()?.groundingMetadata
            val queries = meta?.webSearchQueries.orEmpty()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            val sources = meta?.groundingChunks.orEmpty()
                .mapNotNull { chunk ->
                    val web = chunk.web
                    val uri = web?.uri?.trim().orEmpty()
                    if (uri.startsWith("https://") || uri.startsWith("http://")) {
                        GroundedWebSource(
                            title = web?.title?.trim().orEmpty().ifBlank { uri },
                            uri = uri
                        )
                    } else {
                        null
                    }
                }
                .distinctBy { it.uri }
                .take(6)

            val brief = RecommendationValidationEngine.sanitizeText(response.text.orEmpty())
            RegulatorySearchResult(
                briefText = brief,
                sources = sources,
                queries = queries,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Regulatory Google Search timed out; proceeding with ledger-only analysis", e)
            RegulatorySearchResult("", emptyList(), emptyList())
        } catch (e: QuotaExceededException) {
            Log.w(TAG, "Regulatory Google Search hit quota limit; continuing with ledger-only analysis", e)
            RegulatorySearchResult("", emptyList(), emptyList())
        } catch (e: ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) {
                // Only fall back without web search if the model endpoint specifically rejects google_search tool syntax (HTTP 400).
                if ("400" in msg && ("tool" in msg || "google_search" in msg || "search" in msg)) {
                    Log.w(TAG, "Google Search tool rejected by endpoint (HTTP 400); continuing with ledger-only analysis", e)
                    return RegulatorySearchResult("", emptyList(), emptyList())
                }
                throw e
            }
            Log.w(TAG, "Regulatory Google Search failed transiently; continuing with ledger-only analysis", e)
            RegulatorySearchResult("", emptyList(), emptyList())
        }
    }

    suspend fun generateValidatedCfoRecommendation(
        historyMessages: List<AiChatMessage>,
        userQuestion: String,
        metrics: FinancialMetrics,
        accounts: List<BankAccount>,
        invoicesBills: List<InvoiceBill>,
        inventory: List<InventoryItem>,
        loans: List<LoanFacility>,
        monthlyReports: List<MonthlyFinancialReport> = emptyList(),
        pendingProposalsCount: Int,
        lang: AppLanguage,
        modelTier: GeminiModelTier = GeminiModelTier.GEMINI_4_HYDROGEN,
        onStageChange: (String) -> Unit,
    ): ValidatedCfoRecommendation {
        val totalStages = 4
        val stage1Label = if (lang == AppLanguage.VI) {
            "1/$totalStages Financial Engine đang tổng hợp sổ cái..."
        } else {
            "1/$totalStages Financial Engine compiling ledger context..."
        }
        onStageChange(stage1Label)

        val contextSnapshot = buildLedgerContextPrompt(
            metrics = metrics,
            accounts = accounts,
            invoicesBills = invoicesBills,
            inventory = inventory,
            loans = loans,
            monthlyReports = monthlyReports,
            pendingProposalsCount = pendingProposalsCount,
            lang = lang,
        )

        val stage2Label = if (lang == AppLanguage.VI) {
            "2/$totalStages Đang tra cứu thông tư, quy định & phân tích thị trường..."
        } else {
            "2/$totalStages Searching latest regulations, circulars & market forecasts..."
        }
        onStageChange(stage2Label)

        val searchResult = fetchRegulatoryAndMarketIntelligence(
            userQuestion = userQuestion,
            metrics = metrics,
            lang = lang,
            modelTier = modelTier,
        )

        val chatHistory: List<Content> = historyMessages
            .filter { !it.isStreaming && it.text.isNotBlank() }
            .takeLast(6)
            .mapNotNull { msg ->
                val textBody = msg.validatedRecommendation?.let { rec ->
                    "${rec.response.headline}: ${rec.response.executiveSummary} (Mục tiêu=${rec.response.targetCashMillion} tr, Dự kiến=${rec.totalExpectedCashMillion} tr)"
                } ?: msg.text
                // Avoid poisoning Vietnamese tone with legacy unaccented assistant replies
                if (lang == AppLanguage.VI && !msg.isUser && RecommendationValidationEngine.isMissingVietnameseDiacritics(textBody)) {
                    null
                } else {
                    content(if (msg.isUser) "user" else "model") { text(textBody) }
                }
            }

        val stageModelLabel = if (lang == AppLanguage.VI) {
            "3/$totalStages ${modelTier.displayName} đang lập kế hoạch & dòng tiền tuần..."
        } else {
            "3/$totalStages ${modelTier.displayName} modeling weekly schedule & economics..."
        }
        onStageChange(stageModelLabel)

        val searchBlock = if (searchResult.briefText.isNotBlank() || searchResult.sources.isNotEmpty()) {
            buildString {
                if (lang == AppLanguage.VI) {
                    appendLine("=== THÔNG TIN PHÁP LÝ, THÔNG TƯ & THỊ TRƯỜNG TỪ GOOGLE SEARCH ===")
                } else {
                    appendLine("=== LIVE GOOGLE SEARCH REGULATORY & MARKET INTELLIGENCE ===")
                }
                if (searchResult.briefText.isNotBlank()) {
                    appendLine(searchResult.briefText)
                }
                if (searchResult.sources.isNotEmpty()) {
                    appendLine(if (lang == AppLanguage.VI) "Nguồn tham khảo xác thực:" else "Verified Web Sources:")
                    searchResult.sources.forEach { src ->
                        appendLine("- ${src.title} (${src.uri})")
                    }
                }
                appendLine("=============================================================")
            }
        } else {
            ""
        }

        val enrichedPrompt = buildString {
            appendLine(contextSnapshot)
            if (searchBlock.isNotBlank()) appendLine(searchBlock)
            if (lang == AppLanguage.VI) {
                appendLine("Câu hỏi của Ban điều hành: $userQuestion")
                append("NHẮC LẠI BẮT BUỘC: Toàn bộ các trường chữ trong JSON trả lời phải viết bằng TIẾNG VIỆT CÓ DẤU đầy đủ Unicode UTF-8 (ví dụ: 'Kế hoạch giải phóng 2 tỷ tiền mặt', 'Thu hồi công nợ quá hạn'). Tuyệt đối không viết không dấu.")
            } else {
                append("Executive Question: $userQuestion")
            }
        }

        var actualModelUsed = modelTier
        val fallbackForLang = structuredCfoModelFor(GeminiModelTier.GEMINI_3_5_FLASH_LITE, lang)
        val draftJson = try {
            val primaryForTier = structuredCfoModelFor(modelTier, lang)
            if (modelTier == GeminiModelTier.GEMINI_3_5_FLASH_LITE) {
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    val chat = primaryForTier.startChat(history = chatHistory)
                    val buffer = StringBuilder()
                    chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                        buffer.append(chunk.text.orEmpty())
                    }
                    buffer.toString()
                }
            } else {
                try {
                    withTimeout(PRIMARY_TIMEOUT_MS) {
                        val chat = primaryForTier.startChat(history = chatHistory)
                        val buffer = StringBuilder()
                        chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                            buffer.append(chunk.text.orEmpty())
                        }
                        buffer.toString()
                    }
                } catch (e: TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    Log.w(TAG, "${modelTier.displayName} timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to Flash-Lite", e)
                    actualModelUsed = GeminiModelTier.GEMINI_3_5_FLASH_LITE
                    withTimeout(FALLBACK_TIMEOUT_MS) {
                        val chat = fallbackForLang.startChat(history = chatHistory)
                        val buffer = StringBuilder()
                        chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                            buffer.append(chunk.text.orEmpty())
                        }
                        buffer.toString()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (!isTransientAiFailure(e)) throw e
                    Log.w(TAG, "${modelTier.displayName} transient error; failing over to Flash-Lite", e)
                    actualModelUsed = GeminiModelTier.GEMINI_3_5_FLASH_LITE
                    withTimeout(FALLBACK_TIMEOUT_MS) {
                        val chat = fallbackForLang.startChat(history = chatHistory)
                        val buffer = StringBuilder()
                        chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                            buffer.append(chunk.text.orEmpty())
                        }
                        buffer.toString()
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuotaLimitError(e)) {
                throw AiQuotaExceededException(
                    failedModel = modelTier,
                    message = e.localizedMessage ?: "${modelTier.displayName} quota limit reached.",
                    cause = e
                )
            }
            throw e
        }

        val stageValidationLabel = if (lang == AppLanguage.VI) {
            "$totalStages/$totalStages Validation Engine đang kiểm tra 6 quy tắc..."
        } else {
            "$totalStages/$totalStages Recommendation Validation Engine checking 6 rules..."
        }
        onStageChange(stageValidationLabel)

        val parsedDraft = parseStructuredCfoJson(draftJson)
        var validated = RecommendationValidationEngine.validateAndNormalize(parsedDraft, lang)

        val needsAccentRepair = lang == AppLanguage.VI &&
            RecommendationValidationEngine.needsVietnameseAccentRestoration(validated)

        // Automatic self-repair pass if the draft violated any mathematical rule OR omitted Vietnamese accents
        if (!validated.allRulesPassed || needsAccentRepair) {
            val repairHint = RecommendationValidationEngine.buildRepairPromptHint(
                validated = validated,
                lang = lang,
                requireAccentFix = needsAccentRepair
            )
            if (repairHint.isNotBlank()) {
                val repairStageLabel = if (lang == AppLanguage.VI) {
                    if (needsAccentRepair) {
                        "$totalStages/$totalStages Đang chuẩn hóa tiếng Việt có dấu & cân đối lại số liệu..."
                    } else {
                        "$totalStages/$totalStages Validation Engine phát hiện sai lệch — đang tự động cân đối lại..."
                    }
                } else {
                    "$totalStages/$totalStages Validation Engine found a discrepancy — running reconciliation pass..."
                }
                onStageChange(repairStageLabel)

                try {
                    val repairPrompt = "$enrichedPrompt\n\n$repairHint\n\nPrevious Draft JSON:\n$draftJson"
                    val repairModel = structuredCfoModelFor(actualModelUsed, lang)
                    val repairedJson = withTimeout(REPAIR_TIMEOUT_MS) {
                        val buffer = StringBuilder()
                        repairModel.generateContentStream(repairPrompt).collect { chunk ->
                            buffer.append(chunk.text.orEmpty())
                        }
                        buffer.toString()
                    }
                    if (repairedJson.isNotBlank()) {
                        val parsedRepair = parseStructuredCfoJson(repairedJson)
                        val revalidated = RecommendationValidationEngine.validateAndNormalize(parsedRepair, lang)
                        val repairHasBetterAccents = lang != AppLanguage.VI ||
                            !RecommendationValidationEngine.needsVietnameseAccentRestoration(revalidated)
                        val scoreImproved = revalidated.checks.count { it.passed } >= validated.checks.count { it.passed }
                        if ((needsAccentRepair && repairHasBetterAccents) ||
                            (revalidated.allRulesPassed && repairHasBetterAccents) ||
                            (scoreImproved && repairHasBetterAccents)
                        ) {
                            validated = revalidated
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Repair pass skipped after error; returning deterministic validated draft", e)
                }
            }
        }

        val cleanedBrief = if (lang == AppLanguage.VI && RecommendationValidationEngine.isMissingVietnameseDiacritics(searchResult.briefText)) {
            ""
        } else {
            searchResult.briefText
        }

        return validated.copy(
            regulatoryMarketBrief = cleanedBrief,
            groundedSources = searchResult.sources,
            searchQueriesUsed = searchResult.queries,
            modelUsed = actualModelUsed,
        )
    }

    private fun buildLedgerContextPrompt(
        metrics: FinancialMetrics,
        accounts: List<BankAccount>,
        invoicesBills: List<InvoiceBill>,
        inventory: List<InventoryItem>,
        loans: List<LoanFacility>,
        monthlyReports: List<MonthlyFinancialReport>,
        pendingProposalsCount: Int,
        lang: AppLanguage,
    ): String {
        val isVi = lang == AppLanguage.VI
        return buildString {
            if (isVi) {
                appendLine("=== DỮ LIỆU SỔ CÁI TÀI CHÍNH ĐÃ KIỂM CHỨNG (${metrics.companyName}) ===")
                appendLine("Ngôn ngữ bắt buộc cho MỌI trường chữ: Tiếng Việt CÓ DẤU Unicode UTF-8 chuẩn xác 100%.")
                appendLine("Đơn vị tiền tệ số trong JSON: Triệu VND (ví dụ: 2 tỷ = 2000.0, 680 triệu = 680.0).")
                appendLine(String.format(Locale.US, "Doanh thu năm: %.1f triệu VND | Biên lãi gộp: %.1f%% | EBITDA: %.1f triệu VND", metrics.annualRevenueMillion, metrics.grossMarginPct, metrics.ebitdaMillion))
                appendLine(String.format(Locale.US, "Tiền mặt khả dụng: %.1f triệu VND | Dòng tiền ròng: %.1f triệu VND", metrics.cashPositionMillion, metrics.netCashFlowMillion))
                appendLine(String.format(Locale.US, "Phải thu (AR): %.1f triệu (Quá hạn: %.1f triệu) | Tồn kho: %.1f triệu (Chậm luân chuyển: %.1f triệu) | Phải trả (AP): %.1f triệu", metrics.totalArMillion, metrics.arAging.overdueMillion, metrics.totalInventoryMillion, metrics.slowMovingInventoryMillion, metrics.totalApMillion))
                appendLine(String.format(Locale.US, "Dư nợ ngân hàng: %.1f triệu (Lãi suất bình quân: %.2f%%, Trả hàng tháng: %.1f triệu)", metrics.totalDebtMillion, metrics.weightedInterestRatePct, metrics.monthlyDebtServiceMillion))
                appendLine("Chu kỳ vốn lưu động: DSO=${metrics.dsoDays} ngày, DIO=${metrics.dioDays} ngày, DPO=${metrics.dpoDays} ngày, CCC=${metrics.cccDays} ngày | Điểm sức khỏe=${metrics.healthScore}/100 | Hộp thư chờ duyệt=$pendingProposalsCount")
            } else {
                appendLine("=== VERIFIED FINANCIAL ENGINE SNAPSHOT (${metrics.companyName}) ===")
                appendLine("Output language required for ALL human-readable fields: English")
                appendLine("All monetary numeric JSON fields MUST be in Million VND (e.g. 2 tỷ = 2000.0, 680 triệu = 680.0).")
                appendLine(String.format(Locale.US, "Annual Revenue: %.1fM VND | Gross Margin: %.1f%% | EBITDA: %.1fM VND", metrics.annualRevenueMillion, metrics.grossMarginPct, metrics.ebitdaMillion))
                appendLine(String.format(Locale.US, "Cash Position: %.1fM VND | Net Cash Flow: %.1fM VND", metrics.cashPositionMillion, metrics.netCashFlowMillion))
                appendLine(String.format(Locale.US, "Total AR: %.1fM (Overdue: %.1fM) | Total Inventory: %.1fM (Slow-moving: %.1fM) | Total AP: %.1fM", metrics.totalArMillion, metrics.arAging.overdueMillion, metrics.totalInventoryMillion, metrics.slowMovingInventoryMillion, metrics.totalApMillion))
                appendLine(String.format(Locale.US, "Bank Debt: %.1fM (Weighted Rate: %.2f%%, Monthly Service: %.1fM)", metrics.totalDebtMillion, metrics.weightedInterestRatePct, metrics.monthlyDebtServiceMillion))
                appendLine("Working Capital Cycle: DSO=${metrics.dsoDays}d, DIO=${metrics.dioDays}d, DPO=${metrics.dpoDays}d, CCC=${metrics.cccDays}d | Health Score=${metrics.healthScore}/100 | Pending Inbox=$pendingProposalsCount")
            }

            if (monthlyReports.isNotEmpty()) {
                appendLine(if (isVi) "--- Báo cáo Kết quả Kinh doanh theo Tháng & Lũy kế Năm ---" else "--- Monthly & YTD Cumulative P&L Reports ---")
                monthlyReports
                    .sortedWith(compareBy<MonthlyFinancialReport> { it.reportYear }.thenBy { it.reportMonth })
                    .takeLast(12)
                    .forEach { r ->
                        appendLine(
                            String.format(
                                Locale.US,
                                "- %s: Monthly(Rev=%.1fM, Margin=%.1f%%, EBITDA=%.1fM, Net=%.1fM) | YTD(Rev=%.1fM, Margin=%.1f%%, EBITDA=%.1fM, Net=%.1fM, %s)",
                                r.periodKey,
                                r.monthlyRevenueMillion,
                                r.monthlyGrossMarginPct,
                                r.monthlyEbitdaMillion,
                                r.monthlyNetProfitMillion,
                                r.ytdRevenueMillion,
                                r.ytdGrossMarginPct,
                                r.ytdEbitdaMillion,
                                r.ytdNetProfitMillion,
                                r.ytdSource
                            )
                        )
                    }
            }

            appendLine(if (isVi) "--- Tài khoản Ngân hàng ---" else "--- Bank Accounts ---")
            accounts.forEach { acc ->
                appendLine("- ${acc.bankName} (${acc.accountNumberMasked}, ${acc.accountType}): ${String.format(Locale.US, "%.1f", acc.balanceMillion)} triệu")
            }

            appendLine(if (isVi) "--- Sổ cái Phải thu (AR) ---" else "--- Accounts Receivable (AR) Ledger ---")
            invoicesBills.filter { it.ledgerType == "AR" && it.outstandingMillion > 0.0 }.forEach { inv ->
                val dueInfo = if (isVi) {
                    if (inv.dueDaysOffset < 0) "QUÁ HẠN ${-inv.dueDaysOffset} ngày" else "Đến hạn sau ${inv.dueDaysOffset} ngày"
                } else {
                    if (inv.dueDaysOffset < 0) "OVERDUE ${-inv.dueDaysOffset}d" else "Due in ${inv.dueDaysOffset}d"
                }
                appendLine("- ${inv.counterparty} | Ref=${inv.referenceNo} | Còn phải thu=${String.format(Locale.US, "%.1f", inv.outstandingMillion)} triệu | $dueInfo | Status=${inv.status}")
            }

            appendLine(if (isVi) "--- Sổ cái Phải trả (AP) ---" else "--- Accounts Payable (AP) Ledger ---")
            invoicesBills.filter { it.ledgerType == "AP" && it.outstandingMillion > 0.0 }.forEach { bill ->
                val dueInfo = if (isVi) {
                    if (bill.dueDaysOffset < 0) "QUÁ HẠN ${-bill.dueDaysOffset} ngày" else "Đến hạn sau ${bill.dueDaysOffset} ngày"
                } else {
                    if (bill.dueDaysOffset < 0) "OVERDUE ${-bill.dueDaysOffset}d" else "Due in ${bill.dueDaysOffset}d"
                }
                appendLine("- ${bill.counterparty} | Ref=${bill.referenceNo} | Còn phải trả=${String.format(Locale.US, "%.1f", bill.outstandingMillion)} triệu | $dueInfo | Status=${bill.status}")
            }

            appendLine(if (isVi) "--- Sổ cái Hàng tồn kho ---" else "--- Inventory Ledger ---")
            inventory.forEach { item ->
                appendLine("- ${item.skuCode} (${item.name}): Giá sổ=${String.format(Locale.US, "%.1f", item.valueMillion)} triệu | Tuổi kho=${item.daysInStock} ngày | Tồn chậm=${item.slowMoving} | Giá vốn năm=${String.format(Locale.US, "%.1f", item.annualCogsMillion)} triệu")
            }

            appendLine(if (isVi) "--- Khoản vay Ngân hàng ---" else "--- Debt Facilities ---")
            loans.forEach { loan ->
                appendLine("- ${loan.lenderName} (${loan.facilityType}): Dư nợ=${String.format(Locale.US, "%.1f", loan.outstandingMillion)} triệu | Lãi suất=${String.format(Locale.US, "%.2f", loan.annualInterestRatePct)}% | Trả/tháng=${String.format(Locale.US, "%.1f", loan.monthlyPaymentMillion)} triệu | Kỳ tới=${loan.nextDueDays} ngày")
            }
            appendLine("==============================================================")
        }
    }

    private fun parseStructuredCfoJson(rawJson: String): StructuredAiCfoResponse {
        if (rawJson.isBlank()) {
            throw IllegalStateException("AI CFO returned an empty response.")
        }
        val cleanJson = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val json = JSONObject(cleanJson)

        val kpiHighlights = parseObjectArray(json.optJSONArray("kpiHighlights")) { obj ->
            CfoKpiItem(
                label = obj.optString("label", ""),
                valueText = obj.optString("valueText", ""),
                tone = obj.optString("tone", "NEUTRAL").uppercase(),
            )
        }.filter { it.label.isNotBlank() && it.valueText.isNotBlank() }

        val formulas = parseObjectArray(json.optJSONArray("formulas")) { obj ->
            CfoFormulaItem(
                name = obj.optString("name", ""),
                expression = obj.optString("expression", ""),
                result = obj.optString("result", ""),
            )
        }.filter { it.name.isNotBlank() && it.expression.isNotBlank() }

        val inventoryClearance = parseObjectArray(json.optJSONArray("inventoryClearance")) { obj ->
            InventoryClearanceItem(
                skuOrGroup = obj.optString("skuOrGroup", "Inventory Batch"),
                bookValueReleasedMillion = obj.optDouble("bookValueReleasedMillion", 0.0).safeFinite(),
                discountPct = obj.optDouble("discountPct", 0.0).safeFinite(),
                sellingAndTaxCostMillion = obj.optDouble("sellingAndTaxCostMillion", 0.0).safeFinite(),
                salesProceedsMillion = obj.optDouble("salesProceedsMillion", 0.0).safeFinite(),
                cashCollectedMillion = obj.optDouble("cashCollectedMillion", 0.0).safeFinite(),
                grossProfitLossMillion = obj.optDouble("grossProfitLossMillion", 0.0).safeFinite(),
                paymentTermNote = obj.optString("paymentTermNote", ""),
            )
        }

        val weeklySchedule = parseObjectArray(json.optJSONArray("weeklySchedule")) { obj ->
            WeeklyCashRow(
                weekLabel = obj.optString("weekLabel", "Week 1-2"),
                sourceEntity = obj.optString("sourceEntity", "Working Capital"),
                sourceCategory = obj.optString("sourceCategory", "AR").uppercase(),
                bookReleaseMillion = obj.optDouble("bookReleaseMillion", 0.0).safeFinite(),
                expectedCashMillion = obj.optDouble("expectedCashMillion", 0.0).safeFinite(),
                cashCollectedMillion = obj.optDouble("cashCollectedMillion", 0.0).safeFinite(),
                note = obj.optString("note", ""),
            )
        }

        val assumptions = parseStringArray(json.optJSONArray("assumptions"))

        val dataSources = parseObjectArray(json.optJSONArray("dataSources")) { obj ->
            DataProvenanceItem(
                sourceName = obj.optString("sourceName", "Financial Engine"),
                metricOrRecord = obj.optString("metricOrRecord", ""),
                confidencePct = obj.optInt("confidencePct", 90).coerceIn(0, 100),
            )
        }.filter { it.sourceName.isNotBlank() }

        val missingDataRequests = parseStringArray(json.optJSONArray("missingDataRequests"))
        val regulatoryNotes = parseStringArray(json.optJSONArray("regulatoryNotes"))

        return StructuredAiCfoResponse(
            headline = json.optString("headline", "Financial OS Executive Recommendation").ifBlank { "Financial OS Executive Recommendation" },
            executiveSummary = json.optString("executiveSummary", ""),
            targetCashMillion = json.optDouble("targetCashMillion", 0.0).safeFinite(),
            horizonLabel = json.optString("horizonLabel", ""),
            kpiHighlights = kpiHighlights,
            formulas = formulas,
            inventoryClearance = inventoryClearance,
            weeklySchedule = weeklySchedule,
            assumptions = assumptions,
            dataSources = dataSources,
            missingDataRequests = missingDataRequests,
            confidenceScore = json.optDouble("confidenceScore", 0.85).safeFinite().coerceIn(0.0, 1.0),
            regulatoryNotes = regulatoryNotes,
        )
    }

    private fun <T> parseObjectArray(array: JSONArray?, mapper: (JSONObject) -> T): List<T> {
        if (array == null) return emptyList()
        val list = ArrayList<T>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            list += mapper(obj)
        }
        return list
    }

    private fun parseStringArray(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val list = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            val value = array.optString(i, "").trim()
            if (value.isNotEmpty()) list += value
        }
        return list
    }

    private fun Double.safeFinite(): Double = if (isNaN() || isInfinite()) 0.0 else this
}
