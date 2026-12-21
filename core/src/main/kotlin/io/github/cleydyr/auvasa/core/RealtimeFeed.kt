package io.github.cleydyr.auvasa.core

import com.google.transit.realtime.GtfsRealtime.FeedMessage
import com.google.transit.realtime.GtfsRealtime.TripDescriptor
import com.google.transit.realtime.GtfsRealtime.TripUpdate.StopTimeUpdate
import java.io.InputStream

/** Converts a GTFS-Realtime TripUpdates feed into plain models. */
object RealtimeFeed {
    fun parse(input: InputStream): Map<String, TripRealtime> = fromFeed(FeedMessage.parseFrom(input))

    fun fromFeed(feed: FeedMessage): Map<String, TripRealtime> {
        val result = HashMap<String, TripRealtime>()
        for (entity in feed.entityList) {
            if (!entity.hasTripUpdate() || entity.isDeleted) continue
            val tu = entity.tripUpdate
            val trip = tu.trip
            if (!trip.hasTripId()) continue
            result[trip.tripId] = TripRealtime(
                tripId = trip.tripId,
                routeId = if (trip.hasRouteId()) trip.routeId else null,
                canceled = trip.scheduleRelationship == TripDescriptor.ScheduleRelationship.CANCELED,
                delay = if (tu.hasDelay()) tu.delay else null,
                stopTimes = tu.stopTimeUpdateList.map { stu ->
                    StopTimeRealtime(
                        stopId = if (stu.hasStopId()) stu.stopId else null,
                        stopSequence = if (stu.hasStopSequence()) stu.stopSequence else null,
                        arrivalTime = stu.takeIf { it.hasArrival() && it.arrival.hasTime() }?.arrival?.time,
                        arrivalDelay = stu.takeIf { it.hasArrival() && it.arrival.hasDelay() }?.arrival?.delay,
                        departureTime = stu.takeIf { it.hasDeparture() && it.departure.hasTime() }?.departure?.time,
                        departureDelay = stu.takeIf { it.hasDeparture() && it.departure.hasDelay() }?.departure?.delay,
                        skipped = stu.scheduleRelationship == StopTimeUpdate.ScheduleRelationship.SKIPPED,
                    )
                },
            )
        }
        return result
    }
}
