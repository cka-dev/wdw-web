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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import net.winedownwednesday.web.composables.WdwModalCloseButton
import net.winedownwednesday.web.composables.WdwModalDialog
import net.winedownwednesday.web.composables.WdwOrangeButton
import net.winedownwednesday.web.composables.WdwOverlayEscapeHandler
import net.winedownwednesday.web.composables.wdwAccentColor

private data class PollOptionRow(
    val stableId: Int,
    val state: TextFieldState,
    val focusRequester: FocusRequester = FocusRequester(),
)

/**
 * Builds the canonical Stream Chat `client.createPoll(...)` JSON payload.
 */
fun buildCreatePollConfigJson(
    question: String,
    options: List<String>,
    allowMultipleVotes: Boolean,
    maxVotesAllowed: Int?,
    anonymousVoting: Boolean,
    allowUserSuggestedOptions: Boolean,
    allowAnswers: Boolean,
): String = buildJsonObject {
    put("name", question.trim().take(240))
    put("options", buildJsonArray {
        options.forEach { opt ->
            addJsonObject { put("text", opt.trim().take(160)) }
        }
    })
    put("enforce_unique_vote", !allowMultipleVotes)
    if (allowMultipleVotes && maxVotesAllowed != null && maxVotesAllowed >= 2) {
        put("max_votes_allowed", maxVotesAllowed)
    }
    put("voting_visibility", if (anonymousVoting) "anonymous" else "public")
    put("allow_user_suggested_options", allowUserSuggestedOptions)
    put("allow_answers", allowAnswers)
}.toString()

/**
 * Native Stream Live Poll Creator modal (`WDWCreatePollSheet` parity):
 * - Question + 2..10 option rows keyed by stable monotonic ID (never by list index!)
 * - Toggles: Allow Multiple Votes (+ optional max votes stepper), Anonymous Voting,
 *   Allow Member-Suggested Options, Allow Comments
 * - Inline error banner inside the modal so creation errors are never obscured behind the backdrop
 */
@Composable
fun WdwCreatePollModal(
    isSubmitting: Boolean,
    errorMessage: String?,
    onClearError: () -> Unit,
    onCreatePoll: (pollConfigJson: String) -> Unit,
    onDismiss: () -> Unit,
) {
    WdwOverlayEscapeHandler(
        enabled = !isSubmitting,
        priority = 30,
        onDismiss = onDismiss,
    )

    val questionState = rememberTextFieldState()
    val questionFocusRequester = remember { FocusRequester() }
    var nextRowId by remember { mutableIntStateOf(3) }
    var pendingFocusRowId by remember { mutableStateOf<Int?>(null) }
    val optionRows = remember {
        mutableStateListOf(
            PollOptionRow(1, TextFieldState()),
            PollOptionRow(2, TextFieldState()),
        )
    }
    var allowMultiple by remember { mutableStateOf(false) }
    var useMaxVotesCap by remember { mutableStateOf(false) }
    var maxVotes by remember { mutableIntStateOf(2) }
    var anonymousVoting by remember { mutableStateOf(false) }
    var allowSuggested by remember { mutableStateOf(false) }
    var allowComments by remember { mutableStateOf(false) }
    var localValidationError by remember { mutableStateOf<String?>(null) }

    val displayedError = errorMessage ?: localValidationError

    WdwModalDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        maxWidth = 500.dp,
        maxHeightFraction = 0.88f,
        showCrest = true,
        dismissOnBackPress = !isSubmitting,
        dismissOnClickOutside = !isSubmitting,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("\uD83D\uDCCA", fontSize = 18.sp)
                    Text(
                        text = "Create Live Poll",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                WdwModalCloseButton(
                    onClick = { if (!isSubmitting) onDismiss() },
                    contentDescription = "Close poll creator",
                )
            }

            val accent = wdwAccentColor()
            if (!displayedError.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = displayedError,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Question",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${questionState.text.length}/240",
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        try {
                            questionFocusRequester.requestFocus()
                        } catch (_: Throwable) {
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                BasicTextField(
                    state = questionState,
                    inputTransformation = InputTransformation.maxLengthTrim(240),
                    lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = 3),
                    textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp),
                    cursorBrush = SolidColor(accent),
                    decorator = { innerTextField ->
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (questionState.text.isEmpty()) {
                                Text(
                                    text = "What wine should we pour next Wednesday?",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    fontSize = 13.sp,
                                )
                            }
                            innerTextField()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(questionFocusRequester)
                        .semantics { contentDescription = "Poll question" },
                )
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = "Options (${optionRows.size}/10)",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))

            LaunchedEffect(pendingFocusRowId) {
                val targetId = pendingFocusRowId ?: return@LaunchedEffect
                withFrameNanos {}
                val target = optionRows.firstOrNull { it.stableId == targetId }
                if (target != null) {
                    try {
                        target.focusRequester.requestFocus()
                    } catch (_: Throwable) {
                    }
                }
                pendingFocusRowId = null
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                optionRows.forEachIndexed { idx, row ->
                    key(row.stableId) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        try {
                                            row.focusRequester.requestFocus()
                                        } catch (_: Throwable) {
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                            ) {
                                BasicTextField(
                                    state = row.state,
                                    inputTransformation = InputTransformation.maxLengthTrim(160),
                                    lineLimits = TextFieldLineLimits.SingleLine,
                                    textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp),
                                    cursorBrush = SolidColor(accent),
                                    decorator = { innerTextField ->
                                        Box(
                                            modifier = Modifier.fillMaxWidth(),
                                            contentAlignment = Alignment.CenterStart,
                                        ) {
                                            if (row.state.text.isEmpty()) {
                                                Text(
                                                    text = "Option ${idx + 1}",
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                                    fontSize = 13.sp,
                                                )
                                            }
                                            innerTextField()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(row.focusRequester)
                                        .semantics { contentDescription = "Poll option ${idx + 1}" },
                                )
                            }
                            if (optionRows.size > 2) {
                                IconButton(
                                    onClick = {
                                        optionRows.removeAll { it.stableId == row.stableId }
                                        if (maxVotes > optionRows.size) {
                                            maxVotes = optionRows.size.coerceAtLeast(2)
                                        }
                                    },
                                    enabled = !isSubmitting,
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove option ${idx + 1}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (optionRows.size < 10) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = accent.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .semantics {
                            role = Role.Button
                            contentDescription = "Add poll option"
                        }
                        .clickable(enabled = !isSubmitting) {
                            val newId = nextRowId++
                            optionRows.add(PollOptionRow(newId, TextFieldState()))
                            pendingFocusRowId = newId
                        },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Add option", color = accent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Spacer(Modifier.height(10.dp))

            PollToggleRow(
                label = "Allow multiple votes",
                checked = allowMultiple,
                enabled = !isSubmitting,
                accent = accent,
                onCheckedChange = {
                    allowMultiple = it
                    if (!it) useMaxVotesCap = false
                },
            )
            if (allowMultiple) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (useMaxVotesCap) "Max votes per member: $maxVotes" else "Limit max votes (optional)",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    if (useMaxVotesCap) {
                        val canDec = !isSubmitting && maxVotes > 2
                        val canInc = !isSubmitting && maxVotes < optionRows.size
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Decrease max votes"
                                    }
                                    .clickable(enabled = canDec) {
                                        maxVotes = (maxVotes - 1).coerceAtLeast(2)
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        "\u2212",
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (canDec) 1f else 0.35f),
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Increase max votes"
                                    }
                                    .clickable(enabled = canInc) {
                                        maxVotes = (maxVotes + 1).coerceAtMost(optionRows.size.coerceAtLeast(2))
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        "+",
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (canInc) 1f else 0.35f),
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            TextButton(
                                onClick = { useMaxVotesCap = false },
                                enabled = !isSubmitting,
                            ) {
                                Text("Remove", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            }
                        }
                    } else {
                        TextButton(
                            onClick = {
                                useMaxVotesCap = true
                                maxVotes = 2.coerceAtMost(optionRows.size.coerceAtLeast(2))
                            },
                            enabled = !isSubmitting,
                        ) {
                            Text("Set limit", color = accent, fontSize = 12.sp)
                        }
                    }
                }
            }
            PollToggleRow(
                label = "Anonymous voting",
                checked = anonymousVoting,
                enabled = !isSubmitting,
                accent = accent,
                onCheckedChange = { anonymousVoting = it },
            )
            PollToggleRow(
                label = "Allow member-suggested options",
                checked = allowSuggested,
                enabled = !isSubmitting,
                accent = accent,
                onCheckedChange = { allowSuggested = it },
            )
            PollToggleRow(
                label = "Allow poll comments",
                checked = allowComments,
                enabled = !isSubmitting,
                accent = accent,
                onCheckedChange = { allowComments = it },
            )

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isSubmitting,
                ) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        onClearError()
                        val q = questionState.text.toString().trim()
                        val cleanOptions = optionRows.map { it.state.text.toString().trim() }.filter { it.isNotEmpty() }
                        when {
                            q.isEmpty() -> localValidationError = "Please enter a poll question."
                            cleanOptions.size < 2 -> localValidationError = "Add at least 2 options."
                            cleanOptions.map { it.lowercase() }.distinct().size != cleanOptions.size ->
                                localValidationError = "Poll options must be unique."
                            else -> {
                                localValidationError = null
                                val configJson = buildCreatePollConfigJson(
                                    question = q,
                                    options = cleanOptions,
                                    allowMultipleVotes = allowMultiple,
                                    maxVotesAllowed = if (allowMultiple && useMaxVotesCap) {
                                        maxVotes.coerceIn(2, cleanOptions.size)
                                    } else null,
                                    anonymousVoting = anonymousVoting,
                                    allowUserSuggestedOptions = allowSuggested,
                                    allowAnswers = allowComments,
                                )
                                onCreatePoll(configJson)
                            }
                        }
                    },
                    enabled = !isSubmitting,
                    colors = ButtonDefaults.buttonColors(containerColor = WdwOrangeButton, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Create Poll", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PollToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accent,
            ),
        )
    }
}
