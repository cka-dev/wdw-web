package net.winedownwednesday.web.composables

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.winedownwednesday.web.data.models.BlogPost
import net.winedownwednesday.web.data.models.ContentBlock
import net.winedownwednesday.web.ui.icons.WdwIcons
import net.winedownwednesday.web.viewmodels.BlogPageViewModel
import org.koin.compose.koinInject

private val MARKDOWN_SUMMARY_STRIP_REGEX = Regex("""[*#_~`]""")

@Composable
fun BlogPage(
    sizeInfo: WindowSizeInfo,
    isLoggedIn: Boolean = false,
    viewModel: BlogPageViewModel = koinInject()
) {
    val blogPosts by viewModel.blogPosts.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val hasCompletedNetworkRefresh by viewModel.hasCompletedNetworkRefresh.collectAsStateWithLifecycle()
    val lastError by viewModel.lastError.collectAsStateWithLifecycle()
    val summaries by viewModel.summaries.collectAsStateWithLifecycle()
    val summarizing by viewModel.summarizing.collectAsStateWithLifecycle()
    val summaryErrors by viewModel.summaryErrors.collectAsStateWithLifecycle()
    val selectedPost by viewModel.selectedPost.collectAsStateWithLifecycle()
    val postBodyError by viewModel.postBodyError.collectAsStateWithLifecycle()
    val showTldr by viewModel.showTldr.collectAsStateWithLifecycle()

    // Deep-link: auto-select a blog post by ID; clear unmatched ID only after network refresh
    // completes (never discard on stale IndexedDB cache hydration).
    val pendingPostId by viewModel.pendingPostId.collectAsStateWithLifecycle()
    LaunchedEffect(blogPosts, isLoading, hasCompletedNetworkRefresh, pendingPostId) {
        val id = pendingPostId ?: return@LaunchedEffect
        val posts = blogPosts
        val match = posts?.firstOrNull { it.id == id }
        if (match != null) {
            viewModel.selectPost(match)
            viewModel.clearPendingPostId()
        } else if (!isLoading && hasCompletedNetworkRefresh && posts != null) {
            viewModel.clearPendingPostId()
        }
    }

    // Hydrate cached TL;DR summary if user signs in while viewing an article
    LaunchedEffect(isLoggedIn, selectedPost?.id) {
        val postId = selectedPost?.id ?: return@LaunchedEffect
        if (isLoggedIn) {
            viewModel.hydrateSummaryIfCached(postId)
        }
    }

    // URL sync via LaunchedEffect (runs after AppNavigation's pushState so #home history
    // is never clobbered when returning to Blog with an already-selected article).
    LaunchedEffect(selectedPost?.id) {
        val id = selectedPost?.id
        val cur = kotlinx.browser.window.location.hash
        if (id != null) {
            if (cur == "#blog" || cur.startsWith("#blog?")) {
                val hash = "#blog?postId=$id"
                if (cur != hash) {
                    kotlinx.browser.window.history.replaceState(
                        kotlinx.browser.window.history.state, "", hash
                    )
                }
            }
        } else if (cur.startsWith("#blog?")) {
            kotlinx.browser.window.history.replaceState(
                kotlinx.browser.window.history.state, "", "#blog"
            )
        }
    }

    val isLoadingPostBody by viewModel.isLoadingPostBody.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isManualRefreshing.collectAsStateWithLifecycle()

    val padding = when (sizeInfo.widthClass) {
        WidthClass.Compact  -> 16.dp
        WidthClass.Medium   -> 24.dp
        WidthClass.Expanded -> 48.dp
        WidthClass.Large    -> 80.dp
        WidthClass.XLarge   -> 120.dp
    }

    val isTouchDevice = LocalIsTouchDevice.current
    // Hoist list scroll state above AnimatedContent & loading branch so opening an
    // article and pressing "Back to Posts" restores the user's exact scroll position.
    val blogListState = rememberWdwLazyListState()

    val blogContent: @Composable () -> Unit = {
    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
        if (isLoading && blogPosts.isNullOrEmpty()) {
            ShimmerHost {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = padding, end = padding,
                        top = padding, bottom = padding + 100.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(key = "blog_header_loading", contentType = "header") {
                        Column(modifier = Modifier.widthIn(max = 800.dp).fillMaxWidth()) {
                            Text(
                                text = "Tasting Notes",
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .padding(bottom = 8.dp)
                                    .semantics { heading() },
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Stories, news, and insights from the club.",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                                modifier = Modifier.padding(bottom = 16.dp)
                            )
                        }
                    }
                    items(3, key = { "blog_skel_$it" }, contentType = { "blog_skeleton" }) {
                        Box(modifier = Modifier.widthIn(max = 800.dp).fillMaxWidth()) {
                            BlogCardSkeleton()
                        }
                    }
                }
            }
        } else {
            AnimatedContent(
                targetState = selectedPost,
                transitionSpec = {
                    fadeIn(tween(240)) togetherWith fadeOut(tween(180))
                },
                contentKey = { it?.id ?: "blog_list" },
                label = "blogListDetailTransition",
            ) { post ->
            if (post != null) {
                // Detail View - Centered and constrained to a full 800dp reading column
                val detailListState = rememberWdwLazyListState()
                val detailScope = rememberCoroutineScope()
                var shareConfirmation by remember(post.id) { mutableStateOf<String?>(null) }
                var showQrDialog by rememberSaveable(post.id) { mutableStateOf(false) }
                val shareUrl = buildShareUrl("blog", post.id)
                val shareOrCopy = rememberShareOrCopy()
                val bodyText = remember(post.id, post.content) {
                    post.content.joinToString(" ") { block ->
                        when (block) {
                            is ContentBlock.Paragraph -> block.text
                            is ContentBlock.Heading -> block.text
                            is ContentBlock.Quote -> block.text
                            is ContentBlock.ListBlock -> block.items.joinToString(" ")
                            is ContentBlock.Code -> block.code.ifBlank { block.text }
                            else -> ""
                        }
                    }.trim()
                }
                val postId = post.id
                val summary = summaries[postId]
                val isSummarizing = summarizing.contains(postId)
                val summaryError = summaryErrors[postId]
                val canSummarize = isLoggedIn &&
                    (summary != null || isSummarizing || bodyText.length >= 50)

                LaunchedEffect(shareConfirmation) {
                    if (shareConfirmation != null) {
                        kotlinx.coroutines.delay(1500)
                        shareConfirmation = null
                    }
                }
                if (showQrDialog) {
                    QrCodeDialog(
                        url = shareUrl,
                        title = post.title,
                        onDismiss = { showQrDialog = false }
                    )
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = detailListState,
                        cacheWindow = WdwListCacheWindow,
                        contentPadding = PaddingValues(
                            start = padding,
                            end = padding,
                            top = padding,
                            bottom = padding + 100.dp,
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item(key = "post_header_${post.id}", contentType = "post_header") {
                            Column(modifier = Modifier.widthIn(max = 800.dp).fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .padding(bottom = 24.dp)
                                    .clickable { viewModel.selectPost(null) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                androidx.compose.material3.Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack, 
                                    contentDescription = "Back",
                                    tint = WdwOrange,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                                Text(
                                    text = "Back to Posts",
                                    color = WdwOrange,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            // Share actions
                            Row(
                                horizontalArrangement =
                                    Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(bottom = 8.dp)
                            ) {
                                androidx.compose.material3.IconButton(
                                    onClick = {
                                        val usedNative = shareOrCopy(
                                            shareUrl,
                                            post.title,
                                            "Check out: " +
                                                post.title
                                        )
                                        shareConfirmation =
                                            if (usedNative) null
                                            else "Link copied!"
                                    }
                                ) {
                                    androidx.compose.material3.Icon(
                                        imageVector =
                                            if (shareConfirmation != null)
                                                Icons.Default.Check
                                            else Icons.Default.Share,
                                        contentDescription =
                                            "Share post",
                                        tint =
                                            if (shareConfirmation != null)
                                                Color(0xFF4CAF50)
                                            else WdwOrange
                                    )
                                }
                                androidx.compose.material3.IconButton(
                                    onClick = {
                                        showQrDialog = true
                                    }
                                ) {
                                    androidx.compose.material3.Icon(
                                        imageVector =
                                            WdwIcons.QrCode2,
                                        contentDescription =
                                            "Show QR code",
                                        tint = WdwOrange
                                    )
                                }
                            }
                            
                            if (post.coverImageUrl.isNotBlank()) {
                                WdwAsyncImage(
                                    url = post.coverImageUrl,
                                    contentDescription = "Cover image",
                                    decodeWidthPx = 1200,
                                    decodeHeightPx = 675,
                                    cacheTag = "blogHero1200",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .wdwSharedElement(
                                            key = "blog_cover_${post.id}",
                                            animatedVisibilityScope = this@AnimatedContent,
                                        )
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(16.dp))
                                )
                            }
                            
                            Spacer(modifier = Modifier.height(32.dp))
                            
                            SelectionContainer {
                                Column {
                                    Text(
                                        text = post.title,
                                        style = MaterialTheme.typography.displayMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        lineHeight = 48.sp,
                                        modifier = Modifier
                                            .wdwSharedBounds(
                                                key = "blog_title_${post.id}",
                                                animatedVisibilityScope = this@AnimatedContent,
                                            )
                                            .semantics { heading() }
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = "By ${post.author} • ${(post.publishedAt ?: post.createdAt).take(10)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(32.dp))

                             // ── On-demand TL;DR pill ─────────────────────────────────
                             if (canSummarize) {
                                 Row(
                                     verticalAlignment = Alignment.CenterVertically,
                                     modifier = Modifier.padding(bottom = 8.dp)
                                 ) {
                                     Card(
                                         modifier = Modifier.clickable {
                                             val nextShow = !showTldr
                                             viewModel.setShowTldr(nextShow)
                                             if (nextShow && summary == null && !isSummarizing) {
                                                 viewModel.summarizePost(post.id, bodyText)
                                             }
                                         },
                                         shape = RoundedCornerShape(50),
                                         colors = CardDefaults.cardColors(
                                             containerColor = if (showTldr)
                                                 WdwOrange
                                             else
                                                 MaterialTheme.colorScheme.surfaceVariant
                                         )
                                     ) {
                                         Row(
                                             modifier = Modifier.padding(
                                                 horizontal = 10.dp, vertical = 6.dp
                                             ),
                                             verticalAlignment = Alignment.CenterVertically,
                                             horizontalArrangement = Arrangement.spacedBy(6.dp)
                                         ) {
                                             Box(
                                                 modifier = Modifier
                                                     .size(16.dp)
                                                     .clip(CircleShape),
                                                 contentAlignment = Alignment.Center
                                             ) {
                                                 WdwAsyncImage(
                                                     url = VinoAvatarUrl,
                                                     contentDescription = "Vino",
                                                     decodeWidthPx = 64,
                                                     decodeHeightPx = 64,
                                                     cacheTag = "vino64",
                                                     modifier = Modifier.fillMaxSize(),
                                                     contentScale = ContentScale.Crop,
                                                     showShimmerWhileLoading = false,
                                                 )
                                             }
                                             Text(
                                                 text = if (isSummarizing) "Summarizing…"
                                                        else if (showTldr) "TL;DR ▲"
                                                        else "✨ TL;DR",
                                                 style = MaterialTheme.typography.labelMedium,
                                                 color = if (showTldr) Color.White else WdwOrange
                                             )
                                         }
                                     }
                                 }
                                 if (showTldr && isSummarizing && summary == null) {
                                     Box(
                                         modifier = Modifier
                                             .fillMaxWidth()
                                             .padding(bottom = 16.dp)
                                             .clip(RoundedCornerShape(8.dp))
                                             .background(MaterialTheme.colorScheme.surfaceVariant)
                                             .padding(12.dp)
                                     ) {
                                         ShimmerHost {
                                             Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                 SkeletonLine(widthFraction = 0.92f, height = 13.dp)
                                                 SkeletonLine(widthFraction = 0.84f, height = 13.dp)
                                                 SkeletonLine(widthFraction = 0.68f, height = 13.dp)
                                             }
                                         }
                                     }
                                 } else if (showTldr && summary != null) {
                                     Row(
                                         modifier = Modifier
                                             .fillMaxWidth()
                                             .height(IntrinsicSize.Min)
                                             .padding(bottom = 16.dp)
                                             .clip(RoundedCornerShape(8.dp))
                                             .background(MaterialTheme.colorScheme.surfaceVariant)
                                     ) {
                                         // Orange left accent strip
                                         Box(
                                             modifier = Modifier
                                                 .width(3.dp)
                                                 .fillMaxHeight()
                                                 .background(WdwOrange)
                                         )
                                         SelectionContainer {
                                             Text(
                                                 text = summary,
                                                 style = MaterialTheme.typography.bodyMedium,
                                                 color = MaterialTheme.colorScheme.onSurface,
                                                 modifier = Modifier.padding(12.dp)
                                             )
                                         }
                                     }
                                 } else if (showTldr && summaryError != null) {
                                     Row(
                                         modifier = Modifier
                                             .fillMaxWidth()
                                             .padding(bottom = 16.dp)
                                             .clip(RoundedCornerShape(8.dp))
                                             .background(MaterialTheme.colorScheme.surfaceVariant)
                                             .padding(horizontal = 12.dp, vertical = 8.dp),
                                         verticalAlignment = Alignment.CenterVertically,
                                         horizontalArrangement = Arrangement.SpaceBetween,
                                     ) {
                                         Text(
                                             text = summaryError,
                                             style = MaterialTheme.typography.bodySmall,
                                             color = MaterialTheme.colorScheme.error,
                                             modifier = Modifier
                                                 .weight(1f)
                                                 .padding(end = 8.dp),
                                         )
                                         androidx.compose.material3.TextButton(
                                             onClick = {
                                                 viewModel.clearSummaryError(postId)
                                                 viewModel.summarizePost(post.id, bodyText)
                                             }
                                         ) {
                                             Text(
                                                 text = "Retry",
                                                 color = WdwOrange,
                                                 fontWeight = FontWeight.SemiBold,
                                             )
                                         }
                                     }
                                 }
                             }
                            }
                        }

                        if (isLoadingPostBody && post.content.isEmpty()) {
                            item(key = "post_body_skel_${post.id}", contentType = "post_body_skeleton") {
                                Box(
                                    modifier = Modifier
                                        .widthIn(max = 800.dp)
                                        .fillMaxWidth()
                                ) {
                                    BlogBodySkeleton()
                                }
                            }
                        } else if (post.content.isEmpty() && postBodyError != null) {
                            item(key = "post_body_error_${post.id}", contentType = "post_body_error") {
                                Box(
                                    modifier = Modifier
                                        .widthIn(max = 800.dp)
                                        .fillMaxWidth()
                                ) {
                                    OfflineOrErrorState(
                                        title = "Couldn't load article",
                                        subtitle = postBodyError ?: "Check your connection and try again.",
                                        onRetry = { viewModel.retryLoadSelectedPostBody() },
                                    )
                                }
                            }
                        } else {
                            blogContentBlocks(
                                postId = post.id,
                                blocks = post.content,
                            )
                        }
                    }
                    // ── Material 3 Expressive floating reader toolbar ──
                    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
                    HorizontalFloatingToolbar(
                        expanded = true,
                        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
                            toolbarContainerColor = MaterialTheme.colorScheme.surface,
                            toolbarContentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 20.dp),
                    ) {
                        androidx.compose.material3.IconButton(
                            onClick = { viewModel.selectPost(null) }
                        ) {
                            androidx.compose.material3.Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to Posts",
                                tint = WdwOrange,
                            )
                        }
                        if (canSummarize) {
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    val nextShow = !showTldr
                                    viewModel.setShowTldr(nextShow)
                                    if (nextShow && summary == null && !isSummarizing) {
                                        viewModel.summarizePost(post.id, bodyText)
                                    }
                                    if (nextShow) {
                                        detailScope.launch { detailListState.animateScrollToItem(0) }
                                    }
                                }
                            ) {
                                Text(
                                    text = if (isSummarizing) "…" else "✨ TL;DR",
                                    color = if (showTldr) WdwOrange else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        androidx.compose.material3.IconButton(
                            onClick = {
                                val usedNative = shareOrCopy(
                                    shareUrl,
                                    post.title,
                                    "Check out: ${post.title}",
                                )
                                shareConfirmation = if (usedNative) null else "Link copied!"
                            }
                        ) {
                            androidx.compose.material3.Icon(
                                imageVector = if (shareConfirmation != null) Icons.Default.Check else Icons.Default.Share,
                                contentDescription = "Share post",
                                tint = if (shareConfirmation != null) Color(0xFF4CAF50) else WdwOrange,
                            )
                        }
                        androidx.compose.material3.IconButton(
                            onClick = { showQrDialog = true }
                        ) {
                            androidx.compose.material3.Icon(
                                imageVector = WdwIcons.QrCode2,
                                contentDescription = "Show QR code",
                                tint = WdwOrange,
                            )
                        }
                        androidx.compose.material3.IconButton(
                            onClick = {
                                detailScope.launch { detailListState.animateScrollToItem(0) }
                            }
                        ) {
                            androidx.compose.material3.Icon(
                                imageVector = Icons.Default.KeyboardArrowUp,
                                contentDescription = "Back to top",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    VerticalScrollbar(
                        adapter  = rememberScrollbarAdapter(detailListState),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(end = 2.dp),
                        style    = wdwScrollbarStyle()
                    )
                }
            } else {
                // List View - Grid or Centered List (uses hoisted blogListState)
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state               = blogListState,
                        cacheWindow         = WdwListCacheWindow,
                        contentPadding      = PaddingValues(
                            start = padding, end = padding,
                            top = padding, bottom = padding + 100.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier            = Modifier.fillMaxSize()
                    ) {
                        item(key = "blog_list_header", contentType = "header") {
                            Column(modifier = Modifier.widthIn(max = 800.dp).fillMaxWidth()) {
                                Text(
                                    text = "Tasting Notes",
                                    style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .padding(bottom = 8.dp)
                                        .semantics { heading() },
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "Stories, news, and insights from the club.",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                                    modifier = Modifier.padding(bottom = 16.dp)
                                )
                            }
                        }

                        val posts = blogPosts ?: emptyList()
                        if (posts.isEmpty() && lastError != null) {
                            item(key = "blog_list_error", contentType = "error") {
                                Box(modifier = Modifier.widthIn(max = 800.dp).fillMaxWidth()) {
                                    OfflineOrErrorState(
                                        title = "Couldn't load Tasting Notes",
                                        subtitle = lastError ?: "Check your connection and try again.",
                                        onRetry = { viewModel.refresh {} },
                                    )
                                }
                            }
                        } else if (posts.isEmpty()) {
                            item(key = "blog_list_empty", contentType = "empty") {
                                ComingSoonPlaceholder(
                                    title = "Tasting Notes Blog",
                                    subtitle = "Our blog posts are being crafted. Check back soon for stories, news, and insights from the club.",
                                    emoji = "📝"
                                )
                            }
                        } else {
                            items(
                                items = posts,
                                key = { it.id },
                                contentType = { "blog_card" },
                            ) { post ->
                                Box(modifier = Modifier.widthIn(max = 800.dp)) {
                                    ScrollReveal(itemKey = "blog_${post.id}") {
                                        BlogSummaryCard(
                                            post = post,
                                            animatedVisibilityScope = this@AnimatedContent,
                                            onClick = { viewModel.selectPost(post) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    VerticalScrollbar(
                        adapter  = rememberScrollbarAdapter(blogListState),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(end = 2.dp),
                        style    = wdwScrollbarStyle()
                    )
                }
            }
            } // AnimatedContent
        }
    }
    }

    WdwPullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            viewModel.refresh {}
        },
        enabled = isTouchDevice,
        modifier = Modifier.fillMaxSize()
    ) { blogContent() }
}

@Composable
fun BlogSummaryCard(
    post: BlogPost,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column {
            if (post.coverImageUrl.isNotBlank()) {
                WdwAsyncImage(
                    url = post.coverImageUrl,
                    contentDescription = "Cover Image",
                    decodeWidthPx = 800,
                    decodeHeightPx = 450,
                    cacheTag = "blogCard800",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .wdwSharedElement(
                            key = "blog_cover_${post.id}",
                            animatedVisibilityScope = animatedVisibilityScope,
                        )
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                )
            }
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = post.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.wdwSharedBounds(
                        key = "blog_title_${post.id}",
                        animatedVisibilityScope = animatedVisibilityScope,
                    ),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = post.summary.replace(MARKDOWN_SUMMARY_STRIP_REGEX, ""),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    lineHeight = 24.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Read Article",
                        style = MaterialTheme.typography.labelLarge,
                        color = WdwOrange,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = (post.publishedAt ?: post.createdAt).take(10),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    )
                }
            }
        }
    }
}
