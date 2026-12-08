package net.winedownwednesday.web.viewmodels

import kotlinx.coroutines.Job
import kotlinx.coroutines.await
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import net.winedownwednesday.web.data.cache.LocalCacheStore
import net.winedownwednesday.web.data.network.JsonInstanceProvider
import net.winedownwednesday.web.data.network.NetworkMonitor
import net.winedownwednesday.web.AiBridgeExt
import net.winedownwednesday.web.awaitAiBridgeReady
import net.winedownwednesday.web.FirebaseBridge
import net.winedownwednesday.web.data.Wine
import net.winedownwednesday.web.data.models.FlagReviewRequest
import net.winedownwednesday.web.data.models.SubmitReviewRequest
import net.winedownwednesday.web.data.models.WineReview
import net.winedownwednesday.web.data.models.WineReviewsResponse
import net.winedownwednesday.web.data.repositories.AppRepository
import net.winedownwednesday.web.data.network.CloudFunctionUrls
import kotlin.time.Clock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

class WinePageViewModel(
    private val repository: AppRepository
) : ViewModel() {

    // ─── Wine list state ──────────────────────────────────────────────────────

    val wineList: StateFlow<List<Wine>?> = repository.wineList

    val isLoading: StateFlow<Boolean> = combine(
        repository.wineList,
        repository.initialLoadComplete,
    ) { wines, initialDone ->
        wines == null && !initialDone
    }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val lastError: StateFlow<String?> = repository.lastError

    private val _selectedWine = MutableStateFlow<Wine?>(null)
    val selectedWine: StateFlow<Wine?> = _selectedWine.asStateFlow()

    /** Set by external callers (e.g. Vino card tap) to auto-select a wine by name. */
    private val _pendingWineName = MutableStateFlow<String?>(null)
    val pendingWineName: StateFlow<String?> = _pendingWineName.asStateFlow()

    fun setPendingWineName(name: String) { _pendingWineName.value = name }
    fun clearPendingWineName() { _pendingWineName.value = null }

    /** Set when navigating via a shared deep link with wineId query param. */
    private val _pendingWineId = MutableStateFlow<Long?>(null)
    val pendingWineId: StateFlow<Long?> = _pendingWineId.asStateFlow()

    fun setPendingWineId(id: Long) { _pendingWineId.value = id }
    fun clearPendingWineId() { _pendingWineId.value = null }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _recPanelExpanded = MutableStateFlow(false)
    val recPanelExpanded: StateFlow<Boolean> = _recPanelExpanded.asStateFlow()

    fun setSearchQuery(query: String) { _searchQuery.value = query }
    fun setRecPanelExpanded(expanded: Boolean) { _recPanelExpanded.value = expanded }

    // Per-wine in-memory review cache + active job cancellation for snappy wine switching
    private val reviewsMemoryCache = mutableMapOf<Long, List<WineReview>>()
    private val reviewsHasMoreCache = mutableMapOf<Long, Boolean>()
    private val myReviewMemoryCache = mutableMapOf<Long, WineReview?>()
    private var loadReviewsJob: Job? = null
    private var loadMyReviewJob: Job? = null
    private var fetchRecsJob: Job? = null
    private var userSessionEpoch: Long = 0L

    fun setSelectedWine(wine: Wine?) {
        val previousId = _selectedWine.value?.id
        _selectedWine.value = wine
        if (wine != null) {
            if (wine.id == previousId && _hasFetchedReviews.value) {
                return
            }
            _reviewDeleteError.value = null
            loadReviewsForWine(wine.id)
            if (isSignedIn()) {
                loadMyReview(wine.id)
            } else {
                _myReviewForSelectedWine.value = null
            }
        } else {
            loadReviewsJob?.cancel()
            loadMyReviewJob?.cancel()
            _reviewsForSelectedWine.value = emptyList()
            _myReviewForSelectedWine.value = null
            _hasFetchedReviews.value = false
            _isLoadingReviews.value = false
            _reviewDeleteError.value = null
        }
    }

    private fun isSignedIn(): Boolean = try {
        FirebaseBridge.getCurrentUser() != null
    } catch (_: Exception) {
        false
    }

    fun clearSelectedWine() {
        loadReviewsJob?.cancel()
        loadMyReviewJob?.cancel()
        _selectedWine.value = null
        _reviewsForSelectedWine.value = emptyList()
        _myReviewForSelectedWine.value = null
        _hasFetchedReviews.value = false
        _isLoadingReviews.value = false
        _reviewDeleteError.value = null
    }

    // ─── Review state ─────────────────────────────────────────────────────────

    private val _reviewsForSelectedWine = MutableStateFlow<List<WineReview>>(emptyList())
    val reviewsForSelectedWine: StateFlow<List<WineReview>> =
        _reviewsForSelectedWine.asStateFlow()

    private val _myReviewForSelectedWine = MutableStateFlow<WineReview?>(null)
    val myReviewForSelectedWine: StateFlow<WineReview?> =
        _myReviewForSelectedWine.asStateFlow()

    private val _isLoadingReviews = MutableStateFlow(false)
    val isLoadingReviews: StateFlow<Boolean> = _isLoadingReviews.asStateFlow()

    private val _hasFetchedReviews = MutableStateFlow(false)
    val hasFetchedReviews: StateFlow<Boolean> = _hasFetchedReviews.asStateFlow()

    private val _isSubmittingReview = MutableStateFlow(false)
    val isSubmittingReview: StateFlow<Boolean> = _isSubmittingReview.asStateFlow()

    private val _isDeletingReview = MutableStateFlow(false)
    val isDeletingReview: StateFlow<Boolean> = _isDeletingReview.asStateFlow()

    private val _reviewSubmitError = MutableStateFlow<String?>(null)
    val reviewSubmitError: StateFlow<String?> = _reviewSubmitError.asStateFlow()

    private val _reviewDeleteError = MutableStateFlow<String?>(null)
    val reviewDeleteError: StateFlow<String?> = _reviewDeleteError.asStateFlow()

    private val _reviewSubmitSuccess = MutableStateFlow(false)
    val reviewSubmitSuccess: StateFlow<Boolean> = _reviewSubmitSuccess.asStateFlow()

    // ─── Review actions ───────────────────────────────────────────────────────

    fun loadReviewsForWine(wineId: Long, forceRefresh: Boolean = false) {
        loadReviewsJob?.cancel()
        loadReviewsJob = viewModelScope.launch {
            // 1. Instant hit from in-memory cache
            val memCached = reviewsMemoryCache[wineId]
            if (memCached != null) {
                _reviewsForSelectedWine.value = memCached
                _hasFetchedReviews.value = true
                _isLoadingReviews.value = false
                if (!forceRefresh) {
                    // Revalidate silently in background if online
                    if (NetworkMonitor.isOnline.value) {
                        val fresh = repository.getWineReviews(wineId)
                        if (fresh != null) {
                            reviewsMemoryCache[wineId] = fresh.reviews
                            reviewsHasMoreCache[wineId] = fresh.hasMore
                            LocalCacheStore.saveWineReviews(wineId, fresh)
                            if (_selectedWine.value?.id == wineId) {
                                _reviewsForSelectedWine.value = fresh.reviews
                            }
                        }
                    }
                    return@launch
                }
            } else {
                _isLoadingReviews.value = true
                _hasFetchedReviews.value = false
                // 2. Hydrate from IndexedDB before hitting network
                val diskCached = LocalCacheStore.loadWineReviews(wineId)
                if (diskCached != null) {
                    reviewsMemoryCache[wineId] = diskCached.data.reviews
                    reviewsHasMoreCache[wineId] = diskCached.data.hasMore
                    if (_selectedWine.value?.id == wineId) {
                        _reviewsForSelectedWine.value = diskCached.data.reviews
                        _hasFetchedReviews.value = true
                        _isLoadingReviews.value = false
                    }
                }
            }

            if (!NetworkMonitor.isOnline.value) {
                if (_selectedWine.value?.id == wineId) {
                    _isLoadingReviews.value = false
                }
                return@launch
            }

            try {
                val response = repository.getWineReviews(wineId)
                if (response != null) {
                    reviewsMemoryCache[wineId] = response.reviews
                    reviewsHasMoreCache[wineId] = response.hasMore
                    LocalCacheStore.saveWineReviews(wineId, response)
                    if (_selectedWine.value?.id == wineId) {
                        _reviewsForSelectedWine.value = response.reviews
                        _hasFetchedReviews.value = true
                    }
                }
            } catch (_: Exception) {
                // Keep any cached reviews intact on network error
            } finally {
                if (_selectedWine.value?.id == wineId) {
                    _isLoadingReviews.value = false
                }
            }
        }
    }

    fun loadMyReview(wineId: Long) {
        loadMyReviewJob?.cancel()
        if (!isSignedIn()) {
            _myReviewForSelectedWine.value = null
            return
        }
        if (myReviewMemoryCache.containsKey(wineId)) {
            _myReviewForSelectedWine.value = myReviewMemoryCache[wineId]
        }
        if (!NetworkMonitor.isOnline.value) return
        val epoch = userSessionEpoch
        loadMyReviewJob = viewModelScope.launch {
            try {
                val fetched = repository.getMyWineReview(wineId)
                if (!isActive || epoch != userSessionEpoch) return@launch
                myReviewMemoryCache[wineId] = fetched
                if (_selectedWine.value?.id == wineId) {
                    _myReviewForSelectedWine.value = fetched
                }
            } catch (_: Exception) {}
        }
    }

    /**
     * Applies an optimistic rating/count update for [wineId] without corrupting
     * aggregates on paginated wines (>20 reviews). When [hasMore] is true or
     * [previousWine]'s server `reviewCount` exceeds the loaded visible list,
     * applies an incremental delta to the server aggregate instead of
     * recomputing solely from the first page.
     */
    private fun applyOptimisticWineStats(
        wineId: Long,
        previousWine: Wine?,
        previousReviews: List<WineReview>,
        updatedReviews: List<WineReview>,
        hasMore: Boolean,
        oldRating: Int?,
        newRating: Int?,
    ) {
        val visibleBefore = previousReviews.count { !it.flagged }
        val isPaginated = hasMore ||
            (previousWine != null && previousWine.reviewCount > visibleBefore)

        val (avg, count) = if (isPaginated) {
            if (previousWine == null) return
            val prevCount = previousWine.reviewCount
            val prevSum = previousWine.averageRating * prevCount
            when {
                newRating != null && oldRating == null -> {
                    val nextCount = prevCount + 1
                    val nextAvg = ((prevSum + newRating) / nextCount).coerceIn(0.0, 5.0)
                    nextAvg to nextCount
                }
                newRating != null && oldRating != null -> {
                    val nextCount = prevCount.coerceAtLeast(1)
                    val nextAvg = ((prevSum - oldRating + newRating) / nextCount)
                        .coerceIn(0.0, 5.0)
                    nextAvg to nextCount
                }
                newRating == null && oldRating != null -> {
                    val nextCount = (prevCount - 1).coerceAtLeast(0)
                    val nextAvg = if (nextCount > 0) {
                        ((prevSum - oldRating) / nextCount).coerceIn(0.0, 5.0)
                    } else 0.0
                    nextAvg to nextCount
                }
                else -> return
            }
        } else {
            val visible = updatedReviews.filter { !it.flagged }
            val nextCount = visible.size
            val nextAvg = if (nextCount > 0) {
                visible.sumOf { it.rating }.toDouble() / nextCount
            } else 0.0
            nextAvg to nextCount
        }

        repository.updateLocalWineReviewStats(wineId, avg, count)
        if (_selectedWine.value?.id == wineId) {
            _selectedWine.value = _selectedWine.value?.copy(
                averageRating = avg,
                reviewCount = count,
            )
        }
    }

    private fun rollbackReviewMutation(
        wineId: Long,
        previousReviews: List<WineReview>,
        previousMyReview: WineReview?,
        previousWine: Wine?,
    ) {
        reviewsMemoryCache[wineId] = previousReviews
        myReviewMemoryCache[wineId] = previousMyReview
        if (previousWine != null) {
            repository.updateLocalWineReviewStats(
                wineId, previousWine.averageRating, previousWine.reviewCount
            )
        }
        // Only touch active UI state if the user is still viewing this exact wine
        if (_selectedWine.value?.id == wineId) {
            _reviewsForSelectedWine.value = previousReviews
            _myReviewForSelectedWine.value = previousMyReview
            if (previousWine != null) {
                _selectedWine.value = previousWine
            }
        }
    }

    fun submitReview(wineId: Long, rating: Int, reviewText: String?, userName: String?) {
        if (!NetworkMonitor.isOnline.value) {
            _reviewSubmitError.value = "You're offline. Reconnect to submit a review."
            return
        }
        viewModelScope.launch {
            _isSubmittingReview.value = true
            _reviewSubmitError.value = null
            _reviewSubmitSuccess.value = false
            val previousReviews = reviewsMemoryCache[wineId]
                ?: if (_selectedWine.value?.id == wineId) _reviewsForSelectedWine.value else emptyList()
            val previousMyReview = if (_selectedWine.value?.id == wineId) {
                _myReviewForSelectedWine.value
            } else {
                myReviewMemoryCache[wineId]
            }
            val previousWine = if (_selectedWine.value?.id == wineId) {
                _selectedWine.value
            } else {
                repository.wineList.value?.firstOrNull { it.id == wineId }
            }
            val preservedHasMore = reviewsHasMoreCache[wineId] == true
            val trimmedText = reviewText?.trim()?.takeIf { it.isNotEmpty() }
            val trimmedName = userName?.trim()?.takeIf { it.isNotEmpty() }
            val currentEmail = try {
                FirebaseBridge.getCurrentUser()
                    ?.unsafeCast<net.winedownwednesday.web.FirebaseUser>()
                    ?.email ?: ""
            } catch (_: Exception) { "" }

            // Optimistic update: reflect new/edited review and aggregate locally immediately
            val optimisticReview = WineReview(
                wineId = wineId,
                userEmail = currentEmail,
                userName = trimmedName ?: previousMyReview?.userName ?: "You",
                rating = rating,
                reviewText = trimmedText,
                createdAt = previousMyReview?.createdAt ?: Clock.System.now().toString(),
                updatedAt = Clock.System.now().toString(),
            )
            val updatedList = listOf(optimisticReview) + previousReviews.filterNot {
                currentEmail.isNotBlank() && it.userEmail.equals(currentEmail, ignoreCase = true)
            }
            reviewsMemoryCache[wineId] = updatedList
            myReviewMemoryCache[wineId] = optimisticReview
            if (_selectedWine.value?.id == wineId) {
                _myReviewForSelectedWine.value = optimisticReview
                _reviewsForSelectedWine.value = updatedList
            }
            applyOptimisticWineStats(
                wineId = wineId,
                previousWine = previousWine,
                previousReviews = previousReviews,
                updatedReviews = updatedList,
                hasMore = preservedHasMore,
                oldRating = previousMyReview?.takeIf { !it.flagged }?.rating,
                newRating = rating,
            )

            try {
                val request = SubmitReviewRequest(
                    wineId = wineId,
                    rating = rating,
                    reviewText = trimmedText,
                    userName = trimmedName
                )
                val ok = repository.submitWineReview(request)
                if (ok) {
                    if (_selectedWine.value?.id == wineId) {
                        _reviewSubmitSuccess.value = true
                    }
                    LocalCacheStore.saveWineReviews(
                        wineId,
                        WineReviewsResponse(reviews = updatedList, hasMore = preservedHasMore)
                    )
                    // Background silent reconciliation without full wine catalog refetch
                    if (_selectedWine.value?.id == wineId) {
                        loadReviewsForWine(wineId, forceRefresh = true)
                    }
                } else {
                    rollbackReviewMutation(wineId, previousReviews, previousMyReview, previousWine)
                    if (_selectedWine.value?.id == wineId) {
                        _reviewSubmitError.value = "Failed to submit review. Please try again."
                    }
                }
            } catch (e: Exception) {
                rollbackReviewMutation(wineId, previousReviews, previousMyReview, previousWine)
                if (_selectedWine.value?.id == wineId) {
                    _reviewSubmitError.value = e.message ?: "An error occurred."
                }
            } finally {
                _isSubmittingReview.value = false
            }
        }
    }

    fun deleteMyReview(wineId: Long) {
        if (!NetworkMonitor.isOnline.value) {
            _reviewDeleteError.value = "You're offline. Reconnect to delete your review."
            return
        }
        viewModelScope.launch {
            _isDeletingReview.value = true
            _reviewDeleteError.value = null
            val previousReviews = reviewsMemoryCache[wineId]
                ?: if (_selectedWine.value?.id == wineId) _reviewsForSelectedWine.value else emptyList()
            val previousMyReview = if (_selectedWine.value?.id == wineId) {
                _myReviewForSelectedWine.value
            } else {
                myReviewMemoryCache[wineId]
            }
            val previousWine = if (_selectedWine.value?.id == wineId) {
                _selectedWine.value
            } else {
                repository.wineList.value?.firstOrNull { it.id == wineId }
            }
            val preservedHasMore = reviewsHasMoreCache[wineId] == true
            val myEmail = previousMyReview?.userEmail.orEmpty()

            // Optimistic removal
            val updatedList = if (myEmail.isNotBlank()) {
                previousReviews.filterNot { it.userEmail.equals(myEmail, ignoreCase = true) }
            } else {
                previousReviews
            }
            reviewsMemoryCache[wineId] = updatedList
            myReviewMemoryCache[wineId] = null
            if (_selectedWine.value?.id == wineId) {
                _myReviewForSelectedWine.value = null
                _reviewsForSelectedWine.value = updatedList
            }
            applyOptimisticWineStats(
                wineId = wineId,
                previousWine = previousWine,
                previousReviews = previousReviews,
                updatedReviews = updatedList,
                hasMore = preservedHasMore,
                oldRating = previousMyReview?.takeIf { !it.flagged }?.rating,
                newRating = null,
            )

            try {
                val ok = repository.deleteMyWineReview(wineId)
                if (ok) {
                    LocalCacheStore.saveWineReviews(
                        wineId,
                        WineReviewsResponse(reviews = updatedList, hasMore = preservedHasMore)
                    )
                } else {
                    rollbackReviewMutation(wineId, previousReviews, previousMyReview, previousWine)
                    if (_selectedWine.value?.id == wineId) {
                        _reviewDeleteError.value = "Failed to delete review. Please try again."
                    }
                }
            } catch (e: Exception) {
                rollbackReviewMutation(wineId, previousReviews, previousMyReview, previousWine)
                if (_selectedWine.value?.id == wineId) {
                    _reviewDeleteError.value = e.message ?: "Failed to delete review. Please try again."
                }
            } finally {
                _isDeletingReview.value = false
            }
        }
    }

    private val _isFlaggingReview = MutableStateFlow(false)
    val isFlaggingReview: StateFlow<Boolean> = _isFlaggingReview.asStateFlow()

    private val _flagSuccess = MutableStateFlow(false)
    val flagSuccess: StateFlow<Boolean> = _flagSuccess.asStateFlow()

    private val _flagError = MutableStateFlow<String?>(null)
    val flagError: StateFlow<String?> = _flagError.asStateFlow()

    fun flagReview(wineId: Long, reviewerEmail: String, reason: String?) {
        viewModelScope.launch {
            _isFlaggingReview.value = true
            _flagError.value = null
            _flagSuccess.value = false
            try {
                repository.flagWineReview(
                    FlagReviewRequest(
                        wineId = wineId,
                        reviewerEmail = reviewerEmail,
                        reason = reason?.trim()?.takeIf { it.isNotEmpty() }
                    )
                )
                _flagSuccess.value = true
            } catch (e: Exception) {
                _flagError.value = e.message ?: "Failed to submit flag."
            } finally {
                _isFlaggingReview.value = false
            }
        }
    }

    fun clearFlagFeedback() {
        _flagSuccess.value = false
        _flagError.value = null
    }

    fun clearReviewFeedback() {
        _reviewSubmitError.value = null
        _reviewSubmitSuccess.value = false
    }

    fun clearReviewDeleteError() {
        _reviewDeleteError.value = null
    }

    fun clearUserState() {
        userSessionEpoch++
        loadMyReviewJob?.cancel()
        loadMyReviewJob = null
        fetchRecsJob?.cancel()
        fetchRecsJob = null
        myReviewMemoryCache.clear()
        _myReviewForSelectedWine.value = null
        _vinoRecommendations.value = emptyList()
        _isFetchingRecs.value = false
        _reviewSubmitError.value = null
        _reviewDeleteError.value = null
        _reviewSubmitSuccess.value = false
        _flagError.value = null
        _flagSuccess.value = false
    }

    fun refresh(onComplete: () -> Unit) {
        viewModelScope.launch {
            repository.refreshAll()
            onComplete()
        }
    }

    // ─── Vino Recommendations ─────────────────────────────────────────────────

    private val _vinoRecommendations =
        MutableStateFlow<List<WineRecommendation>>(emptyList())
    val vinoRecommendations: StateFlow<List<WineRecommendation>> =
        _vinoRecommendations.asStateFlow()

    private val _isFetchingRecs = MutableStateFlow(false)
    val isFetchingRecs: StateFlow<Boolean> = _isFetchingRecs.asStateFlow()

    fun fetchVinoRecommendations() {
        if (_isFetchingRecs.value) return
        val epoch = userSessionEpoch
        fetchRecsJob?.cancel()
        fetchRecsJob = viewModelScope.launch {
            _isFetchingRecs.value = true
            try {
                val idToken = FirebaseBridge
                    .getIdToken()
                    .await<JsString?>()?.toString()
                    ?: return@launch
                if (!isActive || epoch != userSessionEpoch) return@launch
                if (!awaitAiBridgeReady()) return@launch
                if (!isActive || epoch != userSessionEpoch) return@launch
                val url = CloudFunctionUrls.RECOMMEND_WINES
                val raw = AiBridgeExt
                    .callAuthenticatedApi(url, "{}", idToken)
                    .await<JsString>()
                    .toString()
                if (!isActive || epoch != userSessionEpoch) return@launch
                val decoded = JsonInstanceProvider.json
                    .decodeFromString<Map<String, kotlinx.serialization.json.JsonElement>>(raw)
                val recsJson = decoded["recommendations"]?.toString() ?: "[]"
                _vinoRecommendations.value = JsonInstanceProvider.json
                    .decodeFromString(recsJson)
            } catch (_: Exception) {
                // Silent fail — recommendations are non-critical
            } finally {
                if (epoch == userSessionEpoch) {
                    _isFetchingRecs.value = false
                }
            }
        }
    }
}

// ─── Wine Recommendation model ────────────────────────────────────────────────

@Serializable
data class WineRecommendation(
    val name: String = "",
    val reason: String = "",
    val wine_type: String = "",
    val region: String = ""
)

// Extension used by CompactScreenWinePage / LargeScreenWinePage filter
fun Wine.matchesQuery(query: String): Boolean {
    if (query.isBlank()) return true
    val q = query.trim().lowercase()
    return name.lowercase().contains(q) ||
        type.lowercase().contains(q) ||
        country.lowercase().contains(q) ||
        region.lowercase().contains(q)
}
