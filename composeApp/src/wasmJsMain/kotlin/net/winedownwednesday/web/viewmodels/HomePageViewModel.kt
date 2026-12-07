package net.winedownwednesday.web.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import net.winedownwednesday.web.data.Event
import net.winedownwednesday.web.data.Member
import net.winedownwednesday.web.data.Wine
import net.winedownwednesday.web.data.repositories.AppRepository
import net.winedownwednesday.web.utils.toEventLocalDate

class HomePageViewModel(
    private val repository: AppRepository
) : ViewModel() {

    /**
     * Tracks whether the hero typewriter intro has already played in this
     * browser session so returning to Home renders the hero title immediately.
     */
    var hasPlayedHeroIntro: Boolean = false

    private val _upcomingEvents = MutableStateFlow<List<Event>>(emptyList())
    val upcomingEvents = _upcomingEvents.asStateFlow()

    private val _eventsLoaded = MutableStateFlow(false)
    val eventsLoaded = _eventsLoaded.asStateFlow()

    private val _featuredWines = MutableStateFlow<List<Wine>>(emptyList())
    val featuredWines = _featuredWines.asStateFlow()

    private val _winesLoaded = MutableStateFlow(false)
    val winesLoaded = _winesLoaded.asStateFlow()

    private val _highlightedMembers = MutableStateFlow<List<Member>>(emptyList())
    val highlightedMembers = _highlightedMembers.asStateFlow()

    private val _spotlightLoaded = MutableStateFlow(false)
    val spotlightLoaded = _spotlightLoaded.asStateFlow()

    private val _campaignName = MutableStateFlow("Featured Wines")
    val campaignName = _campaignName.asStateFlow()

    private val _campaignDescription = MutableStateFlow("")
    val campaignDescription = _campaignDescription.asStateFlow()

    val lastError: StateFlow<String?> = repository.lastError

    init {
        viewModelScope.launch {
            combine(
                repository.events,
                repository.initialLoadComplete
            ) { events, initialDone ->
                events to initialDone
            }.collect { (events, initialDone) ->
                if (events != null) {
                    val today = Clock.System.now()
                        .toLocalDateTime(TimeZone.currentSystemDefault()).date
                    _upcomingEvents.value = events.filter {
                        val d = it.date.toEventLocalDate() ?: return@filter false
                        d >= today
                    }.sortedBy { it.date.toEventLocalDate() }
                    _eventsLoaded.value = true
                } else if (initialDone) {
                    _eventsLoaded.value = true
                }
            }
        }

        viewModelScope.launch {
            combine(
                repository.featuredWinesResponse,
                repository.initialLoadComplete
            ) { featured, initialDone ->
                featured to initialDone
            }.collect { (featured, initialDone) ->
                if (featured != null) {
                    _featuredWines.value = featured.wines
                    _campaignName.value = featured.campaignName
                    _campaignDescription.value = featured.description
                    _winesLoaded.value = true
                } else if (initialDone) {
                    _winesLoaded.value = true
                }
            }
        }

        viewModelScope.launch {
            combine(
                repository.memberSpotlight,
                repository.initialLoadComplete
            ) { members, initialDone ->
                members to initialDone
            }.collect { (members, initialDone) ->
                _highlightedMembers.value = members
                if (members.isNotEmpty() || initialDone) {
                    _spotlightLoaded.value = true
                }
            }
        }
    }

    fun refresh(onComplete: () -> Unit) {
        viewModelScope.launch {
            repository.refreshAll()
            onComplete()
        }
    }
}
