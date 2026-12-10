package net.winedownwednesday.web.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import net.winedownwednesday.web.utils.WdwLocalDate
import net.winedownwednesday.web.composables.CalendarUtils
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

    /**
     * Tracks whether the home cards stagger reveal has already played in this
     * session so tab switches don't flash cards back to alpha 0.
     */
    var hasShownHomeCards: Boolean = false

    private val _selectedEvent = MutableStateFlow<Event?>(null)
    val selectedEvent: StateFlow<Event?> = _selectedEvent.asStateFlow()

    private val _selectedWine = MutableStateFlow<Wine?>(null)
    val selectedWine: StateFlow<Wine?> = _selectedWine.asStateFlow()

    private val _selectedSpotlightMember = MutableStateFlow<Member?>(null)
    val selectedSpotlightMember: StateFlow<Member?> = _selectedSpotlightMember.asStateFlow()

    private val _eventCarouselIndex = MutableStateFlow(0)
    val eventCarouselIndex: StateFlow<Int> = _eventCarouselIndex.asStateFlow()

    private val _wineCarouselIndex = MutableStateFlow(0)
    val wineCarouselIndex: StateFlow<Int> = _wineCarouselIndex.asStateFlow()

    private val _spotlightCarouselIndex = MutableStateFlow(0)
    val spotlightCarouselIndex: StateFlow<Int> = _spotlightCarouselIndex.asStateFlow()

    private val _isManualRefreshing = MutableStateFlow(false)
    val isManualRefreshing: StateFlow<Boolean> = _isManualRefreshing.asStateFlow()

    fun selectEvent(event: Event?) { _selectedEvent.value = event }
    fun selectWine(wine: Wine?) { _selectedWine.value = wine }
    fun selectSpotlightMember(member: Member?) { _selectedSpotlightMember.value = member }
    fun setEventCarouselIndex(index: Int) { _eventCarouselIndex.value = index }
    fun setWineCarouselIndex(index: Int) { _wineCarouselIndex.value = index }
    fun setSpotlightCarouselIndex(index: Int) { _spotlightCarouselIndex.value = index }

    private val _upcomingEvents = MutableStateFlow<List<Event>>(emptyList())
    val upcomingEvents = _upcomingEvents.asStateFlow()

    private val _recentPastEvents = MutableStateFlow<List<Event>>(emptyList())
    val recentPastEvents = _recentPastEvents.asStateFlow()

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
                    val todayByTimezone = HashMap<String, WdwLocalDate>()
                    fun todayFor(event: Event): WdwLocalDate {
                        val tz = CalendarUtils.resolveTimezone(event.timezone)
                        return todayByTimezone.getOrPut(tz) { CalendarUtils.todayInTimezone(tz) }
                    }
                    val upcoming = events.filter {
                        val d = it.date.toEventLocalDate() ?: return@filter false
                        d >= todayFor(it)
                    }.sortedBy { it.date.toEventLocalDate() }
                    val past = events.filter {
                        val d = it.date.toEventLocalDate() ?: return@filter false
                        d < todayFor(it)
                    }.sortedByDescending { it.date.toEventLocalDate() }
                    _upcomingEvents.value = upcoming
                    _recentPastEvents.value = past
                    _selectedEvent.value?.let { current ->
                        events.firstOrNull { it.id == current.id }?.let { updated ->
                            _selectedEvent.value = updated
                        }
                    }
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
                    _selectedWine.value?.let { current ->
                        featured.wines.firstOrNull { it.id == current.id }?.let { updated ->
                            _selectedWine.value = updated
                        }
                    }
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
                _selectedSpotlightMember.value?.let { current ->
                    members.firstOrNull { it.id == current.id }?.let { updated ->
                        _selectedSpotlightMember.value = updated
                    }
                }
                if (members.isNotEmpty() || initialDone) {
                    _spotlightLoaded.value = true
                }
            }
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
