package net.winedownwednesday.web

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.insert
import androidx.compose.ui.text.TextRange
import kotlinx.datetime.LocalDate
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
        assertTrue(googleUrl.contains("&ctz=America/New_York"))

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
        assertEquals(LocalDate(2026, 3, 19), "2026-03-19".toEventLocalDate())
        assertEquals(LocalDate(2026, 3, 19), "2026-03-19T19:00:00.000Z".toEventLocalDate())
        assertEquals(LocalDate(2026, 3, 19), "2026, 3, 19".toEventLocalDate())
        assertEquals("Mar 19, 2026", "2026-03-19".toEventDisplayDate())
        assertNull("".toEventLocalDate())
        assertNull("invalid".toEventLocalDate())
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
}
