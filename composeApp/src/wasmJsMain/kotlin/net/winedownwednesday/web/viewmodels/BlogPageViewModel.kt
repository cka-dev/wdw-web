package net.winedownwednesday.web.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.await
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import net.winedownwednesday.web.AiBridgeExt
import net.winedownwednesday.web.FirebaseBridge
import net.winedownwednesday.web.data.models.BlogPost
import net.winedownwednesday.web.data.network.CloudFunctionUrls
import net.winedownwednesday.web.data.repositories.AppRepository
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

class BlogPageViewModel(
    private val appRepository: AppRepository,
) : ViewModel() {
    val blogPosts: StateFlow<List<BlogPost>?> = appRepository.blogPosts

    /** Derived: true while blogPosts has not been populated yet. */
    val isLoading: StateFlow<Boolean> = appRepository.blogPosts
        .map { it == null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    // ─── UI State (retained across navigation) ──────────────────────────────

    private val _selectedPost = MutableStateFlow<BlogPost?>(null)
    val selectedPost: StateFlow<BlogPost?> = _selectedPost.asStateFlow()

    private val _showTldr = MutableStateFlow(false)
    val showTldr: StateFlow<Boolean> = _showTldr.asStateFlow()

    fun selectPost(post: BlogPost?) { _selectedPost.value = post }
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

    fun summarizePost(postId: String, bodyText: String) {
        if (_summarizing.value.contains(postId)) return
        if (_summaries.value.containsKey(postId)) return


        viewModelScope.launch {
            _summarizing.update { it + postId }
            try {
                val idToken = FirebaseBridge
                    .getIdToken()
                    .await<JsString?>()?.toString()
                    ?: return@launch

                val bodyJson = buildJsonObject {
                    put("task", "summarize")
                    put("context", buildJsonObject {
                        put("text", bodyText.take(8000)) // cap at 8k chars
                        put("maxBullets", 3)
                    })
                }.toString()

                val url = CloudFunctionUrls.AI_INFER
                val raw = AiBridgeExt
                    .callAuthenticatedApi(url, bodyJson, idToken)
                    .await<JsString>()
                    .toString()

                // Response: { "result": "• Bullet1\n• Bullet2\n• Bullet3" }
                val result = kotlinx.serialization.json.Json
                    .parseToJsonElement(raw)
                    .jsonObject["result"]
                    ?.let {
                        kotlinx.serialization.json.Json.decodeFromJsonElement(
                            kotlinx.serialization.json.JsonPrimitive.serializer(), it
                        ).content
                    } ?: return@launch

                _summaries.update { it + (postId to result) }
            } catch (_: Exception) {
                // Silent fail — TL;DR is non-critical
            } finally {
                _summarizing.update { it - postId }
            }
        }
    }

    fun clearSummary(postId: String) {
        _summaries.update { it - postId }
    }

    fun clearUserState() {
        _summaries.value = emptyMap()
        _summarizing.value = emptySet()
        _showTldr.value = false
    }

    fun refresh(onComplete: () -> Unit) {
        viewModelScope.launch {
            appRepository.refreshAll()
            onComplete()
        }
    }
}
