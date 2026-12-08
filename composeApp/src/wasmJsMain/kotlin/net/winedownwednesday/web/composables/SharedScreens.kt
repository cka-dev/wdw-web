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
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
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
import androidx.compose.material3.BasicAlertDialog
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.browser.window
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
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
    onClick: () -> Unit
) {
    val isSelected = currentRoute == target
    var isHovered by remember { mutableStateOf(false) }

    val textColor by animateColorAsState(
        targetValue = if (isSelected) Color(0xFFFF7F33)
        else MaterialTheme.colorScheme.onSurface,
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

    val glowBrush = remember {
        Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                Color(0xFFFF7F33).copy(alpha = 0.35f),
                Color(0xFFFF7F33).copy(alpha = 0.35f),
                Color.Transparent
            )
        )
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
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
            fontSize = 14.sp
        )
        Spacer(modifier = Modifier.height(2.dp))
        // Always keep glow laid out and animate via draw-phase alpha so selection
        // never triggers a vertical layout jump.
        Box(
            modifier = Modifier
                .height(10.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val progress = indicatorProgressState.value
                    val pulse = pulseAlphaState?.value ?: 1f
                    alpha = progress * pulse
                }
                .background(glowBrush)
        )
        Box(
            modifier = Modifier
                .height(4.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val progress = indicatorProgressState.value
                    val pulse = pulseAlphaState?.value ?: 1f
                    scaleY = progress
                    alpha = progress * pulse
                }
                .background(Color(0xFFFF7F33))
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
    onThemeToggle: () -> Unit = {},
    onHamburgerClick: () -> Unit = {}
) {
    val navBgBrush = if (!isDarkTheme)
        Brush.horizontalGradient(listOf(ChampagneLight, ChampagneDark))
    else null

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .let { m ->
                if (navBgBrush != null) m.background(navBgBrush)
                else m.background(MaterialTheme.colorScheme.primary)
            }
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent
            ),
            navigationIcon = {
                if (showHamburger) {
                    IconButton(onClick = onHamburgerClick) {
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = "Menu",
                            tint = MaterialTheme.colorScheme.onSurface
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
                    Image(
                        painter = painterResource(Res.drawable.wdw_new_logo),
                        contentDescription = "Wine Down Wednesday Logo",
                        modifier = Modifier.height(40.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Wine Down Wednesday",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            actions = {
                if (isCompactScreen) {
                    // Compact: just profile avatar or login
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
                                    tint = MaterialTheme.colorScheme.onSurface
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
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                } else {
                    // Desktop: full horizontal nav
                    val navItems by remember(uiState) {
                        derivedStateOf {
                            buildList {
                                add("Home"                    to Route.Home)
                                add("Our Story"               to Route.About)
                                add("Tasting Notes"            to Route.Blog)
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

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        navItems.forEach { (label, route) ->
                            TopNavItem(
                                label        = label,
                                target       = route,
                                currentRoute = currentRoute,
                                onClick      = { onNavigate(route) }
                            )
                        }
                        // Theme toggle removed from here — placed after login below
                        if (uiState is LoginUIState.Authenticated) {
                            Spacer(modifier = Modifier.width(16.dp))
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
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.width(16.dp))
                            TopNavItem(
                                label        = "Member Login",
                                target       = Route.Login,
                                currentRoute = currentRoute,
                                onClick      = { onNavigate(Route.Login) }
                            )
                        }
                    }
                }
            })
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
        FloatingActionButton(
            onClick = onClick,
            shape = CircleShape,
            containerColor = WdwOrange,
            contentColor = if (isDarkTheme) Color.White else Color(0xFF1A1A1A),
            modifier = Modifier.wdwGlowShadow(
                shape = CircleShape,
                color = WdwOrange,
                radius = 16.dp,
                alpha = 0.32f,
            ),
            elevation = FloatingActionButtonDefaults.elevation(
                defaultElevation = 6.dp,
                pressedElevation = 10.dp
            )
        ) {
            Icon(
                imageVector = if (isDarkTheme) WdwIcons.LightMode else WdwIcons.DarkMode,
                contentDescription = if (isDarkTheme) "Switch to light mode" else "Switch to dark mode"
            )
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
) {
    val railState = rememberWideNavigationRailState(
        initialValue = WideNavigationRailValue.Collapsed,
    )
    val railExpanded = railState.targetValue == WideNavigationRailValue.Expanded
    val scope = rememberCoroutineScope()

    val destinations = remember {
        listOf(
            Triple("Home", Icons.Default.Home, Route.Home),
            Triple("Gatherings", WdwIcons.Event, Route.Events),
            Triple("The Cellar", WdwIcons.WineBar, Route.Wines),
            Triple("Podcasts", WdwIcons.Podcasts, Route.Podcasts),
            Triple("Tasting Notes", WdwIcons.Article, Route.Blog),
            Triple("Members", WdwIcons.People, Route.Members),
            Triple("Our Story", Icons.Default.Info, Route.About),
            Triple("Bubbly Chat", WdwIcons.Chat, Route.Messaging),
        )
    }

    val itemColors = WideNavigationRailItemDefaults.colors(
        selectedIconColor = Color.White,
        selectedTextColorTopIconPosition = WdwOrange,
        selectedTextColorStartIconPosition = Color.White,
        selectedIndicatorColor = WdwOrange,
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
        modifier = modifier,
    ) {
        destinations.forEach { (label, icon, route) ->
            val selected = currentRoute == route
            WideNavigationRailItem(
                railExpanded = railExpanded,
                selected = selected,
                onClick = {
                    hapticVibrate(HapticDuration.LIGHT, HapticCategory.NAVIGATION)
                    if (route == Route.Messaging && uiState !is LoginUIState.Authenticated) {
                        onNavigate(Route.Login)
                    } else {
                        onNavigate(route)
                    }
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
                    tint = WdwOrange,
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
    onNavigate: (Route) -> Unit
) {
    val bottomTabs = listOf(
        Triple("Home",         Icons.Default.Home,    Route.Home),
        Triple("Podcasts",     WdwIcons.Podcasts,     Route.Podcasts),
        Triple("Gatherings",   WdwIcons.Event,        Route.Events),
        Triple("The Cellar",   WdwIcons.WineBar,      Route.Wines),
        Triple("Bubbly Chat",  WdwIcons.Chat,         Route.Messaging)
    )

    val isDark = LocalIsDarkTheme.current
    val navBgBrush = if (!isDark)
        Brush.horizontalGradient(listOf(ChampagneLight, ChampagneDark))
    else null

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .let { m ->
                if (navBgBrush != null) m.background(navBgBrush)
                else m.background(MaterialTheme.colorScheme.primary)
            }
            .navigationBarsPadding()
    ) {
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
                    targetValue = if (isSelected) Color(0xFFFF7F33) else MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.55f),
                    animationSpec = tween(200)
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable {
                            hapticVibrate(HapticDuration.LIGHT, HapticCategory.NAVIGATION)
                            if (route == Route.Messaging && uiState !is LoginUIState.Authenticated) {
                                onNavigate(Route.Login)
                            } else {
                                onNavigate(route)
                            }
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
    onThemeToggle: () -> Unit = {},
    onNavigate: (Route) -> Unit
) {
    var showContactForm by remember { mutableStateOf(false) }
    if (showContactForm) {
        ContactFormDialog(onDismiss = { showContactForm = false })
    }

    val drawerItems = listOf(
        Triple("Our Story",     Icons.Default.Info,  Route.About),
        Triple("Members",       WdwIcons.People,     Route.Members),
        Triple("Tasting Notes", WdwIcons.Article,    Route.Blog)
    )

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
                    tint = if (isSelected) Color(0xFFFF7F33) else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = label,
                    color = if (isSelected) Color(0xFFFF7F33) else MaterialTheme.colorScheme.onSurface,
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
                    showContactForm = true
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
                .clickable {
                    hapticVibrate(HapticDuration.LIGHT, HapticCategory.NAVIGATION)
                    window.open(PRIVACY_POLICY_URL, "_blank")
                }
                .padding(vertical = 12.dp, horizontal = 12.dp)
        ) {
            Icon(
                imageVector = WdwIcons.Policy,
                contentDescription = "Privacy Policy",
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

        // Push theme & haptic settings down
        Spacer(modifier = Modifier.height(24.dp))

        // ── Theme Toggle ──────────────────────────────────────────────────
        HorizontalDivider(
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f),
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
                tint = WdwOrange,
                modifier = Modifier.size(22.dp)
            )
        }

        // ── Haptic Feedback Settings ─────────────────────────────────────
        HorizontalDivider(
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f),
            modifier = Modifier.padding(vertical = 12.dp)
        )
        Text(
            text = "Haptic Feedback",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        // Intensity row
        val (hapticIntensity, setHapticIntensity) = rememberHapticIntensity()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HapticIntensity.entries.forEach { level ->
                val isSelected = hapticIntensity == level
                Surface(
                    onClick = {
                        if (level == HapticIntensity.OFF && hapticIntensity == HapticIntensity.OFF) {
                            // Currently off → restore to Normal
                            setHapticIntensity(HapticIntensity.NORMAL)
                            hapticVibrate(HapticDuration.MEDIUM)
                        } else {
                            setHapticIntensity(level)
                            if (level != HapticIntensity.OFF) {
                                hapticVibrate(HapticDuration.MEDIUM)
                            }
                        }
                    },
                    color = if (isSelected) Color(0xFFFF7F33) else Color(0xFF333333),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (level == HapticIntensity.OFF && hapticIntensity == HapticIntensity.OFF)
                            "On" else level.label,
                        color = Color.White,
                        fontSize = 11.sp,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                    )
                }
            }
        }

        // Per-category toggles (only shown when not OFF)
        if (hapticIntensity != HapticIntensity.OFF) {
            Spacer(modifier = Modifier.height(8.dp))
            HapticCategory.entries.forEach { category ->
                val (enabled, setEnabled) = rememberCategoryEnabled(category)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val newVal = !enabled
                            setEnabled(newVal)
                            if (newVal) hapticVibrate(HapticDuration.TICK)
                        }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = category.label,
                        color = if (enabled) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                        fontSize = 13.sp
                    )
                    Surface(
                        color = if (enabled) Color(0xFFFF7F33) else Color(0xFF444444),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(width = 36.dp, height = 20.dp)
                    ) {
                        Box(contentAlignment = if (enabled) Alignment.CenterEnd else Alignment.CenterStart) {
                            Surface(
                                color = Color.White,
                                shape = CircleShape,
                                modifier = Modifier
                                    .padding(2.dp)
                                    .size(16.dp)
                            ) {}
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}


@Composable
fun SearchBar(
    label: String,
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state = rememberTextFieldState(initialText = query)
    val latestQuery by rememberUpdatedState(query)
    val latestOnQueryChange by rememberUpdatedState(onQueryChange)

    LaunchedEffect(query) {
        if (state.text.toString() != query) {
            state.setTextAndPlaceCursorAtEnd(query)
        }
    }

    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }
            .distinctUntilChanged()
            .collect { current ->
                if (current != latestQuery) {
                    latestOnQueryChange(current)
                }
            }
    }

    val isDark = LocalIsDarkTheme.current
    val searchShape = RoundedCornerShape(12.dp)
    OutlinedTextField(
        state = state,
        label = {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurface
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
        colors = OutlinedTextFieldDefaults.colors(
            cursorColor = Color(0xFFFF7F33)
        ),
        shape = searchShape,
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
            .let { m ->
                if (isDark) m.wdwInnerShadow(shape = searchShape, radius = 5.dp, alpha = 0.22f)
                else m
            }
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Escape && state.text.isNotEmpty()) {
                    if (event.type == KeyEventType.KeyDown) {
                        state.clearText()
                    }
                    true
                } else {
                    false
                }
            }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Toast(message: String) {
    var showToast by remember { mutableStateOf(true) }

    LaunchedEffect(key1 = message) {
        delay(3000)
        showToast = false
    }

    if (showToast) {
        BasicAlertDialog(
            onDismissRequest = { showToast = false },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.8f))
                        .padding(16.dp)
                ) {
                    Text(text = message, color = Color.White)
                }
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