package net.winedownwednesday.web.utils

import kotlin.time.Clock

private val ISO_DATE_REGEX = Regex("""\d{4}-\d{2}-\d{2}""")

@JsFun(
    """() => {
        const d = new Date();
        return d.getFullYear() + '-' + (d.getMonth() + 1) + '-' + d.getDate();
    }"""
)
private external fun jsLocalDateYmd(): JsString

/**
 * Lightweight proleptic Gregorian calendar date that replaces `kotlinx.datetime.LocalDate`
 * so the Wasm bundle avoids pulling in `@js-joda/core` (~392 KB unminified / ~50 KiB Brotli).
 */
data class WdwLocalDate(
    val year: Int,
    val monthNumber: Int,
    val dayOfMonth: Int,
) : Comparable<WdwLocalDate> {
    init {
        require(monthNumber in 1..12) { "Invalid month: $monthNumber" }
        val maxDay = daysInMonth(year, monthNumber)
        require(dayOfMonth in 1..maxDay) {
            "Invalid day $dayOfMonth for $year-$monthNumber"
        }
    }

    override fun compareTo(other: WdwLocalDate): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (monthNumber != other.monthNumber) return monthNumber.compareTo(other.monthNumber)
        return dayOfMonth.compareTo(other.dayOfMonth)
    }

    fun toEpochDays(): Long = daysFromCivil(year, monthNumber, dayOfMonth)

    fun plusDays(days: Int): WdwLocalDate =
        if (days == 0) this else fromEpochDays(toEpochDays() + days.toLong())

    override fun toString(): String =
        "${year.toString().padStart(4, '0')}-${monthNumber.toString().padStart(2, '0')}-${dayOfMonth.toString().padStart(2, '0')}"

    companion object {
        fun parse(isoDate: String): WdwLocalDate {
            val parts = isoDate.split("-")
            require(parts.size == 3) { "Invalid ISO date: $isoDate" }
            return WdwLocalDate(
                year = parts[0].toInt(),
                monthNumber = parts[1].toInt(),
                dayOfMonth = parts[2].toInt(),
            )
        }

        fun fromEpochDays(epochDays: Long): WdwLocalDate = civilFromDays(epochDays)

        fun daysInMonth(year: Int, monthNumber: Int): Int =
            net.winedownwednesday.web.utils.daysInMonth(year, monthNumber)
    }
}

/**
 * Lightweight wall-clock date+time tuple used for calendar URL and ICS generation.
 */
data class WdwLocalDateTime(
    val year: Int,
    val monthNumber: Int,
    val dayOfMonth: Int,
    val hour: Int,
    val minute: Int,
    val second: Int = 0,
) {
    val date: WdwLocalDate
        get() = WdwLocalDate(year, monthNumber, dayOfMonth)
}

/**
 * Lightweight date/clock helpers backed by Kotlin stdlib `Clock.System` and native browser `Date`.
 */
object WdwDateClock {
    fun todayLocal(): WdwLocalDate {
        return try {
            val parts = jsLocalDateYmd().toString().split("-")
            if (parts.size == 3) {
                WdwLocalDate(parts[0].toInt(), parts[1].toInt(), parts[2].toInt())
            } else {
                utcNowDateTime().date
            }
        } catch (_: Throwable) {
            utcNowDateTime().date
        }
    }

    fun currentYear(): Int = todayLocal().year

    fun currentMonthNumber(): Int = todayLocal().monthNumber

    fun utcDateTimeFromMillis(epochMillis: Long): WdwLocalDateTime {
        val epochSeconds = epochMillis.floorDiv(1000L)
        val epochDays = epochSeconds.floorDiv(86_400L)
        val secsOfDay = (epochSeconds - epochDays * 86_400L).toInt()
        val date = WdwLocalDate.fromEpochDays(epochDays)
        return WdwLocalDateTime(
            year = date.year,
            monthNumber = date.monthNumber,
            dayOfMonth = date.dayOfMonth,
            hour = secsOfDay / 3600,
            minute = (secsOfDay % 3600) / 60,
            second = secsOfDay % 60,
        )
    }

    fun utcNowDateTime(): WdwLocalDateTime =
        utcDateTimeFromMillis(Clock.System.now().toEpochMilliseconds())
}

private fun isLeapYear(year: Int): Boolean =
    (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

private fun daysInMonth(year: Int, month: Int): Int = when (month) {
    1, 3, 5, 7, 8, 10, 12 -> 31
    4, 6, 9, 11 -> 30
    2 -> if (isLeapYear(year)) 29 else 28
    else -> 0
}

// Howard Hinnant's proleptic Gregorian algorithm (1970-01-01 == 0)
private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
    val y = year.toLong() - if (month <= 2) 1L else 0L
    val era = (if (y >= 0L) y else y - 399L) / 400L
    val yoe = y - era * 400L
    val m = month.toLong()
    val doy = (153L * (m + if (m > 2L) -3L else 9L) + 2L) / 5L + day.toLong() - 1L
    val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
    return era * 146_097L + doe - 719_468L
}

private fun civilFromDays(epochDays: Long): WdwLocalDate {
    val shifted = epochDays + 719_468L
    val era = (if (shifted >= 0L) shifted else shifted - 146_096L) / 146_097L
    val doe = shifted - era * 146_097L
    val yoe = (doe - doe / 1460L + doe / 36_524L - doe / 146_096L) / 365L
    val y = yoe + era * 400L
    val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
    val mp = (5L * doy + 2L) / 153L
    val d = (doy - (153L * mp + 2L) / 5L + 1L).toInt()
    val m = (mp + if (mp < 10L) 3L else -9L).toInt()
    val finalYear = (y + if (m <= 2) 1L else 0L).toInt()
    return WdwLocalDate(finalYear, m, d)
}

/**
 * Parses an event date string that may be in one of two formats:
 *   - Legacy comma format:  "2025, 3, 19"  (old backend behavior)
 *   - ISO 8601 (standard):  "2025-03-19"   (new backend behavior)
 *
 * Returns null if the string is empty or cannot be parsed in either format.
 * All callers should handle null gracefully (skip event, show fallback text, etc.)
 */
fun String.toEventLocalDate(): WdwLocalDate? {
    val trimmed = trim()
    if (trimmed.isEmpty()) return null

    return try {
        when {
            // ISO 8601 datetime: "2025-03-19T00:00:00" or "2025-03-19T00:00:00.000Z" — extract date part
            trimmed.contains("T") -> {
                val datePart = trimmed.substringBefore("T")
                if (datePart.matches(ISO_DATE_REGEX)) WdwLocalDate.parse(datePart) else null
            }

            // ISO 8601 date only: "2025-03-19"
            trimmed.matches(ISO_DATE_REGEX) ->
                WdwLocalDate.parse(trimmed)

            // Legacy comma format: "2025, 3, 19"
            trimmed.contains(",") -> {
                val parts = trimmed.split(",").map { it.trim().toInt() }
                if (parts.size == 3) WdwLocalDate(parts[0], parts[1], parts[2]) else null
            }

            else -> null
        }
    } catch (_: Exception) {
        null
    }
}

/**
 * Formats a WdwLocalDate to a human-readable display string.
 * Example: WdwLocalDate(2025, 3, 19) -> "Mar 19, 2025"
 */
fun WdwLocalDate.toDisplayString(): String {
    val monthStr = when (monthNumber) {
        1  -> "Jan";  2  -> "Feb";  3  -> "Mar";  4  -> "Apr"
        5  -> "May";  6  -> "Jun";  7  -> "Jul";  8  -> "Aug"
        9  -> "Sep";  10 -> "Oct";  11 -> "Nov";  else -> "Dec"
    }
    return "$monthStr $dayOfMonth, $year"
}

/**
 * Convenience: parse and format in one step for display in UI.
 * Falls back to the raw string if the date cannot be parsed.
 */
fun String.toEventDisplayDate(): String =
    toEventLocalDate()?.toDisplayString() ?: this
