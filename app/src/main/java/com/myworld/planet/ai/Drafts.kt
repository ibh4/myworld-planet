package com.myworld.planet.ai

import com.myworld.planet.data.EventType
import kotlinx.serialization.Serializable

/** 模型输出的原始结构，字段名与提示词约定一致。 */
@Serializable
data class AiExpenseDraft(
    val amount_text: String = "",
    val currency: String = "",
    val category: String = "",
)

@Serializable
data class AiItemDraft(
    val name: String = "",
    val brand_model: String = "",
    val storage_location: String = "",
    val warranty_text: String = "",
)

@Serializable
data class AiIntentDraft(
    val title: String = "",
    val due_text: String = "",
    val due_date: String? = null,
    val checklist: List<String> = emptyList(),
)

@Serializable
data class AiEvidence(
    val field: String = "",
    val source_text: String = "",
)

@Serializable
data class AiDraft(
    val title: String = "",
    val summary: String = "",
    val visible_text: String = "",
    /** 图片文字的中文大意；图片文字本身是中文或为空时留空。 */
    val visible_text_zh: String = "",
    val event_type: String = "",
    val time_text: String = "",
    val event_date: String? = null,
    val location_text: String = "",
    val expense: AiExpenseDraft = AiExpenseDraft(),
    val item: AiItemDraft = AiItemDraft(),
    val intent: AiIntentDraft = AiIntentDraft(),
    val evidence: List<AiEvidence> = emptyList(),
    val uncertainties: List<String> = emptyList(),
)

/** 经过校验、可直接用于编辑表单的草稿。 */
data class ExtractedDraft(
    val title: String = "",
    val summary: String = "",
    val visibleText: String = "",
    val visibleTextZh: String = "",
    val eventType: EventType = EventType.OTHER,
    val timeText: String = "",
    val eventDate: Long? = null,
    val locationText: String = "",
    val locationLat: Double? = null,
    val locationLon: Double? = null,
    val coordinateSource: String = "text",
    val coordinateAccuracy: String = "text",
    val amountText: String = "",
    val amountFen: Long? = null,
    val currency: String = "CNY",
    val expenseCategory: String = "",
    val itemName: String = "",
    val itemBrandModel: String = "",
    val itemStorage: String = "",
    val itemWarranty: String = "",
    val intentTitle: String = "",
    val intentDueText: String = "",
    val intentDueAt: Long? = null,
    val checklist: List<String> = emptyList(),
    val evidence: List<AiEvidence> = emptyList(),
    val uncertainties: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val rawJson: String = "",
)

sealed class DraftParseResult {
    data class Success(val draft: ExtractedDraft) : DraftParseResult()
    data class Failure(val raw: String, val reason: String) : DraftParseResult()
}
