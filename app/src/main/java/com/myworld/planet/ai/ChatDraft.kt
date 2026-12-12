package com.myworld.planet.ai

import com.myworld.planet.data.EventType
import com.myworld.planet.data.ExpenseKind
import com.myworld.planet.data.SaveRequest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDateTime

/**
 * 对话里生成的记录卡片：用户确认后才会写入正式数据。
 * source 为 "ai" 表示端侧模型整理，"local" 表示本地规则整理（非 AI），界面必须如实标注。
 */
@Serializable
data class ChatDraft(
    val title: String = "",
    val summary: String = "",
    val eventType: String = "LIFE",
    val timeText: String = "",
    val eventDate: Long? = null,
    /** 时间是否精确到钟点；只有日期时界面不显示 00:00。 */
    val hasClock: Boolean = false,
    val locationText: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val amountFen: Long? = null,
    val expenseCategory: String = "",
    val itemName: String = "",
    val itemStorage: String = "",
    val intentTitle: String = "",
    val intentDueText: String = "",
    val intentDueAt: Long? = null,
    val source: String = "local",
    val rawText: String = "",
    val imagePath: String? = null,
    val thumbPath: String? = null,
    val notes: List<String> = emptyList(),
) {
    val isAi: Boolean get() = source == "ai"

    fun toSaveRequest(): SaveRequest = SaveRequest(
        rawText = rawText,
        imagePath = imagePath,
        thumbPath = thumbPath,
        modelText = null,
        modelDraftJson = null,
        source = if (isAi) "ai" else "manual",
        title = title,
        summary = summary,
        eventType = EventType.fromKey(eventType),
        eventTime = eventDate,
        timeText = timeText,
        placeName = locationText,
        latitude = latitude,
        longitude = longitude,
        coordinateSource = if (latitude != null && longitude != null) "city_center" else "text",
        accuracy = if (latitude != null && longitude != null) "city" else "text",
        // 城市级坐标必须由用户单独确认，对话卡片不会自动勾选。
        placeConfirmed = false,
        includeExpense = amountFen != null && amountFen > 0,
        amountFen = amountFen,
        expenseKind = ExpenseKind.EXPENSE,
        expenseCategory = expenseCategory.ifBlank { "其他" },
        includeItem = itemName.isNotBlank(),
        itemName = itemName,
        itemBrandModel = "",
        itemStorage = itemStorage,
        itemWarranty = "",
        includeIntent = intentTitle.isNotBlank(),
        intentTitle = intentTitle,
        intentType = "其他",
        intentDueAt = intentDueAt,
        intentDueText = intentDueText,
        intentNotes = "",
    )
}

/** 记录意图识别：判断一句对话是不是在“让我记点什么”。 */
object ChatRecordCue {

    /** 明确要求记录或提醒的动词。 */
    private val explicit = Regex(
        "记一下|记下|帮我记|记录一下|记录|提醒我|提醒|记得|别忘了|别忘|待办|备忘|定个|设个|安排",
    )

    /** 消费、出行、报名等本身就可记录的内容。 */
    private val content = Regex(
        "买了|购买|花了|花费|付了|消费|吃了|去了|到了|订了|预约|报名|发票|订单|小票|机票|车票|酒店|比赛|元|块|¥|￥",
    )

    /** 提问：没有明确记录动词时不当作记录，避免把“今天该联系谁”做成卡片。 */
    private val question = Regex("[?？]|吗|谁|怎么|什么|如何|多少|哪")

    private val cuePrefix = Regex(
        "^(请|麻烦|帮我|给我|替我)?(记一下|记下|记录一下|记录|提醒我|提醒一下|提醒|记得|别忘了|别忘|" +
            "定个|设个|安排一下|安排|备忘|待办)[:：，,\\s]*",
    )

    fun looksLikeRecord(text: String): Boolean {
        val value = text.trim()
        if (value.isBlank()) return false
        if (explicit.containsMatchIn(value)) return true
        if (question.containsMatchIn(value)) return false
        return content.containsMatchIn(value)
    }

    fun hasExplicitCue(text: String): Boolean = explicit.containsMatchIn(text)

    /** 去掉句首的记录动词，得到真正要记的内容。 */
    fun stripCue(text: String): String {
        var result = text.trim()
        while (true) {
            val next = cuePrefix.replace(result, "").trim()
            if (next == result) break
            result = next
        }
        return result.trim('。', '！', '!', '，', ',', '；', ';', '：', ':', ' ')
    }
}

/** 把模型草稿或本地规则草稿整理成对话卡片，并补上相对时间换算。 */
object ChatDraftBuilder {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(draft: ChatDraft): String = json.encodeToString(ChatDraft.serializer(), draft)

    fun decode(text: String?): ChatDraft? {
        if (text.isNullOrBlank()) return null
        return runCatching { json.decodeFromString(ChatDraft.serializer(), text) }.getOrNull()
    }

    /** 本地规则整理（非 AI）。 */
    fun fromText(
        rawText: String,
        imagePath: String? = null,
        thumbPath: String? = null,
        now: LocalDateTime = LocalDateTime.now(),
    ): ChatDraft = fromExtracted(
        LocalRules.extract(rawText, now.toLocalDate()),
        rawText,
        "local",
        imagePath,
        thumbPath,
        now,
    )

    /** 端侧模型整理。 */
    fun fromModel(
        draft: ExtractedDraft,
        rawText: String,
        imagePath: String? = null,
        thumbPath: String? = null,
        now: LocalDateTime = LocalDateTime.now(),
    ): ChatDraft = fromExtracted(draft, rawText, "ai", imagePath, thumbPath, now)

    private fun fromExtracted(
        draft: ExtractedDraft,
        rawText: String,
        source: String,
        imagePath: String?,
        thumbPath: String?,
        now: LocalDateTime,
    ): ChatDraft {
        val remainder = ChatRecordCue.stripCue(rawText).ifBlank { rawText.trim() }
        // 模型与本地规则都只保留相对时间原文；这里统一换算成本机时间。
        val hit = RelativeTime.resolve(rawText, now)
            ?: draft.timeText.takeIf { it.isNotBlank() }?.let { RelativeTime.resolve(it, now) }
        val eventDate = draft.eventDate ?: hit?.epochMillis
        val timeText = hit?.text?.takeIf { it.isNotBlank() } ?: draft.timeText

        var intentTitle = draft.intentTitle
        var intentDueText = draft.intentDueText
        var intentDueAt = draft.intentDueAt
            ?: draft.intentDueText.takeIf { it.isNotBlank() }?.let { RelativeTime.resolve(it, now)?.epochMillis }
            ?: hit?.epochMillis
        if (intentTitle.isBlank() && ChatRecordCue.hasExplicitCue(rawText)) {
            val withoutTime = hit?.text?.let { remainder.replace(it, "") }?.trim().orEmpty()
            intentTitle = if (withoutTime.length >= 3) withoutTime else remainder
            intentDueText = intentDueText.ifBlank { hit?.text.orEmpty() }
        }
        if (intentTitle.isBlank()) intentDueAt = null

        // 已经换算出具体时间的，不再显示“相对描述 / 未给出确定日期”的旧提示。
        val notes = (draft.warnings + draft.uncertainties)
            .filterNot { hit != null && (it.contains("相对描述") || it.contains("未给出确定日期")) }
            .distinct()
            .take(4)
        val baseTitle = draft.title.trim()
        val title = when {
            ChatRecordCue.hasExplicitCue(rawText) -> remainder.take(20)
            baseTitle.isNotBlank() -> baseTitle
            else -> remainder.take(20)
        }.ifBlank { "生活记录" }
        return ChatDraft(
            title = title,
            summary = draft.summary.ifBlank { remainder },
            eventType = draft.eventType.key,
            timeText = timeText,
            eventDate = eventDate,
            hasClock = hit?.hasClock == true,
            locationText = draft.locationText,
            latitude = draft.locationLat,
            longitude = draft.locationLon,
            amountFen = draft.amountFen,
            expenseCategory = draft.expenseCategory,
            itemName = draft.itemName,
            itemStorage = draft.itemStorage,
            intentTitle = intentTitle,
            intentDueText = intentDueText,
            intentDueAt = intentDueAt,
            source = source,
            rawText = rawText,
            imagePath = imagePath,
            thumbPath = thumbPath,
            notes = notes,
        )
    }
}
