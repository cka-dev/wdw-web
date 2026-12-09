package net.winedownwednesday.web.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import net.winedownwednesday.web.data.Episode
import net.winedownwednesday.web.data.repositories.AppRepository

class PodcastsPageViewModel(
    private val repository: AppRepository
): ViewModel() {

    private val _episodes = MutableStateFlow<List<Episode>?>(null)
    val episodes = _episodes.asStateFlow()

    val isLoading: StateFlow<Boolean> = combine(
        repository.episodes,
        repository.initialLoadComplete,
    ) { eps, initialDone ->
        eps == null && !initialDone
    }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val lastError: StateFlow<String?> = repository.lastError

    private val _selectedEpisode = MutableStateFlow<Episode?>(null)
    val selectedEpisode = _selectedEpisode.asStateFlow()

    private val _playingEpisodeId = MutableStateFlow<Long?>(null)
    val playingEpisodeId: StateFlow<Long?> = _playingEpisodeId.asStateFlow()

    private val _isManualRefreshing = MutableStateFlow(false)
    val isManualRefreshing: StateFlow<Boolean> = _isManualRefreshing.asStateFlow()

    /** Set when navigating via a shared deep link with podcastId query param. */
    private val _pendingPodcastId = MutableStateFlow<Long?>(null)
    val pendingPodcastId: StateFlow<Long?> = _pendingPodcastId.asStateFlow()

    fun setPendingPodcastId(id: Long) { _pendingPodcastId.value = id }
    fun clearPendingPodcastId() { _pendingPodcastId.value = null }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    init {
        viewModelScope.launch {
            loadEpisodes()
        }
    }

    private suspend fun loadEpisodes() {
        repository.episodes.collect { fetchedEpisodes ->
            try {
                _episodes.value = fetchedEpisodes
                _selectedEpisode.value?.let { current ->
                    fetchedEpisodes?.firstOrNull { it.id == current.id }?.let { updated ->
                        _selectedEpisode.value = updated
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { }
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSelectedEpisode(episode: Episode) {
        val previousId = _selectedEpisode.value?.id
        _selectedEpisode.value = episode
        if (previousId != null && previousId != episode.id) {
            _playingEpisodeId.value = null
        }
    }

    fun clearSelectedEpisode() {
        _selectedEpisode.value = null
        _playingEpisodeId.value = null
    }

    fun setPlayingEpisodeId(id: Long?) {
        _playingEpisodeId.value = id
    }

    fun refresh(onComplete: () -> Unit = {}) {
        if (_isManualRefreshing.value) return
        viewModelScope.launch {
            _isManualRefreshing.value = true
            try {
                repository.refreshAll()
            } finally {
                _isManualRefreshing.value = false
                onComplete()
            }
        }
    }
}

fun Episode.matchesQuery(query: String): Boolean {
    if (query.isBlank()) return true
    val lowerQuery = query.lowercase()
    return title.lowercase().contains(lowerQuery)
            || guestName.lowercase().contains(lowerQuery)
            || description.lowercase().contains(lowerQuery)
            || date.lowercase().contains(lowerQuery)
}