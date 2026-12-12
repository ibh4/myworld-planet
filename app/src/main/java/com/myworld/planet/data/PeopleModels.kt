package com.myworld.planet.data

/** 关系类别：用于名录筛选与关系图谱着色。 */
enum class RelationCategory(val label: String) {
    FAMILY("亲人"),
    FRIEND("朋友"),
    CLASSMATE("同学"),
    COLLEAGUE("同事"),
    CLIENT("客户"),
    OTHER("其他");

    companion object {
        fun fromLabel(label: String?): RelationCategory =
            entries.firstOrNull { it.label == label } ?: OTHER
    }
}

/** 联系记录方式。 */
enum class InteractionKind(val key: String, val label: String) {
    MEET("MEET", "见面"),
    CALL("CALL", "电话"),
    MESSAGE("MESSAGE", "消息"),
    OTHER("OTHER", "其他");

    companion object {
        fun fromKey(key: String?): InteractionKind =
            entries.firstOrNull { it.key == key } ?: OTHER
    }
}

/** 生日/纪念日使用的历法。 */
enum class CalendarType(val key: String, val label: String) {
    SOLAR("SOLAR", "公历"),
    LUNAR("LUNAR", "农历");

    companion object {
        fun fromKey(key: String?): CalendarType =
            entries.firstOrNull { it.key == key } ?: SOLAR
    }
}

/** 礼金方向。 */
enum class GiftDirection(val key: String, val label: String) {
    GIVEN("GIVEN", "我送出"),
    RECEIVED("RECEIVED", "我收到");

    companion object {
        fun fromKey(key: String?): GiftDirection =
            entries.firstOrNull { it.key == key } ?: GIVEN
    }
}

/**
 * 人脉档案。生日与纪念日按月/日循环保存；农历由系统 ICU 的 ChineseCalendar 换算。
 * cadenceDays = 0 表示不设置联系节奏。
 */
data class Person(
    val id: String,
    val name: String,
    val avatarPath: String? = null,
    val relation: RelationCategory = RelationCategory.FRIEND,
    val relationDetail: String? = null,
    val tags: List<String> = emptyList(),
    val phone: String = "",
    val note: String = "",
    val birthdayYear: Int? = null,
    val birthdayMonth: Int? = null,
    val birthdayDay: Int? = null,
    val birthdayCalendar: CalendarType = CalendarType.SOLAR,
    val meetAt: Long? = null,
    val cadenceDays: Int = 30,
    val lastContactAt: Long? = null,
    val nextContactAt: Long? = null,
    val introducerId: String? = null,
    val introducerName: String? = null,
    val pinyin: String = "",
    val pinyinInitials: String = "",
    val aiOptOut: Boolean = false,
    val isSample: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    val birthdayText: String
        get() = if (birthdayMonth == null || birthdayDay == null) {
            "未填写"
        } else {
            PeopleDates.formatMonthDay(birthdayMonth, birthdayDay, birthdayCalendar)
        }

    /** 具体关系（大学室友、工作同事、铁哥们、家人等）；未填写时回退到关系类别。 */
    val relationText: String
        get() = relationDetail?.trim()?.takeIf { it.isNotEmpty() } ?: relation.label

    fun searchable(): String =
        listOf(name, relation.label, relationDetail ?: "", tags.joinToString(" "), phone, pinyin, pinyinInitials)
            .joinToString(" ")
            .lowercase()
}

/** 一次真实联系：见面、电话、消息等。 */
data class Interaction(
    val id: String,
    val personId: String,
    val kind: InteractionKind,
    val occurredAt: Long,
    val note: String,
    val eventId: String? = null,
    val eventTitle: String? = null,
    val eventThumbPath: String? = null,
    val placeName: String? = null,
    val isSample: Boolean = false,
    val createdAt: Long = 0L,
)

/** 自定义纪念日（认识纪念日、婚礼、合作纪念等）。 */
data class Anniversary(
    val id: String,
    val personId: String,
    val title: String,
    val year: Int? = null,
    val month: Int,
    val day: Int,
    val calendar: CalendarType = CalendarType.SOLAR,
    val recurring: Boolean = true,
    val note: String = "",
    val isSample: Boolean = false,
    val createdAt: Long = 0L,
) {
    val dateText: String
        get() = PeopleDates.formatMonthDay(month, day, calendar)
}

/** 人情往来：我送出 / 我收到的礼金。 */
data class GiftRecord(
    val id: String,
    val personId: String,
    val direction: GiftDirection,
    val amountFen: Long,
    val occasion: String,
    val occurredAt: Long,
    val note: String = "",
    val isSample: Boolean = false,
    val createdAt: Long = 0L,
)

/** 与人物关联的记忆（来自地图点位/照片）。 */
data class PersonMemory(
    val eventId: String,
    val title: String,
    val eventTime: Long?,
    val eventType: String,
    val placeName: String?,
    val latitude: Double?,
    val longitude: Double?,
    val thumbPath: String?,
    val imagePath: String?,
    val isSample: Boolean = false,
)

data class PersonDetail(
    val person: Person,
    val interactions: List<Interaction>,
    val anniversaries: List<Anniversary>,
    val gifts: List<GiftRecord>,
    val memories: List<PersonMemory>,
) {
    val givenFen: Long get() = gifts.filter { it.direction == GiftDirection.GIVEN }.sumOf { it.amountFen }
    val receivedFen: Long get() = gifts.filter { it.direction == GiftDirection.RECEIVED }.sumOf { it.amountFen }
}

/** 「今天联系谁」的原因。 */
enum class ContactReasonType { BIRTHDAY, ANNIVERSARY, SCHEDULED, OVERDUE }

data class ContactReason(
    val type: ContactReasonType,
    val label: String,
    val priority: Int,
)

data class ContactSuggestion(
    val person: Person,
    val reasons: List<ContactReason>,
    val daysSinceContact: Int?,
    val lastInteraction: Interaction? = null,
) {
    val topPriority: Int get() = reasons.minOfOrNull { it.priority } ?: 99
}

/** 近期生日/纪念日。 */
data class CelebrationItem(
    val personId: String,
    val personName: String,
    val avatarPath: String?,
    val title: String,
    val month: Int,
    val day: Int,
    val calendar: CalendarType,
    val daysUntil: Int,
    val isBirthday: Boolean,
    val isSample: Boolean,
)

data class GiftSummary(val givenFen: Long, val receivedFen: Long)

data class GiftWithPerson(
    val gift: GiftRecord,
    val personName: String,
    val avatarPath: String?,
)

/** 联系场景模板。 */
enum class ContactScenario(val label: String) {
    GREETING("问候近况"),
    BIRTHDAY("生日祝福"),
    FOLLOW_UP("跟进上次"),
    MEET("约见面"),
    THANKS("说声谢谢"),
    CUSTOM("自定义");

    companion object {
        fun ordered(): List<ContactScenario> = listOf(
            GREETING, BIRTHDAY, FOLLOW_UP, MEET, THANKS, CUSTOM,
        )
    }
}

/** 联系节奏可选项。 */
object ContactCadence {
    val options = listOf(0, 7, 14, 30, 60, 90, 180)
    fun label(days: Int): String = if (days <= 0) "关闭" else "$days 天"
}

object PeopleTags {
    fun parse(raw: String): List<String> =
        raw.split(',', '，', ';', '；', ' ', '\n')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(8)

    fun join(tags: List<String>): String = tags.joinToString(",")
}
