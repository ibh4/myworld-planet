package com.myworld.planet.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * 统一本地数据库。金额一律以“分”为单位用 INTEGER 存储，避免浮点误差。
 * 升级策略：每次结构变更提升 DB_VERSION，并在 onUpgrade 中按版本顺序执行迁移；
 * 迁移使用事务包裹，失败时回滚，不静默丢数据。
 */
class MyWorldDb private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE source_records (
                id TEXT PRIMARY KEY NOT NULL,
                type TEXT NOT NULL,
                raw_text TEXT NOT NULL DEFAULT '',
                image_path TEXT,
                thumb_path TEXT,
                model_text TEXT,
                draft_json TEXT,
                source TEXT NOT NULL DEFAULT 'manual',
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                is_sample INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE places (
                id TEXT PRIMARY KEY NOT NULL,
                name TEXT NOT NULL,
                lat REAL,
                lon REAL,
                coordinate_source TEXT NOT NULL DEFAULT 'text',
                accuracy TEXT NOT NULL DEFAULT 'text',
                confirmed INTEGER NOT NULL DEFAULT 0,
                is_sample INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE events (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                summary TEXT NOT NULL DEFAULT '',
                event_type TEXT NOT NULL,
                event_time INTEGER,
                time_text TEXT NOT NULL DEFAULT '',
                place_id TEXT,
                source_record_id TEXT,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                is_sample INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE expenses (
                id TEXT PRIMARY KEY NOT NULL,
                amount_fen INTEGER NOT NULL,
                currency TEXT NOT NULL DEFAULT 'CNY',
                kind TEXT NOT NULL DEFAULT 'EXPENSE',
                category TEXT NOT NULL,
                occurred_at INTEGER,
                place_id TEXT,
                event_id TEXT,
                source_record_id TEXT,
                is_sample INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE items (
                id TEXT PRIMARY KEY NOT NULL,
                name TEXT NOT NULL,
                brand_model TEXT NOT NULL DEFAULT '',
                purchase_at INTEGER,
                price_fen INTEGER,
                storage_location TEXT NOT NULL DEFAULT '',
                warranty_text TEXT NOT NULL DEFAULT '',
                image_path TEXT,
                thumb_path TEXT,
                source_record_id TEXT,
                is_sample INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE intents (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                type TEXT NOT NULL DEFAULT '其他',
                status TEXT NOT NULL DEFAULT 'TODO',
                due_at INTEGER,
                due_text TEXT NOT NULL DEFAULT '',
                notes TEXT NOT NULL DEFAULT '',
                source_record_id TEXT,
                reminder_at INTEGER,
                is_sample INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE record_relations (
                id TEXT PRIMARY KEY NOT NULL,
                from_type TEXT NOT NULL,
                from_id TEXT NOT NULL,
                to_type TEXT NOT NULL,
                to_id TEXT NOT NULL,
                relation TEXT NOT NULL,
                is_sample INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE model_settings (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                main_path TEXT,
                main_size INTEGER NOT NULL DEFAULT 0,
                main_sha256 TEXT,
                mmproj_path TEXT,
                mmproj_size INTEGER NOT NULL DEFAULT 0,
                mmproj_sha256 TEXT,
                name TEXT NOT NULL DEFAULT 'MiniCPM-V 4.7 1B',
                version TEXT NOT NULL DEFAULT '4.7',
                imported_at INTEGER,
                updated_at INTEGER
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX idx_events_time ON events(event_time DESC)")
        db.execSQL("CREATE INDEX idx_events_type ON events(event_type)")
        db.execSQL("CREATE INDEX idx_intents_status ON intents(status)")
        db.execSQL("CREATE INDEX idx_expenses_time ON expenses(occurred_at DESC)")
        createRelationIndexes(db)
        db.execSQL("INSERT INTO model_settings (id) VALUES (1)")
        createPeopleSchema(db)
        createChatSchema(db)
    }

    /**
     * 关联列索引。时间线与详情页会按 source_record_id / event_id / place_id 逐行回查
     * expenses、items、intents，缺少索引时每一行都退化成全表扫描（O(N²)）。
     */
    private fun createRelationIndexes(db: SQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_events_source ON events(source_record_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_events_place ON events(place_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_items_source ON items(source_record_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_intents_source ON intents(source_record_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_expenses_event ON expenses(event_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_expenses_source ON expenses(source_record_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_relations_from ON record_relations(from_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_relations_to ON record_relations(to_id)")
    }

    private fun createChatSchema(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS chat_messages (
                id TEXT PRIMARY KEY NOT NULL,
                role TEXT NOT NULL,
                text TEXT NOT NULL DEFAULT '',
                image_path TEXT,
                created_at INTEGER NOT NULL,
                draft_json TEXT,
                saved_event_id TEXT
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_chat_created ON chat_messages(created_at)")
    }

    /** v3 -> v4：对话消息增加记录卡片与已保存事件字段。 */
    private fun upgradeChatDraftColumns(db: SQLiteDatabase) {
        createChatSchema(db)
        if (!hasColumn(db, "chat_messages", "draft_json")) {
            db.execSQL("ALTER TABLE chat_messages ADD COLUMN draft_json TEXT")
        }
        if (!hasColumn(db, "chat_messages", "saved_event_id")) {
            db.execSQL("ALTER TABLE chat_messages ADD COLUMN saved_event_id TEXT")
        }
    }

    /** 人脉模块：人物、互动、纪念日、礼金与记忆关联。使用 IF NOT EXISTS 便于 v1 -> v2 迁移复用。 */
    private fun createPeopleSchema(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS people (
                id TEXT PRIMARY KEY NOT NULL,
                name TEXT NOT NULL,
                avatar_path TEXT,
                relation TEXT NOT NULL DEFAULT '朋友',
                relation_detail TEXT,
                tags TEXT NOT NULL DEFAULT '',
                phone TEXT NOT NULL DEFAULT '',
                note TEXT NOT NULL DEFAULT '',
                birthday_year INTEGER,
                birthday_month INTEGER,
                birthday_day INTEGER,
                birthday_calendar TEXT NOT NULL DEFAULT 'SOLAR',
                meet_at INTEGER,
                cadence_days INTEGER NOT NULL DEFAULT 30,
                last_contact_at INTEGER,
                next_contact_at INTEGER,
                introducer_id TEXT,
                pinyin TEXT NOT NULL DEFAULT '',
                pinyin_initials TEXT NOT NULL DEFAULT '',
                ai_opt_out INTEGER NOT NULL DEFAULT 0,
                is_sample INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS interactions (
                id TEXT PRIMARY KEY NOT NULL,
                person_id TEXT NOT NULL,
                kind TEXT NOT NULL DEFAULT 'OTHER',
                occurred_at INTEGER NOT NULL,
                note TEXT NOT NULL DEFAULT '',
                event_id TEXT,
                is_sample INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS anniversaries (
                id TEXT PRIMARY KEY NOT NULL,
                person_id TEXT NOT NULL,
                title TEXT NOT NULL,
                year INTEGER,
                month INTEGER NOT NULL,
                day INTEGER NOT NULL,
                calendar TEXT NOT NULL DEFAULT 'SOLAR',
                recurring INTEGER NOT NULL DEFAULT 1,
                note TEXT NOT NULL DEFAULT '',
                is_sample INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS gifts (
                id TEXT PRIMARY KEY NOT NULL,
                person_id TEXT NOT NULL,
                direction TEXT NOT NULL DEFAULT 'GIVEN',
                amount_fen INTEGER NOT NULL DEFAULT 0,
                occasion TEXT NOT NULL DEFAULT '',
                occurred_at INTEGER NOT NULL,
                note TEXT NOT NULL DEFAULT '',
                is_sample INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS event_people (
                event_id TEXT NOT NULL,
                person_id TEXT NOT NULL,
                is_sample INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                PRIMARY KEY (event_id, person_id)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_people_relation ON people(relation)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_people_next_contact ON people(next_contact_at)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_interactions_person ON interactions(person_id, occurred_at DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_anniversaries_person ON anniversaries(person_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_gifts_person ON gifts(person_id, occurred_at DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_event_people_person ON event_people(person_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // 迁移按版本号递增追加，禁止使用 drop table 清空用户数据。
        var version = oldVersion
        if (version < 2) {
            createPeopleSchema(db)
            version = 2
        }
        if (version < 3) {
            if (!hasColumn(db, "people", "relation_detail")) {
                db.execSQL("ALTER TABLE people ADD COLUMN relation_detail TEXT")
            }
            createChatSchema(db)
            version = 3
        }
        if (version < 4) {
            upgradeChatDraftColumns(db)
            version = 4
        }
        if (version < 5) {
            // 只新增索引，不改表结构、不动数据。
            createRelationIndexes(db)
            version = 5
        }
    }

    private fun hasColumn(db: SQLiteDatabase, table: String, column: String): Boolean =
        db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
            var found = false
            while (cursor.moveToNext()) {
                if (cursor.getString(cursor.getColumnIndexOrThrow("name")) == column) {
                    found = true
                    break
                }
            }
            found
        }

    companion object {
        private const val DB_NAME = "myworld.db"
        private const val DB_VERSION = 5

        @Volatile
        private var instance: MyWorldDb? = null

        fun get(context: Context): MyWorldDb =
            instance ?: synchronized(this) {
                instance ?: MyWorldDb(context).also { instance = it }
            }
    }
}

internal fun android.database.Cursor.str(column: String): String =
    getColumnIndexOrThrow(column).let { if (isNull(it)) "" else getString(it) }

internal fun android.database.Cursor.strOrNull(column: String): String? =
    getColumnIndexOrThrow(column).let { if (isNull(it)) null else getString(it) }

internal fun android.database.Cursor.long(column: String): Long =
    getColumnIndexOrThrow(column).let { if (isNull(it)) 0L else getLong(it) }

internal fun android.database.Cursor.longOrNull(column: String): Long? =
    getColumnIndexOrThrow(column).let { if (isNull(it)) null else getLong(it) }

internal fun android.database.Cursor.int(column: String): Int =
    getColumnIndexOrThrow(column).let { if (isNull(it)) 0 else getInt(it) }

internal fun android.database.Cursor.doubleOrNull(column: String): Double? =
    getColumnIndexOrThrow(column).let { if (isNull(it)) null else getDouble(it) }

internal fun android.database.Cursor.bool(column: String): Boolean = int(column) != 0
