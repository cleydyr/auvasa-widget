package io.github.cleydyr.auvasa.data

data class Stop(val id: String, val code: String?, val name: String)

data class Route(
    val id: String,
    val shortName: String,
    val longName: String?,
    /** ARGB colour, or null when the feed has none. */
    val color: Int?,
    val textColor: Int?,
)

/** One direction of a route, with its stops in order. */
data class RouteDirection(val directionId: Int, val headsign: String, val stops: List<Stop>)

/** A timetable entry for a (route, stop) on a given service day. */
data class TimetableEntry(val secondsOfDay: Int, val headsign: String?)

fun parseColor(hex: String?): Int? =
    hex?.trim()?.removePrefix("#")?.takeIf { it.length == 6 }?.toLongOrNull(16)?.let { (0xFF000000 or it).toInt() }
