package net.winedownwednesday.web.composables

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Grid
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import net.winedownwednesday.web.data.models.AboutSection
import net.winedownwednesday.web.viewmodels.AboutPageViewModel
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import wdw_web.composeapp.generated.resources.Res
import wdw_web.composeapp.generated.resources.wdw_web_carousel_1
import wdw_web.composeapp.generated.resources.wdw_web_carousel_2
import wdw_web.composeapp.generated.resources.wdw_web_carousel_3


private val ABOUT_CAROUSEL_IMAGES = listOf(
    Res.drawable.wdw_web_carousel_1,
    Res.drawable.wdw_web_carousel_2,
    Res.drawable.wdw_web_carousel_3,
)

@Composable
fun AboutPage(
    sizeInfo: WindowSizeInfo,
    onContactClick: (() -> Unit)? = null,
    footerSlot: @Composable () -> Unit = {},
) {
    val viewModel: AboutPageViewModel = koinInject()
    val aboutSections by viewModel.aboutSections.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val lastError by viewModel.lastError.collectAsStateWithLifecycle()
    val selectedSection by viewModel.selectedSection.collectAsStateWithLifecycle()
    val carouselIndex by viewModel.carouselIndex.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isManualRefreshing.collectAsStateWithLifecycle()

    val isTouchDevice = LocalIsTouchDevice.current

    val aboutListState = rememberWdwLazyListState()

    val aboutContent: @Composable () -> Unit = {
    Surface(color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            ShimmerHost(active = isLoading && aboutSections.isEmpty()) {
                LazyColumn(
                    state               = aboutListState,
                    cacheWindow         = WdwListCacheWindow,
                    verticalArrangement = wdwStickyFooterArrangement(),
                    modifier            = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    contentPadding      = PaddingValues(bottom = 0.dp)
                ) {
            item(key = "about_hero", contentType = "hero") {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    AutoScrollingImageCarousel(
                        imagePaths = ABOUT_CAROUSEL_IMAGES,
                        intervalMillis = 4000L,
                        sizeInfo = sizeInfo,
                        savedIndex = carouselIndex,
                        onIndexChange = { viewModel.setCarouselIndex(it) },
                    ) {
                        SelectionContainer {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "About Wine Down Wednesday",
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.semantics { heading() }
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Exploring the rich history, mission, and values of our " +
                                            "community dedicated to the appreciation of fine wines.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.LightGray,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            item(key = "about_spacer", contentType = "spacer") { Spacer(modifier = Modifier.height(32.dp)) }

            if (isLoading && aboutSections.isEmpty()) {
                item(key = "about_skel_grid", contentType = "about_skel_grid") {
                    Grid(
                        config = {
                            column(minmax(0.dp, 1.fr))
                            if (!sizeInfo.isCompact) {
                                column(minmax(0.dp, 1.fr))
                            }
                            gap(row = 16.dp, column = 16.dp)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = if (sizeInfo.isCompact) 16.dp else sizeInfo.horizontalPadding
                            ),
                    ) {
                        repeat(4) { AboutCardSkeleton() }
                    }
                }
            } else if (aboutSections.isEmpty() && lastError != null) {
                item(key = "about_error", contentType = "error") {
                    OfflineOrErrorState(
                        title = "Couldn't load Our Story",
                        subtitle = lastError ?: "Check your connection and try again.",
                        onRetry = { viewModel.refresh {} },
                    )
                }
            } else {
                // Unified Grid item across Compact (1-column) and Medium+ (2-column) so
                // resizing across 600dp preserves LazyColumn indices and GridItemReveal keys.
                item(key = "about_sections_grid", contentType = "about_grid") {
                    Grid(
                        config = {
                            column(minmax(0.dp, 1.fr))
                            if (!sizeInfo.isCompact) {
                                column(minmax(0.dp, 1.fr))
                            }
                            gap(row = 16.dp, column = 16.dp)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = if (sizeInfo.isCompact) 0.dp else sizeInfo.horizontalPadding
                            ),
                    ) {
                        aboutSections.forEachIndexed { index, section ->
                            val isContactCard = section.title.contains("Contact", ignoreCase = true)
                            GridItemReveal(
                                index = index,
                                itemKey = "about_card_${section.title}_$index",
                            ) {
                                if (sizeInfo.isCompact) {
                                    CompactScreenAboutCard(
                                        section = section,
                                        ctaLabel = if (isContactCard && onContactClick != null) {
                                            "Open Contact Form →"
                                        } else {
                                            "Read more →"
                                        },
                                        onClick = { viewModel.selectSection(section) },
                                    )
                                } else {
                                    LSAboutCard(
                                        section = section,
                                        ctaLabel = if (isContactCard && onContactClick != null) {
                                            "Open Contact Form →"
                                        } else {
                                            "Read more →"
                                        },
                                        onClick = { viewModel.selectSection(section) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item(key = "about_footer", contentType = "footer") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(32.dp))
                    footerSlot()
                }
            }
            }
            }
            VerticalScrollbar(
                adapter  = rememberScrollbarAdapter(aboutListState),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(end = 2.dp),
                style    = wdwScrollbarStyle()
            )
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
    ) { aboutContent() }

    selectedSection?.let { section ->
        val isContactCard = section.title.contains("Contact", ignoreCase = true)
        AboutSectionDialog(
            section = section,
            onContactClick = if (isContactCard) onContactClick else null,
            onDismiss = { viewModel.selectSection(null) }
        )
    }
}

@Composable
fun AboutSectionDialog(
    section: AboutSection,
    onContactClick: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val modalBg = wdwModalSurfaceColor(isDark)

    WdwModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 560.dp,
        showCrest = false,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                ) {
                    AboutImage(
                        imageRes = section.imageRes,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.Black.copy(alpha = 0.28f),
                                        0.30f to Color.Transparent,
                                        0.68f to Color.Transparent,
                                        1.0f to modalBg.copy(alpha = 0.92f),
                                    )
                                )
                            )
                    )
                }
                SelectionContainer {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 26.dp)
                    ) {
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = section.body,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f)
                        )
                        if (onContactClick != null) {
                            Spacer(modifier = Modifier.height(22.dp))
                            DisableSelection {
                                Button(
                                    onClick = {
                                        onDismiss()
                                        onContactClick()
                                    },
                                    colors = wdwPrimaryButtonColors(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "Open Contact Form",
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            WdwModalCloseButton(
                onClick = onDismiss,
                overMedia = true,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(14.dp),
            )
        }
    }
}

@Composable
fun LSAboutCard(
    section: AboutSection,
    ctaLabel: String = "Read more →",
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .hoverScale()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() },
        elevation = CardDefaults.cardElevation(8.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AboutImage(
                    imageRes = section.imageRes,
                    modifier = Modifier
                        .size(140.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Spacer(modifier = Modifier.width(24.dp))
                Box(modifier = Modifier.weight(1f)) {
                    AboutText(section.title, section.body, maxLines = 3, ctaLabel = ctaLabel)
                }
            }
        }
    }
}

@Composable
fun CompactScreenAboutCard(
    section: AboutSection,
    ctaLabel: String = "Read more →",
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .hoverScale()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() },
        elevation = CardDefaults.cardElevation(6.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
        ) {
            AboutImage(
                imageRes = section.imageRes,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                AboutText(section.title, section.body, maxLines = 3, ctaLabel = ctaLabel)
            }
        }
    }
}

@Composable
fun AboutText(
    title: String,
    body: String,
    maxLines: Int = Int.MAX_VALUE,
    ctaLabel: String? = null,
) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            minLines = if (maxLines < Int.MAX_VALUE) maxLines else 1,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
        if (!ctaLabel.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = ctaLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = wdwAccentColor(),
            )
        }
    }
}

@Composable
fun AboutImage(imageRes: DrawableResource?, modifier: Modifier = Modifier) {
    if (imageRes == null) {
        Box(
            modifier = modifier.background(Color.DarkGray),
            contentAlignment = Alignment.Center
        ) {
            Text("No Image", color = Color.White)
        }
    } else {
        Image(
            painter = painterResource(imageRes),
            contentDescription = "About Image",
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    }
}

@Composable
fun AutoScrollingImageCarousel(
    imagePaths: List<DrawableResource>,
    intervalMillis: Long = 3000L,
    sizeInfo: WindowSizeInfo,
    savedIndex: Int = 0,
    onIndexChange: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {}
) {
    var currentIndex by remember {
        mutableIntStateOf(
            if (imagePaths.isEmpty()) 0 else savedIndex.coerceIn(0, imagePaths.lastIndex)
        )
    }
    var isCarouselVisible by remember { mutableStateOf(true) }
    val latestOnIndexChange by rememberUpdatedState(onIndexChange)

    LaunchedEffect(key1 = imagePaths, key2 = isCarouselVisible) {
        if (imagePaths.isNotEmpty()) {
            currentIndex = currentIndex.coerceIn(0, imagePaths.lastIndex)
            if (isCarouselVisible) {
                while (true) {
                    delay(intervalMillis)
                    currentIndex = (currentIndex + 1) % imagePaths.size
                    latestOnIndexChange?.invoke(currentIndex)
                }
            }
        }
    }

    val carouselHeight = when (sizeInfo.widthClass) {
        WidthClass.Compact  -> 320.dp
        WidthClass.Medium   -> 380.dp
        WidthClass.Expanded -> 450.dp
        WidthClass.Large    -> 480.dp
        WidthClass.XLarge   -> 520.dp
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(carouselHeight)
            .onVisibilityChanged(minFractionVisible = 0.2f) { visible ->
                isCarouselVisible = visible
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 1400.dp) // the constrained inner container
                .fillMaxSize()
                .clip(RectangleShape)
                .wdwBottomProgressiveBlur(maxRadius = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Crossfade(
                targetState  = if (imagePaths.isEmpty()) 0 else currentIndex.coerceIn(0, imagePaths.lastIndex),
                animationSpec = tween(durationMillis = 600),
                label        = "carouselCrossfade"
            ) { index ->
                if (imagePaths.isNotEmpty()) {
                    Image(
                        painter = painterResource(imagePaths[index.coerceIn(0, imagePaths.lastIndex)]),
                        contentDescription = "Carousel Image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f)),
                        startY = 0f
                    )
                )
        )
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter
        ) {
            content()
        }
    }
}

