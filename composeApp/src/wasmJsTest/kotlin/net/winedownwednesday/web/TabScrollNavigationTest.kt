package net.winedownwednesday.web

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import net.winedownwednesday.web.composables.HeightClass
import net.winedownwednesday.web.composables.LocalTabScrollBlocker
import net.winedownwednesday.web.composables.Route
import net.winedownwednesday.web.composables.TabScrollBlocker
import net.winedownwednesday.web.composables.TabScrollDiscoveryPill
import net.winedownwednesday.web.composables.TabScrollEdgePeekIndicator
import net.winedownwednesday.web.composables.TabScrollGestureEngine
import net.winedownwednesday.web.composables.TabScrollMode
import net.winedownwednesday.web.composables.TopNavBar
import net.winedownwednesday.web.composables.WdwModalOverlay
import net.winedownwednesday.web.composables.WdwTheme
import net.winedownwednesday.web.composables.WidthClass
import net.winedownwednesday.web.composables.WindowSizeInfo
import net.winedownwednesday.web.composables.clearTabScrollTipSeenForTest
import net.winedownwednesday.web.composables.hasSeenTabScrollTip
import net.winedownwednesday.web.composables.markTabScrollTipSeen
import net.winedownwednesday.web.composables.orderedTopLevelTabs
import net.winedownwednesday.web.composables.resolveAdjacentTab
import net.winedownwednesday.web.composables.toTabLabel
import net.winedownwednesday.web.composables.wdwHorizontalScrollRegion
import net.winedownwednesday.web.composables.wdwTabScrollNavigation
import net.winedownwednesday.web.viewmodels.LoginUIState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TabScrollNavigationTest {

    @Test
    fun orderedTopLevelTabsMatchDesktopTabletAndCompactLayouts() {
        val desktop = WindowSizeInfo(WidthClass.Large, HeightClass.Expanded)
        val tablet = WindowSizeInfo(WidthClass.Medium, HeightClass.Expanded)
        val compact = WindowSizeInfo(WidthClass.Compact, HeightClass.Medium)

        assertEquals(
            listOf(
                Route.Home,
                Route.About,
                Route.Blog,
                Route.Members,
                Route.Podcasts,
                Route.Events,
                Route.Wines,
                Route.Messaging,
            ),
            orderedTopLevelTabs(desktop, isLoggedIn = true, showBlogNav = true),
        )
        assertEquals(
            listOf(
                Route.Home,
                Route.About,
                Route.Members,
                Route.Podcasts,
                Route.Events,
                Route.Wines,
            ),
            orderedTopLevelTabs(desktop, isLoggedIn = false, showBlogNav = false),
        )
        assertEquals(
            listOf(
                Route.Home,
                Route.Events,
                Route.Wines,
                Route.Podcasts,
                Route.Blog,
                Route.Members,
                Route.About,
                Route.Messaging,
            ),
            orderedTopLevelTabs(tablet, isLoggedIn = true, showBlogNav = true),
        )
        assertEquals(
            listOf(Route.Home, Route.Podcasts, Route.Events, Route.Wines),
            orderedTopLevelTabs(compact, isLoggedIn = false, showBlogNav = true),
        )
    }

    @Test
    fun resolveAdjacentTabClampsAtEndsAndIgnoresUtilityRoutes() {
        val tabs = listOf(Route.Home, Route.About, Route.Members, Route.Wines)

        assertNull(resolveAdjacentTab(Route.Home, tabs, step = -1))
        assertEquals(Route.About, resolveAdjacentTab(Route.Home, tabs, step = 1))
        assertEquals(Route.Members, resolveAdjacentTab(Route.Wines, tabs, step = -1))
        assertNull(resolveAdjacentTab(Route.Wines, tabs, step = 1))
        assertNull(resolveAdjacentTab(Route.About, tabs, step = 0))

        // Non-tab utility/account routes never scroll-switch
        assertNull(resolveAdjacentTab(Route.Login, tabs, step = 1))
        assertNull(resolveAdjacentTab(Route.Profile, tabs, step = -1))
        assertNull(resolveAdjacentTab(Route.Settings, tabs, step = 1))
    }

    @Test
    fun gestureEngineHandlesTrackpadSwipeAndAbsorbsDecayingInertiaTail() {
        val engine = TabScrollGestureEngine()
        var nowMs = 1_000L

        // Gentle Safari/MacBook two-finger swipe right (next tab): crosses 45px on frame 3
        val f1 = engine.onWheel(TabScrollMode.HorizontalOnly, 12f, 1f, false, false, nowMs)
        assertEquals(0, f1.step)
        assertTrue(f1.shouldConsume)

        nowMs += 16L
        val f2 = engine.onWheel(TabScrollMode.HorizontalOnly, 18f, 2f, false, false, nowMs)
        assertEquals(0, f2.step)
        assertTrue(f2.shouldConsume)

        nowMs += 16L
        val f3 = engine.onWheel(TabScrollMode.HorizontalOnly, 20f, 1f, false, false, nowMs)
        assertEquals(1, f3.step)
        assertTrue(f3.shouldConsume)

        // Simulate 900ms of continuous macOS trackpad kinetic inertia every 16ms:
        // must absorb 100% of coasting tail without double-switching!
        val inertiaDeltas = listOf(
            38f, 34f, 29f, 25f, 21f, 18f, 15f, 12f, 10f, 8f, 7f, 6f,
            5f, 4f, 4f, 3f, 3f, 2f, 2f, 2f, 1f, 1f, 1f, 1f,
            1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f,
            1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f,
        )
        inertiaDeltas.forEach { d ->
            nowMs += 16L
            val tail = engine.onWheel(TabScrollMode.HorizontalOnly, d, 0f, false, false, nowMs)
            assertEquals(0, tail.step, "Inertia tail frame ($d at $nowMs) must not double-trigger")
            assertTrue(tail.shouldConsume)
        }

        // After lifting fingers (>= 140ms pause), a fresh swipe triggers cleanly
        nowMs += 180L
        val fresh1 = engine.onWheel(TabScrollMode.HorizontalOnly, 25f, 0f, false, false, nowMs)
        assertEquals(0, fresh1.step)
        nowMs += 16L
        val fresh2 = engine.onWheel(TabScrollMode.HorizontalOnly, 25f, 0f, false, false, nowMs)
        assertEquals(1, fresh2.step)
    }

    @Test
    fun gestureEngineAllowsQuickDirectionReversalAndShiftWheelParity() {
        val engine = TabScrollGestureEngine()
        var nowMs = 5_000L

        // Windows/Linux Shift + vertical mouse wheel down (dy = 100, dx = 0)
        val winNext = engine.onWheel(
            mode = TabScrollMode.HorizontalOnly,
            dx = 0f,
            dy = 100f,
            isShiftPressed = true,
            hasBlockingModifier = false,
            nowMs = nowMs,
        )
        assertEquals(1, winNext.step)
        assertTrue(winNext.shouldConsume)

        // Quick direction reversal after 180ms via macOS Shift + wheel (dx = -100, dy = 0)
        nowMs += 180L
        val macPrev = engine.onWheel(
            mode = TabScrollMode.HorizontalOnly,
            dx = -100f,
            dy = 0f,
            isShiftPressed = true,
            hasBlockingModifier = false,
            nowMs = nowMs,
        )
        assertEquals(-1, macPrev.step)
        assertTrue(macPrev.shouldConsume)
    }

    @Test
    fun gestureEngineIgnoresVerticalScrollingDiagonalDriftAndPinchZoom() {
        val engine = TabScrollGestureEngine()
        var nowMs = 2_000L

        // Pinch-to-zoom (ctrlKey = true) must never trigger or consume
        val zoom = engine.onWheel(
            mode = TabScrollMode.HorizontalOnly,
            dx = 120f,
            dy = 0f,
            isShiftPressed = false,
            hasBlockingModifier = true,
            nowMs = nowMs,
        )
        assertEquals(0, zoom.step)
        assertFalse(zoom.shouldConsume)

        // Vertical scroll with slight horizontal hand drift never accumulates to a switch
        repeat(10) {
            nowMs += 16L
            val vertical = engine.onWheel(
                mode = TabScrollMode.HorizontalOnly,
                dx = 14f,
                dy = 30f,
                isShiftPressed = false,
                hasBlockingModifier = false,
                nowMs = nowMs,
            )
            assertEquals(0, vertical.step)
            assertFalse(vertical.shouldConsume)
        }

        // Partial horizontal start followed by vertical scroll resets horizontal accumulation
        nowMs += 200L
        val partialH = engine.onWheel(TabScrollMode.HorizontalOnly, 30f, 0f, false, false, nowMs)
        assertEquals(0, partialH.step)
        nowMs += 16L
        val vertReset = engine.onWheel(TabScrollMode.HorizontalOnly, 2f, 40f, false, false, nowMs)
        assertFalse(vertReset.shouldConsume)
        nowMs += 16L
        // 25px alone is below 45px threshold because the earlier 30px was cleared
        val afterReset = engine.onWheel(TabScrollMode.HorizontalOnly, 25f, 0f, false, false, nowMs)
        assertEquals(0, afterReset.step)
    }

    @Test
    fun gestureEngineBlocksOverflowTailAfterChildHorizontalScrollConsumed() {
        val engine = TabScrollGestureEngine()
        var nowMs = 3_000L

        // Child horizontal code block consumes scroll frames until hitting its right edge
        engine.onChildConsumed(nowMs)
        nowMs += 16L
        engine.onChildConsumed(nowMs)

        // Remaining unconsumed inertia frames right after hitting child edge must be blocked
        repeat(8) {
            nowMs += 16L
            val spilled = engine.onWheel(TabScrollMode.HorizontalOnly, 40f, 0f, false, false, nowMs)
            assertEquals(0, spilled.step)
            assertTrue(spilled.shouldConsume)
        }

        // After pausing >= 160ms, a fresh intentional swipe switches tabs
        nowMs += 200L
        val fresh = engine.onWheel(TabScrollMode.HorizontalOnly, 60f, 0f, false, false, nowMs)
        assertEquals(1, fresh.step)
    }

    @Test
    fun navBarAnyAxisModeSupportsConsecutiveVerticalMouseWheelNotches() {
        val engine = TabScrollGestureEngine()
        var nowMs = 4_000L

        val notch1 = engine.onWheel(TabScrollMode.AnyAxis, 0f, 100f, false, false, nowMs)
        assertEquals(1, notch1.step)
        assertTrue(notch1.shouldConsume)

        // Rapid second notch after 240ms advances again
        nowMs += 240L
        val notch2 = engine.onWheel(TabScrollMode.AnyAxis, 0f, 100f, false, false, nowMs)
        assertEquals(1, notch2.step)

        // Scroll wheel up goes back
        nowMs += 180L
        val notchUp = engine.onWheel(TabScrollMode.AnyAxis, 0f, -100f, false, false, nowMs)
        assertEquals(-1, notchUp.step)
    }

    @Test
    fun uiHorizontalScrollSwitchesTabsClampsAndRespectsModalOverlay() = runComposeUiTest {
        val tabs = listOf(Route.Home, Route.About, Route.Members)
        var currentRoute by mutableStateOf<Route>(Route.Home)
        var showModal by mutableStateOf(false)
        var fakeClockMs = 10_000L

        setContent {
            val blocker = remember { TabScrollBlocker() }
            CompositionLocalProvider(LocalTabScrollBlocker provides blocker) {
                WdwTheme(isDark = true) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("tab_scroll_host")
                            .wdwTabScrollNavigation(
                                enabled = true,
                                mode = TabScrollMode.HorizontalOnly,
                                onStep = { step ->
                                    val next = resolveAdjacentTab(currentRoute, tabs, step)
                                    if (next != null) {
                                        currentRoute = next
                                    }
                                },
                                blocker = blocker,
                                clockMs = { fakeClockMs },
                            )
                    ) {
                        Text("Active: $currentRoute")
                        if (showModal) {
                            WdwModalOverlay(onDismissRequest = { showModal = false }) {
                                Box(modifier = Modifier.width(300.dp).height(200.dp)) {
                                    Text("Modal Detail")
                                }
                            }
                        }
                    }
                }
            }
        }

        waitForIdle()
        // At first tab (Home): scrolling left clamps at Home
        onNodeWithTag("tab_scroll_host").performMouseInput {
            enter(center)
            scroll(delta = -100f, scrollWheel = ScrollWheel.Horizontal)
        }
        waitForIdle()
        assertEquals(Route.Home, currentRoute)

        // Vertical scroll does not switch tabs in HorizontalOnly mode
        fakeClockMs += 400L
        onNodeWithTag("tab_scroll_host").performMouseInput {
            scroll(delta = 120f, scrollWheel = ScrollWheel.Vertical)
        }
        waitForIdle()
        assertEquals(Route.Home, currentRoute)

        // Horizontal scroll right moves Home -> About
        fakeClockMs += 400L
        onNodeWithTag("tab_scroll_host").performMouseInput {
            scroll(delta = 100f, scrollWheel = ScrollWheel.Horizontal)
        }
        waitForIdle()
        assertEquals(Route.About, currentRoute)

        // Opening WdwModalOverlay blocks background horizontal tab switching
        showModal = true
        waitForIdle()
        fakeClockMs += 400L
        onNodeWithTag("tab_scroll_host").performMouseInput {
            scroll(delta = 100f, scrollWheel = ScrollWheel.Horizontal)
        }
        waitForIdle()
        assertEquals(Route.About, currentRoute)

        // Dismissing modal restores horizontal tab switching: About -> Members
        showModal = false
        waitForIdle()
        fakeClockMs += 400L
        onNodeWithTag("tab_scroll_host").performMouseInput {
            scroll(delta = 100f, scrollWheel = ScrollWheel.Horizontal)
        }
        waitForIdle()
        assertEquals(Route.Members, currentRoute)
    }

    @Test
    fun uiShiftWheelAndDomHorizontalWheelWorkOverScrollableLazyColumnWithoutVerticalJitter() =
        runComposeUiTest {
            val tabs = listOf(Route.Home, Route.About, Route.Members)
            var currentRoute by mutableStateOf<Route>(Route.Home)
            var fakeClockMs = 30_000L
            lateinit var lazyState: androidx.compose.foundation.lazy.LazyListState

            setContent {
                val blocker = remember { TabScrollBlocker() }
                lazyState = rememberLazyListState()
                CompositionLocalProvider(LocalTabScrollBlocker provides blocker) {
                    WdwTheme(isDark = true) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("lazy_tab_host")
                                .wdwTabScrollNavigation(
                                    enabled = true,
                                    mode = TabScrollMode.HorizontalOnly,
                                    onStep = { step ->
                                        val next = resolveAdjacentTab(currentRoute, tabs, step)
                                        if (next != null) {
                                            currentRoute = next
                                        }
                                    },
                                    blocker = blocker,
                                    clockMs = { fakeClockMs },
                                )
                        ) {
                            LazyColumn(
                                state = lazyState,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(60) { idx ->
                                    Box(modifier = Modifier.fillMaxWidth().height(60.dp)) {
                                        Text("Row $idx")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            waitForIdle()
            // Shift + vertical wheel over a vertically scrollable LazyColumn
            // must switch Home -> About AND keep LazyColumn at scroll offset 0.
            onNodeWithTag("lazy_tab_host").performKeyInput { keyDown(Key.ShiftLeft) }
            onNodeWithTag("lazy_tab_host").performMouseInput {
                enter(center)
                scroll(delta = 120f, scrollWheel = ScrollWheel.Vertical)
            }
            onNodeWithTag("lazy_tab_host").performKeyInput { keyUp(Key.ShiftLeft) }
            waitForIdle()
            assertEquals(Route.About, currentRoute)
            assertEquals(0, lazyState.firstVisibleItemIndex)
            assertEquals(0, lazyState.firstVisibleItemScrollOffset)

            // Multi-frame gentle horizontal swipe (18px × 3 = 54px) over a
            // vertically scrollable LazyColumn switches About -> Members cleanly.
            fakeClockMs += 400L
            repeat(3) {
                fakeClockMs += 16L
                onNodeWithTag("lazy_tab_host").performMouseInput {
                    scroll(delta = 18f, scrollWheel = ScrollWheel.Horizontal)
                }
            }
            waitForIdle()
            assertEquals(Route.Members, currentRoute)
            assertEquals(0, lazyState.firstVisibleItemIndex)
            assertEquals(0, lazyState.firstVisibleItemScrollOffset)

            // Shift + vertical mouse wheel up reverses Members -> About
            fakeClockMs += 400L
            onNodeWithTag("lazy_tab_host").performKeyInput { keyDown(Key.ShiftLeft) }
            onNodeWithTag("lazy_tab_host").performMouseInput {
                scroll(delta = -100f, scrollWheel = ScrollWheel.Vertical)
            }
            onNodeWithTag("lazy_tab_host").performKeyInput { keyUp(Key.ShiftLeft) }
            waitForIdle()
            assertEquals(Route.About, currentRoute)
            assertEquals(0, lazyState.firstVisibleItemIndex)
            assertEquals(0, lazyState.firstVisibleItemScrollOffset)
        }

    @Test
    fun uiVerticalWheelOverTopNavBarSwitchesTabs() = runComposeUiTest {
        val tabs = listOf(Route.Home, Route.About, Route.Members)
        var currentRoute by mutableStateOf<Route>(Route.Home)
        val steps = mutableListOf<Int>()

        setContent {
            WdwTheme(isDark = true) {
                Box(modifier = Modifier.fillMaxWidth().testTag("top_nav_host")) {
                    TopNavBar(
                        currentRoute = currentRoute,
                        uiState = LoginUIState.Idle,
                        onNavigate = { currentRoute = it },
                        onLogout = {},
                        isCompactScreen = false,
                        showBlogNav = false,
                        onTabScrollStep = { step ->
                            steps.add(step)
                            val next = resolveAdjacentTab(currentRoute, tabs, step)
                            if (next != null) {
                                currentRoute = next
                            }
                        },
                        tabScrollEnabled = true,
                    )
                }
            }
        }

        waitForIdle()
        onNodeWithTag("top_nav_host").performMouseInput {
            enter(center)
            scroll(delta = 100f, scrollWheel = ScrollWheel.Vertical)
        }
        waitForIdle()
        assertEquals(listOf(1), steps)
        assertEquals(Route.About, currentRoute)
    }

    @Test
    fun uiChildHorizontalScrollConsumesWheelWithoutSwitchingTabs() = runComposeUiTest {
        var stepCount = 0
        var fakeClockMs = 20_000L

        setContent {
            val blocker = remember { TabScrollBlocker() }
            CompositionLocalProvider(LocalTabScrollBlocker provides blocker) {
                WdwTheme(isDark = true) {
                    Box(
                        modifier = Modifier
                            .width(300.dp)
                            .height(120.dp)
                            .wdwTabScrollNavigation(
                                enabled = true,
                                mode = TabScrollMode.HorizontalOnly,
                                onStep = { stepCount++ },
                                blocker = blocker,
                                clockMs = { fakeClockMs },
                            )
                    ) {
                        val childScroll = rememberScrollState()
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("child_h_scroller")
                                .wdwHorizontalScrollRegion()
                                .horizontalScroll(childScroll)
                        ) {
                            Box(modifier = Modifier.width(1200.dp).height(100.dp)) {
                                Text("Wide horizontally scrollable code block")
                            }
                        }
                    }
                }
            }
        }

        waitForIdle()
        onNodeWithTag("child_h_scroller").performMouseInput {
            enter(center)
            scroll(delta = 100f, scrollWheel = ScrollWheel.Horizontal)
        }
        waitForIdle()
        assertEquals(0, stepCount)
    }

    @Test
    fun gestureEngineEmitsNormalizedPeekProgressAndClearsOnTriggerOrVerticalReset() {
        val engine = TabScrollGestureEngine()
        var nowMs = 8_000L

        // Sub-peek jitter (< 4px) keeps peekDirection at 0
        val jitter = engine.onWheel(TabScrollMode.HorizontalOnly, 2f, 0f, false, false, nowMs)
        assertEquals(0, jitter.peekDirection)
        assertEquals(0f, jitter.peekProgress)

        // Deliberate partial swipe right ramps progress toward 1f
        nowMs += 16L
        val mid1 = engine.onWheel(TabScrollMode.HorizontalOnly, 13f, 1f, false, false, nowMs)
        assertEquals(0, mid1.step)
        assertEquals(1, mid1.peekDirection)
        assertTrue(mid1.peekProgress in 0.30f..0.38f)

        nowMs += 16L
        val mid2 = engine.onWheel(TabScrollMode.HorizontalOnly, 15f, 1f, false, false, nowMs)
        assertEquals(0, mid2.step)
        assertEquals(1, mid2.peekDirection)
        assertTrue(mid2.peekProgress in 0.62f..0.72f)

        // Vertical scroll cancels peek cleanly
        nowMs += 16L
        val vert = engine.onWheel(TabScrollMode.HorizontalOnly, 1f, 30f, false, false, nowMs)
        assertEquals(0, vert.peekDirection)
        assertEquals(0f, vert.peekProgress)

        // Partial swipe left emits negative direction, then crossing threshold clears peek
        nowMs += 200L
        val leftPartial = engine.onWheel(TabScrollMode.HorizontalOnly, -20f, 0f, false, false, nowMs)
        assertEquals(-1, leftPartial.peekDirection)
        assertTrue(leftPartial.peekProgress > 0.4f)

        nowMs += 16L
        val leftTrigger = engine.onWheel(TabScrollMode.HorizontalOnly, -30f, 0f, false, false, nowMs)
        assertEquals(-1, leftTrigger.step)
        assertEquals(0, leftTrigger.peekDirection)
        assertEquals(0f, leftTrigger.peekProgress)

        // Inertia tail never emits a false peek
        nowMs += 16L
        val inertia = engine.onWheel(TabScrollMode.HorizontalOnly, -18f, 0f, false, false, nowMs)
        assertEquals(0, inertia.step)
        assertEquals(0, inertia.peekDirection)
        assertEquals(0f, inertia.peekProgress)
    }

    @Test
    fun routeToTabLabelAndLocalStorageTipPersistenceWorkCleanly() {
        assertEquals("Home", Route.Home.toTabLabel(compact = false))
        assertEquals("Our Story", Route.About.toTabLabel(compact = false))
        assertEquals("Uncorked Conversations", Route.Podcasts.toTabLabel(compact = false))
        assertEquals("Podcasts", Route.Podcasts.toTabLabel(compact = true))
        assertEquals("The Cellar", Route.Wines.toTabLabel(compact = false))
        assertEquals("Bubbly Chat", Route.Messaging.toTabLabel(compact = false))

        clearTabScrollTipSeenForTest()
        assertFalse(hasSeenTabScrollTip())
        markTabScrollTipSeen()
        assertTrue(hasSeenTabScrollTip())
        clearTabScrollTipSeenForTest()
        assertFalse(hasSeenTabScrollTip())
    }

    @Test
    fun uiEdgePeekIndicatorShowsDestinationTabOnPartialSwipeAndHidesAtBoundary() = runComposeUiTest {
        val tabs = listOf(Route.Home, Route.About, Route.Members)
        var currentRoute by mutableStateOf<Route>(Route.Home)
        var peekDir by mutableIntStateOf(0)
        var peekProgress by mutableFloatStateOf(0f)
        var fakeClockMs = 40_000L

        setContent {
            val blocker = remember { TabScrollBlocker() }
            CompositionLocalProvider(LocalTabScrollBlocker provides blocker) {
                WdwTheme(isDark = true) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("peek_host")
                            .wdwTabScrollNavigation(
                                enabled = true,
                                mode = TabScrollMode.HorizontalOnly,
                                onStep = { step ->
                                    val next = resolveAdjacentTab(currentRoute, tabs, step)
                                    if (next != null) {
                                        currentRoute = next
                                    }
                                    peekDir = 0
                                    peekProgress = 0f
                                },
                                blocker = blocker,
                                onPeekChange = { dir, progress ->
                                    peekDir = dir
                                    peekProgress = progress
                                },
                                clockMs = { fakeClockMs },
                            )
                    ) {
                        val targetLabel = if (peekDir != 0) {
                            resolveAdjacentTab(currentRoute, tabs, peekDir)?.toTabLabel()
                        } else {
                            null
                        }
                        TabScrollEdgePeekIndicator(
                            direction = if (targetLabel != null) peekDir else 0,
                            progress = peekProgress,
                            targetLabel = targetLabel,
                        )
                    }
                }
            }
        }

        waitForIdle()
        // Clamped left boundary on Home: partial swipe left shows no peek label
        onNodeWithTag("peek_host").performMouseInput {
            enter(center)
            scroll(delta = -20f, scrollWheel = ScrollWheel.Horizontal)
        }
        waitForIdle()
        assertEquals(0, onAllNodesWithText("Home").fetchSemanticsNodes().size)

        // Partial swipe right on Home peeks "Our Story" before switching
        fakeClockMs += 300L
        onNodeWithTag("peek_host").performMouseInput {
            scroll(delta = 20f, scrollWheel = ScrollWheel.Horizontal)
        }
        waitForIdle()
        assertEquals(Route.Home, currentRoute)
        onNodeWithText("Our Story").assertIsDisplayed()

        // Continuing swipe past threshold switches to About and clears peek
        fakeClockMs += 16L
        onNodeWithTag("peek_host").performMouseInput {
            scroll(delta = 30f, scrollWheel = ScrollWheel.Horizontal)
        }
        waitForIdle()
        assertEquals(Route.About, currentRoute)
        assertEquals(0, peekDir)
    }

    @Test
    fun uiDiscoveryPillRendersAndDismissesOnClick() = runComposeUiTest {
        var visible by mutableStateOf(true)
        var dismissedCount = 0

        setContent {
            WdwTheme(isDark = true) {
                Box(modifier = Modifier.fillMaxSize()) {
                    TabScrollDiscoveryPill(
                        visible = visible,
                        onDismiss = {
                            dismissedCount++
                            visible = false
                        },
                    )
                }
            }
        }

        waitForIdle()
        onNodeWithText(
            "Tip: Swipe sideways, Shift + scroll, or scroll the top bar to switch tabs"
        ).assertIsDisplayed()

        onNodeWithContentDescription("Dismiss tab scroll tip").performClick()
        waitForIdle()
        assertEquals(1, dismissedCount)
        assertFalse(visible)
    }
}
