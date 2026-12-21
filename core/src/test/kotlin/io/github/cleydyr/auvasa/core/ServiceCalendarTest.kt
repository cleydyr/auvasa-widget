package io.github.cleydyr.auvasa.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ServiceCalendarTest {
    private val weekdays = listOf(true, true, true, true, true, false, false)
    private val start = LocalDate.of(2026, 1, 1)
    private val end = LocalDate.of(2026, 12, 31)

    private val calendar = ServiceCalendar(
        listOf(
            CalendarEntry("LAB", weekdays, start, end),
            CalendarEntry("DOM", listOf(false, false, false, false, false, false, true), start, end),
        ),
        listOf(
            // Christmas (Friday) runs the Sunday service.
            CalendarDateEntry("LAB", LocalDate.of(2026, 12, 25), 2),
            CalendarDateEntry("DOM", LocalDate.of(2026, 12, 25), 1),
        ),
    )

    @Test
    fun regularWeekday() = assertEquals(setOf("LAB"), calendar.activeServices(LocalDate.of(2026, 12, 21)))

    @Test
    fun sunday() = assertEquals(setOf("DOM"), calendar.activeServices(LocalDate.of(2026, 12, 20)))

    @Test
    fun holidayException() = assertEquals(setOf("DOM"), calendar.activeServices(LocalDate.of(2026, 12, 25)))

    @Test
    fun outsideRange() = assertEquals(emptySet<String>(), calendar.activeServices(LocalDate.of(2027, 1, 4)))
}
