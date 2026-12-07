package net.winedownwednesday.web.composables

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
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
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Scale
import coil3.size.Size
import net.winedownwednesday.web.data.Member
import net.winedownwednesday.web.data.MemberSection
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.ui.icons.WdwIcons
import net.winedownwednesday.web.viewmodels.LoginUIState
import net.winedownwednesday.web.viewmodels.MembersPageViewModel
import net.winedownwednesday.web.viewmodels.matchesQuery
import net.winedownwednesday.web.vibrate
import org.koin.compose.koinInject
import org.kodein.emoji.compose.m3.TextWithNotoImageEmoji

// ---------------------------------------------------------------------------
// MembersPage — adaptive list + detail
// ---------------------------------------------------------------------------
@Composable
fun MembersPage(
    sizeInfo: WindowSizeInfo,
    uiState: LoginUIState,
    userProfileData: UserProfileData?
) {
    val viewModel: MembersPageViewModel = koinInject()
    val memberSections by viewModel.allMemberSections.collectAsState()
    val selectedMember by viewModel.selectedMember.collectAsState()
    val searchQuery   by viewModel.searchQuery.collectAsState()

    val isTouchDevice = LocalIsTouchDevice.current
    var isRefreshing by remember { mutableStateOf(false) }

    // Deep-link: auto-select a member by ID
    val pendingMemberId by viewModel.pendingMemberId.collectAsState()
    LaunchedEffect(memberSections, pendingMemberId) {
        val id = pendingMemberId ?: return@LaunchedEffect
        val allMembers = memberSections.flatMap { it.members }
        val match = allMembers.firstOrNull { it.id == id }
        if (match != null) {
            viewModel.setSelectedMember(match)
            viewModel.clearPendingMemberId()
        }
    }

    val membersContent: @Composable () -> Unit = {
        if (sizeInfo.useTwoColumnLayout) {
            // ── Wide: persistent side-by-side list + detail ──────────────────
            MembersListDetailLayout(
                memberSections   = memberSections,
                selectedMember   = selectedMember,
                searchQuery      = searchQuery,
                onMemberClick    = {
                    hapticVibrate(HapticDuration.TICK, HapticCategory.DIALOGS)
                    viewModel.setSelectedMember(it)
                },
                onDetailClose    = { viewModel.clearSelectedMember() },
                onSearchChange   = { viewModel.setSearchQuery(it) },
                uiState          = uiState,
                userProfileData  = userProfileData,
            )
        } else {
            // ── Narrow: grid + modal dialog ───────────────────────────────────
            MembersGridLayout(
                memberSections  = memberSections,
                selectedMember  = selectedMember,
                searchQuery     = searchQuery,
                onMemberClick   = {
                    hapticVibrate(HapticDuration.TICK, HapticCategory.DIALOGS)
                    viewModel.setSelectedMember(it)
                },
                onDismiss       = { viewModel.clearSelectedMember() },
                onSearchChange  = { viewModel.setSearchQuery(it) },
                uiState         = uiState,
                userProfileData = userProfileData,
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
        ) { membersContent() }
    } else {
        membersContent()
    }
}

// ---------------------------------------------------------------------------
// Wide screen — list pane left, detail pane right (no modal)
// ---------------------------------------------------------------------------
@Composable
private fun MembersListDetailLayout(
    memberSections:  List<MemberSection>,
    selectedMember:  Member?,
    searchQuery:     String,
    onMemberClick:   (Member) -> Unit,
    onDetailClose:   () -> Unit,
    onSearchChange:  (String) -> Unit,
    uiState:         LoginUIState,
    userProfileData: UserProfileData?,
) {
    val memberInfoFlags = LocalFeatureFlags.current
    val includeEmailInSearch = if (memberInfoFlags.memberInfoGating) {
        userProfileData?.isMember == true && uiState is LoginUIState.Authenticated
    } else {
        true
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val fullWidth = maxWidth

        // Pre-calculate the target column count based on the FINAL grid width
        // so the grid restructures on frame 1, not mid-animation
        val targetGridWidth = if (selectedMember != null) fullWidth * 0.55f else fullWidth
        val horizontalPadding = 40.dp  // 16.dp start + 24.dp end
        val spacing = 12.dp
        val minSize = 260.dp
        val targetColumns = maxOf(
            1,
            ((targetGridWidth - horizontalPadding + spacing) / (minSize + spacing)).toInt()
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            horizontalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // ── Left: scrollable member grid ─────────────────────────────────
            val gridState = rememberLazyGridState()

            // Coordinated weight animation: both weights always sum to 1.0
            val detailFraction by animateFloatAsState(
                targetValue   = if (selectedMember != null) 0.45f else 0f,
                animationSpec = tween(800),
                label         = "detailFraction"
            )
            // Remember the last selected member so content stays visible during exit
            var displayedMember by remember { mutableStateOf<Member?>(null) }
            if (selectedMember != null) displayedMember = selectedMember
            // Clear once animation finishes fully
            if (detailFraction == 0f) displayedMember = null

            Column(
                modifier = Modifier
                    .weight(1f - detailFraction.coerceAtMost(0.449f))
                    .fillMaxHeight()
            ) {
                SearchBar(
                    label         = "Search members",
                    query         = searchQuery,
                    onQueryChange = onSearchChange,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyVerticalGrid(
                        columns               = GridCells.Fixed(targetColumns),
                        state                 = gridState,
                        modifier              = Modifier.fillMaxSize(),
                        contentPadding        = PaddingValues(start = 16.dp, end = 24.dp, top = 8.dp, bottom = 120.dp),
                        verticalArrangement   = Arrangement.spacedBy(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        memberSections.forEach { section ->
                            val filtered = section.members.filter {
                                it.matchesQuery(searchQuery, includeEmail = includeEmailInSearch)
                            }
                            if (filtered.isNotEmpty()) {
                                item(
                                    key  = "header_${section.title}",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    MemberSectionHeader(section.title)
                                }
                                itemsIndexed(
                                    items = filtered,
                                    key   = { _, member -> member.id }
                                ) { index, member ->
                                    GridItemReveal(
                                        index    = index,
                                        modifier = Modifier.animateItem(
                                            placementSpec = tween(300),
                                            fadeInSpec    = tween(300),
                                            fadeOutSpec   = tween(300),
                                        )
                                    ) {
                                        MemberCard(
                                            member     = member,
                                            isSelected = member == selectedMember,
                                            onClick    = { onMemberClick(member) },
                                        )
                                    }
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

            // ── Right: detail pane (coordinated weight animation) ─────────
            if (detailFraction > 0.001f) {
                Box(
                    modifier = Modifier
                        .weight(detailFraction.coerceAtLeast(0.001f))
                        .fillMaxHeight()
                        .graphicsLayer { alpha = (detailFraction / 0.45f).coerceIn(0f, 1f) }
                ) {
                    displayedMember?.let { member ->
                        MemberDetailPane(
                            member          = member,
                            onClose         = onDetailClose,
                            uiState         = uiState,
                            userProfileData = userProfileData,
                        )
                    }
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
    memberSections:  List<MemberSection>,
    selectedMember:  Member?,
    searchQuery:     String,
    onMemberClick:   (Member) -> Unit,
    onDismiss:       () -> Unit,
    onSearchChange:  (String) -> Unit,
    uiState:         LoginUIState,
    userProfileData: UserProfileData?,
) {
    val gridState = rememberLazyGridState()
    val memberInfoFlags = LocalFeatureFlags.current
    val includeEmailInSearch = if (memberInfoFlags.memberInfoGating) {
        userProfileData?.isMember == true && uiState is LoginUIState.Authenticated
    } else {
        true
    }
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SearchBar(
            label         = "Search our members directory",
            query         = searchQuery,
            onQueryChange = onSearchChange,
        )
        Box(modifier = Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns              = GridCells.Adaptive(minSize = 140.dp),
                state                = gridState,
                modifier             = Modifier.fillMaxSize(),
                contentPadding       = PaddingValues(16.dp),
                verticalArrangement  = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                memberSections.forEach { section ->
                    val filtered = section.members.filter {
                        it.matchesQuery(searchQuery, includeEmail = includeEmailInSearch)
                    }
                    if (filtered.isNotEmpty()) {
                        item(
                            key = "header_${section.title}",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            MemberSectionHeader(section.title)
                        }
                        itemsIndexed(
                            items = filtered,
                            key = { _, member -> member.id }
                        ) { index, member ->
                            GridItemReveal(index = index) {
                                MemberCard(
                                    member    = member,
                                    isSelected = false,
                                    onClick   = { onMemberClick(member) },
                                )
                            }
                        }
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

    if (selectedMember != null) {
        Dialog(
            onDismissRequest = onDismiss,
            properties       = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier  = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .padding(16.dp),
                shape     = RoundedCornerShape(16.dp),
                color     = MaterialTheme.colorScheme.surface,
            ) {
                MemberDetailPane(
                    member          = selectedMember,
                    onClose         = onDismiss,
                    uiState         = uiState,
                    userProfileData = userProfileData,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Single unified MemberCard — replaces MemberCard + CompactMemberCard
// ---------------------------------------------------------------------------
@Composable
fun MemberCard(
    member:     Member,
    isSelected: Boolean = false,
    onClick:    () -> Unit,
    modifier:   Modifier = Modifier,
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
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color(0xFFFF7F33).copy(alpha = 0.15f),
                ) {
                    TextWithNotoImageEmoji(
                        text     = "🎖 Emeritus",
                        fontSize = 10.sp,
                        color    = Color(0xFFFF7F33),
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
    onClose:         () -> Unit,
    uiState:         LoginUIState,
    userProfileData: UserProfileData?,
    modifier:        Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    var showFullPhoto by remember { mutableStateOf(false) }
    var shareConfirmation by remember { mutableStateOf<String?>(null) }
    var showQrDialog by remember { mutableStateOf(false) }
    val isAuthenticated = uiState is LoginUIState.Authenticated

    // URL sync: update hash while detail is open without clobbering newly navigated routes
    DisposableEffect(member.id) {
        val hash = "#members?memberId=${member.id}"
        kotlinx.browser.window.history.replaceState(
            null?.toJsString(), "", hash
        )
        onDispose {
            val cur = kotlinx.browser.window.location.hash
            if (cur == "#members" || cur.startsWith("#members?")) {
                kotlinx.browser.window.history.replaceState(
                    null?.toJsString(), "", "#members"
                )
            }
        }
    }

    val shareUrl = buildShareUrl("member", member.id.toString())

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .verticalScroll(scrollState)
                .padding(20.dp),
        ) {
        // Header: name + close button
        Row(
            modifier              = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment     = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text      = member.name,
                    style     = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color     = MaterialTheme.colorScheme.onSurface,
                    maxLines  = 2,
                    overflow  = TextOverflow.Ellipsis,
                    modifier  = Modifier.semantics { heading() },
                )
                if (member.isEmeritus) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFFF7F33).copy(alpha = 0.15f),
                    ) {
                        TextWithNotoImageEmoji(
                            text       = "🎖 Emeritus",
                            fontSize   = 12.sp,
                            color      = Color(0xFFFF7F33),
                            fontWeight = FontWeight.Medium,
                            modifier   = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            IconButton(onClick = onClose) {
                Icon(
                    imageVector        = Icons.Default.Close,
                    contentDescription = "Close",
                    tint               = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
            }
        }

        // Share actions (auth-gated)
        if (isAuthenticated) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = {
                        val usedNative = shareOrCopy(
                            url = shareUrl,
                            title = member.name,
                            text = "Check out ${member.name}'s profile"
                        )
                        shareConfirmation = if (usedNative) null
                            else "Link copied!"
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
                    onClick = { showQrDialog = true }
                ) {
                    Icon(
                        imageVector = WdwIcons.QrCode2,
                        contentDescription = "Show QR code",
                        tint = WdwOrange
                    )
                }
            }
            if (shareConfirmation != null) {
                LaunchedEffect(shareConfirmation) {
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
            MemberAvatar(
                name     = member.name,
                imageUrl = member.profilePictureUrl,
                size     = 160.dp,
                onClick  = { showFullPhoto = true },
            )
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

        // Extended fields
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MemberDetailField("Profession", member.profession)
            MemberDetailField("Company",   member.company)
            member.business?.takeIf { it.isNotEmpty() }?.let {
                MemberDetailField("Business", it)
            }
            MemberDetailField(
                "Interests / Hobbies",
                member.interests.joinToString(", ")
            )
            MemberDetailField(
                "Favourite Wines",
                member.favoriteWines.joinToString(", ")
            )
        }
        }  // end Column
        VerticalScrollbar(
            adapter  = rememberScrollbarAdapter(scrollState),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(end = 2.dp),
            style = wdwScrollbarStyle()
        )
    }  // end Box

    // Full-size profile photo dialog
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
            url = shareUrl,
            title = member.name,
            onDismiss = { showQrDialog = false }
        )
    }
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
    var imageFailed by remember(imageUrl) { mutableStateOf(false) }
    var imageLoaded by remember(imageUrl) { mutableStateOf(false) }
    val showImage = !imageUrl.isNullOrBlank() && !imageFailed
    val platformContext = LocalPlatformContext.current
    val avatarRequest = remember(imageUrl, platformContext) {
        if (imageUrl.isNullOrBlank()) null
        else ImageRequest.Builder(platformContext)
            .data(imageUrl)
            .size(Size(320, 320))
            .scale(Scale.FILL)
            .memoryCacheKey("$imageUrl#avatar320")
            .build()
    }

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
