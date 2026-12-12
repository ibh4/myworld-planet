package com.myworld.planet.data

import android.icu.text.Transliterator
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Calendar
import android.icu.util.ChineseCalendar

/** 人脉相关的日期换算：公历循环、农历循环、天数差与中文日期。 */
object PeopleDates {

    private val zone: ZoneId get() = ZoneId.systemDefault()

    fun todayStart(now: Long = System.currentTimeMillis()): Long =
        Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            .atStartOfDay(zone).toInstant().toEpochMilli()

    fun startOfDay(epoch: Long): Long =
        Instant.ofEpochMilli(epoch).atZone(zone).toLocalDate()
            .atStartOfDay(zone).toInstant().toEpochMilli()

    fun daysBetween(fromEpoch: Long, toEpoch: Long): Int =
        ChronoUnit.DAYS.between(
            Instant.ofEpochMilli(fromEpoch).atZone(zone).toLocalDate(),
            Instant.ofEpochMilli(toEpoch).atZone(zone).toLocalDate(),
        ).toInt()

    fun daysUntil(epoch: Long, now: Long = System.currentTimeMillis()): Int =
        daysBetween(now, epoch)

    fun atNoon(date: LocalDate): Long =
        date.atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()

    fun nextSolar(month: Int, day: Int, now: Long = System.currentTimeMillis()): Long {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        var candidate = safeSolarDate(today.year, month, day)
        if (candidate.isBefore(today)) candidate = safeSolarDate(today.year + 1, month, day)
        return atNoon(candidate)
    }

    private fun safeSolarDate(year: Int, month: Int, day: Int): LocalDate {
        val safeMonth = month.coerceIn(1, 12)
        val maxDay = java.time.YearMonth.of(year, safeMonth).lengthOfMonth()
        return LocalDate.of(year, safeMonth, day.coerceIn(1, maxDay))
    }

    /**
     * 农历下一次出现的公历毫秒。逐日换算，最多查找 400 天；
     * 闰月生日按同月同日近似处理（不额外区分闰月）。
     */
    fun nextLunar(month: Int, day: Int, now: Long = System.currentTimeMillis()): Long {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        for (offset in 0..400) {
            val date = today.plusDays(offset.toLong())
            val calendar = ChineseCalendar().apply {
                timeInMillis = date.atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()
            }
            val lunarMonth = calendar.get(Calendar.MONTH) + 1
            val lunarDay = calendar.get(Calendar.DAY_OF_MONTH)
            if (lunarMonth == month && lunarDay == day) {
                return atNoon(date)
            }
        }
        return nextSolar(month, day, now)
    }

    fun nextOccurrence(
        calendar: CalendarType,
        month: Int,
        day: Int,
        now: Long = System.currentTimeMillis(),
    ): Long = if (calendar == CalendarType.LUNAR) nextLunar(month, day, now) else nextSolar(month, day, now)

    fun nextBirthday(person: Person, now: Long = System.currentTimeMillis()): Long? {
        val month = person.birthdayMonth ?: return null
        val day = person.birthdayDay ?: return null
        return nextOccurrence(person.birthdayCalendar, month, day, now)
    }

    fun nextAnniversary(anniversary: Anniversary, now: Long = System.currentTimeMillis()): Long =
        nextOccurrence(anniversary.calendar, anniversary.month, anniversary.day, now)

    fun nextMeetAnniversary(meetAt: Long?, now: Long = System.currentTimeMillis()): Long? {
        if (meetAt == null || meetAt <= 0) return null
        val date = Instant.ofEpochMilli(meetAt).atZone(zone).toLocalDate()
        return nextSolar(date.monthValue, date.dayOfMonth, now)
    }

    fun formatMonthDay(month: Int, day: Int, calendar: CalendarType): String =
        if (calendar == CalendarType.LUNAR) {
            "农历${lunarMonthName(month)}${lunarDayName(day)}"
        } else {
            "${month}月${day}日"
        }

    fun lunarMonthName(month: Int): String = when (month) {
        1 -> "正月"
        2 -> "二月"
        3 -> "三月"
        4 -> "四月"
        5 -> "五月"
        6 -> "六月"
        7 -> "七月"
        8 -> "八月"
        9 -> "九月"
        10 -> "十月"
        11 -> "冬月"
        12 -> "腊月"
        else -> "${month}月"
    }

    fun lunarDayName(day: Int): String {
        val digits = listOf("一", "二", "三", "四", "五", "六", "七", "八", "九", "十")
        return when {
            day <= 0 || day > 30 -> "$day"
            day <= 10 -> "初${digits[day - 1]}"
            day < 20 -> "十${digits[day - 11]}"
            day == 20 -> "二十"
            day < 30 -> "廿${digits[day - 21]}"
            else -> "三十"
        }
    }

    fun formatDate(epoch: Long?): String {
        if (epoch == null || epoch <= 0) return "未填写"
        val date = Instant.ofEpochMilli(epoch).atZone(zone).toLocalDate()
        return "${date.year}年${date.monthValue}月${date.dayOfMonth}日"
    }

    fun formatMonthDay(epoch: Long?): String {
        if (epoch == null || epoch <= 0) return "未填写"
        val date = Instant.ofEpochMilli(epoch).atZone(zone).toLocalDate()
        return "${date.monthValue}月${date.dayOfMonth}日"
    }
}

/** 姓名转拼音：使用 Android ICU 的 Han-Latin 转换，失败时退回原文。 */
object PinyinUtil {

    private val transliterator: Transliterator? by lazy {
        runCatching { Transliterator.getInstance("Han-Latin") }.getOrNull()
    }

    fun of(name: String): Pair<String, String> {
        if (name.isBlank()) return "" to ""
        val latin = runCatching { transliterator?.transliterate(name) }.getOrNull() ?: name
        val normalized = Normalizer.normalize(latin, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase()
        val syllables = normalized
            .split(Regex("[^a-z]+"))
            .filter { it.isNotBlank() }
        if (syllables.isEmpty()) return name.lowercase() to ""
        return syllables.joinToString("") to syllables.mapNotNull { it.firstOrNull() }.joinToString("")
    }
}
