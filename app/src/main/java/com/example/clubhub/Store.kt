package com.example.clubhub

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.security.MessageDigest

/** SQLite storage. All calls from the listener and UI are made on Dispatchers.IO. */
class Store private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                fingerprint TEXT NOT NULL UNIQUE,
                club_name TEXT NOT NULL,
                group_title TEXT NOT NULL,
                sender TEXT NOT NULL,
                body TEXT NOT NULL,
                received_at INTEGER NOT NULL,
                source_package TEXT NOT NULL,
                category TEXT NOT NULL,
                important INTEGER NOT NULL DEFAULT 0,
                handled INTEGER NOT NULL DEFAULT 0,
                event_at INTEGER
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX index_messages_received_at ON messages(received_at DESC)")
        db.execSQL("CREATE INDEX index_messages_club_name ON messages(club_name)")
        db.execSQL("CREATE INDEX index_messages_important ON messages(important)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Versioned database name is used for the rewritten prototype, so this is not
        // expected to run in v1. Keep future schema migrations explicit rather than
        // silently dropping users' captured messages.
    }

    /** Returns only after every attempted message has been inserted or verified as a duplicate. */
    fun saveCaptured(messages: List<ParsedChatMessage>): Boolean {
        if (messages.isEmpty()) return false
        val db = writableDatabase
        db.beginTransaction()
        return try {
            messages.forEach { message ->
                val fingerprint = fingerprint(message)
                val values = ContentValues().apply {
                    put("fingerprint", fingerprint)
                    put("club_name", message.clubName)
                    put("group_title", message.groupTitle)
                    put("sender", message.sender)
                    put("body", message.body)
                    put("received_at", message.timestamp)
                    put("source_package", message.sourcePackage)
                    put("category", message.category)
                    put("important", if (message.important) 1 else 0)
                    put("event_at", message.eventAt)
                }
                val inserted = db.insertWithOnConflict(
                    "messages", null, values, SQLiteDatabase.CONFLICT_IGNORE
                )
                if (inserted == -1L) {
                    db.rawQuery(
                        "SELECT 1 FROM messages WHERE fingerprint = ? LIMIT 1",
                        arrayOf(fingerprint)
                    ).use { cursor ->
                        check(cursor.moveToFirst()) {
                            "Message insert failed and duplicate could not be verified"
                        }
                    }
                }
            }
            db.setTransactionSuccessful()
            true
        } finally {
            db.endTransaction()
        }
    }

    fun inbox(includeHandled: Boolean = false): List<CapturedMessage> {
        val result = mutableListOf<CapturedMessage>()
        val where = if (includeHandled) "" else "WHERE handled = 0"
        readableDatabase.rawQuery(
            """SELECT id, club_name, group_title, sender, body, received_at,
                category, important, handled, event_at
                FROM messages $where ORDER BY received_at DESC LIMIT 1000""".trimIndent(),
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += CapturedMessage(
                    id = cursor.getLong(0),
                    clubName = cursor.getString(1),
                    groupTitle = cursor.getString(2),
                    sender = cursor.getString(3),
                    body = cursor.getString(4),
                    receivedAt = cursor.getLong(5),
                    category = cursor.getString(6),
                    important = cursor.getInt(7) == 1,
                    handled = cursor.getInt(8) == 1,
                    eventAt = if (cursor.isNull(9)) null else cursor.getLong(9)
                )
            }
        }
        return result
    }

    fun markHandled(id: Long, handled: Boolean) {
        writableDatabase.execSQL(
            "UPDATE messages SET handled = ? WHERE id = ?",
            arrayOf(if (handled) 1 else 0, id)
        )
    }

    fun deleteAll() {
        writableDatabase.delete("messages", null, null)
    }

    private fun fingerprint(message: ParsedChatMessage): String {
        val source = listOf(
            message.sourcePackage,
            Prefs.normalizeGroupTitle(message.groupTitle),
            message.sender.trim(),
            message.timestamp.toString(),
            message.body.trim()
        ).joinToString("\u001f")
        val bytes = MessageDigest.getInstance("SHA-256").digest(source.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val DATABASE_NAME = "clubhub_local_v2.db"
        private const val DATABASE_VERSION = 1

        @Volatile
        private var instance: Store? = null

        fun get(context: Context): Store = instance ?: synchronized(this) {
            instance ?: Store(context).also { instance = it }
        }
    }
}
