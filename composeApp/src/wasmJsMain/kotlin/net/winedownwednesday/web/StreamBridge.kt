package net.winedownwednesday.web

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.js.Promise

@JsFun(
    """() => typeof window !== "undefined" && typeof window.wdwStreamBridge !== "undefined" && window.wdwStreamBridge !== null"""
)
external fun isStreamBridgeReady(): Boolean

@JsFun(
    """() => typeof window !== "undefined" && Boolean(window.wdwStreamBridge && window.wdwStreamBridge.initialized === true && window.wdwStreamBridge.client)"""
)
external fun isStreamBridgeConnected(): Boolean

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
        return window.__wdwLoadBridge("stream");
    }
    return null;
}"""
)
private external fun jsLoadStreamBridgePromise(): Promise<JsAny?>?

suspend fun awaitStreamBridgeReady(timeoutMs: Int = 5000): Boolean {
    if (isStreamBridgeReady()) return true
    val loadPromise = try {
        jsLoadStreamBridgePromise()
    } catch (_: Throwable) {
        null
    }
    if (loadPromise != null) {
        return try {
            withTimeoutOrNull(timeoutMs.toLong()) {
                loadPromise.await<JsAny?>()
            }
            isStreamBridgeReady()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            isStreamBridgeReady()
        }
    }
    var elapsed = 0
    while (elapsed < timeoutMs) {
        delay(25)
        elapsed += 25
        if (isStreamBridgeReady()) return true
    }
    return isStreamBridgeReady()
}

@JsFun("(executor) => new Promise((resolve, reject) => executor(resolve, (msg) => reject(new Error(String(msg || 'Stream token refresh failed')))))")
internal external fun jsCreateTokenPromise(
    executor: (resolve: (JsString) -> Unit, reject: (JsString) -> Unit) -> Unit
): Promise<JsString>

@JsName("wdwStreamBridge")
external object StreamBridge {
    fun connectUser(apiKey: String, userToken: String, userId: String): Promise<JsAny?>
    fun connectUser(
        apiKey: String,
        userToken: String,
        userId: String,
        tokenProvider: (() -> Promise<JsString>)?
    ): Promise<JsAny?>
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
    fun editMessage(channelId: String, messageId: String, newText: String): Promise<JsBoolean>
    fun isAdmin(): Boolean
    fun addReaction(channelId: String, messageId: String, reactionType: String): Promise<JsBoolean>
    fun removeReaction(channelId: String, messageId: String, reactionType: String): Promise<JsBoolean>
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
