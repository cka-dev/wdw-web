package net.winedownwednesday.web.composables.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.size.Scale
import net.winedownwednesday.web.JsChannelMember
import net.winedownwednesday.web.JsChatMessage
import net.winedownwednesday.web.composables.LocalIsDarkTheme
import net.winedownwednesday.web.composables.WdwModalCloseButton
import net.winedownwednesday.web.composables.WdwModalDialog
import net.winedownwednesday.web.composables.WdwOrangeButton
import net.winedownwednesday.web.composables.WdwOverlayEscapeHandler
import net.winedownwednesday.web.composables.wdwAccentColor
import net.winedownwednesday.web.composables.wdwImageRequest

private val OnlineGreenDark = Color(0xFF44B700)
private val OnlineGreenLight = Color(0xFF1E7E34)

/**
 * Upgraded 3-Tab Channel Info Modal matching Android & iOS parity:
 * - Header: Channel name, human online count (excluding `vino-bot`), Mute / Unmute toggle pill
 * - Tab 0: Members (online-first sort, green dot + "Online" subtitle, staged profile open)
 * - Tab 1: Shared Media (3-column 1:1 newest-first grid opening Multi-Photo Lightbox)
 * - Tab 2: Pinned Messages (`pinned_at` desc, 1-tap Jump-to-Message)
 */
@Composable
fun WdwChannelInfoModal(
    channelName: String,
    isMuted: Boolean,
    isMuteUpdating: Boolean,
    members: List<JsChannelMember>,
    sharedMedia: List<LightboxPhotoItem>,
    pinnedMessages: List<JsChatMessage>,
    initialTab: Int = 0,
    formatTimestamp: (String) -> String,
    onToggleMute: () -> Unit,
    onMemberClick: (JsChannelMember) -> Unit,
    onMediaClick: (List<LightboxPhotoItem>, Int) -> Unit,
    onPinnedMessageClick: (JsChatMessage) -> Unit,
    onDismiss: () -> Unit,
) {
    WdwOverlayEscapeHandler(enabled = true, priority = 30, onDismiss = onDismiss)

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }

    val isDark = LocalIsDarkTheme.current
    val accent = wdwAccentColor(isDark)
    val onlineGreen = if (isDark) OnlineGreenDark else OnlineGreenLight
    val errorColor = MaterialTheme.colorScheme.error

    // Exclude vino-bot from human member & online counts; sort online humans first, then alphabetical
    val sortedMembers = remember(members) {
        members.sortedWith(
            compareByDescending<JsChannelMember> { it.online && it.userId != "vino-bot" }
                .thenBy { it.userId == "vino-bot" }
                .thenBy { it.userName.lowercase() }
        )
    }
    val humanMemberCount = remember(members) {
        members.count { it.userId != "vino-bot" }
    }
    val displayMemberCount = if (humanMemberCount > 0) humanMemberCount else members.size
    val humanOnlineCount = remember(members) {
        members.count { it.online && it.userId != "vino-bot" }
    }
    val mediaRows = remember(sharedMedia) { sharedMedia.chunked(3) }

    WdwModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 520.dp,
        maxHeightFraction = 0.84f,
        showCrest = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = channelName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = buildString {
                            append("$displayMemberCount ${if (displayMemberCount == 1) "member" else "members"}")
                            if (humanOnlineCount > 0) append(" \u00B7 $humanOnlineCount online")
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }

                // Mute / Unmute toggle pill
                Surface(
                    color = if (isMuted) errorColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isMuted) errorColor.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .semantics {
                            role = Role.Button
                            contentDescription = if (isMuted) "Unmute channel notifications" else "Mute channel notifications"
                        }
                        .clickable(enabled = !isMuteUpdating, onClick = onToggleMute),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = null,
                            tint = if (isMuted) errorColor else accent,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (isMuted) "Muted" else "Mute",
                            color = if (isMuted) errorColor else MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))
                WdwModalCloseButton(onClick = onDismiss, contentDescription = "Close channel info")
            }

            Spacer(Modifier.height(14.dp))

            // 3-Tab Segmented Bar
            val tabs = listOf(
                "Members ($displayMemberCount)",
                "Media (${sharedMedia.size})",
                "Pinned (${pinnedMessages.size})",
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                tabs.forEachIndexed { idx, label ->
                    val active = selectedTab == idx
                    Surface(
                        color = if (active) WdwOrangeButton else Color.Transparent,
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .semantics {
                                role = Role.Button
                                contentDescription = label
                            }
                            .clickable { selectedTab = idx },
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Spacer(Modifier.height(8.dp))

            when (selectedTab) {
                0 -> {
                    if (sortedMembers.isEmpty()) {
                        EmptyInfoState("No members found")
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(sortedMembers, key = { "info_member_${it.userId}" }) { member ->
                                val isBot = member.userId == "vino-bot"
                                val safeMemberImg = remember(member.userImage) {
                                    sanitizeChatHttpsUrl(member.userImage)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .then(
                                            if (!isBot) {
                                                Modifier
                                                    .semantics {
                                                        role = Role.Button
                                                        contentDescription = "View profile for ${member.userName}"
                                                    }
                                                    .clickable {
                                                        // Stage modal transition: caller closes Channel Info before opening profile
                                                        onMemberClick(member)
                                                    }
                                            } else Modifier
                                        )
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(modifier = Modifier.size(36.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(CircleShape)
                                                .background(if (isBot) Color(0xFF6C5CE7) else WdwOrangeButton),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (safeMemberImg.isNotEmpty()) {
                                                val ctx = LocalPlatformContext.current
                                                val req = remember(safeMemberImg, ctx) {
                                                    wdwImageRequest(ctx, safeMemberImg, 128, 128, Scale.FILL, "avatar128")
                                                }
                                                AsyncImage(
                                                    model = req,
                                                    contentDescription = member.userName,
                                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                                    contentScale = ContentScale.Crop,
                                                )
                                            } else {
                                                Text(
                                                    text = member.userName.take(1).uppercase(),
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp,
                                                )
                                            }
                                        }
                                        if (member.online && !isBot) {
                                            Box(
                                                modifier = Modifier
                                                    .size(11.dp)
                                                    .align(Alignment.BottomEnd)
                                                    .background(MaterialTheme.colorScheme.surface, CircleShape)
                                                    .padding(1.5.dp)
                                                    .background(onlineGreen, CircleShape)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isBot) "Vino" else member.userName,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = when {
                                                isBot -> "AI Sommelier"
                                                member.online -> "Online"
                                                else -> "Offline"
                                            },
                                            color = if (member.online && !isBot) onlineGreen
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 11.sp,
                                        )
                                    }
                                    if (member.role == "owner" || member.role == "admin") {
                                        Surface(
                                            color = accent.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(6.dp),
                                        ) {
                                            Text(
                                                text = member.role,
                                                color = accent,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (sharedMedia.isEmpty()) {
                        EmptyInfoState("No shared photos or GIFs in this conversation yet")
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            itemsIndexed(
                                items = mediaRows,
                                key = { rowIdx, _ -> "info_media_row_$rowIdx" },
                            ) { rowIdx, rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    rowItems.forEachIndexed { colIdx, item ->
                                        val globalIdx = rowIdx * 3 + colIdx
                                        val ctx = LocalPlatformContext.current
                                        val thumb = item.thumbUrl.ifEmpty { item.url }
                                        val req = remember(thumb, ctx) {
                                            wdwImageRequest(ctx, thumb, 320, 320, Scale.FILL, "sharedGrid320")
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                                .semantics {
                                                    role = Role.Button
                                                    contentDescription = if (item.isGif) "Open shared GIF ${globalIdx + 1}" else "Open shared photo ${globalIdx + 1}"
                                                }
                                                .clickable {
                                                    onMediaClick(sharedMedia, globalIdx)
                                                },
                                        ) {
                                            AsyncImage(
                                                model = req,
                                                contentDescription = "Shared photo ${globalIdx + 1}",
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop,
                                            )
                                            if (item.isGif) {
                                                Surface(
                                                    color = Color.Black.copy(alpha = 0.7f),
                                                    shape = RoundedCornerShape(4.dp),
                                                    modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
                                                ) {
                                                    Text(
                                                        "GIF",
                                                        color = Color.White,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    repeat(3 - rowItems.size) {
                                        Spacer(Modifier.weight(1f).aspectRatio(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    if (pinnedMessages.isEmpty()) {
                        EmptyInfoState("No pinned messages in this conversation")
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(pinnedMessages, key = { "info_pinned_${it.id}" }) { msg ->
                                val preview = remember(msg.id, msg.text, msg.attachments, msg.poll) {
                                    msg.text.takeIf { it.isNotBlank() } ?: buildPinnedFallbackPreview(msg)
                                }
                                val formattedTime = remember(msg.createdAt) {
                                    formatTimestamp(msg.createdAt)
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = "Jump to pinned message by ${msg.userName}"
                                        }
                                        .clickable { onPinnedMessageClick(msg) },
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "\uD83D\uDCCC ${msg.userName}",
                                                color = accent,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp),
                                            )
                                            Text(
                                                text = formattedTime,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = preview,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 13.sp,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "Jump to message \u2192",
                                            color = accent,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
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
}

private fun buildPinnedFallbackPreview(msg: JsChatMessage): String {
    val pollJson = msg.poll.orEmpty()
    if (pollJson.isNotBlank()) {
        val poll = parseChatPollJson(pollJson)
        if (poll != null) return "\uD83D\uDCCA Poll: ${poll.name}"
    }
    val atts = parseChatAttachments(msg.attachments)
    atts.firstOrNull { it.sharedWine != null }?.sharedWine?.let { return "\uD83C\uDF77 ${it.name}" }
    atts.firstOrNull { it.sharedEvent != null }?.sharedEvent?.let { return "\uD83D\uDCC5 ${it.name}" }
    atts.firstOrNull { it.voiceNote != null }?.let { return "\uD83C\uDFA4 Voice note" }
    if (atts.any { it.isPhotoOrGif }) return "\uD83D\uDCF7 Photo"
    atts.firstOrNull { it.type == "file" }?.let { return "\uD83D\uDCCE ${it.title.ifEmpty { "File" }}" }
    return "Pinned message"
}

@Composable
private fun EmptyInfoState(message: String) {
    Box(
        modifier = Modifier.fillMaxWidth().height(160.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
        )
    }
}

/**
 * Sticky slim live Pinned Message Banner beneath the chat header.
 * Clicking the snippet jumps directly to that message; clicking `"N pinned"` opens Channel Info on Tab 2.
 */
@Composable
fun WdwPinnedMessageBanner(
    pinnedMessages: List<JsChatMessage>,
    onJumpToPinned: (JsChatMessage) -> Unit,
    onOpenPinnedTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latest = pinnedMessages.firstOrNull() ?: return
    val accent = wdwAccentColor()
    val preview = remember(latest.id, latest.text, latest.attachments, latest.poll) {
        latest.text.takeIf { it.isNotBlank() } ?: buildPinnedFallbackPreview(latest)
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(26.dp)
                        .background(accent, RoundedCornerShape(1.5.dp))
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            role = Role.Button
                            contentDescription = "Jump to pinned message by ${latest.userName}"
                        }
                        .clickable { onJumpToPinned(latest) },
                ) {
                    Text(
                        text = "\uD83D\uDCCC Pinned \u00B7 ${latest.userName}",
                        color = accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = preview,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    color = accent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .semantics {
                            role = Role.Button
                            contentDescription = "View all ${pinnedMessages.size} pinned messages"
                        }
                        .clickable(onClick = onOpenPinnedTab),
                ) {
                    Text(
                        text = "${pinnedMessages.size} pinned",
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        }
    }
}

/**
 * Tiny overlapping circular read-receipt avatar stack (max 3 + "+N") shown beneath the
 * latest own message whose timestamp is covered by other members' `lastReadIso`.
 */
@Composable
fun WdwReadReceiptAvatarStack(
    readers: List<ChannelReadState>,
    modifier: Modifier = Modifier,
) {
    if (readers.isEmpty()) return
    val visible = readers.take(3)
    val extra = readers.size - visible.size
    val stackWidth = ((visible.size - 1) * 11 + 16).dp

    Row(
        modifier = modifier.padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.width(stackWidth).height(16.dp)) {
            visible.forEachIndexed { idx, reader ->
                val ctx = LocalPlatformContext.current
                val safeImg = remember(reader.userImage) { sanitizeChatHttpsUrl(reader.userImage) }
                Box(
                    modifier = Modifier
                        .offset(x = (idx * 11).dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(WdwOrangeButton)
                        .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (safeImg.isNotEmpty()) {
                        val req = remember(safeImg, ctx) {
                            wdwImageRequest(ctx, safeImg, 64, 64, Scale.FILL, "rr64")
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = "Seen by ${reader.userName}",
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Text(
                            text = reader.userName.take(1).uppercase(),
                            color = Color.White,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
        if (extra > 0) {
            Spacer(Modifier.width(4.dp))
            Text(
                text = "+$extra",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/**
 * Unread boundary divider (`— N New Messages —`) derived from `channel.state.read`
 * before `markRead()` runs.
 */
@Composable
fun WdwUnreadDivider(
    unreadCount: Int,
    modifier: Modifier = Modifier,
) {
    val accent = wdwAccentColor()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = accent.copy(alpha = 0.55f),
        )
        Surface(
            color = accent.copy(alpha = 0.16f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        ) {
            Text(
                text = if (unreadCount > 0) {
                    "$unreadCount New ${if (unreadCount == 1) "Message" else "Messages"}"
                } else "New Messages",
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = accent.copy(alpha = 0.55f),
        )
    }
}
