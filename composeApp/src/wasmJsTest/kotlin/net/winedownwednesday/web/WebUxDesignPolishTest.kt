package net.winedownwednesday.web

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.test.runTest
import net.winedownwednesday.web.composables.AutoScrollingEventDisplay
import net.winedownwednesday.web.composables.CompactFooter
import net.winedownwednesday.web.composables.DELETE_ACCOUNT_URL
import net.winedownwednesday.web.composables.EventCard
import net.winedownwednesday.web.composables.Footer
import net.winedownwednesday.web.composables.HeightClass
import net.winedownwednesday.web.composables.KeyboardShortcutController
import net.winedownwednesday.web.composables.LegalPoliciesCard
import net.winedownwednesday.web.composables.LoginLegalLinksFooter
import net.winedownwednesday.web.composables.MenuEntry
import net.winedownwednesday.web.composables.MobileBottomNavBar
import net.winedownwednesday.web.composables.PRIVACY_POLICY_URL
import net.winedownwednesday.web.composables.Route
import net.winedownwednesday.web.composables.SkipToMainContentButton
import net.winedownwednesday.web.composables.TERMS_OF_USE_URL
import net.winedownwednesday.web.composables.TopNavBar
import net.winedownwednesday.web.composables.WdwBurgundy
import net.winedownwednesday.web.composables.WdwBurgundyLight
import net.winedownwednesday.web.composables.WdwContextMenuCard
import net.winedownwednesday.web.composables.WdwModalCloseButton
import net.winedownwednesday.web.composables.WdwModalOverlay
import net.winedownwednesday.web.composables.WdwOrange
import net.winedownwednesday.web.composables.WdwOrangeLightText
import net.winedownwednesday.web.composables.WdwTabletNavigationRail
import net.winedownwednesday.web.composables.WdwTheme
import net.winedownwednesday.web.composables.WidthClass
import net.winedownwednesday.web.composables.WindowSizeInfo
import net.winedownwednesday.web.composables.resolveFullscreenStableWindowSize
import net.winedownwednesday.web.composables.toPageTitle
import net.winedownwednesday.web.composables.wdwAccentColor
import net.winedownwednesday.web.composables.wdwStickyFooterArrangement
import net.winedownwednesday.web.data.Event
import net.winedownwednesday.web.ui.icons.WdwIcons
import net.winedownwednesday.web.viewmodels.AboutPageViewModel
import net.winedownwednesday.web.viewmodels.EventsPageViewModel
import net.winedownwednesday.web.viewmodels.HomePageViewModel
import net.winedownwednesday.web.viewmodels.LoginUIState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class WebUxDesignPolishTest {

    @Test
    fun themeSchemesCompleteWithZeroPurpleFallbackAndEditorialIvoryLight() = runComposeUiTest {
        var darkPrimaryContainer: Color? = null
        var darkTertiary: Color? = null
        var darkAccent: Color? = null
        var lightBg: Color? = null
        var lightPrimary: Color? = null
        var lightAccent: Color? = null
        var isDark by mutableStateOf(true)

        setContent {
            WdwTheme(isDark = isDark) {
                val cs = MaterialTheme.colorScheme
                if (isDark) {
                    darkPrimaryContainer = cs.primaryContainer
                    darkTertiary = cs.tertiary
                    darkAccent = wdwAccentColor(true)
                } else {
                    lightBg = cs.background
                    lightPrimary = cs.primary
                    lightAccent = wdwAccentColor(false)
                }
            }
        }

        waitForIdle()
        // Material 3 default dark primaryContainer fallback is #4F378B (purple)
        assertNotEquals(Color(0xFF4F378B), darkPrimaryContainer)
        assertEquals(Color(0xFF2D1E16), darkPrimaryContainer)
        assertEquals(WdwBurgundy, darkTertiary)
        assertEquals(WdwOrange, darkAccent)

        isDark = false
        waitForIdle()
        assertEquals(Color(0xFFFAF6EE), lightBg)
        assertEquals(Color(0xFFF3ECDF), lightPrimary)
        assertEquals(WdwOrangeLightText, lightAccent)
        assertNotEquals(WdwBurgundy, WdwBurgundyLight)
    }

    @Test
    fun keyboardShortcutControllerHonorsLifoPriorityAndSearchDispatch() {
        val controller = KeyboardShortcutController()
        val order = mutableListOf<String>()

        assertFalse(controller.dispatchEscape())
        assertFalse(controller.dispatchFocusSearch())

        val disposeDetail = controller.registerEscapeHandler(priority = 5) { order.add("detail") }
        val disposeGallery = controller.registerEscapeHandler(priority = 20) { order.add("gallery") }

        assertTrue(controller.dispatchEscape())
        assertEquals(listOf("gallery"), order)

        disposeGallery()
        assertTrue(controller.dispatchEscape())
        assertEquals(listOf("gallery", "detail"), order)

        disposeDetail()
        assertFalse(controller.dispatchEscape())

        var searchFocused = false
        val disposeSearch = controller.registerSearchFocus { searchFocused = true }
        assertTrue(controller.dispatchFocusSearch())
        assertTrue(searchFocused)

        disposeSearch()
        assertFalse(controller.dispatchFocusSearch())
    }

    @Test
    fun contextMenuCardRendersStandardAndVinoActionsWithBadges() = runComposeUiTest {
        var invokedAction: String? = null
        var closed = false
        val fakeSession = object : TextContextMenuSession {
            override fun close() {
                closed = true
            }
        }
        val entries = listOf(
            MenuEntry.Action(
                key = "copy",
                label = "Copy",
                icon = WdwIcons.ContentCopy,
                shortcutMac = "⌘C",
                shortcutOther = "Ctrl+C",
                onInvoke = { s, _ ->
                    invokedAction = "copy"
                    s.close()
                },
            ),
            MenuEntry.Separator,
            MenuEntry.Action(
                key = "vino_improve",
                label = "Improve with Vino",
                icon = WdwIcons.AutoAwesome,
                badge = "Vino",
                isAccent = true,
                onInvoke = { s, _ ->
                    invokedAction = "vino_improve"
                    s.close()
                },
            ),
        )

        setContent {
            WdwTheme(isDark = true) {
                WdwContextMenuCard(
                    entries = entries,
                    session = fakeSession,
                )
            }
        }

        waitForIdle()
        onNodeWithText("Copy").assertIsDisplayed()
        onNodeWithText("Improve with Vino").assertIsDisplayed()
        onNodeWithText("Vino").assertIsDisplayed()

        onNodeWithText("Improve with Vino").performClick()
        waitForIdle()
        assertEquals("vino_improve", invokedAction)
        assertTrue(closed)
    }

    @Test
    fun topNavBarDynamicallyHidesTastingNotesAndIncludesThemeToggle() = runComposeUiTest {
        var showBlog by mutableStateOf(false)
        var themeToggleCount = 0

        setContent {
            WdwTheme(isDark = true) {
                TopNavBar(
                    currentRoute = Route.Home,
                    uiState = LoginUIState.Idle,
                    onNavigate = {},
                    onLogout = {},
                    isCompactScreen = false,
                    isDarkTheme = true,
                    showBlogNav = showBlog,
                    onThemeToggle = { themeToggleCount++ },
                )
            }
        }

        waitForIdle()
        onNodeWithText("Home").assertIsDisplayed()
        onNodeWithText("Tasting Notes").assertDoesNotExist()
        onNodeWithContentDescription("Switch to light mode").performClick()
        assertEquals(1, themeToggleCount)

        showBlog = true
        waitForIdle()
        onNodeWithText("Tasting Notes").assertIsDisplayed()
    }

    @Test
    fun mobileBottomNavAndTabletRailHideBubblyChatWhenLoggedOut() = runComposeUiTest {
        var authState by mutableStateOf<LoginUIState>(LoginUIState.Idle)

        setContent {
            WdwTheme(isDark = true) {
                MobileBottomNavBar(
                    currentRoute = Route.Home,
                    uiState = authState,
                    onNavigate = {},
                )
            }
        }

        waitForIdle()
        onNodeWithText("Home").assertIsDisplayed()
        onNodeWithText("Gatherings").assertIsDisplayed()
        onNodeWithText("Bubbly Chat").assertDoesNotExist()

        authState = LoginUIState.Authenticated
        waitForIdle()
        onNodeWithText("Bubbly Chat").assertIsDisplayed()
    }

    @Test
    fun tabletNavigationRailHidesBubblyChatWhenLoggedOutAndRespectsShowBlogNav() = runComposeUiTest {
        var authState by mutableStateOf<LoginUIState>(LoginUIState.Idle)
        var showBlog by mutableStateOf(false)

        setContent {
            WdwTheme(isDark = false) {
                WdwTabletNavigationRail(
                    currentRoute = Route.Home,
                    uiState = authState,
                    isDarkTheme = false,
                    showBlogNav = showBlog,
                    onThemeToggle = {},
                    onNavigate = {},
                )
            }
        }

        waitForIdle()
        onNodeWithText("Bubbly Chat").assertDoesNotExist()
        onNodeWithText("Tasting Notes").assertDoesNotExist()

        authState = LoginUIState.Authenticated
        showBlog = true
        waitForIdle()
        onNodeWithText("Bubbly Chat").assertIsDisplayed()
        onNodeWithText("Tasting Notes").assertIsDisplayed()
    }

    @Test
    fun routeToPageTitleProvidesBrandedTitlesForAllRoutes() {
        val routes = listOf(
            Route.Home,
            Route.About,
            Route.Members,
            Route.Podcasts,
            Route.Events,
            Route.Wines,
            Route.Login,
            Route.Profile,
            Route.Blog,
            Route.Messaging,
            Route.Settings,
        )
        val titles = routes.map { it.toPageTitle() }
        assertEquals(routes.size, titles.toSet().size)
        titles.forEach { title ->
            assertTrue(title.contains("Wine Down Wednesday"), "Expected branded title: $title")
        }
    }

    @Test
    fun eventsViewModelAutoSwitchesToPastWhenUpcomingEmptyAndRespectsManualToggle() = runTest {
        withTestBridgeHarness {
            setMockFetchRoute(
                pattern = "getInitialData",
                body = """
                    {
                      "members": [],
                      "events": [
                        {
                          "id": 401,
                          "name": "Autumn Reserve Tasting",
                          "description": "Past showcase",
                          "date": "2024-10-16",
                          "time": "19:00",
                          "location": "Atlanta",
                          "eventType": "SOCIAL_EVENT",
                          "imageUrl": ""
                        },
                        {
                          "id": 402,
                          "name": "Winter Cellar Night",
                          "description": "Most recent past gathering",
                          "date": "2025-12-03",
                          "time": "19:00",
                          "location": "Atlanta",
                          "eventType": "SOCIAL_EVENT",
                          "imageUrl": ""
                        }
                      ],
                      "episodes": [],
                      "wines": [],
                      "aboutItems": [],
                      "memberSpotlight": []
                    }
                """.trimIndent(),
            )
            val repo = createTestAppRepository()
            val eventsVm = EventsPageViewModel(repo)
            val homeVm = HomePageViewModel(repo)

            assertTrue(
                waitUntil { !eventsVm.isLoading.value && !eventsVm.showUpcoming.value },
                "EventsPageViewModel should auto-switch to Past Events when upcoming is empty",
            )
            assertEquals(
                listOf(402L, 401L),
                eventsVm.pastEvents.value?.map { it.id },
                "Past events should be sorted newest-first",
            )
            assertTrue(waitUntil { homeVm.recentPastEvents.value.size == 2 })
            assertEquals(402L, homeVm.recentPastEvents.value.first().id)

            // Manual toggle back to Upcoming must stick
            eventsVm.setShowUpcoming(true)
            assertTrue(eventsVm.showUpcoming.value)
        }
    }

    @Test
    fun fullscreenWindowSizeLockPreservesCompactLayoutDuringFullscreenAndExitSettle() {
        val compact = WindowSizeInfo(WidthClass.Compact, HeightClass.Medium)
        val large = WindowSizeInfo(WidthClass.Large, HeightClass.Expanded)

        // Active DOM fullscreen expands viewport to Large -> stays locked to Compact
        assertEquals(
            compact,
            resolveFullscreenStableWindowSize(
                rawSizeInfo = large,
                lastStable = compact,
                isFullscreenActive = true,
                isExitSettling = false,
            ),
        )

        // During macOS exit shrink animation while width hasn't returned yet -> still locked
        assertEquals(
            compact,
            resolveFullscreenStableWindowSize(
                rawSizeInfo = large,
                lastStable = compact,
                isFullscreenActive = false,
                isExitSettling = true,
            ),
        )

        // Once viewport shrinks back to Compact width class -> matches smoothly
        assertEquals(
            compact,
            resolveFullscreenStableWindowSize(
                rawSizeInfo = compact,
                lastStable = compact,
                isFullscreenActive = false,
                isExitSettling = true,
            ),
        )

        // Normal non-fullscreen resize updates immediately to Large
        assertEquals(
            large,
            resolveFullscreenStableWindowSize(
                rawSizeInfo = large,
                lastStable = compact,
                isFullscreenActive = false,
                isExitSettling = false,
            ),
        )
    }

    @Test
    fun wdwModalOverlayRendersContentAndDismissesViaCloseButton() = runComposeUiTest {
        var visible by mutableStateOf(true)

        setContent {
            WdwTheme(isDark = false) {
                if (visible) {
                    WdwModalOverlay(
                        onDismissRequest = { visible = false },
                        showCrest = true,
                        animateEntrance = false,
                    ) {
                        Text("Editorial Modal Body")
                        WdwModalCloseButton(
                            onClick = { visible = false },
                            contentDescription = "Close modal",
                        )
                    }
                }
            }
        }

        waitForIdle()
        onNodeWithText("Editorial Modal Body").assertIsDisplayed()
        onNodeWithContentDescription("Close modal").performClick()
        waitForIdle()
        assertFalse(visible)
        onNodeWithText("Editorial Modal Body").assertDoesNotExist()
    }

    @Test
    fun stickyFooterArrangementAnchorsShortContentAndPreservesTallScroll() {
        val density = Density(density = 1f)
        val arrangement = wdwStickyFooterArrangement(16.dp)

        // Structural equality ensures Compose skips unnecessary relayout across recompositions
        assertEquals(wdwStickyFooterArrangement(16.dp), arrangement)
        assertNotEquals(wdwStickyFooterArrangement(12.dp), arrangement)

        // Short content (120 + 16 + 480 + 16 + 120 = 752 < 900) pins footer to 900 - 120 = 780
        val shortOut = IntArray(3)
        with(arrangement) {
            density.arrange(
                totalSize = 900,
                sizes = intArrayOf(120, 480, 120),
                outPositions = shortOut,
            )
        }
        assertEquals(listOf(0, 136, 780), shortOut.toList())

        // Tall content (752 >= 700) stacks normally without pulling footer up over content
        val tallOut = IntArray(3)
        with(arrangement) {
            density.arrange(
                totalSize = 700,
                sizes = intArrayOf(120, 480, 120),
                outPositions = tallOut,
            )
        }
        assertEquals(listOf(0, 136, 632), tallOut.toList())

        // Single-item list stays anchored at top (never pushed down without preceding content)
        val singleOut = IntArray(1)
        with(arrangement) {
            density.arrange(
                totalSize = 900,
                sizes = intArrayOf(120),
                outPositions = singleOut,
            )
        }
        assertEquals(listOf(0), singleOut.toList())

        // Empty list is a safe no-op
        val emptyOut = IntArray(0)
        with(arrangement) {
            density.arrange(
                totalSize = 900,
                sizes = intArrayOf(),
                outPositions = emptyOut,
            )
        }
    }

    @Test
    fun stickyFooterLazyColumnPinsFooterFlushToBottomOfViewport() = runComposeUiTest {
        var containerHeightPx = 0
        var footerBottomPx = 0

        setContent {
            WdwTheme(isDark = true) {
                LazyColumn(
                    verticalArrangement = wdwStickyFooterArrangement(16.dp),
                    modifier = Modifier
                        .width(400.dp)
                        .height(600.dp)
                        .onGloballyPositioned { containerHeightPx = it.size.height },
                ) {
                    item(key = "hero") {
                        Box(Modifier.fillMaxWidth().height(120.dp)) {
                            Text("Short Page Hero")
                        }
                    }
                    item(key = "footer") {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(80.dp)
                                .onGloballyPositioned { coords ->
                                    footerBottomPx =
                                        coords.positionInParent().y.toInt() + coords.size.height
                                },
                        ) {
                            Text("Sticky Footer")
                        }
                    }
                }
            }
        }

        waitForIdle()
        onNodeWithText("Short Page Hero").assertIsDisplayed()
        onNodeWithText("Sticky Footer").assertIsDisplayed()
        assertTrue(containerHeightPx > 0)
        assertEquals(containerHeightPx, footerBottomPx)
    }

    @Test
    fun skipToMainContentButtonExposesAccessibleNameWhenUnfocused() = runComposeUiTest {
        var skippedCount = 0

        setContent {
            WdwTheme(isDark = true) {
                SkipToMainContentButton(onSkip = { skippedCount++ })
            }
        }

        waitForIdle()
        val node = onNodeWithContentDescription("Skip to main content")
        node.assertExists()
        val config = node.fetchSemanticsNode().config
        assertEquals(Role.Button, config[SemanticsProperties.Role])
        assertEquals(listOf("Skip to main content"), config[SemanticsProperties.ContentDescription])
        node.performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        assertEquals(1, skippedCount)
    }

    @Test
    fun homeEventCardDesktopShowsDescriptionLocationDateAndCtaWithoutClipping() = runComposeUiTest {
        val sampleEvent = Event(
            id = 1780759520130L,
            name = "Wine Down Wednesday: The World Cup Edition",
            date = "2026-06-17",
            description = "The tournament is on, and we're bringing the global competition straight to our glasses!",
            location = "1634 Omara Lane SE Smyrna, GA 30082",
        )
        val desktopSize = WindowSizeInfo(
            widthClass = WidthClass.Large,
            heightClass = HeightClass.Expanded,
        )
        var exploreClicks = 0

        setContent {
            WdwTheme(isDark = true) {
                Box(modifier = Modifier.width(400.dp)) {
                    AutoScrollingEventDisplay(
                        title = "Recent Gathering",
                        events = listOf(sampleEvent),
                        isPastFallback = true,
                        onExploreEventsClick = { exploreClicks++ },
                        sizeInfo = desktopSize,
                        isLoaded = true,
                    )
                }
            }
        }

        waitForIdle()
        onNodeWithText("Recent Gathering").assertIsDisplayed()
        onNodeWithText("Past Highlight").assertIsDisplayed()
        onNodeWithText("Wine Down Wednesday: The World Cup Edition").assertIsDisplayed()
        onNodeWithText(
            "The tournament is on, and we're bringing the global competition straight to our glasses!"
        ).assertIsDisplayed()
        onNodeWithText("Location: 1634 Omara Lane SE Smyrna, GA 30082").assertIsDisplayed()
        onNodeWithText("Date: Jun 17, 2026").assertIsDisplayed()
        onNodeWithText("Browse All Gatherings →").assertIsDisplayed().performClick()
        assertEquals(1, exploreClicks)
    }

    @Test
    fun homeEventCardMobileWrapsContentWithoutTrailingVoid() = runComposeUiTest {
        val sampleEvent = Event(
            id = 1780759520130L,
            name = "Wine Down Wednesday: The World Cup Edition",
            date = "2026-06-17",
            description = "The tournament is on, and we're bringing the global competition straight to our glasses!",
            location = "1634 Omara Lane SE Smyrna, GA 30082",
        )
        val compactSize = WindowSizeInfo(
            widthClass = WidthClass.Compact,
            heightClass = HeightClass.Medium,
        )
        var cardBottomPx = 0f
        var cardTopPx = 0f
        var densityScale = 1f

        setContent {
            densityScale = LocalDensity.current.density
            WdwTheme(isDark = true) {
                LazyColumn(modifier = Modifier.width(390.dp).height(844.dp)) {
                    item(key = "card") {
                        AutoScrollingEventDisplay(
                            title = "Recent Gathering",
                            events = listOf(sampleEvent),
                            isPastFallback = true,
                            onExploreEventsClick = {},
                            sizeInfo = compactSize,
                            isLoaded = true,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                val bounds = coords.boundsInRoot()
                                cardTopPx = bounds.top
                                cardBottomPx = bounds.bottom
                            },
                        )
                    }
                }
            }
        }

        waitForIdle()
        val ctaNode = onNodeWithText("Browse All Gatherings →")
        ctaNode.assertIsDisplayed()
        val ctaBottomPx = ctaNode.fetchSemanticsNode().boundsInRoot.bottom
        val trailingGapDp = (cardBottomPx - ctaBottomPx) / densityScale
        val cardHeightDp = (cardBottomPx - cardTopPx) / densityScale
        assertTrue(
            trailingGapDp <= 40f,
            "Expected tight mobile card bottom padding (<= 40dp), was ${trailingGapDp}dp (card=${cardHeightDp}dp)",
        )
        assertTrue(
            cardHeightDp < 560f,
            "Expected compact mobile card height (< 560dp), was ${cardHeightDp}dp",
        )
    }

    @Test
    fun eventCardOmitsBlankLocationAndShowsFormattedDate() = runComposeUiTest {
        val noLocationEvent = Event(
            id = 20250122L,
            name = "Wine Down Wednesday: The 2025 Kickoff",
            date = "2025-01-22",
            description = "Starting 2025 strong with the first WDW of the year!",
            location = "",
        )

        setContent {
            WdwTheme(isDark = true) {
                Box(modifier = Modifier.width(360.dp)) {
                    EventCard(
                        event = noLocationEvent,
                        showUpcoming = false,
                        userHasRsvped = false,
                        onRsvpClick = {},
                    )
                }
            }
        }

        waitForIdle()
        onNodeWithText("Wine Down Wednesday: The 2025 Kickoff").assertIsDisplayed()
        onNodeWithText("Location: ").assertDoesNotExist()
        onNodeWithText("Date: Jan 22, 2025").assertIsDisplayed()
    }

    @Test
    fun aboutPageViewModelMapsAllSixSectionsToDistinctDrawables() = runTest {
        withTestBridgeHarness {
            setMockFetchRoute(
                pattern = "getInitialData",
                body = """{
                    "members": [],
                    "events": [],
                    "episodes": [],
                    "wines": [],
                    "memberSpotlight": [],
                    "aboutItems": [
                        {"title":"Vision","content":"Vision body"},
                        {"title":"History","content":"History body"},
                        {"title":"Membership","content":"Membership body"},
                        {"title":"Events","content":"Events body"},
                        {"title":"Community Engagement","content":"Community body"},
                        {"title":"Contact Us","content":"Contact body"}
                    ]
                }""",
            )
            val repo = createTestAppRepository()
            val vm = AboutPageViewModel(repo)
            assertTrue(
                waitUntil { vm.aboutSections.value.size == 6 },
                "AboutPageViewModel should map all 6 about sections",
            )
            val sections = vm.aboutSections.value
            val imagesByTitle = sections.associate { it.title to it.imageRes }
            assertEquals(6, imagesByTitle.values.filterNotNull().toSet().size)
            assertNotEquals(imagesByTitle["Membership"], imagesByTitle["Events"])
        }
    }

    @Test
    fun firstPartyLegalUrlsReplaceThirdPartyPrivacyHost() {
        assertEquals("/privacy", PRIVACY_POLICY_URL)
        assertEquals("/terms", TERMS_OF_USE_URL)
        assertEquals("/delete-account", DELETE_ACCOUNT_URL)
        assertFalse(PRIVACY_POLICY_URL.contains("freeprivacypolicy", ignoreCase = true))
    }

    @Test
    fun desktopAndCompactFootersExposeAccessibleFirstPartyLegalLinks() = runComposeUiTest {
        setContent {
            WdwTheme(isDark = true) {
                Box(modifier = Modifier.width(1200.dp)) {
                    Footer(onContactClick = {}, onShortcutsClick = {})
                }
            }
        }
        waitForIdle()
        onNodeWithContentDescription("Open Privacy Policy").assertIsDisplayed()
        onNodeWithContentDescription("Open Terms of Use & Community Guidelines").assertIsDisplayed()
        onNodeWithContentDescription("Open Account & Data Deletion").assertIsDisplayed()
    }

    @Test
    fun compactFooterExposesAccessibleLegalLinksOnNarrowMobile() = runComposeUiTest {
        setContent {
            WdwTheme(isDark = false) {
                Box(modifier = Modifier.width(360.dp)) {
                    CompactFooter(onContactClick = {})
                }
            }
        }
        waitForIdle()
        onNodeWithContentDescription("Open Privacy Policy").assertIsDisplayed()
        onNodeWithContentDescription("Open Terms of Use & Community Guidelines").assertIsDisplayed()
        onNodeWithContentDescription("Open Account & Data Deletion").assertIsDisplayed()
    }

    @Test
    fun loginLegalFooterTriggersAllThreeFirstPartyRoutes() = runComposeUiTest {
        val opened = mutableListOf<String>()

        setContent {
            WdwTheme(isDark = true) {
                Box(modifier = Modifier.width(440.dp)) {
                    LoginLegalLinksFooter(onOpenUrl = { opened.add(it) })
                }
            }
        }
        waitForIdle()
        onNodeWithContentDescription("Open Privacy Policy").assertIsDisplayed().performClick()
        onNodeWithContentDescription("Open Terms of Use").assertIsDisplayed().performClick()
        onNodeWithContentDescription("Open Account & Data Deletion").assertIsDisplayed().performClick()
        assertEquals(listOf("/privacy", "/terms", "/delete-account"), opened)
    }

    @Test
    fun settingsLegalPoliciesCardTriggersAllThreeFirstPartyRoutes() = runComposeUiTest {
        val opened = mutableListOf<String>()

        setContent {
            WdwTheme(isDark = false) {
                Box(modifier = Modifier.width(440.dp)) {
                    LegalPoliciesCard(onOpenUrl = { opened.add(it) })
                }
            }
        }
        waitForIdle()
        onNodeWithText("Legal & Policies").assertIsDisplayed()
        onNodeWithContentDescription("Open Privacy Policy").assertIsDisplayed().performClick()
        onNodeWithContentDescription("Open Terms of Use & Community Guidelines").assertIsDisplayed().performClick()
        onNodeWithContentDescription("Open Account & Data Deletion").assertIsDisplayed().performClick()
        assertEquals(listOf("/privacy", "/terms", "/delete-account"), opened)
    }
}
