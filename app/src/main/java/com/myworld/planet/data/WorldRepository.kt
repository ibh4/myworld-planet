package com.myworld.planet.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.util.UUID

/** 消费列表行：带地点与事件标题，便于展示。 */
data class ExpenseRow(
    val expense: Expense,
    val placeName: String?,
    val eventTitle: String?,
    val thumbPath: String?,
)

/** 星球时间范围筛选。 */
enum class TimeRange(val label: String) {
    THIS_MONTH("本月"),
    THIS_YEAR("本年"),
    ALL("全部"),
}

/**
 * 统一数据仓库：所有页面共享同一套事件 / 地点 / 消费 / 物品 / 意图数据。
 * 示例数据通过 is_sample 标记，与真实数据严格隔离。
 */
class WorldRepository(private val helper: MyWorldDb) {

    private val db: SQLiteDatabase get() = helper.writableDatabase

    // ---------------------------------------------------------------------
    // 查询
    // ---------------------------------------------------------------------

    fun timeline(
        query: String = "",
        includeSample: Boolean = true,
        eventType: EventType? = null,
        from: Long? = null,
        to: Long? = null,
    ): List<TimelineEntry> {
        val where = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (!includeSample) where += "e.is_sample = 0"
        if (eventType != null) {
            where += "e.event_type = ?"
            args += eventType.key
        }
        if (from != null) {
            where += "COALESCE(e.event_time, e.created_at) >= ?"
            args += from.toString()
        }
        if (to != null) {
            where += "COALESCE(e.event_time, e.created_at) <= ?"
            args += to.toString()
        }
        if (query.isNotBlank()) {
            val like = "%${query.trim()}%"
            where += """
                (e.title LIKE ? OR e.summary LIKE ? OR e.time_text LIKE ?
                 OR s.raw_text LIKE ? OR s.model_text LIKE ? OR p.name LIKE ?
                 OR EXISTS (SELECT 1 FROM items i WHERE i.source_record_id = e.source_record_id AND i.name LIKE ?)
                 OR EXISTS (SELECT 1 FROM intents it WHERE it.source_record_id = e.source_record_id AND it.title LIKE ?))
            """.trimIndent()
            repeat(8) { args += like }
        }
        val clause = if (where.isEmpty()) "" else "WHERE " + where.joinToString(" AND ")
        val sql = """
            SELECT e.id, e.title, e.summary, e.event_type, e.event_time, e.time_text,
                   e.place_id, e.source_record_id, e.created_at, e.updated_at, e.is_sample,
                   p.name AS place_name, p.lat AS place_lat, p.lon AS place_lon,
                   p.coordinate_source AS place_source, p.accuracy AS place_accuracy,
                   p.confirmed AS place_confirmed, p.is_sample AS place_sample,
                   s.thumb_path AS record_thumb, s.image_path AS record_image,
                   (SELECT COUNT(*) FROM expenses x WHERE x.event_id = e.id) AS expense_count,
                   (SELECT COALESCE(SUM(x.amount_fen), 0) FROM expenses x
                        WHERE x.event_id = e.id AND x.kind = 'EXPENSE') AS expense_sum,
                   (SELECT COUNT(*) FROM items x WHERE x.source_record_id = e.source_record_id) AS item_count,
                   (SELECT COUNT(*) FROM intents x WHERE x.source_record_id = e.source_record_id) AS intent_count
            FROM events e
            LEFT JOIN places p ON p.id = e.place_id
            LEFT JOIN source_records s ON s.id = e.source_record_id
            $clause
            ORDER BY COALESCE(e.event_time, e.created_at) DESC, e.created_at DESC
        """.trimIndent()
        return db.rawQuery(sql, args.toTypedArray()).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toTimelineEntry())
            }
        }
    }

    /** 从已有的时间线结果里挑出没有可靠坐标的记录，避免再跑一次完整的时间线查询。 */
    fun unlocatedOf(entries: List<TimelineEntry>): List<TimelineEntry> = entries.filter { entry ->
        entry.event.placeId == null ||
            entry.place?.latitude == null ||
            entry.place.longitude == null
    }

    fun items(includeSample: Boolean): List<Item> {
        val clause = if (includeSample) "" else "WHERE is_sample = 0"
        return db.rawQuery(
            "SELECT * FROM items $clause ORDER BY COALESCE(purchase_at, 0) DESC, name",
            null,
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toItem()) } }
    }

    fun intents(includeSample: Boolean): List<Intent> {
        val clause = if (includeSample) "" else "WHERE is_sample = 0"
        return db.rawQuery(
            """
            SELECT * FROM intents $clause
            ORDER BY CASE WHEN due_at IS NULL THEN 1 ELSE 0 END, due_at ASC, title
            """.trimIndent(),
            null,
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toIntent()) } }
    }

    fun expenses(includeSample: Boolean): List<ExpenseRow> {
        val clause = if (includeSample) "" else "WHERE x.is_sample = 0"
        return db.rawQuery(
            """
            SELECT x.*, p.name AS place_name, e.title AS event_title, s.thumb_path AS thumb_path
            FROM expenses x
            LEFT JOIN places p ON p.id = x.place_id
            LEFT JOIN events e ON e.id = x.event_id
            LEFT JOIN source_records s ON s.id = x.source_record_id
            $clause
            ORDER BY COALESCE(x.occurred_at, 0) DESC
            """.trimIndent(),
            null,
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        ExpenseRow(
                            expense = cursor.toExpense(),
                            placeName = cursor.strOrNull("place_name"),
                            eventTitle = cursor.strOrNull("event_title"),
                            thumbPath = cursor.strOrNull("thumb_path"),
                        ),
                    )
                }
            }
        }
    }

    fun places(includeSample: Boolean): List<Place> {
        val clause = if (includeSample) "" else "WHERE is_sample = 0"
        return db.rawQuery("SELECT * FROM places $clause ORDER BY name", null).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.toPlace()) }
        }
    }

    fun detail(eventId: String): DetailBundle? {
        val event = db.rawQuery("SELECT * FROM events WHERE id = ?", arrayOf(eventId)).use { cursor ->
            if (cursor.moveToFirst()) cursor.toEvent() else null
        } ?: return null
        val place = event.placeId?.let { placeId ->
            db.rawQuery("SELECT * FROM places WHERE id = ?", arrayOf(placeId)).use { cursor ->
                if (cursor.moveToFirst()) cursor.toPlace() else null
            }
        }
        val record = event.sourceRecordId?.let { sourceId ->
            db.rawQuery("SELECT * FROM source_records WHERE id = ?", arrayOf(sourceId)).use { cursor ->
                if (cursor.moveToFirst()) cursor.toSourceRecord() else null
            }
        }
        val expense = db.rawQuery(
            "SELECT * FROM expenses WHERE event_id = ? ORDER BY occurred_at DESC LIMIT 1",
            arrayOf(eventId),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.toExpense() else null }
        val item = event.sourceRecordId?.let { sourceId ->
            db.rawQuery(
                "SELECT * FROM items WHERE source_record_id = ? LIMIT 1",
                arrayOf(sourceId),
            ).use { cursor -> if (cursor.moveToFirst()) cursor.toItem() else null }
        }
        val intents = db.rawQuery(
            "SELECT * FROM intents WHERE source_record_id = ? ORDER BY title",
            arrayOf(event.sourceRecordId ?: ""),
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toIntent()) } }
        return DetailBundle(event, place, record, expense, item, intents)
    }

    fun stats(includeSample: Boolean): WorldStats {
        val sampleClause = if (includeSample) "" else " AND is_sample = 0"
        val memoryCount = db.rawQuery(
            "SELECT COUNT(*) FROM events WHERE 1=1$sampleClause", null,
        ).use { it.moveToFirst(); it.getInt(0) }
        val placeCount = db.rawQuery(
            """
            SELECT COUNT(DISTINCT e.place_id) FROM events e
            JOIN places p ON p.id = e.place_id
            WHERE p.lat IS NOT NULL AND p.lon IS NOT NULL$sampleClause
            """.trimIndent(),
            null,
        ).use { it.moveToFirst(); it.getInt(0) }
        val openIntentCount = db.rawQuery(
            "SELECT COUNT(*) FROM intents WHERE status IN ('PENDING_CONFIRM','TODO','IN_PROGRESS')$sampleClause",
            null,
        ).use { it.moveToFirst(); it.getInt(0) }
        val monthExpense = db.rawQuery(
            """
            SELECT COALESCE(SUM(amount_fen), 0) FROM expenses
            WHERE kind = 'EXPENSE' AND currency = 'CNY' AND occurred_at IS NOT NULL
              AND occurred_at >= ?$sampleClause
            """.trimIndent(),
            arrayOf(TimeBounds.startOfMonth().toString()),
        ).use { it.moveToFirst(); it.getLong(0) }
        return WorldStats(memoryCount, placeCount, openIntentCount, monthExpense)
    }

    fun allRealSourceRecords(): List<SourceRecord> = db.rawQuery(
        "SELECT * FROM source_records ORDER BY created_at DESC", null,
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toSourceRecord()) } }

    fun allEvents(): List<Event> = db.rawQuery(
        "SELECT * FROM events ORDER BY created_at", null,
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toEvent()) } }

    fun allExpenses(): List<Expense> = db.rawQuery(
        "SELECT * FROM expenses ORDER BY occurred_at", null,
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toExpense()) } }

    fun allItems(): List<Item> = db.rawQuery("SELECT * FROM items", null).use { cursor ->
        buildList { while (cursor.moveToNext()) add(cursor.toItem()) }
    }

    fun allIntents(): List<Intent> = db.rawQuery("SELECT * FROM intents", null).use { cursor ->
        buildList { while (cursor.moveToNext()) add(cursor.toIntent()) }
    }

    fun allPlaces(): List<Place> = db.rawQuery("SELECT * FROM places", null).use { cursor ->
        buildList { while (cursor.moveToNext()) add(cursor.toPlace()) }
    }

    fun allRelations(): List<ContentValues> = db.rawQuery(
        "SELECT * FROM record_relations", null,
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(
                    ContentValues().apply {
                        put("id", cursor.str("id"))
                        put("from_type", cursor.str("from_type"))
                        put("from_id", cursor.str("from_id"))
                        put("to_type", cursor.str("to_type"))
                        put("to_id", cursor.str("to_id"))
                        put("relation", cursor.str("relation"))
                        put("is_sample", cursor.int("is_sample"))
                    },
                )
            }
        }
    }

    // ---------------------------------------------------------------------
    // 写入
    // ---------------------------------------------------------------------

    /** 用户确认后保存一条完整记录；整个写入在同一事务内完成。 */
    fun save(request: SaveRequest, now: Long = System.currentTimeMillis()): Pair<String, String> {
        val error = request.validate()
        require(error == null) { error ?: "" }

        val sourceId = UUID.randomUUID().toString()
        val eventId = UUID.randomUUID().toString()
        val placeId = if (request.placeName.isNotBlank() || request.latitude != null) {
            UUID.randomUUID().toString()
        } else {
            null
        }
        val normalizedLat = request.latitude?.takeIf { it in -90.0..90.0 }
        val normalizedLon = request.longitude?.takeIf { it in -180.0..180.0 }
        val hasReliableCoordinate = normalizedLat != null && normalizedLon != null && request.placeConfirmed

        db.beginTransaction()
        try {
            db.insertOrThrow(
                "source_records", null,
                ContentValues().apply {
                    put("id", sourceId)
                    put("type", if (request.imagePath != null) "MIXED" else "TEXT")
                    put("raw_text", request.rawText)
                    put("image_path", request.imagePath)
                    put("thumb_path", request.thumbPath)
                    put("model_text", request.modelText)
                    put("draft_json", request.modelDraftJson)
                    put("source", request.source)
                    put("created_at", now)
                    put("updated_at", now)
                    put("is_sample", if (request.isSample) 1 else 0)
                },
            )
            if (placeId != null) {
                db.insertOrThrow(
                    "places", null,
                    ContentValues().apply {
                        put("id", placeId)
                        put("name", request.placeName)
                        put("lat", if (hasReliableCoordinate) normalizedLat else null)
                        put("lon", if (hasReliableCoordinate) normalizedLon else null)
                        put(
                            "coordinate_source",
                            if (hasReliableCoordinate) request.coordinateSource else "text",
                        )
                        put(
                            "accuracy",
                            if (hasReliableCoordinate) request.accuracy else "text",
                        )
                        put("confirmed", if (request.placeConfirmed) 1 else 0)
                        put("is_sample", if (request.isSample) 1 else 0)
                    },
                )
            }
            db.insertOrThrow(
                "events", null,
                ContentValues().apply {
                    put("id", eventId)
                    put("title", request.title.trim())
                    put("summary", request.summary.trim())
                    put("event_type", request.eventType.key)
                    put("event_time", request.eventTime)
                    put("time_text", request.timeText.trim())
                    put("place_id", placeId)
                    put("source_record_id", sourceId)
                    put("created_at", now)
                    put("updated_at", now)
                    put("is_sample", if (request.isSample) 1 else 0)
                },
            )
            if (request.includeExpense) {
                val expenseId = UUID.randomUUID().toString()
                db.insertOrThrow(
                    "expenses", null,
                    ContentValues().apply {
                        put("id", expenseId)
                        put("amount_fen", request.amountFen ?: 0L)
                        put("currency", "CNY")
                        put("kind", request.expenseKind.key)
                        put("category", request.expenseCategory)
                        put("occurred_at", request.eventTime ?: now)
                        put("place_id", placeId)
                        put("event_id", eventId)
                        put("source_record_id", sourceId)
                        put("is_sample", if (request.isSample) 1 else 0)
                    },
                )
                insertRelation(sourceId, "expense", expenseId, "contains", request.isSample)
            }
            if (request.includeItem) {
                val itemId = UUID.randomUUID().toString()
                db.insertOrThrow(
                    "items", null,
                    ContentValues().apply {
                        put("id", itemId)
                        put("name", request.itemName.trim())
                        put("brand_model", request.itemBrandModel.trim())
                        put("purchase_at", request.eventTime)
                        put("price_fen", request.amountFen)
                        put("storage_location", request.itemStorage.trim())
                        put("warranty_text", request.itemWarranty.trim())
                        put("image_path", request.imagePath)
                        put("thumb_path", request.thumbPath)
                        put("source_record_id", sourceId)
                        put("is_sample", if (request.isSample) 1 else 0)
                    },
                )
                insertRelation(sourceId, "item", itemId, "contains", request.isSample)
            }
            if (request.includeIntent) {
                val intentId = UUID.randomUUID().toString()
                db.insertOrThrow(
                    "intents", null,
                    ContentValues().apply {
                        put("id", intentId)
                        put("title", request.intentTitle.trim())
                        put("type", request.intentType)
                        put("status", IntentStatus.TODO.key)
                        put("due_at", request.intentDueAt)
                        put("due_text", request.intentDueText.trim())
                        put("notes", request.intentNotes.trim())
                        put("source_record_id", sourceId)
                        put("is_sample", if (request.isSample) 1 else 0)
                    },
                )
                insertRelation(sourceId, "intent", intentId, "contains", request.isSample)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return eventId to sourceId
    }

    private fun insertRelation(
        fromId: String,
        toType: String,
        toId: String,
        relation: String,
        isSample: Boolean,
    ) {
        db.insertOrThrow(
            "record_relations", null,
            ContentValues().apply {
                put("id", UUID.randomUUID().toString())
                put("from_type", "source")
                put("from_id", fromId)
                put("to_type", toType)
                put("to_id", toId)
                put("relation", relation)
                put("is_sample", if (isSample) 1 else 0)
            },
        )
    }

    fun updateEvent(
        eventId: String,
        title: String,
        summary: String,
        eventType: EventType,
        eventTime: Long?,
        timeText: String,
        placeName: String,
        latitude: Double?,
        longitude: Double?,
        coordinateSource: String,
        accuracy: String,
        placeConfirmed: Boolean,
    ): String? {
        if (title.isBlank()) return "标题不能为空"
        if (latitude != null && latitude !in -90.0..90.0) return "纬度超出范围"
        if (longitude != null && longitude !in -180.0..180.0) return "经度超出范围"
        db.beginTransaction()
        try {
            val existingPlaceId = db.rawQuery(
                "SELECT place_id FROM events WHERE id = ?", arrayOf(eventId),
            ).use { if (it.moveToFirst()) it.strOrNull("place_id") else null }
            val hasCoordinate = latitude != null && longitude != null && placeConfirmed
            var placeId = existingPlaceId
            if (placeId != null) {
                db.update(
                    "places",
                    ContentValues().apply {
                        put("name", placeName)
                        put("lat", if (hasCoordinate) latitude else null)
                        put("lon", if (hasCoordinate) longitude else null)
                        put("coordinate_source", if (hasCoordinate) coordinateSource else "text")
                        put("accuracy", if (hasCoordinate) accuracy else "text")
                        put("confirmed", if (placeConfirmed) 1 else 0)
                    },
                    "id = ?", arrayOf(placeId),
                )
            } else if (placeName.isNotBlank() || latitude != null) {
                placeId = UUID.randomUUID().toString()
                db.insertOrThrow(
                    "places", null,
                    ContentValues().apply {
                        put("id", placeId)
                        put("name", placeName)
                        put("lat", if (hasCoordinate) latitude else null)
                        put("lon", if (hasCoordinate) longitude else null)
                        put("coordinate_source", if (hasCoordinate) coordinateSource else "text")
                        put("accuracy", if (hasCoordinate) accuracy else "text")
                        put("confirmed", if (placeConfirmed) 1 else 0)
                        put("is_sample", 0)
                    },
                )
            }
            db.update(
                "events",
                ContentValues().apply {
                    put("title", title.trim())
                    put("summary", summary.trim())
                    put("event_type", eventType.key)
                    put("event_time", eventTime)
                    put("time_text", timeText.trim())
                    put("place_id", placeId)
                    put("updated_at", System.currentTimeMillis())
                },
                "id = ?", arrayOf(eventId),
            )
            if (placeId != null && hasCoordinate) {
                db.update(
                    "expenses",
                    ContentValues().apply { put("place_id", placeId) },
                    "event_id = ?", arrayOf(eventId),
                )
            }
            db.setTransactionSuccessful()
            return null
        } catch (error: Exception) {
            return error.message ?: "更新失败"
        } finally {
            db.endTransaction()
        }
    }

    /** 删除事件；返回被删除的图片路径（仅当没有其他记录引用时）。 */
    fun deleteEvent(eventId: String): List<String> {
        val sourceId = db.rawQuery(
            "SELECT source_record_id FROM events WHERE id = ?", arrayOf(eventId),
        ).use { if (it.moveToFirst()) it.strOrNull("source_record_id") else null }
        val placeId = db.rawQuery(
            "SELECT place_id FROM events WHERE id = ?", arrayOf(eventId),
        ).use { if (it.moveToFirst()) it.strOrNull("place_id") else null }
        val images = mutableListOf<String>()

        db.beginTransaction()
        try {
            sourceId?.let { id ->
                db.rawQuery(
                    "SELECT image_path, thumb_path FROM source_records WHERE id = ?", arrayOf(id),
                ).use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.strOrNull("image_path")?.let { images += it }
                        cursor.strOrNull("thumb_path")?.let { images += it }
                    }
                }
                db.rawQuery(
                    "SELECT image_path, thumb_path FROM items WHERE source_record_id = ?", arrayOf(id),
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        cursor.strOrNull("image_path")?.let { images += it }
                        cursor.strOrNull("thumb_path")?.let { images += it }
                    }
                }
                db.delete("expenses", "source_record_id = ?", arrayOf(id))
                db.delete("items", "source_record_id = ?", arrayOf(id))
                db.delete("intents", "source_record_id = ?", arrayOf(id))
                db.delete("record_relations", "from_id = ? OR to_id IN (SELECT id FROM events WHERE source_record_id = ?)", arrayOf(id, id))
                db.delete("source_records", "id = ?", arrayOf(id))
            }
            db.delete("events", "id = ?", arrayOf(eventId))
            if (placeId != null && !placeReferenced(placeId)) {
                db.delete("places", "id = ?", arrayOf(placeId))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return images.filterNot { path -> imageReferenced(path) }
    }

    private fun placeReferenced(placeId: String): Boolean {
        val events = db.rawQuery(
            "SELECT COUNT(*) FROM events WHERE place_id = ?", arrayOf(placeId),
        ).use { it.moveToFirst(); it.getInt(0) }
        val expenses = db.rawQuery(
            "SELECT COUNT(*) FROM expenses WHERE place_id = ?", arrayOf(placeId),
        ).use { it.moveToFirst(); it.getInt(0) }
        return events + expenses > 0
    }

    fun imageReferenced(path: String): Boolean {
        val sourceImage = db.rawQuery(
            "SELECT COUNT(*) FROM source_records WHERE image_path = ? OR thumb_path = ?",
            arrayOf(path, path),
        ).use { it.moveToFirst(); it.getInt(0) }
        val itemImage = db.rawQuery(
            "SELECT COUNT(*) FROM items WHERE image_path = ? OR thumb_path = ?",
            arrayOf(path, path),
        ).use { it.moveToFirst(); it.getInt(0) }
        return sourceImage + itemImage > 0
    }

    fun addItem(item: Item): String {
        val id = item.id.ifBlank { UUID.randomUUID().toString() }
        db.insertOrThrow(
            "items", null,
            ContentValues().apply {
                put("id", id)
                put("name", item.name.trim())
                put("brand_model", item.brandModel.trim())
                put("purchase_at", item.purchaseAt)
                put("price_fen", item.priceFen)
                put("storage_location", item.storageLocation.trim())
                put("warranty_text", item.warrantyText.trim())
                put("image_path", item.imagePath)
                put("thumb_path", item.thumbPath)
                put("source_record_id", item.sourceRecordId)
                put("is_sample", if (item.isSample) 1 else 0)
            },
        )
        return id
    }

    fun updateItem(item: Item): String? {
        if (item.name.isBlank()) return "物品名称不能为空"
        db.update(
            "items",
            ContentValues().apply {
                put("name", item.name.trim())
                put("brand_model", item.brandModel.trim())
                put("purchase_at", item.purchaseAt)
                put("price_fen", item.priceFen)
                put("storage_location", item.storageLocation.trim())
                put("warranty_text", item.warrantyText.trim())
            },
            "id = ?", arrayOf(item.id),
        )
        return null
    }

    fun deleteItem(itemId: String) {
        db.delete("record_relations", "to_id = ?", arrayOf(itemId))
        db.delete("items", "id = ?", arrayOf(itemId))
    }

    fun addIntent(intent: Intent): String {
        val id = UUID.randomUUID().toString()
        db.insertOrThrow(
            "intents", null,
            ContentValues().apply {
                put("id", id)
                put("title", intent.title.trim())
                put("type", intent.type)
                put("status", intent.status.key)
                put("due_at", intent.dueAt)
                put("due_text", intent.dueText.trim())
                put("notes", intent.notes.trim())
                put("source_record_id", intent.sourceRecordId)
                put("reminder_at", intent.reminderAt)
                put("is_sample", if (intent.isSample) 1 else 0)
            },
        )
        return id
    }

    fun updateIntent(intent: Intent): String? {
        if (intent.title.isBlank()) return "待办标题不能为空"
        db.update(
            "intents",
            ContentValues().apply {
                put("title", intent.title.trim())
                put("type", intent.type)
                put("status", intent.status.key)
                put("due_at", intent.dueAt)
                put("due_text", intent.dueText.trim())
                put("notes", intent.notes.trim())
                put("reminder_at", intent.reminderAt)
            },
            "id = ?", arrayOf(intent.id),
        )
        return null
    }

    fun updateIntentStatus(intentId: String, status: IntentStatus) {
        db.update(
            "intents",
            ContentValues().apply { put("status", status.key) },
            "id = ?", arrayOf(intentId),
        )
    }

    fun deleteIntent(intentId: String) {
        db.delete("record_relations", "to_id = ?", arrayOf(intentId))
        db.delete("intents", "id = ?", arrayOf(intentId))
    }

    fun deleteExpense(expenseId: String) {
        db.delete("record_relations", "to_id = ?", arrayOf(expenseId))
        db.delete("expenses", "id = ?", arrayOf(expenseId))
    }

    fun updateExpense(expense: Expense): String? {
        if (expense.amountFen < 0) return "金额不能为负"
        db.update(
            "expenses",
            ContentValues().apply {
                put("amount_fen", expense.amountFen)
                put("category", expense.category)
                put("kind", expense.kind.key)
                put("occurred_at", expense.occurredAt)
            },
            "id = ?", arrayOf(expense.id),
        )
        return null
    }

    // ---------------------------------------------------------------------
    // 示例世界
    // ---------------------------------------------------------------------

    fun hasAnyData(): Boolean = db.rawQuery(
        "SELECT (SELECT COUNT(*) FROM events) + (SELECT COUNT(*) FROM intents) AS total", null,
    ).use { it.moveToFirst(); it.getInt(0) > 0 }

    fun hasSampleData(): Boolean = db.rawQuery(
        "SELECT COUNT(*) FROM events WHERE is_sample = 1", null,
    ).use { it.moveToFirst(); it.getInt(0) > 0 }

    fun seedSampleWorld(context: android.content.Context, now: Long = System.currentTimeMillis()) {
        if (hasSampleData()) return
        val images = SampleImages.ensure(context)
        val monthStart = TimeBounds.startOfMonth()
        val shanghai = images["shanghai"]
        val coffee = images["coffee"]
        val hangzhou = images["hangzhou"]
        val competition = images["competition"]
        val chengdu = images["chengdu"]

        save(
            SaveRequest(
                rawText = "在北京买了一台咖啡机，花了1299元，放在厨房，保修两年，下个月记得买清洁剂。",
                imagePath = coffee?.fullPath,
                thumbPath = coffee?.thumbPath,
                modelText = null,
                modelDraftJson = null,
                source = "sample",
                title = "购买咖啡机",
                summary = "在北京购买咖啡机一台，家用电器类支出 1299 元，放在厨房，保修两年（起算时间待确认）。",
                eventType = EventType.SHOPPING,
                eventTime = now - 6L * 24 * 60 * 60 * 1000,
                timeText = "示例日期",
                placeName = "北京",
                latitude = 39.9042,
                longitude = 116.4074,
                coordinateSource = "city_center",
                accuracy = "city",
                placeConfirmed = true,
                includeExpense = true,
                amountFen = 129900,
                expenseKind = ExpenseKind.EXPENSE,
                expenseCategory = "家居",
                includeItem = true,
                itemName = "咖啡机",
                itemBrandModel = "",
                itemStorage = "厨房",
                itemWarranty = "两年（起算时间待确认）",
                includeIntent = true,
                intentTitle = "购买咖啡机清洁剂",
                intentType = "生活任务",
                intentDueAt = null,
                intentDueText = "下个月（具体日期待确认）",
                intentNotes = "示例数据：来自购买咖啡机记录",
                isSample = true,
            ),
            now,
        )
        save(
            SaveRequest(
                rawText = "上海旅行：在外滩散步，记录一段城市夜景。",
                imagePath = shanghai?.fullPath,
                thumbPath = shanghai?.thumbPath,
                modelText = null,
                modelDraftJson = null,
                source = "sample",
                title = "上海旅行 · 外滩夜色",
                summary = "一段旅行记忆，城市级位置：上海。",
                eventType = EventType.TRAVEL,
                eventTime = now - 20L * 24 * 60 * 60 * 1000,
                timeText = "示例日期",
                placeName = "上海",
                latitude = 31.2304,
                longitude = 121.4737,
                coordinateSource = "city_center",
                accuracy = "city",
                placeConfirmed = true,
                includeExpense = false,
                amountFen = null,
                expenseKind = ExpenseKind.EXPENSE,
                expenseCategory = "旅行",
                includeItem = false,
                itemName = "",
                itemBrandModel = "",
                itemStorage = "",
                itemWarranty = "",
                includeIntent = false,
                intentTitle = "",
                intentType = "其他",
                intentDueAt = null,
                intentDueText = "",
                intentNotes = "",
                isSample = true,
            ),
            now,
        )
        save(
            SaveRequest(
                rawText = "收藏了杭州的一家餐厅，有机会去体验。",
                imagePath = hangzhou?.fullPath,
                thumbPath = hangzhou?.thumbPath,
                modelText = null,
                modelDraftJson = null,
                source = "sample",
                title = "收藏杭州餐厅",
                summary = "计划有机会去杭州体验这家餐厅。",
                eventType = EventType.LIFE,
                eventTime = now - 12L * 24 * 60 * 60 * 1000,
                timeText = "示例日期",
                placeName = "杭州",
                latitude = 30.2741,
                longitude = 120.1551,
                coordinateSource = "city_center",
                accuracy = "city",
                placeConfirmed = true,
                includeExpense = false,
                amountFen = null,
                expenseKind = ExpenseKind.EXPENSE,
                expenseCategory = "餐饮",
                includeItem = false,
                itemName = "",
                itemBrandModel = "",
                itemStorage = "",
                itemWarranty = "",
                includeIntent = true,
                intentTitle = "去杭州这家餐厅体验",
                intentType = "想去",
                intentDueAt = null,
                intentDueText = "未定日期",
                intentNotes = "示例数据：来源为收藏的餐厅",
                isSample = true,
            ),
            now,
        )
        save(
            SaveRequest(
                rawText = "收藏了一场活动，时间还需要确认。",
                imagePath = competition?.fullPath,
                thumbPath = competition?.thumbPath,
                modelText = null,
                modelDraftJson = null,
                source = "sample",
                title = "收藏一场比赛活动",
                summary = "活动截止时间未确认，需要后续核实。",
                eventType = EventType.COMPETITION,
                eventTime = now - 3L * 24 * 60 * 60 * 1000,
                timeText = "时间待确认",
                placeName = "广州",
                latitude = 23.1291,
                longitude = 113.2644,
                coordinateSource = "city_center",
                accuracy = "city",
                placeConfirmed = true,
                includeExpense = false,
                amountFen = null,
                expenseKind = ExpenseKind.EXPENSE,
                expenseCategory = "其他",
                includeItem = false,
                itemName = "",
                itemBrandModel = "",
                itemStorage = "",
                itemWarranty = "",
                includeIntent = true,
                intentTitle = "确认活动截止时间",
                intentType = "比赛",
                intentDueAt = null,
                intentDueText = "待确认",
                intentNotes = "示例数据：请以官方信息为准",
                isSample = true,
            ),
            now,
        )
        save(
            SaveRequest(
                rawText = "在成都吃了一顿火锅，花费 88 元。",
                imagePath = chengdu?.fullPath,
                thumbPath = chengdu?.thumbPath,
                modelText = null,
                modelDraftJson = null,
                source = "sample",
                title = "成都火锅",
                summary = "一笔餐饮消费，城市级位置：成都。",
                eventType = EventType.LIFE,
                eventTime = maxOf(now - 2L * 24 * 60 * 60 * 1000, monthStart),
                timeText = "示例日期",
                placeName = "成都",
                latitude = 30.5728,
                longitude = 104.0668,
                coordinateSource = "city_center",
                accuracy = "city",
                placeConfirmed = true,
                includeExpense = true,
                amountFen = 8800,
                expenseKind = ExpenseKind.EXPENSE,
                expenseCategory = "餐饮",
                includeItem = false,
                itemName = "",
                itemBrandModel = "",
                itemStorage = "",
                itemWarranty = "",
                includeIntent = false,
                intentTitle = "",
                intentType = "其他",
                intentDueAt = null,
                intentDueText = "",
                intentNotes = "",
                isSample = true,
            ),
            now,
        )
    }

    /**
     * 把示例记录的图片换成随包内置的真实照片（只影响示例数据，不动真实记录）。
     * 返回是否发生了更新；已经指向内置照片的记录会被跳过。
     */
    fun migrateSamplePhotos(context: android.content.Context): Boolean {
        val photos = SampleImages.ensure(context)
        if (photos.isEmpty()) return false
        val mapping = listOf(
            "购买咖啡机" to "coffee",
            "上海旅行" to "shanghai",
            "收藏杭州餐厅" to "hangzhou",
            "收藏一场比赛活动" to "competition",
            "成都火锅" to "chengdu",
        )
        val updates = mutableListOf<Triple<String, String, String>>()
        db.rawQuery(
            """
            SELECT s.id AS source_id, s.image_path, e.title
            FROM source_records s
            JOIN events e ON e.source_record_id = s.id
            WHERE s.is_sample = 1
            """.trimIndent(),
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val title = cursor.str("title")
                val key = mapping.firstOrNull { title.contains(it.first) }?.second ?: continue
                val paths = photos[key] ?: continue
                if (cursor.strOrNull("image_path") == paths.fullPath) continue
                updates += Triple(cursor.str("source_id"), paths.fullPath, paths.thumbPath)
            }
        }
        if (updates.isEmpty()) return false
        db.beginTransaction()
        try {
            updates.forEach { (sourceId, full, thumb) ->
                db.execSQL(
                    "UPDATE source_records SET image_path = ?, thumb_path = ? WHERE id = ?",
                    arrayOf(full, thumb, sourceId),
                )
                db.execSQL(
                    "UPDATE items SET image_path = ?, thumb_path = ? WHERE source_record_id = ? AND is_sample = 1",
                    arrayOf(full, thumb, sourceId),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return true
    }

    fun clearSampleData(): List<String> {
        val images = mutableListOf<String>()
        db.rawQuery(
            "SELECT image_path, thumb_path FROM source_records WHERE is_sample = 1",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                cursor.strOrNull("image_path")?.let { images += it }
                cursor.strOrNull("thumb_path")?.let { images += it }
            }
        }
        db.rawQuery(
            "SELECT image_path, thumb_path FROM items WHERE is_sample = 1", null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                cursor.strOrNull("image_path")?.let { images += it }
                cursor.strOrNull("thumb_path")?.let { images += it }
            }
        }
        db.beginTransaction()
        try {
            db.delete("expenses", "is_sample = 1", null)
            db.delete("items", "is_sample = 1", null)
            db.delete("intents", "is_sample = 1", null)
            db.delete("record_relations", "is_sample = 1", null)
            db.delete("events", "is_sample = 1", null)
            db.delete("source_records", "is_sample = 1", null)
            db.delete("places", "is_sample = 1", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return images.distinct().filterNot { imageReferenced(it) }
    }

    // ---------------------------------------------------------------------
    // 模型设置
    // ---------------------------------------------------------------------

    fun modelSettings(): ModelSettings = db.rawQuery(
        "SELECT * FROM model_settings WHERE id = 1", null,
    ).use { cursor ->
        if (cursor.moveToFirst()) {
            ModelSettings(
                mainPath = cursor.strOrNull("main_path"),
                mainSize = cursor.long("main_size"),
                mainSha256 = cursor.strOrNull("main_sha256"),
                mmprojPath = cursor.strOrNull("mmproj_path"),
                mmprojSize = cursor.long("mmproj_size"),
                mmprojSha256 = cursor.strOrNull("mmproj_sha256"),
                name = cursor.str("name"),
                version = cursor.str("version"),
                importedAt = cursor.longOrNull("imported_at"),
            )
        } else {
            ModelSettings(null, 0, null, null, 0, null, "MiniCPM-V 4.7 1B", "4.7", null)
        }
    }

    /** 所有带图片的记录：对话检索图片时在本地做模糊匹配。 */
    fun imageRecords(): List<ImageSearchHit> = db.rawQuery(
        """
        SELECT e.id AS event_id, e.title, e.summary, e.event_time,
               s.thumb_path, s.image_path, s.model_text, s.raw_text
        FROM events e
        JOIN source_records s ON s.id = e.source_record_id
        WHERE s.image_path IS NOT NULL AND TRIM(s.image_path) <> ''
        ORDER BY COALESCE(e.event_time, e.created_at) DESC
        """.trimIndent(),
        null,
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(
                    ImageSearchHit(
                        eventId = cursor.str("event_id"),
                        title = cursor.str("title"),
                        summary = cursor.str("summary"),
                        ocrText = cursor.str("model_text"),
                        rawText = cursor.str("raw_text"),
                        thumbPath = cursor.strOrNull("thumb_path"),
                        imagePath = cursor.strOrNull("image_path"),
                        eventTime = cursor.longOrNull("event_time"),
                    ),
                )
            }
        }
    }

    /** 端侧对话消息：按时间正序返回最近 limit 条。 */
    fun chatMessages(limit: Int = 50): List<ChatMessage> =
        db.rawQuery(
            "SELECT * FROM chat_messages ORDER BY created_at DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        ChatMessage(
                            id = cursor.str("id"),
                            role = cursor.str("role"),
                            text = cursor.str("text"),
                            imagePath = cursor.strOrNull("image_path"),
                            createdAt = cursor.long("created_at"),
                            draftJson = cursor.strOrNull("draft_json"),
                            savedEventId = cursor.strOrNull("saved_event_id"),
                        ),
                    )
                }
            }.reversed()
        }

    fun addChatMessage(message: ChatMessage) {
        db.insertOrThrow(
            "chat_messages", null,
            ContentValues().apply {
                put("id", message.id)
                put("role", message.role)
                put("text", message.text)
                put("image_path", message.imagePath)
                put("created_at", message.createdAt)
                put("draft_json", message.draftJson)
                put("saved_event_id", message.savedEventId)
            },
        )
    }

    /** 把某条对话消息的记录卡片替换为新的草稿（用户点“不保存”后清空）。 */
    fun updateChatDraft(messageId: String, draftJson: String?) {
        db.update(
            "chat_messages",
            ContentValues().apply { put("draft_json", draftJson) },
            "id = ?",
            arrayOf(messageId),
        )
    }

    /** 记录卡片确认保存后，记下对应的事件 ID，卡片上改为“已保存”。 */
    fun markChatDraftSaved(messageId: String, eventId: String) {
        db.update(
            "chat_messages",
            ContentValues().apply { put("saved_event_id", eventId) },
            "id = ?",
            arrayOf(messageId),
        )
    }

    fun clearChat() {
        db.delete("chat_messages", null, null)
    }

    fun saveModelSettings(settings: ModelSettings) {
        db.insertWithOnConflict(
            "model_settings",
            null,
            ContentValues().apply {
                put("id", 1)
                put("main_path", settings.mainPath)
                put("main_size", settings.mainSize)
                put("main_sha256", settings.mainSha256)
                put("mmproj_path", settings.mmprojPath)
                put("mmproj_size", settings.mmprojSize)
                put("mmproj_sha256", settings.mmprojSha256)
                put("name", settings.name)
                put("version", settings.version)
                put("imported_at", settings.importedAt)
                put("updated_at", System.currentTimeMillis())
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    // ---------------------------------------------------------------------
    // Cursor 映射
    // ---------------------------------------------------------------------

    private fun Cursor.toPlace(prefix: String = ""): Place = Place(
        id = str("${prefix}id"),
        name = str("${prefix}name"),
        latitude = doubleOrNull("${prefix}lat"),
        longitude = doubleOrNull("${prefix}lon"),
        coordinateSource = str("${prefix}coordinate_source"),
        accuracy = str("${prefix}accuracy"),
        confirmed = bool("${prefix}confirmed"),
        isSample = bool("${prefix}is_sample"),
    )

    private fun Cursor.toTimelineEntry(): TimelineEntry {
        val event = Event(
            id = str("id"),
            title = str("title"),
            summary = str("summary"),
            eventType = EventType.fromKey(str("event_type")),
            eventTime = longOrNull("event_time"),
            timeText = str("time_text"),
            placeId = strOrNull("place_id"),
            sourceRecordId = strOrNull("source_record_id"),
            createdAt = long("created_at"),
            updatedAt = long("updated_at"),
            isSample = bool("is_sample"),
        )
        val place = if (strOrNull("place_id") != null) {
            Place(
                id = str("place_id"),
                name = str("place_name"),
                latitude = doubleOrNull("place_lat"),
                longitude = doubleOrNull("place_lon"),
                coordinateSource = str("place_source"),
                accuracy = str("place_accuracy"),
                confirmed = bool("place_confirmed"),
                isSample = bool("place_sample"),
            )
        } else {
            null
        }
        return TimelineEntry(
            event = event,
            place = place,
            thumbPath = strOrNull("record_thumb")?.takeIf { File(it).exists() },
            imagePath = strOrNull("record_image")?.takeIf { File(it).exists() },
            hasExpense = int("expense_count") > 0,
            hasItem = int("item_count") > 0,
            hasIntent = int("intent_count") > 0,
            amountFen = int("expense_count").takeIf { it > 0 }?.let { long("expense_sum") },
        )
    }

    private fun Cursor.toSourceRecord(): SourceRecord = SourceRecord(
        id = str("id"),
        type = str("type"),
        rawText = str("raw_text"),
        imagePath = strOrNull("image_path"),
        thumbPath = strOrNull("thumb_path"),
        modelText = strOrNull("model_text"),
        draftJson = strOrNull("draft_json"),
        source = str("source"),
        createdAt = long("created_at"),
        updatedAt = long("updated_at"),
        isSample = bool("is_sample"),
    )

    private fun Cursor.toEvent(): Event = Event(
        id = str("id"),
        title = str("title"),
        summary = str("summary"),
        eventType = EventType.fromKey(str("event_type")),
        eventTime = longOrNull("event_time"),
        timeText = str("time_text"),
        placeId = strOrNull("place_id"),
        sourceRecordId = strOrNull("source_record_id"),
        createdAt = long("created_at"),
        updatedAt = long("updated_at"),
        isSample = bool("is_sample"),
    )

    private fun Cursor.toExpense(): Expense = Expense(
        id = str("id"),
        amountFen = long("amount_fen"),
        currency = str("currency"),
        kind = ExpenseKind.entries.firstOrNull { it.key == str("kind") } ?: ExpenseKind.EXPENSE,
        category = str("category"),
        occurredAt = longOrNull("occurred_at"),
        placeId = strOrNull("place_id"),
        eventId = strOrNull("event_id"),
        sourceRecordId = strOrNull("source_record_id"),
        isSample = bool("is_sample"),
    )

    private fun Cursor.toItem(): Item = Item(
        id = str("id"),
        name = str("name"),
        brandModel = str("brand_model"),
        purchaseAt = longOrNull("purchase_at"),
        priceFen = longOrNull("price_fen"),
        storageLocation = str("storage_location"),
        warrantyText = str("warranty_text"),
        imagePath = strOrNull("image_path"),
        thumbPath = strOrNull("thumb_path"),
        sourceRecordId = strOrNull("source_record_id"),
        isSample = bool("is_sample"),
    )

    private fun Cursor.toIntent(): Intent = Intent(
        id = str("id"),
        title = str("title"),
        type = str("type"),
        status = IntentStatus.fromKey(str("status")),
        dueAt = longOrNull("due_at"),
        dueText = str("due_text"),
        notes = str("notes"),
        sourceRecordId = strOrNull("source_record_id"),
        reminderAt = longOrNull("reminder_at"),
        isSample = bool("is_sample"),
    )
}

/** 时间边界工具：使用设备本地时区。 */
object TimeBounds {
    fun startOfMonth(now: Long = System.currentTimeMillis()): Long {
        val calendar = java.util.Calendar.getInstance()
        calendar.timeInMillis = now
        calendar.set(java.util.Calendar.DAY_OF_MONTH, 1)
        calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
        calendar.set(java.util.Calendar.MINUTE, 0)
        calendar.set(java.util.Calendar.SECOND, 0)
        calendar.set(java.util.Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    fun startOfYear(now: Long = System.currentTimeMillis()): Long {
        val calendar = java.util.Calendar.getInstance()
        calendar.timeInMillis = now
        calendar.set(java.util.Calendar.DAY_OF_YEAR, 1)
        calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
        calendar.set(java.util.Calendar.MINUTE, 0)
        calendar.set(java.util.Calendar.SECOND, 0)
        calendar.set(java.util.Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }
}
