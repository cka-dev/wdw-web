package net.winedownwednesday.web.composables

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import net.winedownwednesday.web.vibrate
import net.winedownwednesday.web.data.Event
import net.winedownwednesday.web.data.MediaItem
import net.winedownwednesday.web.data.MediaType
import net.winedownwednesday.web.data.models.RSVPRequest
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.data.network.ApiResult
import net.winedownwednesday.web.data.network.NetworkMonitor
import net.winedownwednesday.web.ui.icons.WdwIcons
import net.winedownwednesday.web.utils.toDisplayString
import net.winedownwednesday.web.utils.toEventDisplayDate
import net.winedownwednesday.web.utils.toEventLocalDate
import net.winedownwednesday.web.viewmodels.AuthPageViewModel
import net.winedownwednesday.web.viewmodels.EventsPageViewModel
import net.winedownwednesday.web.viewmodels.LoginUIState
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import org.w3c.dom.HTMLVideoElement
import wdw_web.composeapp.generated.resources.Res
import wdw_web.composeapp.generated.resources.placeholder


private val EVENTS_NON_ALNUM_REGEX = Regex("[^a-zA-Z0-9]")
private val EVENTS_WHITESPACE_REGEX = Regex("\\s+")
private val EVENTS_NON_DIGIT_REGEX = Regex("[^0-9]")
private val EVENTS_EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

@Composable
fun EventsPage(
    sizeInfo: WindowSizeInfo,
    authPageViewModel: AuthPageViewModel,
    uiState: LoginUIState
) {
    val viewModel: EventsPageViewModel = koinInject()

    val upcomingEvents by viewModel.upcomingEvents.collectAsStateWithLifecycle()
    val pastEvents by viewModel.pastEvents.collectAsStateWithLifecycle()
    val isLoadingEvents by viewModel.isLoading.collectAsStateWithLifecycle()
    val eventsLastError by viewModel.lastError.collectAsStateWithLifecycle()
    val pendingEventName by viewModel.pendingEventName.collectAsStateWithLifecycle()
    val pendingEventId by viewModel.pendingEventId.collectAsStateWithLifecycle()

    val showUpcoming by viewModel.showUpcoming.collectAsStateWithLifecycle()

    val selectedEvent by viewModel.selectedEvent.collectAsStateWithLifecycle()
    val userProfileData by authPageViewModel.profileData.collectAsStateWithLifecycle()
    val isFetchingProfile by authPageViewModel.isFetchingProfile.collectAsStateWithLifecycle()
    val profileFetchFailed by authPageViewModel.profileFetchFailed.collectAsStateWithLifecycle()
    val flags = LocalFeatureFlags.current
    val isUserAuthenticated = uiState is LoginUIState.Authenticated
    val pageScope = rememberCoroutineScope()

    var eventForRsvp by remember { mutableStateOf<Event?>(null) }
    var isSubmittingRsvp by remember { mutableStateOf(false) }
    var rsvpSuccessToast by remember { mutableStateOf<String?>(null) }
    var rsvpErrorToast by remember { mutableStateOf<String?>(null) }

    val attemptOpenRsvp: (Event) -> Unit = { targetEvent ->
        if (!isSubmittingRsvp) {
            hapticVibrate(HapticDuration.MEDIUM, HapticCategory.ALERTS)
            when {
                !isUserAuthenticated -> {
                    window.alert("You need to register or log in to RSVP.")
                }
                flags.onboardingEnforcement &&
                    userProfileData == null &&
                    isFetchingProfile -> {
                    window.alert(
                        "Still loading your profile. Please try again in a moment."
                    )
                }
                flags.onboardingEnforcement &&
                    userProfileData == null &&
                    profileFetchFailed -> {
                    val userEmail = authPageViewModel.email.value
                    if (NetworkMonitor.isOnline.value && userEmail.isNotBlank()) {
                        authPageViewModel.fetchProfile(userEmail, force = true)
                        window.alert(
                            "Unable to load your profile right now. Retrying — please try again in a moment."
                        )
                    } else {
                        window.alert(
                            "You're offline and unable to load your profile. Please reconnect and try again."
                        )
                    }
                }
                flags.onboardingEnforcement && userProfileData?.isOnboardingComplete != true -> {
                    window.alert(
                        "Please complete your profile and verify your email before you can RSVP."
                    )
                }
                else -> {
                    eventForRsvp = targetEvent
                }
            }
        }
    }

    // Auto-select an event by name when navigated from a Vino card
    androidx.compose.runtime.LaunchedEffect(upcomingEvents, pastEvents, pendingEventName) {
        val name = pendingEventName ?: return@LaunchedEffect
        val allEventsFlat = (upcomingEvents ?: emptyList()) + (pastEvents ?: emptyList())
        val match = allEventsFlat.firstOrNull { it.name.equals(name, ignoreCase = true) }
        if (match != null) {
            // Switch to the right tab so the user sees the card highlighted
            viewModel.setShowUpcoming((upcomingEvents ?: emptyList()).contains(match))
            viewModel.setSelectedEvent(match)
            viewModel.clearPendingEventName()
        }
    }

    // Auto-select an event by ID when navigated from a shared deep link
    androidx.compose.runtime.LaunchedEffect(upcomingEvents, pastEvents, pendingEventId) {
        val id = pendingEventId ?: return@LaunchedEffect
        val allEventsFlat = (upcomingEvents ?: emptyList()) + (pastEvents ?: emptyList())
        val match = allEventsFlat.firstOrNull { it.id == id }
        if (match != null) {
            viewModel.setShowUpcoming((upcomingEvents ?: emptyList()).contains(match))
            viewModel.setSelectedEvent(match)
            viewModel.clearPendingEventId()
        }
    }

    val isTouchDevice = LocalIsTouchDevice.current
    var isRefreshing by remember { mutableStateOf(false) }

    val eventsContent: @Composable () -> Unit = {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(color = MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics {
                    heading()
                    contentDescription = if (showUpcoming) "Upcoming Events" else "Past Events"
                }
            )

            WdwConnectedToggleGroup(
                options = listOf("Upcoming Events", "Past Events"),
                selectedIndex = if (showUpcoming) 0 else 1,
                onSelect = { idx -> viewModel.setShowUpcoming(idx == 0) },
            )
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
        val gridState = rememberWdwLazyGridState()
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
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    OfflineOrErrorState(
                        title = "Couldn't load Gatherings",
                        subtitle = eventsLastError ?: "Check your connection and try again.",
                        onRetry = { viewModel.refresh {} },
                    )
                }
            } else if (eventsToDisplay.isNullOrEmpty()) {
                // Empty state — centered in the available space
                Box(
                    modifier = Modifier.fillMaxSize(),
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
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = colMinSize),
                state = gridState,
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp,
                    top = 16.dp, bottom = 120.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxSize()
            ) {
                    itemsIndexed(
                        items = eventsToDisplay,
                        key = { _, event -> event.id },
                        contentType = { _, _ -> "event_card" },
                    ) { index, event ->
                        val userHasRsvped = remember(userProfileData, event.id) {
                            authPageViewModel.hasUserRsvped(event.id)
                        }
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
                                viewModel = viewModel,
                                authPageViewModel = authPageViewModel,
                                showUpcoming = showUpcoming,
                                userHasRsvped = userHasRsvped,
                                userEmail = userProfileData?.email,
                                isSelected = selectedEvent?.id == event.id,
                                onRsvpClick = {
                                    attemptOpenRsvp(event)
                                },
                            )
                        }
                    }
                }
            }
            VerticalScrollbar(
                adapter  = rememberScrollbarAdapter(gridState),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(end = 4.dp),
                style = wdwScrollbarStyle()
            )
        }
    }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (isTouchDevice) {
            WdwPullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = {
                    isRefreshing = true
                    viewModel.refresh { isRefreshing = false }
                },
                modifier = Modifier.fillMaxSize()
            ) { eventsContent() }
        } else {
            eventsContent()
        }

        var lastSelectedEvent by remember { mutableStateOf<Event?>(null) }
        if (selectedEvent != null) {
            lastSelectedEvent = selectedEvent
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
                if (sizeInfo.useCompactNav) {
                    CompactScreenEventDetailPopup(
                        event = event,
                        isDetailVisible = isDetailVisible,
                        onDismissRequest = { viewModel.setSelectedEvent(null) },
                        onRsvpClick = { attemptOpenRsvp(event) },
                        userHasRsvped = authPageViewModel.hasUserRsvped(event.id),
                    )
                } else {
                    LargeScreenEventDetailPopup(
                        selectedEvent = event,
                        isDetailVisible = isDetailVisible,
                        onDismissRequest = { viewModel.setSelectedEvent(null) },
                        onRsvpClick = { attemptOpenRsvp(event) },
                        userHasRsvped = authPageViewModel.hasUserRsvped(event.id),
                    )
                }
            }
        }
    }

    // Hoisted RSVP modal at page level so deep-link and EventPromoDialog CTAs work even for off-screen cards
    val rsvpTarget = eventForRsvp
    if (rsvpTarget != null) {
        val targetHasRsvped = authPageViewModel.hasUserRsvped(rsvpTarget.id)
        RSVPComponent(
            onDismissRequest = {
                if (!isSubmittingRsvp) eventForRsvp = null
            },
            event = rsvpTarget,
            existingRsvp = if (targetHasRsvped) {
                authPageViewModel.getRsvpForEvent(rsvpTarget.id)
            } else null,
            isCompactScreen = sizeInfo.useCompactNav,
            uiState = uiState,
            userProfileData = userProfileData,
            showProgressBar = isSubmittingRsvp,
            onSubmit = { rsvpRequest ->
                if (isSubmittingRsvp) return@RSVPComponent
                if (!NetworkMonitor.isOnline.value) {
                    hapticVibrate(HapticDuration.HEAVY, HapticCategory.ALERTS)
                    rsvpErrorToast = "You're offline. Reconnect to submit your RSVP."
                    pageScope.launch {
                        delay(3500)
                        rsvpErrorToast = null
                    }
                    return@RSVPComponent
                }
                isSubmittingRsvp = true
                val prevProfileSnapshot = authPageViewModel.applyOptimisticRsvp(rsvpRequest)
                // Close immediately for snappy optimistic feedback; revert if server rejects
                eventForRsvp = null
                viewModel.addRsvpToEvent(rsvpRequest) { result ->
                    when (result) {
                        is ApiResult.Success -> {
                            authPageViewModel.saveRsvpInProfile(rsvpRequest) { profileOk ->
                                isSubmittingRsvp = false
                                if (!profileOk) {
                                    val emailToRefresh = userProfileData?.email ?: rsvpRequest.email
                                    if (emailToRefresh.isNotBlank()) {
                                        authPageViewModel.fetchProfile(emailToRefresh, force = true)
                                    }
                                }
                                hapticVibrate(HapticDuration.MEDIUM, HapticCategory.ALERTS)
                                rsvpSuccessToast = "RSVP submitted successfully!"
                                pageScope.launch {
                                    delay(2500)
                                    rsvpSuccessToast = null
                                }
                            }
                        }
                        is ApiResult.Error -> {
                            isSubmittingRsvp = false
                            authPageViewModel.restoreProfileSnapshot(prevProfileSnapshot)
                            hapticVibrate(HapticDuration.HEAVY, HapticCategory.ALERTS)
                            rsvpErrorToast = result.message
                            pageScope.launch {
                                delay(3500)
                                rsvpErrorToast = null
                            }
                        }
                    }
                }
            }
        )
    }

    rsvpSuccessToast?.let { msg -> Toast(message = msg) }
    rsvpErrorToast?.let { msg -> Toast(message = msg) }
}

@Composable
fun EventCard(
    event: Event,
    onEventSelectedChange: (Event) -> Unit = {},
    viewModel: EventsPageViewModel,
    authPageViewModel: AuthPageViewModel,
    showUpcoming: Boolean,
    userHasRsvped: Boolean,
    userEmail: String?,
    onRsvpClick: () -> Unit,
    isSelected: Boolean = false,
    modifier: Modifier = Modifier
) {
    val buttonLabel = when {
        userHasRsvped -> "Modify Your RSVP"
        else -> "RSVP"
    }

    val showSuccessToast = remember { mutableStateOf(false) }
    val showErrorToast = remember { mutableStateOf(false) }
    val successToastMessage = remember { mutableStateOf("RSVP submitted successfully!") }
    val errorToastMessage = remember {
        mutableStateOf("Failed to submit RSVP. Please try again.")
    }

    val coroutineScope = rememberCoroutineScope()

    Card(
        modifier = Modifier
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
                    Image(
                        painter = painterResource(Res.drawable.placeholder),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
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

            Text(
                text = "Location: ${event.location}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                minLines = 1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Date: ${event.date.toEventDisplayDate()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                minLines = 1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            )
            {
                val flags = LocalFeatureFlags.current

                // Cancel RSVP button (only when RSVPd + flag on)
                if (userHasRsvped && flags.rsvpCancellation && showUpcoming) {
                    var showCancelConfirm by remember { mutableStateOf(false) }
                    var isCancelling by remember { mutableStateOf(false) }

                    Button(
                        enabled = !isCancelling,
                        onClick = { showCancelConfirm = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            contentColor = Color(0xFFE53935)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp, Color(0xFFE53935)
                        ),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text(
                            text = if (isCancelling) "Cancelling…"
                                   else "Cancel RSVP"
                        )
                    }

                    if (showCancelConfirm) {
                        Dialog(onDismissRequest = { showCancelConfirm = false }) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Cancel Registration?",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Are you sure you want to cancel " +
                                            "your registration for " +
                                            "\"${event.name}\"?",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                            .copy(alpha = 0.7f),
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(20.dp))
                                    Row(
                                        horizontalArrangement =
                                            Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Button(
                                            onClick = {
                                                showCancelConfirm = false
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme
                                                    .colorScheme.surfaceVariant,
                                                contentColor = MaterialTheme
                                                    .colorScheme.onSurface
                                            ),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Keep")
                                        }
                                        Button(
                                            onClick = {
                                                val email = userEmail
                                                if (email.isNullOrBlank()) {
                                                    showCancelConfirm = false
                                                    errorToastMessage.value =
                                                        "Unable to cancel. " +
                                                        "Please try again."
                                                    showErrorToast.value = true
                                                    coroutineScope.launch {
                                                        delay(2000)
                                                        showErrorToast.value =
                                                            false
                                                    }
                                                    return@Button
                                                }
                                                if (!NetworkMonitor.isOnline.value) {
                                                    showCancelConfirm = false
                                                    errorToastMessage.value =
                                                        "You're offline. Reconnect to cancel your RSVP."
                                                    showErrorToast.value = true
                                                    coroutineScope.launch {
                                                        delay(2500)
                                                        showErrorToast.value = false
                                                    }
                                                    return@Button
                                                }
                                                showCancelConfirm = false
                                                isCancelling = true
                                                val prevSnapshot = authPageViewModel
                                                    .applyOptimisticCancelRsvp(event.id)
                                                viewModel.cancelRsvpForEvent(
                                                    event.id, email
                                                ) { serverOk ->
                                                    if (serverOk) {
                                                        authPageViewModel
                                                            .removeRsvpFromProfile(
                                                                event.id
                                                            ) { profileOk ->
                                                            isCancelling = false
                                                            if (!profileOk) {
                                                                authPageViewModel.fetchProfile(
                                                                    email,
                                                                    force = true
                                                                )
                                                            }
                                                            hapticVibrate(
                                                                HapticDuration
                                                                    .MEDIUM,
                                                                HapticCategory
                                                                    .ALERTS
                                                            )
                                                            successToastMessage
                                                                .value =
                                                                "Registration " +
                                                                "cancelled."
                                                            showSuccessToast
                                                                .value = true
                                                            coroutineScope
                                                                .launch {
                                                                delay(2000)
                                                                showSuccessToast
                                                                    .value =
                                                                    false
                                                            }
                                                        }
                                                    } else {
                                                        isCancelling = false
                                                        authPageViewModel
                                                            .restoreProfileSnapshot(prevSnapshot)
                                                        hapticVibrate(
                                                            HapticDuration.HEAVY,
                                                            HapticCategory.ALERTS
                                                        )
                                                        errorToastMessage
                                                            .value =
                                                            "Failed to cancel. " +
                                                            "Please try again."
                                                        showErrorToast
                                                            .value = true
                                                        coroutineScope.launch {
                                                            delay(2000)
                                                            showErrorToast
                                                                .value = false
                                                        }
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor =
                                                    Color(0xFFE53935),
                                                contentColor = Color.White
                                            ),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Yes, Cancel")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Button(
                    enabled = showUpcoming,
                    onClick = { onRsvpClick() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = buttonLabel
                    )
                }
            }
        }
    }

    // Toasts for cancel RSVP flow
    if (showSuccessToast.value) {
        Toast(message = successToastMessage.value)
    }
    if (showErrorToast.value) {
        Toast(message = errorToastMessage.value)
    }
}

@Composable
fun LargeScreenEventDetailPopup(
    selectedEvent: Event,
    onDismissRequest: () -> Unit,
    onRsvpClick: () -> Unit,
    userHasRsvped: Boolean = false,
    isDetailVisible: Boolean = true,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismissRequest,
            )
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(min = 480.dp, max = 620.dp)
                .fillMaxWidth(0.9f)
                .fillMaxHeight(0.86f)
                .padding(16.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { /* consume click so it doesn't reach dismissing background */ }
        ) {
            EventDetailContent(
                event = selectedEvent,
                onCloseClick = onDismissRequest,
                onRsvpClick = onRsvpClick,
                userHasRsvped = userHasRsvped,
                isDetailVisible = isDetailVisible,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun CompactScreenEventDetailPopup(
    event: Event,
    onDismissRequest: () -> Unit,
    onRsvpClick: () -> Unit,
    userHasRsvped: Boolean = false,
    isDetailVisible: Boolean = true,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismissRequest,
            )
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.86f)
                .padding(16.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { /* consume click so it doesn't reach dismissing background */ }
        ) {
            EventDetailContent(
                event = event,
                onCloseClick = onDismissRequest,
                onRsvpClick = onRsvpClick,
                userHasRsvped = userHasRsvped,
                isDetailVisible = isDetailVisible,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun EventDetailContent(
    event: Event,
    onCloseClick: () -> Unit,
    onRsvpClick: () -> Unit,
    userHasRsvped: Boolean = false,
    isDetailVisible: Boolean = true,
    modifier: Modifier = Modifier
) {

    var shareConfirmation by remember { mutableStateOf<String?>(null) }
    var showQrDialog by remember { mutableStateOf(false) }
    var showCalendarMenu by remember { mutableStateOf(false) }

    // URL sync: update hash while popup is open without clobbering newly navigated routes
    DisposableEffect(event.id) {
        val hash = "#events?eventId=${event.id}"
        window.history.replaceState(null?.toJsString(), "", hash)
        onDispose {
            val cur = window.location.hash
            if (cur == "#events" || cur.startsWith("#events?")) {
                window.history.replaceState(
                    null?.toJsString(), "", "#events"
                )
            }
        }
    }

    val shareUrl = buildShareUrl("event", event.id.toString())

    val scrollState = rememberScrollState()
    Box(modifier = modifier) {
        SelectionContainer {
        Column(
            modifier = Modifier
                .padding(
                    start = 16.dp, end = 16.dp,
                    top = 16.dp, bottom = 120.dp
                )
                .verticalScroll(scrollState)
                .windowInsetsPadding(WindowInsets.systemBars)
        ) {
            // Title row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = event.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                DisableSelection {
                    IconButton(onClick = onCloseClick) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close"
                        )
                    }
                }
            }

            // Action buttons row — Material 3 Expressive SplitButton for Share + Calendar/QR options
            val shareOrCopy = rememberShareOrCopy()
            DisableSelection {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WdwSplitActionButton(
                    label = if (shareConfirmation != null) "Copied!" else "Share",
                    leadingIcon = if (shareConfirmation != null) Icons.Default.Check else Icons.Default.Share,
                    onPrimaryClick = {
                        val usedNative = shareOrCopy(
                            shareUrl,
                            event.name,
                            "Check out this event: ${event.name}"
                        )
                        shareConfirmation = if (usedNative) null else "Link copied!"
                    },
                    menuExpanded = showCalendarMenu,
                    onMenuExpandedChange = { showCalendarMenu = it },
                    menuContentDescription = "Calendar and QR options",
                    containerColor = if (shareConfirmation != null) Color(0xFF4CAF50) else WdwOrange,
                ) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Add to Google Calendar") },
                        leadingIcon = {
                            Icon(Icons.Default.DateRange, contentDescription = null, tint = WdwOrange)
                        },
                        onClick = {
                            showCalendarMenu = false
                            val url = CalendarUtils.buildGoogleCalendarUrl(
                                title = event.name,
                                date = event.date,
                                time = event.time,
                                location = event.location,
                                description = event.description
                            )
                            if (url.isNotEmpty()) {
                                window.open(url, "_blank")
                            }
                        }
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Download .ics (Apple/Outlook)") },
                        leadingIcon = {
                            Icon(Icons.Default.DateRange, contentDescription = null, tint = WdwOrange)
                        },
                        onClick = {
                            showCalendarMenu = false
                            val ics = CalendarUtils.buildIcsContent(
                                title = event.name,
                                date = event.date,
                                time = event.time,
                                location = event.location,
                                description = event.description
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
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Show QR Code") },
                        leadingIcon = {
                            Icon(WdwIcons.QrCode2, contentDescription = null, tint = WdwOrange)
                        },
                        onClick = {
                            showCalendarMenu = false
                            showQrDialog = true
                        }
                    )
                }
            }
            }

            // Animated share confirmation toast
            if (shareConfirmation != null) {
                androidx.compose.runtime.LaunchedEffect(
                    shareConfirmation
                ) {
                    delay(1500)
                    shareConfirmation = null
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                WdwAsyncImage(
                    url = event.imageUrl,
                    contentDescription = "${event.name} Image",
                    decodeWidthPx = 800,
                    decodeHeightPx = 450,
                    cacheTag = "card800x450",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .wdwSharedElementManaged(
                            key = "event_img_${event.id}",
                            visible = isDetailVisible,
                        )
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(16.dp)),
                    fallback = {
                        Image(
                            painter = painterResource(Res.drawable.placeholder),
                            contentDescription = "${event.name} Image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    },
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Structured 2-column event logistics grid (Compose 1.13 Grid)
            Grid(
                config = {
                    column(minmax(0.dp, 1.fr))
                    column(minmax(0.dp, 1.fr))
                    gap(row = 10.dp, column = 12.dp)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                EventMetaCell(label = "Date", value = event.date.toEventDisplayDate())
                if (!event.time.isNullOrBlank()) {
                    EventMetaCell(label = "Time", value = event.time)
                }
                EventMetaCell(
                    label = "Event Type",
                    value = event.eventType.toString().replace('_', ' '),
                )
                EventMetaCell(label = "Location", value = event.location)
            }

            Spacer(modifier = Modifier.height(12.dp))

            EventDetailRow(
                label = "Description",
                value = event.description
            )

            if (event.wineSelection != null) {
                EventDetailRow(
                    label = "Wine Selection",
                    value = event.wineSelection
                )
            }
            if (event.wineSelector != null) {
                EventDetailRow(
                    label = "Wine Selector",
                    value = event.wineSelector
                )
            }
            if (event.additionalInfo != null) {
                EventDetailRow(
                    label = "Additional Info",
                    value = event.additionalInfo
                )
            }

            val eventLocalDate = event.date.toEventLocalDate()
            if (eventLocalDate != null && eventLocalDate >= Clock.System.now()
                    .toLocalDateTime(
                        TimeZone.currentSystemDefault()
                    ).date
            ) {
                Spacer(modifier = Modifier.height(16.dp))
                DisableSelection {
                    Button(
                        onClick = { onRsvpClick() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (userHasRsvped) "Modify RSVP"
                                   else "Register"
                        )
                    }
                }
            }

            if (event.gallery.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Gallery",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                DisableSelection {
                    MediaGallery(mediaItems = event.gallery)
                }
            }
        }
        }
        VerticalScrollbar(
            adapter  = rememberScrollbarAdapter(scrollState),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(end = 2.dp),
            style = wdwScrollbarStyle()
        )
    }

    // QR code dialog
    if (showQrDialog) {
        QrCodeDialog(
            url = shareUrl,
            title = event.name,
            onDismiss = { showQrDialog = false }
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
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaGallery(
    mediaItems: List<MediaItem>,
    modifier: Modifier = Modifier
) {
    if (mediaItems.isEmpty()) return
    var showGallery by remember { mutableStateOf(false) }
    var selectedIndex by remember { mutableIntStateOf(0) }
    val carouselState = rememberCarouselState { mediaItems.size }

    HorizontalMultiBrowseCarousel(
        state = carouselState,
        preferredItemWidth = 148.dp,
        itemSpacing = 10.dp,
        contentPadding = PaddingValues(horizontal = 8.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(124.dp)
            .padding(vertical = 8.dp),
    ) { index ->
        val mediaItem = mediaItems[index]
        MediaItemThumbnail(
            mediaItem = mediaItem,
            modifier = Modifier
                .fillMaxSize()
                .maskClip(RoundedCornerShape(14.dp)),
            onClick = {
                showGallery = true
                selectedIndex = index
            }
        )
    }

    if (showGallery) {
        GalleryViewer(
            mediaItems = mediaItems,
            initialPage = selectedIndex,
            onDismissRequest = { showGallery = false }
        )
    }
}

@Composable
fun GalleryViewer(
    mediaItems: List<MediaItem>,
    initialPage: Int,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { mediaItems.size }
    )
    val coroutineScope = rememberCoroutineScope()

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
                    if (pagerState.currentPage < mediaItems.size - 1) {
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    }
                }
                "Escape" -> {
                    keyEvent.preventDefault()
                    onDismissRequest()
                }
            }
        }
        window.addEventListener("keydown", listener)
        onDispose { window.removeEventListener("keydown", listener) }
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
                    val mediaItem = mediaItems[page]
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

    LaunchedEffect(isInViewport, isVisible) {
        if (!isInViewport || !isVisible) {
            videoEl?.pause()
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
                        src = url
                    }.also { videoEl = it }
                },
                update = { video ->
                    videoEl = video
                    if (video.src != url) {
                        video.src = url
                    }
                },
                onRelease = { video ->
                    if (videoEl === video) videoEl = null
                    video.pause()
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
    modifier: Modifier = Modifier
) {
    val safeName = (userProfileData?.name ?: "").trim()
    val parts = safeName.split(EVENTS_WHITESPACE_REGEX)
    val profileDataFirstName = parts.getOrNull(0).orEmpty()
    val profileDataLastName = when {
        parts.size > 1 -> parts.subList(1, parts.size).joinToString(" ")
        else -> ""
    }

    val numericRegex = EVENTS_NON_DIGIT_REGEX

    var firstName by rememberSaveable(event.id) {
        mutableStateOf(existingRsvp?.firstName ?: profileDataFirstName)
    }
    var lastName by rememberSaveable(event.id) {
        mutableStateOf(existingRsvp?.lastName ?: profileDataLastName)
    }
    var email by rememberSaveable(event.id) {
        mutableStateOf(existingRsvp?.email ?: userProfileData?.email)
    }
    var phoneNumber by rememberSaveable(event.id) {
        mutableStateOf(
            existingRsvp?.phoneNumber?.replace(
                numericRegex, ""
            )?.take(10)
                ?: userProfileData?.phone?.replace(
                    numericRegex, ""
                )?.take(10) ?: ""
        )
    }
    var guestsCount by rememberSaveable(event.id) {
        mutableStateOf(existingRsvp?.guestsCount ?: 0)
    }
    var allowUpdates by rememberSaveable(event.id) {
        mutableStateOf(existingRsvp?.allowUpdates ?: true)
    }
    var guestsCountText by rememberSaveable(event.id) {
        mutableStateOf(existingRsvp?.guestsCount?.toString() ?: "0")
    }

    var firstNameError by rememberSaveable(event.id) { mutableStateOf("") }
    var lastNameError by rememberSaveable(event.id) { mutableStateOf("") }
    var emailError by rememberSaveable(event.id) { mutableStateOf("") }
    var phoneError by rememberSaveable(event.id) { mutableStateOf("") }
    var guestsError by rememberSaveable(event.id) { mutableStateOf("") }

    fun validateAndSubmit() {
        var valid = true
        val trimmedFirst = firstName.trim()
        val trimmedLast = lastName.trim()
        val trimmedEmail = (email ?: "").trim()
        val digitsPhone = phoneNumber.replace(numericRegex, "")
        val parsedGuests = guestsCountText.trim().toIntOrNull()

        if (trimmedFirst.isBlank()) {
            firstNameError = "First name is required"
            valid = false
        }
        if (trimmedLast.isBlank()) {
            lastNameError = "Last name is required"
            valid = false
        }
        if (trimmedEmail.isBlank() ||
            !EVENTS_EMAIL_REGEX.matches(trimmedEmail)
        ) {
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

    Dialog(onDismissRequest = onDismissRequest) {
        Column {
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
                    if (!isCompactScreen) {
                        NonCompactReservationFields(
                            event = event,
                            firstName = firstName,
                            onFirstNameChange = {
                                firstName = it
                                firstNameError = ""
                            },
                            lastName = lastName,
                            onLastNameChange = {
                                lastName = it
                                lastNameError = ""
                            },
                            email = email,
                            onEmailChange = {
                                email = it
                                emailError = ""
                            },
                            phoneNumber = phoneNumber,
                            onPhoneNumberChange = {
                                val stripped = numericRegex.replace(it, "")
                                phoneNumber = stripped.take(10)
                                phoneError = ""
                            },
                            guestsCountText = guestsCountText,
                            guestCount = guestsCount,
                            onGuestsCountChange = { newVal ->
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
                            },
                            allowUpdates = allowUpdates,
                            onAllowUpdatesToggle = { allowUpdates = it },
                            firstNameError = firstNameError,
                            lastNameError = lastNameError,
                            emailError = emailError,
                            phoneError = phoneError,
                            guestsError = guestsError,
                            onSubmit = { validateAndSubmit() },
                            uiState = uiState,
                            showProgressBar = showProgressBar
                        )

                    } else {
                        CompactScreenReservationFields(
                            event = event,
                            firstName = firstName,
                            onFirstNameChange = {
                                firstName = it
                                firstNameError = ""
                            },
                            lastName = lastName,
                            onLastNameChange = {
                                lastName = it
                                lastNameError = ""
                            },
                            email = email,
                            onEmailChange = {
                                email = it
                                emailError = ""
                            },
                            phoneNumber = phoneNumber,
                            onPhoneNumberChange = {
                                val stripped = numericRegex.replace(it, "")
                                phoneNumber = stripped.take(10)
                                phoneError = ""
                            },
                            guestsCountText = guestsCountText,
                            onGuestsCountChange = { newVal ->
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
                            },
                            allowUpdates = allowUpdates,
                            onAllowUpdatesToggle = { allowUpdates = it },
                            firstNameError = firstNameError,
                            lastNameError = lastNameError,
                            emailError = emailError,
                            phoneError = phoneError,
                            guestCount = guestsCount,
                            guestsError = guestsError,
                            onSubmit = { validateAndSubmit() },
                            showProgressBar = showProgressBar
                        )
                    }
                    AnimatedVisibility(showProgressBar) {
                        LinearProgressBar()
                    }
                }
            }
        }
    }


}

@Composable
fun CompactScreenReservationFields(
    event: Event,
    firstName: String?,
    onFirstNameChange: (String) -> Unit,
    lastName: String?,
    onLastNameChange: (String) -> Unit,
    email: String?,
    onEmailChange: (String) -> Unit,
    phoneNumber: String?,
    onPhoneNumberChange: (String) -> Unit,
    guestsCountText: String,
    onGuestsCountChange: (String) -> Unit,
    allowUpdates: Boolean,
    onAllowUpdatesToggle: (Boolean) -> Unit,
    firstNameError: String,
    lastNameError: String,
    emailError: String,
    phoneError: String,
    guestCount: Int,
    guestsError: String,
    showProgressBar: Boolean = false,
    onSubmit: () -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        item {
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

        item {
            Text(
                text = "RSVP for ${event.name}",
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier
                    .padding(8.dp)
                    .fillMaxWidth()
            )
        }

        item {
            Text(
                text = "Your contact information",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = allowUpdates,
                        onValueChange = onAllowUpdatesToggle,
                        role = Role.Checkbox
                    )
                    .padding(horizontal = 8.dp)
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = allowUpdates,
                    onCheckedChange = onAllowUpdatesToggle
                )
                Text(
                    text = "Keep me updated on WDW events",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }

        item {
            WdwOutlinedTextField(
                value = firstName ?: "",
                onValueChange = {
                    onFirstNameChange(it)
                },
                label = { Text("First Name", color = MaterialTheme.colorScheme.onSurface) },
                isError = firstNameError.isNotEmpty(),
                supportingText = {
                    if (firstNameError.isNotEmpty()) {
                        Text(text = firstNameError, color = MaterialTheme.colorScheme.error)
                    }
                },
                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            WdwOutlinedTextField(
                value = lastName ?: "",
                onValueChange = {
                    onLastNameChange(it)
                },
                label = { Text("Last Name", color = MaterialTheme.colorScheme.onSurface) },
                isError = lastNameError.isNotEmpty(),
                supportingText = {
                    if (lastNameError.isNotEmpty()) {
                        Text(text = lastNameError, color = MaterialTheme.colorScheme.error)
                    }
                },
                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            WdwOutlinedTextField(
                value = email ?: "",
                onValueChange = {
                    onEmailChange(it)
                },
                label = { Text("Email", color = MaterialTheme.colorScheme.onSurface) },
                isError = emailError.isNotEmpty(),
                supportingText = {
                    if (emailError.isNotEmpty()) {
                        Text(text = emailError, color = MaterialTheme.colorScheme.error)
                    }
                },
                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            WdwPhoneOutlinedTextField(
                phone = phoneNumber ?: "",
                onPhoneChange = { onPhoneNumberChange(it) },
                label = { Text("Phone number", color = MaterialTheme.colorScheme.onSurface) },
                isError = phoneError.isNotEmpty(),
                supportingText = {
                    if (phoneError.isNotEmpty()) {
                        Text(text = phoneError, color = MaterialTheme.colorScheme.error)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Column(
            ) {
                Text("Number of guests: ", style = MaterialTheme.typography.bodyLarge)
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        ),
                        elevation = CardDefaults.cardElevation(4.dp),
                        modifier = Modifier.clickable {
                            if (guestCount > 0) {
                                onGuestsCountChange((guestCount - 1).toString())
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
                        value = guestsCountText,
                        onValueChange = onGuestsCountChange,
                        label = { Text("Guests") },
                        isError = guestsError.isNotEmpty(),
                        supportingText = {
                            if (guestsError.isNotEmpty()) {
                                Text(guestsError, color = MaterialTheme.colorScheme.error)
                            }
                        },
                        lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(80.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        ),
                        elevation = CardDefaults.elevatedCardElevation(4.dp),
                        modifier = Modifier.clickable {
                            if (guestCount < 10) {
                                onGuestsCountChange((guestCount + 1).toString())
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

        item {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onSubmit,
                enabled = !showProgressBar,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFF7F33),
                    contentColor = Color.White
                )
            ) {
                if (showProgressBar) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    Text("Submit")
                }
            }
        }
    }
}

@Composable
fun NonCompactReservationFields(
    event: Event,
    firstName: String?,
    onFirstNameChange: (String) -> Unit,
    lastName: String?,
    onLastNameChange: (String) -> Unit,
    email: String?,
    onEmailChange: (String) -> Unit,
    phoneNumber: String?,
    onPhoneNumberChange: (String) -> Unit,
    guestCount: Int,
    guestsCountText: String,
    onGuestsCountChange: (String) -> Unit,
    allowUpdates: Boolean,
    onAllowUpdatesToggle: (Boolean) -> Unit,
    firstNameError: String,
    lastNameError: String,
    emailError: String,
    phoneError: String,
    guestsError: String,
    showProgressBar: Boolean = false,
    onSubmit: () -> Unit,
    uiState: LoginUIState,
    modifier: Modifier = Modifier
) {
    LazyColumn {
        item {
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

        item {
            Text(
                text = "RSVP for ${event.name}",
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier
                    .padding(8.dp)
                    .fillMaxWidth()
            )
        }

        item {
            Text(
                text = "Your contact information",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = allowUpdates,
                        onValueChange = onAllowUpdatesToggle,
                        role = Role.Checkbox
                    )
                    .padding(horizontal = 8.dp)
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = allowUpdates,
                    onCheckedChange = onAllowUpdatesToggle
                )
                Text(
                    text = "Keep me updated on WDW events",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WdwOutlinedTextField(
                    value = firstName ?: "",
                    onValueChange = { onFirstNameChange(it) },
                    label = { Text("First Name", color = MaterialTheme.colorScheme.onSurface) },
                    isError = firstNameError.isNotEmpty(),
                    supportingText = {
                        if (firstNameError.isNotEmpty()) {
                            Text(firstNameError, color = MaterialTheme.colorScheme.error)
                        }
                    },
                    lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                    modifier = Modifier.weight(1f)
                )
                WdwOutlinedTextField(
                    value = lastName ?: "",
                    onValueChange = { onLastNameChange(it) },
                    label = { Text("Last Name", color = MaterialTheme.colorScheme.onSurface) },
                    isError = lastNameError.isNotEmpty(),
                    supportingText = {
                        if (lastNameError.isNotEmpty()) {
                            Text(lastNameError, color = MaterialTheme.colorScheme.error)
                        }
                    },
                    lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WdwOutlinedTextField(
                    value = email ?: "",
                    onValueChange = { onEmailChange(it) },
                    label = { Text("Email", color = MaterialTheme.colorScheme.onSurface) },
                    isError = emailError.isNotEmpty(),
                    supportingText = {
                        if (emailError.isNotEmpty()) {
                            Text(emailError, color = MaterialTheme.colorScheme.error)
                        }
                    },
                    lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                    modifier = Modifier.weight(1f)
                )
                WdwPhoneOutlinedTextField(
                    phone = phoneNumber ?: "",
                    onPhoneChange = { onPhoneNumberChange(it) },
                    label = { Text("Phone Number", color = MaterialTheme.colorScheme.onSurface) },
                    isError = phoneError.isNotEmpty(),
                    supportingText = {
                        if (phoneError.isNotEmpty()) {
                            Text(phoneError, color = MaterialTheme.colorScheme.error)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Number of guests: ", style = MaterialTheme.typography.bodyLarge)
                Spacer(modifier = Modifier.width(8.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                    elevation = CardDefaults.cardElevation(4.dp),
                    modifier = Modifier.clickable {
                        if (guestCount > 0) {
                            onGuestsCountChange((guestCount - 1).toString())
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
                    value = guestsCountText,
                    onValueChange = onGuestsCountChange,
                    label = { Text("Guests") },
                    isError = guestsError.isNotEmpty(),
                    supportingText = {
                        if (guestsError.isNotEmpty()) {
                            Text(guestsError, color = MaterialTheme.colorScheme.error)
                        }
                    },
                    lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(80.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                    elevation = CardDefaults.elevatedCardElevation(4.dp),
                    modifier = Modifier.clickable {
                        if (guestCount < 10) {
                            onGuestsCountChange((guestCount + 1).toString())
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

        item {
            Spacer(modifier = Modifier.height(16.dp))
        }

        item {
            Button(
                onClick = onSubmit,
                enabled = !showProgressBar && uiState is LoginUIState.Authenticated,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFF7F33),
                    contentColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text =
                        if (uiState is LoginUIState.Authenticated) "Submit" else "Log in to RSVP"
                )
            }
        }
    }

}


// Backward-compatible: handles "2025, 3, 19" AND "2025-03-19"
fun stringToDate(date: String): LocalDate? = date.toEventLocalDate()

private fun formatDate(date: LocalDate): String = date.toDisplayString()


sealed class SubmissionStatus {
    object Idle : SubmissionStatus()
    object InProgress : SubmissionStatus()
    object Success : SubmissionStatus()
    data class Failure(val errorMessage: String) : SubmissionStatus()
}
