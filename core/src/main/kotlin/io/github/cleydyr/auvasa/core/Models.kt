package io.github.cleydyr.auvasa.core

/** A scheduled passage of a trip at a stop, from stop_times.txt. */
data class ScheduledStop(
    val tripId: String,
    val routeId: String,
    val headsign: String?,
    val stopSequence: Int,
    /** Scheduled arrival, epoch seconds. */
    val epochSeconds: Long,
)

/** What the realtime feed says about one stop of a trip. */
data class StopTimeRealtime(
    val stopId: String?,
    val stopSequence: Int?,
    val arrivalTime: Long?,
    val arrivalDelay: Int?,
    val departureTime: Long?,
    val departureDelay: Int?,
    val skipped: Boolean,
)

/** What the realtime feed says about one trip. */
data class TripRealtime(
    val tripId: String,
    val routeId: String?,
    val canceled: Boolean,
    /** Trip-level delay in seconds, if the producer sends one. */
    val delay: Int?,
    val stopTimes: List<StopTimeRealtime>,
)

/** A bus expected at a stop. */
data class Arrival(
    val routeId: String,
    val tripId: String,
    val headsign: String?,
    val epochSeconds: Long,
    /** True when the time comes from the realtime feed, false when it is the timetable. */
    val realtime: Boolean,
)
