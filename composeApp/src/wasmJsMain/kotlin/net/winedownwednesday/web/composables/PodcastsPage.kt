package net.winedownwednesday.web.composables

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.winedownwednesday.web.data.Episode
import net.winedownwednesday.web.hideYouTubePlayer
import net.winedownwednesday.web.showYouTubePlayer
import net.winedownwednesday.web.updateYouTubePlayerPosition
import net.winedownwednesday.web.viewmodels.PodcastsPageViewModel
import net.winedownwednesday.web.viewmodels.matchesQuery
import org.koin.compose.koinInject


private val YT_ID_PATTERN = Regex("^[A-Za-z0-9_-]{11}$")
private val YT_SHORT_PATTERN = Regex("""youtu\.be/([A-Za-z0-9_-]{11})""", RegexOption.IGNORE_CASE)
private val YT_PATH_PATTERN = Regex("""/(?:shorts|embed|live)/([A-Za-z0-9_-]{11})""", RegexOption.IGNORE_CASE)

@Composable
fun PodcastsPage(
    sizeInfo: WindowSizeInfo,
    isObscured: Boolean = false,
) {
    val viewModel: PodcastsPageViewModel = koinInject()
    val episodes by viewModel.episodes.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val lastError by viewModel.lastError.collectAsStateWithLifecycle()
    val sortedEpisodes = remember(episodes) {
        episodes?.sortedByDescending { it.date }
    }
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val filteredEpisodes = remember (sortedEpisodes, searchQuery){
        sortedEpisodes?.filter { it.matchesQuery(searchQuery) }
    }
    val selectedEpisode = viewModel.selectedEpisode.collectAsStateWithLifecycle()
    val pendingPodcastId by viewModel.pendingPodcastId.collectAsStateWithLifecycle()

    // Deep-link: auto-select episode by ID
    LaunchedEffect(episodes, pendingPodcastId) {
        val id = pendingPodcastId ?: return@LaunchedEffect
        val match = episodes?.firstOrNull { it.id == id }
        if (match != null) {
            viewModel.setSelectedEpisode(match)
            viewModel.clearPendingPodcastId()
        }
    }

    // URL sync for selected episode (uses replaceState & section guard)
    DisposableEffect(selectedEpisode.value?.id) {
        val ep = selectedEpisode.value
        if (ep != null) {
            kotlinx.browser.window.history.replaceState(
                null?.toJsString(), "", "#podcasts?podcastId=${ep.id}"
            )
        }
        onDispose {
            val cur = kotlinx.browser.window.location.hash
            if (selectedEpisode.value == null &&
                (cur == "#podcasts" || cur.startsWith("#podcasts?"))
            ) {
                kotlinx.browser.window.history.replaceState(
                    null?.toJsString(), "", "#podcasts"
                )
            }
        }
    }

    val isTouchDevice = LocalIsTouchDevice.current
    var isRefreshing by remember { mutableStateOf(false) }

    val podcastContent: @Composable () -> Unit = {
        if (sizeInfo.useCompactNav) {
            // Compact + Medium → stacked card list
            CompactPodcastsScreen(
                episodes = filteredEpisodes,
                isLoading = isLoading,
                lastError = lastError,
                onRetry = { viewModel.refresh {} },
                selectedEpisode = selectedEpisode.value,
                searchQuery = searchQuery,
                onSelectedEpisodeChange = { viewModel.setSelectedEpisode(it) },
                onDismissRequest = { viewModel.clearSelectedEpisode() },
                onSearchQueryChange = { viewModel.setSearchQuery(it) },
                isObscured = isObscured,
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
                selectedEpisode = selectedEpisode.value,
                listWeight = listWeight,
                detailWeight = detailWeight,
                isObscured = isObscured,
            )
        }
    }

    if (isTouchDevice) {
        WdwPullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                isRefreshing = true
                viewModel.refresh { isRefreshing = false }
            },
            modifier = Modifier.fillMaxSize()
        ) { podcastContent() }
    } else {
        podcastContent()
    }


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
            SearchBar(
                label = "Search Uncorked Conversations episodes",
                query = searchQuery,
                onQueryChange = onQueryChange
            )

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
                val episodeListState = rememberWdwLazyListState()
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
                                state          = episodeListState,
                                modifier       = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 120.dp)
                            ) {
                                items(
                                    items = filteredEpisodes,
                                    key = { it.id },
                                    contentType = { "episode_item" },
                                ) { episode ->
                                    ScrollReveal(itemKey = "ep_desk_${episode.id}") {
                                        EpisodeListItem(
                                            episode = episode,
                                            isSelected = selectedEpisode != null && episode == selectedEpisode,
                                            onClick = { onEpisodeSelected(episode) }
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                }
                            }
                            VerticalScrollbar(
                                adapter  = rememberScrollbarAdapter(episodeListState),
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
) {
    // Right panel is dedicated to the video on large screens.
    // Episode title / guest info are shown in the left list — no need to repeat them here.
    Box(modifier = Modifier.fillMaxSize()) {
        KmpYoutubeVideoPlayer(
            url = episode.videoUrl,
            isObscured = isObscured,
        )
    }
}


@Composable
fun KmpYoutubeVideoPlayer(
    url: String,
    isObscured: Boolean = false,
) {
    val videoId  = remember(url) { extractYouTubeVideoId(url) }
    val density  = LocalDensity.current.density
    var isPlaying by remember(videoId) { mutableStateOf(false) }
    var isIframeReady by remember(videoId) { mutableStateOf(false) }
    // Track which videoId the bridge is currently showing so we can
    // call updatePosition on layout changes instead of recreating the iframe.
    val shownId  = remember { mutableStateOf("") }

    // Remember the latest CSS-pixel layout bounds even before Play is tapped so
    // the click handler can call showYouTubePlayer() synchronously inside the
    // browser user-gesture event stack (required for Safari/iOS autoplay).
    var lastLeft by remember { mutableFloatStateOf(0f) }
    var lastTop by remember { mutableFloatStateOf(0f) }
    var lastWidth by remember { mutableFloatStateOf(0f) }
    var lastHeight by remember { mutableFloatStateOf(0f) }
    var hasBounds by remember { mutableStateOf(false) }

    // Always hide when this composable LEAVES the composition entirely
    // (e.g. navigating away from Podcasts). Without this, the iframe stays
    // visible at its last position and overlaps other pages (like the footer).
    DisposableEffect(Unit) {
        onDispose { hideYouTubePlayer() }
    }

    // Also hide+reset when the video ID changes (switching episodes)
    DisposableEffect(videoId) {
        onDispose {
            hideYouTubePlayer()
            shownId.value = ""
            isIframeReady = false
        }
    }

    // Hide the native DOM iframe whenever a Compose modal/drawer opens above it
    // so dialogs and drawers never render behind the iframe.
    LaunchedEffect(isObscured) {
        if (isObscured && (isPlaying || shownId.value.isNotEmpty())) {
            hideYouTubePlayer()
            shownId.value = ""
            isPlaying = false
            isIframeReady = false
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

    // Unified container: keeps the thumbnail rendered underneath while the
    // YouTube iframe loads (no black flash) and tracks layout bounds at all
    // times so Play invokes showYouTubePlayer() inside the click gesture.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onGloballyPositioned { coordinates ->
                val loc = coordinates.positionInWindow()
                val sz  = coordinates.size
                val bounds = coordinates.boundsInWindow()
                val l = loc.x             / density
                val t = loc.y             / density
                val w = sz.width.toFloat()  / density
                val h = sz.height.toFloat() / density
                lastLeft = l
                lastTop = t
                lastWidth = w
                lastHeight = h
                hasBounds = w > 1f && h > 1f

                val clippedOut = bounds.width <= 1f || bounds.height <= 1f ||
                    (sz.height > 0 && bounds.height < sz.height * 0.6f) ||
                    (sz.width > 0 && bounds.width < sz.width * 0.6f)

                if (isPlaying && !isObscured) {
                    if (clippedOut) {
                        if (shownId.value == videoId) {
                            updateYouTubePlayerPosition(0f, 0f, 0f, 0f)
                        }
                    } else if (shownId.value != videoId && hasBounds) {
                        val targetVideoId = videoId
                        isIframeReady = false
                        shownId.value = targetVideoId
                        showYouTubePlayer(
                            videoId = targetVideoId,
                            left = l,
                            top = t,
                            width = w,
                            height = h,
                            onReady = {
                                if (shownId.value == targetVideoId) {
                                    isIframeReady = true
                                }
                            },
                        )
                    } else if (shownId.value == videoId) {
                        updateYouTubePlayerPosition(l, t, w, h)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Keep thumbnail rendered behind the loading/playing iframe area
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
            // Lightweight YouTube Thumbnail Facade — defers iframe + ~800 KB YouTube player JS
            // until the user explicitly taps Play.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable(enabled = !isObscured) {
                        isPlaying = true
                        isIframeReady = false
                        if (hasBounds && shownId.value != videoId) {
                            val targetVideoId = videoId
                            shownId.value = targetVideoId
                            showYouTubePlayer(
                                videoId = targetVideoId,
                                left = lastLeft,
                                top = lastTop,
                                width = lastWidth,
                                height = lastHeight,
                                onReady = {
                                    if (shownId.value == targetVideoId) {
                                        isIframeReady = true
                                    }
                                },
                            )
                        }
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
            // Subtle dark scrim behind the DOM iframe; only animate the spinner
            // until the iframe reports ready (load event or 4s fallback) so we
            // don't drive hidden 60 fps Skiko redraws underneath active playback.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) {
                if (!isIframeReady) {
                    CircularProgressIndicator(
                        color = Color(0xFFFF7F33),
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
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
) {

    Column(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
    ) {

        SearchBar(
            label = "Search Uncorked Conversations episodes",
            query = searchQuery,
            onQueryChange = onSearchQueryChange
        )

        val compactListState = rememberWdwLazyListState()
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
                        state = compactListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 120.dp)
                    ) {
                        itemsIndexed(
                            items = episodes,
                            key = { _, ep -> ep.id },
                            contentType = { _, _ -> "episode_card" },
                        ) { index, episode ->
                            GridItemReveal(index = index, itemKey = "ep_mob_${episode.id}") {
                                EpisodeCard(
                                    episode = episode,
                                    onClick = { onSelectedEpisodeChange(episode) }
                                )
                            }
                        }
                    }

                    VerticalScrollbar(
                        adapter  = rememberScrollbarAdapter(compactListState),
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
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(onClick = onDismissRequest)
    ) {
        val maxPopupHeight = (maxHeight * 0.88f).coerceAtLeast(280.dp)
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
            )
        }
    }
}

@Composable
fun EpisodeVideoContent(
    episode: Episode,
    onCloseClick: () -> Unit,
    isObscured: Boolean = false,
) {
    // Keep the header and 16:9 YouTube player pinned inside the popup while
    // scrolling ONLY the description below so the DOM iframe can never scroll
    // outside the popup over top/bottom navigation bars.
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
                IconButton(onClick = onCloseClick) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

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
                    KmpYoutubeVideoPlayer(
                        url = episode.videoUrl,
                        isObscured = isObscured,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = episode.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
}
