package dev.auden.sync

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.serialization.json.Json

/**
 * The shadow's own file, apart from the library's database: it is this phone's bookkeeping of the links, never part of
 * a backup, and losing it only means the next sync adds the two libraries up again.
 */
internal class ShadowDb(context: Context) : SQLiteOpenHelper(context.applicationContext, NAME, null, 2), ShadowStore {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE rec (k TEXT PRIMARY KEY NOT NULL, t INTEGER NOT NULL, d TEXT NOT NULL, l TEXT, " +
                "gone INTEGER NOT NULL, fresh INTEGER NOT NULL, confirmed TEXT NOT NULL DEFAULT '', v TEXT)",
        )
    }

    /**
     * Version 1 told the library in another way: it is discarded once and the next look counts as a first one. The
     * listening of other devices stays, with its versions and values ([keptListening]). The library is not touched.
     */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        val old = db.rawQuery("SELECT k, t, d, v FROM rec", null).use { c ->
            val out = ArrayList<Shadow>()
            while (c.moveToNext()) {
                val v = if (c.isNull(3)) null else runCatching { Json.parseToJsonElement(c.getString(3)) }.getOrNull()
                out.add(Shadow(c.getString(0), c.getLong(1), c.getString(2), v = v))
            }
            out
        }
        db.execSQL("DROP TABLE rec")
        onCreate(db)
        for (row in keptListening(old)) {
            db.execSQL(
                "INSERT INTO rec (k, t, d, gone, fresh, v) VALUES (?, ?, ?, 0, 0, ?)",
                arrayOf<Any?>(row.k, row.t, row.d, row.v?.toString()),
            )
        }
    }

    override fun load(): List<Shadow> =
        readableDatabase.rawQuery("SELECT k, t, d, l, gone, fresh, confirmed, v FROM rec", null).use { c ->
            val out = ArrayList<Shadow>(c.count)
            while (c.moveToNext()) {
                out.add(
                    Shadow(
                        k = c.getString(0),
                        t = c.getLong(1),
                        d = c.getString(2),
                        l = if (c.isNull(3)) null else c.getString(3),
                        gone = c.getInt(4) != 0,
                        fresh = c.getInt(5) != 0,
                        confirmed = c.getString(6).split('\n').filterTo(HashSet()) { it.isNotEmpty() },
                        v = if (c.isNull(7)) null else runCatching { Json.parseToJsonElement(c.getString(7)) }.getOrNull(),
                    ),
                )
            }
            out
        }

    override fun save(rows: Collection<Shadow>, removed: Collection<String>) = write(rows, removed, clear = false)

    override fun replaceAll(rows: Collection<Shadow>) = write(rows, emptyList(), clear = true)

    private fun write(rows: Collection<Shadow>, removed: Collection<String>, clear: Boolean) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (clear) db.delete("rec", null, null)
            for (k in removed) db.delete("rec", "k = ?", arrayOf(k))
            val values = ContentValues()
            for (row in rows) {
                values.put("k", row.k)
                values.put("t", row.t)
                values.put("d", row.d)
                values.put("l", row.l)
                values.put("gone", if (row.gone) 1 else 0)
                values.put("fresh", if (row.fresh) 1 else 0)
                values.put("confirmed", row.confirmed.joinToString("\n"))
                values.put("v", row.v?.toString())
                db.insertWithOnConflict("rec", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private companion object {
        const val NAME = "auden_sync.db"
    }
}
