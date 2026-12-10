package net.winedownwednesday.web.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.await
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import net.winedownwednesday.web.AiBridgeExt
import net.winedownwednesday.web.FirebaseBridge
import net.winedownwednesday.web.awaitAiBridgeReady
import net.winedownwednesday.web.data.cache.LocalCacheStore
import net.winedownwednesday.web.data.models.BlogPost
import net.winedownwednesday.web.data.network.CloudFunctionUrls
import net.winedownwednesday.web.data.network.NetworkMonitor
import net.winedownwednesday.web.data.repositories.AppRepository

class BlogPageViewModel(
    private val appRepository: AppRepository,
) : ViewModel() {
    val blogPosts: StateFlow<List<BlogPost>?> = appRepository.blogPosts

    /** Derived: true while blogPosts has not hydrated and initial load is still in flight. */
    val isLoading: StateFlow<Boolean> = combine(
        appRepository.blogPosts,
        appRepository.initialLoadComplete,
    ) { posts, initialDone ->
        posts == null && !initialDone
    }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val lastError: StateFlow<String?> = appRepository.lastError
    val hasCompletedNetworkRefresh: StateFlow<Boolean> = appRepository.hasCompletedNetworkRefresh

    // ─── UI State (retained across navigation) ──────────────────────────────

    private val _selectedPost = MutableStateFlow<BlogPost?>(null)
    val selectedPost: StateFlow<BlogPost?> = _selectedPost.asStateFlow()

    private val _isLoadingPostBody = MutableStateFlow(false)
    val isLoadingPostBody: StateFlow<Boolean> = _isLoadingPostBody.asStateFlow()

    private val _postBodyError = MutableStateFlow<String?>(null)
    val postBodyError: StateFlow<String?> = _postBodyError.asStateFlow()

    private val _showTldr = MutableStateFlow(false)
    val showTldr: StateFlow<Boolean> = _showTldr.asStateFlow()

    private val _isManualRefreshing = MutableStateFlow(false)
    val isManualRefreshing: StateFlow<Boolean> = _isManualRefreshing.asStateFlow()

    private var loadPostBodyJob: Job? = null
    private var loadPostBodyRequestId: Long = 0L
    private var loadSummaryHydrateJob: Job? = null
    private val summarizeJobs = mutableMapOf<String, Job>()
    private var userSessionEpoch: Long = 0L

    private fun isSignedIn(): Boolean = try {
        FirebaseBridge.getCurrentUser() != null
    } catch (_: Throwable) {
        false
    }

    /**
     * Hydrates a cached TL;DR summary from IndexedDB for [postId] when signed in.
     */
    fun hydrateSummaryIfCached(postId: String) {
        if (postId.isBlank() || !isSignedIn()) return
        if (_summaries.value.containsKey(postId)) return
        val epoch = userSessionEpoch
        loadSummaryHydrateJob?.cancel()
        loadSummaryHydrateJob = viewModelScope.launch {
            val cachedSummary = LocalCacheStore.loadBlogSummary(postId)
            if (isActive && epoch == userSessionEpoch && cachedSummary != null) {
                _summaries.update { it + (postId to cachedSummary) }
            }
        }
    }

    /**
     * Selects a post for reading. If the post came from a compact summary list
     * (empty `content`), immediately checks IndexedDB and lazily fetches the
     * full `BlogPost` body from `/api/blogPost`.
     */
    fun selectPost(post: BlogPost?) {
        loadPostBodyJob?.cancel()
        loadSummaryHydrateJob?.cancel()
        val requestId = ++loadPostBodyRequestId
        val previousId = _selectedPost.value?.id
        _selectedPost.value = post
        if (post == null || post.id != previousId) {
            _showTldr.value = false
        }
        _postBodyError.value = null
        if (post == null) {
            _isLoadingPostBody.value = false
            return
        }
        // Hydrate any cached TL;DR summary from IndexedDB only when signed in
        hydrateSummaryIfCached(post.id)
        if (post.content.isEmpty() && post.id.isNotBlank()) {
            loadPostBodyJob = viewModelScope.launch {
                _isLoadingPostBody.value = true
                _postBodyError.value = null
                try {
                    val cachedPost = LocalCacheStore.loadBlogPost(post.id)?.data
                    if (isActive && requestId == loadPostBodyRequestId &&
                        cachedPost != null && cachedPost.content.isNotEmpty() &&
                        _selectedPost.value?.id == post.id
                    ) {
                        _selectedPost.value = cachedPost
                        _isLoadingPostBody.value = false
                    }
                    val full = appRepository.fetchBlogPostById(post.id)
                    if (!isActive || requestId != loadPostBodyRequestId) return@launch
                    if (full != null && full.content.isNotEmpty() &&
                        _selectedPost.value?.id == post.id
                    ) {
                        _selectedPost.value = full
                        _postBodyError.value = null
                    } else if (_selectedPost.value?.id == post.id &&
                        _selectedPost.value?.content.isNullOrEmpty()
                    ) {
                        _postBodyError.value = if (!NetworkMonitor.isOnline.value) {
                            "You're offline. Reconnect to load this article."
                        } else {
                            "Couldn't load this article. Please try again."
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    if (requestId == loadPostBodyRequestId &&
                        _selectedPost.value?.id == post.id &&
                        _selectedPost.value?.content.isNullOrEmpty()
                    ) {
                        _postBodyError.value = if (!NetworkMonitor.isOnline.value) {
                            "You're offline. Reconnect to load this article."
                        } else {
                            "Couldn't load this article. Please try again."
                        }
                    }
                } finally {
                    if (requestId == loadPostBodyRequestId &&
                        _selectedPost.value?.id == post.id
                    ) {
                        _isLoadingPostBody.value = false
                    }
                }
            }
        } else {
            _isLoadingPostBody.value = false
            if (post.content.isNotEmpty()) {
                viewModelScope.launch { LocalCacheStore.saveBlogPost(post) }
            }
        }
    }

    fun retryLoadSelectedPostBody() {
        val current = _selectedPost.value ?: return
        selectPost(current)
    }

    fun setShowTldr(show: Boolean) { _showTldr.value = show }

    /** Set when navigating via a shared deep link with postId query param. */
    private val _pendingPostId = MutableStateFlow<String?>(null)
    val pendingPostId: StateFlow<String?> = _pendingPostId.asStateFlow()

    fun setPendingPostId(id: String) { _pendingPostId.value = id }
    fun clearPendingPostId() { _pendingPostId.value = null }

    // ─── TL;DR Summarization ───────────────────────────────────────────────────

    /** Map of postId → bullet-point summary string */
    private val _summaries = MutableStateFlow<Map<String, String>>(emptyMap())
    val summaries: StateFlow<Map<String, String>> = _summaries.asStateFlow()

    /** Set of postIds currently being summarized */
    private val _summarizing = MutableStateFlow<Set<String>>(emptySet())
    val summarizing: StateFlow<Set<String>> = _summarizing.asStateFlow()

    /** Map of postId → last TL;DR failure message */
    private val _summaryErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val summaryErrors: StateFlow<Map<String, String>> = _summaryErrors.asStateFlow()

    fun summarizePost(postId: String, bodyText: String) {
        if (_summarizing.value.contains(postId)) return
        if (_summaries.value.containsKey(postId)) return
        if (bodyText.trim().length < 50) return

        _summaryErrors.update { it - postId }

        if (!NetworkMonitor.isOnline.value) {
            _summaryErrors.update {
                it + (postId to "You're offline. Reconnect to generate a TL;DR summary.")
            }
            return
        }

        val epoch = userSessionEpoch
        summarizeJobs[postId]?.cancel()
        summarizeJobs[postId] = viewModelScope.launch {
            _summarizing.update { it + postId }
            try {
                val idToken = FirebaseBridge
                    .getIdToken()
                    .await<JsString?>()?.toString()
                if (!isActive || epoch != userSessionEpoch) return@launch
                if (idToken.isNullOrBlank()) {
                    _summaryErrors.update {
                        it + (postId to "Sign in to generate a TL;DR summary.")
                    }
                    return@launch
                }

                val bodyJson = buildJsonObject {
                    put("task", "summarize")
                    put("context", buildJsonObject {
                        put("text", bodyText.take(8000)) // cap at 8k chars
                        put("maxBullets", 3)
                    })
                }.toString()

                if (!awaitAiBridgeReady()) {
                    if (epoch == userSessionEpoch) {
                        _summaryErrors.update {
                            it + (
                                postId to if (!NetworkMonitor.isOnline.value) {
                                    "You're offline. Reconnect to generate a TL;DR summary."
                                } else {
                                    "Couldn't generate a summary right now. Please try again."
                                }
                            )
                        }
                    }
                    return@launch
                }
                if (!isActive || epoch != userSessionEpoch) return@launch

                val url = CloudFunctionUrls.AI_INFER
                val raw = AiBridgeExt
                    .callAuthenticatedApi(url, bodyJson, idToken)
                    .await<JsString>()
                    .toString()
                if (!isActive || epoch != userSessionEpoch) return@launch

                // Response: { "result": "• Bullet1\n• Bullet2\n• Bullet3" }
                val result = kotlinx.serialization.json.Json
                    .parseToJsonElement(raw)
                    .jsonObject["result"]
                    ?.let {
                        kotlinx.serialization.json.Json.decodeFromJsonElement(
                            kotlinx.serialization.json.JsonPrimitive.serializer(), it
                        ).content
                    }?.takeIf { it.isNotBlank() }

                if (result == null) {
                    _summaryErrors.update {
                        it + (postId to "Couldn't generate a summary right now. Please try again.")
                    }
                    return@launch
                }

                _summaries.update { it + (postId to result) }
                _summaryErrors.update { it - postId }
                LocalCacheStore.saveBlogSummary(postId, result)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (epoch == userSessionEpoch) {
                    _summaryErrors.update {
                        it + (
                            postId to if (!NetworkMonitor.isOnline.value) {
                                "You're offline. Reconnect to generate a TL;DR summary."
                            } else {
                                "Couldn't generate a summary right now. Please try again."
                            }
                        )
                    }
                }
            } finally {
                if (epoch == userSessionEpoch) {
                    _summarizing.update { it - postId }
                    summarizeJobs.remove(postId)
                }
            }
        }
    }

    fun clearSummary(postId: String) {
        _summaries.update { it - postId }
        _summaryErrors.update { it - postId }
    }

    fun clearSummaryError(postId: String) {
        _summaryErrors.update { it - postId }
    }

    fun clearUserState() {
        userSessionEpoch++
        loadSummaryHydrateJob?.cancel()
        loadSummaryHydrateJob = null
        summarizeJobs.values.forEach { it.cancel() }
        summarizeJobs.clear()
        _summaries.value = emptyMap()
        _summarizing.value = emptySet()
        _summaryErrors.value = emptyMap()
        _showTldr.value = false
    }

    fun refresh(onComplete: () -> Unit = {}) {
        if (_isManualRefreshing.value) return
        viewModelScope.launch {
            _isManualRefreshing.value = true
            try {
                appRepository.refreshAll()
            } finally {
                _isManualRefreshing.value = false
                onComplete()
            }
        }
    }
}
