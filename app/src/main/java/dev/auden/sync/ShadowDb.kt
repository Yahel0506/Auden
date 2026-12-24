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
internal class ShadowDb(context: Context) : SQLiteOpenHelper(context.applicationContext, NAME, null, 1), ShadowStore {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE rec (k TEXT PRIMARY KEY NOT NULL, t INTEGER NOT NULL, d TEXT NOT NULL, l TEXT, " +
                "gone INTEGER NOT NULL, fresh INTEGER NOT NULL, v TEXT)",
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    override fun load(): List<Shadow> =
        readableDatabase.rawQuery("SELECT k, t, d, l, gone, fresh, v FROM rec", null).use { c ->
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
                        v = if (c.isNull(6)) null else runCatching { Json.parseToJsonElement(c.getString(6)) }.getOrNull(),
                    ),
                )
            }
            out
        }

    override fun save(rows: Collection<Shadow>) = write(rows, clear = false)

    override fun replaceAll(rows: Collection<Shadow>) = write(rows, clear = true)

    private fun write(rows: Collection<Shadow>, clear: Boolean) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (clear) db.delete("rec", null, null)
            val values = ContentValues()
            for (row in rows) {
                values.put("k", row.k)
                values.put("t", row.t)
                values.put("d", row.d)
                values.put("l", row.l)
                values.put("gone", if (row.gone) 1 else 0)
                values.put("fresh", if (row.fresh) 1 else 0)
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
