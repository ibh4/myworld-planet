package com.myworld.planet.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 备份格式：ZIP 内包含 data.json（结构化的全部表）与可选的 images/ 目录。
 * 备份文件不加密；界面不得声称已加密。
 * 导入只做新增，不覆盖已有数据；按 source_record.id 去重。
 */
object BackupCodec {

    private val json = Json { prettyPrint = false; ignoreUnknownKeys = true; encodeDefaults = true }

    @Serializable
    data class SourceDto(
        val id: String, val type: String, val rawText: String,
        val imagePath: String?, val thumbPath: String?, val modelText: String?,
        val draftJson: String?, val source: String, val createdAt: Long,
        val updatedAt: Long, val isSample: Boolean,
    )

    @Serializable
    data class PlaceDto(
        val id: String, val name: String, val lat: Double?, val lon: Double?,
        val coordinateSource: String, val accuracy: String, val confirmed: Boolean,
        val isSample: Boolean,
    )

    @Serializable
    data class EventDto(
        val id: String, val title: String, val summary: String, val eventType: String,
        val eventTime: Long?, val timeText: String, val placeId: String?,
        val sourceRecordId: String?, val createdAt: Long, val updatedAt: Long,
        val isSample: Boolean,
    )

    @Serializable
    data class ExpenseDto(
        val id: String, val amountFen: Long, val currency: String, val kind: String,
        val category: String, val occurredAt: Long?, val placeId: String?,
        val eventId: String?, val sourceRecordId: String?, val isSample: Boolean,
    )

    @Serializable
    data class ItemDto(
        val id: String, val name: String, val brandModel: String, val purchaseAt: Long?,
        val priceFen: Long?, val storageLocation: String, val warrantyText: String,
        val imagePath: String?, val thumbPath: String?, val sourceRecordId: String?,
        val isSample: Boolean,
    )

    @Serializable
    data class IntentDto(
        val id: String, val title: String, val type: String, val status: String,
        val dueAt: Long?, val dueText: String, val notes: String,
        val sourceRecordId: String?, val reminderAt: Long?, val isSample: Boolean,
    )

    @Serializable
    data class RelationDto(
        val id: String, val fromType: String, val fromId: String, val toType: String,
        val toId: String, val relation: String, val isSample: Boolean,
    )

    @Serializable
    data class PersonDto(
        val id: String, val name: String, val avatarPath: String?, val relation: String,
        val tags: String, val phone: String, val note: String,
        val birthdayYear: Int?, val birthdayMonth: Int?, val birthdayDay: Int?,
        val birthdayCalendar: String, val meetAt: Long?, val cadenceDays: Int,
        val lastContactAt: Long?, val nextContactAt: Long?, val introducerId: String?,
        val pinyin: String, val pinyinInitials: String, val aiOptOut: Boolean,
        val isSample: Boolean, val createdAt: Long, val updatedAt: Long,
    )

    @Serializable
    data class InteractionDto(
        val id: String, val personId: String, val kind: String, val occurredAt: Long,
        val note: String, val eventId: String?, val isSample: Boolean, val createdAt: Long,
    )

    @Serializable
    data class AnniversaryDto(
        val id: String, val personId: String, val title: String, val year: Int?,
        val month: Int, val day: Int, val calendar: String, val recurring: Boolean,
        val note: String, val isSample: Boolean, val createdAt: Long,
    )

    @Serializable
    data class GiftDto(
        val id: String, val personId: String, val direction: String, val amountFen: Long,
        val occasion: String, val occurredAt: Long, val note: String,
        val isSample: Boolean, val createdAt: Long,
    )

    @Serializable
    data class EventPersonDto(
        val eventId: String, val personId: String, val isSample: Boolean, val createdAt: Long,
    )

    @Serializable
    data class Payload(
        val app: String = "MyWorld",
        val schema: Int = 2,
        val exportedAt: Long,
        val imagesIncluded: Boolean,
        val sources: List<SourceDto>,
        val places: List<PlaceDto>,
        val events: List<EventDto>,
        val expenses: List<ExpenseDto>,
        val items: List<ItemDto>,
        val intents: List<IntentDto>,
        val relations: List<RelationDto>,
        val people: List<PersonDto> = emptyList(),
        val interactions: List<InteractionDto> = emptyList(),
        val anniversaries: List<AnniversaryDto> = emptyList(),
        val gifts: List<GiftDto> = emptyList(),
        val eventPeople: List<EventPersonDto> = emptyList(),
    )

    data class ExportSummary(val bytes: Long, val recordCount: Int, val images: Int)
    data class ImportSummary(val imported: Int, val skipped: Int)

    fun write(
        context: Context,
        db: SQLiteDatabase,
        output: OutputStream,
        includeImages: Boolean,
    ): ExportSummary {
        val sources = readSources(db)
        val places = readPlaces(db)
        val events = readEvents(db)
        val expenses = readExpenses(db)
        val items = readItems(db)
        val intents = readIntents(db)
        val relations = readRelations(db)
        val people = readPeople(db)
        val interactions = readInteractions(db)
        val anniversaries = readAnniversaries(db)
        val gifts = readGifts(db)
        val eventPeople = readEventPeople(db)

        val imagePaths = mutableSetOf<String>()
        if (includeImages) {
            sources.forEach { source ->
                source.imagePath?.let(imagePaths::add)
                source.thumbPath?.let(imagePaths::add)
            }
            items.forEach { item ->
                item.imagePath?.let(imagePaths::add)
                item.thumbPath?.let(imagePaths::add)
            }
            people.forEach { person ->
                person.avatarPath?.let(imagePaths::add)
            }
        }
        val existingImages = imagePaths.mapNotNull { path -> File(path).takeIf { it.isFile } }
        val nameByPath = existingImages.associate { it.absolutePath to it.name }

        fun remap(path: String?): String? =
            if (includeImages && path != null && nameByPath.containsKey(path)) "images/${nameByPath[path]}" else null

        val payload = Payload(
            exportedAt = System.currentTimeMillis(),
            imagesIncluded = includeImages,
            sources = sources.map { it.copy(imagePath = remap(it.imagePath), thumbPath = remap(it.thumbPath)) },
            places = places,
            events = events,
            expenses = expenses,
            items = items.map { it.copy(imagePath = remap(it.imagePath), thumbPath = remap(it.thumbPath)) },
            intents = intents,
            relations = relations,
            people = people.map { it.copy(avatarPath = remap(it.avatarPath)) },
            interactions = interactions,
            anniversaries = anniversaries,
            gifts = gifts,
            eventPeople = eventPeople,
        )
        val jsonBytes = json.encodeToString(Payload.serializer(), payload).toByteArray(Charsets.UTF_8)

        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("data.json"))
            zip.write(jsonBytes)
            zip.closeEntry()
            if (includeImages) {
                existingImages.distinctBy { it.absolutePath }.forEach { file ->
                    zip.putNextEntry(ZipEntry("images/${file.name}"))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
        return ExportSummary(jsonBytes.size.toLong(), events.size + people.size, existingImages.size)
    }

    fun read(context: Context, db: SQLiteDatabase, input: InputStream): ImportSummary {
        var dataJson: ByteArray? = null
        val extractedImages = mutableMapOf<String, File>()
        ZipInputStream(input.buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == "data.json") {
                    dataJson = zip.readBytes()
                } else if (entry.name.startsWith("images/") && !entry.isDirectory) {
                    val fileName = entry.name.removePrefix("images/").substringAfterLast('/')
                    if (fileName.isNotBlank() && !fileName.contains("..")) {
                        val dir = File(context.filesDir, "images").apply { mkdirs() }
                        val target = File(dir, fileName)
                        if (!target.exists()) {
                            target.outputStream().use { output -> zip.copyTo(output) }
                        }
                        extractedImages[fileName] = target
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val payload = json.decodeFromString(
            Payload.serializer(),
            (dataJson ?: error("备份文件缺少 data.json")).toString(Charsets.UTF_8),
        )
        var imported = 0
        var skipped = 0

        fun pathFor(backupPath: String?): String? {
            if (backupPath == null) return null
            val name = backupPath.removePrefix("images/")
            return extractedImages[name]?.absolutePath
        }

        db.beginTransaction()
        try {
            payload.sources.forEach { source ->
                if (sourceExists(db, source.id)) {
                    skipped++
                } else {
                    db.insertOrThrow(
                        "source_records", null,
                        android.content.ContentValues().apply {
                            put("id", source.id)
                            put("type", source.type)
                            put("raw_text", source.rawText)
                            put("image_path", pathFor(source.imagePath))
                            put("thumb_path", pathFor(source.thumbPath))
                            put("model_text", source.modelText)
                            put("draft_json", source.draftJson)
                            put("source", source.source)
                            put("created_at", source.createdAt)
                            put("updated_at", source.updatedAt)
                            put("is_sample", if (source.isSample) 1 else 0)
                        },
                    )
                    imported++
                }
            }
            payload.places.forEach { place ->
                if (exists(db, "places", place.id)) {
                    skipped++
                } else {
                    db.insertOrThrow(
                        "places", null,
                        android.content.ContentValues().apply {
                            put("id", place.id)
                            put("name", place.name)
                            put("lat", place.lat)
                            put("lon", place.lon)
                            put("coordinate_source", place.coordinateSource)
                            put("accuracy", place.accuracy)
                            put("confirmed", if (place.confirmed) 1 else 0)
                            put("is_sample", if (place.isSample) 1 else 0)
                        },
                    )
                    imported++
                }
            }
            payload.events.forEach { event ->
                if (exists(db, "events", event.id)) {
                    skipped++
                } else {
                    db.insertOrThrow(
                        "events", null,
                        android.content.ContentValues().apply {
                            put("id", event.id)
                            put("title", event.title)
                            put("summary", event.summary)
                            put("event_type", event.eventType)
                            put("event_time", event.eventTime)
                            put("time_text", event.timeText)
                            put("place_id", event.placeId)
                            put("source_record_id", event.sourceRecordId)
                            put("created_at", event.createdAt)
                            put("updated_at", event.updatedAt)
                            put("is_sample", if (event.isSample) 1 else 0)
                        },
                    )
                    imported++
                }
            }
            payload.expenses.forEach { expense ->
                if (exists(db, "expenses", expense.id)) {
                    skipped++
                } else {
                    db.insertOrThrow(
                        "expenses", null,
                        android.content.ContentValues().apply {
                            put("id", expense.id)
                            put("amount_fen", expense.amountFen)
                            put("currency", expense.currency)
                            put("kind", expense.kind)
                            put("category", expense.category)
                            put("occurred_at", expense.occurredAt)
                            put("place_id", expense.placeId)
                            put("event_id", expense.eventId)
                            put("source_record_id", expense.sourceRecordId)
                            put("is_sample", if (expense.isSample) 1 else 0)
                        },
                    )
                    imported++
                }
            }
            payload.items.forEach { item ->
                if (exists(db, "items", item.id)) {
                    skipped++
                } else {
                    db.insertOrThrow(
                        "items", null,
                        android.content.ContentValues().apply {
                            put("id", item.id)
                            put("name", item.name)
                            put("brand_model", item.brandModel)
                            put("purchase_at", item.purchaseAt)
                            put("price_fen", item.priceFen)
                            put("storage_location", item.storageLocation)
                            put("warranty_text", item.warrantyText)
                            put("image_path", pathFor(item.imagePath))
                            put("thumb_path", pathFor(item.thumbPath))
                            put("source_record_id", item.sourceRecordId)
                            put("is_sample", if (item.isSample) 1 else 0)
                        },
                    )
                    imported++
                }
            }
            payload.intents.forEach { intent ->
                if (exists(db, "intents", intent.id)) {
                    skipped++
                } else {
                    db.insertOrThrow(
                        "intents", null,
                        android.content.ContentValues().apply {
                            put("id", intent.id)
                            put("title", intent.title)
                            put("type", intent.type)
                            put("status", intent.status)
                            put("due_at", intent.dueAt)
                            put("due_text", intent.dueText)
                            put("notes", intent.notes)
                            put("source_record_id", intent.sourceRecordId)
                            put("reminder_at", intent.reminderAt)
                            put("is_sample", if (intent.isSample) 1 else 0)
                        },
                    )
                    imported++
                }
            }
            payload.relations.forEach { relation ->
                if (exists(db, "record_relations", relation.id)) {
                    skipped++
                } else {
                    db.insertOrThrow(
                        "record_relations", null,
                        android.content.ContentValues().apply {
                            put("id", relation.id)
                            put("from_type", relation.fromType)
                            put("from_id", relation.fromId)
                            put("to_type", relation.toType)
                            put("to_id", relation.toId)
                            put("relation", relation.relation)
                            put("is_sample", if (relation.isSample) 1 else 0)
                        },
                    )
                }
            }
            payload.people.forEach { person ->
                if (exists(db, "people", person.id)) {
                    skipped++
                } else {
                    db.insertOrThrow(
                        "people", null,
                        android.content.ContentValues().apply {
                            put("id", person.id)
                            put("name", person.name)
                            put("avatar_path", pathFor(person.avatarPath))
                            put("relation", person.relation)
                            put("tags", person.tags)
                            put("phone", person.phone)
                            put("note", person.note)
                            put("birthday_year", person.birthdayYear)
                            put("birthday_month", person.birthdayMonth)
                            put("birthday_day", person.birthdayDay)
                            put("birthday_calendar", person.birthdayCalendar)
                            put("meet_at", person.meetAt)
                            put("cadence_days", person.cadenceDays)
                            put("last_contact_at", person.lastContactAt)
                            put("next_contact_at", person.nextContactAt)
                            put("introducer_id", person.introducerId)
                            put("pinyin", person.pinyin)
                            put("pinyin_initials", person.pinyinInitials)
                            put("ai_opt_out", if (person.aiOptOut) 1 else 0)
                            put("is_sample", if (person.isSample) 1 else 0)
                            put("created_at", person.createdAt)
                            put("updated_at", person.updatedAt)
                        },
                    )
                    imported++
                }
            }
            payload.interactions.forEach { interaction ->
                if (exists(db, "interactions", interaction.id)) {
                    skipped++
                } else {
                    db.insertOrThrow(
                        "interactions", null,
                        android.content.ContentValues().apply {
                            put("id", interaction.id)
                            put("person_id", interaction.personId)
                            put("kind", interaction.kind)
                            put("occurred_at", interaction.occurredAt)
                            put("note", interaction.note)
                            put("event_id", interaction.eventId)
                            put("is_sample", if (interaction.isSample) 1 else 0)
                            put("created_at", interaction.createdAt)
                        },
                    )
                    imported++
                }
            }
            payload.anniversaries.forEach { anniversary ->
                if (exists(db, "anniversaries", anniversary.id)) {
                    skipped++
                } else {
                    db.insertOrThrow(
                        "anniversaries", null,
                        android.content.ContentValues().apply {
                            put("id", anniversary.id)
                            put("person_id", anniversary.personId)
                            put("title", anniversary.title)
                            put("year", anniversary.year)
                            put("month", anniversary.month)
                            put("day", anniversary.day)
                            put("calendar", anniversary.calendar)
                            put("recurring", if (anniversary.recurring) 1 else 0)
                            put("note", anniversary.note)
                            put("is_sample", if (anniversary.isSample) 1 else 0)
                            put("created_at", anniversary.createdAt)
                        },
                    )
                    imported++
                }
            }
            payload.gifts.forEach { gift ->
                if (exists(db, "gifts", gift.id)) {
                    skipped++
                } else {
                    db.insertOrThrow(
                        "gifts", null,
                        android.content.ContentValues().apply {
                            put("id", gift.id)
                            put("person_id", gift.personId)
                            put("direction", gift.direction)
                            put("amount_fen", gift.amountFen)
                            put("occasion", gift.occasion)
                            put("occurred_at", gift.occurredAt)
                            put("note", gift.note)
                            put("is_sample", if (gift.isSample) 1 else 0)
                            put("created_at", gift.createdAt)
                        },
                    )
                    imported++
                }
            }
            payload.eventPeople.forEach { link ->
                if (eventPersonExists(db, link.eventId, link.personId)) {
                    skipped++
                } else {
                    db.insertOrThrow(
                        "event_people", null,
                        android.content.ContentValues().apply {
                            put("event_id", link.eventId)
                            put("person_id", link.personId)
                            put("is_sample", if (link.isSample) 1 else 0)
                            put("created_at", link.createdAt)
                        },
                    )
                    imported++
                }
            }
            db.setTransactionSuccessful()
        } catch (error: Exception) {
            throw IllegalStateException("导入失败，已回滚：${error.message ?: "数据格式不正确"}", error)
        } finally {
            db.endTransaction()
        }
        return ImportSummary(imported, skipped)
    }

    private fun exists(db: SQLiteDatabase, table: String, id: String): Boolean =
        db.rawQuery("SELECT 1 FROM $table WHERE id = ? LIMIT 1", arrayOf(id)).use { it.moveToFirst() }

    private fun sourceExists(db: SQLiteDatabase, id: String): Boolean =
        exists(db, "source_records", id)

    private fun eventPersonExists(db: SQLiteDatabase, eventId: String, personId: String): Boolean =
        db.rawQuery(
            "SELECT 1 FROM event_people WHERE event_id = ? AND person_id = ? LIMIT 1",
            arrayOf(eventId, personId),
        ).use { it.moveToFirst() }

    private fun readSources(db: SQLiteDatabase): List<SourceDto> =
        db.rawQuery("SELECT * FROM source_records ORDER BY created_at", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(
                    SourceDto(
                        id = cursor.str("id"), type = cursor.str("type"),
                        rawText = cursor.str("raw_text"), imagePath = cursor.strOrNull("image_path"),
                        thumbPath = cursor.strOrNull("thumb_path"), modelText = cursor.strOrNull("model_text"),
                        draftJson = cursor.strOrNull("draft_json"), source = cursor.str("source"),
                        createdAt = cursor.long("created_at"), updatedAt = cursor.long("updated_at"),
                        isSample = cursor.bool("is_sample"),
                    ),
                )
            }
        }

    private fun readPlaces(db: SQLiteDatabase): List<PlaceDto> =
        db.rawQuery("SELECT * FROM places ORDER BY name", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(
                    PlaceDto(
                        id = cursor.str("id"), name = cursor.str("name"),
                        lat = cursor.doubleOrNull("lat"), lon = cursor.doubleOrNull("lon"),
                        coordinateSource = cursor.str("coordinate_source"),
                        accuracy = cursor.str("accuracy"), confirmed = cursor.bool("confirmed"),
                        isSample = cursor.bool("is_sample"),
                    ),
                )
            }
        }

    private fun readEvents(db: SQLiteDatabase): List<EventDto> =
        db.rawQuery("SELECT * FROM events ORDER BY created_at", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(
                    EventDto(
                        id = cursor.str("id"), title = cursor.str("title"), summary = cursor.str("summary"),
                        eventType = cursor.str("event_type"), eventTime = cursor.longOrNull("event_time"),
                        timeText = cursor.str("time_text"), placeId = cursor.strOrNull("place_id"),
                        sourceRecordId = cursor.strOrNull("source_record_id"),
                        createdAt = cursor.long("created_at"), updatedAt = cursor.long("updated_at"),
                        isSample = cursor.bool("is_sample"),
                    ),
                )
            }
        }

    private fun readExpenses(db: SQLiteDatabase): List<ExpenseDto> =
        db.rawQuery("SELECT * FROM expenses ORDER BY occurred_at", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(
                    ExpenseDto(
                        id = cursor.str("id"), amountFen = cursor.long("amount_fen"),
                        currency = cursor.str("currency"), kind = cursor.str("kind"),
                        category = cursor.str("category"), occurredAt = cursor.longOrNull("occurred_at"),
                        placeId = cursor.strOrNull("place_id"), eventId = cursor.strOrNull("event_id"),
                        sourceRecordId = cursor.strOrNull("source_record_id"),
                        isSample = cursor.bool("is_sample"),
                    ),
                )
            }
        }

    private fun readItems(db: SQLiteDatabase): List<ItemDto> =
        db.rawQuery("SELECT * FROM items", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(
                    ItemDto(
                        id = cursor.str("id"), name = cursor.str("name"),
                        brandModel = cursor.str("brand_model"), purchaseAt = cursor.longOrNull("purchase_at"),
                        priceFen = cursor.longOrNull("price_fen"), storageLocation = cursor.str("storage_location"),
                        warrantyText = cursor.str("warranty_text"), imagePath = cursor.strOrNull("image_path"),
                        thumbPath = cursor.strOrNull("thumb_path"),
                        sourceRecordId = cursor.strOrNull("source_record_id"),
                        isSample = cursor.bool("is_sample"),
                    ),
                )
            }
        }

    private fun readIntents(db: SQLiteDatabase): List<IntentDto> =
        db.rawQuery("SELECT * FROM intents", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(
                    IntentDto(
                        id = cursor.str("id"), title = cursor.str("title"), type = cursor.str("type"),
                        status = cursor.str("status"), dueAt = cursor.longOrNull("due_at"),
                        dueText = cursor.str("due_text"), notes = cursor.str("notes"),
                        sourceRecordId = cursor.strOrNull("source_record_id"),
                        reminderAt = cursor.longOrNull("reminder_at"),
                        isSample = cursor.bool("is_sample"),
                    ),
                )
            }
        }

    private fun readRelations(db: SQLiteDatabase): List<RelationDto> =
        db.rawQuery("SELECT * FROM record_relations", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(
                    RelationDto(
                        id = cursor.str("id"), fromType = cursor.str("from_type"),
                        fromId = cursor.str("from_id"), toType = cursor.str("to_type"),
                        toId = cursor.str("to_id"), relation = cursor.str("relation"),
                        isSample = cursor.bool("is_sample"),
                    ),
                )
            }
        }

    private fun readPeople(db: SQLiteDatabase): List<PersonDto> =
        db.rawQuery("SELECT * FROM people ORDER BY created_at", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(
                    PersonDto(
                        id = cursor.str("id"), name = cursor.str("name"),
                        avatarPath = cursor.strOrNull("avatar_path"), relation = cursor.str("relation"),
                        tags = cursor.str("tags"), phone = cursor.str("phone"), note = cursor.str("note"),
                        birthdayYear = cursor.intOrNull("birthday_year"),
                        birthdayMonth = cursor.intOrNull("birthday_month"),
                        birthdayDay = cursor.intOrNull("birthday_day"),
                        birthdayCalendar = cursor.str("birthday_calendar"),
                        meetAt = cursor.longOrNull("meet_at"), cadenceDays = cursor.int("cadence_days"),
                        lastContactAt = cursor.longOrNull("last_contact_at"),
                        nextContactAt = cursor.longOrNull("next_contact_at"),
                        introducerId = cursor.strOrNull("introducer_id"),
                        pinyin = cursor.str("pinyin"), pinyinInitials = cursor.str("pinyin_initials"),
                        aiOptOut = cursor.bool("ai_opt_out"), isSample = cursor.bool("is_sample"),
                        createdAt = cursor.long("created_at"), updatedAt = cursor.long("updated_at"),
                    ),
                )
            }
        }

    private fun readInteractions(db: SQLiteDatabase): List<InteractionDto> =
        db.rawQuery("SELECT * FROM interactions ORDER BY occurred_at", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(
                    InteractionDto(
                        id = cursor.str("id"), personId = cursor.str("person_id"),
                        kind = cursor.str("kind"), occurredAt = cursor.long("occurred_at"),
                        note = cursor.str("note"), eventId = cursor.strOrNull("event_id"),
                        isSample = cursor.bool("is_sample"), createdAt = cursor.long("created_at"),
                    ),
                )
            }
        }

    private fun readAnniversaries(db: SQLiteDatabase): List<AnniversaryDto> =
        db.rawQuery("SELECT * FROM anniversaries ORDER BY month, day", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(
                    AnniversaryDto(
                        id = cursor.str("id"), personId = cursor.str("person_id"),
                        title = cursor.str("title"), year = cursor.intOrNull("year"),
                        month = cursor.int("month"), day = cursor.int("day"),
                        calendar = cursor.str("calendar"), recurring = cursor.bool("recurring"),
                        note = cursor.str("note"), isSample = cursor.bool("is_sample"),
                        createdAt = cursor.long("created_at"),
                    ),
                )
            }
        }

    private fun readGifts(db: SQLiteDatabase): List<GiftDto> =
        db.rawQuery("SELECT * FROM gifts ORDER BY occurred_at", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(
                    GiftDto(
                        id = cursor.str("id"), personId = cursor.str("person_id"),
                        direction = cursor.str("direction"), amountFen = cursor.long("amount_fen"),
                        occasion = cursor.str("occasion"), occurredAt = cursor.long("occurred_at"),
                        note = cursor.str("note"), isSample = cursor.bool("is_sample"),
                        createdAt = cursor.long("created_at"),
                    ),
                )
            }
        }

    private fun readEventPeople(db: SQLiteDatabase): List<EventPersonDto> =
        db.rawQuery("SELECT * FROM event_people", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(
                    EventPersonDto(
                        eventId = cursor.str("event_id"), personId = cursor.str("person_id"),
                        isSample = cursor.bool("is_sample"), createdAt = cursor.long("created_at"),
                    ),
                )
            }
        }

    private fun Cursor.intOrNull(column: String): Int? =
        getColumnIndexOrThrow(column).let { if (isNull(it)) null else getInt(it) }

    @Suppress("unused")
    private fun newId(): String = UUID.randomUUID().toString()
}
