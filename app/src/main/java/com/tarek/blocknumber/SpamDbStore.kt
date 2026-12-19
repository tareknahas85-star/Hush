package com.tarek.blocknumber

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class SpamEntry(
    val number: String,
    val name: String,
    val category: String,
    val negative: Int,
    val positive: Int,
    val neutral: Int
) {
    /** Negative rating = clearly more negative than positive reviews. */
    val isNegative: Boolean get() = negative > 0 && negative >= positive * 2
}

/**
 * Thread-safe singleton offline spam-number database with indexed 9-digit suffix
 * fallback so local numbers (09...) match international entries (+9639...).
 */
class SpamDbStore private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "spam_db.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE spam_numbers (
                number TEXT PRIMARY KEY,
                name TEXT NOT NULL DEFAULT '',
                category TEXT NOT NULL DEFAULT '',
                negative INTEGER NOT NULL DEFAULT 0,
                positive INTEGER NOT NULL DEFAULT 0,
                neutral INTEGER NOT NULL DEFAULT 0,
                suffix TEXT NOT NULL DEFAULT ''
            )"""
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_spam_suffix ON spam_numbers(suffix)")
        db.execSQL("CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE spam_numbers ADD COLUMN suffix TEXT NOT NULL DEFAULT ''")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_spam_suffix ON spam_numbers(suffix)")
            db.beginTransaction()
            try {
                db.query("spam_numbers", arrayOf("number"), null, null, null, null, null).use { c ->
                    while (c.moveToNext()) {
                        val num = c.getString(0)
                        val suffix = NumberUtils.suffixKey(num)
                        if (suffix.isNotEmpty()) {
                            db.update(
                                "spam_numbers",
                                ContentValues().apply { put("suffix", suffix) },
                                "number = ?",
                                arrayOf(num)
                            )
                        }
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    fun lookup(number: String): SpamEntry? {
        val candidates = NumberUtils.lookupCandidates(number)
        if (candidates.isEmpty()) return null
        val placeholders = candidates.joinToString(",") { "?" }
        readableDatabase.query(
            "spam_numbers",
            arrayOf("number", "name", "category", "negative", "positive", "neutral"),
            "number IN ($placeholders)", candidates.toTypedArray(),
            null, null, null, "1"
        ).use { c ->
            if (c.moveToFirst()) {
                return SpamEntry(
                    c.getString(0), c.getString(1), c.getString(2),
                    c.getInt(3), c.getInt(4), c.getInt(5)
                )
            }
        }

        val suffix = NumberUtils.suffixKey(number)
        if (suffix.isNotEmpty()) {
            readableDatabase.query(
                "spam_numbers",
                arrayOf("number", "name", "category", "negative", "positive", "neutral"),
                "suffix = ?", arrayOf(suffix),
                null, null, null, "1"
            ).use { c ->
                if (c.moveToFirst()) {
                    return SpamEntry(
                        c.getString(0), c.getString(1), c.getString(2),
                        c.getInt(3), c.getInt(4), c.getInt(5)
                    )
                }
            }
        }
        return null
    }

    fun count(): Long {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM spam_numbers", null).use { c ->
            return if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    /** Replaces the whole DB content in one transaction. */
    fun replaceAll(entries: List<SpamEntry>, version: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("spam_numbers", null, null)
            for (e in entries) {
                val normalized = NumberUtils.normalize(e.number)
                if (normalized.isEmpty()) continue
                db.insertWithOnConflict("spam_numbers", null, ContentValues().apply {
                    put("number", normalized)
                    put("name", e.name)
                    put("category", e.category)
                    put("negative", e.negative)
                    put("positive", e.positive)
                    put("neutral", e.neutral)
                    put("suffix", NumberUtils.suffixKey(normalized))
                }, SQLiteDatabase.CONFLICT_REPLACE)
            }
            setMeta("db_version", version)
            setMeta("updated_at", System.currentTimeMillis().toString())
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getMeta(key: String): String? {
        readableDatabase.query(
            "meta", arrayOf("value"), "key = ?", arrayOf(key), null, null, null
        ).use { c -> return if (c.moveToFirst()) c.getString(0) else null }
    }

    private fun setMeta(key: String, value: String) {
        writableDatabase.insertWithOnConflict("meta", null, ContentValues().apply {
            put("key", key)
            put("value", value)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    companion object {
        @Volatile
        private var instance: SpamDbStore? = null

        fun getInstance(context: Context): SpamDbStore =
            instance ?: synchronized(this) {
                instance ?: SpamDbStore(context.applicationContext).also { instance = it }
            }
    }
}
