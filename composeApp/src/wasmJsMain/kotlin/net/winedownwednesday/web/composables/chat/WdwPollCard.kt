package net.winedownwednesday.web.composables.chat

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.winedownwednesday.web.composables.LocalIsDarkTheme
import net.winedownwednesday.web.composables.WdwOrange
import net.winedownwednesday.web.composables.wdwAccentColor
import kotlin.math.roundToInt

/**
 * Interactive Native Stream Live Poll card rendered inside main timeline AND `ThreadPanel`.
 *
 * Honors all mobile parity rules:
 * - Authoritative `poll.ownVotes` for vote selection and `max_votes_allowed` enforcement.
 * - Respects `canVote` (`cast-poll-vote` capability) and `poll.isClosed`.
 * - Disables unselected options once `maxVotesAllowed` is reached while keeping own votes clickable to unvote.
 * - Supports user-suggested options (`allowUserSuggestedOptions`), poll comments (`allowAnswers`), and creator Close Poll.
 */
@Composable
fun WdwPollCard(
    messageId: String,
    poll: ChatPollData,
    currentUserId: String?,
    canVote: Boolean,
    isBusy: Boolean = false,
    onToggleVote: (messageId: String, poll: ChatPollData, optionId: String) -> Unit,
    onAddOption: (pollId: String, text: String) -> Unit,
    onAddAnswer: (messageId: String, pollId: String, answerText: String) -> Unit,
    onClosePoll: (pollId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    val accent = wdwAccentColor(isDark)
    val cardBg = if (isDark) Color(0xFF1F1618) else Color(0xFFFAF6EF)
    val borderColor = if (isDark) WdwOrange.copy(alpha = 0.35f) else Color(0xFFD6C8B4)
    val optionTrackBg = if (isDark) Color(0xFF2B2023) else Color(0xFFF0E8DC)

    // Sum option votes directly (poll.voteCount can include text answers when 0 option votes exist)
    val totalOptionVotes = remember(poll.voteCountsByOption) {
        poll.voteCountsByOption.values.sum().coerceAtLeast(0)
    }
    val reachedMax = poll.hasReachedMaxVotes()
    val isCreator = !currentUserId.isNullOrBlank() && poll.createdById == currentUserId

    var showAddOption by remember(poll.id) { mutableStateOf(false) }
    var showAddAnswer by remember(poll.id) { mutableStateOf(false) }
    var showAnswersList by remember(poll.id) { mutableStateOf(false) }
    var confirmClosePoll by remember(poll.id) { mutableStateOf(false) }
    val newOptionState = key(poll.id) { rememberTextFieldState() }
    val newAnswerState = key(poll.id) { rememberTextFieldState() }

    val ruleSummary = remember(poll) {
        buildList {
            if (poll.isClosed) add("Poll closed")
            else if (poll.enforceUniqueVote) add("Select one")
            else if (poll.maxVotesAllowed != null) add("Select up to ${poll.maxVotesAllowed}")
            else add("Select one or more")
            if (poll.isAnonymous) add("Anonymous")
        }.joinToString(" \u00B7 ")
    }

    Surface(
        color = cardBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.widthIn(min = 240.dp, max = 320.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header badge + question
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("\uD83D\uDCCA", fontSize = 14.sp)
                Text(
                    text = if (poll.isClosed) "CLOSED POLL" else "LIVE POLL",
                    color = if (poll.isClosed) MaterialTheme.colorScheme.onSurfaceVariant else accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "$totalOptionVotes ${if (totalOptionVotes == 1) "vote" else "votes"}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp,
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = poll.name,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = ruleSummary,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 2.dp),
            )

            Spacer(Modifier.height(10.dp))

            // Options with animated percentage bars (keyed by option.id)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                poll.options.forEach { option ->
                    key(option.id) {
                    val count = poll.voteCountsByOption[option.id] ?: 0
                    val isSelected = poll.ownVoteForOption(option.id) != null
                    val fraction = if (totalOptionVotes > 0) {
                        (count.toFloat() / totalOptionVotes.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val animatedFraction by animateFloatAsState(
                        targetValue = fraction,
                        animationSpec = tween(durationMillis = 280),
                    )
                    val pct = (fraction * 100f).roundToInt()
                    val clickableOption = !poll.isClosed && canVote && !isBusy && (isSelected || !reachedMax)

                    val optBorder = if (isSelected) {
                        BorderStroke(1.5.dp, accent)
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }

                    Surface(
                        color = optionTrackBg,
                        shape = RoundedCornerShape(10.dp),
                        border = optBorder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .semantics {
                                role = Role.Button
                                contentDescription = "${option.text}, $count votes ($pct%)${if (isSelected) ", selected" else ""}"
                            }
                            .clickable(enabled = clickableOption) {
                                onToggleVote(messageId, poll, option.id)
                            },
                    ) {
                        val barColor = if (isSelected) {
                            accent.copy(alpha = 0.22f)
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .drawBehind {
                                    if (animatedFraction > 0f) {
                                        drawRect(
                                            color = barColor,
                                            size = Size(size.width * animatedFraction, size.height),
                                        )
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) accent
                                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(12.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = option.text,
                                    color = if (clickableOption || isSelected || poll.isClosed) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "$count ($pct%)",
                                    color = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                    }
                }
            }

            // User-suggested options inline input
            if (poll.allowUserSuggestedOptions && !poll.isClosed && canVote) {
                Spacer(Modifier.height(8.dp))
                if (showAddOption) {
                    val optionFocusRequester = remember(poll.id) { FocusRequester() }
                    LaunchedEffect(Unit) {
                        withFrameNanos {}
                        try {
                            optionFocusRequester.requestFocus()
                        } catch (_: Throwable) {
                        }
                    }
                    val submitOption = {
                        val text = newOptionState.text.toString().trim()
                        if (text.isNotEmpty() && !isBusy) {
                            onAddOption(poll.id, text)
                            newOptionState.clearText()
                            showAddOption = false
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(optionTrackBg)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    try {
                                        optionFocusRequester.requestFocus()
                                    } catch (_: Throwable) {
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            BasicTextField(
                                state = newOptionState,
                                inputTransformation = InputTransformation.maxLengthTrim(160),
                                lineLimits = TextFieldLineLimits.SingleLine,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                onKeyboardAction = { submitOption() },
                                textStyle = TextStyle(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 12.sp,
                                ),
                                cursorBrush = SolidColor(accent),
                                decorator = { innerTextField ->
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (newOptionState.text.isEmpty()) {
                                            Text(
                                                "Suggest an option...",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                                fontSize = 12.sp,
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(optionFocusRequester)
                                    .semantics { contentDescription = "Suggest a poll option" },
                            )
                        }
                        TextButton(
                            onClick = submitOption,
                            enabled = newOptionState.text.toString().isNotBlank() && !isBusy,
                        ) {
                            Text("Add", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(
                            onClick = {
                                newOptionState.clearText()
                                showAddOption = false
                            },
                            enabled = !isBusy,
                        ) {
                            Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .semantics {
                                role = Role.Button
                                contentDescription = "Add a poll option"
                            }
                            .clickable { showAddOption = true }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Add an option",
                            color = accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            // Poll comments / answers
            if (poll.allowAnswers) {
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = borderColor.copy(alpha = 0.35f))
                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val ansCount = maxOf(poll.answersCount, poll.latestAnswers.size)
                    Text(
                        text = if (ansCount > 0) {
                            "$ansCount ${if (ansCount == 1) "comment" else "comments"}"
                        } else "Comments",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .semantics {
                                if (poll.latestAnswers.isNotEmpty()) {
                                    role = Role.Button
                                    contentDescription = if (showAnswersList) "Hide poll comments" else "Show poll comments"
                                }
                            }
                            .clickable(enabled = poll.latestAnswers.isNotEmpty()) {
                                showAnswersList = !showAnswersList
                            }
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                    )
                    if (!poll.isClosed && canVote) {
                        Text(
                            text = if (showAddAnswer) "Cancel" else "Add a comment",
                            color = accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .semantics {
                                    role = Role.Button
                                    contentDescription = if (showAddAnswer) "Cancel poll comment" else "Add a poll comment"
                                }
                                .clickable { showAddAnswer = !showAddAnswer }
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                        )
                    }
                }

                if (showAddAnswer && !poll.isClosed && canVote) {
                    val answerFocusRequester = remember(poll.id) { FocusRequester() }
                    LaunchedEffect(Unit) {
                        withFrameNanos {}
                        try {
                            answerFocusRequester.requestFocus()
                        } catch (_: Throwable) {
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    val submitAnswer = {
                        val text = newAnswerState.text.toString().trim()
                        if (text.isNotEmpty() && !isBusy) {
                            onAddAnswer(messageId, poll.id, text)
                            newAnswerState.clearText()
                            showAddAnswer = false
                            showAnswersList = true
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(optionTrackBg)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    try {
                                        answerFocusRequester.requestFocus()
                                    } catch (_: Throwable) {
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            BasicTextField(
                                state = newAnswerState,
                                inputTransformation = InputTransformation.maxLengthTrim(240),
                                lineLimits = TextFieldLineLimits.SingleLine,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                onKeyboardAction = { submitAnswer() },
                                textStyle = TextStyle(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 12.sp,
                                ),
                                cursorBrush = SolidColor(accent),
                                decorator = { innerTextField ->
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (newAnswerState.text.isEmpty()) {
                                            Text(
                                                "Write a comment...",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                                fontSize = 12.sp,
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(answerFocusRequester)
                                    .semantics { contentDescription = "Write a poll comment" },
                            )
                        }
                        TextButton(
                            onClick = submitAnswer,
                            enabled = newAnswerState.text.toString().isNotBlank() && !isBusy,
                        ) {
                            Text("Post", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                if ((showAnswersList || poll.latestAnswers.size <= 2) && poll.latestAnswers.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        poll.latestAnswers.take(5).forEach { ans ->
                            Surface(
                                color = optionTrackBg,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                    if (ans.userName.isNotBlank() && !poll.isAnonymous) {
                                        Text(
                                            text = ans.userName,
                                            color = accent,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = ans.answerText,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 11.sp,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Creator Close Poll control (with 2-step confirmation)
            if (isCreator && !poll.isClosed) {
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = borderColor.copy(alpha = 0.35f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (confirmClosePoll) {
                        Text(
                            text = "Close permanently?",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(end = 6.dp),
                        )
                        TextButton(
                            onClick = { confirmClosePoll = false },
                            enabled = !isBusy,
                        ) {
                            Text("Keep Open", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        }
                        TextButton(
                            onClick = {
                                confirmClosePoll = false
                                onClosePoll(poll.id)
                            },
                            enabled = !isBusy,
                        ) {
                            Text(
                                text = "Confirm Close",
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    } else {
                        TextButton(
                            onClick = { confirmClosePoll = true },
                            enabled = !isBusy,
                        ) {
                            Text(
                                text = "Close Poll",
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}
