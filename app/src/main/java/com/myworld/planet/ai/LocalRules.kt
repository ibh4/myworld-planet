package com.myworld.planet.ai

import com.myworld.planet.data.Categories
import com.myworld.planet.data.EventType
import com.myworld.planet.data.Money
import java.time.LocalDate
import java.time.ZoneId

/**
 * 本地规则提取（非 AI）。
 *
 * 说明：这是一个确定性的正则/关键词工具，仅用于在“手动记录”表单里帮助用户少打几个字。
 * 它不调用任何模型，也不会伪装成模型识别结果；界面必须显示“本地规则，非 AI”。
 * 所有结果都需要用户逐项核对后才能保存。
 */
object LocalRules {

    data class City(val name: String, val latitude: Double, val longitude: Double)

    /** 仅含城市级中心坐标，用于用户明确勾选“使用城市级大致位置”时的候选值。 */
    val cities: List<City> = listOf(
        City("北京", 39.9042, 116.4074),
        City("上海", 31.2304, 121.4737),
        City("广州", 23.1291, 113.2644),
        City("深圳", 22.5431, 114.0579),
        City("杭州", 30.2741, 120.1551),
        City("成都", 30.5728, 104.0668),
        City("重庆", 29.5630, 106.5516),
        City("武汉", 30.5928, 114.3055),
        City("西安", 34.3416, 108.9398),
        City("南京", 32.0603, 118.7969),
        City("苏州", 31.2989, 120.5853),
        City("天津", 39.3434, 117.3616),
        City("长沙", 28.2282, 112.9388),
        City("郑州", 34.7466, 113.6254),
        City("青岛", 36.0671, 120.3826),
        City("厦门", 24.4798, 118.0894),
        City("昆明", 25.0389, 102.7183),
        City("大连", 38.9140, 121.6147),
        City("济南", 36.6512, 117.1201),
        City("福州", 26.0745, 119.2965),
        City("合肥", 31.8206, 117.2272),
        City("宁波", 29.8683, 121.5440),
        City("无锡", 31.4912, 120.3119),
        City("佛山", 23.0215, 113.1214),
        City("东莞", 23.0207, 113.7518),
        City("沈阳", 41.8057, 123.4315),
        City("哈尔滨", 45.8038, 126.5349),
        City("长春", 43.8171, 125.3235),
        City("石家庄", 38.0428, 114.5149),
        City("太原", 37.8706, 112.5489),
        City("南昌", 28.6820, 115.8579),
        City("贵阳", 26.6470, 106.6302),
        City("南宁", 22.8170, 108.3665),
        City("兰州", 36.0611, 103.8343),
        City("乌鲁木齐", 43.8256, 87.6168),
        City("呼和浩特", 40.8426, 111.7492),
        City("银川", 38.4872, 106.2309),
        City("西宁", 36.6171, 101.7782),
        City("拉萨", 29.6520, 91.1721),
        City("海口", 20.0442, 110.1999),
        City("三亚", 18.2528, 109.5119),
    )

    private val amountPatterns = listOf(
        Regex("""(?:花费|花了|价格|售价|共计|合计|消费|支付|付款)\s*(?:¥|￥)?\s*([0-9]{1,9}(?:[.,][0-9]{1,2})?)"""),
        Regex("""(?:¥|￥)\s*([0-9]{1,9}(?:[.,][0-9]{1,2})?)"""),
        Regex("""([0-9]{1,9}(?:[.,][0-9]{1,2})?)\s*(?:元|块)"""),
    )
    private val itemPattern = Regex(
        """(?:买了|购买了|入手了|下单了|收了一?)(?:一?(?:台|个|件|只|部|瓶|本|双|套|张|条|袋|盒))?([\u4e00-\u9fa5A-Za-z0-9]{2,12})""",
    )
    private val intentPattern = Regex(
        """(?:记得|别忘了|别忘记|需要|计划|准备|打算|要去|要去买|得去)([^，,。；;！!？?\n]{2,24})""",
    )
    private val storagePattern = Regex("""(?:放在|放到|存放于|收在)([^，,。；;！!？?\n]{1,12})""")
    private val warrantyPattern = Regex("""保修\s*(两年|一年|三年|半年|五年|[0-9]+年|[0-9]+个月)""")

    fun extract(raw: String, today: LocalDate = LocalDate.now()): ExtractedDraft {
        val text = raw.trim()
        if (text.isBlank()) {
            return ExtractedDraft(warnings = listOf("请输入内容后再使用本地规则填充"))
        }
        val warnings = mutableListOf("本地规则提取（非 AI），请逐项核对后再保存")
        val uncertainties = mutableListOf<String>()

        val amountFen = amountPatterns.firstNotNullOfOrNull { pattern ->
            pattern.find(text)?.groupValues?.get(1)?.replace(',', '.')?.let(Money::yuanToFen)
        }
        val amountText = amountPatterns.firstNotNullOfOrNull { pattern ->
            pattern.find(text)?.value
        }.orEmpty()

        val item = itemPattern.find(text)?.groupValues?.get(1)
            ?.trim()
            ?.takeIf { it.length in 2..12 && it !in setOf("一台", "一个", "东西", "商品") }

        val intent = intentPattern.find(text)?.groupValues?.get(1)
            ?.trim()
            ?.trimStart('去', '买', '要', '得')
            ?.trim()
            ?.takeIf { it.length >= 2 }
            ?.let { if (it.startsWith("买")) it else "买$it" }

        val storage = storagePattern.find(text)?.groupValues?.get(1)?.trim()
        val warranty = warrantyPattern.find(text)?.groupValues?.get(1)?.trim()

        val city = cities.firstOrNull { text.contains(it.name) }
        if (city != null) {
            uncertainties += "地点“${city.name}”只能使用城市级大致坐标，需勾选确认后才会显示在地球上"
        }

        val relativeTime = listOf("今天", "昨天", "明天", "下周", "下个月", "下月", "今年", "明年")
            .firstOrNull { text.contains(it) }
        val timeText = when (relativeTime) {
            "今天" -> "今天"
            "昨天" -> "昨天"
            "明天" -> "明天"
            "下周" -> "下周"
            "下个月", "下月" -> "下个月"
            "今年" -> "今年"
            "明年" -> "明年"
            else -> ""
        }
        if (timeText.isNotEmpty()) {
            uncertainties += "时间“$timeText”为相对描述，具体日期需用户确认"
        }
        val eventDate = when (timeText) {
            "今天" -> today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            "昨天" -> today.minusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            else -> null
        }

        val title = when {
            item != null && !item.isBlank() -> "购买$item"
            else -> text.substringBeforeAny("，", ",", "。", "；", ";").take(20).ifBlank { "生活记录" }
        }
        val summary = if (text.length <= 80) text else text.take(80) + "…"

        val eventType = KeywordRules.eventType(text)

        return ExtractedDraft(
            title = title,
            summary = summary,
            visibleText = "",
            eventType = eventType,
            timeText = timeText,
            eventDate = eventDate,
            locationText = city?.name ?: "",
            locationLat = city?.latitude,
            locationLon = city?.longitude,
            coordinateSource = if (city != null) "city_center" else "text",
            coordinateAccuracy = if (city != null) "city" else "text",
            amountText = amountText,
            amountFen = amountFen,
            currency = "CNY",
            expenseCategory = if (amountFen != null) CategoryRules.guess(text) else "",
            itemName = item ?: "",
            itemBrandModel = "",
            itemStorage = storage ?: "",
            itemWarranty = warranty?.let { "$it（起算时间待确认）" } ?: "",
            intentTitle = intent ?: "",
            intentDueText = if (intent != null && timeText.isNotEmpty()) timeText else "",
            intentDueAt = null,
            checklist = emptyList(),
            evidence = emptyList(),
            uncertainties = uncertainties.distinct(),
            warnings = warnings,
            rawJson = "",
        )
    }

    private fun String.substringBeforeAny(vararg delimiters: String): String {
        var end = length
        delimiters.forEach { delimiter ->
            val index = indexOf(delimiter)
            if (index in 0 until end) end = index
        }
        return substring(0, end).trim()
    }

    /** 金额分类兜底，与 DraftParser 共用规则。 */
    fun guessExpenseCategory(text: String): String =
        CategoryRules.guess(text).takeIf { it in Categories.expense } ?: "其他"
}
