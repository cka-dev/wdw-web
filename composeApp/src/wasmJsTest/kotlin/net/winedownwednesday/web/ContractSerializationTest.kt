package net.winedownwednesday.web

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import net.winedownwednesday.web.data.Event
import net.winedownwednesday.web.data.EventType
import net.winedownwednesday.web.data.MediaItem
import net.winedownwednesday.web.data.MediaType
import net.winedownwednesday.web.data.MembershipType
import net.winedownwednesday.web.data.Wine
import net.winedownwednesday.web.data.models.BlogPost
import net.winedownwednesday.web.data.models.ChangePasswordRequest
import net.winedownwednesday.web.data.models.ContentBlock
import net.winedownwednesday.web.data.models.DeletePasskeyResponse
import net.winedownwednesday.web.data.models.InitialDataResponse
import net.winedownwednesday.web.data.models.PasskeysResponse
import net.winedownwednesday.web.data.models.RegistrationOptionsRequest
import net.winedownwednesday.web.data.models.NotificationPreferences
import net.winedownwednesday.web.data.models.PasskeyInfo
import net.winedownwednesday.web.data.models.RSVPRequest
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.data.network.JsonInstanceProvider
import net.winedownwednesday.web.viewmodels.MessagingViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ContractSerializationTest {

    private val json = JsonInstanceProvider.json

    @Test
    fun eventDecodesLongIdVideoMediaRsvpDeadlineAndUnknownEventType() {
        val raw = """
            {
              "id": 1765432109876,
              "name": "Holiday Tasting Gala",
              "date": "2026-12-16",
              "time": "7:30 PM",
              "eventType": "FUTURE_UNKNOWN_EVENT_TYPE",
              "description": "Annual sparkling celebration",
              "imageUrl": "https://storage.googleapis.com/wdw/event.webp",
              "location": "Atlanta, GA",
              "rsvpDeadline": "2026-12-14",
              "futureBackendField": "ignored-safely",
              "gallery": [
                {
                  "id": 1765432109999,
                  "type": "VIDEO",
                  "thumbnailUrl": "https://storage.googleapis.com/wdw/thumb.webp",
                  "contentUrl": "https://storage.googleapis.com/wdw/recap.mp4"
                },
                {
                  "id": 1765432110000,
                  "type": "THREE_D_MODEL",
                  "contentUrl": "https://storage.googleapis.com/wdw/other.bin"
                }
              ]
            }
        """.trimIndent()

        val decoded = json.decodeFromString<Event>(raw)

        assertEquals(1765432109876L, decoded.id)
        assertEquals("Holiday Tasting Gala", decoded.name)
        assertEquals(EventType.OTHER, decoded.eventType)
        assertEquals("2026-12-14", decoded.rsvpDeadline)
        assertNull(decoded.timezone)
        assertEquals(2, decoded.gallery.size)
        assertEquals(MediaType.VIDEO, decoded.gallery[0].type)
        assertEquals(1765432109999L, decoded.gallery[0].id)
        assertEquals(MediaType.UNKNOWN, decoded.gallery[1].type)

        // Round-trip preserves Long ID, MediaType.VIDEO, and rsvpDeadline
        val reEncoded = json.encodeToString(decoded)
        val roundTripped = json.decodeFromString<Event>(reEncoded)
        assertEquals(decoded, roundTripped)
    }

    @Test
    fun eventDecodesOptionalTimezoneWithBackwardCompatibleDefault() {
        val withTimezoneRaw = """
            {
              "id": 1765432200001,
              "name": "Napa Valley Harvest Dinner",
              "date": "2026-09-18",
              "time": "7:00 PM",
              "location": "Napa, CA",
              "timezone": "America/Los_Angeles"
            }
        """.trimIndent()
        val withTz = json.decodeFromString<Event>(withTimezoneRaw)
        assertEquals("America/Los_Angeles", withTz.timezone)
        assertEquals(withTz, json.decodeFromString<Event>(json.encodeToString(withTz)))

        val omittedTimezoneRaw = """
            {
              "id": 1765432200002,
              "name": "Atlanta Rooftop Pour",
              "date": "2026-09-25",
              "time": "8:00 PM",
              "location": "Atlanta, GA"
            }
        """.trimIndent()
        val omittedTz = json.decodeFromString<Event>(omittedTimezoneRaw)
        assertNull(omittedTz.timezone)

        val nullTimezoneRaw = """
            {
              "id": 1765432200003,
              "name": "Midtown Mixer",
              "date": "2026-10-02",
              "timezone": null
            }
        """.trimIndent()
        val nullTz = json.decodeFromString<Event>(nullTimezoneRaw)
        assertNull(nullTz.timezone)
    }

    @Test
    fun wineDecodesNonVintageAndNumericYearStrings() {
        val nvRaw = """
            {
              "id": 1765000000101,
              "name": "Veuve Clicquot Brut Yellow Label",
              "type": "Sparkling",
              "year": "NV",
              "country": "France",
              "region": "Champagne",
              "imageUrl": "https://storage.googleapis.com/wdw/veuve.webp",
              "technicalDetails": "12% ABV",
              "averageRating": 4.75,
              "reviewCount": 12
            }
        """.trimIndent()
        val vintageRaw = """
            {
              "id": 1765000000102,
              "name": "Caymus Napa Valley Cabernet",
              "type": "Red",
              "year": "2024",
              "country": "USA",
              "region": "Napa Valley",
              "imageUrl": "https://storage.googleapis.com/wdw/caymus.webp",
              "technicalDetails": "14.6% ABV",
              "whyWeLovedIt": "Velvety tannins and dark fruit"
            }
        """.trimIndent()

        val nvWine = json.decodeFromString<Wine>(nvRaw)
        val vintageWine = json.decodeFromString<Wine>(vintageRaw)

        assertEquals(1765000000101L, nvWine.id)
        assertEquals("NV", nvWine.year)
        assertNull(nvWine.whyWeLovedIt)
        assertEquals(4.75, nvWine.averageRating)
        assertEquals(12, nvWine.reviewCount)

        assertEquals(1765000000102L, vintageWine.id)
        assertEquals("2024", vintageWine.year)
        assertEquals("Velvety tannins and dark fruit", vintageWine.whyWeLovedIt)
        assertEquals(0.0, vintageWine.averageRating)
        assertEquals(0, vintageWine.reviewCount)

        assertEquals(nvWine, json.decodeFromString<Wine>(json.encodeToString(nvWine)))
        assertEquals(vintageWine, json.decodeFromString<Wine>(json.encodeToString(vintageWine)))
    }

    @Test
    fun userProfileDataRoundTripsRemoveProfileImageAndComputesOnboardingComplete() {
        val raw = """
            {
              "name": "Jordan Blake",
              "email": "jordan@example.com",
              "phone": "4045551234",
              "profileImageUrl": null,
              "removeProfileImage": true,
              "isVerified": true,
              "isMember": true,
              "hasPassword": true,
              "hasPasskey": true,
              "passkeyCount": 2,
              "passkeys": [
                {
                  "id": "cred_abc",
                  "label": "MacBook Pro",
                  "platform": "web",
                  "createdAt": "2026-10-01T12:00:00Z"
                }
              ],
              "eventRsvps": {
                "1765432109876": {
                  "eventId": 1765432109876,
                  "firstName": "Jordan",
                  "lastName": "Blake",
                  "email": "jordan@example.com",
                  "phoneNumber": "4045551234",
                  "allowUpdates": true,
                  "guestsCount": 1
                }
              },
              "notificationPreferences": {
                "eventReminders": true,
                "chatMessages": false,
                "communityUpdates": true,
                "rsvpConfirmations": true,
                "marketing": false
              }
            }
        """.trimIndent()

        val profile = json.decodeFromString<UserProfileData>(raw)

        assertEquals(true, profile.removeProfileImage)
        assertNull(profile.isOnboardingComplete)
        assertTrue(profile.isEffectivelyOnboardingComplete)
        assertEquals(1, profile.passkeys.size)
        assertEquals(PasskeyInfo("cred_abc", "MacBook Pro", "web", "2026-10-01T12:00:00Z", null), profile.passkeys[0])
        val rsvp = profile.eventRsvps?.get(1765432109876L)
        assertNotNull(rsvp)
        assertEquals(
            RSVPRequest(1765432109876L, "Jordan", "Blake", "jordan@example.com", "4045551234", true, 1),
            rsvp
        )
        assertEquals(
            NotificationPreferences(
                eventReminders = true,
                chatMessages = false,
                communityUpdates = true,
                rsvpConfirmations = true,
                marketing = false
            ),
            profile.notificationPreferences
        )

        // Missing email or unverified marks onboarding incomplete (while omitted JSON field stays null)
        assertFalse(profile.copy(email = null).isEffectivelyOnboardingComplete)
        assertFalse(profile.copy(email = "   ").isEffectivelyOnboardingComplete)
        assertFalse(profile.copy(phone = "").isEffectivelyOnboardingComplete)
        assertFalse(profile.copy(isVerified = false).isEffectivelyOnboardingComplete)
        assertTrue(profile.copy(isOnboardingComplete = true, isVerified = false).isEffectivelyOnboardingComplete)
        assertFalse(profile.copy(isOnboardingComplete = false, isVerified = true).isEffectivelyOnboardingComplete)

        // Round-trip keeps removeProfileImage=true in serialized JSON
        val serialized = json.encodeToString(profile)
        val parsedObj = json.parseToJsonElement(serialized).jsonObject
        assertEquals("true", parsedObj["removeProfileImage"]?.jsonPrimitive?.content)
        val roundTripped = json.decodeFromString<UserProfileData>(serialized)
        assertEquals(true, roundTripped.removeProfileImage)
        assertEquals(profile.email, roundTripped.email)
    }

    @Test
    fun blogPostDecodesCodeBlockAndFallsBackOnUnknownBlockType() {
        val raw = """
            {
              "id": "post-2026-12",
              "title": "Decanting Vintage Bordeaux",
              "slug": "decanting-vintage-bordeaux",
              "summary": "How long to decant older bottles.",
              "author": "WDW Editorial",
              "status": "published",
              "tags": ["bordeaux", "tips"],
              "content": [
                { "type": "heading", "level": 2, "text": "Timing Guide" },
                { "type": "paragraph", "text": "Give young tannins room to breathe." },
                { "type": "code", "code": "decantMinutes = 90", "language": "kotlin" },
                { "type": "list", "ordered": true, "items": ["Stand upright", "Pour slowly"] },
                { "type": "divider" },
                { "type": "callout_v2", "text": "New CMS block not yet in client", "tone": "info" }
              ]
            }
        """.trimIndent()

        val post = json.decodeFromString<BlogPost>(raw)

        assertEquals("post-2026-12", post.id)
        assertEquals(6, post.content.size)
        val heading = assertIs<ContentBlock.Heading>(post.content[0])
        assertEquals(2, heading.level)
        assertEquals("Timing Guide", heading.text)

        val paragraph = assertIs<ContentBlock.Paragraph>(post.content[1])
        assertEquals("Give young tannins room to breathe.", paragraph.text)

        val codeBlock = assertIs<ContentBlock.Code>(post.content[2])
        assertEquals("decantMinutes = 90", codeBlock.code)
        assertEquals("kotlin", codeBlock.language)

        val listBlock = assertIs<ContentBlock.ListBlock>(post.content[3])
        assertTrue(listBlock.ordered)
        assertEquals(listOf("Stand upright", "Pour slowly"), listBlock.items)

        assertIs<ContentBlock.Divider>(post.content[4])

        val unknown = assertIs<ContentBlock.Unknown>(post.content[5])
        assertEquals("callout_v2", unknown.type)
        assertEquals("New CMS block not yet in client", unknown.text)
    }

    @Test
    fun changePasswordRequestSerializesOldPasswordFieldName() {
        val request = ChangePasswordRequest(
            email = "member@winedown.app",
            oldPassword = "CurrentSecret1!",
            newPassword = "UpdatedSecret2@"
        )

        val serialized = json.encodeToString(request)
        val obj = json.parseToJsonElement(serialized).jsonObject

        assertEquals("member@winedown.app", obj["email"]?.jsonPrimitive?.content)
        assertEquals("CurrentSecret1!", obj["oldPassword"]?.jsonPrimitive?.content)
        assertEquals("UpdatedSecret2@", obj["newPassword"]?.jsonPrimitive?.content)
        assertNull(obj["currentPassword"])

        val roundTripped = json.decodeFromString<ChangePasswordRequest>(serialized)
        assertEquals(request, roundTripped)
    }

    @Test
    fun catchUpSummaryDecodesNestedAndPartialPayloads() {
        val wrappedPayload = """
            {
              "summary": {
                "key_topics": ["Holiday Tasting RSVP", "Sparkling picks"],
                "decisions": ["Meet at 7 PM"],
                "mentions_of_you": ["@Jordan can you bring glasses?"],
                "vibe": "Festive and excited"
              }
            }
        """.trimIndent()

        val root = json.parseToJsonElement(wrappedPayload)
        val summaryElement = (root as? JsonObject)?.get("summary") as? JsonObject ?: root
        val summary = json.decodeFromJsonElement(
            MessagingViewModel.CatchUpSummary.serializer(),
            summaryElement
        )

        assertEquals(listOf("Holiday Tasting RSVP", "Sparkling picks"), summary.key_topics)
        assertEquals(listOf("Meet at 7 PM"), summary.decisions)
        assertEquals(listOf("@Jordan can you bring glasses?"), summary.mentions_of_you)
        assertEquals(emptyList(), summary.action_items)
        assertEquals("Festive and excited", summary.vibe)

        // Minimal payload with all fields omitted uses defaults
        val emptySummary = json.decodeFromString<MessagingViewModel.CatchUpSummary>("{}")
        assertEquals(emptyList(), emptySummary.key_topics)
        assertEquals(emptyList(), emptySummary.decisions)
        assertEquals(emptyList(), emptySummary.mentions_of_you)
        assertEquals(emptyList(), emptySummary.action_items)
        assertEquals("", emptySummary.vibe)
    }

    @Test
    fun initialDataResponseHandlesOptionalFieldsLegacySpotlightAndServerOnlyFlags() {
        // Empty payload uses safe defaults
        val empty = json.decodeFromString<InitialDataResponse>("{}")
        assertEquals(emptyList(), empty.members)
        assertEquals(emptyList(), empty.events)
        assertEquals(emptyList(), empty.memberSpotlight)
        assertNull(empty.whatsNew)
        assertNull(empty.eventPromo)
        assertFalse(empty.featureFlags.chatTimestamps)
        assertFalse(empty.featureFlags.eventPromo)
        assertFalse(empty.featureFlags.mentionAll)

        // Legacy single-object memberSpotlight + server-only / retired client flags ignored safely
        val legacyPayload = """
            {
              "memberSpotlight": {
                "id": 1765432100001,
                "name": "Maya Lin",
                "memberType": "LEADER",
                "isEmeritus": false
              },
              "featureFlags": {
                "vinoWelcomePosts": true,
                "deleteDmConversations": true,
                "mentionsAutocomplete": true,
                "memberInfoGating": true,
                "cancelRsvp": true,
                "rsvpCancellation": true,
                "notificationPreferences": true,
                "passkeyEnhancements": true,
                "autoPasskeyPrompt": true,
                "eventPromo": true,
                "chatTimestamps": true,
                "futureUnrecognizedFlag": true
              },
              "eventPromo": {
                "eventId": 1765432109876,
                "tagline": "Reserve your seat",
                "eventName": "December Tasting"
              }
            }
        """.trimIndent()

        val decoded = json.decodeFromString<InitialDataResponse>(legacyPayload)
        assertEquals(1, decoded.memberSpotlight.size)
        assertEquals("Maya Lin", decoded.memberSpotlight[0].name)
        assertEquals(MembershipType.LEADER, decoded.memberSpotlight[0].memberType)
        assertTrue(decoded.featureFlags.eventPromo)
        assertTrue(decoded.featureFlags.chatTimestamps)
        assertEquals(1765432109876L, decoded.eventPromo?.eventId)
        assertEquals("RSVP Now", decoded.eventPromo?.ctaText)

        // Null memberSpotlight decodes to empty list
        val nullSpotlight = json.decodeFromString<InitialDataResponse>("""{"memberSpotlight": null}""")
        assertEquals(emptyList(), nullSpotlight.memberSpotlight)
    }

    @Test
    fun mediaItemDefaultsOnMinimalObject() {
        val item = json.decodeFromString<MediaItem>("{}")
        assertEquals(0L, item.id)
        assertEquals(MediaType.UNKNOWN, item.type)
        assertNull(item.thumbnailUrl)
        assertNull(item.contentUrl)
    }

    @Test
    fun registrationOptionsRequestIncludesWebPlatformAndPasskeySignalFieldsAreOptional() {
        val encoded = json.encodeToString(
            RegistrationOptionsRequest.serializer(),
            RegistrationOptionsRequest(email = "alice@winedown.app"),
        )
        assertTrue(encoded.contains(""""email":"alice@winedown.app""""))
        assertTrue(encoded.contains(""""platform":"web""""))

        // Legacy server responses without Signal API metadata decode cleanly
        val legacyList = json.decodeFromString<PasskeysResponse>(
            """{"passkeys":[],"passkeyCount":0}"""
        )
        assertNull(legacyList.rpId)
        assertNull(legacyList.passkeyUserId)

        val legacyDelete = json.decodeFromString<DeletePasskeyResponse>(
            """{"success":true,"passkeyCount":1}"""
        )
        assertTrue(legacyDelete.success)
        assertNull(legacyDelete.rpId)
        assertNull(legacyDelete.passkeyUserId)
        assertNull(legacyDelete.acceptedCredentialIds)

        // New server responses with Signal API metadata decode cleanly
        val signalDelete = json.decodeFromString<DeletePasskeyResponse>(
            """
            {
              "success": true,
              "passkeyCount": 1,
              "rpId": "winedownwednesday.net",
              "passkeyUserId": "abc123",
              "acceptedCredentialIds": ["cred-2"]
            }
            """.trimIndent()
        )
        assertEquals("winedownwednesday.net", signalDelete.rpId)
        assertEquals("abc123", signalDelete.passkeyUserId)
        assertEquals(listOf("cred-2"), signalDelete.acceptedCredentialIds)
    }
}
