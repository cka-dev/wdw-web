package net.winedownwednesday.web

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import net.winedownwednesday.web.composables.BirthDateField
import net.winedownwednesday.web.composables.ContactFormDialog
import net.winedownwednesday.web.composables.EventCard
import net.winedownwednesday.web.composables.EventDetailContent
import net.winedownwednesday.web.composables.HeightClass
import net.winedownwednesday.web.composables.LocalFeatureFlags
import net.winedownwednesday.web.composables.LocalIsTouchDevice
import net.winedownwednesday.web.composables.LocalShimmerProgress
import net.winedownwednesday.web.composables.MembersPage
import net.winedownwednesday.web.composables.PodcastsPage
import net.winedownwednesday.web.composables.RSVPComponent
import net.winedownwednesday.web.composables.SearchBar
import net.winedownwednesday.web.composables.SettingsPage
import net.winedownwednesday.web.composables.ShimmerHost
import net.winedownwednesday.web.composables.SkeletonBox
import net.winedownwednesday.web.composables.Toast
import net.winedownwednesday.web.composables.WdwOutlinedTextField
import net.winedownwednesday.web.composables.WdwPhoneOutlinedTextField
import net.winedownwednesday.web.composables.WdwPullToRefreshBox
import net.winedownwednesday.web.composables.WdwTheme
import net.winedownwednesday.web.composables.WidthClass
import net.winedownwednesday.web.composables.WindowSizeInfo
import net.winedownwednesday.web.composables.WinePage
import net.winedownwednesday.web.composables.WriteReviewDialog
import net.winedownwednesday.web.composables.rememberWindowSizeInfo
import net.winedownwednesday.web.data.Event
import net.winedownwednesday.web.data.cache.DraftStorage
import net.winedownwednesday.web.data.models.FeatureFlags
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.viewmodels.AuthPageViewModel
import net.winedownwednesday.web.viewmodels.EventsPageViewModel
import net.winedownwednesday.web.viewmodels.LoginUIState
import net.winedownwednesday.web.viewmodels.MembersPageViewModel
import net.winedownwednesday.web.viewmodels.PodcastsPageViewModel
import net.winedownwednesday.web.viewmodels.WinePageViewModel
import org.koin.compose.KoinApplication
import org.koin.core.context.stopKoin
import org.koin.dsl.koinConfiguration
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class StateRetentionUiTest {

    private fun resetKoinSafely() {
        try {
            stopKoin()
        } catch (_: Throwable) {
            // No active Koin context to stop
        }
    }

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
            resetKoinSafely()
            try {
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
            } finally {
                resetKoinSafely()
            }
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

    // ── Pass 2: WdwPullToRefreshBox(enabled) invariant slot ──────────────

    @Test
    fun wdwPullToRefreshBoxPreservesInnerCounterAndTextFieldStateWhenTogglingEnabled() = runComposeUiTest {
        var ptrEnabled by mutableStateOf(true)
        var mountCount = 0

        setContent {
            WdwTheme {
                WdwPullToRefreshBox(
                    isRefreshing = false,
                    onRefresh = {},
                    enabled = ptrEnabled,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    var counter by remember { mutableIntStateOf(0) }
                    val textFieldState = rememberTextFieldState(initialText = "")
                    LaunchedEffect(Unit) { mountCount++ }
                    Column {
                        Text("ptr_counter=$counter")
                        androidx.compose.material3.Button(
                            onClick = { counter++ },
                            modifier = Modifier.testTag("ptr_inc_btn"),
                        ) {
                            Text("Inc PTR")
                        }
                        OutlinedTextField(
                            state = textFieldState,
                            label = { Text("Draft input") },
                            modifier = Modifier.testTag("ptr_text_field"),
                        )
                    }
                }
            }
        }

        waitForIdle()
        assertEquals(1, mountCount)
        onNodeWithTag("ptr_inc_btn").performClick()
        onNodeWithTag("ptr_text_field").requestFocus()
        onNodeWithTag("ptr_text_field").performTextInput("Survives toggle")
        waitForIdle()
        onNodeWithText("ptr_counter=1").assertIsDisplayed()
        onNodeWithTag("ptr_text_field").assertTextContains("Survives toggle")
        onNodeWithTag("ptr_text_field").assertIsFocused()

        // Toggle enabled = true -> false (desktop/hybrid switch)
        ptrEnabled = false
        waitForIdle()
        assertEquals(1, mountCount)
        onNodeWithText("ptr_counter=1").assertIsDisplayed()
        onNodeWithTag("ptr_text_field").assertTextContains("Survives toggle")
        onNodeWithTag("ptr_text_field").assertIsFocused()

        // Toggle enabled = false -> true
        ptrEnabled = true
        waitForIdle()
        assertEquals(1, mountCount)
        onNodeWithText("ptr_counter=1").assertIsDisplayed()
        onNodeWithTag("ptr_text_field").assertTextContains("Survives toggle")
        onNodeWithTag("ptr_text_field").assertIsFocused()
    }

    // ── Pass 2: MembersPage movableContentOf SearchBar focus across 840dp

    @Test
    fun membersPageSearchBarPreservesTypedQueryAndFocusAcross840dpResize() = runComposeUiTest {
        withTestBridgeHarness {
            resetKoinSafely()
            try {
                setMockFetchRoute(
                    pattern = "getInitialData",
                    body = """
                        {
                          "members": [
                            {"id": 1, "name": "Maya Lin", "memberType": "LEADER", "isEmeritus": false, "bio": "Wine enthusiast"},
                            {"id": 2, "name": "Marcus Cole", "memberType": "MEMBER", "isEmeritus": false, "bio": "Cabernet fan"}
                          ]
                        }
                    """.trimIndent(),
                )
                var sizeInfo by mutableStateOf(WindowSizeInfo(WidthClass.Expanded, HeightClass.Medium))
                val repo = createTestAppRepository()
                val membersVm = MembersPageViewModel(repo)

                setContent {
                    KoinApplication(configuration = koinConfiguration {
                        modules(
                            module {
                                single { repo }
                                single { membersVm }
                            },
                        )
                    }) {
                        CompositionLocalProvider(LocalIsTouchDevice provides false) {
                            WdwTheme {
                                MembersPage(
                                    sizeInfo = sizeInfo,
                                    uiState = LoginUIState.Idle,
                                    userProfileData = null,
                                )
                            }
                        }
                    }
                }

                waitForIdle()
                val searchField = onNode(hasSetTextAction())
                searchField.requestFocus()
                searchField.performTextInput("Maya")
                waitForIdle()
                searchField.assertTextContains("Maya")
                searchField.assertIsFocused()
                assertEquals("Maya", membersVm.searchQuery.value)

                // Resize Expanded (>=840dp) -> Medium (<840dp): movableContentOf preserves query AND focus!
                sizeInfo = WindowSizeInfo(WidthClass.Medium, HeightClass.Medium)
                waitForIdle()
                onNode(hasSetTextAction()).assertTextContains("Maya")
                onNode(hasSetTextAction()).assertIsFocused()

                // Resize Medium (<840dp) -> Expanded (>=840dp): query AND focus still preserved!
                sizeInfo = WindowSizeInfo(WidthClass.Expanded, HeightClass.Medium)
                waitForIdle()
                onNode(hasSetTextAction()).assertTextContains("Maya")
                onNode(hasSetTextAction()).assertIsFocused()
            } finally {
                resetKoinSafely()
            }
        }
    }

    // ── Pass 2: SettingsPage movableContentOf DeleteAccountSection focus ─

    @Test
    fun settingsPageDeleteAccountSectionPreservesTypedTextAndFocusAcross840dpResize() = runComposeUiTest {
        withTestBridgeHarness {
            resetKoinSafely()
            try {
                var isCompact by mutableStateOf(true)
                val repo = createTestAppRepository()
                val authVm = AuthPageViewModel(repo)

                setContent {
                    KoinApplication(configuration = koinConfiguration {
                        modules(module { single { repo } })
                    }) {
                        CompositionLocalProvider(
                            LocalFeatureFlags provides FeatureFlags(),
                        ) {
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
                // In Compact mode, scroll to Delete My Account, expand & focus confirmation input
                onNodeWithText("Delete My Account").performScrollTo().performClick()
                waitForIdle()
                val confirmField = onNode(hasSetTextAction())
                confirmField.performScrollTo()
                confirmField.requestFocus()
                confirmField.performTextInput("DELETE MY")
                waitForIdle()
                confirmField.assertTextContains("DELETE MY")
                confirmField.assertIsFocused()

                // Resize Compact (<840dp) -> Expanded (>=840dp): Danger Zone selected + focus preserved!
                isCompact = false
                waitForIdle()
                onNode(hasSetTextAction()).assertTextContains("DELETE MY")
                onNode(hasSetTextAction()).assertIsFocused()

                // Continue typing in Expanded, then resize back Expanded -> Compact: focus STILL preserved!
                onNode(hasSetTextAction()).performTextInput(" ACC")
                waitForIdle()
                onNode(hasSetTextAction()).assertTextContains("DELETE MY ACC")
                onNode(hasSetTextAction()).assertIsFocused()

                isCompact = true
                waitForIdle()
                onNode(hasSetTextAction()).assertTextContains("DELETE MY ACC")
                onNode(hasSetTextAction()).assertIsFocused()
            } finally {
                resetKoinSafely()
            }
        }
    }

    // ── Pass 2: ContactFormDialog F5 persistence & submit wipe ──────────

    @Test
    fun contactFormDialogRestoresDraftAcrossRemountAndWipesOnSubmit() = runComposeUiTest {
        withTestBridgeHarness {
            try {
                DraftStorage.clearPrefix("")
                setMockFetchRoute(
                    pattern = "sendcontactemail",
                    body = """{"success":true}""",
                    status = 200,
                )
                var showDialog by mutableStateOf(true)
                var mountGeneration by mutableIntStateOf(0)

                setContent {
                    WdwTheme {
                        if (showDialog) {
                            key(mountGeneration) {
                                ContactFormDialog(onDismiss = { showDialog = false })
                            }
                        }
                    }
                }

                waitForIdle()
                onNodeWithText("Name").performTextInput("Jordan F5 Reload")
                onNodeWithText("Your email").performTextInput("jordan@winedown.app")
                onNodeWithText("Message").performTextInput("Testing F5 draft persistence")
                waitForIdle()

                assertTrue(
                    DraftStorage.loadString("public:contact_form")?.contains("Jordan F5 Reload") == true,
                )

                // Simulate F5 reload: unmount dialog completely and mount fresh instance
                showDialog = false
                waitForIdle()
                mountGeneration++
                showDialog = true
                waitForIdle()

                onNodeWithText("Name").assertTextContains("Jordan F5 Reload")
                onNodeWithText("Your email").assertTextContains("jordan@winedown.app")
                onNodeWithText("Message").assertTextContains("Testing F5 draft persistence")

                // Submit succeeds -> DraftStorage entry is removed deterministically
                onNodeWithText("Send Message").performClick()
                waitForIdle()
                var elapsed = 0
                while (elapsed < 3000 && DraftStorage.loadString("public:contact_form") != null) {
                    realDelay(25)
                    waitForIdle()
                    elapsed += 25
                }
                assertNull(DraftStorage.loadString("public:contact_form"))
                onNodeWithText("Message sent!").assertIsDisplayed()

                // Remounting after successful submit starts with blank fields
                showDialog = false
                waitForIdle()
                mountGeneration++
                showDialog = true
                waitForIdle()
                onNodeWithText("Jordan F5 Reload").assertDoesNotExist()
            } finally {
                DraftStorage.clearPrefix("")
            }
        }
    }

    // ── Pass 2: RSVPComponent DraftStorage hydration over profile prefill

    @Test
    fun rsvpComponentRestoresDraftOverProfilePrefillAcrossRemountAndClearsOnClearRsvpDraft() = runComposeUiTest {
        withTestBridgeHarness {
            try {
                DraftStorage.clearPrefix("")
                val repo = createTestAppRepository()
                val eventsVm = EventsPageViewModel(repo)
                val event = Event(
                    id = 88L,
                    name = "Reserve Pour",
                    date = "2099-11-20",
                    time = "7:00 PM",
                    location = "Atlanta, GA",
                    description = "Fall tasting",
                )
                val profile = UserProfileData(
                    name = "Jordan Blake",
                    email = "jordan@winedown.app",
                    phone = "4045551234",
                    isVerified = true,
                )
                var showModal by mutableStateOf(true)
                var generation by mutableIntStateOf(0)

                setContent {
                    WdwTheme {
                        if (showModal) {
                            key(generation) {
                                RSVPComponent(
                                    event = event,
                                    onDismissRequest = { showModal = false },
                                    onSubmit = {},
                                    isCompactScreen = false,
                                    uiState = LoginUIState.Authenticated,
                                    userProfileData = profile,
                                    existingRsvp = null,
                                    showProgressBar = false,
                                    draftUserEmail = profile.email,
                                )
                            }
                        }
                    }
                }

                waitForIdle()
                val list = onNode(hasScrollToKeyAction())
                list.performScrollToKey("rsvp_names")
                onNodeWithText("First Name").performTextReplacement("Alex F5")
                list.performScrollToKey("rsvp_guests")
                onNodeWithContentDescription("Increase guests count").performClick()
                waitForIdle()

                assertTrue(
                    DraftStorage.loadString("user:jordan@winedown.app:event_rsvp:88")
                        ?.contains("Alex F5") == true,
                )

                // Simulate F5 reload: unmount & remount fresh RSVPComponent
                showModal = false
                waitForIdle()
                generation++
                showModal = true
                waitForIdle()

                // Restored draft MUST take precedence over userProfileData ("Jordan")
                onNode(hasScrollToKeyAction()).performScrollToKey("rsvp_names")
                onNodeWithText("First Name").assertTextContains("Alex F5")
                onNode(hasScrollToKeyAction()).performScrollToKey("rsvp_guests")
                onNodeWithText("Guests").assertTextContains("1")

                // Clear draft (as on submit success) -> remount falls back to profile prefill ("Jordan")
                eventsVm.clearRsvpDraft(event.id, profile.email)
                assertNull(DraftStorage.loadString("user:jordan@winedown.app:event_rsvp:88"))

                showModal = false
                waitForIdle()
                generation++
                showModal = true
                waitForIdle()

                onNode(hasScrollToKeyAction()).performScrollToKey("rsvp_names")
                onNodeWithText("First Name").assertTextContains("Jordan")
                onNode(hasScrollToKeyAction()).performScrollToKey("rsvp_guests")
                onNodeWithText("Guests").assertTextContains("0")
            } finally {
                DraftStorage.clearPrefix("")
            }
        }
    }

    // ── Pass 3: SyncExternalTextFieldState 2-frame reconciliation (P3-SHELL-01) ──

    @Test
    fun syncExternalTextFieldStateReconcilesRejectedEditWhilePreservingRapidValidTyping() = runComposeUiTest {
        var guestsText by mutableStateOf("1")
        var freeText by mutableStateOf("")

        setContent {
            WdwTheme {
                Column {
                    WdwOutlinedTextField(
                        value = guestsText,
                        onValueChange = { candidate ->
                            if (candidate.isEmpty() ||
                                (candidate.all { it.isDigit() } && (candidate.toIntOrNull() ?: -1) in 0..10)
                            ) {
                                guestsText = candidate
                            }
                        },
                        label = { Text("Guests") },
                        modifier = Modifier.testTag("guests_field"),
                    )
                    WdwOutlinedTextField(
                        value = freeText,
                        onValueChange = { freeText = it },
                        label = { Text("Notes") },
                        modifier = Modifier.testTag("notes_field"),
                    )
                }
            }
        }

        waitForIdle()
        val guestsNode = onNodeWithTag("guests_field")
        guestsNode.assertTextContains("1")

        // Rejected numeric overflow ("15") reconciles back to "1" after 2 frames
        guestsNode.performTextInput("5")
        repeat(4) {
            mainClock.advanceTimeByFrame()
            waitForIdle()
        }
        assertEquals("1", guestsText)
        guestsNode.assertTextContains("1")

        // Rejected non-digit edit ("1a") also reconciles back to "1"
        guestsNode.performTextInput("a")
        repeat(4) {
            mainClock.advanceTimeByFrame()
            waitForIdle()
        }
        assertEquals("1", guestsText)
        guestsNode.assertTextContains("1")

        // Valid edit still succeeds cleanly
        guestsNode.performTextReplacement("7")
        waitForIdle()
        assertEquals("7", guestsText)
        guestsNode.assertTextContains("7")

        // Rapid valid typing on free-text field is never falsely reverted
        val notesNode = onNodeWithTag("notes_field")
        notesNode.performTextInput("a")
        notesNode.performTextInput("b")
        notesNode.performTextInput("c")
        repeat(4) {
            mainClock.advanceTimeByFrame()
            waitForIdle()
        }
        assertEquals("abc", freeText)
        notesNode.assertTextContains("abc")
    }

    // ── Pass 3: WinePage SearchBar text & focus across 840dp (P3-CONTENT-04) ──

    @Test
    fun winePageSearchBarPreservesTextAndFocusAcross840dpResize() = runComposeUiTest {
        withTestBridgeHarness {
            resetKoinSafely()
            try {
                setMockFetchRoute(
                    pattern = "getInitialData",
                    body = """
                        {
                          "members": [],
                          "events": [],
                          "episodes": [],
                          "wines": [
                            {"id": 101, "name": "Willamette Pinot Noir", "year": "2021", "type": "Red", "country": "USA", "region": "Oregon", "imageUrl": "", "technicalDetails": "13.5% ABV"}
                          ],
                          "aboutItems": [],
                          "memberSpotlight": []
                        }
                    """.trimIndent(),
                )
                var sizeInfo by mutableStateOf(WindowSizeInfo(WidthClass.Expanded, HeightClass.Medium))
                val repo = createTestAppRepository()
                val wineVm = WinePageViewModel(repo)

                setContent {
                    KoinApplication(configuration = koinConfiguration {
                        modules(
                            module {
                                single { repo }
                                single { wineVm }
                            },
                        )
                    }) {
                        CompositionLocalProvider(LocalIsTouchDevice provides false) {
                            WdwTheme {
                                WinePage(sizeInfo = sizeInfo, isLoggedIn = false)
                            }
                        }
                    }
                }

                waitForIdle()
                val searchField = onNode(hasSetTextAction())
                searchField.requestFocus()
                searchField.performTextInput("Pinot")
                waitForIdle()
                searchField.assertTextContains("Pinot")
                searchField.assertIsFocused()
                assertEquals("Pinot", wineVm.searchQuery.value)

                // Expanded (>=840dp) -> Medium (<840dp): query AND keyboard focus preserved!
                sizeInfo = WindowSizeInfo(WidthClass.Medium, HeightClass.Medium)
                waitForIdle()
                onNode(hasSetTextAction()).assertTextContains("Pinot")
                onNode(hasSetTextAction()).assertIsFocused()

                // Medium (<840dp) -> Expanded (>=840dp): query AND keyboard focus preserved!
                sizeInfo = WindowSizeInfo(WidthClass.Expanded, HeightClass.Medium)
                waitForIdle()
                onNode(hasSetTextAction()).assertTextContains("Pinot")
                onNode(hasSetTextAction()).assertIsFocused()
            } finally {
                resetKoinSafely()
            }
        }
    }

    // ── Pass 3: PodcastsPage SearchBar text & focus across 840dp (P3-CONTENT-06) ──

    @Test
    fun podcastsPageSearchBarPreservesTextAndFocusAcross840dpResize() = runComposeUiTest {
        withTestBridgeHarness {
            resetKoinSafely()
            try {
                setMockFetchRoute(
                    pattern = "getInitialData",
                    body = """
                        {
                          "members": [],
                          "events": [],
                          "episodes": [
                            {"id": 201, "title": "Uncorked Harvest Chat", "description": "Autumn pours", "date": "2026-10-01", "videoUrl": "https://www.youtube.com/watch?v=dQw4w9WgXcQ"}
                          ],
                          "wines": [],
                          "aboutItems": [],
                          "memberSpotlight": []
                        }
                    """.trimIndent(),
                )
                var sizeInfo by mutableStateOf(WindowSizeInfo(WidthClass.Expanded, HeightClass.Medium))
                val repo = createTestAppRepository()
                val podcastsVm = PodcastsPageViewModel(repo)

                setContent {
                    KoinApplication(configuration = koinConfiguration {
                        modules(
                            module {
                                single { repo }
                                single { podcastsVm }
                            },
                        )
                    }) {
                        CompositionLocalProvider(LocalIsTouchDevice provides false) {
                            WdwTheme {
                                PodcastsPage(sizeInfo = sizeInfo, isObscured = false)
                            }
                        }
                    }
                }

                waitForIdle()
                val searchField = onNode(hasSetTextAction())
                searchField.requestFocus()
                searchField.performTextInput("Uncorked")
                waitForIdle()
                searchField.assertTextContains("Uncorked")
                searchField.assertIsFocused()
                assertEquals("Uncorked", podcastsVm.searchQuery.value)

                // Expanded -> Medium -> Expanded preserves BOTH text and keyboard focus
                sizeInfo = WindowSizeInfo(WidthClass.Medium, HeightClass.Medium)
                waitForIdle()
                onNode(hasSetTextAction()).assertTextContains("Uncorked")
                onNode(hasSetTextAction()).assertIsFocused()

                sizeInfo = WindowSizeInfo(WidthClass.Expanded, HeightClass.Medium)
                waitForIdle()
                onNode(hasSetTextAction()).assertTextContains("Uncorked")
                onNode(hasSetTextAction()).assertIsFocused()
            } finally {
                resetKoinSafely()
            }
        }
    }

    // ── Pass 3: EventsPage RSVPComponent focus across 840dp (P3-CONTENT-06) ──

    @Test
    fun rsvpComponentPreservesTextAndFocusAcross840dpResize() = runComposeUiTest {
        withTestBridgeHarness {
            DraftStorage.clearPrefix("")
            try {
                val event = Event(
                    id = 303L,
                    name = "Spring Rosé Tasting",
                    date = "2099-05-10",
                    time = "7:00 PM",
                    location = "Atlanta, GA",
                    description = "Rosé flight",
                )
                var isCompact by mutableStateOf(false)

                setContent {
                    WdwTheme {
                        RSVPComponent(
                            event = event,
                            onDismissRequest = {},
                            onSubmit = {},
                            isCompactScreen = isCompact,
                            uiState = LoginUIState.Authenticated,
                            userProfileData = null,
                            existingRsvp = null,
                            showProgressBar = false,
                            draftUserEmail = "elena@winedown.app",
                        )
                    }
                }

                waitForIdle()
                onNode(hasScrollToKeyAction()).performScrollToKey("rsvp_names")
                val firstName = onNodeWithText("First Name")
                firstName.requestFocus()
                firstName.performTextInput("Elena")
                waitForIdle()
                firstName.assertTextContains("Elena")
                firstName.assertIsFocused()

                // Resize Expanded -> Compact: text AND keyboard focus preserved!
                isCompact = true
                waitForIdle()
                onNode(hasScrollToKeyAction()).performScrollToKey("rsvp_names")
                onNodeWithText("First Name").assertTextContains("Elena")
                onNodeWithText("First Name").assertIsFocused()

                // Resize Compact -> Expanded: text AND keyboard focus preserved!
                isCompact = false
                waitForIdle()
                onNode(hasScrollToKeyAction()).performScrollToKey("rsvp_names")
                onNodeWithText("First Name").assertTextContains("Elena")
                onNodeWithText("First Name").assertIsFocused()
            } finally {
                DraftStorage.clearPrefix("")
            }
        }
    }

    // ── Pass 3: SettingsPage Compact Danger Zone focus syncs category (P3-AUTH-07) ──

    @Test
    fun settingsPageCompactDangerZoneFocusSyncsSelectedCategoryFromSecurityAcross840dp() = runComposeUiTest {
        withTestBridgeHarness {
            resetKoinSafely()
            try {
                var isCompact by mutableStateOf(false)
                val repo = createTestAppRepository()
                val authVm = AuthPageViewModel(repo)

                setContent {
                    KoinApplication(configuration = koinConfiguration {
                        modules(module { single { repo } })
                    }) {
                        CompositionLocalProvider(
                            LocalFeatureFlags provides FeatureFlags(),
                        ) {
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
                // 1. Start in Expanded: open Danger Zone -> click "Delete My Account"
                onNodeWithText("Danger Zone").performClick()
                waitForIdle()
                onNodeWithText("Delete My Account").performScrollTo().performClick()
                waitForIdle()

                // 2. Switch sidebar to Security (selectedCategoryName = "SECURITY")
                onNodeWithText("Security").performClick()
                waitForIdle()

                // 3. Resize Expanded -> Compact: focus the already-open Danger Zone confirm field (still empty "")
                isCompact = true
                waitForIdle()
                val confirmField = onNode(hasSetTextAction())
                confirmField.performScrollTo()
                confirmField.requestFocus()
                waitForIdle()
                confirmField.assertIsFocused()

                // 4. Resize Compact -> Expanded (840dp): selectedCategoryName MUST sync to DANGER_ZONE,
                //    keeping sharedDeleteAccountSection mounted and focused!
                isCompact = false
                waitForIdle()
                onNode(hasSetTextAction()).assertIsFocused()
            } finally {
                resetKoinSafely()
            }
        }
    }

    // ── Pass 3: ContactFormDialog explicit Cancel clears DraftStorage (P3-SOCIAL-17) ──

    @Test
    fun contactFormDialogExplicitCancelClearsDraftStorage() = runComposeUiTest {
        withTestBridgeHarness {
            DraftStorage.clearPrefix("")
            try {
                var showDialog by mutableStateOf(true)
                var generation by mutableIntStateOf(0)

                setContent {
                    WdwTheme {
                        if (showDialog) {
                            key(generation) {
                                ContactFormDialog(onDismiss = { showDialog = false })
                            }
                        }
                    }
                }

                waitForIdle()
                onNodeWithText("Name").performTextInput("Cancel Test User")
                onNodeWithText("Your email").performTextInput("cancel@winedown.app")
                onNodeWithText("Message").performTextInput("Draft to be cancelled")
                waitForIdle()
                assertTrue(
                    DraftStorage.loadString("public:contact_form")?.contains("Cancel Test User") == true,
                )

                // Explicit Cancel must clear persisted DraftStorage
                onNodeWithText("Cancel").performClick()
                waitForIdle()
                assertFalse(showDialog)
                assertNull(DraftStorage.loadString("public:contact_form"))

                // Reopening fresh dialog starts blank
                generation++
                showDialog = true
                waitForIdle()
                onNodeWithText("Cancel Test User").assertDoesNotExist()
            } finally {
                DraftStorage.clearPrefix("")
            }
        }
    }

    @Test
    fun retiredClientFlagsKeepCancelRsvpAndSettingsSectionsUnconditionallyVisible() = runComposeUiTest {
        withTestBridgeHarness {
            resetKoinSafely()
            try {
                var cancelClicked = false
                var showSettings by mutableStateOf(false)
                val repo = createTestAppRepository()
                val authVm = AuthPageViewModel(repo)
                val event = Event(
                    id = 4201L,
                    name = "Spring Tasting",
                    date = "2099-05-14",
                    time = "7:00 PM",
                    location = "Atlanta, GA",
                    description = "Curated pours",
                )

                setContent {
                    KoinApplication(configuration = koinConfiguration {
                        modules(module { single { repo } })
                    }) {
                        CompositionLocalProvider(LocalFeatureFlags provides FeatureFlags()) {
                            WdwTheme {
                                if (!showSettings) {
                                    EventCard(
                                        event = event,
                                        showUpcoming = true,
                                        userHasRsvped = true,
                                        onRsvpClick = {},
                                        onCancelRsvpClick = { cancelClicked = true },
                                    )
                                } else {
                                    SettingsPage(
                                        isCompactScreen = true,
                                        viewModel = authVm,
                                        onLogout = {},
                                        onNavigateBack = {},
                                    )
                                }
                            }
                        }
                    }
                }

                waitForIdle()
                onNodeWithText("Cancel RSVP").assertIsDisplayed().performClick()
                assertTrue(cancelClicked, "Cancel RSVP button must render & fire without any flag gate")

                showSettings = true
                waitForIdle()
                onNodeWithText("Notification Preferences").performScrollTo().assertIsDisplayed()
                onNodeWithText("Event Reminders").performScrollTo().assertIsDisplayed()
                onNodeWithText("Passkeys (0/8)").performScrollTo().assertIsDisplayed()
            } finally {
                resetKoinSafely()
            }
        }
    }

    @Test
    fun eventDetailContentExposesCancelRsvpOnlyForUpcomingRsvpedEvents() = runComposeUiTest {
        withTestBridgeHarness {
            var cancelClicks = 0
            var rsvpClicks = 0
            var hasRsvped by mutableStateOf(true)
            var isCancelling by mutableStateOf(false)
            val upcomingEvent = Event(
                id = 4202L,
                name = "Summer Reserve",
                date = "2099-07-16",
                time = "7:00 PM",
                location = "Atlanta, GA",
                description = "Cellar selections",
            )
            val pastEvent = upcomingEvent.copy(
                id = 4203L,
                name = "Past Vintage",
                date = "2020-01-15",
            )
            var activeEvent by mutableStateOf(upcomingEvent)

            setContent {
                WdwTheme {
                    EventDetailContent(
                        event = activeEvent,
                        onCloseClick = {},
                        onRsvpClick = { rsvpClicks++ },
                        userHasRsvped = hasRsvped,
                        onCancelRsvpClick = { cancelClicks++ },
                        isCancelling = isCancelling,
                    )
                }
            }

            waitForIdle()
            onNodeWithText("Modify RSVP").performScrollTo().assertIsDisplayed()
            onNodeWithText("Cancel RSVP").performScrollTo().assertIsDisplayed().performClick()
            assertEquals(1, cancelClicks, "EventDetailContent Cancel RSVP must invoke callback")

            // Optimistic cancel strips eventRsvps while cancelRsvp is still in flight:
            // disabled "Cancelling…" must remain visible and primary CTA must be disabled.
            hasRsvped = false
            isCancelling = true
            waitForIdle()
            onNodeWithText("Cancelling…").performScrollTo().assertIsDisplayed()
            onNodeWithText("Register").performScrollTo().performClick()
            assertEquals(0, rsvpClicks, "Primary Register CTA must stay disabled while cancelling")

            // Once cancellation settles, Cancel RSVP disappears and Register is clickable
            isCancelling = false
            waitForIdle()
            onNodeWithText("Cancelling…").assertDoesNotExist()
            onNodeWithText("Cancel RSVP").assertDoesNotExist()
            onNodeWithText("Register").performScrollTo().assertIsDisplayed().performClick()
            assertEquals(1, rsvpClicks, "Register CTA must re-enable after cancellation settles")

            // Past events must hide both Modify RSVP and Cancel RSVP even when RSVP'd
            hasRsvped = true
            activeEvent = pastEvent
            waitForIdle()
            onNodeWithText("Modify RSVP").assertDoesNotExist()
            onNodeWithText("Cancel RSVP").assertDoesNotExist()
        }
    }
}
