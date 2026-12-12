package com.myworld.planet.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.util.UUID
import kotlin.math.max

/**
 * 人脉数据仓库：人物、联系记录、纪念日、礼金与记忆关联。
 * 全部数据保存在同一 SQLite 数据库；示例数据用 is_sample 隔离。
 */
class PeopleRepository(private val helper: MyWorldDb) {

    private val db: SQLiteDatabase get() = helper.writableDatabase

    // ---------------------------------------------------------------------
    // 查询
    // ---------------------------------------------------------------------

    fun people(
        includeSample: Boolean = true,
        query: String = "",
        relation: RelationCategory? = null,
        introducerId: String? = null,
    ): List<Person> {
        val where = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (!includeSample) where += "p.is_sample = 0"
        if (relation != null) {
            where += "p.relation = ?"
            args += relation.label
        }
        if (introducerId != null) {
            where += "p.introducer_id = ?"
            args += introducerId
        }
        if (query.isNotBlank()) {
            val like = "%${query.trim().lowercase()}%"
            where += """
                (LOWER(p.name) LIKE ? OR p.pinyin LIKE ? OR p.pinyin_initials LIKE ?
                 OR LOWER(p.tags) LIKE ? OR LOWER(p.relation) LIKE ?
                 OR LOWER(COALESCE(p.relation_detail, '')) LIKE ? OR p.phone LIKE ?)
            """.trimIndent()
            repeat(7) { args += like }
        }
        val clause = if (where.isEmpty()) "" else "WHERE " + where.joinToString(" AND ")
        val sql = """
            SELECT p.*, intro.name AS introducer_name
            FROM people p
            LEFT JOIN people intro ON intro.id = p.introducer_id
            $clause
            ORDER BY p.is_sample ASC, p.name COLLATE NOCASE
        """.trimIndent()
        return db.rawQuery(sql, args.toTypedArray()).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.toPerson()) }
        }
    }

    fun person(id: String): Person? = db.rawQuery(
        """
        SELECT p.*, intro.name AS introducer_name
        FROM people p LEFT JOIN people intro ON intro.id = p.introducer_id
        WHERE p.id = ?
        """.trimIndent(),
        arrayOf(id),
    ).use { if (it.moveToFirst()) it.toPerson() else null }

    fun interactions(personId: String): List<Interaction> = db.rawQuery(
        """
        SELECT i.*, e.title AS event_title, s.thumb_path AS event_thumb,
               p.name AS place_name
        FROM interactions i
        LEFT JOIN events e ON e.id = i.event_id
        LEFT JOIN source_records s ON s.id = e.source_record_id
        LEFT JOIN places p ON p.id = e.place_id
        WHERE i.person_id = ?
        ORDER BY i.occurred_at DESC, i.created_at DESC
        """.trimIndent(),
        arrayOf(personId),
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toInteraction()) } }

    fun anniversaries(personId: String): List<Anniversary> = db.rawQuery(
        "SELECT * FROM anniversaries WHERE person_id = ? ORDER BY month, day",
        arrayOf(personId),
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toAnniversary()) } }

    fun gifts(personId: String): List<GiftRecord> = db.rawQuery(
        "SELECT * FROM gifts WHERE person_id = ? ORDER BY occurred_at DESC",
        arrayOf(personId),
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toGift()) } }

    fun memories(personId: String): List<PersonMemory> = db.rawQuery(
        """
        SELECT e.id AS event_id, e.title, e.event_time, e.event_type, e.is_sample AS event_sample,
               p.name AS place_name, p.lat AS place_lat, p.lon AS place_lon,
               s.thumb_path, s.image_path
        FROM event_people ep
        JOIN events e ON e.id = ep.event_id
        LEFT JOIN places p ON p.id = e.place_id
        LEFT JOIN source_records s ON s.id = e.source_record_id
        WHERE ep.person_id = ?
        ORDER BY COALESCE(e.event_time, e.created_at) DESC
        """.trimIndent(),
        arrayOf(personId),
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toPersonMemory()) } }

    fun linkedEventIds(personId: String): Set<String> = db.rawQuery(
        "SELECT event_id FROM event_people WHERE person_id = ?",
        arrayOf(personId),
    ).use { cursor -> buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) } }

    fun allMemories(includeSample: Boolean): List<PersonMemory> {
        val clause = if (includeSample) "" else "WHERE e.is_sample = 0"
        return db.rawQuery(
            """
            SELECT e.id AS event_id, e.title, e.event_time, e.event_type, e.is_sample AS event_sample,
                   p.name AS place_name, p.lat AS place_lat, p.lon AS place_lon,
                   s.thumb_path, s.image_path
            FROM events e
            LEFT JOIN places p ON p.id = e.place_id
            LEFT JOIN source_records s ON s.id = e.source_record_id
            $clause
            ORDER BY COALESCE(e.event_time, e.created_at) DESC
            """.trimIndent(),
            null,
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toPersonMemory()) } }
    }

    fun personDetail(personId: String): PersonDetail? {
        val person = person(personId) ?: return null
        return PersonDetail(
            person = person,
            interactions = interactions(personId),
            anniversaries = anniversaries(personId),
            gifts = gifts(personId),
            memories = memories(personId),
        )
    }

    /** 今天联系谁：生日、纪念日、约好的下次联系、联系节奏与久未联系。 */
    fun suggestions(
        includeSample: Boolean = true,
        now: Long = System.currentTimeMillis(),
    ): List<ContactSuggestion> {
        val people = people(includeSample)
        if (people.isEmpty()) return emptyList()
        val anniversaryMap = anniversariesFor(people.map { it.id })
        val latestMap = people.associate { it.id to interactions(it.id).firstOrNull() }
        val result = mutableListOf<ContactSuggestion>()
        people.forEach { person ->
            val reasons = mutableListOf<ContactReason>()
            PeopleDates.nextBirthday(person, now)?.let { birthday ->
                val days = PeopleDates.daysUntil(birthday, now)
                if (days in 0..7) {
                    reasons += ContactReason(
                        ContactReasonType.BIRTHDAY,
                        if (days == 0) "今天生日" else "生日还有 $days 天",
                        if (days == 0) 0 else 1,
                    )
                }
            }
            anniversaryMap[person.id].orEmpty().forEach { anniversary ->
                val days = PeopleDates.daysUntil(PeopleDates.nextAnniversary(anniversary, now), now)
                if (days in 0..7) {
                    reasons += ContactReason(
                        ContactReasonType.ANNIVERSARY,
                        if (days == 0) "${anniversary.title} · 今天" else "${anniversary.title} · 还有 $days 天",
                        if (days == 0) 2 else 3,
                    )
                }
            }
            person.nextContactAt?.let { next ->
                val days = PeopleDates.daysUntil(next, now)
                if (days <= 0) {
                    reasons += ContactReason(
                        ContactReasonType.SCHEDULED,
                        if (days == 0) "计划今天联系" else "计划联系已过 ${-days} 天",
                        4,
                    )
                }
            }
            val daysSince = person.lastContactAt?.let {
                PeopleDates.daysBetween(PeopleDates.startOfDay(it), now)
            }
            if (person.cadenceDays > 0) {
                if (daysSince == null) {
                    val age = PeopleDates.daysBetween(PeopleDates.startOfDay(person.createdAt), now)
                    if (age >= person.cadenceDays) {
                        reasons += ContactReason(ContactReasonType.OVERDUE, "还没有联系记录", 5)
                    }
                } else if (daysSince >= person.cadenceDays) {
                    reasons += ContactReason(
                        ContactReasonType.OVERDUE,
                        "已 $daysSince 天没联系（节奏 ${person.cadenceDays} 天）",
                        5,
                    )
                }
            }
            val unique = reasons.distinctBy { it.type to it.label }.sortedBy { it.priority }
            if (unique.isNotEmpty()) {
                result += ContactSuggestion(
                    person = person,
                    reasons = unique,
                    daysSinceContact = daysSince,
                    lastInteraction = latestMap[person.id],
                )
            }
        }
        return result.sortedWith(
            compareBy<ContactSuggestion>(
                { it.topPriority },
                { -(it.daysSinceContact ?: -1) },
                { it.person.name },
            ),
        )
    }

    /** 近期生日与纪念日（默认 90 天内）。 */
    fun celebrations(
        includeSample: Boolean = true,
        now: Long = System.currentTimeMillis(),
        withinDays: Int = 90,
    ): List<CelebrationItem> {
        val people = people(includeSample)
        val items = mutableListOf<CelebrationItem>()
        people.forEach { person ->
            PeopleDates.nextBirthday(person, now)?.let { birthday ->
                val days = PeopleDates.daysUntil(birthday, now)
                if (days in 0..withinDays) {
                    items += CelebrationItem(
                        personId = person.id,
                        personName = person.name,
                        avatarPath = person.avatarPath,
                        title = "生日",
                        month = person.birthdayMonth ?: 1,
                        day = person.birthdayDay ?: 1,
                        calendar = person.birthdayCalendar,
                        daysUntil = days,
                        isBirthday = true,
                        isSample = person.isSample,
                    )
                }
            }
            anniversariesFor(listOf(person.id))[person.id].orEmpty().forEach { anniversary ->
                val days = PeopleDates.daysUntil(PeopleDates.nextAnniversary(anniversary, now), now)
                if (days in 0..withinDays) {
                    items += CelebrationItem(
                        personId = person.id,
                        personName = person.name,
                        avatarPath = person.avatarPath,
                        title = anniversary.title,
                        month = anniversary.month,
                        day = anniversary.day,
                        calendar = anniversary.calendar,
                        daysUntil = days,
                        isBirthday = false,
                        isSample = person.isSample,
                    )
                }
            }
        }
        return items.sortedWith(compareBy({ it.daysUntil }, { it.personName }))
    }

    fun giftSummary(includeSample: Boolean = true): GiftSummary {
        val clause = if (includeSample) "" else "WHERE g.is_sample = 0"
        var given = 0L
        var received = 0L
        db.rawQuery(
            "SELECT g.direction, COALESCE(SUM(g.amount_fen), 0) AS total FROM gifts g $clause GROUP BY g.direction",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                when (cursor.str("direction")) {
                    GiftDirection.GIVEN.key -> given = cursor.long("total")
                    GiftDirection.RECEIVED.key -> received = cursor.long("total")
                }
            }
        }
        return GiftSummary(given, received)
    }

    fun recentGifts(includeSample: Boolean = true, limit: Int = 20): List<GiftWithPerson> {
        val clause = if (includeSample) "" else "WHERE g.is_sample = 0"
        return db.rawQuery(
            """
            SELECT g.*, p.name AS person_name, p.avatar_path
            FROM gifts g JOIN people p ON p.id = g.person_id
            $clause
            ORDER BY g.occurred_at DESC LIMIT ?
            """.trimIndent(),
            arrayOf(limit.toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        GiftWithPerson(
                            gift = cursor.toGift(),
                            personName = cursor.str("person_name"),
                            avatarPath = cursor.strOrNull("avatar_path"),
                        ),
                    )
                }
            }
        }
    }

    // ---------------------------------------------------------------------
    // 写入
    // ---------------------------------------------------------------------

    fun savePerson(input: Person): String {
        require(input.name.isNotBlank()) { "请填写姓名" }
        if (input.birthdayMonth != null || input.birthdayDay != null) {
            val month = input.birthdayMonth
            val day = input.birthdayDay
            require(month != null && day != null) { "生日需要同时填写月和日" }
            require(month in 1..12) { "生日月份无效" }
            require(day in 1..(if (input.birthdayCalendar == CalendarType.LUNAR) 30 else 31)) { "生日日期无效" }
        }
        require(input.introducerId != input.id) { "不能把自己设为介绍人" }
        val id = input.id.ifBlank { UUID.randomUUID().toString() }
        val now = System.currentTimeMillis()
        val existing = if (input.id.isBlank()) null else person(input.id)
        val createdAt = existing?.createdAt ?: now
        val (pinyin, initials) = PinyinUtil.of(input.name)
        val lastContact = input.lastContactAt ?: existing?.lastContactAt
        val nextContact = if (input.cadenceDays > 0) {
            val base = lastContact ?: existing?.createdAt ?: now
            PeopleDates.startOfDay(base) + input.cadenceDays * DAY_MS + 12 * 60 * 60 * 1000L
        } else {
            null
        }
        val values = ContentValues().apply {
            put("id", id)
            put("name", input.name.trim())
            put("avatar_path", input.avatarPath)
            put("relation", input.relation.label)
            put("relation_detail", input.relationDetail?.trim()?.takeIf { it.isNotEmpty() })
            put("tags", PeopleTags.join(input.tags))
            put("phone", input.phone.trim())
            put("note", input.note.trim())
            if (input.birthdayYear != null) put("birthday_year", input.birthdayYear) else putNull("birthday_year")
            if (input.birthdayMonth != null) put("birthday_month", input.birthdayMonth) else putNull("birthday_month")
            if (input.birthdayDay != null) put("birthday_day", input.birthdayDay) else putNull("birthday_day")
            put("birthday_calendar", input.birthdayCalendar.key)
            if (input.meetAt != null) put("meet_at", input.meetAt) else putNull("meet_at")
            put("cadence_days", input.cadenceDays)
            if (lastContact != null) put("last_contact_at", lastContact) else putNull("last_contact_at")
            if (nextContact != null) put("next_contact_at", nextContact) else putNull("next_contact_at")
            if (input.introducerId != null) put("introducer_id", input.introducerId) else putNull("introducer_id")
            put("pinyin", pinyin)
            put("pinyin_initials", initials)
            put("ai_opt_out", if (input.aiOptOut) 1 else 0)
            put("is_sample", if (input.isSample) 1 else 0)
            put("created_at", createdAt)
            put("updated_at", now)
        }
        if (existing == null) db.insertOrThrow("people", null, values)
        else db.update("people", values, "id = ?", arrayOf(id))
        return id
    }

    fun deletePerson(personId: String): String? {
        val avatar = person(personId)?.avatarPath
        db.beginTransaction()
        try {
            db.delete("interactions", "person_id = ?", arrayOf(personId))
            db.delete("anniversaries", "person_id = ?", arrayOf(personId))
            db.delete("gifts", "person_id = ?", arrayOf(personId))
            db.delete("event_people", "person_id = ?", arrayOf(personId))
            db.update("people", ContentValues().apply { putNull("introducer_id") }, "introducer_id = ?", arrayOf(personId))
            db.delete("people", "id = ?", arrayOf(personId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return avatar
    }

    fun addInteraction(
        personId: String,
        kind: InteractionKind,
        occurredAt: Long,
        note: String,
        eventId: String? = null,
        isSample: Boolean = false,
    ): String {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        db.insertOrThrow(
            "interactions", null,
            ContentValues().apply {
                put("id", id)
                put("person_id", personId)
                put("kind", kind.key)
                put("occurred_at", occurredAt)
                put("note", note.trim())
                if (eventId != null) put("event_id", eventId) else putNull("event_id")
                put("is_sample", if (isSample) 1 else 0)
                put("created_at", now)
            },
        )
        if (eventId != null) linkEvent(personId, eventId, isSample)
        recomputeContact(personId)
        return id
    }

    fun deleteInteraction(interactionId: String): String? {
        val personId = db.rawQuery(
            "SELECT person_id FROM interactions WHERE id = ?", arrayOf(interactionId),
        ).use { if (it.moveToFirst()) it.str("person_id") else null } ?: return null
        db.delete("interactions", "id = ?", arrayOf(interactionId))
        recomputeContact(personId)
        return personId
    }

    fun updateInteraction(
        interactionId: String,
        kind: InteractionKind,
        occurredAt: Long,
        note: String,
    ): String? {
        val personId = db.rawQuery(
            "SELECT person_id FROM interactions WHERE id = ?", arrayOf(interactionId),
        ).use { if (it.moveToFirst()) it.str("person_id") else null } ?: return null
        db.update(
            "interactions",
            ContentValues().apply {
                put("kind", kind.key)
                put("occurred_at", occurredAt)
                put("note", note.trim())
            },
            "id = ?",
            arrayOf(interactionId),
        )
        recomputeContact(personId)
        return personId
    }

    fun addAnniversary(anniversary: Anniversary): String {
        require(anniversary.month in 1..12) { "月份无效" }
        require(anniversary.day in 1..(if (anniversary.calendar == CalendarType.LUNAR) 30 else 31)) { "日期无效" }
        val id = anniversary.id.ifBlank { UUID.randomUUID().toString() }
        db.insertOrThrow(
            "anniversaries", null,
            ContentValues().apply {
                put("id", id)
                put("person_id", anniversary.personId)
                put("title", anniversary.title.trim().ifBlank { "纪念日" })
                if (anniversary.year != null) put("year", anniversary.year) else putNull("year")
                put("month", anniversary.month)
                put("day", anniversary.day)
                put("calendar", anniversary.calendar.key)
                put("recurring", if (anniversary.recurring) 1 else 0)
                put("note", anniversary.note.trim())
                put("is_sample", if (anniversary.isSample) 1 else 0)
                put("created_at", System.currentTimeMillis())
            },
        )
        return id
    }

    fun deleteAnniversary(id: String) {
        db.delete("anniversaries", "id = ?", arrayOf(id))
    }

    fun addGift(gift: GiftRecord): String {
        require(gift.amountFen >= 0) { "礼金金额无效" }
        val id = gift.id.ifBlank { UUID.randomUUID().toString() }
        db.insertOrThrow(
            "gifts", null,
            ContentValues().apply {
                put("id", id)
                put("person_id", gift.personId)
                put("direction", gift.direction.key)
                put("amount_fen", gift.amountFen)
                put("occasion", gift.occasion.trim())
                put("occurred_at", gift.occurredAt)
                put("note", gift.note.trim())
                put("is_sample", if (gift.isSample) 1 else 0)
                put("created_at", System.currentTimeMillis())
            },
        )
        return id
    }

    fun deleteGift(id: String) {
        db.delete("gifts", "id = ?", arrayOf(id))
    }

    fun linkEvent(personId: String, eventId: String, isSample: Boolean = false) {
        db.insertWithOnConflict(
            "event_people", null,
            ContentValues().apply {
                put("event_id", eventId)
                put("person_id", personId)
                put("is_sample", if (isSample) 1 else 0)
                put("created_at", System.currentTimeMillis())
            },
            SQLiteDatabase.CONFLICT_IGNORE,
        )
    }

    fun unlinkEvent(personId: String, eventId: String) {
        db.delete("event_people", "person_id = ? AND event_id = ?", arrayOf(personId, eventId))
    }

    // ---------------------------------------------------------------------
    // 示例人脉
    // ---------------------------------------------------------------------

    /**
     * 仅在示例世界存在、且还没有示例人脉时创建。
     * 示例生日按当前日期偏移生成，保证任何时间打开都能看到「今天联系谁」。
     */
    fun seedSamplePeople(now: Long = System.currentTimeMillis()): Boolean {
        val hasSampleEvents = db.rawQuery(
            "SELECT COUNT(*) FROM events WHERE is_sample = 1", null,
        ).use { it.moveToFirst(); it.getInt(0) > 0 }
        if (!hasSampleEvents) return false
        val hasSamplePeople = db.rawQuery(
            "SELECT COUNT(*) FROM people WHERE is_sample = 1", null,
        ).use { it.moveToFirst(); it.getInt(0) > 0 }
        if (hasSamplePeople) return false

        val day = 24 * 60 * 60 * 1000L
        val today = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        fun solarIn(days: Int): Pair<Int, Int> {
            val date = today.plusDays(days.toLong())
            return date.monthValue to date.dayOfMonth
        }
        val birthdayLin = solarIn(5)
        val birthdayZhou = solarIn(0)
        val birthdayMan = solarIn(2)
        val anniversaryChen = solarIn(5)
        val anniversarySu = solarIn(6)

        val linId = savePerson(
            Person(
                id = "sample-person-linxia", name = "林夏",
                relation = RelationCategory.FRIEND, relationDetail = "铁哥们", tags = listOf("咖啡", "摄影"),
                phone = "13800001111", note = "喜欢手冲咖啡和城市摄影，周末常去公园。",
                birthdayMonth = birthdayLin.first, birthdayDay = birthdayLin.second,
                cadenceDays = 14, lastContactAt = now - 12 * day,
                isSample = true, createdAt = now - 200 * day, updatedAt = now - 12 * day,
            ),
        )
        val chenId = savePerson(
            Person(
                id = "sample-person-chenyu", name = "陈屿",
                relation = RelationCategory.COLLEAGUE, relationDetail = "工作同事", tags = listOf("产品", "跑步"),
                phone = "13800002222", note = "前同事，现在在做产品，最近在准备半马。",
                birthdayYear = 1992, birthdayMonth = 3, birthdayDay = 2,
                cadenceDays = 30, lastContactAt = now - 42 * day,
                introducerId = linId,
                isSample = true, createdAt = now - 400 * day, updatedAt = now - 42 * day,
            ),
        )
        val zhouId = savePerson(
            Person(
                id = "sample-person-zhouning", name = "周宁",
                relation = RelationCategory.CLASSMATE, relationDetail = "大学室友", tags = listOf("篮球", "旅行"),
                phone = "13800003333", note = "大学室友，喜欢旅行和打球，最近在成都。",
                birthdayMonth = birthdayZhou.first, birthdayDay = birthdayZhou.second,
                cadenceDays = 60, lastContactAt = now - 100 * day,
                isSample = true, createdAt = now - 900 * day, updatedAt = now - 100 * day,
            ),
        )
        val suId = savePerson(
            Person(
                id = "sample-person-suhe", name = "苏禾",
                relation = RelationCategory.CLIENT, relationDetail = "客户对接人", tags = listOf("设计", "展览"),
                phone = "13800004444", note = "合作过两次品牌项目，喜欢看展。",
                birthdayMonth = 6, birthdayDay = 8,
                cadenceDays = 30, lastContactAt = now - 20 * day,
                introducerId = chenId,
                isSample = true, createdAt = now - 300 * day, updatedAt = now - 20 * day,
            ),
        )
        val zheId = savePerson(
            Person(
                id = "sample-person-azhe", name = "阿哲",
                relation = RelationCategory.FAMILY, relationDetail = "家人", tags = listOf("家人"),
                phone = "13800005555", note = "家里人，平时多打电话。",
                birthdayMonth = 12, birthdayDay = 8, birthdayCalendar = CalendarType.LUNAR,
                cadenceDays = 7, lastContactAt = now - 3 * day,
                isSample = true, createdAt = now - 1200 * day, updatedAt = now - 3 * day,
            ),
        )
        val manId = savePerson(
            Person(
                id = "sample-person-xiaoman", name = "小满",
                relation = RelationCategory.FRIEND, relationDetail = "烘焙搭子", tags = listOf("猫", "烘焙"),
                phone = "13800006666", note = "养了一只橘猫，最近开始学烘焙。",
                birthdayMonth = birthdayMan.first, birthdayDay = birthdayMan.second,
                cadenceDays = 21, lastContactAt = now - 25 * day,
                isSample = true, createdAt = now - 150 * day, updatedAt = now - 25 * day,
            ),
        )

        addInteraction(linId, InteractionKind.MEET, now - 12 * day, "一起在朝阳公园拍照，聊了最近的展览。", isSample = true)
        addInteraction(chenId, InteractionKind.MESSAGE, now - 42 * day, "聊了新产品方向，他说最近在准备半马。", isSample = true)
        addInteraction(zhouId, InteractionKind.CALL, now - 100 * day, "电话聊了成都的工作，约好下次去玩。", isSample = true)
        addInteraction(suId, InteractionKind.MEET, now - 20 * day, "在展馆碰面，聊了下一季度的合作。", isSample = true)
        addInteraction(zheId, InteractionKind.CALL, now - 3 * day, "打电话问了家里近况。", isSample = true)
        addInteraction(manId, InteractionKind.MESSAGE, now - 25 * day, "她分享了新做的面包，约我有空去尝尝。", isSample = true)

        addAnniversary(
            Anniversary(
                id = "sample-anniversary-chen", personId = chenId, title = "认识纪念日",
                month = anniversaryChen.first, day = anniversaryChen.second,
                note = "第一次一起做项目。", isSample = true,
            ),
        )
        addAnniversary(
            Anniversary(
                id = "sample-anniversary-su", personId = suId, title = "合作一周年",
                month = anniversarySu.first, day = anniversarySu.second,
                note = "第一次品牌合作签约。", isSample = true,
            ),
        )

        addGift(GiftRecord("sample-gift-lin", linId, GiftDirection.GIVEN, 100000, "结婚礼金", now - 80 * day, isSample = true))
        addGift(GiftRecord("sample-gift-chen", chenId, GiftDirection.RECEIVED, 80000, "生日礼物", now - 60 * day, isSample = true))
        addGift(GiftRecord("sample-gift-zhou", zhouId, GiftDirection.GIVEN, 50000, "乔迁礼金", now - 120 * day, isSample = true))

        linkEventByTitle(linId, "上海旅行 · 外滩夜色")
        linkEventByTitle(chenId, "收藏一场比赛活动")
        linkEventByTitle(zhouId, "成都火锅")
        linkEventByTitle(suId, "收藏杭州餐厅")
        return true
    }

    /**
     * 旧示例人脉升级：补全具体关系（大学室友、工作同事、铁哥们、家人等），
     * 并追加示例联系人到 20 位。只处理 is_sample 数据，不覆盖真实记录。
     */
    fun upgradeSamplePeople(now: Long = System.currentTimeMillis()): Boolean {
        val hasSampleEvents = db.rawQuery(
            "SELECT COUNT(*) FROM events WHERE is_sample = 1", null,
        ).use { it.moveToFirst(); it.getInt(0) > 0 }
        if (!hasSampleEvents) return false
        var changed = false
        val details = mapOf(
            "sample-person-linxia" to "铁哥们",
            "sample-person-chenyu" to "工作同事",
            "sample-person-zhouning" to "大学室友",
            "sample-person-suhe" to "客户对接人",
            "sample-person-azhe" to "家人",
            "sample-person-xiaoman" to "烘焙搭子",
        )
        details.forEach { (id, detail) ->
            val existing = person(id) ?: return@forEach
            if (existing.isSample && existing.relationDetail.isNullOrBlank()) {
                db.update(
                    "people",
                    ContentValues().apply {
                        put("relation_detail", detail)
                        put("updated_at", now)
                    },
                    "id = ?",
                    arrayOf(id),
                )
                changed = true
            }
        }

        val day = 24 * 60 * 60 * 1000L
        val seeds = listOf(
            SampleContactUpgrade(
                id = "sample-person-xuchuan", name = "许川", relation = RelationCategory.CLASSMATE,
                detail = "大学室友", tags = listOf("摄影", "露营"), phone = "13800013333",
                note = "和周宁一个宿舍，毕业后在上海做建筑，喜欢露营。",
                month = 10, dayOfMonth = 26, calendar = CalendarType.SOLAR, cadenceDays = 45,
                daysSinceContact = 70, introducerId = "sample-person-zhouning",
                kind = InteractionKind.MEET, interactionNote = "聊了他在上海的新项目，约好秋天去露营。",
                eventTitle = "上海旅行 · 外滩夜色",
            ),
            SampleContactUpgrade(
                id = "sample-person-zhaoqiming", name = "赵启明", relation = RelationCategory.FRIEND,
                detail = "铁哥们", tags = listOf("篮球", "烧烤"), phone = "13800014444",
                note = "从小一起长大，周末常约球，偶尔一起吃烧烤。",
                month = 6, dayOfMonth = 15, calendar = CalendarType.SOLAR, cadenceDays = 21,
                daysSinceContact = 30, introducerId = "sample-person-linxia",
                kind = InteractionKind.MEET, interactionNote = "周末一起打球，打完去吃了烧烤。",
                eventTitle = "成都火锅",
            ),
            SampleContactUpgrade(
                id = "sample-person-liman", name = "李蔓", relation = RelationCategory.COLLEAGUE,
                detail = "项目搭档", tags = listOf("设计", "加班"), phone = "13800015555",
                note = "现在同组做品牌项目，审美很好，做事很细。",
                month = 4, dayOfMonth = 18, calendar = CalendarType.SOLAR, cadenceDays = 30,
                daysSinceContact = 15, introducerId = "sample-person-chenyu",
                kind = InteractionKind.MEET, interactionNote = "一起过了品牌视觉方案，改到很晚。",
                eventTitle = "收藏一场比赛活动",
            ),
            SampleContactUpgrade(
                id = "sample-person-wangxiulan", name = "王秀兰", relation = RelationCategory.FAMILY,
                detail = "家人（长辈）", tags = listOf("家人", "做饭"), phone = "13800016666",
                note = "家里长辈，周末常打电话，做饭很好吃。",
                month = 5, dayOfMonth = 5, calendar = CalendarType.LUNAR, cadenceDays = 7,
                daysSinceContact = 2, introducerId = null,
                kind = InteractionKind.CALL, interactionNote = "打电话问了身体和晚饭。",
                eventTitle = "收藏杭州餐厅",
            ),
            SampleContactUpgrade(
                id = "sample-person-gaoyuan", name = "高远", relation = RelationCategory.CLASSMATE,
                detail = "高中同学", tags = listOf("游戏", "露营"), phone = "13800017777",
                note = "高中同学，最近迷上露营，常发户外照片。",
                month = 8, dayOfMonth = 8, calendar = CalendarType.SOLAR, cadenceDays = 90,
                daysSinceContact = 120, introducerId = null,
                kind = InteractionKind.MESSAGE, interactionNote = "他发了露营照片，约秋天一起去。",
                eventTitle = "成都火锅",
            ),
            SampleContactUpgrade(
                id = "sample-person-songtang", name = "宋棠", relation = RelationCategory.CLIENT,
                detail = "前客户", tags = listOf("品牌", "咖啡"), phone = "13800018888",
                note = "上一个品牌的对接人，现在换了公司，偶尔约咖啡。",
                month = 2, dayOfMonth = 14, calendar = CalendarType.SOLAR, cadenceDays = 60,
                daysSinceContact = 50, introducerId = "sample-person-suhe",
                kind = InteractionKind.MESSAGE, interactionNote = "聊了她换公司后的近况。",
                eventTitle = "上海旅行 · 外滩夜色",
            ),
            SampleContactUpgrade(
                id = "sample-person-shenzhiyao", name = "沈知遥", relation = RelationCategory.FRIEND,
                detail = "闺蜜", tags = listOf("电影", "甜品"), phone = "13800019999",
                note = "大学认识的闺蜜，喜欢电影和甜品，常一起看展。",
                month = 11, dayOfMonth = 2, calendar = CalendarType.SOLAR, cadenceDays = 14,
                daysSinceContact = 9, introducerId = "sample-person-linxia",
                kind = InteractionKind.MEET, interactionNote = "一起看了电影，又去吃了甜品。",
                eventTitle = "上海旅行 · 外滩夜色",
            ),
            SampleContactUpgrade(
                id = "sample-person-zhoujianguo", name = "周建国", relation = RelationCategory.FAMILY,
                detail = "家人（父亲）", tags = listOf("家人", "钓鱼"), phone = "13800020000",
                note = "父亲，喜欢钓鱼，周末常视频。",
                month = 9, dayOfMonth = 9, calendar = CalendarType.SOLAR, cadenceDays = 7,
                daysSinceContact = 5, introducerId = null,
                kind = InteractionKind.CALL, interactionNote = "视频聊了家里和钓鱼的事。",
                eventTitle = "收藏杭州餐厅",
            ),
            SampleContactUpgrade(
                id = "sample-person-tangke", name = "唐可", relation = RelationCategory.COLLEAGUE,
                detail = "前同事", tags = listOf("运营", "旅行"), phone = "13800021111",
                note = "前同事，现在做运营，喜欢旅行。",
                month = 6, dayOfMonth = 18, calendar = CalendarType.SOLAR, cadenceDays = 30,
                daysSinceContact = 35, introducerId = "sample-person-chenyu",
                kind = InteractionKind.MESSAGE, interactionNote = "聊了她最近出差的城市。",
                eventTitle = "收藏杭州餐厅",
            ),
            SampleContactUpgrade(
                id = "sample-person-guyan", name = "顾言", relation = RelationCategory.CLIENT,
                detail = "客户对接人", tags = listOf("科技", "跑步"), phone = "13800022222",
                note = "新客户的项目对接人，喜欢跑步。",
                month = 7, dayOfMonth = 21, calendar = CalendarType.SOLAR, cadenceDays = 45,
                daysSinceContact = 46, introducerId = "sample-person-suhe",
                kind = InteractionKind.MESSAGE, interactionNote = "项目沟通，顺便聊了跑步。",
                eventTitle = "收藏一场比赛活动",
            ),
            SampleContactUpgrade(
                id = "sample-person-luxinghe", name = "陆星河", relation = RelationCategory.CLASSMATE,
                detail = "研究生同学", tags = listOf("科研", "咖啡"), phone = "13800023333",
                note = "研究生同学，在做材料研究，爱喝咖啡。",
                month = 7, dayOfMonth = 9, calendar = CalendarType.SOLAR, cadenceDays = 60,
                daysSinceContact = 20, introducerId = "sample-person-xuchuan",
                kind = InteractionKind.MEET, interactionNote = "聊了研究进展，约着喝咖啡。",
                eventTitle = "购买咖啡机",
            ),
            SampleContactUpgrade(
                id = "sample-person-bailu", name = "白露", relation = RelationCategory.FRIEND,
                detail = "邻居", tags = listOf("宠物", "散步"), phone = "13800024444",
                note = "楼上邻居，养了一只柯基，常一起散步。",
                month = 3, dayOfMonth = 28, calendar = CalendarType.SOLAR, cadenceDays = 30,
                daysSinceContact = 28, introducerId = null,
                kind = InteractionKind.MEET, interactionNote = "楼下碰到，一起遛了狗。",
                eventTitle = "成都火锅",
            ),
            SampleContactUpgrade(
                id = "sample-person-chengye", name = "程野", relation = RelationCategory.FRIEND,
                detail = "健身搭子", tags = listOf("健身", "篮球"), phone = "13800025555",
                note = "健身房认识的搭子，最近在增肌。",
                month = 11, dayOfMonth = 11, calendar = CalendarType.SOLAR, cadenceDays = 21,
                daysSinceContact = 22, introducerId = "sample-person-zhaoqiming",
                kind = InteractionKind.MEET, interactionNote = "一起练了背，约周末打球。",
                eventTitle = "收藏一场比赛活动",
            ),
            SampleContactUpgrade(
                id = "sample-person-hanmei", name = "韩梅", relation = RelationCategory.FAMILY,
                detail = "亲戚", tags = listOf("家人", "节日"), phone = "13800026666",
                note = "表姐，逢年过节会聚。",
                month = 8, dayOfMonth = 15, calendar = CalendarType.LUNAR, cadenceDays = 30,
                daysSinceContact = 12, introducerId = null,
                kind = InteractionKind.MESSAGE, interactionNote = "微信聊了过节安排。",
                eventTitle = "收藏杭州餐厅",
            ),
        )

        seeds.forEach { seed ->
            if (person(seed.id) != null) return@forEach
            savePerson(
                Person(
                    id = seed.id,
                    name = seed.name,
                    relation = seed.relation,
                    relationDetail = seed.detail,
                    tags = seed.tags,
                    phone = seed.phone,
                    note = seed.note,
                    birthdayMonth = seed.month,
                    birthdayDay = seed.dayOfMonth,
                    birthdayCalendar = seed.calendar,
                    cadenceDays = seed.cadenceDays,
                    lastContactAt = now - seed.daysSinceContact * day,
                    introducerId = seed.introducerId,
                    isSample = true,
                    createdAt = now - 400 * day,
                    updatedAt = now - seed.daysSinceContact * day,
                ),
            )
            addInteraction(
                seed.id,
                seed.kind,
                now - seed.daysSinceContact * day,
                seed.interactionNote,
                isSample = true,
            )
            linkEventByTitle(seed.id, seed.eventTitle)
            changed = true
        }
        return changed
    }

    private data class SampleContactUpgrade(
        val id: String,
        val name: String,
        val relation: RelationCategory,
        val detail: String,
        val tags: List<String>,
        val phone: String,
        val note: String,
        val month: Int,
        val dayOfMonth: Int,
        val calendar: CalendarType,
        val cadenceDays: Int,
        val daysSinceContact: Int,
        val introducerId: String?,
        val kind: InteractionKind,
        val interactionNote: String,
        val eventTitle: String,
    )

    private fun linkEventByTitle(personId: String, title: String) {
        db.rawQuery("SELECT id FROM events WHERE title = ? LIMIT 1", arrayOf(title)).use { cursor ->
            if (cursor.moveToFirst()) linkEvent(personId, cursor.getString(0), isSample = true)
        }
    }

    /** 清除示例人脉，返回需要删除的头像文件。 */
    fun clearSamplePeople(): List<String> {
        val avatars = db.rawQuery(
            "SELECT avatar_path FROM people WHERE is_sample = 1 AND avatar_path IS NOT NULL", null,
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }
        db.beginTransaction()
        try {
            db.delete("interactions", "is_sample = 1", null)
            db.delete("anniversaries", "is_sample = 1", null)
            db.delete("gifts", "is_sample = 1", null)
            db.delete("event_people", "is_sample = 1", null)
            db.delete("people", "is_sample = 1", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return avatars
    }

    // ---------------------------------------------------------------------
    // 内部工具
    // ---------------------------------------------------------------------

    private fun recomputeContact(personId: String) {
        val cadence = db.rawQuery(
            "SELECT cadence_days FROM people WHERE id = ?", arrayOf(personId),
        ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val last = db.rawQuery(
            "SELECT MAX(occurred_at) FROM interactions WHERE person_id = ?", arrayOf(personId),
        ).use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }
        val next = if (cadence > 0 && last != null) {
            PeopleDates.startOfDay(last) + cadence * DAY_MS + 12 * 60 * 60 * 1000L
        } else {
            null
        }
        db.update(
            "people",
            ContentValues().apply {
                if (last != null) put("last_contact_at", last) else putNull("last_contact_at")
                if (next != null) put("next_contact_at", next) else putNull("next_contact_at")
                put("updated_at", System.currentTimeMillis())
            },
            "id = ?",
            arrayOf(personId),
        )
    }

    private fun anniversariesFor(personIds: List<String>): Map<String, List<Anniversary>> {
        if (personIds.isEmpty()) return emptyMap()
        val placeholders = personIds.joinToString(",") { "?" }
        return db.rawQuery(
            "SELECT * FROM anniversaries WHERE person_id IN ($placeholders) ORDER BY month, day",
            personIds.toTypedArray(),
        ).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.toAnniversary()) }
                .groupBy { it.personId }
        }
    }

    private fun Cursor.toPerson(): Person {
        val tagsRaw = str("tags")
        return Person(
            id = str("id"),
            name = str("name"),
            avatarPath = strOrNull("avatar_path"),
            relation = RelationCategory.fromLabel(str("relation")),
            relationDetail = strOrNull("relation_detail"),
            tags = PeopleTags.parse(tagsRaw),
            phone = str("phone"),
            note = str("note"),
            birthdayYear = intOrNull("birthday_year"),
            birthdayMonth = intOrNull("birthday_month"),
            birthdayDay = intOrNull("birthday_day"),
            birthdayCalendar = CalendarType.fromKey(str("birthday_calendar")),
            meetAt = longOrNull("meet_at"),
            cadenceDays = int("cadence_days"),
            lastContactAt = longOrNull("last_contact_at"),
            nextContactAt = longOrNull("next_contact_at"),
            introducerId = strOrNull("introducer_id"),
            introducerName = strOrNull("introducer_name"),
            pinyin = str("pinyin"),
            pinyinInitials = str("pinyin_initials"),
            aiOptOut = bool("ai_opt_out"),
            isSample = bool("is_sample"),
            createdAt = long("created_at"),
            updatedAt = long("updated_at"),
        )
    }

    private fun Cursor.toInteraction(): Interaction = Interaction(
        id = str("id"),
        personId = str("person_id"),
        kind = InteractionKind.fromKey(str("kind")),
        occurredAt = long("occurred_at"),
        note = str("note"),
        eventId = strOrNull("event_id"),
        eventTitle = strOrNull("event_title"),
        eventThumbPath = strOrNull("event_thumb"),
        placeName = strOrNull("place_name"),
        isSample = bool("is_sample"),
        createdAt = long("created_at"),
    )

    private fun Cursor.toAnniversary(): Anniversary = Anniversary(
        id = str("id"),
        personId = str("person_id"),
        title = str("title"),
        year = intOrNull("year"),
        month = int("month"),
        day = int("day"),
        calendar = CalendarType.fromKey(str("calendar")),
        recurring = bool("recurring"),
        note = str("note"),
        isSample = bool("is_sample"),
        createdAt = long("created_at"),
    )

    private fun Cursor.toGift(): GiftRecord = GiftRecord(
        id = str("id"),
        personId = str("person_id"),
        direction = GiftDirection.fromKey(str("direction")),
        amountFen = long("amount_fen"),
        occasion = str("occasion"),
        occurredAt = long("occurred_at"),
        note = str("note"),
        isSample = bool("is_sample"),
        createdAt = long("created_at"),
    )

    private fun Cursor.toPersonMemory(): PersonMemory = PersonMemory(
        eventId = str("event_id"),
        title = str("title"),
        eventTime = longOrNull("event_time"),
        eventType = str("event_type"),
        placeName = strOrNull("place_name"),
        latitude = doubleOrNull("place_lat"),
        longitude = doubleOrNull("place_lon"),
        thumbPath = strOrNull("thumb_path"),
        imagePath = strOrNull("image_path"),
        isSample = bool("event_sample"),
    )

    private fun Cursor.intOrNull(column: String): Int? =
        getColumnIndexOrThrow(column).let { if (isNull(it)) null else getInt(it) }

    companion object {
        private const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
