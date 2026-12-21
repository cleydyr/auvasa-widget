package io.github.cleydyr.auvasa.core

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object GtfsTime {
    val ZONE: ZoneId = ZoneId.of("Europe/Madrid")
    private val DATE = DateTimeFormatter.BASIC_ISO_DATE

    /** Parses a GTFS time ("H:MM:SS", may exceed 24:00:00) into seconds after the service day start. */
    fun parseSeconds(value: String?): Int? {
        if (value.isNullOrBlank()) return null
        val parts = value.trim().split(':')
        if (parts.size != 3) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val s = parts[2].toIntOrNull() ?: return null
        return h * 3600 + m * 60 + s
    }

    fun parseDate(value: String?): LocalDate? =
        value?.trim()?.takeIf { it.length == 8 }?.let { runCatching { LocalDate.parse(it, DATE) }.getOrNull() }

    fun formatDate(date: LocalDate): String = date.format(DATE)

    /**
     * Epoch seconds of [secondsOfServiceDay] on [serviceDate]. Per the GTFS spec, times are measured
     * from "noon minus 12h", which keeps them correct on daylight-saving change days.
     */
    fun toEpochSeconds(serviceDate: LocalDate, secondsOfServiceDay: Int): Long =
        serviceDate.atTime(12, 0).atZone(ZONE).toEpochSecond() - 12 * 3600 + secondsOfServiceDay

    /** "HH:mm" for a GTFS time, wrapping times after midnight (25:10 -> 01:10). */
    fun formatClock(secondsOfServiceDay: Int): String {
        val h = (secondsOfServiceDay / 3600) % 24
        val m = (secondsOfServiceDay / 60) % 60
        return "%02d:%02d".format(h, m)
    }
}
