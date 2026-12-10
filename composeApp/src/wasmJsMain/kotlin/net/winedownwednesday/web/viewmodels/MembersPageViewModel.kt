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
import net.winedownwednesday.web.data.Member
import net.winedownwednesday.web.data.MemberSection
import net.winedownwednesday.web.data.MembershipType
import net.winedownwednesday.web.data.repositories.AppRepository

class MembersPageViewModel (
    private val repository: AppRepository
)  : ViewModel() {
private val _organizers = MutableStateFlow<List<Member>>(emptyList())
    val organizers = _organizers.asStateFlow()

    private val _members = MutableStateFlow<List<Member>>(emptyList())
    val members = _members.asStateFlow()

    private val _guests = MutableStateFlow<List<Member>>(emptyList())
    val guests = _guests.asStateFlow()

    private val _allMemberSections = MutableStateFlow<List<MemberSection>>(emptyList())
    val allMemberSections = _allMemberSections.asStateFlow()

    val isLoading: StateFlow<Boolean> = combine(
        _allMemberSections,
        repository.initialLoadComplete,
    ) { sections, initialDone ->
        sections.isEmpty() && !initialDone
    }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val hasCompletedNetworkRefresh: StateFlow<Boolean> = repository.hasCompletedNetworkRefresh

    val lastError: StateFlow<String?> = repository.lastError

    private val _selectedMember = MutableStateFlow<Member?>(null)
    val selectedMember = _selectedMember.asStateFlow()

    /** Set when navigating via a shared deep link with memberId query param. */
    private val _pendingMemberId = MutableStateFlow<Long?>(null)
    val pendingMemberId: StateFlow<Long?> = _pendingMemberId.asStateFlow()

    fun setPendingMemberId(id: Long) { _pendingMemberId.value = id }
    fun clearPendingMemberId() { _pendingMemberId.value = null }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    private val _isManualRefreshing = MutableStateFlow(false)
    val isManualRefreshing: StateFlow<Boolean> = _isManualRefreshing.asStateFlow()

    init {
        viewModelScope.launch {
            loadMembers()
        }
    }

    private suspend fun loadMembers() {
        repository.members.collect { fetchedMembers ->
            val newOrganizers = mutableListOf<Member>()
            val newMembers = mutableListOf<Member>()
            val newGuests = mutableListOf<Member>()
            val newEmeritus = mutableListOf<Member>()

            val nonNullMembers = fetchedMembers.filterNotNull()
            nonNullMembers.forEach { member ->
                if (member.isEmeritus) {
                    newEmeritus.add(member)
                } else {
                    when (member.memberType) {
                        MembershipType.MEMBER -> newMembers.add(member)
                        MembershipType.GUEST -> newGuests.add(member)
                        MembershipType.LEADER -> newOrganizers.add(member)
                        MembershipType.UNKNOWN -> Unit
                    }
                }
            }

            _organizers.value = newOrganizers
            _members.value = newMembers
            _guests.value = newGuests

            val sections = mutableListOf<MemberSection>()
            if (newOrganizers.isNotEmpty()) {
                sections.add(MemberSection("Leadership", newOrganizers))
            }
            if (newMembers.isNotEmpty()) {
                sections.add(MemberSection("Members", newMembers))
            }
            if (newGuests.isNotEmpty()) {
                sections.add(MemberSection("Guests", newGuests))
            }
            if (newEmeritus.isNotEmpty()) {
                sections.add(MemberSection("Emeritus", newEmeritus))
            }
            _allMemberSections.value = sections

            val currentSelected = _selectedMember.value
            if (currentSelected != null && nonNullMembers.isNotEmpty()) {
                _selectedMember.value = nonNullMembers.firstOrNull { it.id == currentSelected.id }
            }
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSelectedMember(member: Member) {
        _selectedMember.value = member
    }

    fun clearSelectedMember() {
        _selectedMember.value = null
    }

    fun clearUserState() {
        _searchQuery.value = ""
        _selectedMember.value = null
        _pendingMemberId.value = null
    }

    fun refresh(onComplete: () -> Unit) {
        viewModelScope.launch {
            _isManualRefreshing.value = true
            try {
                repository.refreshAll()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Repository exposes lastError; prevent unhandled WasmJs Throwable crashes
            } finally {
                _isManualRefreshing.value = false
                onComplete()
            }
        }
    }
}

fun Member.matchesQuery(query: String, includeEmail: Boolean = false): Boolean {
    if (query.isBlank()) return true
    val lowerQuery = query.lowercase()
    return name.lowercase().contains(lowerQuery) ||
            role.lowercase().contains(lowerQuery) ||
            (includeEmail && email.lowercase().contains(lowerQuery))
}