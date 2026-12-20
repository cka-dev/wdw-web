package net.winedownwednesday.web.data.repositories

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import net.winedownwednesday.web.data.AboutItem
import net.winedownwednesday.web.data.Episode
import net.winedownwednesday.web.data.Event
import net.winedownwednesday.web.data.Member
import net.winedownwednesday.web.data.Wine
import net.winedownwednesday.web.data.cache.LocalCacheStore
import net.winedownwednesday.web.data.models.AuthenticationResponse
import net.winedownwednesday.web.data.models.BlogPost
import net.winedownwednesday.web.data.models.ChangePasswordRequest
import net.winedownwednesday.web.data.models.EmailPasswordRequest
import net.winedownwednesday.web.data.models.FcmInstanceRegistrationRequest
import net.winedownwednesday.web.data.models.FeaturedWinesResponse
import net.winedownwednesday.web.data.models.FeatureFlags
import net.winedownwednesday.web.data.models.FirebaseAuthResponse
import net.winedownwednesday.web.data.models.InitialDataResponse
import net.winedownwednesday.web.data.models.PublicKeyCredentialCreationOptions
import net.winedownwednesday.web.data.models.PublicKeyCredentialRequestOptions
import net.winedownwednesday.web.data.models.RSVPRequest
import net.winedownwednesday.web.data.models.RegistrationResponse
import net.winedownwednesday.web.data.models.UpdateUserProfileRequest
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.data.models.WhatsNew
import net.winedownwednesday.web.data.models.EventPromo
import net.winedownwednesday.web.data.network.ApiResult
import net.winedownwednesday.web.data.network.SendVerificationResult
import net.winedownwednesday.web.data.network.InitialDataFetchResult
import net.winedownwednesday.web.data.network.NetworkMonitor
import net.winedownwednesday.web.data.network.ProfileFetchResult
import net.winedownwednesday.web.data.network.RemoteDataSource
import kotlin.time.Clock

class AppRepository (
    private val remoteDataSource: RemoteDataSource
) {

    private val _members = MutableStateFlow<List<Member?>>(listOf())
    val members = _members.asStateFlow()

    private val _events = MutableStateFlow<List<Event>?>(null)
    val events = _events.asStateFlow()

    private val _blogPosts = MutableStateFlow<List<BlogPost>?>(null)
    val blogPosts = _blogPosts.asStateFlow()

    private val _episodes = MutableStateFlow<List<Episode>?>(null)
    val episodes = _episodes.asStateFlow()

    private val _aboutItems = MutableStateFlow<List<AboutItem>?>(null)
    val aboutItems = _aboutItems.asStateFlow()

    private val _wineList = MutableStateFlow<List<Wine>?>(null)
    val wineList = _wineList.asStateFlow()
    
    private val _featuredWinesResponse = MutableStateFlow<FeaturedWinesResponse?>(null)
    val featuredWinesResponse = _featuredWinesResponse.asStateFlow()

    private val _memberSpotlight = MutableStateFlow<List<Member>>(emptyList())
    val memberSpotlight = _memberSpotlight.asStateFlow()

    private val _featureFlags = MutableStateFlow(FeatureFlags())
    val featureFlags = _featureFlags.asStateFlow()

    private val _whatsNew = MutableStateFlow<WhatsNew?>(null)
    val whatsNew = _whatsNew.asStateFlow()

    private val _eventPromo = MutableStateFlow<EventPromo?>(null)
    val eventPromo = _eventPromo.asStateFlow()

    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _initialLoadComplete = MutableStateFlow(false)
    val initialLoadComplete: StateFlow<Boolean> = _initialLoadComplete.asStateFlow()

    /**
     * True only once at least one [refreshAll] network attempt has completed
     * (either fresh/304 online or completed offline/error). Remains `false`
     * when only stale IndexedDB cache has hydrated so deep links to newly
     * added content are not prematurely cleared before network revalidation.
     */
    private val _hasCompletedNetworkRefresh = MutableStateFlow(false)
    val hasCompletedNetworkRefresh: StateFlow<Boolean> = _hasCompletedNetworkRefresh.asStateFlow()

    private val initialCacheHydration = CompletableDeferred<Unit>()

    /** True once either persistent cache hydrated or network initial data succeeded. */
    private val _hasLoadedInitialData = MutableStateFlow(false)
    val hasLoadedInitialData: StateFlow<Boolean> = _hasLoadedInitialData.asStateFlow()

    /** True while a network refresh is actively in flight. */
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    /** True when displayed data came from local cache and hasn't revalidated yet. */
    private val _isShowingCachedData = MutableStateFlow(false)
    val isShowingCachedData: StateFlow<Boolean> = _isShowingCachedData.asStateFlow()

    /** Non-null when no cached data is available and the latest fetch failed. */
    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _lastSyncedAt = MutableStateFlow<Long?>(null)
    val lastSyncedAt: StateFlow<Long?> = _lastSyncedAt.asStateFlow()

    private var cachedInitialDataEtag: String? = null
    private var inFlightRefresh: CompletableDeferred<Unit>? = null
    private var pendingReconnectRefresh: Boolean = false
    private var pendingCacheWriteJob: Job? = null

    private fun scheduleInitialDataSave(rawJson: String, etag: String?) {
        pendingCacheWriteJob?.cancel()
        pendingCacheWriteJob = repositoryScope.launch {
            delay(1500L)
            LocalCacheStore.saveInitialData(rawJson, etag)
        }
    }

    private var registeredFcmKey: String? = null
    private var inFlightFcmKey: String? = null

    private val _blockedUsers = MutableStateFlow<List<String>?>(null)
    val blockedUsers: StateFlow<List<String>?> = _blockedUsers.asStateFlow()

    private val _blockedUsersLoaded = MutableStateFlow(false)
    val blockedUsersLoaded: StateFlow<Boolean> = _blockedUsersLoaded.asStateFlow()

    private val _blockedUsersError = MutableStateFlow<String?>(null)
    val blockedUsersError: StateFlow<String?> = _blockedUsersError.asStateFlow()

    private val _isLoadingBlockedUsers = MutableStateFlow(false)
    val isLoadingBlockedUsers: StateFlow<Boolean> = _isLoadingBlockedUsers.asStateFlow()

    private var blockedUsersFetchedAtMs: Long = 0L
    private var inFlightBlockedUsers: CompletableDeferred<List<String>>? = null
    private var inFlightBlockedUsersForced: Boolean = false
    private var blockedUsersFetchSeq: Long = 0L
    private var sessionGeneration: Long = 0L

    fun clearFcmRegistration() {
        registeredFcmKey = null
        inFlightFcmKey = null
    }

    /**
     * Clears the cached blocked-user list and its loading/error state.
     */
    fun clearBlockedUsersCache() {
        blockedUsersFetchSeq++
        applyBlockedUsersState(clearBlockedUsersState())
        _isLoadingBlockedUsers.value = false
        blockedUsersFetchedAtMs = 0L
        inFlightBlockedUsers?.complete(emptyList())
        inFlightBlockedUsers = null
        inFlightBlockedUsersForced = false
    }

    private fun currentBlockedUsersState(): BlockedUsersState = BlockedUsersState(
        users = _blockedUsers.value,
        loaded = _blockedUsersLoaded.value,
        error = _blockedUsersError.value,
    )

    private fun applyBlockedUsersState(state: BlockedUsersState) {
        _blockedUsers.value = state.users
        _blockedUsersLoaded.value = state.loaded
        _blockedUsersError.value = state.error
    }

    /**
     * Clears all session-scoped caches (FCM registration + blocked-user cache)
     * and advances [sessionGeneration] so any in-flight session-bound fetch
     * from a previous user cannot populate state after logout or account switch.
     */
    fun clearUserSessionCaches() {
        sessionGeneration++
        clearFcmRegistration()
        clearBlockedUsersCache()
    }

    init {
        NetworkMonitor.start()
        NetworkMonitor.onReconnect {
            if (inFlightRefresh != null) {
                pendingReconnectRefresh = true
            } else {
                repositoryScope.launch { refreshAll() }
            }
        }
        NetworkMonitor.onTabVisible {
            repositoryScope.launch { refreshIfStale() }
        }
        repositoryScope.launch {
            hydrateFromLocalCache()
            refreshAll()
        }
    }

    private fun applyInitialData(initialData: InitialDataResponse) {
        _members.value = initialData.members
        _events.value = initialData.events
        _episodes.value = initialData.episodes
        _wineList.value = initialData.wines
        _aboutItems.value = initialData.aboutItems
        _memberSpotlight.value = initialData.memberSpotlight
        _featuredWinesResponse.value = initialData.featuredWines
        // Preserve already-fetched full content blocks on individual blog posts
        // if incoming payload is compact (summary-only) and updatedAt matches.
        _blogPosts.value = mergeCompactBlogPosts(
            existingPosts = _blogPosts.value,
            incomingPosts = initialData.blogPosts?.posts,
        )
        _featureFlags.value = initialData.featureFlags
        _whatsNew.value = initialData.whatsNew
        _eventPromo.value = initialData.eventPromo
        _hasLoadedInitialData.value = true
    }

    private suspend fun hydrateFromLocalCache() {
        try {
            if (_hasLoadedInitialData.value) return
            val cached = LocalCacheStore.loadInitialData() ?: return
            // Re-check after suspend point so stale cache never overwrites fresh network data
            if (_hasLoadedInitialData.value) return
            applyInitialData(cached.data)
            cachedInitialDataEtag = cached.etag
            _lastSyncedAt.value = cached.savedAtMs
            _lastError.value = null
            _isShowingCachedData.value = true
            _initialLoadComplete.value = true
        } finally {
            initialCacheHydration.complete(Unit)
        }
    }

    /**
     * Revalidates initial data in the background only if older than [maxAgeMs].
     */
    suspend fun refreshIfStale(maxAgeMs: Long = 5 * 60_000L) {
        if (!NetworkMonitor.isOnline.value) return
        val last = _lastSyncedAt.value ?: 0L
        val now = Clock.System.now().toEpochMilliseconds()
        if (now - last >= maxAgeMs) {
            refreshAll()
        }
    }

    /**
     * Re-fetches all data from the server using Stale-While-Revalidate +
     * `If-None-Match` ETag validation and singleflight coalescing.
     * Never wipes already-loaded or cached content on network errors.
     */
    suspend fun refreshAll() {
        // Ensure initial IndexedDB cache hydration settles first so early
        // onTabVisible/onReconnect/PTR calls never race ahead with a null ETag
        // or set a stale offline error before cached data hydrates.
        initialCacheHydration.await()
        inFlightRefresh?.let { existing ->
            existing.await()
            return
        }
        val deferred = CompletableDeferred<Unit>()
        inFlightRefresh = deferred
        repositoryScope.launch {
            _isRefreshing.value = true
            var completedNormally = false
            try {
                if (!NetworkMonitor.isOnline.value) {
                    if (!_hasLoadedInitialData.value) {
                        _lastError.value =
                            "You're offline. Connect to the internet to load Wine Down Wednesday."
                    }
                    completedNormally = true
                    return@launch
                }

                // Primary: single batch call with conditional ETag support
                val conditionalEtag = if (_hasLoadedInitialData.value) cachedInitialDataEtag else null
                when (val result = remoteDataSource.fetchInitialDataConditional(
                    ifNoneMatch = conditionalEtag,
                )) {
                    is InitialDataFetchResult.Fresh -> {
                        applyInitialData(result.data)
                        cachedInitialDataEtag = result.etag
                        _isShowingCachedData.value = false
                        _lastError.value = null
                        _lastSyncedAt.value = Clock.System.now().toEpochMilliseconds()
                        scheduleInitialDataSave(result.rawJson, result.etag)
                    }
                    is InitialDataFetchResult.NotModified -> {
                        if (!_hasLoadedInitialData.value) {
                            // Guard against orphaned ETag / 304 blank-app loop: clear ETag + cache
                            // and refetch unconditionally.
                            cachedInitialDataEtag = null
                            LocalCacheStore.removeKey(LocalCacheStore.KEY_INITIAL_DATA)
                            when (val retry = remoteDataSource.fetchInitialDataConditional(
                                ifNoneMatch = null,
                            )) {
                                is InitialDataFetchResult.Fresh -> {
                                    applyInitialData(retry.data)
                                    cachedInitialDataEtag = retry.etag
                                    _isShowingCachedData.value = false
                                    _lastError.value = null
                                    _lastSyncedAt.value = Clock.System.now().toEpochMilliseconds()
                                    scheduleInitialDataSave(retry.rawJson, retry.etag)
                                }
                                else -> fallbackToIndividualEndpoints()
                            }
                        } else {
                            cachedInitialDataEtag = result.etag ?: cachedInitialDataEtag
                            _isShowingCachedData.value = false
                            _lastError.value = null
                            _lastSyncedAt.value = Clock.System.now().toEpochMilliseconds()
                            repositoryScope.launch {
                                delay(1500L)
                                LocalCacheStore.touchInitialDataTimestamp(cachedInitialDataEtag)
                            }
                        }
                    }
                    is InitialDataFetchResult.Failed -> {
                        fallbackToIndividualEndpoints()
                    }
                }
                completedNormally = true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (!_hasLoadedInitialData.value) {
                    _lastError.value =
                        "Unable to load content right now. Check your connection and retry."
                }
                completedNormally = true
            } finally {
                if (completedNormally) {
                    _initialLoadComplete.value = true
                    _hasCompletedNetworkRefresh.value = true
                }
                _isRefreshing.value = false
                if (inFlightRefresh === deferred) {
                    inFlightRefresh = null
                }
                deferred.complete(Unit)
                if (pendingReconnectRefresh) {
                    pendingReconnectRefresh = false
                    repositoryScope.launch { refreshAll() }
                }
            }
        }
        deferred.await()
    }

    private suspend fun fallbackToIndividualEndpoints() {
        // Only fall back to individual endpoints when online and no cached data exists
        if (NetworkMonitor.isOnline.value && !_hasLoadedInitialData.value) {
            var anySucceeded = false
            coroutineScope {
                val outcomes = awaitAll(
                    async { fetchMembers() },
                    async { fetchEvents() },
                    async { fetchEpisodes() },
                    async { fetchBlogPosts() },
                    async { fetchAboutItems() },
                    async { fetchWines() },
                    async { fetchFeaturedWinesResponse() },
                    async { fetchMemberSpotlight() }
                )
                anySucceeded = outcomes.any { it }
            }
            if (anySucceeded) {
                _hasLoadedInitialData.value = true
                _isShowingCachedData.value = false
                _lastError.value = null
                _lastSyncedAt.value = Clock.System.now().toEpochMilliseconds()
            } else {
                _lastError.value =
                    "Unable to load content right now. Check your connection and retry."
            }
        } else if (!_hasLoadedInitialData.value) {
            _lastError.value =
                "Unable to load content right now. Check your connection and retry."
        }
    }

    private suspend fun fetchMembers(): Boolean {
        return try {
            val remoteMemberList = remoteDataSource.fetchMembers()
            if (remoteMemberList != null) {
                _members.value = remoteMemberList
                true
            } else false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
    }

    private suspend fun fetchEvents(): Boolean {
        return try {
            val remoteEventList = remoteDataSource.fetchEvents()
            if (remoteEventList != null) {
                _events.value = remoteEventList
                true
            } else false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
    }

    private suspend fun fetchBlogPosts(): Boolean {
        return try {
            val remoteBlogPostsResponse = remoteDataSource.fetchBlogPosts()
            if (remoteBlogPostsResponse != null) {
                _blogPosts.value = remoteBlogPostsResponse.posts
                true
            } else false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
    }

    private suspend fun fetchEpisodes(): Boolean {
        return try {
            val remoteEpisodeList = remoteDataSource.fetchEpisodes()
            if (remoteEpisodeList != null) {
                _episodes.value = remoteEpisodeList
                true
            } else false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
    }

    private suspend fun fetchAboutItems(): Boolean {
        return try {
            val remoteAboutItemList = remoteDataSource.fetchAboutItems()
            if (remoteAboutItemList.isNotEmpty()) {
                _aboutItems.value = remoteAboutItemList
                true
            } else false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun fetchWines(): Boolean {
        return try {
            val remoteWineList = remoteDataSource.fetchWines()
            if (remoteWineList != null) {
                _wineList.value = remoteWineList
                true
            } else false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
    }

    private suspend fun fetchMemberSpotlight(): Boolean {
        return try {
            val members = remoteDataSource.fetchMemberSpotlight()
            if (members.isNotEmpty()) {
                _memberSpotlight.value = members
                true
            } else false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
    }

    private suspend fun fetchFeaturedWinesResponse(): Boolean {
        return try {
            val featuredWines = remoteDataSource.fetchFeaturedWines()
            if (featuredWines != null) {
                _featuredWinesResponse.value = featuredWines
                true
            } else false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Fetches a full blog post (including `content` blocks) using IndexedDB
     * cache-first when available and updating the in-memory `_blogPosts` list.
     */
    suspend fun fetchBlogPostById(postId: String): BlogPost? {
        val cached = LocalCacheStore.loadBlogPost(postId)
        if (!NetworkMonitor.isOnline.value) {
            return cached?.data
        }
        val remote = try {
            remoteDataSource.fetchBlogPost(postId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        if (remote != null) {
            LocalCacheStore.saveBlogPost(remote)
            _blogPosts.value = _blogPosts.value?.map { existing ->
                if (existing.id == remote.id) remote else existing
            }
            return remote
        }
        return cached?.data
    }

    /**
     * Updates a single wine's aggregate rating/reviewCount locally after an
     * optimistic review mutation without re-fetching the entire wine catalog.
     */
    fun updateLocalWineReviewStats(
        wineId: Long,
        averageRating: Double,
        reviewCount: Int,
    ) {
        _wineList.value = _wineList.value?.map { w ->
            if (w.id == wineId) {
                w.copy(averageRating = averageRating, reviewCount = reviewCount)
            } else {
                w
            }
        }
        _featuredWinesResponse.value = _featuredWinesResponse.value?.let { featured ->
            featured.copy(
                wines = featured.wines.map { w ->
                    if (w.id == wineId) {
                        w.copy(averageRating = averageRating, reviewCount = reviewCount)
                    } else {
                        w
                    }
                }
            )
        }
    }


    suspend fun generatePasskeyRegistrationOptions(email: String):
            ApiResult<PublicKeyCredentialCreationOptions> {
        return remoteDataSource.generatePasskeyRegistrationOptions(email)
    }

    suspend fun generatePasskeyAuthenticationOptions(email: String):
            ApiResult<PublicKeyCredentialRequestOptions> {
        return remoteDataSource.generatePasskeyAuthenticationOptions(email)
    }

    suspend fun fetchProfileFromServer(userEmail: String):
            UserProfileData? {
        return remoteDataSource.fetchUserProfile(userEmail)
    }

    suspend fun fetchProfileResult(userEmail: String): ProfileFetchResult {
        return remoteDataSource.fetchUserProfileResult(userEmail)
    }

    suspend fun saveProfileToServer(
        request: UpdateUserProfileRequest
    ): ApiResult<UserProfileData?> {
        return remoteDataSource.updateProfile(request)
    }

    suspend fun addRsvpToEvent(rsvp: RSVPRequest): ApiResult<Unit> {
        return remoteDataSource.addRsvpToEvent(rsvp)
    }

    suspend fun cancelRsvp(eventId: Long, email: String): Boolean {
        return remoteDataSource.cancelRsvp(eventId, email)
    }

    suspend fun registerFcmInstanceId(request: FcmInstanceRegistrationRequest): Boolean {
        val gen = sessionGeneration
        val key = "${request.email.trim().lowercase()}:${request.instanceId}"
        if (registeredFcmKey == key || inFlightFcmKey == key) {
            return true
        }
        inFlightFcmKey = key
        return try {
            val ok = remoteDataSource.registerFcmInstanceId(request)
            if (ok && gen == sessionGeneration) {
                registeredFcmKey = key
            }
            ok
        } finally {
            if (inFlightFcmKey == key) {
                inFlightFcmKey = null
            }
        }
    }

    suspend fun unRegisterFcmInstanceId(request: FcmInstanceRegistrationRequest): Boolean {
        clearFcmRegistration()
        return remoteDataSource.unRegisterFcmInstanceId(request)
    }

    suspend fun sendEmailVerification(email: String): SendVerificationResult {
        return remoteDataSource.sendEmailVerification(email)
    }

    suspend fun verifyPasskeyRegistrationWithToken(
        credential: RegistrationResponse,
        email: String
    ): ApiResult<FirebaseAuthResponse> {
        return remoteDataSource.verifyPasskeyRegistrationWithToken(credential, email)
    }

    suspend fun verifyPasskeyAuthenticationWithToken(
        credential: AuthenticationResponse,
        email: String
    ): ApiResult<FirebaseAuthResponse> {
        return remoteDataSource.verifyPasskeyAuthenticationWithToken(credential, email)
    }

    suspend fun registerWithEmailPassword(
        request: EmailPasswordRequest
    ): ApiResult<FirebaseAuthResponse> {
        return remoteDataSource.registerWithEmailPassword(request)
    }

    suspend fun signInWithEmailPassword(
        request: EmailPasswordRequest
    ): ApiResult<FirebaseAuthResponse> {
        return remoteDataSource.signInWithEmailPassword(request)
    }

    suspend fun linkPasswordToAccount(request: EmailPasswordRequest): Boolean {
        return remoteDataSource.linkPasswordToAccount(request)
    }

    suspend fun changePassword(request: ChangePasswordRequest): ApiResult<Unit> {
        return remoteDataSource.changePassword(request)
    }

    suspend fun sendPasswordResetEmail(email: String): Boolean {
        return remoteDataSource.sendPasswordResetEmail(email)
    }

    suspend fun fetchStreamToken(
        forceRefresh: Boolean = false
    ): net.winedownwednesday.web.data.network.ApiResult<net.winedownwednesday.web.data.models.StreamTokenResponse> {
        return remoteDataSource.fetchStreamToken(forceRefresh = forceRefresh)
    }

    // ─── Moderation ─────────────────────────────────────────────────────────

    suspend fun blockUser(targetEmail: String): Boolean {
        val gen = sessionGeneration
        val ok = remoteDataSource.blockUser(targetEmail)
        if (ok && gen == sessionGeneration) {
            // Invalidate any pre-mutation in-flight getBlockedUsers fetch so its
            // stale server response cannot overwrite this mutation for 60s.
            blockedUsersFetchSeq++
            // Only mutate when cache is already populated; leave null when unloaded
            // so the next read fetches the complete authoritative blocked list.
            val updated = nextBlockedUsersOnBlock(_blockedUsers.value, targetEmail)
            _blockedUsers.value = updated
            inFlightBlockedUsers?.complete(updated ?: emptyList())
            inFlightBlockedUsers = null
            inFlightBlockedUsersForced = false
            _isLoadingBlockedUsers.value = false
        }
        return ok
    }

    suspend fun unblockUser(targetEmail: String): Boolean {
        val gen = sessionGeneration
        val ok = remoteDataSource.unblockUser(targetEmail)
        if (ok && gen == sessionGeneration) {
            blockedUsersFetchSeq++
            val updated = nextBlockedUsersOnUnblock(_blockedUsers.value, targetEmail)
            _blockedUsers.value = updated
            inFlightBlockedUsers?.complete(updated ?: emptyList())
            inFlightBlockedUsers = null
            inFlightBlockedUsersForced = false
            _isLoadingBlockedUsers.value = false
        }
        return ok
    }

    suspend fun flagUser(targetEmail: String, reason: String?, category: String): Boolean {
        return remoteDataSource.flagUser(targetEmail, reason, category)
    }

    suspend fun flagMessage(messageId: String, reason: String?, category: String): Boolean {
        return remoteDataSource.flagMessage(messageId, reason, category)
    }

    /**
     * Forces a fresh network fetch of the authenticated user's blocked-user IDs.
     */
    suspend fun refreshBlockedUsers(): List<String> = getBlockedUsers(forceRefresh = true)

    /**
     * Fetches the authenticated user's blocked-user IDs with a 60s in-memory
     * cache and singleflight coalescing so Settings and Messaging never fire
     * duplicate `getBlockedUsers` requests.
     */
    suspend fun getBlockedUsers(forceRefresh: Boolean = false): List<String> {
        val gen = sessionGeneration
        val now = Clock.System.now().toEpochMilliseconds()
        val cached = _blockedUsers.value
        if (!forceRefresh && cached != null && (now - blockedUsersFetchedAtMs) < 60_000L) {
            _blockedUsersLoaded.value = true
            _blockedUsersError.value = null
            return cached
        }
        if (!NetworkMonitor.isOnline.value) {
            if (cached != null && _blockedUsersLoaded.value && !forceRefresh) {
                return cached
            }
            if (gen == sessionGeneration) {
                val next = reduceBlockedUsersFetch(
                    current = currentBlockedUsersState(),
                    result = ApiResult.Error(""),
                    isOnline = false,
                )
                applyBlockedUsersState(next)
                return next.users ?: emptyList()
            }
            return emptyList()
        }
        inFlightBlockedUsers?.let { existing ->
            if (!forceRefresh || inFlightBlockedUsersForced) {
                return existing.await()
            }
        }
        val deferred = CompletableDeferred<List<String>>()
        val seq = ++blockedUsersFetchSeq
        inFlightBlockedUsers = deferred
        inFlightBlockedUsersForced = forceRefresh
        repositoryScope.launch {
            _isLoadingBlockedUsers.value = true
            _blockedUsersError.value = null
            try {
                when (val result = remoteDataSource.getBlockedUsers()) {
                    is ApiResult.Success -> {
                        val fresh = result.data
                        if (gen == sessionGeneration && seq == blockedUsersFetchSeq) {
                            val next = reduceBlockedUsersFetch(
                                current = currentBlockedUsersState(),
                                result = result,
                                isOnline = NetworkMonitor.isOnline.value,
                            )
                            applyBlockedUsersState(next)
                            blockedUsersFetchedAtMs = Clock.System.now().toEpochMilliseconds()
                            deferred.complete(fresh)
                        } else {
                            deferred.complete(
                                if (gen == sessionGeneration) _blockedUsers.value ?: fresh else emptyList()
                            )
                        }
                    }
                    is ApiResult.Error -> {
                        // Never poison cache on transient/offline errors; surface error state
                        val fallback = if (gen == sessionGeneration && seq == blockedUsersFetchSeq) {
                            val next = reduceBlockedUsersFetch(
                                current = currentBlockedUsersState(),
                                result = result,
                                isOnline = NetworkMonitor.isOnline.value,
                            )
                            applyBlockedUsersState(next)
                            next.users ?: emptyList()
                        } else {
                            if (gen == sessionGeneration) _blockedUsers.value ?: emptyList() else emptyList()
                        }
                        deferred.complete(fallback)
                    }
                }
            } catch (e: CancellationException) {
                deferred.cancel(e)
                throw e
            } catch (t: Throwable) {
                val fallback = if (gen == sessionGeneration && seq == blockedUsersFetchSeq) {
                    val next = reduceBlockedUsersFetch(
                        current = currentBlockedUsersState(),
                        result = ApiResult.Error(t.message ?: ""),
                        isOnline = NetworkMonitor.isOnline.value,
                    )
                    applyBlockedUsersState(next)
                    next.users ?: emptyList()
                } else {
                    if (gen == sessionGeneration) _blockedUsers.value ?: emptyList() else emptyList()
                }
                deferred.complete(fallback)
            } finally {
                if (inFlightBlockedUsers === deferred) {
                    inFlightBlockedUsers = null
                    inFlightBlockedUsersForced = false
                    if (gen == sessionGeneration) {
                        _isLoadingBlockedUsers.value = false
                    }
                }
            }
        }
        return deferred.await()
    }

    suspend fun deleteAccount(confirmPhrase: String): Boolean {
        return remoteDataSource.deleteAccount(confirmPhrase)
    }

    // ─── Wine Reviews ─────────────────────────────────────────────────────────

    suspend fun getWineReviews(wineId: Long):
            net.winedownwednesday.web.data.models.WineReviewsResponse? {
        return remoteDataSource.getWineReviews(wineId)
    }

    suspend fun getMyWineReview(wineId: Long):
            net.winedownwednesday.web.data.models.WineReview? {
        return remoteDataSource.getMyWineReview(wineId)
    }

    suspend fun submitWineReview(
        request: net.winedownwednesday.web.data.models.SubmitReviewRequest
    ): Boolean {
        return remoteDataSource.submitWineReview(request)
    }

    suspend fun deleteMyWineReview(wineId: Long): Boolean {
        return remoteDataSource.deleteMyWineReview(wineId)
    }

    suspend fun flagWineReview(
        request: net.winedownwednesday.web.data.models.FlagReviewRequest
    ): Boolean {
        return remoteDataSource.flagWineReview(request)
    }

    // ─── Passkey Management ─────────────────────────────────────────────

    suspend fun getPasskeys() =
        remoteDataSource.getPasskeys()

    suspend fun deletePasskey(credentialId: String) =
        remoteDataSource.deletePasskey(credentialId)

    suspend fun renamePasskey(
        credentialId: String, label: String
    ) = remoteDataSource.renamePasskey(credentialId, label)

}

internal fun mergeCompactBlogPosts(
    existingPosts: List<BlogPost>?,
    incomingPosts: List<BlogPost>?,
): List<BlogPost> {
    val existingById = existingPosts
        ?.filter { it.content.isNotEmpty() }
        ?.associateBy { it.id }
        .orEmpty()
    return incomingPosts?.map { incoming ->
        if (incoming.content.isEmpty()) {
            val existing = existingById[incoming.id]
            if (existing != null &&
                incoming.updatedAt.isNotBlank() &&
                existing.updatedAt == incoming.updatedAt
            ) {
                incoming.copy(content = existing.content)
            } else {
                incoming
            }
        } else {
            incoming
        }
    } ?: emptyList()
}

internal fun nextBlockedUsersOnBlock(
    current: List<String>?,
    target: String,
): List<String>? {
    if (current == null) return null
    return if (target in current) current else current + target
}

internal fun nextBlockedUsersOnUnblock(
    current: List<String>?,
    target: String,
): List<String>? {
    return current?.filterNot { it == target }
}

internal data class BlockedUsersState(
    val users: List<String>? = null,
    val loaded: Boolean = false,
    val error: String? = null,
)

internal fun clearBlockedUsersState(): BlockedUsersState = BlockedUsersState()

internal fun reduceBlockedUsersFetch(
    current: BlockedUsersState,
    result: ApiResult<List<String>>,
    isOnline: Boolean = true,
): BlockedUsersState {
    return when (result) {
        is ApiResult.Success -> BlockedUsersState(
            users = result.data,
            loaded = true,
            error = null,
        )
        is ApiResult.Error -> {
            val errorMsg = if (!isOnline) {
                "You're offline. Connect to the internet to view blocked users."
            } else {
                result.message.takeIf { it.isNotBlank() }
                    ?: "Couldn't load blocked users. Check your connection and try again."
            }
            current.copy(error = errorMsg)
        }
    }
}