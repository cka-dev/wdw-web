package net.winedownwednesday.web.composables

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlexBox
import androidx.compose.foundation.layout.FlexDirection
import androidx.compose.foundation.layout.FlexWrap
import androidx.compose.foundation.layout.Grid
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.size.Scale
import coil3.size.Size
import net.winedownwednesday.web.data.Member
import net.winedownwednesday.web.data.MemberSection
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.data.network.NetworkMonitor
import net.winedownwednesday.web.ui.icons.WdwIcons
import net.winedownwednesday.web.viewmodels.LoginUIState
import net.winedownwednesday.web.viewmodels.MembersPageViewModel
import net.winedownwednesday.web.viewmodels.matchesQuery
import net.winedownwednesday.web.vibrate
import org.koin.compose.koinInject

// ---------------------------------------------------------------------------
// MembersPage — adaptive list + detail
// ---------------------------------------------------------------------------
private data class MembersSearchParams(
    val label: String,
    val query: String,
    val useTwoColumnLayout: Boolean,
    val isObscuredByModal: Boolean,
    val onQueryChange: (String) -> Unit,
)

@Composable
fun MembersPage(
    sizeInfo: WindowSizeInfo,
    uiState: LoginUIState,
    userProfileData: UserProfileData?,
    footerSlot: @Composable () -> Unit = {},
) {
    val viewModel: MembersPageViewModel = koinInject()
    val memberSections by viewModel.allMemberSections.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val hasCompletedNetworkRefresh by viewModel.hasCompletedNetworkRefresh.collectAsStateWithLifecycle()
    val lastError by viewModel.lastError.collectAsStateWithLifecycle()
    val selectedMember by viewModel.selectedMember.collectAsStateWithLifecycle()
    val searchQuery   by viewModel.searchQuery.collectAsStateWithLifecycle()

    val isTouchDevice = LocalIsTouchDevice.current
    val isRefreshing by viewModel.isManualRefreshing.collectAsStateWithLifecycle()
    val gridState = rememberWdwLazyGridState()
    // Retain lastSelectedMember across exit animations so detailScrollState stays pinned
    // to the exiting member's scroll offset until the exit animation completes.
    var lastSelectedMember by remember { mutableStateOf(selectedMember) }
    LaunchedEffect(selectedMember) {
        if (selectedMember != null) {
            lastSelectedMember = selectedMember
        }
    }
    val detailScrollState = key((selectedMember ?: lastSelectedMember)?.id) { rememberScrollState() }
    var showFullPhoto by rememberSaveable(selectedMember?.id) { mutableStateOf(false) }
    var showQrDialog by rememberSaveable(selectedMember?.id) { mutableStateOf(false) }
    val isAuthenticated = uiState is LoginUIState.Authenticated

    // Dismiss selected member detail pane / modal cleanly on Escape
    WdwOverlayEscapeHandler(
        enabled = selectedMember != null && !showFullPhoto && !showQrDialog,
        priority = 5,
        onDismiss = { viewModel.clearSelectedMember() },
    )

    // Deep-link: auto-select a member by ID (only clear unmatched IDs after live network refresh)
    val pendingMemberId by viewModel.pendingMemberId.collectAsStateWithLifecycle()
    LaunchedEffect(memberSections, pendingMemberId, isLoading, hasCompletedNetworkRefresh) {
        val id = pendingMemberId ?: return@LaunchedEffect
        val allMembers = memberSections.flatMap { it.members }
        val match = allMembers.firstOrNull { it.id == id }
        if (match != null) {
            viewModel.setSelectedMember(match)
            viewModel.clearPendingMemberId()
        } else if (!isLoading && hasCompletedNetworkRefresh) {
            viewModel.clearPendingMemberId()
        }
    }

    // URL sync hoisted above breakpoint switch so 840dp resizes never flicker the hash
    // and leaving the Members tab never clobbers another route's browser history.
    LaunchedEffect(selectedMember?.id) {
        val id = selectedMember?.id
        val cur = kotlinx.browser.window.location.hash
        if (!cur.startsWith("#members")) return@LaunchedEffect
        if (id != null) {
            val target = "#members?memberId=$id"
            if (cur != target) {
                kotlinx.browser.window.history.replaceState(
                    kotlinx.browser.window.history.state, "", target
                )
            }
        } else if (cur.startsWith("#members?")) {
            kotlinx.browser.window.history.replaceState(
                kotlinx.browser.window.history.state, "", "#members"
            )
        }
    }

    val sharedSearchBar = remember {
        movableContentOf<MembersSearchParams> { params ->
            val focusRequester = remember { FocusRequester() }
            val focusManager = LocalFocusManager.current
            var isFocusedNow by remember { mutableStateOf(false) }
            var lastLayoutKey by remember { mutableStateOf(params.useTwoColumnLayout) }
            var shouldRestoreFocus by remember { mutableStateOf(false) }
            if (params.useTwoColumnLayout != lastLayoutKey) {
                if (isFocusedNow && !params.isObscuredByModal) {
                    shouldRestoreFocus = true
                }
                lastLayoutKey = params.useTwoColumnLayout
            }
            LaunchedEffect(params.isObscuredByModal) {
                if (params.isObscuredByModal && isFocusedNow) {
                    shouldRestoreFocus = false
                    try {
                        focusManager.clearFocus()
                    } catch (_: Throwable) {
                        // Ignore if focus tree is detached
                    }
                }
            }
            LaunchedEffect(params.useTwoColumnLayout, shouldRestoreFocus, params.isObscuredByModal) {
                if (shouldRestoreFocus) {
                    shouldRestoreFocus = false
                    if (!params.isObscuredByModal) {
                        try {
                            focusRequester.requestFocus()
                        } catch (_: Throwable) {
                            // Ignore if detached before focus restoration
                        }
                    }
                }
            }
            RegisterSearchShortcut(
                enabled = !params.isObscuredByModal,
                onFocusSearch = {
                    try {
                        focusRequester.requestFocus()
                    } catch (_: Throwable) {
                        // Ignore if detached
                    }
                },
            )
            SearchBar(
                label = params.label,
                query = params.query,
                onQueryChange = params.onQueryChange,
                modifier = Modifier
                    .focusRequester(focusRequester)
                    .onFocusChanged { isFocusedNow = it.hasFocus },
            )
        }
    }

    val onDetailExitComplete: () -> Unit = {
        if (viewModel.selectedMember.value == null) {
            lastSelectedMember = null
        }
    }

    val membersContent: @Composable () -> Unit = {
        if (sizeInfo.useTwoColumnLayout) {
            // ── Wide: persistent side-by-side list + detail ──────────────────
            MembersListDetailLayout(
                memberSections   = memberSections,
                isLoading        = isLoading,
                lastError        = lastError,
                onRetry          = { viewModel.refresh {} },
                selectedMember   = selectedMember,
                lastSelectedMember = lastSelectedMember,
                onDetailExitComplete = onDetailExitComplete,
                searchQuery      = searchQuery,
                gridState        = gridState,
                detailScrollState = detailScrollState,
                onOpenFullPhoto  = { showFullPhoto = true },
                onOpenQrDialog   = { showQrDialog = true },
                onMemberClick    = {
                    hapticVibrate(HapticDuration.TICK, HapticCategory.DIALOGS)
                    viewModel.setSelectedMember(it)
                },
                onDetailClose    = { viewModel.clearSelectedMember() },
                onSearchChange   = { viewModel.setSearchQuery(it) },
                searchBarSlot    = {
                    sharedSearchBar(
                        MembersSearchParams(
                            label = "Search members",
                            query = searchQuery,
                            useTwoColumnLayout = true,
                            isObscuredByModal = false,
                            onQueryChange = { viewModel.setSearchQuery(it) },
                        )
                    )
                },
                uiState          = uiState,
                userProfileData  = userProfileData,
                footerSlot       = footerSlot,
            )
        } else {
            // ── Narrow: grid + modal dialog ───────────────────────────────────
            MembersGridLayout(
                memberSections  = memberSections,
                isLoading       = isLoading,
                lastError       = lastError,
                onRetry         = { viewModel.refresh {} },
                selectedMember  = selectedMember,
                lastSelectedMember = lastSelectedMember,
                onDetailExitComplete = onDetailExitComplete,
                searchQuery     = searchQuery,
                gridState       = gridState,
                detailScrollState = detailScrollState,
                onOpenFullPhoto = { showFullPhoto = true },
                onOpenQrDialog  = { showQrDialog = true },
                onMemberClick   = {
                    hapticVibrate(HapticDuration.TICK, HapticCategory.DIALOGS)
                    viewModel.setSelectedMember(it)
                },
                onDismiss       = { viewModel.clearSelectedMember() },
                onSearchChange  = { viewModel.setSearchQuery(it) },
                searchBarSlot   = {
                    sharedSearchBar(
                        MembersSearchParams(
                            label = "Search members",
                            query = searchQuery,
                            useTwoColumnLayout = false,
                            isObscuredByModal = selectedMember != null,
                            onQueryChange = { viewModel.setSearchQuery(it) },
                        )
                    )
                },
                uiState         = uiState,
                userProfileData = userProfileData,
                footerSlot      = footerSlot,
            )
        }
    }

    WdwPullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            viewModel.refresh {}
        },
        enabled = isTouchDevice,
        modifier = Modifier.fillMaxSize(),
    ) { membersContent() }

    // Hoisted dialogs survive 840dp (Medium <-> Expanded) layout transitions seamlessly
    selectedMember?.let { member ->
        if (showFullPhoto) {
            val platformContext = LocalPlatformContext.current
            val fullPhotoRequest = remember(member.profilePictureUrl, platformContext) {
                member.profilePictureUrl.takeIf { it.isNotBlank() }?.let { url ->
                    ImageRequest.Builder(platformContext)
                        .data(url)
                        .size(Size(1200, 1200))
                        .scale(Scale.FIT)
                        .memoryCacheKey("$url#full1200")
                        .build()
                }
            }
            Dialog(onDismissRequest = { showFullPhoto = false }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .clickable { showFullPhoto = false },
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model              = fullPhotoRequest ?: member.profilePictureUrl,
                        contentDescription = "${member.name}'s full photo",
                        contentScale       = ContentScale.Fit,
                        modifier           = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp)),
                    )
                }
            }
        }

        if (showQrDialog && isAuthenticated) {
            QrCodeDialog(
                url = buildShareUrl("member", member.id.toString()),
                title = member.name,
                onDismiss = { showQrDialog = false }
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Wide screen — list pane left, detail pane right (no modal)
// ---------------------------------------------------------------------------
@Composable
private fun MembersListDetailLayout(
    memberSections:    List<MemberSection>,
    isLoading:         Boolean,
    lastError:         String?,
    onRetry:           () -> Unit,
    selectedMember:    Member?,
    lastSelectedMember: Member?,
    onDetailExitComplete: () -> Unit,
    searchQuery:       String,
    gridState:         LazyGridState,
    detailScrollState: ScrollState,
    onOpenFullPhoto:   () -> Unit,
    onOpenQrDialog:    () -> Unit,
    onMemberClick:     (Member) -> Unit,
    onDetailClose:     () -> Unit,
    onSearchChange:    (String) -> Unit,
    searchBarSlot:     (@Composable () -> Unit)? = null,
    uiState:           LoginUIState,
    userProfileData:   UserProfileData?,
    footerSlot:        @Composable () -> Unit = {},
) {
    val memberInfoFlags = LocalFeatureFlags.current
    val includeEmailInSearch = if (memberInfoFlags.memberInfoGating) {
        userProfileData?.isMember == true && uiState is LoginUIState.Authenticated
    } else {
        true
    }
    val filteredSections = remember(memberSections, searchQuery, includeEmailInSearch) {
        memberSections.mapNotNull { section ->
            val filtered = section.members.filter {
                it.matchesQuery(searchQuery, includeEmail = includeEmailInSearch)
            }
            if (filtered.isEmpty()) null else section.title to filtered
        }
    }

    val hasDetail = selectedMember != null

    // Pure GPU graphicsLayer slide + fade for the detail pane (260ms, zero layout thrash).
    // Keep as State<Float> so .value is ONLY read inside derivedStateOf and graphicsLayer
    // (zero 60fps recomposition of MembersListDetailLayout).
    val detailRevealState = animateFloatAsState(
        targetValue = if (hasDetail) 1f else 0f,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "detailReveal",
    )
    val isDetailVisible by remember {
        derivedStateOf { detailRevealState.value > 0.001f }
    }

    // Keep the grid at 55% until the exit slide completes so cards and the
    // scrollbar never snap to 100% behind the sliding-out detail pane.
    val keepGridNarrow = hasDetail || isDetailVisible

    val latestOnDetailExitComplete by rememberUpdatedState(onDetailExitComplete)
    LaunchedEffect(isDetailVisible, hasDetail) {
        if (!isDetailVisible && !hasDetail) {
            latestOnDetailExitComplete()
        }
    }
    val activeMember = selectedMember ?: lastSelectedMember

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // ── Left: scrollable member grid ─────────────────────────────────
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(if (keepGridNarrow) 0.55f else 1f)
                .fillMaxHeight()
        ) {
            if (searchBarSlot != null) {
                searchBarSlot()
            } else {
                SearchBar(
                    label         = "Search members",
                    query         = searchQuery,
                    onQueryChange = onSearchChange,
                )
            }
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val horizontalPadding = 40.dp  // 16.dp start + 24.dp end
                val spacing = 12.dp
                val minSize = 260.dp
                val targetColumns = maxOf(
                    1,
                    ((maxWidth - horizontalPadding + spacing) / (minSize + spacing)).toInt()
                )
                when {
                    isLoading && memberSections.isEmpty() -> {
                        ShimmerHost {
                            LazyVerticalGrid(
                                columns               = GridCells.Fixed(targetColumns),
                                modifier              = Modifier.fillMaxSize(),
                                contentPadding        = PaddingValues(start = 16.dp, end = 24.dp, top = 8.dp, bottom = 120.dp),
                                verticalArrangement   = Arrangement.spacedBy(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    count = 12,
                                    key = { "member_skel_$it" },
                                    contentType = { "member_skeleton" },
                                ) {
                                    MemberCardSkeleton()
                                }
                            }
                        }
                    }
                    memberSections.isEmpty() && lastError != null -> {
                        OfflineOrErrorState(
                            title = "Couldn't load members",
                            subtitle = lastError,
                            onRetry = onRetry,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    filteredSections.isEmpty() && searchQuery.isNotBlank() -> {
                        OfflineOrErrorState(
                            title = "No members match \"$searchQuery\"",
                            subtitle = "Try a different name, role, or interest.",
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    else -> {
                        LazyVerticalGrid(
                            columns               = GridCells.Fixed(targetColumns),
                            state                 = gridState,
                            modifier              = Modifier.fillMaxSize(),
                            contentPadding        = PaddingValues(start = 16.dp, end = 24.dp, top = 8.dp, bottom = 0.dp),
                            verticalArrangement   = wdwStickyFooterArrangement(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            filteredSections.forEach { (sectionTitle, filtered) ->
                                item(
                                    key  = "header_$sectionTitle",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "member_header",
                                ) {
                                    MemberSectionHeader(sectionTitle)
                                }
                                itemsIndexed(
                                    items = filtered,
                                    key   = { _, member -> member.id },
                                    contentType = { _, _ -> "member_card" },
                                ) { index, member ->
                                    GridItemReveal(
                                        index    = index,
                                        itemKey  = "member_${member.id}",
                                        modifier = Modifier.animateItem(
                                            placementSpec = tween(240, easing = FastOutSlowInEasing),
                                            fadeInSpec    = tween(200),
                                            fadeOutSpec   = tween(200),
                                        )
                                    ) {
                                        MemberCard(
                                            member     = member,
                                            isSelected = member.id == selectedMember?.id,
                                            onClick    = { onMemberClick(member) },
                                        )
                                    }
                                }
                            }
                            item(
                                key = "members_wide_footer",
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
        }

        // ── Right: detail pane (GPU slide + fade over 260ms) ──────────
        if (isDetailVisible) {
            val detailInteractionSource = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxWidth(0.45f)
                    .fillMaxHeight()
                    .graphicsLayer {
                        val reveal = detailRevealState.value
                        translationX = size.width * (1f - reveal)
                        alpha = reveal
                    }
                    // Absorb taps on empty detail background so they never click cards underneath
                    .clickable(
                        interactionSource = detailInteractionSource,
                        indication = null,
                        onClick = {},
                    )
            ) {
                activeMember?.let { member ->
                    MemberDetailPane(
                        member          = member,
                        scrollState     = detailScrollState,
                        onOpenFullPhoto = onOpenFullPhoto,
                        onOpenQrDialog  = onOpenQrDialog,
                        onClose         = onDetailClose,
                        uiState         = uiState,
                        userProfileData = userProfileData,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Narrow screen — grid + dialog on tap
// ---------------------------------------------------------------------------
@Composable
private fun MembersGridLayout(
    memberSections:    List<MemberSection>,
    isLoading:         Boolean,
    lastError:         String?,
    onRetry:           () -> Unit,
    selectedMember:    Member?,
    lastSelectedMember: Member?,
    onDetailExitComplete: () -> Unit,
    searchQuery:       String,
    gridState:         LazyGridState,
    detailScrollState: ScrollState,
    onOpenFullPhoto:   () -> Unit,
    onOpenQrDialog:    () -> Unit,
    onMemberClick:     (Member) -> Unit,
    onDismiss:         () -> Unit,
    onSearchChange:    (String) -> Unit,
    searchBarSlot:     (@Composable () -> Unit)? = null,
    uiState:           LoginUIState,
    userProfileData:   UserProfileData?,
    footerSlot:        @Composable () -> Unit = {},
) {
    val memberInfoFlags = LocalFeatureFlags.current
    val includeEmailInSearch = if (memberInfoFlags.memberInfoGating) {
        userProfileData?.isMember == true && uiState is LoginUIState.Authenticated
    } else {
        true
    }
    val filteredSections = remember(memberSections, searchQuery, includeEmailInSearch) {
        memberSections.mapNotNull { section ->
            val filtered = section.members.filter {
                it.matchesQuery(searchQuery, includeEmail = includeEmailInSearch)
            }
            if (filtered.isEmpty()) null else section.title to filtered
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (searchBarSlot != null) {
            searchBarSlot()
        } else {
            SearchBar(
                label         = "Search our members directory",
                query         = searchQuery,
                onQueryChange = onSearchChange,
            )
        }
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                isLoading && memberSections.isEmpty() -> {
                    ShimmerHost {
                        LazyVerticalGrid(
                            columns               = GridCells.Adaptive(minSize = 140.dp),
                            modifier              = Modifier.fillMaxSize(),
                            contentPadding        = PaddingValues(16.dp),
                            verticalArrangement   = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(
                                count = 10,
                                key = { "member_compact_skel_$it" },
                                contentType = { "member_skeleton" },
                            ) {
                                MemberCardSkeleton()
                            }
                        }
                    }
                }
                memberSections.isEmpty() && lastError != null -> {
                    OfflineOrErrorState(
                        title = "Couldn't load members",
                        subtitle = lastError,
                        onRetry = onRetry,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                filteredSections.isEmpty() && searchQuery.isNotBlank() -> {
                    OfflineOrErrorState(
                        title = "No members match \"$searchQuery\"",
                        subtitle = "Try a different name, role, or interest.",
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                else -> {
                    LazyVerticalGrid(
                        columns              = GridCells.Adaptive(minSize = 140.dp),
                        state                = gridState,
                        modifier             = Modifier.fillMaxSize(),
                        contentPadding       = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 0.dp),
                        verticalArrangement  = wdwStickyFooterArrangement(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        filteredSections.forEach { (sectionTitle, filtered) ->
                            item(
                                key = "header_$sectionTitle",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "member_header",
                            ) {
                                MemberSectionHeader(sectionTitle)
                            }
                            itemsIndexed(
                                items = filtered,
                                key = { _, member -> member.id },
                                contentType = { _, _ -> "member_card" },
                            ) { index, member ->
                                GridItemReveal(index = index, itemKey = "member_${member.id}") {
                                    MemberCard(
                                        member         = member,
                                        isSelected     = selectedMember?.id == member.id,
                                        avatarModifier = Modifier.wdwSharedElementManaged(
                                            key = "member_avatar_${member.id}",
                                            visible = selectedMember?.id != member.id,
                                        ),
                                        onClick        = { onMemberClick(member) },
                                    )
                                }
                            }
                        }
                        item(
                            key = "members_compact_footer",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "footer",
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 20.dp)
                                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                            ) {
                                footerSlot()
                            }
                        }
                    }
                    VerticalScrollbar(
                        adapter  = rememberScrollbarAdapter(gridState),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(end = 2.dp),
                        style = wdwScrollbarStyle()
                    )
                }
            }
        }
    }

    val latestOnDetailExitComplete by rememberUpdatedState(onDetailExitComplete)
    AnimatedVisibility(
        visible = selectedMember != null,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180)),
    ) {
        DisposableEffect(Unit) {
            onDispose {
                latestOnDetailExitComplete()
            }
        }
        val member = selectedMember ?: lastSelectedMember
        if (member != null) {
            WdwModalOverlay(
                onDismissRequest = onDismiss,
                maxWidth = 540.dp,
                widthFraction = 0.94f,
                maxHeightFraction = 0.88f,
                showCrest = true,
            ) {
                MemberDetailPane(
                    member          = member,
                    scrollState     = detailScrollState,
                    onOpenFullPhoto = onOpenFullPhoto,
                    onOpenQrDialog  = onOpenQrDialog,
                    onClose         = onDismiss,
                    uiState         = uiState,
                    userProfileData = userProfileData,
                    isModal         = true,
                    avatarModifier  = Modifier.wdwSharedElementManaged(
                        key = "member_avatar_${member.id}",
                        visible = selectedMember != null,
                    ),
                )
            }
        }
    }
    } // root Box
}

// ---------------------------------------------------------------------------
// Single unified MemberCard — replaces MemberCard + CompactMemberCard
// ---------------------------------------------------------------------------
@Composable
fun MemberCard(
    member:         Member,
    isSelected:     Boolean = false,
    onClick:        () -> Unit,
    avatarModifier: Modifier = Modifier,
    modifier:       Modifier = Modifier,
) {
    Card(
        modifier  = modifier
            .fillMaxWidth()
            .aspectRatio(0.85f)
            .hoverScale()
            .clickable(onClick = onClick),
        shape     = RoundedCornerShape(12.dp),
        colors    = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 12.dp else 4.dp),
        border    = if (isSelected)
            androidx.compose.foundation.BorderStroke(2.dp, Color(0xFFFF7F33))
        else null,
    ) {
        Column(
            modifier              = Modifier.fillMaxSize().padding(8.dp),
            horizontalAlignment   = Alignment.CenterHorizontally,
            verticalArrangement   = Arrangement.Center,
        ) {
            MemberAvatar(
                name     = member.name,
                imageUrl = member.profilePictureUrl,
                size     = 80.dp,
                modifier = avatarModifier,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text      = member.name,
                style     = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines  = 2,
                overflow  = TextOverflow.Ellipsis,
                color     = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text      = member.role,
                style     = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                maxLines  = 1,
                overflow  = TextOverflow.Ellipsis,
                color     = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
            if (member.isEmeritus) {
                Spacer(Modifier.height(4.dp))
                val accent = wdwAccentColor()
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = accent.copy(alpha = 0.14f),
                ) {
                    Text(
                        text     = "🎖 Emeritus",
                        fontSize = 10.sp,
                        color    = accent,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Member detail — used both as a pane and inside the dialog
// ---------------------------------------------------------------------------
@Composable
private fun MemberDetailPane(
    member:          Member,
    scrollState:     ScrollState,
    onOpenFullPhoto: () -> Unit,
    onOpenQrDialog:  () -> Unit,
    onClose:         () -> Unit,
    uiState:         LoginUIState,
    userProfileData: UserProfileData?,
    isModal:         Boolean = false,
    avatarModifier:  Modifier = Modifier,
    modifier:        Modifier = Modifier,
) {
    var shareConfirmation by remember(member.id) { mutableStateOf<String?>(null) }
    var shareConfirmationTick by remember(member.id) { mutableIntStateOf(0) }
    val isAuthenticated = uiState is LoginUIState.Authenticated
    val shareUrl = buildShareUrl("member", member.id.toString())
    val accent = wdwAccentColor()

    val outerModifier = if (isModal) {
        modifier.fillMaxWidth()
    } else {
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    }

    Column(modifier = outerModifier) {
        // Sticky header: name + Emeritus badge + circular Close pill
        Row(
            modifier              = Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 14.dp, top = 16.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment     = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text      = member.name,
                    style     = if (isModal) MaterialTheme.typography.headlineSmall
                                else MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color     = MaterialTheme.colorScheme.onSurface,
                    maxLines  = 2,
                    overflow  = TextOverflow.Ellipsis,
                    modifier  = Modifier.semantics { heading() },
                )
                if (member.isEmeritus) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accent.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text       = "🎖 Emeritus",
                            fontSize   = 12.sp,
                            color      = accent,
                            fontWeight = FontWeight.Medium,
                            modifier   = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            WdwModalCloseButton(onClick = onClose)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

        Box(
            modifier = if (isModal) {
                Modifier.weight(1f, fill = false).fillMaxWidth()
            } else {
                Modifier.weight(1f).fillMaxWidth()
            }
        ) {
            SelectionContainer {
            Column(
                modifier = Modifier
                    .then(if (isModal) Modifier.fillMaxWidth() else Modifier.fillMaxSize())
                    .verticalScroll(scrollState)
                    .padding(horizontal = 22.dp, vertical = 20.dp),
            ) {
            // Share actions (auth-gated)
        if (isAuthenticated) {
            val shareOrCopy = rememberShareOrCopy()
            DisableSelection {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = {
                        val usedNative = shareOrCopy(
                            shareUrl,
                            member.name,
                            "Check out ${member.name}'s profile"
                        )
                        if (usedNative) {
                            shareConfirmation = null
                        } else {
                            shareConfirmation = "Link copied!"
                            shareConfirmationTick++
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (shareConfirmation != null)
                            Icons.Default.Check
                        else Icons.Default.Share,
                        contentDescription = "Share member",
                        tint = if (shareConfirmation != null)
                            Color(0xFF4CAF50)
                        else WdwOrange
                    )
                }
                IconButton(
                    onClick = onOpenQrDialog
                ) {
                    Icon(
                        imageVector = WdwIcons.QrCode2,
                        contentDescription = "Show QR code",
                        tint = WdwOrange
                    )
                }
            }
            }
            if (shareConfirmation != null) {
                LaunchedEffect(shareConfirmation, shareConfirmationTick) {
                    kotlinx.coroutines.delay(1500)
                    shareConfirmation = null
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Photo + role/email row
        Row(
            modifier              = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment     = Alignment.Top,
        ) {
            DisableSelection {
                MemberAvatar(
                    name     = member.name,
                    imageUrl = member.profilePictureUrl,
                    size     = 160.dp,
                    modifier = avatarModifier,
                    onClick  = onOpenFullPhoto,
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier            = Modifier.weight(1f),
            ) {
                MemberDetailField("Role",  member.role)

                val isMemberViewer = userProfileData?.isMember == true
                        && uiState == LoginUIState.Authenticated
                val memberInfoFlags = LocalFeatureFlags.current
                // When memberInfoGating is ON, only members see contact info.
                // When OFF, contact info is always visible (ungated).
                val showContactInfo = if (memberInfoFlags.memberInfoGating) {
                    isMemberViewer
                } else {
                    true
                }
                AnimatedVisibility(visible = showContactInfo) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MemberDetailField("Email",    member.email)
                        MemberDetailField("Phone",    member.phoneNumber)
                        MemberDetailField("Birthday", member.birthday)
                    }
                }
                AnimatedVisibility(
                    visible = memberInfoFlags.memberInfoGating && !showContactInfo
                ) {
                    Text(
                        text = "Contact details visible to members only",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                        fontStyle = FontStyle.Italic,
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(20.dp))

        // Extended fields — Compose 1.13 Grid for structured profile specs + FlexBox for wrapping tags
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val workFields = buildList {
                if (member.profession.isNotBlank()) add("Profession" to member.profession)
                if (member.company.isNotBlank()) add("Company" to member.company)
                member.business?.takeIf { it.isNotBlank() }?.let { add("Business" to it) }
            }
            if (workFields.isNotEmpty()) {
                Grid(
                    config = {
                        column(minmax(0.dp, 1.fr))
                        column(minmax(0.dp, 1.fr))
                        gap(row = 10.dp, column = 12.dp)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    workFields.forEach { (label, value) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                MemberDetailField(label, value)
                            }
                        }
                    }
                }
            }
            MemberTagFlexSection(
                label = "Interests / Hobbies",
                tags = member.interests,
            )
            MemberTagFlexSection(
                label = "Favourite Wines",
                tags = member.favoriteWines,
            )
        }
        }  // end Column
        }  // end SelectionContainer
        Box(modifier = Modifier.matchParentSize()) {
            VerticalScrollbar(
                adapter  = rememberScrollbarAdapter(scrollState),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(end = 3.dp, top = 6.dp, bottom = 6.dp),
                style = wdwScrollbarStyle()
            )
        }
        }  // end scrollable Box
    }  // end outer Column
}


// ---------------------------------------------------------------------------
// Helpers
// ---------------------------------------------------------------------------
@Composable
private fun MemberSectionHeader(title: String) {
    Text(
        text     = title,
        style    = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color    = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .padding(top = 16.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

@Composable
private fun MemberTagFlexSection(
    label: String,
    tags: List<String>,
) {
    val cleanTags = remember(tags) { tags.map { it.trim() }.filter { it.isNotEmpty() } }
    if (cleanTags.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = wdwAccentColor(),
            fontWeight = FontWeight.SemiBold,
        )
        FlexBox(
            config = {
                direction(FlexDirection.Row)
                wrap(FlexWrap.Wrap)
                rowGap(8.dp)
                columnGap(8.dp)
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            cleanTags.forEach { tag ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                ) {
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun MemberDetailField(label: String, value: String) {
    if (value.isBlank()) return
    Column(modifier = Modifier.padding(vertical = 2.dp)) {
        Text(
            text       = label,
            fontSize   = 11.sp,
            color      = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            fontWeight = FontWeight.Medium,
        )
        Text(
            text     = value,
            fontSize = 14.sp,
            color    = MaterialTheme.colorScheme.onSurface,
            maxLines = 6,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// Keep for backward compatibility with any remaining call sites
@Composable
fun MemberDetailRow(label: String, value: String) = MemberDetailField(label, value)

// ---------------------------------------------------------------------------
// Reusable avatar with initials fallback
// ---------------------------------------------------------------------------
@Composable
fun MemberAvatar(
    name: String,
    imageUrl: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val platformContext = LocalPlatformContext.current
    val cacheKey = if (imageUrl.isNullOrBlank()) null else "$imageUrl#avatar320"
    val avatarRequest = remember(imageUrl, platformContext) {
        if (imageUrl.isNullOrBlank() || cacheKey == null) null
        else ImageRequest.Builder(platformContext)
            .data(imageUrl)
            .size(Size(320, 320))
            .scale(Scale.FILL)
            .memoryCacheKey(cacheKey)
            .build()
    }
    var imageFailed by remember(avatarRequest) { mutableStateOf(false) }
    var imageLoaded by remember(avatarRequest) {
        val inMemory = avatarRequest != null && cacheKey != null &&
            SingletonImageLoader.get(platformContext).memoryCache?.get(
                MemoryCache.Key(cacheKey)
            ) != null
        mutableStateOf(inMemory)
    }
    var retryNonce by remember(avatarRequest) { mutableIntStateOf(0) }
    val reconnectEpoch by NetworkMonitor.reconnectEpoch.collectAsStateWithLifecycle()

    LaunchedEffect(reconnectEpoch) {
        if (imageFailed) {
            imageFailed = false
            imageLoaded = false
            retryNonce++
        }
    }

    val showImage = !imageUrl.isNullOrBlank() && !imageFailed

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(WdwOrange.copy(alpha = 0.15f))
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick)
                else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        if (!showImage || !imageLoaded) {
            val initials = remember(name) {
                name.split(" ")
                    .mapNotNull { it.firstOrNull()?.uppercase() }
                    .take(2)
                    .joinToString("")
                    .ifEmpty { "?" }
            }
            Text(
                text = initials,
                fontSize = (size.value * 0.35f).sp,
                fontWeight = FontWeight.Bold,
                color = WdwOrange,
            )
        }
        if (showImage && avatarRequest != null) {
            key(retryNonce) {
                AsyncImage(
                    model = avatarRequest,
                    contentDescription = "$name's photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    onSuccess = { imageLoaded = true },
                    onError = { imageFailed = true },
                )
            }
        }
    }
}
