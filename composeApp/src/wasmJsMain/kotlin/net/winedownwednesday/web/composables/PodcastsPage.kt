package net.winedownwednesday.web.composables

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.HtmlElementView
import kotlinx.browser.document
import kotlinx.coroutines.delay
import net.winedownwednesday.web.data.Episode
import net.winedownwednesday.web.viewmodels.PodcastsPageViewModel
import net.winedownwednesday.web.viewmodels.matchesQuery
import org.koin.compose.koinInject
import org.w3c.dom.HTMLIFrameElement


private val YT_ID_PATTERN = Regex("^[A-Za-z0-9_-]{11}$")
private val YT_SHORT_PATTERN = Regex("""youtu\.be/([A-Za-z0-9_-]{11})""", RegexOption.IGNORE_CASE)
private val YT_PATH_PATTERN = Regex("""/(?:shorts|embed|live)/([A-Za-z0-9_-]{11})""", RegexOption.IGNORE_CASE)

private data class PodcastSearchParams(
    val query: String,
    val useCompactNav: Boolean,
    val canRestoreFocus: Boolean,
    val onQueryChange: (String) -> Unit,
)

private data class PodcastPlayerParams(
    val url: String,
    val isObscured: Boolean,
    val isPlaying: Boolean,
    val isPausedByUser: Boolean,
    val onPlayingChange: (Boolean) -> Unit,
    val onPausedByUserChange: (Boolean) -> Unit,
    val getSavedSeconds: (String) -> Int,
    val onPlaybackPositionChange: (String, Int) -> Unit,
)

@JsFun("(iframe, obscured) => { try { if (!iframe) return; if (obscured) { if (iframe.contentWindow) { iframe.contentWindow.postMessage(JSON.stringify({ event: 'command', func: 'pauseVideo', args: [] }), '*'); } iframe.style.visibility = 'hidden'; iframe.style.pointerEvents = 'none'; } else { iframe.style.visibility = 'visible'; iframe.style.pointerEvents = 'auto'; } } catch (_) {} }")
private external fun jsSetYoutubeObscured(iframe: HTMLIFrameElement, obscured: Boolean)

@JsFun("() => { try { const o = window.location && window.location.origin; return (o && (o.startsWith('http://') || o.startsWith('https://'))) ? encodeURIComponent(o) : ''; } catch (_) { return ''; } }")
private external fun jsEncodedOrigin(): String

@JsFun(
    """(iframe, initialSec, onReadyLoad, onTimeUpdate, getSavedSec, isObscuredNow, isPausedByUserNow, onUserPauseStateChange) => {
    try {
        if (!iframe) return null;
        let disposed = false;
        let loadCount = 0;
        let hasReceivedDelivery = false;
        let handshakeAcked = false;
        let mountedStartSec = initialSec > 0 ? initialSec : 0;
        let lastKnownSec = mountedStartSec;
        let lastReportedSec = lastKnownSec;
        let lastPlayerState = -1;
        let hasEnded = false;
        let userPaused = Boolean(isPausedByUserNow());
        let pauseAfterReload = userPaused;
        let pauseAfterReloadDeadline = userPaused ? (Date.now() + 6000) : 0;
        let pendingSeekActive = false;
        let pendingSeekSec = 0;
        let seekSent = false;
        let pendingSeekDeadline = 0;
        let handshakeTimer = null;

        const stopHandshakeTimer = () => {
            if (handshakeTimer !== null) {
                clearInterval(handshakeTimer);
                handshakeTimer = null;
            }
        };

        const sendListening = () => {
            try {
                if (disposed || !iframe.contentWindow) return;
                iframe.contentWindow.postMessage(
                    JSON.stringify({ event: 'listening', id: 1, channel: 'widget' }),
                    '*'
                );
            } catch (_) {}
        };

        const startHandshake = () => {
            stopHandshakeTimer();
            let attempts = 0;
            sendListening();
            handshakeTimer = setInterval(() => {
                if (disposed || handshakeAcked || attempts >= 12) {
                    stopHandshakeTimer();
                    return;
                }
                attempts++;
                sendListening();
            }, 350);
        };

        const sendPause = () => {
            try {
                if (disposed || !iframe.contentWindow) return;
                iframe.contentWindow.postMessage(
                    JSON.stringify({ event: 'command', func: 'pauseVideo', args: [] }),
                    '*'
                );
            } catch (_) {}
        };

        const shouldAutoPause = () => {
            if (isObscuredNow()) return true;
            if (pauseAfterReload && Date.now() <= pauseAfterReloadDeadline) return true;
            pauseAfterReload = false;
            return false;
        };

        const sendSeek = (sec) => {
            try {
                if (disposed || !iframe.contentWindow || !(sec >= 0)) return;
                iframe.contentWindow.postMessage(
                    JSON.stringify({ event: 'command', func: 'seekTo', args: [sec, true] }),
                    '*'
                );
                if (shouldAutoPause()) {
                    sendPause();
                }
            } catch (_) {}
        };

        const onLoad = () => {
            if (disposed) return;
            loadCount++;
            try { onReadyLoad(); } catch (_) {}
            handshakeAcked = false;
            seekSent = false;
            if (loadCount > 1 || hasReceivedDelivery) {
                let saved = lastKnownSec;
                try {
                    const latest = getSavedSec();
                    if (typeof latest === 'number' && isFinite(latest) && latest >= 0) {
                        saved = latest;
                    }
                } catch (_) {}
                if (saved > 0 || (mountedStartSec > 0 && saved === 0)) {
                    pendingSeekActive = true;
                    pendingSeekSec = saved;
                    pendingSeekDeadline = Date.now() + 8000;
                } else {
                    pendingSeekActive = false;
                    pendingSeekSec = 0;
                }
                const pausedNow = userPaused || Boolean(isPausedByUserNow());
                if (pausedNow) {
                    pauseAfterReload = true;
                    pauseAfterReloadDeadline = Date.now() + 6000;
                }
            }
            startHandshake();
        };

        const onMessage = (event) => {
            if (disposed) return;
            if (
                event.origin !== 'https://www.youtube-nocookie.com' &&
                event.origin !== 'https://www.youtube.com'
            ) {
                return;
            }
            if (!iframe.contentWindow || event.source !== iframe.contentWindow) {
                return;
            }
            let data = event.data;
            if (typeof data === 'string') {
                try { data = JSON.parse(data); } catch (_) { return; }
            }
            if (!data || typeof data !== 'object') return;

            handshakeAcked = true;
            stopHandshakeTimer();

            const ev = data.event;
            if (pendingSeekActive) {
                if (ev === 'onReady') {
                    seekSent = true;
                    sendSeek(pendingSeekSec);
                } else if (!seekSent && (ev === 'initialDelivery' || ev === 'infoDelivery')) {
                    seekSent = true;
                    sendSeek(pendingSeekSec);
                }
            } else if (ev === 'onReady' || (ev === 'initialDelivery' && !hasReceivedDelivery)) {
                try {
                    if (shouldAutoPause()) sendPause();
                } catch (_) {}
            }

            if (ev === 'initialDelivery' || ev === 'infoDelivery') {
                hasReceivedDelivery = true;
                const info = data.info;
                if (info && typeof info === 'object') {
                    if (typeof info.playerState === 'number') {
                        lastPlayerState = info.playerState;
                        if (info.playerState === 0 && !pendingSeekActive) {
                            hasEnded = true;
                            userPaused = false;
                            pauseAfterReload = false;
                            try { onUserPauseStateChange(false); } catch (_) {}
                            lastKnownSec = 0;
                            if (lastReportedSec !== 0) {
                                lastReportedSec = 0;
                                try { onTimeUpdate(0); } catch (_) {}
                            }
                            return;
                        } else if (info.playerState === 1) {
                            hasEnded = false;
                            if (shouldAutoPause()) {
                                sendPause();
                            } else if (userPaused) {
                                userPaused = false;
                                try { onUserPauseStateChange(false); } catch (_) {}
                            }
                        } else if (info.playerState === 2) {
                            if (pauseAfterReload && !pendingSeekActive) {
                                pauseAfterReload = false;
                            }
                            if (!isObscuredNow() && !userPaused) {
                                userPaused = true;
                                try { onUserPauseStateChange(true); } catch (_) {}
                            }
                        } else if (info.playerState === 5) {
                            if (pauseAfterReload && !pendingSeekActive) {
                                pauseAfterReload = false;
                            }
                        } else if (info.playerState === 3) {
                            hasEnded = false;
                            if (shouldAutoPause()) {
                                sendPause();
                            }
                        }
                    }
                    if (hasEnded && !pendingSeekActive) {
                        return;
                    }
                    if (typeof info.currentTime === 'number' && isFinite(info.currentTime)) {
                        const sec = Math.floor(info.currentTime);
                        if (pendingSeekActive) {
                            if (Math.abs(sec - pendingSeekSec) <= 3 || Date.now() > pendingSeekDeadline) {
                                pendingSeekActive = false;
                                if (lastPlayerState === 2 || lastPlayerState === 5) {
                                    pauseAfterReload = false;
                                } else if (shouldAutoPause()) {
                                    sendPause();
                                }
                            } else {
                                return;
                            }
                        }
                        const allowZero = (lastPlayerState === 1 || lastPlayerState === 2);
                        if (sec > 0 || (sec === 0 && allowZero)) {
                            lastKnownSec = sec;
                            if (sec !== lastReportedSec) {
                                lastReportedSec = sec;
                                try { onTimeUpdate(sec); } catch (_) {}
                            }
                        }
                    }
                }
            }
        };

        iframe.addEventListener('load', onLoad);
        window.addEventListener('message', onMessage);
        startHandshake();

        return {
            dispose: () => {
                if (disposed) return;
                disposed = true;
                stopHandshakeTimer();
                try { iframe.removeEventListener('load', onLoad); } catch (_) {}
                try { window.removeEventListener('message', onMessage); } catch (_) {}
            }
        };
    } catch (_) {
        return null;
    }
}"""
)
private external fun jsAttachYoutubeTracking(
    iframe: HTMLIFrameElement,
    initialSec: Int,
    onReadyLoad: () -> Unit,
    onTimeUpdate: (Int) -> Unit,
    getSavedSec: () -> Int,
    isObscuredNow: () -> Boolean,
    isPausedByUserNow: () -> Boolean,
    onUserPauseStateChange: (Boolean) -> Unit,
): JsAny?

@JsFun("(handle) => { try { if (handle && typeof handle.dispose === 'function') handle.dispose(); } catch (_) {} }")
private external fun jsDisposeYoutubeTracking(handle: JsAny?)

@Composable
fun PodcastsPage(
    sizeInfo: WindowSizeInfo,
    isObscured: Boolean = false,
) {
    val viewModel: PodcastsPageViewModel = koinInject()
    val episodes by viewModel.episodes.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val hasCompletedNetworkRefresh by viewModel.hasCompletedNetworkRefresh.collectAsStateWithLifecycle()
    val lastError by viewModel.lastError.collectAsStateWithLifecycle()
    val sortedEpisodes = remember(episodes) {
        episodes?.sortedByDescending { it.date }
    }
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val filteredEpisodes = remember (sortedEpisodes, searchQuery){
        sortedEpisodes?.filter { it.matchesQuery(searchQuery) }
    }
    val selectedEpisode = viewModel.selectedEpisode.collectAsStateWithLifecycle()
    val playingEpisodeId by viewModel.playingEpisodeId.collectAsStateWithLifecycle()
    val isPausedByUser by viewModel.isPausedByUser.collectAsStateWithLifecycle()
    val pendingPodcastId by viewModel.pendingPodcastId.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isManualRefreshing.collectAsStateWithLifecycle()

    // Stop active playback cleanly when leaving the Podcasts tab so returning later
    // displays the thumbnail facade instead of unexpectedly auto-playing audio.
    DisposableEffect(Unit) {
        onDispose {
            viewModel.pauseOnTabExit()
        }
    }

    // Deep-link: auto-select episode by ID; clear unmatched ID only after network refresh
    // completes (never discard on stale IndexedDB cache hydration).
    LaunchedEffect(episodes, isLoading, hasCompletedNetworkRefresh, pendingPodcastId) {
        val id = pendingPodcastId ?: return@LaunchedEffect
        val eps = episodes
        val match = eps?.firstOrNull { it.id == id }
        if (match != null) {
            viewModel.setSelectedEpisode(match)
            viewModel.clearPendingPodcastId()
        } else if (!isLoading && hasCompletedNetworkRefresh && eps != null) {
            viewModel.clearPendingPodcastId()
        }
    }

    // URL sync via LaunchedEffect (runs after AppNavigation's pushState so #home history
    // is never clobbered when returning to Podcasts with an already-selected episode).
    LaunchedEffect(selectedEpisode.value?.id) {
        val id = selectedEpisode.value?.id
        val cur = kotlinx.browser.window.location.hash
        if (id != null) {
            if (cur == "#podcasts" || cur.startsWith("#podcasts?")) {
                val target = "#podcasts?podcastId=$id"
                if (cur != target) {
                    kotlinx.browser.window.history.replaceState(
                        kotlinx.browser.window.history.state, "", target
                    )
                }
            }
        } else if (cur.startsWith("#podcasts?")) {
            kotlinx.browser.window.history.replaceState(
                kotlinx.browser.window.history.state, "", "#podcasts"
            )
        }
    }

    val isTouchDevice = LocalIsTouchDevice.current

    // Hoisted scroll states & movable slots survive Medium <-> Expanded (840dp) transitions
    val episodeListState = rememberWdwLazyListState()
    val descriptionScrollState = rememberScrollState()
    var lastDescEpisodeId by remember { mutableStateOf<Long?>(selectedEpisode.value?.id) }
    var pendingDescScrollReset by remember { mutableStateOf(false) }
    LaunchedEffect(selectedEpisode.value?.id) {
        val currentId = selectedEpisode.value?.id
        if (currentId == null) {
            pendingDescScrollReset = true
        } else {
            if (pendingDescScrollReset ||
                (lastDescEpisodeId != null && currentId != lastDescEpisodeId)
            ) {
                descriptionScrollState.scrollTo(0)
                pendingDescScrollReset = false
            }
            lastDescEpisodeId = currentId
        }
    }
    val isSearchObscured = isObscured || (sizeInfo.useCompactNav && selectedEpisode.value != null)
    val sharedSearchBar = remember {
        movableContentOf<PodcastSearchParams> { params ->
            val focusRequester = remember { FocusRequester() }
            var isFocusedNow by remember { mutableStateOf(false) }
            var lastLayoutKey by remember { mutableStateOf(params.useCompactNav) }
            var shouldRestoreFocus by remember { mutableStateOf(false) }
            if (!params.canRestoreFocus) {
                shouldRestoreFocus = false
            }
            if (params.useCompactNav != lastLayoutKey) {
                if (isFocusedNow && params.canRestoreFocus) {
                    shouldRestoreFocus = true
                }
                lastLayoutKey = params.useCompactNav
            }
            LaunchedEffect(params.useCompactNav, shouldRestoreFocus) {
                if (shouldRestoreFocus) {
                    shouldRestoreFocus = false
                    try {
                        focusRequester.requestFocus()
                    } catch (_: Throwable) {
                        // Ignore if detached before focus restoration
                    }
                }
            }
            SearchBar(
                label = "Search Uncorked Conversations episodes",
                query = params.query,
                onQueryChange = params.onQueryChange,
                modifier = Modifier
                    .focusRequester(focusRequester)
                    .onFocusChanged { isFocusedNow = it.hasFocus },
            )
        }
    }
    val sharedPlayer = remember {
        movableContentOf<PodcastPlayerParams> { params ->
            KmpYoutubeVideoPlayer(
                url = params.url,
                isObscured = params.isObscured,
                isPlayingOverride = params.isPlaying,
                isPausedByUserOverride = params.isPausedByUser,
                onPlayingChange = params.onPlayingChange,
                onPausedByUserChange = params.onPausedByUserChange,
                getSavedSeconds = params.getSavedSeconds,
                onPlaybackPositionChange = params.onPlaybackPositionChange,
            )
        }
    }

    val podcastContent: @Composable () -> Unit = {
        val currentSelected = selectedEpisode.value
        val isCurrentPlaying = currentSelected != null && playingEpisodeId == currentSelected.id
        if (sizeInfo.useCompactNav) {
            // Compact + Medium → stacked card list
            CompactPodcastsScreen(
                episodes = filteredEpisodes,
                isLoading = isLoading,
                lastError = lastError,
                onRetry = { viewModel.refresh {} },
                selectedEpisode = currentSelected,
                searchQuery = searchQuery,
                onSelectedEpisodeChange = { viewModel.setSelectedEpisode(it) },
                onDismissRequest = { viewModel.clearSelectedEpisode() },
                onSearchQueryChange = { viewModel.setSearchQuery(it) },
                isObscured = isObscured,
                listState = episodeListState,
                descriptionScrollState = descriptionScrollState,
                searchBarSlot = {
                    sharedSearchBar(
                        PodcastSearchParams(
                            query = searchQuery,
                            useCompactNav = true,
                            canRestoreFocus = !isSearchObscured,
                            onQueryChange = { viewModel.setSearchQuery(it) },
                        )
                    )
                },
                playerSlot = { ep ->
                    sharedPlayer(
                        PodcastPlayerParams(
                            url = ep.videoUrl,
                            isObscured = isObscured,
                            isPlaying = isCurrentPlaying,
                            isPausedByUser = isPausedByUser,
                            onPlayingChange = { playing ->
                                viewModel.setPlayingEpisodeId(if (playing) ep.id else null)
                            },
                            onPausedByUserChange = { paused ->
                                viewModel.setPausedByUser(paused)
                            },
                            getSavedSeconds = { videoId -> viewModel.getPlaybackPosition(videoId) },
                            onPlaybackPositionChange = { videoId, sec ->
                                viewModel.updatePlaybackPosition(videoId, sec)
                            },
                        )
                    )
                },
            )
        } else {
            // Expanded / Large / XLarge → side-by-side list + video detail
            val listWeight = when (sizeInfo.widthClass) {
                WidthClass.Large, WidthClass.XLarge -> 1f  // narrower list on big screens
                else -> 1f                                  // Expanded default
            }
            val detailWeight = when (sizeInfo.widthClass) {
                WidthClass.Large, WidthClass.XLarge -> 3f
                else -> 2f  // Expanded
            }
            LargeScreenPodcastPage(
                searchQuery = searchQuery,
                onQueryChange = { viewModel.setSearchQuery(it) },
                filteredEpisodes = filteredEpisodes,
                isLoading = isLoading,
                lastError = lastError,
                onRetry = { viewModel.refresh {} },
                onEpisodeSelected = { viewModel.setSelectedEpisode(it) },
                selectedEpisode = currentSelected,
                listWeight = listWeight,
                detailWeight = detailWeight,
                isObscured = isObscured,
                listState = episodeListState,
                searchBarSlot = {
                    sharedSearchBar(
                        PodcastSearchParams(
                            query = searchQuery,
                            useCompactNav = false,
                            canRestoreFocus = !isSearchObscured,
                            onQueryChange = { viewModel.setSearchQuery(it) },
                        )
                    )
                },
                playerSlot = { ep ->
                    sharedPlayer(
                        PodcastPlayerParams(
                            url = ep.videoUrl,
                            isObscured = isObscured,
                            isPlaying = isCurrentPlaying,
                            isPausedByUser = isPausedByUser,
                            onPlayingChange = { playing ->
                                viewModel.setPlayingEpisodeId(if (playing) ep.id else null)
                            },
                            onPausedByUserChange = { paused ->
                                viewModel.setPausedByUser(paused)
                            },
                            getSavedSeconds = { videoId -> viewModel.getPlaybackPosition(videoId) },
                            onPlaybackPositionChange = { videoId, sec ->
                                viewModel.updatePlaybackPosition(videoId, sec)
                            },
                        )
                    )
                },
            )
        }
    }

    WdwPullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            viewModel.refresh {}
        },
        enabled = isTouchDevice,
        modifier = Modifier.fillMaxSize()
    ) { podcastContent() }


}

@Composable
fun LargeScreenPodcastPage(
    searchQuery: String,
    onQueryChange: (String) -> Unit,
    filteredEpisodes: List<Episode>?,
    isLoading: Boolean,
    lastError: String?,
    onRetry: () -> Unit,
    onEpisodeSelected: (Episode) -> Unit,
    selectedEpisode: Episode?,
    listWeight: Float = 1f,
    detailWeight: Float = 2f,
    isObscured: Boolean = false,
    listState: LazyListState = rememberWdwLazyListState(),
    searchBarSlot: (@Composable () -> Unit)? = null,
    playerSlot: (@Composable (Episode) -> Unit)? = null,
){
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .weight(listWeight)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (searchBarSlot != null) {
                searchBarSlot()
            } else {
                SearchBar(
                    label = "Search Uncorked Conversations episodes",
                    query = searchQuery,
                    onQueryChange = onQueryChange
                )
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                elevation = CardDefaults.cardElevation(4.dp)
            ) {
                Text(
                    text = "Episodes",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .padding(16.dp)
                        .semantics { heading() }
                )
                Box(modifier = Modifier.fillMaxSize()) {
                    when {
                        isLoading && filteredEpisodes == null -> {
                            ShimmerHost {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(6, key = { "ep_skel_$it" }, contentType = { "ep_skeleton" }) {
                                        PodcastItemSkeleton()
                                    }
                                }
                            }
                        }
                        filteredEpisodes == null && lastError != null -> {
                            OfflineOrErrorState(
                                title = "Couldn't load episodes",
                                subtitle = lastError,
                                onRetry = onRetry,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                        filteredEpisodes.isNullOrEmpty() && searchQuery.isNotBlank() -> {
                            OfflineOrErrorState(
                                title = "No episodes match \"$searchQuery\"",
                                subtitle = "Try a different title, guest, or keyword.",
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                        filteredEpisodes.isNullOrEmpty() -> {
                            ComingSoonPlaceholder(
                                title = "Uncorked Conversations",
                                subtitle = "Our podcast episodes are coming soon! Stay tuned."
                            )
                        }
                        else -> {
                            LazyColumn(
                                state          = listState,
                                cacheWindow    = WdwListCacheWindow,
                                modifier       = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 120.dp)
                            ) {
                                items(
                                    items = filteredEpisodes,
                                    key = { it.id },
                                    contentType = { "episode_item" },
                                ) { episode ->
                                    ScrollReveal(itemKey = "ep_${episode.id}") {
                                        EpisodeListItem(
                                            episode = episode,
                                            isSelected = selectedEpisode != null && episode.id == selectedEpisode.id,
                                            onClick = { onEpisodeSelected(episode) }
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                }
                            }
                            VerticalScrollbar(
                                adapter  = rememberScrollbarAdapter(listState),
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .fillMaxHeight()
                                    .padding(end = 2.dp),
                                style    = wdwScrollbarStyle()
                            )
                        }
                    }
                }
            }

        }

        Column(
            modifier = Modifier
                .weight(detailWeight)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Card(
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxSize(),
                elevation = CardDefaults.cardElevation(4.dp),
            ) {
                if (selectedEpisode == null) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Select an episode to see the details and watch",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    }
                } else {
                    EpisodeVideoDetail(
                        episode = selectedEpisode,
                        isObscured = isObscured,
                        playerSlot = playerSlot,
                    )
                }
            }
        }
    }
}

@Composable
fun EpisodeListItem(
    episode: Episode,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue  = if (isSelected) Color(0xFFFF7F33)
            .copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface,
        animationSpec = tween(durationMillis = 250),
        label        = "episodeSelection"
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = bgColor),
        modifier = Modifier
            .fillMaxWidth()
            .hoverScale()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.DarkGray)
            ) {
                WdwAsyncImage(
                    url = episode.guestPictureUrl,
                    contentDescription = "Guest ${episode.guestName}'s Picture",
                    decodeWidthPx = 240,
                    decodeHeightPx = 240,
                    cacheTag = "guest240",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Guest: ${episode.guestName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = episode.date,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                )
            }
        }
    }
}

@Composable
fun EpisodeVideoDetail(
    episode: Episode,
    isObscured: Boolean = false,
    playerSlot: (@Composable (Episode) -> Unit)? = null,
) {
    // Right panel is dedicated to the video on large screens.
    // Episode title / guest info are shown in the left list — no need to repeat them here.
    Box(modifier = Modifier.fillMaxSize()) {
        if (playerSlot != null) {
            playerSlot(episode)
        } else {
            KmpYoutubeVideoPlayer(
                url = episode.videoUrl,
                isObscured = isObscured,
            )
        }
    }
}


@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun KmpYoutubeVideoPlayer(
    url: String,
    isObscured: Boolean = false,
    isPlayingOverride: Boolean? = null,
    isPausedByUserOverride: Boolean? = null,
    onPlayingChange: ((Boolean) -> Unit)? = null,
    onPausedByUserChange: ((Boolean) -> Unit)? = null,
    initialStartSeconds: Int = 0,
    getSavedSeconds: ((String) -> Int)? = null,
    onPlaybackPositionChange: ((videoId: String, seconds: Int) -> Unit)? = null,
) {
    val videoId = remember(url) { extractYouTubeVideoId(url) }
    var localIsPlaying by remember(videoId) { mutableStateOf(false) }
    var localIsPausedByUser by remember(videoId) { mutableStateOf(false) }
    val isPlaying = isPlayingOverride ?: localIsPlaying
    val isPausedByUser = isPausedByUserOverride ?: localIsPausedByUser
    var isIframeReady by remember(videoId) { mutableStateOf(false) }
    var iframeEl by remember(videoId) { mutableStateOf<HTMLIFrameElement?>(null) }
    var trackingHandle by remember(videoId) { mutableStateOf<JsAny?>(null) }

    val latestIsObscured by rememberUpdatedState(isObscured)
    val latestIsPausedByUser by rememberUpdatedState(isPausedByUser)
    val latestOnPausedByUserChange by rememberUpdatedState(onPausedByUserChange)
    val latestGetSavedSeconds by rememberUpdatedState(getSavedSeconds)
    val latestOnPlaybackPositionChange by rememberUpdatedState(onPlaybackPositionChange)

    // Pause and hide the native DOM iframe via CSS whenever a Compose modal/drawer
    // opens above it so overlays never render behind the HTML interop layer while
    // preserving playback state and timestamp when the overlay closes.
    LaunchedEffect(isObscured, iframeEl) {
        val iframe = iframeEl ?: return@LaunchedEffect
        jsSetYoutubeObscured(iframe, isObscured)
    }

    // Snapshot saved playback timestamp & autoplay ONLY when videoId or isPlaying changes
    // (never on per-second updates) so embedUrl stays stable and never triggers reload loops.
    val mountStartSeconds = remember(videoId, isPlaying) {
        if (isPlaying && videoId.isNotEmpty()) {
            (latestGetSavedSeconds?.invoke(videoId) ?: initialStartSeconds).coerceAtLeast(0)
        } else {
            0
        }
    }
    val mountAutoplay = remember(videoId, isPlaying) {
        if (isPlaying && !latestIsPausedByUser && !latestIsObscured) 1 else 0
    }

    // Track YouTube currentTime & pause/end state via postMessage and resume cleanly
    // whenever movableContentOf reparents the iframe across 840dp.
    DisposableEffect(videoId, iframeEl) {
        val iframe = iframeEl
        if (iframe == null || videoId.isEmpty()) {
            return@DisposableEffect onDispose {}
        }
        val handle = jsAttachYoutubeTracking(
            iframe = iframe,
            initialSec = mountStartSeconds,
            onReadyLoad = {
                isIframeReady = true
                if (latestIsObscured) {
                    jsSetYoutubeObscured(iframe, true)
                }
            },
            onTimeUpdate = { seconds ->
                latestOnPlaybackPositionChange?.invoke(videoId, seconds)
            },
            getSavedSec = {
                (latestGetSavedSeconds?.invoke(videoId) ?: initialStartSeconds).coerceAtLeast(0)
            },
            isObscuredNow = { latestIsObscured },
            isPausedByUserNow = { latestIsPausedByUser },
            onUserPauseStateChange = { paused ->
                if (latestOnPausedByUserChange != null) {
                    latestOnPausedByUserChange?.invoke(paused)
                } else {
                    localIsPausedByUser = paused
                }
            },
        )
        trackingHandle = handle
        onDispose {
            jsDisposeYoutubeTracking(handle)
            if (trackingHandle === handle) {
                trackingHandle = null
            }
        }
    }

    // 4s safety fallback to dismiss the loading spinner if iframe onload is blocked.
    LaunchedEffect(videoId, isPlaying) {
        if (isPlaying && !isIframeReady) {
            delay(4000L)
            isIframeReady = true
        }
    }

    if (videoId.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "No video available", color = Color.White)
        }
        return
    }

    val embedUrl = remember(videoId, mountStartSeconds, mountAutoplay) {
        buildString {
            append("https://www.youtube-nocookie.com/embed/")
            append(videoId)
            append("?autoplay=")
            append(mountAutoplay)
            append("&rel=0&modestbranding=1&enablejsapi=1")
            val origin = jsEncodedOrigin()
            if (origin.isNotEmpty()) {
                append("&origin=")
                append(origin)
            }
            if (mountStartSeconds > 0) {
                append("&start=")
                append(mountStartSeconds)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        // Keep thumbnail rendered behind the facade / loading / obscured iframe (no black flash)
        WdwAsyncImage(
            url = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            contentDescription = when {
                isPlaying && !isIframeReady -> "Loading video"
                isPlaying -> "Playing video"
                else -> "Video thumbnail — tap to play"
            },
            decodeWidthPx = 640,
            decodeHeightPx = 360,
            cacheTag = "yt640",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        if (!isPlaying) {
            // Lightweight YouTube Thumbnail Facade — defers iframe + YouTube JS until click.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable(enabled = !isObscured) {
                        if (onPlayingChange != null) {
                            onPlayingChange(true)
                        } else {
                            localIsPlaying = true
                        }
                        isIframeReady = false
                    },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFFF7F33),
                        shadowElevation = 8.dp,
                        modifier = Modifier.size(72.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Play episode",
                                tint = Color.White,
                                modifier = Modifier.size(40.dp),
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                    ) {
                        Text(
                            text = "Watch on YouTube",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        } else {
            if (!isIframeReady && !isObscured) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = Color(0xFFFF7F33),
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
            HtmlElementView(
                modifier = Modifier.fillMaxSize(),
                factory = {
                    (document.createElement("iframe") as HTMLIFrameElement).apply {
                        src = embedUrl
                        setAttribute("frameborder", "0")
                        setAttribute("allowfullscreen", "true")
                        setAttribute(
                            "allow",
                            "accelerometer; autoplay; clipboard-write; encrypted-media; " +
                                "gyroscope; picture-in-picture; web-share"
                        )
                        style.width = "100%"
                        style.height = "100%"
                        style.border = "none"
                        style.borderRadius = "8px"
                        style.backgroundColor = "transparent"
                        jsSetYoutubeObscured(this, isObscured)
                        onload = {
                            isIframeReady = true
                        }
                    }.also { iframeEl = it }
                },
                update = { iframe ->
                    iframeEl = iframe
                    if (iframe.src != embedUrl) {
                        isIframeReady = false
                        iframe.src = embedUrl
                    }
                    jsSetYoutubeObscured(iframe, isObscured)
                },
                onRelease = { iframe ->
                    jsDisposeYoutubeTracking(trackingHandle)
                    trackingHandle = null
                    if (iframeEl === iframe) iframeEl = null
                    iframe.onload = null
                    iframe.src = "about:blank"
                },
            )
        }
    }
}

fun extractYouTubeVideoId(url: String): String {
    val trimmed = url.trim()
    if (!trimmed.contains("youtube.com", ignoreCase = true) &&
        !trimmed.contains("youtu.be", ignoreCase = true)
    ) {
        return ""
    }

    // Short share URL: https://youtu.be/<id>
    val shortMatch = YT_SHORT_PATTERN.find(trimmed)
    if (shortMatch != null) return shortMatch.groupValues[1]

    // Path-based formats: /shorts/<id>, /embed/<id>, /live/<id>
    val pathMatch = YT_PATH_PATTERN.find(trimmed)
    if (pathMatch != null) return pathMatch.groupValues[1]

    // Standard watch URL query parameter: ?v=<id> or &v=<id>
    val queryStart = trimmed.indexOf('?')
    if (queryStart == -1) return ""

    val queryString = trimmed.substring(queryStart + 1).substringBefore('#')
    for (param in queryString.split('&')) {
        val parts = param.split('=', limit = 2)
        if (parts.size == 2 && parts[0] == "v") {
            val candidate = parts[1].trim()
            if (YT_ID_PATTERN.matches(candidate)) return candidate
        }
    }

    return ""
}

@Composable
fun CompactPodcastsScreen(
    episodes: List<Episode>?,
    isLoading: Boolean,
    lastError: String?,
    onRetry: () -> Unit,
    selectedEpisode: Episode?,
    searchQuery: String,
    onSelectedEpisodeChange: (Episode) -> Unit,
    onDismissRequest: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    isObscured: Boolean = false,
    listState: LazyListState = rememberWdwLazyListState(),
    descriptionScrollState: ScrollState = rememberScrollState(),
    searchBarSlot: (@Composable () -> Unit)? = null,
    playerSlot: (@Composable (Episode) -> Unit)? = null,
) {

    Column(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
    ) {

        if (searchBarSlot != null) {
            searchBarSlot()
        } else {
            SearchBar(
                label = "Search Uncorked Conversations episodes",
                query = searchQuery,
                onQueryChange = onSearchQueryChange
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
        ) {
            when {
                isLoading && episodes == null -> {
                    ShimmerHost {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(5, key = { "ep_compact_skel_$it" }, contentType = { "ep_skeleton" }) {
                                PodcastItemSkeleton()
                            }
                        }
                    }
                }
                episodes == null && lastError != null -> {
                    OfflineOrErrorState(
                        title = "Couldn't load episodes",
                        subtitle = lastError,
                        onRetry = onRetry,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                episodes.isNullOrEmpty() && searchQuery.isNotBlank() -> {
                    OfflineOrErrorState(
                        title = "No episodes match \"$searchQuery\"",
                        subtitle = "Try a different title, guest, or keyword.",
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                episodes.isNullOrEmpty() -> {
                    ComingSoonPlaceholder(
                        title = "Uncorked Conversations",
                        subtitle = "Our podcast episodes are coming soon! Stay tuned."
                    )
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        cacheWindow = WdwListCacheWindow,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 120.dp)
                    ) {
                        itemsIndexed(
                            items = episodes,
                            key = { _, ep -> ep.id },
                            contentType = { _, _ -> "episode_card" },
                        ) { index, episode ->
                            GridItemReveal(index = index, itemKey = "ep_${episode.id}") {
                                EpisodeCard(
                                    episode = episode,
                                    onClick = { onSelectedEpisodeChange(episode) }
                                )
                            }
                        }
                    }

                    VerticalScrollbar(
                        adapter  = rememberScrollbarAdapter(listState),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(end = 2.dp),
                        style    = wdwScrollbarStyle()
                    )
                }
            }

            if (selectedEpisode != null) {
                EpisodeVideoPopup(
                    episode = selectedEpisode,
                    onDismissRequest = { onDismissRequest() },
                    isObscured = isObscured,
                    descriptionScrollState = descriptionScrollState,
                    playerSlot = playerSlot,
                )
            }
        }
    }
}

@Composable
fun EpisodeCard(episode: Episode, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .hoverScale()
            .clickable(onClick = onClick)
            .wrapContentSize(),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp)
        ) {
            WdwAsyncImage(
                url = episode.guestPictureUrl,
                contentDescription = "${episode.guestName}'s Picture",
                decodeWidthPx = 240,
                decodeHeightPx = 240,
                cacheTag = "guest240",
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop,
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = episode.description,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = episode.date,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }
    }
}

@Composable
fun EpisodeVideoPopup(
    episode: Episode,
    onDismissRequest: () -> Unit,
    isObscured: Boolean = false,
    descriptionScrollState: ScrollState = rememberScrollState(),
    playerSlot: (@Composable (Episode) -> Unit)? = null,
) {
    // Plain Box (never BoxWithConstraints/SubcomposeLayout) so sharedPlayer movableContentOf
    // transfers seamlessly across the 840dp Medium <-> Expanded breakpoint without tearing
    // down and recreating KmpYoutubeVideoPlayer or its DOM iframe.
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val maxPopupHeight = remember(windowInfo.containerSize.height, density) {
        with(density) { (windowInfo.containerSize.height.toDp() * 0.88f).coerceAtLeast(280.dp) }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(onClick = onDismissRequest)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.9f)
                .heightIn(max = maxPopupHeight)
                .padding(16.dp)
                // Consume clicks so tapping inside the popup
                // does not propagate to the scrim and dismiss.
                .clickable(
                    indication = null,
                    interactionSource = remember {
                        androidx.compose.foundation.interaction.MutableInteractionSource()
                    }
                ) { /* intentionally empty — swallows the event */ }
        ) {
            EpisodeVideoContent(
                episode = episode,
                onCloseClick = onDismissRequest,
                isObscured = isObscured,
                descriptionScrollState = descriptionScrollState,
                playerSlot = playerSlot,
            )
        }
    }
}

@Composable
fun EpisodeVideoContent(
    episode: Episode,
    onCloseClick: () -> Unit,
    isObscured: Boolean = false,
    descriptionScrollState: ScrollState = rememberScrollState(),
    playerSlot: (@Composable (Episode) -> Unit)? = null,
) {
    // Keep the header and 16:9 YouTube player pinned inside the popup while
    // scrolling ONLY the description below so the DOM iframe can never scroll
    // outside the popup over top/bottom navigation bars.
    SelectionContainer {
    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.Top
    ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )
                DisableSelection {
                    IconButton(onClick = onCloseClick) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            DisableSelection {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                ) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (playerSlot != null) {
                            playerSlot(episode)
                        } else {
                            KmpYoutubeVideoPlayer(
                                url = episode.videoUrl,
                                isObscured = isObscured,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(descriptionScrollState)
            ) {
                Text(
                    text = episode.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
