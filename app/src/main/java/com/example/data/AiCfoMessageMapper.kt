package com.example.data

import com.example.model.AiChatMessage
import com.example.model.CfoFormulaItem
import com.example.model.CfoKpiItem
import com.example.model.DataProvenanceItem
import com.example.model.GeminiModelTier
import com.example.model.GroundedWebSource
import com.example.model.InventoryClearanceItem
import com.example.model.StructuredAiCfoResponse
import com.example.model.ValidatedCfoRecommendation
import com.example.model.ValidationCheckResult
import com.example.model.WeeklyCashRow

object AiCfoMessageMapper {

    fun toFirestoreMap(
        userId: String,
        message: AiChatMessage,
        clientTimestampMillis: Long,
        modelUsed: GeminiModelTier,
        createdAtValue: Any,
    ): Map<String, Any> {
        val recommendation = message.validatedRecommendation
        val effectiveModel = recommendation?.modelUsed ?: modelUsed
        val effectiveText = message.text.trim().ifBlank {
            recommendation?.response?.executiveSummary?.trim().orEmpty()
                .ifBlank { recommendation?.response?.headline?.trim().orEmpty() }
                .ifBlank { "AI CFO" }
        }.take(4000)

        val map = linkedMapOf<String, Any>(
            "userId" to userId,
            "senderRole" to if (message.isUser) "USER" else "ASSISTANT",
            "text" to effectiveText,
            "modelId" to effectiveModel.modelId.take(64).ifBlank { GeminiModelTier.GEMINI_4_HYDROGEN.modelId },
            "clientTimestampMillis" to clientTimestampMillis.coerceAtLeast(0L),
            "createdAt" to createdAtValue,
        )
        if (!message.isUser && recommendation != null) {
            map["recommendation"] = recommendationToMap(recommendation)
        }
        return map
    }

    fun fromFirestoreMap(
        id: String,
        data: Map<String, Any?>,
    ): AiChatMessage? {
        val senderRole = (data["senderRole"] as? String)?.uppercase() ?: return null
        val isUser = senderRole == "USER"
        val text = (data["text"] as? String).orEmpty()
        if (!isUser && senderRole != "ASSISTANT") return null
        val recMap = asStringAnyMap(data["recommendation"])
        val validatedRecommendation = if (!isUser && recMap != null) {
            recommendationFromMap(recMap)
        } else {
            null
        }
        return AiChatMessage(
            id = id,
            isUser = isUser,
            text = text,
            isStreaming = false,
            statusLabel = null,
            validatedRecommendation = validatedRecommendation,
        )
    }

    fun extractClientTimestampMillis(data: Map<String, Any?>): Long {
        return (data["clientTimestampMillis"] as? Number)?.toLong() ?: 0L
    }

    fun recommendationToMap(rec: ValidatedCfoRecommendation): Map<String, Any> {
        val resp = rec.response
        val responseMap = linkedMapOf<String, Any>(
            "headline" to resp.headline.trim().ifBlank { "AI CFO" }.take(400),
            "executiveSummary" to resp.executiveSummary.trim().ifBlank { resp.headline.trim().ifBlank { "AI CFO" } }.take(4000),
            "targetCashMillion" to resp.targetCashMillion.coerceAtLeast(0.0),
            "horizonLabel" to resp.horizonLabel.trim().take(120),
            "confidenceScore" to resp.confidenceScore.coerceIn(0.0, 1.0),
            "kpiHighlights" to resp.kpiHighlights.take(12).map { kpi ->
                mapOf(
                    "label" to kpi.label.take(120),
                    "valueText" to kpi.valueText.take(120),
                    "tone" to kpi.tone.take(32),
                )
            },
            "formulas" to resp.formulas.take(10).map { f ->
                mapOf(
                    "name" to f.name.take(120),
                    "expression" to f.expression.take(300),
                    "result" to f.result.take(120),
                )
            },
            "inventoryClearance" to resp.inventoryClearance.take(25).map { inv ->
                mapOf(
                    "skuOrGroup" to inv.skuOrGroup.take(120),
                    "bookValueReleasedMillion" to inv.bookValueReleasedMillion,
                    "discountPct" to inv.discountPct,
                    "sellingAndTaxCostMillion" to inv.sellingAndTaxCostMillion,
                    "salesProceedsMillion" to inv.salesProceedsMillion,
                    "cashCollectedMillion" to inv.cashCollectedMillion,
                    "grossProfitLossMillion" to inv.grossProfitLossMillion,
                    "paymentTermNote" to inv.paymentTermNote.take(200),
                )
            },
            "weeklySchedule" to resp.weeklySchedule.take(25).map { row ->
                mapOf(
                    "weekLabel" to row.weekLabel.take(60),
                    "sourceEntity" to row.sourceEntity.take(120),
                    "sourceCategory" to row.sourceCategory.take(32),
                    "bookReleaseMillion" to row.bookReleaseMillion,
                    "expectedCashMillion" to row.expectedCashMillion,
                    "cashCollectedMillion" to row.cashCollectedMillion,
                    "cumulativeExpectedMillion" to row.cumulativeExpectedMillion,
                    "cashShortfallMillion" to row.cashShortfallMillion,
                    "note" to row.note.take(240),
                )
            },
            "assumptions" to resp.assumptions.take(15).map { it.take(300) },
            "dataSources" to resp.dataSources.take(15).map { ds ->
                mapOf(
                    "sourceName" to ds.sourceName.take(120),
                    "metricOrRecord" to ds.metricOrRecord.take(160),
                    "confidencePct" to ds.confidencePct,
                )
            },
            "missingDataRequests" to resp.missingDataRequests.take(15).map { it.take(300) },
            "regulatoryNotes" to resp.regulatoryNotes.take(15).map { it.take(400) },
        )

        return linkedMapOf(
            "response" to responseMap,
            "totalBookReleaseMillion" to rec.totalBookReleaseMillion,
            "totalSalesProceedsMillion" to rec.totalSalesProceedsMillion,
            "totalExpectedCashMillion" to rec.totalExpectedCashMillion,
            "totalCashCollectedMillion" to rec.totalCashCollectedMillion,
            "totalClearancePnlMillion" to rec.totalClearancePnlMillion,
            "allocationGapMillion" to rec.allocationGapMillion,
            "cashShortfallMillion" to rec.cashShortfallMillion,
            "allRulesPassed" to rec.allRulesPassed,
            "checks" to rec.checks.take(12).map { chk ->
                mapOf(
                    "ruleId" to chk.ruleId.take(32),
                    "passed" to chk.passed,
                    "titleVi" to chk.titleVi.take(160),
                    "titleEn" to chk.titleEn.take(160),
                    "detailVi" to chk.detailVi.take(400),
                    "detailEn" to chk.detailEn.take(400),
                )
            },
            "regulatoryMarketBrief" to rec.regulatoryMarketBrief.take(4000),
            "groundedSources" to rec.groundedSources.take(12).map { src ->
                mapOf(
                    "title" to src.title.take(200),
                    "uri" to src.uri.take(500),
                )
            },
            "searchQueriesUsed" to rec.searchQueriesUsed.take(12).map { it.take(200) },
            "modelId" to rec.modelUsed.modelId.take(64),
        )
    }

    fun recommendationFromMap(recMap: Map<String, Any?>): ValidatedCfoRecommendation? {
        val respMap = asStringAnyMap(recMap["response"]) ?: return null

        val kpis = asMapList(respMap["kpiHighlights"]).map { m ->
            CfoKpiItem(
                label = (m["label"] as? String).orEmpty(),
                valueText = (m["valueText"] as? String).orEmpty(),
                tone = (m["tone"] as? String) ?: "NEUTRAL",
            )
        }
        val formulas = asMapList(respMap["formulas"]).map { m ->
            CfoFormulaItem(
                name = (m["name"] as? String).orEmpty(),
                expression = (m["expression"] as? String).orEmpty(),
                result = (m["result"] as? String).orEmpty(),
            )
        }
        val clearance = asMapList(respMap["inventoryClearance"]).map { m ->
            InventoryClearanceItem(
                skuOrGroup = (m["skuOrGroup"] as? String).orEmpty(),
                bookValueReleasedMillion = asDouble(m["bookValueReleasedMillion"]),
                discountPct = asDouble(m["discountPct"]),
                sellingAndTaxCostMillion = asDouble(m["sellingAndTaxCostMillion"]),
                salesProceedsMillion = asDouble(m["salesProceedsMillion"]),
                cashCollectedMillion = asDouble(m["cashCollectedMillion"]),
                grossProfitLossMillion = asDouble(m["grossProfitLossMillion"]),
                paymentTermNote = (m["paymentTermNote"] as? String).orEmpty(),
            )
        }
        val weekly = asMapList(respMap["weeklySchedule"]).map { m ->
            WeeklyCashRow(
                weekLabel = (m["weekLabel"] as? String).orEmpty(),
                sourceEntity = (m["sourceEntity"] as? String).orEmpty(),
                sourceCategory = (m["sourceCategory"] as? String).orEmpty(),
                bookReleaseMillion = asDouble(m["bookReleaseMillion"]),
                expectedCashMillion = asDouble(m["expectedCashMillion"]),
                cashCollectedMillion = asDouble(m["cashCollectedMillion"]),
                cumulativeExpectedMillion = asDouble(m["cumulativeExpectedMillion"]),
                cashShortfallMillion = asDouble(m["cashShortfallMillion"]),
                note = (m["note"] as? String).orEmpty(),
            )
        }
        val dataSources = asMapList(respMap["dataSources"]).map { m ->
            DataProvenanceItem(
                sourceName = (m["sourceName"] as? String).orEmpty(),
                metricOrRecord = (m["metricOrRecord"] as? String).orEmpty(),
                confidencePct = (m["confidencePct"] as? Number)?.toInt() ?: 0,
            )
        }

        val response = StructuredAiCfoResponse(
            headline = (respMap["headline"] as? String).orEmpty(),
            executiveSummary = (respMap["executiveSummary"] as? String).orEmpty(),
            targetCashMillion = asDouble(respMap["targetCashMillion"]),
            horizonLabel = (respMap["horizonLabel"] as? String).orEmpty(),
            kpiHighlights = kpis,
            formulas = formulas,
            inventoryClearance = clearance,
            weeklySchedule = weekly,
            assumptions = asStringList(respMap["assumptions"]),
            dataSources = dataSources,
            missingDataRequests = asStringList(respMap["missingDataRequests"]),
            confidenceScore = asDouble(respMap["confidenceScore"]),
            regulatoryNotes = asStringList(respMap["regulatoryNotes"]),
        )

        val checks = asMapList(recMap["checks"]).map { m ->
            ValidationCheckResult(
                ruleId = (m["ruleId"] as? String).orEmpty(),
                passed = (m["passed"] as? Boolean) ?: false,
                titleVi = (m["titleVi"] as? String).orEmpty(),
                titleEn = (m["titleEn"] as? String).orEmpty(),
                detailVi = (m["detailVi"] as? String).orEmpty(),
                detailEn = (m["detailEn"] as? String).orEmpty(),
            )
        }
        val groundedSources = asMapList(recMap["groundedSources"]).map { m ->
            GroundedWebSource(
                title = (m["title"] as? String).orEmpty(),
                uri = (m["uri"] as? String).orEmpty(),
            )
        }
        val rawModelId = (recMap["modelId"] as? String).orEmpty()
        val modelTier = GeminiModelTier.entries.firstOrNull { it.modelId == rawModelId }
            ?: GeminiModelTier.GEMINI_4_HYDROGEN

        return ValidatedCfoRecommendation(
            response = response,
            totalBookReleaseMillion = asDouble(recMap["totalBookReleaseMillion"]),
            totalSalesProceedsMillion = asDouble(recMap["totalSalesProceedsMillion"]),
            totalExpectedCashMillion = asDouble(recMap["totalExpectedCashMillion"]),
            totalCashCollectedMillion = asDouble(recMap["totalCashCollectedMillion"]),
            totalClearancePnlMillion = asDouble(recMap["totalClearancePnlMillion"]),
            allocationGapMillion = asDouble(recMap["allocationGapMillion"]),
            cashShortfallMillion = asDouble(recMap["cashShortfallMillion"]),
            allRulesPassed = (recMap["allRulesPassed"] as? Boolean) ?: false,
            checks = checks,
            regulatoryMarketBrief = (recMap["regulatoryMarketBrief"] as? String).orEmpty(),
            groundedSources = groundedSources,
            searchQueriesUsed = asStringList(recMap["searchQueriesUsed"]),
            modelUsed = modelTier,
        )
    }

    private fun asDouble(value: Any?): Double = (value as? Number)?.toDouble() ?: 0.0

    private fun asStringAnyMap(value: Any?): Map<String, Any?>? {
        val raw = value as? Map<*, *> ?: return null
        val out = LinkedHashMap<String, Any?>(raw.size)
        for ((k, v) in raw) {
            if (k is String) out[k] = v
        }
        return out
    }

    private fun asMapList(value: Any?): List<Map<String, Any?>> {
        val raw = value as? List<*> ?: return emptyList()
        return raw.mapNotNull { asStringAnyMap(it) }
    }

    private fun asStringList(value: Any?): List<String> {
        val raw = value as? List<*> ?: return emptyList()
        return raw.mapNotNull { it as? String }
    }
}
