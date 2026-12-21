package io.github.cleydyr.auvasa.core

import java.time.DayOfWeek
import java.time.LocalDate

/** A row of calendar.txt. [days] is indexed Monday = 0 ... Sunday = 6. */
data class CalendarEntry(
    val serviceId: String,
    val days: List<Boolean>,
    val startDate: LocalDate,
    val endDate: LocalDate,
)

/** A row of calendar_dates.txt. exceptionType 1 = service added, 2 = service removed. */
data class CalendarDateEntry(
    val serviceId: String,
    val date: LocalDate,
    val exceptionType: Int,
)

class ServiceCalendar(
    private val calendar: List<CalendarEntry>,
    private val calendarDates: List<CalendarDateEntry>,
) {
    private val exceptionsByDate = calendarDates.groupBy { it.date }

    /** Service ids that run on [date]. */
    fun activeServices(date: LocalDate): Set<String> {
        val dayIndex = date.dayOfWeek.value - DayOfWeek.MONDAY.value
        val active = calendar
            .filter { !date.isBefore(it.startDate) && !date.isAfter(it.endDate) && it.days[dayIndex] }
            .mapTo(HashSet()) { it.serviceId }
        exceptionsByDate[date].orEmpty().forEach {
            when (it.exceptionType) {
                1 -> active.add(it.serviceId)
                2 -> active.remove(it.serviceId)
            }
        }
        return active
    }
}
