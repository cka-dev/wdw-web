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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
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
import net.winedownwednesday.web.composables.HeightClass
import net.winedownwednesday.web.composables.KeyboardShortcutController
import net.winedownwednesday.web.composables.MenuEntry
import net.winedownwednesday.web.composables.MobileBottomNavBar
import net.winedownwednesday.web.composables.Route
import net.winedownwednesday.web.composables.SkipToMainContentButton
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
import net.winedownwednesday.web.ui.icons.WdwIcons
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
}
