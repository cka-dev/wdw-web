package net.winedownwednesday.web.composables

import kotlin.time.Clock
import net.winedownwednesday.web.utils.WdwDateClock
import net.winedownwednesday.web.utils.WdwLocalDate
import net.winedownwednesday.web.utils.WdwLocalDateTime
import net.winedownwednesday.web.utils.toEventLocalDate

@JsFun("(s) => encodeURIComponent(s)")
private external fun jsEncodeURIComponent(s: JsString): JsString

@JsFun(
    """(tz) => {
        try {
            if (typeof tz !== 'string' || !tz.length) return false;
            new Intl.DateTimeFormat('en-US', { timeZone: tz });
            return true;
        } catch (_) {
            return false;
        }
    }"""
)
private external fun jsIsValidIanaTimezone(tz: JsString): Boolean

@JsFun(
    """(year, month, day, hour, minute, tz) => {
        try {
            let cache = globalThis.__wdwDtfWall;
            if (!cache) {
                cache = new Map();
                globalThis.__wdwDtfWall = cache;
            }
            let dtf = cache.get(tz);
            if (!dtf) {
                dtf = new Intl.DateTimeFormat('en-US', {
                    timeZone: tz,
                    year: 'numeric',
                    month: '2-digit',
                    day: '2-digit',
                    hour: '2-digit',
                    minute: '2-digit',
                    second: '2-digit',
                    hourCycle: 'h23'
                });
                if (cache.size < 64) cache.set(tz, dtf);
            }
            const getOffsetMs = (utcMs) => {
                const parts = dtf.formatToParts(new Date(utcMs));
                let y = 0, mo = 1, d = 1, h = 0, mi = 0, s = 0;
                for (let i = 0; i < parts.length; i++) {
                    const p = parts[i];
                    if (p.type === 'year') y = parseInt(p.value, 10);
                    else if (p.type === 'month') mo = parseInt(p.value, 10);
                    else if (p.type === 'day') d = parseInt(p.value, 10);
                    else if (p.type === 'hour') h = parseInt(p.value, 10);
                    else if (p.type === 'minute') mi = parseInt(p.value, 10);
                    else if (p.type === 'second') s = parseInt(p.value, 10);
                }
                if (h === 24) h = 0;
                const wallAsUtc = Date.UTC(y, mo - 1, d, h, mi, s, 0);
                return wallAsUtc - utcMs;
            };
            const desiredAsUtc = Date.UTC(year, month - 1, day, hour, minute, 0, 0);
            const offset1 = getOffsetMs(desiredAsUtc);
            const guess = desiredAsUtc - offset1;
            const offset2 = getOffsetMs(guess);
            if (guess + offset2 === desiredAsUtc) {
                return guess;
            }
            const refined = desiredAsUtc - offset2;
            const offset3 = getOffsetMs(refined);
            if (refined + offset3 === desiredAsUtc) {
                return refined;
            }
            return Math.max(guess, refined);
        } catch (_) {
            return Number.NaN;
        }
    }"""
)
private external fun jsLocalWallClockToUtcMillis(
    year: Int,
    month: Int,
    day: Int,
    hour: Int,
    minute: Int,
    tz: JsString
): Double

@JsFun(
    """(utcMs, tz) => {
        try {
            let cache = globalThis.__wdwDtfTzShort;
            if (!cache) {
                cache = new Map();
                globalThis.__wdwDtfTzShort = cache;
            }
            let dtf = cache.get(tz);
            if (!dtf) {
                dtf = new Intl.DateTimeFormat('en-US', {
                    timeZone: tz,
                    timeZoneName: 'short'
                });
                if (cache.size < 64) cache.set(tz, dtf);
            }
            const parts = dtf.formatToParts(new Date(utcMs));
            for (let i = 0; i < parts.length; i++) {
                if (parts[i].type === 'timeZoneName') {
                    return parts[i].value || '';
                }
            }
            return '';
        } catch (_) {
            return '';
        }
    }"""
)
private external fun jsGetTimezoneShortName(utcMs: Double, tz: JsString): JsString

@JsFun(
    """(tz) => {
        try {
            let cache = globalThis.__wdwDtfYmd;
            if (!cache) {
                cache = new Map();
                globalThis.__wdwDtfYmd = cache;
            }
            let dtf = cache.get(tz);
            if (!dtf) {
                dtf = new Intl.DateTimeFormat('en-US', {
                    timeZone: tz,
                    year: 'numeric',
                    month: '2-digit',
                    day: '2-digit'
                });
                if (cache.size < 64) cache.set(tz, dtf);
            }
            const parts = dtf.formatToParts(new Date());
            let y = '', m = '', d = '';
            for (let i = 0; i < parts.length; i++) {
                const p = parts[i];
                if (p.type === 'year') y = p.value;
                else if (p.type === 'month') m = p.value;
                else if (p.type === 'day') d = p.value;
            }
            if (y && m && d) return y + '-' + m + '-' + d;
            return '';
        } catch (_) {
            return '';
        }
    }"""
)
private external fun jsTodayIsoInTimezone(tz: JsString): JsString

/**
 * Utilities for "Add to Calendar" functionality and per-event timezone handling.
 * Supports Google Calendar URLs, DST-accurate RFC 5545 .ics file generation,
 * and timezone-aware time/date display.
 *
 * Events without an explicit IANA timezone default to America/New_York (Eastern Time).
 */
object CalendarUtils {

    /** Default IANA timezone for WDW events when an event does not specify one. */
    const val DEFAULT_TIMEZONE = "America/New_York"

    private const val DEFAULT_DURATION_MS = 2L * 60L * 60L * 1000L

    private val EXPLICIT_TZ_SUFFIX_REGEX = Regex(
        """(?:^|[\s(])(?:[ECMP][SD]?T|AK[SD]?T|H[SD]?T|UTC|GMT(?:[+-]\d{1,2}(?::\d{2})?)?|BST|CET|CEST|IST|JST)[)]?$""",
        RegexOption.IGNORE_CASE
    )

    private val validTimezoneCache = HashMap<String, Boolean>()

    /**
     * Returns the trimmed IANA timezone identifier if non-blank and recognized by
     * `Intl.DateTimeFormat`, falling back to [DEFAULT_TIMEZONE] (`America/New_York`).
     * Validated strings are memoized to avoid repeated `Intl.DateTimeFormat` allocations
     * when classifying event lists on cold boot.
     */
    fun resolveTimezone(timezone: String?): String {
        val trimmed = timezone?.trim()
        if (trimmed.isNullOrEmpty() || trimmed == DEFAULT_TIMEZONE) return DEFAULT_TIMEZONE
        val cached = validTimezoneCache[trimmed]
        if (cached != null) {
            return if (cached) trimmed else DEFAULT_TIMEZONE
        }
        val isValid = try {
            jsIsValidIanaTimezone(trimmed.toJsString())
        } catch (_: Throwable) {
            false
        }
        if (validTimezoneCache.size < 128) {
            validTimezoneCache[trimmed] = isValid
        }
        return if (isValid) trimmed else DEFAULT_TIMEZONE
    }

    /**
     * Returns today's calendar date in the event's resolved IANA timezone.
     * Falls back to the browser's local date if `Intl` lookup fails.
     */
    fun todayInTimezone(timezone: String?): WdwLocalDate {
        val resolvedTz = resolveTimezone(timezone)
        return try {
            val iso = jsTodayIsoInTimezone(resolvedTz.toJsString()).toString()
            iso.toEventLocalDate() ?: WdwDateClock.todayLocal()
        } catch (_: Throwable) {
            WdwDateClock.todayLocal()
        }
    }

    /**
     * Formats an event's display time string, appending the short timezone abbreviation
     * (e.g. "PDT", "CST") only when the event uses a non-default (non-ET) timezone so
     * standard Atlanta event cards stay clean and uncluttered.
     */
    fun formatEventDisplayTime(
        date: String,
        time: String?,
        timezone: String?
    ): String? {
        val trimmedTime = time?.trim().orEmpty()
        if (trimmedTime.isEmpty()) return null

        val resolvedTz = resolveTimezone(timezone)
        if (resolvedTz == DEFAULT_TIMEZONE) return trimmedTime

        // Do not append a timezone abbreviation to placeholder strings like "TBD"
        val parsed = parseTime(trimmedTime) ?: return trimmedTime

        val localDate = date.toEventLocalDate()
        val anchorMs = if (localDate != null) {
            localWallClockToUtcMillis(localDate, parsed.first, parsed.second, resolvedTz)
                ?.toDouble()
                ?: Clock.System.now().toEpochMilliseconds().toDouble()
        } else {
            Clock.System.now().toEpochMilliseconds().toDouble()
        }

        if (EXPLICIT_TZ_SUFFIX_REGEX.containsMatchIn(trimmedTime)) return trimmedTime

        val abbr = try {
            jsGetTimezoneShortName(anchorMs, resolvedTz.toJsString()).toString().trim()
        } catch (_: Throwable) {
            ""
        }
        if (abbr.isEmpty()) return trimmedTime

        val alreadyHasAbbr = Regex(
            """(?:^|[\s(,/-])${Regex.escape(abbr)}(?:$|[\s),/-])""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(trimmedTime)
        return if (alreadyHasAbbr) trimmedTime else "$trimmedTime $abbr"
    }

    private fun localWallClockToUtcMillis(
        localDate: WdwLocalDate,
        hour: Int,
        minute: Int,
        resolvedTz: String
    ): Long? {
        val clampedHour = hour.coerceIn(0, 23)
        val clampedMin = minute.coerceIn(0, 59)
        return try {
            val utcMs = jsLocalWallClockToUtcMillis(
                year = localDate.year,
                month = localDate.monthNumber,
                day = localDate.dayOfMonth,
                hour = clampedHour,
                minute = clampedMin,
                tz = resolvedTz.toJsString()
            )
            if (utcMs.isNaN() || utcMs.isInfinite()) null else utcMs.toLong()
        } catch (_: Throwable) {
            null
        }
    }

    private fun formatDate(d: WdwLocalDate): String =
        padInt(d.year, 4) + padInt(d.monthNumber, 2) + padInt(d.dayOfMonth, 2)

    private fun formatDateTime(dt: WdwLocalDateTime): String =
        padInt(dt.year, 4) +
            padInt(dt.monthNumber, 2) +
            padInt(dt.dayOfMonth, 2) +
            "T" +
            padInt(dt.hour, 2) +
            padInt(dt.minute, 2) +
            padInt(dt.second, 2)

    private fun formatUtcMillis(utcMs: Long): String =
        formatDateTime(WdwDateClock.utcDateTimeFromMillis(utcMs)) + "Z"

    private fun computeStartAndEndDateTime(
        localDate: WdwLocalDate,
        hour: Int,
        minute: Int
    ): Pair<WdwLocalDateTime, WdwLocalDateTime> {
        val clampedHour = hour.coerceIn(0, 23)
        val clampedMin = minute.coerceIn(0, 59)
        val start = WdwLocalDateTime(
            localDate.year,
            localDate.monthNumber,
            localDate.dayOfMonth,
            clampedHour,
            clampedMin
        )
        val totalMinutes = clampedHour * 60 + clampedMin + 120
        val extraDays = totalMinutes / (24 * 60)
        val remMinutes = totalMinutes % (24 * 60)
        val endDate = if (extraDays > 0) {
            localDate.plusDays(extraDays)
        } else {
            localDate
        }
        val end = WdwLocalDateTime(
            endDate.year,
            endDate.monthNumber,
            endDate.dayOfMonth,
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
        description: String,
        timezone: String? = null
    ): String {
        val localDate = date.toEventLocalDate() ?: return ""
        val resolvedTz = resolveTimezone(timezone)
        val startDateStr = formatDate(localDate)
        val nextDateStr = formatDate(localDate.plusDays(1))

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
            append(urlEncode(resolvedTz))
        }
        return params
    }

    /**
     * Build an .ics (iCalendar) content string for download.
     * Compatible with Apple Calendar, Outlook, and Google Calendar
     * (RFC 5545 CRLF, UID, DTSTAMP, exclusive all-day DTEND).
     *
     * For [DEFAULT_TIMEZONE] (`America/New_York`), embeds the ET `VTIMEZONE` block and
     * `TZID=America/New_York` timestamps. For any other valid IANA timezone, computes exact
     * DST-aware UTC timestamps (`YYYYMMDDTHHMMSSZ`) via `Intl.DateTimeFormat` so every
     * calendar client imports the exact instant without hardcoded VTIMEZONE tables.
     */
    fun buildIcsContent(
        title: String,
        date: String,
        time: String?,
        location: String,
        description: String,
        timezone: String? = null
    ): String {
        val localDate = date.toEventLocalDate() ?: return ""
        val resolvedTz = resolveTimezone(timezone)
        val isDefaultEt = resolvedTz == DEFAULT_TIMEZONE
        val startDateStr = formatDate(localDate)
        val nextDateStr = formatDate(localDate.plusDays(1))

        val (dtStart, dtEnd) = if (time != null) {
            val timeParsed = parseTime(time)
            if (timeParsed != null) {
                if (isDefaultEt) {
                    val (startLdt, endLdt) = computeStartAndEndDateTime(
                        localDate,
                        timeParsed.first,
                        timeParsed.second
                    )
                    "DTSTART;TZID=$DEFAULT_TIMEZONE:${formatDateTime(startLdt)}" to
                        "DTEND;TZID=$DEFAULT_TIMEZONE:${formatDateTime(endLdt)}"
                } else {
                    val startUtcMs = localWallClockToUtcMillis(
                        localDate,
                        timeParsed.first,
                        timeParsed.second,
                        resolvedTz
                    )
                    if (startUtcMs != null) {
                        val endUtcMs = startUtcMs + DEFAULT_DURATION_MS
                        "DTSTART:${formatUtcMillis(startUtcMs)}" to
                            "DTEND:${formatUtcMillis(endUtcMs)}"
                    } else {
                        val (startLdt, endLdt) = computeStartAndEndDateTime(
                            localDate,
                            timeParsed.first,
                            timeParsed.second
                        )
                        "DTSTART;TZID=$resolvedTz:${formatDateTime(startLdt)}" to
                            "DTEND;TZID=$resolvedTz:${formatDateTime(endLdt)}"
                    }
                }
            } else {
                "DTSTART;VALUE=DATE:$startDateStr" to
                    "DTEND;VALUE=DATE:$nextDateStr"
            }
        } else {
            "DTSTART;VALUE=DATE:$startDateStr" to
                "DTEND;VALUE=DATE:$nextDateStr"
        }

        val dtStampUtc = formatDateTime(WdwDateClock.utcNowDateTime()) + "Z"
        val uid = "wdw-$startDateStr-${title.hashCode().toUInt().toString(16)}@winedown.app"

        // Escape ICS special characters
        val escapedTitle = icsEscape(title)
        val escapedLocation = icsEscape(location)
        val escapedDesc = icsEscape(description)

        val lines = buildList {
            add("BEGIN:VCALENDAR")
            add("VERSION:2.0")
            add("PRODID:-//Wine Down Wednesday//EN")
            add("CALSCALE:GREGORIAN")
            if (isDefaultEt) {
                add("BEGIN:VTIMEZONE")
                add("TZID:$DEFAULT_TIMEZONE")
                add("BEGIN:STANDARD")
                add("DTSTART:19701101T020000")
                add("RRULE:FREQ=YEARLY;BYMONTH=11;BYDAY=1SU")
                add("TZOFFSETFROM:-0400")
                add("TZOFFSETTO:-0500")
                add("TZNAME:EST")
                add("END:STANDARD")
                add("BEGIN:DAYLIGHT")
                add("DTSTART:19700308T020000")
                add("RRULE:FREQ=YEARLY;BYMONTH=3;BYDAY=2SU")
                add("TZOFFSETFROM:-0500")
                add("TZOFFSETTO:-0400")
                add("TZNAME:EDT")
                add("END:DAYLIGHT")
                add("END:VTIMEZONE")
            }
            add("BEGIN:VEVENT")
            add("UID:$uid")
            add("DTSTAMP:$dtStampUtc")
            add(dtStart)
            add(dtEnd)
            add("SUMMARY:$escapedTitle")
            add("LOCATION:$escapedLocation")
            add("DESCRIPTION:$escapedDesc")
            add("END:VEVENT")
            add("END:VCALENDAR")
        }
        return lines.joinToString("\r\n", postfix = "\r\n")
    }

    /**
     * Build a data URI from .ics content for download.
     */
    fun buildIcsDataUri(icsContent: String): String {
        return "data:text/calendar;charset=utf-8," +
            urlEncode(icsContent)
    }

    private val AM_PM_REGEX = Regex("""(\d{1,2}):(\d{2})\s*(AM|PM)""")
    private val H24_REGEX = Regex("""(\d{1,2}):(\d{2})""")

    /**
     * Parse time string like "8:00 PM", "20:00", "7:30 pm"
     * into (hour24, minute) pair.
     */
    private fun parseTime(time: String): Pair<Int, Int>? {
        val cleaned = time.trim().uppercase()

        // Try "H:MM AM/PM" format
        AM_PM_REGEX.find(cleaned)?.let { match ->
            var hour = match.groupValues[1].toInt()
            val minute = match.groupValues[2].toInt()
            val amPm = match.groupValues[3]
            if (amPm == "PM" && hour != 12) hour += 12
            if (amPm == "AM" && hour == 12) hour = 0
            return hour to minute
        }

        // Try "HH:MM" 24-hour format
        H24_REGEX.find(cleaned)?.let { match ->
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
        } catch (_: Throwable) {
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
