package com.myworld.planet.ai

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * 相对时间解析（本地规则，非 AI）。
 *
 * 把“明天7点”“后天下午3点半”“下周三”“12月25日”这类说法换算成本机时间戳，
 * 让对话里生成的记录卡片能带上真实时间。只在能确定到具体某一天时才返回结果；
 * “下个月”“以后”“改天”这类无法确定日期的说法不处理，保留原文交给用户确认。
 */
object RelativeTime {

    data class Hit(val epochMillis: Long, val text: String, val hasClock: Boolean)

    private val cnDigits = mapOf(
        '零' to 0, '〇' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4,
        '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9,
    )

    /** 相对天数：按出现位置取最靠前、同样位置取最长的词。 */
    private val dayOffsets = listOf(
        "大后天" to 3L, "后天" to 2L, "明天" to 1L, "明日" to 1L, "明早" to 1L, "明晚" to 1L,
        "今天" to 0L, "今日" to 0L, "今晚" to 0L, "今早" to 0L,
        "昨天" to -1L, "昨日" to -1L, "前天" to -2L,
    )

    private val weekdayRegex = Regex("(下周|下星期|本周|这周|周|星期|礼拜)([一二三四五六日天])")
    private val monthDayRegex =
        Regex("(\\d{1,2}|[零〇一二两三四五六七八九十]{1,3})月(\\d{1,2}|[零〇一二两三四五六七八九十]{1,3})[日号]")
    private val daysLaterRegex =
        Regex("(\\d{1,3}|[零〇一二两三四五六七八九十]{1,3})\\s*天[后之]后")
    private val clockRegex = Regex(
        "(凌晨|早上|早晨|上午|中午|下午|傍晚|晚上|夜里|半夜)?" +
            "\\s*(\\d{1,2}|[零〇一二两三四五六七八九十]{1,3})\\s*[点时]" +
            "(?:(半)|(\\d{1,2}|[零〇一二两三四五六七八九十]{1,3})\\s*分?)?",
    )
    private val colonRegex = Regex(
        "(凌晨|早上|早晨|上午|中午|下午|傍晚|晚上|夜里|半夜)?\\s*(\\d{1,2}):(\\d{2})",
    )

    /**
     * @return 能确定到具体日期时返回时间戳与命中的原文；否则返回 null。
     */
    fun resolve(text: String, now: LocalDateTime = LocalDateTime.now()): Hit? {
        if (text.isBlank()) return null
        val today = now.toLocalDate()

        var date: LocalDate? = null
        var daySpan: IntRange? = null
        var impliedPeriod = ""

        monthDayRegex.find(text)?.let { match ->
            val month = parseNumber(match.groupValues[1])
            val dayOfMonth = parseNumber(match.groupValues[2])
            if (month != null && dayOfMonth != null && month in 1..12 && dayOfMonth in 1..31) {
                val candidate = runCatching { LocalDate.of(today.year, month, dayOfMonth) }.getOrNull()
                if (candidate != null) {
                    date = if (candidate.isBefore(today)) candidate.plusYears(1) else candidate
                    daySpan = match.range
                }
            }
        }
        if (date == null) {
            weekdayRegex.find(text)?.let { match ->
                val index = weekdayIndex(match.groupValues[2]) ?: return@let
                val monday = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                var candidate = monday.plusDays((index - 1).toLong())
                if (match.groupValues[1].startsWith("下")) candidate = candidate.plusWeeks(1)
                if (candidate.isBefore(today)) candidate = candidate.plusWeeks(1)
                date = candidate
                daySpan = match.range
            }
        }
        if (date == null) {
            daysLaterRegex.find(text)?.let { match ->
                val days = parseNumber(match.groupValues[1]) ?: return@let
                date = today.plusDays(days.toLong())
                daySpan = match.range
            }
        }
        if (date == null) {
            val found = dayOffsets
                .mapNotNull { (word, offset) ->
                    val index = text.indexOf(word)
                    if (index >= 0) Triple(word, offset, index) else null
                }
                .sortedWith(compareBy({ it.third }, { -it.first.length }))
                .firstOrNull()
            if (found != null) {
                date = today.plusDays(found.second)
                daySpan = found.third until (found.third + found.first.length)
                // “今晚 / 明晚 / 今早”自带时段，句子里没写“下午/晚上”时按它换算。
                impliedPeriod = when {
                    found.first.endsWith("晚") -> "晚上"
                    found.first.endsWith("早") -> "早上"
                    else -> ""
                }
            }
        }

        val clock = findClock(text, impliedPeriod)
        val clockSpan = clock?.second
        val time = clock?.first

        if (date == null && time == null) return null

        var dateTime = LocalDateTime.of(date ?: today, time ?: LocalTime.MIDNIGHT)
        // 只说了钟点没说哪天：已经过去的时刻顺延到第二天。
        if (date == null && time != null && dateTime.isBefore(now)) dateTime = dateTime.plusDays(1)

        val start = listOfNotNull(daySpan?.first, clockSpan?.first).minOrNull() ?: 0
        val end = listOfNotNull(daySpan?.last, clockSpan?.last).maxOrNull() ?: (text.length - 1)
        val matched = text.substring(start.coerceAtLeast(0), (end + 1).coerceAtMost(text.length)).trim()
        return Hit(
            epochMillis = dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            text = matched.ifBlank { text.trim() },
            hasClock = time != null,
        )
    }

    private fun findClock(text: String, impliedPeriod: String): Pair<LocalTime, IntRange>? {
        clockRegex.find(text)?.let { match ->
            val explicitPeriod = match.groupValues[1]
            val period = explicitPeriod.ifBlank { impliedPeriod }
            val hourText = match.groupValues[2]
            val half = match.groupValues[3]
            val minuteText = match.groupValues[4]
            // “一点”“两点”不跟时段词、也不跟“半/分”时，多半是数量词，不当作钟点。
            val ambiguous = !hourText.all { it.isDigit() } &&
                explicitPeriod.isBlank() && half.isBlank() && minuteText.isBlank() &&
                (hourText == "一" || hourText == "两")
            if (!ambiguous) {
                val hour = parseNumber(hourText)
                val minute = when {
                    half == "半" -> 30
                    minuteText.isNotBlank() -> parseNumber(minuteText)
                    else -> 0
                }
                if (hour != null && minute != null && minute in 0..59) {
                    val adjusted = adjustHour(hour, period)
                    if (adjusted != null) {
                        val time = runCatching { LocalTime.of(adjusted, minute) }.getOrNull()
                        if (time != null) return time to match.range
                    }
                }
            }
        }
        colonRegex.find(text)?.let { match ->
            val hour = match.groupValues[2].toIntOrNull()
            val minute = match.groupValues[3].toIntOrNull()
            if (hour != null && minute != null && minute in 0..59) {
                val adjusted = adjustHour(hour, match.groupValues[1].ifBlank { impliedPeriod })
                    ?: return@let
                val time = runCatching { LocalTime.of(adjusted, minute) }.getOrNull()
                if (time != null) return time to match.range
            }
        }
        return null
    }

    private fun adjustHour(hour: Int, period: String): Int? {
        if (hour !in 0..24) return null
        val adjusted = when (period) {
            "下午", "傍晚", "晚上", "夜里", "半夜" -> if (hour < 12) hour + 12 else hour
            "中午" -> if (hour in 1..5) hour + 12 else hour
            "凌晨" -> if (hour == 12) 0 else hour
            else -> hour
        }
        return adjusted.takeIf { it in 0..23 }
    }

    private fun weekdayIndex(value: String): Int? = when (value) {
        "一" -> 1
        "二" -> 2
        "三" -> 3
        "四" -> 4
        "五" -> 5
        "六" -> 6
        "日", "天" -> 7
        else -> null
    }

    /** 解析 0–99 的阿拉伯或中文数字；无法解析时返回 null。 */
    private fun parseNumber(raw: String): Int? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        if (text.all { it.isDigit() }) return text.toIntOrNull()
        if (text.contains('十')) {
            val parts = text.split('十')
            if (parts.size > 2) return null
            val tens = if (parts[0].isEmpty()) 1 else cnDigits[parts[0].singleOrNull() ?: return null] ?: return null
            val ones = if (parts.size == 2 && parts[1].isNotEmpty()) {
                cnDigits[parts[1].singleOrNull() ?: return null] ?: return null
            } else {
                0
            }
            return tens * 10 + ones
        }
        return if (text.length == 1) cnDigits[text[0]] else null
    }
}
