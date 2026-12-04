package net.winedownwednesday.web.composables

import kotlin.time.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import net.winedownwednesday.web.utils.toEventLocalDate

@JsFun("(s) => encodeURIComponent(s)")
private external fun jsEncodeURIComponent(s: JsString): JsString

/**
 * Utilities for "Add to Calendar" functionality.
 * Supports Google Calendar URLs and .ics file generation.
 *
 * All WDW events take place in Atlanta, GA.
 * Times are interpreted in America/New_York (Eastern Time).
 */
object CalendarUtils {

    /** IANA timezone for all WDW events. */
    private const val EVENT_TZ = "America/New_York"

    private fun formatDate(d: LocalDate): String =
        padInt(d.year, 4) + padInt(d.month.ordinal + 1, 2) + padInt(d.day, 2)

    private fun formatDateTime(dt: LocalDateTime): String =
        padInt(dt.year, 4) +
            padInt(dt.month.ordinal + 1, 2) +
            padInt(dt.day, 2) +
            "T" +
            padInt(dt.hour, 2) +
            padInt(dt.minute, 2) +
            padInt(dt.second, 2)

    private fun computeStartAndEndDateTime(
        localDate: LocalDate,
        hour: Int,
        minute: Int
    ): Pair<LocalDateTime, LocalDateTime> {
        val clampedHour = hour.coerceIn(0, 23)
        val clampedMin = minute.coerceIn(0, 59)
        val start = LocalDateTime(
            localDate.year,
            localDate.month,
            localDate.day,
            clampedHour,
            clampedMin
        )
        val totalMinutes = clampedHour * 60 + clampedMin + 120
        val extraDays = totalMinutes / (24 * 60)
        val remMinutes = totalMinutes % (24 * 60)
        val endDate = if (extraDays > 0) {
            localDate.plus(DatePeriod(days = extraDays))
        } else {
            localDate
        }
        val end = LocalDateTime(
            endDate.year,
            endDate.month,
            endDate.day,
            remMinutes / 60,
            remMinutes % 60
        )
        return start to end
    }

    /**
     * Build a Google Calendar "add event" URL.
     * Opens in a new browser tab — no auth required to view the form.
     */
    fun buildGoogleCalendarUrl(
        title: String,
        date: String,
        time: String?,
        location: String,
        description: String
    ): String {
        val localDate = date.toEventLocalDate() ?: return ""
        val startDateStr = formatDate(localDate)
        val nextDateStr = formatDate(localDate.plus(DatePeriod(days = 1)))

        // If time is provided, create a timed event (2 hours default, wrapping date if >= 10 PM)
        // Otherwise, create an all-day event using exclusive +1 day end date
        val dates = if (time != null) {
            val timeParsed = parseTime(time)
            if (timeParsed != null) {
                val (startLdt, endLdt) = computeStartAndEndDateTime(
                    localDate,
                    timeParsed.first,
                    timeParsed.second
                )
                "${formatDateTime(startLdt)}/${formatDateTime(endLdt)}"
            } else {
                "$startDateStr/$nextDateStr"
            }
        } else {
            "$startDateStr/$nextDateStr"
        }

        val params = buildString {
            append("https://calendar.google.com/calendar/render")
            append("?action=TEMPLATE")
            append("&text=")
            append(urlEncode(title))
            append("&dates=")
            append(dates)
            append("&location=")
            append(urlEncode(location))
            append("&details=")
            append(urlEncode(description))
            append("&ctz=")
            append(EVENT_TZ)
        }
        return params
    }

    /**
     * Build an .ics (iCalendar) content string for download.
     * Compatible with Apple Calendar, Outlook, and other
     * calendar apps (RFC 5545 CRLF, UID, DTSTAMP, exclusive all-day DTEND).
     */
    fun buildIcsContent(
        title: String,
        date: String,
        time: String?,
        location: String,
        description: String
    ): String {
        val localDate = date.toEventLocalDate() ?: return ""
        val startDateStr = formatDate(localDate)
        val nextDateStr = formatDate(localDate.plus(DatePeriod(days = 1)))

        val (dtStart, dtEnd) = if (time != null) {
            val timeParsed = parseTime(time)
            if (timeParsed != null) {
                val (startLdt, endLdt) = computeStartAndEndDateTime(
                    localDate,
                    timeParsed.first,
                    timeParsed.second
                )
                "DTSTART;TZID=$EVENT_TZ:${formatDateTime(startLdt)}" to
                    "DTEND;TZID=$EVENT_TZ:${formatDateTime(endLdt)}"
            } else {
                "DTSTART;VALUE=DATE:$startDateStr" to
                    "DTEND;VALUE=DATE:$nextDateStr"
            }
        } else {
            "DTSTART;VALUE=DATE:$startDateStr" to
                "DTEND;VALUE=DATE:$nextDateStr"
        }

        val dtStampUtc = formatDateTime(Clock.System.now().toLocalDateTime(TimeZone.UTC)) + "Z"
        val uid = "wdw-$startDateStr-${title.hashCode().toUInt().toString(16)}@winedown.app"

        // Escape ICS special characters
        val escapedTitle = icsEscape(title)
        val escapedLocation = icsEscape(location)
        val escapedDesc = icsEscape(description)

        val lines = listOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:-//Wine Down Wednesday//EN",
            "CALSCALE:GREGORIAN",
            "BEGIN:VTIMEZONE",
            "TZID:$EVENT_TZ",
            "BEGIN:STANDARD",
            "DTSTART:19701101T020000",
            "RRULE:FREQ=YEARLY;BYMONTH=11;BYDAY=1SU",
            "TZOFFSETFROM:-0400",
            "TZOFFSETTO:-0500",
            "TZNAME:EST",
            "END:STANDARD",
            "BEGIN:DAYLIGHT",
            "DTSTART:19700308T020000",
            "RRULE:FREQ=YEARLY;BYMONTH=3;BYDAY=2SU",
            "TZOFFSETFROM:-0500",
            "TZOFFSETTO:-0400",
            "TZNAME:EDT",
            "END:DAYLIGHT",
            "END:VTIMEZONE",
            "BEGIN:VEVENT",
            "UID:$uid",
            "DTSTAMP:$dtStampUtc",
            dtStart,
            dtEnd,
            "SUMMARY:$escapedTitle",
            "LOCATION:$escapedLocation",
            "DESCRIPTION:$escapedDesc",
            "END:VEVENT",
            "END:VCALENDAR"
        )
        return lines.joinToString("\r\n", postfix = "\r\n")
    }

    /**
     * Build a data URI from .ics content for download.
     */
    fun buildIcsDataUri(icsContent: String): String {
        return "data:text/calendar;charset=utf-8," +
            urlEncode(icsContent)
    }

    /**
     * Parse time string like "8:00 PM", "20:00", "7:30 pm"
     * into (hour24, minute) pair.
     */
    private fun parseTime(time: String): Pair<Int, Int>? {
        val cleaned = time.trim().uppercase()

        // Try "H:MM AM/PM" format
        val amPmRegex = Regex(
            """(\d{1,2}):(\d{2})\s*(AM|PM)"""
        )
        amPmRegex.find(cleaned)?.let { match ->
            var hour = match.groupValues[1].toInt()
            val minute = match.groupValues[2].toInt()
            val amPm = match.groupValues[3]
            if (amPm == "PM" && hour != 12) hour += 12
            if (amPm == "AM" && hour == 12) hour = 0
            return hour to minute
        }

        // Try "HH:MM" 24-hour format
        val h24Regex = Regex("""(\d{1,2}):(\d{2})""")
        h24Regex.find(cleaned)?.let { match ->
            val hour = match.groupValues[1].toInt()
            val minute = match.groupValues[2].toInt()
            return hour to minute
        }

        return null
    }

    /** Pad an integer with leading zeros. */
    private fun padInt(value: Int, length: Int): String {
        val s = value.toString()
        return if (s.length < length) {
            "0".repeat(length - s.length) + s
        } else {
            s
        }
    }

    /** RFC 3986 URL-encoding for calendar URLs (properly handles %, +, ?, &, #, etc.). */
    private fun urlEncode(s: String): String {
        return try {
            jsEncodeURIComponent(s.toJsString()).toString()
        } catch (_: Exception) {
            s.replace("%", "%25")
                .replace("+", "%2B")
                .replace("?", "%3F")
                .replace(" ", "%20")
                .replace("&", "%26")
                .replace("=", "%3D")
                .replace("#", "%23")
                .replace("\r", "%0D")
                .replace("\n", "%0A")
                .replace(",", "%2C")
        }
    }

    /** Escape special characters for ICS format. */
    private fun icsEscape(s: String): String {
        return s.replace("\\", "\\\\")
            .replace(",", "\\,")
            .replace(";", "\\;")
            .replace("\r\n", "\\n")
            .replace("\n", "\\n")
    }
}
