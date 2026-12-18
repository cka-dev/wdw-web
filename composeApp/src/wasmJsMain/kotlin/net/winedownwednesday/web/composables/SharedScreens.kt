package net.winedownwednesday.web.composables

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailItemDefaults
import androidx.compose.material3.WideNavigationRailState
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import net.winedownwednesday.web.ui.icons.WdwIcons
import net.winedownwednesday.web.viewmodels.LoginUIState
import org.jetbrains.compose.resources.painterResource
import wdw_web.composeapp.generated.resources.Res
import wdw_web.composeapp.generated.resources.wdw_new_logo


@Composable
fun TopNavItem(
    label: String,
    target: Route,
    currentRoute: Route,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isSelected = currentRoute == target
    var isHovered by remember { mutableStateOf(false) }
    val accent = wdwAccentColor()

    val textColor by animateColorAsState(
        targetValue = if (isSelected) accent
        else MaterialTheme.colorScheme.onPrimary,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
    )

    // Draw-phase indicator scale (avoids layout-phase height re-measures on tab switch)
    val indicatorProgressState = animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "navIndicator"
    )

    // Gate infinite pulse strictly to active hover and read inside graphicsLayer
    // so neither hover nor idle triggers per-frame recompositions.
    val pulseAlphaState: State<Float>? = if (isHovered && isSelected) {
        val infiniteTransition = rememberInfiniteTransition(label = "navPulse")
        infiniteTransition.animateFloat(
            initialValue = 0.7f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse"
        )
    } else {
        null
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .padding(horizontal = 8.dp)
            .hoverScale(scale = 1.12f)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            PointerEventType.Enter -> isHovered = true
                            PointerEventType.Exit  -> isHovered = false
                            else                   -> Unit
                        }
                    }
                }
            }
            .clickable { onClick() }
    ) {
        Text(
            text = label,
            color = textColor,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            fontSize = 14.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        // Keep indicator slot fixed in height (no layout shift) while avoiding
        // multi-stop horizontalGradient & 8x offscreen alpha layers on cold boot.
        val showIndicator = isSelected || indicatorProgressState.value > 0.01f
        Box(
            modifier = Modifier
                .height(3.dp)
                .fillMaxWidth()
                .then(
                    if (!showIndicator) {
                        Modifier
                    } else if (isSelected && pulseAlphaState == null && indicatorProgressState.value >= 0.99f) {
                        Modifier.background(accent, RoundedCornerShape(2.dp))
                    } else {
                        Modifier
                            .graphicsLayer {
                                val progress = indicatorProgressState.value
                                val pulse = pulseAlphaState?.value ?: 1f
                                scaleX = progress
                                alpha = progress * pulse
                            }
                            .background(accent, RoundedCornerShape(2.dp))
                    }
                )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopNavBar(
    currentRoute: Route,
    uiState: LoginUIState,
    onNavigate: (Route) -> Unit,
    onLogout: () -> Unit,
    userProfileImageUrl: String? = null,
    isCompactScreen: Boolean = false,
    showHamburger: Boolean = isCompactScreen,
    isDarkTheme: Boolean = true,
    showBlogNav: Boolean = true,
    onThemeToggle: () -> Unit = {},
    onHamburgerClick: () -> Unit = {},
    onTabScrollStep: ((Int) -> Unit)? = null,
    tabScrollEnabled: Boolean = false,
) {
    val accent = wdwAccentColor(isDarkTheme)
    val medallionRing = if (isDarkTheme) {
        WdwOrange.copy(alpha = 0.72f)
    } else {
        WdwBurgundyLight.copy(alpha = 0.35f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primary)
            .wdwTabScrollNavigation(
                enabled = tabScrollEnabled && onTabScrollStep != null,
                mode = TabScrollMode.AnyAxis,
                onStep = { step -> onTabScrollStep?.invoke(step) },
                interceptVerticalInInitial = true,
            )
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                titleContentColor = MaterialTheme.colorScheme.onPrimary,
                navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            navigationIcon = {
                if (showHamburger) {
                    IconButton(onClick = onHamburgerClick) {
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = "Menu",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start,
                    modifier = Modifier.clickable { onNavigate(Route.Home) }
                ) {
                    // Warm-ivory circular crest medallion preserves dark burgundy
                    // logo legibility on dark surfaces without Skia border shaders.
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(medallionRing, CircleShape)
                            .padding(1.5.dp)
                            .background(Color(0xFFFAF6EE), CircleShape)
                            .padding(3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(Res.drawable.wdw_new_logo),
                            contentDescription = "Wine Down Wednesday Logo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Wine Down Wednesday",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            actions = {
                if (isCompactScreen) {
                    IconButton(onClick = onThemeToggle) {
                        Icon(
                            imageVector = if (isDarkTheme) WdwIcons.LightMode else WdwIcons.DarkMode,
                            contentDescription = if (isDarkTheme) "Switch to light mode" else "Switch to dark mode",
                            tint = accent,
                        )
                    }
                    // Compact: profile avatar or login
                    if (uiState is LoginUIState.Authenticated) {
                        IconButton(
                            onClick = { onNavigate(Route.Profile) }
                        ) {
                            if (!userProfileImageUrl.isNullOrEmpty()) {
                                WdwAsyncImage(
                                    url = userProfileImageUrl,
                                    contentDescription = "Profile",
                                    decodeWidthPx = 320,
                                    decodeHeightPx = 320,
                                    cacheTag = "avatar320",
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Crop,
                                    showShimmerWhileLoading = false,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.AccountCircle,
                                    contentDescription = "Account Circle",
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    } else {
                        IconButton(
                            onClick = { onNavigate(Route.Login) }
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = "Login",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                } else {
                    // Desktop: full horizontal nav
                    val navItems by remember(uiState, showBlogNav) {
                        derivedStateOf {
                            buildList {
                                add("Home"                    to Route.Home)
                                add("Our Story"               to Route.About)
                                if (showBlogNav) {
                                    add("Tasting Notes"       to Route.Blog)
                                }
                                add("Members"                 to Route.Members)
                                add("Uncorked Conversations"  to Route.Podcasts)
                                add("Gatherings"              to Route.Events)
                                add("The Cellar"              to Route.Wines)
                                if (uiState is LoginUIState.Authenticated) {
                                    add("Bubbly Chat" to Route.Messaging)
                                }
                            }
                        }
                    }

                    val navRowScrollState = rememberScrollState()
                    val navItemBounds = remember { mutableMapOf<Route, Pair<Int, Int>>() }
                    var navRowViewportWidth by remember { mutableStateOf(0) }

                    LaunchedEffect(
                        currentRoute,
                        navRowScrollState.maxValue,
                        navRowViewportWidth,
                    ) {
                        if (navRowScrollState.maxValue <= 0 || navRowViewportWidth <= 0) {
                            return@LaunchedEffect
                        }
                        val (itemLeft, itemWidth) = navItemBounds[currentRoute]
                            ?: return@LaunchedEffect
                        val targetScroll = (itemLeft + itemWidth / 2 - navRowViewportWidth / 2)
                            .coerceIn(0, navRowScrollState.maxValue)
                        if (targetScroll != navRowScrollState.value) {
                            navRowScrollState.animateScrollTo(targetScroll)
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .focusGroup()
                            .onSizeChanged { navRowViewportWidth = it.width }
                            .horizontalScroll(navRowScrollState)
                    ) {
                        navItems.forEach { (label, route) ->
                            TopNavItem(
                                label        = label,
                                target       = route,
                                currentRoute = currentRoute,
                                onClick      = { onNavigate(route) },
                                modifier     = Modifier.onGloballyPositioned { coords ->
                                    navItemBounds[route] =
                                        coords.positionInParent().x.toInt() to coords.size.width
                                },
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(onClick = onThemeToggle) {
                            Icon(
                                imageVector = if (isDarkTheme) WdwIcons.LightMode else WdwIcons.DarkMode,
                                contentDescription = if (isDarkTheme) "Switch to light mode" else "Switch to dark mode",
                                tint = accent,
                            )
                        }
                        if (uiState is LoginUIState.Authenticated) {
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = { onNavigate(Route.Profile) }
                            ) {
                                if (!userProfileImageUrl.isNullOrEmpty()) {
                                    WdwAsyncImage(
                                        url = userProfileImageUrl,
                                        contentDescription = "Profile",
                                        decodeWidthPx = 320,
                                        decodeHeightPx = 320,
                                        cacheTag = "avatar320",
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape),
                                        contentScale = ContentScale.Crop,
                                        showShimmerWhileLoading = false,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.AccountCircle,
                                        contentDescription = "Account Circle",
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.width(4.dp))
                            TopNavItem(
                                label        = "Member Login",
                                target       = Route.Login,
                                currentRoute = currentRoute,
                                onClick      = { onNavigate(Route.Login) }
                            )
                        }
                    }
                }
            }
        )
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeTogglePill(
    isDarkTheme: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
            positioning = TooltipAnchorPosition.Above
        ),
        tooltip = {
            PlainTooltip {
                Text(if (isDarkTheme) "Switch to light mode" else "Switch to dark mode")
            }
        },
        state = rememberTooltipState(),
        modifier = modifier
    ) {
        val ringColor = if (isDarkTheme) Color(0xFFFFB27F) else Color(0xFFCC5500)
        // Concentric filled circle avoids Skia's drawDRRect stroke shader on SwiftShader.
        Box(
            modifier = Modifier
                .background(ringColor, CircleShape)
                .padding(1.5.dp)
        ) {
            FloatingActionButton(
                onClick = onClick,
                shape = CircleShape,
                containerColor = WdwOrange,
                contentColor = if (isDarkTheme) Color.White else Color(0xFF1A1A1A),
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = if (isDarkTheme) 0.dp else 2.dp,
                    pressedElevation = if (isDarkTheme) 2.dp else 4.dp
                )
            ) {
                Icon(
                    imageVector = if (isDarkTheme) WdwIcons.LightMode else WdwIcons.DarkMode,
                    contentDescription = if (isDarkTheme) "Switch to light mode" else "Switch to dark mode"
                )
            }
        }
    }
}

/**
 * Material 3 Expressive collapsible [WideNavigationRail] shown on tablet
 * (`WidthClass.Medium`, 600–839dp) viewports in place of the phone bottom bar
 * and slide-out drawer.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WdwTabletNavigationRail(
    currentRoute: Route,
    uiState: LoginUIState,
    isDarkTheme: Boolean,
    onThemeToggle: () -> Unit,
    onNavigate: (Route) -> Unit,
    modifier: Modifier = Modifier,
    showBlogNav: Boolean = true,
    railState: WideNavigationRailState = rememberWideNavigationRailState(
        initialValue = WideNavigationRailValue.Collapsed,
    ),
    onTabScrollStep: ((Int) -> Unit)? = null,
    tabScrollEnabled: Boolean = false,
) {
    val railExpanded = railState.targetValue == WideNavigationRailValue.Expanded
    val scope = rememberCoroutineScope()
    val accent = wdwAccentColor(isDarkTheme)

    val destinations = remember(uiState, showBlogNav) {
        buildList {
            add(Triple("Home", Icons.Default.Home, Route.Home))
            add(Triple("Gatherings", WdwIcons.Event, Route.Events))
            add(Triple("The Cellar", WdwIcons.WineBar, Route.Wines))
            add(Triple("Podcasts", WdwIcons.Podcasts, Route.Podcasts))
            if (showBlogNav) {
                add(Triple("Tasting Notes", WdwIcons.Article, Route.Blog))
            }
            add(Triple("Members", WdwIcons.People, Route.Members))
            add(Triple("Our Story", Icons.Default.Info, Route.About))
            if (uiState is LoginUIState.Authenticated) {
                add(Triple("Bubbly Chat", WdwIcons.Chat, Route.Messaging))
            }
        }
    }

    val itemColors = WideNavigationRailItemDefaults.colors(
        selectedIconColor = Color.White,
        selectedTextColorTopIconPosition = accent,
        selectedTextColorStartIconPosition = Color.White,
        selectedIndicatorColor = WdwOrangeButton,
        unselectedIconColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f),
        unselectedTextColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f),
    )

    WideNavigationRail(
        state = railState,
        colors = WideNavigationRailDefaults.colors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        header = {
            IconButton(
                onClick = { scope.launch { railState.toggle() } },
                modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 8.dp),
            ) {
                Icon(
                    imageVector = if (railExpanded) Icons.Default.Close else Icons.Default.Menu,
                    contentDescription = if (railExpanded) "Collapse navigation" else "Expand navigation",
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
        modifier = modifier
            .focusGroup()
            .wdwTabScrollNavigation(
                enabled = tabScrollEnabled && onTabScrollStep != null,
                mode = TabScrollMode.AnyAxis,
                onStep = { step -> onTabScrollStep?.invoke(step) },
            ),
    ) {
        destinations.forEach { (label, icon, route) ->
            val selected = currentRoute == route
            WideNavigationRailItem(
                railExpanded = railExpanded,
                selected = selected,
                onClick = {
                    hapticVibrate(HapticDuration.LIGHT, HapticCategory.NAVIGATION)
                    onNavigate(route)
                },
                icon = {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        modifier = Modifier.size(22.dp),
                    )
                },
                label = {
                    Text(
                        text = label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = itemColors,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        WideNavigationRailItem(
            railExpanded = railExpanded,
            selected = false,
            onClick = onThemeToggle,
            icon = {
                Icon(
                    imageVector = if (isDarkTheme) WdwIcons.LightMode else WdwIcons.DarkMode,
                    contentDescription = if (isDarkTheme) "Light mode" else "Dark mode",
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
            },
            label = {
                Text(
                    text = if (isDarkTheme) "Light Mode" else "Dark Mode",
                    maxLines = 1,
                )
            },
            colors = itemColors,
        )
    }
}

@Composable
fun MobileBottomNavBar(
    currentRoute: Route,
    uiState: LoginUIState,
    onNavigate: (Route) -> Unit,
    onTabScrollStep: ((Int) -> Unit)? = null,
    tabScrollEnabled: Boolean = false,
) {
    val bottomTabs = remember(uiState) {
        buildList {
            add(Triple("Home",       Icons.Default.Home, Route.Home))
            add(Triple("Podcasts",   WdwIcons.Podcasts,  Route.Podcasts))
            add(Triple("Gatherings", WdwIcons.Event,     Route.Events))
            add(Triple("The Cellar", WdwIcons.WineBar,   Route.Wines))
            if (uiState is LoginUIState.Authenticated) {
                add(Triple("Bubbly Chat", WdwIcons.Chat, Route.Messaging))
            }
        }
    }

    val accent = wdwAccentColor()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .focusGroup()
            .background(MaterialTheme.colorScheme.primary)
            .navigationBarsPadding()
            .wdwTabScrollNavigation(
                enabled = tabScrollEnabled && onTabScrollStep != null,
                mode = TabScrollMode.AnyAxis,
                onStep = { step -> onTabScrollStep?.invoke(step) },
                interceptVerticalInInitial = true,
            )
    ) {
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            bottomTabs.forEach { (label, icon, route) ->
                val isSelected = currentRoute == route
                val color by animateColorAsState(
                    targetValue = if (isSelected) accent else MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.68f),
                    animationSpec = tween(200)
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable {
                            hapticVibrate(HapticDuration.LIGHT, HapticCategory.NAVIGATION)
                            onNavigate(route)
                        }
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = color,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = label,
                        color = color,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun NavDrawerContent(
    currentRoute: Route,
    isDarkTheme: Boolean = true,
    showBlogNav: Boolean = true,
    onThemeToggle: () -> Unit = {},
    onContactClick: () -> Unit = {},
    onNavigate: (Route) -> Unit
) {
    val accent = wdwAccentColor(isDarkTheme)
    val drawerItems = remember(showBlogNav) {
        buildList {
            add(Triple("Our Story", Icons.Default.Info, Route.About))
            add(Triple("Members",   WdwIcons.People,    Route.Members))
            if (showBlogNav) {
                add(Triple("Tasting Notes", WdwIcons.Article, Route.Blog))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(top = 48.dp, start = 16.dp, end = 16.dp)
    ) {
        Text(
            text = "More",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 24.dp)
        )

        drawerItems.forEach { (label, icon, route) ->
            val isSelected = currentRoute == route
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        hapticVibrate(HapticDuration.LIGHT, HapticCategory.NAVIGATION)
                        onNavigate(route)
                    }
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .padding(vertical = 12.dp, horizontal = 12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (isSelected) accent else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = label,
                    color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
        }

        // Contact Us & Privacy Policy (mobile parity with desktop footer)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    hapticVibrate(HapticDuration.LIGHT, HapticCategory.NAVIGATION)
                    onContactClick()
                }
                .padding(vertical = 12.dp, horizontal = 12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Email,
                contentDescription = "Contact Us",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = "Contact Us",
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Open Privacy Policy" }
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Open Privacy Policy",
                ) {
                    hapticVibrate(HapticDuration.LIGHT, HapticCategory.NAVIGATION)
                    openLegalUrl(PRIVACY_POLICY_URL)
                }
                .padding(vertical = 12.dp, horizontal = 12.dp)
        ) {
            Icon(
                imageVector = WdwIcons.Policy,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = "Privacy Policy",
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Open Terms of Use" }
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Open Terms of Use",
                ) {
                    hapticVibrate(HapticDuration.LIGHT, HapticCategory.NAVIGATION)
                    openLegalUrl(TERMS_OF_USE_URL)
                }
                .padding(vertical = 12.dp, horizontal = 12.dp)
        ) {
            Icon(
                imageVector = WdwIcons.Article,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = "Terms of Use",
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Open Account & Data Deletion" }
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Open Account & Data Deletion",
                ) {
                    hapticVibrate(HapticDuration.LIGHT, HapticCategory.NAVIGATION)
                    openLegalUrl(DELETE_ACCOUNT_URL)
                }
                .padding(vertical = 12.dp, horizontal = 12.dp)
        ) {
            Icon(
                imageVector = WdwIcons.DeleteForever,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = "Delete Account",
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // ── Theme Toggle ──────────────────────────────────────────────────
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.padding(vertical = 12.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onThemeToggle() }
                .padding(vertical = 10.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isDarkTheme) "Dark Mode" else "Light Mode",
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge
            )
            Icon(
                imageVector = if (isDarkTheme) WdwIcons.DarkMode else WdwIcons.LightMode,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}


@Composable
fun SearchBar(
    label: String,
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val state = rememberTextFieldState(initialText = query)
    SyncExternalTextFieldState(
        state = state,
        externalValue = query,
        onValueChange = onQueryChange,
    )

    val isDark = LocalIsDarkTheme.current
    val focusManager = LocalFocusManager.current
    val searchShape = RoundedCornerShape(12.dp)
    OutlinedTextField(
        state = state,
        label = {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search"
            )
        },
        trailingIcon = if (state.text.isNotEmpty()) {
            {
                IconButton(onClick = { state.clearText() }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear search"
                    )
                }
            }
        } else {
            null
        },
        lineLimits = TextFieldLineLimits.SingleLine,
        colors = wdwOutlinedTextFieldColors(),
        shape = searchShape,
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
            .then(
                if (focusRequester != null) Modifier.focusRequester(focusRequester)
                else Modifier
            )
            .let { m ->
                if (isDark) m.wdwInnerShadow(shape = searchShape, radius = 5.dp, alpha = 0.22f)
                else m
            }
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Escape) {
                    if (event.type == KeyEventType.KeyDown) {
                        if (state.text.isNotEmpty()) {
                            state.clearText()
                        } else {
                            focusManager.clearFocus()
                        }
                    }
                    true
                } else {
                    false
                }
            }
    )
}

@Composable
fun Toast(
    message: String,
    isError: Boolean = false,
    onDismiss: (() -> Unit)? = null,
) {
    var showToast by remember { mutableStateOf(true) }
    val latestOnDismiss by rememberUpdatedState(onDismiss)

    LaunchedEffect(key1 = message) {
        showToast = true
        delay(3000)
        showToast = false
        latestOnDismiss?.invoke()
    }

    if (showToast) {
        Popup(
            alignment = Alignment.BottomCenter,
            properties = PopupProperties(focusable = false),
        ) {
            Surface(
                color = if (isError) Color(0xFFD32F2F) else Color(0xE61A1A1A),
                shape = RoundedCornerShape(12.dp),
                shadowElevation = 6.dp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
            ) {
                Text(
                    text = message,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
        }
    }
}

@Composable
fun LinearProgressBar(
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth()
    ) {
        WdwLinearWavyProgress(
            color = Color(0xFFFF7F33),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}