package net.winedownwednesday.web.composables

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.memory.MemoryCache
import coil3.size.Scale
import kotlinx.browser.window
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import net.winedownwednesday.web.utils.WdwLocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import net.winedownwednesday.web.data.cache.DraftStorage
import net.winedownwednesday.web.data.network.NetworkMonitor
import kotlinx.serialization.modules.subclass
import net.winedownwednesday.web.AiBridge
import net.winedownwednesday.web.isAiBridgeReady
import net.winedownwednesday.web.setStreamMentionAllEnabled
import net.winedownwednesday.web.loadThemePreference
import net.winedownwednesday.web.saveThemePreference
import net.winedownwednesday.web.ui.icons.WdwIcons
import net.winedownwednesday.web.utils.toEventLocalDate
import net.winedownwednesday.web.viewmodels.AuthPageViewModel
import net.winedownwednesday.web.viewmodels.BlogPageViewModel
import net.winedownwednesday.web.viewmodels.EventsPageViewModel
import net.winedownwednesday.web.viewmodels.LoginUIState
import net.winedownwednesday.web.viewmodels.MembersPageViewModel
import net.winedownwednesday.web.viewmodels.MessagingViewModel
import net.winedownwednesday.web.viewmodels.PodcastsPageViewModel
import net.winedownwednesday.web.viewmodels.WinePageViewModel
import net.winedownwednesday.web.data.repositories.AppRepository
import net.winedownwednesday.web.di.LazyViewModelTracker
import org.koin.compose.getKoin
import org.koin.compose.koinInject
import org.w3c.dom.events.Event

// ---------------------------------------------------------------------------
// Route definitions — sealed interface implementing NavKey.
// ---------------------------------------------------------------------------
@Serializable sealed interface Route : NavKey {
    @Serializable data object Home      : Route
    @Serializable data object About     : Route
    @Serializable data object Members   : Route
    @Serializable data object Podcasts  : Route
    @Serializable data object Events    : Route
    @Serializable data object Wines     : Route
    @Serializable data object Login     : Route
    @Serializable data object Profile   : Route
    @Serializable data object Blog      : Route
    @Serializable data object Messaging : Route
    @Serializable data object Settings  : Route
}

// Map a Route to its browser tab title
internal fun Route.toPageTitle(): String = when (this) {
    is Route.Home      -> "Wine Down Wednesday — Atlanta Wine Social Club"
    is Route.About     -> "Our Story — Wine Down Wednesday"
    is Route.Members   -> "Members — Wine Down Wednesday"
    is Route.Podcasts  -> "Uncorked Conversations — Wine Down Wednesday"
    is Route.Events    -> "Gatherings — Wine Down Wednesday"
    is Route.Wines     -> "The Cellar — Wine Down Wednesday"
    is Route.Login     -> "Member Login — Wine Down Wednesday"
    is Route.Profile   -> "Your Profile — Wine Down Wednesday"
    is Route.Blog      -> "Tasting Notes — Wine Down Wednesday"
    is Route.Messaging -> "Bubbly Chat — Wine Down Wednesday"
    is Route.Settings  -> "Settings — Wine Down Wednesday"
}

@JsFun("(title) => { try { document.title = title; } catch (_) {} }")
private external fun jsSetDocumentTitle(title: String)

// Map a Route to its URL hash fragment (e.g. Route.Home → "home")
private fun Route.toHash(): String = when (this) {
    is Route.Home      -> "home"
    is Route.About     -> "about"
    is Route.Members   -> "members"
    is Route.Podcasts  -> "podcasts"
    is Route.Events    -> "events"
    is Route.Wines     -> "wines"
    is Route.Login     -> "login"
    is Route.Profile   -> "profile"
    is Route.Blog      -> "blog"
    is Route.Messaging -> "messaging"
    is Route.Settings  -> "settings"
}

// Restore a Route from a URL hash string (handles "#home" or "home")
// Strips query params so "events?eventId=123" resolves to Route.Events
internal fun routeFromHash(hash: String): Route {
    val name = hash.removePrefix("#").trimEnd('/').substringBefore('?')
    return when (name) {
        "home"      -> Route.Home
        "about"     -> Route.About
        "members"   -> Route.Members
        "podcasts"  -> Route.Podcasts
        "events"    -> Route.Events
        "wines"     -> Route.Wines
        "login"     -> Route.Login
        "profile"   -> Route.Profile
        "blog"      -> Route.Blog
        "messaging" -> Route.Messaging
        "settings"  -> Route.Settings
        else        -> Route.Home
    }
}

@JsFun(
    """(str) => {
    try { return decodeURIComponent(str); } catch (_) { return str; }
}"""
)
private external fun jsDecodeUriComponent(str: String): String

@JsFun(
    """(hash, idx) => {
    try { window.history.pushState({ wdwIdx: idx }, "", hash); } catch (_) {}
}"""
)
private external fun jsPushHistoryHash(hash: String, idx: Int)

@JsFun(
    """(hash, idx) => {
    try { window.history.replaceState({ wdwIdx: idx }, "", hash); } catch (_) {}
}"""
)
private external fun jsReplaceHistoryHash(hash: String, idx: Int)

@JsFun(
    """() => {
    try {
        const st = window.history.state;
        return (st && typeof st.wdwIdx === "number") ? st.wdwIdx : -1;
    } catch (_) { return -1; }
}"""
)
private external fun jsGetHistoryIdx(): Int

private enum class HistorySyncMode {
    NONE,
    PUSH,
    REPLACE,
}

private class TabTransitionDirectionHolder {
    var direction: Int = 0
}

/**
 * Extract a URL-decoded query parameter from a hash fragment.
 * e.g. extractHashParam("#events?eventId=123", "eventId") → "123"
 */
internal fun extractHashParam(hash: String, key: String): String? {
    val query = hash.substringAfter('?', "")
    if (query.isEmpty()) return null
    return query.split('&')
        .firstOrNull { it.startsWith("$key=") }
        ?.substringAfter('=')
        ?.let { jsDecodeUriComponent(it) }
        ?.takeIf { it.isNotBlank() }
}

// ---------------------------------------------------------------------------
// AppNavigation — main entry point composable
// ---------------------------------------------------------------------------
@OptIn(ExperimentalWasmJsInterop::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppNavigation(
    authViewModel: AuthPageViewModel = koinInject()
) {
    val koin = getKoin()
    val vmTracker: LazyViewModelTracker = koinInject()
    val appRepository: AppRepository = koinInject()
    val featureFlags by appRepository.featureFlags.collectAsStateWithLifecycle()
    val whatsNew by appRepository.whatsNew.collectAsStateWithLifecycle()
    val blogPosts by appRepository.blogPosts.collectAsStateWithLifecycle()
    val showBlogNav = !blogPosts.isNullOrEmpty()
    var showContactForm by rememberSaveable { mutableStateOf(false) }
    var showShortcutsDialog by rememberSaveable { mutableStateOf(false) }
    var loginStartInSignUp by rememberSaveable { mutableStateOf(false) }
    val shortcutController = remember { KeyboardShortcutController() }
    val tabScrollBlocker = remember { TabScrollBlocker() }
    val mainContentFocusRequester = remember { FocusRequester() }
    // --- Nav 3 back stack ------------------------------------------------
    // SavedStateConfiguration is required by the API. An empty config is safe
    // because browser URL hash handles route restoration on reload.
    // SerializersModule required by Nav3 to find Route subtypes in the NavKey polymorphic scope
    val navSerializersModule = remember {
        SerializersModule {
            polymorphic(NavKey::class) {
                subclass(Route.Home::class)
                subclass(Route.About::class)
                subclass(Route.Members::class)
                subclass(Route.Podcasts::class)
                subclass(Route.Events::class)
                subclass(Route.Wines::class)
                subclass(Route.Login::class)
                subclass(Route.Profile::class)
                subclass(Route.Blog::class)
                subclass(Route.Messaging::class)
                subclass(Route.Settings::class)
            }
        }
    }
    val backStack = rememberNavBackStack(
        SavedStateConfiguration { serializersModule = navSerializersModule },
        routeFromHash(window.location.hash)
    )

    // --- Browser history & auth-redirect coordination state ---------------
    var historyIndex by remember {
        mutableStateOf(jsGetHistoryIdx().let { if (it >= 0) it else 0 })
    }
    var pendingHistorySync by remember { mutableStateOf(HistorySyncMode.REPLACE) }
    var lastHandledHash by remember { mutableStateOf("") }
    var lastHandledHistoryIdx by remember { mutableStateOf(Int.MIN_VALUE) }
    var isLoggingOut by remember { mutableStateOf(false) }
    var postLoginRoute by remember { mutableStateOf<Route?>(null) }
    var pendingPostLoginChannelId by remember { mutableStateOf<String?>(null) }
    val tabTransitionDirection = remember { TabTransitionDirectionHolder() }

    fun isAuthGatedRoute(route: Route): Boolean =
        route == Route.Profile || route == Route.Settings || route == Route.Messaging

    // Convenience navigate helpers — dedupe top-level route pushes so the
    // Nav3 back stack never grows unboundedly on repeated tab clicks.
    fun navigateTo(
        route: Route,
        syncHistory: Boolean = true,
        preserveSlideDirection: Boolean = false,
    ) {
        if (isLoggingOut && isAuthGatedRoute(route)) return
        if (route != Route.Login && (!isAuthGatedRoute(route) || syncHistory)) {
            postLoginRoute = null
            pendingPostLoginChannelId = null
        }
        if (backStack.lastOrNull() == route) return
        if (!preserveSlideDirection) {
            tabTransitionDirection.direction = 0
        }
        pendingHistorySync = if (syncHistory) HistorySyncMode.PUSH else HistorySyncMode.NONE
        val existingIdx = backStack.indexOf(route)
        if (existingIdx >= 0) {
            backStack.removeAt(existingIdx)
        }
        backStack.add(route)
    }
    fun replaceTop(route: Route, syncHistoryAsReplace: Boolean = true) {
        tabTransitionDirection.direction = 0
        val syncMode = if (syncHistoryAsReplace) HistorySyncMode.REPLACE else HistorySyncMode.PUSH
        if (backStack.isEmpty()) {
            pendingHistorySync = syncMode
            backStack.add(route)
            return
        }
        // Remove any earlier duplicate of `route` underneath the top entry so
        // Nav3's rememberSaveableStateHolderNavEntryDecorator never collides
        // on duplicate NavKey instances, while keeping backStack non-empty.
        for (i in backStack.lastIndex - 1 downTo 0) {
            if (backStack[i] == route) {
                backStack.removeAt(i)
            }
        }
        if (backStack.last() != route) {
            pendingHistorySync = syncMode
            backStack[backStack.lastIndex] = route
        }
    }
    fun resetToHome(syncHistoryAsReplace: Boolean = true) {
        tabTransitionDirection.direction = 0
        val syncMode = if (syncHistoryAsReplace) HistorySyncMode.REPLACE else HistorySyncMode.PUSH
        if (backStack.isEmpty()) {
            pendingHistorySync = syncMode
            backStack.add(Route.Home)
            return
        }
        while (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
        if (backStack[0] != Route.Home) {
            pendingHistorySync = syncMode
            backStack[0] = Route.Home
        } else if (window.location.hash != "#home") {
            jsReplaceHistoryHash("#home", historyIndex)
            lastHandledHash = "#home"
            lastHandledHistoryIdx = historyIndex
        }
    }
    fun navigateBackInApp(fallbackRoute: Route? = null) {
        tabTransitionDirection.direction = 0
        if (backStack.size > 1) {
            if (historyIndex > 0) {
                window.history.back()
            } else {
                pendingHistorySync = HistorySyncMode.REPLACE
                backStack.removeAt(backStack.lastIndex)
            }
        } else if (fallbackRoute != null) {
            replaceTop(fallbackRoute, syncHistoryAsReplace = true)
        }
    }

    // --- Auth state -------------------------------------------------------
    val uiState by authViewModel.uiState.collectAsStateWithLifecycle()
    val isAuthReady by authViewModel.isAuthReady.collectAsStateWithLifecycle()
    val isLoggedIn = uiState is LoginUIState.Authenticated
    val userEmail by authViewModel.email.collectAsStateWithLifecycle()
    val userProfileData by authViewModel.profileData.collectAsStateWithLifecycle()
    val sessionEpoch by authViewModel.sessionEpochFlow.collectAsStateWithLifecycle()

    val isFetchingProfile by authViewModel.isFetchingProfile.collectAsStateWithLifecycle()
    val profileFetchFailed by authViewModel.profileFetchFailed.collectAsStateWithLifecycle()

    val isOnline by NetworkMonitor.isOnline.collectAsStateWithLifecycle()
    val isRefreshingData by appRepository.isRefreshing.collectAsStateWithLifecycle()
    val hasLoadedInitialData by appRepository.hasLoadedInitialData.collectAsStateWithLifecycle()
    val repoLastError by appRepository.lastError.collectAsStateWithLifecycle()

    // Treat a user as "new" if:
    //   (a) profile loaded but onboarding is not complete, OR
    //   (b) profile fetch finished cleanly (not offline/network error) and no
    //       profile doc exists (brand-new user who just registered).
    // While fetching or offline-failed, default to false so returning users
    // are never forced into OnboardingWizard due to a transient outage.
    val isNewUser = when {
        isFetchingProfile -> false
        profileFetchFailed -> false
        userProfileData == null -> isLoggedIn   // confirmed missing doc = new
        else -> userProfileData?.isOnboardingComplete != true
    }

    // --- Responsive layout ------------------------------------------------
    val sizeInfo = rememberWindowSizeInfo()

    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val railState = rememberWideNavigationRailState(
        initialValue = WideNavigationRailValue.Collapsed,
    )

    // Ensure drawer is always closed when not in phone Compact layout
    LaunchedEffect(sizeInfo.usePhoneBottomNav) {
        if (!sizeInfo.usePhoneBottomNav) {
            drawerState.snapTo(DrawerValue.Closed)
        }
    }

    // --- Theme state (persisted in localStorage) --------------------------
    var isDarkTheme by remember { mutableStateOf(loadThemePreference()) }
    fun toggleTheme() {
        isDarkTheme = !isDarkTheme
        saveThemePreference(isDarkTheme)
    }

    // Current top-of-stack route (drives nav bar highlighting)
    val currentRoute by remember {
        derivedStateOf { backStack.lastOrNull() as? Route ?: Route.Home }
    }

    // --- Auth-driven redirects & deterministic session cleanup ------------
    val clearPerUserCaches: () -> Unit = {
        vmTracker.wine?.clearUserState()
        vmTracker.events?.clearUserState()
        vmTracker.blog?.clearUserState()
        vmTracker.members?.clearUserState()
        DraftStorage.clearAllUserDrafts()
        if (isAiBridgeReady()) {
            try {
                AiBridge.destroy()
            } catch (_: Throwable) {
            }
        }
    }

    var lastHandledSessionEpoch by remember { mutableStateOf(sessionEpoch) }
    LaunchedEffect(sessionEpoch) {
        if (sessionEpoch != lastHandledSessionEpoch) {
            lastHandledSessionEpoch = sessionEpoch
            clearPerUserCaches()
            vmTracker.messaging?.disconnect()
        }
    }

    val performLogout: () -> Unit = {
        if (!isLoggingOut) {
            isLoggingOut = true
            postLoginRoute = null
            pendingPostLoginChannelId = null
            resetToHome(syncHistoryAsReplace = true)
            clearPerUserCaches()
            scope.launch {
                try {
                    kotlinx.coroutines.withTimeoutOrNull(2000L) {
                        vmTracker.messaging?.disconnectAndAwait()
                    }
                    authViewModel.logout()
                } finally {
                    isLoggingOut = false
                }
            }
        }
    }

    var wasLoggedIn by remember { mutableStateOf(isLoggedIn) }
    LaunchedEffect(isLoggedIn, isAuthReady, currentRoute) {
        if (isLoggedIn) {
            if (currentRoute == Route.Login) {
                val target = if (!wasLoggedIn) {
                    authViewModel.requestNotificationPermissionAndGetToken()
                    postLoginRoute ?: Route.Profile
                } else {
                    Route.Home
                }
                postLoginRoute = null
                if (target == Route.Messaging) {
                    pendingPostLoginChannelId?.let { channelId ->
                        koin.get<MessagingViewModel>().setPendingChannelId(channelId)
                        pendingPostLoginChannelId = null
                    }
                } else {
                    pendingPostLoginChannelId = null
                }
                replaceTop(target, syncHistoryAsReplace = true)
            } else if (currentRoute == Route.Messaging) {
                pendingPostLoginChannelId?.let { channelId ->
                    koin.get<MessagingViewModel>().setPendingChannelId(channelId)
                    pendingPostLoginChannelId = null
                }
            }
        } else if (isAuthReady) {
            // Strip any stale auth-gated routes below the top entry so pressing
            // Back after an external sign-out/revocation never reveals them.
            for (i in backStack.lastIndex - 1 downTo 0) {
                val r = backStack[i] as? Route
                if (r != null && isAuthGatedRoute(r)) {
                    backStack.removeAt(i)
                }
            }
            if (isAuthGatedRoute(currentRoute)) {
                if (isLoggingOut) {
                    resetToHome(syncHistoryAsReplace = true)
                } else {
                    postLoginRoute = currentRoute
                    replaceTop(Route.Login, syncHistoryAsReplace = true)
                }
            }
        }
        wasLoggedIn = isLoggedIn
    }

    // Redirect new users to Profile (wizard) from any page.
    // This fires when profile loading completes and isNewUser becomes true,
    // regardless of which page the user is currently on.
    LaunchedEffect(isNewUser) {
        if (isNewUser) {
            val top = backStack.lastOrNull() as? Route
            if (top != Route.Profile) {
                navigateTo(Route.Profile)
            }
        }
    }

    // Capture the initial hash at composition time — BEFORE any LaunchedEffect
    // can overwrite window.location.hash (e.g. the currentRoute sync below).
    val initialHash = remember { window.location.hash }

    // Helper: extract deep-link query params from a hash fragment
    // and set the corresponding pending IDs on the ViewModels.
    fun applyDeepLinkParams(hash: String) {
        if (!hash.contains('?')) return
        extractHashParam(hash, "eventId")
            ?.toLongOrNull()
            ?.let { koin.get<EventsPageViewModel>().setPendingEventId(it) }
        extractHashParam(hash, "wineId")
            ?.toLongOrNull()
            ?.let { koin.get<WinePageViewModel>().setPendingWineId(it) }
        extractHashParam(hash, "memberId")
            ?.toLongOrNull()
            ?.let { koin.get<MembersPageViewModel>().setPendingMemberId(it) }
        (extractHashParam(hash, "postId") ?: extractHashParam(hash, "post"))
            ?.let { koin.get<BlogPageViewModel>().setPendingPostId(it) }
        extractHashParam(hash, "podcastId")
            ?.toLongOrNull()
            ?.let { koin.get<PodcastsPageViewModel>().setPendingPodcastId(it) }
        extractHashParam(hash, "channel")
            ?.let { channelId ->
                koin.get<MessagingViewModel>().setPendingChannelId(channelId)
                if (authViewModel.uiState.value !is LoginUIState.Authenticated) {
                    pendingPostLoginChannelId = channelId
                }
            }
    }

    // Keep browser tab title synchronized with the active route
    LaunchedEffect(currentRoute) {
        jsSetDocumentTitle(currentRoute.toPageTitle())
    }

    // --- Browser history sync --------------------------------------------
    // Reflect route changes into browser history using replaceState for
    // initial normalization / redirects and pushState for user navigation.
    LaunchedEffect(currentRoute) {
        val mode = pendingHistorySync
        pendingHistorySync = HistorySyncMode.NONE
        val hash = "#${currentRoute.toHash()}"
        when (mode) {
            HistorySyncMode.NONE -> Unit
            HistorySyncMode.REPLACE -> {
                jsReplaceHistoryHash(hash, historyIndex)
                lastHandledHash = hash
                lastHandledHistoryIdx = historyIndex
            }
            HistorySyncMode.PUSH -> {
                val currentBase = window.location.hash.substringBefore('?')
                if (currentBase != hash) {
                    historyIndex += 1
                    jsPushHistoryHash(hash, historyIndex)
                    lastHandledHash = hash
                    lastHandledHistoryIdx = historyIndex
                }
            }
        }
    }

    // Restore route & deep-link params from URL hash on first launch
    LaunchedEffect(Unit) {
        val normalizedInitial = initialHash.removePrefix("#").trimEnd('/').substringBefore('?')
        if (normalizedInitial.equals("contact", ignoreCase = true)) {
            showContactForm = true
        }
        val initialTarget = routeFromHash(initialHash)
        if (initialHash.isNotEmpty() && backStack.lastOrNull() != initialTarget) {
            replaceTop(initialTarget, syncHistoryAsReplace = true)
        }
        applyDeepLinkParams(initialHash)
        if (initialHash.contains('?') || normalizedInitial.equals("contact", ignoreCase = true)) {
            val cleanHash = "#${initialTarget.toHash()}"
            jsReplaceHistoryHash(cleanHash, historyIndex)
            lastHandledHash = cleanHash
            lastHandledHistoryIdx = historyIndex
        }
    }

    // Listen for browser Back/Forward and hash changes (deduplicated so
    // back-to-back popstate + hashchange never double-apply deep links,
    // and Forward/hash navigation preserves background tab SaveableStateHolder state).
    DisposableEffect(Unit) {
        fun handleBrowserNavigation(fromPopState: Boolean) {
            val hash = window.location.hash
            val eventIdx = jsGetHistoryIdx()
            if (hash == lastHandledHash && eventIdx == lastHandledHistoryIdx) {
                return
            }
            if (hash.removePrefix("#").trimEnd('/').substringBefore('?').equals("contact", ignoreCase = true)) {
                showContactForm = true
            }
            val targetRoute = routeFromHash(hash)
            val isBrowserBack = fromPopState && eventIdx >= 0 && eventIdx < historyIndex
            if (eventIdx >= 0) {
                historyIndex = eventIdx
            } else {
                historyIndex += 1
            }

            if (isLoggingOut && isAuthGatedRoute(targetRoute)) {
                jsReplaceHistoryHash("#home", historyIndex)
                lastHandledHash = "#home"
                lastHandledHistoryIdx = historyIndex
                return
            }

            val prevRoute = if (backStack.size >= 2) {
                backStack[backStack.lastIndex - 1] as? Route
            } else {
                null
            }
            if (isBrowserBack) {
                tabTransitionDirection.direction = 0
                if (targetRoute != Route.Login && !isAuthGatedRoute(targetRoute)) {
                    postLoginRoute = null
                    pendingPostLoginChannelId = null
                }
                pendingHistorySync = HistorySyncMode.NONE
                when {
                    prevRoute == targetRoute -> {
                        backStack.removeAt(backStack.lastIndex)
                    }
                    backStack.lastOrNull() == targetRoute -> Unit
                    historyIndex == 0 -> {
                        while (backStack.size > 1) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                        if (backStack.isEmpty()) {
                            backStack.add(targetRoute)
                        } else {
                            backStack[0] = targetRoute
                        }
                    }
                    else -> {
                        val existingIdx = backStack.indexOf(targetRoute)
                        if (existingIdx >= 0) {
                            while (backStack.lastIndex > existingIdx) {
                                backStack.removeAt(backStack.lastIndex)
                            }
                        } else if (backStack.isEmpty()) {
                            backStack.add(targetRoute)
                        } else {
                            backStack[backStack.lastIndex] = targetRoute
                        }
                    }
                }
            } else if (backStack.lastOrNull() != targetRoute) {
                navigateTo(targetRoute, syncHistory = false)
            }

            if (hash.contains('?')) {
                applyDeepLinkParams(hash)
            }
            val cleanHash = "#${targetRoute.toHash()}"
            if (hash.contains('?') || eventIdx < 0) {
                jsReplaceHistoryHash(cleanHash, historyIndex)
                lastHandledHash = cleanHash
                lastHandledHistoryIdx = historyIndex
            } else {
                lastHandledHash = hash
                lastHandledHistoryIdx = eventIdx
            }
        }
        val popStateListener: (Event) -> Unit = { handleBrowserNavigation(fromPopState = true) }
        val hashChangeListener: (Event) -> Unit = { handleBrowserNavigation(fromPopState = false) }
        window.addEventListener("popstate", popStateListener)
        window.addEventListener("hashchange", hashChangeListener)
        onDispose {
            window.removeEventListener("popstate", popStateListener)
            window.removeEventListener("hashchange", hashChangeListener)
        }
    }

    // --- Theme & layout --------------------------------------------------
    CompositionLocalProvider(
        LocalFeatureFlags provides featureFlags,
        LocalKeyboardShortcuts provides shortcutController,
        LocalTabScrollBlocker provides tabScrollBlocker,
    ) {
    WdwTheme(isDark = isDarkTheme) {
        val activeUserKey = userEmail.trim().lowercase().takeIf { isLoggedIn && it.isNotBlank() }
        val authAndProfileSettled = isAuthReady && (!isLoggedIn || !isFetchingProfile)

        // ── Contact Us & Keyboard Shortcuts modals ──────────────────
        if (showContactForm) {
            ContactFormDialog(onDismiss = { showContactForm = false })
        }
        if (showShortcutsDialog) {
            KeyboardShortcutsDialog(onDismiss = { showShortcutsDialog = false })
        }

        // ── What's New dialog ─────────────────────────────
        // Priority: ContactForm > WhatsNew > PasskeyPromo > EventPromo.
        // Derive synchronously via remember(...) so higher-priority overlays
        // gate lower-priority ones on the exact same frame (zero 1-frame flash).
        var dismissedWhatsNewKeys by remember { mutableStateOf(emptySet<String>()) }

        // Sync @all flag to the JS bridge so _extractMentions
        // only expands @all when the server flag is enabled.
        LaunchedEffect(featureFlags.mentionAll) {
            setStreamMentionAllEnabled(featureFlags.mentionAll)
        }

        val showWhatsNew = remember(
            featureFlags.whatsNew,
            whatsNew,
            activeUserKey,
            dismissedWhatsNewKeys,
            authAndProfileSettled,
            showContactForm,
        ) {
            val wn = whatsNew
            val wnKey = wn?.let { "${activeUserKey ?: "anon"}:${it.version}" }
            authAndProfileSettled &&
                !showContactForm &&
                featureFlags.whatsNew &&
                wn != null &&
                wn.items.isNotEmpty() &&
                wnKey !in dismissedWhatsNewKeys &&
                getSeenWhatsNewVersion(userKey = activeUserKey) != wn.version
        }
        if (showWhatsNew) {
            whatsNew?.let { wn ->
                val wnKey = "${activeUserKey ?: "anon"}:${wn.version}"
                WhatsNewDialog(
                    whatsNew = wn,
                    onDismiss = {
                        dismissedWhatsNewKeys = dismissedWhatsNewKeys + wnKey
                    },
                    userKey = activeUserKey,
                )
            }
        }

        // ── Passkey promotion dialog ──────────────────────
        val showPasskeyPromo by authViewModel
            .showPasskeyPromotion.collectAsStateWithLifecycle()
        val isPasskeyDialogVisible = authAndProfileSettled &&
            featureFlags.autoPasskeyPrompt &&
            showPasskeyPromo &&
            isLoggedIn &&
            !showContactForm &&
            !showWhatsNew
        if (isPasskeyDialogVisible) {
            PasskeyPromotionDialog(
                onSetUp = { onResult ->
                    authViewModel.addAdditionalPasskey(onResult = onResult)
                },
                onSuccess = {
                    authViewModel.closePasskeyPromotion()
                },
                onDismiss = {
                    authViewModel.dismissPasskeyPromotion()
                },
            )
        }

        // ── Deferred next-slide Coil image prefetch ──────
        // Wait until initial above-the-fold images finish loading and skip any
        // URL already in memory cache (or currently rendered as slide 0 on Home)
        // so boot never fires duplicate image requests or decode contention.
        val platformContext = LocalPlatformContext.current
        LaunchedEffect(hasLoadedInitialData, isOnline) {
            if (!hasLoadedInitialData || !isOnline) return@LaunchedEffect
            delay(1500L)
            val imageLoader = SingletonImageLoader.get(platformContext)
            val memCache = imageLoader.memoryCache
            fun enqueueIfUncached(
                url: String,
                w: Int,
                h: Int,
                tag: String,
            ) {
                val trimmed = url.trim()
                if (trimmed.isEmpty()) return
                if (memCache?.get(MemoryCache.Key("$trimmed#$tag")) != null) return
                imageLoader.enqueue(
                    wdwImageRequest(
                        context = platformContext,
                        url = trimmed,
                        decodeWidthPx = w,
                        decodeHeightPx = h,
                        scale = Scale.FILL,
                        cacheTag = tag,
                        crossfade = false,
                    )
                )
            }
            val onHome = currentRoute is Route.Home
            val todayByTimezone = HashMap<String, WdwLocalDate>()
            fun todayFor(timezone: String?): WdwLocalDate {
                val tz = CalendarUtils.resolveTimezone(timezone)
                return todayByTimezone.getOrPut(tz) { CalendarUtils.todayInTimezone(tz) }
            }
            val upcoming = appRepository.events.value
                .orEmpty()
                .filter { ev ->
                    val d = ev.date.toEventLocalDate() ?: return@filter false
                    d >= todayFor(ev.timezone)
                }
                .sortedBy { it.date.toEventLocalDate() }
            (if (onHome) upcoming.drop(1).take(1) else upcoming.take(2)).forEach { ev ->
                enqueueIfUncached(ev.imageUrl, 800, 450, "card800x450")
            }
            val wines = appRepository.featuredWinesResponse.value?.wines.orEmpty()
            (if (onHome) wines.drop(1).take(1) else wines.take(2)).forEach { w ->
                enqueueIfUncached(w.imageUrl, 800, 450, "wine800x450")
            }
            val spotlight = appRepository.memberSpotlight.value
            (if (onHome) spotlight.drop(1).take(1) else spotlight.take(1)).forEach { m ->
                enqueueIfUncached(m.profilePictureUrl, 600, 450, "spotlight600")
            }
        }

        // ── Event Promo dialog ───────────────────────────
        // Priority: ContactForm > WhatsNew > PasskeyPromo > EventPromo
        val eventPromo by appRepository.eventPromo.collectAsStateWithLifecycle()
        var dismissedPromoKeys by remember { mutableStateOf(emptySet<String>()) }

        val showEventPromo = remember(
            featureFlags.eventPromo,
            eventPromo,
            showContactForm,
            showWhatsNew,
            isPasskeyDialogVisible,
            authAndProfileSettled,
            userProfileData,
            activeUserKey,
            dismissedPromoKeys,
        ) {
            val promo = eventPromo
            val promoKey = promo?.let {
                val urgencyTag = if (isPromoUrgent(it.promoEndDate)) "u" else "n"
                "${activeUserKey ?: "anon"}:${it.eventId}:$urgencyTag"
            }
            authAndProfileSettled &&
                !showContactForm &&
                featureFlags.eventPromo &&
                promo != null &&
                promo.eventId > 0 &&
                !showWhatsNew &&
                !isPasskeyDialogVisible &&
                promoKey !in dismissedPromoKeys &&
                !isPromoExpired(promo.promoEndDate) &&
                !authViewModel.hasUserRsvped(promo.eventId) &&
                shouldShowPromo(promo.eventId, promo.promoEndDate, userKey = activeUserKey)
        }
        if (showEventPromo) {
            eventPromo?.let { promo ->
                val urgencyTag = if (isPromoUrgent(promo.promoEndDate)) "u" else "n"
                val promoKey = "${activeUserKey ?: "anon"}:${promo.eventId}:$urgencyTag"
                EventPromoDialog(
                    promo = promo,
                    onRsvp = {
                        dismissedPromoKeys = dismissedPromoKeys + promoKey
                        val eventsVm = koin.get<EventsPageViewModel>()
                        eventsVm.setShowUpcoming(true)
                        navigateTo(Route.Events)
                        // Read current snapshot on click instead of collecting
                        // appRepository.events at root composition scope.
                        val matchingEvent = appRepository.events.value?.find {
                            it.id == promo.eventId
                        }
                        if (matchingEvent != null) {
                            eventsVm.setSelectedEvent(matchingEvent)
                        } else {
                            eventsVm.setPendingEventId(promo.eventId)
                        }
                    },
                    onDismiss = {
                        dismissedPromoKeys = dismissedPromoKeys + promoKey
                    },
                    userKey = activeUserKey,
                )
            }
        }

        val isOverlayBlockingPlayer by remember(
            showContactForm,
            showShortcutsDialog,
            showWhatsNew,
            isPasskeyDialogVisible,
            showEventPromo,
            sizeInfo.usePhoneBottomNav,
        ) {
            derivedStateOf {
                showContactForm ||
                    showShortcutsDialog ||
                    showWhatsNew ||
                    isPasskeyDialogVisible ||
                    showEventPromo ||
                    (sizeInfo.usePhoneBottomNav && (
                        drawerState.currentValue != DrawerValue.Closed ||
                            drawerState.targetValue != DrawerValue.Closed
                        ))
            }
        }

        val isDrawerOpen = sizeInfo.usePhoneBottomNav && (
            drawerState.currentValue != DrawerValue.Closed ||
                drawerState.targetValue != DrawerValue.Closed
            )
        WdwOverlayEscapeHandler(
            enabled = isDrawerOpen,
            priority = 10,
            onDismiss = { scope.launch { drawerState.close() } },
        )

        val activeTopTabs = remember(sizeInfo.widthClass, isLoggedIn, showBlogNav) {
            orderedTopLevelTabs(
                sizeInfo = sizeInfo,
                isLoggedIn = isLoggedIn,
                showBlogNav = showBlogNav,
            )
        }
        val tabScrollEnabled = !isOverlayBlockingPlayer &&
            !isNewUser &&
            !isLoggingOut &&
            currentRoute in activeTopTabs
        val isDesktopPointer = remember { !jsIsCoarseTouchOnlyDevice() }
        var tabScrollTipSeenInSession by remember { mutableStateOf(hasSeenTabScrollTip()) }
        var showTabScrollDiscoveryTip by remember { mutableStateOf(false) }
        var peekDirection by remember { mutableIntStateOf(0) }
        var peekProgress by remember { mutableFloatStateOf(0f) }
        var peekUpdateTick by remember { mutableIntStateOf(0) }

        LaunchedEffect(peekUpdateTick, peekDirection) {
            if (peekDirection != 0) {
                delay(300L)
                peekDirection = 0
                peekProgress = 0f
            }
        }

        LaunchedEffect(tabScrollEnabled) {
            if (!tabScrollEnabled) {
                peekDirection = 0
                peekProgress = 0f
            }
        }

        LaunchedEffect(
            isDesktopPointer,
            authAndProfileSettled,
            tabScrollEnabled,
            tabScrollTipSeenInSession,
        ) {
            if (!isDesktopPointer ||
                tabScrollTipSeenInSession ||
                !authAndProfileSettled ||
                !tabScrollEnabled
            ) {
                showTabScrollDiscoveryTip = false
                return@LaunchedEffect
            }
            delay(3_000L)
            if (tabScrollTipSeenInSession ||
                hasSeenTabScrollTip() ||
                tabScrollBlocker.isModalBlocked
            ) {
                return@LaunchedEffect
            }
            showTabScrollDiscoveryTip = true
            delay(8_000L)
            showTabScrollDiscoveryTip = false
            tabScrollTipSeenInSession = true
            markTabScrollTipSeen()
        }

        val navigateByTabScroll: (Int) -> Unit = { step ->
            val target = resolveAdjacentTab(
                currentRoute = currentRoute,
                orderedTabs = activeTopTabs,
                step = step,
            )
            if (target != null) {
                peekDirection = 0
                peekProgress = 0f
                if (!tabScrollTipSeenInSession) {
                    tabScrollTipSeenInSession = true
                    showTabScrollDiscoveryTip = false
                    markTabScrollTipSeen()
                }
                tabTransitionDirection.direction = if (step > 0) 1 else -1
                navigateTo(target, preserveSlideDirection = true)
            }
        }

        val pageFooter: @Composable () -> Unit = {
            if (sizeInfo.useCompactNav) {
                CompactFooter(
                    modifier = Modifier.fillMaxWidth(),
                    onContactClick = { showContactForm = true },
                )
            } else {
                Footer(
                    modifier = Modifier.fillMaxWidth(),
                    onContactClick = { showContactForm = true },
                    onShortcutsClick = { showShortcutsDialog = true },
                )
            }
        }

        // Capture-phase DOM listener for `/` (focus search) and `?` (shortcuts help)
        // ensures e.preventDefault() runs before any browser text input event can
        // type a stray "/" into the newly focused search field.
        DisposableEffect(shortcutController) {
            val handle = jsAttachGlobalSlashAndHelpKeys(
                hasSearch = { shortcutController.hasSearchFocusHandler() },
                onSlash = { shortcutController.dispatchFocusSearch() },
                onQuestion = { showShortcutsDialog = !showShortcutsDialog },
            )
            onDispose { jsDisposeGlobalShortcutHandle(handle) }
        }

        // Keep ModalNavigationDrawer always mounted at a single invariant slot
        // across all width classes so crossing the 600dp Compact ↔ Medium
        // breakpoint never disposes NavDisplay, SaveableStateHolder, or
        // SharedTransitionLayout.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (keyEvent.key) {
                        Key.Escape -> shortcutController.dispatchEscape()
                        else -> false
                    }
                }
        ) {
        // First child in focus traversal order (and zIndex=100f) so the very first
        // keyboard Tab press reveals the Skip pill cleanly above TopNavBar.
        SkipToMainContentButton(
            onSkip = { mainContentFocusRequester.requestFocus() },
            modifier = Modifier.align(Alignment.TopStart),
        )
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = sizeInfo.usePhoneBottomNav,
            drawerContent = {
                // Keep a constant 240.dp drawer footprint from Frame 1 across all
                // breakpoints so ModalNavigationDrawer's AnchoredDraggableState
                // always anchors Closed at -240.dp instead of 0f on Desktop boot,
                // while omitting ModalDrawerSheet/NavDrawerContent off-screen on
                // Desktop/Tablet so zero offscreen focus/a11y nodes are composed.
                Box(modifier = Modifier.width(240.dp).fillMaxHeight()) {
                    if (sizeInfo.usePhoneBottomNav ||
                        drawerState.currentValue != DrawerValue.Closed ||
                        drawerState.targetValue != DrawerValue.Closed
                    ) {
                        ModalDrawerSheet(
                            modifier = Modifier.fillMaxSize(),
                            drawerContainerColor = MaterialTheme.colorScheme.surface
                        ) {
                            NavDrawerContent(
                                currentRoute = currentRoute,
                                isDarkTheme = isDarkTheme,
                                showBlogNav = showBlogNav,
                                onThemeToggle = ::toggleTheme,
                                onContactClick = {
                                    scope.launch { drawerState.close() }
                                    showContactForm = true
                                },
                                onNavigate = { route ->
                                    navigateTo(route)
                                    scope.launch { drawerState.close() }
                                }
                            )
                        }
                    }
                }
            }
        ) {
            Surface(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize().imePadding()) {
                    TopNavBar(
                        currentRoute        = currentRoute,
                        uiState             = uiState,
                        onNavigate          = { route ->
                            if (route == Route.Login) loginStartInSignUp = false
                            navigateTo(route)
                        },
                        onLogout            = performLogout,
                        userProfileImageUrl = userProfileData?.profileImageUrl,
                        isCompactScreen     = sizeInfo.useCompactNav,
                        showHamburger       = sizeInfo.usePhoneBottomNav,
                        isDarkTheme         = isDarkTheme,
                        showBlogNav         = showBlogNav,
                        onThemeToggle       = ::toggleTheme,
                        onHamburgerClick    = {
                            hapticVibrate(
                                HapticDuration.TICK,
                                HapticCategory.NAVIGATION
                            )
                            scope.launch { drawerState.open() }
                        },
                        onTabScrollStep     = navigateByTabScroll,
                        tabScrollEnabled    = tabScrollEnabled,
                    )

                     // ── Expressive wavy background revalidation indicator ──
                    if (isRefreshingData && hasLoadedInitialData) {
                        WdwLinearWavyProgress(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp),
                            color = Color(0xFFFF7F33),
                            trackColor = Color.Transparent,
                        )
                    }

                     // ── Offline / connectivity status strip (non-blocking) ──
                    if (!isOnline) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF2B1F16))
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (hasLoadedInitialData) {
                                    "You're offline · Showing saved content"
                                } else {
                                    "You're offline · Reconnect to load latest content"
                                },
                                color = Color(0xFFFFC18A),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    } else if (repoLastError != null && !hasLoadedInitialData) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF3A1C1C))
                                .clickable {
                                    scope.launch { appRepository.refreshAll() }
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${repoLastError}  Tap to retry",
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                     // ── Onboarding enforcement banner ──
                    if (featureFlags.onboardingEnforcement && isLoggedIn &&
                        !isFetchingProfile && !profileFetchFailed
                    ) {
                        val profileComplete =
                            userProfileData?.isOnboardingComplete == true
                        if (!profileComplete) {
                            val isUnverified =
                                userProfileData?.isVerified != true
                            val bannerText = if (isUnverified) {
                                "Verify your email to unlock messaging and events"
                            } else {
                                "Complete your profile to unlock all features"
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFFFF7F33))
                                    .clickable { navigateTo(Route.Profile) }
                                    .padding(
                                        horizontal = 16.dp,
                                        vertical = 8.dp
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = bannerText,
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }



                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (sizeInfo.useTabletRail) {
                            WdwTabletNavigationRail(
                                currentRoute = currentRoute,
                                uiState = uiState,
                                isDarkTheme = isDarkTheme,
                                showBlogNav = showBlogNav,
                                onThemeToggle = ::toggleTheme,
                                onNavigate = { navigateTo(it) },
                                railState = railState,
                                onTabScrollStep = navigateByTabScroll,
                                tabScrollEnabled = tabScrollEnabled,
                            )
                        }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clipToBounds()
                            .wdwTabScrollNavigation(
                                enabled = tabScrollEnabled,
                                mode = TabScrollMode.HorizontalOnly,
                                onStep = navigateByTabScroll,
                                blocker = tabScrollBlocker,
                                onPeekChange = { dir, progress ->
                                    peekDirection = dir
                                    peekProgress = progress
                                    if (dir != 0) {
                                        peekUpdateTick++
                                    }
                                },
                            )
                            .focusRequester(mainContentFocusRequester)
                            .focusTarget()
                    ) {
                        @OptIn(ExperimentalSharedTransitionApi::class)
                        SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
                        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                        NavDisplay(
                            backStack = backStack,
                            entryDecorators = listOf(
                                rememberSaveableStateHolderNavEntryDecorator()
                            ),
                            transitionSpec = {
                                val dir = tabTransitionDirection.direction
                                if (dir != 0 && !isReducedMotionPreferred()) {
                                    val enterOffset: (Int) -> Int = { fullWidth ->
                                        val distance = (fullWidth * 0.28f).toInt()
                                        if (dir > 0) distance else -distance
                                    }
                                    val exitOffset: (Int) -> Int = { fullWidth ->
                                        val distance = (fullWidth * 0.28f).toInt()
                                        if (dir > 0) -distance else distance
                                    }
                                    (slideInHorizontally(
                                        animationSpec = tween(
                                            durationMillis = 260,
                                            easing = FastOutSlowInEasing,
                                        ),
                                        initialOffsetX = enterOffset,
                                    ) + fadeIn(tween(220))) togetherWith (slideOutHorizontally(
                                        animationSpec = tween(
                                            durationMillis = 220,
                                            easing = FastOutSlowInEasing,
                                        ),
                                        targetOffsetX = exitOffset,
                                    ) + fadeOut(tween(160)))
                                } else {
                                    fadeIn(tween(220)) togetherWith fadeOut(tween(160))
                                }
                            },
                            popTransitionSpec = {
                                fadeIn(tween(200)) togetherWith fadeOut(tween(140))
                            },
                            onBack = {
                                navigateBackInApp()
                            },
                            entryProvider = entryProvider {
                                entry<Route.Home> {
                                    HomePage(
                                        sizeInfo = sizeInfo,
                                        isLoggedIn = isLoggedIn,
                                        userProfileData = userProfileData,
                                        onJoinClick = {
                                            loginStartInSignUp = true
                                            navigateTo(Route.Login)
                                        },
                                        onSignInClick = {
                                            loginStartInSignUp = false
                                            navigateTo(Route.Login)
                                        },
                                        onExploreEventsClick = {
                                            navigateTo(Route.Events)
                                        },
                                        footerSlot = pageFooter,
                                    )
                                }
                                entry<Route.About> {
                                    AboutPage(
                                        sizeInfo = sizeInfo,
                                        onContactClick = { showContactForm = true },
                                        footerSlot = pageFooter,
                                    )
                                }
                                entry<Route.Members>   {
                                    MembersPage(
                                        sizeInfo = sizeInfo,
                                        uiState = uiState,
                                        userProfileData = userProfileData,
                                        footerSlot = pageFooter,
                                    )
                                }
                                entry<Route.Podcasts>  {
                                    PodcastsPage(
                                        sizeInfo = sizeInfo,
                                        isObscured = isOverlayBlockingPlayer,
                                        footerSlot = pageFooter,
                                    )
                                }
                                entry<Route.Events>    {
                                    EventsPage(
                                        sizeInfo = sizeInfo,
                                        uiState = uiState,
                                        authPageViewModel = authViewModel,
                                        onNavigateToLogin = {
                                            loginStartInSignUp = false
                                            navigateTo(Route.Login)
                                        },
                                        onNavigateToProfile = {
                                            navigateTo(Route.Profile)
                                        },
                                        footerSlot = pageFooter,
                                    )
                                }
                                entry<Route.Wines>     {
                                    WinePage(
                                        sizeInfo = sizeInfo,
                                        isLoggedIn = isLoggedIn,
                                        userName = userProfileData?.name,
                                        userEmail = userEmail,
                                        footerSlot = pageFooter,
                                    )
                                }
                                entry<Route.Login>     {
                                    if (!isLoggedIn) {
                                        LoginScreen(
                                            isCompactScreen = sizeInfo.useCompactNav,
                                            onLoginSuccess  = { },
                                            viewModel       = authViewModel,
                                            initialSignUp   = loginStartInSignUp,
                                        )
                                    } else {
                                        Box(modifier = Modifier.fillMaxSize())
                                    }
                                }
                                entry<Route.Profile>   {
                                    when {
                                        isLoggedIn -> {
                                            ProfilePage(
                                                isCompactScreen        = sizeInfo.useCompactNav,
                                                onLogout               = performLogout,
                                                isNewUser              = isNewUser,
                                                viewModel              = authViewModel,
                                                userEmail              = userEmail,
                                                onNavigateToSettings   = { navigateTo(Route.Settings) },
                                                onNavigateHome         = { replaceTop(Route.Home) }
                                            )
                                        }
                                        !isAuthReady -> {
                                            Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                WdwLoadingIndicator()
                                            }
                                        }
                                        else -> {
                                            Box(modifier = Modifier.fillMaxSize())
                                        }
                                    }
                                }
                                entry<Route.Blog>      {
                                    BlogPage(
                                        sizeInfo = sizeInfo,
                                        isLoggedIn = isLoggedIn,
                                        footerSlot = pageFooter,
                                    )
                                }
                                entry<Route.Messaging> {
                                    when {
                                        isLoggedIn -> {
                                            MessagingScreen(
                                                isCompactScreen = sizeInfo.useCompactNav,
                                                onNavigateToEvents = { eventName ->
                                                    if (eventName.isNotBlank()) {
                                                        koin.get<EventsPageViewModel>().setPendingEventName(eventName)
                                                    }
                                                    navigateTo(Route.Events)
                                                },
                                                onNavigateToWines = { wineName ->
                                                    if (wineName.isNotBlank()) {
                                                        koin.get<WinePageViewModel>().setPendingWineName(wineName)
                                                    }
                                                    navigateTo(Route.Wines)
                                                },
                                                onNavigateToEventById = { eventId ->
                                                    val eventsVm = koin.get<EventsPageViewModel>()
                                                    if (eventId > 0L) {
                                                        eventsVm.setPendingEventId(eventId)
                                                    } else {
                                                        eventsVm.setSelectedEvent(null)
                                                    }
                                                    navigateTo(Route.Events)
                                                },
                                                onNavigateToWineById = { wineId ->
                                                    val wineVm = koin.get<WinePageViewModel>()
                                                    if (wineId > 0L) {
                                                        wineVm.setPendingWineId(wineId)
                                                    } else {
                                                        wineVm.clearSelectedWine()
                                                    }
                                                    navigateTo(Route.Wines)
                                                },
                                            )
                                        }
                                        !isAuthReady -> {
                                            Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                WdwLoadingIndicator()
                                            }
                                        }
                                        else -> {
                                            Box(modifier = Modifier.fillMaxSize())
                                        }
                                    }
                                }
                                entry<Route.Settings> {
                                    when {
                                        isLoggedIn -> {
                                            SettingsPage(
                                                isCompactScreen = sizeInfo.useCompactNav,
                                                viewModel       = authViewModel,
                                                onLogout        = performLogout,
                                                onNavigateBack  = {
                                                    navigateBackInApp(fallbackRoute = Route.Profile)
                                                }
                                            )
                                        }
                                        !isAuthReady -> {
                                            Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                WdwLoadingIndicator()
                                            }
                                        }
                                        else -> {
                                            Box(modifier = Modifier.fillMaxSize())
                                        }
                                    }
                                }
                            }
                        )
                        } // CompositionLocalProvider(LocalSharedTransitionScope)
                        } // SharedTransitionLayout

                        val peekTargetLabel = if (
                            peekDirection != 0 &&
                            tabScrollEnabled &&
                            !tabScrollBlocker.isModalBlocked
                        ) {
                            resolveAdjacentTab(currentRoute, activeTopTabs, peekDirection)
                                ?.toTabLabel(compact = sizeInfo.useCompactNav)
                        } else {
                            null
                        }
                        var lastEdgePeekDir by remember { mutableIntStateOf(1) }
                        if (peekDirection != 0 && peekTargetLabel != null) {
                            lastEdgePeekDir = peekDirection
                        }
                        TabScrollEdgePeekIndicator(
                            direction = if (peekTargetLabel != null) peekDirection else 0,
                            progress = peekProgress,
                            targetLabel = peekTargetLabel,
                            modifier = Modifier
                                .align(
                                    if (lastEdgePeekDir > 0) Alignment.CenterEnd
                                    else Alignment.CenterStart
                                )
                                .padding(horizontal = 16.dp)
                                .zIndex(20f),
                        )

                        TabScrollDiscoveryPill(
                            visible = showTabScrollDiscoveryTip,
                            onDismiss = {
                                showTabScrollDiscoveryTip = false
                                tabScrollTipSeenInSession = true
                                markTabScrollTipSeen()
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(start = 16.dp, end = 16.dp, bottom = 22.dp)
                                .zIndex(25f),
                        )
                    } // content Box
                    } // tablet rail + content Row

                    if (sizeInfo.usePhoneBottomNav) {
                        MobileBottomNavBar(
                            currentRoute     = currentRoute,
                            uiState          = uiState,
                            onNavigate       = { navigateTo(it) },
                            onTabScrollStep  = navigateByTabScroll,
                            tabScrollEnabled = tabScrollEnabled,
                        )
                    }
                }
            }
        }
        } // root keyboard shortcut Box
    }
    } // CompositionLocalProvider(LocalFeatureFlags)
}

// ── Passkey promotion dialog ──────────────────────

private enum class PromoState {
    IDLE,
    LOADING,
    SUCCESS,
    ERROR
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PasskeyPromotionDialog(
    onSetUp: (onResult: (Boolean, String?) -> Unit) -> Unit,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var promoState by remember { mutableStateOf(PromoState.IDLE) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val latestOnSuccess by rememberUpdatedState(onSuccess)
    var successClosed by remember { mutableStateOf(false) }
    var isDisposed by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            isDisposed = true
            if (promoState == PromoState.SUCCESS && !successClosed) {
                successClosed = true
                latestOnSuccess()
            }
        }
    }

    BasicAlertDialog(onDismissRequest = {
        if (promoState != PromoState.LOADING && promoState != PromoState.SUCCESS) {
            onDismiss()
        }
    }) {
        Box(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .background(
                    MaterialTheme.colorScheme.surface,
                    RoundedCornerShape(20.dp),
                )
                .padding(28.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                // Hero icon container
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .background(
                            when (promoState) {
                                PromoState.SUCCESS -> Color(0xFF4CAF50).copy(alpha = 0.12f)
                                PromoState.ERROR -> Color(0xFFFF5252).copy(alpha = 0.12f)
                                else -> WdwOrange.copy(alpha = 0.12f)
                            },
                            RoundedCornerShape(16.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    when (promoState) {
                        PromoState.LOADING -> {
                            CircularProgressIndicator(
                                color = WdwOrange,
                                modifier = Modifier.size(34.dp),
                                strokeWidth = 3.dp,
                            )
                        }
                        PromoState.SUCCESS -> {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = Color(0xFF4CAF50),
                                modifier = Modifier.size(34.dp),
                            )
                        }
                        PromoState.ERROR -> {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = null,
                                tint = Color(0xFFFF5252),
                                modifier = Modifier.size(34.dp),
                            )
                        }
                        else -> {
                            Icon(
                                WdwIcons.Fingerprint,
                                contentDescription = null,
                                tint = WdwOrange,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                // Title
                Text(
                    text = when (promoState) {
                        PromoState.LOADING -> "Creating your passkey..."
                        PromoState.SUCCESS -> "Passkey Created!"
                        PromoState.ERROR -> "Setup Failed"
                        else -> "Use a passkey for stronger security"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(12.dp))

                // Description
                Text(
                    text = when (promoState) {
                        PromoState.LOADING -> "Please follow the instructions on your device to create your passkey."
                        PromoState.SUCCESS -> "Your passkey has been saved successfully. You can now use it for instant, secure sign-ins."
                        PromoState.ERROR -> errorMessage ?: "An unexpected error occurred during setup. Please try again."
                        else -> "Passkeys are a simpler, safer alternative to passwords. They can't be guessed, stolen, or leaked."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                    lineHeight = 20.sp,
                )

                Spacer(Modifier.height(20.dp))

                // Benefits / Controls (Only shown in IDLE or ERROR states)
                if (promoState == PromoState.IDLE || promoState == PromoState.ERROR) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PasskeyBenefitRow(
                            icon = WdwIcons.Speed,
                            title = "Faster",
                            desc = "Sign in with a quick fingerprint, face scan, or screen lock",
                        )
                        PasskeyBenefitRow(
                            icon = WdwIcons.Shield,
                            title = "Safer",
                            desc = "Protected by your device — nothing to remember or type",
                        )
                        PasskeyBenefitRow(
                            icon = WdwIcons.Devices,
                            title = "Works everywhere",
                            desc = "Synced across your devices via your Google or Apple account",
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    // Learn more link
                    TextButton(
                        onClick = {
                            window.open(
                                "https://developers.google.com/identity/passkeys",
                                "_blank",
                            )
                        },
                        enabled = promoState != PromoState.LOADING,
                    ) {
                        Text(
                            "Learn more about passkeys",
                            color = WdwOrange,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    // Primary CTA
                    Button(
                        onClick = {
                            promoState = PromoState.LOADING
                            errorMessage = null
                            onSetUp { success, err ->
                                if (success) {
                                    promoState = PromoState.SUCCESS
                                    if (isDisposed) {
                                        if (!successClosed) {
                                            successClosed = true
                                            latestOnSuccess()
                                        }
                                    } else {
                                        scope.launch {
                                            kotlinx.coroutines.delay(1500)
                                            if (!successClosed) {
                                                successClosed = true
                                                latestOnSuccess()
                                            }
                                        }
                                    }
                                } else {
                                    promoState = PromoState.ERROR
                                    errorMessage = err
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WdwOrange,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        enabled = promoState != PromoState.LOADING,
                    ) {
                        Text(
                            "Set Up Passkey",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    // Dismiss
                    TextButton(
                        onClick = onDismiss,
                        enabled = promoState != PromoState.LOADING,
                    ) {
                        Text(
                            "Not now",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                } else {
                    // Maintain minimum height during Loading/Success
                    // to prevent dialog layout collapse. The 120dp
                    // approximates the IDLE-state benefits list +
                    // buttons block (~3 rows × 40dp).
                    Spacer(Modifier.height(120.dp))
                }
            }
        }
    }
}

@Composable
private fun PasskeyBenefitRow(
    icon: ImageVector,
    title: String,
    desc: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = WdwOrange,
            modifier = Modifier
                .size(20.dp)
                .padding(top = 2.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                lineHeight = 16.sp,
            )
        }
    }
}