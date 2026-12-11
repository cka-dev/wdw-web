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
import net.winedownwednesday.web.data.AboutItem
import net.winedownwednesday.web.data.models.AboutSection
import net.winedownwednesday.web.data.repositories.AppRepository
import wdw_web.composeapp.generated.resources.Res
import wdw_web.composeapp.generated.resources.wdw_web_community_engagement
import wdw_web.composeapp.generated.resources.wdw_web_contact_us
import wdw_web.composeapp.generated.resources.wdw_web_events
import wdw_web.composeapp.generated.resources.wdw_web_history
import wdw_web.composeapp.generated.resources.wdw_web_membership
import wdw_web.composeapp.generated.resources.wdw_web_vision

class AboutPageViewModel(
    private val repository: AppRepository
): ViewModel() {
    private val aboutImageMap = mapOf(
        "Vision" to Res.drawable.wdw_web_vision,
        "History" to Res.drawable.wdw_web_history,
        "Membership" to Res.drawable.wdw_web_membership,
        "Events" to Res.drawable.wdw_web_events,
        "Community Engagement" to Res.drawable.wdw_web_community_engagement,
        "Contact Us" to Res.drawable.wdw_web_contact_us
    )

    private val _aboutSections = MutableStateFlow<List<AboutSection>>(emptyList())
    val aboutSections = _aboutSections.asStateFlow()

    val isLoading: StateFlow<Boolean> = combine(
        repository.aboutItems,
        repository.initialLoadComplete,
    ) { items, initialDone ->
        items == null && !initialDone
    }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val lastError: StateFlow<String?> = repository.lastError

    private val _selectedSection = MutableStateFlow<AboutSection?>(null)
    val selectedSection = _selectedSection.asStateFlow()

    private val _carouselIndex = MutableStateFlow(0)
    val carouselIndex: StateFlow<Int> = _carouselIndex.asStateFlow()

    private val _isManualRefreshing = MutableStateFlow(false)
    val isManualRefreshing: StateFlow<Boolean> = _isManualRefreshing.asStateFlow()

    fun selectSection(section: AboutSection?) { _selectedSection.value = section }
    fun setCarouselIndex(index: Int) { _carouselIndex.value = index }

    init {
        viewModelScope.launch {
            mapAboutItemsToAboutSections()
        }
    }

    private suspend fun mapAboutItemsToAboutSections() {
        repository.aboutItems.collect { fetchedAboutItems ->
            try {
                val mappedSections = mapAboutItemsToSections(fetchedAboutItems)
                _aboutSections.value = mappedSections
                _selectedSection.value?.let { current ->
                    mappedSections.firstOrNull { it.title == current.title }?.let { updated ->
                        _selectedSection.value = updated
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) { }
        }
    }

    private fun mapAboutItemsToSections(items: List<AboutItem>?): List<AboutSection> {
        if (items.isNullOrEmpty()) return emptyList()

        return items.mapIndexed { index, item ->
            val localImage = aboutImageMap[item.title]
            val imageOnLeft = (index % 2 == 0)
            AboutSection(
                title = item.title,
                body = item.content,
                imageRes = localImage,
                imageOnLeft = imageOnLeft
            )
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