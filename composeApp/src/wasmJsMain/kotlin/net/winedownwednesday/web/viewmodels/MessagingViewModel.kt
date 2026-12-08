package net.winedownwednesday.web.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.await
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import net.winedownwednesday.web.data.network.JsonInstanceProvider
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import net.winedownwednesday.web.AiBridge
import net.winedownwednesday.web.BuildConfig
import net.winedownwednesday.web.FirebaseBridge
import net.winedownwednesday.web.FirebaseUser
import net.winedownwednesday.web.JsChannelMember
import net.winedownwednesday.web.JsChatChannel
import net.winedownwednesday.web.data.network.ApiResult
import net.winedownwednesday.web.data.network.CloudFunctionUrls
import net.winedownwednesday.web.JsChatMessage
import net.winedownwednesday.web.JsStreamUser
import net.winedownwednesday.web.StreamBridge
import net.winedownwednesday.web.awaitStreamBridgeReady
import net.winedownwednesday.web.isAiBridgeReady
import net.winedownwednesday.web.isStreamBridgeReady
import net.winedownwednesday.web.data.cache.LocalCacheStore
import net.winedownwednesday.web.data.models.FcmInstanceRegistrationRequest
import net.winedownwednesday.web.data.models.StreamTokenResponse
import net.winedownwednesday.web.data.network.NetworkMonitor
import net.winedownwednesday.web.data.repositories.AppRepository
import net.winedownwednesday.web.isNotificationPermissionGranted

@JsFun("(arr) => { try { return JSON.stringify(arr); } catch (_) { return ''; } }")
private external fun jsStringifyChatArray(arr: JsAny): JsString

@JsFun("(raw) => { try { const parsed = JSON.parse(raw); return Array.isArray(parsed) ? parsed : null; } catch (_) { return null; } }")
private external fun jsParseChatChannels(raw: JsString): JsArray<JsChatChannel>?

@JsFun("(raw) => { try { const parsed = JSON.parse(raw); return Array.isArray(parsed) ? parsed : null; } catch (_) { return null; } }")
private external fun jsParseChatMessages(raw: JsString): JsArray<JsChatMessage>?

@JsFun("(msg, reactionsJson) => Object.assign({}, msg, { reactions: reactionsJson })")
private external fun jsCloneMessageWithReactions(msg: JsChatMessage, reactionsJson: JsString): JsChatMessage

@JsFun("(msg, newText) => Object.assign({}, msg, { text: newText })")
private external fun jsCloneMessageWithText(msg: JsChatMessage, newText: JsString): JsChatMessage

@JsFun("(msg, pinned) => Object.assign({}, msg, { pinned: pinned })")
private external fun jsCloneMessageWithPinned(msg: JsChatMessage, pinned: Boolean): JsChatMessage

@JsFun("(msg) => Object.assign({}, msg, { text: 'This message was deleted.', isDeleted: true })")
private external fun jsCloneMessageAsDeleted(msg: JsChatMessage): JsChatMessage

@JsFun(
    """(id, text, userId, userName, userImage, createdAt, parentId, quotedText, quotedUserName) => ({
    id, text, userId, userName, userImage, createdAt,
    parentId: parentId || '',
    replyCount: 0,
    quotedText: quotedText || '',
    quotedUserName: quotedUserName || '',
    reactions: '{}',
    attachments: '[]',
    isDeleted: false,
    readStatus: 'sent',
    isMentioned: false,
    userOnline: true,
    pinned: false
})"""
)
private external fun jsCreateOptimisticMessage(
    id: JsString,
    text: JsString,
    userId: JsString,
    userName: JsString,
    userImage: JsString,
    createdAt: JsString,
    parentId: JsString,
    quotedText: JsString,
    quotedUserName: JsString,
): JsChatMessage

@JsFun(
    """(reactionsJson, reactionType, add) => {
    try {
        const map = reactionsJson ? JSON.parse(reactionsJson) : {};
        const cur = map[reactionType] || { count: 0, own: false };
        if (add) {
            if (!cur.own) {
                map[reactionType] = { count: (cur.count || 0) + 1, own: true };
            }
        } else {
            if (cur.own) {
                const next = Math.max(0, (cur.count || 1) - 1);
                if (next <= 0) delete map[reactionType];
                else map[reactionType] = { count: next, own: false };
            }
        }
        return JSON.stringify(map);
    } catch (_) {
        return reactionsJson || '{}';
    }
}"""
)
private external fun jsToggleReactionJson(
    reactionsJson: JsString,
    reactionType: JsString,
    add: Boolean,
): JsString

@JsFun("(list) => list.slice(-30)")
private external fun jsSliceLast30(arr: JsArray<JsChatMessage>): JsArray<JsChatMessage>

@JsFun("() => { const d = new Date(); return d.getFullYear() + '-' + String(d.getMonth()+1).padStart(2,'0') + '-' + String(d.getDate()).padStart(2,'0'); }")
private external fun jsCurrentLocalDateKey(): String

class MessagingViewModel(
    private val appRepository: AppRepository,
    private val authViewModel: AuthPageViewModel
) : ViewModel() {

    private val _streamToken = MutableStateFlow<StreamTokenResponse?>(null)
    val streamToken = _streamToken.asStateFlow()

    private val _effectiveCurrentUserId = MutableStateFlow<String?>(null)
    val effectiveCurrentUserId = _effectiveCurrentUserId.asStateFlow()

    private val _channelMembers = MutableStateFlow<List<JsChannelMember>>(emptyList())
    val channelMembers = _channelMembers.asStateFlow()

    private val _todayDateKey = MutableStateFlow(jsCurrentLocalDateKey())
    val todayDateKey = _todayDateKey.asStateFlow()

    fun refreshTodayDateKey() {
        val current = jsCurrentLocalDateKey()
        if (_todayDateKey.value != current) {
            _todayDateKey.value = current
        }
    }

    private val _channels = MutableStateFlow<List<JsChatChannel>>(emptyList())
    val channels = _channels.asStateFlow()

    private val _isLoadingChannels = MutableStateFlow(false)
    val isLoadingChannels = _isLoadingChannels.asStateFlow()

    private val _isLoadingMessages = MutableStateFlow(false)
    val isLoadingMessages = _isLoadingMessages.asStateFlow()

    private val _messagesLoadError = MutableStateFlow<String?>(null)
    val messagesLoadError: StateFlow<String?> = _messagesLoadError.asStateFlow()

    private val _isLoadingThread = MutableStateFlow(false)
    val isLoadingThread = _isLoadingThread.asStateFlow()

    private val _threadLoadError = MutableStateFlow<String?>(null)
    val threadLoadError: StateFlow<String?> = _threadLoadError.asStateFlow()

    private val _searchResults = MutableStateFlow<List<JsStreamUser>>(emptyList())
    val searchResults = _searchResults.asStateFlow()

    private val _isSearchingUsers = MutableStateFlow(false)
    val isSearchingUsers = _isSearchingUsers.asStateFlow()

    private val _userSearchError = MutableStateFlow<String?>(null)
    val userSearchError = _userSearchError.asStateFlow()

    private val _selectedChannelId = MutableStateFlow<String?>(null)
    val selectedChannelId = _selectedChannelId.asStateFlow()

    private val _messages = MutableStateFlow<List<JsChatMessage>>(emptyList())

    // Blocked user IDs & resolved profiles (declared early so `messages` and `init` can reference them)
    private val _blockedEmails = MutableStateFlow<List<String>>(emptyList())
    val blockedEmails = _blockedEmails.asStateFlow()

    private val _blockedUserProfiles = MutableStateFlow<List<JsStreamUser>>(emptyList())
    val blockedUserProfiles = _blockedUserProfiles.asStateFlow()

    val blockedUsersLoaded: StateFlow<Boolean> = appRepository.blockedUsersLoaded

    private val _blockedProfilesResolved = MutableStateFlow(false)
    val blockedUsersDialogLoaded: StateFlow<Boolean> = combine(
        appRepository.blockedUsersLoaded,
        _blockedEmails,
        _blockedProfilesResolved,
    ) { repoLoaded, ids, profilesResolved ->
        repoLoaded && (ids.isEmpty() || profilesResolved)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _isLoadingBlockedProfiles = MutableStateFlow(false)
    val isLoadingBlockedUsers: StateFlow<Boolean> = combine(
        appRepository.isLoadingBlockedUsers,
        _isLoadingBlockedProfiles,
    ) { repoLoading, profilesLoading ->
        repoLoading || profilesLoading
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _blockedProfilesError = MutableStateFlow<String?>(null)
    val blockedUsersError: StateFlow<String?> = combine(
        appRepository.blockedUsersError,
        _blockedProfilesError,
    ) { repoErr, profileErr ->
        repoErr ?: profileErr
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // Derived: automatically hides messages from blocked users
    val messages = combine(
        _messages, _blockedEmails
    ) { msgs, blocked ->
        if (blocked.isEmpty()) msgs
        else msgs.filter { it.userId !in blocked }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        emptyList()
    )

    private val _isConnecting = MutableStateFlow(false)
    val isConnecting = _isConnecting.asStateFlow()

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin = _isAdmin.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    private val _notificationsEnabled = MutableStateFlow(false)
    val notificationsEnabled = _notificationsEnabled.asStateFlow()

    private var _fcmToken: String? = null

    // Throttle: prevent event-driven refreshes from hammering the API
    private var _lastRefreshTime: Long = 0L
    private var _chatConnectionRequested: Boolean = false
    private var _connectJob: Job? = null
    private var _loadMessagesJob: Job? = null
    private var _loadThreadJob: Job? = null
    private var _loadMembersJob: Job? = null
    private var _searchUsersJob: Job? = null
    private var _searchGeneration: Long = 0L
    private var _localMsgCounter: Long = 0L
    private var _allUsersCache: List<JsStreamUser>? = null
    private var _refreshJob: kotlinx.coroutines.Job? = null
    private var _pendingRefreshJob: Job? = null
    private var _pendingRefreshMessages: Boolean = false
    private var _threadRefreshJob: kotlinx.coroutines.Job? = null
    private var _vinoReplyRefreshJob: kotlinx.coroutines.Job? = null
    private val REFRESH_THROTTLE_MS = 3000L

    // Message cache: avoid redundant network calls when switching channels
    private val messageCache = mutableMapOf<String, List<JsChatMessage>>()

    // Reply state: holds the message being replied to
    private val _replyingTo = MutableStateFlow<JsChatMessage?>(null)
    val replyingTo = _replyingTo.asStateFlow()

    // Edit state: holds the message being edited
    private val _editingMessage = MutableStateFlow<JsChatMessage?>(null)
    val editingMessage = _editingMessage.asStateFlow()

    // Thread state: holds the parent message and its replies
    private val _threadParentMessage = MutableStateFlow<JsChatMessage?>(null)
    val threadParentMessage = _threadParentMessage.asStateFlow()

    private val _threadReplies = MutableStateFlow<List<JsChatMessage>>(emptyList())
    val threadReplies = _threadReplies.asStateFlow()

    // Tracks whether focus is on the main input (false) or the thread input (true)
    private val _threadInputFocused = MutableStateFlow(false)
    val threadInputFocused = _threadInputFocused.asStateFlow()

    fun setThreadInputFocused(focused: Boolean) {
        _threadInputFocused.value = focused
    }

    private val _typingUsers = MutableStateFlow<List<String>>(emptyList())
    val typingUsers = _typingUsers.asStateFlow()

    private val _channelSearchQuery = MutableStateFlow("")
    val channelSearchQuery = _channelSearchQuery.asStateFlow()

    private val _messageSearchQuery = MutableStateFlow("")
    val messageSearchQuery = _messageSearchQuery.asStateFlow()

    // Members data for profile popover
    val members = appRepository.members

    init {
        _effectiveCurrentUserId.value = currentCacheUserKey()
        viewModelScope.launch {
            appRepository.blockedUsers.collect { blocked ->
                if (blocked != null) {
                    _blockedEmails.value = blocked
                    _blockedUserProfiles.update { profiles ->
                        profiles.filter { it.id in blocked }
                    }
                    val resolvedIds = _blockedUserProfiles.value.map { it.id }.toSet()
                    if (blocked.any { it !in resolvedIds }) {
                        _blockedProfilesResolved.value = false
                    }
                } else {
                    _blockedEmails.value = emptyList()
                    _blockedUserProfiles.value = emptyList()
                    _blockedProfilesResolved.value = false
                }
            }
        }
        NetworkMonitor.onReconnect {
            if (!_chatConnectionRequested) return@onReconnect
            if (_streamToken.value == null) {
                connectToChat()
                fetchBlockedUsers()
            } else {
                if (!appRepository.blockedUsersLoaded.value) {
                    fetchBlockedUsers()
                }
                viewModelScope.launch {
                    loadChannelsInternal()
                    _selectedChannelId.value?.let { chId ->
                        loadMessagesInternal(chId, forceRefresh = true)
                        refreshChannelMembers(chId, forceRefresh = false)
                        _threadParentMessage.value?.let { parent ->
                            loadThreadReplies(chId, parent.id)
                        }
                    }
                }
            }
        }
        NetworkMonitor.onTabVisible {
            refreshTodayDateKey()
        }
    }

    fun setChannelSearchQuery(query: String) {
        _channelSearchQuery.value = query
    }

    fun setMessageSearchQuery(query: String) {
        _messageSearchQuery.value = query
    }

    private fun sanitizeStreamUserId(uid: String): String {
        return uid
            .replace("+", "-")
            .replace("/", "_")
            .replace("=", "")
    }

    private fun fallbackStreamUserId(): String? {
        return try {
            FirebaseBridge.getCurrentUser()
                ?.unsafeCast<FirebaseUser>()
                ?.uid
                ?.takeIf { it.isNotBlank() }
                ?.let { sanitizeStreamUserId(it) }
        } catch (_: Exception) {
            null
        }
    }

    private fun currentCacheUserKey(): String? {
        return _streamToken.value?.userId?.takeIf { it.isNotBlank() }
            ?: fallbackStreamUserId()
    }

    private suspend fun hydrateCachedChannelsIfEmpty() {
        if (_channels.value.isNotEmpty()) return
        val uid = currentCacheUserKey() ?: return
        if (_effectiveCurrentUserId.value == null) {
            _effectiveCurrentUserId.value = uid
        }
        val raw = LocalCacheStore.loadChatJson(uid, "channels") ?: return
        val jsArr = jsParseChatChannels(raw.toJsString()) ?: return
        val list = mutableListOf<JsChatChannel>()
        for (i in 0 until jsArr.length) {
            jsArr[i]?.let { list.add(it) }
        }
        if (list.isNotEmpty() && _channels.value.isEmpty()) {
            _channels.value = list
        }
    }

    fun connectToChat() {
        _chatConnectionRequested = true
        _effectiveCurrentUserId.value = currentCacheUserKey()
        if (_streamToken.value != null || _connectJob?.isActive == true) {
            // Already connected/initialized or connecting
            return
        }
        _connectJob = viewModelScope.launch {
            // Hydrate saved channels immediately while Stream connects (or when offline)
            hydrateCachedChannelsIfEmpty()
            if (!NetworkMonitor.isOnline.value) {
                _error.value = if (_channels.value.isEmpty()) {
                    "You're offline. Reconnect to access Bubbly Chat."
                } else null
                if (_selectedChannelId.value != null && _messages.value.isEmpty()) {
                    _isLoadingMessages.value = false
                    _messagesLoadError.value =
                        "You're offline. Connect to the internet to load messages in this conversation."
                }
                if (_threadParentMessage.value != null && _threadReplies.value.isEmpty()) {
                    _isLoadingThread.value = false
                    _threadLoadError.value =
                        "You're offline. Connect to the internet to load thread replies."
                }
                _isConnecting.value = false
                return@launch
            }
            _isConnecting.value = true
            _error.value = null
            try {
                when (val result = appRepository.fetchStreamToken()) {
                    is ApiResult.Success -> {
                        val response = result.data

                        // Wait for deferred stream-bridge.js if Wasm booted ahead of it
                        if (!awaitStreamBridgeReady()) {
                            _error.value = "Chat bridge is still loading. Please try again."
                            return@launch
                        }

                        // Initialize StreamBridge before marking session connected
                        StreamBridge.connectUser(
                            apiKey = response.apiKey,
                            userToken = response.token,
                            userId = response.userId
                        ).await<JsAny?>()

                        _streamToken.value = response
                        _effectiveCurrentUserId.value = response.userId
                        _isAdmin.value = StreamBridge.isAdmin()

                        // Load channels first; only call joinCommunityChannel() if the
                        // user isn't already returned as a member of their expected community channel.
                        val loadedChannels = loadChannelsInternal()
                        val expectedCommunity = if (response.isTestUser) {
                            "wdw-community-test"
                        } else {
                            "wdw-community"
                        }
                        val hasCommunity = loadedChannels.any { it.id == expectedCommunity }
                        if (!hasCommunity) {
                            StreamBridge.joinCommunityChannel().await<JsChatChannel?>()
                            loadChannelsInternal()
                        }

                        // Set up real-time listener (deduplicated inside StreamBridge)
                        StreamBridge.onMessageNew { event ->
                            handleNewMessageEvent(event)
                        }

                        // If user already opened a cached channel before connecting, refresh it live
                        _selectedChannelId.value?.let { activeChannelId ->
                            loadMessagesInternal(activeChannelId, forceRefresh = true)
                            refreshChannelMembers(activeChannelId, forceRefresh = false)
                            _threadParentMessage.value?.let { parent ->
                                loadThreadReplies(activeChannelId, parent.id)
                            }
                        }

                        // Auto-register device for push if permission already granted
                        tryRegisterStreamDevice()

                        // Set up foreground notification handler so pushes show
                        // even when the app tab is open
                        FirebaseBridge.setupForegroundNotifications()
                    }
                    is ApiResult.Error -> {
                        _error.value = result.message
                        if (_selectedChannelId.value != null && _messages.value.isEmpty()) {
                            _isLoadingMessages.value = false
                            _messagesLoadError.value = result.message.ifBlank {
                                "Couldn't load messages. Check your connection and try again."
                            }
                        }
                        if (_threadParentMessage.value != null && _threadReplies.value.isEmpty()) {
                            _isLoadingThread.value = false
                            _threadLoadError.value = result.message.ifBlank {
                                "Couldn't load thread replies. Check your connection and try again."
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _streamToken.value = null
                val errMsg = e.message ?: "Unknown error connecting to chat"
                _error.value = errMsg
                if (_selectedChannelId.value != null && _messages.value.isEmpty()) {
                    _isLoadingMessages.value = false
                    _messagesLoadError.value = errMsg
                }
                if (_threadParentMessage.value != null && _threadReplies.value.isEmpty()) {
                    _isLoadingThread.value = false
                    _threadLoadError.value = errMsg
                }
            } finally {
                _isConnecting.value = false
            }
        }
    }

    private fun loadChannels() {
        viewModelScope.launch {
            loadChannelsInternal()
        }
    }

    private suspend fun loadChannelsInternal(): List<JsChatChannel> {
        if (_channels.value.isEmpty()) _isLoadingChannels.value = true
        return try {
            val jsChannels = StreamBridge.queryChannels().await<JsArray<JsChatChannel>>()
            val list = mutableListOf<JsChatChannel>()
            for (i in 0 until jsChannels.length) {
                jsChannels[i]?.let { list.add(it) }
            }
            _channels.value = list
            val uid = currentCacheUserKey()
            if (uid != null && list.isNotEmpty()) {
                val serialized = jsStringifyChatArray(jsChannels).toString()
                if (serialized.isNotBlank()) {
                    LocalCacheStore.saveChatJson(uid, "channels", serialized)
                }
            }
            list
        } catch (_: Exception) {
            _channels.value
        } finally {
            _isLoadingChannels.value = false
        }
    }

    fun selectChannel(channelId: String) {
        if (channelId.isBlank()) {
            _loadMessagesJob?.cancel()
            _loadMessagesJob = null
            _loadMembersJob?.cancel()
            _loadMembersJob = null
            _selectedChannelId.value = null
            _messages.value = emptyList()
            _channelMembers.value = emptyList()
            _isLoadingMessages.value = false
            _messagesLoadError.value = null
            _messageSearchQuery.value = ""
            dismissCatchUp()
            return
        }
        if (_effectiveCurrentUserId.value == null) {
            _effectiveCurrentUserId.value = currentCacheUserKey()
        }
        // Snapshot unread count before loadMessages marks the channel as read
        val unreadCount = _channels.value.find { it.id == channelId }?.unreadCount ?: 0

        // Clear AI state from previous channel
        clearSmartReplies()
        clearAllTranslations()
        dismissCatchUp()
        clearRewriteState()
        clearVinoCards()

        _selectedChannelId.value = channelId
        _messagesLoadError.value = null
        // Prevent flashing previous channel's messages when switching to an uncached channel
        val cached = messageCache[channelId]
        if (cached != null) {
            _messages.value = cached
            _isLoadingMessages.value = false
        } else {
            _messages.value = emptyList()
            _isLoadingMessages.value = true
        }
        setCatchUpAvailable(unreadCount)
        loadMessages(channelId)
        refreshChannelMembers(channelId, forceRefresh = false)
    }

    fun refreshChannelMembers(channelId: String, forceRefresh: Boolean = false) {
        _loadMembersJob?.cancel()
        if (channelId.isBlank()) {
            _channelMembers.value = emptyList()
            return
        }
        if (!forceRefresh) {
            _channelMembers.value = emptyList()
        }
        if (!NetworkMonitor.isOnline.value || _streamToken.value == null) return
        val requestedChannelId = channelId
        _loadMembersJob = viewModelScope.launch {
            try {
                val jsMembers = StreamBridge
                    .getChannelMembers(requestedChannelId, forceRefresh)
                    .await<JsArray<JsChannelMember>>()
                if (requestedChannelId == _selectedChannelId.value) {
                    _channelMembers.value = (0 until jsMembers.length)
                        .mapNotNull { jsMembers[it] }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Registers the browser's FCM token and web metadata with Firestore so
     * Device Intelligence tracks web push devices even when enabled from Chat.
     */
    private suspend fun registerFcmDeviceWithBackend(fcmToken: String) {
        val currentEmail = _streamToken.value?.email
            ?.takeIf { it.isNotBlank() }
            ?: try {
                FirebaseBridge.getCurrentUser()
                    ?.unsafeCast<FirebaseUser>()
                    ?.email
                    ?.takeIf { it.isNotBlank() }
            } catch (_: Exception) { null }
        if (currentEmail == null) return
        try {
            val request = FcmInstanceRegistrationRequest(
                instanceId = fcmToken,
                email = currentEmail,
                platform = "web",
                appVersion = BuildConfig.VERSION,
                deviceModel = try {
                    FirebaseBridge.getBrowserName()
                } catch (_: Exception) { null },
                osVersion = try {
                    FirebaseBridge.getOsName()
                } catch (_: Exception) { null },
            )
            appRepository.registerFcmInstanceId(request)
        } catch (_: Exception) {
        }
    }

    /**
     * Tries to register the FCM device with Stream and Firestore for push notifications.
     * Only runs if browser notification permission is already granted (never prompts).
     */
    private fun tryRegisterStreamDevice() {
        if (!isNotificationPermissionGranted()) return
        viewModelScope.launch {
            try {
                val fcmTokenJs = FirebaseBridge.getFcmToken()
                    .await<JsAny?>()
                val fcmToken = fcmTokenJs?.toString()
                    ?.takeIf { it.isNotBlank() && it != "null" }
                if (fcmToken != null) {
                    StreamBridge.addDevice(fcmToken, "firebase")
                        .await<JsBoolean>()
                    registerFcmDeviceWithBackend(fcmToken)
                    _fcmToken = fcmToken
                    _notificationsEnabled.value = true
                }
            } catch (_: Exception) {
                // Permission not granted yet or token unavailable — that's OK.
                // User can enable via the bell icon.
            }
        }
    }

    /**
     * Requests notification permission and registers with Stream + Firestore for push.
     * Called when the user clicks the notification bell to enable.
     */
    fun enableNotifications() {
        viewModelScope.launch {
            try {
                val permission = FirebaseBridge
                    .requestNotificationPermission().await<JsAny?>()?.toString()
                if (permission == "granted") {
                    val fcmTokenJs = FirebaseBridge.getFcmToken()
                        .await<JsAny?>()
                    val fcmToken = fcmTokenJs?.toString()
                        ?.takeIf { it.isNotBlank() && it != "null" }
                    if (fcmToken != null) {
                        StreamBridge.addDevice(fcmToken, "firebase")
                            .await<JsBoolean>()
                        registerFcmDeviceWithBackend(fcmToken)
                        _fcmToken = fcmToken
                        _notificationsEnabled.value = true
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun disableNotifications() {
        viewModelScope.launch {
            try {
                val token = _fcmToken
                if (token != null) {
                    StreamBridge.removeDevice(token).await<JsBoolean>()
                    _notificationsEnabled.value = false
                    _fcmToken = null
                }
            } catch (e: Exception) {
            }
        }
    }

    fun toggleNotifications() {
        if (_notificationsEnabled.value) {
            disableNotifications()
        } else {
            enableNotifications()
        }
    }

    fun searchUsers(query: String) {
        _searchUsersJob?.cancel()
        val generation = ++_searchGeneration
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            val cachedAll = _allUsersCache
            if (cachedAll != null && cachedAll.isNotEmpty() && _streamToken.value != null) {
                _searchResults.value = cachedAll
                _isSearchingUsers.value = false
                _userSearchError.value = null
                return
            }
        }
        if (!NetworkMonitor.isOnline.value || _streamToken.value == null) {
            _searchResults.value = emptyList()
            _isSearchingUsers.value = false
            _userSearchError.value = if (!NetworkMonitor.isOnline.value) {
                "You're offline. Reconnect to search users."
            } else {
                "Unable to load users right now. Please try again in a moment."
            }
            return
        }
        _isSearchingUsers.value = true
        _userSearchError.value = null
        _searchUsersJob = viewModelScope.launch {
            try {
                if (trimmed.isNotEmpty()) {
                    delay(250L)
                }
                val jsUsers = if (trimmed.isEmpty()) {
                    StreamBridge.queryAllUsers().await<JsArray<JsStreamUser>>()
                } else {
                    StreamBridge.searchUsers(trimmed).await<JsArray<JsStreamUser>>()
                }
                if (generation != _searchGeneration) return@launch
                val list = mutableListOf<JsStreamUser>()
                for (i in 0 until jsUsers.length) {
                    jsUsers[i]?.let { list.add(it) }
                }
                if (trimmed.isEmpty() && list.isNotEmpty() && _streamToken.value != null) {
                    _allUsersCache = list
                }
                _searchResults.value = list
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (generation == _searchGeneration) {
                    _userSearchError.value = "Unable to load users. Check your connection and try again."
                }
            } finally {
                if (generation == _searchGeneration) {
                    _isSearchingUsers.value = false
                }
            }
        }
    }

    fun loadAllUsers() {
        searchUsers("")
    }

    fun clearSearch() {
        ++_searchGeneration
        _searchUsersJob?.cancel()
        _searchUsersJob = null
        _searchResults.value = emptyList()
        _isSearchingUsers.value = false
        _userSearchError.value = null
    }

    fun flagMessage(messageId: String) {
        viewModelScope.launch {
            try {
                val success = appRepository.flagMessage(
                    messageId = messageId,
                    reason = null,
                    category = "OTHER"
                )
                if (success) {
                    showModerationFeedback("Message reported. Thank you.")
                } else {
                    showModerationFeedback("Failed to report message. Please try again.")
                }
            } catch (e: Exception) {
                showModerationFeedback("Error reporting message: ${e.message}")
            }
        }
    }

    /**
     * Opens a DM channel with the Vino bot, creating it if needed.
     */
    fun openVinoDm() {
        startDirectMessage(VINO_BOT_ID)
    }

    /**
     * Returns true if the given channel is a DM with Vino.
     */
    private fun isVinoDmChannel(channelId: String): Boolean {
        val channel = _channels.value.find { it.id == channelId } ?: return false
        return channel.isDirectMessage && channel.otherUserId == VINO_BOT_ID
    }

    /**
     * Returns true if the currently selected channel is a DM with Vino.
     */
    fun isVinoDmChannel(): Boolean {
        val channelId = _selectedChannelId.value ?: return false
        return isVinoDmChannel(channelId)
    }

    /**
     * Truncates (clears) the Vino DM channel — wipes all messages on Stream
     * and resets local/cached state so the UI immediately shows an empty conversation.
     */
    fun clearVinoChat() {
        val channelId = _selectedChannelId.value ?: return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to clear chat.")
            return
        }
        viewModelScope.launch {
            try {
                val ok = StreamBridge.truncateChannel(channelId).await<JsBoolean>().toBoolean()
                if (ok) {
                    messageCache[channelId] = emptyList()
                    val uid = currentCacheUserKey()
                    if (uid != null) {
                        LocalCacheStore.removeKey("chat_${uid}:msgs:$channelId")
                    }
                    if (_selectedChannelId.value == channelId) {
                        _messages.value = emptyList()
                        _vinoCardsByMessageId.value = emptyMap()
                        _pendingVinoCards = emptyList()
                    }
                } else {
                    showModerationFeedback("Failed to clear chat. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                showModerationFeedback("Failed to clear chat. Please try again.")
            }
        }
    }

    /**
     * Hides a DM channel from the user's channel list.
     * The channel will reappear if the other user sends a new message.
     */
    fun hideChannel(channelId: String) {
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to hide conversations.")
            return
        }
        val prevChannels = _channels.value
        val removedChannel = prevChannels.find { it.id == channelId }
        val removedIndex = prevChannels.indexOfFirst { it.id == channelId }
        val wasSelected = _selectedChannelId.value == channelId
        val prevCached = messageCache[channelId] ?: if (wasSelected) _messages.value else null

        // Optimistic removal
        _channels.update { list -> list.filter { it.id != channelId } }
        if (wasSelected) {
            _selectedChannelId.value = null
            _messages.value = emptyList()
            _channelMembers.value = emptyList()
        }
        messageCache.remove(channelId)

        fun rollbackHide() {
            if (removedChannel != null) {
                _channels.update { current ->
                    if (current.any { it.id == channelId }) current
                    else {
                        val mutable = current.toMutableList()
                        val insertAt = removedIndex.coerceIn(0, mutable.size)
                        mutable.add(insertAt, removedChannel)
                        mutable
                    }
                }
            }
            if (prevCached != null) {
                messageCache[channelId] = prevCached
            }
            // Only restore selection if the user hasn't navigated to another channel
            if (wasSelected && _selectedChannelId.value == null) {
                _selectedChannelId.value = channelId
                if (prevCached != null) {
                    _messages.value = prevCached
                }
            }
            showModerationFeedback("Failed to hide conversation. Please try again.")
        }

        viewModelScope.launch {
            try {
                val ok = StreamBridge.hideChannel(channelId).await<JsBoolean>().toBoolean()
                if (ok) {
                    val uid = currentCacheUserKey()
                    if (uid != null) {
                        LocalCacheStore.removeKey("chat_${uid}:msgs:$channelId")
                    }
                } else {
                    rollbackHide()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                rollbackHide()
            }
        }
    }

    fun startDirectMessage(userId: String) {
        viewModelScope.launch {
            try {
                val channel = StreamBridge
                    .createDirectChannel(userId).await<JsChatChannel?>()
                if (channel != null) {
                    val currentList = _channels.value.toMutableList()
                    val existing = currentList.find { it.id == channel.id }
                    if (existing == null) {
                        currentList.add(0, channel)
                    } else {
                        currentList.remove(existing)
                        currentList.add(0, existing)
                    }
                    _channels.value = currentList
                    selectChannel(channel.id)
                }
            } catch (e: Exception) {
            }
        }
    }

    private fun loadMessages(channelId: String) {
        _loadMessagesJob?.cancel()
        _loadMessagesJob = viewModelScope.launch {
            loadMessagesInternal(channelId)
        }
    }

    /**
     * Suspend version of loadMessages — used internally when the caller
     * needs to await completion before acting on the updated message list.
     */
    private suspend fun loadMessagesInternal(
        channelId: String,
        forceRefresh: Boolean = false,
    ) {
        if (channelId != _selectedChannelId.value) return
        var hasCachedMessages = false
        // 1. Serve from in-memory cache immediately if available
        val inMem = messageCache[channelId]
        if (inMem != null) {
            hasCachedMessages = true
            if (channelId == _selectedChannelId.value) {
                _messages.value = inMem
                _messagesLoadError.value = null
                _isLoadingMessages.value = false
            }
        } else {
            // 2. Hydrate recent messages from IndexedDB before Stream responds
            val uid = currentCacheUserKey()
            if (uid != null) {
                val raw = LocalCacheStore.loadChatJson(uid, "msgs:$channelId")
                val jsArr = raw?.let { jsParseChatMessages(it.toJsString()) }
                if (jsArr != null) {
                    val cachedList = mutableListOf<JsChatMessage>()
                    for (i in 0 until jsArr.length) {
                        jsArr[i]?.let { cachedList.add(it) }
                    }
                    if (cachedList.isNotEmpty() && channelId == _selectedChannelId.value) {
                        hasCachedMessages = true
                        messageCache[channelId] = cachedList
                        _messages.value = cachedList
                        _messagesLoadError.value = null
                        _isLoadingMessages.value = false
                    }
                }
            }
        }

        if (!NetworkMonitor.isOnline.value || _streamToken.value == null) {
            if (channelId == _selectedChannelId.value) {
                val waitingForLiveConnect = NetworkMonitor.isOnline.value &&
                    _streamToken.value == null &&
                    _connectJob?.isActive == true
                if (!waitingForLiveConnect) {
                    _isLoadingMessages.value = false
                    if (!hasCachedMessages && _messages.value.isEmpty()) {
                        _messagesLoadError.value = if (!NetworkMonitor.isOnline.value) {
                            "You're offline. Connect to the internet to load messages in this conversation."
                        } else {
                            "Couldn't load messages right now. Please try again."
                        }
                    }
                }
            }
            return
        }

        // 3. Read from Stream (fast-paths already-watched channels unless forceRefresh)
        try {
            val jsMessages = StreamBridge
                .getMessages(channelId, forceRefresh).await<JsArray<JsChatMessage>>()
            val list = mutableListOf<JsChatMessage>()
            for (i in 0 until jsMessages.length) {
                jsMessages[i]?.let { list.add(it) }
            }
            val existing = messageCache[channelId]
                ?: if (channelId == _selectedChannelId.value) _messages.value else emptyList()
            val pendingLocal = existing.filter { it.id.startsWith("local-") }
            val merged = if (pendingLocal.isEmpty()) list else list + pendingLocal
            messageCache[channelId] = merged
            val uid = currentCacheUserKey()
            if (uid != null && list.isNotEmpty()) {
                val serialized = jsStringifyChatArray(jsSliceLast30(jsMessages)).toString()
                if (serialized.isNotBlank()) {
                    LocalCacheStore.saveChatJson(uid, "msgs:$channelId", serialized)
                }
            }
            // Guard against stale responses after rapid channel switching
            if (channelId != _selectedChannelId.value) return
            _messages.value = merged
            _messagesLoadError.value = null
            _isLoadingMessages.value = false

            // Only mark channel as read when there are actually unread messages
            val unread = _channels.value.find { it.id == channelId }?.unreadCount ?: 0
            if (unread > 0) {
                try {
                    StreamBridge.markRead(channelId).await<JsBoolean>()
                } catch (_: Exception) {
                    // Ignore silent read receipt errors
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (channelId == _selectedChannelId.value &&
                !hasCachedMessages &&
                _messages.value.isEmpty()
            ) {
                _messagesLoadError.value = if (!NetworkMonitor.isOnline.value) {
                    "You're offline. Connect to the internet to load messages in this conversation."
                } else {
                    "Couldn't load messages. Check your connection and try again."
                }
            }
        } finally {
            if (channelId == _selectedChannelId.value) {
                _isLoadingMessages.value = false
            }
        }
    }

    fun retryLoadMessages() {
        val channelId = _selectedChannelId.value ?: return
        _messagesLoadError.value = null
        if (!NetworkMonitor.isOnline.value) {
            if (_messages.value.isEmpty()) {
                _messagesLoadError.value =
                    "You're offline. Connect to the internet to load messages in this conversation."
            }
            return
        }
        if (_messages.value.isEmpty()) {
            _isLoadingMessages.value = true
        }
        if (_streamToken.value == null) {
            connectToChat()
        } else {
            _loadMessagesJob?.cancel()
            _loadMessagesJob = viewModelScope.launch {
                loadMessagesInternal(channelId, forceRefresh = true)
            }
        }
    }

    private var typingJob: kotlinx.coroutines.Job? = null

    private fun updateChannelMessages(
        channelId: String,
        transform: (List<JsChatMessage>) -> List<JsChatMessage>,
    ) {
        val base = messageCache[channelId]
            ?: if (_selectedChannelId.value == channelId) _messages.value else emptyList()
        val updated = transform(base)
        messageCache[channelId] = updated
        if (_selectedChannelId.value == channelId) {
            _messages.value = updated
        }
    }

    private fun applyOptimisticMessageTransform(
        channelId: String,
        messageId: String,
        transform: (JsChatMessage) -> JsChatMessage,
    ): JsChatMessage? {
        val base = messageCache[channelId]
            ?: if (_selectedChannelId.value == channelId) _messages.value else return null
        val prevMessage = base.find { it.id == messageId } ?: return null
        val updated = base.map { if (it.id == messageId) transform(it) else it }
        messageCache[channelId] = updated
        if (_selectedChannelId.value == channelId) {
            _messages.value = updated
        }
        return prevMessage
    }

    private fun rollbackMessage(
        channelId: String,
        messageId: String,
        prevMessage: JsChatMessage,
    ) {
        val current = messageCache[channelId]
            ?: if (_selectedChannelId.value == channelId) _messages.value else return
        if (current.none { it.id == messageId }) return
        val restored = current.map { if (it.id == messageId) prevMessage else it }
        messageCache[channelId] = restored
        if (_selectedChannelId.value == channelId) {
            _messages.value = restored
        }
    }

    fun sendMessage(text: String, file: org.w3c.files.File? = null) {
        val channelId = _selectedChannelId.value ?: return
        if (text.isBlank() && file == null) return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to send messages.")
            return
        }

        stopTyping() // Immediately stop typing when sending
        typingJob?.cancel()

        val replyTarget = _replyingTo.value
        if (replyTarget != null) {
            _replyingTo.value = null
        }

        viewModelScope.launch {
            val localTempId = if (file == null) {
                val nowMs = kotlin.time.Clock.System.now().toEpochMilliseconds()
                val tempId = "local-$nowMs-${++_localMsgCounter}"
                val profile = authViewModel.profileData.value
                val uid = _streamToken.value?.userId ?: _effectiveCurrentUserId.value ?: ""
                val optimistic = jsCreateOptimisticMessage(
                    id = tempId.toJsString(),
                    text = text.toJsString(),
                    userId = uid.toJsString(),
                    userName = (profile?.name ?: _streamToken.value?.email ?: "You").toJsString(),
                    userImage = (profile?.profileImageUrl ?: "").toJsString(),
                    createdAt = kotlin.time.Clock.System.now().toString().toJsString(),
                    parentId = (replyTarget?.id ?: "").toJsString(),
                    quotedText = (replyTarget?.text ?: "").toJsString(),
                    quotedUserName = (replyTarget?.userName ?: "").toJsString(),
                )
                updateChannelMessages(channelId) { it + optimistic }
                tempId
            } else null

            try {
                val newMessage = if (file != null) {
                    val fileType = file.type
                    if (fileType.startsWith("image/")) {
                        StreamBridge.sendImageMessage(channelId, text, file, replyTarget?.id)
                            .await<JsChatMessage?>()
                    } else {
                        StreamBridge.sendFileMessage(channelId, text, file, replyTarget?.id)
                            .await<JsChatMessage?>()
                    }
                } else if (replyTarget != null) {
                    StreamBridge.sendReply(channelId, replyTarget.id, text)
                        .await<JsChatMessage?>()
                } else {
                    StreamBridge.sendMessage(channelId, text).await<JsChatMessage?>()
                }
                if (newMessage != null) {
                    updateChannelMessages(channelId) { current ->
                        val withoutTemp = if (localTempId != null) {
                            current.filterNot { it.id == localTempId || it.id == newMessage.id }
                        } else {
                            current.filterNot { it.id == newMessage.id }
                        }
                        withoutTemp + newMessage
                    }
                    // Trigger Vino if @mentioned, OR if this is a Vino DM (always respond)
                    val isVinoDm = isVinoDmChannel(channelId)
                    if (isVinoMention(text) || isVinoDm) {
                        // Client-side cooldown: prevent rapid-fire @Vino messages
                        val now = kotlin.time.Clock.System
                            .now().toEpochMilliseconds()
                        if (now - _lastVinoSentAt < 3_000L) {
                            showModerationFeedback(
                                "Give Vino a moment to think... 🍷"
                            )
                            return@launch
                        }
                        _lastVinoSentAt = now
                        val channelCid = _channels.value
                            .find { it.id == channelId }?.cid ?: "messaging:$channelId"
                        val parentId = if (isVinoDm) null else newMessage.id
                        chatWithVino(
                            messageText = text,
                            parentMessageId = parentId,
                            channelCid = channelCid
                        )
                    }
                } else {
                    // Rollback failed optimistic send
                    if (localTempId != null) {
                        updateChannelMessages(channelId) { it.filterNot { m -> m.id == localTempId } }
                    }
                    showModerationFeedback("Failed to send message. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (localTempId != null) {
                    updateChannelMessages(channelId) { it.filterNot { m -> m.id == localTempId } }
                }
                showModerationFeedback("Failed to send message. Please try again.")
            }
        }
    }

    fun setReplyingTo(message: JsChatMessage?) {
        _replyingTo.value = message
    }

    fun addReaction(messageId: String, reactionType: String) {
        val channelId = _selectedChannelId.value ?: return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to react to messages.")
            return
        }
        val prevMessage = applyOptimisticMessageTransform(channelId, messageId) { msg ->
            val nextJson = jsToggleReactionJson(msg.reactions.toJsString(), reactionType.toJsString(), true)
            jsCloneMessageWithReactions(msg, nextJson)
        }
        viewModelScope.launch {
            try {
                val ok = StreamBridge.addReaction(messageId, reactionType).await<JsBoolean>().toBoolean()
                if (!ok) {
                    if (prevMessage != null) rollbackMessage(channelId, messageId, prevMessage)
                    showModerationFeedback("Failed to add reaction. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (prevMessage != null) rollbackMessage(channelId, messageId, prevMessage)
                showModerationFeedback("Failed to add reaction. Please try again.")
            }
        }
    }

    fun removeReaction(messageId: String, reactionType: String) {
        val channelId = _selectedChannelId.value ?: return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to update reactions.")
            return
        }
        val prevMessage = applyOptimisticMessageTransform(channelId, messageId) { msg ->
            val nextJson = jsToggleReactionJson(msg.reactions.toJsString(), reactionType.toJsString(), false)
            jsCloneMessageWithReactions(msg, nextJson)
        }
        viewModelScope.launch {
            try {
                val ok = StreamBridge.removeReaction(messageId, reactionType).await<JsBoolean>().toBoolean()
                if (!ok) {
                    if (prevMessage != null) rollbackMessage(channelId, messageId, prevMessage)
                    showModerationFeedback("Failed to remove reaction. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (prevMessage != null) rollbackMessage(channelId, messageId, prevMessage)
                showModerationFeedback("Failed to remove reaction. Please try again.")
            }
        }
    }

    fun deleteMessage(messageId: String) {
        val channelId = _selectedChannelId.value ?: return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to delete messages.")
            return
        }
        val prevMessage = applyOptimisticMessageTransform(channelId, messageId) { msg ->
            jsCloneMessageAsDeleted(msg)
        }
        viewModelScope.launch {
            try {
                val ok = StreamBridge.deleteMessage(messageId).await<JsBoolean>().toBoolean()
                if (!ok) {
                    if (prevMessage != null) rollbackMessage(channelId, messageId, prevMessage)
                    showModerationFeedback("Failed to delete message. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (prevMessage != null) rollbackMessage(channelId, messageId, prevMessage)
                showModerationFeedback("Failed to delete message. Please try again.")
            }
        }
    }

    fun pinMessage(messageId: String) {
        val channelId = _selectedChannelId.value ?: return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to pin messages.")
            return
        }
        val prevMessage = applyOptimisticMessageTransform(channelId, messageId) { msg ->
            jsCloneMessageWithPinned(msg, true)
        }
        viewModelScope.launch {
            try {
                val ok = StreamBridge.pinMessage(messageId).await<JsBoolean>().toBoolean()
                if (!ok) {
                    if (prevMessage != null) rollbackMessage(channelId, messageId, prevMessage)
                    showModerationFeedback("Failed to pin message. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (prevMessage != null) rollbackMessage(channelId, messageId, prevMessage)
                showModerationFeedback("Failed to pin message. Please try again.")
            }
        }
    }

    fun unpinMessage(messageId: String) {
        val channelId = _selectedChannelId.value ?: return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to unpin messages.")
            return
        }
        val prevMessage = applyOptimisticMessageTransform(channelId, messageId) { msg ->
            jsCloneMessageWithPinned(msg, false)
        }
        viewModelScope.launch {
            try {
                val ok = StreamBridge.unpinMessage(messageId).await<JsBoolean>().toBoolean()
                if (!ok) {
                    if (prevMessage != null) rollbackMessage(channelId, messageId, prevMessage)
                    showModerationFeedback("Failed to unpin message. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (prevMessage != null) rollbackMessage(channelId, messageId, prevMessage)
                showModerationFeedback("Failed to unpin message. Please try again.")
            }
        }
    }

    fun setEditingMessage(message: JsChatMessage?) {
        _editingMessage.value = message
        // Clear reply state when entering edit mode
        if (message != null) _replyingTo.value = null
    }

    fun cancelEditing() {
        _editingMessage.value = null
    }

    fun editMessage(messageId: String, newText: String) {
        val channelId = _selectedChannelId.value ?: return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to edit messages.")
            return
        }
        val prevMessage = applyOptimisticMessageTransform(channelId, messageId) { msg ->
            jsCloneMessageWithText(msg, newText.toJsString())
        }
        _editingMessage.value = null
        viewModelScope.launch {
            try {
                val ok = StreamBridge.editMessage(messageId, newText).await<JsBoolean>().toBoolean()
                if (!ok) {
                    if (prevMessage != null) rollbackMessage(channelId, messageId, prevMessage)
                    showModerationFeedback("Failed to edit message. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (prevMessage != null) rollbackMessage(channelId, messageId, prevMessage)
                showModerationFeedback("Failed to edit message. Please try again.")
            }
        }
    }

    fun sendGiphyMessage(gifUrl: String, gifTitle: String, parentId: String? = null) {
        val channelId = _selectedChannelId.value ?: return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to send GIFs.")
            return
        }
        viewModelScope.launch {
            try {
                val newMessage = StreamBridge.sendGiphyMessage(channelId, gifUrl, gifTitle, parentId)
                    .await<JsChatMessage?>()
                if (newMessage != null) {
                    if (parentId != null) {
                        if (_selectedChannelId.value == channelId &&
                            _threadParentMessage.value?.id == parentId
                        ) {
                            val replies = StreamBridge.getThreadReplies(channelId, parentId)
                                .await<JsArray<JsChatMessage>>()
                            if (_selectedChannelId.value == channelId &&
                                _threadParentMessage.value?.id == parentId
                            ) {
                                _threadReplies.value = (0 until replies.length).mapNotNull { replies[it] }
                            }
                        }
                        if (_selectedChannelId.value == channelId) {
                            loadMessages(channelId)
                        }

                        val wasParentVino = _threadParentMessage.value?.userId == VINO_BOT_ID
                        val wasLastReplyVino = _threadReplies.value.lastOrNull()?.userId == VINO_BOT_ID
                        if (wasParentVino || wasLastReplyVino) {
                            val channelCid = _channels.value
                                .find { it.id == channelId }?.cid ?: "messaging:$channelId"
                            chatWithVino(gifTitle, parentId, channelCid)
                        }
                    } else {
                        updateChannelMessages(channelId) { current ->
                            current.filterNot { it.id == newMessage.id } + newMessage
                        }
                    }
                } else {
                    showModerationFeedback("Failed to send GIF. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                showModerationFeedback("Failed to send GIF. Please try again.")
            }
        }
    }

    fun forwardMessage(messageText: String, targetChannelId: String) {
        viewModelScope.launch {
            try {
                val forwardedText = "↪️ Forwarded:\n$messageText"
                StreamBridge.sendMessage(targetChannelId, forwardedText).await<JsChatMessage?>()
            } catch (e: Exception) {
            }
        }
    }

    fun notifyTyping() {
        // Only send typing.start if the timer was not already running
        if (typingJob?.isActive != true) {
            startTyping()
        }
        // Always reset the 3-second stop timer
        typingJob?.cancel()
        typingJob = viewModelScope.launch {
            kotlinx.coroutines.delay(3000)
            stopTyping()
        }
    }

    private fun startTyping() {
        val channelId = _selectedChannelId.value ?: return
        viewModelScope.launch {
            try {
                StreamBridge.startTyping(channelId).await<JsBoolean>()
            } catch (e: Exception) {
                // Ignore silent typing errors
            }
        }
    }

    fun stopTyping() {
        val channelId = _selectedChannelId.value ?: return
        viewModelScope.launch {
            try {
                StreamBridge.stopTyping(channelId).await<JsBoolean>()
            } catch (e: Exception) {
                // Ignore silent typing errors
            }
        }
    }

    fun openThread(parentMessage: JsChatMessage) {
        _threadParentMessage.value = parentMessage
        _threadReplies.value = emptyList()
        _threadLoadError.value = null
        val channelId = _selectedChannelId.value ?: return
        loadThreadReplies(channelId, parentMessage.id)
    }

    private fun loadThreadReplies(channelId: String, parentId: String) {
        _loadThreadJob?.cancel()
        _threadLoadError.value = null
        if (!NetworkMonitor.isOnline.value || _streamToken.value == null) {
            val waitingForLiveConnect = NetworkMonitor.isOnline.value &&
                _streamToken.value == null &&
                _connectJob?.isActive == true
            if (!waitingForLiveConnect) {
                _isLoadingThread.value = false
                if (_threadReplies.value.isEmpty()) {
                    _threadLoadError.value = if (!NetworkMonitor.isOnline.value) {
                        "You're offline. Connect to the internet to load thread replies."
                    } else {
                        "Couldn't load thread replies right now. Please try again."
                    }
                }
            } else {
                _isLoadingThread.value = true
            }
            return
        }
        _loadThreadJob = viewModelScope.launch {
            _isLoadingThread.value = true
            try {
                val replies = StreamBridge.getThreadReplies(channelId, parentId)
                    .await<JsArray<JsChatMessage>>()
                if (_selectedChannelId.value != channelId ||
                    _threadParentMessage.value?.id != parentId
                ) {
                    return@launch
                }
                _threadReplies.value = (0 until replies.length).mapNotNull { replies[it] }
                _threadLoadError.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (_selectedChannelId.value == channelId &&
                    _threadParentMessage.value?.id == parentId &&
                    _threadReplies.value.isEmpty()
                ) {
                    _threadLoadError.value = if (!NetworkMonitor.isOnline.value) {
                        "You're offline. Connect to the internet to load thread replies."
                    } else {
                        "Couldn't load thread replies. Check your connection and try again."
                    }
                }
            } finally {
                if (_selectedChannelId.value == channelId &&
                    _threadParentMessage.value?.id == parentId
                ) {
                    _isLoadingThread.value = false
                }
            }
        }
    }

    fun retryLoadThread() {
        val channelId = _selectedChannelId.value ?: return
        val parent = _threadParentMessage.value ?: return
        _threadLoadError.value = null
        if (!NetworkMonitor.isOnline.value) {
            if (_threadReplies.value.isEmpty()) {
                _threadLoadError.value =
                    "You're offline. Connect to the internet to load thread replies."
            }
            return
        }
        if (_streamToken.value == null) {
            _isLoadingThread.value = true
            connectToChat()
        } else {
            loadThreadReplies(channelId, parent.id)
        }
    }

    fun closeThread() {
        _loadThreadJob?.cancel()
        _loadThreadJob = null
        _threadParentMessage.value = null
        _threadReplies.value = emptyList()
        _isLoadingThread.value = false
        _threadLoadError.value = null
    }

    fun sendThreadReply(text: String, file: org.w3c.files.File? = null) {
        val channelId = _selectedChannelId.value ?: return
        val parentId = _threadParentMessage.value?.id ?: return
        if (text.isBlank() && file == null) return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to send replies.")
            return
        }
        viewModelScope.launch {
            try {
                val newMessage = if (file != null) {
                    val fileType = file.type
                    if (fileType.startsWith("image/")) {
                        StreamBridge.sendImageMessage(channelId, text, file, parentId).await<JsChatMessage?>()
                    } else {
                        StreamBridge.sendFileMessage(channelId, text, file, parentId).await<JsChatMessage?>()
                    }
                } else {
                    StreamBridge.sendReply(channelId, parentId, text).await<JsChatMessage?>()
                }

                if (newMessage != null) {
                    val wasParentVino = _threadParentMessage.value?.userId == VINO_BOT_ID
                    val wasLastReplyVino = _threadReplies.value.lastOrNull()?.userId == VINO_BOT_ID
                    if (isVinoMention(text) || wasParentVino || wasLastReplyVino) {
                        val channelCid = _channels.value
                            .find { it.id == channelId }?.cid ?: "messaging:$channelId"
                        chatWithVino(text, parentId, channelCid)
                    }

                    // Reload thread replies if still viewing this thread
                    if (_selectedChannelId.value == channelId &&
                        _threadParentMessage.value?.id == parentId
                    ) {
                        val replies = StreamBridge.getThreadReplies(channelId, parentId)
                            .await<JsArray<JsChatMessage>>()
                        if (_selectedChannelId.value == channelId &&
                            _threadParentMessage.value?.id == parentId
                        ) {
                            _threadReplies.value = (0 until replies.length).mapNotNull { replies[it] }
                        }
                    }
                    // Also reload main messages to update reply count
                    if (_selectedChannelId.value == channelId) {
                        loadMessages(channelId)
                    }
                } else {
                    showModerationFeedback("Failed to send reply. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                showModerationFeedback("Failed to send reply. Please try again.")
            }
        }
    }

    private fun handleNewMessageEvent(event: net.winedownwednesday.web.JsChatEvent) {
        val currentUserId = _streamToken.value?.userId
        val type = event.type

        when (type) {
            "connection.recovered" -> {
                viewModelScope.launch {
                    loadChannelsInternal()
                    val chId = _selectedChannelId.value
                    if (chId != null) {
                        loadMessagesInternal(chId, forceRefresh = true)
                        val parentId = _threadParentMessage.value?.id
                        if (parentId != null) {
                            try {
                                val replies = StreamBridge.getThreadReplies(chId, parentId)
                                    .await<JsArray<JsChatMessage>>()
                                if (_selectedChannelId.value == chId &&
                                    _threadParentMessage.value?.id == parentId
                                ) {
                                    _threadReplies.value = (0 until replies.length)
                                        .mapNotNull { replies[it] }
                                    _threadLoadError.value = null
                                }
                            } catch (_: Exception) {}
                        }
                    }
                }
            }
            "channel.truncated" -> {
                val truncatedId = event.channelId
                if (truncatedId.isNotBlank()) {
                    messageCache.remove(truncatedId)
                }
                viewModelScope.launch {
                    if (truncatedId.isNotBlank()) {
                        val uid = currentCacheUserKey()
                        if (uid != null) {
                            LocalCacheStore.removeKey("chat_${uid}:msgs:$truncatedId")
                        }
                    }
                    loadChannelsInternal()
                    val activeId = _selectedChannelId.value
                    if (activeId != null && (truncatedId.isBlank() || truncatedId == activeId)) {
                        loadMessagesInternal(activeId, forceRefresh = true)
                    }
                }
            }
            "typing.start" -> {
                if (event.userId != currentUserId && event.channelId == _selectedChannelId.value) {
                    val currentList = _typingUsers.value.toMutableList()
                    if (!currentList.contains(event.userName)) {
                        currentList.add(event.userName)
                        _typingUsers.value = currentList
                    }
                }
            }
            "typing.stop" -> {
                if (event.channelId == _selectedChannelId.value) {
                    val currentList = _typingUsers.value.toMutableList()
                    currentList.remove(event.userName)
                    _typingUsers.value = currentList
                }
            }
            "message.read" -> {
                // Read events only need channel list refresh for unread counts,
                // but throttle to avoid 429 storms
                throttledRefresh(refreshMessages = false)
            }
            else -> {
                // For message/reaction events, reload both channels and messages
                throttledRefresh(refreshMessages = true)
                val isThreadEvent = event.parentId?.isNotEmpty() == true
                // Trigger smart replies for incoming messages from others
                if (type == "message.new" &&
                    event.userId != currentUserId &&
                    event.channelId == _selectedChannelId.value
                ) {
                    // Vino replies bypass the throttle — refresh immediately
                    if (event.userId == VINO_BOT_ID) {
                        _vinoReplyRefreshJob?.cancel()
                        _vinoReplyRefreshJob = viewModelScope.launch {
                            _selectedChannelId.value?.let { chId ->
                                // Await a fresh server query before flushing Vino cards
                                loadMessagesInternal(chId, forceRefresh = true)
                                if (_pendingVinoCards.isNotEmpty() ||
                                    _pendingVinoAction != null
                                ) {
                                    val vinoMsg = _messages.value
                                        .lastOrNull { it.userId == VINO_BOT_ID }
                                    if (vinoMsg != null) {
                                        if (_pendingVinoCards.isNotEmpty()) {
                                            _vinoCardsByMessageId.value =
                                                _vinoCardsByMessageId.value +
                                                mapOf(vinoMsg.id to _pendingVinoCards)
                                            _pendingVinoCards = emptyList()
                                        }
                                        _pendingVinoAction?.let { action ->
                                            _vinoActionsByMessageId.value =
                                                _vinoActionsByMessageId.value +
                                                mapOf(vinoMsg.id to action)
                                            _pendingVinoAction = null
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (isThreadEvent && event.parentId == _threadParentMessage.value?.id) {
                        triggerThreadSmartReplies()
                    } else if (!isThreadEvent) {
                        triggerSmartReplies()
                    }
                }
            }
        }
    }

    private fun throttledRefresh(refreshMessages: Boolean) {
        val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
        val elapsed = now - _lastRefreshTime
        val withinThrottle = elapsed < REFRESH_THROTTLE_MS

        // Always refresh thread replies on a dedicated job — never throttled, never canceled
        if (refreshMessages && _threadParentMessage.value != null) {
            _threadRefreshJob?.cancel()
            _threadRefreshJob = viewModelScope.launch {
                _selectedChannelId.value?.let { channelId ->
                    _threadParentMessage.value?.id?.let { parentId ->
                        try {
                            val replies = StreamBridge.getThreadReplies(channelId, parentId)
                                .await<JsArray<JsChatMessage>>()
                            _threadReplies.value = (0 until replies.length).mapNotNull { replies[it] }
                        } catch (e: Exception) {}
                    }
                }
            }
        }

        // Main channel refresh — leading + trailing-edge throttle so incoming
        // messages within the 3s window are flushed instead of silently dropped.
        if (withinThrottle) {
            _pendingRefreshMessages = _pendingRefreshMessages || refreshMessages
            if (_pendingRefreshJob?.isActive != true) {
                val remainingMs = (REFRESH_THROTTLE_MS - elapsed).coerceAtLeast(50L)
                _pendingRefreshJob = viewModelScope.launch {
                    delay(remainingMs)
                    val shouldRefreshMessages = _pendingRefreshMessages
                    _pendingRefreshMessages = false
                    _pendingRefreshJob = null
                    executeRefresh(shouldRefreshMessages)
                }
            }
            return
        }

        _pendingRefreshJob?.cancel()
        _pendingRefreshJob = null
        _pendingRefreshMessages = false
        executeRefresh(refreshMessages)
    }

    private fun executeRefresh(refreshMessages: Boolean) {
        _lastRefreshTime = kotlin.time.Clock.System.now().toEpochMilliseconds()
        _refreshJob?.cancel()
        _refreshJob = viewModelScope.launch {
            loadChannels()
            if (refreshMessages) {
                _selectedChannelId.value?.let { loadMessages(it) }
            }
        }
    }

    private fun resetLocalState() {
        _chatConnectionRequested = false
        _connectJob?.cancel()
        _connectJob = null
        _loadMessagesJob?.cancel()
        _loadMessagesJob = null
        _loadThreadJob?.cancel()
        _loadThreadJob = null
        _loadMembersJob?.cancel()
        _loadMembersJob = null
        ++_searchGeneration
        _searchUsersJob?.cancel()
        _searchUsersJob = null
        _allUsersCache = null
        _refreshJob?.cancel()
        _refreshJob = null
        _pendingRefreshJob?.cancel()
        _pendingRefreshJob = null
        _pendingRefreshMessages = false
        _threadRefreshJob?.cancel()
        _threadRefreshJob = null
        _vinoReplyRefreshJob?.cancel()
        _vinoReplyRefreshJob = null
        _streamToken.value = null
        _effectiveCurrentUserId.value = null
        _channels.value = emptyList()
        _channelMembers.value = emptyList()
        _searchResults.value = emptyList()
        _selectedChannelId.value = null
        _messages.value = emptyList()
        _blockedEmails.value = emptyList()
        _blockedUserProfiles.value = emptyList()
        _isConnecting.value = false
        _isLoadingMessages.value = false
        _messagesLoadError.value = null
        _isLoadingThread.value = false
        _threadLoadError.value = null
        _isLoadingBlockedProfiles.value = false
        _blockedProfilesResolved.value = false
        _blockedProfilesError.value = null
        _isAdmin.value = false
        _error.value = null
        _notificationsEnabled.value = false
        _fcmToken = null
        _lastRefreshTime = 0L
        messageCache.clear()
        _replyingTo.value = null
        _editingMessage.value = null
        _threadParentMessage.value = null
        _threadReplies.value = emptyList()
        _threadInputFocused.value = false
        _typingUsers.value = emptyList()
        _channelSearchQuery.value = ""
        _messageSearchQuery.value = ""
        _moderationLoading.value = false
        _moderationMessage.value = null
        _reportDialogTarget.value = null
        _vinoResponding.value = false
        clearSmartReplies()
        clearThreadSmartReplies()
        clearAllTranslations()
        dismissCatchUp()
        clearRewriteState()
        clearVinoCards()
    }

    fun disconnect() {
        resetLocalState()
        if (!isStreamBridgeReady()) return
        viewModelScope.launch {
            try {
                StreamBridge.disconnectUser().await<JsAny?>()
            } catch (_: Throwable) {
            }
        }
    }

    suspend fun disconnectAndAwait() {
        resetLocalState()
        if (!isStreamBridgeReady()) return
        try {
            StreamBridge.disconnectUser().await<JsAny?>()
        } catch (_: Throwable) {
        }
    }

    // ─── Moderation ─────────────────────────────────────────────────────────

    private val _moderationLoading = MutableStateFlow(false)
    val moderationLoading = _moderationLoading.asStateFlow()

    private val _moderationMessage = MutableStateFlow<String?>(null)
    val moderationMessage = _moderationMessage.asStateFlow()

    fun clearModerationMessage() {
        _moderationMessage.value = null
    }

    private fun showModerationFeedback(msg: String) {
        _moderationMessage.value = msg
        viewModelScope.launch {
            kotlinx.coroutines.delay(3000)
            if (_moderationMessage.value == msg) {
                _moderationMessage.value = null
            }
        }
    }

    // Report dialog state — stored in ViewModel so it survives layout changes
    data class ReportTarget(val userName: String, val userId: String)

    private val _reportDialogTarget = MutableStateFlow<ReportTarget?>(null)
    val reportDialogTarget = _reportDialogTarget.asStateFlow()

    fun openReportDialog(userName: String, userId: String) {
        _reportDialogTarget.value = ReportTarget(userName, userId)
    }

    fun dismissReportDialog() {
        _reportDialogTarget.value = null
    }

    fun fetchBlockedUserProfiles(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            _isLoadingBlockedProfiles.value = true
            _blockedProfilesError.value = null
            try {
                if (forceRefresh || !appRepository.blockedUsersLoaded.value) {
                    appRepository.getBlockedUsers(forceRefresh = forceRefresh)
                }
                if (!appRepository.blockedUsersLoaded.value) {
                    return@launch
                }
                val ids = appRepository.blockedUsers.value ?: _blockedEmails.value
                _blockedEmails.value = ids
                if (ids.isEmpty()) {
                    _blockedUserProfiles.value = emptyList()
                    _blockedProfilesResolved.value = true
                    return@launch
                }
                if (!NetworkMonitor.isOnline.value || _streamToken.value == null) {
                    if (_blockedUserProfiles.value.isEmpty()) {
                        _blockedProfilesError.value = if (!NetworkMonitor.isOnline.value) {
                            "You're offline. Connect to the internet to load blocked users."
                        } else {
                            "Couldn't load blocked users right now. Please try again."
                        }
                    }
                    return@launch
                }
                val csv = ids.joinToString(",")
                val users = StreamBridge.queryUsersByIds(csv).await<JsArray<JsStreamUser>>()
                val result = mutableListOf<JsStreamUser>()
                for (i in 0 until users.length) {
                    users[i]?.let { result.add(it) }
                }
                _blockedUserProfiles.value = result
                _blockedProfilesResolved.value = true
                _blockedProfilesError.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (_blockedUserProfiles.value.isEmpty()) {
                    _blockedProfilesError.value = if (!NetworkMonitor.isOnline.value) {
                        "You're offline. Connect to the internet to load blocked users."
                    } else {
                        "Couldn't load blocked users. Check your connection and try again."
                    }
                }
            } finally {
                _isLoadingBlockedProfiles.value = false
            }
        }
    }

    fun fetchBlockedUsers() {
        viewModelScope.launch {
            try {
                val fetched = appRepository.getBlockedUsers()
                val repoCached = appRepository.blockedUsers.value
                if (repoCached != null) {
                    _blockedEmails.value = repoCached
                } else if (_blockedEmails.value.isEmpty()) {
                    _blockedEmails.value = fetched
                }
            } catch (_: Exception) {
            }
        }
    }

    fun blockUser(targetUserId: String, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _moderationLoading.value = true
            var success = false
            try {
                success = appRepository.blockUser(targetUserId)
                if (success) {
                    _blockedEmails.update { current ->
                        if (targetUserId in current) current else current + targetUserId
                    }
                    kotlinx.coroutines.delay(500)
                    _selectedChannelId.value?.let { loadMessages(it) }
                    showModerationFeedback("User blocked successfully.")
                } else {
                    showModerationFeedback("Failed to block user. Please try again.")
                }
            } catch (_: Exception) {
                showModerationFeedback("Failed to block user. Please try again.")
            } finally {
                _moderationLoading.value = false
                onComplete(success)
            }
        }
    }

    fun unblockUser(targetUserId: String, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _moderationLoading.value = true
            var success = false
            try {
                success = appRepository.unblockUser(targetUserId)
                if (success) {
                    _blockedEmails.update { it - targetUserId }
                    kotlinx.coroutines.delay(500)
                    _selectedChannelId.value?.let { loadMessages(it) }
                    showModerationFeedback("User unblocked.")
                } else {
                    showModerationFeedback("Failed to unblock user. Please try again.")
                }
            } catch (_: Exception) {
                showModerationFeedback("Failed to unblock user. Please try again.")
            } finally {
                _moderationLoading.value = false
                onComplete(success)
            }
        }
    }

    fun flagUser(
        targetUserId: String,
        reason: String?,
        category: String,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            _moderationLoading.value = true
            var success = false
            try {
                success = appRepository.flagUser(targetUserId, reason, category)
                if (success) {
                    showModerationFeedback("Report submitted. Thank you.")
                } else {
                    showModerationFeedback("Failed to submit report. Please try again.")
                }
            } catch (_: Exception) {
                showModerationFeedback("Failed to submit report. Please try again.")
            } finally {
                _moderationLoading.value = false
                onComplete(success)
            }
        }
    }

    // ─── Vino AI Bot ────────────────────────────────────────────────────────

    private val _vinoResponding = MutableStateFlow(false)
    val vinoResponding = _vinoResponding.asStateFlow()

    // Cloud Function URLs for Vino bot (v2 functions use Cloud Run URLs)
    // These will be set after deployment; using cloudfunctions.net pattern for now
    companion object {
        const val VINO_BOT_ID = "vino-bot"
    }

    // ─── Vino Cards ──────────────────────────────────────────────────────────

    /**
     * Structured card data returned by the Vino bot alongside its text reply.
     * Cards are rendered inline inside the Vino message bubble in the UI.
     */
    sealed class VinoCard {
        data class EventCard(
            val name: String = "",
            val date: String = "",
            val time: String = "",
            val location: String = "",
            val description: String = ""
        ) : VinoCard()

        data class WineCard(
            val name: String = "",
            val year: String = "",
            val wine_type: String = "",
            val region: String = ""
        ) : VinoCard()
    }

    // Cards keyed by the Vino message ID that generated them.
    // Persists for the whole session so past messages keep their cards.
    private val _vinoCardsByMessageId =
        MutableStateFlow<Map<String, List<VinoCard>>>(emptyMap())
    val vinoCardsByMessageId = _vinoCardsByMessageId.asStateFlow()

    // Pending cards waiting to be keyed to the next arriving Vino message.
    private var _pendingVinoCards: List<VinoCard> = emptyList()

    // The topic domain of Vino's most recent response ("wines", "events",
    // "both", or "general"). Used to seed domain-aware smart replies.
    private val _lastVinoTopic = MutableStateFlow("general")
    val lastVinoTopic = _lastVinoTopic.asStateFlow()

    // Timestamp of the last @Vino message sent (epoch ms).
    // Used for client-side rate-limit cooldown.
    private var _lastVinoSentAt: Long = 0L

    // ─── Vino Actions (RSVP etc.) ──────────────────────────────────────────

    /**
     * A structured action returned by the Vino bot that the client must execute
     * after explicit user confirmation (e.g. RSVP).
     */
    sealed class VinoAction {
        data class RsvpPending(
            val eventId: Long,
            val eventName: String,
            val eventDate: String,
            val guestsCount: Int,
            val isUpdate: Boolean = false
        ) : VinoAction()
    }

    // Actions keyed by Vino message ID — persists for the session.
    private val _vinoActionsByMessageId =
        MutableStateFlow<Map<String, VinoAction>>(emptyMap())
    val vinoActionsByMessageId = _vinoActionsByMessageId.asStateFlow()

    // Pending action holding slot, flushed to the map on message.new.
    private var _pendingVinoAction: VinoAction? = null

    // True while an RSVP submission is in flight (per message ID).
    private val _vinoRsvpLoading =
        MutableStateFlow<Set<String>>(emptySet())
    val vinoRsvpLoading = _vinoRsvpLoading.asStateFlow()

    /** Dismiss (remove) a Vino action card without executing the action. */
    fun dismissVinoRsvp(messageId: String) {
        _vinoActionsByMessageId.value =
            _vinoActionsByMessageId.value - messageId
    }

    /**
     * Submit an RSVP on behalf of the authenticated user.
     * Calls the existing addRsvpToEvent backend endpoint, then dismisses the
     * confirmation card and shows appropriate feedback.
     *
     * @param messageId  The Vino message ID that holds the confirmation card.
     * @param eventId    Firestore event document ID.
     * @param guestsCount Number of additional guests (0 = just the user).
     */
    fun submitVinoRsvp(
        messageId: String,
        eventId: Long,
        guestsCount: Int
    ) {
        viewModelScope.launch {
            _vinoRsvpLoading.update { it + messageId }
            try {
                // Resolve the user's email from Firebase Auth
                val userEmail = net.winedownwednesday.web.FirebaseBridge
                    .getCurrentUser()
                    ?.unsafeCast<net.winedownwednesday.web.FirebaseUser>()
                    ?.email
                if (userEmail.isNullOrBlank()) {
                    showModerationFeedback(
                        "Couldn’t confirm your identity — please sign in again."
                    )
                    return@launch
                }

                val profile = authViewModel.profileData.value
                val nameParts = (profile?.name ?: "").trim().split(" ", limit = 2)
                val firstName = nameParts.getOrNull(0).orEmpty()
                val lastName = nameParts.getOrNull(1).orEmpty()

                val rsvp = net.winedownwednesday.web.data.models.RSVPRequest(
                    eventId = eventId,
                    firstName = firstName,
                    lastName = lastName,
                    email = userEmail,
                    phoneNumber = profile?.phone.orEmpty(),
                    allowUpdates = false,
                    guestsCount = guestsCount
                )
                val isUpdate = (_vinoActionsByMessageId.value[messageId]
                    as? VinoAction.RsvpPending)?.isUpdate ?: false
                when (val result = appRepository.addRsvpToEvent(rsvp)) {
                    is ApiResult.Success -> {
                        if (profile != null) {
                            authViewModel.saveRsvpInProfile(rsvp) { }
                        } else {
                            authViewModel.fetchProfile(userEmail)
                        }
                        dismissVinoRsvp(messageId)
                        showModerationFeedback(
                            if (isUpdate) "Guest count updated 🍷"
                            else "You're registered! See you there 🍷"
                        )
                    }
                    is ApiResult.Error -> {
                        val feedback = when (result.code) {
                            "GUEST_LIMIT_REACHED" ->
                                "You’ve attended 3 events as a guest. " +
                                "Accept your membership to continue RSVP’ing."
                            "MEMBERSHIP_PENDING" ->
                                "Your membership invitation is pending. " +
                                "Complete it to RSVP."
                            "PAST_EVENT" ->
                                "This event has already taken place."
                            "RSVP_DEADLINE_PASSED" ->
                                "The RSVP deadline for this event has passed."
                            "profile_incomplete" ->
                                "Please complete your profile and verify your email to RSVP."
                            else ->
                                result.message.ifBlank {
                                    "Couldn't complete your RSVP. Try again or visit Gatherings."
                                }
                        }
                        showModerationFeedback(feedback)
                    }
                }
            } catch (e: Exception) {
                showModerationFeedback(
                    e.message?.takeIf { it.isNotBlank() } ?: "RSVP failed — please try again. 🍷"
                )
            } finally {
                _vinoRsvpLoading.update { it - messageId }
            }
        }
    }

    fun clearVinoCards() {
        _vinoCardsByMessageId.value = emptyMap()
        _pendingVinoCards = emptyList()
        _vinoActionsByMessageId.value = emptyMap()
        _pendingVinoAction = null
        _lastVinoTopic.value = "general"
    }

    /**
     * Checks if a message is directed at the Vino bot.
     */
    private fun isVinoMention(text: String): Boolean {
        val lower = text.lowercase()
        return lower.contains("@vino") || lower.contains("@bot")
    }

    /**
     * Sends a message to the Vino bot via Cloud Function.
     * The bot will respond in-channel via Stream Chat.
     */
    fun chatWithVino(
        messageText: String,
        parentMessageId: String? = null,
        channelCid: String? = null
    ) {
        if (messageText.isBlank()) return
        // Use provided cid, or fall back to looking up the currently selected channel
        val cid = channelCid
            ?: _selectedChannelId.value?.let { chId ->
                _channels.value.find { it.id == chId }?.cid ?: "messaging:$chId"
            }
            ?: return
        val targetChannelId = cid.removePrefix("messaging:")

        viewModelScope.launch {
            _vinoResponding.value = true
            try {
                val idToken = net.winedownwednesday.web.FirebaseBridge
                    .getIdToken().await<JsString?>()?.toString()
                if (idToken != null) {
                    // Snapshot last 10 messages the client already has — sent to server
                    // so context detection never needs a second Stream API call.
                    val recentMsgs = (
                        messageCache[targetChannelId]
                            ?: if (_selectedChannelId.value == targetChannelId) _messages.value
                            else emptyList()
                        ).takeLast(10)
                    val recentHistoryJson = buildJsonArray {
                        recentMsgs.forEach { msg ->
                            addJsonObject {
                                put("name", msg.userName)
                                put("text", msg.text)
                            }
                        }
                    }.toString()

                    val rawResponse = AiBridge.chatWithBot(
                        channelId = cid,
                        messageText = messageText,
                        parentMessageId = parentMessageId,
                        idToken = idToken,
                        functionUrl = CloudFunctionUrls.CHAT_WITH_BOT,
                        recentHistory = recentHistoryJson
                    ).await<JsString>().toString()

                    // Parse response and extract Vino Cards + detectedTopic
                    try {
                        val jsonEl = JsonInstanceProvider.json.parseToJsonElement(rawResponse)
                        val obj = jsonEl.jsonObject

                        // Check for server-side rate limit or quota errors
                        val isRateLimited = obj["rateLimited"]
                            ?.jsonPrimitive?.content == "true"
                        if (isRateLimited) {
                            val retryAfter = obj["retryAfter"]
                                ?.jsonPrimitive?.content?.toIntOrNull() ?: 60
                            showModerationFeedback(
                                "Vino needs a breather 🍷 Try again in " +
                                "${retryAfter}s."
                            )
                            return@launch
                        }

                        // Store detected topic for domain-aware smart replies
                        val topic = obj["detectedTopic"]
                            ?.jsonPrimitive?.content ?: "general"
                        _lastVinoTopic.value = topic

                        val cardsArray = obj["cards"]?.jsonArray
                        if (cardsArray != null && cardsArray.isNotEmpty()) {
                            val cards = cardsArray.mapNotNull { el ->
                                val cardObj = el.jsonObject
                                val str = { key: String ->
                                    cardObj[key]?.jsonPrimitive?.content ?: ""
                                }
                                when (cardObj["type"]?.jsonPrimitive?.content) {
                                    "event" -> VinoCard.EventCard(
                                        name = str("name"),
                                        date = str("date"),
                                        time = str("time"),
                                        location = str("location"),
                                        description = str("description")
                                    )
                                    "wine" -> VinoCard.WineCard(
                                        name = str("name"),
                                        year = str("year"),
                                        wine_type = str("wine_type"),
                                        region = str("region")
                                    )
                                    else -> null
                                }
                            }
                            if (cards.isNotEmpty()) {
                                // Hold cards in pending slot — keyed to the
                                // Vino message ID once message.new fires.
                                _pendingVinoCards = cards
                            }
                        }

                        // Parse optional RSVP action
                        val actionObj = obj["action"]?.jsonObject
                        if (actionObj != null &&
                            actionObj["type"]?.jsonPrimitive?.content == "rsvp_pending"
                        ) {
                            val str = { key: String ->
                                actionObj[key]?.jsonPrimitive?.content ?: ""
                            }
                            val eventIdStr = str("eventId")
                            val eid = eventIdStr.toLongOrNull()
                            if (eid != null) {
                                _pendingVinoAction = VinoAction.RsvpPending(
                                    eventId = eid,
                                    eventName = str("eventName"),
                                    eventDate = str("eventDate"),
                                    guestsCount = str("guestsCount")
                                        .toIntOrNull() ?: 0,
                                    isUpdate = actionObj["isUpdate"]
                                        ?.jsonPrimitive?.content == "true"
                                )
                            }
                        }
                    } catch (_: Exception) {
                        // Parsing failed — cards remain empty, text still posts via Stream
                    }
                    // Bot text response comes through Stream’s real-time event system,
                    // which triggers handleNewMessageEvent → loadMessages
                }
            } catch (e: Exception) {
                // Handle Gemini quota / 503 errors specifically
                val msg = e.message ?: ""
                if (msg.contains("503") || msg.contains("quota") ||
                    msg.contains("breather")
                ) {
                    showModerationFeedback(
                        "I'm getting a lot of questions right now — " +
                        "give me a moment! 🍷"
                    )
                } else {
                    showModerationFeedback(
                        "Vino is having trouble right now. Try again! 🍷"
                    )
                }
            } finally {
                _vinoResponding.value = false
            }
        }
    }

    /**
     * Checks if on-device AI is available (Chrome Prompt API).
     */
    fun isOnDeviceAiAvailable(): Boolean {
        if (!isAiBridgeReady()) return false
        return try {
            AiBridge.isOnDeviceAvailable()
        } catch (_: Throwable) {
            false
        }
    }

    // ─── Phase 2: Smart Replies ─────────────────────────────────────────────

    private val _smartReplies = MutableStateFlow<List<String>>(emptyList())
    val smartReplies = _smartReplies.asStateFlow()

    private var smartReplyJob: Job? = null

    /**
     * Generates 3 smart reply suggestions based on recent messages.
     * Debounced: called 500ms after the last incoming message.
     */
    fun triggerSmartReplies() {
        smartReplyJob?.cancel()
        smartReplyJob = viewModelScope.launch {
            delay(500)
            try {
                val msgs = _messages.value.takeLast(5)
                if (msgs.isEmpty()) return@launch

                val contextJson = buildJsonObject {
                    put("messages", buildJsonArray {
                        msgs.forEach { msg ->
                            addJsonObject {
                                put("name", msg.userName)
                                put("text", msg.text)
                            }
                        }
                    })
                    val vinoTopic = _lastVinoTopic.value
                    if (vinoTopic != "general") {
                        put(
                            "vinoContext",
                            "Vino just answered about $vinoTopic. " +
                                "Generate replies related to $vinoTopic."
                        )
                    }
                }.toString()

                val idToken = net.winedownwednesday.web.FirebaseBridge
                    .getIdToken().await<JsString?>()?.toString() ?: return@launch

                val result = AiBridge.generateSmartReplies(
                    contextJson = contextJson,
                    idToken = idToken,
                    functionUrl = CloudFunctionUrls.AI_INFER
                ).await<JsString>().toString()

                // Parse JSON array: ["reply1", "reply2", "reply3"]
                val cleaned = result.trim()
                    .removePrefix("```json").removePrefix("```")
                    .removeSuffix("```").trim()
                val parsed = JsonInstanceProvider.json.decodeFromString<List<String>>(cleaned)
                _smartReplies.value = parsed.take(3)
            } catch (e: Exception) {
                _smartReplies.value = emptyList()
            }
        }
    }

    fun clearSmartReplies() {
        smartReplyJob?.cancel()
        _smartReplies.value = emptyList()
    }

    fun sendSmartReply(reply: String) {
        clearSmartReplies()
        sendMessage(reply)
    }

    // ─── Thread Smart Replies ────────────────────────────────────────────────

    private val _threadSmartReplies = MutableStateFlow<List<String>>(emptyList())
    val threadSmartReplies = _threadSmartReplies.asStateFlow()

    private var threadSmartReplyJob: Job? = null

    fun triggerThreadSmartReplies() {
        threadSmartReplyJob?.cancel()
        threadSmartReplyJob = viewModelScope.launch {
            delay(500)
            try {
                val msgs = _threadReplies.value.takeLast(5).ifEmpty {
                    listOf(_threadParentMessage.value ?: return@launch)
                }

                val contextJson = buildJsonObject {
                    put("messages", buildJsonArray {
                        msgs.forEach { msg ->
                            addJsonObject {
                                put("name", msg.userName)
                                put("text", msg.text)
                            }
                        }
                    })
                }.toString()

                val idToken = net.winedownwednesday.web.FirebaseBridge
                    .getIdToken().await<JsString?>()?.toString() ?: return@launch

                val result = AiBridge.generateSmartReplies(
                    contextJson = contextJson,
                    idToken = idToken,
                    functionUrl = CloudFunctionUrls.AI_INFER
                ).await<JsString>().toString()

                val cleaned = result.trim()
                    .removePrefix("```json").removePrefix("```")
                    .removeSuffix("```").trim()
                val parsed = JsonInstanceProvider.json.decodeFromString<List<String>>(cleaned)
                _threadSmartReplies.value = parsed.take(3)
            } catch (e: Exception) {
                _threadSmartReplies.value = emptyList()
            }
        }
    }

    fun clearThreadSmartReplies() {
        threadSmartReplyJob?.cancel()
        _threadSmartReplies.value = emptyList()
    }

    fun sendThreadSmartReply(reply: String) {
        clearThreadSmartReplies()
        sendThreadReply(reply)
    }

    // ─── Phase 3: Message Drafting ──────────────────────────────────────────

    sealed class AiRewriteState {
        data object Idle : AiRewriteState()
        data object Loading : AiRewriteState()
        data class Done(val original: String, val rewritten: String) : AiRewriteState()
    }

    private val _aiRewriteState = MutableStateFlow<AiRewriteState>(AiRewriteState.Idle)
    val aiRewriteState = _aiRewriteState.asStateFlow()

    /**
     * Rewrites the current message draft using AI.
     * @param text Current input text
     * @param instruction One of: improve, casual, formal, expand, shorten, wine_flair
     * @return The rewritten text via callback
     */
    fun rewriteMessage(
        text: String,
        instruction: String,
        onResult: (String) -> Unit
    ) {
        if (text.isBlank()) return
        viewModelScope.launch {
            _aiRewriteState.value = AiRewriteState.Loading
            try {
                val idToken = net.winedownwednesday.web.FirebaseBridge
                    .getIdToken().await<JsString?>()?.toString()
                    ?.takeIf { it.isNotBlank() && it != "null" }
                if (idToken == null) {
                    _aiRewriteState.value = AiRewriteState.Idle
                    showModerationFeedback("Please sign in again to use AI rewrite.")
                    return@launch
                }

                val result = AiBridge.rewriteMessage(
                    text = text,
                    instruction = instruction,
                    idToken = idToken,
                    functionUrl = CloudFunctionUrls.AI_INFER
                ).await<JsString>().toString()

                _aiRewriteState.value = AiRewriteState.Done(
                    original = text,
                    rewritten = result
                )
                onResult(result)
            } catch (_: Exception) {
                _aiRewriteState.value = AiRewriteState.Idle
                showModerationFeedback("AI rewrite failed. Try again! ✨")
            } finally {
                if (_aiRewriteState.value is AiRewriteState.Loading) {
                    _aiRewriteState.value = AiRewriteState.Idle
                }
            }
        }
    }

    fun undoRewrite(): String? {
        val state = _aiRewriteState.value
        _aiRewriteState.value = AiRewriteState.Idle
        return if (state is AiRewriteState.Done) state.original else null
    }

    fun clearRewriteState() {
        _aiRewriteState.value = AiRewriteState.Idle
    }

    // ─── Phase 4: "What Did I Miss?" Catch-Up ───────────────────────────────

    @Serializable
    data class CatchUpSummary(
        val key_topics: List<String> = emptyList(),
        val decisions: List<String> = emptyList(),
        val mentions_of_you: List<String> = emptyList(),
        val action_items: List<String> = emptyList(),
        val vibe: String = ""
    )

    sealed class CatchUpState {
        data object Hidden : CatchUpState()
        data class Available(val count: Int) : CatchUpState()
        data object Loading : CatchUpState()
        data class Ready(val summary: CatchUpSummary) : CatchUpState()
        data class Error(val message: String) : CatchUpState()
    }

    private val _catchUpState = MutableStateFlow<CatchUpState>(CatchUpState.Hidden)
    val catchUpState = _catchUpState.asStateFlow()

    fun setCatchUpAvailable(unreadCount: Int) {
        if (unreadCount >= 20 && _catchUpState.value is CatchUpState.Hidden) {
            _catchUpState.value = CatchUpState.Available(unreadCount)
        }
    }

    fun summarizeThread() {
        val channelId = _selectedChannelId.value ?: return
        viewModelScope.launch {
            _catchUpState.value = CatchUpState.Loading
            try {
                val idToken = net.winedownwednesday.web.FirebaseBridge
                    .getIdToken().await<JsString?>()?.toString()
                    ?.takeIf { it.isNotBlank() && it != "null" }
                if (idToken == null) {
                    _catchUpState.value = CatchUpState.Error("Please sign in again to summarize.")
                    return@launch
                }

                val result = AiBridge.summarizeThread(
                    channelId = channelId,
                    since = null,
                    idToken = idToken,
                    functionUrl = CloudFunctionUrls.SUMMARIZE_THREAD
                ).await<JsString>().toString()

                val element = JsonInstanceProvider.json.parseToJsonElement(result)
                val summaryElement = (element as? kotlinx.serialization.json.JsonObject)
                    ?.get("summary")
                    ?.takeIf { it is kotlinx.serialization.json.JsonObject }
                    ?: element
                val parsed = JsonInstanceProvider.json.decodeFromJsonElement(
                    CatchUpSummary.serializer(),
                    summaryElement
                )
                _catchUpState.value = CatchUpState.Ready(parsed)
            } catch (_: Exception) {
                _catchUpState.value = CatchUpState.Error(
                    "Couldn't summarize. Try again! ✨"
                )
            } finally {
                if (_catchUpState.value is CatchUpState.Loading) {
                    _catchUpState.value = CatchUpState.Hidden
                }
            }
        }
    }

    fun dismissCatchUp() {
        _catchUpState.value = CatchUpState.Hidden
    }

    // ─── Phase 5: Translation ───────────────────────────────────────────────

    private val _translations = MutableStateFlow<Map<String, TranslationResult>>(emptyMap())
    val translations = _translations.asStateFlow()

    data class TranslationResult(
        val translatedText: String,
        val sourceLanguage: String
    )

    fun translateMessage(messageId: String, text: String) {
        viewModelScope.launch {
            // Mark as loading with placeholder
            _translations.update { it + (messageId to TranslationResult("Translating...", "")) }

            try {
                val idToken = net.winedownwednesday.web.FirebaseBridge
                    .getIdToken().await<JsString?>()?.toString()
                    ?.takeIf { it.isNotBlank() && it != "null" }
                if (idToken == null) {
                    _translations.update { it - messageId }
                    showModerationFeedback("Please sign in again to translate messages.")
                    return@launch
                }

                // Detect language
                val sourceLang = AiBridge.detectLanguage(text)
                    .await<JsString>().toString()

                // Translate to English
                val translated = AiBridge.translateText(
                    text = text,
                    sourceLang = sourceLang,
                    targetLang = "en",
                    idToken = idToken,
                    functionUrl = CloudFunctionUrls.AI_INFER
                ).await<JsString>().toString()

                val langName = when (sourceLang) {
                    "es" -> "Spanish"
                    "fr" -> "French"
                    "pt" -> "Portuguese"
                    "it" -> "Italian"
                    "de" -> "German"
                    "ja" -> "Japanese"
                    "ko" -> "Korean"
                    "zh" -> "Chinese"
                    else -> sourceLang.uppercase()
                }

                _translations.update { it + (messageId to TranslationResult(translated, langName)) }
            } catch (_: Exception) {
                _translations.update { it - messageId }
                showModerationFeedback("Translation failed. Try again! 🌐")
            } finally {
                val current = _translations.value[messageId]
                if (current != null && current.translatedText == "Translating...") {
                    _translations.update { it - messageId }
                }
            }
        }
    }

    fun clearTranslation(messageId: String) {
        val updated = _translations.value.toMutableMap()
        updated.remove(messageId)
        _translations.value = updated
    }

    fun clearAllTranslations() {
        _translations.value = emptyMap()
    }
}

