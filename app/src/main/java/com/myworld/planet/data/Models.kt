package com.myworld.planet.data

/** 事件类型，与产品信息架构保持一致。 */
enum class EventType(val key: String, val label: String) {
    TRAVEL("TRAVEL", "旅行"),
    SHOPPING("SHOPPING", "购物"),
    STUDY("STUDY", "学习"),
    LIFE("LIFE", "生活"),
    WORK("WORK", "工作"),
    COMPETITION("COMPETITION", "比赛"),
    OTHER("OTHER", "其他");

    companion object {
        fun fromKey(key: String?): EventType =
            entries.firstOrNull { it.key == key } ?: OTHER

        fun fromLabel(label: String?): EventType =
            entries.firstOrNull { it.label == label } ?: OTHER
    }
}

/** 意图状态。 */
enum class IntentStatus(val key: String, val label: String) {
    PENDING_CONFIRM("PENDING_CONFIRM", "待确认"),
    TODO("TODO", "待处理"),
    IN_PROGRESS("IN_PROGRESS", "进行中"),
    DONE("DONE", "已完成"),
    EXPIRED("EXPIRED", "已失效");

    companion object {
        fun fromKey(key: String?): IntentStatus =
            entries.firstOrNull { it.key == key } ?: TODO
    }
}

/** 消费类型。 */
enum class ExpenseKind(val key: String, val label: String) {
    EXPENSE("EXPENSE", "支出"),
    INCOME("INCOME", "收入"),
    REFUND("REFUND", "退款")
}

/** 分类常量（与需求中的分类对应）。 */
object Categories {
    val expense = listOf("餐饮", "交通", "旅行", "购物", "家居", "数码", "学习", "医疗", "其他")
    val intent = listOf("比赛", "想买", "想去", "学习", "生活任务", "设备维护", "其他")
}

data class SourceRecord(
    val id: String,
    val type: String,
    val rawText: String,
    val imagePath: String?,
    val thumbPath: String?,
    val modelText: String?,
    val draftJson: String?,
    val source: String,
    val createdAt: Long,
    val updatedAt: Long,
    val isSample: Boolean,
)

data class Event(
    val id: String,
    val title: String,
    val summary: String,
    val eventType: EventType,
    val eventTime: Long?,
    val timeText: String,
    val placeId: String?,
    val sourceRecordId: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val isSample: Boolean,
)

data class Place(
    val id: String,
    val name: String,
    val latitude: Double?,
    val longitude: Double?,
    val coordinateSource: String,
    val accuracy: String,
    val confirmed: Boolean,
    val isSample: Boolean,
)

data class Expense(
    val id: String,
    val amountFen: Long,
    val currency: String,
    val kind: ExpenseKind,
    val category: String,
    val occurredAt: Long?,
    val placeId: String?,
    val eventId: String?,
    val sourceRecordId: String?,
    val isSample: Boolean,
)

data class Item(
    val id: String,
    val name: String,
    val brandModel: String,
    val purchaseAt: Long?,
    val priceFen: Long?,
    val storageLocation: String,
    val warrantyText: String,
    val imagePath: String?,
    val thumbPath: String?,
    val sourceRecordId: String?,
    val isSample: Boolean,
)

data class Intent(
    val id: String,
    val title: String,
    val type: String,
    val status: IntentStatus,
    val dueAt: Long?,
    val dueText: String,
    val notes: String,
    val sourceRecordId: String?,
    val reminderAt: Long?,
    val isSample: Boolean,
)

data class ModelSettings(
    val mainPath: String?,
    val mainSize: Long,
    val mainSha256: String?,
    val mmprojPath: String?,
    val mmprojSize: Long,
    val mmprojSha256: String?,
    val name: String,
    val version: String,
    val importedAt: Long?,
)

/** 时间线条目：由事件与地点、关联数据组合而成。 */
data class TimelineEntry(
    val event: Event,
    val place: Place?,
    val thumbPath: String?,
    val imagePath: String?,
    val hasExpense: Boolean,
    val hasItem: Boolean,
    val hasIntent: Boolean,
    val amountFen: Long?,
)

data class DetailBundle(
    val event: Event,
    val place: Place?,
    val record: SourceRecord?,
    val expense: Expense?,
    val item: Item?,
    val intents: List<Intent>,
)

data class WorldStats(
    val memoryCount: Int,
    val placeCount: Int,
    val openIntentCount: Int,
    val monthExpenseFen: Long,
)

/** 星球标记（按坐标聚合后）。 */
data class GlobeMarker(
    val eventId: String,
    val latitude: Double,
    val longitude: Double,
    val category: String,
    val label: String,
    val count: Int,
    val isSample: Boolean,
)

/** 带图片的记录，用于对话里的本地图片模糊检索。 */
data class ImageSearchHit(
    val eventId: String,
    val title: String,
    val summary: String,
    val ocrText: String,
    val rawText: String = "",
    val thumbPath: String?,
    val imagePath: String?,
    val eventTime: Long?,
    val score: Int = 0,
)

/** 端侧对话消息。draftJson 是记录卡片的 JSON，savedEventId 是确认保存后的事件 ID。 */
data class ChatMessage(
    val id: String,
    val role: String,
    val text: String,
    val imagePath: String? = null,
    val createdAt: Long,
    val draftJson: String? = null,
    val savedEventId: String? = null,
)

/** 保存记录时的统一输入。 */
data class SaveRequest(
    val rawText: String,
    val imagePath: String?,
    val thumbPath: String?,
    val modelText: String?,
    val modelDraftJson: String?,
    val source: String,
    val title: String,
    val summary: String,
    val eventType: EventType,
    val eventTime: Long?,
    val timeText: String,
    val placeName: String,
    val latitude: Double?,
    val longitude: Double?,
    val coordinateSource: String,
    val accuracy: String,
    val placeConfirmed: Boolean,
    val includeExpense: Boolean,
    val amountFen: Long?,
    val expenseKind: ExpenseKind,
    val expenseCategory: String,
    val includeItem: Boolean,
    val itemName: String,
    val itemBrandModel: String,
    val itemStorage: String,
    val itemWarranty: String,
    val includeIntent: Boolean,
    val intentTitle: String,
    val intentType: String,
    val intentDueAt: Long?,
    val intentDueText: String,
    val intentNotes: String,
    val isSample: Boolean = false,
) {
    fun validate(): String? {
        if (title.isBlank()) return "请填写事件标题"
        if (eventTime != null && eventTime < 0) return "事件时间无效"
        if (includeExpense && (amountFen == null || amountFen <= 0)) return "请填写有效的消费金额"
        if (includeExpense && expenseCategory.isBlank()) return "请选择消费分类"
        if (latitude != null && (latitude < -90.0 || latitude > 90.0)) return "纬度必须在 -90 到 90 之间"
        if (longitude != null && (longitude < -180.0 || longitude > 180.0)) return "经度必须在 -180 到 180 之间"
        if (includeItem && itemName.isBlank()) return "请填写物品名称"
        if (includeIntent && intentTitle.isBlank()) return "请填写待办标题"
        return null
    }
}
