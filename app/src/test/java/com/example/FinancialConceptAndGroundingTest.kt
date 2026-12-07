package com.example

import com.example.data.AiCfoMessageMapper
import com.example.data.AiFinancialAgent
import com.example.data.AiQuotaExceededException
import com.example.engine.RecommendationValidationEngine
import com.example.i18n.AppLanguage
import com.example.model.AiChatMessage
import com.example.model.DataProvenanceItem
import com.example.model.GeminiModelTier
import com.example.model.GroundedWebSource
import com.example.model.StructuredAiCfoResponse
import com.example.model.WeeklyCashRow
import com.example.ui.components.FinancialConcept
import com.example.ui.components.spec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinancialConceptAndGroundingTest {

    @Test
    fun allFinancialConcepts_haveCompleteAccentedVietnameseTipsAndFormulas() {
        val vietnameseDiacriticRegex = Regex("[àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđÀÁẠẢÃÂẦẤẬẨẪĂẰẮẶẲẴÈÉẸẺẼÊỀẾỆỂỄÌÍỊỈĨÒÓỌỎÕÔỒỐỘỔỖƠỜỚỢỞỠÙÚỤỦŨƯỪỨỰỬỮỲÝỴỶỸĐ]")

        FinancialConcept.entries.forEach { concept ->
            val spec = concept.spec()
            assertTrue("${concept.name} code blank", spec.code.isNotBlank())
            assertTrue("${concept.name} titleVi missing accents", vietnameseDiacriticRegex.containsMatchIn(spec.titleVi))
            assertTrue("${concept.name} summaryVi missing accents", vietnameseDiacriticRegex.containsMatchIn(spec.summaryVi))
            assertTrue("${concept.name} formulaVi blank", spec.formulaVi.isNotBlank())
            assertTrue("${concept.name} benchmarkVi blank", spec.benchmarkVi.isNotBlank())
            assertTrue("${concept.name} tipsVi empty", spec.tipsVi.size >= 2)
            assertTrue("${concept.name} tipsEn empty", spec.tipsEn.size >= 2)
            spec.tipsVi.forEach { tip ->
                assertTrue("${concept.name} tip missing accents: $tip", vietnameseDiacriticRegex.containsMatchIn(tip))
            }
        }
    }

    @Test
    fun validationEngine_sanitizesRegulatoryNotesAndPreservesGroundingAttachableFields() {
        val draft = StructuredAiCfoResponse(
            headline = "Cập nhật **Thông tư** & kế hoạch 1 tỷ",
            executiveSummary = "Tổng quan dòng tiền",
            targetCashMillion = 1000.0,
            horizonLabel = "30 ngày",
            kpiHighlights = emptyList(),
            formulas = emptyList(),
            inventoryClearance = emptyList(),
            weeklySchedule = listOf(
                WeeklyCashRow("Tuần 1-2", "Saigon Co.op", "AR", 1000.0, 1000.0, 0.0, note = "Thu nợ quá hạn")
            ),
            assumptions = listOf("Thu 100% nợ quá hạn theo cam kết"),
            dataSources = listOf(DataProvenanceItem("Sổ cái AR", "INV-2026-104", 94)),
            missingDataRequests = emptyList(),
            confidenceScore = 0.9,
            regulatoryNotes = listOf("### **Nghị định 20/2025**: Kiểm soát lãi vay $\\rightarrow$ 30% EBITDA")
        )

        val validated = RecommendationValidationEngine.validateAndNormalize(draft, AppLanguage.VI)
            .copy(
                regulatoryMarketBrief = "Lãi suất cho vay SME ổn định quanh 7.5%-9.0%/năm.",
                groundedSources = listOf(
                    GroundedWebSource("Cổng thông tin Bộ Tài chính", "https://mof.gov.vn/thong-tu")
                ),
                searchQueriesUsed = listOf("thông tư kế toán thuế doanh nghiệp 2026"),
                modelUsed = GeminiModelTier.GEMINI_3_5_FLASH_LITE,
            )

        assertEquals(listOf("Nghị định 20/2025: Kiểm soát lãi vay → 30% EBITDA"), validated.response.regulatoryNotes)
        assertEquals(1, validated.groundedSources.size)
        assertEquals("https://mof.gov.vn/thong-tu", validated.groundedSources.first().uri)
        assertEquals("Cập nhật Thông tư & kế hoạch 1 tỷ", validated.response.headline)
        assertEquals(GeminiModelTier.GEMINI_3_5_FLASH_LITE, validated.modelUsed)
    }

    @Test
    fun quotaDetectionAndLowerGeminiModelTiers_behaveAccurately() {
        val agent = AiFinancialAgent()

        assertTrue(agent.isQuotaLimitError(AiQuotaExceededException(GeminiModelTier.GEMINI_4_HYDROGEN, "Quota")))
        assertTrue(agent.isQuotaLimitError(IllegalStateException("HTTP 429 RESOURCE_EXHAUSTED")))
        assertTrue(agent.isQuotaLimitError(IllegalStateException("Rate limit exceeded")))
        assertFalse(agent.isQuotaLimitError(IllegalStateException("App Check token invalid HTTP 403")))

        assertEquals(
            listOf(GeminiModelTier.GEMINI_3_8_FLASH, GeminiModelTier.GEMINI_3_5_FLASH_LITE),
            GeminiModelTier.GEMINI_4_HYDROGEN.lowerAlternatives()
        )
        assertEquals(
            listOf(GeminiModelTier.GEMINI_3_5_FLASH_LITE),
            GeminiModelTier.GEMINI_3_8_FLASH.lowerAlternatives()
        )
        assertEquals(
            emptyList<GeminiModelTier>(),
            GeminiModelTier.GEMINI_3_5_FLASH_LITE.lowerAlternatives()
        )
    }

    @Test
    fun vietnameseDiacriticGuardrail_detectsUnaccentedResponses() {
        assertTrue(
            RecommendationValidationEngine.isMissingVietnameseDiacritics(
                "Ke hoach giai phong 2 ty tien mat trong 60 ngay cho doanh nghiep"
            )
        )
        assertFalse(
            RecommendationValidationEngine.isMissingVietnameseDiacritics(
                "Kế hoạch giải phóng 2 tỷ tiền mặt trong 60 ngày cho doanh nghiệp"
            )
        )

        val unaccentedDraft = StructuredAiCfoResponse(
            headline = "Ke hoach giai phong 2 ty dong tien mat",
            executiveSummary = "Uu tien thu hoi cong no qua han va xa ton kho cham luan chuyen.",
            targetCashMillion = 2000.0,
            horizonLabel = "60 ngay",
            kpiHighlights = emptyList(),
            formulas = emptyList(),
            inventoryClearance = emptyList(),
            weeklySchedule = listOf(
                WeeklyCashRow("Tuan 1-2", "Saigon Co.op", "AR", 2000.0, 2000.0, 0.0, note = "Thu hoi cong no")
            ),
            assumptions = listOf("Thu hoi dung han theo cam ket"),
            dataSources = listOf(DataProvenanceItem("So cai AR", "INV-1", 95)),
            missingDataRequests = emptyList(),
            confidenceScore = 0.9,
        )
        val unaccentedValidated = RecommendationValidationEngine.validateAndNormalize(unaccentedDraft, AppLanguage.VI)
        assertTrue(RecommendationValidationEngine.needsVietnameseAccentRestoration(unaccentedValidated))

        val accentedDraft = unaccentedDraft.copy(
            headline = "Kế hoạch giải phóng 2 tỷ đồng tiền mặt",
            executiveSummary = "Ưu tiên thu hồi công nợ quá hạn và xả tồn kho chậm luân chuyển.",
            weeklySchedule = listOf(
                WeeklyCashRow("Tuần 1-2", "Saigon Co.op", "AR", 2000.0, 2000.0, 0.0, note = "Thu hồi công nợ quá hạn")
            ),
            assumptions = listOf("Thu hồi đúng hạn theo cam kết"),
        )
        val accentedValidated = RecommendationValidationEngine.validateAndNormalize(accentedDraft, AppLanguage.VI)
        assertFalse(RecommendationValidationEngine.needsVietnameseAccentRestoration(accentedValidated))
    }

    @Test
    fun aiCfoMessageMapper_roundTripsUserAndAssistantMessagesLosslessly() {
        val userMessage = AiChatMessage(
            id = "u_1700000000_abc",
            isUser = true,
            text = "Lập kế hoạch thu hồi 2 tỷ tiền mặt trong 60 ngày",
        )
        val userPayload = AiCfoMessageMapper.toFirestoreMap(
            userId = "uid_test_1",
            message = userMessage,
            clientTimestampMillis = 1700000000L,
            modelUsed = GeminiModelTier.GEMINI_4_HYDROGEN,
            createdAtValue = "SERVER_TS",
        )
        assertEquals("USER", userPayload["senderRole"])
        assertFalse(userPayload.containsKey("recommendation"))
        assertFalse(userPayload.containsKey("isUser"))
        val decodedUser = AiCfoMessageMapper.fromFirestoreMap("u_1700000000_abc", userPayload)!!
        assertTrue(decodedUser.isUser)
        assertEquals(userMessage.text, decodedUser.text)
        assertEquals(null, decodedUser.validatedRecommendation)

        val draft = StructuredAiCfoResponse(
            headline = "Kế hoạch 2 tỷ đồng trong 60 ngày",
            executiveSummary = "Tập trung thu hồi công nợ quá hạn và giải phóng tồn kho chậm luân chuyển.",
            targetCashMillion = 2000.0,
            horizonLabel = "60 ngày",
            kpiHighlights = emptyList(),
            formulas = emptyList(),
            inventoryClearance = emptyList(),
            weeklySchedule = listOf(
                WeeklyCashRow("Tuần 1-2", "Saigon Co.op", "AR", 2000.0, 2000.0, 0.0, note = "Thu hồi công nợ quá hạn")
            ),
            assumptions = listOf("Thu đúng cam kết"),
            dataSources = listOf(DataProvenanceItem("Sổ cái AR", "INV-2026-01", 95)),
            missingDataRequests = emptyList(),
            confidenceScore = 0.92,
            regulatoryNotes = listOf("Thông tư 99/2025/TT-BTC"),
        )
        val validated = RecommendationValidationEngine.validateAndNormalize(draft, AppLanguage.VI).copy(
            regulatoryMarketBrief = "Lãi suất cho vay SME dao động 7.5%-9.0%/năm.",
            groundedSources = listOf(GroundedWebSource("Bộ Tài chính", "https://mof.gov.vn")),
            searchQueriesUsed = listOf("thông tư kế toán 2026"),
            modelUsed = GeminiModelTier.GEMINI_3_8_FLASH,
        )
        val assistantMsg = AiChatMessage(
            id = "ai_1700000001_abc",
            isUser = false,
            text = validated.response.executiveSummary,
            validatedRecommendation = validated,
        )
        val assistantPayload = AiCfoMessageMapper.toFirestoreMap(
            userId = "uid_test_1",
            message = assistantMsg,
            clientTimestampMillis = 1700000001L,
            modelUsed = GeminiModelTier.GEMINI_3_8_FLASH,
            createdAtValue = "SERVER_TS",
        )
        assertEquals("ASSISTANT", assistantPayload["senderRole"])
        assertTrue(assistantPayload.containsKey("recommendation"))
        val decodedAssistant = AiCfoMessageMapper.fromFirestoreMap("ai_1700000001_abc", assistantPayload)!!
        assertFalse(decodedAssistant.isUser)
        assertEquals(validated.response.headline, decodedAssistant.validatedRecommendation?.response?.headline)
        assertEquals(validated.weeklyScheduleOrNullSize(), decodedAssistant.validatedRecommendation?.response?.weeklySchedule?.size)
        assertEquals(GeminiModelTier.GEMINI_3_8_FLASH, decodedAssistant.validatedRecommendation?.modelUsed)
        assertEquals("https://mof.gov.vn", decodedAssistant.validatedRecommendation?.groundedSources?.firstOrNull()?.uri)
    }

    private fun com.example.model.ValidatedCfoRecommendation.weeklyScheduleOrNullSize(): Int =
        response.weeklySchedule.size
}
