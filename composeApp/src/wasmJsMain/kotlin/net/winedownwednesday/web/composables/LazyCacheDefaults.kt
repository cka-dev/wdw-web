package net.winedownwednesday.web.composables

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Remembers a [LazyListState] backed by a Compose 1.13 [LazyLayoutCacheWindow]
 * so off-screen items ahead/behind the viewport are pre-composed and retained
 * across scroll frames, reducing scroll jank on card-heavy lists and chat feeds.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberWdwLazyListState(
    initialFirstVisibleItemIndex: Int = 0,
    initialFirstVisibleItemScrollOffset: Int = 0,
    ahead: Dp = 360.dp,
    behind: Dp = 180.dp,
): LazyListState {
    val cacheWindow = remember(ahead, behind) {
        LazyLayoutCacheWindow(ahead = ahead, behind = behind)
    }
    return rememberLazyListState(
        cacheWindow = cacheWindow,
        initialFirstVisibleItemIndex = initialFirstVisibleItemIndex,
        initialFirstVisibleItemScrollOffset = initialFirstVisibleItemScrollOffset,
    )
}

/**
 * Remembers a [LazyGridState] backed by a Compose 1.13 [LazyLayoutCacheWindow]
 * for smooth pre-composition on event and member grids.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberWdwLazyGridState(
    initialFirstVisibleItemIndex: Int = 0,
    initialFirstVisibleItemScrollOffset: Int = 0,
    ahead: Dp = 420.dp,
    behind: Dp = 200.dp,
): LazyGridState {
    val cacheWindow = remember(ahead, behind) {
        LazyLayoutCacheWindow(ahead = ahead, behind = behind)
    }
    return rememberLazyGridState(
        cacheWindow = cacheWindow,
        initialFirstVisibleItemIndex = initialFirstVisibleItemIndex,
        initialFirstVisibleItemScrollOffset = initialFirstVisibleItemScrollOffset,
    )
}
