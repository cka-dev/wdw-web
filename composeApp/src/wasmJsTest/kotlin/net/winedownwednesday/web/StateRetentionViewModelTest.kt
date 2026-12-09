package net.winedownwednesday.web

import kotlinx.browser.localStorage
import kotlinx.browser.window
import kotlinx.coroutines.test.runTest
import net.winedownwednesday.web.composables.Route
import net.winedownwednesday.web.composables.extractHashParam
import net.winedownwednesday.web.composables.getSeenWhatsNewVersion
import net.winedownwednesday.web.composables.isPromoSeen
import net.winedownwednesday.web.composables.markPromoSeen
import net.winedownwednesday.web.composables.markWhatsNewSeen
import net.winedownwednesday.web.composables.parseDateToUtcMillis
import net.winedownwednesday.web.composables.routeFromHash
import net.winedownwednesday.web.composables.shouldShowPromo
import net.winedownwednesday.web.data.Event
import net.winedownwednesday.web.data.Member
import net.winedownwednesday.web.data.MembershipType
import net.winedownwednesday.web.data.Wine
import net.winedownwednesday.web.data.cache.DraftStorage
import net.winedownwednesday.web.data.models.BlogPost
import net.winedownwednesday.web.data.models.ContentBlock
import net.winedownwednesday.web.data.models.NotificationPreferences
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.data.network.NetworkMonitor
import net.winedownwednesday.web.viewmodels.AuthPageViewModel
import net.winedownwednesday.web.viewmodels.BlogPageViewModel
import net.winedownwednesday.web.viewmodels.EventsPageViewModel
import net.winedownwednesday.web.viewmodels.LoginUIState
import net.winedownwednesday.web.viewmodels.MembersPageViewModel
import net.winedownwednesday.web.viewmodels.MessagingViewModel
import net.winedownwednesday.web.viewmodels.PodcastsPageViewModel
import net.winedownwednesday.web.viewmodels.RsvpFormDraft
import net.winedownwednesday.web.viewmodels.WinePageViewModel
import net.winedownwednesday.web.viewmodels.loadRsvpFormDraft
import net.winedownwednesday.web.viewmodels.rsvpDraftKey
import net.winedownwednesday.web.viewmodels.saveRsvpFormDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StateRetentionViewModelTest {

    // ── AppNavigation deep-link URL decoding & hash parsing (SHELL-04) ───

    @Test
    fun routeFromHashResolvesAllRoutesTrailingSlashesAndQueryParams() {
        assertEquals(Route.Home, routeFromHash(""))
        assertEquals(Route.Home, routeFromHash("#home"))
        assertEquals(Route.About, routeFromHash("#about/"))
        assertEquals(Route.Members, routeFromHash("#members?memberId=42"))
        assertEquals(Route.Podcasts, routeFromHash("#podcasts?podcastId=7"))
        assertEquals(Route.Events, routeFromHash("#events?eventId=99"))
        assertEquals(Route.Wines, routeFromHash("#wines?wineId=11"))
        assertEquals(Route.Login, routeFromHash("login"))
        assertEquals(Route.Profile, routeFromHash("#profile"))
        assertEquals(Route.Blog, routeFromHash("#blog?post=decanting%20101"))
        assertEquals(Route.Messaging, routeFromHash("#messaging?channel=wdw-community"))
        assertEquals(Route.Settings, routeFromHash("#settings"))
        assertEquals(Route.Home, routeFromHash("#nonexistent-route"))
    }

    @Test
    fun extractHashParamDecodesEncodedValuesAndHandlesChannelDeepLinks() {
        assertEquals(
            "wdw-community",
            extractHashParam("#messaging?channel=wdw-community", "channel"),
        )
        assertEquals(
            "dm:alice+bob/1",
            extractHashParam("#messaging?channel=dm%3Aalice%2Bbob%2F1", "channel"),
        )
        assertEquals(
            "Summer Pour 2026",
            extractHashParam("#blog?ref=push&post=Summer%20Pour%202026&utm=1", "post"),
        )
        assertNull(extractHashParam("#events", "eventId"))
        assertNull(extractHashParam("#events?eventId=", "eventId"))
        assertNull(extractHashParam("#events?eventId=%20%20", "eventId"))
        // Malformed percent sequence falls back safely without throwing
        assertEquals(
            "%E0%A4%A",
            extractHashParam("#blog?post=%E0%A4%A", "post"),
        )
    }

    // ── parseDateToUtcMillis (AUTH-19) ──────────────────────────────────

    @Test
    fun parseDateToUtcMillisParsesValidDatesAndRejectsInvalidOnes() {
        assertEquals(804816000000L, parseDateToUtcMillis("07/04/1995"))
        assertEquals(1709164800000L, parseDateToUtcMillis("02/29/2024"))
        assertEquals(978220800000L, parseDateToUtcMillis("12/31/2000"))

        assertNull(parseDateToUtcMillis(null))
        assertNull(parseDateToUtcMillis(""))
        assertNull(parseDateToUtcMillis("   "))
        assertNull(parseDateToUtcMillis("13/01/2000"))
        assertNull(parseDateToUtcMillis("00/10/2000"))
        assertNull(parseDateToUtcMillis("02/30/2024"))
        assertNull(parseDateToUtcMillis("1995-07-04"))
        assertNull(parseDateToUtcMillis("07/04/1800"))
    }

    // ── NetworkMonitor reconnectEpoch & unregister handles (SHELL-16) ───

    @Test
    fun networkMonitorIncrementsReconnectEpochAndSupportsUnregister() {
        NetworkMonitor.start()
        val initialEpoch = NetworkMonitor.reconnectEpoch.value
        var activeHits = 0
        var removedHits = 0

        val unregisterActive = NetworkMonitor.onReconnect { activeHits++ }
        val unregisterRemoved = NetworkMonitor.onReconnect { removedHits++ }
        unregisterRemoved()

        try {
            dispatchWindowEvent("offline")
            assertFalse(NetworkMonitor.isOnline.value)
            dispatchWindowEvent("online")
            assertTrue(NetworkMonitor.isOnline.value)
            assertEquals(initialEpoch + 1, NetworkMonitor.reconnectEpoch.value)
            assertEquals(1, activeHits)
            assertEquals(0, removedHits)
        } finally {
            unregisterActive()
            if (!NetworkMonitor.isOnline.value) {
                dispatchWindowEvent("online")
            }
        }
    }

    // ── EventPromoDialog & WhatsNewDialog user-scoped seen tracking ─────

    @Test
    fun whatsNewAndEventPromoSeenTrackingIsolatesUsersAndAnonymous() {
        val testVersion = "test-v99.9.9"
        val testEventId = 987654321L
        val futureEndDate = "2099-12-31"
        val userA = "Alice@Example.com"
        val userB = "Bob@Example.com"

        try {
            // WhatsNew isolation across userA, userB, and anonymous
            assertNull(getSeenWhatsNewVersion(userKey = userA))
            assertNull(getSeenWhatsNewVersion(userKey = userB))
            markWhatsNewSeen(testVersion, userKey = userA)
            assertEquals(testVersion, getSeenWhatsNewVersion(userKey = userA))
            assertEquals(testVersion, getSeenWhatsNewVersion(userKey = "alice@example.com"))
            assertNull(getSeenWhatsNewVersion(userKey = userB))
            assertNotEquals(testVersion, getSeenWhatsNewVersion(userKey = null))

            // EventPromo isolation: anonymous uses sessionStorage; signed-in uses per-user localStorage
            assertTrue(shouldShowPromo(testEventId, futureEndDate, userKey = null))
            assertTrue(shouldShowPromo(testEventId, futureEndDate, userKey = userA))
            assertTrue(shouldShowPromo(testEventId, futureEndDate, userKey = userB))

            markPromoSeen(testEventId, isUrgent = false, userKey = null)
            assertTrue(isPromoSeen(testEventId, userKey = null))
            assertFalse(shouldShowPromo(testEventId, futureEndDate, userKey = null))
            // Anonymous dismissal must NOT suppress authenticated users
            assertFalse(isPromoSeen(testEventId, userKey = userA))
            assertTrue(shouldShowPromo(testEventId, futureEndDate, userKey = userA))

            markPromoSeen(testEventId, isUrgent = false, userKey = userA)
            assertTrue(isPromoSeen(testEventId, userKey = userA))
            assertFalse(shouldShowPromo(testEventId, futureEndDate, userKey = userA))
            // User A dismissal must NOT suppress User B
            assertFalse(isPromoSeen(testEventId, userKey = userB))
            assertTrue(shouldShowPromo(testEventId, futureEndDate, userKey = userB))
        } finally {
            localStorage.removeItem("wdw_whats_new_seen_version_alice@example.com")
            localStorage.removeItem("wdw_whats_new_seen_version_bob@example.com")
            localStorage.removeItem("wdw_promo_seen_alice@example.com_$testEventId")
            localStorage.removeItem("wdw_promo_seen_bob@example.com_$testEventId")
            window.sessionStorage.removeItem("wdw_promo_seen_$testEventId")
        }
    }

    // ── AuthPageViewModel (AUTH-01, 02, 03, 05, 10, 11, 20) ─────────────

    @Test
    fun authViewModelSignInCompletesWithoutSelfCancellationOrAuthObserverRace() = runTest {
        withTestBridgeHarness {
            val email = "member@winedown.app"
            configureMockSignIn(
                email = email,
                fireNullOnObserve = true,
                signInDelayMs = 40,
            )
            setMockFetchRoute(
                pattern = "signInWithEmailPassword",
                body = """{"token":"custom-jwt-123"}""",
            )
            setMockFetchRoute(
                pattern = "fetchUserProfile",
                body = """{"name":"Jordan Blake","email":"$email","phone":"4045551234","isVerified":true,"hasPasskey":false,"passkeyCount":0}""",
            )

            val repo = createTestAppRepository()
            assertTrue(waitUntil { repo.initialLoadComplete.value })
            val vm = AuthPageViewModel(repo)
            assertTrue(waitUntil { vm.isAuthReady.value })
            val epochBefore = vm.sessionEpochFlow.value

            vm.signInWithEmailPassword(email, "Password123!")

            assertTrue(
                waitUntil(timeoutMs = 3000) { vm.uiState.value is LoginUIState.Authenticated },
                "Expected signInWithEmailPassword to reach Authenticated without self-cancellation; got ${vm.uiState.value}",
            )
            assertTrue(vm.sessionEpochFlow.value > epochBefore)
            assertEquals(email, vm.email.value)
            assertEquals("Jordan Blake", vm.profileData.value?.name)
            assertFalse(vm.isFetchingProfile.value)

            // Passkey promo: closePasskeyPromotion hides without persisting dismissal,
            // while dismissPasskeyPromotion persists per-user dismissal key.
            assertTrue(vm.showPasskeyPromotion.value)
            vm.closePasskeyPromotion()
            assertFalse(vm.showPasskeyPromotion.value)
            assertNull(localStorage.getItem("wdw_passkey_promo_dismissed:$email"))

            vm.dismissPasskeyPromotion()
            assertEquals("true", localStorage.getItem("wdw_passkey_promo_dismissed:$email"))
            assertNull(localStorage.getItem("wdw_passkey_promo_dismissed:other@winedown.app"))
            localStorage.removeItem("wdw_passkey_promo_dismissed:$email")
        }
    }

    @Test
    fun authViewModelLogoutBlocksStaleNotificationRollbackAndClearsDrafts() = runTest {
        withTestBridgeHarness {
            val email = "alice@winedown.app"
            configureMockSignIn(email = email, fireNullOnObserve = false, signInDelayMs = 0)
            setMockFetchRoute(
                pattern = "signInWithEmailPassword",
                body = """{"token":"tok-a"}""",
            )
            setMockFetchRoute(
                pattern = "fetchUserProfile",
                body = """{"name":"Alice","email":"$email","phone":"4045559999","isVerified":true,"notificationPreferences":{"eventReminders":true,"chatMessages":true,"communityUpdates":true,"rsvpConfirmations":true,"marketing":false}}""",
            )
            // Make updateUserProfile fail after a delay so logout races ahead of rollback
            setMockFetchRoute(
                pattern = "updateUserProfile",
                body = """{"error":"offline"}""",
                status = 500,
                delayMs = 150,
            )

            val repo = createTestAppRepository()
            assertTrue(waitUntil { repo.initialLoadComplete.value })
            val vm = AuthPageViewModel(repo)
            assertTrue(waitUntil { vm.isAuthReady.value })
            vm.signInWithEmailPassword(email, "Password123!")
            assertTrue(waitUntil { vm.uiState.value is LoginUIState.Authenticated })

            // Seed onboarding + edit drafts
            vm.startOnboardingIfNeeded(vm.profileData.value, email)
            vm.updateOnboardingDraft { it.copy(currentStep = "PHONE", name = "Alice Draft") }
            vm.beginProfileEdit(vm.profileData.value)
            vm.updateProfileEditDraft { it.copy(aboutMe = "Draft bio") }
            assertTrue(vm.isOnboardingInProgress.value)
            assertEquals("PHONE", vm.onboardingDraft.value.currentStep)
            assertEquals("Draft bio", vm.profileEditDraft.value.aboutMe)

            // Toggle notification preference (starts delayed failing save), then logout immediately
            vm.updateNotificationPreference("marketing", true)
            assertEquals(true, vm.profileData.value?.notificationPreferences?.marketing)

            val epochBeforeLogout = vm.sessionEpochFlow.value
            vm.logout()
            assertTrue(vm.sessionEpochFlow.value > epochBeforeLogout)
            assertNull(vm.profileData.value)
            assertFalse(vm.isOnboardingInProgress.value)
            assertEquals("WELCOME", vm.onboardingDraft.value.currentStep)
            assertFalse(vm.profileEditDraft.value.isEditing)
            assertEquals("", vm.profileEditDraft.value.aboutMe)

            // Wait past the delayed 500 response — User A's PII must NEVER be restored!
            realDelay(260)
            assertNull(vm.profileData.value)
            assertEquals(LoginUIState.Idle, vm.uiState.value)
        }
    }

    @Test
    fun authViewModelPreservesEmailOnSignInFailure() = runTest {
        withTestBridgeHarness {
            val email = "keepme@winedown.app"
            configureMockSignIn(email = email, fireNullOnObserve = false, signInDelayMs = 0)
            setMockFetchRoute(
                pattern = "signInWithEmailPassword",
                body = """{"error":"Invalid password"}""",
                status = 401,
            )
            val repo = createTestAppRepository()
            assertTrue(waitUntil { repo.initialLoadComplete.value })
            val vm = AuthPageViewModel(repo)
            assertTrue(waitUntil { vm.isAuthReady.value })

            vm.setEmail(email)
            vm.signInWithEmailPassword(email, "wrong")
            assertTrue(waitUntil { vm.uiState.value is LoginUIState.Error })
            assertEquals(email, vm.email.value)
        }
    }

    // ── WinePageViewModel (CONTENT-01, 02, 11, 21, 26) ──────────────────

    @Test
    fun wineViewModelClearsMyReviewOnCacheMissSyncsSelectedWineAndClearsUserState() = runTest {
        withTestBridgeHarness {
            setMockFirebaseUser("uid_wine", "taster@winedown.app")
            setMockFetchRoute(
                pattern = "getInitialData",
                body = """
                    {
                      "wines": [
                        {"id": 101, "name": "Wine A", "type": "Red", "year": "2020", "country": "USA", "region": "Napa", "imageUrl": "", "technicalDetails": "14%", "averageRating": 4.0, "reviewCount": 1},
                        {"id": 202, "name": "Wine B", "type": "White", "year": "2022", "country": "France", "region": "Loire", "imageUrl": "", "technicalDetails": "12%", "averageRating": 0.0, "reviewCount": 0}
                      ]
                    }
                """.trimIndent(),
            )
            setMockFetchRoute(
                pattern = "getWineReviews?wineId=101",
                body = """{"reviews":[],"hasMore":false}""",
            )
            setMockFetchRoute(
                pattern = "getWineReviews?wineId=202",
                body = """{"reviews":[],"hasMore":false}""",
            )
            setMockFetchRoute(
                pattern = "getMyWineReview?wineId=101",
                body = """{"wineId":101,"userEmail":"taster@winedown.app","userName":"Taster","rating":5,"reviewText":"Loved Wine A","createdAt":"2026-12-09T12:00:00Z","updatedAt":"2026-12-09T12:00:00Z"}""",
            )
            // Wine B takes longer and returns empty/404 -> must clear immediately on switch!
            setMockFetchRoute(
                pattern = "getMyWineReview?wineId=202",
                body = """{}""",
                status = 404,
                delayMs = 120,
            )

            val repo = createTestAppRepository()
            assertTrue(waitUntil { repo.wineList.value?.size == 2 })
            val vm = WinePageViewModel(repo)
            val wineA = repo.wineList.value?.first { it.id == 101L }
            val wineB = repo.wineList.value?.first { it.id == 202L }
            assertNotNull(wineA)
            assertNotNull(wineB)

            // Select Wine A -> myReview loads
            vm.setSelectedWine(wineA)
            assertTrue(waitUntil { vm.myReviewForSelectedWine.value?.reviewText == "Loved Wine A" })

            // Switch to Wine B -> myReview MUST clear immediately to null (no Wine A bleed!)
            vm.setSelectedWine(wineB)
            assertNull(vm.myReviewForSelectedWine.value)

            // SWR refresh updates selected Wine B metadata by ID
            setMockFetchRoute(
                pattern = "getInitialData",
                body = """
                    {
                      "wines": [
                        {"id": 101, "name": "Wine A", "type": "Red", "year": "2020", "country": "USA", "region": "Napa", "imageUrl": "", "technicalDetails": "14%", "averageRating": 4.0, "reviewCount": 1},
                        {"id": 202, "name": "Wine B Reserve", "type": "White", "year": "2022", "country": "France", "region": "Loire", "imageUrl": "", "technicalDetails": "12.5%", "averageRating": 4.8, "reviewCount": 5}
                      ]
                    }
                """.trimIndent(),
            )
            repo.refreshAll()
            assertTrue(waitUntil { vm.selectedWine.value?.name == "Wine B Reserve" })
            assertEquals(5, vm.selectedWine.value?.reviewCount)

            // Open drafts/modals, then clearUserState() -> all user-scoped drafts reset
            vm.openWriteReview(202L, null)
            vm.updateReviewDraftRating(4)
            vm.updateReviewDraftText("Crisp citrus")
            vm.openFlagReview(202L, "other@winedown.app")
            vm.openDeleteConfirm(202L)
            assertNotNull(vm.reviewDraft.value)
            assertNotNull(vm.flagDraft.value)
            assertEquals(202L, vm.deleteConfirmWineId.value)

            vm.clearUserState()
            assertNull(vm.myReviewForSelectedWine.value)
            assertNull(vm.reviewDraft.value)
            assertNull(vm.flagDraft.value)
            assertNull(vm.deleteConfirmWineId.value)
            assertTrue(vm.vinoRecommendations.value.isEmpty())
        }
    }

    // ── EventsPageViewModel (CONTENT-04, 12, 13, 20, 26) ────────────────

    @Test
    fun eventsViewModelHoistedModalsSyncOnRefreshAndClearOnLogout() = runTest {
        withTestBridgeHarness {
            setMockFetchRoute(
                pattern = "getInitialData",
                body = """
                    {
                      "events": [
                        {"id": 500, "name": "Spring Pour", "date": "2099-05-01", "time": "7:00 PM", "location": "Atlanta", "description": "Original"}
                      ]
                    }
                """.trimIndent(),
            )
            val repo = createTestAppRepository()
            assertTrue(waitUntil { repo.events.value?.size == 1 })
            val vm = EventsPageViewModel(repo)
            assertTrue(waitUntil { vm.allEvents.value?.size == 1 })
            val ev = vm.allEvents.value?.first()
            assertNotNull(ev)

            vm.setSelectedEvent(ev)
            vm.openGallery(2)
            vm.setShowDetailQrDialog(true)
            vm.setEventForRsvp(ev)
            vm.setEventForCancelRsvp(ev)
            vm.markCancellingEvent(500L, true)
            vm.showToast("RSVP saved!", isError = false)

            assertTrue(vm.galleryOpen.value)
            assertEquals(2, vm.galleryPageIndex.value)
            assertTrue(vm.showDetailQrDialog.value)
            assertEquals(500L, vm.eventForRsvp.value?.id)
            assertEquals(setOf(500L), vm.cancellingEventIds.value)
            val toastId = vm.toastMessage.value?.id
            assertNotNull(toastId)

            // SWR refresh syncs selectedEvent, eventForRsvp, and eventForCancelRsvp by ID
            setMockFetchRoute(
                pattern = "getInitialData",
                body = """
                    {
                      "events": [
                        {"id": 500, "name": "Spring Pour Updated", "date": "2099-05-01", "time": "7:30 PM", "location": "Midtown", "description": "Updated"}
                      ]
                    }
                """.trimIndent(),
            )
            repo.refreshAll()
            assertTrue(waitUntil { vm.selectedEvent.value?.name == "Spring Pour Updated" })
            assertEquals("Spring Pour Updated", vm.eventForRsvp.value?.name)
            assertEquals("Spring Pour Updated", vm.eventForCancelRsvp.value?.name)

            // Switching to a different event resets gallery & QR dialog
            val ev2 = Event(id = 501L, name = "Other", date = "2099-06-01", time = "6:00 PM", location = "ATL", description = "")
            vm.setSelectedEvent(ev2)
            assertFalse(vm.galleryOpen.value)
            assertEquals(0, vm.galleryPageIndex.value)
            assertFalse(vm.showDetailQrDialog.value)

            // Dismiss toast by ID
            vm.dismissToast(toastId)
            assertNull(vm.toastMessage.value)

            // clearUserState clears auth-gated RSVP/cancel state
            vm.clearUserState()
            assertNull(vm.eventForRsvp.value)
            assertNull(vm.eventForCancelRsvp.value)
            assertTrue(vm.cancellingEventIds.value.isEmpty())
            assertFalse(vm.isSubmittingRsvp.value)
            assertTrue(vm.vinoEventSuggestions.value.isEmpty())
        }
    }

    // ── BlogPageViewModel (CONTENT-06, 17) ──────────────────────────────

    @Test
    fun blogViewModelPreservesTldrOnSamePostResetsOnNewPostAndClearsUserState() = runTest {
        withTestBridgeHarness {
            val repo = createTestAppRepository()
            assertTrue(waitUntil { repo.initialLoadComplete.value })
            val vm = BlogPageViewModel(repo)
            val postA = BlogPost(
                id = "post-a",
                title = "Bordeaux Guide",
                content = listOf(ContentBlock.Paragraph("Full article content for testing.")),
            )
            val postB = BlogPost(
                id = "post-b",
                title = "Champagne Guide",
                content = listOf(ContentBlock.Paragraph("Another article body.")),
            )

            vm.selectPost(postA)
            vm.setShowTldr(true)
            assertTrue(vm.showTldr.value)

            // Re-selecting same post (e.g. tab return) keeps TL;DR expanded
            vm.selectPost(postA)
            assertTrue(vm.showTldr.value)

            // Switching to a different post collapses TL;DR
            vm.selectPost(postB)
            assertFalse(vm.showTldr.value)

            // clearUserState resets TL;DR, summaries, summarizing, and errors
            vm.setShowTldr(true)
            vm.clearUserState()
            assertFalse(vm.showTldr.value)
            assertTrue(vm.summaries.value.isEmpty())
            assertTrue(vm.summarizing.value.isEmpty())
            assertTrue(vm.summaryErrors.value.isEmpty())
        }
    }

    // ── MembersPageViewModel (SOCIAL-11, 17) ────────────────────────────

    @Test
    fun membersViewModelSyncsSelectedMemberOnRefreshAndClearsUserState() = runTest {
        withTestBridgeHarness {
            setMockFetchRoute(
                pattern = "getInitialData",
                body = """
                    {
                      "members": [
                        {"id": 77, "name": "Maya Lin", "memberType": "LEADER", "isEmeritus": false, "bio": "Old bio"}
                      ]
                    }
                """.trimIndent(),
            )
            val repo = createTestAppRepository()
            assertTrue(waitUntil { repo.members.value.size == 1 })
            val vm = MembersPageViewModel(repo)
            assertTrue(waitUntil { vm.allMemberSections.value.isNotEmpty() })

            val initialMember = Member(id = 77L, name = "Maya Lin", memberType = MembershipType.LEADER)
            vm.setSelectedMember(initialMember)
            vm.setSearchQuery("Maya")
            vm.setPendingMemberId(77L)

            // SWR refresh updates selected member by ID
            setMockFetchRoute(
                pattern = "getInitialData",
                body = """
                    {
                      "members": [
                        {"id": 77, "name": "Maya Lin-Updated", "memberType": "LEADER", "isEmeritus": false, "bio": "Fresh bio"}
                      ]
                    }
                """.trimIndent(),
            )
            repo.refreshAll()
            assertTrue(waitUntil { vm.selectedMember.value?.name == "Maya Lin-Updated" })

            vm.clearUserState()
            assertEquals("", vm.searchQuery.value)
            assertNull(vm.selectedMember.value)
            assertNull(vm.pendingMemberId.value)
        }
    }

    // ── MessagingViewModel (SOCIAL-01, 02, 03, 06, 07, 15, SHELL-04) ────

    @Test
    fun messagingViewModelIsolatesDraftsResetsInteractionsOnSwitchAndWipesOnDisconnect() = runTest {
        withTestBridgeHarness {
            val repo = createTestAppRepository()
            val authVm = AuthPageViewModel(repo)
            val vm = MessagingViewModel(repo, authVm)

            // Per-channel drafts & per-thread drafts stay strictly isolated
            vm.setChannelDraft("ch-a", "Private draft A")
            vm.setChannelDraft("ch-b", "Draft B")
            vm.setThreadDraft("msg-1", "Thread reply draft")
            vm.setVinoRsvpDraftGuests("vino-msg-1", 3)
            vm.setPendingChannelId("ch-deep-42")

            assertEquals("Private draft A", vm.channelDrafts.value["ch-a"])
            assertEquals("Draft B", vm.channelDrafts.value["ch-b"])
            assertEquals("Thread reply draft", vm.threadDrafts.value["msg-1"])
            assertEquals(3, vm.vinoRsvpDraftGuests.value["vino-msg-1"])
            assertEquals("ch-deep-42", vm.pendingChannelId.value)

            // Select ch-a, activate reply state, then verify switch clears reply
            val msgA = makeJsChatMessage("msg-a", "msg-a", "Original text", "u1", "Alice")
            vm.selectChannel("ch-a")
            vm.setReplyingTo(msgA)
            assertNotNull(vm.replyingTo.value)

            // Switching to ch-b clears replyingTo
            vm.selectChannel("ch-b")
            assertNull(vm.replyingTo.value)

            // Back on ch-a: activate edit/search/thread/scroll state
            vm.selectChannel("ch-a")
            vm.setEditingMessage(msgA)
            vm.setEditingDraftText("Edited draft")
            vm.setMessageSearchOpen(true)
            vm.setMessageSearchQuery("wine")
            vm.openThread(msgA)
            vm.setThreadEmojiPickerOpen(true)
            vm.saveChannelScrollPosition("ch-a", index = 5, offset = 120, wasAtBottom = false)
            vm.saveThreadScrollPosition("msg-a", index = 2, offset = 40, wasAtBottom = false)

            assertNotNull(vm.editingMessage.value)
            assertEquals("Edited draft", vm.editingDraftText.value)
            assertTrue(vm.isMessageSearchOpen.value)
            assertEquals("wine", vm.messageSearchQuery.value)
            assertNotNull(vm.threadParentMessage.value)

            // Switching to ch-b MUST reset active channel interactions while keeping ch-a draft!
            vm.selectChannel("ch-b")
            assertEquals("ch-b", vm.selectedChannelId.value)
            assertNull(vm.replyingTo.value)
            assertNull(vm.editingMessage.value)
            assertEquals("", vm.editingDraftText.value)
            assertNull(vm.threadParentMessage.value)
            assertFalse(vm.isMessageSearchOpen.value)
            assertEquals("", vm.messageSearchQuery.value)
            assertEquals("Private draft A", vm.channelDrafts.value["ch-a"])
            assertEquals(5, vm.getChannelScrollPosition("ch-a")?.index)

            // disconnect() -> resetLocalState() wipes all per-user chat state cleanly
            vm.setShowNewChatDialog(true)
            vm.setNewChatSearchQuery("Jordan")
            vm.setShowSettingsDialog(true)
            vm.openReportDialog("Spammer", "u-bad")
            vm.setReportCategory("SPAM")
            vm.setReportReason("Unwanted link")

            vm.disconnect()
            assertNull(vm.selectedChannelId.value)
            assertNull(vm.pendingChannelId.value)
            assertTrue(vm.channelDrafts.value.isEmpty())
            assertTrue(vm.threadDrafts.value.isEmpty())
            assertTrue(vm.vinoRsvpDraftGuests.value.isEmpty())
            assertNull(vm.getChannelScrollPosition("ch-a"))
            assertNull(vm.getThreadScrollPosition("msg-a"))
            assertFalse(vm.showNewChatDialog.value)
            assertEquals("", vm.newChatSearchQuery.value)
            assertFalse(vm.showSettingsDialog.value)
            assertNull(vm.reportDialogTarget.value)
            assertEquals("OTHER", vm.reportCategory.value)
            assertEquals("", vm.reportReason.value)
        }
    }

    // ── Pass 2: DraftStorage contract & public/user isolation ───────────

    @Test
    fun draftStorageSavesLoadsRemovesClearsPrefixAndIsolatesPublicFromUserDrafts() {
        val unrelatedKey = "wdw_unrelated_session_key"
        try {
            DraftStorage.clearPrefix("")
            window.sessionStorage.setItem(unrelatedKey, "keep-me")

            assertEquals("alice@example.com", DraftStorage.normalizeUserKey("  Alice@Example.COM "))
            assertNull(DraftStorage.normalizeUserKey("   "))
            assertNull(DraftStorage.normalizeUserKey(null))

            DraftStorage.saveString("user:alice@test.com:profile_edit", "alice-profile")
            DraftStorage.saveString("user:alice@test.com:wine_review", "alice-wine")
            DraftStorage.saveString("user:bob@test.com:chat_ch:general", "bob-chat")
            DraftStorage.saveString("public:contact_form", "public-contact")
            DraftStorage.saveString("public:yt_time:dQw4w9WgXcQ", "145")
            DraftStorage.saveString("anon:event_rsvp:42", "anon-rsvp")

            assertEquals("alice-profile", DraftStorage.loadString("user:alice@test.com:profile_edit"))
            assertEquals("public-contact", DraftStorage.loadString("public:contact_form"))
            assertNull(localStorage.getItem("${DraftStorage.PREFIX}user:alice@test.com:profile_edit"))

            // Single remove
            DraftStorage.remove("user:alice@test.com:wine_review")
            assertNull(DraftStorage.loadString("user:alice@test.com:wine_review"))
            assertEquals("alice-profile", DraftStorage.loadString("user:alice@test.com:profile_edit"))

            // clearPrefix removes all matching entries without index-shift skipping
            DraftStorage.saveString("user:alice@test.com:chat_ch:1", "one")
            DraftStorage.saveString("user:alice@test.com:chat_ch:2", "two")
            DraftStorage.saveString("user:alice@test.com:chat_ch:3", "three")
            DraftStorage.clearPrefix("user:alice@test.com:chat_")
            assertNull(DraftStorage.loadString("user:alice@test.com:chat_ch:1"))
            assertNull(DraftStorage.loadString("user:alice@test.com:chat_ch:2"))
            assertNull(DraftStorage.loadString("user:alice@test.com:chat_ch:3"))
            assertEquals("alice-profile", DraftStorage.loadString("user:alice@test.com:profile_edit"))

            // clearAllUserDrafts wipes ALL user:* drafts while preserving public:*, anon:*, & unrelated keys
            DraftStorage.clearAllUserDrafts()
            assertNull(DraftStorage.loadString("user:alice@test.com:profile_edit"))
            assertNull(DraftStorage.loadString("user:bob@test.com:chat_ch:general"))
            assertEquals("public-contact", DraftStorage.loadString("public:contact_form"))
            assertEquals("145", DraftStorage.loadString("public:yt_time:dQw4w9WgXcQ"))
            assertEquals("anon-rsvp", DraftStorage.loadString("anon:event_rsvp:42"))
            assertEquals("keep-me", window.sessionStorage.getItem(unrelatedKey))
        } finally {
            DraftStorage.clearPrefix("")
            window.sessionStorage.removeItem(unrelatedKey)
        }
    }

    // ── Pass 2: PodcastsPageViewModel playback persistence across F5 ────

    @Test
    fun podcastsViewModelPersistsAndHydratesPlaybackPositionsAcrossSimulatedReload() = runTest {
        withTestBridgeHarness {
            try {
                DraftStorage.clearPrefix("")
                val repo = createTestAppRepository()
                assertTrue(waitUntil { repo.initialLoadComplete.value })
                val vm1 = PodcastsPageViewModel(repo)

                val videoId = "abc123XYZ99"
                assertEquals(0, vm1.getPlaybackPosition(videoId))

                vm1.updatePlaybackPosition(videoId, 187)
                assertEquals(187, vm1.episodePlaybackSeconds.value[videoId])
                assertEquals(187, vm1.getPlaybackPosition(videoId))
                assertEquals("187", DraftStorage.loadString("public:yt_time:$videoId"))

                // Logout (clearAllUserDrafts) must NOT erase public YouTube timestamps
                DraftStorage.clearAllUserDrafts()
                assertEquals("187", DraftStorage.loadString("public:yt_time:$videoId"))

                // Simulated F5 reload: brand-new ViewModel hydrates saved timestamp from DraftStorage
                val vm2 = PodcastsPageViewModel(repo)
                assertEquals(187, vm2.getPlaybackPosition(videoId))
                assertEquals(187, vm2.episodePlaybackSeconds.value[videoId])

                // Negative or zero resets & removes storage entry
                vm2.updatePlaybackPosition(videoId, -5)
                assertEquals(0, vm2.getPlaybackPosition(videoId))
                assertNull(DraftStorage.loadString("public:yt_time:$videoId"))
            } finally {
                DraftStorage.clearPrefix("")
            }
        }
    }

    // ── Pass 2: WinePageViewModel F5 draft persistence & logout isolation

    @Test
    fun wineViewModelPersistsReviewAndFlagDraftsAcrossReloadAndWipesOnSubmitDismissLogout() = runTest {
        withTestBridgeHarness {
            try {
                DraftStorage.clearPrefix("")
                val userA = "alice@winedown.app"
                val userB = "bob@winedown.app"
                setMockFirebaseUser("uid_alice", userA)
                setMockFetchRoute(
                    pattern = "getInitialData",
                    body = """
                        {
                          "wines": [
                            {"id": 301, "name": "Pinot Noir", "type": "Red", "year": "2021", "country": "USA", "region": "Oregon", "imageUrl": "", "technicalDetails": "13.5%", "averageRating": 4.5, "reviewCount": 2}
                          ]
                        }
                    """.trimIndent(),
                )
                setMockFetchRoute(pattern = "getWineReviews?wineId=301", body = """{"reviews":[],"hasMore":false}""")
                setMockFetchRoute(pattern = "getMyWineReview?wineId=301", body = """{}""", status = 404)
                setMockFetchRoute(pattern = "submitWineReview", body = """{"success":true}""")
                setMockFetchRoute(pattern = "flagWineReview", body = """{"success":true}""")

                val repo = createTestAppRepository()
                assertTrue(waitUntil { repo.wineList.value?.size == 1 })
                val wine = repo.wineList.value?.first()
                assertNotNull(wine)

                val vm1 = WinePageViewModel(repo)
                vm1.setSelectedWine(wine)
                vm1.openWriteReview(wine.id, null, userA)
                vm1.updateReviewDraftRating(5)
                vm1.updateReviewDraftText("Silky cherry notes across F5")
                vm1.openFlagReview(wine.id, "reviewer@winedown.app", userA)
                vm1.updateFlagDraftReason("Duplicate spam review")

                assertNotNull(DraftStorage.loadString("user:$userA:wine_review"))
                assertNotNull(DraftStorage.loadString("user:$userA:wine_flag"))

                // Simulated F5 reload: fresh ViewModel hydrates User A's drafts and preserves them across deep-link selection
                val vmReloaded = WinePageViewModel(repo)
                assertEquals(5, vmReloaded.reviewDraft.value?.rating)
                assertEquals("Silky cherry notes across F5", vmReloaded.reviewDraft.value?.reviewText)
                assertEquals("Duplicate spam review", vmReloaded.flagDraft.value?.reason)

                vmReloaded.setSelectedWine(wine)
                assertEquals("Silky cherry notes across F5", vmReloaded.reviewDraft.value?.reviewText)
                assertEquals("Duplicate spam review", vmReloaded.flagDraft.value?.reason)

                // Submit review -> wipes persisted review draft
                vmReloaded.submitReview(wine.id, 5, "Silky cherry notes across F5", "Alice")
                assertTrue(waitUntil { vmReloaded.reviewSubmitSuccess.value })
                assertNull(vmReloaded.reviewDraft.value)
                assertNull(DraftStorage.loadString("user:$userA:wine_review"))

                // Submit flag -> wipes persisted flag draft
                vmReloaded.flagReview(wine.id, "reviewer@winedown.app", "Duplicate spam review")
                assertTrue(waitUntil { vmReloaded.flagSuccess.value })
                assertNull(DraftStorage.loadString("user:$userA:wine_flag"))

                // Dismiss clears persisted draft
                vmReloaded.openWriteReview(wine.id, null, userA)
                vmReloaded.updateReviewDraftText("Will be dismissed")
                assertNotNull(DraftStorage.loadString("user:$userA:wine_review"))
                vmReloaded.closeWriteReview()
                assertNull(DraftStorage.loadString("user:$userA:wine_review"))

                // User A logout isolation -> User B sees ZERO of User A's drafts
                vmReloaded.openWriteReview(wine.id, null, userA)
                vmReloaded.updateReviewDraftText("Secret Alice draft")
                vmReloaded.openFlagReview(wine.id, "other@winedown.app", userA)
                vmReloaded.updateFlagDraftReason("Secret Alice flag")
                vmReloaded.clearUserState()
                assertNull(DraftStorage.loadString("user:$userA:wine_review"))
                assertNull(DraftStorage.loadString("user:$userA:wine_flag"))

                setMockFirebaseUser("uid_bob", userB)
                val vmBob = WinePageViewModel(repo)
                vmBob.hydrateDraftsForUser(userB)
                assertNull(vmBob.reviewDraft.value)
                assertNull(vmBob.flagDraft.value)
            } finally {
                DraftStorage.clearPrefix("")
            }
        }
    }

    // ── Pass 2: EventsPageViewModel galleryCarouselIndex & RSVP drafts ──

    @Test
    fun eventsViewModelPersistsAndResetsGalleryCarouselIndexAndIsolatesRsvpDrafts() = runTest {
        withTestBridgeHarness {
            try {
                DraftStorage.clearPrefix("")
                val repo = createTestAppRepository()
                assertTrue(waitUntil { repo.initialLoadComplete.value })
                val vm = EventsPageViewModel(repo)
                val ev1 = Event(id = 700L, name = "Event 1", date = "2099-07-01", time = "7 PM", location = "ATL", description = "")
                val ev2 = Event(id = 701L, name = "Event 2", date = "2099-08-01", time = "7 PM", location = "ATL", description = "")

                vm.setSelectedEvent(ev1)
                vm.setGalleryCarouselIndex(4)
                assertEquals(4, vm.galleryCarouselIndex.value)

                // Re-selecting same event preserves galleryCarouselIndex
                vm.setSelectedEvent(ev1)
                assertEquals(4, vm.galleryCarouselIndex.value)

                // Negative index clamps to 0
                vm.setGalleryCarouselIndex(-3)
                assertEquals(0, vm.galleryCarouselIndex.value)

                // Switching to a different event resets galleryCarouselIndex to 0
                vm.setGalleryCarouselIndex(3)
                vm.setSelectedEvent(ev2)
                assertEquals(0, vm.galleryCarouselIndex.value)

                // RSVP DraftStorage keys: user draft cleared on clearRsvpDraft & clearUserState,
                // while anon RSVP draft survives anonymous cold-boot clearUserState.
                val userKey = rsvpDraftKey(700L, "Alice@WineDown.app")
                val anonKey = rsvpDraftKey(700L, null)
                assertEquals("user:alice@winedown.app:event_rsvp:700", userKey)
                assertEquals("anon:event_rsvp:700", anonKey)

                saveRsvpFormDraft(userKey, RsvpFormDraft(firstName = "Alice", guestsCount = 2, guestsCountText = "2"))
                saveRsvpFormDraft(anonKey, RsvpFormDraft(firstName = "Guest", guestsCount = 1, guestsCountText = "1"))
                assertEquals("Alice", loadRsvpFormDraft(userKey)?.firstName)
                assertEquals("Guest", loadRsvpFormDraft(anonKey)?.firstName)

                vm.setGalleryCarouselIndex(2)
                vm.clearUserState()
                assertEquals(0, vm.galleryCarouselIndex.value)
                assertNull(loadRsvpFormDraft(userKey))
                assertEquals("Guest", loadRsvpFormDraft(anonKey)?.firstName)

                // Explicit clearRsvpDraft clears both user & anon keys for that event on submission
                saveRsvpFormDraft(userKey, RsvpFormDraft(firstName = "Alice2"))
                vm.clearRsvpDraft(700L, "Alice@WineDown.app")
                assertNull(loadRsvpFormDraft(userKey))
                assertNull(loadRsvpFormDraft(anonKey))
            } finally {
                DraftStorage.clearPrefix("")
            }
        }
    }

    // ── Pass 2: AuthPageViewModel F5 persisted-session draft hydration ──

    @Test
    fun authViewModelRestoresProfileEditAndOnboardingDraftsAcrossPersistedSessionReloadAndWipesOnSaveDiscardLogout() = runTest {
        withTestBridgeHarness {
            try {
                DraftStorage.clearPrefix("")
                val aliceEmail = "alice@winedown.app"
                val bobEmail = "bob@winedown.app"
                setMockFetchRoute(
                    pattern = "fetchUserProfile",
                    body = """{"name":"Alice Original","email":"$aliceEmail","phone":"","aboutMe":"Original bio","isVerified":false}""",
                )
                setMockFetchRoute(
                    pattern = "updateUserProfile",
                    body = """{"success":true}""",
                )

                // Boot Session 1 as persisted signed-in User A
                configurePersistedSessionBoot("uid_alice", aliceEmail)
                val repo = createTestAppRepository()
                assertTrue(waitUntil { repo.initialLoadComplete.value })
                val vm1 = AuthPageViewModel(repo)
                assertTrue(waitUntil { vm1.uiState.value is LoginUIState.Authenticated && vm1.profileData.value != null })

                // Mutate both ProfileEditDraft & OnboardingDraft
                vm1.beginProfileEdit(vm1.profileData.value)
                vm1.updateProfileEditDraft {
                    it.copy(
                        name = "Alice Edited",
                        aboutMe = "Survives F5 reload!",
                        profession = "Sommelier",
                        birthDate = "07/04/1990",
                    )
                }
                vm1.startOnboardingIfNeeded(vm1.profileData.value, aliceEmail)
                vm1.updateOnboardingDraft {
                    it.copy(
                        currentStep = "ABOUT_YOU",
                        name = "Alice Onboard",
                        company = "WDW Cellars",
                    )
                }

                // Verify DraftStorage populated and ZERO password keys exist
                val editRaw = DraftStorage.loadString("user:$aliceEmail:profile_edit")
                val onboardRaw = DraftStorage.loadString("user:$aliceEmail:onboarding")
                assertNotNull(editRaw)
                assertNotNull(onboardRaw)
                assertFalse(editRaw.contains("password", ignoreCase = true))
                assertFalse(onboardRaw.contains("password", ignoreCase = true))

                // Simulated F5 reload: fresh AuthPageViewModel with persisted session MUST NOT wipe drafts before restoring user!
                configurePersistedSessionBoot("uid_alice", aliceEmail)
                val vmReloaded = AuthPageViewModel(repo)
                assertTrue(waitUntil { vmReloaded.uiState.value is LoginUIState.Authenticated && vmReloaded.profileEditDraft.value.isEditing })
                assertEquals("Alice Edited", vmReloaded.profileEditDraft.value.name)
                assertEquals("Survives F5 reload!", vmReloaded.profileEditDraft.value.aboutMe)
                assertEquals("Sommelier", vmReloaded.profileEditDraft.value.profession)
                assertEquals("07/04/1990", vmReloaded.profileEditDraft.value.birthDate)

                assertTrue(waitUntil { vmReloaded.onboardingDraft.value.currentStep == "ABOUT_YOU" })
                assertEquals("Alice Onboard", vmReloaded.onboardingDraft.value.name)
                assertEquals("WDW Cellars", vmReloaded.onboardingDraft.value.company)

                // Discard profile edit wipes storage
                vmReloaded.discardProfileEdit()
                assertFalse(vmReloaded.profileEditDraft.value.isEditing)
                assertNull(DraftStorage.loadString("user:$aliceEmail:profile_edit"))

                // Re-edit and saveProfile success wipes both profile_edit & active onboarding storage
                vmReloaded.beginProfileEdit(vmReloaded.profileData.value)
                vmReloaded.updateProfileEditDraft { it.copy(aboutMe = "Ready to save") }
                vmReloaded.startOnboardingIfNeeded(vmReloaded.profileData.value, aliceEmail)
                var savedOk = false
                vmReloaded.saveProfile(
                    UserProfileData(
                        name = "Alice Saved",
                        email = aliceEmail,
                        phone = "4045551111",
                        aboutMe = "Ready to save",
                        isVerified = true,
                        profileComplete = true,
                    ),
                ) { savedOk = it }
                assertTrue(waitUntil { savedOk })
                assertNull(DraftStorage.loadString("user:$aliceEmail:profile_edit"))
                assertNull(DraftStorage.loadString("user:$aliceEmail:onboarding"))

                // Logout isolation: User A creates draft -> logs out -> User B sees ZERO of User A's drafts
                vmReloaded.beginProfileEdit(vmReloaded.profileData.value)
                vmReloaded.updateProfileEditDraft { it.copy(aboutMe = "Private Alice draft") }
                assertNotNull(DraftStorage.loadString("user:$aliceEmail:profile_edit"))

                vmReloaded.logout()
                assertNull(DraftStorage.loadString("user:$aliceEmail:profile_edit"))
                assertNull(DraftStorage.loadString("user:$aliceEmail:onboarding"))

                // User B boots on fresh VM -> zero bleed
                setMockFetchRoute(
                    pattern = "fetchUserProfile",
                    body = """{"name":"Bob","email":"$bobEmail","phone":"4045552222","isVerified":true,"profileComplete":true}""",
                )
                configurePersistedSessionBoot("uid_bob", bobEmail)
                val vmBob = AuthPageViewModel(repo)
                assertTrue(waitUntil { vmBob.uiState.value is LoginUIState.Authenticated && vmBob.profileData.value?.email == bobEmail })
                assertFalse(vmBob.profileEditDraft.value.isEditing)
                assertEquals("", vmBob.profileEditDraft.value.aboutMe)
            } finally {
                DraftStorage.clearPrefix("")
            }
        }
    }

    // ── Pass 2: MessagingViewModel sessionStorage drafts & logout isolation

    @Test
    fun messagingViewModelPersistsChatAndVinoDraftsAcrossReloadAndWipesOnDisconnect() = runTest {
        withTestBridgeHarness {
            try {
                DraftStorage.clearPrefix("")
                val uidA = "uid_alice_chat"
                val uidB = "uid_bob_chat"
                setMockFirebaseUser(uidA, "alice@winedown.app")
                val repo = createTestAppRepository()
                val authVm = AuthPageViewModel(repo)
                val vm1 = MessagingViewModel(repo, authVm)

                val parentMsg = makeJsChatMessage("msg-p1", "msg-p1", "Parent msg", "u-other", "Other")
                vm1.selectChannel("ch-wine")
                vm1.setChannelDraft("ch-wine", "Bringing a 2019 Barolo!")
                vm1.openThread(parentMsg)
                vm1.setThreadDraft("msg-p1", "Count me in for 7pm")
                vm1.setVinoRsvpDraftGuests("vino-ev-1", 4)

                // Public draft must remain untouched by chat disconnect
                DraftStorage.saveString("public:contact_form", """{"name":"Keep"}""")

                assertEquals("Bringing a 2019 Barolo!", DraftStorage.loadString("user:$uidA:chat_ch:ch-wine"))
                assertEquals("Count me in for 7pm", DraftStorage.loadString("user:$uidA:chat_th:msg-p1"))
                assertEquals("4", DraftStorage.loadString("user:$uidA:vino_guests:vino-ev-1"))

                // Simulated F5 reload: fresh MessagingViewModel hydrates channel & thread drafts on open
                val vmReloaded = MessagingViewModel(repo, authVm)
                vmReloaded.selectChannel("ch-wine")
                assertEquals("Bringing a 2019 Barolo!", vmReloaded.channelDrafts.value["ch-wine"])
                vmReloaded.openThread(parentMsg)
                assertEquals("Count me in for 7pm", vmReloaded.threadDrafts.value["msg-p1"])

                // Clearing draft / dismissing Vino RSVP removes storage keys
                vmReloaded.dismissVinoRsvp("vino-ev-1")
                assertNull(DraftStorage.loadString("user:$uidA:vino_guests:vino-ev-1"))
                vmReloaded.setVinoRsvpDraftGuests("vino-ev-2", 2)
                assertEquals("2", DraftStorage.loadString("user:$uidA:vino_guests:vino-ev-2"))

                // disconnect() -> resetLocalState() wipes User A's chat & vino drafts while preserving public:*
                vmReloaded.disconnect()
                assertNull(DraftStorage.loadString("user:$uidA:chat_ch:ch-wine"))
                assertNull(DraftStorage.loadString("user:$uidA:chat_th:msg-p1"))
                assertNull(DraftStorage.loadString("user:$uidA:vino_guests:vino-ev-2"))
                assertEquals("""{"name":"Keep"}""", DraftStorage.loadString("public:contact_form"))

                // User B sees ZERO of User A's drafts
                setMockFirebaseUser(uidB, "bob@winedown.app")
                val vmBob = MessagingViewModel(repo, authVm)
                vmBob.selectChannel("ch-wine")
                vmBob.openThread(parentMsg)
                assertNull(vmBob.channelDrafts.value["ch-wine"])
                assertNull(vmBob.threadDrafts.value["msg-p1"])
            } finally {
                DraftStorage.clearPrefix("")
            }
        }
    }
}
