package net.winedownwednesday.web.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
        try {
            repository.episodes.collect { fetchedEpisodes ->
                _episodes.value = fetchedEpisodes
            }
        } catch (_: Exception) { }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSelectedEpisode(episode: Episode){
        _selectedEpisode.value = episode
    }

    fun clearSelectedEpisode() {
        _selectedEpisode.value = null
    }

    fun refresh(onComplete: () -> Unit) {
        viewModelScope.launch {
            repository.refreshAll()
            onComplete()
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