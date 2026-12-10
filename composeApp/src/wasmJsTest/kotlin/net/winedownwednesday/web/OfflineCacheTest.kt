package net.winedownwednesday.web

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import net.winedownwednesday.web.data.cache.CacheEnvelope
import net.winedownwednesday.web.data.cache.CachedEntry
import net.winedownwednesday.web.data.cache.LocalCacheStore
import net.winedownwednesday.web.data.models.BlogPost
import net.winedownwednesday.web.data.models.ContentBlock
import net.winedownwednesday.web.data.models.InitialDataResponse
import net.winedownwednesday.web.data.models.RSVPRequest
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.data.network.ApiResult
import net.winedownwednesday.web.data.network.JsonInstanceProvider
import net.winedownwednesday.web.data.network.NetworkMonitor
import net.winedownwednesday.web.data.network.shouldAcceptEarly304
import net.winedownwednesday.web.data.network.shouldConsumeEarlyInitialData
import net.winedownwednesday.web.data.repositories.BlockedUsersState
import net.winedownwednesday.web.data.repositories.clearBlockedUsersState
import net.winedownwednesday.web.data.repositories.mergeCompactBlogPosts
import net.winedownwednesday.web.data.repositories.nextBlockedUsersOnBlock
import net.winedownwednesday.web.data.repositories.nextBlockedUsersOnUnblock
import net.winedownwednesday.web.data.repositories.reduceBlockedUsersFetch
import net.winedownwednesday.web.viewmodels.applyTargetedRsvpRollback
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OfflineCacheTest {

    private val json = JsonInstanceProvider.json

    @Test
    fun cacheEnvelopeRoundTripsWithEtagAndTimestamp() {
        val envelope = CacheEnvelope(
            key = "initial_data_v1",
            value = """{"events":[],"wines":[]}""",
            etag = """W/"abc12345"""",
            savedAt = 1_765_000_000_000L,
        )
        val encoded = json.encodeToString(envelope)
        val decoded = json.decodeFromString<CacheEnvelope>(encoded)
        assertEquals(envelope, decoded)
    }

    @Test
    fun cachedEntryStalenessRespectsWindow() {
        val now = 1_765_000_300_000L
        val fresh = CachedEntry(data = "ok", etag = null, savedAtMs = now - 60_000L)
        val stale = CachedEntry(data = "ok", etag = null, savedAtMs = now - 600_000L)
        val zeroTs = CachedEntry(data = "ok", etag = null, savedAtMs = 0L)

        assertFalse(fresh.isStale(maxAgeMs = 300_000L, nowMs = now))
        assertTrue(stale.isStale(maxAgeMs = 300_000L, nowMs = now))
        assertTrue(zeroTs.isStale(maxAgeMs = 300_000L, nowMs = now))
    }

    @Test
    fun compactInitialDataWithoutBlogContentOrEventRsvpsDeserializesCleanly() {
        val compactJson = """
            {
              "members": [],
              "events": [
                {
                  "id": 1715000000000,
                  "name": "Autumn Tasting",
                  "date": "2026-10-15",
                  "time": "7:00 PM",
                  "location": "Atlanta",
                  "description": "Fall pours"
                }
              ],
              "episodes": [],
              "wines": [],
              "aboutItems": [],
              "memberSpotlight": [],
              "blogPosts": {
                "posts": [
                  {
                    "id": "post-1",
                    "title": "Pinot Noir Guide",
                    "slug": "pinot-noir-guide",
                    "summary": "A quick look at Burgundy and Willamette.",
                    "coverImageUrl": "",
                    "author": "WDW",
                    "tags": ["pinot"],
                    "status": "published"
                  }
                ],
                "hasMore": false
              },
              "featureFlags": { "whatsNew": true }
            }
        """.trimIndent()

        val parsed = json.decodeFromString<InitialDataResponse>(compactJson)
        assertEquals(1, parsed.events.size)
        assertEquals(1715000000000L, parsed.events.first().id)
        val post: BlogPost? = parsed.blogPosts?.posts?.firstOrNull()
        assertEquals("post-1", post?.id)
        assertEquals(emptyList(), post?.content)
        assertTrue(parsed.featureFlags.whatsNew)
    }

    @Test
    fun decodeInitialDataEnvelopeRejectsNullBlankAndCorruptPayloads() {
        assertNull(LocalCacheStore.decodeInitialDataEnvelope(null))
        assertNull(
            LocalCacheStore.decodeInitialDataEnvelope(
                CacheEnvelope(key = LocalCacheStore.KEY_INITIAL_DATA, value = "", etag = "W/\"1\"")
            )
        )
        assertNull(
            LocalCacheStore.decodeInitialDataEnvelope(
                CacheEnvelope(key = LocalCacheStore.KEY_INITIAL_DATA, value = "{not-json", etag = "W/\"1\"")
            )
        )

        val valid = LocalCacheStore.decodeInitialDataEnvelope(
            CacheEnvelope(
                key = LocalCacheStore.KEY_INITIAL_DATA,
                value = """{"events":[],"wines":[]}""",
                etag = """W/"valid"""",
                savedAt = 1_765_000_000_000L,
            )
        )
        assertNotNull(valid)
        assertEquals("""W/"valid"""", valid.etag)
        assertEquals(1_765_000_000_000L, valid.savedAtMs)
    }

    @Test
    fun earlyInitialData304AndCompactModeGuards() {
        assertFalse(shouldAcceptEarly304(null))
        assertFalse(shouldAcceptEarly304(""))
        assertFalse(shouldAcceptEarly304("   "))
        assertTrue(shouldAcceptEarly304("""W/"abc123""""))

        // P3-SHELL-02: reject mismatched early ETag even when both are non-blank
        assertFalse(shouldAcceptEarly304(ifNoneMatch = """W/"e1"""", earlyEtag = """W/"e2""""))
        assertTrue(shouldAcceptEarly304(ifNoneMatch = """W/"e1"""", earlyEtag = """W/"e1""""))
        assertFalse(shouldAcceptEarly304(ifNoneMatch = null, earlyEtag = """W/"e1""""))
        assertFalse(shouldAcceptEarly304(ifNoneMatch = "  ", earlyEtag = """W/"e1""""))

        assertTrue(shouldConsumeEarlyInitialData(useCompact = true))
        assertFalse(shouldConsumeEarlyInitialData(useCompact = false))
    }

    @Test
    fun localCacheStoreCatchesWasmJsExceptionWithoutCrashing() = runTest {
        withTestBridgeHarness {
            setMockCacheBridgeReject(true)
            try {
                assertNull(LocalCacheStore.loadInitialData())
                assertNull(LocalCacheStore.loadUserProfile("tester@winedown.app"))
                // Writes and removals also swallow JsException cleanly
                LocalCacheStore.saveBlogSummary("post-1", "Summary")
                LocalCacheStore.clearAllUserCaches()
                LocalCacheStore.removeKey("initial_data_v1")
            } finally {
                setMockCacheBridgeReject(false)
            }
        }
    }

    @Test
    fun mergeCompactBlogPostsPreservesFullContentOnlyWhenUpdatedAtIsNonBlankAndMatches() {
        val fullBlocks = listOf(ContentBlock.Paragraph("Full article text"))
        val existing = listOf(
            BlogPost(id = "p-match", title = "Match", updatedAt = "2026-10-01T12:00:00Z", content = fullBlocks),
            BlogPost(id = "p-stale", title = "Stale", updatedAt = "2026-10-01T12:00:00Z", content = fullBlocks),
            BlogPost(id = "p-legacy", title = "Legacy", updatedAt = "", content = fullBlocks),
        )
        val incomingCompact = listOf(
            BlogPost(id = "p-match", title = "Match", updatedAt = "2026-10-01T12:00:00Z", content = emptyList()),
            BlogPost(id = "p-stale", title = "Stale", updatedAt = "2026-10-02T12:00:00Z", content = emptyList()),
            BlogPost(id = "p-legacy", title = "Legacy", updatedAt = "", content = emptyList()),
            BlogPost(
                id = "p-full",
                title = "Full",
                updatedAt = "2026-10-03T00:00:00Z",
                content = listOf(ContentBlock.Paragraph("Fresh body")),
            ),
        )

        val merged = mergeCompactBlogPosts(existingPosts = existing, incomingPosts = incomingCompact)
        assertEquals(4, merged.size)
        assertEquals(fullBlocks, merged[0].content)
        assertEquals(emptyList(), merged[1].content)
        // Legacy blank updatedAt must NOT match "" == ""
        assertEquals(emptyList(), merged[2].content)
        assertEquals(listOf(ContentBlock.Paragraph("Fresh body")), merged[3].content)
    }

    @Test
    fun blockedUsersMutationsLeaveUnloadedCacheNullAndDeduplicateWhenLoaded() {
        // Unloaded (null) cache must stay null so next read fetches the full authoritative list
        assertNull(nextBlockedUsersOnBlock(current = null, target = "user-2"))
        assertNull(nextBlockedUsersOnUnblock(current = null, target = "user-2"))

        // Loaded cache appends without duplicates and removes cleanly
        val afterBlock = nextBlockedUsersOnBlock(current = listOf("user-1"), target = "user-2")
        assertEquals(listOf("user-1", "user-2"), afterBlock)

        val afterDupBlock = nextBlockedUsersOnBlock(current = afterBlock, target = "user-2")
        assertEquals(listOf("user-1", "user-2"), afterDupBlock)

        val afterUnblock = nextBlockedUsersOnUnblock(current = afterDupBlock, target = "user-1")
        assertEquals(listOf("user-2"), afterUnblock)
    }

    @Test
    fun blockedUsersFetchFailureKeepsLoadedFalseAndSetsErrorInsteadOfFalseEmpty() {
        val initial = BlockedUsersState()
        assertNull(initial.users)
        assertFalse(initial.loaded)
        assertNull(initial.error)

        // Offline failure on cold boot must NOT mark loaded = true or poison cache with emptyList()
        val afterOfflineFailure = reduceBlockedUsersFetch(
            current = initial,
            result = ApiResult.Error(""),
            isOnline = false,
        )
        assertNull(afterOfflineFailure.users)
        assertFalse(afterOfflineFailure.loaded)
        val offlineError = afterOfflineFailure.error
        assertNotNull(offlineError)
        assertTrue(offlineError.contains("offline", ignoreCase = true))

        // Online network/server failure must also keep loaded = false and preserve server error message
        val afterNetworkFailure = reduceBlockedUsersFetch(
            current = initial,
            result = ApiResult.Error("Service temporarily unavailable"),
            isOnline = true,
        )
        assertNull(afterNetworkFailure.users)
        assertFalse(afterNetworkFailure.loaded)
        assertEquals("Service temporarily unavailable", afterNetworkFailure.error)

        // Blank online error falls back to a non-blank user-facing error message
        val afterBlankFailure = reduceBlockedUsersFetch(
            current = initial,
            result = ApiResult.Error(""),
            isOnline = true,
        )
        assertNull(afterBlankFailure.users)
        assertFalse(afterBlankFailure.loaded)
        assertNotNull(afterBlankFailure.error)
        assertTrue(afterBlankFailure.error.orEmpty().isNotBlank())

        // Genuine empty list from server marks loaded = true and clears error
        val afterEmptySuccess = reduceBlockedUsersFetch(
            current = afterOfflineFailure,
            result = ApiResult.Success(emptyList()),
            isOnline = true,
        )
        assertEquals(emptyList(), afterEmptySuccess.users)
        assertTrue(afterEmptySuccess.loaded)
        assertNull(afterEmptySuccess.error)

        // Subsequent refresh failure preserves previously loaded blocked users while surfacing error
        val afterPopulatedSuccess = reduceBlockedUsersFetch(
            current = afterEmptySuccess,
            result = ApiResult.Success(listOf("user-a", "user-b")),
            isOnline = true,
        )
        assertEquals(listOf("user-a", "user-b"), afterPopulatedSuccess.users)
        assertTrue(afterPopulatedSuccess.loaded)
        assertNull(afterPopulatedSuccess.error)

        val afterRefreshError = reduceBlockedUsersFetch(
            current = afterPopulatedSuccess,
            result = ApiResult.Error("Timeout"),
            isOnline = true,
        )
        assertEquals(listOf("user-a", "user-b"), afterRefreshError.users)
        assertTrue(afterRefreshError.loaded)
        assertEquals("Timeout", afterRefreshError.error)

        // Clearing cache resets users, loaded, and error
        val cleared = clearBlockedUsersState()
        assertNull(cleared.users)
        assertFalse(cleared.loaded)
        assertNull(cleared.error)
    }

    @Test
    fun targetedRsvpRollbackPreservesConcurrentProfileAndOtherEventEdits() {
        val rsvpA = RSVPRequest(
            eventId = 100L,
            firstName = "Ada",
            lastName = "Lovelace",
            email = "ada@example.com",
            phoneNumber = "5551234567",
            allowUpdates = true,
            guestsCount = 1,
        )
        val rsvpB = rsvpA.copy(eventId = 200L, guestsCount = 2)
        val rsvpAModified = rsvpA.copy(guestsCount = 4)

        // Concurrent profile edit changed name AND added event 200 while event 100 failed
        val current = UserProfileData(
            name = "Ada Updated",
            email = "ada@example.com",
            eventRsvps = mapOf(100L to rsvpAModified, 200L to rsvpB),
        )

        // Rollback of new RSVP on event 100 (previousRsvp = null) removes ONLY 100
        val rolledBackNew = applyTargetedRsvpRollback(
            current = current,
            eventId = 100L,
            previousRsvp = null,
        )
        assertNotNull(rolledBackNew)
        assertEquals("Ada Updated", rolledBackNew.name)
        assertNull(rolledBackNew.eventRsvps?.get(100L))
        assertEquals(rsvpB, rolledBackNew.eventRsvps?.get(200L))

        // Rollback of modified RSVP on event 100 restores previousRsvp for 100 ONLY
        val rolledBackModified = applyTargetedRsvpRollback(
            current = current,
            eventId = 100L,
            previousRsvp = rsvpA,
        )
        assertNotNull(rolledBackModified)
        assertEquals("Ada Updated", rolledBackModified.name)
        assertEquals(rsvpA, rolledBackModified.eventRsvps?.get(100L))
        assertEquals(rsvpB, rolledBackModified.eventRsvps?.get(200L))
    }

    @Test
    fun networkMonitorFiresReconnectOnVisibleOnlyWhenTransitioningOfflineToOnline() {
        assertTrue(NetworkMonitor.shouldFireReconnectOnVisible(wasOnline = false, isNowOnline = true))
        assertFalse(NetworkMonitor.shouldFireReconnectOnVisible(wasOnline = true, isNowOnline = true))
        assertFalse(NetworkMonitor.shouldFireReconnectOnVisible(wasOnline = false, isNowOnline = false))
        assertFalse(NetworkMonitor.shouldFireReconnectOnVisible(wasOnline = true, isNowOnline = false))
    }
}
