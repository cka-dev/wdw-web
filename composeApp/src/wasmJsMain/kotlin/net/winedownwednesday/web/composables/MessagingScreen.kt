package net.winedownwednesday.web.composables

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlexBox
import androidx.compose.foundation.layout.FlexDirection
import androidx.compose.foundation.layout.FlexWrap
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.domDataTransferOrNull
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import net.winedownwednesday.web.ui.icons.WdwIcons
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle.Companion.Italic
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.size.Scale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import net.winedownwednesday.web.JsChannelMember
import net.winedownwednesday.web.JsChatChannel
import net.winedownwednesday.web.JsChatMessage
import net.winedownwednesday.web.JsStreamUser
import net.winedownwednesday.web.data.Member
import net.winedownwednesday.web.data.network.JsonInstanceProvider
import net.winedownwednesday.web.data.network.NetworkMonitor
import net.winedownwednesday.web.composables.chat.ChannelReadState
import net.winedownwednesday.web.composables.chat.ChatAttachment
import net.winedownwednesday.web.composables.chat.ChatPollData
import net.winedownwednesday.web.composables.chat.LightboxPhotoItem
import net.winedownwednesday.web.composables.chat.MessageSearchResult
import net.winedownwednesday.web.composables.chat.VoiceAudioPlaybackState
import net.winedownwednesday.web.composables.chat.VoiceNoteData
import net.winedownwednesday.web.composables.chat.WdwChannelInfoModal
import net.winedownwednesday.web.composables.chat.WdwCreatePollModal
import net.winedownwednesday.web.composables.chat.WdwEmojiCatalog
import net.winedownwednesday.web.composables.chat.WdwEmojiPickerPanel
import net.winedownwednesday.web.composables.chat.WdwMultiPhotoLightboxModal
import net.winedownwednesday.web.composables.chat.WdwPhotoMosaicGrid
import net.winedownwednesday.web.composables.chat.WdwPinnedMessageBanner
import net.winedownwednesday.web.composables.chat.WdwPollCard
import net.winedownwednesday.web.composables.chat.WdwQuickSwitcherModal
import net.winedownwednesday.web.composables.chat.WdwReactionCodec
import net.winedownwednesday.web.composables.chat.WdwReadReceiptAvatarStack
import net.winedownwednesday.web.composables.chat.WdwShareCardPickerModal
import net.winedownwednesday.web.composables.chat.WdwSharedEventBubbleCard
import net.winedownwednesday.web.composables.chat.WdwSharedWineBubbleCard
import net.winedownwednesday.web.composables.chat.WdwUnreadDivider
import net.winedownwednesday.web.composables.chat.WdwVoiceNoteBubble
import net.winedownwednesday.web.composables.chat.WdwVoiceRecorderBar
import net.winedownwednesday.web.composables.chat.extractSafeHttpsHost
import net.winedownwednesday.web.composables.chat.isSafeChatHttpsUrl
import net.winedownwednesday.web.composables.chat.parseChatAttachments
import net.winedownwednesday.web.composables.chat.parseChatPollJson
import net.winedownwednesday.web.composables.chat.sanitizeChatHttpsUrl
import net.winedownwednesday.web.viewmodels.MessagingViewModel
import org.koin.compose.koinInject

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.appendVinoRewriteMenu(
    enabled: Boolean,
    getText: () -> String,
    onRewrite: (instruction: String) -> Unit,
): Modifier = appendTextContextMenuComponents {
    if (enabled) {
        separator()
        wdwAction(
            key = VINO_IMPROVE_KEY,
            label = "Improve with Vino",
            icon = WdwIcons.AutoAwesome,
            badge = "Vino",
            isAccent = true,
        ) {
            if (getText().length >= 10) {
                onRewrite("improve")
            }
            close()
        }
        wdwAction(
            key = VINO_WINE_FLAIR_KEY,
            label = "Add Wine Flair",
            icon = WdwIcons.WineBar,
            badge = "Vino",
            isAccent = true,
        ) {
            if (getText().length >= 10) {
                onRewrite("wine_flair")
            }
            close()
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
private fun extractDragDataTransfer(event: DragAndDropEvent): org.w3c.dom.DataTransfer? =
    event.transferData?.domDataTransferOrNull

/**
 * Observes stationary double-clicks in [PointerEventPass.Initial] without consuming events,
 * so double-clicking chat message bubbles fires a quick cheers reaction even when text is
 * wrapped in [SelectionContainer] (while preserving drag-to-select and single-click links).
 */
private fun Modifier.wdwObserveDoubleClick(
    enabled: Boolean,
    key: Any?,
    onDoubleClick: () -> Unit,
): Modifier = if (!enabled) this else pointerInput(key) {
    var lastTapTimeMs = 0L
    var lastTapPos = androidx.compose.ui.geometry.Offset.Zero
    awaitPointerEventScope {
        while (true) {
            val downEvent = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            val down = downEvent.changes.firstOrNull { it.pressed && !it.previousPressed } ?: continue
            val downPos = down.position
            val downTime = down.uptimeMillis
            var movedTooFar = false
            var releasedPos = downPos
            var releasedTime = downTime
            while (true) {
                val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                val change = ev.changes.firstOrNull { it.id == down.id } ?: break
                if ((change.position - downPos).getDistance() > 14f) {
                    movedTooFar = true
                }
                if (!change.pressed) {
                    releasedPos = change.position
                    releasedTime = change.uptimeMillis
                    break
                }
            }
            if (!movedTooFar && (releasedTime - downTime) < 350L) {
                val sinceLast = releasedTime - lastTapTimeMs
                val distFromLast = (releasedPos - lastTapPos).getDistance()
                if (sinceLast in 1L..380L && distFromLast <= 28f) {
                    lastTapTimeMs = 0L
                    onDoubleClick()
                } else {
                    lastTapTimeMs = releasedTime
                    lastTapPos = releasedPos
                }
            } else {
                lastTapTimeMs = 0L
            }
        }
    }
}

@JsFun(
    """(dt) => {
    if (!dt) return false;
    if (dt.files && dt.files.length > 0) return true;
    if (!dt.types) return false;
    for (let i = 0; i < dt.types.length; i++) {
        if (dt.types[i] === 'Files') return true;
    }
    return false;
}"""
)
private external fun isFileDragTransfer(dt: org.w3c.dom.DataTransfer): Boolean

val LocalMembers = androidx.compose.runtime.compositionLocalOf<List<Member?>> { emptyList() }
val LocalChannelMembers = androidx.compose.runtime.compositionLocalOf<List<JsChannelMember>> { emptyList() }
private val LocalTodayDateKey = androidx.compose.runtime.compositionLocalOf { "" }

data class ChatParityCallbacks(
    val currentUserKey: String? = null,
    val audioPlaybackStateFlow: StateFlow<VoiceAudioPlaybackState> = MutableStateFlow(VoiceAudioPlaybackState()),
    val isRecordingVoiceFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val recordingInThreadFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val recordingElapsedMsFlow: StateFlow<Long> = MutableStateFlow(0L),
    val recordingLiveSamplesFlow: StateFlow<List<Float>> = MutableStateFlow(emptyList()),
    val recordingIsIosCompatibleFlow: StateFlow<Boolean> = MutableStateFlow(true),
    val isSendingVoiceNoteFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val busyPollIdsFlow: StateFlow<Set<String>> = MutableStateFlow(emptySet()),
    val channelCapabilitiesFlow: StateFlow<Set<String>> = MutableStateFlow(emptySet()),
    val channelReadStatesFlow: StateFlow<List<ChannelReadState>> = MutableStateFlow(emptyList()),
    val pinnedMessagesFlow: StateFlow<List<JsChatMessage>> = MutableStateFlow(emptyList()),
    val hasMoreNewerMessagesFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val highlightedMessageIdFlow: StateFlow<String?> = MutableStateFlow(null),
    val jumpScrollTargetMessageIdFlow: StateFlow<String?> = MutableStateFlow(null),
    val scrollToBottomNonceFlow: StateFlow<Int> = MutableStateFlow(0),
    val unreadDividerFlow: StateFlow<MessagingViewModel.UnreadDividerInfo?> = MutableStateFlow(null),
    val isSavingEditFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val sidebarSearchModeFlow: StateFlow<Int> = MutableStateFlow(0),
    val crossChannelSearchQueryFlow: StateFlow<String> = MutableStateFlow(""),
    val messageSearchHitsFlow: StateFlow<List<MessageSearchResult>> = MutableStateFlow(emptyList()),
    val isSearchingMessagesFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val messageSearchErrorFlow: StateFlow<String?> = MutableStateFlow(null),
    val channelDraftsFlow: StateFlow<Map<String, String>> = MutableStateFlow(emptyMap()),
    val onNavigateToWineById: (Long) -> Unit = {},
    val onNavigateToEventById: (Long) -> Unit = {},
    val onToggleVoicePlay: (String, String, Float, Double) -> Unit = { _, _, _, _ -> },
    val onSeekVoice: (String, Float, Double) -> Unit = { _, _, _ -> },
    val onCycleVoiceRate: () -> Unit = {},
    val onStartVoiceRecording: (inThread: Boolean) -> Unit = {},
    val onCancelVoiceRecording: () -> Unit = {},
    val onStopAndSendVoiceNote: () -> Unit = {},
    val onOpenShareCardPicker: (inThread: Boolean) -> Unit = {},
    val onOpenCreatePoll: (inThread: Boolean) -> Unit = {},
    val onTogglePollVote: (String, ChatPollData, String) -> Unit = { _, _, _ -> },
    val onAddPollOption: (String, String) -> Unit = { _, _ -> },
    val onAddPollAnswer: (String, String, String) -> Unit = { _, _, _ -> },
    val onClosePoll: (String) -> Unit = {},
    val onOpenLightbox: (List<LightboxPhotoItem>, Int) -> Unit = { _, _ -> },
    val onOpenChannelInfo: (initialTab: Int) -> Unit = {},
    val onJumpToMessage: (channelId: String, messageId: String, parentId: String?) -> Unit = { _, _, _ -> },
    val onJumpToLatest: () -> Unit = {},
    val onClearJumpScrollTarget: () -> Unit = {},
    val onClearUnreadDivider: () -> Unit = {},
    val onToggleReaction: (messageId: String, emojiOrType: String) -> Unit = { _, _ -> },
    val onFlagMessage: (messageId: String) -> Unit = {},
    val onSendMultiImages: (String, List<org.w3c.files.File>, Boolean) -> Unit = { _, _, _ -> },
    val onStartQuickEditLastOwn: () -> Boolean = { false },
    val onSidebarSearchModeChange: (Int) -> Unit = {},
    val onCrossChannelSearchQueryChange: (String) -> Unit = {},
)

val LocalChatParity = androidx.compose.runtime.compositionLocalOf { ChatParityCallbacks() }

private data class MentionEntry(
    val id: String,
    val name: String,
    val imageUrl: String,
    val isBot: Boolean = false,
    val isAll: Boolean = false,
)

data class ModerationCallbacks(
    val currentUserId: String? = null,
    val blockedUserIds: List<String> = emptyList(),
    val blockedUserProfiles: List<JsStreamUser> = emptyList(),
    val isModerationLoadingFlow: StateFlow<Boolean> = MutableStateFlow(false),
    val onBlock: (targetUserId: String) -> Unit = {},
    val onUnblock: (targetUserId: String) -> Unit = {},
    val onReport: (targetUserId: String, reason: String?, category: String) -> Unit = { _, _, _ -> },
    val fetchBlockedUserProfiles: () -> Unit = {}
)

val LocalModeration = androidx.compose.runtime.compositionLocalOf { ModerationCallbacks() }

// ─── AI Feature Callbacks (provided at MessagingScreen level) ───────────────
data class AiCallbacks(
    val smartRepliesFlow: StateFlow<List<String>> = MutableStateFlow(emptyList()),
    val onSendSmartReply: (String) -> Unit = {},
    val onClearSmartReplies: () -> Unit = {},
    val aiRewriteStateFlow: StateFlow<MessagingViewModel.AiRewriteState> =
        MutableStateFlow(MessagingViewModel.AiRewriteState.Idle),
    val onRewriteMessage: (String, String, (String) -> Unit) -> Unit = { _, _, _ -> },
    val onUndoRewrite: () -> String? = { null },
    val onClearRewriteState: () -> Unit = {},
    val catchUpStateFlow: StateFlow<MessagingViewModel.CatchUpState> =
        MutableStateFlow(MessagingViewModel.CatchUpState.Hidden),
    val onSummarize: () -> Unit = {},
    val onDismissCatchUp: () -> Unit = {},
    val translationsFlow: StateFlow<Map<String, MessagingViewModel.TranslationResult>> =
        MutableStateFlow(emptyMap()),
    val onTranslate: (String, String) -> Unit = { _, _ -> },
    val onClearTranslation: (String) -> Unit = {},
    val vinoCardsByMessageIdFlow: StateFlow<Map<String, List<MessagingViewModel.VinoCard>>> =
        MutableStateFlow(emptyMap()),
    val vinoActionsByMessageIdFlow: StateFlow<Map<String, MessagingViewModel.VinoAction>> =
        MutableStateFlow(emptyMap()),
    val vinoRsvpLoadingFlow: StateFlow<Set<String>> = MutableStateFlow(emptySet()),
    val vinoRsvpDraftGuestsFlow: StateFlow<Map<String, Int>> = MutableStateFlow(emptyMap()),
    val onUpdateVinoRsvpGuests: (messageId: String, guestsCount: Int) -> Unit = { _, _ -> },
    val onClearVinoCards: () -> Unit = {},
    val onNavigateToEvent: (eventName: String) -> Unit = {},
    val onNavigateToWine: (wineName: String) -> Unit = {},
    val onSubmitVinoRsvp: (messageId: String, eventId: Long, guestsCount: Int) -> Unit =
        { _, _, _ -> },
    val onDismissVinoRsvp: (messageId: String) -> Unit = {}
)

val LocalAi = androidx.compose.runtime.compositionLocalOf { AiCallbacks() }

private class ThreadPanelParams(
    val viewModel: MessagingViewModel,
    val selectedChannelId: String?,
    val parentMessage: JsChatMessage,
    val currentUserId: String?,
    val isGroupChannel: Boolean,
    val isCompactLayout: Boolean,
    val onComposerFocusChange: (Boolean) -> Unit,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ThreadPanelParams) return false
        return viewModel === other.viewModel &&
            selectedChannelId == other.selectedChannelId &&
            parentMessage === other.parentMessage &&
            currentUserId == other.currentUserId &&
            isGroupChannel == other.isGroupChannel &&
            isCompactLayout == other.isCompactLayout
    }

    override fun hashCode(): Int {
        var result = viewModel.hashCode()
        result = 31 * result + (selectedChannelId?.hashCode() ?: 0)
        result = 31 * result + parentMessage.id.hashCode()
        result = 31 * result + (currentUserId?.hashCode() ?: 0)
        result = 31 * result + isGroupChannel.hashCode()
        result = 31 * result + isCompactLayout.hashCode()
        return result
    }
}

@Composable
private fun ChatLoadingSkeleton(
    isCompactScreen: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ShimmerHost {
            Row(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Column(
                    modifier = Modifier
                        .weight(if (isCompactScreen) 1f else 0.3f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    repeat(6) { ChatChannelSkeleton() }
                }
                if (!isCompactScreen) {
                    Spacer(Modifier.width(16.dp))
                    Column(
                        modifier = Modifier.weight(0.7f).fillMaxHeight(),
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        ChatMessageSkeleton(isOwn = false)
                        ChatMessageSkeleton(isOwn = true)
                        ChatMessageSkeleton(isOwn = false)
                        ChatMessageSkeleton(isOwn = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileIncompleteChatOverlay(
    message: String?,
    onCompleteProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = wdwAccentSurface(isDark),
                modifier = Modifier.size(80.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = WdwIcons.Chat,
                        contentDescription = null,
                        tint = wdwAccentColor(isDark),
                        modifier = Modifier.size(40.dp),
                    )
                }
            }
            Text(
                text = "Complete Your Profile",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = message?.takeIf { it.isNotBlank() }
                    ?: "Complete your profile and verify your email to join Bubbly Chat.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onCompleteProfile,
                colors = wdwPrimaryButtonColors(isDark),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 320.dp)
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = "Complete Profile",
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagingScreen(
    isCompactScreen: Boolean,
    isProfileIncomplete: Boolean = false,
    didResolveProfile: Boolean = true,
    onOpenOnboarding: () -> Unit = {},
    onNavigateToEvents: (eventName: String) -> Unit = {},
    onNavigateToWines: (wineName: String) -> Unit = {},
    onNavigateToEventById: (eventId: Long) -> Unit = {},
    onNavigateToWineById: (wineId: Long) -> Unit = {},
) {
    val flags = LocalFeatureFlags.current
    val viewModel: MessagingViewModel = koinInject()
    val authVm: net.winedownwednesday.web.viewmodels.AuthPageViewModel = koinInject()
    val profile by authVm.profileData.collectAsStateWithLifecycle()
    val isFetchingProfile by authVm.isFetchingProfile.collectAsStateWithLifecycle()
    val profileFetchFailed by authVm.profileFetchFailed.collectAsStateWithLifecycle()
    val userEmail by authVm.email.collectAsStateWithLifecycle()
    val isOnline by NetworkMonitor.isOnline.collectAsStateWithLifecycle()
    val profileIncompleteError by viewModel.profileIncompleteError.collectAsStateWithLifecycle()
    val vinoRsvpProfileIncompleteMessage by viewModel.vinoRsvpProfileIncompleteMessage.collectAsStateWithLifecycle()

    val currentProfile = profile
    val effectiveProfileIncomplete = isProfileIncomplete || (
        flags.onboardingEnforcement &&
            currentProfile != null &&
            !currentProfile.isEffectivelyOnboardingComplete
    )
    val effectiveDidResolveProfile = didResolveProfile || currentProfile != null

    // Auto-reconnect Stream Chat immediately when profile graduates from incomplete -> complete
    // OR on returning to MessagingScreen after clearing a server 403 profile_incomplete error.
    var wasProfileIncomplete by remember { mutableStateOf(effectiveProfileIncomplete) }
    LaunchedEffect(effectiveProfileIncomplete, effectiveDidResolveProfile, profileIncompleteError) {
        if (!effectiveProfileIncomplete &&
            effectiveDidResolveProfile &&
            (wasProfileIncomplete || profileIncompleteError != null)
        ) {
            viewModel.clearProfileIncompleteAndReconnect()
            viewModel.fetchBlockedUsers()
        }
        wasProfileIncomplete = effectiveProfileIncomplete
    }

    // ── Onboarding enforcement gate (pre-connect & mid-session 403 profile_incomplete) ──
    if (flags.onboardingEnforcement) {
        when {
            currentProfile == null && isFetchingProfile -> {
                ChatLoadingSkeleton(isCompactScreen = isCompactScreen)
                return
            }
            currentProfile == null && profileFetchFailed -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    OfflineOrErrorState(
                        title = if (!isOnline) "You're offline" else "Couldn't load your profile",
                        subtitle = if (!isOnline) {
                            "Connect to the internet to verify your profile and open Bubbly Chat."
                        } else {
                            "Please check your connection and try again."
                        },
                        onRetry = {
                            if (userEmail.isNotBlank()) {
                                authVm.fetchProfile(userEmail, force = true)
                            }
                        },
                    )
                }
                return
            }
        }
    }

    if (effectiveProfileIncomplete || profileIncompleteError != null) {
        ProfileIncompleteChatOverlay(
            message = profileIncompleteError,
            onCompleteProfile = onOpenOnboarding,
        )
        return
    }

    val streamToken by viewModel.streamToken.collectAsStateWithLifecycle()
    val effectiveCurrentUserId by viewModel.effectiveCurrentUserId.collectAsStateWithLifecycle()
    val currentUserId = streamToken?.userId ?: effectiveCurrentUserId
    val channelMembers by viewModel.channelMembers.collectAsStateWithLifecycle()
    val todayDateKey by viewModel.todayDateKey.collectAsStateWithLifecycle()
    val isConnecting by viewModel.isConnecting.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val channels by viewModel.channels.collectAsStateWithLifecycle()
    val isLoadingChannels by viewModel.isLoadingChannels.collectAsStateWithLifecycle()
    val selectedChannelId by viewModel.selectedChannelId.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val threadParentMessage by viewModel.threadParentMessage.collectAsStateWithLifecycle()
    val membersList by viewModel.members.collectAsStateWithLifecycle()
    val blockedEmails by viewModel.blockedEmails.collectAsStateWithLifecycle()
    val showNewChatDialog by viewModel.showNewChatDialog.collectAsStateWithLifecycle()
    val showSettingsDialog by viewModel.showSettingsDialog.collectAsStateWithLifecycle()
    val isChannelInfoOpen by viewModel.isChannelInfoOpen.collectAsStateWithLifecycle()
    val channelInfoInitialTab by viewModel.channelInfoInitialTab.collectAsStateWithLifecycle()
    val isShareCardPickerOpen by viewModel.isShareCardPickerOpen.collectAsStateWithLifecycle()
    val isCreatePollOpen by viewModel.isCreatePollOpen.collectAsStateWithLifecycle()
    val showQuickSwitcher by viewModel.showQuickSwitcher.collectAsStateWithLifecycle()
    val lightboxPhotos by viewModel.lightboxPhotos.collectAsStateWithLifecycle()
    val rootScope = rememberCoroutineScope()

    // Stop audio playback & release microphone if user navigates away from Bubbly Chat
    DisposableEffect(viewModel) {
        onDispose { viewModel.onLeaveChat() }
    }

    // Compact ThreadPanel LIFO Escape dismissal (lower priority than pickers/recording/modals)
    WdwOverlayEscapeHandler(
        enabled = isCompactScreen && threadParentMessage != null,
        priority = 20,
        onDismiss = { viewModel.closeThread() },
    )

    // Route-scoped chat keyboard shortcuts (isolated host so dialog/recording state doesn't recompose root)
    ChatShortcutsRegistrationHost(
        viewModel = viewModel,
        selectedChannelId = selectedChannelId,
        baseModalOpen = showNewChatDialog || showSettingsDialog || isChannelInfoOpen ||
            isShareCardPickerOpen || isCreatePollOpen || showQuickSwitcher || lightboxPhotos != null,
    )

    // Chat Settings Dialog (isolated collection scope so blocked-profile updates don't recompose root)
    if (showSettingsDialog) {
        ChatSettingsDialogHost(
            viewModel = viewModel,
            onDismiss = { viewModel.setShowSettingsDialog(false) },
        )
    }

    // Isolated dialog hosts — survive 840dp resizes, LazyColumn recycling, & tab switches
    ReportUserDialogHost(viewModel = viewModel)
    UnblockChannelDialogHost(viewModel = viewModel)
    DeleteChannelDialogHost(viewModel = viewModel, channels = channels)

    LaunchedEffect(Unit) {
        viewModel.connectToChat()
        viewModel.fetchBlockedUsers()
    }

    LaunchedEffect(todayDateKey) {
        kotlinx.coroutines.delay(jsMsUntilLocalMidnight().toLong())
        viewModel.refreshTodayDateKey()
    }

    val moderationCallbacks = remember(
        viewModel,
        currentUserId,
        blockedEmails,
    ) {
        ModerationCallbacks(
            currentUserId = currentUserId,
            blockedUserIds = blockedEmails,
            isModerationLoadingFlow = viewModel.moderationLoading,
            onBlock = { userId -> viewModel.blockUser(userId) },
            onUnblock = { userId -> viewModel.unblockUser(userId) },
            onReport = { userId, reason, category ->
                viewModel.flagUser(userId, reason, category)
            },
            fetchBlockedUserProfiles = { viewModel.fetchBlockedUserProfiles() }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val aiCallbacks = remember(viewModel, onNavigateToEvents, onNavigateToWines) {
            AiCallbacks(
                smartRepliesFlow = viewModel.smartReplies,
                onSendSmartReply = { viewModel.sendSmartReply(it) },
                onClearSmartReplies = { viewModel.clearSmartReplies() },
                aiRewriteStateFlow = viewModel.aiRewriteState,
                onRewriteMessage = { text, instr, cb -> viewModel.rewriteMessage(text, instr, cb) },
                onUndoRewrite = { viewModel.undoRewrite() },
                onClearRewriteState = { viewModel.clearRewriteState() },
                catchUpStateFlow = viewModel.catchUpState,
                onSummarize = { viewModel.summarizeThread() },
                onDismissCatchUp = { viewModel.dismissCatchUp() },
                translationsFlow = viewModel.translations,
                onTranslate = { id, text -> viewModel.translateMessage(id, text) },
                onClearTranslation = { viewModel.clearTranslation(it) },
                vinoCardsByMessageIdFlow = viewModel.vinoCardsByMessageId,
                vinoActionsByMessageIdFlow = viewModel.vinoActionsByMessageId,
                vinoRsvpLoadingFlow = viewModel.vinoRsvpLoading,
                vinoRsvpDraftGuestsFlow = viewModel.vinoRsvpDraftGuests,
                onUpdateVinoRsvpGuests = { msgId, guests ->
                    viewModel.setVinoRsvpDraftGuests(msgId, guests)
                },
                onClearVinoCards = { viewModel.clearVinoCards() },
                onNavigateToEvent = onNavigateToEvents,
                onNavigateToWine = onNavigateToWines,
                onSubmitVinoRsvp = { msgId, evId, guests ->
                    viewModel.submitVinoRsvp(msgId, evId, guests)
                },
                onDismissVinoRsvp = { msgId ->
                    viewModel.dismissVinoRsvp(msgId)
                }
            )
        }
        val chatParityCallbacks = remember(
            viewModel,
            currentUserId,
            onNavigateToWineById,
            onNavigateToEventById,
        ) {
            ChatParityCallbacks(
                currentUserKey = currentUserId,
                audioPlaybackStateFlow = viewModel.audioPlaybackState,
                isRecordingVoiceFlow = viewModel.isRecordingVoice,
                recordingInThreadFlow = viewModel.recordingInThread,
                recordingElapsedMsFlow = viewModel.recordingElapsedMs,
                recordingLiveSamplesFlow = viewModel.recordingLiveSamples,
                recordingIsIosCompatibleFlow = viewModel.recordingIsIosCompatible,
                isSendingVoiceNoteFlow = viewModel.isSendingVoiceNote,
                busyPollIdsFlow = viewModel.busyPollIds,
                channelCapabilitiesFlow = viewModel.selectedChannelCapabilities,
                channelReadStatesFlow = viewModel.selectedChannelReadStates,
                pinnedMessagesFlow = viewModel.pinnedMessages,
                hasMoreNewerMessagesFlow = viewModel.hasMoreNewerMessages,
                highlightedMessageIdFlow = viewModel.highlightedMessageId,
                jumpScrollTargetMessageIdFlow = viewModel.jumpScrollTargetMessageId,
                scrollToBottomNonceFlow = viewModel.scrollToBottomNonce,
                unreadDividerFlow = viewModel.unreadDivider,
                isSavingEditFlow = viewModel.isSavingEdit,
                sidebarSearchModeFlow = viewModel.sidebarSearchMode,
                crossChannelSearchQueryFlow = viewModel.crossChannelSearchQuery,
                messageSearchHitsFlow = viewModel.messageSearchHits,
                isSearchingMessagesFlow = viewModel.isSearchingMessages,
                messageSearchErrorFlow = viewModel.messageSearchError,
                channelDraftsFlow = viewModel.channelDrafts,
                onNavigateToWineById = onNavigateToWineById,
                onNavigateToEventById = onNavigateToEventById,
                onToggleVoicePlay = { key, url, frac, dur ->
                    viewModel.toggleVoiceNotePlayback(key, url, frac, dur)
                },
                onSeekVoice = { key, frac, dur -> viewModel.seekVoiceNote(key, frac, dur) },
                onCycleVoiceRate = { viewModel.cycleVoiceNoteRate() },
                onStartVoiceRecording = { inThread -> viewModel.startVoiceRecording(inThread) },
                onCancelVoiceRecording = { viewModel.cancelVoiceRecording() },
                onStopAndSendVoiceNote = { viewModel.stopAndSendVoiceNote() },
                onOpenShareCardPicker = { inThread -> viewModel.openShareCardPicker(inThread) },
                onOpenCreatePoll = { inThread -> viewModel.openCreatePoll(inThread) },
                onTogglePollVote = { msgId, poll, optId -> viewModel.togglePollVote(msgId, poll, optId) },
                onAddPollOption = { pollId, text -> viewModel.addPollOption(pollId, text) },
                onAddPollAnswer = { msgId, pollId, ans -> viewModel.addPollAnswer(msgId, pollId, ans) },
                onClosePoll = { pollId -> viewModel.closePoll(pollId) },
                onOpenLightbox = { photos, idx -> viewModel.openLightbox(photos, idx) },
                onOpenChannelInfo = { tab -> viewModel.openChannelInfo(tab) },
                onJumpToMessage = { chId, msgId, pId -> viewModel.jumpToMessage(chId, msgId, pId) },
                onJumpToLatest = { viewModel.jumpToLatestMessages() },
                onClearJumpScrollTarget = { viewModel.clearJumpScrollTarget() },
                onClearUnreadDivider = { viewModel.clearUnreadDivider() },
                onToggleReaction = { msgId, emojiOrType -> viewModel.toggleReaction(msgId, emojiOrType) },
                onFlagMessage = { msgId -> viewModel.flagMessage(msgId) },
                onSendMultiImages = { text, files, inThread -> viewModel.sendMultiImageMessage(text, files, inThread) },
                onStartQuickEditLastOwn = { viewModel.startQuickEditLastOwnMessage() },
                onSidebarSearchModeChange = { viewModel.setSidebarSearchMode(it) },
                onCrossChannelSearchQueryChange = { viewModel.setCrossChannelSearchQuery(it) },
            )
        }
        CompositionLocalProvider(
            LocalMembers provides membersList,
            LocalChannelMembers provides channelMembers,
            LocalModeration provides moderationCallbacks,
            LocalAi provides aiCallbacks,
            LocalChatParity provides chatParityCallbacks,
            LocalTodayDateKey provides todayDateKey
        ) {
            // Hoisted profile popover lives inside LocalMembers / LocalModeration scope
            ProfilePopoverHost(
                viewModel = viewModel,
                currentUserId = currentUserId,
            )

            when {
                isConnecting && channels.isEmpty() -> {
                    ChatLoadingSkeleton(isCompactScreen = isCompactScreen)
                }

                error != null && channels.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        OfflineOrErrorState(
                            title = "Couldn't connect to chat",
                            subtitle = error ?: "Please check your internet connection.",
                            onRetry = { viewModel.connectToChat() },
                        )
                    }
                }

                streamToken != null || channels.isNotEmpty() -> {
                    val isVinoDm = remember(selectedChannelId, channels) {
                        viewModel.isVinoDmChannel()
                    }
                    val isGroupChannel = remember(selectedChannelId, channels) {
                        channels.find { it.id == selectedChannelId }?.isDirectMessage == false
                    }
                    val focusManager = LocalFocusManager.current
                    var isThreadComposerFocused by remember { mutableStateOf(false) }
                    val isCompactThreadOpen = isCompactScreen && threadParentMessage != null
                    LaunchedEffect(isCompactThreadOpen, threadParentMessage?.id) {
                        if (isCompactThreadOpen && !isThreadComposerFocused) {
                            try {
                                focusManager.clearFocus()
                            } catch (_: Throwable) {
                                // Ignore if focus tree is detached
                            }
                        }
                    }
                    val sharedThreadPanel = remember {
                        movableContentOf<ThreadPanelParams> { params ->
                            val composerFocusRequester = remember { FocusRequester() }
                            var isComposerFocused by remember { mutableStateOf(false) }
                            var lastLayoutKey by remember { mutableStateOf(params.isCompactLayout) }
                            var shouldRestoreFocus by remember { mutableStateOf(false) }
                            if (params.isCompactLayout != lastLayoutKey) {
                                if (isComposerFocused) {
                                    shouldRestoreFocus = true
                                }
                                lastLayoutKey = params.isCompactLayout
                            }
                            LaunchedEffect(params.isCompactLayout, shouldRestoreFocus) {
                                if (shouldRestoreFocus) {
                                    shouldRestoreFocus = false
                                    try {
                                        composerFocusRequester.requestFocus()
                                    } catch (_: Throwable) {
                                        // Ignore if detached before focus restoration
                                    }
                                }
                            }
                            ThreadPanelHost(
                                viewModel = params.viewModel,
                                selectedChannelId = params.selectedChannelId,
                                parentMessage = params.parentMessage,
                                currentUserId = params.currentUserId,
                                isGroupChannel = params.isGroupChannel,
                                composerFieldModifier = Modifier
                                    .focusRequester(composerFocusRequester)
                                    .onFocusChanged {
                                        isComposerFocused = it.hasFocus
                                        params.onComposerFocusChange(it.hasFocus)
                                    },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxSize()) {
                        ChatLayout(
                            isCompactScreen = isCompactScreen,
                            channels = channels,
                            isLoadingChannels = isLoadingChannels,
                            messagesFlow = viewModel.messages,
                            isLoadingMessagesFlow = viewModel.isLoadingMessages,
                            messagesLoadErrorFlow = viewModel.messagesLoadError,
                            selectedChannelId = selectedChannelId,
                            currentUserId = currentUserId,
                            isAdmin = isAdmin,
                            replyingToFlow = viewModel.replyingTo,
                            editingMessageFlow = viewModel.editingMessage,
                            typingUsersFlow = viewModel.typingUsers,
                            vinoRespondingFlow = viewModel.vinoResponding,
                            notificationsEnabledFlow = viewModel.notificationsEnabled,
                            channelSearchQueryFlow = viewModel.channelSearchQuery,
                            messageSearchQueryFlow = viewModel.messageSearchQuery,
                            isMessageSearchOpenFlow = viewModel.isMessageSearchOpen,
                            channelDraftsFlow = viewModel.channelDrafts,
                            channelPendingFilesFlow = viewModel.channelPendingFiles,
                            editingDraftTextFlow = viewModel.editingDraftText,
                            uploadingFileChannelsFlow = viewModel.uploadingFileChannels,
                            channelComposerResetNonceFlow = viewModel.channelComposerResetNonce,
                            blockedExpandedFlow = viewModel.blockedExpanded,
                            onBlockedExpandedChange = { viewModel.setBlockedExpanded(it) },
                            onRequestUnblockChannel = { viewModel.setUnblockTarget(it) },
                            onRequestDeleteChannel = { viewModel.setDeleteConfirmChannelId(it) },
                            forwardingMessageFlow = viewModel.forwardingMessage,
                            onForwardingMessageChange = { viewModel.setForwardingMessage(it) },
                            lightboxImageUrlFlow = viewModel.lightboxImageUrl,
                            onLightboxImageUrlChange = { viewModel.setLightboxImageUrl(it) },
                            showClearConfirmFlow = viewModel.showClearConfirm,
                            onShowClearConfirmChange = { viewModel.setShowClearConfirm(it) },
                            isChannelInfoOpenFlow = viewModel.isChannelInfoOpen,
                            onChannelInfoOpenChange = { viewModel.setChannelInfoOpen(it) },
                            isGifPanelOpenFlow = viewModel.isGifPanelOpen,
                            onGifPanelOpenChange = { viewModel.setGifPanelOpen(it) },
                            isInputEmojiPickerOpenFlow = viewModel.isInputEmojiPickerOpen,
                            onInputEmojiPickerOpenChange = { viewModel.setInputEmojiPickerOpen(it) },
                            gifSearchQueryFlow = viewModel.gifSearchQuery,
                            gifResultsFlow = viewModel.gifResults,
                            onGifSearchQueryChange = { viewModel.setGifSearchQuery(it) },
                            onGifResultsChange = { viewModel.setGifResults(it) },
                            onOpenProfilePopover = { uid, name, img, online ->
                                viewModel.openProfilePopover(uid, name, img, online)
                            },
                            onChannelDraftChange = { chId, text -> viewModel.setChannelDraft(chId, text) },
                            onChannelPendingFileChange = { chId, file -> viewModel.setChannelPendingFile(chId, file) },
                            onEditingDraftTextChange = { viewModel.setEditingDraftText(it) },
                            onMessageSearchOpenChange = { viewModel.setMessageSearchOpen(it) },
                            getChannelScrollPosition = { viewModel.getChannelScrollPosition(it) },
                            onSaveChannelScrollPosition = { chId, idx, off, atBottom ->
                                viewModel.saveChannelScrollPosition(chId, idx, off, atBottom)
                            },
                            onChannelSelect = { viewModel.selectChannel(it) },
                            onRetryLoadMessages = { viewModel.retryLoadMessages() },
                            onSendMessage = { text, file -> viewModel.sendMessage(text, file) },
                            onSendDroppedFile = { file -> viewModel.sendDroppedFile(file) },
                            onReply = { viewModel.setReplyingTo(it) },
                            onDelete = { viewModel.deleteMessage(it) },
                            onCancelReply = { viewModel.setReplyingTo(null) },
                            onReaction = { messageId, type ->
                                viewModel.toggleReaction(messageId, type)
                            },
                            onEdit = { viewModel.setEditingMessage(it) },
                            onEditMessage = { id, text ->
                                viewModel.editMessage(id, text)
                            },
                            onCancelEditing = { viewModel.cancelEditing() },
                            onTyping = { viewModel.notifyTyping() },
                            onNewChatClick = { viewModel.setShowNewChatDialog(true) },
                            onEnableNotifications = {
                                hapticVibrate(HapticDuration.LIGHT, HapticCategory.INTERACTIONS)
                                viewModel.toggleNotifications()
                            },
                            onChannelSearchQueryChange = { viewModel.setChannelSearchQuery(it) },
                            onMessageSearchQueryChange = { viewModel.setMessageSearchQuery(it) },
                            onOpenThread = { viewModel.openThread(it) },
                            onPin = { viewModel.pinMessage(it) },
                            onUnpin = { viewModel.unpinMessage(it) },
                            onSendGif = { url, title ->
                                viewModel.sendGiphyMessage(url, title)
                            },
                            onForward = { text, channelId ->
                                viewModel.forwardMessage(
                                    text,
                                    channelId
                                )
                            },
                            onOpenSettings = { viewModel.setShowSettingsDialog(true) },
                            onOpenVinoDm = { viewModel.openVinoDm() },
                            onClearVinoChat = { viewModel.clearVinoChat() },
                            onHideChannel = { viewModel.hideChannel(it) },
                            onRefreshChannelMembers = {
                                selectedChannelId?.let { chId ->
                                    viewModel.refreshChannelMembers(chId, forceRefresh = true)
                                }
                            },
                            isVinoDm = isVinoDm,
                            modifier = Modifier
                                .weight(if (!isCompactScreen && threadParentMessage != null) 0.65f else 1f)
                                .fillMaxHeight()
                        )
                        // Thread panel slides in from the right
                        val parentMsg = threadParentMessage
                        if (!isCompactScreen && parentMsg != null) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                            )
                            Box(
                                modifier = Modifier
                                    .weight(0.35f)
                                    .fillMaxHeight(),
                            ) {
                                sharedThreadPanel(
                                    ThreadPanelParams(
                                        viewModel = viewModel,
                                        selectedChannelId = selectedChannelId,
                                        parentMessage = parentMsg,
                                        currentUserId = currentUserId,
                                        isGroupChannel = isGroupChannel,
                                        isCompactLayout = false,
                                        onComposerFocusChange = { isThreadComposerFocused = it },
                                    )
                                )
                            }
                        }
                    }

                    // Thread panel overlay on compact screens.
                    // Keep `if (isCompactScreen)` outside AnimatedVisibility so crossing 840dp
                    // never leaves `sharedThreadPanel` alive in an exiting compact branch while
                    // the desktop branch mounts it in the same composition frame.
                    val parentMsgCompact = threadParentMessage
                    if (isCompactScreen) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = parentMsgCompact != null,
                            enter = androidx.compose.animation.slideInHorizontally { it },
                            exit = androidx.compose.animation.slideOutHorizontally { it }
                        ) {
                            if (parentMsgCompact != null) {
                                sharedThreadPanel(
                                    ThreadPanelParams(
                                        viewModel = viewModel,
                                        selectedChannelId = selectedChannelId,
                                        parentMessage = parentMsgCompact,
                                        currentUserId = currentUserId,
                                        isGroupChannel = isGroupChannel,
                                        isCompactLayout = true,
                                        onComposerFocusChange = { isThreadComposerFocused = it },
                                    )
                                )
                            }
                        }
                    }
                }

                else -> {
                    ChatLoadingSkeleton(isCompactScreen = isCompactScreen)
                }
            }
        } // CompositionLocalProvider

        // Moderation feedback toast (isolated collection scope)
        ModerationFeedbackToastHost(
            viewModel = viewModel,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp),
        )

        // Moderation loading overlay (isolated collection scope)
        ModerationLoadingOverlayHost(viewModel = viewModel)

        // Multi-Photo Lightbox overlay (full-screen with LIFO Escape, ←/→, zoom, download)
        val activeLightbox = lightboxPhotos
        if (activeLightbox != null) {
            WdwMultiPhotoLightboxModal(
                photos = activeLightbox.first,
                initialIndex = activeLightbox.second,
                formatTimestamp = { iso ->
                    formatMessageTime(iso, smartTimestamp = flags.chatTimestamps)
                },
                onDismiss = { viewModel.closeLightbox() },
            )
        }
    }

    // ─── Parity Modals (WdwModalDialog + LIFO Escape) ────────────────────────
    val channelInfoCid = selectedChannelId
    if (isChannelInfoOpen && channelInfoCid != null) {
        val activeCh = channels.find { it.id == channelInfoCid }
        val sharedMedia by viewModel.channelSharedMedia.collectAsStateWithLifecycle()
        val pinnedMsgs by viewModel.pinnedMessages.collectAsStateWithLifecycle()
        val isMuteUpdating by viewModel.isMuteUpdating.collectAsStateWithLifecycle()
        WdwChannelInfoModal(
            channelName = activeCh?.name ?: "Chat",
            isMuted = activeCh?.muted == true,
            isMuteUpdating = isMuteUpdating,
            members = channelMembers,
            sharedMedia = sharedMedia,
            pinnedMessages = pinnedMsgs,
            initialTab = channelInfoInitialTab,
            formatTimestamp = { iso ->
                formatMessageTime(iso, smartTimestamp = flags.chatTimestamps)
            },
            onToggleMute = { viewModel.toggleChannelMute(channelInfoCid) },
            onMemberClick = { member ->
                // Stage modal transition: close Channel Info before opening profile popover
                rootScope.launch {
                    viewModel.setChannelInfoOpen(false)
                    withFrameNanos {}
                    viewModel.openProfilePopover(
                        member.userId,
                        member.userName,
                        member.userImage,
                        member.online,
                    )
                }
            },
            onMediaClick = { photos, idx ->
                viewModel.setChannelInfoOpen(false)
                viewModel.openLightbox(photos, idx)
            },
            onPinnedMessageClick = { msg ->
                viewModel.setChannelInfoOpen(false)
                viewModel.jumpToMessage(channelInfoCid, msg.id, msg.parentId.takeIf { it.isNotBlank() })
            },
            onDismiss = { viewModel.setChannelInfoOpen(false) },
        )
    }

    if (isShareCardPickerOpen) {
        val wines by viewModel.wines.collectAsStateWithLifecycle()
        val events by viewModel.events.collectAsStateWithLifecycle()
        val isHydrating by viewModel.isHydratingCatalog.collectAsStateWithLifecycle()
        val isOnline by NetworkMonitor.isOnline.collectAsStateWithLifecycle()
        WdwShareCardPickerModal(
            wines = wines,
            events = events,
            isHydrating = isHydrating,
            isOnline = isOnline,
            onHydrateCatalog = { viewModel.hydrateShareCatalog() },
            onSelectWine = { wine -> viewModel.sendSharedWineCard(wine) },
            onSelectEvent = { event -> viewModel.sendSharedEventCard(event) },
            onDismiss = { viewModel.closeShareCardPicker() },
        )
    }

    if (isCreatePollOpen) {
        val isCreating by viewModel.isCreatingPoll.collectAsStateWithLifecycle()
        val pollErr by viewModel.createPollError.collectAsStateWithLifecycle()
        WdwCreatePollModal(
            isSubmitting = isCreating,
            errorMessage = pollErr,
            onClearError = { viewModel.clearCreatePollError() },
            onCreatePoll = { configJson -> viewModel.createPoll(configJson) },
            onDismiss = { viewModel.closeCreatePoll() },
        )
    }

    if (showQuickSwitcher) {
        WdwQuickSwitcherModal(
            channels = channels,
            blockedUserIds = blockedEmails,
            selectedChannelId = selectedChannelId,
            onSelectChannel = { viewModel.selectChannel(it) },
            onOpenVinoDm = { viewModel.openVinoDm() },
            onDismiss = { viewModel.setShowQuickSwitcher(false) },
        )
    }

    if (showNewChatDialog) {
        NewChatDialogHost(
            viewModel = viewModel,
            onDismiss = { viewModel.setShowNewChatDialog(false) },
        )
    }

    vinoRsvpProfileIncompleteMessage?.let { gateMessage ->
        AlertDialog(
            onDismissRequest = { viewModel.clearVinoRsvpProfileIncompleteMessage() },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = {
                Text(
                    text = "Complete Your Profile",
                    fontWeight = FontWeight.Bold,
                )
            },
            text = { Text(gateMessage) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearVinoRsvpProfileIncompleteMessage()
                        onOpenOnboarding()
                    },
                    colors = wdwPrimaryButtonColors(),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("Complete Profile")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.clearVinoRsvpProfileIncompleteMessage() },
                ) {
                    Text(
                        text = "Not Now",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
        )
    }
}

@Composable
private fun ChatShortcutsRegistrationHost(
    viewModel: MessagingViewModel,
    selectedChannelId: String?,
    baseModalOpen: Boolean,
) {
    val isRecordingVoice by viewModel.isRecordingVoice.collectAsStateWithLifecycle()
    val forwardingMessage by viewModel.forwardingMessage.collectAsStateWithLifecycle()
    val profilePopoverTarget by viewModel.profilePopoverTarget.collectAsStateWithLifecycle()
    val reportDialogTarget by viewModel.reportDialogTarget.collectAsStateWithLifecycle()
    val unblockTarget by viewModel.unblockTarget.collectAsStateWithLifecycle()
    val deleteConfirmChannelId by viewModel.deleteConfirmChannelId.collectAsStateWithLifecycle()
    val showClearConfirm by viewModel.showClearConfirm.collectAsStateWithLifecycle()
    val modalOpenForShortcuts = baseModalOpen ||
        forwardingMessage != null ||
        profilePopoverTarget != null ||
        reportDialogTarget != null ||
        unblockTarget != null ||
        deleteConfirmChannelId != null ||
        showClearConfirm
    RegisterChatKeyboardShortcuts(
        enabled = !modalOpenForShortcuts && !isRecordingVoice,
        onQuickSwitcher = { viewModel.setShowQuickSwitcher(true) },
        onNewDm = { viewModel.setShowNewChatDialog(true) },
        onSearch = {
            if (selectedChannelId != null) {
                viewModel.setMessageSearchOpen(true)
            } else {
                viewModel.setShowQuickSwitcher(true)
            }
        },
    )
}

@Composable
private fun ChannelDraftPreviewHost(
    channelId: String,
    isSelected: Boolean,
    fallbackText: String,
    fallbackAlpha: Float = 0.6f,
    selectedFallbackAlpha: Float = 0.85f,
) {
    val parity = LocalChatParity.current
    val initialDraft = if (isSelected) "" else parity.channelDraftsFlow.value[channelId].orEmpty()
    val draftPreview by remember(parity.channelDraftsFlow, channelId, isSelected) {
        parity.channelDraftsFlow
            .map { if (isSelected) "" else it[channelId].orEmpty() }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = initialDraft)
    val accent = wdwAccentColor()
    if (draftPreview.isNotBlank()) {
        Text(
            text = "Draft: ${draftPreview.replace('\n', ' ')}",
            color = if (isSelected) Color.White else accent,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 12.sp,
        )
    } else if (fallbackText.isNotEmpty()) {
        Text(
            text = fallbackText,
            color = if (isSelected) Color.White.copy(alpha = selectedFallbackAlpha)
            else MaterialTheme.colorScheme.onSurface.copy(alpha = fallbackAlpha),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun VoiceNoteBubbleHost(
    attachmentKey: String,
    voiceNote: VoiceNoteData,
    isMe: Boolean,
) {
    val parity = LocalChatParity.current
    val initialAudio = parity.audioPlaybackStateFlow.value.let { state ->
        if (state.activeKey == attachmentKey) state
        else VoiceAudioPlaybackState(playbackRate = state.playbackRate)
    }
    val audioState by remember(parity.audioPlaybackStateFlow, attachmentKey) {
        parity.audioPlaybackStateFlow
            .map { state ->
                if (state.activeKey == attachmentKey) state
                else VoiceAudioPlaybackState(playbackRate = state.playbackRate)
            }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = initialAudio)
    WdwVoiceNoteBubble(
        attachmentKey = attachmentKey,
        voiceNote = voiceNote,
        isMe = isMe,
        audioState = audioState,
        onTogglePlay = parity.onToggleVoicePlay,
        onSeek = parity.onSeekVoice,
        onCycleRate = parity.onCycleVoiceRate,
    )
}

@Composable
private fun PollCardHost(
    messageId: String,
    poll: ChatPollData,
    currentUserId: String?,
    modifier: Modifier = Modifier,
) {
    val parity = LocalChatParity.current
    val isBusy by remember(parity.busyPollIdsFlow, poll.id) {
        parity.busyPollIdsFlow
            .map { poll.id in it }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = poll.id in parity.busyPollIdsFlow.value)
    val canCastPollVotes by remember(parity.channelCapabilitiesFlow) {
        parity.channelCapabilitiesFlow
            .map { it.isEmpty() || "cast-poll-vote" in it }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(
        initialValue = parity.channelCapabilitiesFlow.value.let { it.isEmpty() || "cast-poll-vote" in it }
    )
    WdwPollCard(
        messageId = messageId,
        poll = poll,
        currentUserId = currentUserId,
        canVote = canCastPollVotes,
        isBusy = isBusy,
        onToggleVote = parity.onTogglePollVote,
        onAddOption = parity.onAddPollOption,
        onAddAnswer = parity.onAddPollAnswer,
        onClosePoll = parity.onClosePoll,
        modifier = modifier,
    )
}

@Composable
private fun VoiceRecorderBarHost() {
    val parity = LocalChatParity.current
    val recordingElapsedMs by parity.recordingElapsedMsFlow.collectAsStateWithLifecycle()
    val recordingLiveSamples by parity.recordingLiveSamplesFlow.collectAsStateWithLifecycle()
    val recordingIsIosCompat by parity.recordingIsIosCompatibleFlow.collectAsStateWithLifecycle()
    val isSendingVoice by parity.isSendingVoiceNoteFlow.collectAsStateWithLifecycle()
    WdwVoiceRecorderBar(
        elapsedMs = recordingElapsedMs,
        liveSamples = recordingLiveSamples,
        isIosCompatible = recordingIsIosCompat,
        isSending = isSendingVoice,
        onCancel = parity.onCancelVoiceRecording,
        onStopAndSend = parity.onStopAndSendVoiceNote,
    )
}

@Composable
private fun ChatSettingsDialogHost(
    viewModel: MessagingViewModel,
    onDismiss: () -> Unit,
) {
    val blockedUserProfiles by viewModel.blockedUserProfiles.collectAsStateWithLifecycle()
    val isLoadingBlockedUsers by viewModel.isLoadingBlockedUsers.collectAsStateWithLifecycle()
    val blockedUsersLoaded by viewModel.blockedUsersDialogLoaded.collectAsStateWithLifecycle()
    val blockedUsersError by viewModel.blockedUsersError.collectAsStateWithLifecycle()
    val moderationLoading by viewModel.moderationLoading.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.fetchBlockedUserProfiles()
    }
    ChatSettingsDialog(
        blockedUsers = blockedUserProfiles,
        isLoading = isLoadingBlockedUsers,
        isLoaded = blockedUsersLoaded,
        errorMessage = blockedUsersError,
        isModerationLoading = moderationLoading,
        onRetry = { viewModel.fetchBlockedUserProfiles(forceRefresh = true) },
        onUnblock = { userId ->
            viewModel.unblockUser(userId) {
                viewModel.fetchBlockedUserProfiles()
            }
        },
        onDismiss = onDismiss,
    )
}

@Composable
private fun ModerationLoadingOverlayHost(
    viewModel: MessagingViewModel,
) {
    val moderationLoading by viewModel.moderationLoading.collectAsStateWithLifecycle()
    if (moderationLoading) {
        val overlayInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.35f))
                .clickable(
                    interactionSource = overlayInteraction,
                    indication = null,
                    onClick = {},
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 8.dp
            ) {
                CircularProgressIndicator(
                    color = Color(0xFFFF7F33),
                    modifier = Modifier
                        .padding(20.dp)
                        .size(36.dp)
                )
            }
        }
    }
}

@Composable
private fun UnblockChannelDialogHost(
    viewModel: MessagingViewModel,
) {
    val unblockTarget by viewModel.unblockTarget.collectAsStateWithLifecycle()
    unblockTarget?.let { ch ->
        AlertDialog(
            onDismissRequest = { viewModel.setUnblockTarget(null) },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    "Unblock ${ch.name}?",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    "You will be able to see their messages again.",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.unblockUser(ch.otherUserId)
                    viewModel.setUnblockTarget(null)
                }) {
                    Text("Unblock", color = Color(0xFFFF7F33))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.setUnblockTarget(null) }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
            }
        )
    }
}

@Composable
private fun DeleteChannelDialogHost(
    viewModel: MessagingViewModel,
    channels: List<JsChatChannel>,
) {
    val deleteChannelId by viewModel.deleteConfirmChannelId.collectAsStateWithLifecycle()
    val targetChannel = remember(deleteChannelId, channels) {
        deleteChannelId?.let { id -> channels.find { it.id == id } }
    }
    LaunchedEffect(deleteChannelId, targetChannel) {
        if (deleteChannelId != null && targetChannel == null) {
            viewModel.setDeleteConfirmChannelId(null)
        }
    }
    targetChannel?.let { channel ->
        AlertDialog(
            onDismissRequest = { viewModel.setDeleteConfirmChannelId(null) },
            title = { Text("Delete conversation?") },
            text = {
                Text(
                    "This conversation will be removed " +
                        "from your list. It will reappear " +
                        "if ${channel.name} sends you a " +
                        "new message."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setDeleteConfirmChannelId(null)
                        viewModel.hideChannel(channel.id)
                    }
                ) {
                    Text("Delete", color = Color(0xFFEF5350))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.setDeleteConfirmChannelId(null) }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ProfilePopoverHost(
    viewModel: MessagingViewModel,
    currentUserId: String?,
) {
    val target by viewModel.profilePopoverTarget.collectAsStateWithLifecycle()
    target?.let { popover ->
        val moderation = LocalModeration.current
        val isModerationLoading by moderation.isModerationLoadingFlow.collectAsStateWithLifecycle()
        UserProfilePopover(
            userName = popover.userName,
            userImage = popover.userImage,
            isOnline = popover.isOnline,
            userId = popover.userId,
            isSelf = popover.userId == currentUserId,
            isBlocked = popover.userId in moderation.blockedUserIds,
            isModerationLoading = isModerationLoading,
            showConfirmBlock = popover.showConfirmBlock,
            onShowConfirmBlockChange = { viewModel.setProfilePopoverConfirmBlock(it) },
            onDismiss = { viewModel.dismissProfilePopover() },
            onBlock = {
                moderation.onBlock(popover.userId)
                viewModel.dismissProfilePopover()
            },
            onUnblock = {
                moderation.onUnblock(popover.userId)
                viewModel.dismissProfilePopover()
            },
            onReportClick = {
                viewModel.dismissProfilePopover()
                viewModel.openReportDialog(popover.userName, popover.userId)
            }
        )
    }
}

@Composable
private fun ReportUserDialogHost(
    viewModel: MessagingViewModel,
) {
    val reportTarget by viewModel.reportDialogTarget.collectAsStateWithLifecycle()
    reportTarget?.let { target ->
        val moderationLoading by viewModel.moderationLoading.collectAsStateWithLifecycle()
        val selectedCategory by viewModel.reportCategory.collectAsStateWithLifecycle()
        val reason by viewModel.reportReason.collectAsStateWithLifecycle()
        val reportError by viewModel.reportError.collectAsStateWithLifecycle()
        ReportUserDialog(
            userName = target.userName,
            selectedCategory = selectedCategory,
            onCategoryChange = { viewModel.setReportCategory(it) },
            reason = reason,
            onReasonChange = { viewModel.setReportReason(it) },
            isLoading = moderationLoading,
            errorMessage = reportError,
            onDismiss = { viewModel.dismissReportDialog() },
            onSubmit = { submittedReason, category ->
                viewModel.flagUser(target.userId, submittedReason, category) { success ->
                    if (success) {
                        viewModel.dismissReportDialogIfTarget(target.userId)
                    }
                }
            }
        )
    }
}

@Composable
private fun ThreadPanelHost(
    viewModel: MessagingViewModel,
    selectedChannelId: String?,
    parentMessage: JsChatMessage,
    currentUserId: String?,
    isGroupChannel: Boolean,
    composerFieldModifier: Modifier = Modifier,
    modifier: Modifier = Modifier,
) {
    val threadReplies by viewModel.threadReplies.collectAsStateWithLifecycle()
    val isLoadingThread by viewModel.isLoadingThread.collectAsStateWithLifecycle()
    val threadLoadError by viewModel.threadLoadError.collectAsStateWithLifecycle()
    val threadDrafts by viewModel.threadDrafts.collectAsStateWithLifecycle()
    val threadPendingFiles by viewModel.threadPendingFiles.collectAsStateWithLifecycle()
    val uploadingThreadIds by viewModel.uploadingThreadIds.collectAsStateWithLifecycle()
    val threadComposerResetNonce by viewModel.threadComposerResetNonce.collectAsStateWithLifecycle()
    val isEmojiPickerOpen by viewModel.threadEmojiPickerOpen.collectAsStateWithLifecycle()
    val isGifPanelOpen by viewModel.threadGifPanelOpen.collectAsStateWithLifecycle()
    val gifSearchQuery by viewModel.gifSearchQuery.collectAsStateWithLifecycle()
    val gifResults by viewModel.gifResults.collectAsStateWithLifecycle()
    val threadLightboxUrl by viewModel.threadLightboxUrl.collectAsStateWithLifecycle()
    ThreadPanel(
        selectedChannelId = selectedChannelId,
        parentMessage = parentMessage,
        replies = threadReplies,
        isLoadingReplies = isLoadingThread,
        threadLoadError = threadLoadError,
        currentUserId = currentUserId,
        draftText = threadDrafts[parentMessage.id].orEmpty(),
        onDraftChange = { viewModel.setThreadDraft(parentMessage.id, it) },
        composerResetNonce = threadComposerResetNonce,
        selectedFile = threadPendingFiles[parentMessage.id],
        onSelectedFileChange = { viewModel.setThreadPendingFile(parentMessage.id, it) },
        isUploadingFile = parentMessage.id in uploadingThreadIds,
        isEmojiPickerOpen = isEmojiPickerOpen,
        onEmojiPickerOpenChange = { viewModel.setThreadEmojiPickerOpen(it) },
        isGifPanelOpen = isGifPanelOpen,
        onGifPanelOpenChange = { viewModel.setThreadGifPanelOpen(it) },
        gifSearchQuery = gifSearchQuery,
        onGifSearchQueryChange = { viewModel.setGifSearchQuery(it) },
        gifResults = gifResults,
        onGifResultsChange = { viewModel.setGifResults(it) },
        lightboxUrl = threadLightboxUrl,
        onLightboxUrlChange = { viewModel.setThreadLightboxUrl(it) },
        getSavedScrollPosition = { viewModel.getThreadScrollPosition(parentMessage.id) },
        onSaveScrollPosition = { savedParentId, idx, off, atBottom ->
            viewModel.saveThreadScrollPosition(savedParentId, idx, off, atBottom)
        },
        onRewriteThreadMessage = { text, instr, cb ->
            viewModel.rewriteMessage(text, instr, cb, isThread = true)
        },
        onUndoThreadRewrite = { viewModel.undoRewrite(isThread = true) },
        threadSmartRepliesFlow = viewModel.threadSmartReplies,
        onRetryLoadThread = { viewModel.retryLoadThread() },
        onClose = { viewModel.closeThread() },
        onSendReply = { text, file -> viewModel.sendThreadReply(text, file) },
        onSendGif = { url, title -> viewModel.sendGiphyMessage(url, title, parentMessage.id) },
        onSendSmartReply = { viewModel.sendThreadSmartReply(it) },
        onClearSmartReplies = { viewModel.clearThreadSmartReplies() },
        isGroupChannel = isGroupChannel,
        composerFieldModifier = composerFieldModifier,
        modifier = modifier,
    )
}

@Composable
private fun ModerationFeedbackToastHost(
    viewModel: MessagingViewModel,
    modifier: Modifier = Modifier,
) {
    val moderationMsg by viewModel.moderationMessage.collectAsStateWithLifecycle()
    moderationMsg?.let { msg ->
        val isErrorToast = msg.contains("Failed", ignoreCase = true) ||
            msg.contains("Error", ignoreCase = true) ||
            msg.contains("offline", ignoreCase = true)
        Box(modifier = modifier) {
            Box(
                modifier = Modifier
                    .background(
                        color = if (isErrorToast)
                            Color(0xCC_C0392B.toInt())
                        else Color(0xCC_2E7D32.toInt()),
                        shape = RoundedCornerShape(24.dp)
                    )
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .clickable { viewModel.clearModerationMessage() }
            ) {
                Text(
                    text = msg,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun NewChatDialogHost(
    viewModel: MessagingViewModel,
    onDismiss: () -> Unit,
) {
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val isSearchingUsers by viewModel.isSearchingUsers.collectAsStateWithLifecycle()
    val userSearchError by viewModel.userSearchError.collectAsStateWithLifecycle()
    val query by viewModel.newChatSearchQuery.collectAsStateWithLifecycle()
    NewChatDialog(
        query = query,
        onQueryChange = { viewModel.setNewChatSearchQuery(it) },
        searchResults = searchResults,
        isLoading = isSearchingUsers,
        errorMessage = userSearchError,
        onSearch = { viewModel.searchUsers(it) },
        onSelectUser = {
            viewModel.startDirectMessage(it)
            onDismiss()
            viewModel.clearSearch()
        },
        onDismiss = {
            onDismiss()
            viewModel.clearSearch()
        }
    )
}

@Composable
fun ChatLayout(
    isCompactScreen: Boolean,
    channels: List<JsChatChannel>,
    isLoadingChannels: Boolean = false,
    messagesFlow: StateFlow<List<JsChatMessage>>,
    isLoadingMessagesFlow: StateFlow<Boolean>,
    messagesLoadErrorFlow: StateFlow<String?>,
    selectedChannelId: String?,
    currentUserId: String?,
    isAdmin: Boolean,
    replyingToFlow: StateFlow<JsChatMessage?>,
    editingMessageFlow: StateFlow<JsChatMessage?>,
    typingUsersFlow: StateFlow<List<String>>,
    vinoRespondingFlow: StateFlow<Boolean>,
    notificationsEnabledFlow: StateFlow<Boolean>,
    channelSearchQueryFlow: StateFlow<String>,
    messageSearchQueryFlow: StateFlow<String>,
    isMessageSearchOpenFlow: StateFlow<Boolean> = MutableStateFlow(false),
    channelDraftsFlow: StateFlow<Map<String, String>> = MutableStateFlow(emptyMap()),
    channelPendingFilesFlow: StateFlow<Map<String, org.w3c.files.File>> = MutableStateFlow(emptyMap()),
    editingDraftTextFlow: StateFlow<String> = MutableStateFlow(""),
    uploadingFileChannelsFlow: StateFlow<Set<String>> = MutableStateFlow(emptySet()),
    channelComposerResetNonceFlow: StateFlow<Long> = MutableStateFlow(0L),
    blockedExpandedFlow: StateFlow<Boolean> = MutableStateFlow(false),
    onBlockedExpandedChange: ((Boolean) -> Unit)? = null,
    onRequestUnblockChannel: ((JsChatChannel) -> Unit)? = null,
    onRequestDeleteChannel: ((String) -> Unit)? = null,
    forwardingMessageFlow: StateFlow<JsChatMessage?> = MutableStateFlow(null),
    onForwardingMessageChange: ((JsChatMessage?) -> Unit)? = null,
    lightboxImageUrlFlow: StateFlow<String?> = MutableStateFlow(null),
    onLightboxImageUrlChange: ((String?) -> Unit)? = null,
    showClearConfirmFlow: StateFlow<Boolean> = MutableStateFlow(false),
    onShowClearConfirmChange: ((Boolean) -> Unit)? = null,
    isChannelInfoOpenFlow: StateFlow<Boolean> = MutableStateFlow(false),
    onChannelInfoOpenChange: ((Boolean) -> Unit)? = null,
    isGifPanelOpenFlow: StateFlow<Boolean> = MutableStateFlow(false),
    onGifPanelOpenChange: ((Boolean) -> Unit)? = null,
    isInputEmojiPickerOpenFlow: StateFlow<Boolean> = MutableStateFlow(false),
    onInputEmojiPickerOpenChange: ((Boolean) -> Unit)? = null,
    gifSearchQueryFlow: StateFlow<String> = MutableStateFlow(""),
    gifResultsFlow: StateFlow<List<Triple<String, String, String>>> = MutableStateFlow(emptyList()),
    onGifSearchQueryChange: ((String) -> Unit)? = null,
    onGifResultsChange: ((List<Triple<String, String, String>>) -> Unit)? = null,
    onOpenProfilePopover: ((userId: String, userName: String, userImage: String, isOnline: Boolean) -> Unit)? = null,
    onChannelDraftChange: (String, String) -> Unit = { _, _ -> },
    onChannelPendingFileChange: (String, org.w3c.files.File?) -> Unit = { _, _ -> },
    onEditingDraftTextChange: (String) -> Unit = {},
    onMessageSearchOpenChange: (Boolean) -> Unit = {},
    getChannelScrollPosition: (String) -> MessagingViewModel.ScrollPosition? = { null },
    onSaveChannelScrollPosition: (String, Int, Int, Boolean) -> Unit = { _, _, _, _ -> },
    onChannelSelect: (String) -> Unit,
    onRetryLoadMessages: () -> Unit,
    onSendMessage: (String, org.w3c.files.File?) -> Unit,
    onSendDroppedFile: (org.w3c.files.File) -> Unit = { onSendMessage("", it) },
    onReply: (JsChatMessage) -> Unit,
    onDelete: (String) -> Unit,
    onCancelReply: () -> Unit,
    onReaction: (String, String) -> Unit,
    onEdit: (JsChatMessage) -> Unit,
    onEditMessage: (String, String) -> Unit,
    onCancelEditing: () -> Unit,
    onTyping: () -> Unit,
    onNewChatClick: () -> Unit,
    onEnableNotifications: () -> Unit,
    onChannelSearchQueryChange: (String) -> Unit,
    onMessageSearchQueryChange: (String) -> Unit,
    onOpenThread: (JsChatMessage) -> Unit,
    onPin: (String) -> Unit,
    onUnpin: (String) -> Unit,
    onSendGif: (String, String) -> Unit,
    onForward: (String, String) -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenVinoDm: () -> Unit = {},
    onClearVinoChat: () -> Unit = {},
    onHideChannel: (String) -> Unit = {},
    onRefreshChannelMembers: () -> Unit = {},
    isVinoDm: Boolean = false,
    modifier: Modifier = Modifier
) {
    var splitRatio by rememberSaveable { mutableFloatStateOf(0.3f) }
    val channelListState = rememberWdwLazyListState()
    var localBlockedExpanded by rememberSaveable { mutableStateOf(false) }
    val hoistedBlockedExpanded by blockedExpandedFlow.collectAsStateWithLifecycle()
    val blockedExpanded = if (onBlockedExpandedChange != null) hoistedBlockedExpanded else localBlockedExpanded
    val setBlockedExpanded: (Boolean) -> Unit = { next ->
        if (onBlockedExpandedChange != null) onBlockedExpandedChange(next)
        else localBlockedExpanded = next
    }

    BoxWithConstraints(modifier = modifier) {
        val totalWidth = constraints.maxWidth.toFloat()
        val latestTotalWidth by rememberUpdatedState(totalWidth)

        Row(modifier = Modifier.fillMaxSize()) {
            // Channel Sidebar (isolated search/notification collection host)
            if (!isCompactScreen || (isCompactScreen && selectedChannelId == null)) {
                ChannelSidebarHost(
                    modifier = Modifier
                        .weight(if (isCompactScreen) 1f else splitRatio)
                        .fillMaxHeight(),
                    channels = channels,
                    isLoadingChannels = isLoadingChannels,
                    selectedChannelId = selectedChannelId,
                    channelListState = channelListState,
                    blockedExpanded = blockedExpanded,
                    onBlockedExpandedChange = setBlockedExpanded,
                    onRequestUnblockChannel = onRequestUnblockChannel,
                    onRequestDeleteChannel = onRequestDeleteChannel,
                    notificationsEnabledFlow = notificationsEnabledFlow,
                    channelSearchQueryFlow = channelSearchQueryFlow,
                    onChannelSelect = onChannelSelect,
                    onNewChatClick = onNewChatClick,
                    onOpenVinoDm = onOpenVinoDm,
                    onEnableNotifications = onEnableNotifications,
                    onSearchQueryChange = onChannelSearchQueryChange,
                    isCompactScreen = isCompactScreen,
                    onHideChannel = onHideChannel
                )

                // Draggable divider (only on non-compact screens)
                if (!isCompactScreen) {
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .fillMaxHeight()
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val widthPx = latestTotalWidth.coerceAtLeast(1f)
                                    val delta = dragAmount.x / widthPx
                                    splitRatio = (splitRatio + delta).coerceIn(0.2f, 0.5f)
                                }
                            }
                    ) {
                        // Visual divider indicator
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .fillMaxHeight()
                                .align(Alignment.Center)
                                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                        )
                    }
                }
            }

            // Chat Area
            if (!isCompactScreen || (isCompactScreen && selectedChannelId != null)) {
                val selectedChannelName =
                    channels.firstOrNull { it.id == selectedChannelId }?.name ?: "Chat"
                Card(
                    modifier = Modifier
                        .weight(if (isCompactScreen) 1f else (1f - splitRatio))
                        .fillMaxHeight()
                        .padding(if (isCompactScreen) 4.dp else 16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults
                        .cardElevation(if (isCompactScreen) 0.dp else 4.dp)
                ) {
                    ChatArea(
                        modifier = Modifier.fillMaxSize(),
                        messagesFlow = messagesFlow,
                        isLoadingMessagesFlow = isLoadingMessagesFlow,
                        messagesLoadErrorFlow = messagesLoadErrorFlow,
                        channelName = selectedChannelName,
                        selectedChannelId = selectedChannelId,
                        currentUserId = currentUserId,
                        isAdmin = isAdmin,
                        replyingToFlow = replyingToFlow,
                        editingMessageFlow = editingMessageFlow,
                        typingUsersFlow = typingUsersFlow,
                        vinoRespondingFlow = vinoRespondingFlow,
                        messageSearchQueryFlow = messageSearchQueryFlow,
                        isMessageSearchOpenFlow = isMessageSearchOpenFlow,
                        channelDraftsFlow = channelDraftsFlow,
                        channelPendingFilesFlow = channelPendingFilesFlow,
                        editingDraftTextFlow = editingDraftTextFlow,
                        uploadingFileChannelsFlow = uploadingFileChannelsFlow,
                        channelComposerResetNonceFlow = channelComposerResetNonceFlow,
                        forwardingMessageFlow = forwardingMessageFlow,
                        onForwardingMessageChange = onForwardingMessageChange,
                        lightboxImageUrlFlow = lightboxImageUrlFlow,
                        onLightboxImageUrlChange = onLightboxImageUrlChange,
                        showClearConfirmFlow = showClearConfirmFlow,
                        onShowClearConfirmChange = onShowClearConfirmChange,
                        isChannelInfoOpenFlow = isChannelInfoOpenFlow,
                        onChannelInfoOpenChange = onChannelInfoOpenChange,
                        isGifPanelOpenFlow = isGifPanelOpenFlow,
                        onGifPanelOpenChange = onGifPanelOpenChange,
                        isInputEmojiPickerOpenFlow = isInputEmojiPickerOpenFlow,
                        onInputEmojiPickerOpenChange = onInputEmojiPickerOpenChange,
                        gifSearchQueryFlow = gifSearchQueryFlow,
                        gifResultsFlow = gifResultsFlow,
                        onGifSearchQueryChange = onGifSearchQueryChange,
                        onGifResultsChange = onGifResultsChange,
                        onOpenProfilePopover = onOpenProfilePopover,
                        onChannelDraftChange = onChannelDraftChange,
                        onChannelPendingFileChange = onChannelPendingFileChange,
                        onEditingDraftTextChange = onEditingDraftTextChange,
                        onMessageSearchOpenChange = onMessageSearchOpenChange,
                        getChannelScrollPosition = getChannelScrollPosition,
                        onSaveChannelScrollPosition = onSaveChannelScrollPosition,
                        onRetryLoadMessages = onRetryLoadMessages,
                        onSendMessage = onSendMessage,
                        onSendDroppedFile = onSendDroppedFile,
                        onReply = onReply,
                        onDelete = onDelete,
                        onCancelReply = onCancelReply,
                        onReaction = onReaction,
                        onEdit = onEdit,
                        onEditMessage = onEditMessage,
                        onCancelEditing = onCancelEditing,
                        onTyping = onTyping,
                        onBack = if (isCompactScreen) {
                            { onChannelSelect("") }
                        } else null,
                        onSearchQueryChange = onMessageSearchQueryChange,
                        onOpenThread = onOpenThread,
                        onPin = onPin,
                        onUnpin = onUnpin,
                        onSendGif = onSendGif,
                        onForward = onForward,
                        channels = channels,
                        onOpenSettings = onOpenSettings,
                        onClearVinoChat = onClearVinoChat,
                        onRefreshChannelMembers = onRefreshChannelMembers,
                        isVinoDm = isVinoDm,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelSidebarHost(
    modifier: Modifier,
    channels: List<JsChatChannel>,
    isLoadingChannels: Boolean,
    selectedChannelId: String?,
    channelListState: LazyListState,
    blockedExpanded: Boolean,
    onBlockedExpandedChange: (Boolean) -> Unit,
    onRequestUnblockChannel: ((JsChatChannel) -> Unit)? = null,
    onRequestDeleteChannel: ((String) -> Unit)? = null,
    notificationsEnabledFlow: StateFlow<Boolean>,
    channelSearchQueryFlow: StateFlow<String>,
    onChannelSelect: (String) -> Unit,
    onNewChatClick: () -> Unit,
    onOpenVinoDm: () -> Unit,
    onEnableNotifications: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    isCompactScreen: Boolean,
    onHideChannel: (String) -> Unit,
) {
    val notificationsEnabled by notificationsEnabledFlow.collectAsStateWithLifecycle()
    val searchQuery by channelSearchQueryFlow.collectAsStateWithLifecycle()
    ChannelSidebar(
        modifier = modifier,
        channels = channels,
        isLoadingChannels = isLoadingChannels,
        selectedChannelId = selectedChannelId,
        channelListState = channelListState,
        blockedExpanded = blockedExpanded,
        onBlockedExpandedChange = onBlockedExpandedChange,
        onRequestUnblockChannel = onRequestUnblockChannel,
        onRequestDeleteChannel = onRequestDeleteChannel,
        onChannelSelect = onChannelSelect,
        onNewChatClick = onNewChatClick,
        onOpenVinoDm = onOpenVinoDm,
        notificationsEnabled = notificationsEnabled,
        onEnableNotifications = onEnableNotifications,
        searchQuery = searchQuery,
        onSearchQueryChange = onSearchQueryChange,
        isCompactScreen = isCompactScreen,
        onHideChannel = onHideChannel,
    )
}

@Composable
fun ChannelSidebar(
    modifier: Modifier,
    channels: List<JsChatChannel>,
    isLoadingChannels: Boolean = false,
    selectedChannelId: String?,
    onChannelSelect: (String) -> Unit,
    onNewChatClick: () -> Unit,
    onOpenVinoDm: () -> Unit,
    notificationsEnabled: Boolean,
    onEnableNotifications: () -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    isCompactScreen: Boolean = false,
    onHideChannel: (String) -> Unit = {},
    channelListState: LazyListState = rememberWdwLazyListState(),
    blockedExpanded: Boolean = false,
    onBlockedExpandedChange: ((Boolean) -> Unit)? = null,
    onRequestUnblockChannel: ((JsChatChannel) -> Unit)? = null,
    onRequestDeleteChannel: ((String) -> Unit)? = null,
) {
    Card(
        modifier = modifier.padding(if (isCompactScreen) 4.dp else 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults
            .cardElevation(if (isCompactScreen) 0.dp else 4.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Conversations",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )

                // Bell icon for notifications toggle
                IconButton(onClick = onEnableNotifications) {
                    Icon(
                        Icons.Default.Notifications,
                        contentDescription = if (notificationsEnabled) "Mute Notifications" else "Enable Notifications",
                        tint = if (notificationsEnabled) WdwOrange else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }

                IconButton(onClick = onNewChatClick) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "New Chat",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            )

            Spacer(modifier = Modifier.height(8.dp))

            val parity = LocalChatParity.current
            val searchMode by parity.sidebarSearchModeFlow.collectAsStateWithLifecycle()
            val crossQuery by parity.crossChannelSearchQueryFlow.collectAsStateWithLifecycle()
            val searchHits by parity.messageSearchHitsFlow.collectAsStateWithLifecycle()
            val isSearchingMsgs by parity.isSearchingMessagesFlow.collectAsStateWithLifecycle()
            val msgSearchErr by parity.messageSearchErrorFlow.collectAsStateWithLifecycle()
            val accent = wdwAccentColor()

            // Segmented Conversations vs. Messages cross-channel search toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                listOf("Conversations", "Messages").forEachIndexed { idx, label ->
                    val active = searchMode == idx
                    Surface(
                        color = if (active) WdwOrangeButton else Color.Transparent,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .semantics {
                                role = Role.Button
                                contentDescription = "Search $label"
                            }
                            .clickable { parity.onSidebarSearchModeChange(idx) },
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            key(searchMode) {
                SearchBar(
                    label = if (searchMode == 0) "Search conversations" else "Search messages across chats",
                    query = if (searchMode == 0) searchQuery else crossQuery,
                    onQueryChange = { next ->
                        if (searchMode == 0) onSearchQueryChange(next)
                        else parity.onCrossChannelSearchQueryChange(next)
                    },
                )
            }

            if (searchMode == 1) {
                val flags = LocalFeatureFlags.current
                when {
                    crossQuery.isBlank() -> {
                        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Type keywords to search messages across all conversations",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    isSearchingMsgs -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = accent, modifier = Modifier.size(28.dp))
                        }
                    }
                    msgSearchErr != null -> {
                        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = msgSearchErr.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    searchHits.isEmpty() -> {
                        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = "No messages matching \"${crossQuery.take(60)}\"",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                            contentPadding = PaddingValues(bottom = 80.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(searchHits, key = { "hit_${it.channelId}_${it.messageId}" }) { hit ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = "Jump to message from ${hit.userName} in ${hit.channelName}"
                                        }
                                        .clickable {
                                            parity.onJumpToMessage(
                                                hit.channelId,
                                                hit.messageId,
                                                hit.parentId.takeIf { it.isNotBlank() },
                                            )
                                        },
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = hit.channelName,
                                                color = accent,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = formatMessageTime(hit.createdAt, smartTimestamp = flags.chatTimestamps),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 10.sp,
                                            )
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "${hit.userName}: ${hit.text}",
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 12.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                return@Column
            }

            val filteredChannels = remember(channels, searchQuery) {
                if (searchQuery.isBlank()) channels
                else channels.filter { it.name.contains(searchQuery, ignoreCase = true) }
            }

            if (isLoadingChannels && channels.isEmpty()) {
                ShimmerHost {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        repeat(6) { ChatChannelSkeleton() }
                    }
                }
            } else if (filteredChannels.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (channels.isEmpty()) "No conversations yet" else "No matching conversations",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
            } else {
                val moderation = LocalModeration.current
                val blockedIds = moderation.blockedUserIds
                val (groupChats, unblockedDMs, blockedDMs) = remember(filteredChannels, blockedIds) {
                    val groups = filteredChannels.filter { !it.isDirectMessage }
                    val dms = filteredChannels.filter { it.isDirectMessage }
                    // Exclude the Vino DM — it's always represented by the pinned entry
                    val unblocked = dms.filter {
                        it.otherUserId !in blockedIds && it.otherUserId != "vino-bot"
                    }
                    val blocked = dms.filter { it.otherUserId in blockedIds }
                    Triple(groups, unblocked, blocked)
                }
                var localBlockedExpanded by rememberSaveable { mutableStateOf(blockedExpanded) }
                val isBlockedExpanded = if (onBlockedExpandedChange != null) blockedExpanded else localBlockedExpanded
                val setBlockedExpanded: (Boolean) -> Unit = { next ->
                    if (onBlockedExpandedChange != null) onBlockedExpandedChange(next)
                    else localBlockedExpanded = next
                }
                var localUnblockTarget by remember { mutableStateOf<JsChatChannel?>(null) }

                // Local fallback only when caller didn't hoist UnblockChannelDialogHost
                if (onRequestUnblockChannel == null) {
                    localUnblockTarget?.let { ch ->
                        AlertDialog(
                            onDismissRequest = { localUnblockTarget = null },
                            containerColor = MaterialTheme.colorScheme.surface,
                            title = {
                                Text(
                                    "Unblock ${ch.name}?",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            text = {
                                Text(
                                    "You will be able to see their messages again.",
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                )
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    moderation.onUnblock(ch.otherUserId)
                                    localUnblockTarget = null
                                }) {
                                    Text("Unblock", color = Color(0xFFFF7F33))
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { localUnblockTarget = null }) {
                                    Text("Cancel", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                }
                            }
                        )
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = channelListState,
                    cacheWindow = WdwListCacheWindow,
                    modifier = Modifier.padding(horizontal = 8.dp),
                    contentPadding = PaddingValues(bottom = 80.dp)
                ) {
                    if (groupChats.isNotEmpty()) {
                        item(key = "header_communities", contentType = "header") {
                            Text(
                                "COMMUNITIES",
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(
                                    start = 12.dp,
                                    top = 16.dp,
                                    bottom = 8.dp
                                )
                            )
                        }
                        items(
                            items = groupChats,
                            key = { "group_${it.id}" },
                            contentType = { "channel" }
                        ) { channel ->
                            ChannelItem(
                                channel = channel,
                                isSelected = channel.id == selectedChannelId,
                                onClick = { onChannelSelect(channel.id) }
                            )
                        }
                    }

                    if (unblockedDMs.isNotEmpty() || true) { // always show DMs section for Vino
                        item(key = "header_dms", contentType = "header") {
                            Text(
                                "DIRECT MESSAGES",
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(
                                    start = 12.dp,
                                    top = 16.dp,
                                    bottom = 8.dp
                                )
                            )
                        }
                        // Pinned Vino entry — always present
                        item(key = "vino_pinned_dm", contentType = "vino_dm") {
                            val vinoChannelId = channels
                                .find { it.isDirectMessage && it.otherUserId == "vino-bot" }
                                ?.id
                            val vinoDmSelected = selectedChannelId != null && vinoChannelId == selectedChannelId
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .clickable { onOpenVinoDm() },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (vinoDmSelected)
                                        WdwOrange.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.surface
                                ),
                                border = if (vinoDmSelected) BorderStroke(
                                    1.dp, WdwOrange.copy(alpha = 0.5f)
                                ) else null,
                                elevation = CardDefaults.cardElevation(0.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(
                                                androidx.compose.ui.graphics.Color(
                                                    0xFFFF7F33
                                                ).copy(alpha = 0.15f)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        var avatarFailed by remember { mutableStateOf(false) }
                                        var avatarRetryNonce by remember { mutableIntStateOf(0) }
                                        val reconnectEpoch by NetworkMonitor.reconnectEpoch.collectAsStateWithLifecycle()
                                        LaunchedEffect(reconnectEpoch) {
                                            if (avatarFailed) {
                                                avatarFailed = false
                                                avatarRetryNonce++
                                            }
                                        }
                                        if (!avatarFailed) {
                                            val ctx = LocalPlatformContext.current
                                            val req = remember(ctx) {
                                                wdwImageRequest(ctx, VinoAvatarUrl, 128, 128, Scale.FILL, "avatar128")
                                            }
                                            key(avatarRetryNonce) {
                                                AsyncImage(
                                                    model = req,
                                                    contentDescription = "Vino avatar",
                                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                                    contentScale = ContentScale.Crop,
                                                    onError = { avatarFailed = true }
                                                )
                                            }
                                        } else {
                                            Text(
                                                "✨",
                                                fontSize = 20.sp
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Vino",
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp
                                        )
                                        if (vinoChannelId != null) {
                                            ChannelDraftPreviewHost(
                                                channelId = vinoChannelId,
                                                isSelected = vinoDmSelected,
                                                fallbackText = "Your AI sommelier",
                                                fallbackAlpha = 0.5f,
                                                selectedFallbackAlpha = 0.7f,
                                            )
                                        } else {
                                            Text(
                                                "Your AI sommelier",
                                                color = MaterialTheme.colorScheme.onSurface
                                                    .copy(alpha = 0.5f),
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    Text(
                                        "🤖",
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                        items(
                            items = unblockedDMs,
                            key = { "dm_${it.id}" },
                            contentType = { "channel" }
                        ) { channel ->
                            ChannelItem(
                                channel = channel,
                                isSelected = channel.id == selectedChannelId,
                                onClick = { onChannelSelect(channel.id) },
                                onDelete = { onHideChannel(channel.id) },
                                onRequestDelete = onRequestDeleteChannel?.let { callback ->
                                    { callback(channel.id) }
                                },
                            )
                        }
                    }

                    if (blockedDMs.isNotEmpty()) {
                        item(key = "header_blocked", contentType = "header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { setBlockedExpanded(!isBlockedExpanded) }
                                    .padding(start = 12.dp, top = 16.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "BLOCKED (${blockedDMs.size})",
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    if (isBlockedExpanded)
                                        Icons.Default.KeyboardArrowDown
                                    else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Toggle",
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        if (isBlockedExpanded) {
                            items(
                                items = blockedDMs,
                                key = { "blocked_${it.id}" },
                                contentType = { "blocked_channel" }
                            ) { channel ->
                                // Gray out blocked channels
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                        .clickable {
                                            if (onRequestUnblockChannel != null) {
                                                onRequestUnblockChannel(channel)
                                            } else {
                                                localUnblockTarget = channel
                                            }
                                        },
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                    elevation = CardDefaults.cardElevation(0.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                channel.name.take(1).uppercase(),
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                channel.name,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                                maxLines = 1
                                            )
                                            Text(
                                                "Blocked",
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                                                fontSize = 11.sp
                                            )
                                        }
                                        Icon(
                                            WdwIcons.Block,
                                            contentDescription = "Blocked",
                                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                VerticalScrollbar(
                    adapter  = rememberScrollbarAdapter(channelListState),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .padding(end = 2.dp),
                    style    = wdwScrollbarStyle()
                )
                }
            }
        }
    }
}

@Composable
fun ChannelItem(
    channel: JsChatChannel,
    isSelected: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onRequestDelete: (() -> Unit)? = null,
    draftPreview: String = "",
) {
    val channelSubtitle = when (channel.id) {
        "wdw-community" -> "Everyone"
        "wdw-community-test" -> "Test Users"
        "wdw-members" -> "Members & Leaders"
        "wdw-leaders" -> "Leaders Only"
        else -> null
    }

    val bgColor = if (isSelected) WdwOrange else MaterialTheme.colorScheme.surfaceVariant

    var showDeleteConfirm by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Row(
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(30.dp)
                        .background(Color.White, RoundedCornerShape(1.5.dp))
                )
                Spacer(modifier = Modifier.width(8.dp))
            } else {
                Spacer(modifier = Modifier.width(11.dp))
            }

            Box(
                modifier = Modifier.size(40.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(
                            if (isSelected) Color.White.copy(alpha = 0.25f)
                            else WdwOrange
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (channel.image.isNotEmpty()) {
                        val ctx = LocalPlatformContext.current
                        val req = remember(channel.image, ctx) {
                            wdwImageRequest(ctx, channel.image, 128, 128, Scale.FILL, "avatar128")
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = "${channel.name} avatar",
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Text(
                            text = channel.name.take(1).uppercase(),
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                // Online presence dot for DM channels
                if (channel.isDirectMessage && channel.otherUserOnline) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .align(Alignment.BottomEnd)
                            .background(
                                if (isSelected) WdwOrange else MaterialTheme.colorScheme.surface,
                                CircleShape
                            )
                            .padding(2.dp)
                            .background(Color(0xFF44b700), CircleShape)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        channel.name,
                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (channel.muted == true) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "\uD83D\uDD15",
                            fontSize = 11.sp,
                        )
                    }
                }
                if (channelSubtitle != null) {
                    Text(
                        channelSubtitle,
                        color = if (isSelected) Color.White.copy(alpha = 0.9f) else WdwOrange,
                        fontSize = 10.sp
                    )
                }
                val blockedIds = LocalModeration.current.blockedUserIds
                val isLastMsgBlocked = channel.lastMessageUserId.isNotEmpty() &&
                        channel.lastMessageUserId in blockedIds
                val fallbackMsg = if (channel.lastMessage.isNotEmpty() && !isLastMsgBlocked) {
                    channel.lastMessage
                } else ""
                if (draftPreview.isNotBlank()) {
                    Text(
                        text = "Draft: ${draftPreview.replace('\n', ' ')}",
                        color = if (isSelected) Color.White else wdwAccentColor(),
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 12.sp,
                    )
                } else {
                    ChannelDraftPreviewHost(
                        channelId = channel.id,
                        isSelected = isSelected,
                        fallbackText = fallbackMsg,
                    )
                }
            }
            if (channel.unreadCount > 0) {
                Badge(containerColor = if (isSelected) Color.White else WdwOrange) {
                    Text(
                        channel.unreadCount.toString(),
                        color = if (isSelected) WdwOrange else Color.White
                    )
                }
            }

            // Delete icon for DM channels
            if (onDelete != null || onRequestDelete != null) {
                IconButton(
                    onClick = {
                        if (onRequestDelete != null) {
                            onRequestDelete()
                        } else {
                            showDeleteConfirm = true
                        }
                    },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete conversation",
                        tint = if (isSelected) Color.White
                            else MaterialTheme.colorScheme.onSurface
                                .copy(alpha = 0.4f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }

    // Confirmation dialog (fallback when caller didn't hoist DeleteChannelDialogHost)
    if (showDeleteConfirm && onRequestDelete == null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = {
                Text("Delete conversation?")
            },
            text = {
                Text(
                    "This conversation will be removed " +
                        "from your list. It will reappear " +
                        "if ${channel.name} sends you a " +
                        "new message."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    }
                ) {
                    Text(
                        "Delete",
                        color = Color(0xFFEF5350)
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatArea(
    modifier: Modifier,
    messagesFlow: StateFlow<List<JsChatMessage>>,
    isLoadingMessagesFlow: StateFlow<Boolean>,
    messagesLoadErrorFlow: StateFlow<String?>,
    channelName: String,
    selectedChannelId: String?,
    currentUserId: String?,
    isAdmin: Boolean,
    replyingToFlow: StateFlow<JsChatMessage?>,
    editingMessageFlow: StateFlow<JsChatMessage?>,
    typingUsersFlow: StateFlow<List<String>>,
    vinoRespondingFlow: StateFlow<Boolean>,
    messageSearchQueryFlow: StateFlow<String>,
    isMessageSearchOpenFlow: StateFlow<Boolean> = MutableStateFlow(false),
    channelDraftsFlow: StateFlow<Map<String, String>> = MutableStateFlow(emptyMap()),
    channelPendingFilesFlow: StateFlow<Map<String, org.w3c.files.File>> = MutableStateFlow(emptyMap()),
    editingDraftTextFlow: StateFlow<String> = MutableStateFlow(""),
    uploadingFileChannelsFlow: StateFlow<Set<String>> = MutableStateFlow(emptySet()),
    channelComposerResetNonceFlow: StateFlow<Long> = MutableStateFlow(0L),
    forwardingMessageFlow: StateFlow<JsChatMessage?> = MutableStateFlow(null),
    onForwardingMessageChange: ((JsChatMessage?) -> Unit)? = null,
    lightboxImageUrlFlow: StateFlow<String?> = MutableStateFlow(null),
    onLightboxImageUrlChange: ((String?) -> Unit)? = null,
    showClearConfirmFlow: StateFlow<Boolean> = MutableStateFlow(false),
    onShowClearConfirmChange: ((Boolean) -> Unit)? = null,
    isChannelInfoOpenFlow: StateFlow<Boolean> = MutableStateFlow(false),
    onChannelInfoOpenChange: ((Boolean) -> Unit)? = null,
    isGifPanelOpenFlow: StateFlow<Boolean> = MutableStateFlow(false),
    onGifPanelOpenChange: ((Boolean) -> Unit)? = null,
    isInputEmojiPickerOpenFlow: StateFlow<Boolean> = MutableStateFlow(false),
    onInputEmojiPickerOpenChange: ((Boolean) -> Unit)? = null,
    gifSearchQueryFlow: StateFlow<String> = MutableStateFlow(""),
    gifResultsFlow: StateFlow<List<Triple<String, String, String>>> = MutableStateFlow(emptyList()),
    onGifSearchQueryChange: ((String) -> Unit)? = null,
    onGifResultsChange: ((List<Triple<String, String, String>>) -> Unit)? = null,
    onOpenProfilePopover: ((userId: String, userName: String, userImage: String, isOnline: Boolean) -> Unit)? = null,
    onChannelDraftChange: (String, String) -> Unit = { _, _ -> },
    onChannelPendingFileChange: (String, org.w3c.files.File?) -> Unit = { _, _ -> },
    onEditingDraftTextChange: (String) -> Unit = {},
    onMessageSearchOpenChange: (Boolean) -> Unit = {},
    getChannelScrollPosition: (String) -> MessagingViewModel.ScrollPosition? = { null },
    onSaveChannelScrollPosition: (String, Int, Int, Boolean) -> Unit = { _, _, _, _ -> },
    onRetryLoadMessages: () -> Unit,
    onSendMessage: (String, org.w3c.files.File?) -> Unit,
    onSendDroppedFile: (org.w3c.files.File) -> Unit = { onSendMessage("", it) },
    onReply: (JsChatMessage) -> Unit,
    onDelete: (String) -> Unit,
    onCancelReply: () -> Unit,
    onReaction: (String, String) -> Unit,
    onEdit: (JsChatMessage) -> Unit,
    onEditMessage: (String, String) -> Unit,
    onCancelEditing: () -> Unit,
    onTyping: () -> Unit,
    onBack: (() -> Unit)?,
    onSearchQueryChange: (String) -> Unit,
    onOpenThread: (JsChatMessage) -> Unit,
    onPin: (String) -> Unit,
    onUnpin: (String) -> Unit,
    onSendGif: (String, String) -> Unit,
    onForward: (String, String) -> Unit,
    channels: List<JsChatChannel>,
    onOpenSettings: () -> Unit = {},
    onClearVinoChat: () -> Unit = {},
    onRefreshChannelMembers: () -> Unit = {},
    isVinoDm: Boolean = false,
) {
    var activeReactionMessageId by remember(selectedChannelId) { mutableStateOf<String?>(null) }
    var localInputEmojiPickerOpen by remember(selectedChannelId) { mutableStateOf(false) }
    var localGifPanelOpen by remember(selectedChannelId) { mutableStateOf(false) }
    var localForwardingMessage by remember(selectedChannelId) { mutableStateOf<JsChatMessage?>(null) }
    var localLightboxImageUrl by remember(selectedChannelId) { mutableStateOf<String?>(null) }
    var localChannelInfoOpen by remember(selectedChannelId) { mutableStateOf(false) }
    var localShowClearConfirm by remember(selectedChannelId) { mutableStateOf(false) }
    var isDragging by remember(selectedChannelId) { mutableStateOf(false) }

    val hoistedInputEmojiPickerOpen by isInputEmojiPickerOpenFlow.collectAsStateWithLifecycle()
    val hoistedGifPanelOpen by isGifPanelOpenFlow.collectAsStateWithLifecycle()
    val hoistedForwardingMessage by forwardingMessageFlow.collectAsStateWithLifecycle()
    val hoistedLightboxImageUrl by lightboxImageUrlFlow.collectAsStateWithLifecycle()
    val hoistedChannelInfoOpen by isChannelInfoOpenFlow.collectAsStateWithLifecycle()
    val hoistedShowClearConfirm by showClearConfirmFlow.collectAsStateWithLifecycle()

    val isInputEmojiPickerOpen = if (onInputEmojiPickerOpenChange != null) hoistedInputEmojiPickerOpen else localInputEmojiPickerOpen
    val setInputEmojiPickerOpen: (Boolean) -> Unit = { open ->
        if (onInputEmojiPickerOpenChange != null) onInputEmojiPickerOpenChange(open)
        else {
            if (open) localGifPanelOpen = false
            localInputEmojiPickerOpen = open
        }
    }
    val isGifPanelOpen = if (onGifPanelOpenChange != null) hoistedGifPanelOpen else localGifPanelOpen
    val setGifPanelOpen: (Boolean) -> Unit = { open ->
        if (onGifPanelOpenChange != null) onGifPanelOpenChange(open)
        else {
            if (open) localInputEmojiPickerOpen = false
            localGifPanelOpen = open
        }
    }
    val forwardingMessage = if (onForwardingMessageChange != null) hoistedForwardingMessage else localForwardingMessage
    val setForwardingMessage: (JsChatMessage?) -> Unit = { msg ->
        if (onForwardingMessageChange != null) onForwardingMessageChange(msg)
        else localForwardingMessage = msg
    }
    val lightboxImageUrl = if (onLightboxImageUrlChange != null) hoistedLightboxImageUrl else localLightboxImageUrl
    val setLightboxImageUrl: (String?) -> Unit = { url ->
        if (onLightboxImageUrlChange != null) onLightboxImageUrlChange(url)
        else localLightboxImageUrl = url
    }
    val isChannelInfoOpen = if (onChannelInfoOpenChange != null) hoistedChannelInfoOpen else localChannelInfoOpen
    val showClearConfirm = if (onShowClearConfirmChange != null) hoistedShowClearConfirm else localShowClearConfirm
    val setShowClearConfirm: (Boolean) -> Unit = { show ->
        if (onShowClearConfirmChange != null) onShowClearConfirmChange(show)
        else localShowClearConfirm = show
    }

    val closePickers = {
        activeReactionMessageId = null
        setInputEmojiPickerOpen(false)
        setGifPanelOpen(false)
    }

    if (selectedChannelId == null) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text("Select a conversation to start chatting", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
        return
    }

    val channelMembers = LocalChannelMembers.current

    val currentOnSendDroppedFile by rememberUpdatedState(onSendDroppedFile)

    // Scoped native CMP 1.13 Web Drag & Drop target (preserves active text draft & staged file)
    val chatDropTarget = remember(selectedChannelId) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                isDragging = true
            }

            override fun onExited(event: DragAndDropEvent) {
                isDragging = false
            }

            override fun onEnded(event: DragAndDropEvent) {
                isDragging = false
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                isDragging = false
                val dt = extractDragDataTransfer(event) ?: return false
                val files = dt.files
                val file = if (files.length > 0) files.item(0) else null
                if (file != null) {
                    currentOnSendDroppedFile(file)
                    return true
                }
                return false
            }
        }
    }

    Box(
        modifier = modifier.dragAndDropTarget(
            shouldStartDragAndDrop = { event ->
                val dt = extractDragDataTransfer(event)
                dt != null && isFileDragTransfer(dt)
            },
            target = chatDropTarget,
        )
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            val isSearchVisible by isMessageSearchOpenFlow.collectAsStateWithLifecycle()
            val parity = LocalChatParity.current
            val pinnedMessages by parity.pinnedMessagesFlow.collectAsStateWithLifecycle()
            val activeChannelObj = remember(channels, selectedChannelId) {
                channels.find { it.id == selectedChannelId }
            }
            val isChannelMuted = activeChannelObj?.muted == true

            // Chat Header (clickable title opens 3-tab Channel Info modal)
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { parity.onOpenChannelInfo(0) }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    ) {
                        Text(
                            channelName,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isChannelMuted) {
                            Spacer(Modifier.width(6.dp))
                            Text("\uD83D\uDD15", fontSize = 14.sp)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    if (onBack != null) {
                        Text(
                            "< Back",
                            color = Color(0xFFFF7F33),
                            modifier = Modifier.clickable { onBack() }.padding(8.dp)
                        )
                    }
                },
                actions = {
                    // Clear chat — only shown in the Vino DM
                    if (isVinoDm) {
                        if (showClearConfirm) {
                            AlertDialog(
                                onDismissRequest = { setShowClearConfirm(false) },
                                containerColor = MaterialTheme.colorScheme.surface,
                                title = {
                                    Text(
                                        "Clear chat history?",
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                text = {
                                    Text(
                                        "All messages in this conversation will be permanently deleted. Vino will start fresh with no prior context.",
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                    )
                                },
                                confirmButton = {
                                    TextButton(onClick = {
                                        onClearVinoChat()
                                        setShowClearConfirm(false)
                                    }) {
                                        Text("Clear", color = Color(0xFFE53935))
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { setShowClearConfirm(false) }) {
                                        Text(
                                            "Cancel",
                                            color = MaterialTheme.colorScheme.onSurface
                                                .copy(alpha = 0.6f)
                                        )
                                    }
                                }
                            )
                        }
                        IconButton(onClick = { setShowClearConfirm(true) }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Clear Vino chat history",
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    }
                    IconButton(onClick = {
                        val nextVisible = !isSearchVisible
                        onMessageSearchOpenChange(nextVisible)
                        if (!nextVisible) onSearchQueryChange("")
                    }) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = "Search messages",
                            tint = if (isSearchVisible) WdwOrange else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = {
                            parity.onOpenChannelInfo(0)
                        },
                        modifier = Modifier.semantics {
                            contentDescription = "Channel info"
                        },
                    ) {
                        Text(
                            "\u2139\uFE0F",
                            fontSize = 18.sp,
                            color = if (isChannelInfoOpen) wdwAccentColor() else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    // Settings
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            )

            // Live Pinned Message Banner (click text -> jump; click "N pinned" -> Channel Info Pinned tab)
            if (pinnedMessages.isNotEmpty()) {
                WdwPinnedMessageBanner(
                    pinnedMessages = pinnedMessages,
                    onJumpToPinned = { msg ->
                        parity.onJumpToMessage(
                            selectedChannelId,
                            msg.id,
                            msg.parentId.takeIf { it.isNotBlank() },
                        )
                    },
                    onOpenPinnedTab = { parity.onOpenChannelInfo(2) },
                )
            }

            // Isolated message search + feed host so message/search updates don't recompose header or composer
            ChatMessageFeedHost(
                modifier = Modifier.weight(1f),
                selectedChannelId = selectedChannelId,
                isSearchVisible = isSearchVisible,
                messageSearchQueryFlow = messageSearchQueryFlow,
                onSearchQueryChange = onSearchQueryChange,
                getChannelScrollPosition = getChannelScrollPosition,
                onSaveChannelScrollPosition = onSaveChannelScrollPosition,
                messagesFlow = messagesFlow,
                isLoadingMessagesFlow = isLoadingMessagesFlow,
                messagesLoadErrorFlow = messagesLoadErrorFlow,
                onRetryLoadMessages = onRetryLoadMessages,
                currentUserId = currentUserId,
                isAdmin = isAdmin,
                activeReactionMessageId = activeReactionMessageId,
                onSetActiveReactionMessageId = { activeReactionMessageId = it },
                onClosePickers = closePickers,
                onReply = onReply,
                onDelete = onDelete,
                onReaction = onReaction,
                onEdit = onEdit,
                onOpenThread = onOpenThread,
                onPin = onPin,
                onUnpin = onUnpin,
                onForwardMessage = { setForwardingMessage(it) },
                onOpenProfilePopover = onOpenProfilePopover,
            )

            // Isolated typing indicator host (typing pulses only recompose this node)
            TypingIndicatorHost(typingUsersFlow = typingUsersFlow)

            // Isolated Vino AI thinking indicator host
            VinoThinkingIndicatorHost(vinoRespondingFlow = vinoRespondingFlow)

            // Isolated composer host (reply/edit/smart-reply/rewrite updates only recompose composer)
            val selectedIsGroup = remember(channels, selectedChannelId) {
                channels.find { it.id == selectedChannelId }?.isDirectMessage == false
            }
            ChatComposerHost(
                selectedChannelId = selectedChannelId,
                channelDraftsFlow = channelDraftsFlow,
                channelPendingFilesFlow = channelPendingFilesFlow,
                editingDraftTextFlow = editingDraftTextFlow,
                uploadingFileChannelsFlow = uploadingFileChannelsFlow,
                channelComposerResetNonceFlow = channelComposerResetNonceFlow,
                gifSearchQueryFlow = gifSearchQueryFlow,
                gifResultsFlow = gifResultsFlow,
                onGifSearchQueryChange = onGifSearchQueryChange,
                onGifResultsChange = onGifResultsChange,
                onChannelDraftChange = onChannelDraftChange,
                onChannelPendingFileChange = onChannelPendingFileChange,
                onEditingDraftTextChange = onEditingDraftTextChange,
                replyingToFlow = replyingToFlow,
                editingMessageFlow = editingMessageFlow,
                onCancelReply = onCancelReply,
                onSendMessage = onSendMessage,
                onEditMessage = onEditMessage,
                onCancelEditing = onCancelEditing,
                onTyping = onTyping,
                isEmojiPickerOpen = isInputEmojiPickerOpen,
                onToggleEmojiPicker = {
                    if (isInputEmojiPickerOpen) {
                        setInputEmojiPickerOpen(false)
                    } else {
                        closePickers()
                        setInputEmojiPickerOpen(true)
                    }
                },
                onClosePickers = closePickers,
                isGifPanelOpen = isGifPanelOpen,
                onToggleGifPanel = {
                    if (isGifPanelOpen) {
                        setGifPanelOpen(false)
                    } else {
                        closePickers()
                        setGifPanelOpen(true)
                    }
                },
                onCloseGifPanel = { setGifPanelOpen(false) },
                onSendGif = onSendGif,
                isGroupChannel = selectedIsGroup,
            )
        }

        // Forward dialog
        val msgToForward = forwardingMessage
        if (msgToForward != null) {
            ForwardMessageDialog(
                message = msgToForward,
                channels = channels,
                onForward = { text, channelId ->
                    onForward(text, channelId)
                    setForwardingMessage(null)
                },
                onDismiss = { setForwardingMessage(null) }
            )
        }

        // Legacy single-URL lightbox fallback routed into upgraded Multi-Photo Lightbox
        val lbImgUrl = lightboxImageUrl
        if (lbImgUrl != null) {
            val parityForLb = LocalChatParity.current
            LaunchedEffect(lbImgUrl) {
                parityForLb.onOpenLightbox(listOf(LightboxPhotoItem(url = lbImgUrl)), 0)
                setLightboxImageUrl(null)
            }
        }

        // Drag overlay
        if (isDragging) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .border(
                        width = 3.dp,
                        color = Color(0xFFFF7F33),
                        shape = RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "\uD83D\uDCCE",
                        fontSize = 40.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Drop file here",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    } // end Box
}

@Composable
private fun ChatMessageFeedHost(
    modifier: Modifier,
    selectedChannelId: String,
    isSearchVisible: Boolean,
    messageSearchQueryFlow: StateFlow<String>,
    onSearchQueryChange: (String) -> Unit,
    getChannelScrollPosition: (String) -> MessagingViewModel.ScrollPosition?,
    onSaveChannelScrollPosition: (String, Int, Int, Boolean) -> Unit,
    messagesFlow: StateFlow<List<JsChatMessage>>,
    isLoadingMessagesFlow: StateFlow<Boolean>,
    messagesLoadErrorFlow: StateFlow<String?>,
    onRetryLoadMessages: () -> Unit,
    currentUserId: String?,
    isAdmin: Boolean,
    activeReactionMessageId: String?,
    onSetActiveReactionMessageId: (String?) -> Unit,
    onClosePickers: () -> Unit,
    onReply: (JsChatMessage) -> Unit,
    onDelete: (String) -> Unit,
    onReaction: (String, String) -> Unit,
    onEdit: (JsChatMessage) -> Unit,
    onOpenThread: (JsChatMessage) -> Unit,
    onPin: (String) -> Unit,
    onUnpin: (String) -> Unit,
    onForwardMessage: (JsChatMessage) -> Unit,
    onOpenProfilePopover: ((userId: String, userName: String, userImage: String, isOnline: Boolean) -> Unit)? = null,
) {
    val searchQuery by messageSearchQueryFlow.collectAsStateWithLifecycle()
    val messages by messagesFlow.collectAsStateWithLifecycle()
    val isLoadingMessages by isLoadingMessagesFlow.collectAsStateWithLifecycle()
    val messagesLoadError by messagesLoadErrorFlow.collectAsStateWithLifecycle()
    val todayDateKey = LocalTodayDateKey.current
    val parity = LocalChatParity.current
    val hasMoreNewer by parity.hasMoreNewerMessagesFlow.collectAsStateWithLifecycle()
    val highlightedMsgId by parity.highlightedMessageIdFlow.collectAsStateWithLifecycle()
    val jumpTargetMsgId by parity.jumpScrollTargetMessageIdFlow.collectAsStateWithLifecycle()
    val scrollToBottomNonce by parity.scrollToBottomNonceFlow.collectAsStateWithLifecycle()
    val unreadDivider by parity.unreadDividerFlow.collectAsStateWithLifecycle()
    val channelReadStates by parity.channelReadStatesFlow.collectAsStateWithLifecycle()

    val filteredMessages = remember(messages, searchQuery) {
        if (searchQuery.isBlank()) messages
        else messages.filter { it.text.contains(searchQuery, ignoreCase = true) }
    }

    val latestSaveScroll by rememberUpdatedState(onSaveChannelScrollPosition)
    val latestSearchQuery by rememberUpdatedState(searchQuery)

    key(selectedChannelId) {
        val savedScroll = remember(selectedChannelId) {
            getChannelScrollPosition(selectedChannelId)
        }
        val listState = rememberWdwLazyListState(
            initialFirstVisibleItemIndex = savedScroll?.index ?: 0,
            initialFirstVisibleItemScrollOffset = savedScroll?.offset ?: 0,
        )
        val isAtBottom by remember(listState) {
            derivedStateOf {
                val total = listState.layoutInfo.totalItemsCount
                if (total == 0) true
                else {
                    val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                    lastVisible >= total - 2
                }
            }
        }
        // Only skip initial bottom-jump when returning to a saved scrolled-up position;
        // if the user was at the bottom (wasAtBottom == true), jump to the newest bottom message.
        var hasDoneInitialScroll by remember(selectedChannelId) {
            mutableStateOf(savedScroll != null && !savedScroll.wasAtBottom)
        }
        var hasDoneUnreadScroll by remember(selectedChannelId) { mutableStateOf(false) }
        var userScrolledManually by remember(selectedChannelId) { mutableStateOf(false) }
        var handledScrollToBottomNonce by remember(selectedChannelId) {
            mutableIntStateOf(scrollToBottomNonce)
        }
        var lastSeenCount by remember(selectedChannelId) {
            mutableIntStateOf(filteredMessages.size)
        }
        var lastSeenMessageId by remember(selectedChannelId) {
            mutableStateOf(filteredMessages.lastOrNull()?.id)
        }
        var wasSearching by remember(selectedChannelId) {
            mutableStateOf(searchQuery.isNotBlank())
        }
        var unreadCount by remember(selectedChannelId) { mutableIntStateOf(0) }

        LaunchedEffect(listState.isScrollInProgress) {
            if (listState.isScrollInProgress) {
                userScrolledManually = true
            }
        }

        LaunchedEffect(listState, selectedChannelId) {
            snapshotFlow {
                Triple(
                    listState.firstVisibleItemIndex,
                    listState.firstVisibleItemScrollOffset,
                    isAtBottom,
                )
            }
                .distinctUntilChanged()
                .collect { (idx, off, atBottom) ->
                    if (latestSearchQuery.isBlank() && listState.layoutInfo.totalItemsCount > 0) {
                        latestSaveScroll(selectedChannelId, idx, off, atBottom)
                    }
                }
        }

        DisposableEffect(selectedChannelId, listState) {
            onDispose {
                if (latestSearchQuery.isBlank() && listState.layoutInfo.totalItemsCount > 0) {
                    latestSaveScroll(
                        selectedChannelId,
                        listState.firstVisibleItemIndex,
                        listState.firstVisibleItemScrollOffset,
                        isAtBottom,
                    )
                }
            }
        }

        val firstMessageId = filteredMessages.firstOrNull()?.id
        val lastMessageId = filteredMessages.lastOrNull()?.id
        LaunchedEffect(filteredMessages.size, lastMessageId, searchQuery) {
            if (searchQuery.isNotBlank()) {
                wasSearching = true
                unreadCount = 0
                lastSeenCount = filteredMessages.size
                lastSeenMessageId = lastMessageId
                return@LaunchedEffect
            }
            if (wasSearching) {
                wasSearching = false
                unreadCount = 0
                lastSeenCount = filteredMessages.size
                lastSeenMessageId = lastMessageId
                return@LaunchedEffect
            }
            if (filteredMessages.isEmpty()) {
                lastSeenCount = 0
                lastSeenMessageId = null
                return@LaunchedEffect
            }
            if (jumpTargetMsgId != null) {
                lastSeenCount = filteredMessages.size
                lastSeenMessageId = lastMessageId
                return@LaunchedEffect
            }
            if (!hasDoneInitialScroll) {
                val unreadTargetIdx = unreadDivider?.firstUnreadMessageId?.let { id ->
                    filteredMessages.indexOfFirst { it.id == id }.takeIf { it >= 0 }
                }
                if (unreadTargetIdx != null) {
                    hasDoneUnreadScroll = true
                }
                listState.scrollToItem(unreadTargetIdx ?: filteredMessages.lastIndex)
                hasDoneInitialScroll = true
                unreadCount = 0
            } else {
                val newest = filteredMessages.last()
                val added = filteredMessages.size - lastSeenCount
                if (added > 0 && newest.id != lastSeenMessageId && !hasMoreNewer) {
                    if (isAtBottom || newest.userId == currentUserId) {
                        listState.animateScrollToItem(filteredMessages.lastIndex)
                        unreadCount = 0
                    } else {
                        unreadCount += added
                    }
                }
            }
            lastSeenCount = filteredMessages.size
            lastSeenMessageId = lastMessageId
        }

        // One-shot scroll to unread divider when cached channel snapshot resolves asynchronously
        LaunchedEffect(unreadDivider?.firstUnreadMessageId, filteredMessages.size) {
            val firstUnreadId = unreadDivider?.firstUnreadMessageId ?: return@LaunchedEffect
            if (hasDoneUnreadScroll || userScrolledManually || jumpTargetMsgId != null || searchQuery.isNotBlank()) {
                return@LaunchedEffect
            }
            val unreadIdx = filteredMessages.indexOfFirst { it.id == firstUnreadId }
            if (unreadIdx >= 0) {
                listState.scrollToItem(unreadIdx)
                hasDoneInitialScroll = true
                hasDoneUnreadScroll = true
                unreadCount = 0
            }
        }

        // Jump-to-Message scroll when requested (keyed on window boundaries, not just size)
        LaunchedEffect(jumpTargetMsgId, firstMessageId, lastMessageId, filteredMessages.size) {
            val targetId = jumpTargetMsgId ?: return@LaunchedEffect
            val targetIdx = filteredMessages.indexOfFirst { it.id == targetId }
            if (targetIdx >= 0) {
                hasDoneInitialScroll = true
                listState.animateScrollToItem(targetIdx)
                parity.onClearJumpScrollTarget()
            }
        }

        // Explicit Jump-to-Latest scroll trigger from ViewModel
        LaunchedEffect(scrollToBottomNonce, filteredMessages.size, lastMessageId, hasMoreNewer) {
            if (scrollToBottomNonce != handledScrollToBottomNonce && filteredMessages.isNotEmpty() && !hasMoreNewer) {
                handledScrollToBottomNonce = scrollToBottomNonce
                hasDoneInitialScroll = true
                listState.animateScrollToItem(filteredMessages.lastIndex)
                unreadCount = 0
            }
        }

        // Clear unread count & unread divider after dwelling at the live bottom
        LaunchedEffect(isAtBottom, hasMoreNewer, unreadDivider) {
            if (isAtBottom && !hasMoreNewer) {
                unreadCount = 0
                if (unreadDivider != null) {
                    kotlinx.coroutines.delay(1500L)
                    parity.onClearUnreadDivider()
                }
            }
        }

        val coroutineScope = rememberCoroutineScope()

        Column(modifier = modifier) {
            AnimatedVisibility(visible = isSearchVisible) {
                SearchBar(
                    label = "Search messages",
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // ─── CatchUp Banner (Phase 4 — isolated collection scope) ───────────
                CatchUpBannerHost(
                    modifier = Modifier.align(Alignment.TopCenter).zIndex(10f)
                )

                val lastVinoBotIndex = remember(filteredMessages) {
                    filteredMessages.indexOfLast { it.userId == "vino-bot" }
                }
                // Map each reader to the latest own message they have read (overlapping read-receipt avatar stack)
                val readersByMessageId = remember(filteredMessages, channelReadStates, currentUserId) {
                    if (channelReadStates.isEmpty() || currentUserId.isNullOrBlank()) {
                        emptyMap()
                    } else {
                        val result = HashMap<String, MutableList<ChannelReadState>>()
                        val ownMsgs = filteredMessages.filter { it.userId == currentUserId && !it.isDeleted }
                        for (reader in channelReadStates) {
                            if (reader.userId == currentUserId || reader.userId == "vino-bot") continue
                            val latestReadOwn = ownMsgs.lastOrNull { it.createdAt <= reader.lastReadIso }
                            if (latestReadOwn != null) {
                                result.getOrPut(latestReadOwn.id) { mutableListOf() }.add(reader)
                            }
                        }
                        result
                    }
                }
                val currentLoadError = messagesLoadError
                if (isLoadingMessages && filteredMessages.isEmpty()) {
                    ShimmerHost {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            ChatMessageSkeleton(isOwn = false)
                            ChatMessageSkeleton(isOwn = true)
                            ChatMessageSkeleton(isOwn = false)
                            ChatMessageSkeleton(isOwn = false)
                            ChatMessageSkeleton(isOwn = true)
                        }
                    }
                } else if (messages.isEmpty() && currentLoadError != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        OfflineOrErrorState(
                            title = "Couldn't load messages",
                            subtitle = currentLoadError,
                            onRetry = onRetryLoadMessages,
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        cacheWindow = WdwListCacheWindow,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        itemsIndexed(
                            items = filteredMessages,
                            key = { _, message -> message.id },
                            contentType = { _, message ->
                                when {
                                    message.isDeleted -> "deleted"
                                    message.userId == "vino-bot" -> "vino"
                                    else -> "message"
                                }
                            }
                        ) { index, message ->
                            // Date separator: show when local date changes from previous message
                            val currentDate = remember(message.createdAt) {
                                extractDatePart(message.createdAt)
                            }
                            val prevMsg = if (index > 0) filteredMessages[index - 1] else null
                            val prevCreatedAt = prevMsg?.createdAt
                            val previousDate = remember(prevCreatedAt) {
                                prevCreatedAt?.let { extractDatePart(it) }
                            }
                            if (currentDate != previousDate) {
                                val formattedDateLabel = remember(currentDate, todayDateKey) {
                                    formatDateLabel(currentDate)
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = formattedDateLabel,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                        fontSize = 11.sp,
                                        modifier = Modifier
                                            .background(
                                                MaterialTheme.colorScheme.surfaceVariant,
                                                RoundedCornerShape(12.dp)
                                            )
                                            .padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            // Unread boundary divider (— N New Messages —)
                            val activeUnread = unreadDivider?.takeIf {
                                it.firstUnreadMessageId == message.id
                            }
                            val showUnreadHere = activeUnread != null
                            if (activeUnread != null) {
                                WdwUnreadDivider(unreadCount = activeUnread.unreadCount)
                            }

                            // Consecutive sender grouping (collapse repeated avatar/name on adjacent non-deleted messages)
                            val isGroupedWithPrev = prevMsg != null &&
                                currentDate == previousDate &&
                                !showUnreadHere &&
                                !prevMsg.isDeleted &&
                                !message.isDeleted &&
                                prevMsg.userId == message.userId &&
                                message.userId != "vino-bot"

                            MessageBubble(
                                message = message,
                                isMe = message.userId == currentUserId,
                                isAdmin = isAdmin,
                                onReply = { onReply(message) },
                                onDelete = { onDelete(message.id) },
                                onReaction = { type -> onReaction(message.id, type) },
                                onEdit = { onEdit(message) },
                                isEmojiPickerOpen = activeReactionMessageId == message.id,
                                onToggleEmojiPicker = {
                                    if (activeReactionMessageId == message.id) {
                                        onSetActiveReactionMessageId(null)
                                    } else {
                                        onClosePickers()
                                        onSetActiveReactionMessageId(message.id)
                                    }
                                },
                                onClosePickers = onClosePickers,
                                onEmojiPickerOpen = {
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(index)
                                    }
                                },
                                onOpenThread = { onOpenThread(message) },
                                onPin = { onPin(message.id) },
                                onUnpin = { onUnpin(message.id) },
                                onForward = { onForwardMessage(message) },
                                onOpenProfilePopover = onOpenProfilePopover,
                                currentUserId = currentUserId,
                                isLastVinoMessage = index == lastVinoBotIndex,
                                channelId = selectedChannelId,
                                isGroupedWithPrev = isGroupedWithPrev,
                                isHighlighted = highlightedMsgId == message.id,
                                readReceiptAvatars = readersByMessageId[message.id].orEmpty(),
                            )
                        }
                    }
                }

                // Floating "Jump to Latest" pill (mid-history trap recovery) or scroll-to-bottom FAB
                if (!isAtBottom || hasMoreNewer) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 16.dp)
                    ) {
                        if (hasMoreNewer) {
                            Surface(
                                onClick = {
                                    parity.onJumpToLatest()
                                    unreadCount = 0
                                },
                                color = WdwOrangeButton,
                                shape = RoundedCornerShape(20.dp),
                                shadowElevation = 6.dp,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                ) {
                                    Icon(
                                        Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Jump to latest messages",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "Jump to Latest",
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        } else {
                            Surface(
                                onClick = {
                                    coroutineScope.launch {
                                        if (filteredMessages.isNotEmpty()) {
                                            listState.animateScrollToItem(filteredMessages.size - 1)
                                        }
                                        unreadCount = 0
                                    }
                                },
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = CircleShape,
                                modifier = Modifier.size(40.dp),
                                shadowElevation = 4.dp
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Icon(
                                        Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Scroll to bottom",
                                        tint = Color(0xFFFF7F33),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            if (unreadCount > 0) {
                                Badge(
                                    containerColor = Color(0xFFFF7F33),
                                    modifier = Modifier.align(Alignment.TopEnd)
                                ) {
                                    Text(
                                        unreadCount.toString(),
                                        color = Color.White,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatchUpBannerHost(modifier: Modifier = Modifier) {
    val aiState = LocalAi.current
    val catchUp by aiState.catchUpStateFlow.collectAsStateWithLifecycle()
    val currentCatchUp = catchUp
    if (currentCatchUp !is MessagingViewModel.CatchUpState.Hidden) {
        Box(modifier = modifier) {
            when (currentCatchUp) {
                is MessagingViewModel.CatchUpState.Available -> {
                    Surface(
                        onClick = { aiState.onSummarize() },
                        color = Color(0xFF9C6ADE),
                        shape = RoundedCornerShape(20.dp),
                        shadowElevation = 4.dp,
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text("✨", fontSize = 14.sp)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "What did I miss? (${currentCatchUp.count} new)",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                is MessagingViewModel.CatchUpState.Loading -> {
                    Surface(
                        color = Color(0xFF9C6ADE),
                        shape = RoundedCornerShape(20.dp),
                        shadowElevation = 4.dp,
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 1.5.dp,
                                color = Color.White
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Summarizing...",
                                color = Color.White,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
                is MessagingViewModel.CatchUpState.Ready -> {
                    Card(
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        elevation = CardDefaults.cardElevation(4.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "✨ Catch-Up Summary",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = Color(0xFF9C6ADE),
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { aiState.onDismissCatchUp() },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Dismiss",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            val s = currentCatchUp.summary
                            if (s.key_topics.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text("📋 Key Topics", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                s.key_topics.forEach { Text("  • $it", fontSize = 13.sp) }
                            }
                            if (s.decisions.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text("✅ Decisions", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                s.decisions.forEach { Text("  • $it", fontSize = 13.sp) }
                            }
                            if (s.mentions_of_you.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text("📌 Your Mentions", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                s.mentions_of_you.forEach { Text("  • $it", fontSize = 13.sp) }
                            }
                            if (s.action_items.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text("🎯 Action Items", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                s.action_items.forEach { Text("  • $it", fontSize = 13.sp) }
                            }
                            if (s.vibe.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "🍷 Vibe: ${s.vibe}",
                                    fontSize = 13.sp,
                                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }
                is MessagingViewModel.CatchUpState.Error -> {
                    Surface(
                        onClick = { aiState.onDismissCatchUp() },
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Text(
                            currentCatchUp.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
                is MessagingViewModel.CatchUpState.Hidden -> Unit
            }
        }
    }
}

@Composable
private fun TypingIndicatorHost(typingUsersFlow: StateFlow<List<String>>) {
    val typingUsers by typingUsersFlow.collectAsStateWithLifecycle()
    AnimatedVisibility(
        visible = typingUsers.isNotEmpty(),
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        val typingText = when (typingUsers.size) {
            1 -> "${typingUsers.first()} is typing..."
            2 -> "${typingUsers[0]} and ${typingUsers[1]} are typing..."
            else -> "Several people are typing..."
        }
        Text(
            text = typingText,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            fontSize = 12.sp,
            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun VinoThinkingIndicatorHost(vinoRespondingFlow: StateFlow<Boolean>) {
    val vinoResponding by vinoRespondingFlow.collectAsStateWithLifecycle()
    AnimatedVisibility(
        visible = vinoResponding,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
        ) {
            Text(
                text = "\uD83E\uDD16",
                fontSize = 14.sp
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Vino is thinking...",
                color = Color(0xFF9C6ADE),
                fontSize = 12.sp,
                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
            )
            Spacer(Modifier.width(6.dp))
            WdwLoadingIndicator(
                color = Color(0xFF9C6ADE),
                size = 18.dp,
            )
        }
    }
}

@Composable
private fun ChatComposerHost(
    selectedChannelId: String,
    channelDraftsFlow: StateFlow<Map<String, String>>,
    channelPendingFilesFlow: StateFlow<Map<String, org.w3c.files.File>>,
    editingDraftTextFlow: StateFlow<String>,
    uploadingFileChannelsFlow: StateFlow<Set<String>>,
    channelComposerResetNonceFlow: StateFlow<Long> = MutableStateFlow(0L),
    gifSearchQueryFlow: StateFlow<String> = MutableStateFlow(""),
    gifResultsFlow: StateFlow<List<Triple<String, String, String>>> = MutableStateFlow(emptyList()),
    onGifSearchQueryChange: ((String) -> Unit)? = null,
    onGifResultsChange: ((List<Triple<String, String, String>>) -> Unit)? = null,
    onChannelDraftChange: (String, String) -> Unit,
    onChannelPendingFileChange: (String, org.w3c.files.File?) -> Unit,
    onEditingDraftTextChange: (String) -> Unit,
    replyingToFlow: StateFlow<JsChatMessage?>,
    editingMessageFlow: StateFlow<JsChatMessage?>,
    onCancelReply: () -> Unit,
    onSendMessage: (String, org.w3c.files.File?) -> Unit,
    onEditMessage: (String, String) -> Unit,
    onCancelEditing: () -> Unit,
    onTyping: () -> Unit,
    isEmojiPickerOpen: Boolean,
    onToggleEmojiPicker: () -> Unit,
    onClosePickers: () -> Unit,
    isGifPanelOpen: Boolean,
    onToggleGifPanel: () -> Unit,
    onCloseGifPanel: () -> Unit,
    onSendGif: (String, String) -> Unit,
    isGroupChannel: Boolean,
) {
    val replyingTo by replyingToFlow.collectAsStateWithLifecycle()
    val editingMessage by editingMessageFlow.collectAsStateWithLifecycle()
    val channelDrafts by channelDraftsFlow.collectAsStateWithLifecycle()
    val channelPendingFiles by channelPendingFilesFlow.collectAsStateWithLifecycle()
    val editingDraftText by editingDraftTextFlow.collectAsStateWithLifecycle()
    val uploadingChannels by uploadingFileChannelsFlow.collectAsStateWithLifecycle()
    val composerResetNonce by channelComposerResetNonceFlow.collectAsStateWithLifecycle()
    val gifSearchQuery by gifSearchQueryFlow.collectAsStateWithLifecycle()
    val gifResults by gifResultsFlow.collectAsStateWithLifecycle()
    val currentReplyingTo = replyingTo
    val currentEditing = editingMessage
    val composerKey = if (currentEditing != null) {
        "edit:$selectedChannelId:${currentEditing.id}"
    } else {
        "ch:$selectedChannelId"
    }
    val activeDraftText = if (currentEditing != null) {
        editingDraftText
    } else {
        channelDrafts[selectedChannelId].orEmpty()
    }
    val activeSelectedFile = if (currentEditing != null) {
        null
    } else {
        channelPendingFiles[selectedChannelId]
    }

    AnimatedVisibility(
        visible = currentReplyingTo != null,
        enter = slideInVertically(initialOffsetY = { it }),
        exit = slideOutVertically(targetOffsetY = { it })
    ) {
        if (currentReplyingTo != null) {
            ReplyBanner(
                replyingTo = currentReplyingTo,
                onCancel = onCancelReply
            )
        }
    }

    AnimatedVisibility(visible = isGifPanelOpen) {
        GifSearchPanel(
            searchQuery = gifSearchQuery,
            onSearchQueryChange = onGifSearchQueryChange,
            gifResults = gifResults,
            onGifResultsChange = onGifResultsChange,
            onGifSelected = { url, title ->
                onSendGif(url, title)
                onCloseGifPanel()
            },
            onDismiss = onCloseGifPanel
        )
    }

    MessageInput(
        composerKey = composerKey,
        draftText = activeDraftText,
        onDraftChange = { next ->
            if (currentEditing != null) {
                onEditingDraftTextChange(next)
            } else {
                onChannelDraftChange(selectedChannelId, next)
            }
        },
        resetNonce = if (currentEditing != null) 0L else composerResetNonce,
        rewriteChannelId = selectedChannelId,
        rewriteThreadParentId = null,
        selectedFile = activeSelectedFile,
        onSelectedFileChange = { file ->
            onChannelPendingFileChange(selectedChannelId, file)
        },
        isUploadingFile = selectedChannelId in uploadingChannels,
        replyingToUser = currentReplyingTo?.userName,
        editingMessage = currentEditing,
        onSendMessage = onSendMessage,
        onEditMessage = onEditMessage,
        onCancelEditing = onCancelEditing,
        onTyping = onTyping,
        isEmojiPickerOpen = isEmojiPickerOpen,
        onToggleEmojiPicker = onToggleEmojiPicker,
        onClosePickers = onClosePickers,
        isGifPanelOpen = isGifPanelOpen,
        onToggleGifPanel = onToggleGifPanel,
        isGroupChannel = isGroupChannel
    )
}

@Composable
fun MessageBubble(
    message: JsChatMessage,
    isMe: Boolean,
    isAdmin: Boolean,
    onReply: () -> Unit,
    onDelete: () -> Unit,
    onReaction: (String) -> Unit,
    onEdit: () -> Unit,
    isEmojiPickerOpen: Boolean,
    onToggleEmojiPicker: () -> Unit,
    onClosePickers: () -> Unit,
    onEmojiPickerOpen: () -> Unit = {},
    onOpenThread: () -> Unit = {},
    onPin: () -> Unit = {},
    onUnpin: () -> Unit = {},
    onForward: () -> Unit = {},
    onOpenProfilePopover: ((userId: String, userName: String, userImage: String, isOnline: Boolean) -> Unit)? = null,
    currentUserId: String?,
    isLastVinoMessage: Boolean = false,
    channelId: String = "",
    isGroupedWithPrev: Boolean = false,
    isHighlighted: Boolean = false,
    readReceiptAvatars: List<ChannelReadState> = emptyList(),
    modifier: Modifier = Modifier
) {
    var dragOffsetX by remember(message.id) { mutableFloatStateOf(0f) }
    val swipeThreshold = 60f
    val currentOnReply by rememberUpdatedState(onReply)
    val currentOnToggleEmojiPicker by rememberUpdatedState(onToggleEmojiPicker)
    val currentOnClosePickers by rememberUpdatedState(onClosePickers)
    val currentOnEmojiPickerOpen by rememberUpdatedState(onEmojiPickerOpen)
    val currentOnReaction by rememberUpdatedState(onReaction)
    val showSwipeReply by remember(message.id) { derivedStateOf { dragOffsetX > 8f } }
    var showProfilePopover by remember { mutableStateOf(false) }
    var showFullReactionPicker by remember(message.id, isEmojiPickerOpen) { mutableStateOf(false) }
    val isVinoBot = message.userId == "vino-bot"
    val isSyncedMessage = !message.isDeleted && !message.id.startsWith("local-")
    val parity = LocalChatParity.current
    val accent = wdwAccentColor()
    val canPinMessages by remember(parity.channelCapabilitiesFlow, isAdmin) {
        parity.channelCapabilitiesFlow
            .map { caps -> if (caps.isNotEmpty()) "pin-message" in caps else isAdmin }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(
        initialValue = parity.channelCapabilitiesFlow.value.let { caps ->
            if (caps.isNotEmpty()) "pin-message" in caps else isAdmin
        }
    )
    // Parse cross-platform attachments & native Stream Poll once per message
    val parsedAttachments = remember(message.attachments) {
        parseChatAttachments(message.attachments)
    }
    val parsedPoll = remember(message.poll) {
        parseChatPollJson(message.poll.orEmpty())
    }
    val photoItems = remember(parsedAttachments, message.userName, message.createdAt) {
        parsedAttachments
            .filter { it.isPhotoOrGif }
            .mapNotNull { att ->
                val full = att.imageUrl.ifEmpty { att.thumbUrl }
                if (full.isEmpty()) null
                else LightboxPhotoItem(
                    url = full,
                    thumbUrl = att.thumbUrl.ifEmpty { full },
                    senderName = message.userName,
                    createdAt = message.createdAt,
                    isGif = att.isGif,
                )
            }
    }
    val sharedWineCards = remember(parsedAttachments) {
        parsedAttachments.mapNotNull { it.sharedWine }
    }
    val sharedEventCards = remember(parsedAttachments) {
        parsedAttachments.mapNotNull { it.sharedEvent }
    }
    val voiceNotes = remember(parsedAttachments) {
        parsedAttachments.mapNotNull { it.voiceNote }
    }

    LaunchedEffect(message.isDeleted) {
        if (message.isDeleted) {
            dragOffsetX = 0f
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isHighlighted) {
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(WdwOrange.copy(alpha = 0.18f))
                } else Modifier
            )
            .padding(top = if (isGroupedWithPrev) 1.dp else 4.dp, bottom = 4.dp)
    ) {
        // Reply arrow icon (hidden behind the bubble, scaled/faded in draw phase on drag)
        if (showSwipeReply) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 16.dp)
                    .graphicsLayer {
                        val p = (dragOffsetX / swipeThreshold).coerceIn(0f, 1f)
                        scaleX = p
                        scaleY = p
                        alpha = p
                    }
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            WdwIcons.Reply,
                            contentDescription = "Reply",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = dragOffsetX }
                .let {
                    if (!message.isDeleted) {
                        it.pointerInput(message.id) {
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { _, dragAmount ->
                                    dragOffsetX =
                                        (dragOffsetX + dragAmount).coerceIn(0f, swipeThreshold * 1.5f)
                                },
                                onDragEnd = {
                                    if (dragOffsetX >= swipeThreshold) {
                                        currentOnReply()
                                    }
                                    dragOffsetX = 0f
                                },
                                onDragCancel = {
                                    dragOffsetX = 0f
                                }
                            )
                        }
                    } else it
                },
            horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Top
        ) {
            // Avatar for non-self messages (collapsed spacer when grouped with previous message)
            if (!isMe && isGroupedWithPrev) {
                Spacer(modifier = Modifier.width(36.dp))
            } else if (!isMe) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .then(
                            if (isVinoBot) Modifier.border(
                                2.dp,
                                VINO_AVATAR_BORDER_BRUSH,
                                CircleShape
                            ) else Modifier
                        )
                        .clickable {
                            if (!isVinoBot) {
                                if (onOpenProfilePopover != null) {
                                    onOpenProfilePopover(
                                        message.userId,
                                        message.userName,
                                        message.userImage,
                                        message.userOnline,
                                    )
                                } else {
                                    showProfilePopover = true
                                }
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(
                                if (isVinoBot) Color(0xFF6C5CE7)
                                else WdwOrange
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val userImg = message.userImage
                        if (userImg.isNotEmpty()) {
                            val ctx = LocalPlatformContext.current
                            val req = remember(userImg, ctx) {
                                wdwImageRequest(ctx, userImg, 128, 128, Scale.FILL, "avatar128")
                            }
                            AsyncImage(
                                model = req,
                                contentDescription = message.userName,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Text(
                                text = message.userName.take(1).uppercase(),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    // Online presence dot
                    if (message.userOnline) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .align(Alignment.BottomEnd)
                                .background(MaterialTheme.colorScheme.surface, CircleShape)
                                .padding(1.5.dp)
                                .background(Color(0xFF44b700), CircleShape)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))

                // Profile popover (local fallback only when caller didn't hoist ProfilePopoverHost)
                if (showProfilePopover && onOpenProfilePopover == null) {
                    val moderation = LocalModeration.current
                    val isModerationLoading by moderation.isModerationLoadingFlow.collectAsStateWithLifecycle()
                    val messagingViewModel: MessagingViewModel = koinInject()
                    UserProfilePopover(
                        userName = message.userName,
                        userImage = message.userImage,
                        isOnline = message.userOnline,
                        userId = message.userId,
                        isSelf = message.userId == currentUserId,
                        isBlocked = message.userId in moderation.blockedUserIds,
                        isModerationLoading = isModerationLoading,
                        onDismiss = { showProfilePopover = false },
                        onBlock = {
                            moderation.onBlock(message.userId)
                            showProfilePopover = false
                        },
                        onUnblock = {
                            moderation.onUnblock(message.userId)
                            showProfilePopover = false
                        },
                        onReportClick = {
                            showProfilePopover = false
                            messagingViewModel.openReportDialog(
                                message.userName,
                                message.userId
                            )
                        }
                    )
                }
            }

            Column(
                horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
            ) {
                if (!isMe && !isGroupedWithPrev) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isVinoBot) {
                            Text(
                                "\uD83E\uDD16",
                                fontSize = 10.sp
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                "Vino",
                                color = Color(0xFF9C6ADE),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Surface(
                                color = Color(0xFF9C6ADE).copy(alpha = 0.15f),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    "AI",
                                    color = Color(0xFF9C6ADE),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(
                                        horizontal = 4.dp,
                                        vertical = 1.dp
                                    )
                                )
                            }
                        } else {
                            Text(
                                message.userName,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .padding(start = 4.dp, bottom = 2.dp),
                            )
                        }
                        if (message.pinned) {
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "\uD83D\uDCCC",
                                fontSize = 10.sp
                            )
                            Text(
                                " Pinned",
                                color = accent,
                                fontSize = 9.sp
                            )
                        }
                    }
                } else if (message.pinned) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 4.dp, bottom = 2.dp)
                    ) {
                        Text(
                            "\uD83D\uDCCC",
                            fontSize = 10.sp
                        )
                        Text(
                            " Pinned",
                            color = accent,
                            fontSize = 9.sp
                        )
                    }
                }

                Box {
                    val mentionBorder = if (message.isMentioned) {
                        Modifier.border(
                            2.dp, Color(0xFFFF7F33), RoundedCornerShape(
                                topStart = 16.dp,
                                topEnd = 16.dp,
                                bottomStart = if (isMe) 16.dp else 4.dp,
                                bottomEnd = if (isMe) 4.dp else 16.dp
                            )
                        )
                    } else Modifier

                    val isCardOrPollOnlyMessage = remember(
                        message.text,
                        parsedAttachments,
                        parsedPoll,
                    ) {
                        val textTrimmed = message.text.trim()
                        val hasNoText = textTrimmed.isEmpty()
                        val hasStandaloneCard = parsedPoll != null ||
                            sharedWineCards.isNotEmpty() ||
                            sharedEventCards.isNotEmpty()
                        val hasMediaAttachment = parsedAttachments.any { att ->
                            att.isPhotoOrGif ||
                                att.type == "file" ||
                                att.titleLink.isNotEmpty()
                        }
                        val hasLinkPreview = parsedAttachments.any {
                            it.sharedWine == null && it.sharedEvent == null && it.voiceNote == null && it.titleLink.isNotEmpty()
                        }
                        val textIsJustUrl = hasLinkPreview &&
                            textTrimmed.length <= 200 &&
                            !textTrimmed.contains(' ') &&
                            (textTrimmed.contains('.') || textTrimmed.startsWith("https://"))
                        hasNoText && hasStandaloneCard || ((hasNoText || textIsJustUrl) && hasMediaAttachment && voiceNotes.isEmpty())
                    }
                    val isMediaOnlyMessage = isCardOrPollOnlyMessage
                    val onOrangeBubble = isMe && !isMediaOnlyMessage

                    Surface(
                        color = when {
                            message.isDeleted -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
                            isMediaOnlyMessage -> Color.Transparent
                            isMe -> WdwOrange
                            isVinoBot -> Color.Transparent
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        border = if (message.isDeleted) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        } else null,
                        shadowElevation = 0.dp,
                        shape = RoundedCornerShape(
                            topStart = 16.dp,
                            topEnd = 16.dp,
                            bottomStart = if (isMe) 16.dp else 4.dp,
                            bottomEnd = if (isMe) 4.dp else 16.dp
                        ),
                        modifier = Modifier
                            .then(mentionBorder)
                            .then(
                                if (isMediaOnlyMessage) Modifier.widthIn(max = 330.dp)
                                else if (isVinoBot) Modifier.background(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color(0xFF9C6ADE).copy(alpha = 0.12f),
                                            Color(0xFF6C5CE7).copy(alpha = 0.08f)
                                        )
                                    ),
                                    shape = RoundedCornerShape(
                                        topStart = 16.dp,
                                        topEnd = 16.dp,
                                        bottomStart = 4.dp,
                                        bottomEnd = 16.dp
                                    )
                                ).border(
                                    width = 2.dp,
                                    brush = Brush.verticalGradient(
                                        listOf(
                                            Color(0xFF9C6ADE),
                                            Color(0xFF6C5CE7)
                                        )
                                    ),
                                    shape = RoundedCornerShape(
                                        topStart = 16.dp,
                                        topEnd = 16.dp,
                                        bottomStart = 4.dp,
                                        bottomEnd = 16.dp
                                    )
                                )
                                else Modifier
                            )
                            .let {
                                if (!message.isDeleted && parsedPoll == null) {
                                    it.pointerInput(message.id, isEmojiPickerOpen, isSyncedMessage) {
                                        detectTapGestures(
                                            onTap = {
                                                if (isEmojiPickerOpen) {
                                                    currentOnToggleEmojiPicker()
                                                } else {
                                                    currentOnClosePickers()
                                                }
                                            },
                                            onLongPress = {
                                                if (!isEmojiPickerOpen) {
                                                    currentOnToggleEmojiPicker()
                                                }
                                                currentOnEmojiPickerOpen()
                                            }
                                        )
                                    }
                                } else it
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(
                                horizontal = if (isMediaOnlyMessage) 2.dp else 12.dp,
                                vertical = if (isMediaOnlyMessage) 2.dp else 8.dp
                            )
                        ) {
                            // Quoted message preview (clickable tap-to-jump when quotedMessageId is present)
                            if (message.quotedText.isNotEmpty()) {
                                val quotedId = message.quotedMessageId.orEmpty()
                                Surface(
                                    color = if (onOrangeBubble) Color.Black.copy(alpha = 0.2f)
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .padding(bottom = 4.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .let { m ->
                                            if (quotedId.isNotBlank() && channelId.isNotBlank()) {
                                                m
                                                    .semantics {
                                                        role = Role.Button
                                                        contentDescription = "Jump to quoted message by ${message.quotedUserName}"
                                                    }
                                                    .clickable {
                                                        parity.onJumpToMessage(channelId, quotedId, null)
                                                    }
                                            } else m
                                        }
                                ) {
                                    Row(modifier = Modifier.padding(8.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .width(2.dp)
                                                .height(24.dp)
                                                .background(
                                                    if (onOrangeBubble) Color.White.copy(alpha = 0.6f)
                                                    else accent,
                                                    RoundedCornerShape(1.dp)
                                                )
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Column {
                                            Text(
                                                message.quotedUserName,
                                                color = if (onOrangeBubble) Color.White.copy(alpha = 0.9f)
                                                else accent,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                message.quotedText.take(50) +
                                                        if (message.quotedText.length > 50) "\u2026" else "",
                                                color = if (onOrangeBubble) Color.White.copy(alpha = 0.75f)
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                            Column {
                                if (!message.isDeleted) {
                                    // Multi-Photo Mosaic Grid (1 / 2 / 3 / 4+ 2x2 +N)
                                    if (photoItems.isNotEmpty()) {
                                        WdwPhotoMosaicGrid(
                                            photos = photoItems,
                                            isMediaOnlyMessage = isMediaOnlyMessage,
                                            onOpenLightbox = { items, idx ->
                                                parity.onOpenLightbox(items, idx)
                                            },
                                            modifier = Modifier.padding(bottom = if (isMediaOnlyMessage) 0.dp else 6.dp),
                                        )
                                    }

                                    // Shared Cellar Wine cards (wdw_wine)
                                    sharedWineCards.forEach { wineCard ->
                                        WdwSharedWineBubbleCard(
                                            data = wineCard,
                                            onClick = { parity.onNavigateToWineById(wineCard.wineId) },
                                            modifier = Modifier.padding(vertical = 2.dp),
                                        )
                                    }

                                    // Shared Gathering cards (wdw_event)
                                    sharedEventCards.forEach { eventCard ->
                                        WdwSharedEventBubbleCard(
                                            data = eventCard,
                                            onClick = { parity.onNavigateToEventById(eventCard.eventId) },
                                            modifier = Modifier.padding(vertical = 2.dp),
                                        )
                                    }

                                    // Native Stream Voice Notes (isolated playback scope)
                                    voiceNotes.forEachIndexed { vIdx, voice ->
                                        VoiceNoteBubbleHost(
                                            attachmentKey = "${message.id}_voice_$vIdx",
                                            voiceNote = voice,
                                            isMe = isMe,
                                        )
                                    }

                                    // Native Stream Live Poll (isolated busy/capability scope)
                                    if (parsedPoll != null) {
                                        PollCardHost(
                                            messageId = message.id,
                                            poll = parsedPoll,
                                            currentUserId = currentUserId,
                                            modifier = Modifier.padding(vertical = 2.dp),
                                        )
                                    }
                                }

                                if (message.isDeleted) {
                                    Text(
                                        text = message.text.ifBlank { "This message was deleted." },
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                        fontStyle = Italic,
                                        fontSize = 13.sp
                                    )
                                } else if (message.text.isNotEmpty() && !isMediaOnlyMessage) {
                                    Box(
                                        modifier = Modifier.wdwObserveDoubleClick(
                                            enabled = isSyncedMessage && parsedPoll == null,
                                            key = message.id,
                                            onDoubleClick = {
                                                hapticVibrate(HapticDuration.TICK, HapticCategory.REACTIONS)
                                                currentOnReaction(WdwReactionCodec.CHEERS_KEY)
                                            },
                                        )
                                    ) {
                                        SelectionContainer {
                                            Text(
                                                text = message.text,
                                                color = if (isMe) Color.White else MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }

                                if (parsedAttachments.isNotEmpty() && !message.isDeleted) {
                                    Column(modifier = Modifier.padding(top = 4.dp)) {
                                        parsedAttachments.forEach { attachment ->
                                            if (attachment.sharedWine != null || attachment.sharedEvent != null || attachment.voiceNote != null) {
                                                // Already rendered above as dedicated rich bubble card
                                            } else if (attachment.type == "file" && attachment.fileUrl.isNotEmpty()) {
                                                FileAttachmentCard(attachment = attachment)
                                            } else if (!attachment.isPhotoOrGif &&
                                                (attachment.type == "og_scrape" || attachment.titleLink.isNotEmpty())
                                            ) {
                                                LinkPreviewCard(attachment = attachment)
                                            }
                                        }
                                    }
                                }

                                // Wrapping reaction chips placed below message body so 5+ reactions never crush text
                                val reactions = remember(message.id, message.reactions) {
                                    WdwReactionCodec.mergeDisplayReactions(
                                        WdwReactionCodec.parseReactionsJson(message.reactions)
                                    )
                                }
                                AnimatedVisibility(
                                    visible = reactions.isNotEmpty() && !message.isDeleted
                                ) {
                                    FlexBox(
                                        config = {
                                            direction(FlexDirection.Row)
                                            wrap(FlexWrap.Wrap)
                                            rowGap(4.dp)
                                            columnGap(4.dp)
                                        },
                                        modifier = Modifier
                                            .padding(top = 5.dp)
                                            .widthIn(max = 280.dp),
                                    ) {
                                        reactions.forEach { reaction ->
                                            val emoji = WdwReactionCodec.resolveDisplayEmoji(reaction.type)
                                            val isOwnReaction = reaction.own
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .then(
                                                        if (isOwnReaction) {
                                                            Modifier.background(
                                                                if (onOrangeBubble) Color.White.copy(alpha = 0.24f)
                                                                else accent.copy(alpha = 0.16f)
                                                            )
                                                        } else if (onOrangeBubble) {
                                                            Modifier.background(Color.Black.copy(alpha = 0.14f))
                                                        } else if (isMediaOnlyMessage) {
                                                            Modifier.background(MaterialTheme.colorScheme.surfaceVariant)
                                                        } else {
                                                            Modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                                                        }
                                                    )
                                                    .semantics {
                                                        contentDescription = "Toggle ${reaction.type} reaction (${reaction.count})"
                                                        role = Role.Button
                                                    }
                                                    .clickable {
                                                        hapticVibrate(HapticDuration.TICK, HapticCategory.REACTIONS)
                                                        onReaction(reaction.type)
                                                    }
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(emoji, fontSize = 12.sp)
                                                Text(
                                                    "${reaction.count}",
                                                    fontSize = 11.sp,
                                                    fontWeight = if (isOwnReaction) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (onOrangeBubble) Color.White.copy(alpha = if (isOwnReaction) 1f else 0.85f)
                                                    else if (isOwnReaction) accent
                                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Timestamp + action row
                val chatTsFlags = LocalFeatureFlags.current
                val todayDateKey = LocalTodayDateKey.current
                val formattedMsgTime = remember(
                    message.createdAt,
                    chatTsFlags.chatTimestamps,
                    todayDateKey
                ) {
                    formatMessageTime(
                        message.createdAt,
                        smartTimestamp = chatTsFlags.chatTimestamps
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp)
                ) {
                    Text(
                        text = formattedMsgTime,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        fontSize = 9.sp
                    )
                    if (isMe) {
                        Spacer(Modifier.width(4.dp))
                        val receiptIcon = if (message.readStatus == "read" ||
                            message.readStatus == "delivered"
                        ) {
                            WdwIcons.DoneAll
                        } else {
                            Icons.Default.Done
                        }
                        val receiptColor = if (message
                                .readStatus == "read"
                        ) Color(0xFF4ea4e8) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)

                        Icon(
                            receiptIcon,
                            contentDescription = "Read Receipt",
                            tint = receiptColor,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    if (!message.isDeleted) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Reply",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            fontSize = 10.sp,
                            modifier = Modifier
                                .semantics {
                                    contentDescription = "Reply to message"
                                    role = Role.Button
                                }
                                .clickable { onReply() }
                                .padding(horizontal = 4.dp)
                        )
                        Text(
                            "\uD83D\uDE00",
                            fontSize = 14.sp,
                            modifier = Modifier
                                .semantics {
                                    contentDescription = "React to message"
                                    role = Role.Button
                                }
                                .clickable {
                                    val wasOpen = isEmojiPickerOpen
                                    onToggleEmojiPicker()
                                    if (!wasOpen) onEmojiPickerOpen()
                                }
                                .padding(horizontal = 4.dp)
                        )
                    }
                    if (isMe && !message.isDeleted && message.text.isNotBlank() && parsedPoll == null && voiceNotes.isEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "✏️",
                            fontSize = 14.sp,
                            modifier = Modifier
                                .semantics {
                                    contentDescription = "Edit message"
                                    role = Role.Button
                                }
                                .clickable { onEdit() }
                                .padding(horizontal = 2.dp)
                        )
                    }
                    if ((isMe || isAdmin) && !message.isDeleted) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .semantics {
                                    contentDescription = "Delete message"
                                    role = Role.Button
                                }
                                .clickable { onDelete() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete Message",
                                tint = Color.Red.copy(alpha = 0.8f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    // Pin / Unpin button — gated by channel.own_capabilities ("pin-message")
                    if (!message.isDeleted && canPinMessages) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "\uD83D\uDCCC",
                            color = if (message.pinned) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            fontSize = 14.sp,
                            modifier = Modifier
                                .semantics {
                                    contentDescription = if (message.pinned) "Unpin message" else "Pin message"
                                    role = Role.Button
                                }
                                .clickable {
                                    if (message.pinned) onUnpin() else onPin()
                                }
                                .padding(horizontal = 2.dp)
                        )
                    }
                    // Forward button (only for messages with text payload)
                    if (!message.isDeleted && message.text.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "\u21AA\uFE0F",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            fontSize = 14.sp,
                            modifier = Modifier
                                .semantics {
                                    contentDescription = "Forward message"
                                    role = Role.Button
                                }
                                .clickable { onForward() }
                                .padding(horizontal = 2.dp)
                        )
                    }
                    // Report message (WDW-routed flagMessage moderation)
                    if (!message.isDeleted && !isMe && !isVinoBot) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = WdwIcons.Flag,
                            contentDescription = "Report message",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                            modifier = Modifier
                                .size(13.dp)
                                .semantics {
                                    contentDescription = "Report message"
                                    role = Role.Button
                                }
                                .clickable { parity.onFlagMessage(message.id) }
                        )
                    }
                    // ─── Translate button (Phase 5 — isolated collection scope) ────
                    if (!message.isDeleted && !isMe && message.text.isNotBlank()) {
                        MessageTranslateButtonHost(
                            messageId = message.id,
                            messageText = message.text,
                        )
                    }
                }

                // Clickable reply count to open thread
                if (message.replyCount > 0 && !message.isDeleted) {
                    Text(
                        text = "${message.replyCount} ${
                            if (message
                                    .replyCount == 1
                            ) "reply" else "replies"
                        }",
                        color = Color(0xFF4ea4e8),
                        fontSize = 11.sp,
                        modifier = Modifier
                            .clickable { onOpenThread() }
                            .padding(start = 4.dp, top = 2.dp)
                    )
                }

                // ─── Translation Overlay (Phase 5 — isolated per-message scope) ─
                MessageTranslationOverlayHost(messageId = message.id)

                // ─── Vino Cards (inline below each Vino reply — isolated scope) ─
                if (isVinoBot) {
                    VinoBotCardsHost(messageId = message.id)
                }

                // Overlapping read-receipt avatar stack on latest own message
                if (isMe && readReceiptAvatars.isNotEmpty() && !message.isDeleted) {
                    WdwReadReceiptAvatarStack(readers = readReceiptAvatars)
                }

                // Reaction picker — quick 6-bar + "+" expanding searchable Wine & Cheers emoji catalog
                if (isEmojiPickerOpen) {
                    Column(
                        horizontalAlignment = if (isMe) Alignment.End else Alignment.Start,
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                            shadowElevation = 4.dp,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                WdwReactionCodec.quickBarReactions.forEach { def ->
                                    Surface(
                                        onClick = {
                                            hapticVibrate(HapticDuration.TICK, HapticCategory.REACTIONS)
                                            onReaction(def.type)
                                            onToggleEmojiPicker()
                                        },
                                        color = Color.Transparent,
                                        shape = CircleShape,
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(def.emoji, fontSize = 18.sp)
                                        }
                                    }
                                }
                                Surface(
                                    onClick = { showFullReactionPicker = !showFullReactionPicker },
                                    color = if (showFullReactionPicker) WdwOrangeButton else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = "More reaction emojis"
                                        },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = null,
                                            tint = if (showFullReactionPicker) Color.White else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }

                        if (showFullReactionPicker) {
                            WdwEmojiPickerPanel(
                                userKey = parity.currentUserKey,
                                maxHeightDp = 260,
                                onEmojiSelect = { emoji ->
                                    val key = WdwReactionCodec.resolveCanonicalSendKey(emoji)
                                    if (key != null) {
                                        hapticVibrate(HapticDuration.TICK, HapticCategory.REACTIONS)
                                        onReaction(key)
                                    }
                                    showFullReactionPicker = false
                                    onToggleEmojiPicker()
                                },
                                modifier = Modifier.widthIn(max = 320.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Inline RSVP confirmation card rendered below a Vino message.
 * The user can adjust the guest count and confirm or cancel the RSVP.
 */
@Composable
fun VinoRsvpConfirmCard(
    action: MessagingViewModel.VinoAction.RsvpPending,
    messageId: String,
    isLoading: Boolean,
    onConfirm: (guestsCount: Int) -> Unit,
    onDismiss: () -> Unit,
    guestsCountOverride: Int? = null,
    onGuestsCountChange: ((Int) -> Unit)? = null,
) {
    val vinoAccent = Color(0xFF9C6ADE)
    val vinoAccentDark = Color(0xFF7B4FBF)
    var localGuestsCount by rememberSaveable(messageId) {
        mutableIntStateOf(action.guestsCount.coerceIn(0, 5))
    }
    val guestsCount = (guestsCountOverride ?: localGuestsCount).coerceIn(0, 5)
    fun updateGuests(next: Int) {
        val clamped = next.coerceIn(0, 5)
        if (onGuestsCountChange != null) onGuestsCountChange(clamped)
        else localGuestsCount = clamped
    }

    AnimatedVisibility(
        visible = true,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        Box(
            modifier = Modifier
                .padding(top = 10.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            vinoAccent.copy(alpha = 0.18f),
                            vinoAccentDark.copy(alpha = 0.10f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(vinoAccent.copy(alpha = 0.55f), vinoAccent.copy(alpha = 0.2f))
                    ),
                    shape = RoundedCornerShape(16.dp)
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(vinoAccent.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🎟", fontSize = 14.sp)
                    }
                    Column {
                        Text(
                            text = action.eventName,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = action.eventDate,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (action.isUpdate) {
                            Text(
                                text = "Already registered — update guest count?",
                                fontSize = 11.sp,
                                color = vinoAccentDark,
                                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                            )
                        }
                    }
                }

                // Guest counter
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Additional guests:",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                    )
                    // − button
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(
                                if (guestsCount > 0)
                                    vinoAccent.copy(alpha = 0.25f)
                                else
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                            )
                            .clickable(enabled = guestsCount > 0) {
                                updateGuests(guestsCount - 1)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "−",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (guestsCount > 0) vinoAccentDark else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                        )
                    }
                    Text(
                        text = "$guestsCount",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.widthIn(min = 20.dp),
                        textAlign = TextAlign.Center
                    )
                    // + button
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(
                                if (guestsCount < 5)
                                    vinoAccent.copy(alpha = 0.25f)
                                else
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                            )
                            .clickable(enabled = guestsCount < 5) {
                                updateGuests(guestsCount + 1)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "+",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (guestsCount < 5) vinoAccentDark else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                        )
                    }
                }

                // Action buttons
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Confirm button
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                brush = Brush.linearGradient(
                                    listOf(vinoAccent, vinoAccentDark)
                                )
                            )
                            .clickable(enabled = !isLoading) { onConfirm(guestsCount) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Text(
                                text = if (action.isUpdate) "↑  Update RSVP"
                                       else "✓  Confirm RSVP",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                    // Cancel button
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                1.dp,
                                vinoAccent.copy(alpha = 0.45f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable(enabled = !isLoading) { onDismiss() }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Cancel",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/**
 * Renders a single compact Vino Card for display in a horizontal scroll row.
 * Supports EventCard and WineCard variants.
 * Tapping the card triggers [onClick] (e.g. navigate to Gatherings).
 */
@Composable
fun VinoCardItem(
    card: MessagingViewModel.VinoCard,
    onClick: () -> Unit = {}
) {
    val vinoPurple    = Color(0xFF9C6ADE)
    val vinoAccent    = Color(0xFF6C5CE7)
    val wineTerracotta = Color(0xFFE07B5F)  // warm accent for wine cards
    val cardBg        = Color(0xFF1A1040)

    // Type-specific colours
    val (headerAccent, bodyAccent) = when (card) {
        is MessagingViewModel.VinoCard.WineCard  ->
            Pair(wineTerracotta.copy(alpha = 0.32f),  wineTerracotta)
        is MessagingViewModel.VinoCard.EventCard ->
            Pair(vinoPurple.copy(alpha = 0.35f),      vinoPurple)
    }
    val borderBrush = when (card) {
        is MessagingViewModel.VinoCard.WineCard  ->
            androidx.compose.ui.graphics.Brush.linearGradient(
                colors = listOf(wineTerracotta.copy(alpha = 0.55f), vinoAccent.copy(alpha = 0.25f))
            )
        is MessagingViewModel.VinoCard.EventCard ->
            androidx.compose.ui.graphics.Brush.linearGradient(
                colors = listOf(vinoPurple.copy(alpha = 0.6f), vinoAccent.copy(alpha = 0.3f))
            )
    }

    Surface(
        onClick = onClick,
        color = cardBg,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .width(200.dp)
            .hoverScale(1.03f)
            .border(width = 1.dp, brush = borderBrush, shape = RoundedCornerShape(14.dp))
    ) {
        Column {
            // ── Coloured header strip with emoji + type label ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                            colors = listOf(headerAccent, vinoAccent.copy(alpha = 0.15f))
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = when (card) {
                            is MessagingViewModel.VinoCard.EventCard -> "\uD83D\uDCC5"
                            is MessagingViewModel.VinoCard.WineCard  -> "\uD83C\uDF77"
                        },
                        fontSize = 16.sp
                    )
                    Text(
                        text = when (card) {
                            is MessagingViewModel.VinoCard.EventCard -> "Upcoming Event"
                            is MessagingViewModel.VinoCard.WineCard  -> "Featured Wine"
                        },
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.5.sp
                    )
                }
            }

            // ── Card body ──
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when (card) {
                    is MessagingViewModel.VinoCard.EventCard -> {
                        Text(
                            text = card.name,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2
                        )
                        if (card.date.isNotBlank()) {
                            val displayDate = remember(card.date) {
                                formatVinoCardDate(card.date)
                            }
                            val dateTime = remember(displayDate, card.time) {
                                buildString {
                                    append(displayDate)
                                    if (card.time.isNotBlank()) append(" \u2022 ${card.time}")
                                }
                            }
                            Text(
                                text = dateTime,
                                color = bodyAccent.copy(alpha = 0.9f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (card.location.isNotBlank()) {
                            Text(
                                text = "\uD83D\uDCCD ${card.location}",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }
                    }
                    is MessagingViewModel.VinoCard.WineCard -> {
                        Text(
                            text = card.name,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2
                        )
                        val details = buildString {
                            if (card.year.isNotBlank()) append(card.year)
                            if (card.wine_type.isNotBlank()) {
                                if (isNotEmpty()) append(" \u2022 ")
                                append(card.wine_type)
                            }
                        }
                        if (details.isNotBlank()) {
                            Text(
                                text = details,
                                color = bodyAccent.copy(alpha = 0.9f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (card.region.isNotBlank()) {
                            Text(
                                text = "\uD83C\uDF0D ${card.region}",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }
                    }
                }

                // ── "View Details" pill button ──
                Spacer(Modifier.height(6.dp))
                Surface(
                    onClick = onClick,
                    color = bodyAccent.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "View Details \u2192",
                            color = bodyAccent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.3.sp
                        )
                    }
                }
            }
        }
    }
}

/** Formats a raw date string from Firestore ("2026,4,22" or "2026-04-22") as "April 22, 2026". */
private fun formatVinoCardDate(raw: String): String {
    return try {
        jsFormatCardDate(raw)
    } catch (_: Throwable) {
        raw
    }
}

@JsFun("""
    (raw) => {
        let date;
        if (raw.includes(',')) {
            const p = raw.split(',').map(s => parseInt(s.trim(), 10));
            if (p.length === 3) date = new Date(p[0], p[1] - 1, p[2]);
        } else {
            // ISO yyyy-MM-dd — parse as local to avoid UTC-offset day shift
            const p = raw.split('-').map(s => parseInt(s, 10));
            if (p.length === 3) date = new Date(p[0], p[1] - 1, p[2]);
        }
        if (!date || isNaN(date.getTime())) return raw;
        return date.toLocaleDateString('en-US', { month: 'long', day: 'numeric', year: 'numeric' });
    }
""")
private external fun jsFormatCardDate(raw: String): String

/**
 * Parses an ISO 8601 timestamp and returns a time string.
 * When [smartTimestamp] is true (chatTimestamps flag ON):
 *   - Today: "3:45 PM"
 *   - Yesterday: "Yesterday, 3:45 PM"
 *   - Older: "Jun 13, 3:45 PM"
 * When false: always "3:45 PM" (legacy).
 */
private fun formatMessageTime(
    isoString: String,
    smartTimestamp: Boolean = false
): String {
    return try {
        if (isoString.isBlank()) return ""
        if (smartTimestamp) {
            jsFormatSmartTime(isoString)
        } else {
            jsFormatLocalTime(isoString)
        }
    } catch (_: Throwable) {
        ""
    }
}

@JsFun("""
    (isoString) => {
        const d = new Date(isoString);
        if (isNaN(d.getTime())) return '';
        return d.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit', hour12: true });
    }
""")
private external fun jsFormatLocalTime(isoString: String): String

@JsFun("""
    (isoString) => {
        const d = new Date(isoString);
        if (isNaN(d.getTime())) return '';
        const now = new Date();
        const time = d.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit', hour12: true });
        const sameDay = d.getFullYear() === now.getFullYear() && d.getMonth() === now.getMonth() && d.getDate() === now.getDate();
        if (sameDay) return time;
        const yesterday = new Date(now);
        yesterday.setDate(yesterday.getDate() - 1);
        const isYesterday = d.getFullYear() === yesterday.getFullYear() && d.getMonth() === yesterday.getMonth() && d.getDate() === yesterday.getDate();
        if (isYesterday) return 'Yesterday, ' + time;
        const month = d.toLocaleString('default', { month: 'short' });
        if (d.getFullYear() !== now.getFullYear()) {
            return month + ' ' + d.getDate() + ', ' + d.getFullYear() + ', ' + time;
        }
        return month + ' ' + d.getDate() + ', ' + time;
    }
""")
private external fun jsFormatSmartTime(isoString: String): String

/**
 * Extracts the user's LOCAL date portion (YYYY-MM-DD) from an ISO 8601 timestamp.
 */
@JsFun("""
    (isoString) => {
        const d = new Date(isoString);
        if (isNaN(d.getTime())) return '';
        return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
    }
""")
private external fun jsExtractLocalDatePart(isoString: String): String

private fun extractDatePart(isoString: String): String {
    if (isoString.isBlank()) return ""
    val localDate = jsExtractLocalDatePart(isoString)
    return localDate.ifEmpty { isoString.substringBefore("T") }
}

// Top-level JS functions to get today's and yesterday's local dates as YYYY-MM-DD
@JsFun("() => { const d = new Date(); return d.getFullYear() + '-' + String(d.getMonth()+1).padStart(2,'0') + '-' + String(d.getDate()).padStart(2,'0'); }")
private external fun jsTodayDate(): String

@JsFun("() => { const d = new Date(); d.setDate(d.getDate() - 1); return d.getFullYear() + '-' + String(d.getMonth()+1).padStart(2,'0') + '-' + String(d.getDate()).padStart(2,'0'); }")
private external fun jsYesterdayDate(): String

@JsFun("""() => {
    const now = new Date();
    const next = new Date(now.getFullYear(), now.getMonth(), now.getDate() + 1, 0, 0, 1);
    return Math.max(1000, next.getTime() - now.getTime());
}""")
private external fun jsMsUntilLocalMidnight(): Double

private val VINO_AVATAR_BORDER_BRUSH = Brush.linearGradient(
    listOf(Color(0xFF9C6ADE), Color(0xFF6C5CE7))
)

private val DATE_LABEL_MONTH_NAMES = listOf(
    "", "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
)

/**
 * Formats a local date string (YYYY-MM-DD) as "Today", "Yesterday", or "Mon DD, YYYY".
 */
private fun formatDateLabel(dateStr: String): String {
    return try {
        val today = jsTodayDate()
        if (dateStr == today) return "Today"
        if (dateStr == jsYesterdayDate()) return "Yesterday"

        // Format as "Mon DD, YYYY"
        val parts = dateStr.split("-")
        if (parts.size == 3) {
            val month = parts[1].toIntOrNull() ?: return dateStr
            val day = parts[2].toIntOrNull() ?: return dateStr
            "${DATE_LABEL_MONTH_NAMES.getOrElse(month) { "" }} $day, ${parts[0]}"
        } else dateStr
    } catch (_: Throwable) {
        dateStr
    }
}

@Composable
fun ReplyBanner(
    replyingTo: JsChatMessage,
    onCancel: () -> Unit
) {
    Surface(
        shadowElevation = 4.dp,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    ) {
        Box(
            modifier = Modifier.background(MaterialTheme.colorScheme.surface)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(36.dp)
                        .background(Color(0xFFFF7F33), RoundedCornerShape(1.5.dp))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            WdwIcons.Reply,
                            contentDescription = null,
                            tint = Color(0xFFFF7F33),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            "Replying to ${replyingTo.userName}",
                            color = Color(0xFFFF7F33),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        replyingTo.text.take(60) +
                                if (replyingTo.text.length > 60) "\u2026" else "",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Cancel reply",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun MessageInput(
    replyingToUser: String?,
    editingMessage: JsChatMessage?,
    onSendMessage: (String, org.w3c.files.File?) -> Unit,
    onEditMessage: (String, String) -> Unit,
    onCancelEditing: () -> Unit,
    onTyping: () -> Unit,
    isEmojiPickerOpen: Boolean,
    onToggleEmojiPicker: () -> Unit,
    onClosePickers: () -> Unit,
    isGifPanelOpen: Boolean = false,
    onToggleGifPanel: () -> Unit = {},
    isGroupChannel: Boolean = false,
    composerKey: String = "default",
    draftText: String = "",
    onDraftChange: ((String) -> Unit)? = null,
    resetNonce: Long = 0L,
    rewriteChannelId: String? = null,
    rewriteThreadParentId: String? = null,
    selectedFile: org.w3c.files.File? = null,
    onSelectedFileChange: ((org.w3c.files.File?) -> Unit)? = null,
    isUploadingFile: Boolean = false,
    composerFieldModifier: Modifier = Modifier,
    isThreadComposer: Boolean = false,
) {
    val parity = LocalChatParity.current
    val isSavingEdit by parity.isSavingEditFlow.collectAsStateWithLifecycle()
    val isRecordingVoice by parity.isRecordingVoiceFlow.collectAsStateWithLifecycle()
    val recordingInThread by parity.recordingInThreadFlow.collectAsStateWithLifecycle()
    val canCreatePolls by remember(parity.channelCapabilitiesFlow) {
        parity.channelCapabilitiesFlow
            .map { it.isEmpty() || "send-poll" in it || "create-poll" in it }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(
        initialValue = parity.channelCapabilitiesFlow.value.let {
            it.isEmpty() || "send-poll" in it || "create-poll" in it
        }
    )
    val isRecordingThisComposer = isRecordingVoice && recordingInThread == isThreadComposer && editingMessage == null
    var showOverflowMenu by remember(composerKey) { mutableStateOf(false) }

    // LIFO Escape handling for active voice recording, open pickers, and active edit mode
    WdwOverlayEscapeHandler(
        enabled = isRecordingThisComposer,
        priority = 26,
        onDismiss = parity.onCancelVoiceRecording,
    )
    WdwOverlayEscapeHandler(
        enabled = isEmojiPickerOpen || isGifPanelOpen,
        priority = 25,
        onDismiss = onClosePickers,
    )
    WdwOverlayEscapeHandler(
        enabled = editingMessage != null && !isSavingEdit,
        priority = 24,
        onDismiss = onCancelEditing,
    )
    var localSelectedFile by remember(composerKey) { mutableStateOf<org.w3c.files.File?>(null) }
    val activeSelectedFile = if (onSelectedFileChange != null) selectedFile else localSelectedFile
    fun setFile(file: org.w3c.files.File?) {
        if (onSelectedFileChange != null) onSelectedFileChange(file)
        else localSelectedFile = file
    }

    var textFieldValue by remember(composerKey) {
        mutableStateOf(
            TextFieldValue(
                text = draftText,
                selection = TextRange(draftText.length)
            )
        )
    }
    val pendingEmitted = remember(composerKey) { ArrayDeque<String>() }
    var emitSeq by remember(composerKey) { mutableIntStateOf(0) }
    var lastHandledResetNonce by remember(composerKey) { mutableStateOf(resetNonce) }
    val latestDraftText by rememberUpdatedState(draftText)

    // Unconditionally clear/reconcile composer when an accepted send increments resetNonce,
    // even if StateFlow conflated rapid "" -> text -> "" transitions within one frame.
    LaunchedEffect(composerKey, resetNonce) {
        if (onDraftChange == null) return@LaunchedEffect
        if (resetNonce != lastHandledResetNonce) {
            lastHandledResetNonce = resetNonce
            pendingEmitted.clear()
            if (textFieldValue.text != latestDraftText) {
                textFieldValue = TextFieldValue(
                    text = latestDraftText,
                    selection = TextRange(latestDraftText.length)
                )
            }
        }
    }

    // Sync external updates (send clear, AI rewrite, undo rewrite, failure restore) into composer
    // while ignoring lagging echoes from our own rapid keystrokes / mid-string edits.
    LaunchedEffect(composerKey, draftText) {
        if (onDraftChange == null) return@LaunchedEffect
        val echoIdx = pendingEmitted.lastIndexOf(draftText)
        if (echoIdx >= 0) {
            repeat(echoIdx + 1) { pendingEmitted.removeFirst() }
            if (textFieldValue.text == draftText) {
                pendingEmitted.clear()
            }
        } else {
            pendingEmitted.clear()
            if (textFieldValue.text != draftText) {
                textFieldValue = TextFieldValue(
                    text = draftText,
                    selection = TextRange(draftText.length)
                )
            }
        }
    }

    // Clear settled coalesced echoes (e.g. rapid "" -> "a" -> "" within one frame)
    // so a future programmatic draft update to "a" is never mistaken for a stale echo.
    LaunchedEffect(composerKey, emitSeq, draftText) {
        if (onDraftChange == null || pendingEmitted.isEmpty()) return@LaunchedEffect
        withFrameNanos { }
        if (textFieldValue.text == latestDraftText) {
            pendingEmitted.clear()
        }
    }

    // Legacy fallback when used without hoisted draft state
    LaunchedEffect(editingMessage?.id) {
        if (onDraftChange == null && editingMessage != null) {
            textFieldValue = TextFieldValue(
                text = editingMessage.text,
                selection = TextRange(editingMessage.text.length)
            )
        }
    }

    fun updateComposerValue(next: TextFieldValue) {
        val prevText = textFieldValue.text
        textFieldValue = next
        if (onDraftChange != null && next.text != prevText) {
            if (pendingEmitted.size >= 32) {
                pendingEmitted.removeFirst()
            }
            pendingEmitted.addLast(next.text)
            emitSeq++
            onDraftChange(next.text)
        }
    }

    val isEditing = editingMessage != null
    val placeholderText = when {
        isEditing -> "Edit message..."
        replyingToUser != null -> "Reply to $replyingToUser..."
        else -> "Write a message..."
    }

    val isDarkComposer = LocalIsDarkTheme.current
    val composerShape = RoundedCornerShape(24.dp)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    val isCompactComposer = maxWidth < 460.dp || isThreadComposer
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (isCompactComposer) 8.dp else 16.dp,
                vertical = if (isCompactComposer) 8.dp else 12.dp,
            )
            .let { m ->
                if (isDarkComposer) m.wdwInnerShadow(shape = composerShape, radius = 6.dp, alpha = 0.22f)
                else m
            },
        shape = composerShape,
    ) {
        Column {
            // Editing banner
            if (editingMessage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(28.dp)
                            .background(Color(0xFF4ea4e8), RoundedCornerShape(1.5.dp))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "✏️",
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                "Editing message",
                                color = Color(0xFF4ea4e8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            editingMessage.text.take(60) +
                                    if (editingMessage.text.length > 60) "\u2026" else "",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                    IconButton(
                        onClick = {
                            onCancelEditing()
                            if (onDraftChange == null) {
                                textFieldValue = TextFieldValue("")
                            }
                        },
                        enabled = !isSavingEdit,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Cancel editing",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isSavingEdit) 0.25f else 0.6f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (isUploadingFile) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        color = WdwOrange,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Uploading attachment...",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        fontSize = 12.sp
                    )
                }
            }

            if (activeSelectedFile != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        androidx.compose.material.icons.Icons.Default.Add,
                        contentDescription = "Image",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = activeSelectedFile.name,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { setFile(null) },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Remove",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Curated searchable Wine & Cheers emoji picker (above the input row)
            AnimatedVisibility(visible = isEmojiPickerOpen) {
                WdwEmojiPickerPanel(
                    userKey = parity.currentUserKey,
                    onEmojiSelect = { emoji ->
                        val start = textFieldValue.selection.min.coerceIn(0, textFieldValue.text.length)
                        val end = textFieldValue.selection.max.coerceIn(start, textFieldValue.text.length)
                        val before = textFieldValue.text.substring(0, start)
                        val after = textFieldValue.text.substring(end)
                        val newText = before + emoji + after
                        val newCursorPos = start + emoji.length
                        updateComposerValue(
                            TextFieldValue(
                                text = newText,
                                selection = TextRange(newCursorPos)
                            )
                        )
                    },
                    onBackspace = {
                        val start = textFieldValue.selection.min.coerceIn(0, textFieldValue.text.length)
                        val end = textFieldValue.selection.max.coerceIn(start, textFieldValue.text.length)
                        if (start < end) {
                            val nextText = textFieldValue.text.substring(0, start) + textFieldValue.text.substring(end)
                            updateComposerValue(
                                TextFieldValue(
                                    text = nextText,
                                    selection = TextRange(start),
                                )
                            )
                        } else {
                            val (nextText, nextCursor) = WdwEmojiCatalog.deleteLastGrapheme(textFieldValue.text, start)
                            updateComposerValue(
                                TextFieldValue(
                                    text = nextText,
                                    selection = TextRange(nextCursor),
                                )
                            )
                        }
                    },
                )
            }

            // ─── @mention autocomplete suggestions ──────────────────
            val mentionQuery = remember(
                textFieldValue.text,
                textFieldValue.selection
            ) {
                val text = textFieldValue.text
                val cursor = textFieldValue.selection.start
                if (cursor == 0) return@remember null
                val beforeCursor = text.substring(0, cursor)
                val lastAtIndex = beforeCursor.lastIndexOf('@')
                if (lastAtIndex < 0) return@remember null
                // @ must be at word boundary
                if (lastAtIndex > 0 &&
                    beforeCursor[lastAtIndex - 1] !in listOf(
                        ' ', '\n'
                    )
                ) return@remember null
                val partial = beforeCursor.substring(lastAtIndex + 1)
                // Already completed — space means done
                if (partial.contains(' ')) return@remember null
                partial
            }

            val chMembers = LocalChannelMembers.current
            val flagsForMentions = LocalFeatureFlags.current
            val mentionSuggestions = remember(
                mentionQuery, chMembers,
                flagsForMentions.mentionAll,
                isGroupChannel
            ) {
                if (mentionQuery == null) emptyList()
                else {
                    val allEntry = if (
                        flagsForMentions.mentionAll &&
                        isGroupChannel
                    ) {
                        MentionEntry(
                            "all", "all", "",
                            isAll = true
                        )
                    } else null
                    val vinoEntry = MentionEntry(
                        "vino-bot", "Vino", "", isBot = true
                    )
                    val memberEntries = chMembers.map {
                        MentionEntry(
                            it.userId,
                            it.userName,
                            it.userImage
                        )
                    }
                    val entries = listOfNotNull(allEntry) +
                        listOf(vinoEntry) + memberEntries
                    if (mentionQuery.isBlank()) entries.take(8)
                    else entries.filter {
                        it.name.contains(
                            mentionQuery, ignoreCase = true
                        )
                    }.take(8)
                }
            }

            // Helper: apply a mention selection
            fun applyMention(entry: MentionEntry) {
                val text = textFieldValue.text
                val cursor = textFieldValue.selection.start.coerceIn(0, text.length)
                val beforeCursor = text.substring(0, cursor)
                val lastAt = beforeCursor.lastIndexOf('@')
                if (lastAt < 0) return
                val prefix = text.substring(0, lastAt)
                val after = text.substring(cursor)
                val newText = "$prefix@${entry.name} $after"
                val newCursor = prefix.length +
                    entry.name.length + 2 // "@Name "
                updateComposerValue(
                    TextFieldValue(
                        text = newText,
                        selection = TextRange(newCursor)
                    )
                )
            }

            AnimatedVisibility(
                visible = mentionSuggestions.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(12.dp)
                        )
                ) {
                    mentionSuggestions.forEachIndexed { index, entry ->
                        Surface(
                            onClick = { applyMention(entry) },
                            color = Color.Transparent,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(
                                        horizontal = 12.dp,
                                        vertical = 8.dp
                                    ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (entry.isAll) {
                                    Text(
                                        "\uD83D\uDCE2",
                                        fontSize = 20.sp
                                    )
                                } else if (entry.isBot) {
                                    Text(
                                        "\uD83E\uDD16",
                                        fontSize = 20.sp
                                    )
                                } else {
                                    MemberAvatar(
                                        name = entry.name,
                                        imageUrl = entry.imageUrl
                                            .takeIf { it.isNotBlank() },
                                        size = 28.dp
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (entry.isAll) "@all"
                                    else entry.name,
                                    color = if (entry.isAll)
                                        Color(0xFFFF7F33)
                                    else if (entry.isBot)
                                        Color(0xFF9C6ADE)
                                    else
                                        MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                if (entry.isAll) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "— Notify everyone",
                                        color = MaterialTheme.colorScheme
                                            .onSurface.copy(alpha = 0.5f),
                                        fontSize = 11.sp
                                    )
                                }
                                if (entry.isBot) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "— AI sommelier",
                                        color = MaterialTheme.colorScheme
                                            .onSurface.copy(alpha = 0.5f),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                        if (index < mentionSuggestions.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme
                                    .outline.copy(alpha = 0.15f),
                                modifier = Modifier
                                    .padding(horizontal = 12.dp)
                            )
                        }
                    }
                }
            }

            // ─── Smart Reply Chips (Phase 2 — isolated collection scope) ──────────
            SmartRepliesBarHost(isEditing = isEditing)

            // ─── Undo Rewrite Chip (Phase 3 — isolated collection scope) ──────────
            AiRewriteUndoChipHost(
                channelId = rewriteChannelId,
                threadParentId = rewriteThreadParentId,
                isEditing = isEditing,
                onRestoreOriginal = { original ->
                    updateComposerValue(
                        TextFieldValue(
                            text = original,
                            selection = TextRange(original.length)
                        )
                    )
                }
            )

            val handlePickedFiles: (List<org.w3c.files.File>) -> Unit = { files ->
                if (files.size > 1) {
                    parity.onSendMultiImages(textFieldValue.text, files, isThreadComposer)
                } else {
                    val single = files.firstOrNull()
                    if (single != null && single.type.equals("image/svg+xml", ignoreCase = true)) {
                        parity.onSendMultiImages("", files, isThreadComposer)
                    } else {
                        setFile(single)
                    }
                }
            }

            if (isRecordingThisComposer) {
                VoiceRecorderBarHost()
            } else {
            Row(
                modifier = Modifier.padding(horizontal = if (isCompactComposer) 4.dp else 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isEditing) {
                    if (isCompactComposer) {
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = "Attach, share card, poll, or GIF",
                                    tint = if (activeSelectedFile != null || isGifPanelOpen) wdwAccentColor()
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Attach file or photos") },
                                    onClick = {
                                        showOverflowMenu = false
                                        openMultiFilePicker(handlePickedFiles)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Share Wine or Gathering") },
                                    onClick = {
                                        showOverflowMenu = false
                                        onClosePickers()
                                        parity.onOpenShareCardPicker(isThreadComposer)
                                    },
                                )
                                if (canCreatePolls) {
                                    DropdownMenuItem(
                                        text = { Text("Create Live Poll") },
                                        onClick = {
                                            showOverflowMenu = false
                                            onClosePickers()
                                            parity.onOpenCreatePoll(isThreadComposer)
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(if (isGifPanelOpen) "Close GIF picker" else "Send GIF") },
                                    onClick = {
                                        showOverflowMenu = false
                                        onToggleGifPanel()
                                    },
                                )
                            }
                        }
                    } else {
                        IconButton(
                            onClick = { openMultiFilePicker(handlePickedFiles) }
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = "Attach file or photos",
                                tint = if (activeSelectedFile != null) wdwAccentColor() else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                        // Share Cellar Wine / Gathering card button
                        IconButton(
                            onClick = {
                                onClosePickers()
                                parity.onOpenShareCardPicker(isThreadComposer)
                            },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = WdwIcons.WineBar,
                                contentDescription = "Share a wine or gathering",
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        // Create Live Poll button (gated by create-poll capability)
                        if (canCreatePolls) {
                            IconButton(
                                onClick = {
                                    onClosePickers()
                                    parity.onOpenCreatePoll(isThreadComposer)
                                },
                                modifier = Modifier
                                    .size(34.dp)
                                    .semantics {
                                        contentDescription = "Create live poll"
                                    },
                            ) {
                                Text(
                                    text = "\uD83D\uDCCA",
                                    fontSize = 16.sp,
                                )
                            }
                        }
                        // GIF button
                        Surface(
                            color = if (isGifPanelOpen) WdwOrangeButton else Color.Transparent,
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier
                                .semantics {
                                    contentDescription = if (isGifPanelOpen) "Close GIF picker" else "Open GIF picker"
                                    role = Role.Button
                                }
                                .clickable { onToggleGifPanel() }
                                .padding(horizontal = 4.dp)
                        ) {
                            Text(
                                "GIF",
                                color = if (isGifPanelOpen) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                val aiForContextMenu = LocalAi.current
                val currentComposerText by rememberUpdatedState(textFieldValue.text)

                TextField(
                    value = textFieldValue,
                    onValueChange = { newValue ->
                        updateComposerValue(newValue)
                        if (newValue.text.isNotEmpty()) {
                            onTyping()
                        }
                    },
                    placeholder = { Text(placeholderText, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)) },
                    textStyle = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .then(composerFieldModifier)
                        .appendVinoRewriteMenu(
                            enabled = currentComposerText.length >= 10 && !isEditing,
                            getText = { currentComposerText },
                            onRewrite = { instruction ->
                                aiForContextMenu.onRewriteMessage(
                                    currentComposerText,
                                    instruction,
                                ) { result ->
                                    if (onDraftChange == null) {
                                        textFieldValue = TextFieldValue(
                                            text = result,
                                            selection = TextRange(result.length),
                                        )
                                    }
                                }
                            },
                        )
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) {
                                return@onPreviewKeyEvent false
                            }
                            // ArrowUp on empty non-thread composer -> Quick-Edit last own editable text message
                            if (event.key == Key.DirectionUp &&
                                !isThreadComposer &&
                                !isEditing &&
                                textFieldValue.text.isEmpty() &&
                                activeSelectedFile == null &&
                                !isRecordingVoice &&
                                replyingToUser == null
                            ) {
                                return@onPreviewKeyEvent parity.onStartQuickEditLastOwn()
                            }
                            if (event.key == Key.Enter) {
                                // If mention popup is showing,
                                // Enter selects the top suggestion
                                if (mentionSuggestions.isNotEmpty()) {
                                    applyMention(
                                        mentionSuggestions.first()
                                    )
                                    return@onPreviewKeyEvent true
                                }
                                if (event.isShiftPressed) {
                                    val start = textFieldValue.selection.min.coerceIn(0, textFieldValue.text.length)
                                    val end = textFieldValue.selection.max.coerceIn(start, textFieldValue.text.length)
                                    val before = textFieldValue.text.substring(0, start)
                                    val after = textFieldValue.text.substring(end)
                                    updateComposerValue(
                                        TextFieldValue(
                                            text = before + "\n" + after,
                                            selection = TextRange(start + 1)
                                        )
                                    )
                                    true
                                } else {
                                    if ((textFieldValue.text.isNotBlank() || activeSelectedFile != null) && !isSavingEdit) {
                                        if (editingMessage != null) {
                                            onEditMessage(editingMessage.id, textFieldValue.text)
                                        } else {
                                            hapticVibrate(HapticDuration.LIGHT, HapticCategory.INTERACTIONS)
                                            onSendMessage(textFieldValue.text, activeSelectedFile)
                                        }
                                        if (onDraftChange == null) {
                                            textFieldValue = TextFieldValue("")
                                        }
                                        if (onSelectedFileChange == null) {
                                            localSelectedFile = null
                                        }
                                        onClosePickers()
                                    }
                                    true
                                }
                            } else {
                                false
                            }
                        },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        cursorColor = Color(0xFFFF7F33),
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        selectionColors = TextSelectionColors(
                            handleColor = Color(0xFFFF7F33),
                            backgroundColor = Color(0xFF5599DD).copy(alpha = 0.4f)
                        )
                    ),
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text)
                )

                // Emoji picker toggle button
                IconButton(
                    onClick = { onToggleEmojiPicker() },
                    modifier = Modifier.semantics {
                        contentDescription = "Open emoji picker"
                        role = Role.Button
                    }
                ) {
                    Text(
                        "😊",
                        fontSize = 20.sp
                    )
                }

                // ─── AI Draft Button (Phase 3 — isolated collection scope) ──────────
                val showAiButton = textFieldValue.text.length >= 15 && !isEditing
                AiRewriteButtonHost(
                    visible = showAiButton,
                    channelId = rewriteChannelId,
                    threadParentId = rewriteThreadParentId,
                    currentText = textFieldValue.text,
                    onRewriteResult = { result ->
                        if (onDraftChange == null) {
                            textFieldValue = TextFieldValue(
                                text = result,
                                selection = TextRange(result.length)
                            )
                        }
                    },
                )

                // Voice Note Mic button when composer is empty & not editing; otherwise Send/Save button
                val canSendNow = textFieldValue.text.isNotBlank() || activeSelectedFile != null
                if (!canSendNow && !isEditing) {
                    IconButton(
                        onClick = {
                            onClosePickers()
                            parity.onStartVoiceRecording(isThreadComposer)
                        },
                        modifier = Modifier.semantics {
                            contentDescription = "Record voice note"
                            role = Role.Button
                        },
                    ) {
                        Text("\uD83C\uDFA4", fontSize = 18.sp)
                    }
                } else {
                    IconButton(
                        onClick = {
                            if (canSendNow && !isSavingEdit) {
                                if (editingMessage != null) {
                                    onEditMessage(editingMessage.id, textFieldValue.text)
                                } else {
                                    hapticVibrate(HapticDuration.LIGHT, HapticCategory.INTERACTIONS)
                                    onSendMessage(textFieldValue.text, activeSelectedFile)
                                }
                                if (onDraftChange == null) {
                                    textFieldValue = TextFieldValue("")
                                }
                                if (onSelectedFileChange == null) {
                                    localSelectedFile = null
                                }
                                onClosePickers()
                            }
                        },
                        enabled = canSendNow && !isSavingEdit
                    ) {
                        if (isSavingEdit) {
                            CircularProgressIndicator(
                                color = Color(0xFF4ea4e8),
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Icon(
                                if (isEditing) Icons.Default.Done else Icons.AutoMirrored.Filled.Send,
                                contentDescription = if (isEditing) "Save" else "Send",
                                tint = if (canSendNow) {
                                    if (isEditing) Color(0xFF4ea4e8) else Color(0xFFFF7F33)
                                } else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
            }

            // Emoji preview: show rendered emojis when text contains emoji / symbol chars
            val hasEmoji = textFieldValue.text.any { char ->
                val cp = char.code
                cp >= 0x2600
            }
            if (hasEmoji && textFieldValue.text.isNotBlank()) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Preview: ", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), fontSize = 11.sp)
                    Text(
                        textFieldValue.text,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun MessageTranslateButtonHost(
    messageId: String,
    messageText: String,
) {
    val aiLocal = LocalAi.current
    val hasTranslationFlow = remember(messageId, aiLocal.translationsFlow) {
        aiLocal.translationsFlow.map { it.containsKey(messageId) }.distinctUntilChanged()
    }
    val hasTranslation by hasTranslationFlow.collectAsStateWithLifecycle(
        initialValue = aiLocal.translationsFlow.value.containsKey(messageId)
    )
    Spacer(Modifier.width(8.dp))
    Text(
        "🌐",
        fontSize = 14.sp,
        modifier = Modifier
            .semantics {
                contentDescription = if (hasTranslation) "Hide translation" else "Translate message"
                role = Role.Button
            }
            .clickable {
                if (hasTranslation) {
                    aiLocal.onClearTranslation(messageId)
                } else {
                    aiLocal.onTranslate(messageId, messageText)
                }
            }
            .padding(horizontal = 2.dp)
    )
}

@Composable
private fun MessageTranslationOverlayHost(messageId: String) {
    val aiTr = LocalAi.current
    val translationFlow = remember(messageId, aiTr.translationsFlow) {
        aiTr.translationsFlow.map { it[messageId] }.distinctUntilChanged()
    }
    val translation by translationFlow.collectAsStateWithLifecycle(
        initialValue = aiTr.translationsFlow.value[messageId]
    )
    val currentTranslation = translation
    AnimatedVisibility(
        visible = currentTranslation != null,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        if (currentTranslation != null) {
            Surface(
                color = Color(0xFF4ea4e8).copy(alpha = 0.08f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    if (currentTranslation.sourceLanguage.isNotBlank()) {
                        Text(
                            "Translated from ${currentTranslation.sourceLanguage}",
                            color = Color(0xFF4ea4e8),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(2.dp))
                    }
                    Text(
                        currentTranslation.translatedText,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun VinoBotCardsHost(messageId: String) {
    val aiLocal = LocalAi.current
    val rsvpActionFlow = remember(messageId, aiLocal.vinoActionsByMessageIdFlow) {
        aiLocal.vinoActionsByMessageIdFlow.map { it[messageId] }.distinctUntilChanged()
    }
    val rawCardsFlow = remember(messageId, aiLocal.vinoCardsByMessageIdFlow) {
        aiLocal.vinoCardsByMessageIdFlow.map { it[messageId] ?: emptyList() }.distinctUntilChanged()
    }
    val isLoadingFlow = remember(messageId, aiLocal.vinoRsvpLoadingFlow) {
        aiLocal.vinoRsvpLoadingFlow.map { it.contains(messageId) }.distinctUntilChanged()
    }
    val draftGuestsFlow = remember(messageId, aiLocal.vinoRsvpDraftGuestsFlow) {
        aiLocal.vinoRsvpDraftGuestsFlow.map { it[messageId] }.distinctUntilChanged()
    }
    val rsvpAction by rsvpActionFlow.collectAsStateWithLifecycle(
        initialValue = aiLocal.vinoActionsByMessageIdFlow.value[messageId]
    )
    val rawCards by rawCardsFlow.collectAsStateWithLifecycle(
        initialValue = aiLocal.vinoCardsByMessageIdFlow.value[messageId] ?: emptyList()
    )
    val isLoading by isLoadingFlow.collectAsStateWithLifecycle(
        initialValue = aiLocal.vinoRsvpLoadingFlow.value.contains(messageId)
    )
    val draftGuests by draftGuestsFlow.collectAsStateWithLifecycle(
        initialValue = aiLocal.vinoRsvpDraftGuestsFlow.value[messageId]
    )
    val currentRsvpAction = rsvpAction
    val hasRsvpPending = currentRsvpAction is MessagingViewModel.VinoAction.RsvpPending

    // Suppress event cards while RSVP confirmation is showing —
    // the confirm card already displays event name & date, and
    // "View Details" would navigate the user away mid-flow.
    val cards = remember(rawCards, hasRsvpPending) {
        if (hasRsvpPending) {
            rawCards.filterIsInstance<MessagingViewModel.VinoCard.WineCard>()
        } else {
            rawCards
        }
    }
    AnimatedVisibility(
        visible = cards.isNotEmpty(),
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        LazyRow(
            modifier = Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .wdwHorizontalScrollRegion(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(start = 4.dp, end = 4.dp)
        ) {
            items(
                count = cards.size,
                key = { i -> "${messageId}_card_$i" },
                contentType = { "vino_card" },
            ) { i ->
                val card = cards[i]
                VinoCardItem(
                    card = card,
                    onClick = {
                        when (card) {
                            is MessagingViewModel.VinoCard.EventCard ->
                                aiLocal.onNavigateToEvent(card.name)
                            is MessagingViewModel.VinoCard.WineCard ->
                                aiLocal.onNavigateToWine(card.name)
                        }
                    }
                )
            }
        }
    }

    // ─── RSVP Confirmation Card ────────────────────────────────
    if (currentRsvpAction is MessagingViewModel.VinoAction.RsvpPending) {
        VinoRsvpConfirmCard(
            action = currentRsvpAction,
            messageId = messageId,
            isLoading = isLoading,
            guestsCountOverride = draftGuests ?: currentRsvpAction.guestsCount.coerceIn(0, 5),
            onGuestsCountChange = { nextCount ->
                aiLocal.onUpdateVinoRsvpGuests(messageId, nextCount)
            },
            onConfirm = { guests ->
                aiLocal.onSubmitVinoRsvp(
                    messageId, currentRsvpAction.eventId, guests
                )
            },
            onDismiss = {
                aiLocal.onDismissVinoRsvp(messageId)
            }
        )
    }
}

@Composable
private fun SmartRepliesBarHost(isEditing: Boolean) {
    val ai = LocalAi.current
    val smartReplies by ai.smartRepliesFlow.collectAsStateWithLifecycle()
    AnimatedVisibility(
        visible = smartReplies.isNotEmpty() && !isEditing,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .wdwHorizontalScrollRegion()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            smartReplies.forEach { reply ->
                Surface(
                    onClick = {
                        hapticVibrate(HapticDuration.LIGHT, HapticCategory.INTERACTIONS)
                        ai.onSendSmartReply(reply)
                    },
                    color = Color.Transparent,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, WdwOrange.copy(alpha = 0.6f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("✨", fontSize = 12.sp)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            reply,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                }
            }
            // Dismiss X
            Surface(
                onClick = { ai.onClearSmartReplies() },
                color = Color.Transparent,
                shape = CircleShape
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Dismiss suggestions",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                    modifier = Modifier.size(20.dp).padding(2.dp)
                )
            }
        }
    }
}

@Composable
private fun AiRewriteUndoChipHost(
    channelId: String? = null,
    threadParentId: String? = null,
    isEditing: Boolean = false,
    onRestoreOriginal: (String) -> Unit,
) {
    val ai = LocalAi.current
    val rewriteState by ai.aiRewriteStateFlow.collectAsStateWithLifecycle()
    val doneState = rewriteState as? MessagingViewModel.AiRewriteState.Done
    val showUndo = !isEditing &&
        doneState != null &&
        (channelId == null || doneState.channelId == channelId) &&
        doneState.threadParentId == threadParentId
    AnimatedVisibility(
        visible = showUndo,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        Surface(
            onClick = {
                val original = ai.onUndoRewrite()
                if (original != null) {
                    onRestoreOriginal(original)
                }
            },
            color = Color(0xFF9C6ADE).copy(alpha = 0.1f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text("↩", fontSize = 13.sp)
                Spacer(Modifier.width(4.dp))
                Text(
                    "Undo AI rewrite",
                    color = Color(0xFF9C6ADE),
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun AiRewriteButtonHost(
    visible: Boolean,
    channelId: String? = null,
    threadParentId: String? = null,
    currentText: String,
    onRewriteResult: (String) -> Unit,
) {
    val ai = LocalAi.current
    val rewriteState by ai.aiRewriteStateFlow.collectAsStateWithLifecycle()
    val loadingState = rewriteState as? MessagingViewModel.AiRewriteState.Loading
    val isLoadingThisScope = loadingState != null &&
        (channelId == null || loadingState.channelId == channelId) &&
        loadingState.threadParentId == threadParentId
    var showDraftMenu by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Box {
            Surface(
                onClick = { showDraftMenu = true },
                color = if (isLoadingThisScope)
                    Color(0xFF9C6ADE).copy(alpha = 0.2f)
                else Color(0xFF9C6ADE).copy(alpha = 0.1f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .semantics {
                        contentDescription = "AI rewrite options"
                        role = Role.Button
                    }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    if (isLoadingThisScope) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 1.5.dp,
                            color = Color(0xFF9C6ADE)
                        )
                    } else {
                        Text("✨", fontSize = 14.sp)
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "AI",
                        color = Color(0xFF9C6ADE),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            MaterialTheme(
                colorScheme = MaterialTheme.colorScheme.copy(
                    surface = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                DropdownMenu(
                    expanded = showDraftMenu,
                    onDismissRequest = { showDraftMenu = false }
                ) {
                    val options = listOf(
                        "improve" to "✏️ Improve",
                        "casual" to "💬 Casual",
                        "formal" to "👔 Formal",
                        "expand" to "↗️ Expand",
                        "shorten" to "↙️ Shorten",
                        "wine_flair" to "🍷 Wine Flair"
                    )
                    options.forEach { (instruction, label) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    label,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                showDraftMenu = false
                                ai.onRewriteMessage(
                                    currentText,
                                    instruction,
                                    onRewriteResult,
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun openMultiFilePicker(onFilesPicked: (List<org.w3c.files.File>) -> Unit) {
    val input = kotlinx.browser.document.createElement("input") as
            org.w3c.dom.HTMLInputElement
    input.apply {
        type = "file"
        accept = "*/*"
        multiple = true
        onchange = {
            val fileList = files
            val picked = mutableListOf<org.w3c.files.File>()
            if (fileList != null) {
                for (i in 0 until fileList.length) {
                    fileList.item(i)?.let { picked.add(it) }
                }
            }
            onFilesPicked(picked)
        }
    }
    input.click()
}

private fun openSafeUrl(url: String) {
    val trimmed = url.trim()
    if (isSafeChatHttpsUrl(trimmed)) {
        kotlinx.browser.window.open(trimmed, "_blank", "noopener,noreferrer")
    }
}

@Composable
fun FileAttachmentCard(attachment: ChatAttachment, modifier: Modifier = Modifier) {
    val ext = attachment.title.substringAfterLast(
        '.', "").uppercase()
    val accentColor = when {
        ext == "PDF" -> Color(0xFFE53935)
        ext in listOf("DOC", "DOCX") -> Color(0xFF2196F3)
        ext in listOf("XLS", "XLSX", "CSV") -> Color(0xFF4CAF50)
        ext in listOf("PPT", "PPTX") -> Color(0xFFFF9800)
        ext in listOf("ZIP", "RAR", "7Z", "TAR", "GZ") -> Color(0xFF9C27B0)
        else -> Color(0xFF78909C)
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .widthIn(max = 280.dp)
            .padding(vertical = 2.dp)
            .clickable {
                if (attachment.fileUrl.isNotEmpty()) {
                    openSafeUrl(attachment.fileUrl)
                }
            }
    ) {
        Row(
            modifier = Modifier
        ) {
            // Colored accent bar on the left
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(60.dp)
                    .background(accentColor)
            )
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // File extension badge
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (ext.length <= 4) ext else ext.take(3),
                        color = accentColor,
                        fontSize = if (ext.length <= 3) 11.sp else 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = attachment.title.ifEmpty { "File" },
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (attachment.fileSize > 0) {
                            Text(
                                text = formatFileSize(attachment.fileSize),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                fontSize = 10.sp
                            )
                        }
                        Text(
                            text = if (ext.isNotEmpty()) "• $ext file" else "• File",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            fontSize = 10.sp
                        )
                    }
                }
                // Download icon
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "\u2B07\uFE0F",
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

private fun getFileIcon(mimeType: String, fileName: String): String {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when {
        mimeType.contains("pdf") || ext == "pdf" -> "\uD83D\uDCC4"       // 📄
        mimeType.contains("word") || ext in listOf("doc", "docx") -> "\uD83D\uDCC3"  // 📃
        mimeType.contains("sheet") || mimeType.contains("excel") || ext in listOf(
            "xls",
            "xlsx",
            "csv"
        ) -> "\uD83D\uDCCA" // 📊
        mimeType.contains("presentation") || mimeType.contains("powerpoint") ||
                ext in listOf(
            "ppt",
            "pptx"
        ) -> "\uD83D\uDCCA"

        mimeType.contains("zip") || mimeType.contains("archive") || ext in listOf(
            "zip",
            "rar",
            "7z",
            "tar",
            "gz"
        ) -> "\uD83D\uDDC4\uFE0F"

        mimeType.contains("text") || ext == "txt" -> "\uD83D\uDCC4"
        mimeType.contains("audio") -> "\uD83C\uDFB5"                      // 🎵
        mimeType.contains("video") -> "\uD83C\uDFA5"                      // 🎥
        else -> "\uD83D\uDCCE"                                             // 📎
    }
}

private fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        bytes < 1024 * 1024 * 1024 -> {
            val mb = (bytes * 10 / (1024 * 1024)).toDouble() / 10
            "$mb MB"
        }

        else -> {
            val gb = (bytes * 10 / (1024 * 1024 * 1024)).toDouble() / 10
            "$gb GB"
        }
    }
}

@Composable
fun LinkPreviewCard(attachment: ChatAttachment, modifier: Modifier = Modifier) {
    // Extract safe HTTPS host (rejects userinfo spoofing like https://trusted.com@evil.com)
    val domain = remember(attachment.titleLink, attachment.thumbUrl) {
        extractSafeHttpsHost(attachment.titleLink.ifEmpty { attachment.thumbUrl })
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .widthIn(max = 300.dp)
            .padding(vertical = 4.dp)
            .clickable {
                if (attachment.titleLink.isNotEmpty()) {
                    openSafeUrl(attachment.titleLink)
                }
            }
    ) {
        Row {
            // Blue accent bar
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(if (attachment.thumbUrl.isNotEmpty() ||
                        attachment.imageUrl.isNotEmpty()) 180.dp else 70.dp)
                    .background(Color(0xFF4ea4e8))
            )
            Column {
                // OG Image
                val imageSource = attachment.thumbUrl.ifEmpty { attachment.imageUrl }
                if (imageSource.isNotEmpty()) {
                    WdwAsyncImage(
                        url = imageSource,
                        contentDescription = attachment.title,
                        decodeWidthPx = 600,
                        decodeHeightPx = 320,
                        cacheTag = "og600",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(topEnd = 10.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
                Column(modifier = Modifier.padding(10.dp)) {
                    // Domain with link icon
                    if (domain.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "\uD83D\uDD17",
                                fontSize = 10.sp
                            )
                            Text(
                                text = domain,
                                color = Color(0xFF4ea4e8),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    // Title
                    if (attachment.title.isNotEmpty()) {
                        Text(
                            text = attachment.title,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // Description
                    if (attachment.text.isNotEmpty()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = attachment.text,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NewChatDialog(
    searchResults: List<JsStreamUser>,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onSearch: (String) -> Unit,
    onSelectUser: (String) -> Unit,
    onDismiss: () -> Unit,
    query: String = "",
    onQueryChange: ((String) -> Unit)? = null,
) {
    var localQuery by rememberSaveable { mutableStateOf(query) }
    val activeQuery = if (onQueryChange != null) query else localQuery
    fun updateQuery(next: String) {
        if (onQueryChange != null) onQueryChange(next)
        else localQuery = next
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        onSearch(activeQuery)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().height(400.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "New Chat",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                WdwOutlinedTextField(
                    value = activeQuery,
                    onValueChange = {
                        updateQuery(it)
                        onSearch(it)
                    },
                    placeholder = { Text("Search users...", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedBorderColor = WdwOrange,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        cursorColor = WdwOrange,
                    ),
                    lineLimits = TextFieldLineLimits.SingleLine,
                )

                Spacer(modifier = Modifier.height(16.dp))

                if (isLoading) {
                    ShimmerHost {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            repeat(4) { ChatChannelSkeleton() }
                        }
                    }
                } else if (errorMessage != null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        OfflineOrErrorState(
                            title = "Couldn't load users",
                            subtitle = errorMessage,
                            onRetry = { onSearch(activeQuery) },
                        )
                    }
                } else if (searchResults.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            if (activeQuery.isBlank()) "No users available right now" else "No users found",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                } else {
                    val userListState = rememberWdwLazyListState()
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(state = userListState, cacheWindow = WdwListCacheWindow) {
                            items(
                                items = searchResults,
                                key = { it.id },
                                contentType = { "user" }
                            ) { user ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectUser(user.id) }
                                        .padding(vertical = 12.dp, horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Avatar with profile picture or fallback initial
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFFF7F33)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (user.image.isNotEmpty()) {
                                            val ctx = LocalPlatformContext.current
                                            val req = remember(user.image, ctx) {
                                                wdwImageRequest(ctx, user.image, 128, 128, Scale.FILL, "avatar128")
                                            }
                                            AsyncImage(
                                                model = req,
                                                contentDescription = "${user.name} avatar",
                                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Text(
                                                text = user.name.take(1).uppercase(),
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        user.name,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 16.sp
                                    )
                                }
                            }
                        }
                        VerticalScrollbar(
                            adapter  = rememberScrollbarAdapter(userListState),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .padding(end = 2.dp),
                            style    = wdwScrollbarStyle()
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadPanel(
    parentMessage: JsChatMessage,
    replies: List<JsChatMessage>,
    isLoadingReplies: Boolean = false,
    threadLoadError: String? = null,
    currentUserId: String?,
    threadSmartRepliesFlow: StateFlow<List<String>> = MutableStateFlow(emptyList()),
    onRetryLoadThread: () -> Unit = {},
    onClose: () -> Unit,
    onSendReply: (String, org.w3c.files.File?) -> Unit,
    onSendGif: (String, String) -> Unit,
    onSendSmartReply: (String) -> Unit = {},
    onClearSmartReplies: () -> Unit = {},
    isGroupChannel: Boolean = false,
    modifier: Modifier = Modifier,
    draftText: String = "",
    onDraftChange: ((String) -> Unit)? = null,
    selectedChannelId: String? = null,
    composerResetNonce: Long = 0L,
    selectedFile: org.w3c.files.File? = null,
    onSelectedFileChange: ((org.w3c.files.File?) -> Unit)? = null,
    isUploadingFile: Boolean = false,
    isEmojiPickerOpen: Boolean = false,
    onEmojiPickerOpenChange: ((Boolean) -> Unit)? = null,
    isGifPanelOpen: Boolean = false,
    onGifPanelOpenChange: ((Boolean) -> Unit)? = null,
    gifSearchQuery: String = "",
    onGifSearchQueryChange: ((String) -> Unit)? = null,
    gifResults: List<Triple<String, String, String>> = emptyList(),
    onGifResultsChange: ((List<Triple<String, String, String>>) -> Unit)? = null,
    lightboxUrl: String? = null,
    onLightboxUrlChange: ((String?) -> Unit)? = null,
    getSavedScrollPosition: () -> MessagingViewModel.ScrollPosition? = { null },
    onSaveScrollPosition: (String, Int, Int, Boolean) -> Unit = { _, _, _, _ -> },
    onRewriteThreadMessage: ((String, String, (String) -> Unit) -> Unit)? = null,
    onUndoThreadRewrite: (() -> String?)? = null,
    composerFieldModifier: Modifier = Modifier,
) {
    var localEmojiOpen by remember(parentMessage.id) { mutableStateOf(false) }
    var localGifOpen by remember(parentMessage.id) { mutableStateOf(false) }
    var localLightboxUrl by remember(parentMessage.id) { mutableStateOf<String?>(null) }

    val isThreadEmojiPickerOpen = if (onEmojiPickerOpenChange != null) isEmojiPickerOpen else localEmojiOpen
    val setThreadEmojiPickerOpen: (Boolean) -> Unit = { open ->
        if (onEmojiPickerOpenChange != null) onEmojiPickerOpenChange(open)
        else {
            if (open) localGifOpen = false
            localEmojiOpen = open
        }
    }
    val isThreadGifPanelOpen = if (onGifPanelOpenChange != null) isGifPanelOpen else localGifOpen
    val setThreadGifPanelOpen: (Boolean) -> Unit = { open ->
        if (onGifPanelOpenChange != null) onGifPanelOpenChange(open)
        else {
            if (open) localEmojiOpen = false
            localGifOpen = open
        }
    }
    val threadLightboxUrl = if (onLightboxUrlChange != null) lightboxUrl else localLightboxUrl
    val setThreadLightboxUrl: (String?) -> Unit = { url ->
        if (onLightboxUrlChange != null) onLightboxUrlChange(url) else localLightboxUrl = url
    }

    val threadFlags = LocalFeatureFlags.current
    val todayDateKey = LocalTodayDateKey.current
    val parity = LocalChatParity.current
    val accent = wdwAccentColor()
    val jumpTargetMsgId by parity.jumpScrollTargetMessageIdFlow.collectAsStateWithLifecycle()
    val highlightedMsgId by parity.highlightedMessageIdFlow.collectAsStateWithLifecycle()
    val closePickers = {
        setThreadEmojiPickerOpen(false)
        setThreadGifPanelOpen(false)
    }

    threadLightboxUrl?.let { imgUrl ->
        LaunchedEffect(imgUrl) {
            parity.onOpenLightbox(listOf(LightboxPhotoItem(url = imgUrl)), 0)
            setThreadLightboxUrl(null)
        }
    }

    Card(
        modifier = modifier.padding(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(4.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            TopAppBar(
                title = { Text("Thread", color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                actions = {
                    IconButton(onClick = onClose) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close thread",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            )

            // Parent message preview (rich parity: renders cards, polls, voice notes, photos, files)
            val parentAttachments = remember(parentMessage.attachments) {
                parseChatAttachments(parentMessage.attachments)
            }
            val parentPoll = remember(parentMessage.poll) {
                parseChatPollJson(parentMessage.poll.orEmpty())
            }
            val parentPhotos = remember(parentAttachments, parentMessage.userName, parentMessage.createdAt) {
                parentAttachments.filter { it.isPhotoOrGif }.mapNotNull { att ->
                    val full = att.imageUrl.ifEmpty { att.thumbUrl }
                    if (full.isEmpty()) null
                    else LightboxPhotoItem(
                        url = full,
                        thumbUrl = att.thumbUrl.ifEmpty { full },
                        senderName = parentMessage.userName,
                        createdAt = parentMessage.createdAt,
                        isGif = att.isGif,
                    )
                }
            }
            val parentWines = remember(parentAttachments) {
                parentAttachments.mapNotNull { it.sharedWine }
            }
            val parentEvents = remember(parentAttachments) {
                parentAttachments.mapNotNull { it.sharedEvent }
            }
            val parentVoices = remember(parentAttachments) {
                parentAttachments.mapNotNull { it.voiceNote }
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .heightIn(max = 220.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        parentMessage.userName,
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (parentPhotos.isNotEmpty() && !parentMessage.isDeleted) {
                        WdwPhotoMosaicGrid(
                            photos = parentPhotos,
                            isMediaOnlyMessage = true,
                            onOpenLightbox = parity.onOpenLightbox,
                        )
                    }
                    if (!parentMessage.isDeleted) {
                        parentWines.forEach { wine ->
                            WdwSharedWineBubbleCard(
                                data = wine,
                                onClick = { parity.onNavigateToWineById(wine.wineId) },
                            )
                        }
                        parentEvents.forEach { ev ->
                            WdwSharedEventBubbleCard(
                                data = ev,
                                onClick = { parity.onNavigateToEventById(ev.eventId) },
                            )
                        }
                        parentVoices.forEachIndexed { vIdx, voice ->
                            VoiceNoteBubbleHost(
                                attachmentKey = "${parentMessage.id}_voice_$vIdx",
                                voiceNote = voice,
                                isMe = false,
                            )
                        }
                        if (parentPoll != null) {
                            PollCardHost(
                                messageId = parentMessage.id,
                                poll = parentPoll,
                                currentUserId = currentUserId,
                            )
                        }
                    }
                    if (parentMessage.text.isNotBlank()) {
                        Text(
                            parentMessage.text,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!parentMessage.isDeleted) {
                        parentAttachments.forEach { att ->
                            if (att.type == "file" && att.fileUrl.isNotEmpty()) {
                                FileAttachmentCard(attachment = att)
                            } else if (att.sharedWine == null && att.sharedEvent == null && att.voiceNote == null &&
                                !att.isPhotoOrGif && (att.type == "og_scrape" || att.titleLink.isNotEmpty())
                            ) {
                                LinkPreviewCard(attachment = att)
                            }
                        }
                    }
                    val parentFormattedTime = remember(
                        parentMessage.createdAt,
                        threadFlags.chatTimestamps,
                        todayDateKey
                    ) {
                        formatMessageTime(
                            parentMessage.createdAt,
                            smartTimestamp = threadFlags.chatTimestamps
                        )
                    }
                    Text(
                        parentFormattedTime,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        fontSize = 10.sp,
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "${replies.size} ${if (replies.size == 1) "reply" else "replies"}",
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            // Replies list (scroll state keyed per parentMessage.id & persisted across 840dp/tab transitions)
            val latestSaveThreadScroll by rememberUpdatedState(onSaveScrollPosition)
            val savedThreadScroll = remember(parentMessage.id) { getSavedScrollPosition() }
            val repliesListState = key(parentMessage.id) {
                rememberWdwLazyListState(
                    initialFirstVisibleItemIndex = savedThreadScroll?.index ?: 0,
                    initialFirstVisibleItemScrollOffset = savedThreadScroll?.offset ?: 0,
                )
            }
            val isThreadAtBottom by remember(repliesListState) {
                derivedStateOf {
                    val total = repliesListState.layoutInfo.totalItemsCount
                    if (total == 0) true
                    else {
                        val lastVisible =
                            repliesListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                        lastVisible >= total - 2
                    }
                }
            }
            // Honor savedThreadScroll.wasAtBottom so returning to a thread where new replies arrived
            // jumps to the bottom instead of sticking at the older index.
            var hasDoneInitialThreadScroll by remember(parentMessage.id) {
                mutableStateOf(savedThreadScroll != null && !savedThreadScroll.wasAtBottom)
            }
            var lastSeenThreadCount by remember(parentMessage.id) {
                mutableIntStateOf(replies.size)
            }
            var lastSeenReplyId by remember(parentMessage.id) {
                mutableStateOf(replies.lastOrNull()?.id)
            }

            val capturedParentId = parentMessage.id
            LaunchedEffect(repliesListState, capturedParentId) {
                snapshotFlow {
                    Triple(
                        repliesListState.firstVisibleItemIndex,
                        repliesListState.firstVisibleItemScrollOffset,
                        isThreadAtBottom,
                    )
                }
                    .distinctUntilChanged()
                    .collect { (idx, off, atBottom) ->
                        if (repliesListState.layoutInfo.totalItemsCount > 0) {
                            latestSaveThreadScroll(capturedParentId, idx, off, atBottom)
                        }
                    }
            }

            DisposableEffect(capturedParentId, repliesListState) {
                onDispose {
                    if (repliesListState.layoutInfo.totalItemsCount > 0) {
                        latestSaveThreadScroll(
                            capturedParentId,
                            repliesListState.firstVisibleItemIndex,
                            repliesListState.firstVisibleItemScrollOffset,
                            isThreadAtBottom,
                        )
                    }
                }
            }

            val firstReplyId = replies.firstOrNull()?.id
            val latestReplyId = replies.lastOrNull()?.id
            LaunchedEffect(parentMessage.id, replies.size, latestReplyId) {
                if (replies.isEmpty()) {
                    lastSeenThreadCount = 0
                    lastSeenReplyId = null
                    return@LaunchedEffect
                }
                if (jumpTargetMsgId != null && replies.any { it.id == jumpTargetMsgId }) {
                    lastSeenThreadCount = replies.size
                    lastSeenReplyId = latestReplyId
                    return@LaunchedEffect
                }
                if (!hasDoneInitialThreadScroll) {
                    repliesListState.scrollToItem(replies.lastIndex)
                    hasDoneInitialThreadScroll = true
                } else {
                    val newest = replies.last()
                    if (replies.size > lastSeenThreadCount && newest.id != lastSeenReplyId) {
                        if (isThreadAtBottom || newest.userId == currentUserId) {
                            repliesListState.animateScrollToItem(replies.lastIndex)
                        }
                    }
                }
                lastSeenThreadCount = replies.size
                lastSeenReplyId = latestReplyId
            }

            // Jump-to-Reply scroll when cross-channel search or pinned message targets a thread reply
            LaunchedEffect(jumpTargetMsgId, firstReplyId, latestReplyId, replies.size) {
                val targetId = jumpTargetMsgId ?: return@LaunchedEffect
                val targetIdx = replies.indexOfFirst { it.id == targetId }
                if (targetIdx >= 0) {
                    hasDoneInitialThreadScroll = true
                    repliesListState.animateScrollToItem(targetIdx)
                    parity.onClearJumpScrollTarget()
                }
            }

            if (isLoadingReplies && replies.isEmpty()) {
                ShimmerHost {
                    Column(
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ChatMessageSkeleton(isOwn = false)
                        ChatMessageSkeleton(isOwn = true)
                        ChatMessageSkeleton(isOwn = false)
                    }
                }
            } else if (replies.isEmpty() && threadLoadError != null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    OfflineOrErrorState(
                        title = "Couldn't load replies",
                        subtitle = threadLoadError,
                        onRetry = onRetryLoadThread,
                    )
                }
            } else {
            LazyColumn(
                state = repliesListState,
                cacheWindow = WdwListCacheWindow,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                items(
                    items = replies,
                    key = { it.id },
                    contentType = { if (it.userId == currentUserId) "reply_me" else "reply_other" }
                ) { reply ->
                    val isMe = reply.userId == currentUserId
                    val replyAttachments = remember(reply.attachments) {
                        parseChatAttachments(reply.attachments)
                    }
                    val replyPoll = remember(reply.poll) {
                        parseChatPollJson(reply.poll.orEmpty())
                    }
                    val replyPhotos = remember(replyAttachments, reply.userName, reply.createdAt) {
                        replyAttachments.filter { it.isPhotoOrGif }.mapNotNull { att ->
                            val full = att.imageUrl.ifEmpty { att.thumbUrl }
                            if (full.isEmpty()) null
                            else LightboxPhotoItem(
                                url = full,
                                thumbUrl = att.thumbUrl.ifEmpty { full },
                                senderName = reply.userName,
                                createdAt = reply.createdAt,
                                isGif = att.isGif,
                            )
                        }
                    }
                    val replyWines = remember(replyAttachments) { replyAttachments.mapNotNull { it.sharedWine } }
                    val replyEvents = remember(replyAttachments) { replyAttachments.mapNotNull { it.sharedEvent } }
                    val replyVoices = remember(replyAttachments) { replyAttachments.mapNotNull { it.voiceNote } }
                    val replyReactions = remember(reply.id, reply.reactions) {
                        WdwReactionCodec.mergeDisplayReactions(WdwReactionCodec.parseReactionsJson(reply.reactions))
                    }
                    val isCardOnlyReply = reply.text.isBlank() && (replyPoll != null || replyWines.isNotEmpty() || replyEvents.isNotEmpty())
                    val isReplyHighlighted = highlightedMsgId == reply.id
                    val replyOnOrangeBubble = isMe && !isCardOnlyReply
                    val safeReplyImg = remember(reply.userImage) { sanitizeChatHttpsUrl(reply.userImage) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isReplyHighlighted) {
                                    Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(accent.copy(alpha = 0.18f))
                                } else Modifier
                            )
                            .padding(vertical = 4.dp),
                        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start
                    ) {
                        if (!isMe) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(WdwOrangeButton),
                                contentAlignment = Alignment.Center
                            ) {
                                if (safeReplyImg.isNotEmpty()) {
                                    val ctx = LocalPlatformContext.current
                                    val req = remember(safeReplyImg, ctx) {
                                        wdwImageRequest(ctx, safeReplyImg, 128, 128, Scale.FILL, "avatar128")
                                    }
                                    AsyncImage(
                                        model = req,
                                        contentDescription = reply.userName,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Text(
                                        reply.userName.take(1).uppercase(),
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Column(
                            horizontalAlignment = if (isMe) Alignment.End else Alignment.Start,
                            modifier = Modifier.widthIn(max = 310.dp)
                        ) {
                            if (!isMe) {
                                Text(
                                    reply.userName,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Surface(
                                color = when {
                                    isCardOnlyReply -> Color.Transparent
                                    isMe -> WdwOrange
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.wdwObserveDoubleClick(
                                    enabled = !reply.isDeleted && !reply.id.startsWith("local-") && replyPoll == null && !isCardOnlyReply,
                                    key = reply.id,
                                    onDoubleClick = {
                                        hapticVibrate(HapticDuration.TICK, HapticCategory.REACTIONS)
                                        parity.onToggleReaction(reply.id, WdwReactionCodec.CHEERS_KEY)
                                    },
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(
                                        horizontal = if (isCardOnlyReply) 0.dp else 10.dp,
                                        vertical = if (isCardOnlyReply) 0.dp else 6.dp,
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (!reply.isDeleted) {
                                        if (replyPhotos.isNotEmpty()) {
                                            WdwPhotoMosaicGrid(
                                                photos = replyPhotos,
                                                isMediaOnlyMessage = reply.text.isBlank(),
                                                onOpenLightbox = parity.onOpenLightbox,
                                            )
                                        }
                                        replyWines.forEach { wine ->
                                            WdwSharedWineBubbleCard(
                                                data = wine,
                                                onClick = { parity.onNavigateToWineById(wine.wineId) },
                                            )
                                        }
                                        replyEvents.forEach { ev ->
                                            WdwSharedEventBubbleCard(
                                                data = ev,
                                                onClick = { parity.onNavigateToEventById(ev.eventId) },
                                            )
                                        }
                                        replyVoices.forEachIndexed { vIdx, voice ->
                                            VoiceNoteBubbleHost(
                                                attachmentKey = "thread_${reply.id}_$vIdx",
                                                voiceNote = voice,
                                                isMe = isMe,
                                            )
                                        }
                                        if (replyPoll != null) {
                                            PollCardHost(
                                                messageId = reply.id,
                                                poll = replyPoll,
                                                currentUserId = currentUserId,
                                            )
                                        }
                                    }
                                    if (reply.isDeleted) {
                                        Text(
                                            text = reply.text.ifEmpty { "This message was deleted." },
                                            color = if (isMe) Color.White.copy(alpha = 0.65f)
                                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                            fontStyle = Italic,
                                            fontSize = 13.sp
                                        )
                                    } else if (reply.text.isNotEmpty()) {
                                        Text(
                                            text = reply.text,
                                            color = if (isMe) Color.White else MaterialTheme.colorScheme.onSurface,
                                            fontSize = 13.sp
                                        )
                                    }
                                    if (replyAttachments.isNotEmpty() && !reply.isDeleted) {
                                        replyAttachments.forEach { attachment ->
                                            if (attachment.sharedWine != null || attachment.sharedEvent != null || attachment.voiceNote != null) {
                                                // Rendered above
                                            } else if (attachment.type == "file" && attachment.fileUrl.isNotEmpty()) {
                                                FileAttachmentCard(attachment = attachment)
                                            } else if (!attachment.isPhotoOrGif &&
                                                (attachment.type == "og_scrape" || attachment.titleLink.isNotEmpty())
                                            ) {
                                                LinkPreviewCard(attachment = attachment)
                                            }
                                        }
                                    }
                                    if (replyReactions.isNotEmpty() && !reply.isDeleted) {
                                        FlexBox(
                                            config = {
                                                direction(FlexDirection.Row)
                                                wrap(FlexWrap.Wrap)
                                                rowGap(4.dp)
                                                columnGap(4.dp)
                                            },
                                            modifier = Modifier.widthIn(max = 260.dp),
                                        ) {
                                            replyReactions.forEach { r ->
                                                Row(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(
                                                            when {
                                                                replyOnOrangeBubble && r.own -> Color.White.copy(alpha = 0.26f)
                                                                replyOnOrangeBubble -> Color.Black.copy(alpha = 0.16f)
                                                                r.own -> accent.copy(alpha = 0.18f)
                                                                else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
                                                            }
                                                        )
                                                        .semantics {
                                                            role = Role.Button
                                                            contentDescription = "Toggle ${r.type} reaction (${r.count})"
                                                        }
                                                        .clickable {
                                                            parity.onToggleReaction(reply.id, r.type)
                                                        }
                                                        .padding(horizontal = 5.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    Text(WdwReactionCodec.resolveDisplayEmoji(r.type), fontSize = 11.sp)
                                                    Text(
                                                        text = "${r.count}",
                                                        fontSize = 10.sp,
                                                        fontWeight = if (r.own) FontWeight.Bold else FontWeight.Normal,
                                                        color = when {
                                                            replyOnOrangeBubble -> Color.White
                                                            r.own -> accent
                                                            else -> MaterialTheme.colorScheme.onSurface
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            val replyFormattedTime = remember(
                                reply.createdAt,
                                threadFlags.chatTimestamps,
                                todayDateKey
                            ) {
                                formatMessageTime(
                                    reply.createdAt,
                                    smartTimestamp = threadFlags.chatTimestamps
                                )
                            }
                            Text(
                                replyFormattedTime,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                fontSize = 9.sp,
                                modifier = Modifier.padding(top = 2.dp, start = 4.dp, end = 4.dp)
                            )
                        }
                    }
                }
            }
            }

            // Reply input
            AnimatedVisibility(visible = isThreadGifPanelOpen) {
                GifSearchPanel(
                    searchQuery = gifSearchQuery,
                    onSearchQueryChange = onGifSearchQueryChange,
                    gifResults = gifResults,
                    onGifResultsChange = onGifResultsChange,
                    onGifSelected = { url, title ->
                        onSendGif(url, title)
                        setThreadGifPanelOpen(false)
                    },
                    onDismiss = { setThreadGifPanelOpen(false) }
                )
            }

            // Override LocalAi for thread scope so smart reply chips & AI rewrite target the thread
            val baseAi = LocalAi.current
            val threadAi = remember(
                baseAi,
                threadSmartRepliesFlow,
                onSendSmartReply,
                onClearSmartReplies,
                onRewriteThreadMessage,
                onUndoThreadRewrite,
            ) {
                baseAi.copy(
                    smartRepliesFlow = threadSmartRepliesFlow,
                    onSendSmartReply = onSendSmartReply,
                    onClearSmartReplies = onClearSmartReplies,
                    onRewriteMessage = onRewriteThreadMessage ?: baseAi.onRewriteMessage,
                    onUndoRewrite = onUndoThreadRewrite ?: baseAi.onUndoRewrite,
                )
            }
            CompositionLocalProvider(LocalAi provides threadAi) {
                Box(modifier = Modifier) {
                    MessageInput(
                        composerKey = "thread:${parentMessage.id}",
                        draftText = draftText,
                        onDraftChange = onDraftChange,
                        resetNonce = composerResetNonce,
                        rewriteChannelId = selectedChannelId,
                        rewriteThreadParentId = parentMessage.id,
                        selectedFile = selectedFile,
                        onSelectedFileChange = onSelectedFileChange,
                        isUploadingFile = isUploadingFile,
                        replyingToUser = null,
                        editingMessage = null,
                        onSendMessage = { text, file ->
                            onSendReply(text, file)
                        },
                        onEditMessage = { _, _ -> },
                        onCancelEditing = { },
                        onTyping = { },
                        isEmojiPickerOpen = isThreadEmojiPickerOpen,
                        onToggleEmojiPicker = {
                            if (isThreadEmojiPickerOpen) {
                                setThreadEmojiPickerOpen(false)
                            } else {
                                closePickers()
                                setThreadEmojiPickerOpen(true)
                            }
                        },
                        onClosePickers = closePickers,
                        isGifPanelOpen = isThreadGifPanelOpen,
                        onToggleGifPanel = {
                            if (isThreadGifPanelOpen) {
                                setThreadGifPanelOpen(false)
                            } else {
                                closePickers()
                                setThreadGifPanelOpen(true)
                            }
                        },
                        isGroupChannel = isGroupChannel,
                        composerFieldModifier = composerFieldModifier,
                        isThreadComposer = true,
                    )
                }
            }
        }
    }
}

/**
 * GIF Search Panel using Tenor API
 */
@Composable
fun GifSearchPanel(
    onGifSelected: (String, String) -> Unit,
    onDismiss: () -> Unit,
    searchQuery: String = "",
    onSearchQueryChange: ((String) -> Unit)? = null,
    gifResults: List<Triple<String, String, String>> = emptyList(),
    onGifResultsChange: ((List<Triple<String, String, String>>) -> Unit)? = null,
) {
    var localSearchQuery by rememberSaveable { mutableStateOf(searchQuery) }
    var localGifResults by remember {
        mutableStateOf<List<Triple<String, String, String>>>(gifResults)
    }
    val activeSearchQuery = if (onSearchQueryChange != null) searchQuery else localSearchQuery
    val activeGifResults = if (onGifResultsChange != null) gifResults else localGifResults
    fun updateSearchQuery(next: String) {
        if (onSearchQueryChange != null) onSearchQueryChange(next) else localSearchQuery = next
    }
    fun updateGifResults(next: List<Triple<String, String, String>>) {
        if (onGifResultsChange != null) onGifResultsChange(next) else localGifResults = next
    }

    var isLoading by remember { mutableStateOf(false) }
    var requestGen by remember { mutableIntStateOf(0) }
    var lastCompletedQuery by remember {
        mutableStateOf(
            if (activeGifResults.isNotEmpty()) activeSearchQuery.trim() else ""
        )
    }
    val latestSearchQuery by rememberUpdatedState(activeSearchQuery)
    val latestUpdateGifResults by rememberUpdatedState<(List<Triple<String, String, String>>) -> Unit> {
        updateGifResults(it)
    }
    val isOnline by NetworkMonitor.isOnline.collectAsStateWithLifecycle()
    val reconnectEpoch by NetworkMonitor.reconnectEpoch.collectAsStateWithLifecycle()

    LaunchedEffect(activeSearchQuery, reconnectEpoch) {
        val trimmed = activeSearchQuery.trim()
        val gen = ++requestGen
        if (trimmed.length < 2) {
            latestUpdateGifResults(emptyList())
            lastCompletedQuery = ""
            isLoading = false
            return@LaunchedEffect
        }
        // Preserve already-loaded hoisted results across 840dp resizes / tab switches
        if (trimmed == lastCompletedQuery && activeGifResults.isNotEmpty()) {
            isLoading = false
            return@LaunchedEffect
        }
        if (!NetworkMonitor.isOnline.value) {
            latestUpdateGifResults(emptyList())
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        kotlinx.coroutines.delay(300)
        if (gen != requestGen) return@LaunchedEffect
        val requestedQuery = trimmed
        searchGiphy(requestedQuery) { results ->
            if (gen == requestGen && latestSearchQuery.trim() == requestedQuery) {
                latestUpdateGifResults(results)
                lastCompletedQuery = requestedQuery
                isLoading = false
            }
        }
        // Timeout fallback so isLoading never spins indefinitely if Tenor fails silently
        kotlinx.coroutines.delay(8000)
        if (gen == requestGen && isLoading) {
            isLoading = false
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "GIF Search",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Close",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp)
                        .clickable { onDismiss() }
                )
            }
            Spacer(Modifier.height(8.dp))
            WdwOutlinedTextField(
                value = activeSearchQuery,
                onValueChange = { query ->
                    updateSearchQuery(query)
                },
                placeholder = { Text("Search GIFs...", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)) },
                textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    cursorColor = Color(0xFFFF7F33),
                    focusedBorderColor = WdwOrange,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                ),
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            val trimmedQuery = activeSearchQuery.trim()
            if (isLoading) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = Color(0xFFFF7F33),
                        modifier = Modifier.size(24.dp)
                    )
                }
            } else if (!isOnline && trimmedQuery.length >= 2 && activeGifResults.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "You're offline. Reconnect to search GIFs.",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        fontSize = 13.sp
                    )
                }
            } else if (activeGifResults.isEmpty() && trimmedQuery.length >= 2) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No GIFs found", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), fontSize = 13.sp)
                }
            } else {
                // 3-column compact grid
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val cols = 3
                    items(
                        count = (activeGifResults.size + cols - 1) / cols,
                        key = { rowIndex ->
                            "gif_row_${rowIndex}_${activeGifResults.getOrNull(rowIndex * cols)?.first.orEmpty()}"
                        },
                        contentType = { "gif_row" }
                    ) { rowIndex ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (col in 0 until cols) {
                                val idx = rowIndex * cols + col
                                if (idx < activeGifResults.size) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(80.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                                            .clickable {
                                                val (_, fullUrl, title) = activeGifResults[idx]
                                                onGifSelected(fullUrl, title)
                                            }
                                    ) {
                                        val ctx = LocalPlatformContext.current
                                        val gifThumbUrl = activeGifResults[idx].first
                                        val req = remember(gifThumbUrl, ctx) {
                                            wdwImageRequest(ctx, gifThumbUrl, 240, 240, Scale.FILL, "gifGrid240")
                                        }
                                        AsyncImage(
                                            model = req,
                                            contentDescription = activeGifResults[idx].third,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                } else {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@JsFun("""(query, callback) => {
    try {
        if (window.wdwFirebaseBridge && typeof window.wdwFirebaseBridge.searchTenorGifs === 'function') {
            window.wdwFirebaseBridge.searchTenorGifs(query, callback);
        } else {
            callback([]);
        }
    } catch (_) {
        try { callback([]); } catch (__) {}
    }
}""")
private external fun searchGiphyJs(query: String, callback: (JsArray<JsArray<JsString>>) -> Unit)

private fun searchGiphy(query: String, onResults: (List<Triple<String, String, String>>) -> Unit) {
    searchGiphyJs(query) { jsResults ->
        val results = mutableListOf<Triple<String, String, String>>()
        for (i in 0 until jsResults.length) {
            val item = jsResults[i]
            if (item != null && item.length >= 3) {
                val previewUrl = item[0]?.toString() ?: ""
                val fullUrl = item[1]?.toString() ?: ""
                val title = item[2]?.toString() ?: ""
                if (previewUrl.isNotEmpty()) results.add(
                    Triple(
                        previewUrl,
                        fullUrl.ifEmpty { previewUrl },
                        title
                    )
                )
            }
        }
        onResults(results)
    }
}

/**
 * Forward Message Dialog — choose a channel to forward to
 */
@Composable
fun UserProfilePopover(
    userName: String,
    userImage: String,
    isOnline: Boolean,
    userId: String,
    isSelf: Boolean = false,
    isBlocked: Boolean = false,
    isModerationLoading: Boolean = false,
    showConfirmBlock: Boolean = false,
    onShowConfirmBlockChange: ((Boolean) -> Unit)? = null,
    onDismiss: () -> Unit,
    onBlock: () -> Unit = {},
    onUnblock: () -> Unit = {},
    onReportClick: () -> Unit = {}
) {
    // Look up member profile from the members list
    val members = LocalMembers.current
    val member = remember(userName, members) {
        members.filterNotNull().firstOrNull {
            it.name.equals(userName, ignoreCase = true)
        }
    }
    val profileImage = member?.profilePictureUrl?.takeIf { it.isNotEmpty() } ?: userImage

    var localShowConfirmBlock by remember { mutableStateOf(showConfirmBlock) }
    val activeShowConfirmBlock = if (onShowConfirmBlockChange != null) showConfirmBlock else localShowConfirmBlock
    fun setConfirmBlock(next: Boolean) {
        if (onShowConfirmBlockChange != null) onShowConfirmBlockChange(next) else localShowConfirmBlock = next
    }

    // Block confirmation dialog
    if (activeShowConfirmBlock) {
        Dialog(onDismissRequest = { setConfirmBlock(false) }) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.widthIn(max = 280.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        if (isBlocked) "Unblock $userName?" else "Block $userName?",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (isBlocked)
                            "You will see their messages again and they will appear in the member directory."
                        else
                            "Their messages will be hidden and they won't appear in your member directory.",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { setConfirmBlock(false) }
                        ) {
                            Text(
                                "Cancel",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = if (isBlocked) Color(0xFF4ea4e8) else Color(0xFFe54545),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable {
                                setConfirmBlock(false)
                                if (isBlocked) onUnblock() else onBlock()
                                onDismiss()
                            }
                        ) {
                            Text(
                                if (isBlocked) "Unblock" else "Block",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }



    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.widthIn(max = 280.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Avatar
                Box(modifier = Modifier.size(72.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(WdwOrange),
                        contentAlignment = Alignment.Center
                    ) {
                        if (profileImage.isNotEmpty()) {
                            val ctx = LocalPlatformContext.current
                            val req = remember(profileImage, ctx) {
                                wdwImageRequest(ctx, profileImage, 240, 240, Scale.FILL, "avatar240")
                            }
                            AsyncImage(
                                model = req,
                                contentDescription = "$userName avatar",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Text(
                                text = userName.take(1).uppercase(),
                                color = Color.White,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    // Online dot
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .align(Alignment.BottomEnd)
                            .background(MaterialTheme.colorScheme.surface, CircleShape)
                            .padding(2.dp)
                            .background(
                                if (isOnline) Color(0xFF44b700) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                                CircleShape
                            )
                    )
                }
                Spacer(Modifier.height(12.dp))
                // Username
                Text(
                    text = member?.name ?: userName,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                // Role badge
                if (member != null && member.memberType != net.winedownwednesday.web.data.MembershipType.UNKNOWN) {
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        color = when (member.memberType) {
                            net.winedownwednesday.web.data.MembershipType.LEADER -> Color(0xFFFF7F33)
                            net.winedownwednesday.web.data.MembershipType.MEMBER -> Color(0xFF4ea4e8)
                            net.winedownwednesday.web.data.MembershipType.GUEST,
                            net.winedownwednesday.web.data.MembershipType.UNKNOWN -> Color(0xFF666666)
                        },
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = member.memberType.name,
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                // Online status
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                if (isOnline) Color(0xFF44b700) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                                CircleShape
                            )
                    )
                    Text(
                        text = if (isOnline) "Online" else "Offline",
                        color = if (isOnline) Color(0xFF44b700) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                        fontSize = 12.sp
                    )
                }
                // Member profile details
                if (member != null) {
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier.fillMaxWidth().height(1.dp)
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    )
                    Spacer(Modifier.height(8.dp))
                    // Profession & Company
                    if (member.profession.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("\uD83D\uDCBC", fontSize = 12.sp)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (member.company.isNotEmpty())
                                    "${member.profession} at ${member.company}"
                                else member.profession,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    // Interests
                    if (member.interests.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("\u2B50", fontSize = 12.sp)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = member.interests.take(3).joinToString(", "),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    // Favorite wines
                    if (member.favoriteWines.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("\uD83C\uDF77", fontSize = 12.sp)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = member.favoriteWines.take(3).joinToString(", "),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // ─── Moderation actions (not shown for self) ────────────────
                if (!isSelf) {
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier.fillMaxWidth().height(1.dp)
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Block / Unblock
                        val errorColor = MaterialTheme.colorScheme.error
                        val accentColor = wdwAccentColor()
                        Surface(
                            color = if (isModerationLoading || isBlocked) MaterialTheme.colorScheme.surfaceVariant
                                else errorColor.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).clickable(
                                enabled = !isModerationLoading
                            ) { setConfirmBlock(true) }
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 8.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isModerationLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                    )
                                } else {
                                    Icon(
                                        WdwIcons.Block,
                                        contentDescription = if (isBlocked) "Unblock" else "Block",
                                        tint = if (isBlocked) MaterialTheme.colorScheme.onSurface else errorColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (isBlocked) "Unblock" else "Block",
                                    color = if (isModerationLoading) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                        else if (isBlocked) MaterialTheme.colorScheme.onSurface else errorColor,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Surface(
                            color = if (isModerationLoading) MaterialTheme.colorScheme.surfaceVariant
                                else accentColor.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).clickable(
                                enabled = !isModerationLoading
                            ) { onReportClick() }
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 8.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    WdwIcons.Flag,
                                    contentDescription = "Report",
                                    tint = accentColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Report",
                                    color = accentColor,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                // Close button
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDismiss() }
                ) {
                    Text(
                        "Close",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(vertical = 10.dp).fillMaxWidth(),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun ReportUserDialog(
    userName: String,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onSubmit: (reason: String?, category: String) -> Unit,
    selectedCategory: String = "OTHER",
    onCategoryChange: ((String) -> Unit)? = null,
    reason: String = "",
    onReasonChange: ((String) -> Unit)? = null,
) {
    val categories = listOf("SPAM", "HARASSMENT", "INAPPROPRIATE", "OTHER")
    val categoryLabels = listOf("Spam", "Harassment", "Inappropriate Content", "Other")
    var localCategory by rememberSaveable { mutableStateOf(selectedCategory) }
    var localReason by rememberSaveable { mutableStateOf(reason) }
    val activeCategory = if (onCategoryChange != null) selectedCategory else localCategory
    val activeReason = if (onReasonChange != null) reason else localReason
    fun setCategory(next: String) {
        if (onCategoryChange != null) onCategoryChange(next) else localCategory = next
    }
    fun setReason(next: String) {
        if (onReasonChange != null) onReasonChange(next) else localReason = next
    }

    Dialog(onDismissRequest = { if (!isLoading) onDismiss() }) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    "Report $userName",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Select a reason for reporting this user.",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(16.dp))

                // Category chips
                categories.forEachIndexed { index, cat ->
                    val isSelected = activeCategory == cat
                    Surface(
                        color = if (isSelected) WdwOrange.copy(alpha = 0.2f) else
                            MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .clickable(enabled = !isLoading) { setCategory(cat) }
                            .then(
                                if (isSelected) Modifier.border(
                                    1.dp,
                                    Color(0xFFFF7F33),
                                    RoundedCornerShape(
                                        8.dp
                                    )
                                ) else Modifier
                            )
                    ) {
                        Text(
                            text = categoryLabels[index],
                            color = if (isSelected) WdwOrange else
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Optional reason
                Text(
                    "Additional details (optional)",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(4.dp))
                WdwOutlinedTextField(
                    value = activeReason,
                    onValueChange = { setReason(it) },
                    enabled = !isLoading,
                    placeholder = {
                        Text(
                            "Describe the issue...",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                            fontSize = 13.sp
                        )
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedBorderColor = WdwOrange,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        cursorColor = Color(0xFFFF7F33)
                    ),
                    textStyle = TextStyle(fontSize = 13.sp),
                    lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 3),
                )

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = errorMessage,
                        color = Color(0xFFEF5350),
                        fontSize = 12.sp,
                    )
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable(enabled = !isLoading) { onDismiss() }
                    ) {
                        Text(
                            "Cancel",
                            color = MaterialTheme.colorScheme.onSurface.copy(
                                alpha = if (isLoading) 0.4f else 1f
                            ),
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = if (isLoading) Color(0xFFFF7F33).copy(alpha = 0.5f) else Color(0xFFFF7F33),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable(
                            enabled = !isLoading
                        ) {
                            onSubmit(
                                activeReason.takeIf { it.isNotBlank() },
                                activeCategory
                            )
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                            }
                            Text(
                                if (isLoading) "Submitting..." else "Submit Report",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ForwardMessageDialog(
    message: JsChatMessage,
    channels: List<JsChatChannel>,
    onForward: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredChannels = remember(channels, searchQuery) {
        if (searchQuery.isBlank()) channels
        else channels.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.widthIn(max = 360.dp).heightIn(max = 400.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Forward Message",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Spacer(Modifier.height(8.dp))
                // Preview of message being forwarded
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = message.text
                            .take(100) + if (message.text.length > 100) "..." else "",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        maxLines = 2,
                        modifier = Modifier.padding(8.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                TextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search channels...", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)) },
                    textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        cursorColor = Color(0xFFFF7F33),
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    shape = RoundedCornerShape(8.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                val forwardListState = rememberWdwLazyListState()
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(state = forwardListState, cacheWindow = WdwListCacheWindow) {
                        items(
                            items = filteredChannels,
                            key = { it.id },
                            contentType = { "forward_channel" }
                        ) { channel ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onForward(message.text, channel.id) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (channel.image.isNotEmpty()) {
                                    val ctx = LocalPlatformContext.current
                                    val req = remember(channel.image, ctx) {
                                        wdwImageRequest(ctx, channel.image, 128, 128, Scale.FILL, "avatar128")
                                    }
                                    AsyncImage(
                                        model = req,
                                        contentDescription = channel.name,
                                        modifier = Modifier.size(32.dp).clip(
                                            CircleShape
                                        ),
                                        contentScale = ContentScale.Crop
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(
                                    channel.name,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                    VerticalScrollbar(
                        adapter  = rememberScrollbarAdapter(forwardListState),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(end = 2.dp),
                        style    = wdwScrollbarStyle()
                    )
                }
            }
        }
    }
}

// ─── Chat Settings Dialog ────────────────────────────────────────────────────

@Composable
fun ChatSettingsDialog(
    blockedUsers: List<JsStreamUser>,
    isLoading: Boolean = false,
    isLoaded: Boolean = false,
    errorMessage: String? = null,
    isModerationLoading: Boolean = false,
    onRetry: () -> Unit = {},
    onUnblock: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isModerationLoading) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.widthIn(min = 340.dp, max = 480.dp),
        title = {
            Text(
                "Blocked Users",
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
        },
        text = {
            BlockedUsersSection(
                blockedUsers = blockedUsers,
                isLoading = isLoading,
                isLoaded = isLoaded,
                errorMessage = errorMessage,
                isModerationLoading = isModerationLoading,
                onRetry = onRetry,
                onUnblock = onUnblock
            )
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isModerationLoading
            ) {
                Text("Close", color = Color(0xFFFF7F33))
            }
        }
    )
}

@Composable
private fun BlockedUsersSection(
    blockedUsers: List<JsStreamUser>,
    isLoading: Boolean = false,
    isLoaded: Boolean = false,
    errorMessage: String? = null,
    isModerationLoading: Boolean = false,
    onRetry: () -> Unit = {},
    onUnblock: (String) -> Unit
) {
    if ((isLoading || (!isLoaded && errorMessage == null)) && blockedUsers.isEmpty()) {
        ShimmerHost {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                repeat(2) {
                    PasskeyRowSkeleton()
                }
            }
        }
    } else if (errorMessage != null && blockedUsers.isEmpty()) {
        OfflineOrErrorState(
            title = "Couldn't load blocked users",
            subtitle = errorMessage,
            onRetry = onRetry,
            modifier = Modifier.padding(vertical = 4.dp),
        )
    } else if (isLoaded && errorMessage == null && blockedUsers.isEmpty()) {
        Text(
            "You haven't blocked anyone.",
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = Modifier.padding(vertical = 16.dp)
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 350.dp)
                .verticalScroll(rememberScrollState())
        ) {
            blockedUsers.forEach { user ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF7F33)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (user.image.isNotEmpty()) {
                            val ctx = LocalPlatformContext.current
                            val req = remember(user.image, ctx) {
                                wdwImageRequest(ctx, user.image, 128, 128, Scale.FILL, "avatar128")
                            }
                            AsyncImage(
                                model = req,
                                contentDescription = "${user.name} avatar",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Text(
                                text = user.name.take(1).uppercase(),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        user.name,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { onUnblock(user.id) },
                        enabled = !isModerationLoading,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (isModerationLoading)
                                Color(0xFFFF7F33).copy(alpha = 0.5f)
                            else Color(0xFFFF7F33)
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (isModerationLoading) Color(0xFFFF7F33).copy(alpha = 0.4f)
                            else Color(0xFFFF7F33)
                        ),
                        contentPadding = PaddingValues(
                            horizontal = 12.dp, vertical = 4.dp
                        )
                    ) {
                        if (isModerationLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFFFF7F33)
                            )
                        } else {
                            Text("Unblock", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
