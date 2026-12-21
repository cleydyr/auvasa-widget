package io.github.cleydyr.auvasa.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Local copy of AUVASA's static GTFS feed. */
class GtfsDatabase(context: Context) : SQLiteOpenHelper(context, "gtfs.db", null, VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE stops (stop_id TEXT PRIMARY KEY, code TEXT, name TEXT NOT NULL, search TEXT NOT NULL)")
        db.execSQL(
            "CREATE TABLE routes (route_id TEXT PRIMARY KEY, short_name TEXT, long_name TEXT, " +
                "color TEXT, text_color TEXT, sort_order INTEGER)",
        )
        db.execSQL(
            "CREATE TABLE trips (trip_id TEXT PRIMARY KEY, route_id TEXT NOT NULL, service_id TEXT NOT NULL, " +
                "headsign TEXT, direction_id INTEGER NOT NULL DEFAULT 0)",
        )
        db.execSQL(
            "CREATE TABLE stop_times (trip_id TEXT NOT NULL, stop_id TEXT NOT NULL, " +
                "stop_sequence INTEGER NOT NULL, arrival INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE calendar (service_id TEXT NOT NULL, monday INTEGER, tuesday INTEGER, wednesday INTEGER, " +
                "thursday INTEGER, friday INTEGER, saturday INTEGER, sunday INTEGER, start_date TEXT, end_date TEXT)",
        )
        db.execSQL("CREATE TABLE calendar_dates (service_id TEXT NOT NULL, date TEXT NOT NULL, exception_type INTEGER)")
        db.execSQL("CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT)")
        createIndexes(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        listOf("stops", "routes", "trips", "stop_times", "calendar", "calendar_dates", "meta")
            .forEach { db.execSQL("DROP TABLE IF EXISTS $it") }
        db.execSQL("DROP INDEX IF EXISTS idx_stop_times_stop")
        db.execSQL("DROP INDEX IF EXISTS idx_stop_times_trip")
        db.execSQL("DROP INDEX IF EXISTS idx_trips_route")
        onCreate(db)
    }

    fun dropIndexes(db: SQLiteDatabase) {
        db.execSQL("DROP INDEX IF EXISTS idx_stop_times_stop")
        db.execSQL("DROP INDEX IF EXISTS idx_stop_times_trip")
        db.execSQL("DROP INDEX IF EXISTS idx_trips_route")
    }

    fun createIndexes(db: SQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_stop_times_stop ON stop_times(stop_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_stop_times_trip ON stop_times(trip_id, stop_sequence)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_trips_route ON trips(route_id)")
    }

    fun getMeta(key: String): String? =
        readableDatabase.rawQuery("SELECT value FROM meta WHERE key = ?", arrayOf(key)).use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    fun setMeta(db: SQLiteDatabase, key: String, value: String) {
        db.insertWithOnConflict(
            "meta",
            null,
            ContentValues().apply { put("key", key); put("value", value) },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    companion object {
        const val VERSION = 1
        const val META_IMPORTED_AT = "imported_at"
    }
}
