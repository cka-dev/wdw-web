package net.winedownwednesday.web.composables.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.size.Scale
import net.winedownwednesday.web.JsChatChannel
import net.winedownwednesday.web.composables.LocalIsDarkTheme
import net.winedownwednesday.web.composables.WdwModalCloseButton
import net.winedownwednesday.web.composables.WdwModalDialog
import net.winedownwednesday.web.composables.WdwOrangeButton
import net.winedownwednesday.web.composables.WdwOverlayEscapeHandler
import net.winedownwednesday.web.composables.wdwAccentColor
import net.winedownwednesday.web.composables.wdwImageRequest

/**
 * Quick Channel Switcher modal (`⌘K` / `Ctrl+K`).
 * Filters active channels and unblocked DMs (strictly excluding blocked DMs),
 * supports `↑` / `↓` / `Enter` keyboard selection, and displays a clean empty state.
 */
@Composable
fun WdwQuickSwitcherModal(
    channels: List<JsChatChannel>,
    blockedUserIds: List<String>,
    selectedChannelId: String?,
    onSelectChannel: (String) -> Unit,
    onOpenVinoDm: () -> Unit,
    onDismiss: () -> Unit,
) {
    WdwOverlayEscapeHandler(enabled = true, priority = 35, onDismiss = onDismiss)

    val isDark = LocalIsDarkTheme.current
    val accent = wdwAccentColor(isDark)
    val onlineGreen = if (isDark) Color(0xFF44B700) else Color(0xFF1E7E34)

    val searchState = rememberTextFieldState()
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    val query = searchState.text.toString().trim()
    val filtered = remember(channels, blockedUserIds, query) {
        val visible = channels.filter { ch ->
            !(ch.isDirectMessage && ch.otherUserId in blockedUserIds)
        }
        if (query.isEmpty()) visible
        else visible.filter { ch ->
            ch.name.contains(query, ignoreCase = true) ||
                ch.lastMessage.contains(query, ignoreCase = true)
        }
    }
    val showVinoShortcut = remember(query, filtered) {
        (query.isEmpty() || "vino".contains(query, ignoreCase = true)) &&
            filtered.none { it.isDirectMessage && it.otherUserId == "vino-bot" }
    }

    val totalCount = (if (showVinoShortcut) 1 else 0) + filtered.size
    var highlightedIdx by remember(totalCount, query) { mutableIntStateOf(0) }

    LaunchedEffect(highlightedIdx, totalCount) {
        if (totalCount > 0 && highlightedIdx in 0 until totalCount) {
            listState.animateScrollToItem(highlightedIdx)
        }
    }

    WdwModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 460.dp,
        maxHeightFraction = 0.78f,
        showCrest = true,
    ) {
        LaunchedEffect(Unit) {
            withFrameNanos {}
            try {
                focusRequester.requestFocus()
            } catch (_: Throwable) {
                // Focus target may not be attached yet
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (ev.key) {
                        Key.DirectionDown -> {
                            if (totalCount > 0) {
                                highlightedIdx = (highlightedIdx + 1) % totalCount
                            }
                            true
                        }
                        Key.DirectionUp -> {
                            if (totalCount > 0) {
                                highlightedIdx = if (highlightedIdx > 0) highlightedIdx - 1 else totalCount - 1
                            }
                            true
                        }
                        Key.Escape -> {
                            onDismiss()
                            true
                        }
                        Key.Enter -> {
                            if (showVinoShortcut && highlightedIdx == 0) {
                                onOpenVinoDm()
                                onDismiss()
                                true
                            } else {
                                val chIdx = highlightedIdx - (if (showVinoShortcut) 1 else 0)
                                val target = filtered.getOrNull(chIdx)
                                if (target != null) {
                                    onSelectChannel(target.id)
                                    onDismiss()
                                    true
                                } else false
                            }
                        }
                        else -> false
                    }
                },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Quick Switcher",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                WdwModalCloseButton(onClick = onDismiss, contentDescription = "Close quick switcher")
            }

            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        try {
                            focusRequester.requestFocus()
                        } catch (_: Throwable) {
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    state = searchState,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp),
                    cursorBrush = SolidColor(accent),
                    decorator = { innerTextField ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = "Jump to channel or direct message...",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            innerTextField()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .semantics { contentDescription = "Search channels and direct messages" },
                )
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Spacer(Modifier.height(8.dp))

            if (totalCount == 0) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (query.isEmpty()) "No conversations available" else "No channels matching \"${query.take(60)}\"",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (showVinoShortcut) {
                        item(key = "qs_vino") {
                            val isVinoHighlighted = highlightedIdx == 0
                            Surface(
                                color = if (isVinoHighlighted) accent.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(10.dp),
                                border = if (isVinoHighlighted) BorderStroke(1.dp, accent.copy(alpha = 0.5f)) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Open Vino AI Sommelier direct message"
                                    }
                                    .clickable {
                                        onOpenVinoDm()
                                        onDismiss()
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text("\uD83E\uDD16", fontSize = 20.sp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Vino",
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                        )
                                        Text(
                                            "AI Sommelier",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 11.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    itemsIndexed(filtered, key = { _, ch -> "qs_${ch.id}" }) { idx, ch ->
                        val itemIndex = idx + (if (showVinoShortcut) 1 else 0)
                        val isHighlighted = itemIndex == highlightedIdx
                        val isCurrent = ch.id == selectedChannelId
                        val safeChImg = remember(ch.image) { sanitizeChatHttpsUrl(ch.image) }
                        Surface(
                            color = when {
                                isHighlighted -> accent.copy(alpha = 0.16f)
                                isCurrent -> MaterialTheme.colorScheme.surfaceVariant
                                else -> Color.Transparent
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = if (isHighlighted) BorderStroke(1.dp, accent.copy(alpha = 0.5f)) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Switch to ${ch.name}"
                                }
                                .clickable {
                                    onSelectChannel(ch.id)
                                    onDismiss()
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(modifier = Modifier.size(32.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .background(WdwOrangeButton),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (safeChImg.isNotEmpty()) {
                                            val ctx = LocalPlatformContext.current
                                            val req = remember(safeChImg, ctx) {
                                                wdwImageRequest(ctx, safeChImg, 96, 96, Scale.FILL, "qs96")
                                            }
                                            AsyncImage(
                                                model = req,
                                                contentDescription = ch.name,
                                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                                contentScale = ContentScale.Crop,
                                            )
                                        } else {
                                            Text(
                                                text = ch.name.take(1).uppercase(),
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                            )
                                        }
                                    }
                                    if (ch.isDirectMessage && ch.otherUserOnline) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .align(Alignment.BottomEnd)
                                                .background(MaterialTheme.colorScheme.surface, CircleShape)
                                                .padding(1.5.dp)
                                                .background(onlineGreen, CircleShape)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = ch.name,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (ch.muted == true) {
                                            Spacer(Modifier.width(5.dp))
                                            Text("\uD83D\uDD15", fontSize = 11.sp)
                                        }
                                    }
                                    if (ch.lastMessage.isNotBlank()) {
                                        Text(
                                            text = ch.lastMessage,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                if (ch.unreadCount > 0) {
                                    Badge(containerColor = WdwOrangeButton) {
                                        Text(ch.unreadCount.toString(), color = Color.White, fontSize = 10.sp)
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
