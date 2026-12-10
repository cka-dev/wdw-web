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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.winedownwednesday.web.data.Episode
import net.winedownwednesday.web.data.cache.DraftStorage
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
    val hasCompletedNetworkRefresh: StateFlow<Boolean> = repository.hasCompletedNetworkRefresh

    private val _selectedEpisode = MutableStateFlow<Episode?>(null)
    val selectedEpisode = _selectedEpisode.asStateFlow()

    private val _playingEpisodeId = MutableStateFlow<Long?>(null)
    val playingEpisodeId: StateFlow<Long?> = _playingEpisodeId.asStateFlow()

    private val _isPausedByUser = MutableStateFlow(false)
    val isPausedByUser: StateFlow<Boolean> = _isPausedByUser.asStateFlow()

    private val _episodePlaybackSeconds = MutableStateFlow<Map<String, Int>>(emptyMap())
    val episodePlaybackSeconds: StateFlow<Map<String, Int>> = _episodePlaybackSeconds.asStateFlow()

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
            } catch (_: Throwable) { }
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
            _isPausedByUser.value = false
        }
    }

    fun clearSelectedEpisode() {
        _selectedEpisode.value = null
        _playingEpisodeId.value = null
        _isPausedByUser.value = false
    }

    fun setPlayingEpisodeId(id: Long?) {
        _playingEpisodeId.value = id
        if (id != null) {
            _isPausedByUser.value = false
        }
    }

    fun setPausedByUser(paused: Boolean) {
        _isPausedByUser.value = paused
    }

    /**
     * Stops active iframe playback when navigating away from the Podcasts tab while
     * retaining [selectedEpisode] and saved playback timestamps so returning shows
     * the facade instead of unexpectedly blasting autoplay audio.
     */
    fun pauseOnTabExit() {
        _playingEpisodeId.value = null
        _isPausedByUser.value = false
    }

    private fun playbackDraftKey(videoId: String): String = "public:yt_time:$videoId"

    /**
     * Returns the last known playback position (in whole seconds) for [videoId],
     * hydrating from [DraftStorage] on first read after an `F5` reload.
     */
    fun getPlaybackPosition(videoId: String): Int {
        if (videoId.isBlank()) return 0
        _episodePlaybackSeconds.value[videoId]?.let { return it }
        val persisted = DraftStorage.loadString(playbackDraftKey(videoId))
            ?.trim()
            ?.toIntOrNull()
            ?.coerceAtLeast(0)
            ?: 0
        if (persisted > 0) {
            _episodePlaybackSeconds.update { current ->
                if (current[videoId] == persisted) current else current + (videoId to persisted)
            }
        }
        return persisted
    }

    /**
     * Records the latest playback timestamp for [videoId] (deduped by whole second)
     * and mirrors it to [DraftStorage] so `F5` reloads and `840dp` DOM reparenting
     * resume near the exact timestamp instead of `0:00`.
     */
    fun updatePlaybackPosition(videoId: String, seconds: Int) {
        if (videoId.isBlank()) return
        val clamped = seconds.coerceAtLeast(0)
        if (_episodePlaybackSeconds.value[videoId] == clamped) return
        _episodePlaybackSeconds.update { it + (videoId to clamped) }
        if (clamped > 0) {
            DraftStorage.saveString(playbackDraftKey(videoId), clamped.toString())
        } else {
            DraftStorage.remove(playbackDraftKey(videoId))
        }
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