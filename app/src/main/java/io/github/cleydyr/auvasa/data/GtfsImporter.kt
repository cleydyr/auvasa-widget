package io.github.cleydyr.auvasa.data

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteStatement
import io.github.cleydyr.auvasa.core.CsvReader
import io.github.cleydyr.auvasa.core.CsvRow
import io.github.cleydyr.auvasa.core.GtfsTime
import java.io.File
import java.io.InputStream
import java.text.Normalizer
import java.util.zip.ZipFile

/** Loads a GTFS zip into [GtfsDatabase], replacing what was there, in a single transaction. */
class GtfsImporter(private val database: GtfsDatabase) {

    fun import(zip: File, onProgress: (String) -> Unit = {}) {
        ZipFile(zip).use { file ->
            fun open(name: String): InputStream? =
                file.entries().asSequence().firstOrNull { it.name.substringAfterLast('/') == name }
                    ?.let { file.getInputStream(it) }

            val db = database.writableDatabase
            db.beginTransaction()
            try {
                database.dropIndexes(db)
                listOf("stops", "routes", "trips", "stop_times", "calendar", "calendar_dates")
                    .forEach { db.delete(it, null, null) }

                onProgress("stops.txt")
                open("stops.txt")?.use { importStops(db, it) } ?: error("stops.txt missing")
                onProgress("routes.txt")
                open("routes.txt")?.use { importRoutes(db, it) } ?: error("routes.txt missing")
                onProgress("trips.txt")
                open("trips.txt")?.use { importTrips(db, it) } ?: error("trips.txt missing")
                onProgress("calendar.txt")
                open("calendar.txt")?.use { importCalendar(db, it) }
                open("calendar_dates.txt")?.use { importCalendarDates(db, it) }
                onProgress("stop_times.txt")
                open("stop_times.txt")?.use { importStopTimes(db, it) } ?: error("stop_times.txt missing")

                onProgress("index")
                database.createIndexes(db)
                database.setMeta(db, GtfsDatabase.META_IMPORTED_AT, System.currentTimeMillis().toString())
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    private fun insert(db: SQLiteDatabase, sql: String, input: InputStream, bind: (SQLiteStatement, CsvRow) -> Boolean) {
        val stmt = db.compileStatement(sql)
        CsvReader(input.reader(Charsets.UTF_8)).forEachRow { row ->
            stmt.clearBindings()
            if (bind(stmt, row)) stmt.executeInsert()
        }
        stmt.close()
    }

    private fun SQLiteStatement.bindOrNull(index: Int, value: String?) {
        if (value == null) bindNull(index) else bindString(index, value)
    }

    private fun importStops(db: SQLiteDatabase, input: InputStream) =
        insert(db, "INSERT OR REPLACE INTO stops VALUES (?, ?, ?, ?)", input) { s, row ->
            val id = row["stop_id"] ?: return@insert false
            // Skip stations/entrances: only boarding points have departures.
            if ((row["location_type"] ?: "0") !in setOf("0", "")) return@insert false
            val name = row["stop_name"] ?: id
            val code = row["stop_code"]
            s.bindString(1, id)
            s.bindOrNull(2, code)
            s.bindString(3, name)
            s.bindString(4, normalize("$name ${code ?: ""} $id"))
            true
        }

    private fun importRoutes(db: SQLiteDatabase, input: InputStream) =
        insert(db, "INSERT OR REPLACE INTO routes VALUES (?, ?, ?, ?, ?, ?)", input) { s, row ->
            val id = row["route_id"] ?: return@insert false
            s.bindString(1, id)
            s.bindOrNull(2, row["route_short_name"] ?: id)
            s.bindOrNull(3, row["route_long_name"])
            s.bindOrNull(4, row["route_color"])
            s.bindOrNull(5, row["route_text_color"])
            row["route_sort_order"]?.toLongOrNull()?.let { s.bindLong(6, it) } ?: s.bindNull(6)
            true
        }

    private fun importTrips(db: SQLiteDatabase, input: InputStream) =
        insert(db, "INSERT OR REPLACE INTO trips VALUES (?, ?, ?, ?, ?)", input) { s, row ->
            s.bindString(1, row["trip_id"] ?: return@insert false)
            s.bindString(2, row["route_id"] ?: return@insert false)
            s.bindString(3, row["service_id"] ?: return@insert false)
            s.bindOrNull(4, row["trip_headsign"])
            s.bindLong(5, row["direction_id"]?.toLongOrNull() ?: 0)
            true
        }

    private fun importCalendar(db: SQLiteDatabase, input: InputStream) =
        insert(db, "INSERT INTO calendar VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", input) { s, row ->
            s.bindString(1, row["service_id"] ?: return@insert false)
            listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
                .forEachIndexed { i, day -> s.bindLong(i + 2, row[day]?.toLongOrNull() ?: 0) }
            s.bindOrNull(9, row["start_date"])
            s.bindOrNull(10, row["end_date"])
            true
        }

    private fun importCalendarDates(db: SQLiteDatabase, input: InputStream) =
        insert(db, "INSERT INTO calendar_dates VALUES (?, ?, ?)", input) { s, row ->
            s.bindString(1, row["service_id"] ?: return@insert false)
            s.bindString(2, row["date"] ?: return@insert false)
            s.bindLong(3, row["exception_type"]?.toLongOrNull() ?: return@insert false)
            true
        }

    private class StopTimeRow(val stopId: String, val sequence: Int, var arrival: Int?)

    /**
     * stop_times.txt can leave non-timepoint stops without times. Rows are grouped per trip and
     * missing times are linearly interpolated between the surrounding timed stops.
     */
    private fun importStopTimes(db: SQLiteDatabase, input: InputStream) {
        val stmt = db.compileStatement("INSERT INTO stop_times VALUES (?, ?, ?, ?)")
        var currentTrip: String? = null
        val buffer = ArrayList<StopTimeRow>()

        fun flush() {
            val trip = currentTrip ?: return
            buffer.sortBy { it.sequence }
            interpolate(buffer)
            for (r in buffer) {
                val arrival = r.arrival ?: continue
                stmt.clearBindings()
                stmt.bindString(1, trip)
                stmt.bindString(2, r.stopId)
                stmt.bindLong(3, r.sequence.toLong())
                stmt.bindLong(4, arrival.toLong())
                stmt.executeInsert()
            }
            buffer.clear()
        }

        CsvReader(input.reader(Charsets.UTF_8)).forEachRow { row ->
            val trip = row["trip_id"] ?: return@forEachRow
            val stopId = row["stop_id"] ?: return@forEachRow
            val seq = row["stop_sequence"]?.toIntOrNull() ?: return@forEachRow
            if (trip != currentTrip) {
                flush()
                currentTrip = trip
            }
            val time = GtfsTime.parseSeconds(row["arrival_time"]) ?: GtfsTime.parseSeconds(row["departure_time"])
            buffer += StopTimeRow(stopId, seq, time)
        }
        flush()
        stmt.close()
    }

    private fun interpolate(rows: List<StopTimeRow>) {
        var lastTimed = -1
        for (i in rows.indices) {
            val t = rows[i].arrival ?: continue
            if (lastTimed >= 0 && i - lastTimed > 1) {
                val start = rows[lastTimed].arrival!!
                val steps = i - lastTimed
                for (k in 1 until steps) rows[lastTimed + k].arrival = start + (t - start) * k / steps
            }
            lastTimed = i
        }
    }

    companion object {
        fun normalize(text: String): String =
            Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
    }
}
