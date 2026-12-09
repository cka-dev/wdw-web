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
import net.winedownwednesday.web.viewmodels.WinePageViewModel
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
}
