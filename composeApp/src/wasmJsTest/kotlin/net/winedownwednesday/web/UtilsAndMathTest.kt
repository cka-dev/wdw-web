package net.winedownwednesday.web

import androidx.compose.ui.text.AnnotatedString
import kotlinx.datetime.LocalDate
import net.winedownwednesday.web.composables.CalendarUtils
import net.winedownwednesday.web.composables.carouselEffectiveIndex
import net.winedownwednesday.web.composables.carouselItemOffset
import net.winedownwednesday.web.utils.toEventDisplayDate
import net.winedownwednesday.web.utils.toEventLocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UtilsAndMathTest {

    // ── NanpVisualTransformation ─────────────────────────────────────────

    @Test
    fun nanpTransformationFormatsAndMapsOffsetsSafelyAcrossInputs() {
        val transformation = NanpVisualTransformation()
        val cases = listOf(
            "" to "",
            "4" to "(4",
            "404" to "(404",
            "4045" to "(404) 5",
            "404555" to "(404) 555",
            "4045551" to "(404) 555-1",
            "4045551234" to "(404) 555-1234",
            "40455512349999" to "(404) 555-1234",
            "(404) 555-1234" to "(404) 555-1234",
            "abc---@#%" to "",
            "a4b0c4d5e5f5g1h2i3j4" to "(404) 555-1234"
        )

        for ((raw, expectedFormatted) in cases) {
            val transformed = transformation.filter(AnnotatedString(raw))
            assertEquals(expectedFormatted, transformed.text.text, "Formatted mismatch for '$raw'")

            val mapping = transformed.offsetMapping
            var prevT = 0
            for (origOffset in 0..raw.length) {
                val t = mapping.originalToTransformed(origOffset)
                assertTrue(
                    t in 0..expectedFormatted.length,
                    "originalToTransformed($origOffset)=$t out of 0..${expectedFormatted.length} for '$raw'"
                )
                assertTrue(
                    t >= prevT,
                    "originalToTransformed not monotonic at $origOffset for '$raw'"
                )
                prevT = t
            }

            var prevO = 0
            for (transOffset in 0..expectedFormatted.length) {
                val o = mapping.transformedToOriginal(transOffset)
                assertTrue(
                    o in 0..raw.length,
                    "transformedToOriginal($transOffset)=$o out of 0..${raw.length} for '$raw'"
                )
                assertTrue(
                    o >= prevO,
                    "transformedToOriginal not monotonic at $transOffset for '$raw'"
                )
                prevO = o
            }
        }
    }

    @Test
    fun nanpTransformationExactCursorMappingForFullAndPastedNumbers() {
        val transformation = NanpVisualTransformation()

        val full = transformation.filter(AnnotatedString("4045551234"))
        assertEquals("(404) 555-1234", full.text.text)
        assertEquals(0, full.offsetMapping.originalToTransformed(0))
        assertEquals(4, full.offsetMapping.originalToTransformed(3))
        assertEquals(9, full.offsetMapping.originalToTransformed(6))
        assertEquals(14, full.offsetMapping.originalToTransformed(10))
        assertEquals(0, full.offsetMapping.transformedToOriginal(0))
        assertEquals(0, full.offsetMapping.transformedToOriginal(1))
        assertEquals(3, full.offsetMapping.transformedToOriginal(4))
        assertEquals(3, full.offsetMapping.transformedToOriginal(5))
        assertEquals(6, full.offsetMapping.transformedToOriginal(9))
        assertEquals(6, full.offsetMapping.transformedToOriginal(10))
        assertEquals(10, full.offsetMapping.transformedToOriginal(14))

        // Out-of-bounds offsets clamp safely instead of throwing
        assertEquals(0, full.offsetMapping.originalToTransformed(-5))
        assertEquals(14, full.offsetMapping.originalToTransformed(99))
        assertEquals(0, full.offsetMapping.transformedToOriginal(-5))
        assertEquals(10, full.offsetMapping.transformedToOriginal(99))

        // Pasted formatted input maps back into valid original string indices
        val pasted = transformation.filter(AnnotatedString("(404) 555-1234"))
        assertEquals("(404) 555-1234", pasted.text.text)
        assertEquals(14, pasted.offsetMapping.originalToTransformed(14))
        assertEquals(14, pasted.offsetMapping.transformedToOriginal(14))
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
}
