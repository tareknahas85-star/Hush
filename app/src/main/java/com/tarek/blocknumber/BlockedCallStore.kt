package com.tarek.blocknumber

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.Calendar

data class BlockedCall(
    val id: Long,
    val number: String,
    val timestamp: Long,
    val reason: String,
    val detail: String = "",
    val action: String = BlockAction.REJECT.key
)

data class BlockStats(
    val today: Int,
    val thisWeek: Int,
    val total: Int,
    val byReason: Map<String, Int>
)

class BlockedCallStore private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "blocked_calls.db", null, 3) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE blocked_calls (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                number TEXT NOT NULL,
                ts INTEGER NOT NULL,
                reason TEXT NOT NULL DEFAULT 'contacts',
                detail TEXT NOT NULL DEFAULT '',
                action TEXT NOT NULL DEFAULT 'reject'
            )"""
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL(
                "ALTER TABLE blocked_calls ADD COLUMN reason TEXT NOT NULL DEFAULT 'contacts'"
            )
        }
        if (oldVersion < 3) {
            db.execSQL(
                "ALTER TABLE blocked_calls ADD COLUMN detail TEXT NOT NULL DEFAULT ''"
            )
            db.execSQL(
                "ALTER TABLE blocked_calls ADD COLUMN action TEXT NOT NULL DEFAULT 'reject'"
            )
        }
    }

    fun insert(
        number: String,
        timestamp: Long,
        reason: String,
        detail: String = "",
        action: String = BlockAction.REJECT.key
    ) {
        writableDatabase.insert("blocked_calls", null, ContentValues().apply {
            put("number", number)
            put("ts", timestamp)
            put("reason", reason)
            put("detail", detail)
            put("action", action)
        })
    }

    fun delete(id: Long) {
        writableDatabase.delete("blocked_calls", "id = ?", arrayOf(id.toString()))
    }

    fun getAll(): List<BlockedCall> {
        val list = mutableListOf<BlockedCall>()
        readableDatabase.query(
            "blocked_calls", arrayOf("id", "number", "ts", "reason", "detail", "action"),
            null, null, null, null, "ts DESC", "500"
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    BlockedCall(
                        id = c.getLong(0),
                        number = c.getString(1),
                        timestamp = c.getLong(2),
                        reason = c.getString(3),
                        detail = c.getString(4),
                        action = c.getString(5)
                    )
                )
            }
        }
        return list
    }

    fun getStats(nowMillis: Long = System.currentTimeMillis()): BlockStats {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfDay = cal.timeInMillis
        val startOfWeek = nowMillis - 7L * 24 * 60 * 60 * 1000

        var today = 0
        var week = 0
        var total = 0
        val byReason = mutableMapOf<String, Int>()

        readableDatabase.query(
            "blocked_calls", arrayOf("ts", "reason"),
            null, null, null, null, null
        ).use { c ->
            while (c.moveToNext()) {
                val ts = c.getLong(0)
                val reason = c.getString(1)
                total++
                if (ts >= startOfWeek) week++
                if (ts >= startOfDay) today++
                byReason[reason] = (byReason[reason] ?: 0) + 1
            }
        }
        return BlockStats(today = today, thisWeek = week, total = total, byReason = byReason)
    }

    fun clear() {
        writableDatabase.delete("blocked_calls", null, null)
    }

    companion object {
        const val REASON_NOT_IN_CONTACTS = "contacts"
        const val REASON_BLACKLIST = "blacklist"
        const val REASON_HIDDEN = "hidden"
        const val REASON_SPAM = "spam"

        @Volatile
        private var instance: BlockedCallStore? = null

        fun getInstance(context: Context): BlockedCallStore =
            instance ?: synchronized(this) {
                instance ?: BlockedCallStore(context.applicationContext).also { instance = it }
            }
    }
}
