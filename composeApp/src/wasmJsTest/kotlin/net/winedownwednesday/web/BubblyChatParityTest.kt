package net.winedownwednesday.web

import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import net.winedownwednesday.web.composables.chat.WdwEmojiCatalog
import net.winedownwednesday.web.composables.chat.WdwReactionCodec
import net.winedownwednesday.web.composables.chat.buildCreatePollConfigJson
import net.winedownwednesday.web.composables.chat.buildSharedEventAttachmentJson
import net.winedownwednesday.web.composables.chat.buildSharedWineAttachmentJson
import net.winedownwednesday.web.composables.chat.clampChatText
import net.winedownwednesday.web.composables.chat.extractSafeHttpsHost
import net.winedownwednesday.web.composables.chat.formatDurationSeconds
import net.winedownwednesday.web.composables.chat.isSafeChatHttpsUrl
import net.winedownwednesday.web.composables.chat.parseCapabilitiesJson
import net.winedownwednesday.web.composables.chat.parseChatAttachments
import net.winedownwednesday.web.composables.chat.parseChatPollJson
import net.winedownwednesday.web.composables.chat.parseOwnReactionsJson
import net.winedownwednesday.web.composables.chat.parseReadStatesJson
import net.winedownwednesday.web.composables.chat.resampleWaveformTo20Bars
import net.winedownwednesday.web.composables.chat.sanitizeChatHttpsUrl
import net.winedownwednesday.web.data.Event
import net.winedownwednesday.web.data.EventType
import net.winedownwednesday.web.data.Wine
import net.winedownwednesday.web.data.network.JsonInstanceProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Cross-platform Bubbly Chat wire-protocol & UX parity tests matching
 * Android (`afdc372`), iOS (`f048f49`), and the locked spec.
 */
class BubblyChatParityTest {

    // ─── 1. WdwReactionCodec ──────────────────────────────────────────────────

    @Test
    fun canonical17SendKeysAreUniqueAndExact() {
        val canonical = WdwReactionCodec.canonicalReactions
        assertEquals(17, canonical.size, "Must expose exactly 17 locked canonical send keys")
        assertEquals(6, WdwReactionCodec.quickBarReactions.size, "Quick bar must contain 6 reactions")

        // No duplicate keys or duplicate normalized glyphs
        assertEquals(17, canonical.map { it.type }.toSet().size)
        assertEquals(
            17,
            canonical.map { WdwReactionCodec.stripVariationSelector(it.emoji) }.toSet().size,
        )

        // Exact cross-platform key mappings
        val expected = mapOf(
            "👍" to "like",
            "❤️" to "love",
            "❤" to "love", // FE0F stripped still resolves to "love"
            "😂" to "haha",
            "🔥" to "fire",
            "🎉" to "tada",
            "🥂" to "cheers",
            "🍷" to "wine",
            "😮" to "wow",
            "😢" to "sad",
            "👎" to "thumbs_down",
            "👏" to "clap",
            "💯" to "hundred",
            "👀" to "eyes",
            "🤯" to "mindblown",
            "🍾" to "champagne",
            "✨" to "sparkles",
            "🙏" to "pray",
        )
        expected.forEach { (emoji, key) ->
            assertEquals(key, WdwReactionCodec.resolveCanonicalSendKey(emoji), "Emoji $emoji -> $key")
        }
    }

    @Test
    fun legacyAndStreamShortcodeAliasesDecodeCleanly() {
        val cases = mapOf(
            "wine_glass" to "🍷",
            "cry" to "😢",
            "exploding_head" to "🤯",
            "dislike" to "👎",
            "thumbsdown" to "👎",
            "-1" to "👎",
            "thumbs_up" to "👍",
            "+1" to "👍",
            "heart" to "❤️",
            "laugh" to "😂",
            "lol" to "😂",
            "party" to "🎉",
            "wut" to "😮",
            "clinking_glasses" to "🥂",
            "bottle_with_popping_cork" to "🍾",
            "angry" to "😡",
            "rocket" to "🚀",
            "100" to "💯",
            "thinking" to "🤔",
            "weary" to "😩",
            "heart_on_fire" to "❤️‍🔥",
            "grapes" to "🍇",
            "cheese" to "🧀",
            "woman_dancing" to "💃",
            "CHEErs" to "🥂", // case-insensitive
        )
        cases.forEach { (key, expectedGlyph) ->
            assertEquals(expectedGlyph, WdwReactionCodec.resolveDisplayEmoji(key), "Decode $key")
        }
        assertEquals("✨", WdwReactionCodec.resolveDisplayEmoji("unknown_custom_token_xyz"))
    }

    @Test
    fun customEmojiEncodingUsesTrueUnicodeScalarsAndStaysUnder30Chars() {
        // 🍇 is U+1F347 (surrogate pair \uD83C\uDF47 in UTF-16) — MUST encode as scalar, not UTF-16!
        assertEquals("emoji_1f347", WdwReactionCodec.encodeCustomEmoji("🍇"))
        assertEquals("emoji_1f347", WdwReactionCodec.resolveCanonicalSendKey("🍇"))
        assertEquals("🍇", WdwReactionCodec.decodeCustomEmoji("emoji_1f347"))
        assertEquals("🍇", WdwReactionCodec.decodeCustomEmoji("EMOJI-1F347"))
        assertEquals("🍇", WdwReactionCodec.resolveDisplayEmoji("emoji_1f347"))

        // Multi-scalar emoji (skin tone 👍🏽 = U+1F44D + U+1F3FD)
        val toned = "\uD83D\uDC4D\uD83C\uDFFD"
        val encodedToned = WdwReactionCodec.encodeCustomEmoji(toned)
        assertEquals("emoji_1f44d_1f3fd", encodedToned)
        assertEquals(toned, WdwReactionCodec.decodeCustomEmoji(encodedToned ?: ""))

        // Very long ZWJ family sequence (👨‍👩‍👧‍👦) MUST stay <= 30 chars and never end with 200d
        val longFamily = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67\u200D\uD83D\uDC66"
        val truncated = WdwReactionCodec.encodeCustomEmoji(longFamily)
        assertNotNull(truncated)
        assertTrue(truncated.length <= WdwReactionCodec.MAX_REACTION_KEY_LENGTH)
        assertFalse(truncated.endsWith("_200d"), "Must strip trailing ZWJ: $truncated")
        assertNotNull(WdwReactionCodec.decodeCustomEmoji(truncated))

        // Invalid / surrogate / out-of-range hex decoding MUST reject cleanly
        assertNull(WdwReactionCodec.decodeCustomEmoji("emoji_d83c"))
        assertNull(WdwReactionCodec.decodeCustomEmoji("emoji_0"))
        assertNull(WdwReactionCodec.decodeCustomEmoji("emoji_110000"))
        assertNull(WdwReactionCodec.decodeCustomEmoji("emoji_zzzz"))
        assertNull(WdwReactionCodec.decodeCustomEmoji("not_an_emoji"))
    }

    @Test
    fun parseReactionsJsonAndAliasAwareToggleAndMergeWork() {
        val raw = """{"-1":{"count":2,"own":false},"+1":{"count":1,"own":true},"wine_glass":{"count":1,"own":true},"wine":{"count":2,"own":false},"emoji_1f347":{"count":3,"own":false}}"""
        val parsed = WdwReactionCodec.parseReactionsJson(raw)
        assertEquals(5, parsed.size)
        assertTrue(parsed.any { it.type == "-1" && it.count == 2 && !it.own })
        assertTrue(parsed.any { it.type == "+1" && it.count == 1 && it.own })
        assertTrue(parsed.any { it.type == "emoji_1f347" && it.count == 3 })

        // Toggling canonical "wine" matches user's existing legacy "wine_glass" reaction!
        assertEquals(
            "wine_glass",
            WdwReactionCodec.matchingOwnReactionType("wine", listOf("wine_glass", "+1")),
        )
        assertEquals(
            "+1",
            WdwReactionCodec.matchingOwnReactionType("like", listOf("wine_glass", "+1")),
        )
        assertNull(
            WdwReactionCodec.matchingOwnReactionType("cheers", listOf("wine_glass", "+1")),
        )

        // Merging combines "wine_glass" (own=true, 1) + "wine" (own=false, 2) -> count 3, own=true, key="wine_glass"
        val merged = WdwReactionCodec.mergeDisplayReactions(parsed)
        val wineMerged = merged.firstOrNull { WdwReactionCodec.resolveDisplayEmoji(it.type) == "🍷" }
        assertNotNull(wineMerged)
        assertEquals(3, wineMerged.count)
        assertTrue(wineMerged.own)
        assertEquals("wine_glass", wineMerged.type)
    }

    // ─── 2. Strict HTTPS Security & Shared Wine/Event Wire Schemas ───────────

    @Test
    fun strictHttpsUrlValidationRejectsUnsafeSchemes() {
        assertTrue(isSafeChatHttpsUrl("https://winedown.app/image.jpg"))
        assertTrue(isSafeChatHttpsUrl("HTTPS://cdn.stream-io-cdn.com/voice.m4a?sig=1"))
        assertFalse(isSafeChatHttpsUrl("http://winedown.app/image.jpg"))
        assertFalse(isSafeChatHttpsUrl("javascript:alert(1)"))
        assertFalse(isSafeChatHttpsUrl("data:image/png;base64,AAAA"))
        assertFalse(isSafeChatHttpsUrl("blob:https://winedown.app/abc"))
        assertFalse(isSafeChatHttpsUrl("file:///etc/passwd"))
        assertFalse(isSafeChatHttpsUrl("tel:+14045551234"))
        assertFalse(isSafeChatHttpsUrl("https://"))
        assertFalse(isSafeChatHttpsUrl("https:///no-host"))
        assertFalse(isSafeChatHttpsUrl("https://example.com/" + "a".repeat(2100)))
        assertEquals("", sanitizeChatHttpsUrl("javascript:alert(1)"))
        assertEquals("abc", clampChatText("  abcdef  ", 3))
    }

    @Test
    fun sharedWineAttachmentRoundTripsAndStripsForbiddenLinkFields() {
        val wine = Wine(
            id = 42L,
            name = "2019 Reserve Merlot",
            type = "Red",
            year = "2019",
            country = "USA",
            region = "Napa Valley",
            imageUrl = "https://winedown.app/merlot.jpg",
            technicalDetails = "14.2% ABV",
            averageRating = 4.7,
            reviewCount = 12,
        )
        val builtJson = buildSharedWineAttachmentJson(wine)
        val obj = JsonInstanceProvider.json.parseToJsonElement(builtJson).jsonObject
        assertEquals("wdw_wine", obj["type"]?.jsonPrimitive?.content)
        assertEquals("2019 Reserve Merlot", obj["name"]?.jsonPrimitive?.content)
        assertEquals("2019 Reserve Merlot", obj["title"]?.jsonPrimitive?.content)
        assertTrue(obj["fallback"]?.jsonPrimitive?.content?.contains("Merlot") == true)
        assertNull(obj["title_link"], "title_link MUST NOT be set on shared wine cards")
        assertNull(obj["og_scrape_url"], "og_scrape_url MUST NOT be set on shared wine cards")

        // Round-trip via parseChatAttachments
        val parsed = parseChatAttachments("[$builtJson]")
        assertEquals(1, parsed.size)
        val card = parsed.first().sharedWine
        assertNotNull(card)
        assertEquals(42L, card.wineId)
        assertEquals("2019 Reserve Merlot", card.name)
        assertEquals("Red", card.wineType)
        assertEquals("2019", card.year)
        assertEquals("Napa Valley", card.region)
        assertEquals("https://winedown.app/merlot.jpg", card.imageUrl)
        assertEquals(4.7, card.rating)

        // Incoming malformed wine card: string IDs, fallback name chain, negative ID, out-of-range rating, http image
        val incoming = """[{
            "type": "wdw_wine",
            "wine_id": "-5",
            "title": "Fallback Title Wine",
            "rating": "9.9",
            "image_url": "http://insecure.example/x.jpg"
        }]"""
        val sanitized = parseChatAttachments(incoming).first().sharedWine
        assertNotNull(sanitized)
        assertEquals(0L, sanitized.wineId)
        assertEquals("Fallback Title Wine", sanitized.name)
        assertNull(sanitized.rating)
        assertEquals("", sanitized.imageUrl)
    }

    @Test
    fun sharedEventAttachmentRoundTripsAndStripsForbiddenLinkFields() {
        val event = Event(
            id = 99L,
            name = "Autumn Tasting Night",
            date = "2026-10-15",
            time = "19:00",
            eventType = EventType.WINE_DOWN_WEDNESDAY,
            description = "Fall reds",
            imageUrl = "https://winedown.app/event.jpg",
            location = "Atlanta, GA",
            timezone = "America/New_York",
        )
        val builtJson = buildSharedEventAttachmentJson(event)
        val obj = JsonInstanceProvider.json.parseToJsonElement(builtJson).jsonObject
        assertEquals("wdw_event", obj["type"]?.jsonPrimitive?.content)
        assertEquals("Autumn Tasting Night", obj["name"]?.jsonPrimitive?.content)
        assertEquals("Autumn Tasting Night", obj["title"]?.jsonPrimitive?.content)
        assertNull(obj["title_link"], "title_link MUST NOT be set on shared event cards")
        assertNull(obj["og_scrape_url"], "og_scrape_url MUST NOT be set on shared event cards")

        val card = parseChatAttachments("[$builtJson]").first().sharedEvent
        assertNotNull(card)
        assertEquals(99L, card.eventId)
        assertEquals("Autumn Tasting Night", card.name)
        assertEquals("2026-10-15", card.date)
        assertEquals("19:00", card.time)
        assertEquals("Atlanta, GA", card.location)
        assertEquals("https://winedown.app/event.jpg", card.imageUrl)
    }

    // ─── 3. Voice Note Attachment, Waveform Resampler & Duration Formatting ───

    @Test
    fun waveformResamplerAlwaysProduces20NormalizedBars() {
        // Empty input -> 20 calm baseline bars
        val empty = resampleWaveformTo20Bars(emptyList())
        assertEquals(20, empty.size)
        assertTrue(empty.all { it in 0.08f..1.0f })

        // Single sample -> 20 clamped bars
        val single = resampleWaveformTo20Bars(listOf(0.5f))
        assertEquals(20, single.size)
        assertTrue(single.all { it == 0.5f })

        // Upsample (< 20)
        val upsampled = resampleWaveformTo20Bars(listOf(0.1f, 0.9f))
        assertEquals(20, upsampled.size)
        assertTrue(upsampled.first() <= 0.15f)
        assertTrue(upsampled.last() >= 0.85f)

        // Downsample (> 20) with NaN / Infinity / out-of-range values
        val noisy = List(100) { idx ->
            when {
                idx % 10 == 0 -> Float.NaN
                idx % 15 == 0 -> Float.POSITIVE_INFINITY
                idx < 50 -> -0.5f
                else -> 2.5f
            }
        }
        val downsampled = resampleWaveformTo20Bars(noisy)
        assertEquals(20, downsampled.size)
        assertTrue(downsampled.all { it.isFinite() && it in 0.08f..1.0f })
        assertEquals(0.08f, downsampled.first())
        assertEquals(1.0f, downsampled.last())
    }

    @Test
    fun voiceAttachmentParsingAndDurationFormattingWork() {
        assertEquals("0:00", formatDurationSeconds(-1.0))
        assertEquals("0:09", formatDurationSeconds(9.2))
        assertEquals("1:05", formatDurationSeconds(65.0))
        assertEquals("12:34", formatDurationSeconds(754.0))

        val voiceJson = """[{
            "type": "voiceRecording",
            "asset_url": "https://cdn.stream-io-cdn.com/voice-1.m4a",
            "mime_type": "audio/mp4",
            "duration": 42.5,
            "waveform_data": [0.2, 0.5, 0.9, 0.4]
        }]"""
        val parsed = parseChatAttachments(voiceJson)
        assertEquals(1, parsed.size)
        val voice = parsed.first().voiceNote
        assertNotNull(voice)
        assertEquals("https://cdn.stream-io-cdn.com/voice-1.m4a", voice.assetUrl)
        assertEquals(42.5, voice.durationSeconds)
        assertEquals(20, voice.waveformData.size)
        assertEquals("audio/mp4", voice.mimeType)

        // Unsafe non-HTTPS voice URL must be rejected
        val unsafeVoice = """[{"type":"voiceRecording","asset_url":"http://evil.example/v.m4a","duration":5}]"""
        assertTrue(parseChatAttachments(unsafeVoice).isEmpty())
    }

    // ─── 4. Native Poll Parsing & Create-Poll JSON Builder ────────────────────

    @Test
    fun pollJsonParserAndConfigBuilderMatchStreamSchema() {
        val pollJson = """{
            "id": "poll-1",
            "name": "Next bottle?",
            "description": "",
            "voting_visibility": "public",
            "enforce_unique_vote": false,
            "max_votes_allowed": 2,
            "allow_user_suggested_options": true,
            "allow_answers": true,
            "is_closed": false,
            "vote_count": 3,
            "created_by_id": "u1",
            "options": [
                {"id": "opt-a", "text": "Cabernet"},
                {"id": "opt-b", "text": "Pinot Noir"},
                {"id": "opt-c", "text": "Malbec"}
            ],
            "vote_counts_by_option": {"opt-a": 2, "opt-b": 1},
            "own_votes": [
                {"id": "v1", "option_id": "opt-a", "user_id": "u1", "user_name": "Chris", "answer_text": ""},
                {"id": "v2", "option_id": "opt-b", "user_id": "u1", "user_name": "Chris", "answer_text": ""}
            ],
            "latest_answers": [
                {"id": "a1", "option_id": "", "user_id": "u2", "user_name": "Jordan", "answer_text": "Bring decanters!"}
            ]
        }"""
        val poll = parseChatPollJson(pollJson)
        assertNotNull(poll)
        assertEquals("poll-1", poll.id)
        assertEquals(3, poll.options.size)
        assertEquals(2, poll.ownOptionVotes.size)
        assertTrue(poll.hasReachedMaxVotes())
        assertFalse(poll.isAnonymous)
        assertEquals(1, poll.latestAnswers.size)
        assertEquals("Bring decanters!", poll.latestAnswers.first().answerText)

        // Builder check: multi-vote with maxVotesAllowed=2 & anonymous
        val built = buildCreatePollConfigJson(
            question = "Best pairing?",
            options = listOf("Brie", "Manchego"),
            allowMultipleVotes = true,
            maxVotesAllowed = 2,
            anonymousVoting = true,
            allowUserSuggestedOptions = false,
            allowAnswers = true,
        )
        val builtObj = JsonInstanceProvider.json.parseToJsonElement(built).jsonObject
        assertEquals("Best pairing?", builtObj["name"]?.jsonPrimitive?.content)
        assertEquals(2, builtObj["options"]?.jsonArray?.size)
        assertEquals(false, builtObj["enforce_unique_vote"]?.jsonPrimitive?.booleanOrNull)
        assertEquals(2, builtObj["max_votes_allowed"]?.jsonPrimitive?.intOrNull)
        assertEquals("anonymous", builtObj["voting_visibility"]?.jsonPrimitive?.content)
        assertEquals(false, builtObj["allow_user_suggested_options"]?.jsonPrimitive?.booleanOrNull)
        assertEquals(true, builtObj["allow_answers"]?.jsonPrimitive?.booleanOrNull)

        // Single-vote mode omits max_votes_allowed
        val singleBuilt = buildCreatePollConfigJson(
            question = "Friday or Saturday?",
            options = listOf("Fri", "Sat"),
            allowMultipleVotes = false,
            maxVotesAllowed = 3,
            anonymousVoting = false,
            allowUserSuggestedOptions = true,
            allowAnswers = false,
        )
        val singleObj = JsonInstanceProvider.json.parseToJsonElement(singleBuilt).jsonObject
        assertEquals(true, singleObj["enforce_unique_vote"]?.jsonPrimitive?.booleanOrNull)
        assertNull(singleObj["max_votes_allowed"])
        assertEquals("public", singleObj["voting_visibility"]?.jsonPrimitive?.content)
    }

    // ─── 5. Capabilities, Read States & Own Reactions JSON Parsers ────────────

    @Test
    fun capabilitiesReadStatesAndOwnReactionsParseSafely() {
        val caps = parseCapabilitiesJson("""["pin-message","send-message","pin-message"]""")
        assertEquals(setOf("pin-message", "send-message"), caps)
        assertTrue(parseCapabilitiesJson("bad-json").isEmpty())

        val reads = parseReadStatesJson(
            """[{"userId":"u2","userName":"Sam","userImage":"https://winedown.app/s.jpg","lastRead":"2026-12-10T12:00:00Z","lastReadMessageId":"m-9"}]""",
        )
        assertEquals(1, reads.size)
        assertEquals("u2", reads.first().userId)
        assertEquals("https://winedown.app/s.jpg", reads.first().userImage)
        assertEquals("2026-12-10T12:00:00Z", reads.first().lastReadIso)

        val own = parseOwnReactionsJson("""["cheers","wine_glass"]""")
        assertEquals(setOf("cheers", "wine_glass"), own)
    }

    // ─── 6. Emoji Catalog Search & Grapheme-Safe Backspace ───────────────────

    @Test
    fun emojiCatalogSearchAndGraphemeBackspaceHandleComplexClusters() {
        // Wine-focused search
        val wineHits = WdwEmojiCatalog.search("merlot")
        assertTrue(wineHits.any { it.emoji == "🍷" })
        val toastHits = WdwEmojiCatalog.search("toast")
        assertTrue(toastHits.any { it.emoji == "🥂" })
        assertTrue(WdwEmojiCatalog.search("   ").isEmpty())

        // Plain ASCII backspace
        assertEquals("hell" to 4, WdwEmojiCatalog.deleteLastGrapheme("hello", 5))

        // Surrogate-pair emoji (🍷)
        val withWine = "Hi 🍷"
        assertEquals("Hi " to 3, WdwEmojiCatalog.deleteLastGrapheme(withWine, withWine.length))

        // Variation selector emoji (❤️ = \u2764\uFE0F)
        val withHeart = "Love ❤️"
        assertEquals("Love " to 5, WdwEmojiCatalog.deleteLastGrapheme(withHeart, withHeart.length))

        // Skin-tone modifier emoji (👍🏽)
        val withTone = "Nice \uD83D\uDC4D\uD83C\uDFFD"
        assertEquals("Nice " to 5, WdwEmojiCatalog.deleteLastGrapheme(withTone, withTone.length))

        // ZWJ sequence (❤️‍🔥 = \u2764\uFE0F\u200D\uD83D\uDD25)
        val withFireHeart = "A \u2764\uFE0F\u200D\uD83D\uDD25!"
        val (afterFireHeart, cursorAfter) = WdwEmojiCatalog.deleteLastGrapheme(
            withFireHeart,
            withFireHeart.length - 1, // right before '!'
        )
        assertEquals("A !", afterFireHeart)
        assertEquals(2, cursorAfter)

        // Regional-indicator flag pair (🇺🇸 = \uD83C\uDDFA\uD83C\uDDF8)
        val withFlag = "Go \uD83C\uDDFA\uD83C\uDDF8"
        assertEquals("Go " to 3, WdwEmojiCatalog.deleteLastGrapheme(withFlag, withFlag.length))

        // Odd-length regional-indicator run (🇺🇸🇺): must delete ONLY trailing unpaired 🇺 first
        val oddFlags = "Hi \uD83C\uDDFA\uD83C\uDDF8\uD83C\uDDFA"
        val (afterOdd, oddCursor) = WdwEmojiCatalog.deleteLastGrapheme(oddFlags, oddFlags.length)
        assertEquals("Hi \uD83C\uDDFA\uD83C\uDDF8", afterOdd)
        assertEquals(7, oddCursor)
        assertEquals("Hi " to 3, WdwEmojiCatalog.deleteLastGrapheme(afterOdd, oddCursor))
    }

    // ─── 7. Adversarial Audit Regression Tests ───────────────────────────────

    @Test
    fun reactionCodecIsIdempotentAndIsolatesUnknownKeysFromSparkles() {
        // Canonical keys MUST remain canonical (never ASCII-hex-encoded!)
        assertEquals("cheers", WdwReactionCodec.resolveCanonicalSendKey("cheers"))
        assertEquals("like", WdwReactionCodec.resolveCanonicalSendKey("like"))
        assertEquals("thumbs_down", WdwReactionCodec.resolveCanonicalSendKey("thumbs_down"))
        assertEquals("cheers", WdwReactionCodec.resolveCanonicalSendKey("CHEErs"))

        // Legacy aliases canonicalize cleanly
        assertEquals("wine", WdwReactionCodec.resolveCanonicalSendKey("wine_glass"))
        assertEquals("like", WdwReactionCodec.resolveCanonicalSendKey("+1"))
        assertEquals("thumbs_down", WdwReactionCodec.resolveCanonicalSendKey("-1"))
        assertEquals("love", WdwReactionCodec.resolveCanonicalSendKey("heart"))

        // Existing emoji_<hex> keys canonicalize if canonical, else normalize lowercase without double-encoding
        assertEquals("wine", WdwReactionCodec.resolveCanonicalSendKey("emoji_1f377"))
        assertEquals("emoji_1f347", WdwReactionCodec.resolveCanonicalSendKey("emoji_1f347"))
        assertEquals("emoji_1f347", WdwReactionCodec.resolveCanonicalSendKey("EMOJI-1F347"))

        // Pure ASCII, C0/C1 control, BiDi override, and signed hex tokens MUST be rejected
        assertNull(WdwReactionCodec.encodeCustomEmoji("cheers"))
        assertNull(WdwReactionCodec.encodeCustomEmoji("abc123"))
        assertNull(WdwReactionCodec.decodeCustomEmoji("emoji_202e"))
        assertNull(WdwReactionCodec.decodeCustomEmoji("emoji_2066"))
        assertNull(WdwReactionCodec.decodeCustomEmoji("emoji_0a"))
        assertNull(WdwReactionCodec.decodeCustomEmoji("emoji_7f"))
        assertNull(WdwReactionCodec.decodeCustomEmoji("emoji_85"))
        assertNull(WdwReactionCodec.decodeCustomEmoji("emoji_+1f347"))
        assertNull(WdwReactionCodec.decodeCustomEmoji("emoji_-1f347"))
        assertNull(WdwReactionCodec.resolveCanonicalSendKey("emoji_202e"))
        assertNull(WdwReactionCodec.resolveCanonicalSendKey("emoji_+1f347"))

        // Unknown reaction keys MUST NOT collide with canonical "sparkles" (✨)
        assertNull(WdwReactionCodec.matchingOwnReactionType("sparkles", listOf("unknown_token_xyz")))
        assertNull(WdwReactionCodec.matchingOwnReactionType("unknown_token_xyz", listOf("sparkles")))
        assertEquals(
            "unknown_token_xyz",
            WdwReactionCodec.matchingOwnReactionType("unknown_token_xyz", listOf("unknown_token_xyz")),
        )
        val merged = WdwReactionCodec.mergeDisplayReactions(
            WdwReactionCodec.parseReactionsJson(
                """{"sparkles":{"count":2,"own":true},"unknown_token_xyz":{"count":1,"own":false}}""",
            ),
        )
        assertEquals(2, merged.size, "Unknown reaction key must not merge into canonical sparkles")
    }

    @Test
    fun strictHttpsValidationRejectsUserinfoBackslashLoopbackAndExtractsHost() {
        assertFalse(isSafeChatHttpsUrl("https://winedown.app@evil.com/x.png"))
        assertFalse(isSafeChatHttpsUrl("https://evil.com\\@winedown.app/x.png"))
        assertFalse(isSafeChatHttpsUrl("https://127.0.0.1/secret"))
        assertFalse(isSafeChatHttpsUrl("https://0.0.0.0/secret"))
        assertFalse(isSafeChatHttpsUrl("https://sub.localhost/secret"))
        assertFalse(isSafeChatHttpsUrl("https://example..com/x"))
        assertFalse(isSafeChatHttpsUrl("https://example.com/\u202Espoof"))
        assertFalse(isSafeChatHttpsUrl("https://example.com:99999/x"))

        assertEquals("winedown.app", extractSafeHttpsHost("https://www.WineDown.app/events?id=1"))
        assertEquals("cdn.stream-io-cdn.com", extractSafeHttpsHost("https://cdn.stream-io-cdn.com:443/a.jpg"))
        assertEquals("", extractSafeHttpsHost("https://winedown.app@evil.com/x"))
        assertEquals("", extractSafeHttpsHost("http://winedown.app/x"))
    }
}
