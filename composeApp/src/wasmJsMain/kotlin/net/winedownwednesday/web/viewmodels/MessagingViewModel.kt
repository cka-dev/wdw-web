package net.winedownwednesday.web.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.await
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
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
import net.winedownwednesday.web.JsAudioPlaybackState
import net.winedownwednesday.web.JsChannelMediaItem
import net.winedownwednesday.web.JsChannelMember
import net.winedownwednesday.web.JsChatChannel
import net.winedownwednesday.web.JsMessageSearchHit
import net.winedownwednesday.web.JsMessagesAroundResult
import net.winedownwednesday.web.composables.chat.ChannelReadState
import net.winedownwednesday.web.composables.chat.ChatPollData
import net.winedownwednesday.web.composables.chat.LightboxPhotoItem
import net.winedownwednesday.web.composables.chat.MessageSearchResult
import net.winedownwednesday.web.composables.chat.VoiceAudioPlaybackState
import net.winedownwednesday.web.composables.chat.VoiceRecordingCapability
import net.winedownwednesday.web.composables.chat.WdwEmojiCatalog
import net.winedownwednesday.web.composables.chat.WdwReactionCodec
import net.winedownwednesday.web.composables.chat.buildSharedEventAttachmentJson
import net.winedownwednesday.web.composables.chat.buildSharedWineAttachmentJson
import net.winedownwednesday.web.composables.chat.parseCapabilitiesJson
import net.winedownwednesday.web.composables.chat.parseChatPollJson
import net.winedownwednesday.web.composables.chat.parseOwnReactionsJson
import net.winedownwednesday.web.composables.chat.parseReadStatesJson
import net.winedownwednesday.web.composables.chat.sanitizeChatHttpsUrl
import net.winedownwednesday.web.data.Event
import net.winedownwednesday.web.data.Wine
import net.winedownwednesday.web.data.network.ApiResult
import net.winedownwednesday.web.data.network.CloudFunctionUrls
import net.winedownwednesday.web.JsChatMessage
import net.winedownwednesday.web.JsStreamUser
import net.winedownwednesday.web.StreamBridge
import net.winedownwednesday.web.awaitAiBridgeReady
import net.winedownwednesday.web.awaitStreamBridgeReady
import net.winedownwednesday.web.jsCreateTokenPromise
import net.winedownwednesday.web.isAiBridgeReady
import net.winedownwednesday.web.isStreamBridgeConnected
import net.winedownwednesday.web.isStreamBridgeReady
import net.winedownwednesday.web.data.cache.DraftStorage
import net.winedownwednesday.web.data.cache.LocalCacheStore
import net.winedownwednesday.web.data.models.FcmInstanceRegistrationRequest
import net.winedownwednesday.web.data.models.StreamTokenResponse
import net.winedownwednesday.web.data.network.NetworkMonitor
import net.winedownwednesday.web.data.repositories.AppRepository
import net.winedownwednesday.web.isNotificationPermissionGranted
import net.winedownwednesday.web.utils.splitFullName

@JsFun("(arr) => { try { return JSON.stringify(arr); } catch (_) { return ''; } }")
private external fun jsStringifyChatArray(arr: JsAny): JsString

@JsFun("(raw) => { try { const parsed = JSON.parse(raw); return Array.isArray(parsed) ? parsed : null; } catch (_) { return null; } }")
private external fun jsParseChatChannels(raw: JsString): JsArray<JsChatChannel>?

@JsFun("(raw) => { try { const parsed = JSON.parse(raw); return Array.isArray(parsed) ? parsed : null; } catch (_) { return null; } }")
private external fun jsParseChatMessages(raw: JsString): JsArray<JsChatMessage>?

@JsFun("(msg, reactionsJson, ownJson) => Object.assign({}, msg, { reactions: reactionsJson, ownReactions: ownJson })")
private external fun jsCloneMessageWithReactions(
    msg: JsChatMessage,
    reactionsJson: JsString,
    ownJson: JsString,
): JsChatMessage

@JsFun("(msg, pollJson) => Object.assign({}, msg, { poll: pollJson })")
private external fun jsCloneMessageWithPoll(msg: JsChatMessage, pollJson: JsString): JsChatMessage

@JsFun("(msg, newText) => Object.assign({}, msg, { text: newText })")
private external fun jsCloneMessageWithText(msg: JsChatMessage, newText: JsString): JsChatMessage

@JsFun("(msg, pinned) => Object.assign({}, msg, { pinned: pinned })")
private external fun jsCloneMessageWithPinned(msg: JsChatMessage, pinned: Boolean): JsChatMessage

@JsFun("(msg) => Object.assign({}, msg, { text: 'This message was deleted.', isDeleted: true })")
private external fun jsCloneMessageAsDeleted(msg: JsChatMessage): JsChatMessage

@JsFun(
    """(id, text, userId, userName, userImage, createdAt, parentId, quotedMessageId, quotedText, quotedUserName) => ({
    id, text, userId, userName, userImage, createdAt,
    parentId: parentId || '',
    replyCount: 0,
    quotedMessageId: quotedMessageId || '',
    quotedText: quotedText || '',
    quotedUserName: quotedUserName || '',
    reactions: '{}',
    ownReactions: '[]',
    attachments: '[]',
    isDeleted: false,
    isSystem: false,
    readStatus: 'sent',
    isMentioned: false,
    userOnline: true,
    pinned: false,
    pinnedAt: '',
    pollId: '',
    poll: ''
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
    quotedMessageId: JsString,
    quotedText: JsString,
    quotedUserName: JsString,
): JsChatMessage

@JsFun(
    """(ownJson, reactionType, add) => {
    try {
        const arr = ownJson ? JSON.parse(ownJson) : [];
        const set = new Set(Array.isArray(arr) ? arr : []);
        if (add) set.add(reactionType);
        else set.delete(reactionType);
        return JSON.stringify(Array.from(set));
    } catch (_) {
        return ownJson || '[]';
    }
}"""
)
private external fun jsToggleOwnReactionsJson(
    ownJson: JsString,
    reactionType: JsString,
    add: Boolean,
): JsString

@JsFun("() => []")
private external fun jsCreateFileArray(): JsArray<org.w3c.files.File>

@JsFun("(arr, f) => { arr.push(f); }")
private external fun jsPushFile(arr: JsArray<org.w3c.files.File>, file: org.w3c.files.File)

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

    private val _profileIncompleteError = MutableStateFlow<String?>(null)
    val profileIncompleteError: StateFlow<String?> = _profileIncompleteError.asStateFlow()

    private val _vinoRsvpProfileIncompleteMessage = MutableStateFlow<String?>(null)
    val vinoRsvpProfileIncompleteMessage: StateFlow<String?> =
        _vinoRsvpProfileIncompleteMessage.asStateFlow()

    fun clearVinoRsvpProfileIncompleteMessage() {
        _vinoRsvpProfileIncompleteMessage.value = null
    }

    fun clearProfileIncompleteAndReconnect() {
        _profileIncompleteError.value = null
        _error.value = null
        connectToChat()
    }

    private val _notificationsEnabled = MutableStateFlow(false)
    val notificationsEnabled = _notificationsEnabled.asStateFlow()

    private var _fcmToken: String? = null

    // Throttle: prevent event-driven refreshes from hammering the API
    private var _lastRefreshTime: Long = 0L
    private var _chatConnectionRequested: Boolean = false
    private var sessionGeneration: Long = 0L
    private var sessionJob: Job = SupervisorJob(viewModelScope.coroutineContext[Job])
    private var sessionScope: CoroutineScope =
        CoroutineScope(viewModelScope.coroutineContext + sessionJob)
    private var _connectJob: Job? = null
    private var _loadMessagesJob: Job? = null
    private var _loadMessagesSeq: Long = 0L
    private var _loadThreadJob: Job? = null
    private var _loadMembersJob: Job? = null
    private var _blockedProfilesJob: Job? = null
    private var _blockedProfilesSeq: Long = 0L
    private var _searchUsersJob: Job? = null
    private var _searchGeneration: Long = 0L
    private var _localMsgCounter: Long = 0L
    private var _allUsersCache: List<JsStreamUser>? = null
    private var _refreshJob: Job? = null
    private var _pendingRefreshJob: Job? = null
    private var _pendingRefreshMessages: Boolean = false
    private var _threadRefreshJob: Job? = null
    private var _vinoReplyRefreshJob: Job? = null
    private var _summarizeJob: Job? = null
    private var _rewriteJob: Job? = null
    private val _translateJobs = mutableMapOf<String, Job>()
    private var _moderationToastJob: Job? = null
    private val REFRESH_THROTTLE_MS = 3000L

    private fun resetSessionScope() {
        sessionJob.cancel()
        sessionJob = SupervisorJob(viewModelScope.coroutineContext[Job])
        sessionScope = CoroutineScope(viewModelScope.coroutineContext + sessionJob)
    }

    // Message cache: avoid redundant network calls when switching channels
    private val messageCache = mutableMapOf<String, List<JsChatMessage>>()

    // Deep-link target channel (consumed once connected & channel list contains it)
    private val _pendingChannelId = MutableStateFlow<String?>(null)
    val pendingChannelId: StateFlow<String?> = _pendingChannelId.asStateFlow()

    // Per-channel and per-thread composer drafts & pending file attachments
    private val _channelDrafts = MutableStateFlow<Map<String, String>>(emptyMap())
    val channelDrafts: StateFlow<Map<String, String>> = _channelDrafts.asStateFlow()

    private val _channelPendingFiles =
        MutableStateFlow<Map<String, org.w3c.files.File>>(emptyMap())
    val channelPendingFiles: StateFlow<Map<String, org.w3c.files.File>> =
        _channelPendingFiles.asStateFlow()

    private val _editingDraftText = MutableStateFlow("")
    val editingDraftText: StateFlow<String> = _editingDraftText.asStateFlow()

    private val _threadDrafts = MutableStateFlow<Map<String, String>>(emptyMap())
    val threadDrafts: StateFlow<Map<String, String>> = _threadDrafts.asStateFlow()

    private val _threadPendingFiles =
        MutableStateFlow<Map<String, org.w3c.files.File>>(emptyMap())
    val threadPendingFiles: StateFlow<Map<String, org.w3c.files.File>> =
        _threadPendingFiles.asStateFlow()

    private val _uploadingFileChannelCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val uploadingFileChannels: StateFlow<Set<String>> = _uploadingFileChannelCounts
        .map { it.keys }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private val _uploadingThreadIdCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val uploadingThreadIds: StateFlow<Set<String>> = _uploadingThreadIdCounts
        .map { it.keys }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    // Monotonic nonces incremented on accepted composer send so MessageInput clears reliably
    // even when StateFlow conflates rapid "" -> text -> "" transitions within one frame.
    private val _channelComposerResetNonce = MutableStateFlow(0L)
    val channelComposerResetNonce: StateFlow<Long> = _channelComposerResetNonce.asStateFlow()

    private val _threadComposerResetNonce = MutableStateFlow(0L)
    val threadComposerResetNonce: StateFlow<Long> = _threadComposerResetNonce.asStateFlow()

    // Thread panel transient UI state hoisted so 840dp resize / tab switches preserve it
    private val _threadEmojiPickerOpen = MutableStateFlow(false)
    val threadEmojiPickerOpen: StateFlow<Boolean> = _threadEmojiPickerOpen.asStateFlow()

    private val _threadGifPanelOpen = MutableStateFlow(false)
    val threadGifPanelOpen: StateFlow<Boolean> = _threadGifPanelOpen.asStateFlow()

    private val _threadLightboxUrl = MutableStateFlow<String?>(null)
    val threadLightboxUrl: StateFlow<String?> = _threadLightboxUrl.asStateFlow()

    // Hoisted sidebar & chat transient panels/dialogs so 840dp resize, LazyColumn recycling,
    // and tab switches preserve open modals, pickers, and search state.
    private val _blockedExpanded = MutableStateFlow(false)
    val blockedExpanded: StateFlow<Boolean> = _blockedExpanded.asStateFlow()

    private val _unblockTarget = MutableStateFlow<JsChatChannel?>(null)
    val unblockTarget: StateFlow<JsChatChannel?> = _unblockTarget.asStateFlow()

    private val _deleteConfirmChannelId = MutableStateFlow<String?>(null)
    val deleteConfirmChannelId: StateFlow<String?> = _deleteConfirmChannelId.asStateFlow()

    private val _forwardingMessage = MutableStateFlow<JsChatMessage?>(null)
    val forwardingMessage: StateFlow<JsChatMessage?> = _forwardingMessage.asStateFlow()

    private val _lightboxImageUrl = MutableStateFlow<String?>(null)
    val lightboxImageUrl: StateFlow<String?> = _lightboxImageUrl.asStateFlow()

    private val _showClearConfirm = MutableStateFlow(false)
    val showClearConfirm: StateFlow<Boolean> = _showClearConfirm.asStateFlow()

    private val _isChannelInfoOpen = MutableStateFlow(false)
    val isChannelInfoOpen: StateFlow<Boolean> = _isChannelInfoOpen.asStateFlow()

    private val _isGifPanelOpen = MutableStateFlow(false)
    val isGifPanelOpen: StateFlow<Boolean> = _isGifPanelOpen.asStateFlow()

    private val _isInputEmojiPickerOpen = MutableStateFlow(false)
    val isInputEmojiPickerOpen: StateFlow<Boolean> = _isInputEmojiPickerOpen.asStateFlow()

    private val _gifSearchQuery = MutableStateFlow("")
    val gifSearchQuery: StateFlow<String> = _gifSearchQuery.asStateFlow()

    private val _gifResults = MutableStateFlow<List<Triple<String, String, String>>>(emptyList())
    val gifResults: StateFlow<List<Triple<String, String, String>>> = _gifResults.asStateFlow()

    data class ProfilePopoverTarget(
        val userId: String,
        val userName: String,
        val userImage: String,
        val isOnline: Boolean,
        val showConfirmBlock: Boolean = false,
    )

    private val _profilePopoverTarget = MutableStateFlow<ProfilePopoverTarget?>(null)
    val profilePopoverTarget: StateFlow<ProfilePopoverTarget?> = _profilePopoverTarget.asStateFlow()

    // Dialog visibility & form state hoisted so tab switches / resizes preserve inputs
    private val _showNewChatDialog = MutableStateFlow(false)
    val showNewChatDialog: StateFlow<Boolean> = _showNewChatDialog.asStateFlow()

    private val _newChatSearchQuery = MutableStateFlow("")
    val newChatSearchQuery: StateFlow<String> = _newChatSearchQuery.asStateFlow()

    private val _showSettingsDialog = MutableStateFlow(false)
    val showSettingsDialog: StateFlow<Boolean> = _showSettingsDialog.asStateFlow()

    private val _reportCategory = MutableStateFlow("OTHER")
    val reportCategory: StateFlow<String> = _reportCategory.asStateFlow()

    private val _reportReason = MutableStateFlow("")
    val reportReason: StateFlow<String> = _reportReason.asStateFlow()

    private val _reportError = MutableStateFlow<String?>(null)
    val reportError: StateFlow<String?> = _reportError.asStateFlow()

    data class ScrollPosition(
        val index: Int,
        val offset: Int,
        val wasAtBottom: Boolean = true,
    )

    private val _channelScrollPositions = mutableMapOf<String, ScrollPosition>()
    private val _threadScrollPositions = mutableMapOf<String, ScrollPosition>()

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
    val threadReplies: StateFlow<List<JsChatMessage>> = combine(
        _threadReplies, _blockedEmails
    ) { replies, blocked ->
        if (blocked.isEmpty()) replies
        else replies.filter { it.userId !in blocked }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        emptyList()
    )

    private val _typingUsers = MutableStateFlow<List<String>>(emptyList())
    val typingUsers = _typingUsers.asStateFlow()

    private val _channelSearchQuery = MutableStateFlow("")
    val channelSearchQuery = _channelSearchQuery.asStateFlow()

    private val _messageSearchQuery = MutableStateFlow("")
    val messageSearchQuery = _messageSearchQuery.asStateFlow()

    private val _isMessageSearchOpen = MutableStateFlow(false)
    val isMessageSearchOpen: StateFlow<Boolean> = _isMessageSearchOpen.asStateFlow()

    // ─── Bubbly Chat Parity StateFlows ───────────────────────────────────────

    // Share Card Picker (Cellar Wines & Gatherings)
    val wines: StateFlow<List<Wine>?> = appRepository.wineList
    val events: StateFlow<List<Event>?> = appRepository.events

    private val _isHydratingCatalog = MutableStateFlow(false)
    val isHydratingCatalog: StateFlow<Boolean> = _isHydratingCatalog.asStateFlow()

    private val _isShareCardPickerOpen = MutableStateFlow(false)
    val isShareCardPickerOpen: StateFlow<Boolean> = _isShareCardPickerOpen.asStateFlow()

    private val _shareCardInThread = MutableStateFlow(false)

    // Native Stream Live Polls
    private val _isCreatePollOpen = MutableStateFlow(false)
    val isCreatePollOpen: StateFlow<Boolean> = _isCreatePollOpen.asStateFlow()

    private val _createPollInThread = MutableStateFlow(false)

    private val _isCreatingPoll = MutableStateFlow(false)
    val isCreatingPoll: StateFlow<Boolean> = _isCreatingPoll.asStateFlow()

    private val _createPollError = MutableStateFlow<String?>(null)
    val createPollError: StateFlow<String?> = _createPollError.asStateFlow()

    private val _busyPollIds = MutableStateFlow<Set<String>>(emptySet())
    val busyPollIds: StateFlow<Set<String>> = _busyPollIds.asStateFlow()

    // Voice Note Playback & Recording
    private val _audioPlaybackState = MutableStateFlow(VoiceAudioPlaybackState())
    val audioPlaybackState: StateFlow<VoiceAudioPlaybackState> = _audioPlaybackState.asStateFlow()

    private val _isRecordingVoice = MutableStateFlow(false)
    val isRecordingVoice: StateFlow<Boolean> = _isRecordingVoice.asStateFlow()

    private val _recordingElapsedMs = MutableStateFlow(0L)
    val recordingElapsedMs: StateFlow<Long> = _recordingElapsedMs.asStateFlow()

    private val _recordingLiveSamples = MutableStateFlow<List<Float>>(emptyList())
    val recordingLiveSamples: StateFlow<List<Float>> = _recordingLiveSamples.asStateFlow()

    private val _recordingIsIosCompatible = MutableStateFlow(true)
    val recordingIsIosCompatible: StateFlow<Boolean> = _recordingIsIosCompatible.asStateFlow()

    private val _isSendingVoiceNote = MutableStateFlow(false)
    val isSendingVoiceNote: StateFlow<Boolean> = _isSendingVoiceNote.asStateFlow()

    private val _recordingInThread = MutableStateFlow(false)
    val recordingInThread: StateFlow<Boolean> = _recordingInThread.asStateFlow()

    private var _isStartingVoiceRecording = false
    private var _voiceRecordJob: Job? = null
    private var _voiceSendSeq = 0L
    private var _editSaveSeq = 0L
    private var _createPollSeq = 0L
    private val _pollSeqById = mutableMapOf<String, Long>()
    private val _pollRefreshJobs = mutableMapOf<String, Job>()
    private val _vinoClearEpochByChannel = mutableMapOf<String, Long>()
    private val _lastVinoSentAtByChannel = mutableMapOf<String, Long>()

    // Multi-Photo Lightbox & Multi-Image Staging
    private val _lightboxPhotos = MutableStateFlow<Pair<List<LightboxPhotoItem>, Int>?>(null)
    val lightboxPhotos: StateFlow<Pair<List<LightboxPhotoItem>, Int>?> = _lightboxPhotos.asStateFlow()

    // Channel Info 3-Tab, Mute, Pinned Banner, Shared Media & Capabilities
    private val _channelInfoInitialTab = MutableStateFlow(0)
    val channelInfoInitialTab: StateFlow<Int> = _channelInfoInitialTab.asStateFlow()

    private val _pinnedMessages = MutableStateFlow<List<JsChatMessage>>(emptyList())
    val pinnedMessages: StateFlow<List<JsChatMessage>> = combine(
        _pinnedMessages,
        _blockedEmails,
    ) { pinned, blocked ->
        if (blocked.isEmpty()) pinned else pinned.filter { it.userId !in blocked }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _channelSharedMedia = MutableStateFlow<List<LightboxPhotoItem>>(emptyList())
    val channelSharedMedia: StateFlow<List<LightboxPhotoItem>> = combine(
        _channelSharedMedia,
        _blockedEmails,
    ) { media, blocked ->
        if (blocked.isEmpty()) media else media.filter { it.userId.isEmpty() || it.userId !in blocked }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _isMuteUpdating = MutableStateFlow(false)
    val isMuteUpdating: StateFlow<Boolean> = _isMuteUpdating.asStateFlow()

    val selectedChannel: StateFlow<JsChatChannel?> = combine(
        _channels,
        _selectedChannelId,
    ) { list, id ->
        if (id == null) null else list.find { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val selectedChannelCapabilities: StateFlow<Set<String>> = selectedChannel
        .map { ch -> parseCapabilitiesJson(ch?.ownCapabilities.orEmpty()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val selectedChannelReadStates: StateFlow<List<ChannelReadState>> = selectedChannel
        .map { ch -> parseReadStatesJson(ch?.readStates.orEmpty()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Conversations vs. Messages Cross-Channel Search + Jump-to-Message + Mid-History Trap Recovery
    private val _sidebarSearchMode = MutableStateFlow(0) // 0 = Conversations, 1 = Messages
    val sidebarSearchMode: StateFlow<Int> = _sidebarSearchMode.asStateFlow()

    private val _crossChannelSearchQuery = MutableStateFlow("")
    val crossChannelSearchQuery: StateFlow<String> = _crossChannelSearchQuery.asStateFlow()

    private val _messageSearchHits = MutableStateFlow<List<MessageSearchResult>>(emptyList())
    val messageSearchHits: StateFlow<List<MessageSearchResult>> = combine(
        _messageSearchHits,
        _blockedEmails,
        _channels,
    ) { hits, blocked, chs ->
        if (blocked.isEmpty()) {
            hits
        } else {
            val blockedDmIds = chs
                .filter { it.isDirectMessage && it.otherUserId in blocked }
                .map { it.id }
                .toSet()
            hits.filter { it.userId !in blocked && it.channelId !in blockedDmIds }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _isSearchingMessages = MutableStateFlow(false)
    val isSearchingMessages: StateFlow<Boolean> = _isSearchingMessages.asStateFlow()

    private val _messageSearchError = MutableStateFlow<String?>(null)
    val messageSearchError: StateFlow<String?> = _messageSearchError.asStateFlow()

    private val _hasMoreNewerMessages = MutableStateFlow(false)
    val hasMoreNewerMessages: StateFlow<Boolean> = _hasMoreNewerMessages.asStateFlow()

    private val _highlightedMessageId = MutableStateFlow<String?>(null)
    val highlightedMessageId: StateFlow<String?> = _highlightedMessageId.asStateFlow()

    private val _jumpScrollTargetMessageId = MutableStateFlow<String?>(null)
    val jumpScrollTargetMessageId: StateFlow<String?> = _jumpScrollTargetMessageId.asStateFlow()

    private val _scrollToBottomNonce = MutableStateFlow(0)
    val scrollToBottomNonce: StateFlow<Int> = _scrollToBottomNonce.asStateFlow()

    // Unread Divider (captured from channel.state.read BEFORE markRead())
    data class UnreadDividerInfo(
        val firstUnreadMessageId: String,
        val unreadCount: Int,
    )

    private val _unreadDivider = MutableStateFlow<UnreadDividerInfo?>(null)
    val unreadDivider: StateFlow<UnreadDividerInfo?> = _unreadDivider.asStateFlow()

    // Quick-Edit save-in-flight & pre-edit draft backup + Quick Switcher
    private val _isSavingEdit = MutableStateFlow(false)
    val isSavingEdit: StateFlow<Boolean> = _isSavingEdit.asStateFlow()

    private var _preEditDraftBackup: Pair<String, String>? = null

    private val _showQuickSwitcher = MutableStateFlow(false)
    val showQuickSwitcher: StateFlow<Boolean> = _showQuickSwitcher.asStateFlow()

    private var _pinnedLoadJob: Job? = null
    private var _crossSearchJob: Job? = null
    private var _crossSearchSeq: Long = 0L
    private var _highlightClearJob: Job? = null
    private var _jumpJob: Job? = null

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
            if (_profileIncompleteError.value != null) return@onReconnect
            if (!isStreamConnected()) {
                connectToChat()
                fetchBlockedUsers()
            } else {
                if (!appRepository.blockedUsersLoaded.value) {
                    fetchBlockedUsers()
                }
                sessionScope.launch {
                    loadChannelsInternal()
                    _selectedChannelId.value?.let { chId ->
                        loadMessagesTracked(chId, forceRefresh = true)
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

    fun setPendingChannelId(channelId: String?) {
        val normalized = channelId?.trim()?.takeIf { it.isNotEmpty() }
        _pendingChannelId.value = normalized
        if (normalized != null && _channels.value.any { it.id == normalized }) {
            _pendingChannelId.value = null
            selectChannel(normalized)
        }
    }

    private fun consumePendingChannelIfAvailable(availableChannels: List<JsChatChannel>) {
        val pending = _pendingChannelId.value ?: return
        if (availableChannels.any { it.id == pending }) {
            _pendingChannelId.value = null
            selectChannel(pending)
        }
    }

    fun setChannelDraft(channelId: String, text: String) {
        if (channelId.isBlank()) return
        _channelDrafts.update { current ->
            if (text.isEmpty()) current - channelId else current + (channelId to text)
        }
        currentDraftUserKey()?.let { uid ->
            val key = channelDraftStorageKey(uid, channelId)
            if (text.isEmpty()) {
                DraftStorage.remove(key)
            } else {
                DraftStorage.saveString(key, text)
            }
        }
    }

    fun setChannelPendingFile(channelId: String, file: org.w3c.files.File?) {
        if (channelId.isBlank()) return
        _channelPendingFiles.update { current ->
            if (file == null) current - channelId else current + (channelId to file)
        }
    }

    fun setEditingDraftText(text: String) {
        _editingDraftText.value = text
    }

    fun setThreadDraft(parentId: String, text: String) {
        if (parentId.isBlank()) return
        _threadDrafts.update { current ->
            if (text.isEmpty()) current - parentId else current + (parentId to text)
        }
        currentDraftUserKey()?.let { uid ->
            val key = threadDraftStorageKey(uid, parentId)
            if (text.isEmpty()) {
                DraftStorage.remove(key)
            } else {
                DraftStorage.saveString(key, text)
            }
        }
    }

    fun setThreadPendingFile(parentId: String, file: org.w3c.files.File?) {
        if (parentId.isBlank()) return
        _threadPendingFiles.update { current ->
            if (file == null) current - parentId else current + (parentId to file)
        }
    }

    fun setThreadEmojiPickerOpen(open: Boolean) {
        if (open) {
            _threadGifPanelOpen.value = false
        }
        _threadEmojiPickerOpen.value = open
    }

    fun setThreadGifPanelOpen(open: Boolean) {
        if (open) {
            _threadEmojiPickerOpen.value = false
        }
        _threadGifPanelOpen.value = open
    }

    fun setThreadLightboxUrl(url: String?) {
        _threadLightboxUrl.value = url
    }

    fun setBlockedExpanded(expanded: Boolean) {
        _blockedExpanded.value = expanded
    }

    fun setUnblockTarget(channel: JsChatChannel?) {
        _unblockTarget.value = channel
    }

    fun setDeleteConfirmChannelId(channelId: String?) {
        _deleteConfirmChannelId.value = channelId
    }

    fun setForwardingMessage(message: JsChatMessage?) {
        _forwardingMessage.value = message
    }

    fun setLightboxImageUrl(url: String?) {
        _lightboxImageUrl.value = url
    }

    fun setShowClearConfirm(show: Boolean) {
        _showClearConfirm.value = show
    }

    fun setChannelInfoOpen(open: Boolean) {
        _isChannelInfoOpen.value = open
    }

    fun setGifPanelOpen(open: Boolean) {
        if (open) {
            _isInputEmojiPickerOpen.value = false
        }
        _isGifPanelOpen.value = open
    }

    fun setInputEmojiPickerOpen(open: Boolean) {
        if (open) {
            _isGifPanelOpen.value = false
        }
        _isInputEmojiPickerOpen.value = open
    }

    fun setGifSearchQuery(query: String) {
        _gifSearchQuery.value = query
    }

    fun setGifResults(results: List<Triple<String, String, String>>) {
        _gifResults.value = results
    }

    fun openProfilePopover(
        userId: String,
        userName: String,
        userImage: String,
        isOnline: Boolean,
    ) {
        _profilePopoverTarget.value = ProfilePopoverTarget(
            userId = userId,
            userName = userName,
            userImage = userImage,
            isOnline = isOnline,
            showConfirmBlock = false,
        )
    }

    fun setProfilePopoverConfirmBlock(show: Boolean) {
        _profilePopoverTarget.update { current ->
            current?.copy(showConfirmBlock = show)
        }
    }

    fun dismissProfilePopover() {
        _profilePopoverTarget.value = null
    }

    fun setShowNewChatDialog(show: Boolean) {
        _showNewChatDialog.value = show
        if (!show) {
            _newChatSearchQuery.value = ""
        }
    }

    fun setNewChatSearchQuery(query: String) {
        _newChatSearchQuery.value = query
    }

    fun setShowSettingsDialog(show: Boolean) {
        _showSettingsDialog.value = show
    }

    fun setReportCategory(category: String) {
        _reportCategory.value = category
        _reportError.value = null
    }

    fun setReportReason(reason: String) {
        _reportReason.value = reason
        _reportError.value = null
    }

    fun getChannelScrollPosition(channelId: String): ScrollPosition? =
        _channelScrollPositions[channelId]

    fun saveChannelScrollPosition(
        channelId: String,
        index: Int,
        offset: Int,
        wasAtBottom: Boolean,
    ) {
        if (channelId.isBlank()) return
        _channelScrollPositions[channelId] = ScrollPosition(index, offset, wasAtBottom)
    }

    fun getThreadScrollPosition(parentId: String): ScrollPosition? =
        _threadScrollPositions[parentId]

    fun saveThreadScrollPosition(
        parentId: String,
        index: Int,
        offset: Int,
        wasAtBottom: Boolean,
    ) {
        if (parentId.isBlank()) return
        _threadScrollPositions[parentId] = ScrollPosition(index, offset, wasAtBottom)
    }

    fun setChannelSearchQuery(query: String) {
        _channelSearchQuery.value = query
    }

    fun setMessageSearchQuery(query: String) {
        _messageSearchQuery.value = query
    }

    fun setMessageSearchOpen(open: Boolean) {
        _isMessageSearchOpen.value = open
        if (!open) {
            _messageSearchQuery.value = ""
        }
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
        } catch (_: Throwable) {
            null
        }
    }

    private fun isStreamConnected(): Boolean =
        _streamToken.value != null && isStreamBridgeConnected()

    private fun handleTerminalTokenRefreshFailure(
        expectedGen: Long,
        message: String,
        shouldSignOut: Boolean,
        isProfileIncomplete: Boolean = false,
    ) {
        if (expectedGen != sessionGeneration) return
        sessionGeneration++
        resetSessionScope()
        _streamToken.value = null
        _isConnecting.value = false
        if (isProfileIncomplete) {
            _error.value = null
            _profileIncompleteError.value = message.ifBlank {
                "Complete your profile and verify your email to access Bubbly Chat."
            }
        } else {
            _profileIncompleteError.value = null
            _error.value = message.ifBlank {
                "Your chat session expired. Please sign in again."
            }
        }
        if (isStreamBridgeReady()) {
            try {
                StreamBridge.disconnectUser()
            } catch (_: Throwable) {}
        }
        if (shouldSignOut && !isProfileIncomplete) {
            viewModelScope.launch {
                authViewModel.logout()
            }
        }
    }

    private fun incrementChannelUploadCount(channelId: String) {
        _uploadingFileChannelCounts.update { map ->
            map + (channelId to ((map[channelId] ?: 0) + 1))
        }
    }

    private fun decrementChannelUploadCount(channelId: String) {
        _uploadingFileChannelCounts.update { map ->
            val next = (map[channelId] ?: 0) - 1
            if (next <= 0) map - channelId else map + (channelId to next)
        }
    }

    private fun incrementThreadUploadCount(parentId: String) {
        _uploadingThreadIdCounts.update { map ->
            map + (parentId to ((map[parentId] ?: 0) + 1))
        }
    }

    private fun decrementThreadUploadCount(parentId: String) {
        _uploadingThreadIdCounts.update { map ->
            val next = (map[parentId] ?: 0) - 1
            if (next <= 0) map - parentId else map + (parentId to next)
        }
    }

    private fun flushInMemoryDraftsToStorage() {
        val uid = currentDraftUserKey() ?: return
        _channelDrafts.value.forEach { (chId, text) ->
            if (chId.isNotBlank() && text.isNotEmpty()) {
                DraftStorage.saveString(channelDraftStorageKey(uid, chId), text)
            }
        }
        _threadDrafts.value.forEach { (parentId, text) ->
            if (parentId.isNotBlank() && text.isNotEmpty()) {
                DraftStorage.saveString(threadDraftStorageKey(uid, parentId), text)
            }
        }
        _vinoRsvpDraftGuests.value.forEach { (msgId, guests) ->
            if (msgId.isNotBlank()) {
                DraftStorage.saveString(vinoGuestsDraftStorageKey(uid, msgId), guests.toString())
            }
        }
    }

    private fun currentCacheUserKey(): String? {
        return _streamToken.value?.userId?.takeIf { it.isNotBlank() }
            ?: fallbackStreamUserId()
    }

    private fun currentDraftUserKey(): String? {
        val raw = _streamToken.value?.userId?.takeIf { it.isNotBlank() }
            ?: _effectiveCurrentUserId.value?.takeIf { it.isNotBlank() }
            ?: fallbackStreamUserId()
        return DraftStorage.normalizeUserKey(raw)
    }

    private fun channelDraftStorageKey(uid: String, channelId: String): String =
        "user:$uid:chat_ch:$channelId"

    private fun threadDraftStorageKey(uid: String, parentId: String): String =
        "user:$uid:chat_th:$parentId"

    private fun vinoGuestsDraftStorageKey(uid: String, messageId: String): String =
        "user:$uid:vino_guests:$messageId"

    private fun hydrateChannelDraftIfAbsent(channelId: String) {
        if (channelId.isBlank()) return
        if (_channelDrafts.value.containsKey(channelId)) return
        val uid = currentDraftUserKey() ?: return
        val saved = DraftStorage.loadString(channelDraftStorageKey(uid, channelId))
            ?.takeIf { it.isNotEmpty() } ?: return
        _channelDrafts.update { current ->
            if (current.containsKey(channelId)) current else current + (channelId to saved)
        }
    }

    private fun hydrateThreadDraftIfAbsent(parentId: String) {
        if (parentId.isBlank()) return
        if (_threadDrafts.value.containsKey(parentId)) return
        val uid = currentDraftUserKey() ?: return
        val saved = DraftStorage.loadString(threadDraftStorageKey(uid, parentId))
            ?.takeIf { it.isNotEmpty() } ?: return
        _threadDrafts.update { current ->
            if (current.containsKey(parentId)) current else current + (parentId to saved)
        }
    }

    private fun hydrateVinoRsvpDraftGuestsIfAbsent(messageId: String) {
        if (messageId.isBlank()) return
        if (_vinoRsvpDraftGuests.value.containsKey(messageId)) return
        val uid = currentDraftUserKey() ?: return
        val saved = DraftStorage.loadString(vinoGuestsDraftStorageKey(uid, messageId))
            ?.trim()
            ?.toIntOrNull()
            ?.coerceIn(0, 5)
            ?: return
        _vinoRsvpDraftGuests.update { current ->
            if (current.containsKey(messageId)) current else current + (messageId to saved)
        }
    }

    private suspend fun hydrateCachedChannelsIfEmpty() {
        if (_channels.value.isNotEmpty()) return
        val gen = sessionGeneration
        val uid = currentCacheUserKey() ?: return
        if (_effectiveCurrentUserId.value == null) {
            _effectiveCurrentUserId.value = uid
        }
        flushInMemoryDraftsToStorage()
        _selectedChannelId.value?.let { hydrateChannelDraftIfAbsent(it) }
        _threadParentMessage.value?.let { hydrateThreadDraftIfAbsent(it.id) }
        val raw = LocalCacheStore.loadChatJson(uid, "channels") ?: return
        if (gen != sessionGeneration) return
        val jsArr = jsParseChatChannels(raw.toJsString()) ?: return
        val list = mutableListOf<JsChatChannel>()
        for (i in 0 until jsArr.length) {
            jsArr[i]?.let { list.add(it) }
        }
        if (list.isNotEmpty() && _channels.value.isEmpty() && gen == sessionGeneration) {
            _channels.value = list
            consumePendingChannelIfAvailable(list)
        }
    }

    fun connectToChat() {
        _chatConnectionRequested = true
        _effectiveCurrentUserId.value = currentCacheUserKey()
        if (_streamToken.value != null || _connectJob?.isActive == true) {
            // Already connected/initialized or connecting
            return
        }
        val gen = sessionGeneration
        _connectJob = sessionScope.launch {
            // Hydrate saved channels immediately while Stream connects (or when offline)
            hydrateCachedChannelsIfEmpty()
            if (gen != sessionGeneration) return@launch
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
            _profileIncompleteError.value = null
            try {
                when (val result = appRepository.fetchStreamToken()) {
                    is ApiResult.Success -> {
                        if (gen != sessionGeneration) return@launch
                        val response = result.data

                        // Wait for deferred stream-bridge.js if Wasm booted ahead of it
                        if (!awaitStreamBridgeReady()) {
                            if (gen == sessionGeneration) {
                                val timeoutMsg = "Chat bridge is still loading. Please try again."
                                _error.value = timeoutMsg
                                if (_selectedChannelId.value != null && _messages.value.isEmpty()) {
                                    _isLoadingMessages.value = false
                                    _messagesLoadError.value = timeoutMsg
                                }
                                if (_threadParentMessage.value != null && _threadReplies.value.isEmpty()) {
                                    _isLoadingThread.value = false
                                    _threadLoadError.value = timeoutMsg
                                }
                            }
                            return@launch
                        }
                        if (gen != sessionGeneration) return@launch

                        // Initialize StreamBridge with a session-guarded tokenProvider so
                        // Stream Chat automatically refreshes bounded 24h JWTs on long-lived
                        // tabs without disrupting active sessions.
                        val expectedUserId = response.userId
                        var latestTokenResponse = response
                        var connectActive = true
                        var connectCompleted = false
                        val terminalRefreshCodes = setOf(
                            "token_revoked",
                            "user_disabled",
                            "unauthorized",
                            "missing_token",
                            "invalid_token",
                            "user_not_found",
                            "no_session",
                            "profile_incomplete",
                            "forbidden",
                        )
                        val tokenProvider: () -> kotlin.js.Promise<JsString> = {
                            jsCreateTokenPromise { resolve, reject ->
                                var settled = false
                                fun resolveOnce(token: String) {
                                    if (!settled) {
                                        settled = true
                                        resolve(token.toJsString())
                                    }
                                }
                                fun rejectOnce(reason: String) {
                                    if (!settled) {
                                        settled = true
                                        reject(reason.toJsString())
                                    }
                                }
                                if (gen != sessionGeneration || !connectActive || !sessionScope.isActive) {
                                    rejectOnce("Chat session closed")
                                } else if (!NetworkMonitor.isOnline.value) {
                                    rejectOnce("Offline: deferring chat token refresh")
                                } else {
                                    val refreshJob = sessionScope.launch {
                                        try {
                                            if (gen != sessionGeneration || !connectActive) {
                                                rejectOnce("Chat session closed")
                                                return@launch
                                            }
                                            when (val refreshed = appRepository.fetchStreamToken(forceRefresh = true)) {
                                                is ApiResult.Success -> {
                                                    val fresh = refreshed.data
                                                    if (gen != sessionGeneration || !connectActive) {
                                                        rejectOnce("Chat session closed")
                                                    } else if (fresh.userId != expectedUserId || fresh.token.isBlank()) {
                                                        handleTerminalTokenRefreshFailure(
                                                            expectedGen = gen,
                                                            message = "Your chat session changed. Please sign in again.",
                                                            shouldSignOut = false,
                                                        )
                                                        rejectOnce("Chat session mismatch")
                                                    } else {
                                                        latestTokenResponse = fresh
                                                        if (connectCompleted) {
                                                            _streamToken.value = fresh
                                                        }
                                                        resolveOnce(fresh.token)
                                                    }
                                                }
                                                is ApiResult.Error -> {
                                                    val errCode = refreshed.code
                                                    if (errCode != null && errCode in terminalRefreshCodes) {
                                                        handleTerminalTokenRefreshFailure(
                                                            expectedGen = gen,
                                                            message = refreshed.message,
                                                            shouldSignOut = errCode == "token_revoked" ||
                                                                errCode == "user_disabled",
                                                            isProfileIncomplete = errCode == "profile_incomplete",
                                                        )
                                                    }
                                                    rejectOnce(refreshed.message)
                                                }
                                            }
                                        } catch (e: CancellationException) {
                                            rejectOnce("Chat token refresh cancelled")
                                            throw e
                                        } catch (t: Throwable) {
                                            rejectOnce(
                                                t.message?.takeIf { it.isNotBlank() }
                                                    ?: "Failed to refresh chat token"
                                            )
                                        }
                                    }
                                    refreshJob.invokeOnCompletion { cause ->
                                        if (!settled) {
                                            rejectOnce(
                                                cause?.message?.takeIf { it.isNotBlank() }
                                                    ?: "Chat token refresh cancelled"
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        try {
                            StreamBridge.connectUser(
                                apiKey = response.apiKey,
                                userToken = response.token,
                                userId = response.userId,
                                tokenProvider = tokenProvider,
                            ).await<JsAny?>()
                        } catch (connThrowable: Throwable) {
                            connectActive = false
                            throw connThrowable
                        }
                        if (gen != sessionGeneration) {
                            connectActive = false
                            return@launch
                        }

                        connectCompleted = true
                        _streamToken.value = latestTokenResponse
                        _effectiveCurrentUserId.value = response.userId
                        _isAdmin.value = StreamBridge.isAdmin()
                        flushInMemoryDraftsToStorage()
                        _selectedChannelId.value?.let { hydrateChannelDraftIfAbsent(it) }
                        _threadParentMessage.value?.let { hydrateThreadDraftIfAbsent(it.id) }

                        // Load channels first; only call joinCommunityChannel() if the
                        // user isn't already returned as a member of their expected community channel.
                        val loadedChannels = loadChannelsInternal()
                        if (gen != sessionGeneration) return@launch
                        val expectedCommunity = if (response.isTestUser) {
                            "wdw-community-test"
                        } else {
                            "wdw-community"
                        }
                        val hasCommunity = loadedChannels.any { it.id == expectedCommunity }
                        if (!hasCommunity) {
                            StreamBridge.joinCommunityChannel().await<JsChatChannel?>()
                            if (gen != sessionGeneration) return@launch
                            loadChannelsInternal()
                            if (gen != sessionGeneration) return@launch
                        }

                        // Set up real-time listener (single slot inside StreamBridge)
                        StreamBridge.onMessageNew { event ->
                            handleNewMessageEvent(event)
                        }
                        ensureAudioStateListener()

                        // Consume any deep-link channel if available now
                        consumePendingChannelIfAvailable(_channels.value)

                        // If user already opened a cached channel before connecting, refresh it live
                        _selectedChannelId.value?.let { activeChannelId ->
                            loadMessagesTracked(activeChannelId, forceRefresh = true)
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
                        if (gen != sessionGeneration) return@launch
                        if (result.code == "profile_incomplete") {
                            _streamToken.value = null
                            _error.value = null
                            _profileIncompleteError.value = result.message.ifBlank {
                                "Complete your profile and verify your email to access Bubbly Chat."
                            }
                            if (isStreamBridgeReady()) {
                                try {
                                    StreamBridge.disconnectUser()
                                } catch (_: Throwable) {}
                            }
                        } else {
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
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (gen != sessionGeneration) return@launch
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
                if (gen == sessionGeneration) {
                    _isConnecting.value = false
                }
            }
        }
    }

    private fun loadChannels() {
        sessionScope.launch {
            loadChannelsInternal()
        }
    }

    private suspend fun loadChannelsInternal(): List<JsChatChannel> {
        val gen = sessionGeneration
        val uid = currentCacheUserKey()
        if (!isStreamBridgeReady()) return _channels.value
        if (_channels.value.isEmpty()) _isLoadingChannels.value = true
        return try {
            val jsChannels = StreamBridge.queryChannels().await<JsArray<JsChatChannel>>()
            if (gen != sessionGeneration) return emptyList()
            val list = mutableListOf<JsChatChannel>()
            for (i in 0 until jsChannels.length) {
                jsChannels[i]?.let { list.add(it) }
            }
            _channels.value = list
            if (uid != null && list.isNotEmpty() && gen == sessionGeneration) {
                val serialized = jsStringifyChatArray(jsChannels).toString()
                if (serialized.isNotBlank()) {
                    LocalCacheStore.saveChatJson(uid, "channels", serialized)
                }
            }
            consumePendingChannelIfAvailable(list)
            list
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            _channels.value
        } finally {
            if (gen == sessionGeneration) {
                _isLoadingChannels.value = false
            }
        }
    }

    private fun clearChannelInteractionState(previousChannelId: String?) {
        val wasTyping = typingJob?.isActive == true
        typingJob?.cancel()
        typingJob = null
        if (wasTyping && !previousChannelId.isNullOrBlank()) {
            stopTyping(previousChannelId)
        }
        _replyingTo.value = null
        _editingMessage.value = null
        _editingDraftText.value = ""
        _isSavingEdit.value = false
        _preEditDraftBackup = null
        closeThread()
        _typingUsers.value = emptyList()
        _messageSearchQuery.value = ""
        _isMessageSearchOpen.value = false
        _forwardingMessage.value = null
        _lightboxImageUrl.value = null
        _lightboxPhotos.value = null
        _showClearConfirm.value = false
        _isChannelInfoOpen.value = false
        _channelInfoInitialTab.value = 0
        _isShareCardPickerOpen.value = false
        _shareCardInThread.value = false
        _isCreatePollOpen.value = false
        _createPollInThread.value = false
        _isCreatingPoll.value = false
        _createPollError.value = null
        _isGifPanelOpen.value = false
        _isInputEmojiPickerOpen.value = false
        _profilePopoverTarget.value = null
        _hasMoreNewerMessages.value = false
        _highlightedMessageId.value = null
        _jumpScrollTargetMessageId.value = null
        _unreadDivider.value = null
        _pinnedMessages.value = emptyList()
        _channelSharedMedia.value = emptyList()
        _pinnedLoadJob?.cancel()
        _pinnedLoadJob = null
        _highlightClearJob?.cancel()
        _highlightClearJob = null
        _jumpJob?.cancel()
        _jumpJob = null
        cancelVoiceRecording()
        stopAllVoiceAudio()
        _vinoReplyRefreshJob?.cancel()
        _vinoReplyRefreshJob = null
        _summarizeJob?.cancel()
        _summarizeJob = null
        _rewriteJob?.cancel()
        _rewriteJob = null
        _translateJobs.values.forEach { it.cancel() }
        _translateJobs.clear()
        clearSmartReplies()
        clearAllTranslations()
        dismissCatchUp()
        clearRewriteState()
    }

    fun selectChannel(channelId: String) {
        selectChannelInternal(channelId, skipMessageLoad = false)
    }

    private fun resolveChannelSnapshot(channelId: String): JsChatChannel? {
        if (isStreamBridgeReady()) {
            val live = try {
                StreamBridge.getChannelSnapshot(channelId)
            } catch (_: Throwable) {
                null
            }
            if (live != null) return live
        }
        return _channels.value.find { it.id == channelId }
    }

    private fun computeUnreadDividerForMessages(
        channelId: String,
        messages: List<JsChatMessage>,
    ): UnreadDividerInfo? {
        if (messages.isEmpty()) return null
        val chSnapshot = resolveChannelSnapshot(channelId) ?: return null
        val unread = chSnapshot.unreadCount
        if (unread <= 0) return null
        val ownLastReadId = chSnapshot.ownLastReadMessageId.orEmpty()
        val ownLastReadAt = chSnapshot.ownLastReadAt.orEmpty()
        val myUid = _streamToken.value?.userId ?: _effectiveCurrentUserId.value
        val blocked = _blockedEmails.value.toSet()
        fun isVisibleOther(m: JsChatMessage): Boolean =
            !m.isDeleted && m.userId != myUid && m.userId !in blocked

        var firstUnread: JsChatMessage? = null
        if (ownLastReadId.isNotBlank()) {
            val idx = messages.indexOfFirst { it.id == ownLastReadId }
            if (idx in 0 until messages.lastIndex) {
                firstUnread = messages.subList(idx + 1, messages.size).firstOrNull(::isVisibleOther)
            }
        }
        if (firstUnread == null && ownLastReadAt.isNotBlank()) {
            firstUnread = messages.firstOrNull { it.createdAt > ownLastReadAt && isVisibleOther(it) }
        }
        if (firstUnread == null) {
            val fallbackIdx = (messages.size - unread).coerceAtLeast(0)
            firstUnread = messages.subList(fallbackIdx, messages.size).firstOrNull(::isVisibleOther)
        }
        val targetId = firstUnread?.id?.takeIf { it.isNotBlank() } ?: return null
        return UnreadDividerInfo(firstUnreadMessageId = targetId, unreadCount = unread)
    }

    private fun selectChannelInternal(channelId: String, skipMessageLoad: Boolean) {
        val previousChannelId = _selectedChannelId.value
        if (channelId.isBlank()) {
            ++_loadMessagesSeq
            _loadMessagesJob?.cancel()
            _loadMessagesJob = null
            _loadMembersJob?.cancel()
            _loadMembersJob = null
            clearChannelInteractionState(previousChannelId)
            _selectedChannelId.value = null
            _messages.value = emptyList()
            _channelMembers.value = emptyList()
            _isLoadingMessages.value = false
            _messagesLoadError.value = null
            return
        }
        if (channelId == previousChannelId) {
            return
        }
        if (_effectiveCurrentUserId.value == null) {
            _effectiveCurrentUserId.value = currentCacheUserKey()
        }
        flushInMemoryDraftsToStorage()
        hydrateChannelDraftIfAbsent(channelId)
        // Snapshot unread count before loadMessages marks the channel as read
        val unreadCount = resolveChannelSnapshot(channelId)?.unreadCount ?: 0

        clearChannelInteractionState(previousChannelId)

        _selectedChannelId.value = channelId
        _messagesLoadError.value = null
        // Prevent flashing previous channel's messages when switching to an uncached channel
        val cached = messageCache[channelId]
        if (cached != null) {
            if (!skipMessageLoad && unreadCount > 0) {
                _unreadDivider.value = computeUnreadDividerForMessages(channelId, cached)
            }
            _messages.value = cached
            _isLoadingMessages.value = false
        } else {
            _messages.value = emptyList()
            _isLoadingMessages.value = true
        }
        setCatchUpAvailable(unreadCount)
        if (!skipMessageLoad) {
            loadMessages(channelId)
        }
        refreshChannelMembers(channelId, forceRefresh = false)
        loadPinnedMessages(channelId)
        refreshChannelSharedMedia(channelId)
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
        if (!NetworkMonitor.isOnline.value || !isStreamConnected()) return
        val gen = sessionGeneration
        val requestedChannelId = channelId
        _loadMembersJob = sessionScope.launch {
            try {
                val jsMembers = StreamBridge
                    .getChannelMembers(requestedChannelId, forceRefresh)
                    .await<JsArray<JsChannelMember>>()
                if (gen == sessionGeneration && requestedChannelId == _selectedChannelId.value) {
                    _channelMembers.value = (0 until jsMembers.length)
                        .mapNotNull { jsMembers[it] }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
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
            } catch (_: Throwable) { null }
        if (currentEmail == null) return
        try {
            val request = FcmInstanceRegistrationRequest(
                instanceId = fcmToken,
                email = currentEmail,
                platform = "web",
                appVersion = BuildConfig.VERSION,
                deviceModel = try {
                    FirebaseBridge.getBrowserName()
                } catch (_: Throwable) { null },
                osVersion = try {
                    FirebaseBridge.getOsName()
                } catch (_: Throwable) { null },
            )
            appRepository.registerFcmInstanceId(request)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
        }
    }

    /**
     * Tries to register the FCM device with Stream and Firestore for push notifications.
     * Only runs if browser notification permission is already granted (never prompts).
     */
    private fun tryRegisterStreamDevice() {
        if (!isNotificationPermissionGranted() || !isStreamConnected()) return
        val gen = sessionGeneration
        sessionScope.launch {
            try {
                val fcmTokenJs = FirebaseBridge.getFcmToken()
                    .await<JsAny?>()
                if (gen != sessionGeneration) return@launch
                val fcmToken = fcmTokenJs?.toString()
                    ?.takeIf { it.isNotBlank() && it != "null" }
                if (fcmToken != null && isStreamConnected()) {
                    StreamBridge.addDevice(fcmToken, "firebase")
                        .await<JsBoolean>()
                    if (gen != sessionGeneration) return@launch
                    registerFcmDeviceWithBackend(fcmToken)
                    if (gen != sessionGeneration) return@launch
                    _fcmToken = fcmToken
                    _notificationsEnabled.value = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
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
        if (!isStreamConnected()) return
        val gen = sessionGeneration
        sessionScope.launch {
            try {
                val permission = FirebaseBridge
                    .requestNotificationPermission().await<JsAny?>()?.toString()
                if (gen != sessionGeneration) return@launch
                if (permission == "granted") {
                    val fcmTokenJs = FirebaseBridge.getFcmToken()
                        .await<JsAny?>()
                    if (gen != sessionGeneration) return@launch
                    val fcmToken = fcmTokenJs?.toString()
                        ?.takeIf { it.isNotBlank() && it != "null" }
                    if (fcmToken != null && isStreamConnected()) {
                        StreamBridge.addDevice(fcmToken, "firebase")
                            .await<JsBoolean>()
                        if (gen != sessionGeneration) return@launch
                        registerFcmDeviceWithBackend(fcmToken)
                        if (gen != sessionGeneration) return@launch
                        _fcmToken = fcmToken
                        _notificationsEnabled.value = true
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
            }
        }
    }

    fun disableNotifications() {
        if (!isStreamConnected()) return
        val gen = sessionGeneration
        sessionScope.launch {
            try {
                val token = _fcmToken
                if (token != null) {
                    StreamBridge.removeDevice(token).await<JsBoolean>()
                    if (gen != sessionGeneration) return@launch
                    _notificationsEnabled.value = false
                    _fcmToken = null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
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
        val gen = sessionGeneration
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            val cachedAll = _allUsersCache
            if (cachedAll != null && cachedAll.isNotEmpty() && isStreamConnected()) {
                _searchResults.value = cachedAll
                _isSearchingUsers.value = false
                _userSearchError.value = null
                return
            }
        }
        if (!NetworkMonitor.isOnline.value || !isStreamConnected()) {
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
        _searchUsersJob = sessionScope.launch {
            try {
                if (trimmed.isNotEmpty()) {
                    delay(250L)
                }
                val jsUsers = if (trimmed.isEmpty()) {
                    StreamBridge.queryAllUsers().await<JsArray<JsStreamUser>>()
                } else {
                    StreamBridge.searchUsers(trimmed).await<JsArray<JsStreamUser>>()
                }
                if (gen != sessionGeneration || generation != _searchGeneration) return@launch
                val list = mutableListOf<JsStreamUser>()
                for (i in 0 until jsUsers.length) {
                    jsUsers[i]?.let { list.add(it) }
                }
                if (trimmed.isEmpty() && list.isNotEmpty() && isStreamConnected()) {
                    _allUsersCache = list
                }
                _searchResults.value = list
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration && generation == _searchGeneration) {
                    _searchResults.value = emptyList()
                    _userSearchError.value = "Unable to load users. Check your connection and try again."
                }
            } finally {
                if (gen == sessionGeneration && generation == _searchGeneration) {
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
        val gen = sessionGeneration
        sessionScope.launch {
            try {
                val success = appRepository.flagMessage(
                    messageId = messageId,
                    reason = null,
                    category = "OTHER"
                )
                if (gen != sessionGeneration) return@launch
                if (success) {
                    showModerationFeedback("Message reported. Thank you.")
                } else {
                    showModerationFeedback("Failed to report message. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (gen == sessionGeneration) {
                    showModerationFeedback("Error reporting message: ${e.message ?: "Please try again."}")
                }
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
        if (!isStreamConnected()) {
            showModerationFeedback("Chat is still connecting — please try again in a moment.")
            return
        }
        val gen = sessionGeneration
        val uid = currentCacheUserKey()
        val draftUid = currentDraftUserKey()
        sessionScope.launch {
            try {
                val ok = StreamBridge.truncateChannel(channelId).await<JsBoolean>().toBoolean()
                if (gen != sessionGeneration) return@launch
                if (ok) {
                    val cachedMsgs = messageCache[channelId].orEmpty()
                    val visibleMsgs = if (_selectedChannelId.value == channelId) _messages.value else emptyList()
                    val clearedMessages = (cachedMsgs + visibleMsgs).distinctBy { it.id }
                    val clearedIds = clearedMessages.map { it.id }.filter { it.isNotBlank() }.toSet()
                    if (draftUid != null) {
                        clearedMessages.forEach { msg ->
                            if (msg.userId == VINO_BOT_ID && msg.id.isNotBlank()) {
                                DraftStorage.remove(vinoGuestsDraftStorageKey(draftUid, msg.id))
                            }
                        }
                    }
                    _vinoClearEpochByChannel[channelId] = (_vinoClearEpochByChannel[channelId] ?: 0L) + 1L
                    _vinoRespondingChannels.update { it - channelId }
                    if (_selectedChannelId.value == channelId) {
                        _vinoReplyRefreshJob?.cancel()
                        _vinoReplyRefreshJob = null
                    }
                    messageCache[channelId] = emptyList()
                    if (uid != null) {
                        LocalCacheStore.removeKey("chat_${uid}:msgs:$channelId")
                    }
                    _pendingVinoCardsByScope.keys.removeAll { it.first == channelId }
                    _pendingVinoActionByScope.keys.removeAll { it.first == channelId }
                    _lastArrivedVinoMessageByScope.keys.removeAll { it.first == channelId }
                    // Scope Vino cleanup strictly to this channel (never wipe other channels!)
                    if (clearedIds.isNotEmpty()) {
                        _vinoCardsByMessageId.update { it - clearedIds }
                        _vinoActionsByMessageId.update { it - clearedIds }
                        _vinoRsvpDraftGuests.update { it - clearedIds }
                    }
                    _lastVinoTopicByChannel.update { it - channelId }
                    if (_selectedChannelId.value == channelId) {
                        _messages.value = emptyList()
                        _pinnedMessages.value = emptyList()
                        _channelSharedMedia.value = emptyList()
                        _unreadDivider.value = null
                        _hasMoreNewerMessages.value = false
                        _replyingTo.value = null
                        _editingMessage.value = null
                        _editingDraftText.value = ""
                        _isSavingEdit.value = false
                        _preEditDraftBackup = null
                        closeThread()
                        clearSmartReplies()
                    }
                } else {
                    showModerationFeedback("Failed to clear chat. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) {
                    showModerationFeedback("Failed to clear chat. Please try again.")
                }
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
        if (!isStreamConnected()) {
            showModerationFeedback("Chat is still connecting — please try again in a moment.")
            return
        }
        val gen = sessionGeneration
        val uid = currentCacheUserKey()
        val prevChannels = _channels.value
        val removedChannel = prevChannels.find { it.id == channelId }
        val removedIndex = prevChannels.indexOfFirst { it.id == channelId }
        val wasSelected = _selectedChannelId.value == channelId
        val prevCached = messageCache[channelId] ?: if (wasSelected) _messages.value else null
        val prevMembers = if (wasSelected) _channelMembers.value else null

        // Optimistic removal
        _channels.update { list -> list.filter { it.id != channelId } }
        if (wasSelected) {
            ++_loadMessagesSeq
            _loadMessagesJob?.cancel()
            _loadMessagesJob = null
            _loadMembersJob?.cancel()
            _loadMembersJob = null
            clearChannelInteractionState(channelId)
            _selectedChannelId.value = null
            _messages.value = emptyList()
            _channelMembers.value = emptyList()
            _isLoadingMessages.value = false
            _messagesLoadError.value = null
        }
        messageCache.remove(channelId)

        fun rollbackHide() {
            if (gen != sessionGeneration) return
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
                if (prevMembers != null) {
                    _channelMembers.value = prevMembers
                }
            }
            showModerationFeedback("Failed to hide conversation. Please try again.")
        }

        sessionScope.launch {
            try {
                val ok = StreamBridge.hideChannel(channelId).await<JsBoolean>().toBoolean()
                if (gen != sessionGeneration) return@launch
                if (ok) {
                    if (uid != null) {
                        LocalCacheStore.removeKey("chat_${uid}:msgs:$channelId")
                        if (_channels.value.isEmpty()) {
                            LocalCacheStore.removeKey("chat_${uid}:channels")
                        }
                    }
                    loadChannelsInternal()
                } else {
                    rollbackHide()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                rollbackHide()
            }
        }
    }

    fun startDirectMessage(userId: String) {
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to start a conversation.")
            return
        }
        if (!isStreamConnected()) {
            showModerationFeedback("Chat is still connecting — please try again in a moment.")
            return
        }
        val gen = sessionGeneration
        sessionScope.launch {
            try {
                val channel = StreamBridge
                    .createDirectChannel(userId).await<JsChatChannel?>()
                if (gen != sessionGeneration) return@launch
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
                } else {
                    showModerationFeedback("Couldn't start conversation. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) {
                    showModerationFeedback("Couldn't start conversation. Please try again.")
                }
            }
        }
    }

    private fun loadMessagesTracked(
        channelId: String,
        forceRefresh: Boolean = false,
    ): Job {
        _loadMessagesJob?.cancel()
        val seq = ++_loadMessagesSeq
        val job = sessionScope.launch {
            loadMessagesInternal(channelId, forceRefresh = forceRefresh, requestSeq = seq)
        }
        _loadMessagesJob = job
        return job
    }

    private fun loadMessages(channelId: String) {
        loadMessagesTracked(channelId, forceRefresh = false)
    }

    /**
     * Suspend version of loadMessages — always executed via [loadMessagesTracked]
     * with a monotonic [requestSeq] so concurrent reconnect/channel-switch loads never race.
     */
    private suspend fun loadMessagesInternal(
        channelId: String,
        forceRefresh: Boolean = false,
        requestSeq: Long = _loadMessagesSeq,
    ) {
        val gen = sessionGeneration
        val uid = currentCacheUserKey()
        if (channelId != _selectedChannelId.value || requestSeq != _loadMessagesSeq) return
        var hasCachedMessages = false
        // 1. Serve from in-memory cache immediately if available
        val inMem = messageCache[channelId]
        if (inMem != null) {
            hasCachedMessages = true
            if (channelId == _selectedChannelId.value &&
                gen == sessionGeneration &&
                requestSeq == _loadMessagesSeq
            ) {
                _messages.value = inMem
                _messagesLoadError.value = null
                _isLoadingMessages.value = false
            }
        } else {
            // 2. Hydrate recent messages from IndexedDB before Stream responds
            if (uid != null) {
                val raw = LocalCacheStore.loadChatJson(uid, "msgs:$channelId")
                if (gen != sessionGeneration || requestSeq != _loadMessagesSeq) return
                val jsArr = raw?.let { jsParseChatMessages(it.toJsString()) }
                if (jsArr != null) {
                    val cachedList = mutableListOf<JsChatMessage>()
                    for (i in 0 until jsArr.length) {
                        jsArr[i]?.let { cachedList.add(it) }
                    }
                    if (cachedList.isNotEmpty() &&
                        channelId == _selectedChannelId.value &&
                        gen == sessionGeneration &&
                        requestSeq == _loadMessagesSeq
                    ) {
                        hasCachedMessages = true
                        messageCache[channelId] = cachedList
                        _messages.value = cachedList
                        _messagesLoadError.value = null
                        _isLoadingMessages.value = false
                    }
                }
            }
        }

        if (!NetworkMonitor.isOnline.value || !isStreamConnected()) {
            if (channelId == _selectedChannelId.value &&
                gen == sessionGeneration &&
                requestSeq == _loadMessagesSeq
            ) {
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
            if (gen != sessionGeneration) return
            val list = mutableListOf<JsChatMessage>()
            for (i in 0 until jsMessages.length) {
                jsMessages[i]?.let { list.add(it) }
            }
            val existing = messageCache[channelId]
                ?: if (channelId == _selectedChannelId.value) _messages.value else emptyList()
            val pendingLocal = existing.filter { local ->
                local.id.startsWith("local-") && list.none { server ->
                    server.userId == local.userId &&
                        server.text == local.text &&
                        server.parentId == local.parentId
                }
            }
            val merged = if (pendingLocal.isEmpty()) list else list + pendingLocal
            // Guard against stale responses after rapid channel switching or newer tracked loads
            if (gen != sessionGeneration ||
                channelId != _selectedChannelId.value ||
                requestSeq != _loadMessagesSeq
            ) return
            messageCache[channelId] = merged
            if (uid != null && list.isNotEmpty()) {
                val serialized = jsStringifyChatArray(jsSliceLast30(jsMessages)).toString()
                if (serialized.isNotBlank()) {
                    LocalCacheStore.saveChatJson(uid, "msgs:$channelId", serialized)
                }
            }
            _hasMoreNewerMessages.value = false
            _messages.value = merged
            merged.forEach { msg ->
                if (msg.userId == VINO_BOT_ID) {
                    hydrateVinoRsvpDraftGuestsIfAbsent(msg.id)
                }
            }
            _messagesLoadError.value = null
            _isLoadingMessages.value = false
            refreshChannelSharedMedia(channelId)

            // Capture unread divider boundary from live channel.state.read BEFORE markRead() runs
            val chSnapshot = resolveChannelSnapshot(channelId)
            val unread = chSnapshot?.unreadCount ?: 0
            if (unread > 0 && _unreadDivider.value == null) {
                computeUnreadDividerForMessages(channelId, merged)?.let {
                    _unreadDivider.value = it
                }
            }

            // Only mark channel as read when live (not mid-history jumped) and unread > 0
            if (unread > 0 && !_hasMoreNewerMessages.value) {
                try {
                    StreamBridge.markRead(channelId).await<JsBoolean>()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    // Ignore silent read receipt errors
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            if (gen == sessionGeneration &&
                channelId == _selectedChannelId.value &&
                requestSeq == _loadMessagesSeq &&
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
            if (gen == sessionGeneration &&
                channelId == _selectedChannelId.value &&
                requestSeq == _loadMessagesSeq
            ) {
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
        if (!isStreamConnected()) {
            connectToChat()
        } else {
            loadMessagesTracked(channelId, forceRefresh = true)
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
        val isJumpedActive = _selectedChannelId.value == channelId && _hasMoreNewerMessages.value
        if (isJumpedActive) {
            val jumpedPrev = _messages.value.find { it.id == messageId }
            if (jumpedPrev != null) {
                _messages.value = _messages.value.map { if (it.id == messageId) transform(it) else it }
                messageCache[channelId]?.let { cached ->
                    if (cached.any { it.id == messageId }) {
                        messageCache[channelId] = cached.map { if (it.id == messageId) transform(it) else it }
                    }
                }
                return jumpedPrev
            }
        }
        val base = messageCache[channelId]
            ?: if (_selectedChannelId.value == channelId) _messages.value else return null
        val prevMessage = base.find { it.id == messageId } ?: return null
        val updated = base.map { if (it.id == messageId) transform(it) else it }
        messageCache[channelId] = updated
        if (_selectedChannelId.value == channelId && !_hasMoreNewerMessages.value) {
            _messages.value = updated
        }
        return prevMessage
    }

    private fun rollbackMessage(
        channelId: String,
        messageId: String,
        prevMessage: JsChatMessage,
    ) {
        if (_selectedChannelId.value == channelId && _hasMoreNewerMessages.value) {
            if (_messages.value.any { it.id == messageId }) {
                _messages.value = _messages.value.map { if (it.id == messageId) prevMessage else it }
            }
            messageCache[channelId]?.let { cached ->
                if (cached.any { it.id == messageId }) {
                    messageCache[channelId] = cached.map { if (it.id == messageId) prevMessage else it }
                }
            }
            return
        }
        val current = messageCache[channelId]
            ?: if (_selectedChannelId.value == channelId) _messages.value else return
        if (current.none { it.id == messageId }) return
        val restored = current.map { if (it.id == messageId) prevMessage else it }
        messageCache[channelId] = restored
        if (_selectedChannelId.value == channelId) {
            _messages.value = restored
        }
    }

    fun sendDroppedFile(file: org.w3c.files.File) {
        sendMessage(text = "", file = file, preserveDraft = true)
    }

    fun sendMessage(
        text: String,
        file: org.w3c.files.File? = null,
        preserveDraft: Boolean = false,
    ) {
        val channelId = _selectedChannelId.value ?: return
        if (text.isBlank() && file == null) return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to send messages.")
            return
        }
        if (!isStreamConnected()) {
            showModerationFeedback("Chat is still connecting — your draft has been preserved.")
            return
        }

        val gen = sessionGeneration
        if (!preserveDraft) {
            stopTyping(channelId) // Immediately stop typing when sending
            typingJob?.cancel()
            typingJob = null
        }

        val replyTarget = if (preserveDraft) null else _replyingTo.value
        if (replyTarget != null) {
            _replyingTo.value = null
        }

        if (!preserveDraft) {
            // Clear hoisted draft/attachment only now that the send is accepted online
            setChannelDraft(channelId, "")
            setChannelPendingFile(channelId, null)
            _channelComposerResetNonce.value += 1
            clearRewriteState()
        }

        fun restoreFailedSend() {
            if (gen != sessionGeneration) return
            if (!preserveDraft && _channelDrafts.value[channelId].isNullOrEmpty() && text.isNotEmpty()) {
                setChannelDraft(channelId, text)
            }
            if (_channelPendingFiles.value[channelId] == null && file != null) {
                setChannelPendingFile(channelId, file)
            }
            if (replyTarget != null &&
                _selectedChannelId.value == channelId &&
                _replyingTo.value == null
            ) {
                _replyingTo.value = replyTarget
            }
            showModerationFeedback(
                if (preserveDraft) "Failed to upload file. Please try again."
                else "Failed to send message. Please try again."
            )
        }

        sessionScope.launch {
            if (file != null) {
                incrementChannelUploadCount(channelId)
            }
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
                    quotedMessageId = (replyTarget?.id ?: "").toJsString(),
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
                if (gen != sessionGeneration) return@launch
                if (newMessage != null) {
                    if (_selectedChannelId.value == channelId) {
                        _unreadDivider.value = null
                    }
                    if (_hasMoreNewerMessages.value && _selectedChannelId.value == channelId) {
                        jumpToLatestMessages()
                    } else {
                        updateChannelMessages(channelId) { current ->
                            val withoutTemp = if (localTempId != null) {
                                current.filterNot { it.id == localTempId || it.id == newMessage.id }
                            } else {
                                current.filterNot { it.id == newMessage.id }
                            }
                            withoutTemp + newMessage
                        }
                        refreshChannelSharedMedia(channelId)
                    }
                    // Trigger Vino if @mentioned, OR if this is a Vino DM (always respond)
                    val isVinoDm = isVinoDmChannel(channelId)
                    if (text.isNotBlank() && (isVinoMention(text) || isVinoDm)) {
                        // Per-channel client-side cooldown: prevent rapid-fire @Vino messages
                        val now = kotlin.time.Clock.System
                            .now().toEpochMilliseconds()
                        val lastSent = _lastVinoSentAtByChannel[channelId] ?: 0L
                        if (now - lastSent < 3_000L) {
                            showModerationFeedback(
                                "Give Vino a moment to think... 🍷"
                            )
                            return@launch
                        }
                        _lastVinoSentAtByChannel[channelId] = now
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
                    // Rollback failed optimistic send & restore user's draft
                    if (localTempId != null) {
                        updateChannelMessages(channelId) { it.filterNot { m -> m.id == localTempId } }
                    }
                    restoreFailedSend()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) {
                    if (localTempId != null) {
                        updateChannelMessages(channelId) { it.filterNot { m -> m.id == localTempId } }
                    }
                    restoreFailedSend()
                }
            } finally {
                if (file != null && gen == sessionGeneration) {
                    decrementChannelUploadCount(channelId)
                }
            }
        }
    }

    fun setReplyingTo(message: JsChatMessage?) {
        _replyingTo.value = message
    }

    /**
     * Alias-aware reaction toggle matching Android & iOS wire parity.
     * Resolves an emoji or key to its canonical send key, then checks if `ownReactions`
     * already contains that key OR any alias resolving to the same glyph (e.g. legacy
     * `"wine_glass"` when toggling `"wine"`). Deletes the existing key instead of stacking.
     */
    fun toggleReaction(messageId: String, emojiOrType: String) {
        val channelId = _selectedChannelId.value ?: return
        val msg = _messages.value.find { it.id == messageId }
            ?: _threadReplies.value.find { it.id == messageId }
            ?: _threadParentMessage.value?.takeIf { it.id == messageId }
            ?: return
        if (msg.isDeleted || msg.id.startsWith("local-")) return

        val canonicalKey = WdwReactionCodec.resolveCanonicalSendKey(emojiOrType)
            ?: emojiOrType.trim().takeIf { it.isNotEmpty() && it.length <= WdwReactionCodec.MAX_REACTION_KEY_LENGTH }
            ?: return

        val ownFromField = parseOwnReactionsJson(msg.ownReactions.orEmpty())
        val ownFromSummary = WdwReactionCodec.parseReactionsJson(msg.reactions)
            .filter { it.own }
            .map { it.type }
        val allOwn = ownFromField + ownFromSummary

        val existingToRemove = WdwReactionCodec.matchingOwnReactionType(canonicalKey, allOwn)
        if (existingToRemove != null) {
            removeReaction(messageId, existingToRemove)
        } else {
            addReaction(messageId, canonicalKey)
        }
    }

    private fun updateThreadReplyInPlace(
        messageId: String,
        transform: (JsChatMessage) -> JsChatMessage,
    ) {
        val current = _threadReplies.value
        if (current.any { it.id == messageId }) {
            _threadReplies.value = current.map { if (it.id == messageId) transform(it) else it }
        }
        val parent = _threadParentMessage.value
        if (parent != null && parent.id == messageId) {
            _threadParentMessage.value = transform(parent)
        }
    }

    fun addReaction(messageId: String, reactionType: String) {
        val channelId = _selectedChannelId.value ?: return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to react to messages.")
            return
        }
        if (!isStreamConnected()) {
            showModerationFeedback("Chat is still connecting — please try again in a moment.")
            return
        }
        val gen = sessionGeneration
        val applyAdd: (JsChatMessage) -> JsChatMessage = { msg ->
            val nextJson = jsToggleReactionJson(msg.reactions.toJsString(), reactionType.toJsString(), true)
            val nextOwn = jsToggleOwnReactionsJson(msg.ownReactions.orEmpty().toJsString(), reactionType.toJsString(), true)
            jsCloneMessageWithReactions(msg, nextJson, nextOwn)
        }
        val applyRevert: (JsChatMessage) -> JsChatMessage = { msg ->
            val revertedJson = jsToggleReactionJson(msg.reactions.toJsString(), reactionType.toJsString(), false)
            val revertedOwn = jsToggleOwnReactionsJson(msg.ownReactions.orEmpty().toJsString(), reactionType.toJsString(), false)
            jsCloneMessageWithReactions(msg, revertedJson, revertedOwn)
        }
        val prevMessage = applyOptimisticMessageTransform(channelId, messageId, applyAdd)
        updateThreadReplyInPlace(messageId, applyAdd)
        fun rollbackReaction() {
            if (gen != sessionGeneration) return
            if (prevMessage != null) applyOptimisticMessageTransform(channelId, messageId, applyRevert)
            updateThreadReplyInPlace(messageId, applyRevert)
        }
        sessionScope.launch {
            try {
                val ok = StreamBridge.addReaction(channelId, messageId, reactionType)
                    .await<JsBoolean>().toBoolean()
                if (gen != sessionGeneration) return@launch
                if (!ok) {
                    rollbackReaction()
                    showModerationFeedback("Failed to add reaction. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) {
                    rollbackReaction()
                    showModerationFeedback("Failed to add reaction. Please try again.")
                }
            }
        }
    }

    fun removeReaction(messageId: String, reactionType: String) {
        val channelId = _selectedChannelId.value ?: return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to update reactions.")
            return
        }
        if (!isStreamConnected()) {
            showModerationFeedback("Chat is still connecting — please try again in a moment.")
            return
        }
        val gen = sessionGeneration
        val applyRemove: (JsChatMessage) -> JsChatMessage = { msg ->
            val nextJson = jsToggleReactionJson(msg.reactions.toJsString(), reactionType.toJsString(), false)
            val nextOwn = jsToggleOwnReactionsJson(msg.ownReactions.orEmpty().toJsString(), reactionType.toJsString(), false)
            jsCloneMessageWithReactions(msg, nextJson, nextOwn)
        }
        val applyRevert: (JsChatMessage) -> JsChatMessage = { msg ->
            val revertedJson = jsToggleReactionJson(msg.reactions.toJsString(), reactionType.toJsString(), true)
            val revertedOwn = jsToggleOwnReactionsJson(msg.ownReactions.orEmpty().toJsString(), reactionType.toJsString(), true)
            jsCloneMessageWithReactions(msg, revertedJson, revertedOwn)
        }
        val prevMessage = applyOptimisticMessageTransform(channelId, messageId, applyRemove)
        updateThreadReplyInPlace(messageId, applyRemove)
        fun rollbackReaction() {
            if (gen != sessionGeneration) return
            if (prevMessage != null) applyOptimisticMessageTransform(channelId, messageId, applyRevert)
            updateThreadReplyInPlace(messageId, applyRevert)
        }
        sessionScope.launch {
            try {
                val ok = StreamBridge.removeReaction(channelId, messageId, reactionType)
                    .await<JsBoolean>().toBoolean()
                if (gen != sessionGeneration) return@launch
                if (!ok) {
                    rollbackReaction()
                    showModerationFeedback("Failed to remove reaction. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) {
                    rollbackReaction()
                    showModerationFeedback("Failed to remove reaction. Please try again.")
                }
            }
        }
    }

    fun deleteMessage(messageId: String) {
        val channelId = _selectedChannelId.value ?: return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to delete messages.")
            return
        }
        if (!isStreamConnected()) {
            showModerationFeedback("Chat is still connecting — please try again in a moment.")
            return
        }
        val gen = sessionGeneration
        val prevMessage = applyOptimisticMessageTransform(channelId, messageId) { msg ->
            jsCloneMessageAsDeleted(msg)
        }
        sessionScope.launch {
            try {
                val ok = StreamBridge.deleteMessage(messageId).await<JsBoolean>().toBoolean()
                if (gen != sessionGeneration) return@launch
                if (!ok) {
                    if (prevMessage != null) rollbackMessage(channelId, messageId, prevMessage)
                    showModerationFeedback("Failed to delete message. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) {
                    if (prevMessage != null) rollbackMessage(channelId, messageId, prevMessage)
                    showModerationFeedback("Failed to delete message. Please try again.")
                }
            }
        }
    }

    fun pinMessage(messageId: String) {
        val channelId = _selectedChannelId.value ?: return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to pin messages.")
            return
        }
        if (!isStreamConnected()) {
            showModerationFeedback("Chat is still connecting — please try again in a moment.")
            return
        }
        val gen = sessionGeneration
        val prevMessage = applyOptimisticMessageTransform(channelId, messageId) { msg ->
            jsCloneMessageWithPinned(msg, true)
        }
        fun rollbackPin() {
            if (gen != sessionGeneration || prevMessage == null) return
            applyOptimisticMessageTransform(channelId, messageId) { msg ->
                jsCloneMessageWithPinned(msg, false)
            }
        }
        sessionScope.launch {
            try {
                val ok = StreamBridge.pinMessage(messageId).await<JsBoolean>().toBoolean()
                if (gen != sessionGeneration) return@launch
                if (!ok) {
                    rollbackPin()
                    showModerationFeedback("Failed to pin message. Please try again.")
                } else if (_selectedChannelId.value == channelId) {
                    loadPinnedMessages(channelId)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) {
                    rollbackPin()
                    showModerationFeedback("Failed to pin message. Please try again.")
                }
            }
        }
    }

    fun unpinMessage(messageId: String) {
        val channelId = _selectedChannelId.value ?: return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to unpin messages.")
            return
        }
        if (!isStreamConnected()) {
            showModerationFeedback("Chat is still connecting — please try again in a moment.")
            return
        }
        val gen = sessionGeneration
        val prevMessage = applyOptimisticMessageTransform(channelId, messageId) { msg ->
            jsCloneMessageWithPinned(msg, false)
        }
        fun rollbackUnpin() {
            if (gen != sessionGeneration || prevMessage == null) return
            applyOptimisticMessageTransform(channelId, messageId) { msg ->
                jsCloneMessageWithPinned(msg, true)
            }
        }
        sessionScope.launch {
            try {
                val ok = StreamBridge.unpinMessage(messageId).await<JsBoolean>().toBoolean()
                if (gen != sessionGeneration) return@launch
                if (!ok) {
                    rollbackUnpin()
                    showModerationFeedback("Failed to unpin message. Please try again.")
                } else if (_selectedChannelId.value == channelId) {
                    loadPinnedMessages(channelId)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) {
                    rollbackUnpin()
                    showModerationFeedback("Failed to unpin message. Please try again.")
                }
            }
        }
    }

    fun setEditingMessage(message: JsChatMessage?) {
        if (_isSavingEdit.value) return
        val chId = _selectedChannelId.value
        if (message != null && _editingMessage.value == null && chId != null) {
            // Preserve pre-edit composer draft so cancelling restores it
            val currentDraft = _channelDrafts.value[chId].orEmpty()
            _preEditDraftBackup = if (currentDraft.isNotEmpty()) chId to currentDraft else null
        } else if (message == null) {
            _preEditDraftBackup = null
        }
        _editingMessage.value = message
        _editingDraftText.value = message?.text.orEmpty()
        // Clear reply & AI rewrite state when entering edit mode so undo never overwrites edit text
        if (message != null) {
            _replyingTo.value = null
            clearRewriteState()
        }
    }

    fun cancelEditing() {
        if (_isSavingEdit.value) return
        _editingMessage.value = null
        _editingDraftText.value = ""
        val backup = _preEditDraftBackup
        _preEditDraftBackup = null
        if (backup != null && backup.first == _selectedChannelId.value) {
            setChannelDraft(backup.first, backup.second)
        }
    }

    /**
     * `↑` (ArrowUp) on empty composer: enters Quick-Edit for the user's most recent
     * editable text message, respecting all mobile safety guards.
     */
    fun startQuickEditLastOwnMessage(): Boolean {
        val channelId = _selectedChannelId.value ?: return false
        if (_editingMessage.value != null || _isSavingEdit.value) return false
        if (_isRecordingVoice.value || _isSendingVoiceNote.value || _replyingTo.value != null) return false
        if (_channelPendingFiles.value[channelId] != null) return false
        if (!_channelDrafts.value[channelId].isNullOrEmpty()) return false
        val caps = selectedChannelCapabilities.value
        if (caps.isNotEmpty() && "update-own-message" !in caps) return false
        val myUid = _streamToken.value?.userId ?: _effectiveCurrentUserId.value ?: return false
        val candidate = _messages.value.lastOrNull { msg ->
            msg.userId == myUid &&
                !msg.isDeleted &&
                msg.isSystem != true &&
                !msg.id.startsWith("local-") &&
                msg.pollId.isNullOrBlank() &&
                msg.poll.isNullOrBlank() &&
                msg.text.isNotBlank()
        } ?: return false
        setEditingMessage(candidate)
        return true
    }

    fun editMessage(messageId: String, newText: String) {
        val channelId = _selectedChannelId.value ?: return
        val trimmed = newText.trim()
        if (trimmed.isEmpty()) return
        if (_isSavingEdit.value) return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to edit messages.")
            return
        }
        if (!isStreamConnected()) {
            showModerationFeedback("Chat is still connecting — please try again in a moment.")
            return
        }
        val gen = sessionGeneration
        val seq = ++_editSaveSeq
        val prevMessage = applyOptimisticMessageTransform(channelId, messageId) { msg ->
            jsCloneMessageWithText(msg, trimmed.toJsString())
        }
        val prevThreadText = _threadReplies.value.find { it.id == messageId }?.text
            ?: _threadParentMessage.value?.takeIf { it.id == messageId }?.text
        updateThreadReplyInPlace(messageId) { msg ->
            jsCloneMessageWithText(msg, trimmed.toJsString())
        }
        // Keep edit mode active & lock Cancel until updateMessage settles
        _isSavingEdit.value = true

        fun rollbackEdit() {
            if (gen != sessionGeneration) return
            if (prevMessage != null) {
                applyOptimisticMessageTransform(channelId, messageId) { msg ->
                    jsCloneMessageWithText(msg, prevMessage.text.toJsString())
                }
            }
            if (prevThreadText != null) {
                updateThreadReplyInPlace(messageId) { msg ->
                    jsCloneMessageWithText(msg, prevThreadText.toJsString())
                }
            }
            showModerationFeedback("Failed to edit message. Please try again.")
        }

        sessionScope.launch {
            try {
                val ok = StreamBridge.editMessage(channelId, messageId, trimmed)
                    .await<JsBoolean>().toBoolean()
                if (gen != sessionGeneration) return@launch
                if (ok) {
                    if (_selectedChannelId.value == channelId && _editingMessage.value?.id == messageId) {
                        _editingMessage.value = null
                        _editingDraftText.value = ""
                        val backup = _preEditDraftBackup
                        _preEditDraftBackup = null
                        if (backup != null && backup.first == channelId) {
                            setChannelDraft(backup.first, backup.second)
                        }
                    }
                } else {
                    rollbackEdit()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                rollbackEdit()
            } finally {
                if (gen == sessionGeneration && seq == _editSaveSeq) {
                    _isSavingEdit.value = false
                }
            }
        }
    }

    fun sendGiphyMessage(gifUrl: String, gifTitle: String, parentId: String? = null) {
        val channelId = _selectedChannelId.value ?: return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to send GIFs.")
            return
        }
        if (!isStreamConnected()) {
            showModerationFeedback("Chat is still connecting — please try again in a moment.")
            return
        }
        val gen = sessionGeneration

        sessionScope.launch {
            try {
                val newMessage = StreamBridge.sendGiphyMessage(channelId, gifUrl, gifTitle, parentId)
                    .await<JsChatMessage?>()
                if (gen != sessionGeneration) return@launch
                if (newMessage != null) {
                    if (parentId != null) {
                        if (_selectedChannelId.value == channelId &&
                            _threadParentMessage.value?.id == parentId
                        ) {
                            val replies = StreamBridge.getThreadReplies(channelId, parentId)
                                .await<JsArray<JsChatMessage>>()
                            if (gen == sessionGeneration &&
                                _selectedChannelId.value == channelId &&
                                _threadParentMessage.value?.id == parentId
                            ) {
                                _threadReplies.value = (0 until replies.length).mapNotNull { replies[it] }
                            }
                        }
                        if (_selectedChannelId.value == channelId) {
                            loadMessages(channelId)
                        }
                        // Blank-text guard: never auto-invoke Vino for attachment-only GIFs
                    } else {
                        if (_selectedChannelId.value == channelId) {
                            _unreadDivider.value = null
                        }
                        if (_hasMoreNewerMessages.value && _selectedChannelId.value == channelId) {
                            jumpToLatestMessages()
                        } else {
                            updateChannelMessages(channelId) { current ->
                                current.filterNot { it.id == newMessage.id } + newMessage
                            }
                            refreshChannelSharedMedia(channelId)
                        }
                    }
                } else {
                    showModerationFeedback("Failed to send GIF. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) {
                    showModerationFeedback("Failed to send GIF. Please try again.")
                }
            }
        }
    }

    fun forwardMessage(messageText: String, targetChannelId: String) {
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to forward messages.")
            return
        }
        if (!isStreamConnected()) {
            showModerationFeedback("Chat is still connecting — please try again in a moment.")
            return
        }
        val gen = sessionGeneration
        sessionScope.launch {
            try {
                val forwardedText = "↪️ Forwarded:\n$messageText"
                val sent = StreamBridge.sendMessage(targetChannelId, forwardedText)
                    .await<JsChatMessage?>()
                if (gen != sessionGeneration) return@launch
                if (sent != null) {
                    updateChannelMessages(targetChannelId) { current ->
                        current.filterNot { it.id == sent.id } + sent
                    }
                    showModerationFeedback("Message forwarded.")
                } else {
                    showModerationFeedback("Failed to forward message. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) {
                    showModerationFeedback("Failed to forward message. Please try again.")
                }
            }
        }
    }

    fun notifyTyping() {
        val channelId = _selectedChannelId.value ?: return
        if (!isStreamConnected()) return
        // Only send typing.start if the timer was not already running
        if (typingJob?.isActive != true) {
            startTyping(channelId)
        }
        // Always reset the 3-second stop timer targeting this specific channel
        typingJob?.cancel()
        typingJob = sessionScope.launch {
            kotlinx.coroutines.delay(3000)
            stopTyping(channelId)
        }
    }

    private fun startTyping(channelId: String = _selectedChannelId.value ?: "") {
        if (channelId.isBlank() || !isStreamConnected()) return
        sessionScope.launch {
            try {
                StreamBridge.startTyping(channelId).await<JsBoolean>()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Ignore silent typing errors
            }
        }
    }

    fun stopTyping(channelId: String? = _selectedChannelId.value) {
        val targetChannelId = channelId?.takeIf { it.isNotBlank() } ?: return
        if (!isStreamConnected()) return
        sessionScope.launch {
            try {
                StreamBridge.stopTyping(targetChannelId).await<JsBoolean>()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Ignore silent typing errors
            }
        }
    }

    fun openThread(parentMessage: JsChatMessage) {
        val switchingParent = _threadParentMessage.value?.id != parentMessage.id
        if (switchingParent) {
            _threadRefreshJob?.cancel()
            _threadRefreshJob = null
            clearThreadSmartReplies()
            clearRewriteState()
            _threadEmojiPickerOpen.value = false
            _threadGifPanelOpen.value = false
            _threadLightboxUrl.value = null
        }
        _threadParentMessage.value = parentMessage
        hydrateThreadDraftIfAbsent(parentMessage.id)
        _threadReplies.value = emptyList()
        _threadLoadError.value = null
        val channelId = _selectedChannelId.value ?: return
        loadThreadReplies(channelId, parentMessage.id)
    }

    private fun loadThreadReplies(channelId: String, parentId: String) {
        if (_selectedChannelId.value != channelId || _threadParentMessage.value?.id != parentId) {
            return
        }
        _loadThreadJob?.cancel()
        _threadLoadError.value = null
        if (!NetworkMonitor.isOnline.value || !isStreamConnected()) {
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
        val gen = sessionGeneration
        _loadThreadJob = sessionScope.launch {
            _isLoadingThread.value = true
            try {
                val replies = StreamBridge.getThreadReplies(channelId, parentId)
                    .await<JsArray<JsChatMessage>>()
                if (gen != sessionGeneration ||
                    _selectedChannelId.value != channelId ||
                    _threadParentMessage.value?.id != parentId
                ) {
                    return@launch
                }
                _threadReplies.value = (0 until replies.length).mapNotNull { replies[it] }
                _threadLoadError.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration &&
                    _selectedChannelId.value == channelId &&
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
                if (gen == sessionGeneration &&
                    _selectedChannelId.value == channelId &&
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
        if (!isStreamConnected()) {
            _isLoadingThread.value = true
            connectToChat()
        } else {
            loadThreadReplies(channelId, parent.id)
        }
    }

    fun closeThread() {
        _loadThreadJob?.cancel()
        _loadThreadJob = null
        _threadRefreshJob?.cancel()
        _threadRefreshJob = null
        clearThreadSmartReplies()
        clearRewriteState()
        _threadParentMessage.value = null
        _threadReplies.value = emptyList()
        _isLoadingThread.value = false
        _threadLoadError.value = null
        _threadEmojiPickerOpen.value = false
        _threadGifPanelOpen.value = false
        _threadLightboxUrl.value = null
    }

    fun sendThreadReply(text: String, file: org.w3c.files.File? = null) {
        val channelId = _selectedChannelId.value ?: return
        val parentSnapshot = _threadParentMessage.value ?: return
        val parentId = parentSnapshot.id
        if (text.isBlank() && file == null) return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to send replies.")
            return
        }
        if (!isStreamConnected()) {
            showModerationFeedback("Chat is still connecting — your reply draft has been preserved.")
            return
        }
        val gen = sessionGeneration
        // Snapshot thread context before awaiting network so closing/switching threads never drops Vino follow-up
        val wasParentVino = parentSnapshot.userId == VINO_BOT_ID
        val wasLastReplyVino = _threadReplies.value.lastOrNull()?.userId == VINO_BOT_ID

        setThreadDraft(parentId, "")
        setThreadPendingFile(parentId, null)
        _threadComposerResetNonce.value += 1
        clearRewriteState()

        fun restoreFailedReply() {
            if (gen != sessionGeneration) return
            if (_threadDrafts.value[parentId].isNullOrEmpty() && text.isNotEmpty()) {
                setThreadDraft(parentId, text)
            }
            if (_threadPendingFiles.value[parentId] == null && file != null) {
                setThreadPendingFile(parentId, file)
            }
            showModerationFeedback("Failed to send reply. Please try again.")
        }

        sessionScope.launch {
            if (file != null) {
                incrementThreadUploadCount(parentId)
            }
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
                if (gen != sessionGeneration) return@launch

                if (newMessage != null) {
                    if (text.isNotBlank() && (isVinoMention(text) || wasParentVino || wasLastReplyVino)) {
                        val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
                        val lastSent = _lastVinoSentAtByChannel[channelId] ?: 0L
                        if (now - lastSent < 3_000L) {
                            showModerationFeedback("Give Vino a moment to think... 🍷")
                        } else {
                            _lastVinoSentAtByChannel[channelId] = now
                            val channelCid = _channels.value
                                .find { it.id == channelId }?.cid ?: "messaging:$channelId"
                            chatWithVino(text, parentId, channelCid)
                        }
                    }

                    // Reload thread replies if still viewing this thread
                    if (_selectedChannelId.value == channelId &&
                        _threadParentMessage.value?.id == parentId
                    ) {
                        val replies = StreamBridge.getThreadReplies(channelId, parentId)
                            .await<JsArray<JsChatMessage>>()
                        if (gen == sessionGeneration &&
                            _selectedChannelId.value == channelId &&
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
                    restoreFailedReply()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                restoreFailedReply()
            } finally {
                if (file != null && gen == sessionGeneration) {
                    decrementThreadUploadCount(parentId)
                }
            }
        }
    }

    private fun handleNewMessageEvent(event: net.winedownwednesday.web.JsChatEvent) {
        val currentUserId = _streamToken.value?.userId ?: return
        val gen = sessionGeneration
        val type = event.type

        when (type) {
            "connection.recovered" -> {
                sessionScope.launch {
                    loadChannelsInternal()
                    if (gen != sessionGeneration) return@launch
                    val chId = _selectedChannelId.value
                    if (chId != null) {
                        loadMessagesTracked(chId, forceRefresh = true)
                        val parentId = _threadParentMessage.value?.id
                        if (parentId != null) {
                            loadThreadReplies(chId, parentId)
                        }
                    }
                }
            }
            "channel.truncated" -> {
                val truncatedId = event.channelId
                val uid = currentCacheUserKey()
                if (truncatedId.isNotBlank()) {
                    messageCache.remove(truncatedId)
                }
                sessionScope.launch {
                    if (truncatedId.isNotBlank() && uid != null) {
                        LocalCacheStore.removeKey("chat_${uid}:msgs:$truncatedId")
                    }
                    loadChannelsInternal()
                    if (gen != sessionGeneration) return@launch
                    val activeId = _selectedChannelId.value
                    if (activeId != null && (truncatedId.isBlank() || truncatedId == activeId)) {
                        loadMessagesTracked(activeId, forceRefresh = true)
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
                // Refresh channel list & read-receipt states without hammering messages
                throttledRefresh(refreshMessages = false)
            }
            "channel.updated", "notification.channel_mutes_updated" -> {
                throttledRefresh(refreshMessages = false)
            }
            "user.presence.changed" -> {
                throttledRefresh(refreshMessages = false)
                _selectedChannelId.value?.let { chId ->
                    if (_isChannelInfoOpen.value) {
                        refreshChannelMembers(chId, forceRefresh = false)
                    }
                }
            }
            "connection.offline", "connection.online", "connection.error" -> {
                // Connection state transitions handled by NetworkMonitor / connection.recovered
            }
            "poll.vote_casted", "poll.vote_changed", "poll.vote_removed", "poll.updated", "poll.closed" -> {
                val pollId = event.pollId?.takeIf { it.isNotBlank() }
                if (pollId != null) {
                    refreshPollById(pollId)
                }
            }
            else -> {
                // Refresh pinned banner ONLY when a message was deleted or pin state changed
                val activeId = _selectedChannelId.value
                if (activeId != null &&
                    (event.channelId.isBlank() || event.channelId == activeId) &&
                    (type == "message.deleted" || event.pinnedChanged == true)
                ) {
                    loadPinnedMessages(activeId)
                }
                // For message/reaction events, reload channels and live messages (skip overwriting mid-history jumped window)
                val shouldRefreshMessages = !_hasMoreNewerMessages.value
                throttledRefresh(refreshMessages = shouldRefreshMessages)
                val isThreadEvent = event.parentId?.isNotEmpty() == true
                // Trigger smart replies for incoming messages from others
                if (type == "message.new" &&
                    event.userId != currentUserId &&
                    event.channelId == _selectedChannelId.value
                ) {
                    // Vino replies bypass the throttle — refresh immediately and attach any pending payload
                    if (event.userId == VINO_BOT_ID) {
                        val eventChannelId = event.channelId
                        val eventParentId = event.parentId?.takeIf { it.isNotBlank() }
                        val eventScopeKey = vinoScopeKey(eventChannelId, eventParentId)
                        _vinoReplyRefreshJob?.cancel()
                        _vinoReplyRefreshJob = sessionScope.launch {
                            if (gen != sessionGeneration ||
                                _selectedChannelId.value != eventChannelId
                            ) return@launch
                            val vinoMsg: JsChatMessage? = if (eventParentId != null &&
                                _threadParentMessage.value?.id == eventParentId &&
                                isStreamConnected()
                            ) {
                                try {
                                    val replies = StreamBridge
                                        .getThreadReplies(eventChannelId, eventParentId)
                                        .await<JsArray<JsChatMessage>>()
                                    if (gen == sessionGeneration &&
                                        _selectedChannelId.value == eventChannelId &&
                                        _threadParentMessage.value?.id == eventParentId
                                    ) {
                                        val list = (0 until replies.length).mapNotNull { replies[it] }
                                        _threadReplies.value = list
                                        list.lastOrNull { it.userId == VINO_BOT_ID }
                                    } else null
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Throwable) {
                                    null
                                }
                            } else if (!_hasMoreNewerMessages.value) {
                                // Await tracked server query before flushing Vino cards/actions
                                loadMessagesTracked(eventChannelId, forceRefresh = true).join()
                                if (gen != sessionGeneration ||
                                    _selectedChannelId.value != eventChannelId
                                ) return@launch
                                _messages.value.lastOrNull { msg ->
                                    msg.userId == VINO_BOT_ID && (
                                        if (eventParentId != null) msg.parentId == eventParentId
                                        else msg.parentId.isBlank()
                                    )
                                }
                            } else null
                            if (gen != sessionGeneration ||
                                _selectedChannelId.value != eventChannelId
                            ) return@launch
                            if (vinoMsg != null && vinoMsg.id.isNotBlank()) {
                                val nowMs = kotlin.time.Clock.System.now().toEpochMilliseconds()
                                _lastArrivedVinoMessageByScope[eventScopeKey] = vinoMsg.id to nowMs
                                val pendingCards = _pendingVinoCardsByScope.remove(eventScopeKey).orEmpty()
                                val pendingAction = _pendingVinoActionByScope.remove(eventScopeKey)
                                if (pendingCards.isNotEmpty() || pendingAction != null) {
                                    attachVinoPayloadToMessage(vinoMsg.id, pendingCards, pendingAction)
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
        val gen = sessionGeneration

        // Always refresh thread replies on a dedicated job — never throttled, guarded by channel & parentId
        if (refreshMessages && _threadParentMessage.value != null && isStreamConnected()) {
            val targetChannelId = _selectedChannelId.value
            val targetParentId = _threadParentMessage.value?.id
            if (targetChannelId != null && targetParentId != null) {
                _threadRefreshJob?.cancel()
                _threadRefreshJob = sessionScope.launch {
                    try {
                        val replies = StreamBridge.getThreadReplies(targetChannelId, targetParentId)
                            .await<JsArray<JsChatMessage>>()
                        if (gen == sessionGeneration &&
                            _selectedChannelId.value == targetChannelId &&
                            _threadParentMessage.value?.id == targetParentId
                        ) {
                            _threadReplies.value = (0 until replies.length).mapNotNull { replies[it] }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {}
                }
            }
        }

        // Main channel refresh — leading + trailing-edge throttle so incoming
        // messages within the 3s window are flushed instead of silently dropped.
        if (withinThrottle) {
            _pendingRefreshMessages = _pendingRefreshMessages || refreshMessages
            if (_pendingRefreshJob?.isActive != true) {
                val remainingMs = (REFRESH_THROTTLE_MS - elapsed).coerceAtLeast(50L)
                _pendingRefreshJob = sessionScope.launch {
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
        _refreshJob = sessionScope.launch {
            loadChannelsInternal()
            if (refreshMessages && !_hasMoreNewerMessages.value) {
                _selectedChannelId.value?.let { loadMessages(it) }
            }
        }
    }

    private fun resetLocalState() {
        val draftUid = currentDraftUserKey()
        sessionGeneration++
        resetSessionScope()
        _chatConnectionRequested = false
        _connectJob = null
        ++_loadMessagesSeq
        _loadMessagesJob = null
        _loadThreadJob = null
        _loadMembersJob = null
        ++_blockedProfilesSeq
        _blockedProfilesJob = null
        ++_searchGeneration
        _searchUsersJob = null
        _allUsersCache = null
        _refreshJob = null
        _pendingRefreshJob = null
        _pendingRefreshMessages = false
        _threadRefreshJob = null
        _vinoReplyRefreshJob = null
        _summarizeJob = null
        _rewriteJob = null
        _translateJobs.clear()
        _pinnedLoadJob = null
        _crossSearchJob = null
        ++_crossSearchSeq
        _highlightClearJob = null
        _jumpJob = null
        _voiceRecordJob = null
        _isStartingVoiceRecording = false
        _pollRefreshJobs.values.forEach { it.cancel() }
        _pollRefreshJobs.clear()
        _pollSeqById.clear()
        _moderationToastJob = null
        typingJob = null
        stopAllVoiceAudio()
        if (isStreamBridgeReady()) {
            try { StreamBridge.onAudioStateChange(null) } catch (_: Throwable) {}
        }
        _audioPlaybackState.value = VoiceAudioPlaybackState()
        cancelVoiceRecording()
        _streamToken.value = null
        _effectiveCurrentUserId.value = null
        _channels.value = emptyList()
        _isLoadingChannels.value = false
        _channelMembers.value = emptyList()
        _searchResults.value = emptyList()
        _isSearchingUsers.value = false
        _userSearchError.value = null
        _selectedChannelId.value = null
        _pendingChannelId.value = null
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
        _channelDrafts.value = emptyMap()
        _channelPendingFiles.value = emptyMap()
        _editingDraftText.value = ""
        _threadDrafts.value = emptyMap()
        _threadPendingFiles.value = emptyMap()
        _uploadingFileChannelCounts.value = emptyMap()
        _uploadingThreadIdCounts.value = emptyMap()
        _channelComposerResetNonce.value += 1
        _threadComposerResetNonce.value += 1
        _threadEmojiPickerOpen.value = false
        _threadGifPanelOpen.value = false
        _threadLightboxUrl.value = null
        _blockedExpanded.value = false
        _unblockTarget.value = null
        _deleteConfirmChannelId.value = null
        _forwardingMessage.value = null
        _lightboxImageUrl.value = null
        _showClearConfirm.value = false
        _isChannelInfoOpen.value = false
        _channelInfoInitialTab.value = 0
        _pinnedMessages.value = emptyList()
        _channelSharedMedia.value = emptyList()
        _isMuteUpdating.value = false
        _isHydratingCatalog.value = false
        _isShareCardPickerOpen.value = false
        _shareCardInThread.value = false
        _isCreatePollOpen.value = false
        _createPollInThread.value = false
        _isCreatingPoll.value = false
        _createPollError.value = null
        _busyPollIds.value = emptySet()
        _isRecordingVoice.value = false
        _recordingInThread.value = false
        _recordingIsIosCompatible.value = true
        _recordingElapsedMs.value = 0L
        _recordingLiveSamples.value = emptyList()
        _isSendingVoiceNote.value = false
        _lightboxPhotos.value = null
        _sidebarSearchMode.value = 0
        _crossChannelSearchQuery.value = ""
        _messageSearchHits.value = emptyList()
        _isSearchingMessages.value = false
        _messageSearchError.value = null
        _hasMoreNewerMessages.value = false
        _highlightedMessageId.value = null
        _jumpScrollTargetMessageId.value = null
        _unreadDivider.value = null
        _isSavingEdit.value = false
        _preEditDraftBackup = null
        _showQuickSwitcher.value = false
        _isGifPanelOpen.value = false
        _isInputEmojiPickerOpen.value = false
        _gifSearchQuery.value = ""
        _gifResults.value = emptyList()
        _profilePopoverTarget.value = null
        _showNewChatDialog.value = false
        _newChatSearchQuery.value = ""
        _showSettingsDialog.value = false
        _reportCategory.value = "OTHER"
        _reportReason.value = ""
        _reportError.value = null
        _channelScrollPositions.clear()
        _threadScrollPositions.clear()
        _replyingTo.value = null
        _editingMessage.value = null
        _threadParentMessage.value = null
        _threadReplies.value = emptyList()
        _typingUsers.value = emptyList()
        _channelSearchQuery.value = ""
        _messageSearchQuery.value = ""
        _isMessageSearchOpen.value = false
        _moderationLoading.value = false
        _moderationMessage.value = null
        _profileIncompleteError.value = null
        _vinoRsvpProfileIncompleteMessage.value = null
        _reportDialogTarget.value = null
        _vinoRespondingChannels.value = emptyMap()
        _vinoClearEpochByChannel.clear()
        _lastVinoSentAtByChannel.clear()
        _vinoRsvpLoading.value = emptySet()
        _vinoRsvpDraftGuests.value = emptyMap()
        _pendingVinoCardsByScope.clear()
        _pendingVinoActionByScope.clear()
        _lastArrivedVinoMessageByScope.clear()
        clearSmartReplies()
        clearThreadSmartReplies()
        clearAllTranslations()
        dismissCatchUp()
        clearRewriteState()
        clearVinoCards()
        WdwEmojiCatalog.clearRecents(draftUid)
        if (draftUid != null) {
            DraftStorage.clearPrefix("user:$draftUid:chat_")
            DraftStorage.clearPrefix("user:$draftUid:vino_guests:")
        }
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
        val gen = sessionGeneration
        _moderationToastJob?.cancel()
        _moderationToastJob = sessionScope.launch {
            kotlinx.coroutines.delay(3000)
            if (gen == sessionGeneration && _moderationMessage.value == msg) {
                _moderationMessage.value = null
            }
        }
    }

    // Report dialog state — stored in ViewModel so it survives layout changes
    data class ReportTarget(val userName: String, val userId: String)

    private val _reportDialogTarget = MutableStateFlow<ReportTarget?>(null)
    val reportDialogTarget = _reportDialogTarget.asStateFlow()

    fun openReportDialog(userName: String, userId: String) {
        _reportCategory.value = "OTHER"
        _reportReason.value = ""
        _reportError.value = null
        _reportDialogTarget.value = ReportTarget(userName, userId)
    }

    fun dismissReportDialog() {
        _reportDialogTarget.value = null
        _reportCategory.value = "OTHER"
        _reportReason.value = ""
        _reportError.value = null
    }

    fun dismissReportDialogIfTarget(userId: String) {
        if (_reportDialogTarget.value?.userId == userId) {
            dismissReportDialog()
        }
    }

    fun fetchBlockedUserProfiles(forceRefresh: Boolean = false) {
        val gen = sessionGeneration
        val seq = ++_blockedProfilesSeq
        _blockedProfilesJob?.cancel()
        _blockedProfilesJob = sessionScope.launch {
            _isLoadingBlockedProfiles.value = true
            _blockedProfilesError.value = null
            try {
                if (forceRefresh || !appRepository.blockedUsersLoaded.value) {
                    appRepository.getBlockedUsers(forceRefresh = forceRefresh)
                }
                if (gen != sessionGeneration || seq != _blockedProfilesSeq) return@launch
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
                if (!NetworkMonitor.isOnline.value || !isStreamConnected()) {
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
                if (gen != sessionGeneration || seq != _blockedProfilesSeq) return@launch
                val result = mutableListOf<JsStreamUser>()
                for (i in 0 until users.length) {
                    users[i]?.let { result.add(it) }
                }
                _blockedUserProfiles.value = result
                _blockedProfilesResolved.value = true
                _blockedProfilesError.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration &&
                    seq == _blockedProfilesSeq &&
                    _blockedUserProfiles.value.isEmpty()
                ) {
                    _blockedProfilesError.value = if (!NetworkMonitor.isOnline.value) {
                        "You're offline. Connect to the internet to load blocked users."
                    } else {
                        "Couldn't load blocked users. Check your connection and try again."
                    }
                }
            } finally {
                if (gen == sessionGeneration && seq == _blockedProfilesSeq) {
                    _isLoadingBlockedProfiles.value = false
                }
            }
        }
    }

    fun fetchBlockedUsers() {
        val gen = sessionGeneration
        sessionScope.launch {
            try {
                val fetched = appRepository.getBlockedUsers()
                if (gen != sessionGeneration) return@launch
                val repoCached = appRepository.blockedUsers.value
                if (repoCached != null) {
                    _blockedEmails.value = repoCached
                } else if (_blockedEmails.value.isEmpty()) {
                    _blockedEmails.value = fetched
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
            }
        }
    }

    fun blockUser(targetUserId: String, onComplete: (Boolean) -> Unit = {}) {
        val gen = sessionGeneration
        sessionScope.launch {
            _moderationLoading.value = true
            var success = false
            try {
                success = appRepository.blockUser(targetUserId)
                if (gen != sessionGeneration) return@launch
                if (success) {
                    _blockedEmails.update { current ->
                        if (targetUserId in current) current else current + targetUserId
                    }
                    kotlinx.coroutines.delay(500)
                    if (gen != sessionGeneration) return@launch
                    _selectedChannelId.value?.let { loadMessages(it) }
                    showModerationFeedback("User blocked successfully.")
                } else {
                    showModerationFeedback("Failed to block user. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) {
                    showModerationFeedback("Failed to block user. Please try again.")
                }
            } finally {
                if (gen == sessionGeneration) {
                    _moderationLoading.value = false
                    onComplete(success)
                }
            }
        }
    }

    fun unblockUser(targetUserId: String, onComplete: (Boolean) -> Unit = {}) {
        val gen = sessionGeneration
        sessionScope.launch {
            _moderationLoading.value = true
            var success = false
            try {
                success = appRepository.unblockUser(targetUserId)
                if (gen != sessionGeneration) return@launch
                if (success) {
                    _blockedEmails.update { it - targetUserId }
                    kotlinx.coroutines.delay(500)
                    if (gen != sessionGeneration) return@launch
                    _selectedChannelId.value?.let { loadMessages(it) }
                    showModerationFeedback("User unblocked.")
                } else {
                    showModerationFeedback("Failed to unblock user. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) {
                    showModerationFeedback("Failed to unblock user. Please try again.")
                }
            } finally {
                if (gen == sessionGeneration) {
                    _moderationLoading.value = false
                    onComplete(success)
                }
            }
        }
    }

    fun flagUser(
        targetUserId: String,
        reason: String?,
        category: String,
        onComplete: (Boolean) -> Unit = {}
    ) {
        val gen = sessionGeneration
        _reportError.value = null
        sessionScope.launch {
            _moderationLoading.value = true
            var success = false
            try {
                success = appRepository.flagUser(targetUserId, reason, category)
                if (gen != sessionGeneration) return@launch
                if (success) {
                    _reportError.value = null
                    showModerationFeedback("Report submitted. Thank you.")
                } else {
                    if (_reportDialogTarget.value?.userId == targetUserId) {
                        _reportError.value = "Failed to submit report. Please try again."
                    }
                    showModerationFeedback("Failed to submit report. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) {
                    if (_reportDialogTarget.value?.userId == targetUserId) {
                        _reportError.value = "Failed to submit report. Please try again."
                    }
                    showModerationFeedback("Failed to submit report. Please try again.")
                }
            } finally {
                if (gen == sessionGeneration) {
                    _moderationLoading.value = false
                    onComplete(success)
                }
            }
        }
    }

    // ─── Vino AI Bot ────────────────────────────────────────────────────────

    private val _vinoRespondingChannels = MutableStateFlow<Map<String, Int>>(emptyMap())
    val vinoResponding: StateFlow<Boolean> = combine(
        _vinoRespondingChannels,
        _selectedChannelId,
    ) { counts, selected ->
        selected != null && (counts[selected] ?: 0) > 0
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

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

    // Pending cards keyed by (channelId, parentId) so cards never attach across channels or threads.
    private val _pendingVinoCardsByScope = mutableMapOf<Pair<String, String?>, List<VinoCard>>()

    // The topic domain of Vino's most recent response per channel ("wines", "events",
    // "both", or "general"). Scoped per channel so parallel @Vino calls never cross-contaminate.
    private val _lastVinoTopicByChannel = MutableStateFlow<Map<String, String>>(emptyMap())
    val lastVinoTopic: StateFlow<String> = combine(
        _lastVinoTopicByChannel,
        _selectedChannelId,
    ) { map, selected ->
        if (selected == null) "general" else map[selected] ?: "general"
    }.stateIn(viewModelScope, SharingStarted.Eagerly, "general")

    // Timestamp of the last @Vino message sent (epoch ms).
    // Used for client-side rate-limit cooldown.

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

    // Pending action holding slot keyed by (channelId, parentId), flushed to the map on message.new.
    private val _pendingVinoActionByScope = mutableMapOf<Pair<String, String?>, VinoAction>()

    // Tracks the latest Vino message ID that arrived via message.new per (channelId, parentId)
    // scope (with timestamp) so when chatWithVino HTTP JSON resolves AFTER Stream WebSocket
    // message.new, cards & RSVP actions attach immediately instead of stranding in pending slots.
    private val _lastArrivedVinoMessageByScope =
        mutableMapOf<Pair<String, String?>, Pair<String, Long>>()

    private fun vinoScopeKey(channelId: String, parentMessageId: String?): Pair<String, String?> =
        channelId to parentMessageId?.takeIf { it.isNotBlank() }

    private fun findLatestVinoMessageId(channelId: String, parentMessageId: String?): String? {
        val normalizedParent = parentMessageId?.takeIf { it.isNotBlank() }
        if (normalizedParent != null) {
            if (_threadParentMessage.value?.id == normalizedParent) {
                val fromThread = _threadReplies.value
                    .lastOrNull { it.userId == VINO_BOT_ID }
                    ?.id?.takeIf { it.isNotBlank() }
                if (fromThread != null) return fromThread
            }
            // Also check channel list in case Stream posted the threaded reply with show_in_channel
            val channelMsgs = messageCache[channelId]
                ?: if (_selectedChannelId.value == channelId) _messages.value else emptyList()
            return channelMsgs
                .lastOrNull { it.userId == VINO_BOT_ID && it.parentId == normalizedParent }
                ?.id?.takeIf { it.isNotBlank() }
        }
        val channelMsgs = messageCache[channelId]
            ?: if (_selectedChannelId.value == channelId) _messages.value else emptyList()
        return channelMsgs
            .lastOrNull { it.userId == VINO_BOT_ID && it.parentId.isBlank() }
            ?.id?.takeIf { it.isNotBlank() }
    }

    private fun attachVinoPayloadToMessage(
        messageId: String,
        cards: List<VinoCard>,
        action: VinoAction?,
    ) {
        if (messageId.isBlank()) return
        if (cards.isNotEmpty()) {
            _vinoCardsByMessageId.update { it + (messageId to cards) }
        }
        if (action != null) {
            _vinoActionsByMessageId.update { it + (messageId to action) }
            hydrateVinoRsvpDraftGuestsIfAbsent(messageId)
        }
    }

    // True while an RSVP submission is in flight (per message ID).
    private val _vinoRsvpLoading =
        MutableStateFlow<Set<String>>(emptySet())
    val vinoRsvpLoading = _vinoRsvpLoading.asStateFlow()

    // Hoisted guest count selection per Vino RSVP confirmation card (survives LazyColumn recycling / tab switches)
    private val _vinoRsvpDraftGuests =
        MutableStateFlow<Map<String, Int>>(emptyMap())
    val vinoRsvpDraftGuests = _vinoRsvpDraftGuests.asStateFlow()

    fun setVinoRsvpDraftGuests(messageId: String, guestsCount: Int) {
        if (messageId.isBlank()) return
        val clamped = guestsCount.coerceIn(0, 5)
        _vinoRsvpDraftGuests.update { it + (messageId to clamped) }
        currentDraftUserKey()?.let { uid ->
            DraftStorage.saveString(
                vinoGuestsDraftStorageKey(uid, messageId),
                clamped.toString(),
            )
        }
    }

    /** Dismiss (remove) a Vino action card without executing the action. */
    fun dismissVinoRsvp(messageId: String) {
        _vinoActionsByMessageId.value =
            _vinoActionsByMessageId.value - messageId
        _vinoRsvpDraftGuests.update { it - messageId }
        if (messageId.isNotBlank()) {
            currentDraftUserKey()?.let { uid ->
                DraftStorage.remove(vinoGuestsDraftStorageKey(uid, messageId))
            }
        }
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
        val gen = sessionGeneration
        sessionScope.launch {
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
                val (firstName, lastName) = splitFullName(profile?.name)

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
                        if (gen != sessionGeneration) return@launch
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
                        if (gen != sessionGeneration) return@launch
                        if (result.code == "profile_incomplete") {
                            _vinoRsvpProfileIncompleteMessage.value = result.message.ifBlank {
                                "Please complete your profile and verify your email to RSVP."
                            }
                        } else {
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
                                else ->
                                    result.message.ifBlank {
                                        "Couldn't complete your RSVP. Try again or visit Gatherings."
                                    }
                            }
                            showModerationFeedback(feedback)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (gen == sessionGeneration) {
                    showModerationFeedback(
                        e.message?.takeIf { it.isNotBlank() } ?: "RSVP failed — please try again. 🍷"
                    )
                }
            } finally {
                if (gen == sessionGeneration) {
                    _vinoRsvpLoading.update { it - messageId }
                }
            }
        }
    }

    fun clearVinoCards() {
        _vinoCardsByMessageId.value = emptyMap()
        _pendingVinoCardsByScope.clear()
        _vinoActionsByMessageId.value = emptyMap()
        _pendingVinoActionByScope.clear()
        _lastArrivedVinoMessageByScope.clear()
        _vinoRsvpDraftGuests.value = emptyMap()
        _lastVinoTopicByChannel.value = emptyMap()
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
        val targetChannelId = cid.substringAfter(':')
        val scopeKey = vinoScopeKey(targetChannelId, parentMessageId)
        val gen = sessionGeneration
        val clearEpoch = _vinoClearEpochByChannel[targetChannelId] ?: 0L
        val preRequestVinoId = findLatestVinoMessageId(targetChannelId, parentMessageId)
        val requestStartMs = kotlin.time.Clock.System.now().toEpochMilliseconds()
        // Clear any stale pending payload from an earlier unfulfilled Vino request in this scope
        _pendingVinoCardsByScope.remove(scopeKey)
        _pendingVinoActionByScope.remove(scopeKey)

        sessionScope.launch {
            _vinoRespondingChannels.update { m -> m + (targetChannelId to ((m[targetChannelId] ?: 0) + 1)) }
            try {
                if (!awaitAiBridgeReady()) {
                    if (gen == sessionGeneration && _selectedChannelId.value == targetChannelId) {
                        showModerationFeedback("Vino is still waking up. Try again in a moment! 🍷")
                    }
                    return@launch
                }
                if (gen != sessionGeneration) return@launch

                val idToken = net.winedownwednesday.web.FirebaseBridge
                    .getIdToken().await<JsString?>()?.toString()
                if (gen != sessionGeneration) return@launch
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
                    if (gen != sessionGeneration ||
                        clearEpoch != (_vinoClearEpochByChannel[targetChannelId] ?: 0L)
                    ) return@launch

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
                            if (_selectedChannelId.value == targetChannelId) {
                                showModerationFeedback(
                                    "Vino needs a breather 🍷 Try again in " +
                                    "${retryAfter}s."
                                )
                            }
                            return@launch
                        }

                        // Scope detectedTopic strictly per targetChannelId
                        val topic = obj["detectedTopic"]
                            ?.jsonPrimitive?.content ?: "general"
                        _lastVinoTopicByChannel.update { it + (targetChannelId to topic) }

                        var parsedCards: List<VinoCard> = emptyList()
                        val cardsArray = obj["cards"]?.jsonArray
                        if (cardsArray != null && cardsArray.isNotEmpty()) {
                            parsedCards = cardsArray.mapNotNull { el ->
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
                        }

                        // Parse optional RSVP action
                        var parsedAction: VinoAction? = null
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
                                parsedAction = VinoAction.RsvpPending(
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

                        if ((parsedCards.isNotEmpty() || parsedAction != null) &&
                            _selectedChannelId.value == targetChannelId
                        ) {
                            // Server sends Stream message.new BEFORE resolving HTTP JSON, so the
                            // Vino message may already be in _messages/_threadReplies or recorded
                            // in _lastArrivedVinoMessageByScope. Attach immediately if so;
                            // otherwise stage in scope-keyed pending slots for message.new to flush.
                            val currentLatestId = findLatestVinoMessageId(targetChannelId, parentMessageId)
                            val arrivedEntry = _lastArrivedVinoMessageByScope[scopeKey]
                            val alreadyArrivedId = when {
                                currentLatestId != null && currentLatestId != preRequestVinoId -> currentLatestId
                                arrivedEntry != null &&
                                    arrivedEntry.second >= requestStartMs &&
                                    arrivedEntry.first != preRequestVinoId ->
                                    arrivedEntry.first
                                else -> null
                            }
                            if (alreadyArrivedId != null) {
                                attachVinoPayloadToMessage(alreadyArrivedId, parsedCards, parsedAction)
                            } else {
                                if (parsedCards.isNotEmpty()) {
                                    _pendingVinoCardsByScope[scopeKey] = parsedCards
                                }
                                if (parsedAction != null) {
                                    _pendingVinoActionByScope[scopeKey] = parsedAction
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        // Parsing failed — cards remain empty, text still posts via Stream
                    }
                    // Bot text response comes through Stream’s real-time event system,
                    // which triggers handleNewMessageEvent → loadMessages
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (gen == sessionGeneration && _selectedChannelId.value == targetChannelId) {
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
                }
            } finally {
                if (gen == sessionGeneration) {
                    _vinoRespondingChannels.update { m ->
                        val next = (m[targetChannelId] ?: 0) - 1
                        if (next <= 0) m - targetChannelId else m + (targetChannelId to next)
                    }
                }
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
        val targetChannelId = _selectedChannelId.value ?: return
        val gen = sessionGeneration
        smartReplyJob?.cancel()
        smartReplyJob = sessionScope.launch {
            delay(500)
            if (gen != sessionGeneration || _selectedChannelId.value != targetChannelId) return@launch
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
                    val vinoTopic = _lastVinoTopicByChannel.value[targetChannelId] ?: "general"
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
                if (gen != sessionGeneration || _selectedChannelId.value != targetChannelId) return@launch
                if (!awaitAiBridgeReady()) return@launch
                if (gen != sessionGeneration || _selectedChannelId.value != targetChannelId) return@launch

                val result = AiBridge.generateSmartReplies(
                    contextJson = contextJson,
                    idToken = idToken,
                    functionUrl = CloudFunctionUrls.AI_INFER
                ).await<JsString>().toString()
                if (gen != sessionGeneration || _selectedChannelId.value != targetChannelId) return@launch

                // Parse JSON array: ["reply1", "reply2", "reply3"]
                val cleaned = result.trim()
                    .removePrefix("```json").removePrefix("```")
                    .removeSuffix("```").trim()
                val parsed = JsonInstanceProvider.json.decodeFromString<List<String>>(cleaned)
                _smartReplies.value = parsed.take(3)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration && _selectedChannelId.value == targetChannelId) {
                    _smartReplies.value = emptyList()
                }
            }
        }
    }

    fun clearSmartReplies() {
        smartReplyJob?.cancel()
        smartReplyJob = null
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
        val targetChannelId = _selectedChannelId.value ?: return
        val targetParentId = _threadParentMessage.value?.id ?: return
        val gen = sessionGeneration
        threadSmartReplyJob?.cancel()
        threadSmartReplyJob = sessionScope.launch {
            delay(500)
            if (gen != sessionGeneration ||
                _selectedChannelId.value != targetChannelId ||
                _threadParentMessage.value?.id != targetParentId
            ) return@launch
            try {
                val msgs = threadReplies.value.takeLast(5).ifEmpty {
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
                if (gen != sessionGeneration ||
                    _selectedChannelId.value != targetChannelId ||
                    _threadParentMessage.value?.id != targetParentId
                ) return@launch
                if (!awaitAiBridgeReady()) return@launch
                if (gen != sessionGeneration ||
                    _selectedChannelId.value != targetChannelId ||
                    _threadParentMessage.value?.id != targetParentId
                ) return@launch

                val result = AiBridge.generateSmartReplies(
                    contextJson = contextJson,
                    idToken = idToken,
                    functionUrl = CloudFunctionUrls.AI_INFER
                ).await<JsString>().toString()
                if (gen != sessionGeneration ||
                    _selectedChannelId.value != targetChannelId ||
                    _threadParentMessage.value?.id != targetParentId
                ) return@launch

                val cleaned = result.trim()
                    .removePrefix("```json").removePrefix("```")
                    .removeSuffix("```").trim()
                val parsed = JsonInstanceProvider.json.decodeFromString<List<String>>(cleaned)
                _threadSmartReplies.value = parsed.take(3)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration &&
                    _selectedChannelId.value == targetChannelId &&
                    _threadParentMessage.value?.id == targetParentId
                ) {
                    _threadSmartReplies.value = emptyList()
                }
            }
        }
    }

    fun clearThreadSmartReplies() {
        threadSmartReplyJob?.cancel()
        threadSmartReplyJob = null
        _threadSmartReplies.value = emptyList()
    }

    fun sendThreadSmartReply(reply: String) {
        clearThreadSmartReplies()
        sendThreadReply(reply)
    }

    // ─── Phase 3: Message Drafting ──────────────────────────────────────────

    sealed class AiRewriteState {
        data object Idle : AiRewriteState()
        data class Loading(
            val channelId: String? = null,
            val threadParentId: String? = null,
        ) : AiRewriteState()
        data class Done(
            val original: String,
            val rewritten: String,
            val channelId: String? = null,
            val threadParentId: String? = null,
        ) : AiRewriteState()
    }

    private val _aiRewriteState = MutableStateFlow<AiRewriteState>(AiRewriteState.Idle)
    val aiRewriteState = _aiRewriteState.asStateFlow()

    /**
     * Rewrites the current message draft using AI.
     * @param text Current input text
     * @param instruction One of: improve, casual, formal, expand, shorten, wine_flair
     * @param onResult Optional callback invoked if still on the same channel/thread
     */
    fun rewriteMessage(
        text: String,
        instruction: String,
        onResult: (String) -> Unit = {},
        isThread: Boolean = false,
    ) {
        if (text.isBlank()) return
        val targetChannelId = _selectedChannelId.value ?: return
        val targetParentId = if (isThread) _threadParentMessage.value?.id ?: return else null
        if (!isThread && _editingMessage.value != null) return
        val gen = sessionGeneration
        _rewriteJob?.cancel()
        _rewriteJob = sessionScope.launch {
            _aiRewriteState.value = AiRewriteState.Loading(
                channelId = targetChannelId,
                threadParentId = targetParentId,
            )
            try {
                if (!awaitAiBridgeReady()) {
                    if (gen == sessionGeneration && _selectedChannelId.value == targetChannelId) {
                        _aiRewriteState.value = AiRewriteState.Idle
                        showModerationFeedback("AI rewrite is still loading. Try again in a moment! ✨")
                    }
                    return@launch
                }
                val idToken = net.winedownwednesday.web.FirebaseBridge
                    .getIdToken().await<JsString?>()?.toString()
                    ?.takeIf { it.isNotBlank() && it != "null" }
                if (gen != sessionGeneration ||
                    _selectedChannelId.value != targetChannelId ||
                    (isThread && _threadParentMessage.value?.id != targetParentId) ||
                    (!isThread && _editingMessage.value != null)
                ) {
                    return@launch
                }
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
                if (gen != sessionGeneration ||
                    _selectedChannelId.value != targetChannelId ||
                    (isThread && _threadParentMessage.value?.id != targetParentId) ||
                    (!isThread && _editingMessage.value != null)
                ) {
                    return@launch
                }

                if (isThread && targetParentId != null) {
                    setThreadDraft(targetParentId, result)
                } else {
                    setChannelDraft(targetChannelId, result)
                }
                _aiRewriteState.value = AiRewriteState.Done(
                    original = text,
                    rewritten = result,
                    channelId = targetChannelId,
                    threadParentId = targetParentId,
                )
                onResult(result)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration && _selectedChannelId.value == targetChannelId) {
                    _aiRewriteState.value = AiRewriteState.Idle
                    showModerationFeedback("AI rewrite failed. Try again! ✨")
                }
            } finally {
                if (gen == sessionGeneration &&
                    _aiRewriteState.value is AiRewriteState.Loading
                ) {
                    _aiRewriteState.value = AiRewriteState.Idle
                }
            }
        }
    }

    fun undoRewrite(isThread: Boolean = false): String? {
        val state = _aiRewriteState.value
        if (state !is AiRewriteState.Done) return null
        if (state.channelId != _selectedChannelId.value) return null
        val matchesScope = if (isThread) {
            state.threadParentId != null && state.threadParentId == _threadParentMessage.value?.id
        } else {
            state.threadParentId == null && _editingMessage.value == null
        }
        if (!matchesScope) return null
        _aiRewriteState.value = AiRewriteState.Idle
        if (isThread) {
            state.threadParentId?.let { setThreadDraft(it, state.original) }
        } else {
            state.channelId?.let { setChannelDraft(it, state.original) }
        }
        return state.original
    }

    fun clearRewriteState() {
        _rewriteJob?.cancel()
        _rewriteJob = null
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
        val gen = sessionGeneration
        _summarizeJob?.cancel()
        _summarizeJob = sessionScope.launch {
            _catchUpState.value = CatchUpState.Loading
            try {
                if (!awaitAiBridgeReady()) {
                    if (gen == sessionGeneration && _selectedChannelId.value == channelId) {
                        _catchUpState.value = CatchUpState.Error(
                            "AI summary is still loading. Try again! ✨"
                        )
                    }
                    return@launch
                }
                val idToken = net.winedownwednesday.web.FirebaseBridge
                    .getIdToken().await<JsString?>()?.toString()
                    ?.takeIf { it.isNotBlank() && it != "null" }
                if (gen != sessionGeneration || _selectedChannelId.value != channelId) return@launch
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
                if (gen != sessionGeneration || _selectedChannelId.value != channelId) return@launch

                val element = JsonInstanceProvider.json.parseToJsonElement(result)
                val summaryElement = (element as? kotlinx.serialization.json.JsonObject)
                    ?.get("summary")
                    ?.takeIf { it is kotlinx.serialization.json.JsonObject }
                    ?: element
                val parsed = JsonInstanceProvider.json.decodeFromJsonElement(
                    CatchUpSummary.serializer(),
                    summaryElement
                )
                if (gen == sessionGeneration && _selectedChannelId.value == channelId) {
                    _catchUpState.value = CatchUpState.Ready(parsed)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration && _selectedChannelId.value == channelId) {
                    _catchUpState.value = CatchUpState.Error(
                        "Couldn't summarize. Try again! ✨"
                    )
                }
            } finally {
                if (gen == sessionGeneration &&
                    _selectedChannelId.value == channelId &&
                    _catchUpState.value is CatchUpState.Loading
                ) {
                    _catchUpState.value = CatchUpState.Hidden
                }
            }
        }
    }

    fun dismissCatchUp() {
        _summarizeJob?.cancel()
        _summarizeJob = null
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
        val targetChannelId = _selectedChannelId.value ?: return
        val gen = sessionGeneration
        _translateJobs[messageId]?.cancel()
        _translateJobs[messageId] = sessionScope.launch {
            // Mark as loading with placeholder
            _translations.update { it + (messageId to TranslationResult("Translating...", "")) }

            try {
                if (!awaitAiBridgeReady()) {
                    if (gen == sessionGeneration && _selectedChannelId.value == targetChannelId) {
                        _translations.update { it - messageId }
                        showModerationFeedback("Translation is still loading. Try again! 🌐")
                    }
                    return@launch
                }
                val idToken = net.winedownwednesday.web.FirebaseBridge
                    .getIdToken().await<JsString?>()?.toString()
                    ?.takeIf { it.isNotBlank() && it != "null" }
                if (gen != sessionGeneration || _selectedChannelId.value != targetChannelId) {
                    return@launch
                }
                if (idToken == null) {
                    _translations.update { it - messageId }
                    showModerationFeedback("Please sign in again to translate messages.")
                    return@launch
                }

                // Detect language
                val sourceLang = AiBridge.detectLanguage(text)
                    .await<JsString>().toString()
                if (gen != sessionGeneration || _selectedChannelId.value != targetChannelId) {
                    return@launch
                }

                // Translate to English
                val translated = AiBridge.translateText(
                    text = text,
                    sourceLang = sourceLang,
                    targetLang = "en",
                    idToken = idToken,
                    functionUrl = CloudFunctionUrls.AI_INFER
                ).await<JsString>().toString()
                if (gen != sessionGeneration || _selectedChannelId.value != targetChannelId) {
                    return@launch
                }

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
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration && _selectedChannelId.value == targetChannelId) {
                    _translations.update { it - messageId }
                    showModerationFeedback("Translation failed. Try again! 🌐")
                }
            } finally {
                _translateJobs.remove(messageId)
                if (gen == sessionGeneration) {
                    val current = _translations.value[messageId]
                    if (current != null && current.translatedText == "Translating...") {
                        _translations.update { it - messageId }
                    }
                }
            }
        }
    }

    fun clearTranslation(messageId: String) {
        _translateJobs.remove(messageId)?.cancel()
        val updated = _translations.value.toMutableMap()
        updated.remove(messageId)
        _translations.value = updated
    }

    fun clearAllTranslations() {
        _translateJobs.values.forEach { it.cancel() }
        _translateJobs.clear()
        _translations.value = emptyMap()
    }

    // ─── Bubbly Chat Parity Actions ──────────────────────────────────────────

    fun setShowQuickSwitcher(show: Boolean) {
        _showQuickSwitcher.value = show
    }

    fun openLightbox(photos: List<LightboxPhotoItem>, initialIndex: Int = 0) {
        val safePhotos = photos.mapNotNull { item ->
            val safeUrl = sanitizeChatHttpsUrl(item.url)
            if (safeUrl.isEmpty()) null
            else item.copy(
                url = safeUrl,
                thumbUrl = sanitizeChatHttpsUrl(item.thumbUrl).ifEmpty { safeUrl },
            )
        }
        if (safePhotos.isEmpty()) return
        _lightboxPhotos.value = safePhotos to initialIndex.coerceIn(0, safePhotos.lastIndex)
    }

    fun closeLightbox() {
        _lightboxPhotos.value = null
        _lightboxImageUrl.value = null
        _threadLightboxUrl.value = null
    }

    fun openChannelInfo(initialTab: Int = 0) {
        _channelInfoInitialTab.value = initialTab.coerceIn(0, 2)
        _isChannelInfoOpen.value = true
        _selectedChannelId.value?.let { chId ->
            refreshChannelMembers(chId, forceRefresh = true)
            loadPinnedMessages(chId)
            refreshChannelSharedMedia(chId)
        }
    }

    fun loadPinnedMessages(channelId: String) {
        if (channelId.isBlank() || !isStreamConnected()) return
        val gen = sessionGeneration
        _pinnedLoadJob?.cancel()
        _pinnedLoadJob = sessionScope.launch {
            try {
                val arr = StreamBridge.getPinnedMessages(channelId).await<JsArray<JsChatMessage>>()
                if (gen != sessionGeneration || _selectedChannelId.value != channelId) return@launch
                val list = (0 until arr.length).mapNotNull { arr[it] }
                _pinnedMessages.value = list
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
            }
        }
    }

    fun refreshChannelSharedMedia(channelId: String) {
        if (channelId.isBlank() || !isStreamBridgeReady()) {
            _channelSharedMedia.value = emptyList()
            return
        }
        try {
            val arr = StreamBridge.getChannelMedia(channelId)
            val items = (0 until arr.length).mapNotNull { idx ->
                arr[idx]?.let { item ->
                    LightboxPhotoItem(
                        url = item.url,
                        thumbUrl = item.thumbUrl,
                        senderName = item.senderName,
                        createdAt = item.createdAt,
                        isGif = item.isGif,
                        userId = item.userId.orEmpty(),
                    )
                }
            }
            if (_selectedChannelId.value == channelId) {
                _channelSharedMedia.value = items
            }
        } catch (_: Throwable) {
        }
    }

    fun toggleChannelMute(channelId: String = _selectedChannelId.value ?: "") {
        if (channelId.isBlank() || _isMuteUpdating.value) return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to update notifications.")
            return
        }
        if (!isStreamConnected()) {
            showModerationFeedback("Chat is still connecting — please try again in a moment.")
            return
        }
        val currentlyMuted = _channels.value.find { it.id == channelId }?.muted == true
        val gen = sessionGeneration
        _isMuteUpdating.value = true
        sessionScope.launch {
            try {
                val ok = if (currentlyMuted) {
                    StreamBridge.unmuteChannel(channelId).await<JsBoolean>().toBoolean()
                } else {
                    StreamBridge.muteChannel(channelId).await<JsBoolean>().toBoolean()
                }
                if (gen != sessionGeneration) return@launch
                if (ok) {
                    loadChannelsInternal()
                    showModerationFeedback(if (currentlyMuted) "Notifications unmuted." else "Channel muted.")
                } else {
                    showModerationFeedback("Failed to update mute setting. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) {
                    showModerationFeedback("Failed to update mute setting. Please try again.")
                }
            } finally {
                if (gen == sessionGeneration) {
                    _isMuteUpdating.value = false
                }
            }
        }
    }

    // ─── Shared Cellar Wine & Gathering Cards ────────────────────────────────

    fun openShareCardPicker(inThread: Boolean = false) {
        _shareCardInThread.value = inThread
        _isShareCardPickerOpen.value = true
        hydrateShareCatalog()
    }

    fun closeShareCardPicker() {
        _isShareCardPickerOpen.value = false
    }

    fun hydrateShareCatalog() {
        if (_isHydratingCatalog.value) return
        if (appRepository.wineList.value != null && appRepository.events.value != null) return
        val gen = sessionGeneration
        _isHydratingCatalog.value = true
        sessionScope.launch {
            try {
                if (appRepository.events.value == null) {
                    appRepository.refreshAll()
                }
                if (appRepository.wineList.value == null) {
                    appRepository.fetchWines()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
            } finally {
                if (gen == sessionGeneration) {
                    _isHydratingCatalog.value = false
                }
            }
        }
    }

    fun sendSharedWineCard(wine: Wine) {
        sendCustomCardJson(buildSharedWineAttachmentJson(wine), label = "wine card")
    }

    fun sendSharedEventCard(event: Event) {
        sendCustomCardJson(buildSharedEventAttachmentJson(event), label = "gathering card")
    }

    private fun sendCustomCardJson(attachmentJson: String, label: String) {
        val channelId = _selectedChannelId.value ?: return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to share $label.")
            return
        }
        if (!isStreamConnected()) {
            showModerationFeedback("Chat is still connecting — please try again in a moment.")
            return
        }
        val inThread = _shareCardInThread.value
        val parentId = if (inThread) _threadParentMessage.value?.id else null
        if (inThread && parentId == null) return
        val quotedTarget = if (!inThread) _replyingTo.value else null
        val quotedId = quotedTarget?.id
        if (!inThread && quotedTarget != null) _replyingTo.value = null
        val gen = sessionGeneration
        // Do NOT clear composer draft, staged attachments, or edit-mode state!
        sessionScope.launch {
            try {
                val sent = StreamBridge
                    .sendCustomAttachmentMessage(channelId, attachmentJson, parentId, quotedId)
                    .await<JsChatMessage?>()
                if (gen != sessionGeneration) return@launch
                if (sent != null) {
                    if (_selectedChannelId.value == channelId) {
                        _unreadDivider.value = null
                    }
                    if (parentId != null) {
                        if (_selectedChannelId.value == channelId && _threadParentMessage.value?.id == parentId) {
                            loadThreadReplies(channelId, parentId)
                        }
                        if (_selectedChannelId.value == channelId) loadMessages(channelId)
                    } else if (_hasMoreNewerMessages.value && _selectedChannelId.value == channelId) {
                        jumpToLatestMessages()
                    } else {
                        updateChannelMessages(channelId) { current ->
                            current.filterNot { it.id == sent.id } + sent
                        }
                    }
                } else {
                    if (!inThread && quotedTarget != null && _selectedChannelId.value == channelId && _replyingTo.value == null) {
                        _replyingTo.value = quotedTarget
                    }
                    showModerationFeedback("Failed to share $label. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) {
                    if (!inThread && quotedTarget != null && _selectedChannelId.value == channelId && _replyingTo.value == null) {
                        _replyingTo.value = quotedTarget
                    }
                    showModerationFeedback("Failed to share $label. Please try again.")
                }
            }
        }
    }

    fun sendMultiImageMessage(
        text: String,
        files: List<org.w3c.files.File>,
        inThread: Boolean = false,
    ) {
        if (files.isEmpty()) return
        val allowedMimes = setOf(
            "image/jpeg", "image/jpg", "image/png", "image/webp", "image/gif", "image/heic", "image/heif",
        )
        val validRaster = files.filter { it.type.trim().lowercase() in allowedMimes }
        if (validRaster.isEmpty()) {
            showModerationFeedback("Unsupported image format. Use JPG, PNG, WebP, or GIF.")
            return
        }
        if (validRaster.size < files.size) {
            showModerationFeedback("Skipped unsupported file types (JPG, PNG, WebP, GIF only).")
        } else if (validRaster.size > 6) {
            showModerationFeedback("Sending the first 6 photos (max 6 per message).")
        }
        if (validRaster.size == 1) {
            if (inThread) sendThreadReply(text, validRaster[0]) else sendMessage(text, validRaster[0])
            return
        }
        val channelId = _selectedChannelId.value ?: return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to upload photos.")
            return
        }
        if (!isStreamConnected()) {
            showModerationFeedback("Chat is still connecting — please try again in a moment.")
            return
        }
        val parentId = if (inThread) _threadParentMessage.value?.id else null
        if (inThread && parentId == null) return
        val quotedTarget = if (!inThread) _replyingTo.value else null
        val quotedId = quotedTarget?.id
        if (!inThread && quotedTarget != null) _replyingTo.value = null
        if (text.isNotEmpty()) {
            if (inThread && parentId != null) {
                setThreadDraft(parentId, "")
                _threadComposerResetNonce.value += 1
            } else {
                setChannelDraft(channelId, "")
                _channelComposerResetNonce.value += 1
            }
        }
        val gen = sessionGeneration
        val jsFiles = jsCreateFileArray()
        validRaster.take(6).forEach { jsPushFile(jsFiles, it) }

        fun restoreOnFailure() {
            if (gen != sessionGeneration) return
            if (text.isNotEmpty()) {
                if (inThread && parentId != null) {
                    if (_threadDrafts.value[parentId].isNullOrEmpty()) setThreadDraft(parentId, text)
                } else {
                    if (_channelDrafts.value[channelId].isNullOrEmpty()) setChannelDraft(channelId, text)
                }
            }
            if (!inThread && quotedTarget != null && _selectedChannelId.value == channelId && _replyingTo.value == null) {
                _replyingTo.value = quotedTarget
            }
            showModerationFeedback("Failed to upload photos. Please try again.")
        }

        sessionScope.launch {
            if (inThread && parentId != null) {
                incrementThreadUploadCount(parentId)
            } else {
                incrementChannelUploadCount(channelId)
            }
            try {
                val sent = StreamBridge.sendImageMessages(channelId, text, jsFiles, parentId, quotedId)
                    .await<JsChatMessage?>()
                if (gen != sessionGeneration) return@launch
                if (sent != null) {
                    if (_selectedChannelId.value == channelId) {
                        _unreadDivider.value = null
                    }
                    if (inThread && parentId != null) {
                        if (_selectedChannelId.value == channelId && _threadParentMessage.value?.id == parentId) {
                            loadThreadReplies(channelId, parentId)
                        }
                        if (_selectedChannelId.value == channelId) {
                            loadMessages(channelId)
                        }
                    } else if (_hasMoreNewerMessages.value && _selectedChannelId.value == channelId) {
                        jumpToLatestMessages()
                    } else {
                        updateChannelMessages(channelId) { current ->
                            current.filterNot { it.id == sent.id } + sent
                        }
                        refreshChannelSharedMedia(channelId)
                    }
                } else {
                    restoreOnFailure()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                restoreOnFailure()
            } finally {
                if (gen == sessionGeneration) {
                    if (inThread && parentId != null) {
                        decrementThreadUploadCount(parentId)
                    } else {
                        decrementChannelUploadCount(channelId)
                    }
                }
            }
        }
    }

    // ─── Native Stream Live Polls ────────────────────────────────────────────

    fun openCreatePoll(inThread: Boolean = false) {
        val caps = selectedChannelCapabilities.value
        if (caps.isNotEmpty() && "send-poll" !in caps && "create-poll" !in caps) {
            showModerationFeedback("You don't have permission to create polls in this channel.")
            return
        }
        _createPollInThread.value = inThread
        _createPollError.value = null
        _isCreatePollOpen.value = true
    }

    fun closeCreatePoll() {
        if (_isCreatingPoll.value) return
        _isCreatePollOpen.value = false
        _createPollError.value = null
    }

    fun clearCreatePollError() {
        _createPollError.value = null
    }

    fun createPoll(pollConfigJson: String) {
        val channelId = _selectedChannelId.value ?: return
        if (_isCreatingPoll.value) return
        if (!NetworkMonitor.isOnline.value) {
            _createPollError.value = "You're offline — reconnect to create a poll."
            return
        }
        if (!isStreamConnected()) {
            _createPollError.value = "Chat is still connecting — please try again in a moment."
            return
        }
        val inThread = _createPollInThread.value
        val parentId = if (inThread) _threadParentMessage.value?.id else null
        if (inThread && parentId == null) return
        val quotedTarget = if (!inThread) _replyingTo.value else null
        val quotedId = quotedTarget?.id
        if (!inThread && quotedTarget != null) _replyingTo.value = null
        val gen = sessionGeneration
        val seq = ++_createPollSeq
        _isCreatingPoll.value = true
        _createPollError.value = null
        sessionScope.launch {
            try {
                val sent = StreamBridge
                    .createPollMessage(channelId, pollConfigJson, parentId, quotedId)
                    .await<JsChatMessage?>()
                if (gen != sessionGeneration) return@launch
                if (sent != null) {
                    if (_selectedChannelId.value == channelId) {
                        _isCreatePollOpen.value = false
                        _createPollError.value = null
                        _unreadDivider.value = null
                    }
                    if (parentId != null) {
                        if (_selectedChannelId.value == channelId && _threadParentMessage.value?.id == parentId) {
                            loadThreadReplies(channelId, parentId)
                        }
                        if (_selectedChannelId.value == channelId) {
                            loadMessages(channelId)
                        }
                    } else if (_hasMoreNewerMessages.value && _selectedChannelId.value == channelId) {
                        jumpToLatestMessages()
                    } else {
                        updateChannelMessages(channelId) { current ->
                            current.filterNot { it.id == sent.id } + sent
                        }
                    }
                } else {
                    if (!inThread && quotedTarget != null && _selectedChannelId.value == channelId && _replyingTo.value == null) {
                        _replyingTo.value = quotedTarget
                    }
                    if (_selectedChannelId.value == channelId) {
                        _createPollError.value = "Couldn't create poll. Please try again."
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (gen == sessionGeneration && _selectedChannelId.value == channelId) {
                    if (!inThread && quotedTarget != null && _replyingTo.value == null) {
                        _replyingTo.value = quotedTarget
                    }
                    _createPollError.value = e.message?.takeIf { it.isNotBlank() }
                        ?: "Couldn't create poll. Please try again."
                }
            } finally {
                if (gen == sessionGeneration && seq == _createPollSeq) {
                    _isCreatingPoll.value = false
                }
            }
        }
    }

    private fun patchPollInMessages(pollId: String, pollJson: String) {
        if (pollId.isBlank() || pollJson.isBlank()) return
        val jsPoll = pollJson.toJsString()
        // Patch ALL cached channels containing this poll (never clobbering jumped views!)
        for ((cachedCid, cachedList) in messageCache.entries.toList()) {
            if (cachedList.any { it.pollId == pollId }) {
                messageCache[cachedCid] = cachedList.map { msg ->
                    if (msg.pollId == pollId) jsCloneMessageWithPoll(msg, jsPoll) else msg
                }
            }
        }
        // Independently patch active timeline in place (works for BOTH live tail AND jumped history)
        val activeMsgs = _messages.value
        if (activeMsgs.any { it.pollId == pollId }) {
            _messages.value = activeMsgs.map { msg ->
                if (msg.pollId == pollId) jsCloneMessageWithPoll(msg, jsPoll) else msg
            }
        }
        val replies = _threadReplies.value
        if (replies.any { it.pollId == pollId }) {
            _threadReplies.value = replies.map { msg ->
                if (msg.pollId == pollId) jsCloneMessageWithPoll(msg, jsPoll) else msg
            }
        }
        val parent = _threadParentMessage.value
        if (parent != null && parent.pollId == pollId) {
            _threadParentMessage.value = jsCloneMessageWithPoll(parent, jsPoll)
        }
    }

    private fun refreshPollById(pollId: String) {
        if (!isStreamConnected() || pollId.isBlank()) return
        val gen = sessionGeneration
        val seq = (_pollSeqById[pollId] ?: 0L) + 1L
        _pollSeqById[pollId] = seq
        _pollRefreshJobs.remove(pollId)?.cancel()
        _pollRefreshJobs[pollId] = sessionScope.launch {
            try {
                val freshJson = StreamBridge.getPoll(pollId).await<JsString>().toString()
                if (gen == sessionGeneration && _pollSeqById[pollId] == seq && freshJson.isNotBlank()) {
                    patchPollInMessages(pollId, freshJson)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
            } finally {
                if (_pollSeqById[pollId] == seq) {
                    _pollRefreshJobs.remove(pollId)
                }
            }
        }
    }

    fun togglePollVote(messageId: String, poll: ChatPollData, optionId: String) {
        if (poll.isClosed || poll.id in _busyPollIds.value) return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to vote.")
            return
        }
        if (!isStreamConnected()) return
        val caps = selectedChannelCapabilities.value
        if (caps.isNotEmpty() && "cast-poll-vote" !in caps) {
            showModerationFeedback("You don't have permission to vote in this channel.")
            return
        }
        val existingOwn = poll.ownVoteForOption(optionId)
        if (existingOwn == null && poll.hasReachedMaxVotes()) {
            showModerationFeedback("Max votes reached (${poll.maxVotesAllowed}). Remove a vote first.")
            return
        }
        val gen = sessionGeneration
        val seq = (_pollSeqById[poll.id] ?: 0L) + 1L
        _pollSeqById[poll.id] = seq
        _pollRefreshJobs.remove(poll.id)?.cancel()
        _busyPollIds.update { it + poll.id }
        sessionScope.launch {
            try {
                val updatedJson = if (existingOwn != null && existingOwn.id.isNotBlank()) {
                    StreamBridge.removePollVote(messageId, poll.id, existingOwn.id).await<JsString>().toString()
                } else {
                    StreamBridge.castPollVote(messageId, poll.id, optionId).await<JsString>().toString()
                }
                if (gen != sessionGeneration) return@launch
                if (updatedJson.isNotBlank()) {
                    if (_pollSeqById[poll.id] == seq) {
                        patchPollInMessages(poll.id, updatedJson)
                    }
                } else {
                    showModerationFeedback("Couldn't update your vote. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) {
                    showModerationFeedback("Couldn't update your vote. Please try again.")
                }
            } finally {
                if (gen == sessionGeneration) _busyPollIds.update { it - poll.id }
            }
        }
    }

    fun addPollOption(pollId: String, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || pollId in _busyPollIds.value) return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to suggest options.")
            return
        }
        if (!isStreamConnected()) return
        val gen = sessionGeneration
        val seq = (_pollSeqById[pollId] ?: 0L) + 1L
        _pollSeqById[pollId] = seq
        _pollRefreshJobs.remove(pollId)?.cancel()
        _busyPollIds.update { it + pollId }
        sessionScope.launch {
            try {
                val updatedJson = StreamBridge.createPollOption(pollId, trimmed).await<JsString>().toString()
                if (gen != sessionGeneration) return@launch
                if (updatedJson.isNotBlank()) {
                    if (_pollSeqById[pollId] == seq) patchPollInMessages(pollId, updatedJson)
                } else {
                    showModerationFeedback("Couldn't add option. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) showModerationFeedback("Couldn't add option. Please try again.")
            } finally {
                if (gen == sessionGeneration) _busyPollIds.update { it - pollId }
            }
        }
    }

    fun addPollAnswer(messageId: String, pollId: String, answerText: String) {
        val trimmed = answerText.trim()
        if (trimmed.isEmpty() || pollId in _busyPollIds.value) return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to post poll comments.")
            return
        }
        if (!isStreamConnected()) return
        val gen = sessionGeneration
        val seq = (_pollSeqById[pollId] ?: 0L) + 1L
        _pollSeqById[pollId] = seq
        _pollRefreshJobs.remove(pollId)?.cancel()
        _busyPollIds.update { it + pollId }
        sessionScope.launch {
            try {
                val updatedJson = StreamBridge.addPollAnswer(messageId, pollId, trimmed).await<JsString>().toString()
                if (gen != sessionGeneration) return@launch
                if (updatedJson.isNotBlank()) {
                    if (_pollSeqById[pollId] == seq) patchPollInMessages(pollId, updatedJson)
                } else {
                    showModerationFeedback("Couldn't post poll comment.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) showModerationFeedback("Couldn't post poll comment.")
            } finally {
                if (gen == sessionGeneration) _busyPollIds.update { it - pollId }
            }
        }
    }

    fun closePoll(pollId: String) {
        if (pollId in _busyPollIds.value) return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to close this poll.")
            return
        }
        if (!isStreamConnected()) return
        val gen = sessionGeneration
        val seq = (_pollSeqById[pollId] ?: 0L) + 1L
        _pollSeqById[pollId] = seq
        _pollRefreshJobs.remove(pollId)?.cancel()
        _busyPollIds.update { it + pollId }
        sessionScope.launch {
            try {
                val updatedJson = StreamBridge.closePoll(pollId).await<JsString>().toString()
                if (gen != sessionGeneration) return@launch
                if (updatedJson.isNotBlank()) {
                    if (_pollSeqById[pollId] == seq) patchPollInMessages(pollId, updatedJson)
                    showModerationFeedback("Poll closed.")
                } else {
                    showModerationFeedback("Couldn't close poll.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration) showModerationFeedback("Couldn't close poll.")
            } finally {
                if (gen == sessionGeneration) _busyPollIds.update { it - pollId }
            }
        }
    }

    // ─── Voice Note Playback & Recording ─────────────────────────────────────

    private fun ensureAudioStateListener() {
        if (!isStreamBridgeReady()) return
        try {
            StreamBridge.onAudioStateChange { jsState ->
                _audioPlaybackState.value = VoiceAudioPlaybackState(
                    activeKey = jsState.activeKey.takeIf { it.isNotBlank() },
                    isPlaying = jsState.isPlaying,
                    isLoading = jsState.isLoading,
                    currentTimeSeconds = jsState.currentTime,
                    durationSeconds = jsState.duration,
                    playbackRate = jsState.playbackRate.toFloat().let { r -> if (r > 0f) r else 1f },
                    error = jsState.error.takeIf { it.isNotBlank() },
                )
            }
        } catch (_: Throwable) {
        }
    }

    fun toggleVoiceNotePlayback(
        attachmentKey: String,
        assetUrl: String,
        initialSeekFraction: Float,
        durationHintSeconds: Double = 0.0,
    ) {
        if (!isStreamBridgeReady()) return
        if (_isRecordingVoice.value || _isStartingVoiceRecording) return
        ensureAudioStateListener()
        try {
            StreamBridge.audioTogglePlay(
                attachmentKey,
                assetUrl,
                initialSeekFraction.toDouble(),
                durationHintSeconds,
            )
        } catch (_: Throwable) {
        }
    }

    fun seekVoiceNote(
        attachmentKey: String,
        fraction: Float,
        durationHintSeconds: Double = 0.0,
    ) {
        if (!isStreamBridgeReady()) return
        try {
            StreamBridge.audioSeek(attachmentKey, fraction.toDouble(), durationHintSeconds)
        } catch (_: Throwable) {
        }
    }

    fun cycleVoiceNoteRate() {
        val current = _audioPlaybackState.value.playbackRate
        val next = when {
            current < 1.4f -> 1.5f
            current < 1.9f -> 2.0f
            else -> 1.0f
        }
        _audioPlaybackState.update { it.copy(playbackRate = next) }
        if (isStreamBridgeReady()) {
            try {
                StreamBridge.audioSetRate(next.toDouble())
            } catch (_: Throwable) {
            }
        }
    }

    fun stopAllVoiceAudio() {
        _audioPlaybackState.value = VoiceAudioPlaybackState(
            playbackRate = _audioPlaybackState.value.playbackRate,
        )
        if (isStreamBridgeReady()) {
            try {
                StreamBridge.audioStopAll()
            } catch (_: Throwable) {
            }
        }
    }

    fun startVoiceRecording(inThread: Boolean = false) {
        if (_isRecordingVoice.value || _isSendingVoiceNote.value || _isStartingVoiceRecording) return
        val startChannelId = _selectedChannelId.value ?: return
        val startThreadParentId = if (inThread) _threadParentMessage.value?.id else null
        if (inThread && startThreadParentId == null) return
        if (!NetworkMonitor.isOnline.value) {
            showModerationFeedback("You're offline — reconnect to send voice notes.")
            return
        }
        if (!isStreamConnected()) {
            showModerationFeedback("Chat is still connecting — please try again in a moment.")
            return
        }
        stopAllVoiceAudio()
        _isStartingVoiceRecording = true
        _recordingInThread.value = inThread
        _recordingElapsedMs.value = 0L
        _recordingLiveSamples.value = emptyList()
        val gen = sessionGeneration
        _voiceRecordJob?.cancel()
        _voiceRecordJob = sessionScope.launch {
            try {
                val capJson = StreamBridge.startVoiceRecording { elapsedMs, level ->
                    if (gen == sessionGeneration && _isRecordingVoice.value) {
                        _recordingElapsedMs.value = elapsedMs.toLong().coerceAtLeast(0L)
                        _recordingLiveSamples.update { list ->
                            (list + level.toFloat().coerceIn(0.08f, 1f)).takeLast(40)
                        }
                    }
                }.await<JsString>().toString()
                if (gen != sessionGeneration ||
                    _selectedChannelId.value != startChannelId ||
                    (inThread && _threadParentMessage.value?.id != startThreadParentId)
                ) {
                    cancelVoiceRecording()
                    return@launch
                }
                val capObj = runCatching {
                    JsonInstanceProvider.json.parseToJsonElement(capJson).jsonObject
                }.getOrNull()
                val iosCompat = capObj?.get("isIosCompatible")?.jsonPrimitive?.content != "false"
                _recordingIsIosCompatible.value = iosCompat
                _isStartingVoiceRecording = false
                _isRecordingVoice.value = true
            } catch (e: CancellationException) {
                _isStartingVoiceRecording = false
                cancelVoiceRecording()
                throw e
            } catch (e: Throwable) {
                _isStartingVoiceRecording = false
                cancelVoiceRecording()
                if (gen == sessionGeneration && _selectedChannelId.value == startChannelId) {
                    val msg = e.message.orEmpty()
                    if (!msg.contains("cancelled", ignoreCase = true)) {
                        showModerationFeedback(
                            when {
                                msg.contains("NotAllowed", ignoreCase = true) || msg.contains("Permission", ignoreCase = true) ->
                                    "Microphone permission was denied. Enable microphone access in your browser settings."
                                msg.contains("NotFound", ignoreCase = true) ->
                                    "No microphone was found on this device."
                                else -> msg.ifBlank { "Unable to start voice recording." }
                            }
                        )
                    }
                }
            }
        }
    }

    fun cancelVoiceRecording() {
        _isStartingVoiceRecording = false
        _voiceRecordJob?.cancel()
        _voiceRecordJob = null
        _isRecordingVoice.value = false
        _recordingInThread.value = false
        _recordingElapsedMs.value = 0L
        _recordingLiveSamples.value = emptyList()
        _isSendingVoiceNote.value = false
        if (isStreamBridgeReady()) {
            try {
                StreamBridge.cancelVoiceRecording()
            } catch (_: Throwable) {
            }
        }
    }

    fun stopAndSendVoiceNote() {
        if (!_isRecordingVoice.value || _isSendingVoiceNote.value) return
        val channelId = _selectedChannelId.value ?: run {
            cancelVoiceRecording()
            return
        }
        val inThread = _recordingInThread.value
        val parentId = if (inThread) _threadParentMessage.value?.id else null
        if (inThread && parentId == null) {
            cancelVoiceRecording()
            return
        }
        val quotedTarget = if (!inThread) _replyingTo.value else null
        val quotedId = quotedTarget?.id
        if (!inThread && quotedTarget != null) _replyingTo.value = null
        val gen = sessionGeneration
        val seq = ++_voiceSendSeq
        _isSendingVoiceNote.value = true
        sessionScope.launch {
            try {
                val sent = StreamBridge
                    .stopVoiceRecordingAndSend(channelId, parentId, quotedId)
                    .await<JsChatMessage?>()
                if (gen != sessionGeneration) return@launch
                if (_selectedChannelId.value == channelId) {
                    _isRecordingVoice.value = false
                    _recordingInThread.value = false
                    _recordingElapsedMs.value = 0L
                    _recordingLiveSamples.value = emptyList()
                }
                if (sent != null) {
                    if (_selectedChannelId.value == channelId) {
                        _unreadDivider.value = null
                    }
                    if (parentId != null) {
                        if (_selectedChannelId.value == channelId && _threadParentMessage.value?.id == parentId) {
                            loadThreadReplies(channelId, parentId)
                        }
                        if (_selectedChannelId.value == channelId) {
                            loadMessages(channelId)
                        }
                    } else if (_hasMoreNewerMessages.value && _selectedChannelId.value == channelId) {
                        jumpToLatestMessages()
                    } else {
                        updateChannelMessages(channelId) { current ->
                            current.filterNot { it.id == sent.id } + sent
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (gen == sessionGeneration && _selectedChannelId.value == channelId) {
                    _isRecordingVoice.value = false
                    _recordingInThread.value = false
                    _recordingElapsedMs.value = 0L
                    _recordingLiveSamples.value = emptyList()
                    if (!inThread && quotedTarget != null && _replyingTo.value == null) {
                        _replyingTo.value = quotedTarget
                    }
                    showModerationFeedback(
                        e.message?.takeIf { it.isNotBlank() } ?: "Couldn't send voice note."
                    )
                }
            } finally {
                if (gen == sessionGeneration && seq == _voiceSendSeq) {
                    _isSendingVoiceNote.value = false
                }
            }
        }
    }

    // ─── Cross-Channel Search, Jump-to-Message & Mid-History Recovery ────────

    fun setSidebarSearchMode(mode: Int) {
        _sidebarSearchMode.value = mode.coerceIn(0, 1)
        if (mode == 1 && _crossChannelSearchQuery.value.isNotBlank()) {
            searchCrossChannelMessages(_crossChannelSearchQuery.value)
        }
    }

    fun setCrossChannelSearchQuery(query: String) {
        _crossChannelSearchQuery.value = query
        if (_sidebarSearchMode.value == 1) {
            searchCrossChannelMessages(query)
        }
    }

    fun searchCrossChannelMessages(query: String) {
        _crossSearchJob?.cancel()
        val seq = ++_crossSearchSeq
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _messageSearchHits.value = emptyList()
            _isSearchingMessages.value = false
            _messageSearchError.value = null
            return
        }
        if (!NetworkMonitor.isOnline.value || !isStreamConnected()) {
            _messageSearchHits.value = emptyList()
            _isSearchingMessages.value = false
            _messageSearchError.value = "Reconnect to search messages."
            return
        }
        val gen = sessionGeneration
        _isSearchingMessages.value = true
        _messageSearchError.value = null
        _crossSearchJob = sessionScope.launch {
            try {
                delay(300L)
                val hits = StreamBridge.searchMessages(trimmed).await<JsArray<JsMessageSearchHit>>()
                if (gen != sessionGeneration || seq != _crossSearchSeq) return@launch
                _messageSearchHits.value = (0 until hits.length).mapNotNull { idx ->
                    hits[idx]?.let { h ->
                        MessageSearchResult(
                            messageId = h.messageId,
                            channelId = h.channelId,
                            channelName = h.channelName,
                            parentId = h.parentId,
                            text = h.text,
                            userId = h.userId,
                            userName = h.userName,
                            userImage = h.userImage,
                            createdAt = h.createdAt,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration && seq == _crossSearchSeq) {
                    _messageSearchHits.value = emptyList()
                    _messageSearchError.value = "Couldn't search messages. Please try again."
                }
            } finally {
                if (gen == sessionGeneration && seq == _crossSearchSeq) {
                    _isSearchingMessages.value = false
                }
            }
        }
    }

    private fun pulseHighlightMessage(messageId: String) {
        _highlightedMessageId.value = messageId
        _jumpScrollTargetMessageId.value = messageId
        val gen = sessionGeneration
        _highlightClearJob?.cancel()
        _highlightClearJob = sessionScope.launch {
            delay(2200L)
            if (gen == sessionGeneration && _highlightedMessageId.value == messageId) {
                _highlightedMessageId.value = null
            }
        }
    }

    fun clearJumpScrollTarget() {
        _jumpScrollTargetMessageId.value = null
    }

    fun clearUnreadDivider() {
        _unreadDivider.value = null
    }

    /**
     * Jumps cleanly to any message (same channel or cross-channel, top-level or thread reply)
     * via `channel.query({ messages: { id_around } })`, tracks `hasMoreNewerMessages` to
     * prevent Stream's mid-history live-message trap, and pulses a 2.2s highlight.
     */
    fun jumpToMessage(channelId: String, messageId: String, parentId: String? = null) {
        if (channelId.isBlank() || messageId.isBlank()) return
        // Clear active in-channel search filter so target message is visible & scrollable
        _messageSearchQuery.value = ""
        _isMessageSearchOpen.value = false
        val normalizedParent = parentId?.takeIf { it.isNotBlank() }
        val switchedChannel = _selectedChannelId.value != channelId
        if (switchedChannel) {
            // Skip competing channel.watch(50) when jumping directly to a top-level message via id_around
            selectChannelInternal(channelId, skipMessageLoad = normalizedParent == null)
        }
        // Fast path if target message is already loaded in main window & not a thread reply
        if (normalizedParent == null && _messages.value.any { it.id == messageId }) {
            pulseHighlightMessage(messageId)
            return
        }
        if (!NetworkMonitor.isOnline.value || !isStreamConnected()) {
            showModerationFeedback("Reconnect to jump to older messages.")
            return
        }
        val gen = sessionGeneration
        _jumpJob?.cancel()
        _jumpJob = sessionScope.launch {
            var jumpSeq: Long? = null
            try {
                if (normalizedParent != null) {
                    // Open thread for parentId
                    val parentMsg = _messages.value.find { it.id == normalizedParent }
                        ?: StreamBridge.getMessageById(normalizedParent).await<JsChatMessage?>()
                    if (gen != sessionGeneration || _selectedChannelId.value != channelId) return@launch
                    if (parentMsg != null) {
                        openThread(parentMsg)
                        pulseHighlightMessage(messageId)
                    }
                    return@launch
                }
                _loadMessagesJob?.cancel()
                val seq = ++_loadMessagesSeq
                jumpSeq = seq
                _isLoadingMessages.value = true
                val around = StreamBridge.getMessagesAround(channelId, messageId, 25)
                    .await<JsMessagesAroundResult>()
                if (gen != sessionGeneration || _selectedChannelId.value != channelId || seq != _loadMessagesSeq) {
                    return@launch
                }
                val pageMsgs = (0 until around.messages.length).mapNotNull { around.messages[it] }
                _hasMoreNewerMessages.value = around.hasMoreNewer
                if (pageMsgs.isNotEmpty()) {
                    _messages.value = pageMsgs
                    if (!around.hasMoreNewer) {
                        messageCache[channelId] = pageMsgs
                    }
                }
                _isLoadingMessages.value = false
                pulseHighlightMessage(messageId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (gen == sessionGeneration &&
                    _selectedChannelId.value == channelId &&
                    (jumpSeq == null || jumpSeq == _loadMessagesSeq)
                ) {
                    _isLoadingMessages.value = false
                    showModerationFeedback("Couldn't jump to that message.")
                }
            }
        }
    }

    /**
     * Mid-history trap recovery: reloads the live tail (`limit: 50`) so newly sent and incoming
     * messages always render cleanly after jumping into older history.
     */
    fun jumpToLatestMessages() {
        val channelId = _selectedChannelId.value ?: return
        if (!NetworkMonitor.isOnline.value || !isStreamConnected()) {
            _hasMoreNewerMessages.value = false
            return
        }
        val gen = sessionGeneration
        _jumpJob?.cancel()
        _jumpJob = null
        _loadMessagesJob?.cancel()
        val seq = ++_loadMessagesSeq
        _loadMessagesJob = sessionScope.launch {
            try {
                val arr = StreamBridge.loadLatestMessages(channelId).await<JsArray<JsChatMessage>>()
                if (gen != sessionGeneration || _selectedChannelId.value != channelId || seq != _loadMessagesSeq) {
                    return@launch
                }
                val latest = (0 until arr.length).mapNotNull { arr[it] }
                _hasMoreNewerMessages.value = false
                messageCache[channelId] = latest
                _messages.value = latest
                _scrollToBottomNonce.value += 1
                refreshChannelSharedMedia(channelId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
            }
        }
    }

    /** Stops audio playback and cancels any active voice recording when navigating away from Chat. */
    fun onLeaveChat() {
        stopAllVoiceAudio()
        cancelVoiceRecording()
    }

    override fun onCleared() {
        stopAllVoiceAudio()
        cancelVoiceRecording()
        sessionGeneration++
        sessionJob.cancel()
        super.onCleared()
    }
}

