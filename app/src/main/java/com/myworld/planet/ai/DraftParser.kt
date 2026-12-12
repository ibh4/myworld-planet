package com.myworld.planet.ai

import com.myworld.planet.data.Categories
import com.myworld.planet.data.EventType
import com.myworld.planet.data.Money
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 模型输出解析器：
 * 1. 从可能包含解释文字的响应中提取 JSON；
 * 2. 做结构、类型与取值范围校验；
 * 3. 无法解析时返回 Failure，调用方必须保留用户输入并展示原始内容。
 *
 * 该解析器不执行任何网络操作，可在 JVM 单元测试中直接运行。
 */
object DraftParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val dateFormats = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("yyyy/M/d"),
        DateTimeFormatter.ofPattern("yyyy年M月d日"),
        DateTimeFormatter.ofPattern("yyyy.M.d"),
    )

    /**
     * @param sourceText 用户的原始输入；提供后会用它判断模型给出的待办是否有依据。
     */
    fun parse(raw: String, sourceText: String = ""): DraftParseResult {
        if (raw.isBlank()) return DraftParseResult.Failure(raw, "模型返回为空")
        val cleaned = stripThink(raw)
        val complete = extractJson(cleaned)
        if (complete != null) {
            val parsed = runCatching { json.decodeFromString(AiDraft.serializer(), complete) }.getOrNull()
            if (parsed != null) return DraftParseResult.Success(toExtractedDraft(parsed, raw, sourceText))
        }
        // 模型输出被截断时补全括号再试；仍然失败则按字段提取。
        for (candidate in repairCandidates(cleaned)) {
            val parsed = runCatching { json.decodeFromString(AiDraft.serializer(), candidate) }.getOrNull()
                ?: continue
            val draft = toExtractedDraft(parsed, raw, sourceText)
            return DraftParseResult.Success(
                draft.copy(warnings = draft.warnings + "模型输出不完整，已自动补全，请核对"),
            )
        }
        val loose = looseDraft(cleaned)
        if (loose != null) {
            val draft = toExtractedDraft(loose, raw, sourceText)
            return DraftParseResult.Success(
                draft.copy(warnings = draft.warnings + "模型输出不完整，已按字段提取，请核对"),
            )
        }
        return DraftParseResult.Failure(raw, "未找到可解析的 JSON 内容")
    }

    /** 去掉思维链：模型先写 <think> 再写 JSON 时，只看最后一个 </think> 之后的内容。 */
    private fun stripThink(raw: String): String {
        val end = raw.lastIndexOf("</think>")
        return if (end >= 0) raw.substring(end + "</think>".length) else raw
    }

    /** 输出被截断时，尝试补齐引号与括号；并给出“丢掉最后一个未写完字段”的候选。 */
    private fun repairCandidates(text: String): List<String> {
        val start = text.indexOf('{')
        if (start < 0) return emptyList()
        val body = text.substring(start)
        val results = mutableListOf(closeJson(body))
        val lastComma = body.lastIndexOf(',')
        if (lastComma > 0) results += closeJson(body.substring(0, lastComma))
        return results
    }

    private fun closeJson(body: String): String {
        var depth = 0
        var inString = false
        var escaped = false
        for (char in body) {
            if (inString) {
                when {
                    escaped -> escaped = false
                    char == '\\' -> escaped = true
                    char == '"' -> inString = false
                }
            } else {
                when (char) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> depth--
                }
            }
        }
        val builder = StringBuilder(body)
        if (inString) builder.append('"')
        var trimmed = builder.toString().trimEnd()
        if (trimmed.endsWith(":")) trimmed += "\"\""
        if (trimmed.endsWith(",")) trimmed = trimmed.dropLast(1)
        builder.setLength(0)
        builder.append(trimmed)
        repeat(depth.coerceAtLeast(0)) { builder.append('}') }
        return builder.toString()
    }

    /** 最后兜底：直接用正则把已写出来的字段抠出来，保证用户至少能看到草稿。 */
    private fun looseDraft(text: String): AiDraft? {
        fun field(name: String): String = Regex("\"" + name + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
            .find(text)?.groupValues?.get(1)?.let { unescape(it) }.orEmpty()

        fun blockField(block: String, name: String): String = Regex(
            "\"" + block + "\"\\s*:\\s*\\{[^{}]*?\"" + name + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"",
        ).find(text)?.groupValues?.get(1)?.let { unescape(it) }.orEmpty()

        val title = field("title")
        val summary = field("summary")
        val visible = field("visible_text")
        val amount = field("amount_text")
        val itemName = blockField("item", "name")
        val intentTitle = blockField("intent", "title")
        if (title.isBlank() && summary.isBlank() && visible.isBlank() &&
            amount.isBlank() && itemName.isBlank() && intentTitle.isBlank()
        ) {
            return null
        }
        return AiDraft(
            title = title,
            summary = summary,
            visible_text = visible,
            visible_text_zh = field("visible_text_zh"),
            event_type = field("event_type"),
            time_text = field("time_text"),
            event_date = null,
            location_text = field("location_text"),
            expense = AiExpenseDraft(amount, field("currency"), field("category")),
            item = AiItemDraft(
                itemName,
                blockField("item", "brand_model"),
                blockField("item", "storage_location"),
                blockField("item", "warranty_text"),
            ),
            intent = AiIntentDraft(intentTitle, blockField("intent", "due_text"), null),
        )
    }

    private fun unescape(value: String): String = value
        .replace("\\n", "\n")
        .replace("\\\"", "\"")
        .replace("\\\\", "\\")
        .trim()

    /**
     * 取第一个完整的 JSON 对象：按大括号配对，忽略模型在 JSON 后追加的解释文字，
     * 兼容 ```json 代码块、字符串中的大括号与多个对象的情况。
     */
    fun extractJson(raw: String): String? {
        val start = raw.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (index in start until raw.length) {
            val char = raw[index]
            if (inString) {
                when {
                    escaped -> escaped = false
                    char == '\\' -> escaped = true
                    char == '"' -> inString = false
                }
            } else {
                when (char) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) return raw.substring(start, index + 1)
                    }
                }
            }
        }
        return null
    }

    fun toExtractedDraft(draft: AiDraft, rawJson: String, sourceText: String = ""): ExtractedDraft {
        val warnings = mutableListOf<String>()
        val uncertainties = draft.uncertainties.filter { it.isNotBlank() }.toMutableList()

        val amountFen = run {
            val text = draft.expense.amount_text
            if (text.isBlank()) {
                null
            } else {
                val fen = Money.parseYuanToFen(text)
                if (fen == null) {
                    warnings += "金额“$text”无法解析，已忽略，请手动填写"
                    null
                } else if (fen > 100_000_000_000L) {
                    warnings += "金额“$text”超出合理范围，已忽略，请核对"
                    null
                } else {
                    fen
                }
            }
        }

        val category = draft.expense.category.trim().let { value ->
            if (value in Categories.expense) value else CategoryRules.guess(draft.title + draft.summary + draft.visible_text)
        }

        // 小模型容易照抄提示词里的示例待办；原文没有提醒或计划的线索时不保留待办。
        val intentCue = Regex(
            "记得|别忘|提醒|待办|需要买|要买|得买|计划|打算|准备|截止|报名|预约|" +
                "记一下|记下|帮我记|记录|备忘|定个|设个|安排|" +
                "remember|remind|todo|to-do|deadline|plan to|need to|don't forget|dont forget",
            RegexOption.IGNORE_CASE,
        )
        val intentSource = sourceText + "\n" + draft.visible_text
        val intentTitle = draft.intent.title.trim().takeUnless {
            it.isNotBlank() && sourceText.isNotBlank() && !intentCue.containsMatchIn(intentSource)
        }.orEmpty()
        if (draft.intent.due_text.isNotBlank() && draft.intent.due_date.isNullOrBlank()) {
            uncertainties += "待办时间“${draft.intent.due_text}”为相对描述，需用户确认具体日期"
        }
        if (draft.time_text.isNotBlank() && draft.event_date.isNullOrBlank()) {
            uncertainties += "事件时间“${draft.time_text}”未给出确定日期，需用户确认"
        }

        val eventDate = parseDate(draft.event_date)?.takeIf { it > 0 }
        val dueDate = parseDate(draft.intent.due_date)?.takeIf { it > 0 }

        if (draft.visible_text.isBlank() && draft.summary.isBlank() && draft.title.isBlank()) {
            uncertainties += "未能从输入中提取到可靠内容"
        }

        return ExtractedDraft(
            title = draft.title.trim().ifBlank { draft.item.name.trim().let { if (it.isBlank()) "" else "关于$it" } },
            summary = draft.summary.trim(),
            visibleText = draft.visible_text.trim(),
            visibleTextZh = draft.visible_text_zh.trim(),
            eventType = EventType.fromLabel(draft.event_type.trim()).let { type ->
                if (type == EventType.OTHER) KeywordRules.eventType(draft.title + draft.summary + draft.visible_text) else type
            },
            timeText = draft.time_text.trim(),
            eventDate = eventDate,
            locationText = draft.location_text.trim(),
            locationLat = null,
            locationLon = null,
            coordinateSource = "text",
            coordinateAccuracy = "text",
            amountText = draft.expense.amount_text.trim(),
            amountFen = amountFen,
            currency = draft.expense.currency.trim().ifBlank { "CNY" },
            expenseCategory = category,
            itemName = draft.item.name.trim(),
            itemBrandModel = draft.item.brand_model.trim(),
            itemStorage = draft.item.storage_location.trim(),
            itemWarranty = draft.item.warranty_text.trim(),
            intentTitle = intentTitle,
            intentDueText = draft.intent.due_text.trim(),
            intentDueAt = dueDate,
            checklist = draft.intent.checklist.filter { it.isNotBlank() },
            evidence = draft.evidence,
            uncertainties = uncertainties.distinct(),
            warnings = warnings,
            rawJson = rawJson,
        )
    }

    private fun parseDate(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        val text = value.trim()
        if (text.equals("null", ignoreCase = true)) return null
        for (formatter in dateFormats) {
            val parsed = runCatching { LocalDate.parse(text, formatter) }.getOrNull()
            if (parsed != null) {
                return parsed.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }
        }
        return null
    }
}

/** 关键词规则：仅用于兜底分类，不作为“AI 识别结果”展示。 */
object KeywordRules {
    fun eventType(text: String): EventType = when {
        text.contains("比赛") || text.contains("投稿") || text.contains("大赛") -> EventType.COMPETITION
        text.contains("旅行") || text.contains("旅游") || text.contains("出发") -> EventType.TRAVEL
        text.contains("买") || text.contains("购物") || text.contains("订单") -> EventType.SHOPPING
        text.contains("学习") || text.contains("课程") || text.contains("教程") -> EventType.STUDY
        text.contains("工作") || text.contains("会议") -> EventType.WORK
        text.isBlank() -> EventType.OTHER
        else -> EventType.LIFE
    }
}

object CategoryRules {
    private val mapping = listOf(
        "餐饮" to listOf("火锅", "咖啡", "奶茶", "餐厅", "外卖", "早餐", "午餐", "晚餐", "吃"),
        "交通" to listOf("打车", "地铁", "公交", "机票", "火车", "加油"),
        "旅行" to listOf("旅行", "酒店", "民宿", "门票", "景区"),
        "家居" to listOf("家电", "咖啡机", "家具", "清洁", "厨"),
        "数码" to listOf("手机", "电脑", "耳机", "相机", "数码"),
        "学习" to listOf("书", "课程", "培训", "教材"),
        "医疗" to listOf("医院", "药", "体检", "挂号"),
        "购物" to listOf("衣服", "鞋", "购买"),
    )

    fun guess(text: String): String {
        mapping.forEach { (category, keywords) ->
            if (keywords.any { text.contains(it) }) return category
        }
        return "其他"
    }
}
