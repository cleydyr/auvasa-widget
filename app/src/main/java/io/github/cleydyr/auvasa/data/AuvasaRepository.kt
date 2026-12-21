package io.github.cleydyr.auvasa.data

import android.content.Context
import android.database.Cursor
import io.github.cleydyr.auvasa.core.Arrival
import io.github.cleydyr.auvasa.core.ArrivalCalculator
import io.github.cleydyr.auvasa.core.CalendarDateEntry
import io.github.cleydyr.auvasa.core.CalendarEntry
import io.github.cleydyr.auvasa.core.GtfsTime
import io.github.cleydyr.auvasa.core.RealtimeFeed
import io.github.cleydyr.auvasa.core.ScheduledStop
import io.github.cleydyr.auvasa.core.ServiceCalendar
import io.github.cleydyr.auvasa.core.TripRealtime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

data class ArrivalsResult(
    val arrivals: List<Arrival>,
    val routes: Map<String, Route>,
    /** False when the realtime feed could not be read: every time shown is from the timetable. */
    val realtimeOk: Boolean,
)

class AuvasaRepository(private val context: Context, private val database: GtfsDatabase) {

    private val importMutex = Mutex()
    private val realtimeMutex = Mutex()
    @Volatile private var serviceCalendar: ServiceCalendar? = null
    @Volatile private var routeCache: Map<String, Route>? = null
    private var realtimeCache: Pair<Long, Map<String, TripRealtime>>? = null

    // ---------------------------------------------------------------- static data

    fun importedAt(): Long? = database.getMeta(GtfsDatabase.META_IMPORTED_AT)?.toLongOrNull()

    fun hasStaticData(): Boolean = importedAt() != null

    /** Downloads AUVASA's GTFS feed and replaces the local copy. */
    suspend fun updateStaticData(onProgress: (String) -> Unit = {}) = withContext(Dispatchers.IO) {
        importMutex.withLock {
            val zip = File(context.cacheDir, "gtfs.zip")
            try {
                onProgress("download")
                download(Endpoints.GTFS_STATIC, zip, timeoutMs = 120_000)
                GtfsImporter(database).import(zip, onProgress)
                serviceCalendar = null
                routeCache = null
            } finally {
                zip.delete()
            }
        }
    }

    private fun calendar(): ServiceCalendar = serviceCalendar ?: run {
        val db = database.readableDatabase
        val entries = db.rawQuery("SELECT * FROM calendar", null).use { c ->
            c.map {
                CalendarEntry(
                    serviceId = c.str("service_id")!!,
                    days = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
                        .map { day -> c.getInt(c.getColumnIndexOrThrow(day)) == 1 },
                    startDate = GtfsTime.parseDate(c.str("start_date")) ?: LocalDate.MIN,
                    endDate = GtfsTime.parseDate(c.str("end_date")) ?: LocalDate.MAX,
                )
            }
        }
        val dates = db.rawQuery("SELECT * FROM calendar_dates", null).use { c ->
            c.map {
                GtfsTime.parseDate(c.str("date"))?.let { d ->
                    CalendarDateEntry(c.str("service_id")!!, d, c.getInt(c.getColumnIndexOrThrow("exception_type")))
                }
            }.filterNotNull()
        }
        ServiceCalendar(entries, dates).also { serviceCalendar = it }
    }

    fun routes(): Map<String, Route> = routeCache ?: run {
        database.readableDatabase.rawQuery("SELECT * FROM routes", null).use { c ->
            c.map {
                Route(
                    id = c.str("route_id")!!,
                    shortName = c.str("short_name") ?: c.str("route_id")!!,
                    longName = c.str("long_name"),
                    color = parseColor(c.str("color")),
                    textColor = parseColor(c.str("text_color")),
                )
            }
        }.associateBy { it.id }.also { routeCache = it }
    }

    fun sortedRoutes(): List<Route> = routes().values.sortedWith(routeOrder)

    fun searchStops(query: String, limit: Int = 60): List<Stop> {
        val q = GtfsImporter.normalize(query.trim())
        val sql = "SELECT stop_id, code, name FROM stops WHERE search LIKE ? " +
            "ORDER BY (code = ?) DESC, (stop_id = ?) DESC, name LIMIT $limit"
        return database.readableDatabase.rawQuery(sql, arrayOf("%$q%", query.trim(), query.trim())).use { c ->
            c.map { Stop(c.getString(0), c.getString(1), c.getString(2)) }
        }
    }

    fun stop(stopId: String): Stop? =
        database.readableDatabase.rawQuery("SELECT stop_id, code, name FROM stops WHERE stop_id = ?", arrayOf(stopId))
            .use { c -> if (c.moveToFirst()) Stop(c.getString(0), c.getString(1), c.getString(2)) else null }

    fun routesAtStop(stopId: String): List<Route> {
        val ids = database.readableDatabase.rawQuery(
            "SELECT DISTINCT t.route_id FROM stop_times st JOIN trips t ON t.trip_id = st.trip_id WHERE st.stop_id = ?",
            arrayOf(stopId),
        ).use { c -> c.map { c.getString(0) } }
        val all = routes()
        return ids.mapNotNull { all[it] }.sortedWith(routeOrder)
    }

    /** For each direction of [routeId], the stops of its longest trip, in order. */
    fun directions(routeId: String): List<RouteDirection> {
        val db = database.readableDatabase
        val longest = db.rawQuery(
            """
            SELECT t.direction_id, t.trip_id, t.headsign, COUNT(*) AS n
            FROM trips t JOIN stop_times st ON st.trip_id = t.trip_id
            WHERE t.route_id = ?
            GROUP BY t.trip_id
            ORDER BY t.direction_id, n DESC
            """.trimIndent(),
            arrayOf(routeId),
        ).use { c ->
            c.map { Triple(c.getInt(0), c.getString(1), c.getString(2)) }
        }.distinctBy { it.first }

        return longest.map { (direction, tripId, headsign) ->
            val stops = db.rawQuery(
                "SELECT s.stop_id, s.code, s.name FROM stop_times st JOIN stops s ON s.stop_id = st.stop_id " +
                    "WHERE st.trip_id = ? ORDER BY st.stop_sequence",
                arrayOf(tripId),
            ).use { c -> c.map { Stop(c.getString(0), c.getString(1), c.getString(2)) } }
            RouteDirection(direction, headsign ?: stops.lastOrNull()?.name ?: "", stops)
        }
    }

    /** Scheduled passages of [routeId] at [stopId] on the service day [date], terminus arrivals excluded. */
    fun timetable(routeId: String, stopId: String, date: LocalDate): List<TimetableEntry> {
        val services = calendar().activeServices(date)
        if (services.isEmpty()) return emptyList()
        return database.readableDatabase.rawQuery(
            """
            SELECT st.arrival, t.headsign, t.service_id FROM stop_times st JOIN trips t ON t.trip_id = st.trip_id
            WHERE st.stop_id = ? AND t.route_id = ? AND $NOT_TERMINUS
            ORDER BY st.arrival
            """.trimIndent(),
            arrayOf(stopId, routeId),
        ).use { c ->
            c.map { if (c.getString(2) in services) TimetableEntry(c.getInt(0), c.getString(1)) else null }
        }.filterNotNull()
    }

    // ---------------------------------------------------------------- arrivals

    /**
     * Next buses at [stopId] (optionally only [routeId]) within [horizonSeconds], combining the
     * timetable with AUVASA's GTFS-Realtime trip updates.
     */
    suspend fun arrivals(
        stopId: String,
        routeId: String? = null,
        horizonSeconds: Long = 3 * 3600,
        forceRefresh: Boolean = false,
    ): ArrivalsResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis() / 1000
        val scheduled = scheduledAround(stopId, routeId, now, horizonSeconds)
        val realtime = runCatching { realtimeFeed(forceRefresh) }
        val arrivals = ArrivalCalculator.arrivals(stopId, scheduled, realtime.getOrDefault(emptyMap()), now)
            .filter { it.epochSeconds <= now + horizonSeconds }
        ArrivalsResult(arrivals, routes(), realtime.isSuccess)
    }

    private fun scheduledAround(stopId: String, routeId: String?, now: Long, horizon: Long): List<ScheduledStop> {
        val today = java.time.Instant.ofEpochSecond(now).atZone(GtfsTime.ZONE).toLocalDate()
        val result = ArrayList<ScheduledStop>()
        // Yesterday's service day covers trips running after midnight (times > 24:00:00).
        for (day in listOf(today.minusDays(1), today)) {
            val services = calendar().activeServices(day)
            if (services.isEmpty()) continue
            val dayStart = GtfsTime.toEpochSeconds(day, 0)
            // Look back an hour so that delayed buses are still found.
            val from = now - 3600 - dayStart
            val to = now + horizon - dayStart
            if (to < 0) continue
            val args = mutableListOf(stopId, from.toString(), to.toString())
            var sql = """
                SELECT st.trip_id, t.route_id, t.headsign, st.stop_sequence, st.arrival, t.service_id
                FROM stop_times st JOIN trips t ON t.trip_id = st.trip_id
                WHERE st.stop_id = ? AND st.arrival BETWEEN ? AND ? AND $NOT_TERMINUS
            """.trimIndent()
            if (routeId != null) { sql += " AND t.route_id = ?"; args += routeId }
            database.readableDatabase.rawQuery(sql, args.toTypedArray()).use { c ->
                while (c.moveToNext()) {
                    if (c.getString(5) !in services) continue
                    result += ScheduledStop(
                        tripId = c.getString(0),
                        routeId = c.getString(1),
                        headsign = c.getString(2),
                        stopSequence = c.getInt(3),
                        epochSeconds = dayStart + c.getInt(4),
                    )
                }
            }
        }
        return result
    }

    private suspend fun realtimeFeed(forceRefresh: Boolean): Map<String, TripRealtime> = realtimeMutex.withLock {
        val now = System.currentTimeMillis()
        realtimeCache?.let { (at, feed) -> if (!forceRefresh && now - at < 20_000) return feed }
        val connection = open(Endpoints.TRIP_UPDATES, timeoutMs = 15_000)
        val feed = try {
            connection.inputStream.use { RealtimeFeed.parse(it) }
        } finally {
            connection.disconnect()
        }
        realtimeCache = now to feed
        feed
    }

    // ---------------------------------------------------------------- helpers

    private fun open(url: String, timeoutMs: Int): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = timeoutMs
        connection.readTimeout = timeoutMs
        connection.setRequestProperty("User-Agent", "auvasa-widget")
        if (connection.responseCode !in 200..299) {
            val code = connection.responseCode
            connection.disconnect()
            throw IOException("HTTP $code for $url")
        }
        return connection
    }

    private fun download(url: String, target: File, timeoutMs: Int) {
        val connection = open(url, timeoutMs)
        try {
            connection.inputStream.use { input -> target.outputStream().use { input.copyTo(it) } }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val NOT_TERMINUS =
            "st.stop_sequence < (SELECT MAX(stop_sequence) FROM stop_times WHERE trip_id = st.trip_id)"

        /** Numeric lines first (1, 2, 10...), then the rest alphabetically. */
        val routeOrder: Comparator<Route> = compareBy<Route>(
            { it.shortName.takeWhile(Char::isDigit).toIntOrNull() ?: Int.MAX_VALUE },
            { it.shortName },
        )
    }
}

private inline fun <T> Cursor.map(transform: (Cursor) -> T): List<T> {
    val out = ArrayList<T>(count)
    while (moveToNext()) out += transform(this)
    return out
}

private fun Cursor.str(column: String): String? {
    val i = getColumnIndex(column)
    return if (i < 0 || isNull(i)) null else getString(i)
}
