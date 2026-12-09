package net.winedownwednesday.web

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import net.winedownwednesday.web.composables.BirthDateField
import net.winedownwednesday.web.composables.ContactFormDialog
import net.winedownwednesday.web.composables.LocalFeatureFlags
import net.winedownwednesday.web.composables.LocalShimmerProgress
import net.winedownwednesday.web.composables.RSVPComponent
import net.winedownwednesday.web.composables.SearchBar
import net.winedownwednesday.web.composables.SettingsPage
import net.winedownwednesday.web.composables.ShimmerHost
import net.winedownwednesday.web.composables.SkeletonBox
import net.winedownwednesday.web.composables.Toast
import net.winedownwednesday.web.composables.WdwOutlinedTextField
import net.winedownwednesday.web.composables.WdwPhoneOutlinedTextField
import net.winedownwednesday.web.composables.WdwTheme
import net.winedownwednesday.web.composables.WidthClass
import net.winedownwednesday.web.composables.WriteReviewDialog
import net.winedownwednesday.web.composables.rememberWindowSizeInfo
import net.winedownwednesday.web.data.Event
import net.winedownwednesday.web.data.models.FeatureFlags
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.viewmodels.AuthPageViewModel
import net.winedownwednesday.web.viewmodels.LoginUIState
import org.koin.compose.KoinApplication
import org.koin.dsl.koinConfiguration
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class StateRetentionUiTest {

    // ── SHELL-06: WindowSizeInfo recomputes on LocalDensity change ───────

    @Test
    fun windowSizeInfoRecomputesWidthClassWhenDensityChanges() = runComposeUiTest {
        var densityScale by mutableStateOf(1f)
        var capturedWidthClass: WidthClass? = null
        var capturedUsePhoneBottomNav = false

        val fixedWindowInfo = object : WindowInfo {
            override val isWindowFocused: Boolean = true
            override val containerSize: IntSize = IntSize(1440, 900)
        }

        setContent {
            CompositionLocalProvider(
                LocalWindowInfo provides fixedWindowInfo,
                LocalDensity provides Density(densityScale),
            ) {
                val info = rememberWindowSizeInfo()
                capturedWidthClass = info.widthClass
                capturedUsePhoneBottomNav = info.usePhoneBottomNav
                Text("w=${info.widthClass.name}")
            }
        }

        waitForIdle()
        assertEquals(WidthClass.Large, capturedWidthClass)
        assertEquals(false, capturedUsePhoneBottomNav)

        // 200% browser zoom / 2x DPR halves 1440px -> 720dp (Medium)
        densityScale = 2f
        waitForIdle()
        assertEquals(WidthClass.Medium, capturedWidthClass)
        assertEquals(false, capturedUsePhoneBottomNav)

        // 3x DPR yields 480dp (Compact)
        densityScale = 3f
        waitForIdle()
        assertEquals(WidthClass.Compact, capturedWidthClass)
        assertEquals(true, capturedUsePhoneBottomNav)
    }

    // ── SHELL-01: Invariant ModalNavigationDrawer slot preserves state ───

    @Test
    fun invariantModalNavigationDrawerPreservesInnerStateAndHidesOffscreenDrawer() = runComposeUiTest {
        var isCompact by mutableStateOf(true)
        var mountCount = 0

        var drawerCurrentVal: DrawerValue? = null
        setContent {
            WdwTheme {
                val drawerState = rememberDrawerState(DrawerValue.Closed)
                drawerCurrentVal = drawerState.currentValue
                LaunchedEffect(isCompact) {
                    if (!isCompact && drawerState.currentValue != DrawerValue.Closed) {
                        drawerState.snapTo(DrawerValue.Closed)
                    }
                }
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    gesturesEnabled = isCompact,
                    drawerContent = {
                        Box(modifier = Modifier.width(240.dp).fillMaxHeight()) {
                            val showDrawer = isCompact ||
                                drawerState.currentValue != DrawerValue.Closed ||
                                drawerState.targetValue != DrawerValue.Closed
                            if (showDrawer) {
                                ModalDrawerSheet(modifier = Modifier.fillMaxSize()) {
                                    Text("DrawerOnlyItem")
                                }
                            }
                        }
                    },
                ) {
                    var rememberedCounter by remember { mutableIntStateOf(0) }
                    var saveableText by rememberSaveable { mutableStateOf("draft-ok") }
                    LaunchedEffect(Unit) { mountCount++ }
                    Column {
                        Text("counter=$rememberedCounter text=$saveableText")
                        androidx.compose.material3.Button(
                            onClick = {
                                rememberedCounter++
                                saveableText = "edited-$rememberedCounter"
                            },
                            modifier = Modifier.testTag("inc_btn"),
                        ) {
                            Text("Inc")
                        }
                    }
                }
            }
        }

        waitForIdle()
        assertEquals(1, mountCount)
        onNodeWithText("DrawerOnlyItem").assertExists()

        onNodeWithTag("inc_btn").performClick()
        waitForIdle()
        onNodeWithText("counter=1 text=edited-1").assertIsDisplayed()

        // Cross 600dp Compact -> Medium: inner state must NOT reset, drawer content unmounted
        isCompact = false
        waitForIdle()
        assertEquals(1, mountCount)
        assertEquals(DrawerValue.Closed, drawerCurrentVal)
        onNodeWithText("counter=1 text=edited-1").assertIsDisplayed()
        onNodeWithText("DrawerOnlyItem").assertDoesNotExist()

        // Cross back Medium -> Compact: inner state still preserved
        isCompact = true
        waitForIdle()
        assertEquals(1, mountCount)
        assertEquals(DrawerValue.Closed, drawerCurrentVal)
        onNodeWithText("counter=1 text=edited-1").assertIsDisplayed()
    }

    @Test
    fun modalNavigationDrawerBootingAtExpandedStaysClosedWhenResizingToCompactAndBack() = runComposeUiTest {
        var isCompact by mutableStateOf(false)
        var mountCount = 0
        var latestCurrentValue: DrawerValue? = null
        var latestTargetValue: DrawerValue? = null
        var latestIsOpen = true
        var latestOffset = 0f

        setContent {
            WdwTheme {
                val drawerState = rememberDrawerState(DrawerValue.Closed)
                latestCurrentValue = drawerState.currentValue
                latestTargetValue = drawerState.targetValue
                latestIsOpen = drawerState.isOpen
                latestOffset = drawerState.currentOffset

                LaunchedEffect(isCompact) {
                    if (!isCompact) {
                        drawerState.snapTo(DrawerValue.Closed)
                    }
                }

                ModalNavigationDrawer(
                    drawerState = drawerState,
                    gesturesEnabled = isCompact,
                    drawerContent = {
                        Box(modifier = Modifier.width(240.dp).fillMaxHeight()) {
                            if (isCompact ||
                                drawerState.currentValue != DrawerValue.Closed ||
                                drawerState.targetValue != DrawerValue.Closed
                            ) {
                                ModalDrawerSheet(modifier = Modifier.fillMaxSize()) {
                                    Text("DrawerOnlyItem")
                                }
                            }
                        }
                    },
                ) {
                    var clicks by remember { mutableIntStateOf(0) }
                    LaunchedEffect(Unit) { mountCount++ }
                    Column {
                        Text("clicks=$clicks")
                        androidx.compose.material3.Button(
                            onClick = { clicks++ },
                            modifier = Modifier.testTag("main_action"),
                        ) {
                            Text("Action")
                        }
                    }
                }
            }
        }

        // Frame 1 at Desktop Expanded: drawer closed with negative offscreen anchor (never 0f!)
        waitForIdle()
        assertEquals(1, mountCount)
        assertEquals(DrawerValue.Closed, latestCurrentValue)
        assertEquals(DrawerValue.Closed, latestTargetValue)
        assertFalse(latestIsOpen)
        assertTrue(latestOffset < -100f, "Expected offscreen negative drawer offset on Desktop boot, got $latestOffset")
        onNodeWithText("DrawerOnlyItem").assertDoesNotExist()

        onNodeWithTag("main_action").performClick()
        waitForIdle()
        onNodeWithText("clicks=1").assertIsDisplayed()

        // Resize Expanded -> Compact: drawer MUST stay closed offscreen (never auto-pop open!)
        isCompact = true
        waitForIdle()
        assertEquals(1, mountCount)
        assertEquals(DrawerValue.Closed, latestCurrentValue)
        assertEquals(DrawerValue.Closed, latestTargetValue)
        assertFalse(latestIsOpen)
        assertTrue(latestOffset < -100f, "Drawer popped toward screen on Expanded->Compact! offset=$latestOffset")
        onNodeWithTag("main_action").performClick()
        waitForIdle()
        onNodeWithText("clicks=2").assertIsDisplayed()

        // Resize back Compact -> Expanded: drawer unmounts cleanly and never blocks Desktop
        isCompact = false
        waitForIdle()
        assertEquals(1, mountCount)
        assertEquals(DrawerValue.Closed, latestCurrentValue)
        assertFalse(latestIsOpen)
        onNodeWithText("DrawerOnlyItem").assertDoesNotExist()
        onNodeWithTag("main_action").performClick()
        waitForIdle()
        onNodeWithText("clicks=3").assertIsDisplayed()
    }

    // ── SHELL-03: WdwOutlinedTextField rapid typing, backspace-to-empty & programmatic reset

    @Test
    fun wdwOutlinedTextFieldSurvivesRapidTypingBackspaceToEmptyAndProgrammaticReset() = runComposeUiTest {
        var externalValue by mutableStateOf("")
        val emitted = mutableListOf<String>()

        setContent {
            WdwTheme {
                WdwOutlinedTextField(
                    value = externalValue,
                    onValueChange = { next ->
                        emitted.add(next)
                        externalValue = next
                    },
                    label = { Text("Notes") },
                    modifier = Modifier.testTag("notes_field"),
                )
            }
        }

        waitForIdle()
        val field = onNodeWithTag("notes_field")

        // Rapid multi-keystroke typing without echo overwrite
        field.performTextInput("Hello")
        field.performTextInput(" World")
        waitForIdle()
        assertEquals("Hello World", externalValue)
        field.assertTextContains("Hello World")

        // Clear completely to "" -> parent must receive ""
        field.performTextClearance()
        waitForIdle()
        assertEquals("", externalValue)

        // Rapid "" -> "a" -> "" back-to-empty
        field.performTextInput("a")
        field.performTextClearance()
        waitForIdle()
        assertEquals("", externalValue)

        // Subsequent programmatic reset to "a" must NOT be mistaken for a stale echo
        externalValue = "a"
        waitForIdle()
        field.assertTextContains("a")
    }

    // ── SHELL-03: WdwPhoneOutlinedTextField zero mount-time dirtying ─────

    @Test
    fun wdwPhoneOutlinedTextFieldDoesNotDirtyOnMountAndStripsNonDigits() = runComposeUiTest {
        var phone by mutableStateOf("(404) 555-1234")
        var changeCalls = 0

        setContent {
            WdwTheme {
                WdwPhoneOutlinedTextField(
                    phone = phone,
                    onPhoneChange = { digits ->
                        changeCalls++
                        phone = digits
                    },
                    label = { Text("Phone") },
                    modifier = Modifier.testTag("phone_field"),
                )
            }
        }

        waitForIdle()
        assertEquals(0, changeCalls, "Formatted phone must not fire onPhoneChange on mount")

        onNodeWithTag("phone_field").performTextReplacement("678-555-0199")
        waitForIdle()
        assertEquals("6785550199", phone)
        assertTrue(changeCalls >= 1)
    }

    // ── SHELL-03: SearchBar rapid typing & clear button ──────────────────

    @Test
    fun searchBarClearButtonResetsQueryWithoutResurrection() = runComposeUiTest {
        var query by mutableStateOf("")

        setContent {
            WdwTheme {
                SearchBar(
                    label = "Search wines",
                    query = query,
                    onQueryChange = { query = it },
                    modifier = Modifier.testTag("search_bar"),
                )
            }
        }

        waitForIdle()
        onNodeWithTag("search_bar").performTextInput("Cabernet")
        waitForIdle()
        assertEquals("Cabernet", query)

        onNodeWithContentDescription("Clear search").performClick()
        waitForIdle()
        assertEquals("", query)
    }

    // ── SOCIAL-04: ContactFormDialog delete-to-empty updates parent ──────

    @Test
    fun contactFormDialogDeleteToEmptyValidatesRequiredName() = runComposeUiTest {
        setContent {
            WdwTheme {
                ContactFormDialog(onDismiss = {})
            }
        }

        waitForIdle()
        val nameNode = onNodeWithText("Name")
        nameNode.performTextInput("Jordan")
        waitForIdle()
        nameNode.performTextClearance()
        waitForIdle()

        onNodeWithText("Send Message").performClick()
        waitForIdle()
        onNodeWithText("Name is required").assertIsDisplayed()
    }

    // ── SHELL-11: Toast consecutive messages reset visibility & onDismiss ─

    @Test
    fun toastConsecutiveMessagesResetShowToastAndInvokeOnDismiss() = runComposeUiTest {
        mainClock.autoAdvance = false
        var message by mutableStateOf("First saved")
        var dismissCount = 0

        setContent {
            WdwTheme {
                Toast(
                    message = message,
                    onDismiss = { dismissCount++ },
                )
            }
        }

        mainClock.advanceTimeByFrame()
        onNodeWithText("First saved").assertIsDisplayed()

        // Advance past 3000ms timer -> first toast auto-dismisses and fires onDismiss
        mainClock.advanceTimeBy(3200)
        mainClock.advanceTimeByFrame()
        assertEquals(1, dismissCount)
        onNodeWithText("First saved").assertDoesNotExist()

        // Emit second message at same call site -> showToast MUST reset to true!
        message = "Second error"
        mainClock.advanceTimeBy(100)
        mainClock.advanceTimeByFrame()
        onNodeWithText("Second error").assertIsDisplayed()

        mainClock.advanceTimeBy(3200)
        mainClock.advanceTimeByFrame()
        assertEquals(2, dismissCount)
        onNodeWithText("Second error").assertDoesNotExist()
    }

    // ── SOCIAL-21: ShimmerHost(active = false) provides null progress cleanly

    @Test
    fun shimmerHostInactiveProvidesNullProgressAndRendersStaticSkeleton() = runComposeUiTest {
        var observedProgress: Any? = "unset"

        setContent {
            WdwTheme {
                ShimmerHost(active = false) {
                    observedProgress = LocalShimmerProgress.current
                    SkeletonBox(modifier = Modifier.size(120.dp, 24.dp).testTag("static_skel"))
                }
            }
        }

        waitForIdle()
        assertNull(observedProgress)
        onNodeWithTag("static_skel").assertIsDisplayed()
    }

    // ── CONTENT-13: RSVPComponent preserves inputs across 840dp resize ───

    @Test
    fun rsvpComponentPreservesFormInputsAndGuestCountAcrossBreakpointToggle() = runComposeUiTest {
        var isCompact by mutableStateOf(false)
        val event = Event(
            id = 42L,
            name = "Autumn Tasting",
            date = "2099-10-15",
            time = "7:00 PM",
            location = "Atlanta, GA",
            description = "Fall wines",
        )
        val profile = UserProfileData(
            name = "Jordan Blake",
            email = "jordan@winedown.app",
            phone = "4045551234",
            isVerified = true,
        )

        setContent {
            WdwTheme {
                RSVPComponent(
                    event = event,
                    onDismissRequest = {},
                    onSubmit = {},
                    isCompactScreen = isCompact,
                    uiState = LoginUIState.Authenticated,
                    userProfileData = profile,
                    existingRsvp = null,
                    showProgressBar = false,
                )
            }
        }

        waitForIdle()
        val list = onNode(hasScrollToKeyAction())
        list.performScrollToKey("rsvp_names")
        onNodeWithText("First Name").performTextReplacement("Alex")
        list.performScrollToKey("rsvp_guests")
        onNodeWithContentDescription("Increase guests count").performClick()
        waitForIdle()
        onNodeWithContentDescription("Increase guests count").performClick()
        waitForIdle()
        onNodeWithText("Guests").assertTextContains("2")

        // Resize Expanded -> Compact (cross 840dp)
        isCompact = true
        waitForIdle()
        list.performScrollToKey("rsvp_names")
        onNodeWithText("First Name").assertTextContains("Alex")
        list.performScrollToKey("rsvp_guests")
        onNodeWithText("Guests").assertTextContains("2")

        // Resize Compact -> Expanded
        isCompact = false
        waitForIdle()
        list.performScrollToKey("rsvp_names")
        onNodeWithText("First Name").assertTextContains("Alex")
        list.performScrollToKey("rsvp_guests")
        onNodeWithText("Guests").assertTextContains("2")
    }

    // ── AUTH-04: SettingsPage preserves open LinkPasswordDialog across 840dp

    @Test
    fun settingsPagePreservesOpenDialogAndDangerZoneDraftAcross840dpResize() = runComposeUiTest {
        withTestBridgeHarness {
            var isCompact by mutableStateOf(false)
            val repo = createTestAppRepository()
            val authVm = AuthPageViewModel(repo)

            setContent {
                KoinApplication(configuration = koinConfiguration {
                    modules(module { single { repo } })
                }) {
                    CompositionLocalProvider(LocalFeatureFlags provides FeatureFlags()) {
                        WdwTheme {
                            SettingsPage(
                                isCompactScreen = isCompact,
                                viewModel = authVm,
                                onLogout = {},
                                onNavigateBack = {},
                            )
                        }
                    }
                }
            }

            waitForIdle()
            // Tap Security sidebar item (index 0) and open Link Password dialog
            onAllNodesWithText("Security")[0].performClick()
            waitForIdle()
            onNodeWithText("Link Password").performClick()
            waitForIdle()
            onNodeWithText("Set a password for your account to use as an alternative login method.")
                .assertIsDisplayed()

            // Resize Expanded -> Compact (crossing 840dp) — hoisted dialog must remain open!
            isCompact = true
            waitForIdle()
            onNodeWithText("Set a password for your account to use as an alternative login method.")
                .assertIsDisplayed()

            // Resize Compact -> Expanded — dialog still open!
            isCompact = false
            waitForIdle()
            onNodeWithText("Set a password for your account to use as an alternative login method.")
                .assertIsDisplayed()
        }
    }

    // ── CONTENT-01: WriteReviewDialog syncs hoisted draft ────────────────

    @Test
    fun writeReviewDialogSyncsHoistedDraft() = runComposeUiTest {
        var draftRating by mutableIntStateOf(3)
        var draftText by mutableStateOf("Initial note")

        setContent {
            WdwTheme {
                WriteReviewDialog(
                    wineName = "Napa Cab",
                    initialRating = draftRating,
                    initialReviewText = draftText,
                    isEditing = false,
                    isSubmitting = false,
                    errorMsg = null,
                    onDismiss = {},
                    onSubmit = { _, _ -> },
                    ratingOverride = draftRating,
                    onRatingChange = { draftRating = it },
                    onReviewTextChange = { draftText = it },
                )
            }
        }

        waitForIdle()
        onNodeWithText("Initial note").performTextInput(" — velvety finish")
        waitForIdle()
        assertEquals("Initial note — velvety finish", draftText)
    }

    // ── AUTH-19: BirthDateField seeds DatePicker and discards cancel ─────

    @Test
    fun birthDateFieldSeedsExistingDateAndDiscardsCancel() = runComposeUiTest {
        var birthDate by mutableStateOf<String?>("07/04/1995")
        var showPicker by mutableStateOf(false)

        setContent {
            WdwTheme {
                BirthDateField(
                    birthDate = birthDate,
                    onBirthDateChange = { birthDate = it },
                    showDatePicker = showPicker,
                    onShowDatePickerChange = { showPicker = it },
                )
            }
        }

        waitForIdle()
        showPicker = true
        waitForIdle()
        onNodeWithText("Select Date of Birth").assertIsDisplayed()
        onNodeWithText("Cancel").performClick()
        waitForIdle()
        assertEquals(false, showPicker)
        assertEquals("07/04/1995", birthDate)
    }
}
