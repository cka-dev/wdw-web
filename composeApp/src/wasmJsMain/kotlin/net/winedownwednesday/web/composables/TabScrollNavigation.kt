package net.winedownwednesday.web.composables

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.dom.domEventOrNull
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.browser.localStorage
import net.winedownwednesday.web.ui.icons.WdwIcons
import kotlin.math.abs

// ---------------------------------------------------------------------------
// DOM WheelEvent interop (WasmJs-safe via @JsFun, zero unsafe casts)
// ---------------------------------------------------------------------------

@JsFun(
    """() => {
    try {
        return (typeof performance !== 'undefined' && typeof performance.now === 'function')
            ? performance.now()
            : Date.now();
    } catch (_) {
        return Date.now();
    }
}"""
)
internal external fun jsPerformanceNowMs(): Double

@JsFun(
    """(ev) => Boolean(ev && typeof ev.deltaX === 'number' && typeof ev.deltaY === 'number')"""
)
private external fun jsIsWheelEvent(ev: JsAny): Boolean

@JsFun(
    """(ev) => {
    try {
        const mode = ev.deltaMode || 0;
        const scale = mode === 1 ? 40.0 : (mode === 2 ? 400.0 : 1.0);
        const v = (ev.deltaX || 0) * scale;
        return Number.isFinite(v) ? v : 0.0;
    } catch (_) {
        return 0.0;
    }
}"""
)
private external fun jsWheelNormalizedDeltaX(ev: JsAny): Double

@JsFun(
    """(ev) => {
    try {
        const mode = ev.deltaMode || 0;
        const scale = mode === 1 ? 40.0 : (mode === 2 ? 400.0 : 1.0);
        const v = (ev.deltaY || 0) * scale;
        return Number.isFinite(v) ? v : 0.0;
    } catch (_) {
        return 0.0;
    }
}"""
)
private external fun jsWheelNormalizedDeltaY(ev: JsAny): Double

@JsFun("(ev) => Boolean(ev && ev.shiftKey)")
private external fun jsWheelShiftKey(ev: JsAny): Boolean

@JsFun(
    """() => {
    try {
        if (window.__wdwShiftTrackerInstalled) return;
        window.__wdwShiftTrackerInstalled = true;
        window.__wdwShiftKeyDown = false;
        window.addEventListener('keydown', (e) => {
            if (e && (e.key === 'Shift' || e.shiftKey)) {
                window.__wdwShiftKeyDown = true;
            }
        }, true);
        window.addEventListener('keyup', (e) => {
            if (e && (e.key === 'Shift' || !e.shiftKey)) {
                window.__wdwShiftKeyDown = false;
            }
        }, true);
        window.addEventListener('blur', () => {
            window.__wdwShiftKeyDown = false;
        });
        document.addEventListener('visibilitychange', () => {
            if (document.hidden) window.__wdwShiftKeyDown = false;
        });
    } catch (_) {}
}"""
)
private external fun jsInstallShiftKeyTracker()

@JsFun("() => Boolean(typeof window !== 'undefined' && window.__wdwShiftKeyDown)")
private external fun jsIsShiftKeyDown(): Boolean

@JsFun("(ev) => Boolean(ev && (ev.ctrlKey || ev.metaKey || ev.altKey))")
private external fun jsWheelHasBlockingModifier(ev: JsAny): Boolean

@JsFun(
    """(ev) => {
    try {
        if (ev && ev.cancelable && typeof ev.preventDefault === 'function') {
            ev.preventDefault();
        }
    } catch (_) {}
}"""
)
private external fun jsPreventDefaultSafe(ev: JsAny)

// ---------------------------------------------------------------------------
// Non-recomposing coordination registry for modals & horizontal child scrollers
// ---------------------------------------------------------------------------

/**
 * Lightweight, non-recomposing coordinator allowing [TabScrollNavigationNode]
 * to safely intercept `Shift + wheel` and horizontal trackpad swipes in
 * [PointerEventPass.Initial] (preventing vertical `LazyColumn` jitter and
 * `Shift + wheel` hijacking) while automatically yielding to open inline
 * modals ([WdwModalOverlay]) and hovered horizontal child scrollers (code
 * blocks, chat card carousels, smart-reply strips).
 */
class TabScrollBlocker {
    private var modalBlockCount: Int = 0
    private var hoveredHorizontalChildCount: Int = 0

    val isModalBlocked: Boolean
        get() = modalBlockCount > 0

    val isPointerInHorizontalChild: Boolean
        get() = hoveredHorizontalChildCount > 0

    fun acquireModalBlock(): () -> Unit {
        modalBlockCount++
        var released = false
        return {
            if (!released) {
                released = true
                modalBlockCount = (modalBlockCount - 1).coerceAtLeast(0)
            }
        }
    }

    internal fun onHorizontalChildEnter() {
        hoveredHorizontalChildCount++
    }

    internal fun onHorizontalChildExit() {
        hoveredHorizontalChildCount = (hoveredHorizontalChildCount - 1).coerceAtLeast(0)
    }
}

val LocalTabScrollBlocker = staticCompositionLocalOf<TabScrollBlocker?> { null }

/**
 * Acquires a modal tab-scroll lock for the lifetime of this composable so
 * inline overlays ([WdwModalOverlay]) block both `Shift + wheel` and
 * horizontal swipes on the background page.
 */
@Composable
internal fun RegisterTabScrollModalBlock(enabled: Boolean = true) {
    val blocker = LocalTabScrollBlocker.current
    DisposableEffect(blocker, enabled) {
        if (!enabled || blocker == null) {
            onDispose {}
        } else {
            val release = blocker.acquireModalBlock()
            onDispose { release() }
        }
    }
}

/**
 * Marks a horizontally scrollable child region (e.g., blog code block, chat
 * horizontal card row, smart-replies strip) so [TabScrollNavigationNode]
 * yields to the child during [PointerEventPass.Main] while the pointer is
 * inside it.
 */
@Composable
internal fun Modifier.wdwHorizontalScrollRegion(): Modifier {
    val blocker = LocalTabScrollBlocker.current ?: return this
    return this.then(HorizontalScrollRegionElement(blocker))
}

private data class HorizontalScrollRegionElement(
    val blocker: TabScrollBlocker,
) : ModifierNodeElement<HorizontalScrollRegionNode>() {
    override fun create(): HorizontalScrollRegionNode = HorizontalScrollRegionNode(blocker)
    override fun update(node: HorizontalScrollRegionNode) {
        if (node.blocker !== blocker) {
            node.releaseHoverIfNeeded()
            node.blocker = blocker
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "wdwHorizontalScrollRegion"
    }
}

private class HorizontalScrollRegionNode(
    var blocker: TabScrollBlocker,
) : Modifier.Node(), PointerInputModifierNode {
    private var isHovered = false

    fun releaseHoverIfNeeded() {
        if (isHovered) {
            isHovered = false
            blocker.onHorizontalChildExit()
        }
    }

    override fun onPointerEvent(
        pointerEvent: PointerEvent,
        pass: PointerEventPass,
        bounds: IntSize,
    ) {
        if (pass != PointerEventPass.Main) return
        when (pointerEvent.type) {
            PointerEventType.Enter -> {
                if (!isHovered) {
                    isHovered = true
                    blocker.onHorizontalChildEnter()
                }
            }
            PointerEventType.Exit -> releaseHoverIfNeeded()
            else -> Unit
        }
    }

    override fun onCancelPointerInput() {
        releaseHoverIfNeeded()
    }

    override fun onDetach() {
        releaseHoverIfNeeded()
    }
}

// ---------------------------------------------------------------------------
// Single source of truth for ordered top-level navigation tabs
// ---------------------------------------------------------------------------

/**
 * Returns the ordered top-level navigation tabs visible for the current
 * [WindowSizeInfo] layout, authentication state, and blog availability.
 *
 * Matches the visual order rendered in:
 * - Desktop [TopNavBar] (`useWideNav`)
 * - Tablet [WdwTabletNavigationRail] (`useTabletRail`)
 * - Phone [MobileBottomNavBar] (`usePhoneBottomNav`)
 */
internal fun orderedTopLevelTabs(
    sizeInfo: WindowSizeInfo,
    isLoggedIn: Boolean,
    showBlogNav: Boolean,
): List<Route> = when {
    sizeInfo.useWideNav -> buildList {
        add(Route.Home)
        add(Route.About)
        if (showBlogNav) add(Route.Blog)
        add(Route.Members)
        add(Route.Podcasts)
        add(Route.Events)
        add(Route.Wines)
        if (isLoggedIn) add(Route.Messaging)
    }
    sizeInfo.useTabletRail -> buildList {
        add(Route.Home)
        add(Route.Events)
        add(Route.Wines)
        add(Route.Podcasts)
        if (showBlogNav) add(Route.Blog)
        add(Route.Members)
        add(Route.About)
        if (isLoggedIn) add(Route.Messaging)
    }
    else -> buildList {
        add(Route.Home)
        add(Route.Podcasts)
        add(Route.Events)
        add(Route.Wines)
        if (isLoggedIn) add(Route.Messaging)
    }
}

/**
 * Resolves the next (`step > 0`) or previous (`step < 0`) primary tab relative
 * to [currentRoute]. Clamps at the first and last tab (no wrap-around) and
 * returns `null` when [currentRoute] is a non-tab route (`Login`, `Profile`,
 * `Settings`).
 */
internal fun resolveAdjacentTab(
    currentRoute: Route,
    orderedTabs: List<Route>,
    step: Int,
): Route? {
    if (step == 0 || orderedTabs.isEmpty()) return null
    val currentIndex = orderedTabs.indexOf(currentRoute)
    if (currentIndex < 0) return null
    val normalizedStep = if (step > 0) 1 else -1
    return orderedTabs.getOrNull(currentIndex + normalizedStep)
}

/**
 * Returns the user-facing navigation label for [this] route, matching
 * `TopNavBar` on wide screens and concise labels on compact/tablet layouts.
 */
internal fun Route.toTabLabel(compact: Boolean = false): String = when (this) {
    Route.Home -> "Home"
    Route.About -> "Our Story"
    Route.Blog -> "Tasting Notes"
    Route.Members -> "Members"
    Route.Podcasts -> if (compact) "Podcasts" else "Uncorked Conversations"
    Route.Events -> "Gatherings"
    Route.Wines -> "The Cellar"
    Route.Messaging -> "Bubbly Chat"
    Route.Login -> "Member Login"
    Route.Onboarding -> "Profile Setup"
    Route.Profile -> "Profile"
    Route.Settings -> "Settings"
}

// ---------------------------------------------------------------------------
// One-time desktop discovery pill persistence (localStorage)
// ---------------------------------------------------------------------------

private const val TAB_SCROLL_TIP_SEEN_KEY = "wdw_tab_scroll_tip_seen_v1"

internal fun hasSeenTabScrollTip(): Boolean =
    runCatching { localStorage.getItem(TAB_SCROLL_TIP_SEEN_KEY) == "1" }.getOrDefault(false)

internal fun markTabScrollTipSeen() {
    try {
        localStorage.setItem(TAB_SCROLL_TIP_SEEN_KEY, "1")
    } catch (_: Throwable) {
    }
}

internal fun clearTabScrollTipSeenForTest() {
    try {
        localStorage.removeItem(TAB_SCROLL_TIP_SEEN_KEY)
    } catch (_: Throwable) {
    }
}

// ---------------------------------------------------------------------------
// Pure, deterministic trackpad & mouse-wheel gesture state machine
// ---------------------------------------------------------------------------

enum class TabScrollMode {
    /**
     * Page content area: horizontal trackpad swipe, horizontal mouse tilt-wheel,
     * or `Shift + wheel` (handles both macOS `deltaX` and Windows/Linux `deltaY`).
     */
    HorizontalOnly,

    /**
     * Navigation chrome (`TopNavBar`, `WdwTabletNavigationRail`,
     * `MobileBottomNavBar`): normal vertical mouse wheel or horizontal swipe.
     */
    AnyAxis,
}

internal data class TabScrollEvaluation(
    /** `-1` for previous tab, `+1` for next tab, `0` for no navigation. */
    val step: Int,
    /**
     * `true` when this wheel event belongs to a tab-scroll gesture (active
     * accumulation, trigger, boundary clamp, or inertia tail) and should be
     * consumed + `preventDefault()`ed to block browser swipe-back/rubber-band.
     */
    val shouldConsume: Boolean,
    /** `-1` left/previous peek, `+1` right/next peek, `0` no active peek. */
    val peekDirection: Int = 0,
    /** Normalized swipe progress in `0f..1f` toward triggering a tab switch. */
    val peekProgress: Float = 0f,
)

/**
 * Stateful wheel/trackpad gesture engine that distinguishes intentional tab
 * switches from vertical scrolling, diagonal drift, pinch-to-zoom, child
 * horizontal scrollables, and macOS/precision-touchpad kinetic inertia tails.
 */
internal class TabScrollGestureEngine {
    companion object {
        // Calibrated for both Chrome and macOS Safari (where trackpad deltaX
        // values are ~40-60% smaller than Chrome's).
        internal const val PAGE_TRIGGER_THRESHOLD_PX = 45f
        internal const val NAV_BAR_TRIGGER_THRESHOLD_PX = 30f
        internal const val PEEK_MIN_DELTA_PX = 4f
        internal const val AXIS_DOMINANCE_RATIO = 1.35f
        internal const val MIN_EVENT_DELTA_PX = 0.5f
        internal const val IDLE_RESET_MS = 160L
        internal const val INERTIA_GAP_MS = 140L
        internal const val PAGE_MIN_COOLDOWN_MS = 280L
        internal const val NAV_BAR_MIN_COOLDOWN_MS = 200L
        internal const val REVERSE_COOLDOWN_MS = 150L
        internal const val DISCRETE_NOTCH_MIN_PX = 45f
        internal const val DISCRETE_NOTCH_MIN_GAP_MS = 40L
        internal const val RETRIGGER_SPIKE_RATIO = 2.2f
        internal const val RETRIGGER_SPIKE_MIN_PX = 24f
    }

    private var accumulatedDelta: Float = 0f
    private var lastEventTimeMs: Long = Long.MIN_VALUE
    private var lastTriggerTimeMs: Long = Long.MIN_VALUE
    private var lastTriggerDirection: Int = 0
    private var inInertiaLock: Boolean = false
    private var trailingMinAbsDelta: Float = Float.MAX_VALUE
    private var blockedByChildGesture: Boolean = false
    private var lastChildConsumedTimeMs: Long = Long.MIN_VALUE

    /**
     * Evaluates a normalized CSS-pixel wheel event.
     *
     * Sign convention (matches browser `WheelEvent` & Compose Web `scrollDelta`):
     * - `dx > 0` / `dy > 0` → next tab (`+1`)
     * - `dx < 0` / `dy < 0` → previous tab (`-1`)
     */
    fun onWheel(
        mode: TabScrollMode,
        dx: Float,
        dy: Float,
        isShiftPressed: Boolean,
        hasBlockingModifier: Boolean,
        nowMs: Long,
    ): TabScrollEvaluation {
        if (hasBlockingModifier) {
            return TabScrollEvaluation(step = 0, shouldConsume = false)
        }

        val absDx = abs(dx)
        val absDy = abs(dy)
        val effectiveDelta = when (mode) {
            TabScrollMode.HorizontalOnly -> when {
                isShiftPressed -> if (absDx >= absDy) dx else dy
                absDx >= MIN_EVENT_DELTA_PX && absDx >= absDy * AXIS_DOMINANCE_RATIO -> dx
                else -> {
                    if (absDy >= MIN_EVENT_DELTA_PX && absDy >= absDx * AXIS_DOMINANCE_RATIO) {
                        accumulatedDelta = 0f
                    }
                    return TabScrollEvaluation(step = 0, shouldConsume = false)
                }
            }
            TabScrollMode.AnyAxis -> {
                if (absDx > absDy) dx else dy
            }
        }

        val absDelta = abs(effectiveDelta)
        if (absDelta < MIN_EVENT_DELTA_PX) {
            return TabScrollEvaluation(step = 0, shouldConsume = false)
        }

        // If a child horizontal scrollable (code block, carousel, emoji strip,
        // or WdwModalOverlay) consumed an earlier event in this same continuous
        // gesture, keep absorbing coasting tail frames until the gesture pauses.
        if (blockedByChildGesture) {
            val gapFromChild = if (lastChildConsumedTimeMs == Long.MIN_VALUE) {
                Long.MAX_VALUE
            } else {
                nowMs - lastChildConsumedTimeMs
            }
            val gapFromPrev = if (lastEventTimeMs == Long.MIN_VALUE) {
                Long.MAX_VALUE
            } else {
                nowMs - lastEventTimeMs
            }
            val effectiveGap = minOf(gapFromChild, gapFromPrev)
            if (effectiveGap in 0L until IDLE_RESET_MS) {
                lastEventTimeMs = nowMs
                accumulatedDelta = 0f
                return TabScrollEvaluation(step = 0, shouldConsume = true)
            }
            blockedByChildGesture = false
        }

        val gapMs = if (lastEventTimeMs == Long.MIN_VALUE) {
            Long.MAX_VALUE
        } else {
            nowMs - lastEventTimeMs
        }
        val elapsedSinceTriggerMs = if (lastTriggerTimeMs == Long.MIN_VALUE) {
            Long.MAX_VALUE
        } else {
            nowMs - lastTriggerTimeMs
        }
        lastEventTimeMs = nowMs

        val direction = if (effectiveDelta > 0f) 1 else -1
        val minCooldownMs = when (mode) {
            TabScrollMode.HorizontalOnly -> PAGE_MIN_COOLDOWN_MS
            TabScrollMode.AnyAxis -> NAV_BAR_MIN_COOLDOWN_MS
        }

        if (inInertiaLock) {
            val isPauseBreak = gapMs >= INERTIA_GAP_MS || gapMs < 0L
            val isReversal = direction != lastTriggerDirection &&
                elapsedSinceTriggerMs >= REVERSE_COOLDOWN_MS
            val isDiscreteNotch = elapsedSinceTriggerMs >= minCooldownMs &&
                gapMs >= DISCRETE_NOTCH_MIN_GAP_MS &&
                absDelta >= DISCRETE_NOTCH_MIN_PX
            val isFreshAcceleration = elapsedSinceTriggerMs >= minCooldownMs &&
                absDelta >= RETRIGGER_SPIKE_MIN_PX &&
                trailingMinAbsDelta < Float.MAX_VALUE &&
                absDelta >= trailingMinAbsDelta * RETRIGGER_SPIKE_RATIO

            if (isPauseBreak || isReversal || isDiscreteNotch || isFreshAcceleration) {
                inInertiaLock = false
                accumulatedDelta = 0f
                trailingMinAbsDelta = Float.MAX_VALUE
            } else {
                if (direction == lastTriggerDirection && absDelta < trailingMinAbsDelta) {
                    trailingMinAbsDelta = absDelta
                }
                return TabScrollEvaluation(step = 0, shouldConsume = true)
            }
        }

        if (gapMs >= IDLE_RESET_MS || gapMs < 0L) {
            accumulatedDelta = 0f
        }
        if (accumulatedDelta != 0f && (accumulatedDelta > 0f) != (effectiveDelta > 0f)) {
            accumulatedDelta = 0f
        }
        accumulatedDelta += effectiveDelta

        val threshold = when (mode) {
            TabScrollMode.HorizontalOnly -> PAGE_TRIGGER_THRESHOLD_PX
            TabScrollMode.AnyAxis -> NAV_BAR_TRIGGER_THRESHOLD_PX
        }
        val absAccumulated = abs(accumulatedDelta)
        if (absAccumulated >= threshold) {
            val step = if (accumulatedDelta > 0f) 1 else -1
            accumulatedDelta = 0f
            lastTriggerTimeMs = nowMs
            lastTriggerDirection = step
            inInertiaLock = true
            trailingMinAbsDelta = absDelta
            return TabScrollEvaluation(
                step = step,
                shouldConsume = true,
                peekDirection = 0,
                peekProgress = 0f,
            )
        }

        val peekDir = if (absAccumulated >= PEEK_MIN_DELTA_PX) {
            if (accumulatedDelta > 0f) 1 else -1
        } else {
            0
        }
        val peekProgress = if (peekDir != 0) {
            (absAccumulated / threshold).coerceIn(0f, 1f)
        } else {
            0f
        }
        return TabScrollEvaluation(
            step = 0,
            shouldConsume = true,
            peekDirection = peekDir,
            peekProgress = peekProgress,
        )
    }

    /**
     * Records that a child scrollable (e.g., code block, carousel, modal overlay)
     * already consumed a relevant scroll event so subsequent coasting frames
     * from that same gesture cannot spill over into a tab switch.
     */
    fun onChildConsumed(nowMs: Long) {
        accumulatedDelta = 0f
        blockedByChildGesture = true
        lastChildConsumedTimeMs = nowMs
        lastEventTimeMs = nowMs
    }

    /** Clears pending horizontal accumulation when vertical scrolling dominates. */
    fun clearHorizontalAccumulation() {
        accumulatedDelta = 0f
    }

    fun reset() {
        accumulatedDelta = 0f
        lastEventTimeMs = Long.MIN_VALUE
        lastTriggerTimeMs = Long.MIN_VALUE
        lastTriggerDirection = 0
        inInertiaLock = false
        trailingMinAbsDelta = Float.MAX_VALUE
        blockedByChildGesture = false
        lastChildConsumedTimeMs = Long.MIN_VALUE
    }
}

// ---------------------------------------------------------------------------
// Compose Modifier.Nodes (zero coroutine / pointerInput restart overhead)
// ---------------------------------------------------------------------------

/**
 * Enables trackpad and mouse-wheel navigation between top-level tabs.
 *
 * Uses a zero-coroutine [PointerInputModifierNode]:
 * - In [PointerEventPass.Initial]: intercepts `Shift + wheel`, vertical wheel
 *   over horizontal nav bars ([interceptVerticalInInitial]), and clear
 *   horizontal page swipes when [blocker] confirms no modal overlay is open and
 *   the pointer is not inside a horizontal child scroller — eliminating
 *   `LazyColumn` `Shift + wheel` hijacking and vertical scroll jitter.
 * - In [PointerEventPass.Final]: handles remaining unconsumed scroll events
 *   (e.g., non-overflowing horizontal child regions or when no [blocker] is
 *   installed) while recording child horizontal consumption to prevent
 *   coasting edge-overshoot.
 */
internal fun Modifier.wdwTabScrollNavigation(
    enabled: Boolean,
    mode: TabScrollMode,
    onStep: (Int) -> Unit,
    blocker: TabScrollBlocker? = null,
    interceptVerticalInInitial: Boolean = false,
    onPeekChange: ((direction: Int, progress: Float) -> Unit)? = null,
    clockMs: () -> Long = { jsPerformanceNowMs().toLong() },
): Modifier = this.then(
    TabScrollNavigationElement(
        enabled = enabled,
        mode = mode,
        onStep = onStep,
        blocker = blocker,
        interceptVerticalInInitial = interceptVerticalInInitial,
        onPeekChange = onPeekChange,
        clockMs = clockMs,
    )
)

private data class TabScrollNavigationElement(
    val enabled: Boolean,
    val mode: TabScrollMode,
    val onStep: (Int) -> Unit,
    val blocker: TabScrollBlocker?,
    val interceptVerticalInInitial: Boolean,
    val onPeekChange: ((direction: Int, progress: Float) -> Unit)?,
    val clockMs: () -> Long,
) : ModifierNodeElement<TabScrollNavigationNode>() {
    override fun create(): TabScrollNavigationNode = TabScrollNavigationNode(
        enabled = enabled,
        mode = mode,
        onStep = onStep,
        blocker = blocker,
        interceptVerticalInInitial = interceptVerticalInInitial,
        onPeekChange = onPeekChange,
        clockMs = clockMs,
    )

    override fun update(node: TabScrollNavigationNode) {
        val modeChanged = node.mode != mode
        val disabledNow = node.enabled && !enabled
        node.enabled = enabled
        node.mode = mode
        node.onStep = onStep
        node.blocker = blocker
        node.interceptVerticalInInitial = interceptVerticalInInitial
        node.onPeekChange = onPeekChange
        node.clockMs = clockMs
        if (modeChanged || disabledNow) {
            node.resetEngine()
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "wdwTabScrollNavigation"
        properties["enabled"] = enabled
        properties["mode"] = mode
    }
}

private data class ExtractedWheelInput(
    val dx: Float,
    val dy: Float,
    val isShift: Boolean,
    val hasBlockingModifier: Boolean,
    val wheelDomEvent: JsAny?,
)

private class TabScrollNavigationNode(
    var enabled: Boolean,
    var mode: TabScrollMode,
    var onStep: (Int) -> Unit,
    var blocker: TabScrollBlocker?,
    var interceptVerticalInInitial: Boolean,
    var onPeekChange: ((direction: Int, progress: Float) -> Unit)?,
    var clockMs: () -> Long,
) : Modifier.Node(), PointerInputModifierNode {

    private val engine = TabScrollGestureEngine()
    private var lastHandledInInitialEvent: PointerEvent? = null
    private var lastReportedPeekDir: Int = 0
    private var lastReportedPeekProgress: Float = 0f

    override fun onAttach() {
        jsInstallShiftKeyTracker()
    }

    private fun reportPeek(dir: Int, progress: Float) {
        if (dir == lastReportedPeekDir && abs(progress - lastReportedPeekProgress) < 0.005f) {
            return
        }
        lastReportedPeekDir = dir
        lastReportedPeekProgress = progress
        onPeekChange?.invoke(dir, progress)
    }

    fun resetEngine() {
        engine.reset()
        lastHandledInInitialEvent = null
        reportPeek(0, 0f)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun extractWheelInput(pointerEvent: PointerEvent): ExtractedWheelInput {
        val domEvent = pointerEvent.domEventOrNull
        val wheelDomEvent = domEvent?.takeIf { jsIsWheelEvent(it) }
        val mods = pointerEvent.keyboardModifiers

        return if (wheelDomEvent != null) {
            ExtractedWheelInput(
                dx = jsWheelNormalizedDeltaX(wheelDomEvent).toFloat(),
                dy = jsWheelNormalizedDeltaY(wheelDomEvent).toFloat(),
                isShift = jsWheelShiftKey(wheelDomEvent) ||
                    mods.isShiftPressed ||
                    jsIsShiftKeyDown(),
                hasBlockingModifier = jsWheelHasBlockingModifier(wheelDomEvent) ||
                    mods.isCtrlPressed || mods.isMetaPressed || mods.isAltPressed,
                wheelDomEvent = wheelDomEvent,
            )
        } else {
            val totalDelta = pointerEvent.changes.fold(Offset.Zero) { acc, change ->
                acc + change.scrollDelta
            }
            ExtractedWheelInput(
                dx = totalDelta.x,
                dy = totalDelta.y,
                isShift = mods.isShiftPressed || jsIsShiftKeyDown(),
                hasBlockingModifier = mods.isCtrlPressed || mods.isMetaPressed || mods.isAltPressed,
                wheelDomEvent = null,
            )
        }
    }

    private fun evaluateAndDispatch(
        pointerEvent: PointerEvent,
        input: ExtractedWheelInput,
        nowMs: Long,
    ) {
        val evaluation = engine.onWheel(
            mode = mode,
            dx = input.dx,
            dy = input.dy,
            isShiftPressed = input.isShift,
            hasBlockingModifier = input.hasBlockingModifier,
            nowMs = nowMs,
        )

        if (evaluation.shouldConsume) {
            pointerEvent.changes.forEach { it.consume() }
            if (input.wheelDomEvent != null) {
                jsPreventDefaultSafe(input.wheelDomEvent)
            }
        }
        reportPeek(evaluation.peekDirection, evaluation.peekProgress)
        if (evaluation.step != 0) {
            onStep(evaluation.step)
        }
    }

    override fun onPointerEvent(
        pointerEvent: PointerEvent,
        pass: PointerEventPass,
        bounds: IntSize,
    ) {
        if (pointerEvent.type != PointerEventType.Scroll) return

        if (pass == PointerEventPass.Initial) {
            lastHandledInInitialEvent = null
            if (!enabled || jsIsDocumentFullscreen()) return
            // For page-level HorizontalOnly mode, never intercept in Initial while
            // an inline modal overlay (WdwModalOverlay) is active above the page.
            if (mode == TabScrollMode.HorizontalOnly && blocker?.isModalBlocked == true) {
                return
            }

            val input = extractWheelInput(pointerEvent)
            if (input.hasBlockingModifier) return

            val absDx = abs(input.dx)
            val absDy = abs(input.dy)
            val isDominantHorizontal = absDx >= TabScrollGestureEngine.MIN_EVENT_DELTA_PX &&
                absDx >= absDy * TabScrollGestureEngine.AXIS_DOMINANCE_RATIO
            val isDominantVertical = absDy >= TabScrollGestureEngine.MIN_EVENT_DELTA_PX &&
                absDy >= absDx

            val shouldHandleInInitial = when (mode) {
                TabScrollMode.HorizontalOnly -> {
                    // Always claim Shift + wheel before vertical LazyColumn/verticalScroll
                    // steals deltaY in Main. Also claim clear horizontal trackpad swipes
                    // ahead of vertical scrollables when a TabScrollBlocker confirms the
                    // pointer is outside any horizontal child scroller.
                    val inHorizontalChild = blocker?.isPointerInHorizontalChild == true
                    (!inHorizontalChild && input.isShift) ||
                        (blocker != null && !inHorizontalChild && isDominantHorizontal)
                }
                TabScrollMode.AnyAxis -> {
                    input.isShift || (interceptVerticalInInitial && isDominantVertical)
                }
            }

            if (shouldHandleInInitial) {
                lastHandledInInitialEvent = pointerEvent
                evaluateAndDispatch(pointerEvent, input, clockMs())
            }
            return
        }

        if (pass != PointerEventPass.Final) return

        if (pointerEvent === lastHandledInInitialEvent) {
            lastHandledInInitialEvent = null
            return
        }
        if (!enabled || jsIsDocumentFullscreen()) return
        if (mode == TabScrollMode.HorizontalOnly && blocker?.isModalBlocked == true) return

        val input = extractWheelInput(pointerEvent)
        val nowMs = clockMs()
        val anyConsumed = pointerEvent.changes.any { it.isConsumed }
        if (anyConsumed) {
            val absDx = abs(input.dx)
            val absDy = abs(input.dy)
            val relevantToMode = when (mode) {
                TabScrollMode.AnyAxis -> true
                TabScrollMode.HorizontalOnly -> input.isShift || (
                    absDx >= TabScrollGestureEngine.MIN_EVENT_DELTA_PX &&
                        absDx >= absDy * TabScrollGestureEngine.AXIS_DOMINANCE_RATIO
                    )
            }
            if (relevantToMode) {
                engine.onChildConsumed(nowMs)
                reportPeek(0, 0f)
            } else if (absDy >= TabScrollGestureEngine.MIN_EVENT_DELTA_PX &&
                absDy >= absDx * TabScrollGestureEngine.AXIS_DOMINANCE_RATIO
            ) {
                engine.clearHorizontalAccumulation()
                reportPeek(0, 0f)
            }
            return
        }

        evaluateAndDispatch(pointerEvent, input, nowMs)
    }

    override fun onCancelPointerInput() {
        resetEngine()
    }

    override fun onDetach() {
        resetEngine()
    }
}

/**
 * Blocks scroll events from bubbling past an inline modal overlay (such as
 * [WdwModalOverlay]) to the background tab-scroll listener.
 *
 * Runs on [PointerEventPass.Main] (bottom-up, AFTER inner modal `verticalScroll`
 * and `HorizontalMultiBrowseCarousel` children run), so all scrolling inside
 * the modal works normally while unconsumed scroll events on the card or scrim
 * never switch top-level tabs underneath.
 */
internal fun Modifier.blockTabScrollPropagation(): Modifier =
    this.then(BlockTabScrollPropagationElement)

private data object BlockTabScrollPropagationElement :
    ModifierNodeElement<BlockTabScrollPropagationNode>() {
    override fun create(): BlockTabScrollPropagationNode = BlockTabScrollPropagationNode()
    override fun update(node: BlockTabScrollPropagationNode) = Unit
    override fun InspectorInfo.inspectableProperties() {
        name = "blockTabScrollPropagation"
    }
}

private class BlockTabScrollPropagationNode : Modifier.Node(), PointerInputModifierNode {
    @OptIn(ExperimentalComposeUiApi::class)
    override fun onPointerEvent(
        pointerEvent: PointerEvent,
        pass: PointerEventPass,
        bounds: IntSize,
    ) {
        if (pass != PointerEventPass.Main) return
        if (pointerEvent.type != PointerEventType.Scroll) return

        val domEvent = pointerEvent.domEventOrNull
        val wheelDomEvent = domEvent?.takeIf { jsIsWheelEvent(it) }
        val wasConsumedByInnerChild = pointerEvent.changes.any { it.isConsumed }

        pointerEvent.changes.forEach { it.consume() }

        // Prevent horizontal browser back/forward swipe when swiping unconsumed
        // horizontal gestures over a modal overlay scrim or card.
        if (!wasConsumedByInnerChild && wheelDomEvent != null) {
            val absDx = abs(jsWheelNormalizedDeltaX(wheelDomEvent))
            val absDy = abs(jsWheelNormalizedDeltaY(wheelDomEvent))
            if (absDx > absDy || jsWheelShiftKey(wheelDomEvent)) {
                jsPreventDefaultSafe(wheelDomEvent)
            }
        }
    }

    override fun onCancelPointerInput() = Unit
}

// ---------------------------------------------------------------------------
// Live Swipe Edge-Peek Indicator & One-Time Desktop Discovery Pill
// ---------------------------------------------------------------------------

/**
 * Subtle editorial edge-peek pill that slides in from the left (`direction < 0`)
 * or right (`direction > 0`) edge while the user is mid-swipe, displaying the
 * destination tab name and a GPU-only progress fill bar.
 *
 * Renders nothing while idle or at clamped tab boundaries (0 draw/shader cost).
 */
@Composable
internal fun TabScrollEdgePeekIndicator(
    direction: Int,
    progress: Float,
    targetLabel: String?,
    modifier: Modifier = Modifier,
) {
    val activeLabel = targetLabel?.takeIf { it.isNotBlank() }
    val visible = direction != 0 && activeLabel != null
    var lastDir by remember { mutableIntStateOf(1) }
    var lastLabel by remember { mutableStateOf("") }
    if (direction != 0 && activeLabel != null) {
        lastDir = direction
        lastLabel = activeLabel
    }

    val isDark = LocalIsDarkTheme.current
    val accent = wdwAccentColor(isDark)
    val reducedMotion = remember { isReducedMotionPreferred() }
    val clampedProgress = progress.coerceIn(0f, 1f)
    val isNext = lastDir > 0

    AnimatedVisibility(
        visible = visible,
        enter = if (reducedMotion) {
            fadeIn(tween(55))
        } else {
            fadeIn(tween(55)) + slideInHorizontally(
                animationSpec = tween(90, easing = FastOutSlowInEasing),
                initialOffsetX = { fullWidth -> if (isNext) fullWidth / 4 else -fullWidth / 4 },
            )
        },
        exit = if (reducedMotion) {
            fadeOut(tween(110))
        } else {
            fadeOut(tween(140)) + slideOutHorizontally(
                animationSpec = tween(140, easing = FastOutSlowInEasing),
                targetOffsetX = { fullWidth -> if (isNext) fullWidth / 3 else -fullWidth / 3 },
            )
        },
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isDark) {
                Color(0xFF221B1D).copy(alpha = 0.97f)
            } else {
                wdwModalSurfaceColor(false).copy(alpha = 0.98f)
            },
            shadowElevation = if (isDark) 16.dp else 10.dp,
            border = BorderStroke(1.5.dp, accent.copy(alpha = if (isDark) 0.78f else 0.55f)),
            modifier = Modifier.width(IntrinsicSize.Max),
        ) {
            Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp),
                ) {
                    if (!isNext) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = lastLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isNext) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.5.dp)
                        .background(accent.copy(alpha = 0.28f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.5.dp)
                            .graphicsLayer {
                                scaleX = clampedProgress
                                transformOrigin = TransformOrigin(if (isNext) 0f else 1f, 0.5f)
                            }
                            .background(accent),
                    )
                }
            }
        }
    }
}

/**
 * One-time, non-blocking editorial tip pill shown on desktop viewports after
 * initial settle so users discover horizontal trackpad swiping, `Shift + scroll`,
 * and nav-bar wheel tab switching.
 */
@Composable
internal fun TabScrollDiscoveryPill(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    val accent = wdwAccentColor(isDark)
    val reducedMotion = remember { isReducedMotionPreferred() }

    AnimatedVisibility(
        visible = visible,
        enter = if (reducedMotion) {
            fadeIn(tween(150))
        } else {
            fadeIn(tween(220)) + slideInVertically(
                animationSpec = tween(240, easing = FastOutSlowInEasing),
                initialOffsetY = { fullHeight -> fullHeight / 2 },
            )
        },
        exit = if (reducedMotion) {
            fadeOut(tween(120))
        } else {
            fadeOut(tween(180)) + slideOutVertically(
                animationSpec = tween(180, easing = FastOutSlowInEasing),
                targetOffsetY = { fullHeight -> fullHeight / 2 },
            )
        },
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = wdwModalSurfaceColor(isDark).copy(alpha = if (isDark) 0.96f else 0.98f),
            shadowElevation = if (isDark) 14.dp else 10.dp,
            border = BorderStroke(1.dp, wdwModalBorderColor(isDark)),
            modifier = Modifier.widthIn(max = 580.dp),
        ) {
            Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                WdwModalCrestStrip()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                ) {
                    Icon(
                        imageVector = WdwIcons.Keyboard,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Tip: Swipe sideways, Shift + scroll, or scroll the top bar to switch tabs",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(
                                if (isDark) MaterialTheme.colorScheme.surfaceVariant
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                CircleShape,
                            )
                            .semantics {
                                role = Role.Button
                                contentDescription = "Dismiss tab scroll tip"
                            }
                            .clickable(onClick = onDismiss),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}
