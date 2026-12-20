package net.winedownwednesday.web

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlinx.browser.localStorage
import kotlinx.coroutines.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import net.winedownwednesday.web.composables.LocalFeatureFlags
import net.winedownwednesday.web.composables.OnboardingWizardScreen
import net.winedownwednesday.web.composables.OtherSignInOptionsScreen
import net.winedownwednesday.web.composables.WdwBurgundy
import net.winedownwednesday.web.composables.WdwTheme
import net.winedownwednesday.web.composables.getSeenWhatsNewVersion
import net.winedownwednesday.web.composables.markWhatsNewSeen
import net.winedownwednesday.web.composables.wdwAccentColor
import net.winedownwednesday.web.composables.wdwAccentSurface
import net.winedownwednesday.web.composables.wdwBannerFill
import net.winedownwednesday.web.composables.wdwDangerColor
import net.winedownwednesday.web.composables.wdwDangerSurface
import net.winedownwednesday.web.composables.wdwDisabledButtonFill
import net.winedownwednesday.web.composables.wdwDisabledButtonText
import net.winedownwednesday.web.composables.wdwSuccessColor
import net.winedownwednesday.web.composables.wdwSuccessSurface
import net.winedownwednesday.web.data.cache.DraftStorage
import net.winedownwednesday.web.data.cache.LocalCacheStore
import net.winedownwednesday.web.data.models.EmailPasswordRequest
import net.winedownwednesday.web.data.models.FeatureFlags
import net.winedownwednesday.web.data.models.PasskeyInfo
import net.winedownwednesday.web.data.models.UpdateUserProfileRequest
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.data.network.ApiResult
import net.winedownwednesday.web.data.network.NetworkMonitor
import net.winedownwednesday.web.data.network.SendVerificationResult
import net.winedownwednesday.web.utils.MAX_RESEND_COOLDOWN_SECONDS
import net.winedownwednesday.web.utils.ONBOARDING_TOTAL_STEPS
import net.winedownwednesday.web.utils.PASSKEY_PROMPT_COOLDOWN_MS
import net.winedownwednesday.web.utils.RESEND_COOLDOWN_SECONDS
import net.winedownwednesday.web.utils.STEP_ABOUT_AND_TASTES
import net.winedownwednesday.web.utils.STEP_ESSENTIALS
import net.winedownwednesday.web.utils.STEP_PROFILE_PHOTO
import net.winedownwednesday.web.utils.STEP_VERIFY_EMAIL
import net.winedownwednesday.web.utils.SemVer
import net.winedownwednesday.web.utils.VerificationErrorKind
import net.winedownwednesday.web.utils.canProceedFromStep
import net.winedownwednesday.web.utils.computeInitialStep
import net.winedownwednesday.web.utils.computeOnboardingComplete
import net.winedownwednesday.web.utils.extractErrorCode
import net.winedownwednesday.web.utils.extractErrorMessage
import net.winedownwednesday.web.utils.formatPhoneNumberForDisplay
import net.winedownwednesday.web.utils.formatResendCooldown
import net.winedownwednesday.web.utils.isNonUsPhoneNumber
import net.winedownwednesday.web.utils.isPasskeyPromptEligible
import net.winedownwednesday.web.utils.isProfileIncompleteRsvpError
import net.winedownwednesday.web.utils.isProfileIncompleteStreamError
import net.winedownwednesday.web.utils.isStepSkippable
import net.winedownwednesday.web.utils.isValidEmailFormat
import net.winedownwednesday.web.utils.mapFirebaseVerificationError
import net.winedownwednesday.web.utils.normalizeAuthEmail
import net.winedownwednesday.web.utils.normalizeNanpPhoneDigits
import net.winedownwednesday.web.utils.parseCommaSeparatedTags
import net.winedownwednesday.web.utils.remainingCooldownSeconds
import net.winedownwednesday.web.utils.shouldShowWhatsNew
import net.winedownwednesday.web.utils.splitFullName
import net.winedownwednesday.web.utils.whatsNewSeenKey
import net.winedownwednesday.web.viewmodels.AuthPageViewModel
import net.winedownwednesday.web.viewmodels.LoginUIState
import net.winedownwednesday.web.viewmodels.MessagingViewModel
import org.jetbrains.skia.Bitmap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class OnboardingParityTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = false
    }

    // ── Suite 1: 4-Step Validation, Skippability & Error Clearing ───────────

    @Test
    fun fourStepValidationSkippabilityAndErrorClearing() = runTest {
        withTestBridgeHarness {
            assertEquals(4, ONBOARDING_TOTAL_STEPS)

            // Step 0 requires non-blank trimmed name + 10-digit NANP phone
            assertFalse(canProceedFromStep(STEP_ESSENTIALS, name = "   ", phone = "4045551234", emailVerified = false))
            assertFalse(canProceedFromStep(STEP_ESSENTIALS, name = "Alex", phone = "404555123", emailVerified = false))
            assertTrue(canProceedFromStep(STEP_ESSENTIALS, name = "  Alex  ", phone = "+1 (404) 555-1234", emailVerified = false))

            // Step 1 requires emailVerified
            assertFalse(canProceedFromStep(STEP_VERIFY_EMAIL, name = "Alex", phone = "4045551234", emailVerified = false))
            assertTrue(canProceedFromStep(STEP_VERIFY_EMAIL, name = "Alex", phone = "4045551234", emailVerified = true))

            // Steps 2 & 3 always allow proceeding
            assertTrue(canProceedFromStep(STEP_ABOUT_AND_TASTES, name = "", phone = "", emailVerified = false))
            assertTrue(canProceedFromStep(STEP_PROFILE_PHOTO, name = "", phone = "", emailVerified = false))

            // Only Step 2 is skippable (never Step 0, 1, or 3)
            assertFalse(isStepSkippable(STEP_ESSENTIALS))
            assertFalse(isStepSkippable(STEP_VERIFY_EMAIL))
            assertTrue(isStepSkippable(STEP_ABOUT_AND_TASTES))
            assertFalse(isStepSkippable(STEP_PROFILE_PHOTO))

            // Step navigation clamps 0..3 and clears errorMessage
            val repo = createTestAppRepository()
            assertTrue(waitUntil { repo.initialLoadComplete.value })
            val vm = AuthPageViewModel(repo)
            vm.updateOnboardingDraft { it.copy(currentStep = STEP_ESSENTIALS, errorMessage = "Some error") }
            vm.previousOnboardingStep()
            assertEquals(STEP_ESSENTIALS, vm.onboardingDraft.value.currentStep)
            assertNull(vm.onboardingDraft.value.errorMessage)

            vm.updateOnboardingDraft { it.copy(errorMessage = "Another error") }
            vm.nextOnboardingStep()
            assertEquals(STEP_VERIFY_EMAIL, vm.onboardingDraft.value.currentStep)
            assertNull(vm.onboardingDraft.value.errorMessage)

            vm.goToOnboardingStep(99)
            assertEquals(STEP_PROFILE_PHOTO, vm.onboardingDraft.value.currentStep)
            vm.nextOnboardingStep()
            assertEquals(STEP_PROFILE_PHOTO, vm.onboardingDraft.value.currentStep)
            vm.goToOnboardingStep(-5)
            assertEquals(STEP_ESSENTIALS, vm.onboardingDraft.value.currentStep)
        }
    }

    // ── Suite 2: NANP Phone Normalization & Display Formatter ───────────────

    @Test
    fun nanpPhoneNormalizationAndFormatterPreserveNonUs() {
        assertEquals("4045551234", normalizeNanpPhoneDigits("+1 (404) 555-1234"))
        assertEquals("4045559876", normalizeNanpPhoneDigits("14045559876"))
        assertEquals("2404555123", normalizeNanpPhoneDigits("24045551234"))
        assertEquals("", normalizeNanpPhoneDigits("   "))
        assertEquals("", normalizeNanpPhoneDigits(null))

        assertEquals("(404) 555-1234", formatPhoneNumberForDisplay("+1 (404) 555-1234"))
        assertEquals("(404) 555-9876", formatPhoneNumberForDisplay("4045559876"))
        assertEquals("+44 20 7946 0958", formatPhoneNumberForDisplay("+44 20 7946 0958"))
        assertEquals("", formatPhoneNumberForDisplay(""))
        assertEquals("", formatPhoneNumberForDisplay(null))

        assertTrue(isNonUsPhoneNumber("+44 20 7946 0958"))
        assertTrue(isNonUsPhoneNumber("00442079460958"))
        assertFalse(isNonUsPhoneNumber("+1 (404) 555-1234"))
        assertFalse(isNonUsPhoneNumber("4045551234"))
        assertFalse(isNonUsPhoneNumber(""))
    }

    // ── Suite 3: Smart Step Resume (computeInitialStep) ─────────────────────

    @Test
    fun smartStepResumeJumpsToFirstIncompleteStep() {
        // Missing name or <10-digit phone -> Step 0
        assertEquals(
            STEP_ESSENTIALS,
            computeInitialStep("", "4045551234", emailVerified = true, "", "", "", ""),
        )
        assertEquals(
            STEP_ESSENTIALS,
            computeInitialStep("Jordan", "40455", emailVerified = true, "", "", "", ""),
        )
        // Valid name + "+1" phone & unverified -> Step 1
        assertEquals(
            STEP_VERIFY_EMAIL,
            computeInitialStep("Jordan", "+1 (404) 555-1234", emailVerified = false, "Chef", "", "", ""),
        )
        // Required complete + empty optional -> Step 2
        assertEquals(
            STEP_ABOUT_AND_TASTES,
            computeInitialStep("Jordan", "4045551234", emailVerified = true, "", " ", "", ""),
        )
        // Required complete + >= 1 optional populated -> Step 3
        assertEquals(
            STEP_PROFILE_PHOTO,
            computeInitialStep("Jordan", "4045551234", emailVerified = true, "", "", "Jazz", ""),
        )
    }

    // ── Suite 4: hasPrefilledProfile Dirty-Edit Protection ──────────────────

    @Test
    fun prefillDirtyEditProtectionRefreshesEmailWithoutOverwritingEdits() = runTest {
        withTestBridgeHarness {
            val email = "dirty@winedown.app"
            configurePersistedSessionBoot("uid_dirty", email)
            setMockEmailVerified(false)
            setMockFetchRoute(
                pattern = "fetchUserProfile",
                body = """{"name":"Initial Name","email":"$email","phone":"4045551234","isVerified":false}""",
            )
            val repo = createTestAppRepository()
            assertTrue(waitUntil { repo.initialLoadComplete.value })
            val vm = AuthPageViewModel(repo)
            assertTrue(waitUntil { vm.profileData.value != null })

            vm.prefillOnboardingFromProfile(vm.profileData.value, email)
            assertTrue(vm.onboardingDraft.value.hasPrefilledProfile)
            assertEquals(STEP_VERIFY_EMAIL, vm.onboardingDraft.value.currentStep)
            assertEquals("Initial Name", vm.onboardingDraft.value.name)

            // User edits name and advances step
            vm.updateOnboardingName("Edited Name")
            vm.goToOnboardingStep(STEP_ABOUT_AND_TASTES)

            // Subsequent prefill (including profile == null) must NOT overwrite dirty edits or step
            setMockEmailVerified(true)
            vm.prefillOnboardingFromProfile(null, email)
            assertEquals("Edited Name", vm.onboardingDraft.value.name)
            assertEquals(STEP_ABOUT_AND_TASTES, vm.onboardingDraft.value.currentStep)
            assertTrue(vm.onboardingDraft.value.emailVerified)
            assertEquals(email, vm.onboardingDraft.value.userEmail)
        }
    }

    // ── Suite 5: sessionStorage Reload Resilience & Owner Isolation (A-4/CP-3)

    @Test
    fun sessionStorageReloadResiliencePreservesCooldownAvatarUrlAndOwnerIsolation() = runTest {
        withTestBridgeHarness {
            try {
                DraftStorage.clearAllUserDrafts()
                val aliceEmail = "alice-draft@winedown.app"
                val bobEmail = "bob-draft@winedown.app"
                var fakeNowMs = 1_700_000_000_000L

                configurePersistedSessionBoot("uid_alice_draft", aliceEmail)
                setMockEmailVerified(false)
                setMockFetchRoute(
                    pattern = "fetchUserProfile",
                    body = """{"name":"Alice","email":"$aliceEmail","phone":"4045551111","isVerified":false,"profileImageUrl":"https://cdn.winedown.app/alice.jpg"}""",
                )
                val repo = createTestAppRepository()
                assertTrue(waitUntil { repo.initialLoadComplete.value })
                val vm1 = AuthPageViewModel(repo, nowMsProvider = { fakeNowMs })
                assertTrue(waitUntil { vm1.profileData.value != null })

                vm1.prefillOnboardingFromProfile(vm1.profileData.value, aliceEmail)
                vm1.updateOnboardingDraft {
                    it.copy(
                        currentStep = STEP_VERIFY_EMAIL,
                        name = "Alice Reloaded",
                        verificationEmailSent = true,
                        resendCooldownEndMs = fakeNowMs + 60_000L,
                        resendCooldownSeconds = 60,
                    )
                }
                // Pick a new in-memory bitmap: existing profileImageUrl MUST stay intact in sessionStorage (A-4)
                val tinyBitmap = Bitmap().apply { allocN32Pixels(4, 4) }
                vm1.setOnboardingPhotoBitmap(tinyBitmap)

                val rawSaved = DraftStorage.loadRawSessionString("wdw_onboarding_draft_uid_alice_draft")
                assertNotNull(rawSaved)
                assertTrue(rawSaved.contains("https://cdn.winedown.app/alice.jpg"))
                assertFalse(rawSaved.contains("profileImageBitmap"))

                // Advance clock by 22s -> simulated browser reload should restore ~38s cooldown
                fakeNowMs += 22_000L
                assertEquals(38, remainingCooldownSeconds(1_700_000_060_000L, fakeNowMs))

                configurePersistedSessionBoot("uid_alice_draft", aliceEmail)
                val vm2 = AuthPageViewModel(repo, nowMsProvider = { fakeNowMs })
                assertTrue(waitUntil { vm2.onboardingDraft.value.name == "Alice Reloaded" })
                assertEquals(STEP_VERIFY_EMAIL, vm2.onboardingDraft.value.currentStep)
                assertEquals("https://cdn.winedown.app/alice.jpg", vm2.onboardingDraft.value.profileImageUrl)
                assertTrue(vm2.onboardingDraft.value.resendCooldownSeconds in 37..39)
                assertTrue(vm2.onboardingDraft.value.verificationEmailSent)

                // Owner mismatch resets draft (CP-3): write Alice's email under Bob's UID key
                DraftStorage.saveRawSessionString("wdw_onboarding_draft_uid_bob_draft", rawSaved)
                setMockFetchRoute(
                    pattern = "fetchUserProfile",
                    body = """{"name":"Bob","email":"$bobEmail","phone":"","isVerified":false}""",
                )
                configurePersistedSessionBoot("uid_bob_draft", bobEmail)
                val vmBob = AuthPageViewModel(repo, nowMsProvider = { fakeNowMs })
                assertTrue(waitUntil { vmBob.profileData.value?.email == bobEmail })
                vmBob.prefillOnboardingFromProfile(vmBob.profileData.value, bobEmail)
                assertEquals("Bob", vmBob.onboardingDraft.value.name)
                assertEquals(STEP_ESSENTIALS, vmBob.onboardingDraft.value.currentStep)
            } finally {
                DraftStorage.clearAllUserDrafts()
            }
        }
    }

    // ── Suite 6: Email Verification State Machine & JWT Force-Refresh (CP-1/A-3)

    @Test
    fun emailVerificationStateMachineHandlesForceRefreshCooldownRevocationAndCancellation() = runTest {
        withTestBridgeHarness {
            try {
                DraftStorage.clearAllUserDrafts()
                val email = "verify@winedown.app"
                var fakeNowMs = 1_800_000_000_000L
                configurePersistedSessionBoot("uid_verify", email)
                setMockEmailVerified(false)
                setMockFetchRoute(
                    pattern = "fetchUserProfile",
                    body = """{"name":"Veronica","email":"$email","phone":"4045550000","isVerified":false}""",
                )
                setMockFetchRoute(
                    pattern = "sendEmailVerification",
                    body = """{"sent":true,"alreadyVerified":false,"message":"Verification email sent"}""",
                    status = 200,
                )
                val repo = createTestAppRepository()
                assertTrue(waitUntil { repo.initialLoadComplete.value })
                val vm = AuthPageViewModel(repo, nowMsProvider = { fakeNowMs })
                assertTrue(waitUntil { vm.profileData.value != null })

                vm.prefillOnboardingFromProfile(vm.profileData.value, email)
                assertEquals(STEP_VERIFY_EMAIL, vm.onboardingDraft.value.currentStep)
                resetMockVerificationCounters()
                clearMockFetchCaptures()

                // 1) Foreground while unverified -> reloads first, auto-sends branded server email with Bearer JWT + App Check, arms 60s cooldown
                vm.onVerificationStepForegrounded()
                assertTrue(waitUntil { vm.onboardingDraft.value.verificationEmailSent })
                assertEquals(1, getMockReloadCalls())
                assertEquals(1, getMockFetchCallCountFor("sendEmailVerification"))
                assertEquals("Bearer test-id-token", getLastMockFetchAuthHeaderFor("sendEmailVerification"))
                assertEquals("test-appcheck-token", getLastMockFetchAppCheckHeaderFor("sendEmailVerification"))
                assertFalse(jsHasFirebaseSendEmailVerification(), "Dead FirebaseBridge.sendEmailVerification must be removed")
                assertTrue(vm.onboardingDraft.value.resendCooldownSeconds in 59..RESEND_COOLDOWN_SECONDS)

                // 2) Manual "I've Verified" while still unverified -> clear feedback
                vm.checkVerificationNow()
                assertTrue(waitUntil {
                    vm.onboardingDraft.value.errorMessage?.contains("verified yet", ignoreCase = true) == true
                })

                // 3) Background cancels in-flight deferred reload deterministically so stale result cannot apply (A-3/I-7)
                armMockReloadDeferred()
                setMockEmailVerifiedOnServerOnly(true)
                val reloadsBeforeHide = getMockReloadCalls()
                vm.checkVerificationNow()
                assertTrue(waitUntil { getMockReloadCalls() == reloadsBeforeHide + 1 })
                vm.onVerificationStepBackgrounded()
                resolveMockReloadDeferred()
                realDelay(40)
                assertFalse(vm.onboardingDraft.value.emailVerified, "Cancelled check must not mutate state after hiding")

                // 4) Foreground when already verified -> reloads, calls getIdToken(true) (CP-1), NO duplicate send!
                setMockEmailVerified(true)
                resetMockVerificationCounters()
                clearMockFetchCaptures()
                vm.onVerificationStepForegrounded()
                assertTrue(waitUntil { vm.onboardingDraft.value.emailVerified })
                assertEquals(0, getMockFetchCallCountFor("sendEmailVerification"), "Already verified user must not trigger duplicate send")
                assertTrue(getMockForceRefreshIdTokenCalls() >= 1, "Must force-refresh ID token JWT on verification (CP-1)")
                vm.detachForTest()

                // Start a clean unverified ViewModel before steps 4b/5/6 so dirty profileData.isVerified=true never masks bugs!
                DraftStorage.clearAllUserDrafts()
                configurePersistedSessionBoot("uid_verify", email)
                setMockEmailVerified(false)
                setMockFetchRoute(
                    pattern = "fetchUserProfile",
                    body = """{"name":"Veronica","email":"$email","phone":"4045550000","isVerified":false}""",
                )
                val vm4b = AuthPageViewModel(repo, nowMsProvider = { fakeNowMs })
                try {
                    assertTrue(waitUntil { vm4b.profileData.value?.isVerified == false })
                    vm4b.prefillOnboardingFromProfile(vm4b.profileData.value, email)
                    assertEquals(STEP_VERIFY_EMAIL, vm4b.onboardingDraft.value.currentStep)
                    assertFalse(vm4b.onboardingDraft.value.emailVerified)

                    // 4b) Server short-circuit (alreadyVerified=true) triggers reload + CP-1 refresh
                    resetMockVerificationCounters()
                    setMockEmailVerifiedOnServerOnly(true)
                    setMockFetchRoute(
                        pattern = "sendEmailVerification",
                        body = """{"sent":false,"alreadyVerified":true,"message":"Email is already verified"}""",
                        status = 200,
                    )
                    vm4b.sendOnboardingVerificationEmail()
                    assertTrue(waitUntil { vm4b.onboardingDraft.value.emailVerified })
                    assertTrue(getMockForceRefreshIdTokenCalls() >= 1)

                    // 5) HTTP 429 rate-limit response re-arms 60s cooldown
                    setMockEmailVerified(false)
                    vm4b.updateOnboardingDraft {
                        it.copy(
                            emailVerified = false,
                            resendCooldownEndMs = 0L,
                            resendCooldownSeconds = 0,
                            errorMessage = null,
                        )
                    }
                    setMockFetchRoute(
                        pattern = "sendEmailVerification",
                        body = """{"error":"Too many verification emails requested. Please try again later."}""",
                        status = 429,
                    )
                    vm4b.sendOnboardingVerificationEmail()
                    assertTrue(waitUntil { vm4b.onboardingDraft.value.errorMessage?.contains("Too many", ignoreCase = true) == true })
                    assertTrue(vm4b.onboardingDraft.value.resendCooldownSeconds in 59..RESEND_COOLDOWN_SECONDS)

                    // 6) HTTP 401 auth/id-token-revoked emits sessionRevokedEvents AND completes full logout
                    val revokedMessages = mutableListOf<String>()
                    val collectJob = launch {
                        vm4b.sessionRevokedEvents.collect { revokedMessages.add(it) }
                    }
                    vm4b.updateOnboardingDraft {
                        it.copy(
                            emailVerified = false,
                            resendCooldownEndMs = 0L,
                            resendCooldownSeconds = 0,
                            errorMessage = null,
                        )
                    }
                    setMockFetchRoute(
                        pattern = "sendEmailVerification",
                        body = """{"error":"Token revoked","code":"auth/id-token-revoked"}""",
                        status = 401,
                    )
                    vm4b.sendOnboardingVerificationEmail()
                    assertTrue(waitUntil { revokedMessages.isNotEmpty() && getMockFirebaseSignOutCount() == 1 })
                    assertTrue(vm4b.uiState.value is LoginUIState.Idle)
                    assertNull(vm4b.profileData.value)
                    collectJob.cancel()
                } finally {
                    vm4b.detachForTest()
                }
            } finally {
                DraftStorage.clearAllUserDrafts()
            }
        }
    }

    // ── Suite 7: Submit Re-Entrancy, Email Guard, Trimming, Tags & Photo Removal

    @Test
    fun completeOnboardingGuardsReentrancyEmailTagsPhotoRemovalAndWhatsNewSuppression() = runTest {
        withTestBridgeHarness {
            try {
                DraftStorage.clearAllUserDrafts()
                val email = "finish@winedown.app"
                val uid = "uid_finish"
                localStorage.removeItem(whatsNewSeenKey(uid))
                configurePersistedSessionBoot(uid, email)
                setMockEmailVerified(false)
                setMockFetchRoute(
                    pattern = "fetchUserProfile",
                    body = """{"name":"Finley","email":"$email","phone":"4045552222","aboutMe":"Original bio","birthDate":"05/12/1991","profileImageUrl":"https://cdn.winedown.app/old.jpg","isVerified":false}""",
                )
                val repo = createTestAppRepository()
                assertTrue(waitUntil { repo.initialLoadComplete.value })
                val vm = AuthPageViewModel(repo)
                assertTrue(waitUntil { vm.profileData.value != null })

                vm.prefillOnboardingFromProfile(vm.profileData.value, email)
                vm.updateOnboardingDraft {
                    it.copy(
                        currentStep = STEP_PROFILE_PHOTO,
                        name = "  Finley Brooks  ",
                        phone = "4045552222",
                        profession = "  Sommelier  ",
                        company = "  Cellar Co  ",
                        interestsText = "Jazz\nCooking, Travel\r\n, ",
                        favoriteWinesText = "Pinot Noir\nMalbec",
                    )
                }
                vm.removeOnboardingPhoto()

                // 1) Submit-time !emailVerified guard aborts and jumps back to Step 1 (A-2)
                clearMockFetchCaptures()
                vm.completeOnboarding()
                assertTrue(waitUntil { vm.onboardingDraft.value.currentStep == STEP_VERIFY_EMAIL })
                assertEquals(0, getMockFetchCallCountFor("updateUserProfile"))

                // 2) Now verify email and trigger 2 concurrent completeOnboarding calls -> ONLY 1 POST!
                setMockEmailVerified(true)
                vm.goToOnboardingStep(STEP_PROFILE_PHOTO)
                setMockFetchRoute(
                    pattern = "updateUserProfile",
                    // Server omits isOnboardingComplete -> client must preserve true
                    body = """{"status":"success","data":{"name":"Finley Brooks","email":"$email","phone":"4045552222","isVerified":true}}""",
                    status = 200,
                    delayMs = 80,
                )
                clearMockFetchCaptures()
                vm.completeOnboarding()
                vm.completeOnboarding()
                assertTrue(waitUntil(timeoutMs = 4000) { vm.completedOnboardingInThisSession.value })
                assertEquals(1, getMockFetchCallCountFor("updateUserProfile"))

                // Verify request payload trimming, newline tag parsing, photo removal, preserved aboutMe/birthDate
                val reqBody = getLastMockFetchBodyFor("updateUserProfile")
                val parsed = json.parseToJsonElement(reqBody).jsonObject
                assertEquals("Finley Brooks", parsed["name"]?.jsonPrimitive?.content)
                assertEquals("Sommelier", parsed["profession"]?.jsonPrimitive?.content)
                assertEquals("Cellar Co", parsed["company"]?.jsonPrimitive?.content)
                assertEquals("Original bio", parsed["aboutMe"]?.jsonPrimitive?.content)
                assertEquals("05/12/1991", parsed["birthDate"]?.jsonPrimitive?.content)
                assertEquals("true", parsed["removeProfileImage"]?.jsonPrimitive?.content)
                assertEquals("true", parsed["isOnboardingComplete"]?.jsonPrimitive?.content)
                assertNull(parsed["profileImageUrl"])
                assertNull(parsed["profileImageBitmap"])
                assertNull(parsed["isVerified"], "Client must never send privileged isVerified")
                assertNull(parsed["isMember"], "Client must never send privileged isMember")

                assertEquals(listOf("Jazz", "Cooking", "Travel"), parseCommaSeparatedTags("Jazz\nCooking, Travel\r\n, "))
                assertEquals(listOf("Pinot Noir", "Malbec"), parseCommaSeparatedTags("Pinot Noir\nMalbec"))

                // Post-save profile keeps isOnboardingComplete == true and What's New is suppressed for fresh install
                assertEquals(true, vm.profileData.value?.isOnboardingComplete)
                assertEquals(BuildConfig.VERSION, getSeenWhatsNewVersion(uid))
                assertNull(DraftStorage.loadRawSessionString("wdw_onboarding_draft_$uid"))
            } finally {
                DraftStorage.clearAllUserDrafts()
                localStorage.removeItem(whatsNewSeenKey("uid_finish"))
            }
        }
    }

    // ── Suite 8: Wire DTO & Partial JSON Safety ─────────────────────────────

    @Test
    fun wireDtoOmitsPrivilegedFieldsAndSerializesExplicitNulls() {
        // Omitted isOnboardingComplete decodes as null (never false)
        val partialProfile = json.decodeFromString<UserProfileData>(
            """{"name":"Sam","email":"sam@winedown.app","phone":"4045551234","isVerified":true}""",
        )
        assertNull(partialProfile.isOnboardingComplete)
        assertTrue(partialProfile.isEffectivelyOnboardingComplete)

        val request = UpdateUserProfileRequest(
            name = "Sam",
            email = "sam@winedown.app",
            phone = null,
            aboutMe = null,
            birthDate = null,
            profession = null,
            company = null,
            interests = null,
            favoriteWines = null,
            removeProfileImage = false,
            isOnboardingComplete = true,
        )
        val serialized = json.encodeToString(request)
        val obj = json.parseToJsonElement(serialized).jsonObject

        // Explicit nulls emitted for clearable fields
        assertTrue(obj["phone"] is JsonNull)
        assertTrue(obj["aboutMe"] is JsonNull)
        assertTrue(obj["birthDate"] is JsonNull)
        assertTrue(obj["profession"] is JsonNull)
        assertTrue(obj["company"] is JsonNull)
        assertTrue(obj["interests"] is JsonNull)
        assertTrue(obj["favoriteWines"] is JsonNull)

        // removeProfileImage omitted when false
        assertNull(obj["removeProfileImage"])
        // Privileged fields NEVER emitted
        for (forbidden in listOf("isVerified", "isMember", "hasPassword", "hasPasskey", "passkeyCount", "passkeys")) {
            assertNull(obj[forbidden], "Forbidden server-owned field '$forbidden' must never be serialized")
        }
    }

    // ── Suite 9: Startup Interstitial Policy, UID Scoping & SemVer >= ───────

    @Test
    fun startupInterstitialPolicyUidScopingSemVerAndPasskeyEligibility() {
        val uidA = "UidCaseA_123"
        val uidB = "uidcasea_123"
        try {
            // SemVer >= parsing & monotonic comparison
            val v190 = SemVer.parse("1.9.0")
            val v181 = SemVer.parse("1.8.1")
            assertNotNull(v190)
            assertNotNull(v181)
            assertTrue(v190 > v181)
            assertEquals("1.9.0", SemVer.maxCanonical("1.8.1", "1.9.0"))
            assertEquals("1.9.0", SemVer.maxCanonical("1.9.0", "1.8.1"))

            // UID-scoped What's New preserves Firebase UID case & isolates accounts (CP-3)
            localStorage.removeItem(whatsNewSeenKey(uidA))
            localStorage.removeItem(whatsNewSeenKey(uidB))
            markWhatsNewSeen("1.8.1", uidA)
            assertEquals("1.8.1", getSeenWhatsNewVersion(uidA))
            assertNull(getSeenWhatsNewVersion(uidB))

            // Fresh install 1.8.1 suppresses 1.8.0 & 1.8.1 while showing 1.9.0
            assertFalse(
                shouldShowWhatsNew(
                    currentWebVersion = "1.9.0",
                    whatsNewVersion = "1.8.1",
                    seenVersion = "1.8.1",
                    hasItems = true,
                    featureEnabled = true,
                    didResolveProfile = true,
                    hasLoadedProfile = true,
                    isProfileIncomplete = false,
                    isOnboardingBlocking = false,
                    isEventPromoActive = false,
                    isPasskeyPromptActive = false,
                    suppressForDeepLink = false,
                    isLoggedIn = true,
                ),
            )
            assertFalse(
                shouldShowWhatsNew(
                    currentWebVersion = "1.9.0",
                    whatsNewVersion = "1.8.0",
                    seenVersion = "1.8.1",
                    hasItems = true,
                    featureEnabled = true,
                    didResolveProfile = true,
                    hasLoadedProfile = true,
                    isProfileIncomplete = false,
                    isOnboardingBlocking = false,
                    isEventPromoActive = false,
                    isPasskeyPromptActive = false,
                    suppressForDeepLink = false,
                    isLoggedIn = true,
                ),
            )
            assertTrue(
                shouldShowWhatsNew(
                    currentWebVersion = "1.9.0",
                    whatsNewVersion = "1.9.0",
                    seenVersion = "1.8.1",
                    hasItems = true,
                    featureEnabled = true,
                    didResolveProfile = true,
                    hasLoadedProfile = true,
                    isProfileIncomplete = false,
                    isOnboardingBlocking = false,
                    isEventPromoActive = false,
                    isPasskeyPromptActive = false,
                    suppressForDeepLink = false,
                    isLoggedIn = true,
                ),
            )

            // Incomplete profile, unresolved profile, Event Promo active, or deep link suppress What's New
            assertFalse(
                shouldShowWhatsNew("1.9.0", "1.9.0", "1.8.1", hasItems = true, featureEnabled = true, didResolveProfile = true, hasLoadedProfile = true, isProfileIncomplete = true, isOnboardingBlocking = false, isEventPromoActive = false, isPasskeyPromptActive = false, suppressForDeepLink = false, isLoggedIn = true),
            )
            assertFalse(
                shouldShowWhatsNew("1.9.0", "1.9.0", "1.8.1", hasItems = true, featureEnabled = true, didResolveProfile = false, hasLoadedProfile = false, isProfileIncomplete = false, isOnboardingBlocking = false, isEventPromoActive = false, isPasskeyPromptActive = false, suppressForDeepLink = false, isLoggedIn = true),
            )
            assertFalse(
                shouldShowWhatsNew("1.9.0", "1.9.0", "1.8.1", hasItems = true, featureEnabled = true, didResolveProfile = true, hasLoadedProfile = true, isProfileIncomplete = false, isOnboardingBlocking = false, isEventPromoActive = true, isPasskeyPromptActive = false, suppressForDeepLink = false, isLoggedIn = true),
            )
            assertFalse(
                shouldShowWhatsNew("1.9.0", "1.9.0", "1.8.1", hasItems = true, featureEnabled = true, didResolveProfile = true, hasLoadedProfile = true, isProfileIncomplete = false, isOnboardingBlocking = false, isEventPromoActive = false, isPasskeyPromptActive = false, suppressForDeepLink = true, isLoggedIn = true),
            )
            // Guest web visitor bypasses profile checks
            assertTrue(
                shouldShowWhatsNew("1.9.0", "1.9.0", null, hasItems = true, featureEnabled = true, didResolveProfile = false, hasLoadedProfile = false, isProfileIncomplete = false, isOnboardingBlocking = false, isEventPromoActive = false, isPasskeyPromptActive = false, suppressForDeepLink = false, isLoggedIn = false),
            )

            // Restore Passkeys filtering & Passkey Prompt eligibility (cooldown + permanent opt-out)
            val restoreOnlyProfile = UserProfileData(
                name = "Sam",
                email = "sam@winedown.app",
                hasPasskey = true,
                passkeyCount = 1,
                passkeys = listOf(PasskeyInfo("c1", "Pixel 9 (Restore)", "android", null, null)),
            )
            assertEquals(0, restoreOnlyProfile.nonRestorePasskeyCount)

            val realPasskeyProfile = restoreOnlyProfile.copy(
                passkeyCount = 2,
                passkeys = restoreOnlyProfile.passkeys + PasskeyInfo("c2", "MacBook Pro", "web", null, null),
            )
            assertEquals(1, realPasskeyProfile.nonRestorePasskeyCount)

            assertTrue(
                isPasskeyPromptEligible(
                    armedAfterLogin = true,
                    completedOnboardingInThisSession = false,
                    isProfileIncomplete = false,
                    isOnHomeRoute = true,
                    justLoggedIn = false,
                    didResolveProfile = true,
                    homeInterstitialsSettled = true,
                    isHomeInterstitialActive = false,
                    suppressForDeepLink = false,
                    hasPassword = true,
                    nonRestorePasskeyCount = restoreOnlyProfile.nonRestorePasskeyCount,
                ),
            )
            // Blocked when completedOnboardingInThisSession, blocking modal, real passkey, unsettled, or deep link
            assertFalse(
                isPasskeyPromptEligible(true, completedOnboardingInThisSession = true, isProfileIncomplete = false, isOnHomeRoute = true, justLoggedIn = false, didResolveProfile = true, homeInterstitialsSettled = true, isHomeInterstitialActive = false, suppressForDeepLink = false, hasPassword = true, nonRestorePasskeyCount = 0),
            )
            assertFalse(
                isPasskeyPromptEligible(true, completedOnboardingInThisSession = false, isProfileIncomplete = false, isOnHomeRoute = true, justLoggedIn = false, didResolveProfile = true, homeInterstitialsSettled = true, isHomeInterstitialActive = true, suppressForDeepLink = false, hasPassword = true, nonRestorePasskeyCount = 0),
            )
            assertFalse(
                isPasskeyPromptEligible(true, completedOnboardingInThisSession = false, isProfileIncomplete = false, isOnHomeRoute = true, justLoggedIn = false, didResolveProfile = true, homeInterstitialsSettled = true, isHomeInterstitialActive = false, suppressForDeepLink = false, hasPassword = true, nonRestorePasskeyCount = 1),
            )
            assertFalse(
                isPasskeyPromptEligible(true, completedOnboardingInThisSession = false, isProfileIncomplete = false, isOnHomeRoute = true, justLoggedIn = false, didResolveProfile = true, homeInterstitialsSettled = false, isHomeInterstitialActive = false, suppressForDeepLink = false, hasPassword = true, nonRestorePasskeyCount = 0),
            )
            assertFalse(
                isPasskeyPromptEligible(true, completedOnboardingInThisSession = false, isProfileIncomplete = false, isOnHomeRoute = true, justLoggedIn = false, didResolveProfile = true, homeInterstitialsSettled = true, isHomeInterstitialActive = false, suppressForDeepLink = true, hasPassword = true, nonRestorePasskeyCount = 0),
            )
            assertEquals(30L * 24L * 60L * 60L * 1_000L, PASSKEY_PROMPT_COOLDOWN_MS)
        } finally {
            localStorage.removeItem(whatsNewSeenKey(uidA))
            localStorage.removeItem(whatsNewSeenKey(uidB))
        }
    }

    // ── Suite 10: Strict 403 profile_incomplete & Auth Error Parsing (CP-2/CP-4)

    @Test
    fun strictProfileIncompleteDetectionAndAuthErrorParsing() = runTest {
        // Error extraction prefers human message over machine error code
        val body1 = """{"error":"profile_incomplete","message":"Please verify your email first."}"""
        assertEquals("profile_incomplete", extractErrorCode(body1))
        assertEquals("Please verify your email first.", extractErrorMessage(body1, "fallback"))

        val nested = """{"error":{"code":"PROFILE_INCOMPLETE","message":"Complete your profile."}}"""
        assertEquals("PROFILE_INCOMPLETE", extractErrorCode(nested))
        assertEquals("Complete your profile.", extractErrorMessage(nested, "fallback"))

        // CP-2: Reject empty 403 and App Check verification errors!
        assertFalse(isProfileIncompleteStreamError(403, null, ""))
        assertFalse(isProfileIncompleteStreamError(403, null, "App Check verification failed"))
        assertFalse(isProfileIncompleteRsvpError(403, null, "App Check verification failed"))
        assertTrue(isProfileIncompleteStreamError(403, extractErrorCode(body1), extractErrorMessage(body1, "")))
        assertTrue(isProfileIncompleteStreamError(403, extractErrorCode(nested), extractErrorMessage(nested, "")))
        assertTrue(isProfileIncompleteStreamError(403, null, "Please verify your email to chat"))
        assertTrue(isProfileIncompleteRsvpError(403, extractErrorCode(body1), extractErrorMessage(body1, "")))

        // CP-4: Email validation, normalization & full-name split
        assertTrue(isValidEmailFormat("  Alice@Example.COM  "))
        assertFalse(isValidEmailFormat("abc"))
        assertFalse(isValidEmailFormat("alice@localhost"))
        assertEquals("alice@example.com", normalizeAuthEmail("  Alice@Example.COM  "))
        assertEquals("Jordan" to "Blake", splitFullName("  Jordan   Blake  "))
        assertEquals("Cher" to "", splitFullName("Cher"))
        assertEquals("Mary" to "Jane Watson", splitFullName("Mary Jane Watson"))

        withTestBridgeHarness {
            val email = "chatgate@winedown.app"
            configurePersistedSessionBoot("uid_chatgate", email)
            setMockFetchRoute(
                pattern = "fetchUserProfile",
                body = """{"name":"Gate User","email":"$email","phone":"4045551234","isVerified":true,"isOnboardingComplete":true}""",
            )
            // registerWithEmailPassword surfaces non-409 4xx message
            setMockFetchRoute(
                pattern = "registerWithEmailPassword",
                body = """{"error":"weak_password","message":"Password must be at least 8 characters."}""",
                status = 400,
            )
            val repo = createTestAppRepository()
            assertTrue(waitUntil { repo.initialLoadComplete.value })
            val regResult = repo.registerWithEmailPassword(EmailPasswordRequest("new@winedown.app", "short"))
            assertTrue(
                regResult is ApiResult.Error && regResult.message.contains("at least 8 characters"),
                "Expected 400 registration message, got $regResult",
            )

            // MessagingViewModel initial 403 profile_incomplete -> sets profileIncompleteError without sign-out
            setMockFetchRoute(
                pattern = "generatestreamtoken",
                body = """{"error":"profile_incomplete","message":"Verify your email to chat."}""",
                status = 403,
            )
            val authVm = AuthPageViewModel(repo)
            assertTrue(waitUntil { authVm.profileData.value != null }, "Profile did not load")
            val msgVm = MessagingViewModel(repo, authVm)
            msgVm.connectToChat()
            assertTrue(
                waitUntil { msgVm.profileIncompleteError.value == "Verify your email to chat." },
                "Expected profileIncompleteError='Verify your email to chat.', got ${msgVm.profileIncompleteError.value} / err=${msgVm.error.value}",
            )
            assertEquals(0, getMockFirebaseSignOutCount())

            // Recovery via clearProfileIncompleteAndReconnect -> connects cleanly
            setMockFetchRoute(
                pattern = "generatestreamtoken",
                body = """{"apiKey":"test-key","token":"tok-1","userId":"uid_chatgate","isTestUser":false}""",
                status = 200,
            )
            msgVm.clearProfileIncompleteAndReconnect()
            assertTrue(
                waitUntil { msgVm.streamToken.value != null && msgVm.profileIncompleteError.value == null },
                "Expected reconnect to succeed, err=${msgVm.error.value}",
            )
            assertTrue(hasMockStreamTokenProvider(), "Expected tokenProvider to be captured")

            // Background tokenProvider 403 profile_incomplete -> disconnects Stream, sets profileIncompleteError, does NOT sign out
            setMockFetchRoute(
                pattern = "generatestreamtoken",
                body = """{"error":"profile_incomplete","message":"Profile requires verification."}""",
                status = 403,
            )
            var rejected = false
            try {
                invokeMockStreamTokenProvider().await<JsString>()
            } catch (_: Throwable) {
                rejected = true
            }
            assertTrue(rejected, "Expected background tokenProvider to reject")
            assertTrue(
                waitUntil { msgVm.profileIncompleteError.value == "Profile requires verification." },
                "Expected background profileIncompleteError, got ${msgVm.profileIncompleteError.value}",
            )
            assertTrue(getMockStreamDisconnectCount() >= 1, "Expected Stream disconnect count >= 1")
            assertEquals(0, getMockFirebaseSignOutCount())

            // Vino Bot RSVP 403 profile_incomplete -> sets actionable vinoRsvpProfileIncompleteMessage
            setMockFetchRoute(
                pattern = "addRsvpToEvent",
                body = """{"error":"profile_incomplete","message":"Finish onboarding to RSVP."}""",
                status = 403,
            )
            msgVm.submitVinoRsvp(messageId = "msg-1", eventId = 42L, guestsCount = 1)
            assertTrue(
                waitUntil { msgVm.vinoRsvpProfileIncompleteMessage.value == "Finish onboarding to RSVP." },
                "Expected vinoRsvpProfileIncompleteMessage, got ${msgVm.vinoRsvpProfileIncompleteMessage.value}",
            )
        }
    }

    // ── Suite 11: ProfilePage Self-Graduation, Non-US Phone & Sign-Out Isolation

    @Test
    fun profileSelfGraduationNonUsPhoneAndSignOutIsolation() = runTest {
        // Never downgrades true -> false
        assertEquals(true, computeOnboardingComplete(existingComplete = true, name = "", phone = "", isVerified = false))
        // Graduates null/false -> true when name + 10-digit US or non-US phone + verified are satisfied
        assertEquals(true, computeOnboardingComplete(existingComplete = null, name = "Jordan", phone = "+1 (404) 555-1234", isVerified = true))
        assertEquals(true, computeOnboardingComplete(existingComplete = false, name = "Jordan", phone = "+44 20 7946 0958", isVerified = true))
        assertNull(computeOnboardingComplete(existingComplete = null, name = "Jordan", phone = "4045551234", isVerified = false))

        withTestBridgeHarness {
            try {
                DraftStorage.clearAllUserDrafts()
                val email = "intl@winedown.app"
                configurePersistedSessionBoot("uid_intl", email)
                setMockFetchRoute(
                    pattern = "fetchUserProfile",
                    body = """{"name":"Clara","email":"$email","phone":"+44 20 7946 0958","isVerified":true,"isOnboardingComplete":true}""",
                )
                val repo = createTestAppRepository()
                assertTrue(waitUntil { repo.initialLoadComplete.value })
                val vm = AuthPageViewModel(repo)
                assertTrue(waitUntil { vm.profileData.value != null })

                // beginProfileEdit preserves non-US phone untouched
                vm.beginProfileEdit(vm.profileData.value)
                assertEquals("+44 20 7946 0958", vm.profileEditDraft.value.phone)
                assertEquals("+44 20 7946 0958", vm.profileEditDraft.value.initialPhoneRaw)
                assertFalse(vm.profileEditDraft.value.phoneEdited)

                // Sign-out wipes all session state and storage cleanly
                vm.logout()
                assertTrue(vm.uiState.value is LoginUIState.Idle)
                assertNull(vm.profileData.value)
                assertFalse(vm.didResolveProfile.value)
                assertFalse(vm.completedOnboardingInThisSession.value)
                assertFalse(vm.armedPasskeyPromptAfterLogin.value)
                assertNull(DraftStorage.loadRawSessionString("wdw_onboarding_draft_uid_intl"))
            } finally {
                DraftStorage.clearAllUserDrafts()
            }
        }
    }

    // ── Suite 12: Programmatic WCAG AA Contrast & Compose UI Semantics ──────

    private fun srgbChannelToLinear(c: Float): Double {
        val v = c.toDouble()
        return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    private fun relativeLuminance(color: Color): Double =
        0.2126 * srgbChannelToLinear(color.red) +
            0.7152 * srgbChannelToLinear(color.green) +
            0.0722 * srgbChannelToLinear(color.blue)

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    @Test
    fun wcagAaContrastGuaranteesHoldInLightAndDarkThemes() = runComposeUiTest {
        data class ThemeSnapshot(
            val isDark: Boolean,
            val background: Color,
            val surface: Color,
            val surfaceVariant: Color,
            val onBackground: Color,
            val onSurface: Color,
            val onSurfaceVariant: Color,
            val accent: Color,
            val accentSurface: Color,
            val bannerFill: Color,
            val disabledFill: Color,
            val disabledText: Color,
            val success: Color,
            val successSurface: Color,
            val danger: Color,
            val dangerSurface: Color,
        )

        var lightSnap: ThemeSnapshot? = null
        var darkSnap: ThemeSnapshot? = null

        setContent {
            WdwTheme(isDark = false) {
                val cs = MaterialTheme.colorScheme
                lightSnap = ThemeSnapshot(
                    isDark = false,
                    background = cs.background,
                    surface = cs.surface,
                    surfaceVariant = cs.surfaceVariant,
                    onBackground = cs.onBackground,
                    onSurface = cs.onSurface,
                    onSurfaceVariant = cs.onSurfaceVariant,
                    accent = wdwAccentColor(false),
                    accentSurface = wdwAccentSurface(false),
                    bannerFill = wdwBannerFill(false),
                    disabledFill = wdwDisabledButtonFill(false),
                    disabledText = wdwDisabledButtonText(false),
                    success = wdwSuccessColor(false),
                    successSurface = wdwSuccessSurface(false),
                    danger = wdwDangerColor(false),
                    dangerSurface = wdwDangerSurface(false),
                )
            }
            WdwTheme(isDark = true) {
                val cs = MaterialTheme.colorScheme
                darkSnap = ThemeSnapshot(
                    isDark = true,
                    background = cs.background,
                    surface = cs.surface,
                    surfaceVariant = cs.surfaceVariant,
                    onBackground = cs.onBackground,
                    onSurface = cs.onSurface,
                    onSurfaceVariant = cs.onSurfaceVariant,
                    accent = wdwAccentColor(true),
                    accentSurface = wdwAccentSurface(true),
                    bannerFill = wdwBannerFill(true),
                    disabledFill = wdwDisabledButtonFill(true),
                    disabledText = wdwDisabledButtonText(true),
                    success = wdwSuccessColor(true),
                    successSurface = wdwSuccessSurface(true),
                    danger = wdwDangerColor(true),
                    dangerSurface = wdwDangerSurface(true),
                )
            }
        }
        waitForIdle()

        val snapshots = listOfNotNull(lightSnap, darkSnap)
        assertEquals(2, snapshots.size)

        for (snap in snapshots) {
            val mode = if (snap.isDark) "Dark" else "Light"
            assertTrue(
                contrastRatio(snap.onSurface, snap.surface) >= 7.0,
                "$mode primary text on surface must be >= 7.0:1",
            )
            assertTrue(
                contrastRatio(snap.onBackground, snap.background) >= 7.0,
                "$mode primary text on background must be >= 7.0:1",
            )
            assertTrue(
                contrastRatio(snap.onSurfaceVariant, snap.surface) >= 4.5,
                "$mode secondary text on surface must be >= 4.5:1",
            )
            assertTrue(
                contrastRatio(Color.White, snap.bannerFill) >= 4.5,
                "$mode white text on banner/CTA fill must be >= 4.5:1",
            )
            assertTrue(
                contrastRatio(Color.White, WdwBurgundy) >= 4.5,
                "$mode white text on WdwBurgundy must be >= 4.5:1",
            )
            assertTrue(
                contrastRatio(snap.accent, snap.background) >= 4.5,
                "$mode accent text on background must be >= 4.5:1",
            )
            assertTrue(
                contrastRatio(snap.accent, snap.surface) >= 4.5,
                "$mode accent text on surface must be >= 4.5:1",
            )
            assertTrue(
                contrastRatio(snap.accent, snap.surfaceVariant) >= 4.5,
                "$mode accent text on surfaceVariant must be >= 4.5:1",
            )
            assertTrue(
                contrastRatio(snap.accent, snap.accentSurface) >= 4.5,
                "$mode accent text on accentSurface must be >= 4.5:1",
            )
            assertTrue(
                contrastRatio(snap.disabledText, snap.disabledFill) >= 4.5,
                "$mode disabled button text on disabled fill must be >= 4.5:1",
            )
            assertTrue(
                contrastRatio(snap.success, snap.successSurface) >= 4.5,
                "$mode success text on successSurface must be >= 4.5:1",
            )
            assertTrue(
                contrastRatio(snap.danger, snap.dangerSurface) >= 4.5,
                "$mode danger text on dangerSurface must be >= 4.5:1",
            )
        }
    }

    @Test
    fun onboardingWizardAndSignUpUiSemanticsMatchSpec() = runComposeUiTest {
        withTestBridgeHarness {
            try {
                DraftStorage.clearAllUserDrafts()
                val email = "ui@winedown.app"
                configurePersistedSessionBoot("uid_ui", email)
                val repo = createTestAppRepository()
                assertTrue(awaitCondition { repo.initialLoadComplete.value })
                val vm = AuthPageViewModel(repo)
                vm.updateOnboardingDraft {
                    it.copy(
                        currentStep = STEP_ESSENTIALS,
                        name = "",
                        phone = "",
                        userEmail = email,
                        emailVerified = true,
                        hasPrefilledProfile = true,
                    )
                }

                setContent {
                    WdwTheme(isDark = false) {
                        CompositionLocalProvider(
                            LocalFeatureFlags provides FeatureFlags(onboardingEnforcement = true),
                        ) {
                            OnboardingWizardScreen(
                                profile = null,
                                userEmail = email,
                                viewModel = vm,
                                onFinishLater = {},
                                onSignOut = {},
                                onCompleted = {},
                            )
                        }
                    }
                }
                waitForIdle()

                // Merged OnboardingProgressBar semantics on Step 0
                val progressNode = onNodeWithContentDescription("Onboarding progress")
                progressNode.assertIsDisplayed()
                assertEquals(
                    "Step 1 of 4, Essentials",
                    progressNode.fetchSemanticsNode().config[SemanticsProperties.StateDescription],
                )
                onNodeWithText("Next").assertIsNotEnabled()
                onNodeWithText("Finish Later").assertIsDisplayed()
                onNodeWithText("Sign Out").assertIsDisplayed()

                // Fill valid Step 0 -> Next becomes enabled
                vm.updateOnboardingName("Taylor Reed")
                vm.updateOnboardingPhone("4045551234")
                waitForIdle()
                onNodeWithText("Next").assertIsEnabled()

                // Jump to Step 2 -> Skip button is visible
                vm.goToOnboardingStep(STEP_ABOUT_AND_TASTES)
                waitForIdle()
                onNodeWithText("Skip").assertIsDisplayed()

                // Jump to Step 3 -> Finish button shown, Skip absent
                vm.goToOnboardingStep(STEP_PROFILE_PHOTO)
                waitForIdle()
                onNodeWithText("Finish").assertIsDisplayed()
                assertEquals(0, onAllNodesWithText("Skip").fetchSemanticsNodes().size)

                // Sign Out confirmation modal
                onNodeWithText("Sign Out").performClick()
                waitForIdle()
                onNodeWithText("Sign Out?").assertIsDisplayed()
                onNodeWithText("Cancel").performClick()
                waitForIdle()
            } finally {
                DraftStorage.clearAllUserDrafts()
            }
        }
    }

    @Test
    fun signUpScreenEnforcesEightCharPasswordAndConfirmMatch() = runComposeUiTest {
        withTestBridgeHarness {
            val repo = createTestAppRepository()
            assertTrue(awaitCondition { repo.initialLoadComplete.value })
            val vm = AuthPageViewModel(repo)
            val emailState = TextFieldState(initialText = "invalid-email")

            setContent {
                WdwTheme(isDark = true) {
                    OtherSignInOptionsScreen(
                        onBack = {},
                        viewModel = vm,
                        onLoginSuccess = {},
                        emailState = emailState,
                        isSignUpOverride = true,
                    )
                }
            }
            waitForIdle()

            // Invalid email -> inline error and disabled CTA
            onNodeWithText("Enter a valid email address").assertIsDisplayed()
            onNodeWithText("Minimum 8 characters").assertIsDisplayed()
            onNode(hasText("Create Account") and hasClickAction()).assertIsNotEnabled()
        }
    }

    @Test
    fun safeFirebaseUserUnwrapsUserCredentialAndSurvivesRegistrationAndSignOut() = runTest {
        val rawCred = jsMakeRawUserCredential("uid_cred_1", "newuser@winedown.app", false)
        val parsedCred = rawCred.toSafeFirebaseUser()
        assertNotNull(parsedCred)
        assertEquals("uid_cred_1", parsedCred.uid)
        assertEquals("newuser@winedown.app", parsedCred.email)
        assertFalse(parsedCred.emailVerified)

        val emptyObj = jsMakeEmptyJsObject()
        assertNull(emptyObj.toSafeFirebaseUser())
        val nullJs: JsAny? = null
        assertNull(nullJs.toSafeFirebaseUser())

        withTestBridgeHarness {
            val email = "fresh-signup@winedown.app"
            configureMockSignIn(email = email, fireNullOnObserve = true, signInDelayMs = 10)
            setMockEmailVerified(false)
            setMockFetchRoute(
                pattern = "registerWithEmailPassword",
                body = """{"token":"custom-signup-tok"}""",
            )
            setMockFetchRoute(
                pattern = "fetchUserProfile",
                body = """{"name":"","email":"$email","phone":"","isVerified":false}""",
            )
            val repo = createTestAppRepository()
            assertTrue(waitUntil { repo.initialLoadComplete.value })
            val vm = AuthPageViewModel(repo)
            assertTrue(waitUntil { vm.isAuthReady.value })

            vm.registerWithEmailPassword(email, "Password26")
            assertTrue(
                waitUntil(timeoutMs = 3000) { vm.uiState.value is LoginUIState.Authenticated },
                "Expected registerWithEmailPassword to handle UserCredential without Wasm illegal cast; got ${vm.uiState.value}",
            )
            assertEquals("uid_fresh_signup_winedown_app", vm.currentUid.value)
            assertEquals(email, vm.email.value)

            // signOut resolves undefined in Firebase JS SDK — must complete cleanly without illegal cast
            vm.logout()
            assertTrue(vm.uiState.value is LoginUIState.Idle)
            assertNull(vm.currentUid.value)
        }
    }

    // ── Suite 13: Email Verification Audit Hardening Regressions (P0/P1/P2) ─

    @Test
    fun step1ReloadRevocationCompletesFullLogoutAndCachePurge() = runTest {
        withTestBridgeHarness {
            installMockInMemoryCacheBridge()
            var vm: AuthPageViewModel? = null
            try {
                DraftStorage.clearAllUserDrafts()
                val email = "revoked-step1@winedown.app"
                val uid = "uid_revoked_step1"
                configurePersistedSessionBoot(uid, email)
                setMockEmailVerified(false)
                setMockFetchRoute(
                    pattern = "fetchUserProfile",
                    body = """{"name":"Revoked User","email":"$email","phone":"4045550199","isVerified":false}""",
                )
                val repo = createTestAppRepository()
                assertTrue(waitUntil { repo.initialLoadComplete.value })
                val createdVm = AuthPageViewModel(repo)
                vm = createdVm
                assertTrue(waitUntil { createdVm.profileData.value != null })

                createdVm.prefillOnboardingFromProfile(createdVm.profileData.value, email)
                assertEquals(STEP_VERIFY_EMAIL, createdVm.onboardingDraft.value.currentStep)
                assertNotNull(DraftStorage.loadRawSessionString("wdw_onboarding_draft_$uid"))

                // Seed both user_profile & chat caches to verify BOTH clearAllUserCaches() awaits complete
                val cachedProfile = createdVm.profileData.value
                assertNotNull(cachedProfile)
                LocalCacheStore.saveUserProfile(email, cachedProfile)
                LocalCacheStore.saveChatJson(uid, "channels", """[{"id":"general"}]""")
                assertNotNull(LocalCacheStore.loadUserProfile(email))
                assertNotNull(LocalCacheStore.loadChatJson(uid, "channels"))

                val revokedEvents = mutableListOf<String>()
                val collectJob = launch {
                    createdVm.sessionRevokedEvents.collect { revokedEvents.add(it) }
                }

                // Trigger reload revocation from inside foregroundCheckJob (P0-1 self-cancellation guard)
                setMockReloadBehavior(
                    errorCode = "auth/id-token-revoked",
                    errorMessage = "Session revoked by admin",
                )
                createdVm.onVerificationStepForegrounded()
                assertTrue(
                    waitUntil(timeoutMs = 3000) {
                        revokedEvents.isNotEmpty() && getMockFirebaseSignOutCount() == 1
                    },
                    "Step 1 reload revocation must NOT self-cancel logout(); signOutCount=${getMockFirebaseSignOutCount()}",
                )
                assertTrue(createdVm.uiState.value is LoginUIState.Idle)
                assertNull(createdVm.profileData.value)
                assertNull(DraftStorage.loadRawSessionString("wdw_onboarding_draft_$uid"))
                assertNull(LocalCacheStore.loadUserProfile(email))
                assertNull(LocalCacheStore.loadChatJson(uid, "channels"))
                collectJob.cancel()
            } finally {
                vm?.detachForTest()
                DraftStorage.clearAllUserDrafts()
            }
        }
    }

    @Test
    fun transientGetIdTokenErrorsAndRecoverable401DoNotForceLogout() = runTest {
        withTestBridgeHarness {
            try {
                DraftStorage.clearAllUserDrafts()
                val email = "token-retry@winedown.app"
                var fakeNowMs = 1_850_000_000_000L
                configurePersistedSessionBoot("uid_token_retry", email)
                setMockEmailVerified(false)
                setMockFetchRoute(
                    pattern = "fetchUserProfile",
                    body = """{"name":"Token Tester","email":"$email","phone":"4045550111","isVerified":false}""",
                )
                val repo = createTestAppRepository()
                assertTrue(waitUntil { repo.initialLoadComplete.value })
                val vm = AuthPageViewModel(repo, nowMsProvider = { fakeNowMs })
                assertTrue(waitUntil { vm.profileData.value != null })
                vm.prefillOnboardingFromProfile(vm.profileData.value, email)

                // 1) Transient auth/network-request-failed from getIdToken must NOT sign out
                setMockIdTokenBehavior(
                    errorCode = "auth/network-request-failed",
                    errorMessage = "A network error occurred",
                )
                vm.sendOnboardingVerificationEmail()
                assertTrue(waitUntil {
                    vm.onboardingDraft.value.errorMessage?.contains("internet connection", ignoreCase = true) == true
                })
                assertEquals(0, getMockFirebaseSignOutCount())
                assertTrue(vm.uiState.value is LoginUIState.Authenticated)

                // 2) Recoverable HTTP 401 -> retries ONCE with forceRefresh=true and succeeds
                resetMockVerificationCounters()
                clearMockFetchCaptures()
                setMockIdTokenBehavior(
                    token = "stale-cached-token",
                    forceRefreshToken = "fresh-refreshed-token",
                )
                enqueueMockFetchRoute(
                    pattern = "sendEmailVerification",
                    body = """{"error":"ID token expired","code":"auth/id-token-expired"}""",
                    status = 401,
                )
                enqueueMockFetchRoute(
                    pattern = "sendEmailVerification",
                    body = """{"sent":true,"alreadyVerified":false}""",
                    status = 200,
                )
                vm.sendOnboardingVerificationEmail()
                assertTrue(waitUntil { vm.onboardingDraft.value.verificationEmailSent })
                assertEquals(2, getMockFetchCallCountFor("sendEmailVerification"))
                assertEquals(1, getMockForceRefreshIdTokenCalls())
                assertEquals(
                    "Bearer fresh-refreshed-token",
                    getLastMockFetchAuthHeaderFor("sendEmailVerification"),
                )
                assertEquals(0, getMockFirebaseSignOutCount())

                // 3) Transient 401 auth/internal-error even after retry -> Error, NOT SessionRevoked
                vm.updateOnboardingDraft {
                    it.copy(
                        resendCooldownEndMs = 0L,
                        resendCooldownSeconds = 0,
                        errorMessage = null,
                    )
                }
                setMockFetchRoute(
                    pattern = "sendEmailVerification",
                    body = """{"error":"Transient certificate fetch failure","code":"auth/internal-error"}""",
                    status = 401,
                )
                vm.sendOnboardingVerificationEmail()
                assertTrue(waitUntil {
                    vm.onboardingDraft.value.errorMessage?.contains("certificate", ignoreCase = true) == true
                })
                assertEquals(0, getMockFirebaseSignOutCount())
                assertTrue(vm.uiState.value is LoginUIState.Authenticated)

                // 4) Revoked getIdToken error DOES force logout cleanly
                vm.updateOnboardingDraft { it.copy(errorMessage = null) }
                setMockIdTokenBehavior(
                    errorCode = "auth/user-disabled",
                    errorMessage = "Account disabled",
                )
                vm.sendOnboardingVerificationEmail()
                assertTrue(waitUntil { getMockFirebaseSignOutCount() == 1 })
                assertTrue(vm.uiState.value is LoginUIState.Idle)
            } finally {
                DraftStorage.clearAllUserDrafts()
            }
        }
    }

    @Test
    fun http429RetryAfterMsHeaderAndCooldownFormattingUpTo300s() = runTest {
        // Pure helper assertions for >60s cooldowns & formatting
        val baseMs = 1_900_000_000_000L
        assertEquals(240, remainingCooldownSeconds(baseMs + 240_000L, baseMs))
        assertEquals(MAX_RESEND_COOLDOWN_SECONDS, remainingCooldownSeconds(baseMs + 900_000L, baseMs))
        assertEquals("45s", formatResendCooldown(45))
        assertEquals("60s", formatResendCooldown(60))
        assertEquals("1m 1s", formatResendCooldown(61))
        assertEquals("2m 15s", formatResendCooldown(135))
        assertEquals("5m", formatResendCooldown(300))

        withTestBridgeHarness {
            try {
                DraftStorage.clearAllUserDrafts()
                val email = "ratelimit@winedown.app"
                var fakeNowMs = baseMs
                configurePersistedSessionBoot("uid_ratelimit", email)
                setMockEmailVerified(false)
                setMockFetchRoute(
                    pattern = "fetchUserProfile",
                    body = """{"name":"Rate Limit","email":"$email","phone":"4045550122","isVerified":false}""",
                )
                val repo = createTestAppRepository()
                assertTrue(waitUntil { repo.initialLoadComplete.value })
                val vm = AuthPageViewModel(repo, nowMsProvider = { fakeNowMs })
                assertTrue(waitUntil { vm.profileData.value != null })
                vm.prefillOnboardingFromProfile(vm.profileData.value, email)

                // 1) JSON retryAfterMs (135,000 ms -> 135s, no Retry-After header)
                setMockFetchRoute(
                    pattern = "sendEmailVerification",
                    body = """{"error":"Too many attempts","retryAfterMs":135000}""",
                    status = 429,
                )
                vm.sendOnboardingVerificationEmail()
                assertTrue(waitUntil { vm.onboardingDraft.value.resendCooldownSeconds == 135 })

                // 2) HTTP Retry-After header (180s) takes precedence
                vm.updateOnboardingDraft {
                    it.copy(resendCooldownEndMs = 0L, resendCooldownSeconds = 0, errorMessage = null)
                }
                setMockFetchRoute(
                    pattern = "sendEmailVerification",
                    body = """{"error":"Rate limit exceeded"}""",
                    status = 429,
                    headersJson = """{"Retry-After":"180"}""",
                )
                vm.sendOnboardingVerificationEmail()
                assertTrue(waitUntil { vm.onboardingDraft.value.resendCooldownSeconds == 180 })
                vm.stopAllOnboardingBackgroundTasks()
            } finally {
                DraftStorage.clearAllUserDrafts()
            }
        }
    }

    @Test
    fun onboardingStep1UiDisplaysOver60sAndExact60sCooldownLabels() = runComposeUiTest {
        withTestBridgeHarness {
            try {
                DraftStorage.clearAllUserDrafts()
                val email = "cooldown-ui@winedown.app"
                val fakeNowMs = 1_910_000_000_000L
                configurePersistedSessionBoot("uid_cooldown_ui", email)
                setMockEmailVerified(false)
                val repo = createTestAppRepository()
                assertTrue(awaitCondition { repo.initialLoadComplete.value })
                val vm = AuthPageViewModel(repo, nowMsProvider = { fakeNowMs })
                vm.updateOnboardingDraft {
                    it.copy(
                        currentStep = STEP_VERIFY_EMAIL,
                        name = "Cool Down",
                        phone = "4045550123",
                        userEmail = email,
                        emailVerified = false,
                        verificationEmailSent = true,
                        resendCooldownEndMs = fakeNowMs + 135_000L,
                        resendCooldownSeconds = 135,
                        hasPrefilledProfile = true,
                    )
                }

                setContent {
                    WdwTheme(isDark = false) {
                        CompositionLocalProvider(
                            LocalFeatureFlags provides FeatureFlags(onboardingEnforcement = true),
                        ) {
                            OnboardingWizardScreen(
                                profile = null,
                                userEmail = email,
                                viewModel = vm,
                                onFinishLater = {},
                                onSignOut = {},
                                onCompleted = {},
                            )
                        }
                    }
                }
                waitForIdle()
                onNodeWithText("Resend in 2m 15s").assertIsDisplayed()
                onNodeWithText("Resend in 2m 15s").assertIsNotEnabled()

                // Exact 60s retains natural "Resend in 60s" copy
                vm.updateOnboardingDraft {
                    it.copy(
                        resendCooldownEndMs = fakeNowMs + 60_000L,
                        resendCooldownSeconds = 60,
                    )
                }
                waitForIdle()
                onNodeWithText("Resend in 60s").assertIsDisplayed()
                vm.stopAllOnboardingBackgroundTasks()
            } finally {
                DraftStorage.clearAllUserDrafts()
            }
        }
    }

    @Test
    fun verificationConcurrencyGuardsAlreadyVerifiedFallbackAndUnmountCancellation() = runTest {
        withTestBridgeHarness {
            var vmRef: AuthPageViewModel? = null
            try {
                DraftStorage.clearAllUserDrafts()
                val email = "concurrency@winedown.app"
                var fakeNowMs = 1_920_000_000_000L
                configurePersistedSessionBoot("uid_concurrency", email)
                setMockEmailVerified(false)
                setMockFetchRoute(
                    pattern = "fetchUserProfile",
                    body = """{"name":"Connie","email":"$email","phone":"4045550133","isVerified":false}""",
                )
                val repo = createTestAppRepository()
                assertTrue(waitUntil { repo.initialLoadComplete.value })
                val vm = AuthPageViewModel(repo, nowMsProvider = { fakeNowMs })
                vmRef = vm
                assertTrue(waitUntil { vm.profileData.value != null })
                vm.prefillOnboardingFromProfile(vm.profileData.value, email)
                clearMockFetchCaptures()

                // 1) Synchronous in-flight guard: rapid double call fires ONLY 1 POST
                armMockFetchDeferred("sendEmailVerification")
                vm.sendOnboardingVerificationEmail()
                assertTrue(vm.onboardingDraft.value.isVerificationEmailPending)
                assertTrue(vm.isSendingVerificationEmail.value)
                vm.sendOnboardingVerificationEmail()
                assertTrue(waitUntil { getMockFetchCallCountFor("sendEmailVerification") == 1 })
                assertEquals(1, getMockFetchCallCountFor("sendEmailVerification"))

                // 2) stopAllOnboardingBackgroundTasks cancels in-flight send & resets flags cleanly
                vm.stopAllOnboardingBackgroundTasks()
                assertFalse(vm.isSendingVerificationEmail.value)
                assertFalse(vm.onboardingDraft.value.isVerificationEmailPending)
                resolveMockFetchDeferred(
                    pattern = "sendEmailVerification",
                    body = """{"sent":true,"alreadyVerified":false}""",
                    status = 200,
                )
                realDelay(40)
                assertFalse(vm.onboardingDraft.value.verificationEmailSent, "Cancelled send must not mutate state after unmount")
                assertEquals(0, vm.onboardingDraft.value.resendCooldownSeconds)

                // 3) Manual checkVerificationNow mid-foreground reload does NOT kill foreground/polling;
                //    and window.focus does NOT cancel manual check!
                armMockReloadDeferred()
                setMockFetchRoute(
                    pattern = "sendEmailVerification",
                    body = """{"sent":true,"alreadyVerified":false}""",
                    status = 200,
                )
                val reloadsStart = getMockReloadCalls()
                vm.onVerificationStepForegrounded()
                assertTrue(waitUntil { getMockReloadCalls() == reloadsStart + 1 })
                // Click "I've Verified" while foreground reload is suspended -> separate manualCheckJob
                vm.checkVerificationNow()
                assertTrue(vm.onboardingDraft.value.isCheckingVerification)
                // Passive window.focus must NOT cancel manual check
                vm.onVerificationStepForegrounded(fromFocusEvent = true)
                assertTrue(vm.onboardingDraft.value.isCheckingVerification)
                resolveMockReloadDeferred()
                assertTrue(waitUntil { !vm.onboardingDraft.value.isCheckingVerification })
                // Foreground reload still finished and triggered auto-send + polling
                assertTrue(waitUntil { vm.onboardingDraft.value.verificationEmailSent })
                vm.stopAllOnboardingBackgroundTasks()

                // 4) AlreadyVerified when reloadCurrentUser fails -> falls back to fetchProfile!
                vm.updateOnboardingDraft {
                    it.copy(
                        emailVerified = false,
                        resendCooldownEndMs = 0L,
                        resendCooldownSeconds = 0,
                        errorMessage = null,
                    )
                }
                setMockEmailVerified(false)
                setMockReloadBehavior(
                    errorCode = "auth/network-request-failed",
                    errorMessage = "Transient reload error",
                )
                setMockFetchRoute(
                    pattern = "sendEmailVerification",
                    body = """{"sent":false,"alreadyVerified":true}""",
                    status = 200,
                )
                // 4a) Profile still unverified -> surfaces non-blocking guidance (no silent stall!)
                setMockFetchRoute(
                    pattern = "fetchUserProfile",
                    body = """{"name":"Connie","email":"$email","phone":"4045550133","isVerified":false}""",
                )
                vm.sendOnboardingVerificationEmail()
                assertTrue(waitUntil {
                    vm.onboardingDraft.value.errorMessage?.contains("already verified", ignoreCase = true) == true
                })
                assertFalse(vm.onboardingDraft.value.emailVerified)

                // 4b) Profile confirms isVerified=true -> fallback unlocks Step 1 cleanly!
                vm.updateOnboardingDraft { it.copy(errorMessage = null) }
                setMockFetchRoute(
                    pattern = "fetchUserProfile",
                    body = """{"name":"Connie","email":"$email","phone":"4045550133","isVerified":true}""",
                )
                vm.sendOnboardingVerificationEmail()
                assertTrue(waitUntil { vm.onboardingDraft.value.emailVerified })
                assertNull(vm.onboardingDraft.value.errorMessage)
            } finally {
                vmRef?.detachForTest()
                DraftStorage.clearAllUserDrafts()
            }
        }
    }

    @Test
    fun profilePageVerificationFlowHandlesSentAlreadyVerifiedRateLimitedOfflineAndRevoked() = runTest {
        NetworkMonitor.start()
        withTestBridgeHarness {
            var vmRef: AuthPageViewModel? = null
            try {
                DraftStorage.clearAllUserDrafts()
                val email = "profile-verify@winedown.app"
                var fakeNowMs = 1_930_000_000_000L
                configurePersistedSessionBoot("uid_profile_verify", email)
                setMockEmailVerified(false)
                setMockFetchRoute(
                    pattern = "fetchUserProfile",
                    body = """{"name":"Profile User","email":"$email","phone":"4045550144","isVerified":false}""",
                )
                val repo = createTestAppRepository()
                assertTrue(waitUntil { repo.initialLoadComplete.value })
                val vm = AuthPageViewModel(repo, nowMsProvider = { fakeNowMs })
                vmRef = vm
                assertTrue(waitUntil { vm.profileData.value != null })
                clearMockFetchCaptures()

                // 1) Offline click -> Error without network call or forced logout
                dispatchWindowEvent("offline")
                assertFalse(NetworkMonitor.isOnline.value)
                var offlineOutcome: SendVerificationResult? = null
                vm.sendVerificationEmail(email) { offlineOutcome = it }
                assertTrue(offlineOutcome is SendVerificationResult.Error)
                assertEquals(0, getMockFetchCallCountFor("sendEmailVerification"))
                assertEquals(0, getMockFirebaseSignOutCount())
                dispatchWindowEvent("online")
                assertTrue(NetworkMonitor.isOnline.value)

                // 2) Sent -> returns Sent and arms 60s profile cooldown blocking immediate duplicate
                setMockFetchRoute(
                    pattern = "sendEmailVerification",
                    body = """{"sent":true,"alreadyVerified":false}""",
                    status = 200,
                )
                var sentOutcome: SendVerificationResult? = null
                vm.sendVerificationEmail(email) { sentOutcome = it }
                assertTrue(waitUntil { sentOutcome != null })
                assertTrue(sentOutcome is SendVerificationResult.Sent)
                assertTrue(vm.profileResendCooldownSeconds.value in 59..RESEND_COOLDOWN_SECONDS)

                var blockedOutcome: SendVerificationResult? = null
                vm.sendVerificationEmail(email) { blockedOutcome = it }
                assertTrue(blockedOutcome is SendVerificationResult.RateLimited)
                assertEquals(1, getMockFetchCallCountFor("sendEmailVerification"))

                // 3) Advance clock past cooldown -> 429 retryAfterMs=120000 arms 120s cooldown
                fakeNowMs += 65_000L
                setMockFetchRoute(
                    pattern = "sendEmailVerification",
                    body = """{"error":"Rate limited","retryAfterMs":120000}""",
                    status = 429,
                )
                var rateLimitedOutcome: SendVerificationResult? = null
                vm.sendVerificationEmail(email) { rateLimitedOutcome = it }
                assertTrue(waitUntil { rateLimitedOutcome != null })
                val rl = rateLimitedOutcome as? SendVerificationResult.RateLimited
                assertNotNull(rl)
                assertEquals(120, rl.retryAfterSeconds)
                assertEquals(120, vm.profileResendCooldownSeconds.value)

                // 4) Advance past cooldown -> AlreadyVerified awaits sync & updates profileData.isVerified
                fakeNowMs += 125_000L
                setMockEmailVerifiedOnServerOnly(true)
                setMockFetchRoute(
                    pattern = "sendEmailVerification",
                    body = """{"sent":false,"alreadyVerified":true}""",
                    status = 200,
                )
                var alreadyOutcome: SendVerificationResult? = null
                vm.sendVerificationEmail(email) { alreadyOutcome = it }
                assertTrue(waitUntil { alreadyOutcome != null })
                assertTrue(alreadyOutcome is SendVerificationResult.AlreadyVerified)
                assertEquals(true, vm.profileData.value?.isVerified)

                // 5) syncLiveEmailVerificationForProfile handles SESSION_REVOKED cleanly
                setMockReloadBehavior(
                    errorCode = "auth/id-token-revoked",
                    errorMessage = "Session revoked",
                )
                vm.syncLiveEmailVerificationForProfile()
                assertTrue(waitUntil { getMockFirebaseSignOutCount() == 1 })
                assertTrue(vm.uiState.value is LoginUIState.Idle)
            } finally {
                vmRef?.detachForTest()
                if (!NetworkMonitor.isOnline.value) {
                    dispatchWindowEvent("online")
                }
                DraftStorage.clearAllUserDrafts()
            }
        }
    }

    @Test
    fun payloadHardeningErrorMappingDraftMergeAutoSendCapAndCompleteTimeout() = runTest {
        // Error mapping hygiene: Failed to fetch, id-token-revoked in message, auth/id-token-expired, auth/email-mismatch
        val failedFetch = mapFirebaseVerificationError(null, "TypeError: Failed to fetch", isOnline = true)
        assertEquals(VerificationErrorKind.OFFLINE, failedFetch.kind)
        assertFalse(failedFetch.userMessage.contains("Failed to fetch", ignoreCase = true))

        val revokedMsg = mapFirebaseVerificationError(null, "Token error: id-token-revoked", isOnline = true)
        assertEquals(VerificationErrorKind.SESSION_REVOKED, revokedMsg.kind)

        val expiredCode = mapFirebaseVerificationError("auth/id-token-expired", "Expired", isOnline = true)
        assertEquals(VerificationErrorKind.SESSION_REVOKED, expiredCode.kind)

        val mismatch = mapFirebaseVerificationError("auth/email-mismatch", "Token email does not match requested email", isOnline = true)
        assertEquals(VerificationErrorKind.OTHER, mismatch.kind)
        assertTrue(mismatch.userMessage.contains("out of sync", ignoreCase = true))

        NetworkMonitor.start()
        withTestBridgeHarness {
            var vmRef: AuthPageViewModel? = null
            var vmReconnectRef: AuthPageViewModel? = null
            try {
                DraftStorage.clearAllUserDrafts()
                val email = "hardening@winedown.app"
                var fakeNowMs = 1_940_000_000_000L
                configurePersistedSessionBoot("uid_hardening", email)
                setMockEmailVerified(false)
                // Brand-new user with no Firestore profile yet (null)
                setMockFetchRoute(
                    pattern = "fetchUserProfile",
                    body = "null",
                    status = 200,
                )
                val repo = createTestAppRepository()
                assertTrue(waitUntil { repo.initialLoadComplete.value })
                val vm = AuthPageViewModel(repo, nowMsProvider = { fakeNowMs })
                vmRef = vm
                assertTrue(waitUntil { vm.didResolveProfile.value })
                assertNull(vm.profileData.value)

                // 1) profile null -> non-null merge preserves in-memory bitmap, step, and pending flags
                vm.prefillOnboardingFromProfile(null, email)
                assertFalse(vm.onboardingDraft.value.hasPrefilledProfile)
                vm.updateOnboardingName("Harper Lane")
                vm.updateOnboardingPhone("4045550155")
                vm.goToOnboardingStep(STEP_PROFILE_PHOTO)
                val pickedBitmap = Bitmap().apply { allocN32Pixels(4, 4) }
                vm.setOnboardingPhotoBitmap(pickedBitmap)
                vm.updateOnboardingDraft { it.copy(errorMessage = "Keep me") }

                val arrivedProfile = UserProfileData(
                    name = "Server Name",
                    email = email,
                    phone = "4045550155",
                    isVerified = true,
                )
                vm.prefillOnboardingFromProfile(arrivedProfile, email)
                assertTrue(vm.onboardingDraft.value.hasPrefilledProfile)
                assertEquals("Harper Lane", vm.onboardingDraft.value.name)
                assertEquals(STEP_PROFILE_PHOTO, vm.onboardingDraft.value.currentStep)
                assertNotNull(vm.onboardingDraft.value.profileImageBitmap)
                assertEquals("Keep me", vm.onboardingDraft.value.errorMessage)
                assertTrue(vm.onboardingDraft.value.emailVerified)

                // 2) completeOnboarding reload network error stays on Step 3 instead of kicking to Step 1
                setMockEmailVerified(false)
                setMockReloadBehavior(
                    errorCode = "auth/network-request-failed",
                    errorMessage = "Transient reload failure",
                )
                var completedResult: Boolean? = null
                vm.completeOnboarding { completedResult = it }
                assertTrue(waitUntil { completedResult != null })
                assertEquals(false, completedResult)
                assertEquals(
                    STEP_PROFILE_PHOTO,
                    vm.onboardingDraft.value.currentStep,
                    "Transient reload failure must NOT kick user from Step 3 back to Step 1",
                )

                // 3) Payload hardening: 403 email-mismatch, 500 nested JSON, HTML 200, and Failed to fetch
                setMockReloadBehavior(delayMs = 0, errorCode = null, errorMessage = null)
                vm.goToOnboardingStep(STEP_VERIFY_EMAIL)
                vm.updateOnboardingDraft {
                    it.copy(
                        emailVerified = false,
                        verificationEmailSent = false,
                        resendCooldownEndMs = 0L,
                        resendCooldownSeconds = 0,
                        errorMessage = null,
                    )
                }

                // 3a) HTTP 403 auth/email-mismatch -> friendly out-of-sync message
                setMockFetchRoute(
                    pattern = "sendEmailVerification",
                    body = """{"error":"Token email does not match requested email","code":"auth/email-mismatch"}""",
                    status = 403,
                )
                vm.sendOnboardingVerificationEmail()
                assertTrue(waitUntil {
                    vm.onboardingDraft.value.errorMessage?.contains("out of sync", ignoreCase = true) == true
                })

                // 3b) HTTP 500 with nested object under "error" -> falls through to "message"
                vm.updateOnboardingDraft { it.copy(errorMessage = null) }
                setMockFetchRoute(
                    pattern = "sendEmailVerification",
                    body = """{"error":{"code":"internal_error"},"message":"Mail service temporarily unavailable"}""",
                    status = 500,
                )
                vm.sendOnboardingVerificationEmail()
                assertTrue(waitUntil {
                    vm.onboardingDraft.value.errorMessage == "Mail service temporarily unavailable"
                })

                // 3c) Captive-portal HTML 200 -> treated as Error (NEVER false Sent!)
                vm.updateOnboardingDraft { it.copy(errorMessage = null) }
                setMockFetchRoute(
                    pattern = "sendEmailVerification",
                    body = "<html><body>Captive Portal Login</body></html>",
                    status = 200,
                    headersJson = """{"Content-Type":"text/html"}""",
                )
                vm.sendOnboardingVerificationEmail()
                assertTrue(waitUntil { vm.onboardingDraft.value.errorMessage != null })
                assertFalse(vm.onboardingDraft.value.verificationEmailSent)
                assertEquals(0, vm.onboardingDraft.value.resendCooldownSeconds)

                // 3d) Fetch rejection ("Failed to fetch") -> clean connection error
                vm.updateOnboardingDraft { it.copy(errorMessage = null) }
                setMockFetchReject(pattern = "sendEmailVerification", message = "Failed to fetch")
                vm.sendOnboardingVerificationEmail()
                assertTrue(waitUntil {
                    vm.onboardingDraft.value.errorMessage?.contains("internet connection", ignoreCase = true) == true
                })
                assertFalse(vm.onboardingDraft.value.errorMessage.orEmpty().contains("Failed to fetch", ignoreCase = true))

                // 4) Auto-send cap: failed auto-send must NOT storm on repeated foreground/focus
                clearMockFetchCaptures()
                setMockFetchRoute(
                    pattern = "sendEmailVerification",
                    body = """{"error":"Server busy"}""",
                    status = 500,
                )
                vm.onVerificationStepForegrounded()
                assertTrue(waitUntil { getMockFetchCallCountFor("sendEmailVerification") == 1 })
                assertTrue(waitUntil { !vm.onboardingDraft.value.isVerificationEmailPending })
                fakeNowMs += 5_000L
                vm.onVerificationStepForegrounded()
                realDelay(60)
                assertEquals(1, getMockFetchCallCountFor("sendEmailVerification"), "Failed auto-send must be capped at 1 per session")
                vm.stopAllOnboardingBackgroundTasks()
                vm.detachForTest()

                // 5) Step 1 offline -> NetworkMonitor.onReconnect triggers reload + auto-send
                val vmReconnect = AuthPageViewModel(repo, nowMsProvider = { fakeNowMs })
                vmReconnectRef = vmReconnect
                assertTrue(waitUntil { vmReconnect.uiState.value is LoginUIState.Authenticated })
                vmReconnect.prefillOnboardingFromProfile(null, email)
                vmReconnect.goToOnboardingStep(STEP_VERIFY_EMAIL)
                clearMockFetchCaptures()
                setMockFetchRoute(
                    pattern = "sendEmailVerification",
                    body = """{"sent":true,"alreadyVerified":false}""",
                    status = 200,
                )
                dispatchWindowEvent("offline")
                vmReconnect.onVerificationStepForegrounded()
                realDelay(40)
                assertEquals(0, getMockFetchCallCountFor("sendEmailVerification"))
                dispatchWindowEvent("online")
                assertTrue(waitUntil { vmReconnect.onboardingDraft.value.verificationEmailSent })
                assertEquals(1, getMockFetchCallCountFor("sendEmailVerification"))
                vmReconnect.detachForTest()
            } finally {
                vmRef?.detachForTest()
                vmReconnectRef?.detachForTest()
                if (!NetworkMonitor.isOnline.value) {
                    dispatchWindowEvent("online")
                }
                DraftStorage.clearAllUserDrafts()
            }
        }
    }

    @Test
    fun passwordResetDialogShowsAntiEnumerationCopyAfterSuccess() = runComposeUiTest {
        withTestBridgeHarness {
            var vmRef: AuthPageViewModel? = null
            try {
                setMockFetchRoute(
                    pattern = "sendPasswordResetEmail",
                    body = """{"sent":true}""",
                    status = 200,
                )
                val repo = createTestAppRepository()
                assertTrue(awaitCondition { repo.initialLoadComplete.value })
                val vm = AuthPageViewModel(repo)
                vmRef = vm
                val emailState = TextFieldState(initialText = "member@winedown.app")

                setContent {
                    WdwTheme(isDark = false) {
                        OtherSignInOptionsScreen(
                            onBack = {},
                            viewModel = vm,
                            onLoginSuccess = {},
                            emailState = emailState,
                            isSignUpOverride = false,
                        )
                    }
                }
                waitForIdle()

                onNodeWithText("Forgot Password?").performClick()
                waitForIdle()
                onNodeWithText("Send Email").performClick()
                assertTrue(awaitCondition(timeoutMs = 3000) { vm.passwordResetSent.value })
                waitForIdle()

                onNodeWithText(
                    "If an account with a password exists for this email, a reset link has been sent. " +
                        "Passkey-only users can sign in with their passkey.",
                ).assertIsDisplayed()
            } finally {
                vmRef?.detachForTest()
            }
        }
    }

    @Test
    fun testBridgeHarnessRestoresAllMockedGlobalsOnTeardown() {
        withTestBridgeHarness {
            assertTrue(jsAreTestBridgeGlobalsMocked())
        }
        assertTrue(
            jsAreTestBridgeGlobalsRestored(),
            "uninstallTestBridgeHarness must restore fetch, wdwFirebaseBridge, wdwStreamBridge, wdwAiBridge, and myWebAuthnBridge",
        )
    }
}

@JsFun("() => Boolean(window.wdwFirebaseBridge && typeof window.wdwFirebaseBridge.whenAppCheckSettled === 'function' && window.wdwStreamBridge && window.wdwAiBridge && window.myWebAuthnBridge)")
private external fun jsAreTestBridgeGlobalsMocked(): Boolean

@JsFun(
    """() => Boolean(
        window.__wdwTestOrigSaved &&
        window.fetch === window.__wdwTestOrigFetch &&
        window.wdwFirebaseBridge === window.__wdwTestOrigFirebase &&
        window.wdwStreamBridge === window.__wdwTestOrigStream &&
        window.wdwAiBridge === window.__wdwTestOrigAi &&
        window.myWebAuthnBridge === window.__wdwTestOrigWebAuthn
    )"""
)
private external fun jsAreTestBridgeGlobalsRestored(): Boolean

@JsFun("() => Boolean(window.wdwFirebaseBridge && typeof window.wdwFirebaseBridge.sendEmailVerification === 'function')")
private external fun jsHasFirebaseSendEmailVerification(): Boolean

@JsFun("(uid, email, verified) => ({ user: { uid: uid, email: email, emailVerified: Boolean(verified) }, operationType: 'signIn' })")
private external fun jsMakeRawUserCredential(uid: String, email: String, verified: Boolean): JsAny

@JsFun("() => ({})")
private external fun jsMakeEmptyJsObject(): JsAny
