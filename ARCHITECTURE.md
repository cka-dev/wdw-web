# Wine Down Wednesday (WDW) Web Architecture and Features

This document provides a detailed overview of the architecture, features, and technical implementation of the `wdw-web` project.

## 1. Project Overview
`wdw-web` is a web application built using **Compose Multiplatform for Web (Kotlin/Wasm)**. It serves as the web presence for "Wine Down Wednesday," offering features like event management, membership details, podcast listings, and wine catalogs.

## 2. Architecture

### Technology Stack
- **Build Tool**: Gradle `9.9.3` with Gradle Configuration Cache (`org.gradle.configuration-cache=true`), `tasks.register(...)` (Gradle 10-ready, 0 deprecation warnings), serialized Wasm executable linking (`compileProductionExecutableKotlinWasmJs` `mustRunAfter` dev/test Wasm links and `wasmJsBrowserTest` to prevent concurrent Kotlin daemon heap spikes and `wasm-opt` CPU starvation of Playwright tests under parallel Configuration Cache execution), and a guarded Webpack alias (`composeApp/webpack.config.d/01-drop-unused-joda.js` + `wasmJsBrowserProductionWebpack` `doFirst` runtime-reference check in `build.gradle.kts`) that drops unused transitive `@js-joda/core` (`-192 KiB` minified JS / `-33 KiB` Brotli) after replacing `kotlinx-datetime` and Material 3 `DatePicker` with lightweight `WdwLocalDate`/`WdwDateClock` (`EventDateUtils.kt`) and a custom Month/Day/Year birthday picker (`ProfilePage.kt`)
- **Language**: Kotlin `2.5.0` (stable `wasmJs` target; `kotlin.wasm.compilationMode=multimodule-closed-world-only-in-dev` for fast incremental dev rebuilds while keeping production distribution monolithic for deterministic `index.html` preloads and `sw.js` precaching)
- **UI Framework**: Compose Multiplatform `1.13.0` (WasmJs target, Material 3 `1.5.0` Expressive via `MaterialExpressiveTheme` + `MotionScheme.expressive()`) — mounted inside `<main id="wdw-app">` (`main.kt`) with native `HtmlElementView` DOM embedding (YouTube iframe & event `<video>`), `Modifier.dragAndDropTarget`, `LocalClipboard`, `LocalUiMediaScope`, `Modifier.onVisibilityChanged`, direct `LazyColumn(cacheWindow = WdwListCacheWindow)`, 100% state-based `TextFieldState`/`OutlinedSecureTextField`, CSS-style `Grid` & `FlexBox` layouts, `SharedTransitionScope` hero morphs, Material 3 Expressive components (`WideNavigationRail`, `HorizontalMultiBrowseCarousel`, `HorizontalFloatingToolbar`, `LinearWavyProgressIndicator`, `LoadingIndicator`, `SplitButtonLayout`, connected `ToggleButton` groups), Compose `1.13` graphics (`MeshGradientPainter`, `BlurRadiusSpec`, `dropShadow`, `innerShadow`, `TextAutoSize`, capability-gated `rememberWebGLRenderTarget` bokeh helper), `enableBrowserWindowInsets = true`, `preloadFont()` + `preloadImageBitmap()` (`App.kt`), inlined critical base CSS (`index.html`), and a lightweight microtask-batched Shadow-DOM WAI-ARIA 1.2 normalizer for Compose Web's accessibility tree
- **Navigation**: Jetpack Navigation 3 (`org.jetbrains.androidx.navigation3:navigation3-ui:1.2.0` Stable) wrapped in `SharedTransitionLayout` with `NavDisplay(transitionSpec / popTransitionSpec)` and `rememberSaveableStateHolderNavEntryDecorator()`
- **Lifecycle**: `androidx.lifecycle` `2.11.1` (ViewModel + Compose runtime; browser `visibilitychange`-aware `collectAsStateWithLifecycle()` across all composables)
- **Icons**: `material-icons-core` + custom vector icons in `ui/icons/WdwIcons.kt` (`material-icons-extended`, Material 2, and KSP are not used)
- **Dependency Injection**: Koin `4.2.2` (manual wiring in `KoinModules.kt` with `LazyViewModelTracker` so the 6 non-Home ViewModels instantiate lazily on first route/deep-link access rather than eagerly on Home boot while still resetting cleanly on logout/session change; KSP annotations are not used)
- **Networking & Serialization**: Ktor Client `3.6.2` + `kotlinx-serialization` `1.13.0` (`JsonInstanceProvider` with `ignoreUnknownKeys = true`, `coerceInputValues = true`, `isLenient = true`, `encodeDefaults = true`)
- **File Picker**: FileKit `0.17.1` (`filekit-core`, `filekit-dialogs`, `filekit-dialogs-compose`)
- **Authentication**: Hybrid Model (Multi-Passkey WebAuthn + Server-Side Password Validation + Firebase ID Token Bearer auth)
- **Messaging**: Stream Chat SDK (with custom Cloud Function token generation and `isTestUser` channel/user isolation)
- **Emoji Rendering**: Native Compose Multiplatform `1.12+` automatic web font fallback (`NotoFontDownloader` fetching Noto Color Emoji subsets from `https://fonts.gstatic.com/s/` directly inside standard Material 3 `Text`, cached offline in `sw.js` `wdw-fonts-v1`; `kodein-emoji` removed)
- **Image Loading**: Coil `3.6.3` (`setSingletonImageLoaderFactory` in `CoilConfig.kt` configured with a dedicated lightweight Ktor `HttpClient()` without JSON `ContentNegotiation` via `KtorNetworkFetcherFactory`, 25% memory cache, per-request `crossfade` toggle on `WdwAsyncImage` disabled on cold Home cards to avoid offscreen blend shaders, synchronous memory-cache hit detection, explicit decode `Size` caps, normalized `memoryCacheKey`s, `128×128` `TopNavBar` logo resource, and deferred 1.5 s cache-checked upcoming prefetching in `AppNavigation.kt` that skips slide 0 on Home)
- **Image Serialization**: `ImageBitmapSerializer` encodes bitmaps as JPEG (quality 80) for upload payloads
- **Backend**: Firebase Cloud Functions (Node.js 24) providing REST endpoints with server-side image optimization and Brotli/Gzip + `ETag`/`304` versioned HTTP caching.
- **Startup & Offline-First Architecture**: Clean, flat, zero-animation theme-aware inline HTML splash (`#wdw-splash` rendered as a sibling outside `<main id="wdw-app">` so `ComposeViewport`'s `clearNodeChildren(#wdw-app)` never destroys it before Frame 0 paints; uses flat `#000000` dark / `#FAF6EE` Editorial Ivory light matching the Compose canvas with zero CSS gradients or keyframe spinners to avoid FCP compositor/GPU contention, and `wdw_splash_logo.webp` inlined as a `data:image/webp;base64` URI by `wasmJsBrowserDistribution` for instant Frame-0 rendering), dismissed from `App.kt` (`onFirstFrameReady = ::jsDismissSplash`) after preloaded `CormorantGaramond_Bold` + `wdw_new_logo.png` resolve (`snapshotFlow`, 1.2 s timeout) and one `withFrameNanos { }` commit following a `scheduler.yield()` / `setTimeout(0)` pre-mount yield in `main.kt`, lightweight `HomePage` rendering (static Frame-1 title/cards when `window.__wdwSkipColdHomeAnim` is set, draw-phase `clipRect` + transform-only `HomeCardReveal` for in-app visits, unclipped `HomeCardContainer` (concentric `16.dp`/`15.dp` filled rounded rects + `clipToBounds()`, paired with a concentric circular warm-ivory navbar logo crest medallion in `SharedScreens.kt`, eliminating both `RRECT_CLIP` and Skia's `drawDRRect` rounded-border stroke shader) + warm-ivory `WdwWineBackdrop` (`#F7F3EC`) `ContentScale.Fit` wine bottle pedestals + `RoundedCornerShape(6.dp)` Spotlight badge + rectangular `HomeCardSkeleton`, flattened dark-mode cards replacing `wdwGlowShadow`/`16.dp` elevations, `ShimmerHost(active = false)` static placeholders, crisp 2-line ellipsis titles on Home cards, and memoized IANA timezone checks + JS `Intl.DateTimeFormat` `Map` caches in `CalendarUtils.kt`), `wdw_splash_logo.webp` favicon, true `192×192` (`wdw_icon_192.png`) and safe-zone padded `512×512` maskable (`wdw_icon_maskable_512.png`) PWA icons in `manifest.json`, `dns-prefetch` hints for external CDNs (replacing unused `preconnect` hints), Gradle `wasmJsBrowserDistribution` task stamping a deterministic `<appVersion>-<hash>` build tag across `index.html` `?v=` and `sw.js` `APP_VERSION` plus idempotent high-priority `<link rel="preload" as="fetch" type="application/wasm" fetchpriority="high">` tags (`<!-- __WASM_PRELOADS_START/END__ -->`, filtered strictly to `.wasm` files referenced by `composeApp.js` and ordered deterministically by `composeApp.js` reference order so `composeApp.wasm` precedes `skiko.wasm`), `CormorantGaramond_Bold.woff2` (`18 KB`) and `wdw_new_logo.png` (`11 KB`, `128×128`) fetch preloads (`<!-- __FONT_PRELOADS_START/END__ -->`), and `WASM_URLS` inside `sw.js`, `<script defer>` ordering placing `cache-bridge.js`, `firebase-bridge.js`, and `composeApp.js` (with `fetchpriority="high"` reserved strictly for `composeApp.js` + `.wasm` preloads), prod-only speculative early `/api/initialData?platform=web&compact=1` fetch in `index.html`, unified root Service Worker (`sw.js` wrapping `/firebase-messaging-sw.js` with cold-visit registration deferred `5 s` + `requestIdleCallback` **after `__wdwDismissSplash()`** with a 25 s fallback, Navigation Preload, 3 s navigation timeout, `SKIP_WAITING` update-banner coordination, strict status/redirect/MIME validation, HTTP-cache-friendly precaching of boot scripts + `.wasm` + pinned `gstatic` Firebase `12.19.0` ESM modules, bounded `wdw-fonts-v1` cache for `https://fonts.gstatic.com/s/` fallback fonts, offline `/index.html` fallback gated on both `composeApp.js` and `WASM_URLS`, `event.waitUntil`, and serialized `trimCache`), Safari-hardened IndexedDB SWR persistence (`cache-bridge.js` with synchronous `mayHavePersistedCache()` cold-visit IDB bypass + `LocalCacheStore.kt` + 1.5 s post-render deferred `initialData` write in `AppRepository.kt`), and `NetworkMonitor.kt` (`isOnline`, `reconnectEpoch: StateFlow<Int>`, and unregister-returning `onReconnect`/`onTabVisible`).
- **Testing Stack**: `kotlin-test:2.5.0` + `org.jetbrains.compose.ui:ui-test:1.13.0` (`runComposeUiTest`) executed via Kotlin `2.5.0` Playwright browser test DSL across **Chromium** and **WebKit** (`timeout.set(2.minutes)` per browser session, `172` tests × `2` browsers = `344` executions across 9 suites; 0 errors, 0 warnings), paired with Node `vm` JS bridge syntax, locked vendor SHA-256 integrity, `sw.js` MIME validation, and WebAuthn/Stream `tokenProvider` + Bubbly Chat parity contract verification (`scripts/verify-js-bridges.mjs`).
- **State Management**: MVVM (Model-View-ViewModel) using Kotlin Coroutines and Flow with Stale-While-Revalidate hydration, optimistic UI mutations with rollback, and draw-phase shimmer skeletons (`SkeletonComponents.kt`).

### Project Structure
The project follows a clean architecture approach concentrated in the `wasmJsMain` source set, with unit tests in `wasmJsTest`:

- **`composeApp/src/wasmJsMain/kotlin/net/winedownwednesday/web/`**:
    - **`composables/`**: UI components, Editorial Ivory Light & Obsidian Dark themes (`WdwTheme.kt`), keyboard navigation & focus-ring system (`KeyboardNavigation.kt`, including chat shortcuts `⌘K`/`Ctrl+K`, `⌘N`/`Ctrl+N` + `Alt+Shift+N`, `⌘F`/`Ctrl+F`), trackpad & mouse-wheel tab navigation (`TabScrollNavigation.kt`), branded right-click text context menu (`WdwTextContextMenu.kt`), zero-recomposition shimmer skeletons (`SkeletonComponents.kt`), sized image loader (`WdwAsyncImage.kt`), lazy prefetch helpers (`LazyCacheDefaults.kt`), state-based form controls (`WdwTextFields.kt`), Material 3 Expressive & Compose `1.13` ambient graphics (`AmbientVisuals.kt`), dialogs (`EventPromoDialog.kt`, `WhatsNewDialog.kt`, `QrCodeDialog.kt`), navigation (`AppNavigation.kt`), screen layouts, and the modular **`composables/chat/`** Bubbly Chat parity suite (`WdwReactionCodec.kt`, `WdwChatModels.kt`, `WdwSharedCards.kt`, `WdwVoiceNote.kt`, `WdwPollCard.kt`, `WdwEmojiCatalog.kt`, `WdwShareCardPickerModal.kt`, `WdwCreatePollModal.kt`, `WdwPhotoMosaicAndLightbox.kt`, `WdwChannelInfoModal.kt`, `WdwQuickSwitcherModal.kt`).
    - **`viewmodels/`**: Business logic and UI state management.
    - **`data/`**: Core domain models (`Event.kt`, `Wine.kt`, `Member.kt`, `Episode.kt`, `AboutItem.kt`, `MediaItem.kt`, `EventType.kt`, `MediaType.kt`).
        - **`cache/`**: Persistent IndexedDB/localStorage SWR cache wrapper (`LocalCacheStore.kt`) bridging `cache-bridge.js`, plus tab-scoped `sessionStorage` draft persistence (`DraftStorage.kt`, `"wdw_draft:"` namespace with `user:<key>:` vs `public:`/`anon:` isolation).
        - **`models/`**: Request/response DTOs and feature models (`InitialDataResponse.kt`, `UserProfileData.kt`, `FeatureFlags.kt`, `BlogPost.kt`, `AuthDTOs.kt`, `EventPromo.kt`, `WhatsNew.kt`, `PasskeyInfo.kt`, `RSVPRequest.kt`, `WineReview.kt`, `StreamTokenResponse.kt`).
        - **`network/`**: Ktor client configuration (`KtorClientInstance.kt`), `ApiService.kt`, `RemoteDataSource.kt`, `CloudFunctionUrls.kt` (origin-aware same-origin `/api/*` routing with automatic Cloud Functions fallback), and `NetworkMonitor.kt`.
        - **`repositories/`**: Main SWR data access point (`AppRepository.kt`).
    - **`ui/icons/`**: `WdwIcons.kt` custom vector icons (replacing `material-icons-extended`).
    - **`utils/`**: Date parsing & formatting (`EventDateUtils.kt`), 4-step onboarding & interstitial policy helpers (`OnboardingHelpers.kt`), plus `utils.kt` (`NanpInputTransformation`, `NanpOutputTransformation`, `formatPhoneNumber`, `isSafeExternalUrl`).
    - **`di/`**: Koin module definitions.
    - **`FirebaseBridge.kt`**: Kotlin external declarations for JavaScript Firebase interop, including WasmGC-safe `toSafeFirebaseUser()` (`@JsFun` type-validated unwrapping of both flat `{ uid, email, emailVerified }` objects and Firebase JS SDK `UserCredential` `{ user: ... }` responses) and nullable `Promise<JsAny?>` signatures for `signInWithCustomToken`/`signOut`/`waitUntilInitialized`.
    - **`WebAuthn.kt`**: Kotlin wrapper for the WebAuthn JavaScript bridge.
    - **`AiBridge.kt`**: Kotlin external declarations for the AI bridge (on-device + cloud inference).
    - **`StreamBridge.kt`**: Kotlin external declarations for Stream Chat JS SDK.
- **`composeApp/src/wasmJsTest/kotlin/net/winedownwednesday/web/`**:
    - **`ContractSerializationTest.kt`**: Backend JSON contract & round-trip tests (10 tests: `Event` including optional per-event `timezone`, `Wine`, `UserProfileData`, `BlogPost`, `ChangePasswordRequest`, `CatchUpSummary`, `InitialDataResponse`, `MediaItem`, and `RegistrationOptionsRequest` `platform = "web"` + optional passkey Signal API fields).
    - **`OfflineCacheTest.kt`**: Offline-first SWR & guard unit tests (11 tests: envelope round-trip, staleness, compact `InitialDataResponse`, corrupt-envelope rejection, early `304`/mismatched-ETag/compact guards, `LocalCacheStore` WasmJs `JsException` safety, `updatedAt`-guarded compact blog merge, unloaded `blockedUsers` mutations, `blockedUsers` fetch-error vs empty state separation, targeted per-`eventId` RSVP rollback, and `NetworkMonitor` visible-reconnect transition).
    - **`UtilsAndMathTest.kt`**: Pure utility tests (16 tests: `NanpInputTransformation` & `sanitizeNanpDigits` `+1`/11-digit/mid-string cursor/paste/revert handling, `NanpOutputTransformation`, `formatPhoneNumber`, `CalendarUtils` including unpaired surrogates, per-event IANA `resolveTimezone`, URL-encoded `&ctz=`, DST-accurate UTC `.ics` conversion across US/UK transitions, and `formatEventDisplayTime`, `EventDateUtils` + `WdwLocalDate`/`WdwDateClock` leap-year/century/pre-1970 UTC millis tests, `EventPromoDialog` ISO/`NaN` date sentinel, carousel modulo bounds, `isSafeExternalUrl`).
    - **`TestBridgeHarness.kt`**: Deterministic JS bridge + backend-scoped `fetch` mock + real-timer `waitUntil`/`awaitCondition` harness for WasmJs ViewModel and Compose UI tests, supporting custom response headers, sequential route queues, `X-Firebase-AppCheck` capture, `whenAppCheckSettled`, configurable `getIdToken` error/`forceRefresh` hooks, deferred reload/fetch promises, in-memory `wdwCacheBridge`, and full restoration of all mocked globals on teardown.
    - **`StateRetentionViewModelTest.kt`**: ViewModel, deep-link, session-isolation, WasmJs `Throwable`/`JsException`, `DraftStorage` F5 persistence, passkey PQC/Signal API concurrency, Stream Chat `tokenProvider` refresh/terminal-error/logout isolation, and cache-consistency tests (34 tests covering `routeFromHash`/`extractHashParam` decoding, `parseDateToUtcMillis`, `NetworkMonitor.reconnectEpoch` + unregister, per-user/anon promo seen-state, `DraftStorage` scoping/cleanup, `AuthPageViewModel` WebAuthn/Ktor `Throwable` safety, logout resilience, epoch/email-guarded RSVP & snapshot mutations, single anonymous boot cleanup, `scheduleOnboardingCompletion` without UI subscribers, persisted-session F5 draft hydration & sign-in/logout isolation, server `pubKeyCredParams` forwarding, `deletePasskey`/`fetchPasskeys` Signal API dedup, Firefox eager-load skip, logout Signal cancellation + post-`awaitWebAuthnBridgeReady()` epoch guards, `PodcastsPageViewModel` YouTube playback persistence, `hasCompletedNetworkRefresh` deep-link barrier, and `Wine`/`Events`/`Blog`/`Members`/`Messaging` ViewModels including `sendDroppedFile`, blocked-user `threadReplies`, `(channelId, parentId)` Vino scope matching, scoped `AiRewriteState`, `galleryCarouselIndex`, `sessionStorage` draft lifecycles, and `MessagingViewModel` `tokenProvider` forced Firebase ID token refresh, transient `503` preservation, terminal `401 token_revoked` disconnect/logout termination, and post-`disconnect()` rejection).
    - **`StateRetentionUiTest.kt`**: Compose UI regression tests via `runComposeUiTest` (24 tests covering `WindowSizeInfo` density recomputation, invariant `ModalNavigationDrawer` Compact-boot and Desktop-boot `false -> true -> false` offscreen anchor behavior, invariant `WdwPullToRefreshBox(enabled = true <-> false)` remount/focus retention, `SyncExternalTextFieldState` echo-free rapid typing & 2-frame rejected/clamped edit reconciliation, `WdwOutlinedTextField`/`WdwPhoneOutlinedTextField`/`SearchBar`, `MembersPage`/`WinePage`/`PodcastsPage` `SearchBar`, `EventsPage` `RSVPComponent`, and `SettingsPage` `DeleteAccountSection` `840dp` typed-text + `FocusRequester` focus retention + Compact-to-Expanded category sync, `ContactFormDialog` F5 remount restoration & explicit Cancel draft clear, `RSVPComponent` `sessionStorage` restoration, non-modal `Toast`, `ShimmerHost(active = false)`, `WriteReviewDialog`, and `BirthDateField`).
    - **`WebUxDesignPolishTest.kt`**: Design-system, keyboard navigation, branded context menu, dynamic navigation, responsive event cards, and auto-switch regression tests (17 tests covering `WdwDarkColorScheme`/`WdwLightColorScheme` token completeness & zero M3 purple fallback, `KeyboardShortcutController` LIFO Escape priority & `/` search dispatch, `WdwContextMenuCard` standard & Vino AI actions, dynamic `TopNavBar` `Tasting Notes` hiding & navbar theme toggle, logged-out `Bubbly Chat` hiding on `MobileBottomNavBar` & `WdwTabletNavigationRail`, `Route.toPageTitle()`, `resolveFullscreenStableWindowSize`, `wdwStickyFooterArrangement`, `SkipToMainContentButton` unfocused WAI-ARIA `contentDescription`/`Role.Button` accessibility, `EventsPageViewModel` Past-Events auto-switch + `HomePageViewModel.recentPastEvents`, Home/Events card layouts, and `AboutPageViewModel` section drawable mapping).
    - **`TabScrollNavigationTest.kt`**: Trackpad & mouse-wheel tab-switching unit + `runComposeUiTest` regression tests (15 tests covering `orderedTopLevelTabs` across Desktop/Tablet/Compact, `resolveAdjacentTab` boundary clamping & utility-route exclusion, `Route.toTabLabel`, `localStorage` one-time tip persistence, `TabScrollGestureEngine` macOS inertia absorption, live normalized `peekDirection`/`peekProgress` reporting, quick reversal, Windows/macOS `Shift + wheel` parity, pinch-zoom/diagonal drift guards, child horizontal scrollable overflow-tail suppression, `AnyAxis` nav-bar notches, `Shift + wheel` & horizontal swipes over scrollable `LazyColumn` with 0 px vertical jitter, `WdwModalOverlay` scroll blocking, `TopNavBar` vertical-wheel switching, `TabScrollEdgePeekIndicator` boundary hiding & destination preview, and `TabScrollDiscoveryPill` dismissal).
    - **`BubblyChatParityTest.kt`**: Cross-platform Bubbly Chat wire-protocol & UX parity tests (14 tests covering all 17 canonical reaction send keys, idempotent `resolveCanonicalSendKey`, `\uFE0F` normalization, 28 WDW/legacy aliases + 158+ Stream shortcodes, `<= 30`-char Unicode scalar `emoji_<hex>` encoding/decoding with pure-ASCII/BiDi/control/signed-hex rejection, unknown-key vs `"sparkles"` isolation, `kotlinx.serialization` reaction JSON parsing + alias-aware own-reaction toggle & display merge, strict `https://` URL filtering rejecting userinfo/backslash/loopback + `extractSafeHttpsHost`, `wdw_wine` & `wdw_event` shared card serialization/resilient parsing without `title_link`/`og_scrape_url`, 20-bar waveform resampling, voice note attachment & duration formatting, native Stream poll parsing & `buildCreatePollConfigJson`, channel capability/read-state/own-reaction parsers, and Wine & Cheers emoji catalog search + grapheme-safe backspace across surrogates, `\uFE0F`, skin tones, ZWJ chains, and odd/even regional-indicator flags).
    - **`OnboardingParityTest.kt`**: Cross-platform `v1.8.1` onboarding, email verification audit hardening, incomplete-profile gating, interstitial precedence, and WCAG AA regression suite (24 tests covering 4-step validation/skippability/clamping, NANP phone normalization & non-US phone preservation, Smart Step Resume `computeInitialStep`, `hasPrefilledProfile` dirty-edit protection & `profile` `null -> non-null` draft merge, UID-scoped `sessionStorage` reload resilience & owner isolation preserving `profileImageUrl` and resend cooldown, Step 1 email verification state machine + `getIdToken(true)` JWT force refresh + non-self-cancelling `NonCancellable` revocation logout/cache purge + transient `getIdToken`/recoverable `401` retry + HTTP `429` `Retry-After`/`retryAfterMs` 60–300s cooldown formatting + concurrency/unmount cancellation + `AlreadyVerified` profile fallback + auto-send cap & `NetworkMonitor.onReconnect` sync + `ProfilePage` verification flow & `window.focus` sync + payload/error hardening (`403 auth/email-mismatch`, nested `500`, captive-portal HTML `200`, Ktor `"Fail to fetch"`), `completeOnboarding` re-entrancy lock / `!emailVerified` submit guard / transient reload timeout preservation / newline tag splitting / photo removal / fresh-install What's New suppression, `UpdateUserProfileRequest` explicit-null & privileged-field exclusion, SemVer `>=` UID-scoped What's New & `" (Restore)"` passkey filtering, strict CP-2 `403 profile_incomplete` handling across Stream initial/background token refresh & Vino Bot RSVP, `ProfilePage` self-graduation & sign-out isolation, anti-enumeration Forgot Password copy, programmatic sRGB WCAG AA contrast ratios across Light & Dark tokens, Compose UI semantics tests for `OnboardingWizardScreen` & `OtherSignInOptionsScreen`, WasmGC-safe `toSafeFirebaseUser()` `UserCredential` + `signOut()` `undefined` regression tests, and `TestBridgeHarness` global teardown restoration). Total WasmJs suite: **172 tests** executed on both **Chromium** and **WebKit** via Kotlin `2.5.0` Playwright DSL (`344` browser test executions).

### JS Interop & Security
Since the project runs on Wasm, it interacts with JavaScript libraries via bridge scripts in `composeApp/src/wasmJsMain/resources/`.

#### Gitignored Bridges (Contain Config/Secrets — `.example` Templates Committed)
To prevent leaking project identifiers and credentials, four JS files are excluded from version control and provisioned locally from `.example` templates:
- **`firebase-bridge.js`**: Bridges Kotlin to Firebase JS SDK (Auth via `initializeAuth` with `indexedDBLocalPersistence`/`browserLocalPersistence` and no `browserPopupRedirectResolver` so `gapi_iframes` never loads, gated on `hasPersistedSession()` so brand-new anonymous visits skip downloading Firebase Auth until login/sign-up, with `[auth/...]` error-code wrapping on `reloadCurrentUser`/`getIdToken` and no client-side `sendEmailVerification` bypass; App Check / reCAPTCHA Enterprise lazy-loaded via `_ensureAppCheck()` only on signed-in sessions or authenticated/mutating calls with 15 s cooldown retry if initial token acquisition transiently yields empty, and the `window.fetch` App Check header interceptor matching both Cloud Functions / Cloud Run hosts and same-origin `/api/*` rewrites; FCM lazy-loaded via `_ensureMessaging()` with non-fatal browser context errors downgraded to `console.warn`). Template: `firebase-bridge.js.example`.
- **`firebase-messaging-sw.js`**: Firebase Messaging Service Worker for background web push. Template: `firebase-messaging-sw.js.example`.
- **`webauthn-bridge.js`**: Utility functions for WebAuthn cryptography. Template: `webauthn-bridge.js.example`.
- **`stream-bridge.js`**: Bridges Kotlin to the self-hosted Stream Chat JS SDK (`/vendor/stream-chat-9.56.1.mjs`, zero third-party CDN imports), supporting channels, messages, presence, `isTestUser` isolation, bounded-24h JWT `tokenProvider` auto-refresh with `_connectGeneration` disconnect safety and `_inFlightTokenRefresh` coalescing, strict `https://`-only image/media URL sanitization, rich channel last-message previews (`📊`/`🎤`/`🍷`/`📅`/`📷`/`📎`), native Stream Live Polls (`createPoll`, `castPollVote`, `removePollVote`, `createPollOption`, `addPollAnswer`, `closePoll`, `poll.*` events), single-active `HTMLAudioElement` voice-note playback (`1×`/`1.5×`/`2×`, pending scrub seek) and `MediaRecorder` + `AnalyserNode` voice recording (AAC/MP4 preferred with WebM/Opus fallback, 20-bar resampled waveform, automatic track & audio cleanup on `disconnectUser()`), multi-image uploads (up to 6), custom `wdw_wine`/`wdw_event` cards (stripping `title_link`/`og_scrape_url`), channel mute/unmute, newest-first shared channel media extraction, cross-channel `client.search`, and `id_around` Jump-to-Message with `hasMoreNewer` mid-history detection & `loadLatestMessages` live-tail recovery. Template: `stream-bridge.js.example`.

#### Tracked Bridges & Offline Scripts (No Secrets — Committed Directly in Git)
- **`sw.js`**: Unified root Service Worker (imports `/firebase-messaging-sw.js` safely inside `try/catch`; initial cold-visit registration is deferred `5 s` + `requestIdleCallback` **after `__wdwDismissSplash()`** with a 25 s `window.load` fallback so SW install/importScripts/precaching never competes with cold Wasm startup, while repeat visits attach update listeners immediately). Uses Navigation Preload + 3 s timeout `NetworkFirst` for HTML navigations with an offline `/index.html` fallback gated on both cached `composeApp.js` and all `WASM_URLS` (otherwise serving a `503` offline page), `SKIP_WAITING` banner coordination (no eager `skipWaiting()` mid-session), strict `status === 200 && !redirected` + `Content-Type` MIME validation (rejecting `text/html` SPA fallbacks on static assets), `CacheFirst` for `<appVersion>-<hash>`-stamped boot scripts, `.wasm`, self-hosted versioned `/vendor/*` bundles (`stream-chat-9.56.1.mjs`, `qr-code-styling-1.9.2.min.js`), fonts, and pinned `https://www.gstatic.com/firebasejs/12.19.0/*.js` ESM SDKs (precaching boot scripts, `WASM_URLS`, and `firebase-app.js`/`firebase-auth.js` via default HTTP cache mode), a bounded 40-entry `wdw-fonts-v1` `CacheFirst` runtime cache for `https://fonts.gstatic.com/s/` (CMP automatic Noto Color Emoji / fallback fonts), plus a bounded 180-entry `CacheFirst` cache for Firebase Storage images with `event.waitUntil` writes, a serialized `trimCache` lock, and a single `cache: 'reload'` CORS retry fallback to self-heal stale pre-CORS immutable HTTP cache entries while bypassing authenticated/mutating endpoints.
- **On-Demand Non-Home Bridge Loader (`window.__wdwLoadBridge`)**: `webauthn-bridge.js`, `stream-bridge.js`, and `ai-bridge.js` are loaded dynamically on first feature use (via `awaitWebAuthnBridgeReady()`, `awaitStreamBridgeReady()`, and `awaitAiBridgeReady()`) using `?v=<appVersion>-<hash>` URLs instead of blocking cold Home boot. The loader verifies the expected global (`myWebAuthnBridge`, `wdwStreamBridge`, `wdwAiBridge`) on `onload`, removes dead `<script>` tags on network or validation failure, and lets Kotlin callers await its `Promise` under `withTimeoutOrNull(timeoutMs)` for fail-fast offline behavior instead of 5 s polling.
- **`cache-bridge.js`**: Safari-hardened IndexedDB persistence layer (`wdw_offline_cache_v1` with synchronous `mayHavePersistedCache()` cold-visit bypass so fresh anonymous visits skip `indexedDB.open()` entirely until first write, `localStorage` fallback, `savedAt` IDB-vs-`localStorage` recency arbitration in `get()`, best-effort IDB key deletion on `localStorage` fallback in `set()`, `dbPromise`-scoped `db.onclose`/`onversionchange`/`req.onerror`/`req.onblocked`/`tx.onabort` handling, and single `InvalidStateError` reopen retry) powering instant SWR hydration of `initialData`, per-article `blogPost` bodies, `wineReviews`, per-user `UserProfileData`, recent Stream Chat channels/messages, and post-write atomic ETag mirroring (`wdw_initial_data_etag`, cleared on write failure).
- **`ai-bridge.js`**: AI inference bridge implementing three-tier hybrid architecture — prefers modern Chrome Built-in AI globals (`LanguageModel`, `LanguageDetector`, `Translator`) gated on `availability() === "available"` (non-blocking warmup on `"downloadable"` with user activation; never permanently disabling on `"downloadable"`/`"downloading"`/`NotAllowedError`), coalesced in-flight handle creation guarded by a monotonic `_destroyGen` epoch so handles created across `.destroy()` are torn down immediately, `.destroy()` cleanup with a 5-pair LRU translator cap, `"unknown"`/`"und"` + same-language short-circuiting, bounded & XML-delimited Tier-1 smart-reply/rewrite prompts (capped at 5 messages × 500 chars / 4000 chars rewrite with strict 6-key own-property allowlist and anti-injection framing) with validated Tier-1 JSON and legacy `window.ai`/`window.translation` fallback → server-side lightweight inference (`aiInfer`) → dedicated bot/summarization endpoints.
- **Native DOM Interop (`HtmlElementView`, `dragAndDropTarget`, `LocalClipboard`, `LocalUiMediaScope`)**:
    - **YouTube Player (`PodcastsPage.kt`)**: `KmpYoutubeVideoPlayer` mounts a privacy-enhanced `youtube-nocookie.com/embed` `HTMLIFrameElement` directly inside Compose Multiplatform `HtmlElementView` (zero separate `youtube-bridge.js` script), preserving the click-to-play `i.ytimg.com` thumbnail facade, `onload` + 4 s fallback spinner dismissal, YouTube `postMessage` `infoDelivery`/`currentTime` tracking persisted to `DraftStorage` (`public:yt_time:<videoId>`), `&start=` + `seekTo` playback restoration across `840dp` DOM reparenting and `F5` reload, idempotent listener/timer cleanup (`onRelease` + `DisposableEffect`), and `isObscured` CSS hiding + `pauseVideo` (including on `onReady` / `initialDelivery` when obscured) whenever drawers/modals open above the DOM layer.
    - **Event Video (`EventsPage.kt`)**: Event gallery videos (`KmpVideoPlayer`) render directly via `HtmlElementView` (`<video>` element with explicit `factory`, `update`, `onRelease`, and `Modifier.onVisibilityChanged` auto-pause when scrolled off-screen).
    - **Chat Drag-and-Drop (`MessagingScreen.kt`)**: Scoped directly to the chat container via `Modifier.dragAndDropTarget` reading `event.transferData?.domDataTransferOrNull` (no global `window` drag listeners), handing dropped `org.w3c.files.File` objects to `StreamBridge.uploadDroppedFile`.
    - **Clipboard (`ShareUtils.kt`)**: `rememberCopyToClipboard()` and `rememberShareOrCopy()` write plain text via Compose `LocalClipboard` + `ClipEntry.withPlainText(...)` on desktop while preserving touch-only `navigator.share()` on mobile.

## 3. Key Features

### Authentication & Identity (Unified Strategy)
- **Shared Backend Logic**: All authentication and credential management (except Passkey verification) happens server-side via Cloud Functions (`changePassword`, `linkPasswordToAccount`, login/registration, and passkey verification).
- **Custom Token Pattern**: Upon successful validation (Password or Passkey), the backend returns a Firebase Custom Token. The client uses `signInWithCustomToken` to establish the Firebase session.
- **Bearer Auth Enforcement**: Authenticated endpoints attach `Authorization: Bearer <idToken>` (alongside `X-Firebase-AppCheck` when available), including Profile (`fetchUserProfile`, `updateUserProfile`), FCM (`registerFcmInstanceId`, `unRegisterFcmInstanceId`), Password management (`linkPasswordToAccount`, `changePassword`), RSVP (`addRsvpToEvent`, `cancelRsvp`), Passkeys (`generatePasskeyRegistrationOptions`, `verifyPasskeyRegistrationWithToken`, `getPasskeys`, `deletePasskey`, `renamePasskey`), Stream token (`generateStreamToken`), Moderation (`blockUser`, `unblockUser`, `flagUser`, `flagMessage`, `getBlockedUsers`), Wine Reviews, and `deleteAccount`.
- **Multi-Passkey Support** & **Auto Passkey Prompt** *(permanently enabled; legacy client flags retired)*:
    - Biometric/Hardware key login scoped to the production domain.
    - Users can register multiple passkeys across devices, view saved passkeys with platform-specific icons (`PasskeyInfo` via `GET /getPasskeys`), rename passkeys (`POST /renamePasskey`), and delete passkeys (`POST /deletePasskey`).
    - `PasskeyPromotionDialog` in `AppNavigation.kt` prompts authenticated password-only users (filtering out Android `" (Restore)"` credentials via `UserProfileData.nonRestorePasskeyCount == 0`) with `"Set Up Passkey"`, `"Not Now"` (UID-scoped 30-day cooldown), and `"Don't ask again"` (permanent per-UID opt-out), participating strictly at the lowest tier of the startup modal precedence chain: **`Onboarding > What's New > Event Promo > Passkey Prompt > Web Push`**.
- **4-Step Onboarding Wizard, Incomplete-Profile Gating & Interstitial Precedence (`OnboardingWizard.kt`, `OnboardingHelpers.kt`, `AppNavigation.kt`, `AuthPageViewModel.kt`)**:
    - **Standalone Full-Screen Route (`Route.Onboarding` / `#onboarding`)**: Replaces the legacy 7-step inline `ProfilePage` takeover with a 4-step wizard (`0: Essentials`, `1: Verify Email`, `2: About & Tastes`, `3: Profile Photo`), persistent `"Finish Later"` and `"Sign Out"` (with confirmation modal) actions, Smart Step Resume (`computeInitialStep`), dirty-edit protection (`hasPrefilledProfile`), UID-scoped `sessionStorage` reload resilience (`wdw_onboarding_draft_${uid}`) that omits bitmaps while preserving existing `profileImageUrl` and active resend cooldowns, and keyboard Enter/Escape progression.
    - **Email Verification State Machine & JWT Force-Refresh**: Step 1 hoists `document.visibilitychange` / `window.focus` (2 s debounced) listeners outside `AnimatedContent`, runs live `FirebaseBridge.reloadCurrentUser()` with `NetworkMonitor.onReconnect` recovery, auto-sends at most once per onboarding session when confirmed unverified with a 60–300 s resend cooldown (`Retry-After` header + `retryAfter` / `retryAfterMs` JSON parsing + `formatResendCooldown()` labels), polls every 8 s while visible using split `foregroundCheckJob`/`manualCheckJob`/`verificationSendJob` concurrency guards, handles `SendVerificationResult.AlreadyVerified` with a direct `fetchProfile` fallback, uses typed `fetchIdTokenTyped()` + single `forceRefresh = true` HTTP `401` retry (preventing forced logout on transient network errors or recoverable token expiry), requires `sent == "true"` / `alreadyVerified == "true"` on 2xx responses, executes `handleVerificationSessionRevoked()` under `withContext(NonCancellable)` with self-cancellation guards so IndexedDB PII purge + `FirebaseBridge.signOut()` always complete, and forces `FirebaseBridge.getIdToken(true)` whenever `emailVerified === true` is observed (ensuring `updateUserProfile`, `generateStreamToken`, and `addRsvpToEvent` immediately receive a fresh verified JWT).
    - **Safe Profile Wire Contract**: `UpdateUserProfileRequest` (`UpdateUserProfileRequestSerializer`) emits explicit JSON `null` for all 9 editable/clearable fields, emits `removeProfileImage: true` only when removing an avatar, and never serializes server-owned fields (`isVerified`, `isMember`, `hasPassword`, `hasPasskey`, `passkeyCount`, `passkeys`). `ProfilePage` runs deduplicated `visibilitychange` + `window.focus` verification sync (mapping `SESSION_REVOKED` cleanly), enforces `NetworkMonitor.isOnline` + resend cooldowns + `sessionEpoch` guards on typed `SendVerificationResult` outcomes (`Sent`, `AlreadyVerified`, `RateLimited`, `SessionRevoked`, `Error`), preserves non-US international phone numbers untouched unless edited, splits tags on commas/newlines (`parseCommaSeparatedTags`), and supports self-graduation (`computeOnboardingComplete`).
    - **Incomplete-Profile Gating & Recovery**: `AppNavigation` renders a WCAG AA `OnboardingBanner` (`wdwBannerFill`) after `"Finish Later"`; `EventsPage` (`EventCard` & `EventDetailPopup`) shows `"Complete Profile to Register"` and handles `403 profile_incomplete` with an actionable `"Complete Profile"` notice; `MessagingScreen` renders a single deduplicated scrollable `ProfileIncompleteChatOverlay` for both pre-connect gating and mid-session/background `tokenProvider` `403 profile_incomplete` (strict CP-2 matching that rejects empty 403s and App Check errors), auto-reconnecting immediately upon profile graduation; Vino Bot RSVP `403 profile_incomplete` surfaces an actionable `"Complete Profile"` dialog.
    - **Auth Validation & Hygiene (`LoginPage.kt`, `OtherSignInOptionsScreen.kt`, `WdwTextFields.kt`)**: Enforces `isValidEmailFormat` + `normalizeAuthEmail` (trim + lowercase), 8-character live password requirement + confirm-password match on Sign Up, transient `remember { TextFieldState() }` for passwords (never persisted via `rememberSaveable`), transient `visibilityResetKey` password eye toggle, disabled inputs/toggles during in-flight requests, and hardened Forgot Password dialog with uniform anti-enumeration confirmation copy.
    - **UID-Scoped Interstitial Precedence**: Authenticated `What's New` (`wdw_whats_new_seen_version_${uid}`) uses monotonic SemVer `>=`, suppresses fresh installs immediately upon onboarding completion, and blocks behind unresolved/incomplete profiles or active `EventPromo` (while preserving public `sessionStorage`-scoped promos for logged-out web visitors). `EventPromoDialog` computes urgency in each event's IANA timezone and scopes dismissals by UID (`wdw_event_promo_seen_${uid}_${eventId}`). Web Push permission is never requested eagerly on login — users opt in from Chat/Settings.
- **Device Tracking**: `fetchUserProfile` (`UserProfileRequest`) and `generateStreamToken` send explicit `{ platform: "web", appVersion: BuildConfig.VERSION }` metadata, and web FCM devices are registered via `registerFcmInstanceId` whenever notification permission is already granted or enabled from Chat (no uninvited browser permission prompts).
- **Credential Management**: The web client offers a dynamic "Settings/Profile" UI that adapts based on user capabilities (e.g., "Add Passkey", passkey list management, password linking for passkey-only accounts, and password change when a password exists).
- **Password Support**: Standard email/password login, registration, and management via Ktor API calls.

### Firebase Cloud Messaging (Web Push)
- **Service Worker**: `firebase-messaging-sw.js` handles background notifications when the app tab is closed.
- **Foreground Notifications**: `onMessage` handler in `firebase-bridge.js` displays browser notifications with a two-tone audio chime when the tab is open.
- **Permission Flow**: Web Push notification permission is never requested eagerly on login (preserving browser user-gesture best practices and modal precedence); users opt in explicitly from Bubbly Chat or Settings, while previously granted sessions auto-register silently on chat connect.
- **Token Registration**: FCM tokens are fetched and registered with both the backend (for event/community notifications) and Stream Chat (for chat push notifications via `addDevice`).
- **Stream Push Integration**: Stream Chat push integration delivers chat push notifications via FCM when users are offline.
- **Cleanup**: Tokens are automatically unregistered from the backend upon logout.

### Content Modules
- **Event Management & RSVP**: List view with server-first RSVP submission (`addRsvpToEvent` returning `ApiResult<Unit>` with `Authorization: Bearer <idToken>`) and **RSVP Cancellation** (`cancelRsvp` with Bearer auth, permanently enabled on both upcoming RSVP'd `EventCard` items and `EventDetailPopup` modals) for authenticated users, featuring strict admin-side validation, `rsvpDeadline` enforcement, chronological descending default sorts, and native `HtmlElementView` `<video>` playback in event galleries (`KmpVideoPlayer`).
- **Content Sharing & Deep Linking**: All major content types (Events, Wines, Members, Blog, Podcasts) support sharing via `ShareUtils.kt`:
    - **Share URLs**: Path-based format (`/share/event/123`) routed through the `serveOgPreview` Cloud Function, which responds with **HTTP `200` HTML** containing dynamic Open Graph / Twitter Card meta tags plus a `<meta http-equiv="refresh">` redirect to the SPA hash deep link (`/#events?eventId=123`). Returning `200` HTML with meta-refresh works reliably across both social link crawlers and real browsers.
    - **Desktop**: Copies bare URL to clipboard via Compose `LocalClipboard` (`ClipEntry.withPlainText` via `rememberShareOrCopy()`). Native `navigator.share()` is restricted to mobile devices (touch + narrow viewport) to avoid macOS share sheet UX issues.
    - **Deep-link resolution**: `AppNavigation` captures `window.location.hash` synchronously at composition time (before any `LaunchedEffect` can strip query params), parses `eventId`/`wineId`/`memberId`/`postId`/`podcastId`, and sets `pending*Id` StateFlows on the respective ViewModels. Each page's `LaunchedEffect` watches both the data list and the pending ID, auto-selecting the matching item once data arrives, and clears stale query params via section-guarded `replaceState` on dispose.
    - **QR Codes**: `QrCodeDialog.kt` generates branded QR codes (orange dots, pre-fetched WDW logo data URI with offline fallback, bounded render timeout, dark background) via the self-hosted `/vendor/qr-code-styling-1.9.2.min.js` bundle.
    - **Calendar Integration & Per-Event Timezone**: `Event.timezone` (`String? = null`, backward compatible when omitted) carries an optional IANA timezone identifier resolved via `CalendarUtils.resolveTimezone()` (validated through browser `Intl.DateTimeFormat`, falling back to `"America/New_York"`). `CalendarUtils.kt` generates Google Calendar links with URL-encoded `&ctz=<resolvedTz>` and RFC 5545 `.ics` downloads (CRLF line endings, `UID`, `DTSTAMP`, midnight rollover for ≥ 10 PM events, exclusive `+1 day` all-day `DTEND`) that retain `VTIMEZONE` + `TZID=America/New_York` for Eastern events and compute DST-accurate UTC timestamps (`YYYYMMDDTHHMMSSZ`) via a two-pass `Intl.DateTimeFormat` (`hourCycle: "h23"`) offset solver for any other IANA timezone (without needing hardcoded `VTIMEZONE` tables). `CalendarUtils.formatEventDisplayTime()` appends the short timezone abbreviation (e.g. `PDT`, `CST`) only for non-Eastern events in `EventsPage` and `HomePage` so standard Atlanta event visuals remain uncluttered, and `CalendarUtils.todayInTimezone()` keeps upcoming/past classification consistent with each event's own timezone.
    - **Member sharing**: Gated behind authentication — share button only visible to logged-in users.
- **Member Directory & Spotlight**: Directory of community members, highlighting a carousel of spotlighted members fetched from the read-only `getMemberSpotlight` endpoint. Supports multiple simultaneous spotlights — when two or more members are spotlighted, all are shown in an auto-scrolling carousel with dot indicators.
    - **Contact Info Gating**: Email, phone, and birthday fields are gated behind confirmed membership status (`userProfileData?.isMember == true && LoginUIState.Authenticated`). Non-members see an italic placeholder: "Contact details visible to members only". Name, role, profession, company, interests, and wines remain public.
    - **`MemberAvatar` Composable** (`MembersPage.kt`): Reusable avatar with initials loading/error fallback. Uses a Coil 3 `ImageRequest` capped at `Size(320, 320)` (`Scale.FILL`) with a shared `memoryCacheKey("$imageUrl#avatar320")` so `MemberCard` (80dp), `MemberDetailPane` (160dp), and chat @mention rows (28dp) share the same decoded bitmap in memory with zero network re-fetches on selection; full-photo zoom uses a separate `Size(1200, 1200)` request. Renders a `CircleShape` initials badge (`WdwOrange` translucent background, font at 35% diameter) underneath while loading or on missing/failed URLs. Similarly, `EventsPage` cards cap decode size (`Size(800, 450)`) and render `Res.drawable.placeholder` while loading or when `imageUrl` is blank.
    - **Emeritus Section**: Members with `isEmeritus: true` (set via admin CRUD) are partitioned into a dedicated "Emeritus" section at the bottom of the Members page, after Guests. Emeritus members are separated from their regular membership type (Leader/Member/Guest). Cards use the same visual style with a `🎖 Emeritus` badge (WdwOrange accent on translucent background). The section is only rendered if emeritus members exist. Model: `Member.kt` includes `val isEmeritus: Boolean = false` (defaults to false for backward compatibility). Logic: `MembersPageViewModel.loadMembers()` checks `isEmeritus` before `memberType`.
- **Blog Engine**: A rich-text publishing system where content is served from Firebase as structured JSON `ContentBlock` arrays (including `paragraph`, `heading`, `image`, `quote`, `list`, `divider`, `code`, and forward-compatible `Unknown` fallback), rather than raw HTML, permitting lazy block-by-block Compose UI rendering (`LazyListScope.blogContentBlocks`) across platforms. Startup loads compact post summaries via `getInitialData?platform=web&compact=1`, and opening an article fetches the full `content` blocks on demand via `getBlogPost` (cached in IndexedDB).
    - **On-Demand Blog TL;DR Summarizer**: When a blog post body is loaded, a collapsed `"✨ TL;DR"` pill appears below the author line without firing an eager LLM request. Clicking the pill extracts the post's text blocks and calls `aiInfer` (`task: "summarize"`), showing a 3-line shimmer skeleton while generating and caching the 3-bullet summary in memory and IndexedDB.
- **Wine Catalog & Ratings**: A catalog of featured wines with aggregated ratings and user reviews.
    - **Review System**: Authenticated users can leave 1-5 star ratings and written reviews (max 500 chars). The system pins the logged-in user's own review to the top, allowing for edits and deletions.
    - **Soft-Delete Moderation**: Admins can remove inappropriate reviews. Instead of hard deletion, removed reviews are flagged (`flagged: true`) and hidden from the public feed. The original author still sees their review but with editing disabled and a red warning banner containing a `moderationNote` from the admin.
    - **User Flagging**: Community members can flag inappropriate reviews for moderation review; duplicate reports from the same user are prevented server-side.
    - **Vino Wine Recommendations** (`recommendWines` Cloud Function): On The Cellar page, a collapsed "✨ Vino's Picks" pill is silently auto-fetched on login via `LaunchedEffect`. Expands to compact `surfaceVariant` cards with WdwOrange left accent, capped at `widthIn(max=500dp)`. **Zero-signal guard**: returns empty if the user has no wine reviews *and* no attended events — prevents hallucinated preferences for new members.

### Messaging (Real-time Chat)
- **Stream Chat Integration**: Real-time communication for members via Stream Chat SDK.
- **Token Infrastructure**: Secure authentication using a dedicated `generateStreamToken` Cloud Function that verifies Firebase ID tokens, receives `{ platform: "web", appVersion: BuildConfig.VERSION }`, and returns `{ token, isTestUser }`. Profile image URLs are sanitized before being passed to Stream to filter out CORS-unfriendly sources (e.g., Google's default avatar `google.com/images/branding/`).
- **Tiered Channel Access & Test/Prod Isolation (`isTestUser`)**: Channel membership is assigned server-side by `generateStreamToken` based on membership tier and test-user status. `StreamBridge.joinCommunityChannel` gates strictly on `client.user.isTestUser` (preventing cross-environment channel watching or 403 errors), and `searchUsers`/`queryAllUsers` isolate test users from production users.
- **Logout Disconnect**: Every logout / sign-out path disconnects Stream Chat (`StreamBridge.disconnectUser()`) and resets `MessagingViewModel` singleton state (channels, messages, unread counts, and active listeners) so subsequent logins never inherit stale sessions.
- **Smart Chat Timestamps & `@all` Mentions**:
  - **`chatTimestamps` flag**: Enables smart contextual timestamps in both the main message feed and thread replies.
  - **`mentionAll` flag**: Synced to `StreamBridge.mentionAllEnabled` in `AppNavigation.kt`, enabling `@all` autocomplete and broadcast mention extraction in community channels.
- **Role-Aware Moderation Controls**: Server-synced Stream roles control access to channel moderation actions on the client.
- **JS Bridge (Web)**: Leverages the established JS interop pattern to maintain a lightweight Wasm bundle while utilizing the full Stream Browser SDK.
- **Bot-Aware DM Detection**: The `_mapChannelData` function in `stream-bridge.js` uses a bot-filtered member count (`_botUserIds: ['vino-bot']`) to correctly identify DMs. A channel is classified as a DM when it has no explicit name AND either `allMembers.length === 2` (user+human or user+bot) OR `humanMembers.length === 2` (human DM where a bot was added later). For the "other user" display (name, avatar, online), it prefers a human member and falls back to the bot.
- **Image & Media URL Sanitization**: `_isSafeHttpsUrl()` and `_sanitizeImageUrl()` in `stream-bridge.js` plus `isSafeChatHttpsUrl()` / `extractSafeHttpsHost()` in `WdwChatModels.kt` enforce strict `https://`-only URLs (`<= 2048` chars, valid host, rejecting `http:`, `javascript:`, `data:`, `blob:`, `file:`, `tel:`, `@` userinfo, `\`, `..`, loopback/localhost, control/BiDi chars, and CORS-unfriendly Google default avatars) across all chat avatars, bubbles, links, shared cards, voice notes, and CSP-aware Lightbox downloads. Raster image uploads also block `image/svg+xml` with orphan-upload cleanup on batch failure.
- **Cross-Platform Bubbly Chat Wire Parity (`composables/chat/`)**: Full wire & UX parity with Android (`afdc372`) and iOS (`f048f49`), coordinated through `LocalChatParity` and isolated per-feature host composables (`VoiceNoteBubbleHost`, `PollCardHost`, `VoiceRecorderBarHost`, `ChannelDraftPreviewHost`, `ChatShortcutsRegistrationHost`) in `MessagingScreen.kt` so 100ms audio/recording tickers and draft typing never recompose unrelated messages or sidebar items:
  - **Canonical 17-Key Reaction Codec (`WdwReactionCodec.kt`)**: Locked 17 send keys (6 quick bar `👍❤️😂🔥🎉🥂` with `cheers` → `🥂`, plus 11 extended), idempotent `resolveCanonicalSendKey`, `\uFE0F`-stripped lookup, 28 WDW/legacy decode aliases (`wine_glass`, `dislike`, `-1`, `+1`, `angry`, `clinking_glasses`, etc.) + 158+ packed Stream Android shortcodes, true Unicode scalar `emoji_<hex>` encoding (`<= 30` chars, ZWJ-safe truncation, rejecting pure-ASCII/BiDi/control/signed-hex) & strict `_`/`-` decoding, `resolveKnownDisplayEmoji` preventing unknown-key collisions with `"sparkles"`, `kotlinx.serialization` reaction parsing, and alias-aware own-reaction toggling (`matchingOwnReactionType`) + display merging (`mergeDisplayReactions`). Double-clicking any synced non-deleted non-poll bubble (observed non-consumingly on `PointerEventPass.Initial` via `wdwObserveDoubleClick`) triggers a quick `🥂` (`cheers`) toggle without breaking `SelectionContainer` text selection, links, or poll inputs.
  - **Shared Cellar Wine (`wdw_wine`) & Gathering (`wdw_event`) Cards (`WdwSharedCards.kt`, `WdwShareCardPickerModal.kt`)**: Interactive bubble cards (WCAG 2.1 AA contrast across dark/light themes) rendered in both the main feed and `ThreadPanel` with resilient `name` → `title` → `fallback` parsing, string/numeric ID & rating normalization, 1-tap deep-link navigation (`setPendingWineId`/`setPendingEventId`), and a `WdwModalDialog` picker (`The Cellar` | `Gatherings` tabs, cold-start & reconnect catalog hydration, online guard, strict `wdw_wine`/`wdw_event` allowlist without `title_link`/`og_scrape_url`, preserves active composer draft/thread/quote).
  - **Native Stream Voice Notes (`WdwVoiceNote.kt`)**: Single-active `HTMLAudioElement` playback (isolated via `VoiceNoteBubbleHost`) of incoming Android `.aac` and iOS `.m4a` voice recordings with interactive 20-bar scrubbing waveform (`pendingSeekFraction` + `durationHint` for WebM `Infinity`-duration seeking), `1×`/`1.5×`/`2×` speed toggle, and `MediaRecorder` + `AnalyserNode` recording (prefers `audio/mp4` `mp4a.40.2` `.m4a` for iOS `AVAudioPlayer` compatibility with `audio/webm` Opus fallback + inline compatibility note, monotonic `_recorderGeneration` cancelling leaked mic tracks if aborted during `getUserMedia`, 180s cap, `>= 0.4s` minimum duration, scoped `recordingInThread` so only the active composer shows the recorder bar, automatic audio/mic cleanup on tab leave and sign-out).
  - **Native Stream Live Polls (`WdwPollCard.kt`, `WdwCreatePollModal.kt`)**: Interactive poll cards (isolated via `PollCardHost`) in main feed & `ThreadPanel` with GPU `drawBehind` animated vote bars, Stream SDK v9 `_pollSnapshots` cache-desync protection, per-poll sequence cancellation, authoritative `ownVotes`, `maxVotesAllowed` & `canVote` enforcement, user-suggested options & poll comments (with `FocusRequester` auto-focus, `BasicTextField(decorator)` pills, Cancel/`Enter`/length caps), 2-step creator `"Confirm Close"` guard, live `poll.*` event updates, `"send-poll"` / `"create-poll"` capability gating, automatic `client.deletePoll(pollId)` orphan cleanup when `channel.sendMessage` rejects, and a `WdwModalDialog` creator (2–10 stable-ID option rows with click-to-focus pills and `+ Add option` auto-focus, toggles, inline error banner, mid-history live-tail return).
  - **Curated Wine & Cheers Emoji Picker (`WdwEmojiCatalog.kt`)**: Pure-Kotlin 6 WDW categories + persisted UID-scoped MRU 24 recents (cleared on logout) + keyword search + selection-range-aware insertion & parity-safe grapheme backspace (`deleteLastGrapheme`), shared by both the composer emoji toggle and message reaction `+` popover.
  - **Channel Info Modal, Pinned Banner, Search & Mid-History Jump (`WdwChannelInfoModal.kt`, `WdwQuickSwitcherModal.kt`)**: 3-tab `WdwChannelInfoModal` (Mute/Unmute toggle with optimistic `client.mutedChannels` sync & `notification.channel_mutes_updated`, online-first Members excluding `vino-bot` from counts with staged profile modal transition, newest-first 3-col Shared Media grid with blocked-user filtering, and server-sorted `pinned_at`-desc Pinned Messages tab); sticky `WdwPinnedMessageBanner` (exact `_pinnedIdsByChannel` delta tracking, `pin-message` capability guard); Conversations vs. Messages cross-channel search (`client.search` scoped by `members.$in` without Stream-restricted `$ne`, read-only `_findActiveChannel`, and client-side community, `isTestUser`, `deleted-user-*` & blocked-DM isolation) + `id_around` (`channel.query(..., 'new')` + `_jumpedChannels` tracking) Jump-to-Message (main feed & `ThreadPanel` replies) + 2.2s highlight pulse + `hasMoreNewerMessages` `"Jump to Latest"` recovery; quoted-reply tap-to-jump; overlapping read-receipt avatar stack (`WdwReadReceiptAvatarStack`); `channel.reads` `WdwUnreadDivider` with chained fallback; consecutive sender grouping; isolated reactive `"Draft: ..."` sidebar previews; compact composer `+` overflow menu for mobile/threads; and multi-photo mosaic (`1`/`2`/`3`/`2×2 +N`) + top-layer `Dialog` `WdwMultiPhotoLightboxModal` (`←`/`→`, counter, clamped zoom/pan, per-photo metadata, CSP-safe HTTPS download).
  - **Chat Keyboard Shortcuts (`KeyboardNavigation.kt`)**: Capture-phase DOM shortcuts when on Messaging (ignoring IME composition & key-repeat, gated synchronously on `TabScrollBlocker.isModalBlocked` and all chat dialogs): `⌘K`/`Ctrl+K` Quick Channel Switcher (`WdwQuickSwitcherModal` with unified Vino + channel arrow-key navigation), `⌘N`/`Ctrl+N` (PWA) & browser/macOS-safe `Alt+Shift+N` (`KeyN`) New DM modal, `⌘F`/`Ctrl+F` In-Chat Search, LIFO `Escape` for recording/pickers/edit/compact threads, and `↑` on empty composer to quick-edit the last own non-poll message (with pre-edit draft backup & Cancel lock while saving). All shortcuts documented in `KeyboardShortcutsDialog`.
- **Inline Replies**: Users can drag/swipe a message right (or tap Reply) to reply to specific messages; the reply bubble shows a clickable quoted preview of the parent message with an accent border that jumps directly to the quoted message. A stylized, elevated reply banner appears above the input when composing.
- **Message Editing**: Users can edit their own messages via the ✏️ button or `↑` on an empty composer. Input switches to edit mode with pre-filled text, a blue "Editing message" banner, pre-edit draft restoration on Cancel (Cancel locked while saving), and a ✓ Save action using Stream's `updateMessage()` API.
- **Scroll-to-Bottom / Jump-to-Latest FAB**: A floating circular button with ↓ arrow and orange unread badge appears when scrolled up (or displays a `"Jump to latest"` pill when viewing jumped mid-history via `hasMoreNewerMessages`, calling `loadLatestMessages()` to restore the live tail). Smart auto-scroll only scrolls on new messages when already at the bottom.
- **Date Separators**: Centered pill-shaped date labels ("Today", "Yesterday", or "Mar 12, 2026") appear between messages from different dates.
- **Online Presence Indicators**: Green dots on message avatars and DM channel list avatars show when users are currently online, updated live via `presence: true` and `user.presence.changed` / `channel.updated` events.
- **Thread View**: Clicking the reply count on a message opens a right-side panel showing the parent message preview (including shared cards, voice notes, polls, and photo mosaics) and all threaded replies. Uses Stream's `getReplies()` and `sendMessage()` with `parent_id`.
- **File & Multi-Photo Attachments**: Users can attach up to 6 photos at once (sent via `sendImageMessages` and rendered as a `WdwPhotoMosaicGrid`) or any file type (PDF, docs, spreadsheets, etc.) via FileKit or scoped `Modifier.dragAndDropTarget`, rendered as color-coded downloadable cards.
- **GIF Search**: A "GIF" button in the message input opens a 3-column grid search panel powered by the Tenor GIF API. Users search for GIFs and click to send them as image attachments via `sendGiphyMessage()`. GIFs display with a "GIF ▶" badge and open in `WdwMultiPhotoLightboxModal` on click.
- **Link Preview Polish**: URL attachments are rendered as styled OG cards with a blue accent bar on the left, extracted domain name with 🔗 icon, 140dp OG image, bold title, muted description, and a max width of 300dp (strict `https://`-only).
- **Vino AI Context Menu**: Right-clicking selected or drafted text in the chat composer offers custom Vino AI rewrite actions (`✨ Improve with Vino`, `🍷 Add Wine Flair`) via `Modifier.appendTextContextMenuComponents`.
- **User Profile Popover**: Clicking a user's avatar in the message list or Channel Info Members tab opens a `UserProfilePopover` dialog with member details via `LocalMembers` CompositionLocal.
- **Message Forwarding**: A ↪️ button in the message action row opens a dialog with a searchable list of channels. Selecting a channel forwards the message text with a "↪️ Forwarded:" prefix.
- **Message Caching & Stream Efficiency**: Channels and the last 30 messages per channel are persisted per-user in IndexedDB under sanitized Stream user IDs (cleared on logout) and cached in memory. `stream-bridge.js` tracks a per-session `_fullHistoryLoaded` `Set` so the first `getMessages()` per channel hydrates 50 messages once while subsequent refreshes read `channel.state.messages`, forwards `connection.recovered` and `channel.truncated` events for reconnect/truncate recovery, supports `forceRefresh` in `getChannelMembers()` (`queryMembers` on Channel Info open), uses `channel.getPinnedMessages({ limit: 50 })`, guards `channel.watch()` with `if (!channel.initialized)`, and deduplicates `onMessageNew` listeners. `MessagingViewModel` skips `joinCommunityChannel()` only when the user's expected community channel (`isTestUser`-matched) is already present, calls `markRead()` only when `unreadCount > 0`, debounces New Chat user search (250ms + session cache guarded against empty/disconnected poisoning), auto-reconnects via `NetworkMonitor.onReconnect`, and shares a 60s `ApiResult`-backed `blockedUsers` `StateFlow` in `AppRepository` (session-generation-guarded and observed by both Chat and Settings).
- **Draggable Split Pane**: The channel list / chat area split is user-resizable via a draggable divider (20%-50% range).
- **Mobile Responsive**: On compact screens, the channel sidebar and chat area toggle between full-width views with a back button. Padding and elevation are reduced on mobile for maximum usable space.
- **UI & Interaction Polish**:
    - **Enter-to-send**: Users can press Enter to send messages, and Shift+Enter to insert newlines.
    - **Deleted User Channels**: DM channels where the other participant's account was deleted display "Deleted User" instead of the raw `deleted-user-*` ID. Detection is in `_mapChannelData` in `stream-bridge.js`.
    - **Delete DM Conversations**: Users can remove DM channels from their sidebar. A 🗑️ trash icon appears on hover (desktop) with a dropdown confirmation menu. Uses Stream's `channel.hide()` API — the channel will reappear if the other user sends a new message. Callback chain: `MessagingScreen` → `ChatLayout` → `ChannelSidebar` → `ChannelItem(onDelete)`. Community channels are not deletable (no `onDelete` callback passed).
    - **Conversation List**: Elevated channel cards with subtle gradients and active-state accent bars provide a modern two-pane chatting experience.
- **User Moderation (Block & Flag)**:
    - **Block/Unblock**: Accessible from the `UserProfilePopover` (click any avatar). Blocks are persisted server-side and synced to Stream Chat. Blocked users' messages are filtered client-side via a derived `messages` flow that combines the raw message list with the blocked user IDs.
    - **Blocked Conversations**: DM channels with blocked users appear in a collapsed "BLOCKED (N)" section at the bottom of the channel list. Clicking a blocked conversation shows an unblock confirmation dialog instead of loading the chat.
    - **Blocked Users Management**: A settings gear icon (⚙️) in the chat header opens a `ChatSettingsDialog` showing blocked users with avatars and unblock buttons. Profiles are fetched via `queryUsersByIds` on the Stream JS bridge.
    - **Report**: Users can report accounts or individual messages via backend Cloud Functions (`flagUser`, `flagMessage`) using category-based reporting (Spam, Harassment, Inappropriate, Other) with an optional text reason. Duplicate reports (`409`) and rate-limited requests (`429`) are enforced server-side and surfaced cleanly to the user.
    - **Moderation Feedback**: All moderation actions (block, unblock, flag user, flag message) show a toast notification at the bottom of the chat area — green for success, red for errors. Auto-dismisses after 3 seconds.
    - **Report Dialog State**: The `ReportUserDialog` state is managed via `MessagingViewModel.reportDialogTarget` (not local `remember`) so it survives layout changes (e.g., window resize between desktop and compact modes).
    - **Self-protection**: Users cannot block or report themselves; the buttons are hidden on the user's own profile popover.
    - **Cross-platform**: Blocked list syncs server-side across platforms; blocking on web also takes effect on mobile clients and vice versa.
- **Account Deletion (Play Store Compliance)**:
    - Users can permanently delete their account from the **Settings page** "Danger Zone" section.
    - Requires typing "DELETE MY ACCOUNT" as a confirmation phrase.
    - Backend `deleteAccount` Cloud Function permanently deletes the account and cleans up associated user data.
    - On success, the client signs out via `FirebaseBridge.signOut()`.
- **Vino AI Bot** (`vino-bot`):
    - **Identity**: Vino is the WDW community AI sommelier — professional but approachable personality, wine-knowledgeable with a warm tone.
    - **Three-Tier Hybrid AI Architecture**:
        - **Tier 1 (On-Device)**: Chrome Built-in AI (`LanguageModel` / `LanguageDetector` / `Translator`, with legacy fallback) for smart replies, message rewriting, and translation when locally available. Zero latency, private.
        - **Tier 2 (Server Lightweight)**: `aiInfer` Cloud Function fallback for browsers without on-device AI support (Safari, Firefox, iOS) and Blog TL;DR summaries.
        - **Tier 3 (Server Conversational)**: `chatWithBot` and `summarizeThread` Cloud Functions for Vino Q&A and thread catch-up features.
    - **Bot Q&A**: Users mention `@Vino` or `@bot` in community channels, or message Vino directly in a DM; `chatWithBot` processes the message server-side and posts Vino's reply back to the channel. Rate-limited server-side (HTTP `429`) plus a 3-second client-side cooldown (rapid-fire sends show a toast: "Give Vino a moment to think... 🍷"). Temporary AI provider quota errors (`503`) surface a friendly retry prompt.
    - **Vino Auto-Response Rules**:
        - **Vino DM**: Every message auto-triggers Vino — no @mention needed. Responses are flat (no threading), `parentMessageId = null`.
        - **Community channels**: Requires explicit `@Vino` mention. Vino replies as a top-level message so all members see it.
        - **Thread continuation**: Once Vino is engaged in a thread, subsequent replies auto-trigger Vino if: (a) the thread parent was a Vino message, OR (b) Vino was the last to reply. If another human replies and breaks the chain, Vino goes silent until explicitly @mentioned again.
        - **Attachment / blank-text guard**: Blank-text attachments (GIFs, photos, shared cards, voice notes, polls) do not auto-trigger Vino unless explicit non-blank text is present.
    - **Per-Channel AI Isolation**: `_lastVinoTopicByChannel` scopes detected smart-reply topics per channel, `clearVinoChat(channelId)` scopes card/action/draft cleanup strictly to the cleared channel's message IDs (never wiping other channels), and Vino arrival matching reacts exclusively to live `message.new` events (ignoring pagination and `id_around` jumps).
    - **Vino Cards**: `chatWithBot` returns an optional `cards` array alongside the text reply:
        - `EventCard`: `{ type, name, date, time, location, description }`
        - `WineCard`: `{ type, name, year, wine_type, region }`
        - The client renders them as inline rich cards below the Vino message bubble.
        - **Per-message persistence**: Cards are stored in `_vinoCardsByMessageId: Map<String, List<VinoCard>>` keyed by Vino message ID. Each Vino reply permanently owns its cards for the session — they don’t disappear when new messages arrive.
        - **View Details**: Each card has a "View Details →" pill button that navigates to the Wine Cellar or Gatherings page.
        - **Type-specific accents**: Wine cards use a terracotta accent (`#E07B5F`); event cards use purple (`#9C6ADE`).
    - **Domain-Aware Smart Replies**: `chatWithBot` returns `detectedTopic` in the response. The client stores it in `_lastVinoTopic` and injects it into the smart reply context so suggestions stay on-topic (wine-focused after wine Qs, event-focused after event Qs).
    - **Clear Chat**: A 🗑️ trash icon in the Vino DM header lets users wipe the conversation. Triggers Stream’s channel truncation and clears `_messages`, `_vinoCardsByMessageId`, and `_pendingVinoCards` client-side. Guarded by a confirmation `AlertDialog`.
    - **JS Bridge**: `ai-bridge.js` (`window.wdwAiBridge`, tracked in git) with `AiBridge.kt` Kotlin external declarations.
    - **Beyond-Chat AI Integrations**:
        - **`recommendWines`**: Personalized wine recommendations displayed in the collapsible "✨ Vino's Picks" pill on The Cellar page (returns empty when the user has no review or event history).
        - **`aiInfer` (summarize task)**: Called on demand for Blog TL;DR summaries (`{ text, maxBullets }`).
    - **UI Treatment**: Vino bot messages are visually distinct from regular messages:
        - Purple gradient background with gradient border instead of the standard `surfaceVariant`.
        - "🤖 Vino `[AI]`" label with purple accent instead of plain username.
        - Purple-ringed avatar with gradient border (2dp `linearGradient`).
        - Profile popover disabled on bot avatar (non-clickable).
        - "Vino is thinking..." indicator with purple spinner appears in all channel types while waiting for bot response.
        - `@Vino` autocomplete: typing `@` or `@v` shows a suggestion chip ("🤖 @Vino — Ask the AI sommelier") above the input; clicking completes to `@Vino `.
    - **@mention autocomplete** (`MentionSuggestionPopup`): Typing `@` in any chat input shows a filtered popup of all channel members + Vino bot. Members are sourced from `LocalMembers` CompositionLocal. Each row shows `MemberAvatar` (28dp) + name. Clicking or pressing **Enter** selects the top suggestion and inserts `@Name ` into the text field. The popup auto-filters as the user types after `@`.

### Settings Page (`SettingsPage.kt`)
A dedicated **Settings** page accessible via a button on the Profile page (navigates to `Route.Settings`).

- **Layout**: Sidebar + detail pane on wide screens (GitHub/Google settings pattern), stacked cards on compact. Categories: **Notifications**, **Security**, **Privacy & Moderation**, and **Danger Zone** (all permanently visible).
- **Notifications Section** (`SettingsCategory.NOTIFICATIONS`): Per-category toggles backed by `UserProfileData.notificationPreferences` (`eventReminders`, `chatMessages`, `communityUpdates`, `rsvpConfirmations`, `marketing`), persisted via `updateUserProfile`.
- **Security Section**: Shows password status with ✓/✗ indicators and full multi-passkey management (permanently enabled, up to 8 passkeys with platform icons `WdwIcons.PhoneAndroid`, `PhoneIphone`, `Computer`, `Key`, inline rename, and delete). Actions: Change Password, Link Password (passkey-only users), Add / Add Another Passkey.
- **Privacy & Moderation Section**: Displays blocked users with count badge, initial-letter avatar fallback, and per-user Unblock button with confirmation dialog. Loading states during async operations.
- **Danger Zone Section**: Account deletion with typed confirmation (moved from Profile page).
- **Email Verification**: Sends branded 2026 WDW editorial verification emails via the authenticated `POST /sendEmailVerification` endpoint (`Authorization: Bearer <idToken>` + App Check, returning structured `SendVerificationResult`: `Sent`, `AlreadyVerified`, `RateLimited`, `SessionRevoked`, `Error`), while preserving live `FirebaseBridge.reloadCurrentUser()`, CP-1 `getIdToken(true)` JWT force-refresh, 8-second foreground polling, and `wdw-verify.web.app` opener `postMessage` detection.

### Profile Picture UX
Enhanced profile picture management in `ProfilePage.kt`:

- **Action Sheet**: When editing and a photo exists, clicking the avatar shows a menu: View Photo, Re-crop Photo, Choose New Photo, Remove Photo. When no photo exists, tap goes directly to file picker.
- **Image Cropping** (`ImageCropperDialog.kt`): Pure-Compose cropper with circle mask overlay, drag-to-pan, scroll-to-zoom. Produces a 512×512px cropped bitmap.
- **Full-Screen Viewer**: Dialog preview of current profile photo at full resolution.
- **Remove Photo**: Clears both `profileImageBitmap` and `profileImageUrl` and sets explicit opt-in `removeProfileImage = true` on `UserProfileData` (matching `updateUserProfile` & `ContractSerializationTest.kt`), since omitting `profileImageUrl` never clears an existing avatar.
- **Upload Optimisation**: Profile images are serialized as JPEG (quality 80) on the client and optimized server-side into cached WebP avatars. The `fetchUserProfile` response no longer returns `profileImageBitmap` (always null; the field is client-local only).

### Profile Data Integrity
- `ProfileEditSection` now carries `eventRsvps`, `blockedEmails`, and `profileImageUrl` through when constructing `updatedProfile`, preventing silent field drops on save.
- Empty `phone` and `aboutMe` fields send `null` instead of `""` to avoid server-side fallback issues.

### What's New & Event Promo Interstitials
Server-driven launch modals delivered through `getInitialData?platform=web` and coordinated via a strict priority chain in `AppNavigation.kt`: **`WhatsNew > Passkey Promotion > Event Promo`** (at most one modal appears per session).

#### What's New (`WhatsNewDialog.kt`)
- **Data Flow**: `getInitialData?platform=web` returns `whatsNew: { version, title, items[] }` (or `null`). Deserialized into `WhatsNew` / `WhatsNewItem` models. Stored in `AppRepository._whatsNew` StateFlow.
- **Gating**: Two conditions: (1) `featureFlags.whatsNew == true`, (2) `whatsNew != null && items.isNotEmpty() && localStorage seen version != whatsNew.version`.
- **Dialog**: `WhatsNewDialog.kt` — Material3 `BasicAlertDialog` with sparkle header, title, scrollable items list (emoji + title + description), and "Got it!" dismiss button. AccentOrange theme.
- **Seen Tracking**: `localStorage` key `wdw_whats_new_seen_version`. Written on both button dismiss and backdrop dismiss. Once marked, dialog won't re-show until the server version changes.
- **No version guard needed**: Unlike mobile, web always serves the latest deployed code, so the version in `whatsNew` always matches.

#### Event Promo (`EventPromoDialog.kt`)
- **Data Flow**: `getInitialData?platform=web` returns nullable `eventPromo: EventPromo` (`eventId`, `heroImageUrl`, `tagline`, `ctaText`, `promoEndDate`, `eventName`, `eventDate`, `eventLocation`, `eventImageUrl`). Stored in `AppRepository.eventPromo` StateFlow.
- **Gating**: Requires `featureFlags.eventPromo == true`, non-expired `promoEndDate`, user has not already RSVP'd to `eventId`, and no higher-priority modal (`WhatsNew` or Passkey Promotion) is active.
- **UI & Urgency**: Full-bleed hero image with gradient overlay, event details, urgency badge when ≤ 2 days remain, primary RSVP CTA navigating directly to the event, and "Maybe Later" dismiss.
- **Seen Tracking**: Persisted in `localStorage` under `event_promo_seen_<eventId>` and `event_promo_urgency_seen_<eventId>`.


## 4. Technical Implementation Details

### Multi-Redundant API Requests
To ensure compatibility with various backend configurations, sensitive identifiers (like user email) are delivered via three redundant channels in a single request:
1.  **Request Body**: Standard JSON payload.
2.  **Query Parameter**: Appended to the URL.
3.  **Custom Header**: Sent via `x-user-email`.

### Cloud Functions v2 Routing
For Firebase Functions v2 (e.g., Passkey Auth, Messaging), the application uses explicit Cloud Run URLs (e.g., `https://<function-name>-<project-hash>-uc.a.run.app`) instead of the legacy `cloudfunctions.net` proxy. This ensures consistent routing for functions with project secrets and mitigates 404 errors during proxy propagation.

### API Performance & Offline-First Architecture
- **Same-Origin CDN Routing (`/api/*`)**: When running on Firebase Hosting (`winedown.app` / `*.web.app` including `wdw-app-52a3c--*.web.app` preview channels / `*.firebaseapp.com`), `CloudFunctionUrls.kt` routes public GET endpoints through 12 same-origin `/api/*` Hosting rewrites (`firebase.json`, including `/api/featureFlags`) to eliminate CORS preflights and leverage Firebase Hosting CDN edge caching (`Cache-Control: public, max-age=30, s-maxage=60, stale-while-revalidate=300`), automatically falling back to direct `cloudfunctions.net` URLs on localhost or non-OK proxy responses. Authenticated/write endpoints hit Cloud Functions directly with `Cache-Control: private, no-store`.
- **Compact Batch Initial Data (`getInitialData?platform=web&compact=1`)**: Speculatively prefetched inline in `index.html` on production Hosting origins before Wasm finishes booting, then consumed by `RemoteDataSource.kt` (skipping the compact promise when `useCompact == false`, rejecting orphaned early `304`s without a cached ETag, and distinguishing early-fetch failures cleanly). Uses Brotli/Gzip compression + `ETag`/`If-None-Match` (`304 Not Modified`) and strips heavy `events[].rsvps`/`agenda`/`wineLineup` plus `blogPosts[].content` bodies (which load lazily per article via `/api/blogPost` and cache in IndexedDB).
- **Stale-While-Revalidate (SWR) & Non-Destructive Offline UX**: `AppRepository.kt` hydrates from IndexedDB (`LocalCacheStore.kt`, with post-suspend guard against overwriting fresher network data) on frame 1, runs a singleflight background `refreshAll()` with `If-None-Match` (automatically clearing ETag and refetching unconditionally if `NotModified` ever arrives on empty memory state, and queueing a follow-up refresh if reconnect fires mid-flight), and never wipes cached content on offline or transient network failures. `NetworkMonitor.kt` tracks `navigator.onLine`, fires `onReconnect` on both `online` events and offline→online `visibilitychange` transitions, triggers background revalidation on stale `visibilitychange`, and drives a non-blocking offline status strip + subtle 2dp revalidation hairline in `AppNavigation.kt`.
- **Offline Auth Safety & Optimistic Mutations**: Per-user `UserProfileData` is cached in IndexedDB (awaited purge on logout, account switch, and revoked-session `null` auth state), all auth/profile writes are gated by monotonic `sessionEpoch`/`profileFetchSeq`, `_isFetchingProfile` is set synchronously before launch, and `profileFetchFailed` prevents offline returning users from being redirected into `OnboardingWizard` while showing `OfflineOrErrorState` with Retry in `ProfilePage.kt`. RSVP/Cancel RSVP (persisted to `LocalCacheStore` only after server confirmation with targeted per-`eventId` rollback), Wine Reviews (guarded by selected wine ID with paginated aggregate safety), Profile edits, and Chat sends/edits/deletes/reactions/pins (channel-scoped per-message rollbacks) apply optimistic UI immediately with safe rollback on error.
- **Always-Showing-Something Skeletons (`SkeletonComponents.kt`)**: Zero-recomposition draw-phase `ShimmerHost` + `SkeletonBox`/`SkeletonCircle`/`SkeletonLine` (respecting `prefers-reduced-motion`) with domain-matched skeletons across all 11 screens and clean separation of `Loading`, `Empty`, `NoSearchMatch`, and `OfflineOrErrorState` with retry.
- **Unblocked Startup & Deduplication**: Public GET endpoints never wait on Firebase App Check; `firebase-bridge.js` imports `firebase-app-check.js` in parallel with Phase 1 (resolving Auth readiness immediately on Phase 1), retries `initFirebase()` on reconnect after offline cold boot, registers `/sw.js` directly with `updateViaCache: 'none'` + `navigator.serviceWorker.ready`, and lazy-loads `firebase-messaging.js`; `fetchUserProfile` and `registerFcmInstanceId` are deduplicated across startup listeners.
- **Asset Diet**: Unused drawables and `CormorantGaramond_Regular.ttf` were removed, `CormorantGaramond_Bold` was subsetted to Latin/punctuation and converted to WOFF2 (`CormorantGaramond_Bold.woff2`, 283 KB → 58 KB TTF → **18 KB WOFF2**, −69%), `kodein-emoji` was dropped in favor of CMP `1.12+` automatic web font fallback (net `composeApp.wasm` reduction from `8.83 MiB` → `8.44 MiB` even after adding M3 Expressive + WebGL + FileKit `0.17.1`), and bundled carousel/about images were compressed (~2.2 MB → ~430 KB, including `wdw_web_carousel_2.jpg` down to 82 KB).
- **Scroll & Tab Efficiency**: All primary single-lane `LazyColumn` feeds pass `cacheWindow = WdwListCacheWindow` (`LazyCacheDefaults.kt`) directly to `LazyColumn` (adaptive multi-lane `LazyVerticalGrid` feeds intentionally omit `cacheWindow` in CMP `1.13.0` to avoid upstream `MultiLaneCacheWindow` lane-resize `IndexOutOfBoundsException`), all composables use `collectAsStateWithLifecycle()` so backgrounded tabs pause Flow collection, and carousels (`HomePage.kt`, `AboutPage.kt`) + gallery video (`EventsPage.kt`) + WebGL bokeh (`AmbientVisuals.kt`) pause automatically via `Modifier.onVisibilityChanged` when scrolled out of view.
- **CSS-Style `Grid` & `FlexBox` Layouts (`1.13.0`)**: Multi-column `Grid` views (`HomePage` 3-col showcase capped at `1280.dp` with flexible `weight(1f)` spotlight photo sizing, `AboutPage` 2-col story cards, and 2-col metadata grids in `EventsPage`, `WinePage`, and `MembersPage`) use `column(minmax(0.dp, 1.fr))` so decoded bitmap intrinsic widths never distort equal column widths; `MembersPage` interest/wine chips and `MessagingScreen` reactions use wrapping `FlexBox`.
- **Selectable Text & Right-Click Copy (`SelectionContainer`)**: All readable content surfaces (`HomePage` hero & dialogs, `AboutPage` hero & detail dialog, `BlogPage` header/TL;DR & `BlogPostContent`, `MembersPage` detail pane, `PodcastsPage` episode modal, `EventsPage` detail modal, `WinePage` desktop/mobile details & reviews, and `MessagingScreen` chat bubbles) are wrapped in `SelectionContainer` (with `DisableSelection` around interactive buttons/galleries) paired with high-contrast WDW Orange `LocalTextSelectionColors` inside `WdwTheme`, enabling drag-select, `Cmd+C`/`Ctrl+C`, and Compose `1.13`'s native web right-click `Copy` / `Select all` context menu.
- **State-Based Text Inputs (100% Coverage)**: Zero legacy value-based `OutlinedTextField`s remain. Password fields (`OtherSignInOptionsScreen.kt`, `SettingsPage.kt`) use `WdwSecurePasswordField` (`OutlinedSecureTextField` with `TextObfuscationMode.RevealLastTyped` / eye toggle), phone inputs use `WdwPhoneOutlinedTextField` backed by `NanpInputTransformation` + `NanpOutputTransformation`, search bars (`SharedScreens.kt` `SearchBar`, `WDWSearchBar.kt`) use `TextFieldState` with clear `×` and `Escape`-to-clear support, and all remaining forms & dialogs (`ProfilePage`, `OnboardingWizard`, `EventsPage` RSVP, `LoginPage`, `OtherSignInOptionsScreen`, `ContactFormDialog`, `WineReviewComponents`, `MessagingScreen`, `SettingsPage`) use `TextFieldState` / `WdwOutlinedTextField`.

### Haptic Feedback (Vibration API)
Mobile compact layouts use the browser [Vibration API](https://developer.mozilla.org/en-US/docs/Web/API/Vibration_API) (`navigator.vibrate()`) for subtle haptic feedback on interactive elements.

- **Bridge**: `VibrationBridge.kt` uses inline `js()` calls with built-in feature detection — all calls no-op silently when unsupported. Supports single-pulse and pattern vibrations, plus localStorage-backed preference storage.
- **Utilities**: `HapticFeedback.kt` provides:
  - `HapticDuration` constants (`TICK` 10ms, `LIGHT` 25ms, `MEDIUM` 50ms, `HEAVY` 100ms)
  - `HapticPattern` for multi-pulse patterns (ERROR: buzz-pause-buzz, WARNING, SUCCESS)
  - `HapticIntensity` enum (OFF, LIGHT, NORMAL, STRONG) with configurable multiplier
  - `hapticVibrate()` / `hapticVibratePattern()` — intensity-aware wrappers that scale durations
  - `rememberHapticIntensity()` composable for settings UI binding
- **Browser Support**: Android browsers (Chrome, Firefox, Samsung Internet) ✅ via Vibration API — iOS 17.4+ (Safari, Chrome, all WebKit browsers) ✅ via hidden `<input switch>` Taptic Engine fallback — older iOS ❌ (progressive enhancement, graceful no-op).
- **User Preferences**: Intensity toggle (Off / Light / Normal / Strong) + per-category on/off switches (Navigation, Interactions, Reactions, Dialogs, Alerts) in the NavDrawer, accessible to all users without login. Persisted via localStorage.
- **Integration Points**:
  - Navigation: `MobileBottomNavBar` taps, `NavDrawerContent` item taps, hamburger menu button
  - Events: card tap to detail, RSVP button, RSVP success/error
  - Messaging: send button + Enter key, reaction chips, reaction picker, emoji reactions, thread replies
  - Contact: form submit, validation error, network error, success
  - Login: success (MEDIUM), error (ERROR pattern)
  - Detail dialogs: member, wine, event card opens
- **Security**: Requires user gesture (tap) and secure context (HTTPS) — both already satisfied.

### Responsive Design
Uses `Material3WindowSizeClass` to adapt layouts between mobile (Compact) and desktop screens. The top navigation bar shows the user's profile picture (from `UserProfileData.profileImageUrl`) as a circular avatar instead of the generic account icon when logged in.

### Navigation
Top-level navigation uses **Jetpack Navigation 3 (`1.2.0` Stable)** (`SharedTransitionLayout` + `NavDisplay(transitionSpec / popTransitionSpec)` + `rememberNavBackStack` + `rememberSaveableStateHolderNavEntryDecorator()`). Routes are defined as a `@Serializable sealed interface Route : NavKey`. A polymorphic `SerializersModule` registered in `SavedStateConfiguration` enables Nav3's saved-state serialization for all route subtypes on Wasm, `rememberSaveableStateHolderNavEntryDecorator()` preserves per-route UI state across back-stack navigation, and `NavDisplay`'s `fadeIn`/`fadeOut` transitions replace redundant per-entry `FadeInPage` wrappers while staying alpha-safe for `HtmlElementView` video/iframe overlays.

**Browser history & auth-redirect integration** (custom JS interop via `kotlinx.browser`):
- `AppNavigation.kt` stamps a monotonic `{ wdwIdx }` index into `window.history.state` via `jsPushHistoryHash`/`jsReplaceHistoryHash` and tracks `HistorySyncMode` (`NONE`, `PUSH`, `REPLACE`). Initial `#home` normalization and auth redirects use `replaceState` (preventing Back-button traps), explicit tab navigation uses `pushState`, and in-app Back (`navigateBackInApp`) calls `window.history.back()` when `historyIndex > 0`.
- Initial `window.location.hash` is captured synchronously on first load to support bookmarked / deep-linked URLs. **Query parameters** on hash fragments (`#events?eventId=123`, `#wines?wineId=456`, `#members?memberId=789`, `#blog?postId=abc`, `#podcasts?podcastId=xyz`, `#messaging?channel=cid`) are URL-decoded via `decodeURIComponent` in `extractHashParam()`; consumed deep-link params are stripped via `replaceState` (preserving `window.history.state` `{ wdwIdx }` across all detail pages), and unauthenticated auth-gated deep links (`#messaging?channel=...`, `#profile`, `#settings`) are preserved across sign-in via `postLoginRoute` / `pendingPostLoginChannelId`.
- `DisposableEffect(Unit)` attaches deduplicated `popstate` and `hashchange` listeners (preventing double deep-link firing); browser Back pops `backStack`, while Forward and manual hash edits push via `navigateTo(..., syncHistory = false)` so background tabs retain their `SaveableStateHolder` state.
- All auth-driven redirects are centralized in a single top-level `LaunchedEffect(isLoggedIn, isAuthReady, currentRoute)` (individual `NavDisplay` entries contain zero redirect `LaunchedEffect`s so exit fade-out transitions never clobber `Route.Profile` on login or hijack `Route.Home` on logout).

> **Note**: Full browser address-bar integration (path-based URLs rather than hash fragments) is postponed to a future CMP release per JetBrains roadmap.

On desktop (`Expanded+`), a horizontal `TopNavBar` shows all tabs. On tablets (`Medium`, 600–839dp), a collapsible Material 3 Expressive **`WideNavigationRail`** (`WdwTabletNavigationRail` in `SharedScreens.kt`) docks on the left edge with all 8 primary/secondary destinations plus the theme toggle, paired with `CompactFooter` and no duplicate hamburger menu in `TopNavBar`. On compact/phone screens (`< 600dp`), a hybrid pattern (matching the Android app) is used:
- **Bottom bar** (`MobileBottomNavBar`): 5 primary tabs — Home, Podcasts, Gatherings, The Cellar, Bubbly Chat
- **Hamburger drawer** (`NavDrawerContent`): secondary routes (`Route.About` / Our Story, Members, Tasting Notes), Contact Us, Privacy Policy, Theme Toggle, and Haptic Settings
- **Top bar**: ☰ hamburger + logo (40dp height) + profile avatar/login icon (visible outside `Idle` as well)
- Footer is hidden on compact screens (replaced by `CompactFooter` + bottom bar)

**Wine-Themed Nav Labels** (desktop top nav):
- About → **Our Story** | Blog → **Tasting Notes** | Events → **Gatherings**
- Our Wine → **The Cellar** | Messages → **Bubbly Chat** | Podcasts → **Uncorked Conversations**
- Mobile uses shorter labels where space is constrained (e.g. "Podcasts" instead of "Uncorked Conversations")

**Become a Member CTA** (`HomePage`): When the user is not authenticated, a pill-shaped orange "Become a Member >>" button and an "Already a member? Sign in" text link are shown below the welcome headline. Both navigate to `Route.Login`. The CTA is hidden once the user is logged in.

**Responsive Home Cards, Our Story Imagery & Past Events Polish**:
- **Home Cards (`HomePage.kt`)**: Uses `isSingleColumnHome()` / `homeCardHeightModifier()` so single-column layouts (`WidthClass.Compact` and `WidthClass.Medium`) wrap populated cards tightly (`wrapContentHeight()`) with zero trailing whitespace while empty/loading states retain bounded `280.dp` height, and 3-column desktop rows align flush (`460.dp` on `Expanded`, `500.dp` on `Large`/`XLarge`). `SingleEventOrEmptyHorizontal` and `AutoScrollingEventDisplay` use a single weighted middle container on 3-column desktop (preventing the double-`weight(1f)` clipping and mobile void bug), `HomePageEventCard` renders uncropped `aspectRatio(16f / 9f)` event banners and omits blank `Location:` / `description` rows, and `WineCard` omits blank `technicalDetails` rows.
- **Our Story Drawables (`AboutPageViewModel.kt`, `composeResources/drawable/`)**: Maps all 6 sections (*Vision*, *History*, *Membership*, *Events*, *Community Engagement*, *Contact Us*) to 6 distinct, text-free `800×600` progressive JPEG warm editorial photographs (adding a dedicated `wdw_web_membership.jpeg` so *Membership* no longer reuses `wdw_web_events.jpeg`).
- **Past Events Polish (`EventsPage.kt`)**: `EventCard` and `EventDetailPopup` replace the bright light-gray `placeholder.png` fallback with a theme-aware `EventImageFallback` gradient surface (`WdwIcons.WineBar`), and `EventCard` omits bare `"Location: "` rows when `event.location` is blank.

### Footer (`Footer.kt`)
A slim single-row 4-column dark-themed footer built on Compose `1.13`'s stable `Grid` layout (`4 × 1.fr` tracks + `gap(row = 0.dp, column = 24.dp)`) rendered below all desktop page content:
- **Connect**: IG/YT social icons
- **Contact**: clickable email (opens `ContactFormDialog`), phone number (`tel:` deep link)
- **Get our Apps**: Google Play + Apple App Store badges side by side, linking to store listings
- **Legal**: copyright notice + Privacy Policy link

A `CompactFooter` strip is shown on mobile above the `MobileBottomNavBar`.

- **Sticky-Bottom Viewport Anchoring (`wdwStickyFooterArrangement`)**: An `@Immutable` `Arrangement.Vertical` implementation in `Footer.kt` wired into all scrollable page containers (`HomePage`, `AboutPage`, `EventsPage`, `MembersPage`, `WinePage`, `PodcastsPage`, and `BlogPage`). When a page's total content is shorter than the viewport (e.g., signed-in `HomePage` on tall laptop displays after the logged-out CTA hides), it anchors the final footer item flush against the bottom edge (`totalSize - sizes.last()`) so no dead gap appears beneath the footer; when content exceeds the viewport, items scroll normally with the requested spacing.

### Typography
- **Welcome Headline** (`HomePage`): Rendered in **Cormorant Garamond** (Bold, dynamically scaled via `TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 34.sp)` with `lineHeight = 1.22.em`) via memoized `displayFontFamily()` in `Typography.kt`. The subsetted WOFF2 font file (`CormorantGaramond_Bold.woff2`, 18 KB) and resized TopNavBar logo (`wdw_new_logo.png`, 128×128, 11 KB, rendered with fixed `Modifier.size(40.dp)` in `SharedScreens.kt`) are preloaded via HTML `<link rel="preload" as="fetch" crossorigin>` and Compose `preloadFont()`/`preloadImageBitmap()` in `App.kt`, and awaited before dismissing `#wdw-splash` so Frame 1 never exhibits a font swap or logo pop-in shift.
- **Subtitle + body**: System default sans-serif (intentional serif/sans pairing for premium feel).

### Contact Form (`ContactFormDialog.kt`)
A `BasicAlertDialog` modal triggered by clicking the email address in the footer.
- Fields: Name, reply-to email, message (multiline)
- Inline field validation before submit
- HTTP POST to `sendContactEmail` Cloud Function
- **WASM JS interop pattern**: Uses `@JsFun` with callbacks (`onSuccess`/`onError`) + `suspendCancellableCoroutine` to bridge async JS fetch to Kotlin coroutines (`Promise<T>` cannot be used directly as a `@JsFun` return type in Kotlin/Wasm `2.5.0`; the callback pattern avoids JS promise boxing issues).
- Loading spinner during submit; success screen with `Icons.Default.CheckCircle` on completion

### Logo
The app logo is stored as `wdw_new_logo.png` in `composeApp/src/commonMain/composeResources/drawable/` and referenced in both `SharedScreens.kt` (TopNavBar) and `Footer.kt` (brand column) via `painterResource(Res.drawable.wdw_new_logo)`.

## 5. Animation & Expressive Visuals System

Animation primitives live in `composables/AnimationUtils.kt` and `composables/SkeletonComponents.kt`, while Material 3 Expressive and Compose `1.13` ambient graphics live in `composables/AmbientVisuals.kt`, all tuned for crisp **60 fps draw-phase (`graphicsLayer`)** performance without layout thrashing.

| Composable / Modifier | Description |
|---|---|
| `Modifier.hoverScale(scale)` | `ModifierNodeElement` (`PointerInputModifierNode` + `LayoutModifierNode` `placeWithLayer`) scaling smoothly over `180ms` on hover with zero recompositions and no deprecated `Modifier.composed`. |
| `ShimmerHost` / `SkeletonBox` | Draw-phase `drawWithContent` shimmer wave (respects `prefers-reduced-motion`) sharing a single infinite clock per skeleton container with zero per-frame recomposition. |
| `SlideInCard(delayMs)` | Snappy right-to-left micro-drift (`20dp`, `360ms` `EaseOutExpo`). Compact staggers (`0 / 60 / 120ms`) on HomePage cards. |
| `NavDisplay` transitions | `180ms` `FastOutSlowInEasing` `fadeIn`/`fadeOut` route transitions driven natively by Navigation 3 `1.2.0` inside `SharedTransitionLayout` (keeps `HtmlElementView` video/iframe players aligned). |
| `GridItemReveal(index, animationKey, itemKey)` | Bottom-up `16dp` entrance (`220ms` `EaseOut`), staggering only the first viewport (`index < 8`, `20ms` step) and tracking revealed `itemKey`s per session so SWR refreshes never flash visible cards. |
| `ScrollReveal(itemKey)` | `20dp` slide-up + fade (`240ms` `EaseOut`) with optional session `itemKey` tracking. |
| `MarqueeText(..., enabled)` | Auto-scrolling single-line title with `enabled` pause control (paused on inactive slides), `derivedStateOf` edge-fade gating, and memoized fade brushes. |
| `WdwAmbientHeroBackdrop` / `rememberWdwHeroMeshPainter` | Organic 2×2 `MeshGradientPainter` (`hasBicubicColor = true`) backdrop (used on `LoginPage.kt`) plus an optional WebGL2 bokeh shader (`rememberWebGLRenderTarget`) gated on WebGL2 support, `!prefers-reduced-motion`, viewport visibility (`onVisibilityChanged`), and `Lifecycle.State.STARTED` (~25 fps cap, instant MeshGradient fallback). HomePage intentionally retains the original clean `MaterialTheme.colorScheme.background` scheme. |
| `LocalSharedTransitionScope` / `wdwSharedElement*` | Exposes `AppNavigation`'s `SharedTransitionLayout` scope (`AmbientVisuals.kt`, reduced-motion-safe) for hero morphs across `BlogPage` (cover + title `AnimatedContent`), `EventsPage` (event banner overlay), `WinePage` (compact bottle overlay), and `MembersPage` (compact `MemberAvatar` overlay), keeping `HtmlElementView` video/iframe nodes outside shared bounds. |
| `Modifier.wdwBottomProgressiveBlur` / `Modifier.wdwGlowShadow` / `Modifier.wdwInnerShadow` | Compose `1.13` `BlurRadiusSpec.verticalGradient` progressive blur (`EventPromoDialog`, `AboutPage` hero carousel), `Modifier.dropShadow` warm brand glows (Home spotlight, Login card, Theme toggle pill), and subtle `Modifier.innerShadow` recessed depth on dark search bars & chat composer wells. |
| `WdwLoadingIndicator` / `WdwLinearWavyProgress` / `WdwConnectedToggleGroup` / `WdwSplitActionButton` / `HorizontalFloatingToolbar` / `HorizontalMultiBrowseCarousel` | Material 3 `1.5.0` Expressive morphing `LoadingIndicator`, wavy SWR revalidation progress (`AppNavigation`, `SharedScreens`), shape-morphing connected `ToggleButton` group (`EventsPage`), `SplitButtonLayout` (Events Share + Calendar/QR, Desktop & Mobile Wines Share + QR), Blog reader floating toolbar (`BlogPage`), and peeking event `MediaGallery` carousel (`EventsPage`). |
| CSS-style `Grid` & `FlexBox` (`foundation-layout` `1.13.0`) | Responsive `Grid` tracks on `HomePage` 3-card showcase (`3 × 1.fr` / `1 × 1.fr`), `AboutPage` 2-col story grid, `Footer` 4-col desktop grid, and 2-col metadata grids in `EventsPage`, `WinePage` (`WineSpecsGrid`), and `MembersPage`; `FlexBox` wrapping pills for `MembersPage` interests/favorite wines and `MessagingScreen` `ReactionPicker`. |

**Page-level highlights:**
- **HomePage**: Snappy typewriter hero (`16ms/char`, `320ms` subtitle fade, session-remembered via `HomePageViewModel.hasPlayedHeroIntro` so navigating back skips replay), 3-card staggered slide-in (`0 / 60 / 120ms`), internal per-carousel timers composing only active + exiting slides (`AnimatedContent`, no root recomposition, zero artificial `1800ms` delay, zero `.animateContentSize()`).
- **MembersPage**: Desktop `MembersListDetailLayout` restructures the grid once on frame 1 and glides the right detail pane in/out via a `260ms` `FastOutSlowInEasing` GPU `graphicsLayer` slide + fade (eliminating the previous 800ms `Modifier.weight` layout-thrashing animation).
- **EventsPage / BlogPage / MessagingScreen**: Lazy `MediaGallery` (`LazyRow`), lazy block-by-block `blogContentBlocks`, hoisted static emoji tables & chunked lazy `EmojiPickerPanel` rows, compiled `Regex` instances, draw-phase `graphicsLayer` swipe-to-reply & `UrgencyBadge` pulse, narrowed per-subtree `StateFlow` hosts (typing, search, composer, AI, dialogs, threads), synchronous Coil memory-cache hit detection on cards/avatars, and `compositionLocalOf` for `LocalFeatureFlags`.
- **TopNavItem**: Active tab underline scaled in draw-phase via `graphicsLayer` (`scaleY` / `alpha`) + hover-gated glow bloom.

---

## 6. Adaptive Layout System

Responsive layout decisions are driven by a single `WindowSizeInfo` object, replacing the previous binary `isCompactScreen: Boolean` flag.

### Breakpoints — `WindowSizeInfo.kt`

| Class | Width | Principal devices |
|---|---|---|
| `WidthClass.Compact` | < 600 dp | Phones (portrait) |
| `WidthClass.Medium` | 600 – 839 dp | Portrait tablets, large foldables |
| `WidthClass.Expanded` | 840 – 1199 dp | Landscape tablets |
| `WidthClass.Large` | 1200 – 1599 dp | Large tablet / small desktop |
| `WidthClass.XLarge` | ≥ 1600 dp | Desktop / TV |

| Height class | Height |
|---|---|
| `HeightClass.Compact` | < 480 dp (landscape phones) |
| `HeightClass.Medium` | 480 – 899 dp |
| `HeightClass.Expanded` | ≥ 900 dp (portrait tablets) |

### Key Properties

| Property | Description |
|---|---|
| `usePhoneBottomNav` | `true` for Compact (`< 600dp`) → bottom nav + hamburger drawer |
| `useTabletRail` | `true` for Medium (`600–839dp`) → collapsible left `WideNavigationRail` + `CompactFooter` |
| `useCompactNav` | `true` for Compact + Medium → single-column / compact inner page layouts |
| `useWideNav` | `true` for Expanded+ → full horizontal top nav bar + desktop `Footer` |
| `horizontalPadding` | 16 / 24 / 48 / 80 / 120 dp by width class |
| `maxContentWidth` | Content column cap: unset / 720 / 1100 / 1400 / 1600 dp |

### `rememberWindowSizeInfo()`

Top-level `@Composable` that uses `LocalWindowInfo.containerSize` + `LocalDensity` keyed on `remember(windowInfo.containerSize, density)` for precise pixel→dp mapping that recomputes cleanly on viewport resizes, browser zoom, and display DPR changes. Called once in `AppNavigation` and the result passed down.

### Per-Page Adaptations

| Page | Compact | Medium | Expanded | Large / XLarge |
|---|---|---|---|---|
| **HomePage** | 1-col `Grid` (`1.fr`) | Centered 1-col `Grid` (max 560 dp) | 3-col `Grid` (`3 × 1.fr`, 500 dp) | Same |
| **AboutPage** | Single-column list | 2-col grid | 2-col grid | 2-col grid |
| **MembersPage** | 2-col grid | 3-col grid | Side-by-side sections | Same |
| **EventsPage** | 280 dp min col | 300 dp | 340 dp | 380 / 420 dp |
| **WinePage** | Stacked list | Stacked list | 30 / 70 split | 25 / 75 split |
| **PodcastsPage** | Stacked cards | Stacked cards | 1:2 list/video | 1:3 list/video |
| **BlogPage** | 16 dp padding | 24 dp | 48 dp | 80 / 120 dp |
| **Carousel** | 320 dp tall | 380 dp | 450 dp | 480 / 520 dp |

---

## 7. Deployment Info
- **Hosting**: Firebase Hosting.
- **Build Command**: `./gradlew :composeApp:wasmJsBrowserDistribution`
- **Memory**: Production WASM compilation requires at least 6 GB heap. Set in `gradle.properties`: `kotlin.daemon.jvmargs=-Xmx6G` and `org.gradle.jvmargs=-Xmx6G`.
- **Headers**: `firebase.json` is configured to serve `.wasm` files with `application/wasm` MIME type and specific caching headers for performance.
- **Hosting Cache Headers & `/api/*` Rewrites**: `firebase.json` serves `/`, `**/*.html`, SPA routes (`/!(api|share)` and `/!(api|share)/**`), `sw.js`, and `firebase-messaging-sw.js` with `Cache-Control: no-cache, must-revalidate` (without overriding dynamic `/api/*` or `/share/**` Cloud Function cache headers); `.wasm`, fonts, and `?v=<appVersion>-<hash>`-stamped JS/CSS assets with `Cache-Control: public, max-age=31536000, immutable`; and images with 30-day caching. Twelve public read APIs are rewritten under `/api/*` (including `/api/featureFlags`) before the SPA fallback so Firebase Hosting CDN caches responses edge-side.
- **Build-Time Preload, Hash Injection & Binaryen `.mjs` Input Guard**: `composeApp/build.gradle.kts` registers `productionExecutable/kotlin/*.mjs` as explicit inputs on `compileProductionExecutableKotlinWasmJsOptimize` so `@JsFun`-only edits never reuse stale optimized `.mjs` glue; its `wasmJsBrowserDistribution` `doLast` hook computes a deterministic 8-char SHA-256 content hash across boot JS assets (`composeApp.js` and `*-bridge.js`; critical base CSS is inlined directly in `index.html`), stamps `<appVersion>-<hash>` consistently across `index.html` `?v=` URLs and `sw.js` `APP_VERSION`, stamps `WASM_URLS` into `sw.js` (`/* __WASM_URLS_START/END__ */`), and idempotently injects `<link rel="preload" href="/<hash>.wasm" as="fetch" type="application/wasm" crossorigin fetchpriority="high">` tags (`<!-- __WASM_PRELOADS_START/END__ -->`, filtered strictly to `.wasm` binaries referenced by `composeApp.js`) plus the `CormorantGaramond_Bold.woff2` preload (`<!-- __FONT_PRELOADS_START/END__ -->`).
- **Storage Image Optimisation**: Uploaded images are optimized server-side into cached WebP assets; event gallery uploads provide both thumbnail and full-resolution URLs.
- **Versioning**: Semantic Versioning (`MAJOR.MINOR.PATCH`).
    - **Web Client**: Source of truth is `gradle.properties` → `appVersion`. A Gradle task (`generateBuildConfig`) auto-generates `BuildConfig.kt` with a `VERSION` constant at compile time. Displayed in the footer (desktop: Legal column, mobile: compact footer).
    - **Bump Policy**: Versions are only bumped at deploy time, not on every commit. Git tags use `wdw-web@X.Y.Z` prefixes.
    - **Update Banner**: A `version.json` file (auto-generated from `gradle.properties` by the `generateVersionJson` Gradle task) is deployed alongside the app. An inline script in `index.html` polls this file on tab focus (throttled to once per 5 min) and every 2 hours (backfilling `initialVersion` for offline-booted tabs), and also listens for Service Worker `updatefound`/waiting workers. When a newer release or waiting SW is detected (and not already dismissed — including suppressing SW install resurfacing for dismissed versions), a branded toast banner slides up from the bottom with a tracked/cancelled `hideBannerTimer`; clicking "Refresh Now" sends `{ type: 'SKIP_WAITING' }` to the waiting SW and reloads on `controllerchange`. The banner injects into `document.body.shadowRoot` to be visible above the Compose/Skiko canvas. Firebase Hosting serves `version.json` with `Cache-Control: no-cache, no-store, must-revalidate`.
- **Testing & CI**:
    - **Automated Tests (`wasmJsTest`)**: **83 WasmJs tests** (`ContractSerializationTest.kt`: 8, `OfflineCacheTest.kt`: 11, `UtilsAndMathTest.kt`: 11, `StateRetentionViewModelTest.kt`: 29, `StateRetentionUiTest.kt`: 24) executed on both **Chromium** and **WebKit** (`166` browser test executions, 0 errors, 0 warnings) using Kotlin `2.5.0`'s Playwright browser test DSL (`test { chromium("chromium"); webkit("webkit") }`) via `./gradlew :composeApp:wasmJsTest`.
    - **GitHub Actions (`.github/workflows/ci.yml`)**: Runs on every branch push (`branches: ["**"]`, ignoring tag pushes) and pull request with JDK 17, Gradle caching, `actions/cache@v5` Playwright browser caching, and 3-attempt retried Linux browser dependency installation, enforcing `0` `!!` non-null assertions, `0` `GlobalScope` usages, `0` hardcoded Google API keys in tracked files, WasmJs main + test compilation, `:composeApp:wasmJsTest` (Chromium + WebKit), and `:composeApp:wasmJsBrowserProductionWebpack`.

---

## 8. Adaptive Theming System

The app supports **light and dark modes**, persisted via `localStorage` and toggled by the user.

### `WdwTheme.kt`
A custom Material 3 theme wrapper in `composables/WdwTheme.kt` defines two complete color palettes:

| Token | Dark | Light |
|---|---|---|
| `background` | `#000000` | `#FEFDF9` (warm white) |
| `surface` | `#1A1A1A` | `#EFEFEF` |
| `surfaceVariant` | `#333333` | `#D9D9D9` |
| `primary` | `#1E1E1E` | `#F5EDD8` (champagne) |
| Brand accent | `WdwOrange = #FF7F33` | same |

The `WdwTheme` composable wraps the entire app via `AppNavigation.kt` using Material 3 `1.5.0` `MaterialExpressiveTheme(colorScheme = ..., motionScheme = MotionScheme.expressive())`, providing both `LocalIsDarkTheme: CompositionLocal<Boolean>` and reactive `LocalIsTouchDevice` (`LocalUiMediaScope` + touch-point fallback).

### Theme Toggle
- **Wide screens (non-compact)**: A `ThemeTogglePill` `FloatingActionButton` is overlaid at `Alignment.BottomEnd` on all pages **except** the Messaging screen (where it would overlap the send button).
- **Compact/mobile**: A `DarkMode`/`LightMode` icon row in the `NavDrawerContent` drawer.
- Preference saved to `localStorage` via `saveThemePreference()` / `loadThemePreference()` in `ThemePreference.kt`.

### Design Rules
- **Semantic tokens first**: All surfaces, text, and icons use `MaterialTheme.colorScheme.*` tokens.
- **`LocalIsDarkTheme` for exceptions**: Used sparingly when a color must diverge from its semantic token (e.g., birthday badge text: gold in dark, `WdwOrange` in light for contrast).
- **Brand colors are always WdwOrange** regardless of mode (message bubbles, avatars, CTA buttons).
- **Non-negotiable dark elements** (video player backgrounds, image overlay gradients) intentionally use hardcoded `Color.Black` — they are not mode-dependent.

---

## 9. SEO & Domain Strategy

### Canvas-Rendered SPA Constraints
Compose Multiplatform for Wasm renders to a `<canvas>` element — search engine crawlers cannot index in-canvas content. All SEO optimization is therefore applied at the **HTML shell level** (`index.html`) and via **static assets**.

### Canonical Domain
- **Primary**: `https://winedown.app` — all SEO signals (canonical, OG tags, structured data, sitemap) point here.
- **Redirected domains**: `winedownwednesday.net`, `wdwclub.com`, and the root `wdw-app-52a3c.web.app` host redirect to the canonical domain (Firebase Hosting preview channels `wdw-app-52a3c--*.web.app` and `localhost` are exempted so staging previews work directly) via a three-layer strategy:
  1. `<link rel="canonical">` — tells crawlers the authoritative URL
  2. JS `location.replace()` — instant redirect for browsers (also executed by Googlebot)
  3. `<noscript>` content with canonical links — fallback for crawlers that don't run JS

### Meta Tags & Social Previews
- **Open Graph** tags (`og:title`, `og:description`, `og:image`, `og:url`, `og:type`, `og:site_name`) for Facebook, LinkedIn, iMessage, Slack, Discord previews.
- **Twitter Card** tags (`twitter:card`, `twitter:title`, `twitter:description`, `twitter:image`) for X/Twitter previews.
- **OG Image**: Landscape (1200×630) version of the WDW logo at `og-image.png`.
- **Theme color**: `#FF7F33` (WdwOrange) for browser chrome theming.

### Structured Data (JSON-LD)
Three schemas in the `<head>`:
- `Organization` — name, url, logo, social profiles (2× Instagram, 1× YouTube)
- `WebSite` — name, url
- `WebApplication` — name, url, operatingSystem, app store install URLs (Google Play + App Store)

### Static SEO & Agentic Discovery Assets
| File | Purpose |
|------|---------|
| `robots.txt` | RFC 9309 directives allowing public pages (`Allow: /`), disallowing raw `/api/` endpoints, and linking `sitemap.xml` |
| `llms.txt` | Machine-readable Markdown site guide (`# Wine Down Wednesday`) with public section and mobile app links for AI agents |
| `/.well-known/ard.json` | ARD v0.91 discovery manifest (hosted in `wdw-firebase/public/.well-known/ard.json`) referencing `/llms.txt` with representative queries |
| `sitemap.xml` | Declares public URLs (`/`, `/privacy`, `/terms`, `/delete-account`) with priorities and change frequencies |
| `manifest.json` | Web App Manifest for PWA signals (install prompts, theme, icons) |
| `og-image.png` | 1200×630 social sharing preview image |
| `legal/{privacy,delete-account,terms}.html` + `legal/{legal.css,legal.js}` | First-party static semantic HTML legal pages served directly with HTTP `200 OK` via Firebase Hosting rewrites (`/privacy`, `/delete-account`, `/terms`) — zero Wasm/login requirement for Google Play & Apple App Store review bots, dual Obsidian Dark / Editorial Ivory Light theme (`color-scheme: light dark` + `light-dark()` + 2-state toggle), self-hosted `CormorantGaramond_Bold.woff2` display font, version-hashed `?v=` CDN cache-busting, and `sw.js` navigation bypass (`isBypassedNavPath`). Linked from desktop `Footer`, mobile `CompactFooter`, mobile navigation drawer (`SharedScreens.kt`), `LoginScreen` (`LoginLegalLinksFooter`), `SettingsPage` (`Privacy & Moderation → LegalPoliciesCard`), `llms.txt`, `sitemap.xml`, and `index.html` `<noscript>`. |

### Accessibility & Compose Shadow-DOM ARIA Conformance
- **Main Landmark & Contrast**: `index.html` mounts Compose inside `<main id="wdw-app">` (with `#wdw-splash` kept as an adjacent sibling so `ComposeViewport`'s `clearNodeChildren(#wdw-app)` cannot destroy it before Frame 1 commits) and inlines theme-aware base styles (`background-color: #000000; color: #FFFFFF;` dark / `#FEFDF9; #1A1A1A` light) so document contrast and `landmark-one-main` pass both before and after Wasm mount.
- **Shadow-DOM WAI-ARIA 1.2 Normalizer**: A `16 ms`-debounced `MutationObserver` in `index.html` (plus synchronous pass on initial mount and a post-splash-dismiss rescan) watches `<compose-component>`'s open shadow root to patch four upstream Compose Multiplatform Web `1.13.0` ARIA quirks without touching layout or event handling: strips explicit `role="generic"` on `<canvas>`, removes `aria-orientation` where disallowed by WAI-ARIA 1.2, adds `aria-level` (`1`/`2`) to `[role="heading"]`, and strips `role="list"` from scroll containers whose direct children are not `listitem`/`group`.

### Noscript Fallback
A `<noscript>` block in `index.html` provides visible text content for crawlers that cannot run WebAssembly:
- Brand name and description
- Page summaries (Gatherings, The Cellar, Uncorked Conversations, Tasting Notes, etc.)
- App Store download links
- Social media profile links
This is the most critical SEO lever for a canvas-rendered app.

### Security Headers
Firebase Hosting serves all responses with:
- `X-Content-Type-Options: nosniff`
- `X-Frame-Options: DENY`
- `Referrer-Policy: strict-origin-when-cross-origin`
- `Permissions-Policy: camera=(), microphone=(self), geolocation=()` (enabling Bubbly Chat voice-note recording on `winedown.app` while `admin` and `verify` retain `microphone=()`)

### Preconnect Hints
`<link rel="preconnect">` for Firebase, Cloud Storage, and Cloud Functions domains to reduce connection latency.

---

## Pull-to-Refresh (Touch Devices)

### Overview
A native-feeling pull-to-refresh gesture is available on all scrollable pages, **gated exclusively to touch-capable devices** (phones, tablets, touchscreen laptops). Desktop users see zero behavioral change.

### Touch Detection (`TouchDetection.kt`)
Browser touch capability is detected reactively via Compose `1.13`'s `LocalUiMediaScope` (`UiMediaScope.PointerPrecision.Coarse` / `Blunt`) combined with a `navigator.maxTouchPoints > 0` fallback for hybrid touchscreen laptops (`isTouchDeviceCurrent()`).

The result is exposed as `LocalIsTouchDevice` via `CompositionLocalProvider` at the `WdwTheme` root, and `WdwPullToRefreshBox` renders Material 3 Expressive's morphing `PullToRefreshDefaults.LoadingIndicator`.

### Data Layer
`AppRepository.refreshAll()` is the centralized method for re-fetching all app data. Each page ViewModel exposes a `refresh(onComplete: () -> Unit)` method that delegates to `refreshAll()` and signals completion for the PTR indicator.

### UI Pattern
All 7 pull-to-refresh pages (`HomePage`, `AboutPage`, `EventsPage`, `WinePage`, `BlogPage`, `PodcastsPage`, `MembersPage`) wrap their content inside a single **invariant `WdwPullToRefreshBox`** passing `enabled = isTouchDevice`:
```kotlin
WdwPullToRefreshBox(
    isRefreshing = isRefreshing,
    onRefresh = { viewModel.refresh {} },
    enabled = isTouchDevice,
    modifier = Modifier.fillMaxSize(),
) {
    pageContent()
}
```
Inside `WdwPullToRefreshBox` (`TouchDetection.kt`), `content()` always occupies the same `Box` slot while `Modifier.pullToRefresh(..., enabled = enabled)` passes `enabled` natively (keeping `PullToRefreshModifierNode` attached cleanly) and conditionally renders `PullToRefreshDefaults.LoadingIndicator`, so reactive `LocalIsTouchDevice` updates never unmount or remount page content, scroll states, or focused inputs.

### CSS
`overscroll-behavior-y: contain` is set on `html, body` in `styles.css` to suppress Chrome's native browser-level pull-to-refresh gesture.

### Excluded Pages
- **MessagingScreen** — intentionally excluded to avoid conflicts with real-time WebSocket messaging and existing scroll behavior.

---

## Feature Flags

Per-platform feature flags allow features to be rolled out independently to web, Android, and iOS clients.

### Data Flow

```
Server-side feature flag config
  → getInitialData (server resolves for platform="web")
  → InitialDataResponse.featureFlags (Kotlin data class)
  → AppRepository._featureFlags (StateFlow)
  → LocalFeatureFlags (CompositionLocal)
  → Any composable via LocalFeatureFlags.current
```

### Key Files

| File | Purpose |
|------|---------|
| `data/models/FeatureFlags.kt` | `@Serializable` data class with **category-aware defaults** |
| `data/models/InitialDataResponse.kt` | Includes `featureFlags` field |
| `data/repositories/AppRepository.kt` | `_featureFlags` StateFlow populated from batch |
| `composables/LocalFeatureFlags.kt` | `compositionLocalOf { FeatureFlags() }` |
| `composables/AppNavigation.kt` | Provides `LocalFeatureFlags` at app root |

### Usage

```kotlin
val flags = LocalFeatureFlags.current
if (flags.chatTimestamps) {
    // Render smart timestamps ("Yesterday, 3:45 PM", "Jun 13, 3:45 PM")
}
```

Active Web flags in `FeatureFlags.kt`: `onboardingEnforcement`, `whatsNew`, `chatTimestamps`, `mentionAll`, and `eventPromo`. Seven matured flags (`deleteDmConversations`, `mentionsAutocomplete`, `memberInfoGating`, `rsvpCancellation`/`cancelRsvp`, `notificationPreferences`, `passkeyEnhancements`, `autoPasskeyPrompt`) were permanently enabled and retired from Web (`ignoreUnknownKeys = true` safely ignores retired/mobile/server keys returned by `getInitialData`).

### Failure Contingency

If the flag endpoint is unreachable or `getInitialData` fails, `FeatureFlags()` uses its **Kotlin default values**:

| Category | Default | Rationale |
|----------|---------|-----------|
| **Active rollout / remote-configured** | `false` | Server-driven modals and gated rollouts stay safely off if unreachable |
| **Matured / permanent** | *(retired from code)* | Permanently enabled without flag checks; unknown server keys ignored via `ignoreUnknownKeys = true` |

This means endpoint downtime never leaks unreleased features and matured features are always available without remote flags.

### Flag Lifecycle (Anti-Littering Policy)

Flags are **temporary**. They exist to decouple deployment from rollout, not to permanently gate features.

```
1. NEW:     Add flag to FeatureFlags.kt with default = false
2. GATED:   Server enables for specific platforms (e.g. web only)
3. STABLE:  All platforms enabled → flip default to true
4. REMOVE:  Delete flag check from code + remove from server config
```

> [!IMPORTANT]
> When a feature is stable on all platforms, remove its flag check from the codebase. Don't let `if (flags.xxx)` accumulate — each one adds cognitive load and testing surface.

### Cross-Platform Lock (`requireAllPlatforms`)

Some features must go live on **all clients simultaneously** (e.g. protocol changes, shared state). The `requireAllPlatforms` modifier ensures a flag only resolves to `true` when every platform is enabled:

```
Server config: { "myFeature": { "web": true, "android": false, "ios": false, "requireAllPlatforms": true } }
Resolved for web: false  (because android + ios are off)
```

### Design Decisions

- **Active rollout/remote flags default `false`** — stay hidden until explicitly enabled; matured features are retired from code so they are permanently on
- **Unknown flags are silently ignored** — `kotlinx.serialization` with default values skips unknown keys
- **No extra network call** — flags piggyback on the existing `getInitialData` batch endpoint
- **Real-time remote toggling** — flags can be updated server-side per platform without redeploying clients
- **Gate at the highest level** — prefer screen/route-level checks over deep component checks

---

## Onboarding Enforcement

### Overview
Client onboarding enforcement is controlled by the `onboardingEnforcement` flag in `FeatureFlags.kt` (unknown server-only flags are safely ignored via `ignoreUnknownKeys = true`).

### Enforcement Gating
When `onboardingEnforcement` is ON, users with incomplete profiles (missing `name`, `email`, `phone`, or `isVerified`) are blocked from:

| Surface | Behavior |
|---------|----------|
| **Messaging** | Full-screen overlay ("🔒 Complete your profile to start chatting") replaces the chat UI |
| **RSVP** | In-app Material 3 `AlertDialog` with direct Sign In / Go to Profile action CTAs (zero `window.alert()`) |
| **Profile "Skip for now"** | Hidden for new users — forces completion |
| **App-wide banner** | Orange WdwOrange banner below TopNavBar linking to Profile page |

Server-side enforcement: `generateStreamToken` and `addRsvpToEvent` return `403 profile_incomplete` with a `missing` array.

#### Onboarding Wizard (`OnboardingWizard.kt`)
A 7-step guided wizard shown to new users (where `isOnboardingComplete != true`):

| Step | Content | Required? |
|------|---------|-----------|
| WELCOME | Decorative intro with orange accent bar | — |
| NAME | Full name field | ✅ |
| VERIFICATION | Email verification with polling (8s interval) | ✅ |
| PHONE | Phone number in NANP format | ✅ |
| ABOUT | Profession, Company | Optional |
| INTERESTS | Interests, Favorite Wines | Optional |
| PHOTO | Profile picture upload ("Recommended") | Optional |

- **Auto-show**: `LaunchedEffect(isNewUser)` in `AppNavigation.kt` navigates to `Route.Profile` from any page when a new user is detected.
- **Skip buttons**: Orange outlined style for optional steps (brand-aligned, clearly non-disabled).
- **Post-completion**: After save succeeds, shows a green ✓ success screen for 1.5s, then auto-navigates to Home via `replaceTop(Route.Home)`.
- **UI polish**: Premium card with 20dp rounded corners, 12dp elevation, orange text field focus indicators, progress bar with 5dp thickness.

### Conversational Onboarding via Vino DM
- New members can also complete optional and required profile fields conversationally in a direct message with Vino, with updates synced back to their profile on the server.

### Profile Field Parity
`UserProfileData` includes extended profile fields shared with the `Member` model:

| Field | Type | Source |
|-------|------|--------|
| `profession` | `String?` | User-editable on Profile page |
| `company` | `String?` | User-editable on Profile page |
| `interests` | `List<String>?` | User-editable, comma-separated input |
| `favoriteWines` | `List<String>?` | User-editable, comma-separated input |
| `profileComplete` | `Boolean?` | Server-computed (name + phone + isVerified) |

`isOnboardingComplete` is a **client-computed** property: `!name.isNullOrBlank() && !email.isNullOrBlank() && !phone.isNullOrBlank() && isVerified == true`.

### Profile Edit UI
`ProfileEditSection` now has two grouped sections:
- **Personal Info**: Name*, Email*, Phone* (required indicators when enforcement ON)
- **About You**: Profession, Company, Interests (comma-separated), Favorite Wines (comma-separated), About Me

---

## State Management & Retention Architecture

Cross-breakpoint (`Compact` ↔ `Medium` ↔ `Expanded`), tab-switch, and session-boundary state retention is enforced across all layers of `wdw-web`:

### Invariant Responsive App Shell, History & Overlay Priority (`AppNavigation.kt`, `WindowSizeInfo.kt`, `SharedScreens.kt`, `Footer.kt`, `EventPromoDialog.kt`, `ShareUtils.kt`)
- **Single invariant `ModalNavigationDrawer` slot**: `ModalNavigationDrawer` stays permanently mounted around the main `Surface` / `TopNavBar` / `SharedTransitionLayout` / `NavDisplay` tree across all width classes (`gesturesEnabled = sizeInfo.usePhoneBottomNav`), eliminating the previous 600dp (`Compact` ↔ `Medium`) full-tree remount that destroyed `NavDisplay`, `rememberSaveableStateHolderNavEntryDecorator`, `SharedTransitionLayout`, and active screen coroutines.
- **Frame-1 drawer anchor + zero Desktop offscreen a11y nodes**: `drawerContent` renders a permanent `Box(Modifier.width(240.dp).fillMaxHeight())` so Material 3's `AnchoredDraggableState` always anchors `DrawerValue.Closed` at `-240.dp` from Frame 1 (preventing `0f` anchor pop-open on Desktop → Compact resize), while conditionally composing `ModalDrawerSheet` / `NavDrawerContent` inside that `Box` only when `sizeInfo.usePhoneBottomNav || drawerState.currentValue != DrawerValue.Closed || drawerState.targetValue != DrawerValue.Closed`. Leaving `Compact` snaps `drawerState` closed via `LaunchedEffect(sizeInfo.usePhoneBottomNav)`.
- **Hoisted shell states & synchronous root overlay priority**: `railState` (`WdwTabletNavigationRail`) and a single root `showContactForm` (`rememberSaveable`) + `ContactFormDialog` (included in `isOverlayBlockingPlayer`, triggered via `onContactClick` from `Footer`, `CompactFooter`, and `NavDrawerContent`) are hoisted in `AppNavigation` above breakpoint switches. Root promotional overlays (`WhatsNewDialog`, `PasskeyPromotionDialog`, `EventPromoDialog`) are derived **synchronously** via `remember(...)` (zero 1-frame flash) gated on `authAndProfileSettled = isAuthReady && (!isLoggedIn || !isFetchingProfile)` with strict priority **`ContactForm > WhatsNew > PasskeyPromo > EventPromo`**. `PasskeyPromotionDialog` tracks `isDisposed` so post-disposal setup success still invokes `closePasskeyPromotion()`, and `EventPromoDialog.jsDaysUntil` parses full ISO timestamps with an `Int.MIN_VALUE` sentinel on `NaN`/invalid dates.
- **History & route-guarded URL hash sync**: `AppNavigation` collapses `backStack` at `historyIndex == 0`, pops to `existingIdx`, or replaces top on Browser Back (eliminating stack inversion on tab revisit), clears `postLoginRoute`/`pendingPostLoginChannelId` on Browser Back from `#login`, restores `#home` if Browser Back hits an auth-gated route during `isLoggingOut`, and lets `Route.Messaging` flow through centralized auth redirects from `MobileBottomNavBar`/`WdwTabletNavigationRail`. All 5 detail pages (`WinePage`, `PodcastsPage`, `BlogPage`, `EventsPage`, `MembersPage`) sync detail URL query hashes inside route-prefix-guarded `LaunchedEffect` blocks (preserving `window.history.state` `{ wdwIdx }`) rather than synchronous `DisposableEffect`s.
- **DPR / zoom-safe & fullscreen-stable sizing (`WindowSizeInfo.kt`) & cross-browser downloads**: `rememberWindowSizeInfo()` keys on `remember(windowInfo.containerSize, density)` so browser zoom and Retina/1x monitor switches recompute breakpoints, while freezing `WindowSizeInfo` via `resolveFullscreenStableWindowSize()` whenever `document.fullscreenElement` / `webkitFullscreenElement` is active (plus a `400 ms` exit settle guard for macOS shrink animations) so clicking Fullscreen in a YouTube iframe on a narrow laptop window never flips `Compact → Large` and detaches the fullscreen iframe; `ShareUtils.downloadTextFile` attaches/detaches a temporary anchor and defers `URL.revokeObjectURL(url)` via `setTimeout(..., 1500)` for Safari/WebKit and Firefox reliability.

### Echo-Free Bidirectional Input & Phone Hardening (`WdwTextFields.kt`, `utils.kt`, `SharedScreens.kt`, `LoginPage.kt`, `ContactFormDialog.kt`, `MessagingScreen.kt`)
- **`SyncExternalTextFieldState`**: Shared internal helper backing `WdwOutlinedTextField`, `WdwPhoneOutlinedTextField`, `SearchBar`, `WDWSearchBar`, `LoginScreen`, `NewChatDialog`, and `ContactFormDialog.ContactField`.
- Keys `LaunchedEffect(state, normalizedExternal)`, tracks in-flight emissions in a bounded `ArrayDeque<String>` (`pendingEmitted`) matched via `lastIndexOf`, compares `snapshotFlow` updates against `pendingEmitted.lastOrNull() ?: latestExternal` (preventing rapid `"" -> "a" -> ""` backspace swallowing), clears settled coalesced entries after 1 frame (`withFrameNanos`), and runs a **2-frame `withFrameNanos` reconciliation** that snaps rejected/clamped edits (e.g., `EventsPage` Guests `"15"`/`"1a"`) or conflated external resets back to `latestExternal`.
- **NANP Phone Input (`NanpInputTransformation` & `sanitizeNanpDigits`)**: Normalizes `+1` / 11-digit `1XXXXXXXXXX` autofill and paste, calls `revertAllChanges()` on pure insertion past 10 digits, removes non-digit spans right-to-left via `delete(start, end)` to preserve mid-string cursor position, and caps mid-string pastes without dropping trailing digits.
- **Chat Composer Anti-Conflation**: `MessagingScreen.MessageInput` combines monotonic `channelComposerResetNonce`/`threadComposerResetNonce` (incremented on accepted non-preserved sends) with `lastIndexOf` echo matching so rapid `"" -> text -> ""` `StateFlow` conflation never leaves sent text stuck in the composer.

### WasmJs `Throwable` Discipline, On-Demand Bridge Loading & Cache Hardening (`RemoteDataSource.kt`, `LocalCacheStore.kt`, `AppRepository.kt`, `NetworkMonitor.kt`, `CalendarUtils.kt`, `StreamBridge.kt`, `FirebaseBridge.kt`, `AiBridge.kt`, `WebAuthn.kt`)
- **WasmJs `Throwable` boundary discipline**: In Kotlin `2.5.0` WasmJs, `kotlin.js.JsException` extends `Throwable` (not `Exception`), and Ktor `3.6.2` wraps rejected browser `fetch()` as `kotlin.Error("Fail to fetch")` (`: Throwable`, not `Exception`). Every Ktor and JS `Promise.await()` boundary across `RemoteDataSource`, `LocalCacheStore`, `AppRepository`, `NetworkMonitor`, `CalendarUtils`, `ContactFormDialog`, and all ViewModels uses `catch (e: CancellationException) { throw e } catch (t: Throwable)` so network failures, WebAuthn cancellations, and JS exceptions never escape as uncaught `pageerror`s, strand loading spinners, or skip optimistic rollbacks.
- **Post-Quantum Cryptography (PQC) Readiness, Self-Hosted Vendor Integrity & Passkey Crypto-Agility (`AuthDTOs.kt`, `PasskeyInfo.kt`, `WebAuthn.kt`, `AuthPageViewModel.kt`, `StreamBridge.kt`, `MessagingViewModel.kt`, `QrCodeDialog.kt`, `webauthn-bridge.js`, `stream-bridge.js`, `firebase-bridge.js`, `firebase-messaging-sw.js`, `sw.js`)**:
  - **Transport & Enforcing CSP**: All browser-to-edge HTTPS/HTTP3/WSS hops (Firebase Hosting/Fastly, Cloud Functions/Cloud Run, `chat.stream-io-api.com`, `gstatic.com`) negotiate TLS 1.3 + `X25519MLKEM768` with zero client certificate pinning. `winedown.app` runs under an **enforcing** `Content-Security-Policy` with `upgrade-insecure-requests` and **zero** `cdn.jsdelivr.net` dependency.
  - **Self-Hosted Versioned Vendor Bundles (`resources/vendor/`)**: `stream-chat@9.56.1` (`stream-chat-9.56.1.mjs`, single self-contained ESM bundle with 0 external imports) and `qr-code-styling@1.9.2` (`qr-code-styling-1.9.2.min.js`, stripped of dangling `sourceMappingURL`) are reproducibly built from lockfile-pinned `scripts/vendor-build/` via `npm ci --ignore-scripts` (`scripts/build-vendor-bundles.mjs`), verified against SHA-256 + lockfile digests in `scripts/vendor-manifest.json` (kept out of public `dist/`), included in Gradle `buildHash`, served same-origin with explicit `text/javascript; charset=utf-8` + `immutable` caching (`firebase.json` + `sw.js` pathname-normalized `/vendor/*.{js,mjs}` CacheFirst), and loaded on-demand only when Chat or QR Sharing is opened (0 B impact on cold-boot `composeApp.js`/`composeApp.wasm`).
  - **Stream Chat Bounded 24h `exp` + `tokenProvider` Auto-Refresh**: `StreamTokenResponse` accepts additive `expiresAt` and structured error `code`, `RemoteDataSource.fetchStreamToken(forceRefresh)` classifies terminal vs transient auth errors and force-refreshes Firebase ID tokens on Stream renewal, `MessagingViewModel.connectToChat()` passes a `sessionScope`-launched, `sessionGeneration`/`connectActive`/`connectCompleted`-guarded `tokenProvider` (with `invokeOnCompletion` cancellation safety, `onCleared()` invalidation, offline deferral, and terminal `401`/`403` disconnect + logout halting Stream SDK's infinite 25s reconnect loop), `AppNavigation.kt` bounds `disconnectAndAwait()` to 2 s during logout, and `stream-bridge.js` instantiates a fresh `new StreamChat(apiKey)` per connection (eliminating singleton `tokenManager.reset()` and zombie `_reconnect()` races), retries Safari/WebKit module-map failures via `?retry=N`, reuses the initial token once + just-refreshed tokens across 10 s staggered bursts, coalesces concurrent refreshes via `_inFlightTokenRefresh`, preserves healthy sockets on repeat `connectUser`, and immediately aborts in-flight `_connectingClient` on `disconnectUser()`.
  - **Crypto-Agile WebAuthn Passkeys**: `RegistrationOptionsRequest` sends `platform = "web"`, and both `AuthPageViewModel.registerPasskeyV2()` and `addAdditionalPasskey()` serialize server-supplied `options.pubKeyCredParams` through `async` `myWebAuthnBridge.startRegistration(..., pubKeyCredParamsJson)` → `webauthn-bridge.js` (`resolvePubKeyCredParams`, clamping `alg` to non-zero 32-bit signed integers, deduplicating by `alg`, and returning a fresh shallow copy of `[-7, -257]` only when absent/malformed) — preserving 8,192-byte Base64URL chunking (`bytesToBinaryString`) for large future ML-DSA keys/signatures, with post-`awaitWebAuthnBridgeReady()` `sessionEpoch` guards across `registerPasskeyV2`, `authenticateWithPasskeyV2`, and `addAdditionalPasskey`.
  - **WebAuthn Signal API Sync**: Both `AuthPageViewModel.fetchPasskeys()` and `deletePasskey()` progressively synchronize accepted passkeys through a tracked, deduplicated `schedulePasskeySignalSync()` (`passkeySignalJob` / `passkeySignalSeq`, cancelled in `clearSessionState()` and before WebAuthn ceremonies, re-checking epoch & sequence both before and after `awaitWebAuthnBridgeReady()`, and latching dedup state only on confirmed delivery so timeouts/transient errors/active-ceremony skips retry cleanly). `WebAuthn.kt` pre-checks native `PublicKeyCredential.signalAllAcceptedCredentials` (or mock bridge) before lazy-loading `/webauthn-bridge.js` so unsupported browsers like Firefox never fetch the bridge solely to no-op. `webauthn-bridge.js` strictly validates `rpId`, `userId`, and every `acceptedCredentialIds` element without stripping falsy entries (aborting corrupt arrays while allowing legitimate empty `[]`), serializes/coalesces concurrent Signal calls (latest wins), skips Signal calls while a registration/authentication ceremony is active (`_activeCeremonyCount`), settles any in-flight Signal call (bounded `1500 ms` timeout, dropping queued signals) before `navigator.credentials.create()`/`get()` to avoid Chromium's shared per-frame `req_state_` `PENDING_REQUEST` collision, and silently downgrades `SecurityError` to `console.debug` (known Safari/WebKit limitation: WebKit does not implement Related Origin Requests for `signalAllAcceptedCredentials` when serving from `winedown.app` against `rpId = "winedownwednesday.net"`). CI validates JS bridge syntax, locked vendor SHA-256 & export integrity (0 external imports, 0 `sourceMappingURL`, 0 banned CDNs across resources & Kotlin), `stream-bridge.js` parity, `sw.js` MIME validation, and WebAuthn/Stream `tokenProvider` contracts in Node `vm` via `scripts/verify-js-bridges.mjs` (`15` checks).
  - **Firebase Web SDK `12.19.0`**: Pinned consistently across `sw.js` (`FIREBASE_SDK_PREFIX = '/firebasejs/12.19.0/'`), `firebase-bridge.js`/`.example`, and `firebase-messaging-sw.js`/`.example` (matching `wdw-admin`).
- **On-demand bridge guards**: `index.html`'s `window.__wdwLoadBridge(name)` validates the loaded global (`myWebAuthnBridge`, `wdwStreamBridge`, `wdwAiBridge`) on `onload` and removes failed `<script>` tags; `awaitWebAuthnBridgeReady()`, `awaitStreamBridgeReady()`, and `awaitAiBridgeReady()` await its `Promise` under `withTimeoutOrNull(timeoutMs)` (fail-fast offline instead of 5 s polling). `awaitAiBridgeReady()` is enforced before every `AiBridge`/`AiBridgeExt` call across `WinePageViewModel`, `BlogPageViewModel.summarizePost`, `EventsPageViewModel.fetchVinoEventSuggestions`, and all 6 `MessagingViewModel` AI flows; `MessagingViewModel` enforces `isStreamConnected()` (`_streamToken.value != null && isStreamBridgeReady()`) across cached-channel chat mutations.
- **Repository singleflight, deep-link barrier & cache arbitration**: `AppRepository` runs `refreshAll()` and `getBlockedUsers()` inside `repositoryScope.launch`, exposes `hasCompletedNetworkRefresh: StateFlow<Boolean>` (preventing `Blog`, `Events`, `Wine`, `Podcasts`, and `Members` from clearing unmatched deep links while only stale IndexedDB cache has hydrated), guards `refreshAll()` with an `initialCacheHydration` barrier (clearing `_lastError` on cache hydrate), invalidates `inFlightBlockedUsers` & bumps `blockedUsersFetchSeq` on `blockUser`/`unblockUser`, guards `registerFcmInstanceId` with `sessionGeneration`, and falls back to cached data on `Throwable` in `fetchBlogPostById()`. `RemoteDataSource.shouldAcceptEarly304(ifNoneMatch, earlyEtag)` rejects mismatched early 304 ETags. `cache-bridge.js` compares `savedAt` across IndexedDB and `localStorage` in `get()`, deletes stale IDB keys on `localStorage` fallback in `set()`, and scopes `db.onclose`/`req.onerror`/`req.onblocked`/`resetDb` to the matching `dbPromise`.
- **Hardened JS bridges & `NetworkMonitor`**: `NetworkMonitor` exposes `reconnectEpoch: StateFlow<Int>` (consumed by `WdwAsyncImage`, `MemberAvatar`, `GifSearchPanel`, and Vino avatar for automatic offline-recovery retries) and returns `() -> Unit` unregister handles. `StreamBridge` assigns `this.client` only after `connectUser()` succeeds, checks `this.client === client && this.initialized` after `await` in reads, clears `_fullHistoryLoaded` on `truncateChannel`, uses explicit `channelId` on `addReaction`/`removeReaction`/`editMessage` (`_resolveChannel`), replaces a single `onMessageNew` callback slot, tracks `_connectedToken`, and rethrows read errors. `FirebaseBridge` unsubscribes prior auth observers (`clearAuthObserver`), keeps App Check eligible for retry after its 15 s failure cooldown without permanent lockout, guards `Notification.requestPermission()` for non-PWA iOS Safari, removes unused `persistSession()`, and suppresses foreground FCM notifications when logged out. `AiBridge` enforces `_destroyGen` epoch verification post-`await` across `destroy()`.

### Deterministic Session Isolation (`AuthPageViewModel.kt`, `AppNavigation.kt`)
- **Session epoch fan-out**: `AuthPageViewModel.sessionEpochFlow: StateFlow<Long>` advances on every real session boundary (`clearSessionState()`, logout, direct account switch), deterministically driving `AppNavigation` to clear `WinePageViewModel`, `EventsPageViewModel`, `BlogPageViewModel`, `MembersPageViewModel`, call `MessagingViewModel.disconnect()`, and release on-device AI handles via `AiBridge.destroy()`. Anonymous cold-boot cache cleanup runs once (`hasPerformedAnonymousBootCleanup`) without advancing `sessionEpoch`, and `NetworkMonitor.onReconnect` guards against re-running auth boot after an observer is registered or login is active.
- **Per-ViewModel epoch, sequence & job isolation**: `AuthPageViewModel` adds `expectedEpoch`/auth/email identity guards to `restoreProfileSnapshot`, `saveRsvpInProfile`, and `removeRsvpFromProfile` (paired with tracked/cancelled RSVP jobs in `EventsPageViewModel` + captured `authEpoch` in `EventsPage`), moves the 1500 ms onboarding celebration timer into `viewModelScope` (`scheduleOnboardingCompletion()`), cancels tracked `profileImageDecodeJob` (`profileImageDecodeSeq`) and disables `ProfilePictureSection` while saving, invalidates in-flight `fetchProfile` (`profileFetchSeq`) and `fetchPasskeys` (`fetchPasskeysSeq`) across mutations, gates verification-email resends/polling with `_isSendingVerificationEmail`, and never self-cancels active `authJob` during `signInWithCustomToken`. `MessagingViewModel` owns a cancelable `sessionScope` + `sessionGeneration` capturing `uid` before `await` and tracks message loads via `loadMessagesTracked()` (`_loadMessagesSeq`); `WinePageViewModel`, `EventsPageViewModel`, and `BlogPageViewModel` cancel user-scoped jobs and guard post-await writes with `userSessionEpoch` + monotonic request IDs.
- **Per-user localStorage scoping & non-modal `Toast`**: Passkey promotion dismissal (`wdw_passkey_promo_dismissed:<email>` + separate `closePasskeyPromotion()` on setup success) and `EventPromoDialog` / `WhatsNewDialog` seen-state helpers accept `userKey: String? = null` (with in-memory dismissed sets in `AppNavigation` as fallback when `localStorage` is restricted). `SharedScreens.Toast(message, isError, onDismiss)` renders in a non-modal `Popup(focusable = false)`, resets `showToast = true` on message change, and invokes `onDismiss` after expiry.

### Tab-Scoped `sessionStorage` Draft Persistence (`DraftStorage.kt`)
- **Storage namespace & safety**: `net.winedownwednesday.web.data.cache.DraftStorage` wraps `window.sessionStorage` under the `"wdw_draft:"` prefix (catching `Throwable` so restricted private-browsing/quota environments degrade gracefully and never touching `localStorage`).
- **Strict key scoping**:
  - Authenticated drafts use `"user:<normalizedEmailOrUid>:<domain>"` (`profile_edit`, `onboarding`, `wine_review`, `wine_flag`, `event_rsvp:<eventId>`, `chat_ch:<channelId>`, `chat_th:<parentId>`, `vino_guests:<messageId>`).
  - Non-sensitive anonymous/public drafts use `"public:"` (`public:contact_form`, `public:yt_time:<videoId>`) or `"anon:"` (`anon:event_rsvp:<eventId>`).
- **Zero sensitive/binary persistence**: Only non-sensitive text, step names, ratings, and integer counts are serialized (`@Serializable` DTOs with `Json { ignoreUnknownKeys = true }`). **Passwords, tokens, `Bitmap`s, and binary `File` objects are never written to `sessionStorage` or `localStorage`.**
- **F5 preservation vs deterministic wipe**: Active authenticated `F5` reloads (`hasPersistedSession() == true` → `onAuthStateChanged(user)`) hydrate persisted drafts without clearing `DraftStorage`. Explicit logouts, account switches, fresh sign-ins (`AuthPageViewModel.clearSessionState()`), anonymous/expired cold boots, and `AppNavigation.clearPerUserCaches()` deterministically invoke `DraftStorage.clearAllUserDrafts()` (sweeping all `wdw_draft:user:*` keys while leaving `public:*` and `anon:*` intact). Individual drafts also clear immediately on save/submit/discard/finish (including explicit Cancel on `ContactFormDialog` and confirmed Cancel RSVP on `EventsPage`).

### Same-Parent-Composition `movableContentOf` & Focus Restoration Across `840dp`
- When `movableContentOf` reparents a subtree across `840dp` layout branches, Compose's `Applier` detaches and re-attaches the moved `LayoutNode` (which clears `FocusTargetNode` while preserving `TextFieldState`), and crossing a `SubcomposeLayout` boundary (`LazyColumn` or `BoxWithConstraints`) disposes the slot entirely.
- All `840dp` movable inputs and players keep both call sites strictly mutually exclusive inside the **same parent composition** (zero `SubcomposeLayout` wrappers) and track `FocusRequester` + `onFocusChanged { isFocusedNow = it.hasFocus }` + layout-key transitions (`LaunchedEffect` calling `focusRequester.requestFocus()` inside `try/catch`, guarded against obscured modals) to preserve live text, cursor, IME, and `isFocused` in both directions:
  - **`MembersPage.kt`**: `sharedSearchBar` hoisted above `useTwoColumnLayout`; outer `BoxWithConstraints` scoped solely around the member grid below `searchBarSlot()`, with `!isObscuredByModal` focus guard.
  - **`WinePage.kt`**: `searchBarSlot()` lifted out of Compact `LazyColumn` into a parent `Column` above `LazyColumn`, with `FocusRequester` restoration guarded by `!isSearchObscured`.
  - **`PodcastsPage.kt`**: `sharedSearchBar` uses `FocusRequester` restoration guarded by `!isSearchObscured`; `EpisodeVideoPopup` replaces `BoxWithConstraints` with a plain `Box` using `LocalWindowInfo`/`LocalDensity` so `sharedPlayer` transfers across `840dp` without tearing down `KmpYoutubeVideoPlayer`.
  - **`EventsPage.kt`**: All 5 `RSVPComponent` `movableContentOf` fields (`firstNameField`, `lastNameField`, `emailField`, `phoneField`, `guestsStepperSlot`) retain live values and focus across `840dp`.
  - **`SettingsPage.kt` + `ProfilePage.kt`**: `sharedDeleteAccountSection` hoisted above `isCompactScreen` with `confirmFieldModifier` threaded into `DeleteAccountSection`; Compact mode uses a keyed `Column(Modifier.verticalScroll(compactScrollState))` (`key("notifications")`, `key("security")`, `key("privacy")`, `key("danger_zone")`) instead of `LazyColumn`, and syncs `selectedCategoryName` across all 4 Compact sections (including Danger Zone focus/input) so Compact → Expanded transitions keep the active section mounted.
  - **`MessagingScreen.kt`**: `sharedThreadPanel` hoisted above the desktop/compact split (with `if (isCompactScreen)` outside compact `AnimatedVisibility` so the slot is never invoked twice during exit transitions, `ThreadPanelParams` identity equality on `JsChatMessage`, `composerFieldModifier` threaded to `MessageInput`, and focus clearing when compact fullscreen `ThreadPanel` opens over `ChatArea`).

### ViewModel-Hoisted Drafts, Dialogs, Scroll & Media Playback
- **Invariant Pull-to-Refresh (`TouchDetection.kt`)**: `WdwPullToRefreshBox(enabled: Boolean = true)` keeps `content()` in an invariant `Box` with native `Modifier.pullToRefresh(..., enabled = enabled)` across all 7 scrollable pages (`Home`, `About`, `Events`, `Wine`, `Blog`, `Podcasts`, `Members`), preventing `LocalIsTouchDevice` updates from unmounting screen trees or detaching PTR state.
- **Auth / Profile / Onboarding / Settings**: `OnboardingDraftState` + `isOnboardingInProgress` and `ProfileEditDraftState` are hoisted in `AuthPageViewModel` and mirrored to `DraftStorage` (hydrating on cached/`Found`/`NotFound` profile loads and `startOnboardingIfNeeded`, keeping `isVerified` strictly from server truth); `SettingsPage` hoists selected category, scroll states, all 5 modal dialogs (auto-cleaning stale passkey/unblock IDs), and `sharedDeleteAccountSection` above `isCompactScreen`.
- **Content & Media**:
  - **`WinePage`**: Per-session draft hydration (`hydratedDraftsUserKey`), dialogs scoped to `selectedWine?.id == draft.wineId`, `FlagReviewDialog` `DisposableEffect` cleanup, deduplicated `/getMyWineReview` (`lastMyReviewRequestKey`), frozen review snapshot during Compact popup exit, `wineDetailScrollState` reset + detached exit scroll state, hoisted `showShareMenu`, delete/QR modals, and movable `SearchBar`.
  - **`EventsPage`**: Unified `EventDetailPopup`, hoisted `galleryCarouselIndex` synced via `snapshotFlow`, `rememberSaveable(event.id)` `showCalendarMenu`, `EventDetailContent` `scrollState` keyed on `event.id`, async `RSVPComponent` prefill preserving edited fields + draft wipe on Cancel RSVP, safe `mediaItems.getOrNull`, `KmpVideoPlayer` `data-wdw-src` change detection + `<video>` `currentTime` restoration, gallery lightbox/index, and split `upcomingGridState`/`pastGridState`.
  - **`PodcastsPage`**: `playingEpisodeId` + `episodePlaybackSeconds` persisted to `DraftStorage` (`public:yt_time:<videoId>`), `isPausedByUser` (`autoplay=0` on paused mount + `pauseAfterReload` settle reset), `resumeAfterReload` + `sendPlay()` (`playVideo` postMessage after `seekTo` / `onReady` / transient `playerState === 2` or `5` without falsely setting `userPaused = true` during reparent reloads across `840dp`), `allow="...; fullscreen"`, `jsIsDocumentFullscreen()` `Escape` guard on compact popup dismissal, `pauseOnTabExit()`, continuous obscured auto-pause, `hasEnded` latch on `playerState === 0`, rewind-to-`0:00` + `seekTo(0)` recovery, `descriptionScrollState` reset on episode change/close, and `movableContentOf` player container across `840dp` and `F5`.
  - **`BlogPage` / `HomePage` / `AboutPage`**: Preserved Blog list & reader scroll, TL;DR state, keyed non-lazy `BlogBlockItem`s and named `codeScrollState`; hoisted Home/About dialogs, carousel indices, unified `Grid`, and layout-agnostic `GridItemReveal` keys.
- **Social, Messaging & Shared UI**:
  - **`MessagingViewModel` / `MessagingScreen`**: Hoisted per-channel/per-thread drafts (mirrored to `DraftStorage` under `user:<uid>:chat_ch:*`, `chat_th:*`, `vino_guests:*`, flushed on uid resolve and wiped cleanly in `resetLocalState()`), `sendDroppedFile(preserveDraft)` preserving active drafts/reply targets, `(channelId, parentId)` Vino scope matching (handling late HTTP arrival after WebSocket `message.new` without cross-attaching between thread and main channel), blocked-user `threadReplies` filtering, `capturedParentId` thread scroll persistence, search-guarded feed scroll/`wasAtBottom` resume, scoped `AiRewriteState` cleared on thread/edit transitions, ref-counted upload maps, and hoisted dialogs/pickers (`UnblockChannel`, `DeleteChannel`, `Forward`, `Lightbox`, `ClearConfirm`, `ChannelInfo`, `ProfilePopover`, `ReportUser` with inline error retention, and mutually exclusive Emoji/GIF pickers with offline/reconnect handling).
  - **`ContactFormDialog` / `MembersPage` / `ImageCropperDialog` / `AmbientVisuals` / `SkeletonComponents`**: `ContactFormDialog` mirrors `name`/`email`/`message` under `public:contact_form` (disabled while submitting, cleared on submit or explicit Cancel); `MembersPage` hoists scroll/detail/modal states, `lastSelectedMember` exit scroll key, and `shareConfirmationTick` timer reset; `ImageCropperDialog` uses responsive `onSizeChanged` sizing, scrollable landscape layout, `rememberSaveable` normalized crop framing, and `finally` Skia resource cleanup; `AmbientWebGlBokehLayer` invalidates stale frames on theme changes and guards `jsPrefersReducedMotion()`; `SkeletonComponents` distinguishes `ShimmerHost(active = false)` via `LocalHasShimmerHost`.

---

## Design System, Keyboard Navigation & Branded Context Menu

### Theme System & Visual Cohesion (`WdwTheme.kt`, `SharedScreens.kt`, `Footer.kt`, `LoginPage.kt`)
- **Complete Obsidian Dark & Editorial Ivory Light Palettes**:
  - Dark Mode defines every Material 3 container/surface/outline/error token (`primaryContainer = #2D1E16`, `tertiary = #800020`, `surfaceContainerLowest..Highest`, `outline`, `outlineVariant`, `error`) to eliminate default Material You purple (`#4F378B`) fallbacks.
  - Light Mode uses an Editorial Ivory palette (`LightBackground = #FAF6EE`, `LightSurface = #FFFFFF`, `LightPrimary = #F3ECDF`, `LightSurfaceVariant = #F0E8DA`, `LightOnSurface = #1C1714`, `WdwBurgundyLight = #7A1830`, `WdwOrangeLightText = #A84208`, `WdwBannerFillLight = #B84A0A`, `WdwBannerFillDark = #C24E10`) with programmatic WCAG AA (`>= 4.5:1` normal text, `>= 7.0:1` primary body text) verification across enabled/disabled buttons (`wdwPrimaryButtonColors()`, `wdwBurgundyButtonColors()`, `wdwDisabledButtonFill()`, `wdwDisabledButtonText()`), banners (`wdwBannerFill()`), accent/success/danger callouts (`wdwAccentSurface()`, `wdwSuccessColor()`/`wdwSuccessSurface()`, `wdwDangerColor()`/`wdwDangerSurface()`), and inputs (`wdwOutlinedTextFieldColors()`).
  - All auth/account screens (`LoginPage`, `OtherSignInOptionsScreen`, `ProfilePage`, `SettingsPage`, `OnboardingWizard`, `ImageCropperDialog`) bind exclusively to semantic `MaterialTheme.colorScheme.*` surfaces and ink tokens (zero hardcoded dark charcoal cards in Light Mode).
- **Framing & Navigation Chrome**:
  - `TopNavBar` frames `wdw_new_logo` inside a concentric circular warm-ivory crest medallion (`CircleShape`, `#FAF6EE` fill, `1.5.dp` ring) and hosts the Theme Toggle `IconButton` directly on Desktop, Tablet, and Mobile (removing the overlapping floating `ThemeTogglePill` FAB).
  - `Footer` / `CompactFooter` are unpinned from the root chrome and rendered inside scrollable content pages (`Home`, `About`, `Events`, `Wines`, `Members`, `Podcasts`, `Blog`), omitting footers on app-style screens (`Messaging`, `Profile`, `Settings`, `Login`) and preserving full viewport height on mobile.
  - **Dynamic Navigation & Parity**: `"Tasting Notes"` hides dynamically from `TopNavBar`, `WdwTabletNavigationRail`, and `NavDrawerContent` when `blogPosts` is empty while keeping `#blog` deep links active; `"Bubbly Chat"` is hidden on `MobileBottomNavBar` and `WdwTabletNavigationRail` while logged out; native `"Haptic Feedback"` controls are removed from `NavDrawerContent`; `#contact` opens `ContactFormDialog`; `AppNavigation` updates `document.title` per active route (`Route.toPageTitle()`).
- **Unified Editorial Modal System (`WdwModal.kt`)**:
  - `WdwModalOverlay`, `WdwModalDialog`, `WdwModalCard`, `WdwModalCrestStrip`, and `WdwModalCloseButton` unify every detail popup and utility dialog across `EventsPage`, `WinePage`, `MembersPage`, `PodcastsPage`, `HomePage`, `AboutPage`, `ContactFormDialog`, `QrCodeDialog`, `WhatsNewDialog`, and `KeyboardShortcutsDialog`.
  - Features unified `22.dp` corners, warm elevated surfaces (`#1A1617` dark / `#FFFFFF` light), hairline framing borders, `24.dp`/`16.dp` soft elevation, warm espresso scrims, content-hugging `heightIn(max = 88–90%)` sizing (eliminating empty voids on short profiles/events), `usePlatformDefaultWidth = false` on `Dialog` modals, GPU-only `scale (0.96 → 1.0)` + lift entrance, signature `3.dp` burgundy-to-orange crest strips on non-hero dialogs, full-bleed hero banners / warm-ivory bottle pedestals on Event/Wine/About modals, and pinned circular top-right dismiss pills.
- **Content Ergonomics & Discovery**:
  - **Onboarding**: `"Become a Member >>"` opens `LoginScreen(initialSignUp = true)` directly in its segmented `Sign In | Create Account` toggle with a `"What you unlock as a member"` 3-bullet benefit card; `"Already a member? Sign in"` opens `Sign In`.
  - **Home & Events**: Fixed `SingleEventOrEmptyHorizontal` / `SingleWineOrEmptyHorizontal` `.fillMaxSize()` collapse; Home falls back to `"Recent Gathering"` (`Past Highlight` + `"Browse All Gatherings →"`) from `HomePageViewModel.recentPastEvents` when `upcomingEvents` is empty; Home Spotlight gates exact birthday display behind `isMember`; `EventsPageViewModel` auto-switches once to `"Past Events"` (sorted newest-first) when no upcoming events exist while honoring manual tab switches; `EventsPage` renders a visible `"Gatherings"` heading, hides RSVP buttons on past cards, pins the modal header/Close button, guards primary RSVP CTAs and keeps a disabled `"Cancelling…"` indicator visible while a cancellation is in flight, uses `WdwModalDialog` for the hoisted Cancel RSVP confirmation, surfaces standalone `"Add to Calendar"` beside `"Share"` and `"QR Code"`, guards optional fields with `!isNullOrBlank()` + clickable `LinkAnnotation.Url` links, and adds prev/next arrows to `MediaGallery`.
  - **Wine & Podcasts**: Bottle photography sits inside `WdwWineBackdrop` (`#F7F3EC`) pedestals with `ContentScale.Fit`; wide desktop split panes (`LargeScreenWinePage`, `LargeScreenPodcastPage`) auto-preview the first matching item without mutating ViewModel selection (preserving `840dp` resize & search focus hygiene); `EpisodeVideoDetail` frames YouTube embeds/thumbnails at `aspectRatio(16f / 9f)` with episode title, guest avatar/metadata, Share/QR parity, and scrollable descriptions.

### First-Class Keyboard Navigation (`KeyboardNavigation.kt`, `Main.kt`, `AppNavigation.kt`)
- **Keyboard-Only Focus Rings**: `WdwTheme` supplies `LocalIndication provides rememberWdwFocusRingIndication(isDark)` — a delegating `IndicationNodeFactory` that wraps standard `ripple()` and draws a crisp `2.dp` rounded focus ring (`WdwOrange` in Dark, `WdwBurgundyLight` in Light) strictly when `LocalInputModeManager.inputMode == InputMode.Keyboard` (zero ring on mouse/touch clicks, zero draw cost when unfocused).
- **Skip Landmark & Focus Groups**: `SkipToMainContentButton` is mounted as the first child of the root `Box` (`zIndex(100f)`) with permanent `semantics { contentDescription = "Skip to main content" }` + `onClickLabel = "Skip to main content"` (preserving WAI-ARIA 1.2 `aria-command-name` and Lighthouse 13.8 `Accessibility: 100` / `Agentic Browsing: 100` while visually collapsed at `1.dp`/`alpha(0f)`) so the first keyboard `Tab` reveals the `"Skip to main content ↵"` pill and jumps focus directly to the main content `Box`; `TopNavBar`, `WdwTabletNavigationRail`, `MobileBottomNavBar`, `Footer`, `CompactFooter`, and `WdwConnectedToggleGroup` use `Modifier.focusGroup()`.
- **Global Shortcuts & Overlay Escape Hierarchy**:
  - `Main.kt` installs `jsInstallGlobalShortcutCaptureListener()` on `window` in capture phase **before** `ComposeViewport` mounts, intercepting `/` (focusing the active page's SearchBar on `keyup` + `beforeinput`/`keypress` suppression so zero stray `"/"` is typed) and `?` (toggling `KeyboardShortcutsDialog`) whenever no DOM editable input is focused.
  - `KeyboardShortcutController` (`LocalKeyboardShortcuts`) + `WdwOverlayEscapeHandler` (combining `NavigationBackHandler` with a priority-ordered LIFO stack) guarantee `Escape` dismisses the topmost open overlay (Gallery Lightbox `20` > Drawer `10` > Detail Modal/Sheet/Pane `5`) without triggering browser Back. `SearchBar`/`WDWSearchBar` clear text on first `Escape` and clear focus on second `Escape`.
  - `ArrowLeft` / `ArrowRight` navigate `WdwConnectedToggleGroup`, multi-item Home carousels, and `GalleryViewer`.

### Trackpad & Mouse Tab Scroll Navigation (`TabScrollNavigation.kt`, `AppNavigation.kt`, `SharedScreens.kt`, `WdwModal.kt`, `BlogPostContent.kt`, `MessagingScreen.kt`, `index.html`)
- **Single-Source Tab Ordering & Clamping**: `orderedTopLevelTabs(sizeInfo, isLoggedIn, showBlogNav)` aligns scroll order with the exact visible navigation chrome (`TopNavBar` on Desktop, `WdwTabletNavigationRail` on Tablet, `MobileBottomNavBar` on Compact). `resolveAdjacentTab` clamps cleanly at the first and last tab (no wrap-around) and excludes non-tab utility routes (`Login`, `Profile`, `Settings`).
- **Dual-Surface Gesture Handling (`Modifier.wdwTabScrollNavigation` + `TabScrollBlocker`)**: Implemented as a zero-coroutine `PointerInputModifierNode` backed by a non-recomposing `TabScrollBlocker` (`LocalTabScrollBlocker`) so inertia state survives route transitions, normalizing DOM `WheelEvent` `deltaMode` (`pixel`/`line`/`page`) via `PointerEvent.domEventOrNull` (plus a `window` `keydown`/`keyup`/`blur` Shift tracker for input drivers that omit `WheelEvent.shiftKey`) with a `scrollDelta` fallback for Compose UI tests:
  - **Page content (`TabScrollMode.HorizontalOnly`, `45 px` Safari/Chrome threshold)**: responds to two-finger horizontal trackpad swipes, mouse tilt wheels, and `Shift + wheel` (supporting both macOS `deltaX` and Windows/Linux `deltaY`), intercepting in `PointerEventPass.Initial` whenever no modal overlay is active and the pointer is outside `Modifier.wdwHorizontalScrollRegion()` child scrollers — preventing `LazyColumn` from hijacking `Shift + wheel` or jittering vertically during horizontal swipes — while enforcing horizontal axis dominance (`|dx| >= |dy| * 1.35f`) and ignoring `ctrl`/`meta`/`alt` pinch-zoom events.
  - **Navigation chrome (`TabScrollMode.AnyAxis`, `30 px` threshold)**: hovering over `TopNavBar`, `WdwTabletNavigationRail`, or `MobileBottomNavBar` allows normal vertical mouse wheel (intercepted in `Initial` on `TopNavBar`/`MobileBottomNavBar`) or horizontal trackpad scrolling to step tabs; `TopNavBar` also auto-scrolls its `horizontalScroll` row to keep the active tab centered on narrower desktop viewports (`840–1100dp`).
- **Inertia, Child-Scroll, Overlay & Browser Swipe Protection**:
  - `TabScrollGestureEngine` absorbs continuous decaying macOS/precision-touchpad momentum tails after a single switch while allowing immediate reversals (`>= 150 ms`), pauses (`>= 140 ms`), and discrete mouse-wheel notches.
  - Horizontal child scrollers (`BlogPostContent` code blocks, `MessagingScreen` Vino card `LazyRow` & smart-reply strip) attach `Modifier.wdwHorizontalScrollRegion()` so `TabScrollNavigationNode` yields to them in `PointerEventPass.Main` and suppresses coasting edge-overshoot via `onChildConsumed`; `WdwModalOverlay` registers `RegisterTabScrollModalBlock()` + `Modifier.blockTabScrollPropagation()` so inline detail popups block background tab switching without impeding modal scrolling; root dialogs, mobile drawer, onboarding (`isNewUser`), logout, and fullscreen video disable tab scroll automatically.
  - `index.html` sets `overscroll-behavior-x: none` on `html, body` and `#wdw-app`, paired with `preventDefault()` on handled horizontal/nav wheel events to prevent macOS/Windows browsers from hijacking horizontal trackpad swipes for Back/Forward history navigation.
- **Directional Nav3 Transitions**: Scroll-triggered tab switches apply a directional `slideInHorizontally` + `fadeIn` / `slideOutHorizontally` + `fadeOut` transition (`28%` viewport travel, clipped via `.clipToBounds()` on the content container) in `NavDisplay`, falling back to crisp fade transitions when `prefers-reduced-motion: reduce` is active or when navigating via click/deep-link/back. Documented in `KeyboardShortcutsDialog` (`Swipe / Shift+Scroll`).
- **Discovery & Live Swipe Feedback (`TabScrollEdgePeekIndicator`, `TabScrollDiscoveryPill`)**:
  - **`TabScrollEdgePeekIndicator`**: Zero-cost while idle and hidden at clamped boundaries; when a horizontal swipe crosses `4 px`, slides a high-contrast WDW pill in from the target left/right edge (`55 ms` fade / `90 ms` slide, reduced-motion aware) displaying the destination tab label (`Route.toTabLabel`) with a GPU `graphicsLayer` `scaleX` progress bar (`3.5.dp`) tracking `0f..1f` toward the `45 px` trigger threshold, auto-fading cleanly after `300 ms` if abandoned.
  - **`TabScrollDiscoveryPill`**: Desktop-only (`!jsIsCoarseTouchOnlyDevice()`), never composed on Frame 0; appears once after a `3 s` post-settle delay when no modal is blocking, displaying *"Tip: Swipe sideways, Shift + scroll, or scroll the top bar to switch tabs"* with a `×` dismiss button, auto-dismissing after `8 s` or immediately on the user's first tab-scroll switch, and persisting `"wdw_tab_scroll_tip_seen_v1"` in `localStorage`.

### Branded Right-Click Context Menu (`WdwTextContextMenu.kt`, `Main.kt`, `MessagingScreen.kt`)
- `Main.kt` (and `WdwTextContextMenuProvider`) sets `ComposeFoundationFlags.isNewContextMenuEnabled = !jsIsCoarseTouchOnlyDevice()` so fine-pointer/desktop devices route right-click and text-selection menus through `LocalTextContextMenuDropdownProvider` and `LocalTextContextMenuToolbarProvider`, while touch-only mobile browsers keep standard touch text selection; layout coordinates are stored in a non-invalidating `AnchorCoordinatesRef` (zero root recompositions on mobile `dvh` inset/layout passes).
- **Mobile Boot, WebKit Single-Fetch & Service Worker Hardening (`build.gradle.kts`, `index.html`, `sw.js`)**:
  - Removed `<link rel="preload" as="fetch" crossorigin>` tags for `.wasm` and `composeResources` (whose `credentials="omit"` mismatched Webpack/Skiko's `credentials="same-origin"` in WebKit, causing Safari/iOS to download both `.wasm` bundles twice — `32.4 MiB` total).
  - Deferred `registerWdwSw()` until after `window.__wdwOnSplashDismissed` (`+3 s` repeat / `+5 s` cold, `25 s` fallback) so Service Worker updates never steal cellular bandwidth during Wasm boot; `sw.js` verifies HTML contains `COMPOSE_APP_URL` before updating `STATIC_CACHE`'s `/index.html` and skips already-cached URLs during `precacheUrl`.
  - Replaced blind 12 s splash dismissal with staged slow-network status (`10 s` / `22 s`), boot `error`/`unhandledrejection` messaging, **Reload** + **Reset Cache** recovery actions, and per-`<canvas>` `webglcontextlost` recovery overlays so mobile devices never land on a silent white screen.
- `WdwTextContextMenuProvider` renders `WdwContextMenuCard` inside a non-focusable `Popup(PopupProperties(focusable = false))` so underlying text focus and selection stay intact:
  - Features WDW surface/border theming (Dark `#1A1617` / Light `#FFFFFF`), burgundy-to-orange gradient crest strip, custom icons (`ContentCut`, `ContentCopy`, `ContentPaste`, `SelectAll`, `AutoAwesome`, `WineBar`), OS-aware shortcut hints (`⌘X`/`⌘C`/`⌘V`/`⌘A` on Apple platforms, `Ctrl+...` elsewhere), hover highlights, and full capture-phase keyboard traversal (`↑`/`↓`/`Enter`/`Esc`).
  - Custom app actions (such as Chat composer's `"Improve with Vino"` and `"Add Wine Flair"` in `MessagingScreen.kt`) attach typed metadata via `WdwContextMenuActionKey` passed to public `TextContextMenuBuilderScope.item(...)` (`wdwAction(...)`), avoiding all internal CMP 1.13 `TextContextMenuComponent` APIs.

---

## CI, Accessibility, Agentic Browsing & Performance Guardrails (`AGENTS.md`, `SKILLS.md`, `.github/workflows/ci.yml`)
- **CI Parity & Past Failure Prevention**: Every branch mirrors `.github/workflows/ci.yml` locally in `TZ=UTC` (`0` `!!`, `0` `GlobalScope`, `0` hardcoded Google API keys — note `git grep` scans all tracked files including `.md` docs, `0` Kotlin warnings, 100% Playwright Chromium + WebKit pass with `timeout.set(2.minutes)` and `wasmJsBrowserTest` serialized before `compileProductionExecutableKotlinWasmJs` / `wasm-opt`, `JSJoda` `doFirst` guard, Temurin JDK 17 compatibility, `on: push: branches: ["**"]`, `--stacktrace` on Gradle runs, and 3-attempt Playwright Linux `install-deps` retries).
- **Lighthouse 13.8 Regression Gate (Desktop & Mobile)**: UI, navigation, HTML, and boot changes are audited via local `npx --yes lighthouse` requiring **Accessibility `100`**, **Agentic Browsing `100` (`4/4`: `agent-accessibility-tree`, `CLS = 0`, `llms-txt`, `ard-schema`)**, **Best Practices `100`** (`0` console errors / CSP issues), and Performance within baseline budgets (Desktop `>= 90` / TBT `<= 100 ms`, Mobile `>= 75` / TBT `<= 650 ms`), while preserving WebKit single-fetch `.wasm` loading, lazy bridges/App Check/SW, flat GPU-free `#wdw-splash`, and Frame 1–3 SwiftShader-safe Home rendering.



