package net.winedownwednesday.web.composables

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Grid
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CardDefaults.cardElevation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.size.Scale
import kotlinx.coroutines.delay
import kotlin.time.Clock
import net.winedownwednesday.web.utils.WdwDateClock
import net.winedownwednesday.web.data.Event
import net.winedownwednesday.web.data.Member
import net.winedownwednesday.web.data.Wine
import net.winedownwednesday.web.ui.icons.WdwIcons
import net.winedownwednesday.web.utils.toEventDisplayDate
import net.winedownwednesday.web.viewmodels.HomePageViewModel
import org.koin.compose.koinInject
import kotlin.math.abs


@JsFun(
    """() => {
    try { return Boolean(window.__wdwHtmlHeroPlayed); } catch (_) { return false; }
}"""
)
private external fun jsHtmlHeroAlreadyPlayed(): Boolean

@Composable
private fun homeCardElevation() = cardElevation(
    defaultElevation = if (LocalIsDarkTheme.current) 0.dp else 2.dp
)

@Composable
private fun homeCardBorder(isAccent: Boolean = false): BorderStroke {
    val isDark = LocalIsDarkTheme.current
    return if (isAccent) {
        BorderStroke(1.5.dp, WdwOrange.copy(alpha = if (isDark) 0.55f else 0.65f))
    } else {
        BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDark) 0.12f else 0.08f)
        )
    }
}

private val HOME_WHITESPACE_REGEX = Regex("\\s+")
private val BIRTHDAY_MONTH_NAMES_LOWER = mapOf(
    "january" to 1, "jan" to 1,
    "february" to 2, "feb" to 2,
    "march" to 3, "mar" to 3,
    "april" to 4, "apr" to 4,
    "may" to 5,
    "june" to 6, "jun" to 6,
    "july" to 7, "jul" to 7,
    "august" to 8, "aug" to 8,
    "september" to 9, "sep" to 9, "sept" to 9,
    "october" to 10, "oct" to 10,
    "november" to 11, "nov" to 11,
    "december" to 12, "dec" to 12,
)
private val BIRTHDAY_FULL_MONTH_NAMES = listOf(
    "January", "February", "March", "April",
    "May", "June", "July", "August",
    "September", "October", "November", "December",
)

@Composable
fun HomePage(
    sizeInfo: WindowSizeInfo,
    isLoggedIn: Boolean = false,
    onJoinClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val viewModel: HomePageViewModel = koinInject()
    val upcomingEvents by viewModel.upcomingEvents.collectAsStateWithLifecycle()
    val featuredWines by viewModel.featuredWines.collectAsStateWithLifecycle()
    val highlightedMembers by viewModel.highlightedMembers.collectAsStateWithLifecycle()
    val eventsLoaded by viewModel.eventsLoaded.collectAsStateWithLifecycle()
    val winesLoaded by viewModel.winesLoaded.collectAsStateWithLifecycle()
    val spotlightLoaded by viewModel.spotlightLoaded.collectAsStateWithLifecycle()
    val campaignName by viewModel.campaignName.collectAsStateWithLifecycle()
    val campaignDescription by viewModel.campaignDescription.collectAsStateWithLifecycle()
    val lastError by viewModel.lastError.collectAsStateWithLifecycle()
    val selectedEvent by viewModel.selectedEvent.collectAsStateWithLifecycle()
    val selectedWine by viewModel.selectedWine.collectAsStateWithLifecycle()
    val selectedSpotlightMember by viewModel.selectedSpotlightMember.collectAsStateWithLifecycle()
    val eventCarouselIndex by viewModel.eventCarouselIndex.collectAsStateWithLifecycle()
    val wineCarouselIndex by viewModel.wineCarouselIndex.collectAsStateWithLifecycle()
    val spotlightCarouselIndex by viewModel.spotlightCarouselIndex.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isManualRefreshing.collectAsStateWithLifecycle()

    val verticalPadding = when (sizeInfo.widthClass) {
        WidthClass.Compact  -> 20.dp
        WidthClass.Medium   -> 30.dp
        else                -> 50.dp
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        val homeListState = rememberWdwLazyListState()
        val isTouchDevice = LocalIsTouchDevice.current

        val content: @Composable () -> Unit = {
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                state = homeListState,
                cacheWindow = WdwListCacheWindow,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 120.dp)
            ) {
            item(key = "home_hero", contentType = "hero") {
                val fullTitle = "Welcome to the Wine Down Wednesday Social Club"
                val skipHeroIntro = remember {
                    viewModel.hasPlayedHeroIntro ||
                        jsHtmlHeroAlreadyPlayed() ||
                        isReducedMotionPreferred()
                }
                // Zero-recomposition, zero-saveLayer draw-phase progressive clip reveal
                // when navigating in-app to Home; on cold boot the HTML App-Shell already
                // played the GPU-composited reveal so Frame 1 paints crisply at full width.
                val revealFraction = remember {
                    Animatable(if (skipHeroIntro) 1f else 0f)
                }
                LaunchedEffect(Unit) {
                    if (skipHeroIntro) {
                        viewModel.hasPlayedHeroIntro = true
                        return@LaunchedEffect
                    }
                    revealFraction.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 420, easing = EaseOut),
                    )
                    viewModel.hasPlayedHeroIntro = true
                }
                DisposableEffect(Unit) {
                    onDispose {
                        viewModel.hasPlayedHeroIntro = true
                    }
                }
                val playfair = displayFontFamily()
                val titleRevealModifier = if (skipHeroIntro) {
                    Modifier.semantics { heading() }
                } else {
                    Modifier
                        .semantics { heading() }
                        .drawWithContent {
                            val frac = revealFraction.value
                            if (frac >= 0.999f) {
                                drawContent()
                            } else {
                                clipRect(right = size.width * frac) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                        }
                }
                SelectionContainer {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = fullTitle,
                            fontSize = 30.sp,
                            lineHeight = 1.22.em,
                            autoSize = TextAutoSize.StepBased(
                                minFontSize = 20.sp,
                                maxFontSize = 34.sp,
                            ),
                            maxLines = if (sizeInfo.widthClass == WidthClass.Compact) 3 else 2,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            fontFamily = playfair,
                            textAlign = TextAlign.Center,
                            minLines = if (sizeInfo.widthClass == WidthClass.Compact) 2 else 1,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = titleRevealModifier
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Connecting wine enthusiasts from around Atlanta and the world.",
                            fontSize = 16.sp,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                        )
                        if (!isLoggedIn) {
                            DisableSelection {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Button(
                                        onClick = onJoinClick,
                                        shape = RoundedCornerShape(50),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFFFF7F33)
                                        ),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                            horizontal = 20.dp, vertical = 8.dp
                                        )
                                    ) {
                                        Text(
                                            text = "Become a Member  >>",
                                            fontSize = 13.sp,
                                            color = Color.White,
                                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Already a member? Sign in",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                                        modifier = Modifier.clickable { onJoinClick() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item(key = "home_spacer", contentType = "spacer") {
                Spacer(modifier = Modifier.height(verticalPadding))
            }
            item(key = "home_cards", contentType = "cards") {
                val useThreeColumns = sizeInfo.widthClass != WidthClass.Compact &&
                    sizeInfo.widthClass != WidthClass.Medium
                val skipCardReveal = remember {
                    viewModel.hasShownHomeCards ||
                        jsHtmlHeroAlreadyPlayed() ||
                        isReducedMotionPreferred()
                }
                if (skipCardReveal && !viewModel.hasShownHomeCards) {
                    viewModel.hasShownHomeCards = true
                }
                // Static calm placeholders on Home match the HTML App-Shell without compiling
                // an extra Skia LinearGradient shader or running a 60 fps shimmer loop on boot.
                ShimmerHost(active = false) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Grid(
                            config = {
                                if (useThreeColumns) {
                                    column(minmax(0.dp, 1.fr))
                                    column(minmax(0.dp, 1.fr))
                                    column(minmax(0.dp, 1.fr))
                                } else {
                                    column(minmax(0.dp, 1.fr))
                                }
                                gap(row = 16.dp, column = 16.dp)
                            },
                            modifier = when (sizeInfo.widthClass) {
                                WidthClass.Medium -> Modifier.widthIn(max = 560.dp).fillMaxWidth()
                                WidthClass.Compact -> Modifier.fillMaxWidth()
                                else -> Modifier.widthIn(max = 1280.dp).fillMaxWidth()
                            },
                        ) {
                            HomeCardReveal(
                                alreadyRevealed = skipCardReveal,
                                delayMs = 0,
                            ) {
                                AutoScrollingEventDisplay(
                                    events = upcomingEvents,
                                    sizeInfo = sizeInfo,
                                    onEventDetailsClick = { event -> viewModel.selectEvent(event) },
                                    savedIndex = eventCarouselIndex,
                                    onIndexChange = { viewModel.setEventCarouselIndex(it) },
                                    isLoaded = eventsLoaded,
                                    lastError = lastError,
                                    onRetry = { viewModel.refresh {} },
                                )
                            }
                            HomeCardReveal(
                                alreadyRevealed = skipCardReveal,
                                delayMs = 50,
                            ) {
                                AutoScrollingWineListHorizontal(
                                    title = campaignName,
                                    description = campaignDescription,
                                    wines = featuredWines,
                                    sizeInfo = sizeInfo,
                                    onWineDetailsClick = { wine -> viewModel.selectWine(wine) },
                                    savedIndex = wineCarouselIndex,
                                    onIndexChange = { viewModel.setWineCarouselIndex(it) },
                                    isLoaded = winesLoaded,
                                    lastError = lastError,
                                    onRetry = { viewModel.refresh {} },
                                )
                            }
                            HomeCardReveal(
                                alreadyRevealed = skipCardReveal,
                                delayMs = 100,
                                onRevealed = { viewModel.hasShownHomeCards = true },
                            ) {
                                MemberSpotlightCard(
                                    members = highlightedMembers,
                                    sizeInfo = sizeInfo,
                                    savedIndex = spotlightCarouselIndex,
                                    onIndexChange = { viewModel.setSpotlightCarouselIndex(it) },
                                    onMemberDetailsClick = { member ->
                                        viewModel.selectSpotlightMember(member)
                                    },
                                    isLoaded = spotlightLoaded,
                                    lastError = lastError,
                                    onRetry = { viewModel.refresh {} },
                                )
                            }
                        }
                    }
                }
            }
            }
            VerticalScrollbar(
                adapter  = rememberScrollbarAdapter(homeListState),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(end = 2.dp),
                style    = wdwScrollbarStyle()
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
        ) { content() }
    }

    selectedEvent?.let { event ->
        EventDetailsDialog(
            event = event,
            isCompactScreen = sizeInfo.useCompactNav,
            onDismiss = { viewModel.selectEvent(null) }
        )
    }
    selectedWine?.let { wine ->
        WineDetailsDialog(
            wine = wine,
            isCompactScreen = sizeInfo.useCompactNav,
            onDismiss = { viewModel.selectWine(null) }
        )
    }
    selectedSpotlightMember?.let { member ->
        MemberDetailsDialog(
            member = member,
            isCompactScreen = sizeInfo.useCompactNav,
            onDismiss = { viewModel.selectSpotlightMember(null) }
        )
    }
}

@Composable
private fun HomeCardReveal(
    alreadyRevealed: Boolean,
    delayMs: Int = 0,
    onRevealed: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    if (alreadyRevealed) {
        content()
        return
    }
    // Transform-only slide (alpha remains 1f) so Skia never allocates an offscreen
    // saveLayer FBO or compiles duplicate clipped WebGL shaders during entrance.
    val latestOnRevealed by rememberUpdatedState(onRevealed)
    val offsetFraction = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        if (delayMs > 0) delay(delayMs.toLong())
        offsetFraction.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 280, easing = EaseOut),
        )
        latestOnRevealed?.invoke()
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val slideOffsetPx = remember(density) { with(density) { 18.dp.toPx() } }
    Box(
        modifier = Modifier.graphicsLayer {
            translationX = slideOffsetPx * offsetFraction.value
        }
    ) {
        content()
    }
}

internal fun carouselEffectiveIndex(currentIndex: Int, size: Int): Int =
    if (size > 0) currentIndex.mod(size) else 0

internal fun carouselItemOffset(index: Int, target: Int, size: Int): Float {
    if (size <= 0) return 0f
    val distance = (index - target).mod(size)
    return when (distance) {
        0 -> 0f
        1 -> 1f
        size - 1 -> -1f
        else -> 2f
    }
}

@Composable
fun AutoScrollingEventDisplay(
    title: String = "Upcoming Gatherings",
    events: List<Event>,
    onEventDetailsClick: (Event) -> Unit = {},
    currentIndex: Int? = null,
    sizeInfo: WindowSizeInfo,
    isLoaded: Boolean = false,
    lastError: String? = null,
    onRetry: (() -> Unit)? = null,
    savedIndex: Int = 0,
    onIndexChange: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (events.size <= 1) {
        SingleEventOrEmptyHorizontal(
            title = title,
            events = events,
            onEventDetailsClick = onEventDetailsClick,
            sizeInfo = sizeInfo,
            isLoaded = isLoaded,
            lastError = lastError,
            onRetry = onRetry,
            modifier = modifier,
        )
        return
    }
    var localIndex by remember {
        mutableIntStateOf(savedIndex.coerceIn(0, events.lastIndex))
    }
    var isCarouselVisible by remember { mutableStateOf(true) }
    val latestOnIndexChange by rememberUpdatedState(onIndexChange)
    LaunchedEffect(events.size, currentIndex, isCarouselVisible) {
        if (currentIndex != null || !isCarouselVisible) return@LaunchedEffect
        localIndex = localIndex.coerceIn(0, events.lastIndex)
        while (true) {
            delay(5000L)
            localIndex = (localIndex + 1) % events.size
            latestOnIndexChange?.invoke(localIndex)
        }
    }
    val effectiveIndex = currentIndex?.let { carouselEffectiveIndex(it, events.size) }
        ?: localIndex.coerceIn(0, events.lastIndex)
    val cardWidthMod = Modifier.fillMaxWidth()
    val cardHeightMod = when (sizeInfo.widthClass) {
        WidthClass.Compact -> Modifier.heightIn(min = 350.dp)
        WidthClass.Medium  -> Modifier.height(420.dp)
        else               -> Modifier.height(500.dp)
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .then(cardWidthMod)
            .then(cardHeightMod)
            .onVisibilityChanged(minFractionVisible = 0.2f) { visible ->
                isCarouselVisible = visible
            }
            .hoverScale()
            .clickable {
                onEventDetailsClick(events[effectiveIndex])
            },
        elevation = homeCardElevation(),
        border = homeCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Box(modifier = Modifier.fillMaxSize()) {
                AnimatedContent(
                    targetState = effectiveIndex,
                    transitionSpec = {
                        (slideInHorizontally(
                            animationSpec = tween(380, easing = LinearOutSlowInEasing),
                            initialOffsetX = { fullWidth -> fullWidth },
                        ) + fadeIn(tween(260))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(380, easing = LinearOutSlowInEasing),
                                targetOffsetX = { fullWidth -> -fullWidth },
                            ) + fadeOut(tween(220)))
                    },
                    label = "eventCarouselSlide",
                    modifier = Modifier.fillMaxSize(),
                ) { slideIndex ->
                    val event = events[slideIndex.coerceIn(0, events.lastIndex)]
                    HomePageEventCard(
                        event = event,
                        onDetailsClick = { onEventDetailsClick(event) },
                        marqueeEnabled = slideIndex == effectiveIndex,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
fun AutoScrollingWineListHorizontal(
    title: String = "From The Cellar",
    description: String = "",
    wines: List<Wine>,
    onWineDetailsClick: (Wine) -> Unit = {},
    currentIndex: Int? = null,
    sizeInfo: WindowSizeInfo,
    isLoaded: Boolean = false,
    lastError: String? = null,
    onRetry: (() -> Unit)? = null,
    savedIndex: Int = 0,
    onIndexChange: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (wines.size <= 1) {
        SingleWineOrEmptyHorizontal(
            title = title,
            description = description,
            wines = wines,
            onWineDetailsClick = onWineDetailsClick,
            sizeInfo = sizeInfo,
            isLoaded = isLoaded,
            lastError = lastError,
            onRetry = onRetry,
            modifier = modifier,
        )
        return
    }
    var localIndex by remember {
        mutableIntStateOf(savedIndex.coerceIn(0, wines.lastIndex))
    }
    var isCarouselVisible by remember { mutableStateOf(true) }
    val latestOnIndexChange by rememberUpdatedState(onIndexChange)
    LaunchedEffect(wines.size, currentIndex, isCarouselVisible) {
        if (currentIndex != null || !isCarouselVisible) return@LaunchedEffect
        localIndex = localIndex.coerceIn(0, wines.lastIndex)
        while (true) {
            delay(5000L)
            localIndex = (localIndex + 1) % wines.size
            latestOnIndexChange?.invoke(localIndex)
        }
    }
    val effectiveIndex = currentIndex?.let { carouselEffectiveIndex(it, wines.size) }
        ?: localIndex.coerceIn(0, wines.lastIndex)
    val wineCardWidthMod = Modifier.fillMaxWidth()
    val wineCardHeightMod = when (sizeInfo.widthClass) {
        WidthClass.Compact -> Modifier.heightIn(min = 350.dp)
        WidthClass.Medium  -> Modifier.height(420.dp)
        else               -> Modifier.height(500.dp)
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .then(wineCardWidthMod)
            .then(wineCardHeightMod)
            .onVisibilityChanged(minFractionVisible = 0.2f) { visible ->
                isCarouselVisible = visible
            }
            .hoverScale()
            .clickable {
                onWineDetailsClick(wines[effectiveIndex])
            },
        elevation = homeCardElevation(),
        border = homeCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (description.isNotBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Box(modifier = Modifier.fillMaxSize()) {
                AnimatedContent(
                    targetState = effectiveIndex,
                    transitionSpec = {
                        (slideInHorizontally(
                            animationSpec = tween(380, easing = LinearOutSlowInEasing),
                            initialOffsetX = { fullWidth -> fullWidth },
                        ) + fadeIn(tween(260))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(380, easing = LinearOutSlowInEasing),
                                targetOffsetX = { fullWidth -> -fullWidth },
                            ) + fadeOut(tween(220)))
                    },
                    label = "wineCarouselSlide",
                    modifier = Modifier.fillMaxSize(),
                ) { slideIndex ->
                    val wine = wines[slideIndex.coerceIn(0, wines.lastIndex)]
                    Box(modifier = Modifier.fillMaxSize()) {
                        WineCard(
                            wine = wine,
                            onDetailsClick = { onWineDetailsClick(wine) },
                            marqueeEnabled = slideIndex == effectiveIndex,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SingleEventOrEmptyHorizontal(
    title: String,
    events: List<Event>,
    onEventDetailsClick: (Event) -> Unit,
    sizeInfo: WindowSizeInfo,
    isLoaded: Boolean = false,
    lastError: String? = null,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val seWidthMod = Modifier.fillMaxWidth()
    val seHeightMod = when (sizeInfo.widthClass) {
        WidthClass.Compact -> Modifier.heightIn(min = 350.dp)
        WidthClass.Medium  -> Modifier.height(420.dp)
        else               -> Modifier.height(500.dp)
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .then(seWidthMod)
            .then(seHeightMod)
            .hoverScale()
            .then(
                if (events.isNotEmpty()) {
                    Modifier.clickable {
                        onEventDetailsClick(events.first())
                    }
                } else Modifier
            ),
        elevation = homeCardElevation(),
        border = homeCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (events.isEmpty()) {
                if (!isLoaded) {
                    HomeCardSkeleton(isSpotlight = false)
                } else if (lastError != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        OfflineOrErrorState(
                            title = "Couldn't load gatherings",
                            subtitle = lastError,
                            onRetry = onRetry,
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "No Upcoming Gatherings",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Stay tuned for our next gathering!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            } else {
                HomePageEventCard(
                    event = events.first(),
                    onDetailsClick = { onEventDetailsClick(events.first()) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun SingleWineOrEmptyHorizontal(
    title: String,
    description: String,
    wines: List<Wine>,
    onWineDetailsClick: (Wine) -> Unit,
    sizeInfo: WindowSizeInfo,
    isLoaded: Boolean = false,
    lastError: String? = null,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val swWidthMod = Modifier.fillMaxWidth()
    val swHeightMod = when (sizeInfo.widthClass) {
        WidthClass.Compact -> Modifier.heightIn(min = 350.dp)
        WidthClass.Medium  -> Modifier.height(420.dp)
        else               -> Modifier.height(500.dp)
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .then(swWidthMod)
            .then(swHeightMod)
            .hoverScale()
            .then(
                if (wines.isNotEmpty()) {
                    Modifier.clickable {
                        onWineDetailsClick(wines.first())
                    }
                } else Modifier
            ),
        elevation = homeCardElevation(),
        border = homeCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (description.isNotBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (wines.isEmpty()) {
                if (!isLoaded) {
                    HomeCardSkeleton(isSpotlight = false)
                } else if (lastError != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        OfflineOrErrorState(
                            title = "Couldn't load featured wines",
                            subtitle = lastError,
                            onRetry = onRetry,
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "No Featured Wines",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Check back soon for our curated selections!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            } else {
                WineCard(
                    wine = wines.first(),
                    onDetailsClick = { onWineDetailsClick(wines.first()) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun HomePageEventCard(
    event: Event,
    onDetailsClick: () -> Unit = {},
    marqueeEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 250.dp)
            .clip(RoundedCornerShape(12.dp)),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            MarqueeText(
                text = event.name,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                enabled = marqueeEnabled,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(8.dp))
            ) {
                WdwAsyncImage(
                    url = event.imageUrl,
                    contentDescription = null,
                    decodeWidthPx = 800,
                    decodeHeightPx = 450,
                    cacheTag = "card800x450",
                    contentScale = ContentScale.Crop,
                    showShimmerWhileLoading = false,
                    crossfade = false,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Column {
                Text(
                    text = event.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Location: ${event.location}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
                )
                Text(
                    text = "Date: ${event.date.toEventDisplayDate()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
                )
            }

        }
    }
}

@Composable
fun WineCard(
    wine: Wine,
    onDetailsClick: () -> Unit = {},
    marqueeEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 350.dp)
            .clip(RoundedCornerShape(12.dp)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            MarqueeText(
                text = wine.name,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                autoStartDelayMs = 5500,
                enabled = marqueeEnabled,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(8.dp))
            ) {
                WdwAsyncImage(
                    url = wine.imageUrl,
                    contentDescription = null,
                    decodeWidthPx = 800,
                    decodeHeightPx = 450,
                    cacheTag = "wine800x450",
                    contentScale = ContentScale.Crop,
                    showShimmerWhileLoading = false,
                    crossfade = false,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Column {
                Text(
                    text = wine.technicalDetails,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${wine.type} - ${wine.year} - ${wine.country}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
                )
            }

        }
    }
}


@Composable
fun EventDetailsDialog(
    event: Event,
    isCompactScreen: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .padding(16.dp)
                .then(
                    if (!isCompactScreen) Modifier.fillMaxWidth(0.9f)
                    else Modifier.fillMaxWidth()
                ),
            shape = RoundedCornerShape(16.dp),
            elevation = cardElevation(defaultElevation = 16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            val scrollState = rememberScrollState()
            SelectionContainer {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(scrollState)
            ) {
                WdwAsyncImage(
                    url = event.imageUrl,
                    contentDescription = "${event.name} image",
                    decodeWidthPx = 900,
                    decodeHeightPx = 450,
                    cacheTag = "eventDlg900",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = event.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                val displayTime = CalendarUtils.formatEventDisplayTime(
                    date = event.date,
                    time = event.time,
                    timezone = event.timezone
                )
                val dateTimeLabel = if (!displayTime.isNullOrBlank()) {
                    "Date: ${event.date.toEventDisplayDate()} $displayTime"
                } else {
                    "Date: ${event.date.toEventDisplayDate()}"
                }
                Text(
                    text = dateTimeLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Location: ${event.location}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = event.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                event.additionalInfo?.let { info ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = info,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                DisableSelection {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.align(Alignment.End),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Close")
                    }
                }
            }
            }
        }
    }
}

@Composable
fun WineDetailsDialog(wine: Wine, isCompactScreen: Boolean, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .padding(16.dp)
                .then(
                    if (!isCompactScreen) Modifier.fillMaxWidth(0.9f)
                    else Modifier.fillMaxWidth()
                ),
            shape = RoundedCornerShape(16.dp),
            elevation = cardElevation(defaultElevation = 16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            SelectionContainer {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (!wine.imageUrl.isNullOrBlank()) {
                    WdwAsyncImage(
                        url = wine.imageUrl,
                        contentDescription = "${wine.name} image",
                        decodeWidthPx = 700,
                        decodeHeightPx = 700,
                        scale = Scale.FIT,
                        cacheTag = "wineDlg700",
                        placeholderColor = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Fit
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
                Text(
                    text = wine.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${wine.type} - ${wine.year}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Country: ${wine.country}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Region: ${wine.region}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = wine.technicalDetails,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                wine.whyWeLovedIt?.takeIf { it.isNotBlank() }?.let { why ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = why,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                DisableSelection {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.align(Alignment.End),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Close")
                    }
                }
            }
            }
        }
    }
}


@Composable
fun MemberSpotlightCard(
    members: List<Member>,
    sizeInfo: WindowSizeInfo,
    isLoaded: Boolean = true,
    lastError: String? = null,
    onRetry: (() -> Unit)? = null,
    savedIndex: Int = 0,
    onIndexChange: ((Int) -> Unit)? = null,
    onMemberDetailsClick: ((Member) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showDetailsMember by remember { mutableStateOf<Member?>(null) }

    // Auto-scroll carousel index for multiple members (pauses when scrolled off-screen)
    var spotlightIndex by remember {
        mutableIntStateOf(
            if (members.isEmpty()) 0 else savedIndex.coerceIn(0, members.lastIndex)
        )
    }
    var isSpotlightVisible by remember { mutableStateOf(true) }
    val latestOnIndexChange by rememberUpdatedState(onIndexChange)
    LaunchedEffect(members.size, isSpotlightVisible) {
        spotlightIndex = if (members.isEmpty()) 0 else spotlightIndex.coerceIn(0, members.lastIndex)
        if (members.size > 1 && isSpotlightVisible) {
            while (true) {
                delay(5000L)
                spotlightIndex = (spotlightIndex + 1) % members.size
                latestOnIndexChange?.invoke(spotlightIndex)
            }
        }
    }

    val spotlightWidthMod = Modifier.fillMaxWidth()
    val spotlightHeightMod = when (sizeInfo.widthClass) {
        WidthClass.Compact -> Modifier.heightIn(min = 350.dp)
        WidthClass.Medium  -> Modifier.height(420.dp)
        else               -> Modifier.height(500.dp)
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .onVisibilityChanged(minFractionVisible = 0.2f) { visible ->
                isSpotlightVisible = visible
            }
            .hoverScale()
            .then(spotlightWidthMod)
            .then(spotlightHeightMod)
            .then(
                if (members.isNotEmpty()) {
                    Modifier.clickable {
                        val idx = spotlightIndex.coerceIn(0, members.lastIndex)
                        val target = members[idx]
                        if (onMemberDetailsClick != null) {
                            onMemberDetailsClick(target)
                        } else {
                            showDetailsMember = target
                        }
                    }
                } else Modifier
            ),
        elevation = homeCardElevation(),
        border = homeCardBorder(isAccent = true),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Member Spotlight",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                // Dot indicator for multiple members
                if (members.size > 1) {
                    val activeDot = spotlightIndex.coerceIn(0, members.lastIndex)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        members.forEachIndexed { index, _ ->
                            Box(
                                modifier = Modifier
                                    .size(if (index == activeDot) 8.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (index == activeDot)
                                            WdwOrange
                                        else
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                                    )
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (members.isEmpty()) {
                if (!isLoaded) {
                    HomeCardSkeleton(isSpotlight = true)
                } else if (lastError != null) {
                    OfflineOrErrorState(
                        title = "Couldn't load spotlight",
                        subtitle = lastError,
                        onRetry = onRetry,
                    )
                } else {
                    Text(
                        text = "Check back soon for our next featured member spotlight!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                }
            } else {
                val currentIndex = spotlightIndex.coerceIn(0, members.lastIndex)
                val spotlightContainerMod = if (sizeInfo.widthClass == WidthClass.Compact) {
                    Modifier.fillMaxWidth()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                }
                val renderSpotlightMember: @Composable (Member) -> Unit = { featuredMember ->
                    Column(
                        modifier = if (sizeInfo.widthClass == WidthClass.Compact) {
                            Modifier.fillMaxWidth()
                        } else {
                            Modifier.fillMaxSize()
                        },
                    ) {
                        // Reason badge
                        val isBirthdayMonth = if (featuredMember.spotlightReason != null) {
                            featuredMember.spotlightReason == "birthday"
                        } else {
                            featuredMember.birthday.isNotBlank() && isBirthdayInCurrentMonth(featuredMember.birthday)
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isBirthdayMonth) Color(0xFF4A3000) else Color(0xFF1A3A1A),
                            modifier = Modifier.padding(bottom = 8.dp)
                        ) {
                            val badgeTint = if (isBirthdayMonth) Color(0xFFFFD54F) else Color(0xFF81C784)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isBirthdayMonth) WdwIcons.Cake else Icons.Default.Star,
                                    contentDescription = null,
                                    tint = badgeTint,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (isBirthdayMonth) "Birthday Spotlight" else "Featured Member",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeTint
                                )
                            }
                        }

                        val photoCardMod = if (sizeInfo.widthClass == WidthClass.Compact) {
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(bottom = 12.dp)
                        }
                        Box(
                            modifier = photoCardMod.clip(RoundedCornerShape(12.dp))
                        ) {
                            WdwAsyncImage(
                                url = featuredMember.profilePictureUrl,
                                contentDescription = "${featuredMember.name}'s profile picture",
                                decodeWidthPx = 600,
                                decodeHeightPx = 450,
                                cacheTag = "spotlight600",
                                contentScale = ContentScale.Crop,
                                showShimmerWhileLoading = false,
                                crossfade = false,
                                modifier = if (sizeInfo.widthClass == WidthClass.Compact) {
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 260.dp)
                                        .aspectRatio(4f / 3f)
                                } else {
                                    Modifier.fillMaxSize()
                                },
                            )
                        }
                        Text(
                            text = featuredMember.name,
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.Unspecified,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = featuredMember.profession,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.Unspecified,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isBirthdayMonth) {
                            Spacer(modifier = Modifier.height(4.dp))
                            val birthdayTint = if (LocalIsDarkTheme.current) Color(0xFFFFD54F) else WdwOrange
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = WdwIcons.Cake,
                                    contentDescription = null,
                                    tint = birthdayTint,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Birthday: ${formatBirthdayDisplay(featuredMember.birthday)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = birthdayTint
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Tap for more details",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                        )
                    }
                }
                if (members.size == 1) {
                    Box(modifier = spotlightContainerMod) {
                        renderSpotlightMember(members[0])
                    }
                } else {
                    Crossfade(
                        targetState = currentIndex,
                        modifier = spotlightContainerMod,
                    ) { idx ->
                        renderSpotlightMember(members[idx.coerceIn(0, members.lastIndex)])
                    }
                }
            }
        }
    }

    showDetailsMember?.let { member ->
        MemberDetailsDialog(
            member = member,
            isCompactScreen = sizeInfo.useCompactNav,
            onDismiss = { showDetailsMember = null }
        )
    }
}

@Composable
private fun MemberDetailsDialog(
    member: Member,
    isCompactScreen: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .padding(16.dp)
                .then(
                    if (!isCompactScreen) Modifier.fillMaxWidth(0.9f)
                    else Modifier.fillMaxWidth()
                ),
            shape = RoundedCornerShape(16.dp),
            elevation = cardElevation(defaultElevation = 16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            SelectionContainer {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                WdwAsyncImage(
                    url = member.profilePictureUrl,
                    contentDescription = "${member.name}'s profile picture",
                    decodeWidthPx = 640,
                    decodeHeightPx = 640,
                    scale = Scale.FIT,
                    cacheTag = "spotlight640",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = member.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "\"Wine is about bringing people together, sharing moments, and building community. That's what WDW is all about.\"",
                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (member.role.isNotBlank()) {
                    Text(
                        text = member.role,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (member.profession.isNotBlank()) {
                    Text(
                        text = "💼 ${member.profession}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (!member.company.isNullOrBlank()) {
                    Text(
                        text = "🏢 ${member.company}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (member.birthday.isNotBlank()) {
                    Text(
                        text = "🎂 ${formatBirthdayDisplay(member.birthday)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (member.interests.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Interests",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Text(
                        text = member.interests.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (member.favoriteWines.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Favorite Wines",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Text(
                        text = member.favoriteWines.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                DisableSelection {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.align(Alignment.End),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Close")
                    }
                }
            }
            }
        }
    }
}

private fun isBirthdayInCurrentMonth(birthday: String): Boolean {
    val currentMonth = WdwDateClock.currentMonthNumber()

    val trimmed = birthday.trim()
    // Try "MM/DD" format
    if (trimmed.contains("/")) {
        val parts = trimmed.split("/")
        if (parts.size >= 2) {
            return parts[0].toIntOrNull() == currentMonth
        }
    }
    // Try "Month Day" format
    val parts = trimmed.split(HOME_WHITESPACE_REGEX)
    if (parts.isNotEmpty()) {
        val monthNum = BIRTHDAY_MONTH_NAMES_LOWER[parts[0].lowercase()]
        if (monthNum != null) {
            return monthNum == currentMonth
        }
    }
    return false
}

/**
 * Formats a birthday string for display, stripping the year
 * and adding an ordinal suffix.  "05/01/87" → "May 1st",
 * "May 1" → "May 1st", "March 14" → "March 14th".
 */
private fun formatBirthdayDisplay(birthday: String): String {
    fun ordinal(day: Int): String = when {
        day in 11..13 -> "${day}th"
        day % 10 == 1 -> "${day}st"
        day % 10 == 2 -> "${day}nd"
        day % 10 == 3 -> "${day}rd"
        else -> "${day}th"
    }

    val trimmed = birthday.trim()

    // "MM/DD" or "MM/DD/YY" format
    if (trimmed.contains("/")) {
        val parts = trimmed.split("/")
        if (parts.size >= 2) {
            val month = parts[0].toIntOrNull()
            val day = parts[1].toIntOrNull()
            if (month != null && day != null &&
                month in 1..12
            ) {
                return "${BIRTHDAY_FULL_MONTH_NAMES[month - 1]} ${ordinal(day)}"
            }
        }
    }

    // "Month Day" format — already human-readable,
    // just add ordinal
    val parts = trimmed.split(HOME_WHITESPACE_REGEX)
    if (parts.size >= 2) {
        val day = parts[1].toIntOrNull()
        if (day != null) {
            return "${parts[0]} ${ordinal(day)}"
        }
    }

    // Fallback: return as-is
    return trimmed
}