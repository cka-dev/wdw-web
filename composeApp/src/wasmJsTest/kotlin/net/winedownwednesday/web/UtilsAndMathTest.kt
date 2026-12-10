package net.winedownwednesday.web

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.insert
import androidx.compose.ui.text.TextRange
import net.winedownwednesday.web.utils.WdwDateClock
import net.winedownwednesday.web.utils.WdwLocalDate
import net.winedownwednesday.web.composables.CalendarUtils
import net.winedownwednesday.web.composables.carouselEffectiveIndex
import net.winedownwednesday.web.composables.carouselItemOffset
import net.winedownwednesday.web.composables.isPromoExpired
import net.winedownwednesday.web.composables.isPromoUrgent
import net.winedownwednesday.web.composables.promoDaysLeft
import net.winedownwednesday.web.utils.toEventDisplayDate
import net.winedownwednesday.web.utils.toEventLocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UtilsAndMathTest {

    // ── NANP Input / Output Transformations & formatPhoneNumber ──────────

    @Test
    fun nanpTransformationsStripNonDigitsCapAt10AndFormatSafely() {
        val cases = listOf(
            "" to ("" to ""),
            "4" to ("4" to "(4"),
            "404" to ("404" to "(404"),
            "4045" to ("4045" to "(404) 5"),
            "404555" to ("404555" to "(404) 555"),
            "4045551" to ("4045551" to "(404) 555-1"),
            "4045551234" to ("4045551234" to "(404) 555-1234"),
            "40455512349999" to ("4045551234" to "(404) 555-1234"),
            "(404) 555-1234" to ("4045551234" to "(404) 555-1234"),
            "abc---@#%" to ("" to ""),
            "a4b0c4d5e5f5g1h2i3j4" to ("4045551234" to "(404) 555-1234")
        )

        for ((raw, expected) in cases) {
            val (expectedDigits, expectedFormatted) = expected
            assertEquals(expectedFormatted, formatPhoneNumber(raw), "formatPhoneNumber mismatch for '$raw'")

            val inputState = TextFieldState(raw)
            inputState.edit {
                with(NanpInputTransformation) { transformInput() }
            }
            assertEquals(expectedDigits, inputState.text.toString(), "NanpInputTransformation mismatch for '$raw'")

            val outputState = TextFieldState(raw)
            outputState.edit {
                with(NanpOutputTransformation) { transformOutput() }
            }
            assertEquals(expectedFormatted, outputState.text.toString(), "NanpOutputTransformation mismatch for '$raw'")
        }
    }

    @Test
    fun nanpOutputTransformationHandlesIdempotentFormattedAndPastedInputs() {
        val alreadyFormatted = TextFieldState("(404) 555-1234")
        alreadyFormatted.edit {
            with(NanpOutputTransformation) { transformOutput() }
        }
        assertEquals("(404) 555-1234", alreadyFormatted.text.toString())

        val partial = TextFieldState("404555")
        partial.edit {
            with(NanpOutputTransformation) { transformOutput() }
        }
        assertEquals("(404) 555", partial.text.toString())
    }

    // ── CalendarUtils & EventDateUtils ───────────────────────────────────

    @Test
    fun calendarUtilsWrapsDateWhenEventStartsAtOrAfter10Pm() {
        // Year-end rollover: 10:30 PM on Dec 31, 2026 + 2h -> 00:30 on Jan 1, 2027
        val googleUrl = CalendarUtils.buildGoogleCalendarUrl(
            title = "NYE Champagne Toast",
            date = "2026-12-31",
            time = "10:30 PM",
            location = "Atlanta, GA",
            description = "Ring in 2027"
        )
        assertTrue(
            googleUrl.contains("&dates=20261231T223000/20270101T003000"),
            "Expected midnight rollover in Google Calendar URL, got: $googleUrl"
        )
        assertTrue(googleUrl.contains("&ctz=America%2FNew_York"))

        val ics = CalendarUtils.buildIcsContent(
            title = "NYE Champagne Toast",
            date = "2026-12-31",
            time = "10:30 PM",
            location = "Atlanta, GA",
            description = "Ring in 2027"
        )
        assertTrue(ics.contains("DTSTART;TZID=America/New_York:20261231T223000\r\n"))
        assertTrue(ics.contains("DTEND;TZID=America/New_York:20270101T003000\r\n"))

        // Exact 10:00 PM boundary wraps to 00:00 next day
        val boundaryUrl = CalendarUtils.buildGoogleCalendarUrl(
            title = "Late Night Pour",
            date = "2026-06-15",
            time = "10:00 PM",
            location = "Midtown",
            description = ""
        )
        assertTrue(boundaryUrl.contains("&dates=20260615T220000/20260616T000000"))
    }

    @Test
    fun calendarUtilsAllDayUsesExclusivePlusOneDayAndRfc5545Fields() {
        val googleUrl = CalendarUtils.buildGoogleCalendarUrl(
            title = "Vineyard Retreat",
            date = "2026-02-28",
            time = null,
            location = "Dahlonega, GA",
            description = "All-day outing"
        )
        assertTrue(googleUrl.contains("&dates=20260228/20260301"))

        val ics = CalendarUtils.buildIcsContent(
            title = "Vineyard, Retreat; Day 1",
            date = "2026-02-28",
            time = null,
            location = "Dahlonega, GA",
            description = "Line 1\nLine 2\\notes"
        )

        // Strict CRLF line endings (no bare LF)
        assertTrue(ics.endsWith("\r\n"))
        val strippedCrlf = ics.replace("\r\n", "")
        assertFalse(strippedCrlf.contains("\n"), "ICS must not contain bare LF line endings")
        assertFalse(strippedCrlf.contains("\r"), "ICS must not contain bare CR line endings")

        // Required RFC 5545 VEVENT headers and exclusive all-day DTEND
        assertTrue(ics.contains("BEGIN:VCALENDAR\r\n"))
        assertTrue(ics.contains("END:VCALENDAR\r\n"))
        assertTrue(ics.contains("DTSTART;VALUE=DATE:20260228\r\n"))
        assertTrue(ics.contains("DTEND;VALUE=DATE:20260301\r\n"))
        assertTrue(Regex("""UID:wdw-20260228-[0-9a-f]+@winedown\.app\r\n""").containsMatchIn(ics))
        assertTrue(Regex("""DTSTAMP:\d{8}T\d{6}Z\r\n""").containsMatchIn(ics))

        // Special characters escaped per RFC 5545
        assertTrue(ics.contains("SUMMARY:Vineyard\\, Retreat\\; Day 1\r\n"))
        assertTrue(ics.contains("DESCRIPTION:Line 1\\nLine 2\\\\notes\r\n"))

        // Invalid date returns empty string safely
        assertEquals("", CalendarUtils.buildGoogleCalendarUrl("Bad", "not-a-date", null, "", ""))
        assertEquals("", CalendarUtils.buildIcsContent("Bad", "not-a-date", null, "", ""))
    }

    @Test
    fun eventDateUtilsParsesIsoLegacyCommaAndTimestampFormats() {
        assertEquals(WdwLocalDate(2026, 3, 19), "2026-03-19".toEventLocalDate())
        assertEquals(WdwLocalDate(2026, 3, 19), "2026-03-19T19:00:00.000Z".toEventLocalDate())
        assertEquals(WdwLocalDate(2026, 3, 19), "2026, 3, 19".toEventLocalDate())
        assertEquals("Mar 19, 2026", "2026-03-19".toEventDisplayDate())
        assertNull("".toEventLocalDate())
        assertNull("invalid".toEventLocalDate())
        assertNull("2026-02-30".toEventLocalDate())
        assertNull("2026-13-01".toEventLocalDate())
    }

    @Test
    fun wdwLocalDateAndClockHandleLeapYearsPreEpochAndUtcMillis() {
        // Leap year & century rules
        assertEquals(WdwLocalDate(2024, 3, 1), WdwLocalDate(2024, 2, 29).plusDays(1))
        assertEquals(WdwLocalDate(2026, 3, 1), WdwLocalDate(2026, 2, 28).plusDays(1))
        assertEquals(WdwLocalDate(2000, 2, 29), WdwLocalDate(2000, 2, 28).plusDays(1))
        assertEquals(WdwLocalDate(1900, 3, 1), WdwLocalDate(1900, 2, 28).plusDays(1))
        assertEquals(WdwLocalDate(2027, 1, 1), WdwLocalDate(2026, 12, 31).plusDays(1))
        assertEquals(WdwLocalDate(2025, 12, 31), WdwLocalDate(2026, 1, 1).plusDays(-1))

        // Epoch boundary & pre-1970 UTC millis (birthdays in ProfilePage DatePicker)
        val epoch = WdwDateClock.utcDateTimeFromMillis(0L)
        assertEquals(WdwLocalDate(1970, 1, 1), epoch.date)
        assertEquals(0, epoch.hour)
        assertEquals(0, epoch.minute)
        assertEquals(0, epoch.second)

        val preEpoch = WdwDateClock.utcDateTimeFromMillis(-86_400_000L)
        assertEquals(WdwLocalDate(1969, 12, 31), preEpoch.date)
        assertEquals(0, preEpoch.hour)

        val preEpochSecond = WdwDateClock.utcDateTimeFromMillis(-1000L)
        assertEquals(WdwLocalDate(1969, 12, 31), preEpochSecond.date)
        assertEquals(23, preEpochSecond.hour)
        assertEquals(59, preEpochSecond.minute)
        assertEquals(59, preEpochSecond.second)

        // Ordering
        assertTrue(WdwLocalDate(2025, 12, 31) < WdwLocalDate(2026, 1, 1))
        assertTrue(WdwLocalDate(2026, 3, 19) == WdwLocalDate.parse("2026-03-19"))
    }

    // ── Carousel Modulo Bounds ───────────────────────────────────────────

    @Test
    fun carouselModuloBoundsRemainWithinRangeAndWrapCleanly() {
        // Effective index wraps positive, negative, and empty sizes
        assertEquals(0, carouselEffectiveIndex(0, 0))
        assertEquals(0, carouselEffectiveIndex(5, 0))
        assertEquals(2, carouselEffectiveIndex(-1, 3))
        assertEquals(1, carouselEffectiveIndex(7, 3))

        // Size 4: active=0, next=1, offscreen=2, prev=-1
        assertEquals(0f, carouselItemOffset(index = 0, target = 0, size = 4))
        assertEquals(1f, carouselItemOffset(index = 1, target = 0, size = 4))
        assertEquals(2f, carouselItemOffset(index = 2, target = 0, size = 4))
        assertEquals(-1f, carouselItemOffset(index = 3, target = 0, size = 4))

        // Wrap-around when target is the last index (target = 3, size = 4)
        assertEquals(1f, carouselItemOffset(index = 0, target = 3, size = 4))
        assertEquals(2f, carouselItemOffset(index = 1, target = 3, size = 4))
        assertEquals(-1f, carouselItemOffset(index = 2, target = 3, size = 4))
        assertEquals(0f, carouselItemOffset(index = 3, target = 3, size = 4))

        // Property check across sizes 1..6: distance (index - target).mod(n) always in 0 until n
        for (n in 1..6) {
            for (target in -n..(2 * n)) {
                val effTarget = carouselEffectiveIndex(target, n)
                assertTrue(effTarget in 0 until n)
                for (index in 0 until n) {
                    val dist = (index - effTarget).mod(n)
                    assertTrue(dist in 0 until n)
                    val offset = carouselItemOffset(index, effTarget, n)
                    assertTrue(offset in listOf(-1f, 0f, 1f, 2f))
                }
            }
        }
    }

    // ── URL Safety Validation (openSafeUrl guard) ────────────────────────

    @Test
    fun isSafeExternalUrlAllowsOnlyHttpAndHttpsSchemes() {
        assertTrue(isSafeExternalUrl("https://winedown.app"))
        assertTrue(isSafeExternalUrl("http://winedown.app/events"))
        assertTrue(isSafeExternalUrl("  HTTPS://storage.googleapis.com/bucket/file.pdf  "))

        assertFalse(isSafeExternalUrl("javascript:alert(1)"))
        assertFalse(isSafeExternalUrl("  JAVASCRIPT:void(0)"))
        assertFalse(isSafeExternalUrl("data:text/html,<script>alert(1)</script>"))
        assertFalse(isSafeExternalUrl("vbscript:msgbox(1)"))
        assertFalse(isSafeExternalUrl("file:///etc/passwd"))
        assertFalse(isSafeExternalUrl("//evil.example.com/phish"))
        assertFalse(isSafeExternalUrl("/relative/path"))
        assertFalse(isSafeExternalUrl(""))
        assertFalse(isSafeExternalUrl("   "))
    }

    // ── Pass 3: NANP +1 Normalization, Mid-String Cursor & Paste (P3-SHELL-09) ──

    @Test
    fun sanitizeNanpDigitsAndFormatNormalizeUsCountryCode() {
        assertEquals("4045551234", sanitizeNanpDigits("+1 (404) 555-1234"))
        assertEquals("4045551234", sanitizeNanpDigits("1-404-555-1234"))
        assertEquals("4045551234", sanitizeNanpDigits("14045551234"))
        assertEquals("4045551234", sanitizeNanpDigits("4045551234"))
        assertEquals("(404) 555-1234", formatPhoneNumber("+1 (404) 555-1234"))
        assertEquals("(404) 555-1234", formatPhoneNumber("1-404-555-1234"))
    }

    @Test
    fun nanpInputTransformationPreservesCursorAndTrailingDigitsOnMidStringEdits() {
        // 1. Pasting "+1 (404) 555-1234" into empty field strips leading +1 cleanly
        val emptyPaste = TextFieldState("")
        emptyPaste.edit {
            replace(0, length, "+1 (404) 555-1234")
            with(NanpInputTransformation) { transformInput() }
        }
        assertEquals("4045551234", emptyPaste.text.toString())

        // 2. Full replacement over existing 10 digits with "+1 (678) 555-9876"
        val fullReplace = TextFieldState("4045551234")
        fullReplace.edit {
            replace(0, length, "+1 (678) 555-9876")
            with(NanpInputTransformation) { transformInput() }
        }
        assertEquals("6785559876", fullReplace.text.toString())

        // 3. Mid-string non-digit insertion preserves cursor index & trailing digits
        val midNonDigit = TextFieldState("40455512", initialSelection = TextRange(3))
        midNonDigit.edit {
            insert(3, "-")
            selection = TextRange(4)
            with(NanpInputTransformation) { transformInput() }
        }
        assertEquals("40455512", midNonDigit.text.toString())
        assertEquals(TextRange(3), midNonDigit.selection)

        // 4. Mid-string 11th-digit insertion into full 10-digit number reverts cleanly
        //    without dropping the trailing '4' or slamming cursor to end
        val eleventhDigit = TextFieldState("4045551234", initialSelection = TextRange(1))
        eleventhDigit.edit {
            insert(1, "9")
            selection = TextRange(2)
            with(NanpInputTransformation) { transformInput() }
        }
        assertEquals("4045551234", eleventhDigit.text.toString())
        assertEquals(TextRange(1), eleventhDigit.selection)

        // 5. Mid-string multi-digit paste exceeding 10 digits trims only the overflow
        //    at the cursor without clobbering trailing digits "55512"
        val midPaste = TextFieldState("40455512", initialSelection = TextRange(3))
        midPaste.edit {
            insert(3, "9999")
            selection = TextRange(7)
            with(NanpInputTransformation) { transformInput() }
        }
        assertEquals("4049955512", midPaste.text.toString())
    }

    // ── Pass 3: EventPromoDialog jsDaysUntil ISO & NaN Sentinel (P3-CONTENT-14) ──

    @Test
    fun eventPromoDateHelpersHandleIsoTimestampsAndRejectInvalidDatesWithoutFalseUrgency() {
        // Malformed / invalid strings must NEVER truncate NaN -> 0 (false urgency)
        val invalidDates = listOf("", "   ", "not-a-date", "2026-99-99", "invalidTstring")
        for (bad in invalidDates) {
            assertFalse(isPromoUrgent(bad), "Invalid date '$bad' must not trigger false urgency")
            assertNull(promoDaysLeft(bad), "Invalid date '$bad' must yield null days left")
        }

        // Far-future ISO timestamp with 'T' must parse cleanly without NaN
        val futureIso = "2099-12-31T23:59:59Z"
        assertFalse(isPromoUrgent(futureIso))
        assertFalse(isPromoExpired(futureIso))
        val futureDays = promoDaysLeft(futureIso)
        assertTrue(futureDays != null && futureDays > 1000, "Expected >1000 days for $futureIso, got $futureDays")

        // Past ISO timestamp must be expired and not urgent
        val pastIso = "2020-01-01T12:00:00Z"
        assertTrue(isPromoExpired(pastIso))
        assertFalse(isPromoUrgent(pastIso))
    }

    // ── Pass 3: CalendarUtils Unpaired Surrogate JsException Guard (P3-SHELL-13) ──

    @Test
    fun calendarUtilsHandlesUnpairedSurrogateWithoutUncaughtJsException() {
        val url = CalendarUtils.buildGoogleCalendarUrl(
            title = "Wine \uD800 Night",
            date = "2026-08-15",
            time = "7:00 PM",
            location = "Atlanta",
            description = "Cheers \uD83D",
        )
        assertTrue(url.startsWith("https://calendar.google.com/calendar/render?action=TEMPLATE"))
        assertTrue(url.contains("20260815T190000/20260815T210000"))
    }

    // ── Per-Event Timezone (Phase 2) ─────────────────────────────────────

    @Test
    fun calendarUtilsResolveTimezoneValidatesIanaAndFallsBackToEastern() {
        assertEquals("America/New_York", CalendarUtils.resolveTimezone(null))
        assertEquals("America/New_York", CalendarUtils.resolveTimezone(""))
        assertEquals("America/New_York", CalendarUtils.resolveTimezone("   "))
        assertEquals("America/New_York", CalendarUtils.resolveTimezone("America/New_York"))
        assertEquals("America/Los_Angeles", CalendarUtils.resolveTimezone("  America/Los_Angeles  "))
        assertEquals("America/Chicago", CalendarUtils.resolveTimezone("America/Chicago"))
        assertEquals("Europe/London", CalendarUtils.resolveTimezone("Europe/London"))
        assertEquals("America/New_York", CalendarUtils.resolveTimezone("Invalid/Timezone"))
        assertEquals("America/New_York", CalendarUtils.resolveTimezone("Mars/Olympus"))
        assertEquals("America/New_York", CalendarUtils.resolveTimezone("America/\uD800"))
    }

    @Test
    fun calendarUtilsGoogleCalendarUrlUsesResolvedPerEventTimezone() {
        val defaultUrl = CalendarUtils.buildGoogleCalendarUrl(
            title = "Atlanta Tasting",
            date = "2026-07-15",
            time = "7:00 PM",
            location = "Atlanta, GA",
            description = "Default ET",
            timezone = null,
        )
        assertTrue(defaultUrl.contains("&ctz=America%2FNew_York"), "Got: $defaultUrl")

        val pacificUrl = CalendarUtils.buildGoogleCalendarUrl(
            title = "Napa Tasting",
            date = "2026-07-15",
            time = "7:00 PM",
            location = "Napa, CA",
            description = "West Coast",
            timezone = "America/Los_Angeles",
        )
        assertTrue(pacificUrl.contains("&dates=20260715T190000/20260715T210000"))
        assertTrue(pacificUrl.contains("&ctz=America%2FLos_Angeles"), "Got: $pacificUrl")

        val centralUrl = CalendarUtils.buildGoogleCalendarUrl(
            title = "Chicago Pairing",
            date = "2026-07-15",
            time = "6:30 PM",
            location = "Chicago, IL",
            description = "Midwest",
            timezone = "America/Chicago",
        )
        assertTrue(centralUrl.contains("&ctz=America%2FChicago"), "Got: $centralUrl")

        val invalidFallbackUrl = CalendarUtils.buildGoogleCalendarUrl(
            title = "Fallback Event",
            date = "2026-07-15",
            time = "7:00 PM",
            location = "Atlanta, GA",
            description = "Bad TZ",
            timezone = "Not/A_Zone",
        )
        assertTrue(invalidFallbackUrl.contains("&ctz=America%2FNew_York"), "Got: $invalidFallbackUrl")
    }

    @Test
    fun calendarUtilsIcsConvertsNonEasternTimezonesToDstAccurateUtc() {
        // 1. Default / America/New_York retains VTIMEZONE + TZID=America/New_York
        val etIcs = CalendarUtils.buildIcsContent(
            title = "Atlanta Evening",
            date = "2026-07-15",
            time = "7:00 PM",
            location = "Atlanta, GA",
            description = "ET",
            timezone = null,
        )
        assertTrue(etIcs.contains("BEGIN:VTIMEZONE\r\n"))
        assertTrue(etIcs.contains("TZID:America/New_York\r\n"))
        assertTrue(etIcs.contains("DTSTART;TZID=America/New_York:20260715T190000\r\n"))
        assertTrue(etIcs.contains("DTEND;TZID=America/New_York:20260715T210000\r\n"))

        // 2. America/Los_Angeles Winter (PST = UTC-8): 7:00 PM -> next day 03:00Z..05:00Z
        val ptWinterIcs = CalendarUtils.buildIcsContent(
            title = "Napa Winter Cellar",
            date = "2026-01-15",
            time = "7:00 PM",
            location = "Napa, CA",
            description = "PST",
            timezone = "America/Los_Angeles",
        )
        assertFalse(ptWinterIcs.contains("BEGIN:VTIMEZONE"), "Non-ET UTC ICS should omit ET VTIMEZONE")
        assertFalse(ptWinterIcs.contains("America/New_York"))
        assertTrue(ptWinterIcs.contains("DTSTART:20260116T030000Z\r\n"), "Got: $ptWinterIcs")
        assertTrue(ptWinterIcs.contains("DTEND:20260116T050000Z\r\n"), "Got: $ptWinterIcs")
        assertFalse(ptWinterIcs.replace("\r\n", "").contains("\n"))

        // 3. America/Los_Angeles Summer (PDT = UTC-7): 7:00 PM -> next day 02:00Z..04:00Z
        val ptSummerIcs = CalendarUtils.buildIcsContent(
            title = "Napa Summer Vineyard",
            date = "2026-07-15",
            time = "7:00 PM",
            location = "Napa, CA",
            description = "PDT",
            timezone = "America/Los_Angeles",
        )
        assertTrue(ptSummerIcs.contains("DTSTART:20260716T020000Z\r\n"), "Got: $ptSummerIcs")
        assertTrue(ptSummerIcs.contains("DTEND:20260716T040000Z\r\n"), "Got: $ptSummerIcs")

        // 4. America/Chicago Winter (CST = UTC-6) & Summer (CDT = UTC-5)
        val ctWinterIcs = CalendarUtils.buildIcsContent(
            title = "Chicago Winter",
            date = "2026-01-15",
            time = "7:00 PM",
            location = "Chicago, IL",
            description = "CST",
            timezone = "America/Chicago",
        )
        assertTrue(ctWinterIcs.contains("DTSTART:20260116T010000Z\r\n"), "Got: $ctWinterIcs")
        assertTrue(ctWinterIcs.contains("DTEND:20260116T030000Z\r\n"), "Got: $ctWinterIcs")

        val ctSummerIcs = CalendarUtils.buildIcsContent(
            title = "Chicago Summer",
            date = "2026-07-15",
            time = "7:00 PM",
            location = "Chicago, IL",
            description = "CDT",
            timezone = "America/Chicago",
        )
        assertTrue(ctSummerIcs.contains("DTSTART:20260716T000000Z\r\n"), "Got: $ctSummerIcs")
        assertTrue(ctSummerIcs.contains("DTEND:20260716T020000Z\r\n"), "Got: $ctSummerIcs")

        // 5. Europe/London Winter (GMT = UTC+0) & Summer (BST = UTC+1)
        val londonWinterIcs = CalendarUtils.buildIcsContent(
            title = "London Winter",
            date = "2026-01-15",
            time = "7:00 PM",
            location = "London, UK",
            description = "GMT",
            timezone = "Europe/London",
        )
        assertTrue(londonWinterIcs.contains("DTSTART:20260115T190000Z\r\n"), "Got: $londonWinterIcs")
        assertTrue(londonWinterIcs.contains("DTEND:20260115T210000Z\r\n"), "Got: $londonWinterIcs")

        val londonSummerIcs = CalendarUtils.buildIcsContent(
            title = "London Summer",
            date = "2026-07-15",
            time = "7:00 PM",
            location = "London, UK",
            description = "BST",
            timezone = "Europe/London",
        )
        assertTrue(londonSummerIcs.contains("DTSTART:20260715T180000Z\r\n"), "Got: $londonSummerIcs")
        assertTrue(londonSummerIcs.contains("DTEND:20260715T200000Z\r\n"), "Got: $londonSummerIcs")

        // 6. DST Transition Days (US 2026: Spring-Forward Mar 8, Fall-Back Nov 1 in America/Los_Angeles)
        // 1:30 AM PST -> 09:30Z, +2 elapsed hours across spring-forward = 11:30Z (4:30 AM PDT)
        val springBeforeIcs = CalendarUtils.buildIcsContent(
            title = "DST Spring Span",
            date = "2026-03-08",
            time = "1:30 AM",
            location = "LA",
            description = "",
            timezone = "America/Los_Angeles",
        )
        assertTrue(springBeforeIcs.contains("DTSTART:20260308T093000Z\r\n"), "Got: $springBeforeIcs")
        assertTrue(springBeforeIcs.contains("DTEND:20260308T113000Z\r\n"), "Got: $springBeforeIcs")

        // 3:30 AM PDT (30m after spring-forward) -> 10:30Z..12:30Z
        val springAfterIcs = CalendarUtils.buildIcsContent(
            title = "DST Spring After",
            date = "2026-03-08",
            time = "3:30 AM",
            location = "LA",
            description = "",
            timezone = "America/Los_Angeles",
        )
        assertTrue(springAfterIcs.contains("DTSTART:20260308T103000Z\r\n"), "Got: $springAfterIcs")
        assertTrue(springAfterIcs.contains("DTEND:20260308T123000Z\r\n"), "Got: $springAfterIcs")

        // 2:30 AM PST (30m after fall-back) -> 10:30Z..12:30Z
        val fallAfterIcs = CalendarUtils.buildIcsContent(
            title = "DST Fall After",
            date = "2026-11-01",
            time = "2:30 AM",
            location = "LA",
            description = "",
            timezone = "America/Los_Angeles",
        )
        assertTrue(fallAfterIcs.contains("DTSTART:20261101T103000Z\r\n"), "Got: $fallAfterIcs")
        assertTrue(fallAfterIcs.contains("DTEND:20261101T123000Z\r\n"), "Got: $fallAfterIcs")

        // 7. Non-ET all-day event omits America/New_York VTIMEZONE
        val ptAllDayIcs = CalendarUtils.buildIcsContent(
            title = "Sonoma Retreat",
            date = "2026-05-10",
            time = null,
            location = "Sonoma, CA",
            description = "All day",
            timezone = "America/Los_Angeles",
        )
        assertFalse(ptAllDayIcs.contains("BEGIN:VTIMEZONE"))
        assertTrue(ptAllDayIcs.contains("DTSTART;VALUE=DATE:20260510\r\n"))
        assertTrue(ptAllDayIcs.contains("DTEND;VALUE=DATE:20260511\r\n"))

        // 8. Invalid timezone falls back to America/New_York
        val fallbackIcs = CalendarUtils.buildIcsContent(
            title = "Fallback ICS",
            date = "2026-07-15",
            time = "7:00 PM",
            location = "Atlanta, GA",
            description = "",
            timezone = "Bogus/Zone",
        )
        assertTrue(fallbackIcs.contains("BEGIN:VTIMEZONE\r\n"))
        assertTrue(fallbackIcs.contains("DTSTART;TZID=America/New_York:20260715T190000\r\n"))
    }

    @Test
    fun calendarUtilsFormatEventDisplayTimeAppendsShortZoneOnlyForNonEastern() {
        // Default / Eastern stays clean without suffix
        assertEquals("8:00 PM", CalendarUtils.formatEventDisplayTime("2026-07-15", "8:00 PM", null))
        assertEquals(
            "8:00 PM",
            CalendarUtils.formatEventDisplayTime("2026-07-15", "8:00 PM", "America/New_York")
        )
        assertEquals(
            "8:00 PM",
            CalendarUtils.formatEventDisplayTime("2026-07-15", "8:00 PM", "Invalid/Zone")
        )

        // Non-ET appends DST-aware short timezone abbreviation
        assertEquals(
            "8:00 PM PST",
            CalendarUtils.formatEventDisplayTime("2026-01-15", "8:00 PM", "America/Los_Angeles")
        )
        assertEquals(
            "8:00 PM PDT",
            CalendarUtils.formatEventDisplayTime("2026-07-15", "8:00 PM", "America/Los_Angeles")
        )
        assertEquals(
            "7:30 PM CST",
            CalendarUtils.formatEventDisplayTime("2026-01-15", "7:30 PM", "America/Chicago")
        )
        assertEquals(
            "7:30 PM CDT",
            CalendarUtils.formatEventDisplayTime("2026-07-15", "7:30 PM", "America/Chicago")
        )

        // Avoids duplicating existing suffix or tagging placeholders/blanks
        assertEquals(
            "8:00 PM PDT",
            CalendarUtils.formatEventDisplayTime("2026-07-15", "8:00 PM PDT", "America/Los_Angeles")
        )
        assertEquals(
            "8:00 PM PT",
            CalendarUtils.formatEventDisplayTime("2026-07-15", "8:00 PM PT", "America/Los_Angeles")
        )
        assertEquals(
            "TBD",
            CalendarUtils.formatEventDisplayTime("2026-07-15", "TBD", "America/Los_Angeles")
        )
        assertNull(CalendarUtils.formatEventDisplayTime("2026-07-15", null, "America/Los_Angeles"))
        assertNull(CalendarUtils.formatEventDisplayTime("2026-07-15", "   ", "America/Los_Angeles"))
    }
}
