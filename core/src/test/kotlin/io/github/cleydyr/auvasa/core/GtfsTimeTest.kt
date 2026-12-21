package io.github.cleydyr.auvasa.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZonedDateTime

class GtfsTimeTest {
    @Test
    fun parsesTimesPastMidnight() {
        assertEquals(25 * 3600 + 10 * 60, GtfsTime.parseSeconds("25:10:00"))
        assertEquals(7 * 3600 + 5 * 60 + 3, GtfsTime.parseSeconds(" 7:05:03"))
        assertNull(GtfsTime.parseSeconds("bad"))
        assertEquals("01:10", GtfsTime.formatClock(25 * 3600 + 10 * 60))
    }

    @Test
    fun epochUsesMadridTime() {
        val epoch = GtfsTime.toEpochSeconds(LocalDate.of(2026, 7, 1), 8 * 3600 + 30 * 60)
        assertEquals(ZonedDateTime.of(2026, 7, 1, 8, 30, 0, 0, GtfsTime.ZONE).toEpochSecond(), epoch)
    }
}
