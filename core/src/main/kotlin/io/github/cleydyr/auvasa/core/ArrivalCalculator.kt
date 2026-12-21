package io.github.cleydyr.auvasa.core

/**
 * Combines the timetable of a stop with the realtime feed, following the
 * GTFS-Realtime rules:
 *  - an update for the stop itself wins (absolute time first, then delay);
 *  - otherwise the delay of the closest earlier stop is propagated;
 *  - otherwise a trip-level delay is applied;
 *  - canceled trips and skipped stops are dropped;
 *  - trips without any realtime information keep their scheduled time.
 */
object ArrivalCalculator {

    fun arrivals(
        stopId: String,
        scheduled: List<ScheduledStop>,
        realtime: Map<String, TripRealtime>,
        nowEpochSeconds: Long,
        /** Buses that left up to this many seconds ago are still shown as "now". */
        graceSeconds: Long = 30,
    ): List<Arrival> {
        val result = ArrayList<Arrival>()
        for (s in scheduled) {
            val rt = realtime[s.tripId]
            if (rt == null) {
                result += Arrival(s.routeId, s.tripId, s.headsign, s.epochSeconds, realtime = false)
                continue
            }
            if (rt.canceled) continue
            val estimate = estimate(stopId, s, rt) ?: continue
            result += Arrival(s.routeId, s.tripId, s.headsign, estimate.first, realtime = estimate.second)
        }
        return result
            .filter { it.epochSeconds >= nowEpochSeconds - graceSeconds }
            .sortedBy { it.epochSeconds }
    }

    /** Returns (epochSeconds, isRealtime), or null when the bus will not stop here. */
    private fun estimate(stopId: String, s: ScheduledStop, rt: TripRealtime): Pair<Long, Boolean>? {
        val own = rt.stopTimes.firstOrNull { it.stopSequence == s.stopSequence }
            ?: rt.stopTimes.firstOrNull { it.stopId == stopId }
        if (own != null) {
            if (own.skipped) return null
            own.arrivalTime?.let { return it to true }
            own.departureTime?.let { return it to true }
            (own.arrivalDelay ?: own.departureDelay)?.let { return s.epochSeconds + it to true }
        }
        val previous = rt.stopTimes
            .filter { it.stopSequence != null && it.stopSequence < s.stopSequence && !it.skipped }
            .maxByOrNull { it.stopSequence!! }
        val propagated = previous?.let { it.departureDelay ?: it.arrivalDelay } ?: rt.delay
        if (propagated != null) return s.epochSeconds + propagated to true
        return s.epochSeconds to false
    }
}
