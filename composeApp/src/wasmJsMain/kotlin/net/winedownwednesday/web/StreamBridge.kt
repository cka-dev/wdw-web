package net.winedownwednesday.web

import kotlinx.coroutines.delay
import kotlin.js.Promise

@JsFun(
    """() => typeof window !== "undefined" && typeof window.wdwStreamBridge !== "undefined" && window.wdwStreamBridge !== null"""
)
external fun isStreamBridgeReady(): Boolean

@JsFun(
    """(enabled) => {
    if (typeof window === "undefined") return;
    window.__wdwMentionAllEnabled = Boolean(enabled);
    if (window.wdwStreamBridge) {
        window.wdwStreamBridge.mentionAllEnabled = Boolean(enabled);
    }
}"""
)
external fun setStreamMentionAllEnabled(enabled: Boolean)

@JsFun(
    """() => {
    if (typeof window !== "undefined" && typeof window.__wdwLoadBridge === "function") {
        window.__wdwLoadBridge("stream");
    }
}"""
)
private external fun jsTriggerStreamBridgeLoad()

suspend fun awaitStreamBridgeReady(timeoutMs: Int = 5000): Boolean {
    if (isStreamBridgeReady()) return true
    jsTriggerStreamBridgeLoad()
    var elapsed = 0
    while (elapsed < timeoutMs) {
        delay(25)
        elapsed += 25
        if (isStreamBridgeReady()) return true
    }
    return isStreamBridgeReady()
}

@JsFun(
    """(onDragChange, onFileDrop) => {
    if (typeof window === "undefined") return;
    if (window.__wdwPendingDragDropListener) {
        document.removeEventListener("DOMContentLoaded", window.__wdwPendingDragDropListener);
        window.__wdwPendingDragDropListener = null;
    }
    if (typeof window.setupDragDrop === "function") {
        window.setupDragDrop(onDragChange, onFileDrop);
    } else if (typeof window.__wdwLoadBridge === "function") {
        const token = {};
        window.__wdwPendingDragDropToken = token;
        window.__wdwLoadBridge("stream").then(() => {
            if (window.__wdwPendingDragDropToken === token && typeof window.setupDragDrop === "function") {
                window.__wdwPendingDragDropToken = null;
                window.setupDragDrop(onDragChange, onFileDrop);
            }
        });
    } else {
        const listener = () => {
            window.__wdwPendingDragDropListener = null;
            if (typeof window.setupDragDrop === "function") {
                window.setupDragDrop(onDragChange, onFileDrop);
            }
        };
        window.__wdwPendingDragDropListener = listener;
        document.addEventListener("DOMContentLoaded", listener, { once: true });
    }
}"""
)
external fun setupDragDropSafe(
    onDragChange: (Boolean) -> Unit,
    onFileDrop: (org.w3c.files.File) -> Unit,
)

@JsFun(
    """() => {
    if (typeof window === "undefined") return;
    window.__wdwPendingDragDropToken = null;
    if (window.__wdwPendingDragDropListener) {
        document.removeEventListener("DOMContentLoaded", window.__wdwPendingDragDropListener);
        window.__wdwPendingDragDropListener = null;
    }
    if (typeof window.clearDragDropCallbacks === "function") {
        window.clearDragDropCallbacks();
    }
}"""
)
external fun clearDragDropCallbacksSafe()

@JsName("wdwStreamBridge")
external object StreamBridge {
    fun connectUser(apiKey: String, userToken: String, userId: String): Promise<JsAny?>
    fun queryChannels(): Promise<JsArray<JsChatChannel>>
    fun getMessages(channelId: String): Promise<JsArray<JsChatMessage>>
    fun getMessages(channelId: String, forceRefresh: Boolean): Promise<JsArray<JsChatMessage>>
    fun sendMessage(channelId: String, text: String): Promise<JsChatMessage?>
    fun sendReply(
        channelId: String,
        parentMessageId: String,
        text: String
    ): Promise<JsChatMessage?>
    fun getThreadReplies(
        channelId: String,
        parentMessageId: String
    ): Promise<JsArray<JsChatMessage>>
    fun deleteMessage(messageId: String): Promise<JsBoolean>
    fun editMessage(messageId: String, newText: String): Promise<JsBoolean>
    fun isAdmin(): Boolean
    fun addReaction(messageId: String, reactionType: String): Promise<JsBoolean>
    fun removeReaction(messageId: String, reactionType: String): Promise<JsBoolean>
    fun startTyping(channelId: String): Promise<JsBoolean>
    fun stopTyping(channelId: String): Promise<JsBoolean>
    fun markRead(channelId: String): Promise<JsBoolean>
    fun sendImageMessage(
        channelId: String,
        text: String,
        file: org.w3c.files.File,
        parentId: String?
    ): Promise<JsChatMessage?>
    fun sendFileMessage(
        channelId: String,
        text: String,
        file: org.w3c.files.File,
        parentId: String?
    ): Promise<JsChatMessage?>
    fun onMessageNew(callback: (JsChatEvent) -> Unit)
    fun searchUsers(query: String): Promise<JsArray<JsStreamUser>>
    fun queryUsersByIds(userIdsCsv: String): Promise<JsArray<JsStreamUser>>
    fun queryAllUsers(): Promise<JsArray<JsStreamUser>>
    fun createDirectChannel(otherUserId: String): Promise<JsChatChannel?>
    fun joinCommunityChannel(): Promise<JsChatChannel?>
    fun flagMessage(messageId: String): Promise<JsBoolean>
    fun pinMessage(messageId: String): Promise<JsBoolean>
    fun unpinMessage(messageId: String): Promise<JsBoolean>
    fun getPinnedMessages(channelId: String): Promise<JsArray<JsChatMessage>>
    fun sendGiphyMessage(
        channelId: String,
        gifUrl: String,
        gifTitle: String,
        parentId: String?
    ): Promise<JsChatMessage?>
    fun getChannelMembers(channelId: String): Promise<JsArray<JsChannelMember>>
    fun getChannelMembers(channelId: String, forceRefresh: Boolean): Promise<JsArray<JsChannelMember>>
    fun addDevice(token: String, pushProvider: String): Promise<JsBoolean>
    fun removeDevice(token: String): Promise<JsBoolean>
    fun truncateChannel(channelId: String): Promise<JsBoolean>
    fun hideChannel(channelId: String): Promise<JsBoolean>
    fun disconnectUser(): Promise<JsAny?>

    /** Controls whether @all expansion is active in _extractMentions. */
    var mentionAllEnabled: Boolean
}

external interface JsChatEvent : JsAny {
    val type: String
    val userId: String
    val userName: String
    val channelId: String
    val parentId: String?  // present when the message is a thread reply
}

external interface JsStreamUser : JsAny {
    val id: String
    val name: String
    val image: String
}

external interface JsChatChannel : JsAny {
    val id: String
    val cid: String
    val name: String
    val image: String
    val lastMessage: String
    val lastMessageUserId: String
    val unreadCount: Int
    val isDirectMessage: Boolean
    val otherUserOnline: Boolean
    val otherUserId: String
}

external interface JsChatMessage : JsAny {
    val id: String
    val text: String
    val userId: String
    val userName: String
    val userImage: String
    val createdAt: String
    val parentId: String
    val replyCount: Int
    val quotedText: String
    val quotedUserName: String
    val reactions: String  // JSON string: { "like": { "count": 2, "own": true } }
    val attachments: String // JSON string of attachments array
    val isDeleted: Boolean
    val readStatus: String // "sent", "delivered", "read"
    val isMentioned: Boolean
    val userOnline: Boolean
    val pinned: Boolean
}

external interface JsChannelMember : JsAny {
    val userId: String
    val userName: String
    val userImage: String
    val role: String
    val online: Boolean
    val lastActive: String
}

// Drag & drop file helpers (idempotent callback-driven API)
@JsName("setupDragDrop")
external fun setupDragDrop(
    onDragChange: (Boolean) -> Unit,
    onFileDrop: (org.w3c.files.File) -> Unit
)

@JsName("clearDragDropCallbacks")
external fun clearDragDropCallbacks()

@JsName("isDraggingOver")
external fun isDraggingOver(): JsBoolean

@JsName("getDroppedFile")
external fun getDroppedFile(): org.w3c.files.File?
