package net.winedownwednesday.web.composables

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalMediaQueryApi
import androidx.compose.ui.LocalUiMediaScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.UiMediaScope

// ── Browser touch-capability detection (LocalUiMediaScope + hybrid fallback) ──

/** Returns true when the device advertises touch points (covers hybrid touchscreens). */
@JsFun("() => navigator.maxTouchPoints > 0")
external fun hasTouchPoints(): Boolean

/**
 * Reactive touch-device check powered by Compose 1.13's [LocalUiMediaScope]
 * (`PointerPrecision.Coarse` / `Blunt`) combined with [hasTouchPoints] for
 * hybrid touchscreen laptops.
 */
@OptIn(ExperimentalMediaQueryApi::class)
@Composable
fun isTouchDeviceCurrent(): Boolean {
    val pointer = LocalUiMediaScope.current.pointerPrecision
    return pointer == UiMediaScope.PointerPrecision.Coarse ||
        pointer == UiMediaScope.PointerPrecision.Blunt ||
        hasTouchPoints()
}

/**
 * CompositionLocal that is `true` on touch-capable devices
 * (phones, tablets, touchscreen laptops) and `false` on
 * traditional mouse-driven desktops.
 *
 * Provided once at the app root via [CompositionLocalProvider].
 */
val LocalIsTouchDevice = staticCompositionLocalOf {
    hasTouchPoints()
}

// ── Brand-coloured PullToRefreshBox ───────────────────────────────────────

/**
 * A pull-to-refresh container that uses Material 3 Expressive's shape-morphing
 * [PullToRefreshDefaults.LoadingIndicator] in WDW Orange.
 *
 * Always renders [content] inside an invariant [Box] slot so toggling [enabled]
 * (e.g. when [LocalIsTouchDevice] changes on hybrid devices) never unmounts or
 * remounts [content].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WdwPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val state = rememberPullToRefreshState()
    Box(
        modifier = if (enabled) {
            modifier.pullToRefresh(
                isRefreshing = isRefreshing,
                state = state,
                onRefresh = onRefresh,
            )
        } else {
            modifier
        },
    ) {
        content()
        if (enabled) {
            PullToRefreshDefaults.LoadingIndicator(
                state = state,
                isRefreshing = isRefreshing,
                color = WdwOrange,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }
}
