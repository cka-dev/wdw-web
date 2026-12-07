# Wine Down Wednesday (WDW) Web Architecture and Features

This document provides a detailed overview of the architecture, features, and technical implementation of the `wdw-web` project.

## 1. Project Overview
`wdw-web` is a web application built using **Compose Multiplatform for Web (Kotlin/Wasm)**. It serves as the web presence for "Wine Down Wednesday," offering features like event management, membership details, podcast listings, and wine catalogs.

## 2. Architecture

### Technology Stack
- **Build Tool**: Gradle `8.14.2`
- **Language**: Kotlin `2.5.0`
- **UI Framework**: Compose Multiplatform `1.13.0` (WasmJs target) — native `HtmlElementView` DOM embedding, `enableBrowserWindowInsets = true` (`ComposeViewport` config in `main.kt`), and `preloadFont()` (`App.kt`)
- **Navigation**: Jetpack Navigation 3 (`org.jetbrains.androidx.navigation3:navigation3-ui:1.2.0` Stable) with `rememberSaveableStateHolderNavEntryDecorator()`
- **Lifecycle**: `androidx.lifecycle` `2.11.1` (ViewModel + Compose runtime)
- **Icons**: `material-icons-core` + custom vector icons in `ui/icons/WdwIcons.kt` (`material-icons-extended`, Material 2, and KSP are not used)
- **Dependency Injection**: Koin `4.2.2` (manual wiring in `KoinModules.kt`; KSP annotations are not used)
- **Networking & Serialization**: Ktor Client `3.6.2` + `kotlinx-serialization` `1.13.0` (`JsonInstanceProvider` with `ignoreUnknownKeys = true`, `coerceInputValues = true`, `isLenient = true`, `encodeDefaults = true`)
- **Authentication**: Hybrid Model (Multi-Passkey WebAuthn + Server-Side Password Validation + Firebase ID Token Bearer auth)
- **Messaging**: Stream Chat SDK (with custom Cloud Function token generation and `isTestUser` channel/user isolation)
- **Emoji Rendering**: Emoji.kt (Noto vector images for Wasm, where system emoji fonts are unavailable)
- **Image Loading**: Coil `3.6.3` (`setSingletonImageLoaderFactory` in `CoilConfig.kt` configured with a dedicated lightweight Ktor `HttpClient()` without JSON `ContentNegotiation` via `KtorNetworkFetcherFactory`, 25% memory cache, crossfade, unified `WdwAsyncImage` with synchronous memory-cache hit detection, explicit decode `Size` caps, and normalized `memoryCacheKey`s, plus upcoming-sorted above-the-fold prefetching in `AppNavigation.kt`)
- **Image Serialization**: `ImageBitmapSerializer` encodes bitmaps as JPEG (quality 80) for upload payloads
- **Backend**: Firebase Cloud Functions (Node.js 22) with lazy-loaded `sharp` for server-side image optimisation (resize, WebP conversion, immutable cache headers) and Brotli/Gzip + `ETag`/`304` + `config/contentVersion` versioned caching (`http_cache.ts`, `content_version.ts`). Latency-critical endpoints (`getInitialData`, `fetchUserProfile`, `streamWebhook`) use `minInstances: 1` for warm starts.
- **Startup & Offline-First Architecture**: Inline dark (`#0B0708`) burgundy/gold HTML splash screen (`#wdw-splash` in `index.html`, using 2.7 KB `wdw_splash_logo.webp`), Gradle `wasmJsBrowserDistribution` task stamping a deterministic `<appVersion>-<hash>` build tag across `index.html` `?v=` and `sw.js` `APP_VERSION` plus idempotent `<link rel="preload" as="fetch" type="application/wasm">` tags inside persistent `<!-- __WASM_PRELOADS_START__ -->...<!-- __WASM_PRELOADS_END__ -->` markers (filtered strictly to `.wasm` files referenced by `composeApp.js`), high-priority `<link rel="preload" as="script">` for `composeApp.js` (executed last after all bridge scripts), prod-only speculative early `/api/initialData?platform=web&compact=1` fetch in `index.html`, unified root Service Worker (`sw.js` wrapping `/firebase-messaging-sw.js` with `SKIP_WAITING` update-banner coordination, strict status/redirect/MIME validation, precached boot scripts + pinned `gstatic` Firebase `11.2.0` ESM modules, gated offline `/index.html` fallback, `event.waitUntil`, and serialized `trimCache`), Safari-hardened IndexedDB SWR persistence (`cache-bridge.js` + `LocalCacheStore.kt`), and `NetworkMonitor.kt` (`isOnline`, `onReconnect`, `onTabVisible`).
- **State Management**: MVVM (Model-View-ViewModel) using Kotlin Coroutines and Flow with Stale-While-Revalidate hydration, optimistic UI mutations with rollback, and draw-phase shimmer skeletons (`SkeletonComponents.kt`).

### Project Structure
The project follows a clean architecture approach concentrated in the `wasmJsMain` source set, with unit tests in `wasmJsTest`:

- **`composeApp/src/wasmJsMain/kotlin/net/winedownwednesday/web/`**:
    - **`composables/`**: UI components, zero-recomposition shimmer skeletons (`SkeletonComponents.kt`), sized image loader (`WdwAsyncImage.kt`), dialogs (`EventPromoDialog.kt`, `WhatsNewDialog.kt`, `QrCodeDialog.kt`), navigation (`AppNavigation.kt`), and screen layouts.
    - **`viewmodels/`**: Business logic and UI state management.
    - **`data/`**: Core domain models (`Event.kt`, `Wine.kt`, `Member.kt`, `Episode.kt`, `AboutItem.kt`, `MediaItem.kt`, `EventType.kt`, `MediaType.kt`).
        - **`cache/`**: Persistent IndexedDB/localStorage SWR cache wrapper (`LocalCacheStore.kt`) bridging `cache-bridge.js`.
        - **`models/`**: Request/response DTOs and feature models (`InitialDataResponse.kt`, `UserProfileData.kt`, `FeatureFlags.kt`, `BlogPost.kt`, `AuthDTOs.kt`, `EventPromo.kt`, `WhatsNew.kt`, `PasskeyInfo.kt`, `RSVPRequest.kt`, `WineReview.kt`, `StreamTokenResponse.kt`).
        - **`network/`**: Ktor client configuration (`KtorClientInstance.kt`), `ApiService.kt`, `RemoteDataSource.kt`, `CloudFunctionUrls.kt` (origin-aware same-origin `/api/*` routing with automatic Cloud Functions fallback), and `NetworkMonitor.kt`.
        - **`repositories/`**: Main SWR data access point (`AppRepository.kt`).
    - **`ui/icons/`**: `WdwIcons.kt` custom vector icons (replacing `material-icons-extended`).
    - **`utils/`**: Date parsing & formatting (`EventDateUtils.kt`), plus `utils.kt` (`NanpVisualTransformation`, `formatPhoneNumber`, `isSafeExternalUrl`).
    - **`di/`**: Koin module definitions.
    - **`FirebaseBridge.kt`**: Kotlin external declarations for JavaScript Firebase interop.
    - **`WebAuthn.kt`**: Kotlin wrapper for the WebAuthn JavaScript bridge.
    - **`AiBridge.kt`**: Kotlin external declarations for the AI bridge (on-device + cloud inference).
    - **`StreamBridge.kt`**: Kotlin external declarations for Stream Chat JS SDK.
    - **`YoutubeBridge.kt`**: Kotlin external declarations for the positioned YouTube iframe player.
- **`composeApp/src/wasmJsTest/kotlin/net/winedownwednesday/web/`**:
    - **`ContractSerializationTest.kt`**: Backend JSON contract & round-trip tests (8 tests: `Event`, `Wine`, `UserProfileData`, `BlogPost`, `ChangePasswordRequest`, `CatchUpSummary`, `InitialDataResponse`).
    - **`OfflineCacheTest.kt`**: Offline-first SWR & guard unit tests (9 tests: envelope round-trip, staleness, compact `InitialDataResponse`, corrupt-envelope rejection, early `304`/compact guards, `updatedAt`-guarded compact blog merge, unloaded `blockedUsers` mutations, targeted per-`eventId` RSVP rollback, and `NetworkMonitor` visible-reconnect transition).
    - **`UtilsAndMathTest.kt`**: Pure utility tests (7 tests: `NanpVisualTransformation`, `CalendarUtils`, `EventDateUtils`, carousel modulo bounds, `isSafeExternalUrl`). Total WasmJs suite: **24 unit tests**.

### JS Interop & Security
Since the project runs on Wasm, it interacts with JavaScript libraries via bridge scripts in `composeApp/src/wasmJsMain/resources/`.

#### Gitignored Bridges (Contain Config/Secrets — `.example` Templates Committed)
To prevent leaking project identifiers and credentials, four JS files are excluded from version control and provisioned locally from `.example` templates:
- **`firebase-bridge.js`**: Bridges Kotlin to Firebase JS SDK (Auth, App Check, FCM). Template: `firebase-bridge.js.example`.
- **`firebase-messaging-sw.js`**: Firebase Messaging Service Worker for background web push. Template: `firebase-messaging-sw.js.example`.
- **`webauthn-bridge.js`**: Utility functions for WebAuthn cryptography. Template: `webauthn-bridge.js.example`.
- **`stream-bridge.js`**: Bridges Kotlin to Stream JS SDK (channels, messages, presence, `isTestUser` isolation). Template: `stream-bridge.js.example`.

#### Tracked Bridges & Offline Scripts (No Secrets — Committed Directly in Git)
- **`sw.js`**: Unified root Service Worker (imports `/firebase-messaging-sw.js` safely inside `try/catch`). Uses `SKIP_WAITING` banner coordination (no eager `skipWaiting()` mid-session), strict `status === 200 && !redirected` + `Content-Type` MIME validation (rejecting `text/html` SPA fallbacks on static assets), `NetworkFirst` for HTML navigations with an offline `/index.html` fallback gated on cached `composeApp.js` (otherwise serving a `503` offline page), `CacheFirst` for `<appVersion>-<hash>`-stamped boot scripts, `.wasm`, fonts, and pinned `https://www.gstatic.com/firebasejs/11.2.0/*.js` ESM SDKs (precaching boot scripts + `firebase-app.js`/`firebase-auth.js`), plus a bounded 180-entry `CacheFirst` cache for Firebase Storage images with `event.waitUntil` writes and a serialized `trimCache` lock while bypassing authenticated/mutating endpoints.
- **`cache-bridge.js`**: Safari-hardened IndexedDB persistence layer (`wdw_offline_cache_v1` with `localStorage` fallback, `db.onclose`/`onversionchange`/`req.onblocked`/`tx.onabort` handling, and single `InvalidStateError` reopen retry) powering instant SWR hydration of `initialData`, per-article `blogPost` bodies, `wineReviews`, per-user `UserProfileData`, recent Stream Chat channels/messages, and post-write atomic ETag mirroring (`wdw_initial_data_etag`, cleared on write failure).
- **`ai-bridge.js`**: AI inference bridge implementing three-tier hybrid architecture — prefers modern Chrome Built-in AI globals (`LanguageModel`, `LanguageDetector`, `Translator`) gated on `availability() === "available"` (non-blocking warmup on `"downloadable"` with user activation; never permanently disabling on `"downloadable"`/`"downloading"`/`NotAllowedError`), coalesced in-flight handle creation, `.destroy()` cleanup with a 5-pair LRU translator cap, `"unknown"`/`"und"` + same-language short-circuiting, and validated Tier-1 smart-reply JSON with legacy `window.ai`/`window.translation` fallback → server-side Gemini 3.1 Flash Lite (`aiInfer`) → dedicated bot/summarization endpoints.
- **`youtube-bridge.js`**: Manages the positioned privacy-enhanced `youtube-nocookie.com/embed` iframe player for `PodcastsPage.kt` (`showPlayer`, `updatePosition`, `hidePlayer`), mounted strictly on click behind a zero-iframe YouTube thumbnail facade (`i.ytimg.com/vi/<id>/hqdefault.jpg`).
- **Native DOM Video (`HtmlElementView`)**: Event gallery videos in `EventsPage.kt` (`KmpVideoPlayer`) render directly via Compose Multiplatform `HtmlElementView` (`<video>` element with explicit `factory`, `update`, and `onRelease` cleanup).

## 3. Key Features

### Authentication & Identity (Unified Strategy)
- **Shared Backend Logic**: All authentication and credential management (except Passkey verification) happens server-side via Cloud Functions. Both the main web client and the Admin Dashboard share the same endpoints for `changePassword` and `linkPasswordToAccount`.
- **Custom Token Pattern**: Upon successful validation (Password or Passkey), the backend returns a Firebase Custom Token. The client uses `signInWithCustomToken` to establish the Firebase session.
- **Bearer Auth Enforcement**: Authenticated endpoints attach `Authorization: Bearer <idToken>` (alongside `X-Firebase-AppCheck` when available), including Profile (`fetchUserProfile`, `updateUserProfile`), FCM (`registerFcmInstanceId`, `unRegisterFcmInstanceId`), Password management (`linkPasswordToAccount`, `changePassword`), RSVP (`addRsvpToEvent`, `cancelRsvp`), Passkeys (`generatePasskeyRegistrationOptions`, `verifyPasskeyRegistrationWithToken`, `getPasskeys`, `deletePasskey`, `renamePasskey`), Stream token (`generateStreamToken`), Moderation (`blockUser`, `unblockUser`, `flagUser`, `flagMessage`, `getBlockedUsers`), Wine Reviews, and `deleteAccount`.
- **Multi-Passkey Support (`passkeyEnhancements` flag)** & **Auto Passkey Prompt (`autoPasskeyPrompt` flag)**:
    - Biometric/Hardware key login scoped to the production domain. **Whitelisting Requirement**: For passkeys to function on the Admin Dashboard, the origin `https://admin.winedownwednesday.net` must be explicitly whitelisted in the backend's `expectedOrigins`.
    - Users can register multiple passkeys across devices, view saved passkeys with platform-specific icons (`PasskeyInfo` via `GET /getPasskeys`), rename passkeys (`POST /renamePasskey`), and delete passkeys (`POST /deletePasskey`).
    - When `autoPasskeyPrompt` is enabled, `PasskeyPromotionDialog` in `AppNavigation.kt` prompts authenticated password-only users to set up a passkey (participating in the modal priority chain: `WhatsNew > Passkey > EventPromo`).
- **Device Tracking**: `fetchUserProfile` (`UserProfileRequest`) and `generateStreamToken` send explicit `{ platform: "web", appVersion: BuildConfig.VERSION }` metadata, and web FCM devices are registered via `registerFcmInstanceId` whenever notification permission is already granted or enabled from Chat (no uninvited browser permission prompts).
- **Universal Credential Management**: Both Web and Admin clients offer a dynamic "Settings/Profile" UI that adapts based on user capabilities (e.g., "Add Passkey", passkey list management, password linking for passkey-only accounts, and password change when a password exists).
- **Password Support**: Standard email/password login, registration, and management via Ktor/React API calls.

### Firebase Cloud Messaging (Web Push)
- **Service Worker**: `firebase-messaging-sw.js` handles background notifications when the app tab is closed.
- **Foreground Notifications**: `onMessage` handler in `firebase-bridge.js` displays browser notifications with a two-tone audio chime when the tab is open.
- **Permission Flow**: The app requests notification permission upon successful login via the `FirebaseBridge`.
- **Token Registration**: FCM tokens are fetched and registered with both the backend (for admin/event notifications) and Stream Chat (for chat push notifications via `addDevice`).
- **Stream Push Integration**: Stream uses a Firebase push provider named `wdw` with service account credentials to send chat push notifications via FCM when users are offline.
- **Cleanup**: Tokens are automatically unregistered from the backend upon logout.

### Content Modules
- **Event Management & RSVP**: List view with server-first RSVP submission (`addRsvpToEvent` returning `ApiResult<Unit>` with `Authorization: Bearer <idToken>`) and **RSVP Cancellation** (`cancelRsvp` with Bearer auth, gated by `rsvpCancellation` flag) for authenticated users, featuring strict admin-side validation, `rsvpDeadline` enforcement, chronological descending default sorts, and native `HtmlElementView` `<video>` playback in event galleries (`KmpVideoPlayer`).
- **Content Sharing & Deep Linking**: All major content types (Events, Wines, Members, Blog, Podcasts) support sharing via `ShareUtils.kt`:
    - **Share URLs**: Path-based format (`/share/event/123`) routed through the `serveOgPreview` Cloud Function, which responds with **HTTP `200` HTML** containing dynamic Open Graph / Twitter Card meta tags plus a `<meta http-equiv="refresh">` redirect to the SPA hash deep link (`/#events?eventId=123`). Returning `200` HTML with meta-refresh works reliably across both social link crawlers and real browsers.
    - **Desktop**: Copies bare URL to clipboard via `navigator.clipboard.writeText()`. Native `navigator.share()` is restricted to mobile devices (touch + narrow viewport) to avoid macOS share sheet UX issues.
    - **Deep-link resolution**: `AppNavigation` captures `window.location.hash` synchronously at composition time (before any `LaunchedEffect` can strip query params), parses `eventId`/`wineId`/`memberId`/`postId`/`podcastId`, and sets `pending*Id` StateFlows on the respective ViewModels. Each page's `LaunchedEffect` watches both the data list and the pending ID, auto-selecting the matching item once data arrives, and clears stale query params via section-guarded `replaceState` on dispose.
    - **QR Codes**: `QrCodeDialog.kt` generates branded QR codes (orange dots, WDW logo, dark background) via the `qr-code-styling` CDN library.
    - **Calendar Integration**: `CalendarUtils.kt` generates Google Calendar links and RFC 5545 `.ics` file downloads (CRLF line endings, `UID`, `DTSTAMP`, midnight rollover for ≥ 10 PM events, exclusive `+1 day` all-day `DTEND`).
    - **Member sharing**: Gated behind authentication — share button only visible to logged-in users.
- **Member Directory & Spotlight**: Directory of community members, highlighting a carousel of spotlighted members. The spotlight system (v2) is driven by weekly ISO-week keys, automated birthday prioritization with 30-day retroactive grace period for new members, a round-robin fallback queue, and manual admin override. Supports multiple simultaneous spotlights — when two or more members qualify (e.g., same-month birthdays), all are shown in an auto-scrolling carousel with dot indicators. Selection is handled by a daily Cloud Scheduler function (`rotateSpotlightScheduled`, 9:05 AM ET); the public `getMemberSpotlight` endpoint is read-only. Core logic lives in `functions/src/apis/spotlight.ts`.
    - **Contact Info Gating**: Email, phone, and birthday fields are gated behind confirmed membership status (`userProfileData?.isMember == true && LoginUIState.Authenticated`). Non-members see an italic placeholder: "Contact details visible to members only". Name, role, profession, company, interests, and wines remain public.
    - **`MemberAvatar` Composable** (`MembersPage.kt`): Reusable avatar with initials loading/error fallback. Uses a Coil 3 `ImageRequest` capped at `Size(320, 320)` (`Scale.FILL`) with a shared `memoryCacheKey("$imageUrl#avatar320")` so `MemberCard` (80dp), `MemberDetailPane` (160dp), and chat @mention rows (28dp) share the same decoded bitmap in memory with zero network re-fetches on selection; full-photo zoom uses a separate `Size(1200, 1200)` request. Renders a `CircleShape` initials badge (`WdwOrange` translucent background, font at 35% diameter) underneath while loading or on missing/failed URLs. Similarly, `EventsPage` cards cap decode size (`Size(800, 450)`) and render `Res.drawable.placeholder` while loading or when `imageUrl` is blank.
    - **Emeritus Section**: Members with `isEmeritus: true` (set via admin CRUD) are partitioned into a dedicated "Emeritus" section at the bottom of the Members page, after Guests. Emeritus members are separated from their regular membership type (Leader/Member/Guest). Cards use the same visual style with a `🎖 Emeritus` badge (WdwOrange accent on translucent background). The section is only rendered if emeritus members exist. Model: `Member.kt` includes `val isEmeritus: Boolean = false` (defaults to false for backward compatibility). Logic: `MembersPageViewModel.loadMembers()` checks `isEmeritus` before `memberType`.
- **Blog Engine**: A rich-text publishing system where content is served from Firebase as structured JSON `ContentBlock` arrays (including `paragraph`, `heading`, `image`, `quote`, `list`, `divider`, `code`, and forward-compatible `Unknown` fallback), rather than raw HTML, permitting lazy block-by-block Compose UI rendering (`LazyListScope.blogContentBlocks`) across platforms. Startup loads compact post summaries via `getInitialData?platform=web&compact=1`, and opening an article fetches the full `content` blocks on demand via `getBlogPost` (cached in IndexedDB).
    - **On-Demand Blog TL;DR Summarizer**: When a blog post body is loaded, a collapsed `"✨ TL;DR"` pill appears below the author line without firing an eager LLM request. Clicking the pill extracts the post's text blocks and calls `aiInfer` (`task: "summarize"`), showing a 3-line shimmer skeleton while generating and caching the 3-bullet summary in memory and IndexedDB.
- **Wine Catalog & Ratings**: A catalog of featured wines with aggregated ratings and user reviews.
    - **Review System**: Authenticated users can leave 1-5 star ratings and written reviews (max 500 chars). The system pins the logged-in user's own review to the top, allowing for edits and deletions.
    - **Soft-Delete Moderation**: Admins can remove inappropriate reviews. Instead of hard deletion, removed reviews are flagged (`flagged: true`) and hidden from the public feed. The original author still sees their review but with editing disabled and a red warning banner containing a `moderationNote` from the admin.
    - **User Flagging**: Community members can flag inappropriate reviews for admin attention. The system guards against duplicate reports and utilizes the shared `moderation_flags` collection to feed the admin dashboard.
    - **Vino Wine Recommendations** (`recommendWines` Cloud Function): On The Cellar page, a collapsed "✨ Vino's Picks" pill is silently auto-fetched on login via `LaunchedEffect`. Expands to compact `surfaceVariant` cards with WdwOrange left accent, capped at `widthIn(max=500dp)`. **Zero-signal guard**: returns empty if the user has no wine reviews *and* no attended events — prevents hallucinated preferences for new members.

### Messaging (Real-time Chat)
- **Stream Chat Integration**: Real-time communication for members via Stream Chat SDK.
- **Token Infrastructure**: Secure authentication using a dedicated `generateStreamToken` Cloud Function that verifies Firebase ID tokens, receives `{ platform: "web", appVersion: BuildConfig.VERSION }`, and returns `{ token, isTestUser }`. Profile image URLs are sanitized before being passed to Stream to filter out CORS-unfriendly sources (e.g., Google's default avatar `google.com/images/branding/`).
- **Tiered Channel Access & Test/Prod Isolation (`isTestUser`)**: The `generateStreamToken` function looks up the user's `memberType` and `isTestUser` status from Firestore and assigns channels accordingly:
  - **Community Lounge** (`wdw-community`): All authenticated production users (GUEST, MEMBER, LEADER).
  - **Test Community Lounge** (`wdw-community-test`, subtitle "Test Users"): All authenticated test users (`isTestUser == true`). `StreamBridge.joinCommunityChannel` gates strictly on `client.user.isTestUser` (no dual-channel watching or 403 errors), and `searchUsers`/`queryAllUsers` isolate test users to test users and production users to production users.
  - **Members Circle** (`wdw-members`): MEMBER and LEADER only.
  - **Leaders Room** (`wdw-leaders`): LEADER only.
- **Logout Disconnect**: Every logout / sign-out path disconnects Stream Chat (`StreamBridge.disconnectUser()`) and resets `MessagingViewModel` singleton state (channels, messages, unread counts, and active listeners) so subsequent logins never inherit stale sessions.
- **Smart Chat Timestamps & `@all` Mentions**:
  - **`chatTimestamps` flag**: Enables smart contextual timestamps in both the main message feed and thread replies.
  - **`mentionAll` flag**: Synced to `StreamBridge.mentionAllEnabled` in `AppNavigation.kt`, enabling `@all` autocomplete and broadcast mention extraction in community channels.
- **Admin Role Syncing**: Firebase `isAdmin` flag from the `users` Firestore collection is synced to Stream's role system. Admin users receive the Stream `admin` role, granting moderation powers (ban, remove members, delete messages).
- **JS Bridge (Web)**: Leverages the established JS interop pattern to maintain a lightweight Wasm bundle while utilizing the full Stream Browser SDK.
- **Bot-Aware DM Detection**: The `_mapChannelData` function in `stream-bridge.js` uses a bot-filtered member count (`_botUserIds: ['vino-bot']`) to correctly identify DMs. A channel is classified as a DM when it has no explicit name AND either `allMembers.length === 2` (user+human or user+bot) OR `humanMembers.length === 2` (human DM where a bot was added later). For the "other user" display (name, avatar, online), it prefers a human member and falls back to the bot.
- **Image URL Sanitization**: `_sanitizeImageUrl()` in `stream-bridge.js` filters out CORS-unfriendly URLs (Google default avatars) before they reach the UI. Applied to all image touchpoints: messages, channel data, user search results, and channel members.
- **Inline Replies**: Users can drag/swipe a message right (or tap Reply) to reply to specific messages; the reply bubble shows a quoted preview of the parent message with an accent border. A stylized, elevated reply banner appears above the input when composing.
- **Emoji Reactions**: Tap-accessible emoji picker (👍❤️😂🔥🎉) on each message with immediate optimistic UI updates and automatic rollback on failure (zero artificial post-mutation delay). WhatsApp-style reaction chips with counts are anchored overlapping the bottom edge of the message bubbles.
- **Expanded Emoji Picker**: Full emoji suite with 270+ emojis across 7 categories (Smileys, Gestures, Animals, Food, Activities, Hearts, Symbols) with category search.
- **Message Editing**: Users can edit their own messages via the ✏️ button. Input switches to edit mode with pre-filled text, a blue "Editing message" banner, and a ✓ Save action. Uses Stream's `updateMessage()` API.
- **Scroll-to-Bottom FAB**: A floating circular button with ↓ arrow and orange unread badge appears when scrolled up. Smart auto-scroll only scrolls on new messages when already at the bottom; otherwise increments the unread counter.
- **Date Separators**: Centered pill-shaped date labels ("Today", "Yesterday", or "Mar 12, 2026") appear between messages from different dates.
- **Online Presence Indicators**: Green dots on message avatars and DM channel list avatars show when users are currently online. Uses Stream's `presence: true` subscription.
- **Thread View**: Clicking the reply count on a message opens a right-side panel showing the parent message preview and all threaded replies. Users can send new replies within the panel. Uses Stream's `getReplies()` and `sendMessage()` with `parent_id`.
- **File Attachments**: Users can attach and send any file type (PDF, docs, spreadsheets, etc.) via the file picker. Files are uploaded using Stream's `channel.sendFile()` and rendered as downloadable cards with file-type icons (📄/📊/📎), filename, and human-readable file size. Clicking a file card opens it in a new tab.
- **Pinned Messages**: Any message can be pinned/unpinned via a 📌 pushpin button in the action row. Pinned messages display a "📌 Pinned" indicator in orange next to the sender name. Uses Stream's `client.pinMessage()`/`client.unpinMessage()` API.
- **GIF Search**: A "GIF" button in the message input opens a 3-column grid search panel powered by the Tenor GIF API. Users search for GIFs and click to send them as image attachments via `sendGiphyMessage()`. GIFs display with a "GIF ▶" badge and open in an in-app lightbox on click.
- **Image Lightbox**: Clicking any image or GIF attachment opens a full-screen dark overlay (`ImageLightboxDialog`) with the image displayed at full resolution. Includes a close button (X) and click-outside-to-dismiss.
- **Link Preview Polish**: URL attachments are rendered as styled OG cards with a blue accent bar on the left, extracted domain name with 🔗 icon, 140dp OG image, bold title, muted description, and a max width of 300dp.
- **File Attachment Cards**: File attachments render as compact cards with a color-coded accent bar (red=PDF, blue=DOC, green=XLS, orange=PPT, purple=ZIP), file extension badge, file name, size, file type label, and download icon.
- **Drag & Drop File Upload**: Files can be dropped directly into the chat area. Callback-driven JS event listeners (`setupDragDrop` / `clearDragDropCallbacks`) handle `dragover`/`dragleave`/`drop` events idempotently with zero polling. A "📎 Drop file here" overlay with an orange dashed border appears during drag.
- **User Profile Popover**: Clicking a user's avatar in the message list opens a `UserProfilePopover` dialog. If the user is a registered member, it shows their profile picture, role badge (LEADER/MEMBER/GUEST), profession/company, interests, and favorite wines via `LocalMembers` CompositionLocal. Falls back to basic chat info for non-members.
- **Channel Info Panel**: An ℹ️ button in the chat header toggles a panel showing the channel name, member count, and a scrollable list of members with avatars, online status indicators, and role badges (admin/owner).
- **Message Forwarding**: A ↪️ button in the message action row opens a dialog with a searchable list of channels. Selecting a channel forwards the message text with a "↪️ Forwarded:" prefix.
- **Emoji Skin Tone Selector**: A row of 6 skin tone circles (default yellow + 5 Fitzpatrick modifiers) appears at the top of the emoji picker. Selecting a skin tone applies it to all hand/gesture emojis in the "Gestures & Body" category.
- **Message Caching & Stream Efficiency**: Channels and the last 30 messages per channel are persisted per-user in IndexedDB under sanitized Stream user IDs (cleared on logout) and cached in memory. `stream-bridge.js` tracks a per-session `_fullHistoryLoaded` `Set` so the first `getMessages()` per channel hydrates 50 messages once while subsequent refreshes read `channel.state.messages`, forwards `connection.recovered` and `channel.truncated` events for reconnect/truncate recovery, supports `forceRefresh` in `getChannelMembers()` (`queryMembers` on Channel Info open), uses `channel.getPinnedMessages({ limit: 50 })`, guards `channel.watch()` with `if (!channel.initialized)`, and deduplicates `onMessageNew` listeners. `MessagingViewModel` skips `joinCommunityChannel()` only when the user's expected community channel (`isTestUser`-matched) is already present, calls `markRead()` only when `unreadCount > 0`, debounces New Chat user search (250ms + session cache guarded against empty/disconnected poisoning), auto-reconnects via `NetworkMonitor.onReconnect`, and shares a 60s `ApiResult`-backed `blockedUsers` `StateFlow` in `AppRepository` (session-generation-guarded and observed by both Chat and Settings).
- **Draggable Split Pane**: The channel list / chat area split is user-resizable via a draggable divider (20%-50% range).
- **Mobile Responsive**: On compact screens, the channel sidebar and chat area toggle between full-width views with a back button. Padding and elevation are reduced on mobile for maximum usable space.
- **UI & Interaction Polish**:
    - **Enter-to-send**: Users can press Enter to send messages, and Shift+Enter to insert newlines.
    - **Deleted User Channels**: DM channels where the other participant's account was deleted display "Deleted User" instead of the raw `deleted-user-*` ID. Detection is in `_mapChannelData` in `stream-bridge.js`.
    - **Delete DM Conversations**: Users can remove DM channels from their sidebar. A 🗑️ trash icon appears on hover (desktop) with a dropdown confirmation menu. Uses Stream's `channel.hide()` API — the channel will reappear if the other user sends a new message. Callback chain: `MessagingScreen` → `ChatLayout` → `ChannelSidebar` → `ChannelItem(onDelete)`. Community channels are not deletable (no `onDelete` callback passed).
    - **Conversation List**: Elevated channel cards with subtle gradients and active-state accent bars provide a modern two-pane chatting experience.
- **User Moderation (Block & Flag)**:
    - **Block/Unblock**: Accessible from the `UserProfilePopover` (click any avatar). Blocks are persisted in Firestore (`blockedEmails` + `blockedUserIds` arrays on `userProfiles`) and synced to Stream Chat server-side. Blocked users' messages are filtered client-side via a derived `messages` flow that combines the raw message list with the blocked user IDs.
    - **Blocked Conversations**: DM channels with blocked users appear in a collapsed "BLOCKED (N)" section at the bottom of the channel list. Clicking a blocked conversation shows an unblock confirmation dialog instead of loading the chat.
    - **Blocked Users Management**: A settings gear icon (⚙️) in the chat header opens a `ChatSettingsDialog` showing blocked users with avatars and unblock buttons. Profiles are fetched via `queryUsersByIds` on the Stream JS bridge.
    - **Report**: Unified moderation system — both user reports and message flags are routed through backend Cloud Functions (`flagUser`, `flagMessage`) and stored in the `moderation_flags` Firestore collection with `type` field (`USER`, `MESSAGE`, `AUTO_ESCALATED`). Category-based reporting (Spam, Harassment, Inappropriate, Other) with optional text reason. Both types also forward to Stream's moderation dashboard. **Auto-escalation**: When a user accumulates 3+ pending message flags, a `type: AUTO_ESCALATED` user-level flag is automatically created. **Admin Notifications**: A Firestore trigger (`onModerationFlagCreated`) sends both email (via `mail` collection / Firebase Trigger Email extension) and FCM push notifications to all admin users (`isAdmin === true`) whenever a new flag is created. Auto-escalated flags receive higher visual emphasis (🚨 vs 🛡️).
    - **Admin Moderation Queue**: Admin dashboard includes a dedicated Moderation page (`/moderation`) with status/type filters, color-coded flag cards, expandable review panel with admin notes, dismiss/review actions, a pending-count stat card on the Dashboard, and a quick "Block User" button on pending flags. Backend endpoints: `adminGetModerationFlags` (GET with optional `?status=&type=` filters) and `adminUpdateModerationFlag` (POST, updates status/notes/reviewedBy). The Users page shows a "⚠️ N reports" badge next to users with pending flags.
    - **Backend Guards**: `flagUser` and `flagMessage` enforce duplicate report prevention (409 Conflict if a PENDING flag already exists from the same reporter) and rate limiting (429 Too Many Requests if more than 5 reports per hour). Required Firestore composite indexes are declared in `firestore.indexes.json`.
    - **Moderation Feedback**: All moderation actions (block, unblock, flag user, flag message) show a toast notification at the bottom of the chat area — green for success, red for errors. Auto-dismisses after 3 seconds.
    - **Report Dialog State**: The `ReportUserDialog` state is managed via `MessagingViewModel.reportDialogTarget` (not local `remember`) so it survives layout changes (e.g., window resize between desktop and compact modes).
    - **Self-protection**: Users cannot block or report themselves; the buttons are hidden on the user's own profile popover.
    - **Cross-platform**: Blocked list syncs via Firestore; blocking on web also takes effect on Android and vice versa.
- **Account Deletion (Play Store Compliance)**:
    - Users can permanently delete their account from the **Settings page** "Danger Zone" section.
    - Requires typing "DELETE MY ACCOUNT" as a confirmation phrase.
    - Backend `deleteAccount` Cloud Function deletes the **Firebase Auth account first** (aborting on hard error so zombie Auth accounts cannot survive) before cleaning up Stream Chat, Firestore, and Storage.
    - On success, the client signs out via `FirebaseBridge.signOut()`.
- **Vino AI Bot** (`vino-bot`):
    - **Identity**: Vino is the WDW community AI sommelier — professional but approachable personality, wine-knowledgeable with a warm tone.
    - **Three-Tier Hybrid AI Architecture**:
        - **Tier 1 (On-Device)**: Chrome Prompt API (Gemini Nano) for smart replies, message drafting, and translation. Zero cost, zero latency, private.
        - **Tier 2 (Server Lightweight)**: `aiInfer` Cloud Function using Gemini 3.1 Flash Lite for browsers without Prompt API (Safari, Firefox, iOS). Same prompts as on-device, served from server.
        - **Tier 3 (Server Heavy)**: `chatWithBot` and `summarizeThread` Cloud Functions for Vino Q&A and thread catch-up features, grounded in Firestore data.
    - **Bot Q&A**: Users mention `@Vino` or `@bot` in any channel (DM or community). The message is sent normally, then `chatWithBot` Cloud Function processes it via Gemini 3.1 Flash Lite with WDW context (wines, events, members, spotlight), and Vino responds in-thread. Rate limited to 30 queries/hour per user (Firestore-backed across instances) + 3-second client-side cooldown.
    - **Vino Auto-Response Rules**:
        - **Vino DM**: Every message auto-triggers Vino — no @mention needed. Responses are flat (no threading), `parentMessageId = null`.
        - **Community channels**: Requires explicit `@Vino` mention. Vino replies as a top-level message.
        - **Thread continuation**: Once Vino is engaged in a thread, subsequent replies auto-trigger Vino if: (a) the thread parent was a Vino message, OR (b) Vino was the last to reply. If another human replies and breaks the chain, Vino goes silent until explicitly @mentioned again.
        - **GIFs in threads**: GIF messages in Vino-active threads also trigger Vino (using the GIF title as message text).
    - **Two-Layer Contextual Intelligence**: `buildWdwContext` in `ai_bot.ts` uses two detection layers:
        1. **Layer 1 (current query keywords)**: Absolute precedence — explicit domain terms ("wine", "event", "gathering", "upcoming", etc.) determine context regardless of history.
        2. **Layer 2 (history fallback)**: Only fires when the current query is ambiguous (no strong keywords). Scans the last 3 messages for domain signals. Prevents context drift on short follow-ups like "tell me more".
        - Returns `detectedTopic`: `"wines"` | `"events"` | `"both"` | `"general"`.
    - **Topic Anchor**: After context detection, a hard domain lock is injected into the Gemini prompt: `[Topic: WINES. Answer ONLY about wines — do NOT mention events.]`. Prevents Gemini from drifting to a different topic on ambiguous phrasing.
    - **Vino Cards**: `chatWithBot` returns a `cards` array alongside the text reply:
        - `EventCard`: `{ type, name, date, time, location, description }`
        - `WineCard`: `{ type, name, year, wine_type, region }`
        - Cards are only included when domain-relevant data exists. The client renders them as inline rich cards below the Vino message bubble.
        - **Per-message persistence**: Cards are stored in `_vinoCardsByMessageId: Map<String, List<VinoCard>>` keyed by Vino message ID. Each Vino reply permanently owns its cards for the session — they don’t disappear when new messages arrive.
        - **View Details**: Each card has a "View Details →" pill button that navigates to the Wine Cellar or Gatherings page.
        - **Type-specific accents**: Wine cards use a terracotta accent (`#E07B5F`); event cards use purple (`#9C6ADE`).
    - **Domain-Aware Smart Replies**: `chatWithBot` returns `detectedTopic` in the response. The client stores it in `_lastVinoTopic` and injects it into the smart reply context so the AI generates on-topic suggestions (wine-focused after wine Qs, event-focused after event Qs).
    - **Rate Limiting**:
        - **Server**: Firestore-backed distributed rate limiter — **30 queries/hour** per user across AI endpoints (`chatWithBot`, `aiInfer`, `summarizeThread`, `recommendWines`, `recommendEvents`). Returns HTTP 429 on limit exhaustion.
        - **Client**: 3-second cooldown between @Vino messages. Rapid-fire sends are blocked with a toast: "Give Vino a moment to think... 🍷".
        - **Gemini quota (503)**: If Google’s Gemini API itself returns a 429/quota error, `chatWithBot` catches it and returns 503 with a Vino-voiced message: "I’m getting a lot of questions right now — give me a moment! 🍷"
    - **Clear Chat**: A 🗑️ trash icon in the Vino DM header lets users wipe the conversation. Triggers Stream’s `truncateChannel()` server-side and clears `_messages`, `_vinoCardsByMessageId`, and `_pendingVinoCards` client-side. Guarded by a confirmation `AlertDialog`.
    - **Community Lounge**: `@Vino` mentions in any channel (not just DM) trigger `chatWithBot`. In community/team channels, Vino’s reply is a top-level message (not threaded) so all members see it.
    - **Vino Avatar**: Stored in Firebase Storage at `vino_avatar.png`, served via public GCS URL (`storage.googleapis.com/wdw-app-52a3c.firebasestorage.app/vino_avatar.png`). Set to `publicRead` ACL via `gsutil acl ch`. Firebase Storage security rules (`allow read: if false`) block the REST API URL; the public GCS URL bypasses these rules.
    - **Birthday & Wineversary Bot**: Scheduled Cloud Function (`checkBirthdaysAndWineversaries`) runs daily at 9 AM ET. Scans `members` collection for today’s birthdays and membership anniversaries (“Wineversary”). Posts Gemini-generated personalized greetings to Community Lounge only. Duplicate prevention via `bot_greetings` Firestore collection.
    - **JS Bridge**: `ai-bridge.js` (`window.wdwAiBridge`, tracked in git) with `AiBridge.kt` Kotlin external declarations.
    - **Cloud Model**: Gemini 3.1 Flash Lite (`gemini-3.1-flash-lite-preview`) — $0.25/1M input tokens, $1.50/1M output tokens.
    - **Beyond-Chat AI Functions** (deployed):
        - **`recommendWines`**: Personalized wine recommendations. Takes user's review history and attended events from Firestore; feeds to Gemini for top-3 picks with rationale. Zero-signal guard returns `[]` if user has no reviews and no attendance history.
        - **`recommendEvents`**: Event suggestions based on past attendance patterns. Infrastructure deployed; UI intentionally removed from web client (club is small enough that all-events attendance is the norm). Can be re-enabled in a single PR.
        - **`aiInfer` (summarize task)**: Called for Blog TL;DR. Context body `{ text, maxBullets }`. Returns `{ result: "• Bullet1\n• Bullet2\n• Bullet3" }`.
    - **Data Requirements**: `memberSince` field on `members` collection for Wineversary tracking; `birthday` field parsed from mixed formats ("March 14", "03/14").
    - **UI Treatment**: Vino bot messages are visually distinct from regular messages:
        - Purple gradient background with gradient border instead of the standard `surfaceVariant`.
        - "🤖 Vino `[AI]`" label with purple accent instead of plain username.
        - Purple-ringed avatar with gradient border (2dp `linearGradient`).
        - Profile popover disabled on bot avatar (non-clickable).
        - "Vino is thinking..." indicator with purple spinner appears in all channel types while waiting for bot response.
        - `@Vino` autocomplete: typing `@` or `@v` shows a suggestion chip ("🤖 @Vino — Ask the AI sommelier") above the input; clicking completes to `@Vino `.
     - **@mention autocomplete** (`MentionSuggestionPopup`): Typing `@` in any chat input shows a filtered popup of all channel members + Vino bot. Members are sourced from `LocalMembers` CompositionLocal. Each row shows `MemberAvatar` (28dp) + name. Clicking or pressing **Enter** selects the top suggestion and inserts `@Name ` into the text field. The popup auto-filters as the user types after `@`.
- **Admin Tooling** (`wdw-firebase/admin-scripts/`):
    - **`manage-channels.js`**: Node.js script using Stream Chat Admin API and GCP Secret Manager for secure credential access.
    - **`wdw-admin.sh`**: Shell wrapper for developer convenience. Commands:
        - `clear-community` — truncates `wdw-community` and `wdw-community-test` history.
        - `create-test-channel` — creates `wdw-community-test` for safe feature testing.
        - `list-channels` — lists all active channels.
        - `fix-stream-images` — scans all Stream users and clears CORS-unfriendly image URLs (e.g., Google default avatars). One-time migration utility.
    - Credentials are fetched from GCP Secret Manager at runtime; not stored in the repo.

### Settings Page (`SettingsPage.kt`)
A dedicated **Settings** page accessible via a button on the Profile page (navigates to `Route.Settings`).

- **Layout**: Sidebar + detail pane on wide screens (GitHub/Google settings pattern), stacked cards on compact. Categories: **Notifications** (when `notificationPreferences` flag is enabled), **Security**, **Privacy & Moderation**, and **Danger Zone**.
- **Notifications Section** (`SettingsCategory.NOTIFICATIONS`, gated by `notificationPreferences` flag): Per-category toggles backed by `UserProfileData.notificationPreferences` (`eventReminders`, `chatMessages`, `communityUpdates`, `rsvpConfirmations`, `marketing`), saved to Firestore via `updateUserProfile`.
- **Security Section**: Shows password/passkey status with ✓/✗ indicators. Actions: Change Password, Link Password (passkey-only users), Add Passkey, and (when `passkeyEnhancements` is enabled) full multi-passkey management listing registered devices with platform icons (`WdwIcons.PhoneAndroid`, `PhoneIphone`, `Computer`, `Key`), inline rename, and delete.
- **Privacy & Moderation Section**: Displays blocked users with count badge, initial-letter avatar fallback, and per-user Unblock button with confirmation dialog. Loading states during async operations.
- **Danger Zone Section**: Account deletion with typed confirmation (moved from Profile page).
- **Email Verification**: Uses Firebase client-side `sendEmailVerification()` SDK directly (via `FirebaseBridge`) instead of the legacy `/sendEmailVerification` server endpoint.

### Profile Picture UX
Enhanced profile picture management in `ProfilePage.kt`:

- **Action Sheet**: When editing and a photo exists, clicking the avatar shows a menu: View Photo, Re-crop Photo, Choose New Photo, Remove Photo. When no photo exists, tap goes directly to file picker.
- **Image Cropping** (`ImageCropperDialog.kt`): Pure-Compose cropper with circle mask overlay, drag-to-pan, scroll-to-zoom. Produces a 512×512px cropped bitmap.
- **Full-Screen Viewer**: Dialog preview of current profile photo at full resolution.
- **Remove Photo**: Clears both `profileImageBitmap` and `profileImageUrl` and sets explicit opt-in `removeProfileImage = true` on `UserProfileData` (matching `updateUserProfile` & `ContractSerializationTest.kt`), since omitting `profileImageUrl` never clears an existing avatar.
- **Upload Optimisation**: Profile images are serialized as JPEG (quality 80) on the client, then server-side `sharp` resizes to 600px max width, converts to WebP, and sets `cacheControl: public, max-age=31536000, immutable`. The `fetchUserProfile` response no longer returns `profileImageBitmap` (always null; the field is client-local only).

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
- **Gating**: Requires `featureFlags.eventPromo == true`, non-expired `promoEndDate`, user has not already RSVP'd to `eventId`, and no higher-priority modal (`WhatsNew` or `autoPasskeyPrompt`) is active.
- **UI & Urgency**: Full-bleed hero image with gradient overlay, event details, urgency badge when ≤ 2 days remain, primary RSVP CTA navigating directly to the event, and "Maybe Later" dismiss.
- **Seen Tracking**: Persisted in `localStorage` under `event_promo_seen_<eventId>` and `event_promo_urgency_seen_<eventId>`.


## 4. Technical Implementation Details

### Multi-Redundant API Requests
To ensure compatibility with various backend configurations, sensitive identifiers (like user email) are delivered via three redundant channels in a single request:
1.  **Request Body**: Standard JSON payload.
2.  **Query Parameter**: Appended to the URL.
3.  **Custom Header**: Sent via `x-user-email`.

### Cloud Functions v2 Routing
For Firebase Functions v2 (e.g., Passkey Auth, Messaging), the application uses explicit Cloud Run URLs (e.g., `https://function-name-iktff5ztia-uc.a.run.app`) instead of the legacy `cloudfunctions.net` proxy. This ensures consistent routing for functions with project secrets and mitigates 404 errors during proxy propagation.

### API Performance & Offline-First Architecture
- **Same-Origin CDN Routing (`/api/*`)**: When running on Firebase Hosting (`winedown.app` / `*.web.app` / `*.firebaseapp.com`), `CloudFunctionUrls.kt` routes public GET endpoints through 12 same-origin `/api/*` Hosting rewrites (`firebase.json`, including `/api/featureFlags`) to eliminate CORS preflights and leverage Firebase Hosting CDN edge caching (`Cache-Control: public, max-age=30, s-maxage=60, stale-while-revalidate=300`), automatically falling back to direct `cloudfunctions.net` URLs on localhost or non-OK proxy responses. Authenticated/write endpoints hit Cloud Functions directly with `Cache-Control: private, no-store`.
- **Compact Batch Initial Data (`getInitialData?platform=web&compact=1`)**: Speculatively prefetched inline in `index.html` on production Hosting origins before Wasm finishes booting, then consumed by `RemoteDataSource.kt` (skipping the compact promise when `useCompact == false`, rejecting orphaned early `304`s without a cached ETag, and distinguishing early-fetch failures cleanly). Uses Brotli/Gzip compression + `ETag`/`If-None-Match` (`304 Not Modified`) and strips heavy `events[].rsvps`/`agenda`/`wineLineup` plus `blogPosts[].content` bodies (which load lazily per article via `/api/blogPost` and cache in IndexedDB).
- **Stale-While-Revalidate (SWR) & Non-Destructive Offline UX**: `AppRepository.kt` hydrates from IndexedDB (`LocalCacheStore.kt`, with post-suspend guard against overwriting fresher network data) on frame 1, runs a singleflight background `refreshAll()` with `If-None-Match` (automatically clearing ETag and refetching unconditionally if `NotModified` ever arrives on empty memory state, and queueing a follow-up refresh if reconnect fires mid-flight), and never wipes cached content on offline or transient network failures. `NetworkMonitor.kt` tracks `navigator.onLine`, fires `onReconnect` on both `online` events and offline→online `visibilitychange` transitions, triggers background revalidation on stale `visibilitychange`, and drives a non-blocking offline status strip + subtle 2dp revalidation hairline in `AppNavigation.kt`.
- **Offline Auth Safety & Optimistic Mutations**: Per-user `UserProfileData` is cached in IndexedDB (awaited purge on logout, account switch, and revoked-session `null` auth state), all auth/profile writes are gated by monotonic `sessionEpoch`/`profileFetchSeq`, `_isFetchingProfile` is set synchronously before launch, and `profileFetchFailed` prevents offline returning users from being redirected into `OnboardingWizard` while showing `OfflineOrErrorState` with Retry in `ProfilePage.kt`. RSVP/Cancel RSVP (persisted to `LocalCacheStore` only after server confirmation with targeted per-`eventId` rollback), Wine Reviews (guarded by selected wine ID with paginated aggregate safety), Profile edits, and Chat sends/edits/deletes/reactions/pins (channel-scoped per-message rollbacks) apply optimistic UI immediately with safe rollback on error.
- **Always-Showing-Something Skeletons (`SkeletonComponents.kt`)**: Zero-recomposition draw-phase `ShimmerHost` + `SkeletonBox`/`SkeletonCircle`/`SkeletonLine` (respecting `prefers-reduced-motion`) with domain-matched skeletons across all 11 screens and clean separation of `Loading`, `Empty`, `NoSearchMatch`, and `OfflineOrErrorState` with retry.
- **Unblocked Startup & Deduplication**: Public GET endpoints never wait on Firebase App Check; `firebase-bridge.js` imports `firebase-app-check.js` in parallel with Phase 1 (resolving Auth readiness immediately on Phase 1), retries `initFirebase()` on reconnect after offline cold boot, registers `/sw.js` directly with `updateViaCache: 'none'` + `navigator.serviceWorker.ready`, and lazy-loads `firebase-messaging.js`; `fetchUserProfile` and `registerFcmInstanceId` are deduplicated across startup listeners.
- **Asset Diet**: Unused drawables and `CormorantGaramond_Regular.ttf` were removed, `CormorantGaramond_Bold.ttf` was subsetted to Latin/punctuation (283 KB → 58 KB), and bundled carousel/about images were compressed (~2.2 MB → ~562 KB).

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
- **Native App Guide**: See `~/Documents/wdw-feature-docs/wdw-web/native-haptics-guide/` for detailed iOS and Android native integration recommendations beyond the web implementation.

### Responsive Design
Uses `Material3WindowSizeClass` to adapt layouts between mobile (Compact) and desktop screens. The top navigation bar shows the user's profile picture (from `UserProfileData.profileImageUrl`) as a circular avatar instead of the generic account icon when logged in.

### Navigation
Top-level navigation uses **Jetpack Navigation 3 (`1.2.0` Stable)** (`NavDisplay` + `rememberNavBackStack` + `rememberSaveableStateHolderNavEntryDecorator()`). Routes are defined as a `@Serializable sealed interface Route : NavKey`. A polymorphic `SerializersModule` registered in `SavedStateConfiguration` enables Nav3's saved-state serialization for all route subtypes on Wasm, while `rememberSaveableStateHolderNavEntryDecorator()` preserves per-route UI state across back-stack navigation.

**Browser history integration** (custom JS interop via `kotlinx.browser`):
- `LaunchedEffect(currentRoute)` pushes `window.history.pushState()` whenever the active route changes, keeping the URL hash (e.g. `#about`) in sync.
- Initial `window.location.hash` is captured synchronously on first load to support bookmarked / deep-linked URLs. **Query parameters** on hash fragments (`#events?eventId=123`, `#wines?wineId=456`, `#members?memberId=789`, `#blog?postId=abc`, `#podcasts?podcastId=xyz`) are supported: `routeFromHash()` strips params before matching, and `extractHashParam()` extracts individual values; each page cleans up consumed params via section-guarded `replaceState` on dispose.
- `DisposableEffect(Unit)` attaches a `popstate` listener so the browser Back/Forward buttons update the back stack.

> **Note**: Full browser address-bar integration (path-based URLs rather than hash fragments) is postponed to a future CMP release per JetBrains roadmap.

On desktop, a horizontal `TopNavBar` shows all tabs. On compact/mobile screens, a hybrid pattern (matching the Android app) is used:
- **Bottom bar** (`MobileBottomNavBar`): 5 primary tabs — Home, Podcasts, Gatherings, The Cellar, Bubbly Chat
- **Hamburger drawer** (`NavDrawerContent`): secondary routes (`Route.About` / Our Story, Members, Tasting Notes), Contact Us, Privacy Policy, Theme Toggle, and Haptic Settings
- **Top bar**: ☰ hamburger + logo (40dp height) + profile avatar/login icon (visible outside `Idle` as well)
- Footer is hidden on compact screens (replaced by `CompactFooter` + bottom bar)

**Wine-Themed Nav Labels** (desktop top nav):
- About → **Our Story** | Blog → **Tasting Notes** | Events → **Gatherings**
- Our Wine → **The Cellar** | Messages → **Bubbly Chat** | Podcasts → **Uncorked Conversations**
- Mobile uses shorter labels where space is constrained (e.g. "Podcasts" instead of "Uncorked Conversations")

**Become a Member CTA** (`HomePage`): When the user is not authenticated, a pill-shaped orange "Become a Member >>" button and an "Already a member? Sign in" text link are shown below the welcome headline. Both navigate to `Route.Login`. The CTA is hidden once the user is logged in.

### Footer (`Footer.kt`)
A slim single-row 4-column dark-themed footer rendered below all desktop page content:
- **Connect**: IG/YT social icons
- **Contact**: clickable email (opens `ContactFormDialog`), phone number (`tel:` deep link)
- **Get our Apps**: Google Play + Apple App Store badges side by side, linking to store listings
- **Legal**: copyright notice + Privacy Policy link

A `CompactFooter` strip is shown on mobile above the `MobileBottomNavBar`.

### Typography
- **Welcome Headline** (`HomePage`): Rendered in **Cormorant Garamond** (Bold, 30sp) via memoized `displayFontFamily()` in `Typography.kt`. The subsetted font file (`CormorantGaramond_Bold.ttf`, 58 KB) is bundled in `commonMain/composeResources/font/` and preloaded at startup via Compose Multiplatform `preloadFont()` in `App.kt` to avoid web font swap flash.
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

## 5. Animation System

All animation primitives live in `composables/AnimationUtils.kt` and `composables/SkeletonComponents.kt`, tuned for crisp **60 fps draw-phase (`graphicsLayer`)** performance without layout thrashing.

| Composable / Modifier | Description |
|---|---|
| `Modifier.hoverScale(scale)` | `ModifierNodeElement` (`PointerInputModifierNode` + `LayoutModifierNode` `placeWithLayer`) scaling smoothly over `180ms` on hover with zero recompositions and no deprecated `Modifier.composed`. |
| `ShimmerHost` / `SkeletonBox` | Draw-phase `drawWithContent` shimmer wave (respects `prefers-reduced-motion`) sharing a single infinite clock per skeleton container with zero per-frame recomposition. |
| `SlideInCard(delayMs)` | Snappy right-to-left micro-drift (`20dp`, `360ms` `EaseOutExpo`). Compact staggers (`0 / 60 / 120ms`) on HomePage cards. |
| `FadeInPage()` | Crisp `180ms` `FastOutSlowInEasing` page-level `graphicsLayer` alpha fade across all routes (keeps `HtmlElementView` video players aligned). |
| `GridItemReveal(index, animationKey, itemKey)` | Bottom-up `16dp` entrance (`220ms` `EaseOut`), staggering only the first viewport (`index < 8`, `20ms` step) and tracking revealed `itemKey`s per session so SWR refreshes never flash visible cards. |
| `ScrollReveal(itemKey)` | `20dp` slide-up + fade (`240ms` `EaseOut`) with optional session `itemKey` tracking. |
| `MarqueeText(..., enabled)` | Auto-scrolling single-line title with `enabled` pause control (paused on inactive slides), `derivedStateOf` edge-fade gating, and memoized fade brushes. |

**Page-level highlights:**
- **HomePage**: Snappy typewriter hero (`16ms/char`, `320ms` subtitle fade, session-remembered via `HomePageViewModel.hasPlayedHeroIntro` so navigating back skips replay), 3-card staggered slide-in (`0 / 60 / 120ms`), internal per-carousel timers composing only active + exiting slides (`AnimatedContent`, no root recomposition, zero artificial `1800ms` delay, zero `.animateContentSize()`).
- **MembersPage**: Desktop `MembersListDetailLayout` restructures the grid once on frame 1 and glides the right detail pane in/out via a `260ms` `FastOutSlowInEasing` GPU `graphicsLayer` slide + fade (eliminating the previous 800ms `Modifier.weight` layout-thrashing animation).
- **EventsPage / BlogPage / MessagingScreen**: Lazy `MediaGallery` (`LazyRow`), lazy block-by-block `blogContentBlocks`, hoisted static emoji tables & compiled `Regex` instances, `graphicsLayer` swipe-to-reply & `UrgencyBadge` pulse, narrowed dialog/thread `StateFlow` hosts, and `compositionLocalOf` for `LocalFeatureFlags`.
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
| `useCompactNav` | `true` for Compact + Medium → bottom nav + hamburger drawer |
| `useWideNav` | `true` for Expanded+ → full top nav bar |
| `horizontalPadding` | 16 / 24 / 48 / 80 / 120 dp by width class |
| `maxContentWidth` | Content column cap: unset / 720 / 1100 / 1400 / 1600 dp |

### `rememberWindowSizeInfo()`

Top-level `@Composable` that uses `LocalWindowInfo.containerSize` + `LocalDensity` for precise pixel→dp mapping (more accurate than Material3's `calculateWindowSizeClass()` alone). Called once in `AppNavigation` and the result passed down.

### Per-Page Adaptations

| Page | Compact | Medium | Expanded | Large / XLarge |
|---|---|---|---|---|
| **HomePage** | Full-width cards | 80% cards, 420 dp | 30% cards, 500 dp | Same |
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
- **Hosting Cache Headers & `/api/*` Rewrites**: `firebase.json` serves `/`, `**/*.html`, SPA routes (`/!(api|share)` and `/!(api|share)/**`), `sw.js`, and `firebase-messaging-sw.js` with `Cache-Control: no-cache, must-revalidate` (without overriding dynamic `/api/*` or `/share/**` Cloud Function cache headers); `.wasm` and fonts with `Cache-Control: public, max-age=31536000, immutable`; unhashed `composeApp.js` and JS/CSS bridges with `Cache-Control: public, max-age=604800, stale-while-revalidate=86400` (version-busted via `?v=<appVersion>-<hash>`); and images with 30-day caching. Twelve public read APIs are rewritten under `/api/*` (including `/api/featureFlags`) before the SPA fallback so Firebase Hosting CDN caches responses edge-side.
- **Build-Time Preload & Hash Injection**: A Gradle `wasmJsBrowserDistribution` `doLast` hook in `composeApp/build.gradle.kts` computes a deterministic 8-char SHA-256 content hash across boot JS/CSS assets, stamps `<appVersion>-<hash>` consistently across `index.html` `?v=` URLs and `sw.js` `APP_VERSION`, and idempotently replaces persistent `<!-- __WASM_PRELOADS_START__ -->...<!-- __WASM_PRELOADS_END__ -->` markers with `<link rel="preload" href="/<hash>.wasm" as="fetch" type="application/wasm" crossorigin>` tags filtered strictly to `.wasm` binaries referenced by `composeApp.js`.
- **Storage Image Optimisation**: All uploaded images are processed by `sharp` (resize + WebP conversion) and served with `cacheControl: public, max-age=31536000, immutable` metadata. Event gallery uploads generate separate thumbnail (400px) and full-resolution (1200px) URLs.
- **Versioning**: Semantic Versioning (`MAJOR.MINOR.PATCH`).
    - **Web Client**: Source of truth is `gradle.properties` → `appVersion`. A Gradle task (`generateBuildConfig`) auto-generates `BuildConfig.kt` with a `VERSION` constant at compile time. Displayed in the footer (desktop: Legal column, mobile: compact footer).
    - **Admin Dashboard**: Source of truth is `admin/package.json` → `"version"`. Injected at build time via Vite `define` → `__APP_VERSION__`. Displayed in sidebar footer, logged to console on mount.
    - **Bump Policy**: Versions are only bumped at deploy time, not on every commit. Git tags use `wdw-web@X.Y.Z` / `wdw-admin@X.Y.Z` prefixes.
    - **Update Banner**: A `version.json` file (auto-generated from `gradle.properties` by the `generateVersionJson` Gradle task) is deployed alongside the app. An inline script in `index.html` polls this file on tab focus (throttled to once per 5 min) and every 2 hours, and also listens for Service Worker `updatefound`/waiting workers. When a newer release or waiting SW is detected (and not dismissed), a branded toast banner slides up from the bottom; clicking "Refresh Now" sends `{ type: 'SKIP_WAITING' }` to the waiting SW and reloads on `controllerchange`. The banner injects into `document.body.shadowRoot` to be visible above the Compose/Skiko canvas. Firebase Hosting serves `version.json` with `Cache-Control: no-cache, no-store, must-revalidate`.
- **Testing & CI**:
    - **Unit Tests (`wasmJsTest`)**: **24 unit tests** (`ContractSerializationTest.kt`: 8, `OfflineCacheTest.kt`: 9, `UtilsAndMathTest.kt`: 7) run in Karma `ChromeHeadlessNoSandbox` via `./gradlew :composeApp:wasmJsTest`.
    - **GitHub Actions (`.github/workflows/ci.yml`)**: Runs on every push and pull request with JDK 17 + Gradle caching, enforcing `0` `!!` non-null assertions, `0` `GlobalScope` usages, `0` hardcoded Google API keys in tracked files, WasmJs main + test compilation, `:composeApp:wasmJsTest`, and `:composeApp:wasmJsBrowserProductionWebpack`.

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

The `WdwTheme` composable wraps the entire app via `AppNavigation.kt` and provides both a `MaterialTheme` color scheme and a `LocalIsDarkTheme: CompositionLocal<Boolean>` for imperative per-composable theme checks.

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
- **Redirected domains**: `winedownwednesday.net` and `wdwclub.com` redirect to the canonical domain via a three-layer strategy:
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

### Static SEO Assets
| File | Purpose |
|------|---------|
| `robots.txt` | Allows all public pages; disallows `#login`, `#profile`, `#settings`, `#messaging` |
| `sitemap.xml` | Declares public URLs with priorities and change frequencies |
| `manifest.json` | Web App Manifest for PWA signals (install prompts, theme, icons) |
| `og-image.png` | 1200×630 social sharing preview image |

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
- `Permissions-Policy: camera=(), microphone=(), geolocation=()`

### Preconnect Hints
`<link rel="preconnect">` for Firebase, Cloud Storage, and Cloud Functions domains to reduce connection latency.

---

## Pull-to-Refresh (Touch Devices)

### Overview
A native-feeling pull-to-refresh gesture is available on all scrollable pages, **gated exclusively to touch-capable devices** (phones, tablets, touchscreen laptops). Desktop users see zero behavioral change.

### Touch Detection (`TouchDetection.kt`)
Browser touch capability is detected at app startup via `@JsFun` JS interop:
- `navigator.maxTouchPoints > 0` — device advertises touch points
- `window.matchMedia('(pointer: coarse)').matches` — primary pointer is finger/stylus

The result is exposed as `LocalIsTouchDevice`, a `staticCompositionLocalOf<Boolean>` provided at the `WdwTheme` root via `CompositionLocalProvider`.

### Data Layer
`AppRepository.refreshAll()` is the centralized method for re-fetching all app data. Each page ViewModel exposes a `refresh(onComplete: () -> Unit)` method that delegates to `refreshAll()` and signals completion for the PTR indicator.

### UI Pattern
Each page uses a **content lambda + conditional wrapper** pattern:
```kotlin
val content: @Composable () -> Unit = {
    // ... existing page layout ...
}

if (isTouchDevice) {
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { isRefreshing = true; viewModel.refresh { isRefreshing = false } },
        modifier = Modifier.fillMaxSize()
    ) { content() }
} else {
    content()
}
```

### CSS
`overscroll-behavior-y: contain` is set on `html, body` in `styles.css` to suppress Chrome's native browser-level pull-to-refresh gesture.

### Excluded Pages
- **MessagingScreen** — intentionally excluded to avoid conflicts with real-time WebSocket messaging and existing scroll behavior.

---

## Feature Flags

Per-platform feature flags allow features to be rolled out independently to web, Android, and iOS clients.

### Data Flow

```
Firestore (config/featureFlags)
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
if (flags.deleteDmConversations) {
    // Show delete button on DM channels
}
```

### Failure Contingency

If the flag endpoint is unreachable or `getInitialData` fails, `FeatureFlags()` uses its **Kotlin default values**:

| Category | Default | Rationale |
|----------|---------|-----------|
| **Stable** (shipped, proven) | `true` | Users keep working — stable features stay ON |
| **Experimental** (new, untested) | `false` | Untested code stays hidden |

This means endpoint downtime never causes stable features to disappear, and never leaks unreleased features.

### Flag Lifecycle (Anti-Littering Policy)

Flags are **temporary**. They exist to decouple deployment from rollout, not to permanently gate features.

```
1. NEW:     Add flag to FeatureFlags.kt with default = false
2. GATED:   Server enables for specific platforms (e.g. web only)
3. STABLE:  All platforms enabled → flip default to true
4. REMOVE:  Delete flag check from code + delete from Firestore
```

> [!IMPORTANT]
> When a feature is stable on all platforms, remove its flag check from the codebase. Don't let `if (flags.xxx)` accumulate — each one adds cognitive load and testing surface.

### Cross-Platform Lock (`requireAllPlatforms`)

Some features must go live on **all clients simultaneously** (e.g. protocol changes, shared state). The `requireAllPlatforms` modifier ensures a flag only resolves to `true` when every platform is enabled:

```
Firestore: { "myFeature": { "web": true, "android": false, "ios": false, "requireAllPlatforms": true } }
Resolved for web: false  (because android + ios are off)
```

Toggle via the 🔒/🔓 button in the admin dashboard.

### Design Decisions

- **Stable features default `true`** — survive endpoint outages
- **New features default `false`** — stay hidden until explicitly enabled
- **Unknown flags are silently ignored** — `kotlinx.serialization` with default values skips unknown keys
- **No extra network call** — flags piggyback on the existing `getInitialData` batch endpoint
- **Admin dashboard toggle** — flags can be toggled per-platform in real time at `/feature-flags`
- **Gate at the highest level** — prefer screen/route-level checks over deep component checks

---

## Onboarding Enforcement & Welcome System

### Overview
A four-pillar system for onboarding new users. Enforcement gating on the client is controlled by the `onboardingEnforcement` flag in `FeatureFlags.kt`; Vino welcome posts are controlled by the **server-only** `vinoWelcomePosts` flag (removed from client `FeatureFlags.kt`, ignored safely via `ignoreUnknownKeys = true`).

### Pillar 1 — Enforcement Gating
When `onboardingEnforcement` is ON, users with incomplete profiles (missing `name`, `email`, `phone`, or `isVerified`) are blocked from:

| Surface | Behavior |
|---------|----------|
| **Messaging** | Full-screen overlay ("🔒 Complete your profile to start chatting") replaces the chat UI |
| **RSVP** | `window.alert()` before opening RSVP form |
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

### Pillar 2 — Vino Welcome Posts
- **Community welcome**: Vino posts in `wdw-community` when a user completes their profile for the first time. Triggered automatically from `updateUserProfile` when `profileComplete` transitions to `true`. Deduped via `welcomedAt` timestamp.
- **Member welcome**: Vino posts in `wdw-members` when an admin promotes a user to MEMBER or LEADER. Deduped via `memberWelcomedAt` timestamp.
- **DM welcome**: Vino creates a DM with the new user — sends `dmComplete` template if profile is complete, or `dm` template (with profile completion prompts) if not.
- **Templates**: Stored in `config/welcomeTemplates` Firestore doc, editable in the admin Settings page. Support `{name}` and `{date}` placeholders. Hardcoded defaults in `welcome.ts` serve as fallback.

### Pillar 3 — Vino DM Onboarding
- On first profile completion, Vino creates a DM and sends a welcome message.
- If the user's profile is still incomplete, `chatWithBot` injects `[ONBOARDING_MODE]` context into the Gemini prompt, listing missing fields.
- Vino conversationally collects profile data (name, phone, profession, company, interests, favoriteWines).
- Extracted data is parsed from `ACTION:PROFILE_UPDATE` markers and persisted to Firestore automatically.

### Pillar 4 — Profile Field Parity
`UserProfileData` now includes fields previously only available on the `Member` model:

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

### Nudging (Two-Tier)
A scheduled Cloud Function (`nudgeIncompleteProfiles`) runs daily at 10:00 AM ET:

| Tier | Trigger | Channel | Dedup Field |
|------|---------|---------|-------------|
| **1** | Profile incomplete > 48h | Vino DM nudge | `nudgedAt` |
| **2** | Profile incomplete > 7 days | Email via dispatcher | `emailNudgedAt` |

After two touches, no further nudges are sent. Eligible targets are incomplete non-test profiles with `registeredAt` in `[max(NUDGE_ROLLOUT_DATE, now - 30d), now - 48h]` (no `welcomedAt` prerequisite gate).

