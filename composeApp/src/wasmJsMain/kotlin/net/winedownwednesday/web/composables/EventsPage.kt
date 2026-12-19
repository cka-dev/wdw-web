package net.winedownwednesday.web.composables

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Grid
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed as lazyRowItemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.HtmlElementView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.size.Scale
import coil3.size.Size
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import net.winedownwednesday.web.utils.WdwLocalDate
import net.winedownwednesday.web.vibrate
import net.winedownwednesday.web.data.Event
import net.winedownwednesday.web.data.MediaItem
import net.winedownwednesday.web.data.MediaType
import net.winedownwednesday.web.data.cache.DraftStorage
import net.winedownwednesday.web.data.models.RSVPRequest
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.data.network.ApiResult
import net.winedownwednesday.web.data.network.NetworkMonitor
import net.winedownwednesday.web.ui.icons.WdwIcons
import net.winedownwednesday.web.utils.isValidEmailFormat
import net.winedownwednesday.web.utils.normalizeNanpPhoneDigits
import net.winedownwednesday.web.utils.splitFullName
import net.winedownwednesday.web.utils.toDisplayString
import net.winedownwednesday.web.utils.toEventDisplayDate
import net.winedownwednesday.web.utils.toEventLocalDate
import net.winedownwednesday.web.viewmodels.AuthPageViewModel
import net.winedownwednesday.web.viewmodels.EventsPageViewModel
import net.winedownwednesday.web.viewmodels.LoginUIState
import net.winedownwednesday.web.viewmodels.RsvpFormDraft
import net.winedownwednesday.web.viewmodels.loadRsvpFormDraft
import net.winedownwednesday.web.viewmodels.rsvpDraftKey
import net.winedownwednesday.web.viewmodels.saveRsvpFormDraft
import org.koin.compose.koinInject
import org.w3c.dom.HTMLVideoElement


private val EVENTS_NON_ALNUM_REGEX = Regex("[^a-zA-Z0-9]")
private val EVENTS_URL_REGEX = Regex("https?://[^\\s<>\"'\\)]+")

private data class RsvpGateNotice(
    val title: String,
    val message: String,
    val primaryActionLabel: String? = null,
    val onPrimaryAction: (() -> Unit)? = null,
)

@JsFun("(video, sec) => { try { if (!video || !(sec > 0)) return; const apply = () => { if (!isFinite(video.duration) || sec < video.duration) video.currentTime = sec; }; if (video.readyState >= 1) apply(); else video.addEventListener('loadedmetadata', apply, { once: true }); } catch (_) {} }")
private external fun jsRestoreVideoTime(video: HTMLVideoElement, sec: Double)

private data class RsvpFieldParams(
    val value: String,
    val error: String,
    val isCompactLayout: Boolean,
    val onValueChange: (String) -> Unit,
    val modifier: Modifier,
)

private data class RsvpGuestsParams(
    val guestsCount: Int,
    val guestsCountText: String,
    val guestsError: String,
    val isCompactLayout: Boolean,
    val onGuestsCountChange: (String) -> Unit,
)

@Composable
private fun rememberMovableRsvpFocusModifier(layoutKey: Boolean): Modifier {
    val focusRequester = remember { FocusRequester() }
    var isFocusedNow by remember { mutableStateOf(false) }
    var lastLayoutKey by remember { mutableStateOf(layoutKey) }
    var shouldRestoreFocus by remember { mutableStateOf(false) }
    if (layoutKey != lastLayoutKey) {
        if (isFocusedNow) {
            shouldRestoreFocus = true
        }
        lastLayoutKey = layoutKey
    }
    LaunchedEffect(layoutKey, shouldRestoreFocus) {
        if (shouldRestoreFocus) {
            shouldRestoreFocus = false
            try {
                focusRequester.requestFocus()
            } catch (_: Throwable) {
                // Ignore if detached before focus restoration
            }
        }
    }
    return Modifier
        .focusRequester(focusRequester)
        .onFocusChanged { isFocusedNow = it.hasFocus }
}

@Composable
fun EventsPage(
    sizeInfo: WindowSizeInfo,
    authPageViewModel: AuthPageViewModel,
    uiState: LoginUIState,
    isProfileIncomplete: Boolean = false,
    onNavigateToLogin: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onOpenOnboarding: () -> Unit = onNavigateToProfile,
    footerSlot: @Composable () -> Unit = {},
) {
    val viewModel: EventsPageViewModel = koinInject()

    val upcomingEvents by viewModel.upcomingEvents.collectAsStateWithLifecycle()
    val pastEvents by viewModel.pastEvents.collectAsStateWithLifecycle()
    val isLoadingEvents by viewModel.isLoading.collectAsStateWithLifecycle()
    val hasCompletedNetworkRefresh by viewModel.hasCompletedNetworkRefresh.collectAsStateWithLifecycle()
    val eventsLastError by viewModel.lastError.collectAsStateWithLifecycle()
    val pendingEventName by viewModel.pendingEventName.collectAsStateWithLifecycle()
    val pendingEventId by viewModel.pendingEventId.collectAsStateWithLifecycle()

    val showUpcoming by viewModel.showUpcoming.collectAsStateWithLifecycle()

    val selectedEvent by viewModel.selectedEvent.collectAsStateWithLifecycle()
    val galleryOpen by viewModel.galleryOpen.collectAsStateWithLifecycle()
    val galleryPageIndex by viewModel.galleryPageIndex.collectAsStateWithLifecycle()
    val galleryCarouselIndex by viewModel.galleryCarouselIndex.collectAsStateWithLifecycle()
    val showDetailQrDialog by viewModel.showDetailQrDialog.collectAsStateWithLifecycle()
    val eventForRsvp by viewModel.eventForRsvp.collectAsStateWithLifecycle()
    val isSubmittingRsvp by viewModel.isSubmittingRsvp.collectAsStateWithLifecycle()
    val eventForCancelRsvp by viewModel.eventForCancelRsvp.collectAsStateWithLifecycle()
    val cancellingEventIds by viewModel.cancellingEventIds.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isManualRefreshing.collectAsStateWithLifecycle()

    val userProfileData by authPageViewModel.profileData.collectAsStateWithLifecycle()
    val authEmail by authPageViewModel.email.collectAsStateWithLifecycle()
    val isFetchingProfile by authPageViewModel.isFetchingProfile.collectAsStateWithLifecycle()
    val profileFetchFailed by authPageViewModel.profileFetchFailed.collectAsStateWithLifecycle()
    val flags = LocalFeatureFlags.current
    val isUserAuthenticated = uiState is LoginUIState.Authenticated
    var rsvpGateNotice by remember { mutableStateOf<RsvpGateNotice?>(null) }

    // Dismiss EventDetailPopup cleanly on Escape without triggering browser Back
    WdwOverlayEscapeHandler(
        enabled = selectedEvent != null &&
            !galleryOpen &&
            !showDetailQrDialog &&
            eventForRsvp == null &&
            eventForCancelRsvp == null &&
            rsvpGateNotice == null,
        priority = 5,
        onDismiss = { viewModel.setSelectedEvent(null) },
    )

    // Dismiss auth-gated RSVP/cancel modals immediately on sign-out
    LaunchedEffect(isUserAuthenticated) {
        if (!isUserAuthenticated) {
            viewModel.setEventForRsvp(null)
            viewModel.setEventForCancelRsvp(null)
        }
    }

    val attemptOpenRsvp: (Event) -> Unit = { targetEvent ->
        if (!isSubmittingRsvp && !cancellingEventIds.contains(targetEvent.id)) {
            hapticVibrate(HapticDuration.MEDIUM, HapticCategory.ALERTS)
            when {
                !isUserAuthenticated -> {
                    rsvpGateNotice = RsvpGateNotice(
                        title = "Sign In to RSVP",
                        message = "Create a free account or sign in to reserve your spot at Wine Down Wednesday gatherings.",
                        primaryActionLabel = "Sign In",
                        onPrimaryAction = onNavigateToLogin,
                    )
                }
                flags.onboardingEnforcement &&
                    userProfileData == null &&
                    isFetchingProfile -> {
                    rsvpGateNotice = RsvpGateNotice(
                        title = "Loading Your Profile",
                        message = "Still loading your profile. Please try again in a moment.",
                    )
                }
                flags.onboardingEnforcement &&
                    userProfileData == null &&
                    profileFetchFailed -> {
                    val userEmail = authPageViewModel.email.value
                    if (NetworkMonitor.isOnline.value && userEmail.isNotBlank()) {
                        authPageViewModel.fetchProfile(userEmail, force = true)
                        rsvpGateNotice = RsvpGateNotice(
                            title = "Retrying Profile Load",
                            message = "Unable to load your profile right now. Retrying — please try again in a moment.",
                        )
                    } else {
                        rsvpGateNotice = RsvpGateNotice(
                            title = "You're Offline",
                            message = "You're offline and unable to load your profile. Please reconnect and try again.",
                        )
                    }
                }
                flags.onboardingEnforcement &&
                    (isProfileIncomplete || userProfileData?.isEffectivelyOnboardingComplete != true) -> {
                    viewModel.setSelectedEvent(null)
                    onOpenOnboarding()
                }
                else -> {
                    viewModel.setEventForRsvp(targetEvent)
                }
            }
        }
    }

    // Auto-select an event by name when navigated from a Vino card; clear if unmatched once
    // network refresh completes (never discard on stale IndexedDB cache hydration).
    androidx.compose.runtime.LaunchedEffect(
        upcomingEvents, pastEvents, isLoadingEvents, hasCompletedNetworkRefresh, pendingEventName
    ) {
        val name = pendingEventName ?: return@LaunchedEffect
        val allEventsFlat = (upcomingEvents ?: emptyList()) + (pastEvents ?: emptyList())
        val match = allEventsFlat.firstOrNull { it.name.equals(name, ignoreCase = true) }
        if (match != null) {
            // Switch to the right tab so the user sees the card highlighted
            viewModel.setShowUpcoming((upcomingEvents ?: emptyList()).contains(match))
            viewModel.setSelectedEvent(match)
            viewModel.clearPendingEventName()
        } else if (!isLoadingEvents && hasCompletedNetworkRefresh &&
            upcomingEvents != null && pastEvents != null
        ) {
            viewModel.clearPendingEventName()
        }
    }

    // Auto-select an event by ID when navigated from a shared deep link; clear if unmatched once
    // network refresh completes (never discard on stale IndexedDB cache hydration).
    androidx.compose.runtime.LaunchedEffect(
        upcomingEvents, pastEvents, isLoadingEvents, hasCompletedNetworkRefresh, pendingEventId
    ) {
        val id = pendingEventId ?: return@LaunchedEffect
        val allEventsFlat = (upcomingEvents ?: emptyList()) + (pastEvents ?: emptyList())
        val match = allEventsFlat.firstOrNull { it.id == id }
        if (match != null) {
            viewModel.setShowUpcoming((upcomingEvents ?: emptyList()).contains(match))
            viewModel.setSelectedEvent(match)
            viewModel.clearPendingEventId()
        } else if (!isLoadingEvents && hasCompletedNetworkRefresh &&
            upcomingEvents != null && pastEvents != null
        ) {
            viewModel.clearPendingEventId()
        }
    }

    // URL sync hoisted via LaunchedEffect (runs after AppNavigation's pushState so #home
    // history is never clobbered when navigating to Events with an already-selected event).
    LaunchedEffect(selectedEvent?.id) {
        val id = selectedEvent?.id
        val cur = window.location.hash
        if (id != null) {
            if (cur == "#events" || cur.startsWith("#events?")) {
                val target = "#events?eventId=$id"
                if (cur != target) {
                    window.history.replaceState(window.history.state, "", target)
                }
            }
        } else if (cur.startsWith("#events?")) {
            window.history.replaceState(window.history.state, "", "#events")
        }
    }

    val isTouchDevice = LocalIsTouchDevice.current
    // Independent scroll states for Upcoming vs Past Events tabs
    val upcomingGridState = rememberWdwLazyGridState()
    val pastGridState = rememberWdwLazyGridState()

    val eventsContent: @Composable () -> Unit = {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(color = MaterialTheme.colorScheme.background)
    ) {
        if (sizeInfo.isCompact) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Gatherings",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() }
                )
                WdwConnectedToggleGroup(
                    options = listOf("Upcoming Events", "Past Events"),
                    selectedIndex = if (showUpcoming) 0 else 1,
                    onSelect = { idx -> viewModel.setShowUpcoming(idx == 0) },
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Gatherings",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() }
                )

                WdwConnectedToggleGroup(
                    options = listOf("Upcoming Events", "Past Events"),
                    selectedIndex = if (showUpcoming) 0 else 1,
                    onSelect = { idx -> viewModel.setShowUpcoming(idx == 0) },
                )
            }
        }

        val eventsToDisplay = if (showUpcoming) upcomingEvents else pastEvents

        // Adaptive column min size grows with screen width
        val colMinSize = when (sizeInfo.widthClass) {
            WidthClass.Compact  -> 280.dp
            WidthClass.Medium   -> 300.dp
            WidthClass.Expanded -> 340.dp
            WidthClass.Large    -> 380.dp
            WidthClass.XLarge   -> 420.dp
        }
        val activeGridState = if (showUpcoming) upcomingGridState else pastGridState
        Box(modifier = Modifier.fillMaxSize()) {
            if (isLoadingEvents && eventsToDisplay.isNullOrEmpty()) {
                ShimmerHost {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = colMinSize),
                        contentPadding = PaddingValues(
                            start = 16.dp, end = 16.dp,
                            top = 16.dp, bottom = 120.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(6, key = { "event_skel_$it" }, contentType = { "event_skeleton" }) {
                            EventCardSkeleton()
                        }
                    }
                }
            } else if (eventsToDisplay.isNullOrEmpty() && eventsLastError != null) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        OfflineOrErrorState(
                            title = "Couldn't load Gatherings",
                            subtitle = eventsLastError ?: "Check your connection and try again.",
                            onRetry = { viewModel.refresh {} },
                        )
                    }
                    footerSlot()
                }
            } else if (eventsToDisplay.isNullOrEmpty()) {
                // Empty state — centered in the available space with direct CTA to Past Gatherings
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(32.dp)
                        ) {
                            Text(
                                text = if (showUpcoming) "No Upcoming Gatherings"
                                       else "No Past Events",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (showUpcoming)
                                    "Stay tuned — our next gathering is being planned!"
                                else
                                    "Check back after our first event!",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            if (showUpcoming && !pastEvents.isNullOrEmpty()) {
                                Spacer(modifier = Modifier.height(18.dp))
                                Button(
                                    onClick = { viewModel.setShowUpcoming(false) },
                                    colors = wdwPrimaryButtonColors(),
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text("Browse Past Gatherings")
                                }
                            }
                        }
                    }
                    footerSlot()
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = colMinSize),
                    state = activeGridState,
                    contentPadding = PaddingValues(
                        start = 16.dp, end = 16.dp,
                        top = 12.dp, bottom = 0.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = wdwStickyFooterArrangement(16.dp),
                    modifier = Modifier
                        .fillMaxSize()
                ) {
                    itemsIndexed(
                        items = eventsToDisplay,
                        key = { _, event -> event.id },
                        contentType = { _, _ -> "event_card" },
                    ) { index, event ->
                        val userHasRsvped = userProfileData?.eventRsvps?.containsKey(event.id) == true
                        GridItemReveal(
                            index = index,
                            animationKey = showUpcoming,
                            itemKey = "event_${event.id}",
                        ) {
                            EventCard(
                                event = event,
                                onEventSelectedChange = {
                                    viewModel.setSelectedEvent(it)
                                },
                                showUpcoming = showUpcoming,
                                userHasRsvped = userHasRsvped,
                                isProfileIncomplete = isProfileIncomplete,
                                isCancelling = cancellingEventIds.contains(event.id),
                                isSelected = selectedEvent?.id == event.id,
                                onRsvpClick = {
                                    attemptOpenRsvp(event)
                                },
                                onCancelRsvpClick = {
                                    viewModel.setEventForCancelRsvp(event)
                                },
                            )
                        }
                    }
                    item(
                        key = "events_footer",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "footer",
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp)
                                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                        ) {
                            footerSlot()
                        }
                    }
                }
                VerticalScrollbar(
                    adapter  = rememberScrollbarAdapter(activeGridState),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .padding(end = 4.dp),
                    style = wdwScrollbarStyle()
                )
            }
        }
    }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        WdwPullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                viewModel.refresh {}
            },
            enabled = isTouchDevice,
            modifier = Modifier.fillMaxSize()
        ) { eventsContent() }

        var lastSelectedEvent by remember { mutableStateOf<Event?>(null) }
        SideEffect {
            if (selectedEvent != null) {
                lastSelectedEvent = selectedEvent
            }
        }
        AnimatedVisibility(
            visible = selectedEvent != null,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize(),
        ) {
            val event = selectedEvent ?: lastSelectedEvent
            if (event != null) {
                val isDetailVisible = selectedEvent != null
                val detailHasRsvped = userProfileData?.eventRsvps?.containsKey(event.id) == true
                EventDetailPopup(
                    event = event,
                    isCompactScreen = sizeInfo.useCompactNav,
                    isDetailVisible = isDetailVisible,
                    onDismissRequest = { viewModel.setSelectedEvent(null) },
                    onRsvpClick = { if (isDetailVisible) attemptOpenRsvp(event) },
                    userHasRsvped = detailHasRsvped,
                    isProfileIncomplete = isProfileIncomplete,
                    onCancelRsvpClick = {
                        if (isDetailVisible) viewModel.setEventForCancelRsvp(event)
                    },
                    isCancelling = cancellingEventIds.contains(event.id),
                    galleryOpen = galleryOpen,
                    galleryPageIndex = galleryPageIndex,
                    galleryCarouselIndex = galleryCarouselIndex,
                    onOpenGallery = { idx -> viewModel.openGallery(idx) },
                    onGalleryPageChange = { idx -> viewModel.setGalleryPageIndex(idx) },
                    onGalleryCarouselIndexChange = { idx -> viewModel.setGalleryCarouselIndex(idx) },
                    onCloseGallery = { viewModel.closeGallery() },
                    showQrDialog = showDetailQrDialog,
                    onShowQrDialogChange = { viewModel.setShowDetailQrDialog(it) },
                )
            }
        }
    }

    // Hoisted Cancel RSVP confirmation dialog so optimistic updates, scrolls, or tab switches
    // never dismiss the confirmation or lose cancellation feedback toasts.
    val cancelTarget = eventForCancelRsvp
    if (cancelTarget != null) {
        val isCancellingTarget = cancellingEventIds.contains(cancelTarget.id)
        WdwModalDialog(
            onDismissRequest = {
                if (!isCancellingTarget) viewModel.setEventForCancelRsvp(null)
            },
            maxWidth = 440.dp,
            dismissOnBackPress = !isCancellingTarget,
            dismissOnClickOutside = !isCancellingTarget,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Cancel Registration?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Are you sure you want to cancel your registration for " +
                        "\"${cancelTarget.name}\"?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { viewModel.setEventForCancelRsvp(null) },
                        enabled = !isCancellingTarget,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Keep")
                    }
                    Button(
                        enabled = !isCancellingTarget,
                        onClick = {
                            val email = userProfileData?.email ?: authPageViewModel.email.value
                            if (email.isBlank()) {
                                viewModel.setEventForCancelRsvp(null)
                                viewModel.showToast(
                                    "Unable to cancel. Please try again.",
                                    isError = true,
                                )
                                return@Button
                            }
                            if (!NetworkMonitor.isOnline.value) {
                                viewModel.setEventForCancelRsvp(null)
                                viewModel.showToast(
                                    "You're offline. Reconnect to cancel your RSVP.",
                                    isError = true,
                                )
                                return@Button
                            }
                            val targetId = cancelTarget.id
                            val authEpoch = authPageViewModel.sessionEpochFlow.value
                            viewModel.setEventForCancelRsvp(null)
                            viewModel.markCancellingEvent(targetId, true)
                            val prevSnapshot = authPageViewModel
                                .applyOptimisticCancelRsvp(targetId)
                            viewModel.cancelRsvpForEvent(targetId, email) { serverOk ->
                                if (authPageViewModel.sessionEpochFlow.value != authEpoch) {
                                    return@cancelRsvpForEvent
                                }
                                if (serverOk) {
                                    viewModel.clearRsvpDraft(targetId, email)
                                    authPageViewModel.removeRsvpFromProfile(
                                        eventId = targetId,
                                        expectedEpoch = authEpoch,
                                        onResult = { profileOk ->
                                            if (authPageViewModel.sessionEpochFlow.value == authEpoch) {
                                                viewModel.markCancellingEvent(targetId, false)
                                                if (!profileOk) {
                                                    authPageViewModel.fetchProfile(email, force = true)
                                                }
                                                hapticVibrate(
                                                    HapticDuration.MEDIUM,
                                                    HapticCategory.ALERTS
                                                )
                                                viewModel.showToast(
                                                    "Registration cancelled.",
                                                    isError = false,
                                                )
                                            }
                                        },
                                    )
                                } else {
                                    viewModel.markCancellingEvent(targetId, false)
                                    authPageViewModel.restoreProfileSnapshot(
                                        snapshot = prevSnapshot,
                                        expectedEpoch = authEpoch,
                                    )
                                    hapticVibrate(
                                        HapticDuration.HEAVY,
                                        HapticCategory.ALERTS
                                    )
                                    viewModel.showToast(
                                        "Failed to cancel. Please try again.",
                                        isError = true,
                                    )
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Yes, Cancel")
                    }
                }
            }
        }
    }

    // Hoisted RSVP modal at page level so deep-link and EventPromoDialog CTAs work even for off-screen cards
    val rsvpTarget = eventForRsvp
    if (rsvpTarget != null) {
        val targetHasRsvped = userProfileData?.eventRsvps?.containsKey(rsvpTarget.id) == true
        val activeRsvpUserEmail = userProfileData?.email ?: authEmail
        RSVPComponent(
            onDismissRequest = {
                if (!isSubmittingRsvp) viewModel.setEventForRsvp(null)
            },
            event = rsvpTarget,
            existingRsvp = if (targetHasRsvped) {
                userProfileData?.eventRsvps?.get(rsvpTarget.id)
            } else null,
            isCompactScreen = sizeInfo.useCompactNav,
            uiState = uiState,
            userProfileData = userProfileData,
            showProgressBar = isSubmittingRsvp,
            draftUserEmail = activeRsvpUserEmail,
            onSubmit = { rsvpRequest ->
                if (isSubmittingRsvp) return@RSVPComponent
                if (!NetworkMonitor.isOnline.value) {
                    hapticVibrate(HapticDuration.HEAVY, HapticCategory.ALERTS)
                    viewModel.showToast(
                        "You're offline. Reconnect to submit your RSVP.",
                        isError = true,
                    )
                    return@RSVPComponent
                }
                val authEpoch = authPageViewModel.sessionEpochFlow.value
                viewModel.setSubmittingRsvp(true)
                val prevProfileSnapshot = authPageViewModel.applyOptimisticRsvp(rsvpRequest)
                // Close immediately for snappy optimistic feedback; revert if server rejects
                viewModel.setEventForRsvp(null)
                viewModel.addRsvpToEvent(rsvpRequest) { result ->
                    if (authPageViewModel.sessionEpochFlow.value != authEpoch) {
                        return@addRsvpToEvent
                    }
                    when (result) {
                        is ApiResult.Success -> {
                            viewModel.clearRsvpDraft(rsvpRequest.eventId, activeRsvpUserEmail)
                            viewModel.clearRsvpDraft(rsvpRequest.eventId, rsvpRequest.email)
                            authPageViewModel.saveRsvpInProfile(
                                rsvp = rsvpRequest,
                                expectedEpoch = authEpoch,
                                onResult = { profileOk ->
                                    if (authPageViewModel.sessionEpochFlow.value == authEpoch) {
                                        viewModel.setSubmittingRsvp(false)
                                        if (!profileOk) {
                                            val emailToRefresh = userProfileData?.email ?: rsvpRequest.email
                                            if (emailToRefresh.isNotBlank()) {
                                                authPageViewModel.fetchProfile(emailToRefresh, force = true)
                                            }
                                        }
                                        hapticVibrate(HapticDuration.MEDIUM, HapticCategory.ALERTS)
                                        viewModel.showToast(
                                            "RSVP submitted successfully!",
                                            isError = false,
                                        )
                                    }
                                },
                            )
                        }
                        is ApiResult.Error -> {
                            viewModel.setSubmittingRsvp(false)
                            authPageViewModel.restoreProfileSnapshot(
                                snapshot = prevProfileSnapshot,
                                expectedEpoch = authEpoch,
                            )
                            hapticVibrate(HapticDuration.HEAVY, HapticCategory.ALERTS)
                            if (result.code == "profile_incomplete") {
                                rsvpGateNotice = RsvpGateNotice(
                                    title = "Complete Your Profile",
                                    message = result.message.ifBlank {
                                        "Please complete your profile and verify your email before you can RSVP."
                                    },
                                    primaryActionLabel = "Complete Profile",
                                    onPrimaryAction = {
                                        viewModel.setSelectedEvent(null)
                                        onOpenOnboarding()
                                    },
                                )
                            } else {
                                viewModel.showToast(
                                    result.message,
                                    isError = true,
                                )
                            }
                        }
                    }
                }
            }
        )
    }

    toastMessage?.let { toast ->
        key(toast.id) {
            Toast(
                message = toast.message,
                isError = toast.isError,
                onDismiss = { viewModel.dismissToast(toast.id) },
            )
        }
    }

    rsvpGateNotice?.let { notice ->
        AlertDialog(
            onDismissRequest = { rsvpGateNotice = null },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = {
                Text(
                    text = notice.title,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = { Text(notice.message) },
            confirmButton = {
                if (notice.primaryActionLabel != null && notice.onPrimaryAction != null) {
                    Button(
                        onClick = {
                            val action = notice.onPrimaryAction
                            rsvpGateNotice = null
                            action()
                        },
                        colors = wdwPrimaryButtonColors(),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(notice.primaryActionLabel)
                    }
                } else {
                    Button(
                        onClick = { rsvpGateNotice = null },
                        colors = wdwPrimaryButtonColors(),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text("OK")
                    }
                }
            },
            dismissButton = if (notice.primaryActionLabel != null) {
                {
                    TextButton(onClick = { rsvpGateNotice = null }) {
                        Text("Not Now", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                null
            },
        )
    }
}

@Composable
private fun EventImageFallback(modifier: Modifier = Modifier) {
    val isDark = LocalIsDarkTheme.current
    Box(
        modifier = modifier.background(
            androidx.compose.ui.graphics.Brush.linearGradient(
                colors = if (isDark) {
                    listOf(Color(0xFF1D171A), Color(0xFF2B1C20), Color(0xFF1A1416))
                } else {
                    listOf(Color(0xFFF0E6D8), Color(0xFFE5D4C2), Color(0xFFEEE3D3))
                }
            )
        ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = WdwIcons.WineBar,
            contentDescription = null,
            tint = wdwAccentColor().copy(alpha = if (isDark) 0.42f else 0.50f),
            modifier = Modifier.size(40.dp),
        )
    }
}

@Composable
fun EventCard(
    event: Event,
    onEventSelectedChange: (Event) -> Unit = {},
    showUpcoming: Boolean,
    userHasRsvped: Boolean,
    onRsvpClick: () -> Unit,
    onCancelRsvpClick: () -> Unit = {},
    isProfileIncomplete: Boolean = false,
    isCancelling: Boolean = false,
    isSelected: Boolean = false,
    modifier: Modifier = Modifier
) {
    val showCompleteProfileCta = showUpcoming && isProfileIncomplete && !userHasRsvped
    val buttonLabel = when {
        userHasRsvped -> "Modify Your RSVP"
        showCompleteProfileCta -> "Complete Profile to Register"
        else -> "RSVP"
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 250.dp)
            .hoverScale()
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                hapticVibrate(HapticDuration.TICK, HapticCategory.DIALOGS)
                onEventSelectedChange(event)
            },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(8.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = event.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    minLines = 1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .wdwSharedElementManaged(
                        key = "event_img_${event.id}",
                        visible = !isSelected,
                    )
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                val platformContext = LocalPlatformContext.current
                val hasImage = event.imageUrl.isNotBlank()
                val cacheKey = "${event.imageUrl}#card800x450"
                val cardRequest = remember(event.imageUrl, platformContext) {
                    if (!hasImage) null
                    else ImageRequest.Builder(platformContext)
                        .data(event.imageUrl)
                        .size(Size(800, 450))
                        .scale(Scale.FILL)
                        .memoryCacheKey(cacheKey)
                        .build()
                }
                var imageLoaded by remember(cardRequest) {
                    val inMemory = cardRequest != null &&
                        SingletonImageLoader.get(platformContext).memoryCache?.get(
                            MemoryCache.Key(cacheKey)
                        ) != null
                    mutableStateOf(inMemory)
                }
                var imageFailed by remember(cardRequest) { mutableStateOf(false) }
                if (!hasImage || !imageLoaded || imageFailed) {
                    EventImageFallback(modifier = Modifier.fillMaxSize())
                }
                if (cardRequest != null && !imageFailed) {
                    AsyncImage(
                        model = cardRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        onSuccess = { imageLoaded = true },
                        onError = { imageFailed = true }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = event.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                minLines = 3,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (event.location.isNotBlank()) {
                Text(
                    text = "Location: ${event.location}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    minLines = 1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "Date: ${event.date.toEventDisplayDate()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                minLines = 1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (showUpcoming) {
                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Cancel RSVP button (kept visible as disabled "Cancelling…" while in flight)
                    if (userHasRsvped || isCancelling) {
                        Button(
                            enabled = !isCancelling,
                            onClick = onCancelRsvpClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            shape = RoundedCornerShape(8.dp),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp, MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Text(
                                text = if (isCancelling) "Cancelling…"
                                       else "Cancel RSVP"
                            )
                        }
                    }

                    Button(
                        enabled = !isCancelling,
                        onClick = { onRsvpClick() },
                        colors = wdwPrimaryButtonColors(),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) {
                        if (showCompleteProfileCta) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(text = buttonLabel)
                    }
                }
            }
        }
    }
}

@Composable
fun EventDetailPopup(
    event: Event,
    isCompactScreen: Boolean,
    onDismissRequest: () -> Unit,
    onRsvpClick: () -> Unit,
    userHasRsvped: Boolean = false,
    isProfileIncomplete: Boolean = false,
    onCancelRsvpClick: (() -> Unit)? = null,
    isCancelling: Boolean = false,
    isDetailVisible: Boolean = true,
    galleryOpen: Boolean? = null,
    galleryPageIndex: Int = 0,
    galleryCarouselIndex: Int = 0,
    onOpenGallery: ((Int) -> Unit)? = null,
    onGalleryPageChange: ((Int) -> Unit)? = null,
    onGalleryCarouselIndexChange: ((Int) -> Unit)? = null,
    onCloseGallery: (() -> Unit)? = null,
    showQrDialog: Boolean? = null,
    onShowQrDialogChange: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    WdwModalOverlay(
        onDismissRequest = onDismissRequest,
        maxWidth = 620.dp,
        widthFraction = if (isCompactScreen) 0.94f else 0.90f,
        maxHeightFraction = 0.88f,
        showCrest = false,
        modifier = modifier,
    ) {
        EventDetailContent(
            event = event,
            onCloseClick = onDismissRequest,
            onRsvpClick = onRsvpClick,
            userHasRsvped = userHasRsvped,
            isProfileIncomplete = isProfileIncomplete,
            onCancelRsvpClick = onCancelRsvpClick,
            isCancelling = isCancelling,
            isDetailVisible = isDetailVisible,
            galleryOpen = galleryOpen,
            galleryPageIndex = galleryPageIndex,
            galleryCarouselIndex = galleryCarouselIndex,
            onOpenGallery = onOpenGallery,
            onGalleryPageChange = onGalleryPageChange,
            onGalleryCarouselIndexChange = onGalleryCarouselIndexChange,
            onCloseGallery = onCloseGallery,
            showQrDialogOverride = showQrDialog,
            onShowQrDialogChange = onShowQrDialogChange,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun EventDetailContent(
    event: Event,
    onCloseClick: () -> Unit,
    onRsvpClick: () -> Unit,
    userHasRsvped: Boolean = false,
    isProfileIncomplete: Boolean = false,
    onCancelRsvpClick: (() -> Unit)? = null,
    isCancelling: Boolean = false,
    isDetailVisible: Boolean = true,
    galleryOpen: Boolean? = null,
    galleryPageIndex: Int = 0,
    galleryCarouselIndex: Int = 0,
    onOpenGallery: ((Int) -> Unit)? = null,
    onGalleryPageChange: ((Int) -> Unit)? = null,
    onGalleryCarouselIndexChange: ((Int) -> Unit)? = null,
    onCloseGallery: (() -> Unit)? = null,
    showQrDialogOverride: Boolean? = null,
    onShowQrDialogChange: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    var shareConfirmation by remember(event.id) { mutableStateOf<String?>(null) }
    var localShowQrDialog by rememberSaveable(event.id) { mutableStateOf(false) }
    val showQrDialog = showQrDialogOverride ?: localShowQrDialog
    val setShowQrDialog: (Boolean) -> Unit = { value ->
        if (onShowQrDialogChange != null) onShowQrDialogChange(value)
        else localShowQrDialog = value
    }
    var showCalendarMenu by rememberSaveable(event.id) { mutableStateOf(false) }

    val shareUrl = buildShareUrl("event", event.id.toString())
    val scrollState = key(event.id) { rememberScrollState() }
    val accent = wdwAccentColor()
    val eventLocalDate = event.date.toEventLocalDate()
    val isUpcomingEvent = eventLocalDate != null &&
        eventLocalDate >= CalendarUtils.todayInTimezone(event.timezone)
    val modalBg = wdwModalSurfaceColor(isDark)

    if (shareConfirmation != null) {
        LaunchedEffect(shareConfirmation) {
            delay(1500)
            shareConfirmation = null
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        SelectionContainer {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
            ) {
                // Full-bleed 16:9 editorial hero banner at top of the modal card
                DisableSelection {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    ) {
                        WdwAsyncImage(
                            url = event.imageUrl,
                            contentDescription = "${event.name} Image",
                            decodeWidthPx = 960,
                            decodeHeightPx = 540,
                            cacheTag = "card800x450",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .wdwSharedElementManaged(
                                    key = "event_img_${event.id}",
                                    visible = isDetailVisible,
                                )
                                .fillMaxSize(),
                            fallback = {
                                EventImageFallback(modifier = Modifier.fillMaxSize())
                            },
                        )
                        // Subtle top & bottom gradient vignettes for crisp badge/close contrast
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    androidx.compose.ui.graphics.Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color.Black.copy(alpha = 0.28f),
                                            0.30f to Color.Transparent,
                                            0.68f to Color.Transparent,
                                            1.0f to modalBg.copy(alpha = 0.92f),
                                        )
                                    )
                                )
                        )
                        // Floating status pill
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isUpcomingEvent) {
                                WdwOrangeButton.copy(alpha = 0.94f)
                            } else {
                                Color(0xFF141012).copy(alpha = 0.72f)
                            },
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                Color.White.copy(alpha = 0.22f),
                            ),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(14.dp),
                        ) {
                            Text(
                                text = if (isUpcomingEvent) "Upcoming Gathering" else "Past Highlight",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 28.dp),
                ) {
                    Text(
                        text = event.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Structured 2-column event logistics grid
                    Grid(
                        config = {
                            column(minmax(0.dp, 1.fr))
                            column(minmax(0.dp, 1.fr))
                            gap(row = 10.dp, column = 12.dp)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        EventMetaCell(label = "Date", value = event.date.toEventDisplayDate())
                        val displayTime = CalendarUtils.formatEventDisplayTime(
                            date = event.date,
                            time = event.time,
                            timezone = event.timezone
                        )
                        if (!displayTime.isNullOrBlank()) {
                            EventMetaCell(label = "Time", value = displayTime)
                        }
                        EventMetaCell(
                            label = "Event Type",
                            value = event.eventType.toString().replace('_', ' '),
                        )
                        EventMetaCell(label = "Location", value = event.location)
                    }

                    // Primary Register / Modify RSVP CTA + Cancel RSVP when event is upcoming
                    if (isUpcomingEvent) {
                        val showCompleteProfileCta = isProfileIncomplete && !userHasRsvped
                        Spacer(modifier = Modifier.height(16.dp))
                        DisableSelection {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = !isCancelling,
                                    onClick = { onRsvpClick() },
                                    colors = wdwPrimaryButtonColors(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                                ) {
                                    if (showCompleteProfileCta) {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text(
                                        text = when {
                                            userHasRsvped -> "Modify RSVP"
                                            showCompleteProfileCta -> "Complete Profile to Register"
                                            else -> "Register"
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(vertical = 2.dp),
                                    )
                                }
                                if ((userHasRsvped || isCancelling) && onCancelRsvpClick != null) {
                                    OutlinedButton(
                                        enabled = !isCancelling,
                                        onClick = onCancelRsvpClick,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error,
                                        ),
                                        border = androidx.compose.foundation.BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.error,
                                        ),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = if (isCancelling) "Cancelling…" else "Cancel RSVP",
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Secondary inline utility actions — Share, Add to Calendar, QR Code
                    val shareOrCopy = rememberShareOrCopy()
                    DisableSelection {
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val usedNative = shareOrCopy(
                                        shareUrl,
                                        event.name,
                                        "Check out this event: ${event.name}"
                                    )
                                    shareConfirmation = if (usedNative) null else "Link copied!"
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (shareConfirmation != null) Color(0xFF2E7D32)
                                    else MaterialTheme.colorScheme.outlineVariant,
                                ),
                            ) {
                                Icon(
                                    imageVector = if (shareConfirmation != null) Icons.Default.Check else Icons.Default.Share,
                                    contentDescription = null,
                                    tint = if (shareConfirmation != null) Color(0xFF2E7D32) else accent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (shareConfirmation != null) "Copied!" else "Share",
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            Box {
                                OutlinedButton(
                                    onClick = { showCalendarMenu = true },
                                    shape = RoundedCornerShape(10.dp),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DateRange,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Add to Calendar",
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                DropdownMenu(
                                    expanded = showCalendarMenu,
                                    onDismissRequest = { showCalendarMenu = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Add to Google Calendar") },
                                        leadingIcon = {
                                            Icon(Icons.Default.DateRange, contentDescription = null, tint = accent)
                                        },
                                        onClick = {
                                            showCalendarMenu = false
                                            val url = CalendarUtils.buildGoogleCalendarUrl(
                                                title = event.name,
                                                date = event.date,
                                                time = event.time,
                                                location = event.location,
                                                description = event.description,
                                                timezone = event.timezone
                                            )
                                            if (url.isNotEmpty()) {
                                                window.open(url, "_blank")
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Download .ics (Apple/Outlook)") },
                                        leadingIcon = {
                                            Icon(Icons.Default.DateRange, contentDescription = null, tint = accent)
                                        },
                                        onClick = {
                                            showCalendarMenu = false
                                            val ics = CalendarUtils.buildIcsContent(
                                                title = event.name,
                                                date = event.date,
                                                time = event.time,
                                                location = event.location,
                                                description = event.description,
                                                timezone = event.timezone
                                            )
                                            if (ics.isNotEmpty()) {
                                                val filename = event.name
                                                    .replace(EVENTS_NON_ALNUM_REGEX, "_") + ".ics"
                                                downloadIcsFile(
                                                    ics.toJsString(),
                                                    filename.toJsString()
                                                )
                                            }
                                        }
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = { setShowQrDialog(true) },
                                shape = RoundedCornerShape(10.dp),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                ),
                            ) {
                                Icon(
                                    imageVector = WdwIcons.QrCode2,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "QR Code",
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Spacer(modifier = Modifier.height(14.dp))

                    EventDetailRow(
                        label = "Description",
                        value = event.description
                    )

                    if (!event.wineSelection.isNullOrBlank()) {
                        EventDetailRow(
                            label = "Wine Selection",
                            value = event.wineSelection
                        )
                    }
                    if (!event.wineSelector.isNullOrBlank()) {
                        EventDetailRow(
                            label = "Wine Selector",
                            value = event.wineSelector
                        )
                    }
                    if (!event.additionalInfo.isNullOrBlank()) {
                        EventDetailRow(
                            label = "Additional Info",
                            value = event.additionalInfo
                        )
                    }

                    if (event.gallery.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            text = "Gallery",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        DisableSelection {
                            key(event.id) {
                                MediaGallery(
                                    mediaItems = event.gallery,
                                    galleryOpenOverride = galleryOpen,
                                    galleryPageIndexOverride = galleryPageIndex,
                                    savedCarouselIndex = galleryCarouselIndex,
                                    onOpenGallery = onOpenGallery,
                                    onGalleryPageChange = onGalleryPageChange,
                                    onCarouselIndexChange = onGalleryCarouselIndexChange,
                                    onCloseGallery = onCloseGallery,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Scrollbar matches measured modal height without inflating content-hugging popups
        Box(modifier = Modifier.matchParentSize()) {
            VerticalScrollbar(
                adapter = rememberScrollbarAdapter(scrollState),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(top = 56.dp, bottom = 12.dp, end = 3.dp),
                style = wdwScrollbarStyle()
            )
        }

        // Floating circular close pill stays pinned top-right while scrolling
        WdwModalCloseButton(
            onClick = onCloseClick,
            overMedia = true,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp),
        )
    }

    // QR code dialog
    if (showQrDialog) {
        QrCodeDialog(
            url = shareUrl,
            title = event.name,
            onDismiss = { setShowQrDialog(false) }
        )
    }
}

@Composable
private fun EventMetaCell(
    label: String,
    value: String,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
fun EventDetailRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val accent = wdwAccentColor()
    val annotatedValue = remember(value, accent) {
        buildAnnotatedString {
            var cursor = 0
            for (match in EVENTS_URL_REGEX.findAll(value)) {
                if (match.range.first > cursor) {
                    append(value.substring(cursor, match.range.first))
                }
                val rawUrl = match.value.trimEnd('.', ',', ';', '!')
                withLink(
                    LinkAnnotation.Url(
                        url = rawUrl,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = accent,
                                textDecoration = TextDecoration.Underline,
                                fontWeight = FontWeight.Medium,
                            )
                        )
                    )
                ) {
                    append(rawUrl)
                }
                val trailing = match.value.removePrefix(rawUrl)
                if (trailing.isNotEmpty()) append(trailing)
                cursor = match.range.last + 1
            }
            if (cursor < value.length) {
                append(value.substring(cursor))
            }
        }
    }
    Column(modifier = modifier.padding(vertical = 4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = annotatedValue,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaGallery(
    mediaItems: List<MediaItem>,
    galleryOpenOverride: Boolean? = null,
    galleryPageIndexOverride: Int? = null,
    savedCarouselIndex: Int = 0,
    onOpenGallery: ((Int) -> Unit)? = null,
    onGalleryPageChange: ((Int) -> Unit)? = null,
    onCarouselIndexChange: ((Int) -> Unit)? = null,
    onCloseGallery: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (mediaItems.isEmpty()) return
    var localShowGallery by rememberSaveable { mutableStateOf(false) }
    var localSelectedIndex by rememberSaveable { mutableStateOf(0) }
    val showGallery = galleryOpenOverride ?: localShowGallery
    val selectedIndex = (galleryPageIndexOverride ?: localSelectedIndex)
        .coerceIn(0, mediaItems.lastIndex)
    val clampedCarouselIndex = savedCarouselIndex.coerceIn(0, mediaItems.lastIndex)
    val carouselState = rememberCarouselState(initialItem = clampedCarouselIndex) {
        mediaItems.size
    }
    val latestOnCarouselIndexChange by rememberUpdatedState(onCarouselIndexChange)

    LaunchedEffect(carouselState) {
        snapshotFlow { carouselState.currentItem }
            .distinctUntilChanged()
            .collect { itemIndex ->
                latestOnCarouselIndexChange?.invoke(itemIndex)
            }
    }

    val carouselScope = rememberCoroutineScope()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(124.dp)
            .padding(vertical = 8.dp),
    ) {
        HorizontalMultiBrowseCarousel(
            state = carouselState,
            preferredItemWidth = 148.dp,
            itemSpacing = 10.dp,
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.fillMaxSize(),
        ) { index ->
            val mediaItem = mediaItems.getOrNull(index) ?: return@HorizontalMultiBrowseCarousel
            MediaItemThumbnail(
                mediaItem = mediaItem,
                modifier = Modifier
                    .fillMaxSize()
                    .maskClip(RoundedCornerShape(14.dp)),
                onClick = {
                    if (onOpenGallery != null) {
                        onOpenGallery(index)
                    } else {
                        localSelectedIndex = index
                        localShowGallery = true
                    }
                }
            )
        }
        if (mediaItems.size > 2) {
            if (carouselState.currentItem > 0) {
                IconButton(
                    onClick = {
                        val target = (carouselState.currentItem - 1).coerceAtLeast(0)
                        carouselScope.launch { carouselState.animateScrollToItem(target) }
                    },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 4.dp)
                        .size(32.dp)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Previous media",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (carouselState.currentItem < mediaItems.lastIndex) {
                IconButton(
                    onClick = {
                        val target = (carouselState.currentItem + 1).coerceAtMost(mediaItems.lastIndex)
                        carouselScope.launch { carouselState.animateScrollToItem(target) }
                    },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 4.dp)
                        .size(32.dp)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Next media",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }

    if (showGallery) {
        GalleryViewer(
            mediaItems = mediaItems,
            initialPage = selectedIndex,
            onPageChange = { page ->
                if (onGalleryPageChange != null) {
                    onGalleryPageChange(page)
                } else {
                    localSelectedIndex = page
                }
            },
            onDismissRequest = {
                if (onCloseGallery != null) {
                    onCloseGallery()
                } else {
                    localShowGallery = false
                }
            }
        )
    }
}

@Composable
fun GalleryViewer(
    mediaItems: List<MediaItem>,
    initialPage: Int,
    onDismissRequest: () -> Unit,
    onPageChange: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val safeInitial = if (mediaItems.isEmpty()) 0 else initialPage.coerceIn(0, mediaItems.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = safeInitial,
        pageCount = { mediaItems.size }
    )
    val coroutineScope = rememberCoroutineScope()
    val latestMediaItems by rememberUpdatedState(mediaItems)
    val latestOnDismiss by rememberUpdatedState(onDismissRequest)
    val latestOnPageChange by rememberUpdatedState(onPageChange)

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .collect { page ->
                latestOnPageChange?.invoke(page)
            }
    }

    WdwOverlayEscapeHandler(
        enabled = true,
        priority = 20,
        onDismiss = { latestOnDismiss() },
    )

    // Keyboard navigation: left/right arrows + Escape
    DisposableEffect(Unit) {
        val listener: (org.w3c.dom.events.Event) -> Unit = { event ->
            val keyEvent = event.unsafeCast<org.w3c.dom.events.KeyboardEvent>()
            when (keyEvent.key) {
                "ArrowLeft" -> {
                    keyEvent.preventDefault()
                    if (pagerState.currentPage > 0) {
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage - 1)
                        }
                    }
                }
                "ArrowRight" -> {
                    keyEvent.preventDefault()
                    if (pagerState.currentPage < latestMediaItems.size - 1) {
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    }
                }
                "Escape" -> {
                    keyEvent.preventDefault()
                    keyEvent.stopImmediatePropagation()
                    latestOnDismiss()
                }
            }
        }
        window.addEventListener("keydown", listener, true)
        onDispose { window.removeEventListener("keydown", listener, true) }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .fillMaxHeight(0.88f),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                // Main pager
                HorizontalPager(
                    state = pagerState,
                    pageSpacing = 16.dp,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val mediaItem = mediaItems.getOrNull(page) ?: return@HorizontalPager
                    when {
                        mediaItem.type == MediaType.IMAGE &&
                                !mediaItem.contentUrl.isNullOrEmpty() -> {
                            WdwAsyncImage(
                                url = mediaItem.contentUrl,
                                contentDescription = "Image ${mediaItem.contentUrl}",
                                decodeWidthPx = 1440,
                                decodeHeightPx = 1080,
                                scale = Scale.FIT,
                                cacheTag = "gallery1440",
                                contentScale = ContentScale.Fit,
                                placeholderColor = Color.Black,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        mediaItem.type == MediaType.VIDEO &&
                                !mediaItem.contentUrl.isNullOrEmpty() -> {
                            KmpVideoPlayer(
                                url = mediaItem.contentUrl,
                                isVisible = pagerState.currentPage == page
                            )
                        }

                        else -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Gray),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Unable to load media", color = Color.White)
                            }
                        }
                    }
                }

                // Image counter (e.g. "3 / 12")
                if (mediaItems.size > 1) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 16.dp)
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${mediaItems.size}",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                }

                // Close button
                IconButton(
                    onClick = onDismissRequest,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = Color.White
                    )
                }

                // Previous arrow
                if (pagerState.currentPage > 0) {
                    IconButton(
                        onClick = {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage - 1)
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(8.dp)
                            .background(
                                Color.Black.copy(alpha = 0.4f),
                                CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Previous",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                // Next arrow
                if (pagerState.currentPage < mediaItems.size - 1) {
                    IconButton(
                        onClick = {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(8.dp)
                            .background(
                                Color.Black.copy(alpha = 0.4f),
                                CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                // Pager indicator
                CustomPagerIndicator(
                    pagerState = pagerState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                )
            }
        }
    }
}

@Composable
fun CustomPagerIndicator(
    pagerState: PagerState,
    modifier: Modifier = Modifier
) {
    val pageCount = pagerState.pageCount

    val currentPage = pagerState.currentPage

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        repeat(pageCount) { index ->
            val isSelected = (index == currentPage)
            val dotSize by animateDpAsState(
                targetValue  = if (isSelected) 12.dp else 8.dp,
                animationSpec = tween(durationMillis = 200),
                label        = "dotSize"
            )
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(if (isSelected) Color.White else Color.Gray)
            )
        }
    }
}

@Composable
fun MediaItemThumbnail(
    mediaItem: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        if (!mediaItem.thumbnailUrl.isNullOrEmpty()) {
            WdwAsyncImage(
                url = mediaItem.thumbnailUrl,
                contentDescription = "${mediaItem.type}' event picture or video",
                decodeWidthPx = 400,
                decodeHeightPx = 400,
                cacheTag = "thumb400",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Gray)
            )
        }

        if (mediaItem.type == MediaType.VIDEO) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = "Play Video",
                tint = Color.White.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(48.dp)
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun KmpVideoPlayer(
    url: String,
    isVisible: Boolean = true,
) {
    var isInViewport by remember { mutableStateOf(true) }
    var videoEl by remember { mutableStateOf<HTMLVideoElement?>(null) }
    var savedTimeSec by rememberSaveable(url) { mutableStateOf(0.0) }

    LaunchedEffect(isInViewport, isVisible) {
        if (!isInViewport || !isVisible) {
            videoEl?.let { video ->
                if (video.currentTime > 0.0) {
                    savedTimeSec = video.currentTime
                }
                video.pause()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 56.dp, vertical = 56.dp)
            .onVisibilityChanged(minFractionVisible = 0.1f) { visible ->
                isInViewport = visible
            },
        contentAlignment = Alignment.Center
    ) {
        if (isVisible) {
            HtmlElementView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp),
                factory = {
                    (document.createElement("video") as HTMLVideoElement).apply {
                        controls = true
                        preload = "metadata"
                        style.width = "100%"
                        style.height = "100%"
                        style.objectFit = "contain"
                        style.backgroundColor = "#000000"
                        setAttribute("data-wdw-src", url)
                        src = url
                        jsRestoreVideoTime(this, savedTimeSec)
                    }.also { videoEl = it }
                },
                update = { video ->
                    videoEl = video
                    if (video.getAttribute("data-wdw-src") != url) {
                        savedTimeSec = 0.0
                        video.setAttribute("data-wdw-src", url)
                        video.src = url
                    }
                },
                onRelease = { video ->
                    if (video.currentTime > 0.0) {
                        savedTimeSec = video.currentTime
                    }
                    if (videoEl === video) videoEl = null
                    video.pause()
                    video.removeAttribute("data-wdw-src")
                    video.removeAttribute("src")
                    video.load()
                }
            )
        }
    }
}

@Composable
fun RSVPComponent(
    event: Event,
    onDismissRequest: () -> Unit,
    onSubmit: (RSVPRequest) -> Unit,
    isCompactScreen: Boolean,
    uiState: LoginUIState,
    userProfileData: UserProfileData?,
    existingRsvp: RSVPRequest?,
    showProgressBar: Boolean,
    modifier: Modifier = Modifier,
    draftUserEmail: String? = null,
) {
    val (profileDataFirstName, profileDataLastName) = splitFullName(userProfileData?.name)
    val effectiveDraftUserEmail = draftUserEmail ?: userProfileData?.email
    val draftKey = remember(event.id, effectiveDraftUserEmail) {
        rsvpDraftKey(event.id, effectiveDraftUserEmail)
    }
    val restoredDraft = remember(draftKey) {
        loadRsvpFormDraft(draftKey)
    }
    val formKey = "${event.id}_${effectiveDraftUserEmail.orEmpty()}"

    val defaultFirstName = existingRsvp?.firstName ?: profileDataFirstName
    val defaultLastName = existingRsvp?.lastName ?: profileDataLastName
    val defaultEmail = existingRsvp?.email
        ?: userProfileData?.email?.takeIf { it.isNotBlank() }
        ?: effectiveDraftUserEmail.orEmpty()
    val defaultPhone = normalizeNanpPhoneDigits(existingRsvp?.phoneNumber)
        .ifEmpty { normalizeNanpPhoneDigits(userProfileData?.phone) }
    val defaultGuestsCount = (existingRsvp?.guestsCount ?: 0).coerceIn(0, 10)
    val defaultAllowUpdates = existingRsvp?.allowUpdates ?: true
    val defaultGuestsCountText = defaultGuestsCount.toString()

    var firstName by rememberSaveable(formKey) {
        mutableStateOf(restoredDraft?.firstName ?: defaultFirstName)
    }
    var lastName by rememberSaveable(formKey) {
        mutableStateOf(restoredDraft?.lastName ?: defaultLastName)
    }
    var email by rememberSaveable(formKey) {
        mutableStateOf<String?>(
            restoredDraft?.email ?: defaultEmail.takeIf { it.isNotEmpty() }
        )
    }
    var phoneNumber by rememberSaveable(formKey) {
        mutableStateOf(
            restoredDraft?.phoneNumber?.let(::normalizeNanpPhoneDigits) ?: defaultPhone
        )
    }
    var guestsCount by rememberSaveable(formKey) {
        mutableStateOf((restoredDraft?.guestsCount ?: defaultGuestsCount).coerceIn(0, 10))
    }
    var allowUpdates by rememberSaveable(formKey) {
        mutableStateOf(restoredDraft?.allowUpdates ?: defaultAllowUpdates)
    }
    var guestsCountText by rememberSaveable(formKey) {
        mutableStateOf(restoredDraft?.guestsCountText ?: defaultGuestsCountText)
    }

    // Hydrate untouched fields when userProfileData / existingRsvp resolves asynchronously
    // after the RSVP modal is already open, without overwriting any user-edited field.
    var lastDefaultFirstName by remember(formKey) { mutableStateOf(defaultFirstName) }
    var lastDefaultLastName by remember(formKey) { mutableStateOf(defaultLastName) }
    var lastDefaultEmail by remember(formKey) { mutableStateOf(defaultEmail) }
    var lastDefaultPhone by remember(formKey) { mutableStateOf(defaultPhone) }
    var lastDefaultGuestsCount by remember(formKey) { mutableIntStateOf(defaultGuestsCount) }
    var lastDefaultAllowUpdates by remember(formKey) { mutableStateOf(defaultAllowUpdates) }
    LaunchedEffect(
        formKey,
        defaultFirstName,
        defaultLastName,
        defaultEmail,
        defaultPhone,
        defaultGuestsCount,
        defaultAllowUpdates,
    ) {
        if (restoredDraft == null) {
            if (firstName == lastDefaultFirstName && defaultFirstName != lastDefaultFirstName) {
                firstName = defaultFirstName
            }
            if (lastName == lastDefaultLastName && defaultLastName != lastDefaultLastName) {
                lastName = defaultLastName
            }
            if ((email ?: "") == lastDefaultEmail && defaultEmail != lastDefaultEmail) {
                email = defaultEmail
            }
            if (phoneNumber == lastDefaultPhone && defaultPhone != lastDefaultPhone) {
                phoneNumber = defaultPhone
            }
            if (guestsCount == lastDefaultGuestsCount &&
                guestsCountText == lastDefaultGuestsCount.toString() &&
                defaultGuestsCount != lastDefaultGuestsCount
            ) {
                guestsCount = defaultGuestsCount
                guestsCountText = defaultGuestsCount.toString()
            }
            if (allowUpdates == lastDefaultAllowUpdates &&
                defaultAllowUpdates != lastDefaultAllowUpdates
            ) {
                allowUpdates = defaultAllowUpdates
            }
        }
        lastDefaultFirstName = defaultFirstName
        lastDefaultLastName = defaultLastName
        lastDefaultEmail = defaultEmail
        lastDefaultPhone = defaultPhone
        lastDefaultGuestsCount = defaultGuestsCount
        lastDefaultAllowUpdates = defaultAllowUpdates
    }

    LaunchedEffect(
        draftKey,
        firstName,
        lastName,
        email,
        phoneNumber,
        guestsCount,
        guestsCountText,
        allowUpdates,
    ) {
        val currentEmail = email ?: ""
        val isModified = firstName != defaultFirstName ||
            lastName != defaultLastName ||
            currentEmail != defaultEmail ||
            phoneNumber != defaultPhone ||
            guestsCount != defaultGuestsCount ||
            guestsCountText != defaultGuestsCountText ||
            allowUpdates != defaultAllowUpdates
        if (isModified) {
            saveRsvpFormDraft(
                draftKey,
                RsvpFormDraft(
                    firstName = firstName,
                    lastName = lastName,
                    email = currentEmail,
                    phoneNumber = phoneNumber,
                    guestsCount = guestsCount,
                    guestsCountText = guestsCountText,
                    allowUpdates = allowUpdates,
                ),
            )
        } else {
            DraftStorage.remove(draftKey)
        }
    }

    var firstNameError by rememberSaveable(formKey) { mutableStateOf("") }
    var lastNameError by rememberSaveable(formKey) { mutableStateOf("") }
    var emailError by rememberSaveable(formKey) { mutableStateOf("") }
    var phoneError by rememberSaveable(formKey) { mutableStateOf("") }
    var guestsError by rememberSaveable(formKey) { mutableStateOf("") }

    fun validateAndSubmit() {
        var valid = true
        val trimmedFirst = firstName.trim()
        val trimmedLast = lastName.trim()
        val trimmedEmail = (email ?: "").trim()
        val digitsPhone = normalizeNanpPhoneDigits(phoneNumber)
        val parsedGuests = guestsCountText.trim().toIntOrNull()

        if (trimmedFirst.isBlank()) {
            firstNameError = "First name is required"
            valid = false
        }
        if (trimmedLast.isBlank()) {
            lastNameError = "Last name is required"
            valid = false
        }
        if (!isValidEmailFormat(trimmedEmail)) {
            emailError = "Valid email is required"
            valid = false
        }
        if (digitsPhone.length < 10) {
            phoneError = "10-digit phone number is required"
            valid = false
        }
        if (parsedGuests == null || parsedGuests !in 0..10) {
            guestsError = "Enter 0–10"
            valid = false
        }
        if (!valid) {
            hapticVibrate(HapticDuration.HEAVY, HapticCategory.ALERTS)
            return
        }
        val finalGuests = parsedGuests ?: 0
        guestsCount = finalGuests
        onSubmit(
            RSVPRequest(
                eventId = event.id,
                firstName = trimmedFirst,
                lastName = trimmedLast,
                email = trimmedEmail,
                phoneNumber = digitsPhone,
                allowUpdates = allowUpdates,
                guestsCount = finalGuests
            )
        )
    }

    val listState = rememberWdwLazyListState()
    val firstNameField = remember(formKey) {
        movableContentOf<RsvpFieldParams> { p ->
            val focusMod = rememberMovableRsvpFocusModifier(p.isCompactLayout)
            WdwOutlinedTextField(
                value = p.value,
                onValueChange = p.onValueChange,
                label = { Text("First Name", color = MaterialTheme.colorScheme.onSurface) },
                isError = p.error.isNotEmpty(),
                supportingText = {
                    if (p.error.isNotEmpty()) {
                        Text(text = p.error, color = MaterialTheme.colorScheme.error)
                    }
                },
                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                modifier = p.modifier.then(focusMod),
            )
        }
    }
    val lastNameField = remember(formKey) {
        movableContentOf<RsvpFieldParams> { p ->
            val focusMod = rememberMovableRsvpFocusModifier(p.isCompactLayout)
            WdwOutlinedTextField(
                value = p.value,
                onValueChange = p.onValueChange,
                label = { Text("Last Name", color = MaterialTheme.colorScheme.onSurface) },
                isError = p.error.isNotEmpty(),
                supportingText = {
                    if (p.error.isNotEmpty()) {
                        Text(text = p.error, color = MaterialTheme.colorScheme.error)
                    }
                },
                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                modifier = p.modifier.then(focusMod),
            )
        }
    }
    val emailField = remember(formKey) {
        movableContentOf<RsvpFieldParams> { p ->
            val focusMod = rememberMovableRsvpFocusModifier(p.isCompactLayout)
            WdwOutlinedTextField(
                value = p.value,
                onValueChange = p.onValueChange,
                label = { Text("Email", color = MaterialTheme.colorScheme.onSurface) },
                isError = p.error.isNotEmpty(),
                supportingText = {
                    if (p.error.isNotEmpty()) {
                        Text(text = p.error, color = MaterialTheme.colorScheme.error)
                    }
                },
                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                modifier = p.modifier.then(focusMod),
            )
        }
    }
    val phoneField = remember(formKey) {
        movableContentOf<RsvpFieldParams> { p ->
            val focusMod = rememberMovableRsvpFocusModifier(p.isCompactLayout)
            WdwPhoneOutlinedTextField(
                phone = p.value,
                onPhoneChange = p.onValueChange,
                label = { Text("Phone Number", color = MaterialTheme.colorScheme.onSurface) },
                isError = p.error.isNotEmpty(),
                supportingText = {
                    if (p.error.isNotEmpty()) {
                        Text(text = p.error, color = MaterialTheme.colorScheme.error)
                    }
                },
                modifier = p.modifier.then(focusMod),
            )
        }
    }
    val guestsStepperSlot = remember(formKey) {
        movableContentOf<RsvpGuestsParams> { p ->
            val focusMod = rememberMovableRsvpFocusModifier(p.isCompactLayout)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                    elevation = CardDefaults.cardElevation(4.dp),
                    modifier = Modifier.clickable {
                        if (p.guestsCount > 0) {
                            p.onGuestsCountChange((p.guestsCount - 1).toString())
                        }
                    }
                ) {
                    Icon(
                        imageVector = WdwIcons.Remove,
                        contentDescription = "Decrease guests count",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                WdwOutlinedTextField(
                    value = p.guestsCountText,
                    onValueChange = p.onGuestsCountChange,
                    label = { Text("Guests") },
                    isError = p.guestsError.isNotEmpty(),
                    supportingText = {
                        if (p.guestsError.isNotEmpty()) {
                            Text(p.guestsError, color = MaterialTheme.colorScheme.error)
                        }
                    },
                    lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(80.dp).then(focusMod)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                    elevation = CardDefaults.elevatedCardElevation(4.dp),
                    modifier = Modifier.clickable {
                        if (p.guestsCount < 10) {
                            p.onGuestsCountChange((p.guestsCount + 1).toString())
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Increase guests count",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    val onGuestsCountChange: (String) -> Unit = { newVal ->
        guestsError = ""
        if (newVal.isEmpty()) {
            guestsCountText = ""
            guestsCount = 0
        } else {
            newVal.toIntOrNull()?.let { parsed ->
                if (parsed in 0..10) {
                    guestsCountText = newVal
                    guestsCount = parsed
                }
            }
        }
    }

    Dialog(onDismissRequest = onDismissRequest) {
        Column(modifier = modifier) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        item(key = "rsvp_image") {
                            Card(
                                elevation = CardDefaults.elevatedCardElevation(4.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(200.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    WdwAsyncImage(
                                        url = event.imageUrl,
                                        contentDescription = "${event.name}'s picture",
                                        decodeWidthPx = 800,
                                        decodeHeightPx = 450,
                                        cacheTag = "card800x450",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }

                        item(key = "rsvp_title") {
                            Text(
                                text = "RSVP for ${event.name}",
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .fillMaxWidth()
                            )
                        }

                        item(key = "rsvp_contact_heading") {
                            Text(
                                text = "Your contact information",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                            )
                        }

                        item(key = "rsvp_updates_toggle") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .toggleable(
                                        value = allowUpdates,
                                        onValueChange = { allowUpdates = it },
                                        role = Role.Checkbox
                                    )
                                    .padding(horizontal = 8.dp)
                                    .height(56.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = allowUpdates,
                                    onCheckedChange = { allowUpdates = it }
                                )
                                Text(
                                    text = "Keep me updated on WDW events",
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                        }

                        item(key = "rsvp_names") {
                            val firstParams = RsvpFieldParams(
                                value = firstName,
                                error = firstNameError,
                                isCompactLayout = isCompactScreen,
                                onValueChange = {
                                    firstName = it
                                    firstNameError = ""
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            val lastParams = RsvpFieldParams(
                                value = lastName,
                                error = lastNameError,
                                isCompactLayout = isCompactScreen,
                                onValueChange = {
                                    lastName = it
                                    lastNameError = ""
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (isCompactScreen) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    firstNameField(firstParams)
                                    lastNameField(lastParams)
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    firstNameField(firstParams.copy(modifier = Modifier.weight(1f)))
                                    lastNameField(lastParams.copy(modifier = Modifier.weight(1f)))
                                }
                            }
                        }

                        item(key = "rsvp_contact_fields") {
                            val emailParams = RsvpFieldParams(
                                value = email ?: "",
                                error = emailError,
                                isCompactLayout = isCompactScreen,
                                onValueChange = {
                                    email = it
                                    emailError = ""
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            val phoneParams = RsvpFieldParams(
                                value = phoneNumber,
                                error = phoneError,
                                isCompactLayout = isCompactScreen,
                                onValueChange = {
                                    phoneNumber = normalizeNanpPhoneDigits(it)
                                    phoneError = ""
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (isCompactScreen) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    emailField(emailParams)
                                    phoneField(phoneParams)
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    emailField(emailParams.copy(modifier = Modifier.weight(1f)))
                                    phoneField(phoneParams.copy(modifier = Modifier.weight(1f)))
                                }
                            }
                        }

                        item(key = "rsvp_guests") {
                            val guestsParams = RsvpGuestsParams(
                                guestsCount = guestsCount,
                                guestsCountText = guestsCountText,
                                guestsError = guestsError,
                                isCompactLayout = isCompactScreen,
                                onGuestsCountChange = onGuestsCountChange,
                            )
                            if (isCompactScreen) {
                                Column {
                                    Text("Number of guests: ", style = MaterialTheme.typography.bodyLarge)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    guestsStepperSlot(guestsParams)
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Number of guests: ", style = MaterialTheme.typography.bodyLarge)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    guestsStepperSlot(guestsParams)
                                }
                            }
                        }

                        item(key = "rsvp_submit") {
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = { validateAndSubmit() },
                                enabled = !showProgressBar && uiState is LoginUIState.Authenticated,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                                colors = wdwPrimaryButtonColors(),
                            ) {
                                if (showProgressBar) {
                                    androidx.compose.material3.CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                } else {
                                    Text(
                                        text = if (uiState is LoginUIState.Authenticated) {
                                            "Submit"
                                        } else {
                                            "Log in to RSVP"
                                        }
                                    )
                                }
                            }
                        }
                    }
                    AnimatedVisibility(showProgressBar) {
                        LinearProgressBar()
                    }
                }
            }
        }
    }
}


// Backward-compatible: handles "2025, 3, 19" AND "2025-03-19"
fun stringToDate(date: String): WdwLocalDate? = date.toEventLocalDate()

private fun formatDate(date: WdwLocalDate): String = date.toDisplayString()


sealed class SubmissionStatus {
    object Idle : SubmissionStatus()
    object InProgress : SubmissionStatus()
    object Success : SubmissionStatus()
    data class Failure(val errorMessage: String) : SubmissionStatus()
}
