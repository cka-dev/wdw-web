package net.winedownwednesday.web.composables

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@JsFun(
    """() => {
    try {
        return Boolean(
            document.fullscreenElement ||
            document.webkitFullscreenElement ||
            document.mozFullScreenElement ||
            document.msFullscreenElement
        );
    } catch (_) {
        return false;
    }
}"""
)
internal external fun jsIsDocumentFullscreen(): Boolean

@JsFun(
    """(onChange) => {
    try {
        const handler = () => {
            try {
                onChange(Boolean(
                    document.fullscreenElement ||
                    document.webkitFullscreenElement ||
                    document.mozFullScreenElement ||
                    document.msFullscreenElement
                ));
            } catch (_) {}
        };
        document.addEventListener('fullscreenchange', handler);
        document.addEventListener('webkitfullscreenchange', handler);
        return {
            dispose: () => {
                try { document.removeEventListener('fullscreenchange', handler); } catch (_) {}
                try { document.removeEventListener('webkitfullscreenchange', handler); } catch (_) {}
            }
        };
    } catch (_) {
        return null;
    }
}"""
)
private external fun jsAttachFullscreenListener(onChange: (Boolean) -> Unit): JsAny?

@JsFun("(h) => { try { if (h && typeof h.dispose === 'function') h.dispose(); } catch (_) {} }")
private external fun jsDisposeFullscreenListener(handle: JsAny?)

private class WindowSizeHolder(var value: WindowSizeInfo)

/**
 * Pure decision helper for fullscreen layout locking:
 * while a DOM element (such as a YouTube iframe) is fullscreen — or during the brief
 * macOS shrink animation immediately after exiting fullscreen — retain [lastStable]
 * so expanding the viewport to monitor dimensions never flips `Compact -> Large`
 * and detaches the fullscreen iframe from the DOM.
 */
internal fun resolveFullscreenStableWindowSize(
    rawSizeInfo: WindowSizeInfo,
    lastStable: WindowSizeInfo,
    isFullscreenActive: Boolean,
    isExitSettling: Boolean,
): WindowSizeInfo {
    if (isFullscreenActive) return lastStable
    if (isExitSettling && rawSizeInfo.widthClass != lastStable.widthClass) {
        return lastStable
    }
    return rawSizeInfo
}

// ---------------------------------------------------------------------------
// Width breakpoints (matches Material3 Adaptive + extended large / xlarge)
// ---------------------------------------------------------------------------
enum class WidthClass {
    /** < 600dp  — phones portrait */
    Compact,
    /** 600–839dp — portrait tablets, large unfolded inner displays portrait */
    Medium,
    /** 840–1199dp — landscape tablets, large unfolded inner displays landscape */
    Expanded,
    /** 1200–1599dp — large tablet / desktop displays */
    Large,
    /** ≥ 1600dp — extra-large desktop / TV */
    XLarge
}

// ---------------------------------------------------------------------------
// Height breakpoints (standard Material3)
// ---------------------------------------------------------------------------
enum class HeightClass {
    /** < 480dp  — phones landscape */
    Compact,
    /** 480–899dp — most phones portrait, tablets landscape */
    Medium,
    /** ≥ 900dp  — tablets portrait */
    Expanded
}

// ---------------------------------------------------------------------------
// WindowSizeInfo — single source of truth for all responsive decisions
// ---------------------------------------------------------------------------
data class WindowSizeInfo(
    val widthClass:  WidthClass,
    val heightClass: HeightClass
) {
    val isCompact:  Boolean get() = widthClass == WidthClass.Compact
    val isMedium:   Boolean get() = widthClass == WidthClass.Medium
    val isExpanded: Boolean get() = widthClass == WidthClass.Expanded
    val isLarge:    Boolean get() = widthClass == WidthClass.Large
    val isXLarge:   Boolean get() = widthClass == WidthClass.XLarge

    // ---- Navigation groupings ----

    /** Compact (< 600dp) → phone bottom nav bar + slide-out hamburger drawer */
    val usePhoneBottomNav: Boolean get() = widthClass == WidthClass.Compact

    /** Medium (600–839dp) → collapsible Material 3 Expressive WideNavigationRail */
    val useTabletRail: Boolean get() = widthClass == WidthClass.Medium

    /**
     * Compact + Medium → single-column / compact content layouts (non-desktop)
     */
    val useCompactNav: Boolean get() =
        widthClass == WidthClass.Compact || widthClass == WidthClass.Medium

    /**
     * Expanded, Large, XLarge → full horizontal top nav bar
     */
    val useWideNav: Boolean get() = !useCompactNav

    // ---- Content groupings ----

    /** Side-by-side two-column layout available from Expanded upward */
    val useTwoColumnLayout: Boolean get() =
        widthClass == WidthClass.Expanded ||
        widthClass == WidthClass.Large    ||
        widthClass == WidthClass.XLarge

    // ---- Spacing helpers ----

    /** Horizontal content padding that scales with width class */
    val horizontalPadding: Dp get() = when (widthClass) {
        WidthClass.Compact  -> 16.dp
        WidthClass.Medium   -> 24.dp
        WidthClass.Expanded -> 48.dp
        WidthClass.Large    -> 80.dp
        WidthClass.XLarge   -> 120.dp
    }

    /**
     * Maximum width for content columns so ultra-wide screens don't stretch
     * everything edge-to-edge. Use `Dp.Unspecified` to mean "no cap" (Compact).
     */
    val maxContentWidth: Dp get() = when (widthClass) {
        WidthClass.Compact  -> Dp.Unspecified
        WidthClass.Medium   -> 720.dp
        WidthClass.Expanded -> 1100.dp
        WidthClass.Large    -> 1400.dp
        WidthClass.XLarge   -> 1600.dp
    }
}

// ---------------------------------------------------------------------------
// Composable factory — pure dp-based calculation, no external library needed.
// Both width (5 classes incl. Large/XLarge) and height follow Material3 specs.
// The adaptive:1.1.0 library is used for layout composables (Phase 3).
// ---------------------------------------------------------------------------
@Composable
fun rememberWindowSizeInfo(): WindowSizeInfo {
    val windowInfo = LocalWindowInfo.current
    val density    = LocalDensity.current

    val rawSizeInfo = remember(windowInfo.containerSize, density) {
        val widthDp  = with(density) { windowInfo.containerSize.width.toDp() }
        val heightDp = with(density) { windowInfo.containerSize.height.toDp() }

        val widthClass = when {
            widthDp <  600.dp  -> WidthClass.Compact
            widthDp <  840.dp  -> WidthClass.Medium
            widthDp < 1200.dp  -> WidthClass.Expanded
            widthDp < 1600.dp  -> WidthClass.Large
            else               -> WidthClass.XLarge
        }

        val heightClass = when {
            heightDp < 480.dp -> HeightClass.Compact
            heightDp < 900.dp -> HeightClass.Medium
            else              -> HeightClass.Expanded
        }

        WindowSizeInfo(widthClass = widthClass, heightClass = heightClass)
    }

    var listenerFullscreen by remember { mutableStateOf(jsIsDocumentFullscreen()) }
    var isExitSettling by remember { mutableStateOf(false) }
    var exitSettleTick by remember { mutableIntStateOf(0) }
    val stableHolder = remember { WindowSizeHolder(rawSizeInfo) }

    DisposableEffect(Unit) {
        val handle = jsAttachFullscreenListener { nowFullscreen ->
            if (nowFullscreen) {
                listenerFullscreen = true
                isExitSettling = false
            } else {
                if (listenerFullscreen) {
                    isExitSettling = true
                    exitSettleTick++
                }
                listenerFullscreen = false
            }
        }
        onDispose { jsDisposeFullscreenListener(handle) }
    }

    LaunchedEffect(exitSettleTick) {
        if (isExitSettling && exitSettleTick > 0) {
            delay(400L)
            isExitSettling = false
        }
    }

    // Check document.fullscreenElement synchronously as well because window.resize
    // often arrives one tick before fullscreenchange while entering fullscreen.
    val isFullscreenActive = listenerFullscreen || jsIsDocumentFullscreen()
    val effective = resolveFullscreenStableWindowSize(
        rawSizeInfo = rawSizeInfo,
        lastStable = stableHolder.value,
        isFullscreenActive = isFullscreenActive,
        isExitSettling = isExitSettling,
    )
    if (!isFullscreenActive && (!isExitSettling || rawSizeInfo.widthClass == stableHolder.value.widthClass)) {
        stableHolder.value = rawSizeInfo
    }
    return effective
}
