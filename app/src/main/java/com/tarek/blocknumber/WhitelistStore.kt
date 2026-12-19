package com.tarek.blocknumber

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class WhitelistEntry(
    val id: Long,
    val pattern: String,
    val label: String,
    val createdAt: Long
)

/**
 * Thread-safe singleton local whitelist ("always allow") with wildcard support:
 *  '*' = any number of digits, '#' = exactly one digit.
 */
class WhitelistStore private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "whitelist.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE whitelist (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                pattern TEXT NOT NULL UNIQUE,
                label TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )"""
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun add(pattern: String, label: String): Boolean {
        val normalized = pattern.trim()
        if (normalized.isEmpty()) return false
        val values = ContentValues().apply {
            put("pattern", normalized)
            put("label", label.trim())
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insertWithOnConflict(
            "whitelist", null, values, SQLiteDatabase.CONFLICT_IGNORE
        ) != -1L
    }

    fun update(id: Long, pattern: String, label: String): Boolean {
        val normalized = pattern.trim()
        if (normalized.isEmpty()) return false
        return try {
            val values = ContentValues().apply {
                put("pattern", normalized)
                put("label", label.trim())
            }
            writableDatabase.update("whitelist", values, "id = ?", arrayOf(id.toString())) > 0
        } catch (_: Exception) {
            false
        }
    }

    fun remove(id: Long) {
        writableDatabase.delete("whitelist", "id = ?", arrayOf(id.toString()))
    }

    fun count(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM whitelist", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun getAll(): List<WhitelistEntry> {
        val list = mutableListOf<WhitelistEntry>()
        readableDatabase.query(
            "whitelist", arrayOf("id", "pattern", "label", "created_at"),
            null, null, null, null, "created_at DESC"
        ).use { c ->
            while (c.moveToNext()) {
                list.add(WhitelistEntry(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3)))
            }
        }
        return list
    }

    fun replaceAll(entries: List<Pair<String, String>>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("whitelist", null, null)
            val now = System.currentTimeMillis()
            entries.forEach { (pattern, label) ->
                val normalized = NumberUtils.normalizePattern(pattern)
                if (normalized.isNotEmpty()) {
                    db.insertWithOnConflict("whitelist", null, ContentValues().apply {
                        put("pattern", normalized)
                        put("label", label.trim())
                        put("created_at", now)
                    }, SQLiteDatabase.CONFLICT_IGNORE)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Returns the matching entry, or null if the number is not whitelisted. */
    fun findMatch(number: String): WhitelistEntry? =
        getAll().firstOrNull { NumberUtils.wildcardMatches(it.pattern, number) }

    companion object {
        @Volatile
        private var instance: WhitelistStore? = null

        fun getInstance(context: Context): WhitelistStore =
            instance ?: synchronized(this) {
                instance ?: WhitelistStore(context.applicationContext).also { instance = it }
            }
    }
}
