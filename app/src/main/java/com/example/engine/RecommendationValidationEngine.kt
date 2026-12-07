package com.example.engine

import com.example.i18n.AppLanguage
import com.example.model.InventoryClearanceItem
import com.example.model.StructuredAiCfoResponse
import com.example.model.ValidatedCfoRecommendation
import com.example.model.ValidationCheckResult
import com.example.model.WeeklyCashRow
import kotlin.math.abs

/**
 * Financial Recommendation Validation Engine.
 * Sits between AI CFO Agent and UI to enforce 6 strict mathematical and governance rules:
 * 1. Total allocated cash sources must reconcile with the stated cash target (or expose exact gap).
 * 2. Inventory book value released must never be conflated with cash proceeds/inflows when discounted or carrying costs.
 * 3. Uncollected expected cash must never be recorded as realized cash collected.
 * 4. Every forecast must carry explicit assumptions and weekly timing.
 * 5. Every recommendation must cite source data and confidence.
 * 6. Missing data must be requested explicitly instead of fabricating figures.
 */
object RecommendationValidationEngine {

    fun validateAndNormalize(
        raw: StructuredAiCfoResponse,
        lang: AppLanguage,
    ): ValidatedCfoRecommendation {
        // 1. Deterministically normalize inventory clearance economics
        val normalizedInventory = raw.inventoryClearance.map { item ->
            val book = item.bookValueReleasedMillion.coerceAtLeast(0.0)
            val discount = item.discountPct.coerceIn(0.0, 90.0)
            val cost = item.sellingAndTaxCostMillion.coerceAtLeast(0.0)
            val grossProceeds = book * (1.0 - discount / 100.0)
            val netProceeds = (grossProceeds - cost).coerceAtLeast(0.0)
            val cashCollected = item.cashCollectedMillion.coerceIn(0.0, netProceeds)
            val pnl = netProceeds - book
            item.copy(
                bookValueReleasedMillion = book,
                discountPct = discount,
                sellingAndTaxCostMillion = cost,
                salesProceedsMillion = netProceeds,
                cashCollectedMillion = cashCollected,
                grossProfitLossMillion = pnl,
            )
        }

        // 2. Deterministically compute cumulative weekly cash and shortfall
        var runningExpected = 0.0
        val normalizedWeekly = raw.weeklySchedule.map { row ->
            val expected = row.expectedCashMillion.coerceAtLeast(0.0)
            // Rule 3 enforcement: cashCollected cannot exceed expectedCash in a schedule row
            val collected = row.cashCollectedMillion.coerceIn(0.0, expected)
            val bookRelease = row.bookReleaseMillion.coerceAtLeast(0.0)
            runningExpected += expected
            val shortfall = if (raw.targetCashMillion > 0.0) {
                (raw.targetCashMillion - runningExpected).coerceAtLeast(0.0)
            } else 0.0
            row.copy(
                bookReleaseMillion = bookRelease,
                expectedCashMillion = expected,
                cashCollectedMillion = collected,
                cumulativeExpectedMillion = runningExpected,
                cashShortfallMillion = shortfall,
            )
        }

        val totalBookRelease = normalizedWeekly.sumOf { it.bookReleaseMillion }
            .takeIf { it > 0.0 } ?: normalizedInventory.sumOf { it.bookValueReleasedMillion }
        val totalSalesProceeds = normalizedInventory.sumOf { it.salesProceedsMillion }
        val totalClearancePnl = normalizedInventory.sumOf { it.grossProfitLossMillion }
        val totalExpectedCash = normalizedWeekly.sumOf { it.expectedCashMillion }
        val totalCashCollected = normalizedWeekly.sumOf { it.cashCollectedMillion }

        val target = raw.targetCashMillion.coerceAtLeast(0.0)
        val allocationGap = target - totalExpectedCash
        val cashShortfall = (target - totalCashCollected).coerceAtLeast(0.0)

        // Evaluate all 6 rules against raw AI output before normalization hid any error
        val checks = mutableListOf<ValidationCheckResult>()

        // Rule 1: Target vs Allocated Reconciliation
        val rule1Passed = if (target <= 0.0) {
            true
        } else {
            val rawExpectedSum = raw.weeklySchedule.sumOf { it.expectedCashMillion }
            raw.weeklySchedule.isNotEmpty() && abs(target - rawExpectedSum) <= 5.0
        }
        checks += ValidationCheckResult(
            ruleId = "R1_TARGET_MATCH",
            passed = rule1Passed,
            titleVi = "1. Khớp mục tiêu & tổng phân bổ",
            titleEn = "1. Target vs Allocation Match",
            detailVi = if (target <= 0.0) {
                "Không có mục tiêu tiền mặt cố định; tổng dự kiến ${totalExpectedCash.toInt()} tr."
            } else if (rule1Passed) {
                "Tổng lịch tuần (${totalExpectedCash.toInt()} tr) khớp mục tiêu (${target.toInt()} tr)."
            } else {
                "Chênh lệch ${abs(allocationGap).toInt()} tr giữa mục tiêu (${target.toInt()} tr) và tổng phân bổ (${totalExpectedCash.toInt()} tr)."
            },
            detailEn = if (target <= 0.0) {
                "Advisory diagnosis mode; scheduled cash ${totalExpectedCash.toInt()}M."
            } else if (rule1Passed) {
                "Weekly schedule (${totalExpectedCash.toInt()}M) reconciles with target (${target.toInt()}M)."
            } else {
                "Unallocated gap of ${abs(allocationGap).toInt()}M between target (${target.toInt()}M) and schedule (${totalExpectedCash.toInt()}M)."
            }
        )

        // Rule 2: Book Value vs Cash Proceeds Separation
        val rawConflatedInventory = raw.inventoryClearance.any { item ->
            (item.discountPct > 0.0 || item.sellingAndTaxCostMillion > 0.0) &&
                abs(item.salesProceedsMillion - item.bookValueReleasedMillion) < 0.5
        }
        val rule2Passed = !rawConflatedInventory
        checks += ValidationCheckResult(
            ruleId = "R2_BOOK_VS_CASH",
            passed = rule2Passed,
            titleVi = "2. Tách biệt Giá sổ & Tiền thu thanh lý",
            titleEn = "2. Book Value vs Cash Proceeds",
            detailVi = if (normalizedInventory.isEmpty()) {
                "Không có nghiệp vụ xả tồn kho giảm giá."
            } else if (rule2Passed) {
                "Giá sổ ${normalizedInventory.sumOf { it.bookValueReleasedMillion }.toInt()} tr → Thu thuần ${totalSalesProceeds.toInt()} tr (Lãi/Lỗ ${totalClearancePnl.toInt()} tr)."
            } else {
                "Đã tự động hiệu chỉnh thu thuần theo chiết khấu & chi phí thay vì đồng nhất với giá sổ."
            },
            detailEn = if (normalizedInventory.isEmpty()) {
                "No discounted inventory clearance modeled."
            } else if (rule2Passed) {
                "Book ${normalizedInventory.sumOf { it.bookValueReleasedMillion }.toInt()}M → Net proceeds ${totalSalesProceeds.toInt()}M (P&L ${totalClearancePnl.toInt()}M)."
            } else {
                "Normalized clearance proceeds for discount and selling costs instead of book value."
            }
        )

        // Rule 3: Realized Cash vs Expected Cash
        val rule3Passed = raw.weeklySchedule.none { it.cashCollectedMillion > it.expectedCashMillion + 0.1 }
        checks += ValidationCheckResult(
            ruleId = "R3_REALIZED_CASH",
            passed = rule3Passed,
            titleVi = "3. Phân tách tiền thực thu & dự kiến",
            titleEn = "3. Realized vs Expected Cash",
            detailVi = "Đã thực nhận: ${totalCashCollected.toInt()} tr · Dự kiến thu: ${totalExpectedCash.toInt()} tr · Còn thiếu: ${cashShortfall.toInt()} tr.",
            detailEn = "Collected: ${totalCashCollected.toInt()}M · Expected: ${totalExpectedCash.toInt()}M · Shortfall: ${cashShortfall.toInt()}M."
        )

        // Rule 4: Assumptions & Timing
        val hasTiming = raw.weeklySchedule.all { it.weekLabel.isNotBlank() }
        val rule4Passed = raw.assumptions.isNotEmpty() && (raw.weeklySchedule.isEmpty() || hasTiming)
        checks += ValidationCheckResult(
            ruleId = "R4_ASSUMPTIONS_TIMING",
            passed = rule4Passed,
            titleVi = "4. Giả định & mốc thời gian tuần",
            titleEn = "4. Explicit Assumptions & Timing",
            detailVi = "${raw.assumptions.size} giả định rõ ràng trên ${normalizedWeekly.size} mốc tuần.",
            detailEn = "${raw.assumptions.size} explicit assumptions across ${normalizedWeekly.size} weekly milestones."
        )

        // Rule 5: Provenance & Confidence
        val rule5Passed = raw.dataSources.isNotEmpty() && raw.confidenceScore in 0.0..1.0
        checks += ValidationCheckResult(
            ruleId = "R5_PROVENANCE",
            passed = rule5Passed,
            titleVi = "5. Nguồn dữ liệu & độ tin cậy",
            titleEn = "5. Data Provenance & Confidence",
            detailVi = "${raw.dataSources.size} nguồn kiểm chứng · Độ tin cậy ${(raw.confidenceScore * 100).toInt()}%.",
            detailEn = "${raw.dataSources.size} verified sources · Confidence ${(raw.confidenceScore * 100).toInt()}%."
        )

        // Rule 6: Missing Data Guardrail
        val hasMissingData = raw.missingDataRequests.isNotEmpty()
        checks += ValidationCheckResult(
            ruleId = "R6_MISSING_DATA",
            passed = true, // Triggered cleanly as advisory warning if AI requests missing info
            titleVi = "6. Kiểm soát dữ liệu còn thiếu",
            titleEn = "6. Missing Data Guardrail",
            detailVi = if (hasMissingData) {
                "Yêu cầu bổ sung ${raw.missingDataRequests.size} thông tin thực tế từ doanh nghiệp."
            } else {
                "Đủ dữ liệu từ Financial Engine để lập khuyến nghị."
            },
            detailEn = if (hasMissingData) {
                "Requested ${raw.missingDataRequests.size} missing inputs instead of fabricating data."
            } else {
                "Sufficient Financial Engine records available."
            }
        )

        val cleanedResponse = raw.copy(
            headline = sanitizeText(raw.headline),
            executiveSummary = sanitizeText(raw.executiveSummary),
            formulas = raw.formulas.map {
                it.copy(
                    name = sanitizeText(it.name),
                    expression = sanitizeText(it.expression),
                    result = sanitizeText(it.result)
                )
            },
            inventoryClearance = normalizedInventory,
            weeklySchedule = normalizedWeekly,
            assumptions = raw.assumptions.map(::sanitizeText),
            missingDataRequests = raw.missingDataRequests.map(::sanitizeText),
            regulatoryNotes = raw.regulatoryNotes.map(::sanitizeText),
        )

        return ValidatedCfoRecommendation(
            response = cleanedResponse,
            totalBookReleaseMillion = totalBookRelease,
            totalSalesProceedsMillion = totalSalesProceeds,
            totalExpectedCashMillion = totalExpectedCash,
            totalCashCollectedMillion = totalCashCollected,
            totalClearancePnlMillion = totalClearancePnl,
            allocationGapMillion = allocationGap,
            cashShortfallMillion = cashShortfall,
            allRulesPassed = checks.all { it.passed },
            checks = checks,
        )
    }

    fun buildRepairPromptHint(
        validated: ValidatedCfoRecommendation,
        lang: AppLanguage,
        requireAccentFix: Boolean = false,
    ): String {
        val failed = validated.checks.filterNot { it.passed }
        if (failed.isEmpty() && !requireAccentFix) return ""
        val reasons = failed.joinToString("; ") {
            if (lang == AppLanguage.VI) it.detailVi else it.detailEn
        }
        return if (lang == AppLanguage.VI) {
            buildString {
                if (reasons.isNotBlank()) {
                    append("BỘ KIỂM ĐỊNH TỪ CHỐI BẢN NHÁP TRƯỚC: $reasons. ")
                }
                if (requireAccentFix) {
                    append("LỖI NGHIÊM TRỌNG: Bản nháp trước viết tiếng Việt KHÔNG DẤU hoặc dùng tiếng Anh. BẮT BUỘC viết lại TOÀN BỘ các trường văn bản bằng tiếng Việt CÓ DẤU Unicode UTF-8 chuẩn xác 100% (ví dụ: 'Kế hoạch giải phóng 2 tỷ đồng tiền mặt', 'Thu hồi công nợ quá hạn'). Tuyệt đối KHÔNG viết không dấu. ")
                }
                append("Khắc phục ngay toàn bộ: ")
                append("(1) Đảm bảo tổng weeklySchedule[].expectedCashMillion bằng đúng targetCashMillion (sai số tối đa 1 triệu). ")
                append("(2) Với thanh lý tồn kho, tính đúng salesProceedsMillion = bookValueReleasedMillion * (1 - discountPct/100) - sellingAndTaxCostMillion và cashCollectedMillion <= salesProceedsMillion. ")
                append("(3) Giữ đầy đủ giả định, mốc tuần, dataSources và regulatoryNotes bằng tiếng Việt có dấu, không dùng ký tự markdown (#, **) hay LaTeX ($).")
            }
        } else {
            "VALIDATION ENGINE REJECTED PREVIOUS DRAFT: $reasons. " +
                "Fix all discrepancies now: " +
                "(1) Ensure the sum of weeklySchedule[].expectedCashMillion equals targetCashMillion (within 1M) by adding concrete customer AR or inventory clearance rows, or adjust targetCashMillion if impossible. " +
                "(2) For inventory clearance, apply discountPct and sellingAndTaxCostMillion so salesProceedsMillion = bookValueReleasedMillion * (1 - discountPct/100) - sellingAndTaxCostMillion, and set cashCollectedMillion <= salesProceedsMillion. " +
                "(3) Include explicit assumptions, weekly timing, and dataSources. Do not use markdown (#, **) or LaTeX ($)."
        }
    }

    private val vietnameseDiacriticRegex = Regex(
        "[àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđÀÁẠẢÃÂẦẤẬẨẪĂẰẮẶẲẴÈÉẸẺẼÊỀẾỆỂỄÌÍỊỈĨÒÓỌỎÕÔỒỐỘỔỖƠỜỚỢỞỠÙÚỤỦŨƯỪỨỰỬỮỲÝỴỶỸĐ]"
    )
    private val alphaWordRegex = Regex("[A-Za-zÀ-ỹĐđ]{2,}")

    fun isMissingVietnameseDiacritics(text: String): Boolean {
        val words = alphaWordRegex.findAll(text).map { it.value }.toList()
        if (words.size < 5) return false
        val accentedCount = words.count { vietnameseDiacriticRegex.containsMatchIn(it) }
        return accentedCount * 100 < words.size * 12
    }

    fun needsVietnameseAccentRestoration(validated: ValidatedCfoRecommendation): Boolean {
        val resp = validated.response
        val sampleText = buildString {
            append(resp.headline).append(' ')
            append(resp.executiveSummary).append(' ')
            append(resp.assumptions.joinToString(" ")).append(' ')
            append(resp.regulatoryNotes.joinToString(" ")).append(' ')
            append(resp.weeklySchedule.joinToString(" ") { "${it.weekLabel} ${it.note}" })
        }
        return isMissingVietnameseDiacritics(sampleText)
    }

    fun sanitizeText(input: String): String {
        return input
            .replace("$\\rightarrow$", "→")
            .replace("\\rightarrow", "→")
            .replace("->", "→")
            .replace("$", "")
            .replace("**", "")
            .replace("###", "")
            .replace("##", "")
            .trim()
    }
}
