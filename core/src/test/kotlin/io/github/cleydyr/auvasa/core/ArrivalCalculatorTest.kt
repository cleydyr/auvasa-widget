package io.github.cleydyr.auvasa.core

import com.google.transit.realtime.GtfsRealtime.FeedEntity
import com.google.transit.realtime.GtfsRealtime.FeedHeader
import com.google.transit.realtime.GtfsRealtime.FeedMessage
import com.google.transit.realtime.GtfsRealtime.TripDescriptor
import com.google.transit.realtime.GtfsRealtime.TripUpdate
import com.google.transit.realtime.GtfsRealtime.TripUpdate.StopTimeEvent
import com.google.transit.realtime.GtfsRealtime.TripUpdate.StopTimeUpdate
import org.junit.Assert.assertEquals
import org.junit.Test

class ArrivalCalculatorTest {
    private val now = 1_000_000L
    private val stop = "S5"

    private fun sched(trip: String, offset: Long, seq: Int = 5, route: String = "1") =
        ScheduledStop(trip, route, "Centro", seq, now + offset)

    private fun feed(vararg updates: TripUpdate): Map<String, TripRealtime> =
        RealtimeFeed.fromFeed(
            FeedMessage.newBuilder()
                .setHeader(FeedHeader.newBuilder().setGtfsRealtimeVersion("2.0"))
                .addAllEntity(updates.mapIndexed { i, u -> FeedEntity.newBuilder().setId("$i").setTripUpdate(u).build() })
                .build(),
        )

    private fun trip(id: String, canceled: Boolean = false) = TripUpdate.newBuilder().setTrip(
        TripDescriptor.newBuilder().setTripId(id).setRouteId("1").apply {
            if (canceled) scheduleRelationship = TripDescriptor.ScheduleRelationship.CANCELED
        },
    )

    @Test
    fun usesAbsoluteTimeForOwnStop() {
        val rt = feed(
            trip("A").addStopTimeUpdate(
                StopTimeUpdate.newBuilder().setStopId(stop).setStopSequence(5)
                    .setArrival(StopTimeEvent.newBuilder().setTime(now + 420)),
            ).build(),
        )
        val result = ArrivalCalculator.arrivals(stop, listOf(sched("A", 300)), rt, now)
        assertEquals(listOf(Arrival("1", "A", "Centro", now + 420, true)), result)
    }

    @Test
    fun propagatesDelayFromEarlierStop() {
        val rt = feed(
            trip("A").addStopTimeUpdate(
                StopTimeUpdate.newBuilder().setStopSequence(3)
                    .setDeparture(StopTimeEvent.newBuilder().setDelay(120)),
            ).build(),
        )
        val result = ArrivalCalculator.arrivals(stop, listOf(sched("A", 300)), rt, now)
        assertEquals(now + 420, result.single().epochSeconds)
        assertEquals(true, result.single().realtime)
    }

    @Test
    fun dropsCanceledAndSkippedAndKeepsScheduledOrder() {
        val rt = feed(
            trip("A", canceled = true).build(),
            trip("B").addStopTimeUpdate(
                StopTimeUpdate.newBuilder().setStopSequence(5)
                    .setScheduleRelationship(StopTimeUpdate.ScheduleRelationship.SKIPPED),
            ).build(),
        )
        val result = ArrivalCalculator.arrivals(
            stop,
            listOf(sched("A", 60), sched("B", 120), sched("C", 900), sched("D", 600), sched("Old", -600)),
            rt,
            now,
        )
        assertEquals(listOf("D", "C"), result.map { it.tripId })
        assertEquals(false, result.first().realtime)
    }
}
