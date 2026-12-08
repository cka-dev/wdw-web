package net.winedownwednesday.web.composables

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/**
 * Shared Compose 1.13 [LazyLayoutCacheWindow] passed directly to single-lane
 * `LazyColumn` composables so off-screen items ahead/behind the viewport are
 * pre-composed and retained across scroll frames without deprecated state APIs.
 *
 * Note: Multi-lane `LazyVerticalGrid` composables intentionally omit
 * `cacheWindow` in CMP 1.13.0 because upstream `MultiLaneCacheWindow` can
 * throw `IndexOutOfBoundsException` when adaptive column counts resize
 * dynamically (e.g., tablet `WideNavigationRail` expand/collapse or window resize).
 */
@OptIn(ExperimentalFoundationApi::class)
val WdwListCacheWindow: LazyLayoutCacheWindow =
    LazyLayoutCacheWindow(ahead = 360.dp, behind = 180.dp)

/**
 * Remembers a [LazyListState] paired with [WdwListCacheWindow] on `LazyColumn`.
 */
@Composable
fun rememberWdwLazyListState(
    initialFirstVisibleItemIndex: Int = 0,
    initialFirstVisibleItemScrollOffset: Int = 0,
): LazyListState = rememberLazyListState(
    initialFirstVisibleItemIndex = initialFirstVisibleItemIndex,
    initialFirstVisibleItemScrollOffset = initialFirstVisibleItemScrollOffset,
)

/**
 * Remembers a [LazyGridState] for adaptive `LazyVerticalGrid` feeds.
 */
@Composable
fun rememberWdwLazyGridState(
    initialFirstVisibleItemIndex: Int = 0,
    initialFirstVisibleItemScrollOffset: Int = 0,
): LazyGridState = rememberLazyGridState(
    initialFirstVisibleItemIndex = initialFirstVisibleItemIndex,
    initialFirstVisibleItemScrollOffset = initialFirstVisibleItemScrollOffset,
)
