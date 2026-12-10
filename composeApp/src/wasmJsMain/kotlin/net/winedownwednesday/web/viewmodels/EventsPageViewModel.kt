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
import net.winedownwednesday.web.utils.WdwLocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import net.winedownwednesday.web.composables.CalendarUtils
import net.winedownwednesday.web.data.cache.DraftStorage
import net.winedownwednesday.web.data.network.JsonInstanceProvider
import net.winedownwednesday.web.AiBridgeExt
import net.winedownwednesday.web.FirebaseBridge
import net.winedownwednesday.web.awaitAiBridgeReady
import net.winedownwednesday.web.data.Event
import net.winedownwednesday.web.data.models.RSVPRequest
import net.winedownwednesday.web.data.network.ApiResult
import net.winedownwednesday.web.data.repositories.AppRepository
import net.winedownwednesday.web.data.network.CloudFunctionUrls
import net.winedownwednesday.web.utils.toEventLocalDate

class EventsPageViewModel(
    private val repository: AppRepository
) : ViewModel() {
    private val _allEvents = MutableStateFlow<List<Event>?>(null)
    val allEvents = _allEvents.asStateFlow()

    private val _upcomingEvents = MutableStateFlow<List<Event>?>(null)
    val upcomingEvents = _upcomingEvents.asStateFlow()

    private val _pastEvents = MutableStateFlow<List<Event>?>(null)
    val pastEvents = _pastEvents.asStateFlow()

    val isLoading: StateFlow<Boolean> = combine(
        repository.events,
        repository.initialLoadComplete,
    ) { events, initialDone ->
        events == null && !initialDone
    }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val lastError: StateFlow<String?> = repository.lastError
    val hasCompletedNetworkRefresh: StateFlow<Boolean> = repository.hasCompletedNetworkRefresh

    private val _pastEventsByYear = MutableStateFlow<Map<Int, List<Event>>>(emptyMap())
    val pastEventsByYear = _pastEventsByYear.asStateFlow()

    private val _selectedEvent = MutableStateFlow<Event?>(null)
    val selectedEvent = _selectedEvent.asStateFlow()

    /** Set by external callers (e.g. Vino card tap) to auto-open a specific event by name. */
    private val _pendingEventName = MutableStateFlow<String?>(null)
    val pendingEventName = _pendingEventName.asStateFlow()

    /** Set when navigating via a shared deep link with eventId query param. */
    private val _pendingEventId = MutableStateFlow<Long?>(null)
    val pendingEventId = _pendingEventId.asStateFlow()

    // ─── UI State (retained across navigation & WindowSizeClass changes) ───

    private val _showUpcoming = MutableStateFlow(true)
    val showUpcoming: StateFlow<Boolean> = _showUpcoming.asStateFlow()

    private var hasAutoSwitchedToPast: Boolean = false
    private var userManuallySelectedTab: Boolean = false

    fun setShowUpcoming(show: Boolean, fromUser: Boolean = true) {
        if (fromUser) {
            userManuallySelectedTab = true
        }
        _showUpcoming.value = show
    }

    private val _galleryOpen = MutableStateFlow(false)
    val galleryOpen: StateFlow<Boolean> = _galleryOpen.asStateFlow()

    private val _galleryPageIndex = MutableStateFlow(0)
    val galleryPageIndex: StateFlow<Int> = _galleryPageIndex.asStateFlow()

    private val _galleryCarouselIndex = MutableStateFlow(0)
    val galleryCarouselIndex: StateFlow<Int> = _galleryCarouselIndex.asStateFlow()

    private val _showDetailQrDialog = MutableStateFlow(false)
    val showDetailQrDialog: StateFlow<Boolean> = _showDetailQrDialog.asStateFlow()

    private val _eventForRsvp = MutableStateFlow<Event?>(null)
    val eventForRsvp: StateFlow<Event?> = _eventForRsvp.asStateFlow()

    private val _isSubmittingRsvp = MutableStateFlow(false)
    val isSubmittingRsvp: StateFlow<Boolean> = _isSubmittingRsvp.asStateFlow()

    private val _eventForCancelRsvp = MutableStateFlow<Event?>(null)
    val eventForCancelRsvp: StateFlow<Event?> = _eventForCancelRsvp.asStateFlow()

    private val _cancellingEventIds = MutableStateFlow<Set<Long>>(emptySet())
    val cancellingEventIds: StateFlow<Set<Long>> = _cancellingEventIds.asStateFlow()

    private val _toastMessage = MutableStateFlow<EventToastMessage?>(null)
    val toastMessage: StateFlow<EventToastMessage?> = _toastMessage.asStateFlow()

    private val _isManualRefreshing = MutableStateFlow(false)
    val isManualRefreshing: StateFlow<Boolean> = _isManualRefreshing.asStateFlow()

    private var nextToastId: Long = 0L
    private var userSessionEpoch: Long = 0L
    private var fetchEventRecsJob: Job? = null
    private var addRsvpJob: Job? = null
    private val cancelRsvpJobs = mutableMapOf<Long, Job>()

    fun openGallery(index: Int) {
        _galleryPageIndex.value = index.coerceAtLeast(0)
        _galleryOpen.value = true
    }

    fun setGalleryPageIndex(index: Int) {
        _galleryPageIndex.value = index.coerceAtLeast(0)
    }

    fun setGalleryCarouselIndex(index: Int) {
        _galleryCarouselIndex.value = index.coerceAtLeast(0)
    }

    fun closeGallery() {
        _galleryOpen.value = false
    }

    fun setShowDetailQrDialog(show: Boolean) {
        _showDetailQrDialog.value = show
    }

    fun setEventForRsvp(event: Event?) {
        _eventForRsvp.value = event
    }

    fun setSubmittingRsvp(submitting: Boolean) {
        _isSubmittingRsvp.value = submitting
    }

    fun setEventForCancelRsvp(event: Event?) {
        _eventForCancelRsvp.value = event
    }

    fun markCancellingEvent(eventId: Long, cancelling: Boolean) {
        _cancellingEventIds.update { current ->
            if (cancelling) current + eventId else current - eventId
        }
    }

    fun showToast(message: String, isError: Boolean) {
        _toastMessage.value = EventToastMessage(
            id = ++nextToastId,
            message = message,
            isError = isError,
        )
    }

    fun dismissToast(id: Long) {
        if (_toastMessage.value?.id == id) {
            _toastMessage.value = null
        }
    }

    init {
        loadEvents()
    }

    private fun loadEvents() {
        viewModelScope.launch {
            repository.events.collect { fetchedEvents ->
                try {
                    _allEvents.value = fetchedEvents
                    fetchedEvents?.let { events ->
                        updateUpcomingPastEvents(events)
                        _selectedEvent.value?.let { current ->
                            events.firstOrNull { it.id == current.id }?.let { updated ->
                                _selectedEvent.value = updated
                            }
                        }
                        _eventForRsvp.value?.let { current ->
                            events.firstOrNull { it.id == current.id }?.let { updated ->
                                _eventForRsvp.value = updated
                            }
                        }
                        _eventForCancelRsvp.value?.let { current ->
                            events.firstOrNull { it.id == current.id }?.let { updated ->
                                _eventForCancelRsvp.value = updated
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) { }
            }
        }
    }

    private fun updateUpcomingPastEvents(eventsToProcess: List<Event>) {
        val todayByTimezone = HashMap<String, WdwLocalDate>()
        fun todayFor(event: Event): WdwLocalDate {
            val tz = CalendarUtils.resolveTimezone(event.timezone)
            return todayByTimezone.getOrPut(tz) { CalendarUtils.todayInTimezone(tz) }
        }

        val upcoming = eventsToProcess.filter {
            val eventDate = it.date.toEventLocalDate() ?: return@filter false
            eventDate >= todayFor(it)
        }.sortedBy { it.date.toEventLocalDate() }

        val past = eventsToProcess.filter {
            val eventDate = it.date.toEventLocalDate() ?: return@filter false
            eventDate < todayFor(it)
        }.sortedByDescending { it.date.toEventLocalDate() }

        _upcomingEvents.value = upcoming
        _pastEvents.value = past

        _pastEventsByYear.value = past.groupBy {
            it.date.toEventLocalDate()?.year ?: 0
        }

        // Auto-switch once to Past Events when there are no upcoming gatherings
        // so visitors land on rich history instead of an empty screen.
        if (!hasAutoSwitchedToPast && !userManuallySelectedTab &&
            upcoming.isEmpty() && past.isNotEmpty()
        ) {
            hasAutoSwitchedToPast = true
            _showUpcoming.value = false
        }
    }


    fun setSelectedEvent(event: Event?) {
        val previousId = _selectedEvent.value?.id
        _selectedEvent.value = event
        if (event == null || event.id != previousId) {
            _galleryOpen.value = false
            _galleryPageIndex.value = 0
            _galleryCarouselIndex.value = 0
            _showDetailQrDialog.value = false
        }
    }



    fun setPendingEventName(name: String) {
        _pendingEventName.value = name
    }

    fun clearPendingEventName() {
        _pendingEventName.value = null
    }

    fun setPendingEventId(id: Long) {
        _pendingEventId.value = id
    }

    fun clearPendingEventId() {
        _pendingEventId.value = null
    }

    fun addRsvpToEvent(rsvp: RSVPRequest, onResult: (ApiResult<Unit>) -> Unit) {
        val epoch = userSessionEpoch
        addRsvpJob?.cancel()
        addRsvpJob = viewModelScope.launch {
            try {
                val result = repository.addRsvpToEvent(rsvp)
                if (!isActive || epoch != userSessionEpoch) return@launch
                onResult(result)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (epoch == userSessionEpoch) {
                    onResult(ApiResult.Error("Unable to submit RSVP. Please try again."))
                }
            }
        }
    }

    fun cancelRsvpForEvent(
        eventId: Long,
        email: String,
        onResult: (Boolean) -> Unit
    ) {
        val epoch = userSessionEpoch
        cancelRsvpJobs[eventId]?.cancel()
        val job = viewModelScope.launch {
            try {
                val success = repository.cancelRsvp(eventId, email)
                if (!isActive || epoch != userSessionEpoch) return@launch
                onResult(success)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (epoch == userSessionEpoch) {
                    onResult(false)
                }
            } finally {
                if (epoch == userSessionEpoch) {
                    cancelRsvpJobs.remove(eventId)
                }
            }
        }
        cancelRsvpJobs[eventId] = job
    }
    // ─── Vino Event Suggestions ───────────────────────────────────────────────

    private val _vinoEventSuggestions =
        MutableStateFlow<List<EventSuggestion>>(emptyList())
    val vinoEventSuggestions: StateFlow<List<EventSuggestion>> =
        _vinoEventSuggestions.asStateFlow()

    private val _isFetchingEventRecs = MutableStateFlow(false)
    val isFetchingEventRecs: StateFlow<Boolean> =
        _isFetchingEventRecs.asStateFlow()

    fun fetchVinoEventSuggestions() {
        if (_isFetchingEventRecs.value) return
        val epoch = userSessionEpoch
        fetchEventRecsJob?.cancel()
        fetchEventRecsJob = viewModelScope.launch {
            _isFetchingEventRecs.value = true
            try {
                val idToken = FirebaseBridge
                    .getIdToken()
                    .await<JsString?>()?.toString()
                    ?: return@launch
                if (!isActive || epoch != userSessionEpoch) return@launch
                if (!awaitAiBridgeReady()) return@launch
                if (!isActive || epoch != userSessionEpoch) return@launch
                val url = CloudFunctionUrls.RECOMMEND_EVENTS
                val raw = AiBridgeExt
                    .callAuthenticatedApi(url, "{}", idToken)
                    .await<JsString>()
                    .toString()
                if (!isActive || epoch != userSessionEpoch) return@launch
                val decoded = JsonInstanceProvider.json
                    .decodeFromString<Map<String, kotlinx.serialization.json.JsonElement>>(raw)
                val suggestionsJson = decoded["suggestions"]?.toString() ?: "[]"
                _vinoEventSuggestions.value =
                    JsonInstanceProvider.json.decodeFromString(suggestionsJson)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Silent fail
            } finally {
                if (epoch == userSessionEpoch) {
                    _isFetchingEventRecs.value = false
                }
            }
        }
    }

    fun clearRsvpDraft(eventId: Long, userEmail: String?) {
        DraftStorage.remove(rsvpDraftKey(eventId, userEmail))
        DraftStorage.remove(rsvpDraftKey(eventId, null))
    }

    fun clearUserState() {
        userSessionEpoch++
        addRsvpJob?.cancel()
        addRsvpJob = null
        cancelRsvpJobs.values.forEach { it.cancel() }
        cancelRsvpJobs.clear()
        fetchEventRecsJob?.cancel()
        fetchEventRecsJob = null
        _vinoEventSuggestions.value = emptyList()
        _isFetchingEventRecs.value = false
        _galleryCarouselIndex.value = 0
        _eventForRsvp.value = null
        _isSubmittingRsvp.value = false
        _eventForCancelRsvp.value = null
        _cancellingEventIds.value = emptySet()
        DraftStorage.clearAllUserDrafts()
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

data class EventToastMessage(
    val id: Long,
    val message: String,
    val isError: Boolean,
)

@Serializable
data class EventSuggestion(
    val name: String = "",
    val reason: String = ""
)

@Serializable
internal data class RsvpFormDraft(
    val firstName: String = "",
    val lastName: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val guestsCount: Int = 0,
    val guestsCountText: String = "0",
    val allowUpdates: Boolean = true,
)

internal fun rsvpDraftKey(eventId: Long, userEmail: String?): String {
    val userKey = DraftStorage.normalizeUserKey(userEmail)
    return if (userKey != null) {
        "user:${userKey}:event_rsvp:$eventId"
    } else {
        "anon:event_rsvp:$eventId"
    }
}

internal fun loadRsvpFormDraft(key: String): RsvpFormDraft? {
    val raw = DraftStorage.loadString(key) ?: return null
    if (raw.isBlank()) return null
    return try {
        JsonInstanceProvider.json.decodeFromString<RsvpFormDraft>(raw)
    } catch (_: Throwable) {
        null
    }
}

internal fun saveRsvpFormDraft(key: String, draft: RsvpFormDraft) {
    try {
        DraftStorage.saveString(key, JsonInstanceProvider.json.encodeToString(draft))
    } catch (_: Throwable) {
        // Ignore serialization or storage errors
    }
}
