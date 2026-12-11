package net.winedownwednesday.web.composables

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Grid
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.size.Scale
import net.winedownwednesday.web.data.Wine
import net.winedownwednesday.web.ui.icons.WdwIcons
import net.winedownwednesday.web.viewmodels.WinePageViewModel
import net.winedownwednesday.web.viewmodels.WineRecommendation
import net.winedownwednesday.web.viewmodels.matchesQuery
import org.koin.compose.koinInject


private data class WineSearchParams(
    val query: String,
    val useCompactNav: Boolean,
    val canRestoreFocus: Boolean,
    val onQueryChange: (String) -> Unit,
)

@Composable
fun WinePage(
    sizeInfo: WindowSizeInfo,
    isLoggedIn: Boolean = false,
    userName: String? = null,
    userEmail: String? = null,
    footerSlot: @Composable () -> Unit = {},
) {
    val viewModel: WinePageViewModel = koinInject()
    val wines by viewModel.wineList.collectAsStateWithLifecycle()
    val selectedWine by viewModel.selectedWine.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val pendingWineName by viewModel.pendingWineName.collectAsStateWithLifecycle()
    val recommendations by viewModel.vinoRecommendations.collectAsStateWithLifecycle()
    val isFetchingRecs by viewModel.isFetchingRecs.collectAsStateWithLifecycle()
    val isLoadingWines by viewModel.isLoading.collectAsStateWithLifecycle()
    val hasCompletedNetworkRefresh by viewModel.hasCompletedNetworkRefresh.collectAsStateWithLifecycle()
    val winesLastError by viewModel.lastError.collectAsStateWithLifecycle()
    val isWinesLoaded = !isLoadingWines

    val recPanelExpanded by viewModel.recPanelExpanded.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isManualRefreshing.collectAsStateWithLifecycle()

    // Hoisted modal/draft state — survives Medium <-> Expanded resizes & tab switches
    val reviewDraft by viewModel.reviewDraft.collectAsStateWithLifecycle()
    val flagDraft by viewModel.flagDraft.collectAsStateWithLifecycle()
    val deleteConfirmWineId by viewModel.deleteConfirmWineId.collectAsStateWithLifecycle()
    val qrDialogWineId by viewModel.qrDialogWineId.collectAsStateWithLifecycle()
    val isSubmittingReview by viewModel.isSubmittingReview.collectAsStateWithLifecycle()
    val reviewSubmitError by viewModel.reviewSubmitError.collectAsStateWithLifecycle()
    val reviewSubmitSuccess by viewModel.reviewSubmitSuccess.collectAsStateWithLifecycle()
    val isFlaggingReview by viewModel.isFlaggingReview.collectAsStateWithLifecycle()
    val flagSuccess by viewModel.flagSuccess.collectAsStateWithLifecycle()
    val flagError by viewModel.flagError.collectAsStateWithLifecycle()

    val filteredWines = remember(wines, searchQuery) {
        wines?.filter { it.matchesQuery(searchQuery) } ?: emptyList()
    }

    // On wide desktop split-pane, auto-preview the first matching wine without
    // writing into viewModel.selectedWine (so resizing < 840dp never pops an
    // unexpected modal over the mobile list or steals SearchBar focus).
    val desktopDisplayedWine = remember(filteredWines, selectedWine) {
        val sel = selectedWine
        when {
            filteredWines.isEmpty() -> null
            sel != null && filteredWines.any { it.id == sel.id } -> sel
            else -> filteredWines.first()
        }
    }
    val activeDetailWine = if (sizeInfo.useCompactNav) selectedWine else desktopDisplayedWine

    // Ensure reviews load for the auto-previewed first wine on Desktop
    LaunchedEffect(sizeInfo.useCompactNav, desktopDisplayedWine?.id, selectedWine?.id, isLoggedIn) {
        val preview = desktopDisplayedWine
        if (!sizeInfo.useCompactNav && preview != null && selectedWine == null) {
            viewModel.loadReviewsForWine(preview.id)
            if (isLoggedIn) {
                viewModel.loadMyReview(preview.id)
            }
        }
    }

    // Dismiss compact wine detail sheet cleanly on Escape
    WdwOverlayEscapeHandler(
        enabled = sizeInfo.useCompactNav &&
            selectedWine != null &&
            reviewDraft == null &&
            flagDraft == null &&
            deleteConfirmWineId == null &&
            qrDialogWineId == null,
        priority = 5,
        onDismiss = { viewModel.clearSelectedWine() },
    )

    // Auto-select a wine by name when navigated from a Vino card; clear if unmatched once
    // network refresh completes (never discard on stale IndexedDB cache hydration).
    LaunchedEffect(wines, isLoadingWines, hasCompletedNetworkRefresh, pendingWineName) {
        val name = pendingWineName ?: return@LaunchedEffect
        val list = wines
        val match = list?.firstOrNull { it.name.equals(name, ignoreCase = true) }
        if (match != null) {
            viewModel.setSelectedWine(match)
            viewModel.clearPendingWineName()
        } else if (!isLoadingWines && hasCompletedNetworkRefresh && list != null) {
            viewModel.clearPendingWineName()
        }
    }

    // Auto-select a wine by ID from a shared deep link; clear if unmatched once
    // network refresh completes (never discard on stale IndexedDB cache hydration).
    val pendingWineId by viewModel.pendingWineId.collectAsStateWithLifecycle()
    LaunchedEffect(wines, isLoadingWines, hasCompletedNetworkRefresh, pendingWineId) {
        val id = pendingWineId ?: return@LaunchedEffect
        val list = wines
        val match = list?.firstOrNull { it.id == id }
        if (match != null) {
            viewModel.setSelectedWine(match)
            viewModel.clearPendingWineId()
        } else if (!isLoadingWines && hasCompletedNetworkRefresh && list != null) {
            viewModel.clearPendingWineId()
        }
    }

    // Silently fetch recommendations & hydrate drafts when signed in; dismiss auth-gated
    // dialogs only on a true signed-in -> signed-out transition so initial bootstrap before
    // auth resolves never clears persisted F5 drafts.
    var wasLoggedIn by remember { mutableStateOf(isLoggedIn) }
    LaunchedEffect(isLoggedIn, userEmail) {
        if (isLoggedIn) {
            wasLoggedIn = true
            viewModel.hydrateDraftsForUser(userEmail)
            if (recommendations.isEmpty() && !isFetchingRecs) {
                viewModel.fetchVinoRecommendations()
            }
        } else if (wasLoggedIn) {
            wasLoggedIn = false
            viewModel.closeWriteReview()
            viewModel.closeFlagReview()
            viewModel.closeDeleteConfirm()
        }
    }

    // Load user's review when signing in while a wine is already selected
    LaunchedEffect(isLoggedIn, selectedWine?.id) {
        val wineId = selectedWine?.id ?: return@LaunchedEffect
        if (isLoggedIn) {
            viewModel.loadMyReview(wineId)
        }
    }

    // Clear one-shot review submit success feedback after closing dialog
    LaunchedEffect(reviewSubmitSuccess) {
        if (reviewSubmitSuccess) {
            viewModel.closeWriteReview()
        }
    }

    // Single page-level URL sync via LaunchedEffect (runs after AppNavigation's pushState
    // so #home history is never clobbered when returning to Wines with an active selection).
    LaunchedEffect(selectedWine?.id) {
        val id = selectedWine?.id
        val cur = kotlinx.browser.window.location.hash
        if (id != null) {
            if (cur == "#wines" || cur.startsWith("#wines?")) {
                val hash = "#wines?wineId=$id"
                if (cur != hash) {
                    kotlinx.browser.window.history.replaceState(
                        kotlinx.browser.window.history.state, "", hash
                    )
                }
            }
        } else if (cur.startsWith("#wines?")) {
            kotlinx.browser.window.history.replaceState(
                kotlinx.browser.window.history.state, "", "#wines"
            )
        }
    }

    // Hoisted scroll states, share menu & movable SearchBar survive Medium <-> Expanded transitions
    val wineListState = rememberWdwLazyListState()
    val wineDetailScrollState = rememberScrollState()
    var showShareMenu by rememberSaveable(selectedWine?.id) { mutableStateOf(false) }
    var lastNonNullWineId by rememberSaveable { mutableStateOf<Long?>(selectedWine?.id) }
    var pendingScrollResetAfterClose by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(selectedWine?.id) {
        val currentId = selectedWine?.id
        if (currentId == null) {
            pendingScrollResetAfterClose = true
        } else {
            if (pendingScrollResetAfterClose ||
                (lastNonNullWineId != null && currentId != lastNonNullWineId)
            ) {
                wineDetailScrollState.scrollTo(0)
                pendingScrollResetAfterClose = false
            }
            lastNonNullWineId = currentId
        }
    }
    val isSearchObscured = (sizeInfo.useCompactNav && selectedWine != null) ||
        (reviewDraft != null && isLoggedIn && selectedWine?.id == reviewDraft?.wineId) ||
        (flagDraft != null && isLoggedIn && selectedWine?.id == flagDraft?.wineId) ||
        (deleteConfirmWineId != null && isLoggedIn) ||
        qrDialogWineId != null
    val sharedSearchBar = remember {
        movableContentOf<WineSearchParams> { params ->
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
            RegisterSearchShortcut(
                enabled = params.canRestoreFocus,
                onFocusSearch = {
                    try {
                        focusRequester.requestFocus()
                    } catch (_: Throwable) {
                        // Ignore if detached
                    }
                },
            )
            SearchBar(
                label = "Search wines",
                query = params.query,
                onQueryChange = params.onQueryChange,
                modifier = Modifier
                    .focusRequester(focusRequester)
                    .onFocusChanged { isFocusedNow = it.hasFocus },
            )
        }
    }
    val selectRecommendedWine: (String) -> Unit = { name ->
        val match = (wines ?: filteredWines).firstOrNull {
            it.name.equals(name, ignoreCase = true)
        }
        if (match != null) {
            viewModel.setSelectedWine(match)
        }
    }

    val isTouchDevice = LocalIsTouchDevice.current

    val wineContent: @Composable () -> Unit = {
        if (sizeInfo.useCompactNav) {
            CompactScreenWinePage(
                favoriteWines = filteredWines,
                selectedWine = selectedWine,
                viewModel = viewModel,
                isLoggedIn = isLoggedIn,
                userName = userName,
                userEmail = userEmail,
                recommendations = recommendations,
                isFetchingRecs = isFetchingRecs,
                isLoaded = isWinesLoaded,
                lastError = winesLastError,
                onRetry = { viewModel.refresh {} },
                recPanelExpanded = recPanelExpanded,
                onRecPanelExpandedChange = { viewModel.setRecPanelExpanded(it) },
                listState = wineListState,
                detailScrollState = wineDetailScrollState,
                searchBarSlot = {
                    sharedSearchBar(
                        WineSearchParams(
                            query = searchQuery,
                            useCompactNav = true,
                            canRestoreFocus = !isSearchObscured,
                            onQueryChange = { viewModel.setSearchQuery(it) },
                        )
                    )
                },
                onRecommendationWineClick = selectRecommendedWine,
                showShareMenu = showShareMenu,
                onShowShareMenuChange = { showShareMenu = it },
                footerSlot = footerSlot,
            )
        } else {
            val listFraction = when (sizeInfo.widthClass) {
                WidthClass.Large, WidthClass.XLarge -> 0.25f
                else -> 0.30f
            }
            LargeScreenWinePage(
                filteredWines = filteredWines,
                selectedWine = desktopDisplayedWine,
                viewModel = viewModel,
                isLoggedIn = isLoggedIn,
                userName = userName,
                userEmail = userEmail,
                listFraction = listFraction,
                recommendations = recommendations,
                isFetchingRecs = isFetchingRecs,
                isLoaded = isWinesLoaded,
                lastError = winesLastError,
                onRetry = { viewModel.refresh {} },
                recPanelExpanded = recPanelExpanded,
                onRecPanelExpandedChange = { viewModel.setRecPanelExpanded(it) },
                listState = wineListState,
                detailScrollState = wineDetailScrollState,
                searchBarSlot = {
                    sharedSearchBar(
                        WineSearchParams(
                            query = searchQuery,
                            useCompactNav = false,
                            canRestoreFocus = !isSearchObscured,
                            onQueryChange = { viewModel.setSearchQuery(it) },
                        )
                    )
                },
                onRecommendationWineClick = selectRecommendedWine,
                showShareMenu = showShareMenu,
                onShowShareMenuChange = { showShareMenu = it },
                footerSlot = footerSlot,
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
    ) { wineContent() }

    // Hoisted dialogs above sizeInfo.useCompactNav so resizing across 840dp never loses drafts;
    // scoped to active selectedWine so persisted F5 drafts never pop over an empty list or wrong wine.
    val activeDraft = reviewDraft
    if (activeDraft != null && isLoggedIn && activeDetailWine?.id == activeDraft.wineId) {
        val draftWineName = activeDetailWine.takeIf { it.id == activeDraft.wineId }?.name
            ?: wines?.firstOrNull { it.id == activeDraft.wineId }?.name
            ?: "Wine"
        key(activeDraft.wineId) {
            WriteReviewDialog(
                wineName = draftWineName,
                initialRating = activeDraft.rating,
                initialReviewText = activeDraft.reviewText,
                isEditing = activeDraft.isEditing,
                isSubmitting = isSubmittingReview,
                errorMsg = reviewSubmitError,
                onDismiss = { viewModel.closeWriteReview() },
                onSubmit = { rating, text ->
                    viewModel.submitReview(activeDraft.wineId, rating, text, userName)
                },
                ratingOverride = activeDraft.rating,
                onRatingChange = { viewModel.updateReviewDraftRating(it) },
                onReviewTextChange = { viewModel.updateReviewDraftText(it) },
            )
        }
    }

    val activeFlag = flagDraft
    if (activeFlag != null && isLoggedIn && activeDetailWine?.id == activeFlag.wineId) {
        key(activeFlag.wineId, activeFlag.reviewerEmail) {
            FlagReviewDialog(
                isFlagging = isFlaggingReview,
                flagSuccess = flagSuccess,
                flagError = flagError,
                onDismiss = { viewModel.closeFlagReview() },
                onSubmit = { reason ->
                    viewModel.flagReview(activeFlag.wineId, activeFlag.reviewerEmail, reason)
                },
                initialReason = activeFlag.reason,
                onReasonChange = { viewModel.updateFlagDraftReason(it) },
            )
        }
    }

    val deleteWineId = deleteConfirmWineId
    if (deleteWineId != null && isLoggedIn) {
        DeleteReviewConfirmDialog(
            onDismiss = { viewModel.closeDeleteConfirm() },
            onConfirm = {
                viewModel.closeDeleteConfirm()
                viewModel.deleteMyReview(deleteWineId)
            },
        )
    }

    val activeQrWineId = qrDialogWineId
    if (activeQrWineId != null) {
        val qrWine = selectedWine?.takeIf { it.id == activeQrWineId }
            ?: wines?.firstOrNull { it.id == activeQrWineId }
        if (qrWine != null) {
            QrCodeDialog(
                url = buildShareUrl("wine", qrWine.id.toString()),
                title = qrWine.name,
                onDismiss = { viewModel.setQrDialogWineId(null) },
            )
        }
    }
}

@Composable
fun WineListItem(
    wine: Wine,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue  = if (isSelected) Color(0xFFFF7F33).copy(alpha = 0.4f) else
            MaterialTheme.colorScheme.surface,
        animationSpec = tween(durationMillis = 300),
        label        = "wineSelection"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
        ){
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .background(WdwWineBackdrop, RoundedCornerShape(10.dp))
                    .padding(4.dp),
                contentAlignment = Alignment.Center,
            ) {
                WdwAsyncImage(
                    url = wine.imageUrl,
                    contentDescription = "${wine.name}'s picture",
                    decodeWidthPx = 240,
                    decodeHeightPx = 240,
                    scale = Scale.FIT,
                    cacheTag = "wineThumbFit240",
                    placeholderColor = Color.Transparent,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(modifier = Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "${wine.name} (${wine.year})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${wine.type} - ${wine.country}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                WineRatingBadge(averageRating = wine.averageRating, reviewCount = wine.reviewCount)
            }
        }
    }
}

@Composable
private fun WineSpecsGrid(wine: Wine) {
    val specs = buildList {
        if (wine.type.isNotBlank()) add("Varietal / Type" to wine.type)
        if (wine.year.isNotBlank()) add("Vintage" to wine.year)
        if (wine.country.isNotBlank()) add("Country" to wine.country)
        if (wine.region.isNotBlank()) add("Region" to wine.region)
    }
    if (specs.isEmpty()) return
    Grid(
        config = {
            column(minmax(0.dp, 1.fr))
            column(minmax(0.dp, 1.fr))
            gap(row = 10.dp, column = 12.dp)
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        specs.forEach { (label, value) ->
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
    }
}

@Composable
fun WineDetail(
    wine: Wine,
    viewModel: WinePageViewModel,
    isLoggedIn: Boolean,
    userName: String?,
    userEmail: String?,
    scrollState: ScrollState = rememberScrollState(),
    showShareMenuOverride: Boolean? = null,
    onShowShareMenuChange: ((Boolean) -> Unit)? = null,
    footerSlot: @Composable () -> Unit = {},
) {
    val reviews by viewModel.reviewsForSelectedWine.collectAsStateWithLifecycle()
    val myReview by viewModel.myReviewForSelectedWine.collectAsStateWithLifecycle()
    val isLoadingReviews by viewModel.isLoadingReviews.collectAsStateWithLifecycle()
    val hasFetchedReviews by viewModel.hasFetchedReviews.collectAsStateWithLifecycle()
    val isDeletingReview by viewModel.isDeletingReview.collectAsStateWithLifecycle()
    val reviewDeleteError by viewModel.reviewDeleteError.collectAsStateWithLifecycle()
    val isFlaggingReview by viewModel.isFlaggingReview.collectAsStateWithLifecycle()
    val flagSuccess by viewModel.flagSuccess.collectAsStateWithLifecycle()
    val flagError by viewModel.flagError.collectAsStateWithLifecycle()
    val expandedReviewKeys by viewModel.expandedReviewKeys.collectAsStateWithLifecycle()

    SelectionContainer {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
        DisableSelection {
            WineRatingBadge(averageRating = wine.averageRating, reviewCount = wine.reviewCount)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = wine.name,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Expressive SplitButton (Share + QR Code) — parity with mobile detail view
        var shareConfirmation by remember(wine.id) { mutableStateOf<String?>(null) }
        var localShowShareMenu by rememberSaveable(wine.id) { mutableStateOf(false) }
        val showShareMenu = showShareMenuOverride ?: localShowShareMenu
        val setShowShareMenu: (Boolean) -> Unit = { expanded ->
            if (onShowShareMenuChange != null) onShowShareMenuChange(expanded)
            else localShowShareMenu = expanded
        }
        val shareUrl = buildShareUrl("wine", wine.id.toString())
        val shareOrCopy = rememberShareOrCopy()
        DisableSelection {
        WdwSplitActionButton(
            label = if (shareConfirmation != null) "Copied!" else "Share",
            leadingIcon = if (shareConfirmation != null) Icons.Default.Check else Icons.Default.Share,
            onPrimaryClick = {
                val usedNative = shareOrCopy(
                    shareUrl,
                    wine.name,
                    "Check out this wine: ${wine.name}"
                )
                shareConfirmation = if (usedNative) null else "Link copied!"
            },
            menuExpanded = showShareMenu,
            onMenuExpandedChange = setShowShareMenu,
            menuContentDescription = "More share options",
            containerColor = if (shareConfirmation != null) Color(0xFF4CAF50) else WdwOrange,
        ) {
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Show QR Code") },
                leadingIcon = {
                    Icon(WdwIcons.QrCode2, contentDescription = null, tint = WdwOrange)
                },
                onClick = {
                    setShowShareMenu(false)
                    viewModel.setQrDialogWineId(wine.id)
                },
            )
        }
        }
        LaunchedEffect(shareConfirmation) {
            if (shareConfirmation != null) {
                kotlinx.coroutines.delay(1500)
                shareConfirmation = null
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .background(WdwWineBackdrop, RoundedCornerShape(16.dp))
                .padding(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            WdwAsyncImage(
                url = wine.imageUrl,
                contentDescription = "Wine Image",
                decodeWidthPx = 800,
                decodeHeightPx = 600,
                scale = coil3.size.Scale.FIT,
                cacheTag = "wineDetail800",
                contentScale = ContentScale.Fit,
                placeholderColor = Color.Transparent,
                modifier = Modifier.fillMaxSize(),
                fallback = { WineImageFallback() },
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        WineSpecsGrid(wine = wine)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = wine.technicalDetails,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
        if (!wine.whyWeLovedIt.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Why We Loved It:",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = wine.whyWeLovedIt,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        reviewDeleteError?.let { deleteErr ->
            ReviewDeleteErrorBanner(
                message = deleteErr,
                onDismiss = { viewModel.clearReviewDeleteError() },
            )
        }

        ReviewsSection(
            wineId = wine.id,
            isLoggedIn = isLoggedIn,
            userName = userName,
            userEmail = userEmail,
            reviews = reviews,
            myReview = myReview,
            isLoading = isLoadingReviews,
            isDeletingReview = isDeletingReview,
            hasFetchedReviews = hasFetchedReviews,
            isFlaggingReview = isFlaggingReview,
            flagSuccess = flagSuccess,
            flagError = flagError,
            onWriteReviewClick = { viewModel.openWriteReview(wine.id, myReview, userEmail) },
            onEditReviewClick = { viewModel.openWriteReview(wine.id, myReview, userEmail) },
            onDeleteReview = { viewModel.deleteMyReview(it) },
            onFlagReview = { email, reason -> viewModel.flagReview(wine.id, email, reason) },
            onClearFlagFeedback = { viewModel.clearFlagFeedback() },
            onRetryLoadReviews = {
                viewModel.loadReviewsForWine(wine.id, forceRefresh = true)
                if (isLoggedIn) {
                    viewModel.loadMyReview(wine.id, forceRefresh = true)
                }
            },
            expandedReviewKeys = expandedReviewKeys,
            onToggleReviewExpanded = { viewModel.toggleReviewExpanded(it) },
            onRequestDeleteConfirm = { viewModel.openDeleteConfirm(wine.id) },
            onRequestFlagReview = { email -> viewModel.openFlagReview(wine.id, email, userEmail) },
        )
        } // end padded detail content
        Spacer(modifier = Modifier.height(16.dp))
        DisableSelection {
            footerSlot()
        }
    }
    }
}

@Composable
fun WineCard(
    wine: Wine,
    isFavorite: Boolean,
    onClick: () -> Unit,
    isSelected: Boolean = false,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
            .hoverScale()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Box(
                modifier = Modifier
                    .wdwSharedElementManaged(
                        key = "wine_img_${wine.id}",
                        visible = !isSelected,
                    )
                    .fillMaxWidth()
                    .height(260.dp)
                    .background(WdwWineBackdrop, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                WdwAsyncImage(
                    url = wine.imageUrl,
                    contentDescription = "${wine.name} Image",
                    decodeWidthPx = 720,
                    decodeHeightPx = 720,
                    scale = Scale.FIT,
                    cacheTag = "wine720",
                    contentScale = ContentScale.Fit,
                    placeholderColor = Color.Transparent,
                    modifier = Modifier.fillMaxSize(),
                    fallback = { WineImageFallback() },
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = wine.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            WineRatingBadge(averageRating = wine.averageRating, reviewCount = wine.reviewCount)
            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "${wine.type} - ${wine.country}",
                style = MaterialTheme.typography.bodyMedium
            )

            Text(
                text = wine.technicalDetails,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )

            if (isFavorite && !wine.whyWeLovedIt.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Why we loved it:",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = wine.whyWeLovedIt,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
fun WineDetailPopup(
    wine: Wine,
    viewModel: WinePageViewModel,
    isLoggedIn: Boolean,
    userName: String?,
    userEmail: String?,
    isDetailVisible: Boolean = true,
    scrollState: ScrollState = rememberScrollState(),
    showShareMenuOverride: Boolean? = null,
    onShowShareMenuChange: ((Boolean) -> Unit)? = null,
    onDismissRequest: () -> Unit
) {
    WdwModalOverlay(
        onDismissRequest = onDismissRequest,
        maxWidth = 560.dp,
        widthFraction = 0.94f,
        maxHeightFraction = 0.88f,
        showCrest = false,
    ) {
        WineDetailContent(
            wine = wine,
            viewModel = viewModel,
            isLoggedIn = isLoggedIn,
            userName = userName,
            userEmail = userEmail,
            isDetailVisible = isDetailVisible,
            scrollState = scrollState,
            showShareMenuOverride = showShareMenuOverride,
            onShowShareMenuChange = onShowShareMenuChange,
            onCloseClick = onDismissRequest,
        )
    }
}

@Composable
fun WineDetailContent(
    wine: Wine,
    viewModel: WinePageViewModel,
    isLoggedIn: Boolean,
    userName: String?,
    userEmail: String?,
    isDetailVisible: Boolean = true,
    scrollState: ScrollState = rememberScrollState(),
    showShareMenuOverride: Boolean? = null,
    onShowShareMenuChange: ((Boolean) -> Unit)? = null,
    onCloseClick: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val reviews by viewModel.reviewsForSelectedWine.collectAsStateWithLifecycle()
    val myReview by viewModel.myReviewForSelectedWine.collectAsStateWithLifecycle()
    val isLoadingReviews by viewModel.isLoadingReviews.collectAsStateWithLifecycle()
    val hasFetchedReviews by viewModel.hasFetchedReviews.collectAsStateWithLifecycle()
    val isDeletingReview by viewModel.isDeletingReview.collectAsStateWithLifecycle()
    val reviewDeleteError by viewModel.reviewDeleteError.collectAsStateWithLifecycle()
    val isFlaggingReview by viewModel.isFlaggingReview.collectAsStateWithLifecycle()
    val flagSuccess by viewModel.flagSuccess.collectAsStateWithLifecycle()
    val flagError by viewModel.flagError.collectAsStateWithLifecycle()
    val expandedReviewKeys by viewModel.expandedReviewKeys.collectAsStateWithLifecycle()
    var shareConfirmation by remember(wine.id) { mutableStateOf<String?>(null) }

    // Freeze last live review snapshot during the 180ms Compact popup exit animation so
    // clearSelectedWine() never flashes "Failed to load reviews." while fading out.
    var frozenReviews by remember(wine.id) { mutableStateOf(reviews) }
    var frozenMyReview by remember(wine.id) { mutableStateOf(myReview) }
    var frozenHasFetched by remember(wine.id) { mutableStateOf(hasFetchedReviews) }
    var frozenIsLoading by remember(wine.id) { mutableStateOf(isLoadingReviews) }
    if (isDetailVisible) {
        frozenReviews = reviews
        frozenMyReview = myReview
        frozenHasFetched = hasFetchedReviews
        frozenIsLoading = isLoadingReviews
    }
    val displayReviews = if (isDetailVisible) reviews else frozenReviews
    val displayMyReview = if (isDetailVisible) myReview else frozenMyReview
    val displayHasFetched = if (isDetailVisible) hasFetchedReviews else frozenHasFetched
    val displayIsLoading = if (isDetailVisible) isLoadingReviews else frozenIsLoading

    val shareUrl = buildShareUrl("wine", wine.id.toString())

    if (shareConfirmation != null) {
        LaunchedEffect(shareConfirmation) {
            kotlinx.coroutines.delay(1500)
            shareConfirmation = null
        }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        SelectionContainer {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.Top,
            ) {
                // Warm-ivory full-bleed bottle showcase pedestal at top
                DisableSelection {
                    Box(
                        modifier = Modifier
                            .wdwSharedElementManaged(
                                key = "wine_img_${wine.id}",
                                visible = isDetailVisible,
                            )
                            .fillMaxWidth()
                            .height(250.dp)
                            .background(WdwWineBackdrop)
                            .padding(horizontal = 24.dp, vertical = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        WdwAsyncImage(
                            url = wine.imageUrl,
                            contentDescription = "${wine.name} Image",
                            decodeWidthPx = 720,
                            decodeHeightPx = 720,
                            scale = Scale.FIT,
                            cacheTag = "wine720",
                            contentScale = ContentScale.Fit,
                            placeholderColor = Color.Transparent,
                            modifier = Modifier.fillMaxSize(),
                            fallback = { WineImageFallback() },
                        )
                    }
                }
                HorizontalDivider(color = wdwModalBorderColor(isDark).copy(alpha = 0.65f))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 18.dp),
                ) {
                    DisableSelection {
                        WineRatingBadge(
                            averageRating = wine.averageRating,
                            reviewCount = wine.reviewCount,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = wine.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                    val subtitle = listOf(wine.type, wine.year, wine.country)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    if (subtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Expressive SplitButton (Share + QR Code)
                    val shareOrCopy = rememberShareOrCopy()
                    var localShowShareMenu by rememberSaveable(wine.id) { mutableStateOf(false) }
                    val showShareMenu = showShareMenuOverride ?: localShowShareMenu
                    val setShowShareMenu: (Boolean) -> Unit = { expanded ->
                        if (onShowShareMenuChange != null) onShowShareMenuChange(expanded)
                        else localShowShareMenu = expanded
                    }
                    DisableSelection {
                        WdwSplitActionButton(
                            label = if (shareConfirmation != null) "Copied!" else "Share",
                            leadingIcon = if (shareConfirmation != null) Icons.Default.Check else Icons.Default.Share,
                            onPrimaryClick = {
                                val usedNative = shareOrCopy(
                                    shareUrl,
                                    wine.name,
                                    "Check out this wine: ${wine.name}"
                                )
                                shareConfirmation = if (usedNative) null else "Link copied!"
                            },
                            menuExpanded = showShareMenu,
                            onMenuExpandedChange = setShowShareMenu,
                            menuContentDescription = "More share options",
                            containerColor = if (shareConfirmation != null) Color(0xFF2E7D32) else WdwOrangeButton,
                        ) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("Show QR Code") },
                                leadingIcon = {
                                    Icon(WdwIcons.QrCode2, contentDescription = null, tint = wdwAccentColor())
                                },
                                onClick = {
                                    setShowShareMenu(false)
                                    viewModel.setQrDialogWineId(wine.id)
                                },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    WineSpecsGrid(wine = wine)

                    if (wine.technicalDetails.isNotBlank()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = wine.technicalDetails,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (!wine.whyWeLovedIt.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Why we loved it",
                            style = MaterialTheme.typography.labelLarge,
                            color = wdwAccentColor(),
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = wine.whyWeLovedIt,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    reviewDeleteError?.let { deleteErr ->
                        ReviewDeleteErrorBanner(
                            message = deleteErr,
                            onDismiss = { viewModel.clearReviewDeleteError() },
                        )
                    }

                    ReviewsSection(
                        wineId = wine.id,
                        isLoggedIn = isLoggedIn,
                        userName = userName,
                        userEmail = userEmail,
                        reviews = displayReviews,
                        myReview = displayMyReview,
                        isLoading = displayIsLoading,
                        isDeletingReview = isDeletingReview,
                        hasFetchedReviews = displayHasFetched,
                        isFlaggingReview = isFlaggingReview,
                        flagSuccess = flagSuccess,
                        flagError = flagError,
                        onWriteReviewClick = { viewModel.openWriteReview(wine.id, displayMyReview, userEmail) },
                        onEditReviewClick = { viewModel.openWriteReview(wine.id, displayMyReview, userEmail) },
                        onDeleteReview = { viewModel.deleteMyReview(it) },
                        onFlagReview = { email, reason -> viewModel.flagReview(wine.id, email, reason) },
                        onClearFlagFeedback = { viewModel.clearFlagFeedback() },
                        onRetryLoadReviews = {
                            viewModel.loadReviewsForWine(wine.id, forceRefresh = true)
                            if (isLoggedIn) {
                                viewModel.loadMyReview(wine.id, forceRefresh = true)
                            }
                        },
                        expandedReviewKeys = expandedReviewKeys,
                        onToggleReviewExpanded = { viewModel.toggleReviewExpanded(it) },
                        onRequestDeleteConfirm = { viewModel.openDeleteConfirm(wine.id) },
                        onRequestFlagReview = { email -> viewModel.openFlagReview(wine.id, email, userEmail) },
                    )
                }
            }
        }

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

        WdwModalCloseButton(
            onClick = onCloseClick,
            overMedia = true,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp),
        )
    }
}

@Composable
private fun ReviewDeleteErrorBanner(
    message: String,
    onDismiss: () -> Unit,
) {
    Spacer(modifier = Modifier.height(12.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Red.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
        )
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(28.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Dismiss error",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
fun CompactScreenWinePage(
    favoriteWines: List<Wine>,
    selectedWine: Wine?,
    viewModel: WinePageViewModel,
    isLoggedIn: Boolean,
    userName: String?,
    userEmail: String?,
    modifier: Modifier = Modifier,
    recommendations: List<WineRecommendation> = emptyList(),
    isFetchingRecs: Boolean = false,
    isLoaded: Boolean = false,
    lastError: String? = null,
    onRetry: (() -> Unit)? = null,
    recPanelExpanded: Boolean = false,
    onRecPanelExpandedChange: (Boolean) -> Unit = {},
    listState: LazyListState = rememberWdwLazyListState(),
    detailScrollState: ScrollState = rememberScrollState(),
    searchBarSlot: (@Composable () -> Unit)? = null,
    onRecommendationWineClick: ((String) -> Unit)? = null,
    showShareMenu: Boolean? = null,
    onShowShareMenuChange: ((Boolean) -> Unit)? = null,
    footerSlot: @Composable () -> Unit = {},
) {
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()

    Box(modifier = modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Keep searchBarSlot in the same parent composition as LargeScreenWinePage's Column
        // (never inside LazyColumn/SubcomposeLayout) so movableContentOf transfers live
        // TextFieldState and FocusTargetNode seamlessly across the 840dp breakpoint.
        if (searchBarSlot != null) {
            searchBarSlot()
        } else {
            SearchBar(
                label = "Search our wine list",
                query = searchQuery,
                onQueryChange = { viewModel.setSearchQuery(it) }
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        ShimmerHost(active = !isLoaded && favoriteWines.isEmpty()) {
            LazyColumn(
                state = listState,
                cacheWindow = WdwListCacheWindow,
                verticalArrangement = wdwStickyFooterArrangement(),
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                // Only show panel if there are results or a fetch is in flight
                if (isLoggedIn && (recommendations.isNotEmpty() || isFetchingRecs)) {
                    item(key = "wine_compact_recs", contentType = "recs") {
                        WineRecommendationPanel(
                            recommendations = recommendations,
                            isLoading = isFetchingRecs,
                            expanded = recPanelExpanded,
                            onExpandedChange = onRecPanelExpandedChange,
                            onWineClick = { name ->
                                if (onRecommendationWineClick != null) {
                                    onRecommendationWineClick(name)
                                } else {
                                    val match = favoriteWines.firstOrNull {
                                        it.name.equals(name, ignoreCase = true)
                                    }
                                    if (match != null) {
                                        viewModel.setSelectedWine(match)
                                    }
                                }
                            }
                        )
                    }
                }

                item(key = "wine_compact_heading", contentType = "heading") {
                    Text(
                        text = "Our Favorites",
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier
                            .padding(16.dp)
                            .semantics { heading() }
                    )
                }

                if (!isLoaded && favoriteWines.isEmpty()) {
                    items(4, key = { "wine_compact_skel_$it" }, contentType = { "wine_skel" }) {
                        WineCardSkeleton()
                    }
                } else if (favoriteWines.isEmpty()) {
                    item(key = "wine_compact_empty") {
                        if (lastError != null && searchQuery.isBlank()) {
                            OfflineOrErrorState(
                                title = "Couldn't load wines",
                                subtitle = lastError,
                                onRetry = onRetry,
                            )
                        } else if (searchQuery.isNotBlank()) {
                            OfflineOrErrorState(
                                title = "No wines match \"$searchQuery\"",
                                subtitle = "Try a different grape, region, or wine name.",
                            )
                        } else {
                            ComingSoonPlaceholder(
                                title = "Wine Collection",
                                subtitle = "Our curated wine list is being prepared. Check back soon!"
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = favoriteWines,
                        key = { _, wine -> wine.id },
                        contentType = { _, _ -> "wine_card" },
                    ) { index, wine ->
                        GridItemReveal(index = index, itemKey = "wine_${wine.id}") {
                            WineCard(
                                wine = wine,
                                isFavorite = true,
                                isSelected = selectedWine?.id == wine.id,
                                onClick = {
                                    hapticVibrate(HapticDuration.TICK, HapticCategory.DIALOGS)
                                    viewModel.setSelectedWine(wine)
                                }
                            )
                        }
                    }
                }
                item(key = "wine_compact_footer", contentType = "footer") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        footerSlot()
                    }
                }
            }
        }
        }
    }

    var lastSelectedWine by remember { mutableStateOf<Wine?>(null) }
    SideEffect {
        if (selectedWine != null) {
            lastSelectedWine = selectedWine
        }
    }
    AnimatedVisibility(
        visible = selectedWine != null,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180)),
    ) {
        val wine = selectedWine ?: lastSelectedWine
        if (wine != null) {
            WineDetailPopup(
                wine = wine,
                viewModel = viewModel,
                isLoggedIn = isLoggedIn,
                userName = userName,
                userEmail = userEmail,
                isDetailVisible = selectedWine != null,
                scrollState = detailScrollState,
                showShareMenuOverride = showShareMenu,
                onShowShareMenuChange = onShowShareMenuChange,
                onDismissRequest = {
                    viewModel.clearSelectedWine()
                },
            )
        }
    }
    } // root Box
}

@Composable
fun LargeScreenWinePage(
    filteredWines: List<Wine>,
    selectedWine: Wine?,
    viewModel: WinePageViewModel,
    isLoggedIn: Boolean,
    userName: String?,
    userEmail: String?,
    listFraction: Float = 0.30f,
    recommendations: List<WineRecommendation> = emptyList(),
    isFetchingRecs: Boolean = false,
    isLoaded: Boolean = false,
    lastError: String? = null,
    onRetry: (() -> Unit)? = null,
    recPanelExpanded: Boolean = false,
    onRecPanelExpandedChange: (Boolean) -> Unit = {},
    listState: LazyListState = rememberWdwLazyListState(),
    detailScrollState: ScrollState = rememberScrollState(),
    searchBarSlot: (@Composable () -> Unit)? = null,
    onRecommendationWineClick: ((String) -> Unit)? = null,
    showShareMenu: Boolean? = null,
    onShowShareMenuChange: ((Boolean) -> Unit)? = null,
    footerSlot: @Composable () -> Unit = {},
) {
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()

    Row(modifier = Modifier.fillMaxSize()) {

        Column(
            modifier = Modifier
                .fillMaxWidth(listFraction)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (searchBarSlot != null) {
                searchBarSlot()
            } else {
                SearchBar(
                    label = "Search our wine list",
                    query = searchQuery,
                    onQueryChange = { viewModel.setSearchQuery(it) }
                )
            }

            if (!isLoaded && filteredWines.isEmpty()) {
                ShimmerHost {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        repeat(6) { WineListItemSkeleton() }
                    }
                }
            } else if (filteredWines.isEmpty()) {
                if (lastError != null && searchQuery.isBlank()) {
                    OfflineOrErrorState(
                        title = "Couldn't load wines",
                        subtitle = lastError,
                        onRetry = onRetry,
                    )
                } else if (searchQuery.isNotBlank()) {
                    OfflineOrErrorState(
                        title = "No wines match \"$searchQuery\"",
                        subtitle = "Try a different grape, region, or wine name.",
                    )
                } else {
                    ComingSoonPlaceholder(
                        title = "Wine Collection",
                        subtitle = "Our curated wine list is being prepared. Check back soon!"
                    )
                }
            } else {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    elevation = CardDefaults.cardElevation(4.dp)
                ){
                    Text(
                        text = "Our Favorite Wine List",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .padding(16.dp)
                            .semantics { heading() }
                    )
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state          = listState,
                            cacheWindow    = WdwListCacheWindow,
                            modifier       = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 120.dp)
                        ) {
                            items(
                                items = filteredWines,
                                key = { it.id },
                                contentType = { "wine_list_item" },
                            ) { wine ->
                                ScrollReveal(itemKey = "wine_${wine.id}") {
                                    WineListItem(
                                        wine = wine,
                                        isSelected = (wine.id == selectedWine?.id),
                                        onClick = { viewModel.setSelectedWine(wine) }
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

            Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.background),
        ) {
            // Only show panel if there are results or a fetch is in flight
            if (isLoggedIn && (recommendations.isNotEmpty() || isFetchingRecs)) {
                WineRecommendationPanel(
                    recommendations = recommendations,
                    isLoading = isFetchingRecs,
                    expanded = recPanelExpanded,
                    onExpandedChange = onRecPanelExpandedChange,
                    onWineClick = { name ->
                        if (onRecommendationWineClick != null) {
                            onRecommendationWineClick(name)
                        } else {
                            val match = filteredWines.firstOrNull {
                                it.name.equals(name, ignoreCase = true)
                            }
                            if (match != null) {
                                viewModel.setSelectedWine(match)
                            }
                        }
                    }
                )
            }
            Card(
                modifier = Modifier.padding(16.dp),
                elevation = CardDefaults.cardElevation(4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ){
                AnimatedContent(
                    targetState = selectedWine,
                    transitionSpec = {
                        (fadeIn(tween(240)) + slideInVertically(tween(240)) { it / 28 }) togetherWith
                            fadeOut(tween(160))
                    },
                    contentKey = { it?.id ?: "empty" },
                    label = "wineDetailTransition",
                ) { wine ->
                    if (wine == null) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (searchQuery.isNotBlank()) {
                                        "No wines match \"$searchQuery\""
                                    } else {
                                        "Select a wine to see details"
                                    },
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            footerSlot()
                        }
                    } else {
                        // Detach outgoing fadeOut pane from the shared detailScrollState so
                        // outgoing and incoming AnimatedContent panes never fight over one ScrollState.
                        val paneScrollState = if (wine.id == selectedWine?.id) {
                            detailScrollState
                        } else {
                            remember(wine.id) { ScrollState(initial = detailScrollState.value) }
                        }
                        WineDetail(
                            wine = wine,
                            viewModel = viewModel,
                            isLoggedIn = isLoggedIn,
                            userName = userName,
                            userEmail = userEmail,
                            scrollState = paneScrollState,
                            showShareMenuOverride = showShareMenu,
                            onShowShareMenuChange = onShowShareMenuChange,
                            footerSlot = footerSlot,
                        )
                    }
                }
            }
        }
    }
}

// ─── Vino Wine Recommendation Panel ─────────────────────────────────────────

@Composable
fun WineRecommendationPanel(
    recommendations: List<WineRecommendation>,
    isLoading: Boolean,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onWineClick: (String) -> Unit = {}
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        // ── Orange pill trigger ───────────────────────────────────────
        Card(
            modifier = Modifier
                .clickable { onExpandedChange(!expanded) },
            shape = RoundedCornerShape(50),
            colors = CardDefaults.cardColors(
                containerColor = if (expanded) WdwOrange else WdwOrange.copy(alpha = 0.18f)
            ),
            elevation = CardDefaults.cardElevation(2.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    WdwAsyncImage(
                        url = VinoAvatarUrl,
                        contentDescription = "Vino",
                        decodeWidthPx = 96,
                        decodeHeightPx = 96,
                        cacheTag = "avatar96",
                        showShimmerWhileLoading = false,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                Text(
                    text = if (isLoading) "Finding your next wine…"
                           else if (expanded) "Vino's Picks  ▲"
                           else "Vino's Picks",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (expanded) Color.White else WdwOrange,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // ── Recommendation cards (only when expanded) ─────────────────
        if (expanded) {
            Spacer(modifier = Modifier.height(6.dp))
            if (isLoading) {
                androidx.compose.material3.LinearProgressIndicator(
                    modifier = Modifier
                        .widthIn(max = 500.dp)
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = WdwOrange
                )
            } else {
                recommendations.forEach { rec ->
                    Row(
                        modifier = Modifier
                            .widthIn(max = 500.dp)
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onWineClick(rec.name) }
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        // Orange left accent strip
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(WdwOrange)
                        )
                        Column(
                            modifier = Modifier.padding(
                                start = 10.dp, end = 12.dp,
                                top = 8.dp, bottom = 8.dp
                            )
                        ) {
                            Text(
                                text = rec.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = WdwOrange,
                                fontWeight = FontWeight.Bold
                            )
                            if (rec.wine_type.isNotEmpty() || rec.region.isNotEmpty()) {
                                Text(
                                    text = listOf(rec.wine_type, rec.region)
                                        .filter { it.isNotEmpty() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                )
                            }
                            Text(
                                text = rec.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WineImageFallback() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                RoundedCornerShape(16.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = WdwIcons.WineBar,
            contentDescription = null,
            tint = WdwOrange.copy(alpha = 0.55f),
            modifier = Modifier.size(48.dp),
        )
    }
}
