package net.winedownwednesday.web.composables.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.winedownwednesday.web.composables.WdwOrangeButton
import net.winedownwednesday.web.composables.wdwAccentColor

/**
 * Interactive Voice Note bubble (`type: "voiceRecording"`) supporting:
 * - Single-active audio playback across the app
 * - 20-bar normalized waveform with tap & drag scrubbing (`pendingSeekFraction` before load)
 * - `1×` / `1.5×` / `2×` speed toggle pill
 * - Elapsed / total duration timer, loading indicator, and fetch error feedback
 */
@Composable
fun WdwVoiceNoteBubble(
    attachmentKey: String,
    voiceNote: VoiceNoteData,
    isMe: Boolean,
    audioState: VoiceAudioPlaybackState,
    onTogglePlay: (attachmentKey: String, assetUrl: String, initialSeekFraction: Float, durationHint: Double) -> Unit,
    onSeek: (attachmentKey: String, fraction: Float, durationHint: Double) -> Unit,
    onCycleRate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isActive = audioState.activeKey == attachmentKey
    val isPlaying = isActive && audioState.isPlaying
    val isLoading = isActive && audioState.isLoading
    val errorText = if (isActive) audioState.error else null

    // Local pre-load scrub position so scrubbing before playback starts preserves visual progress
    var pendingSeekFraction by remember(attachmentKey) { mutableFloatStateOf(0f) }
    // Clear pre-load seek once this clip becomes active so replays start cleanly at 0:00
    LaunchedEffect(isActive) {
        if (isActive) {
            pendingSeekFraction = 0f
        }
    }

    val totalDuration = when {
        isActive && audioState.durationSeconds > 0.0 -> audioState.durationSeconds
        voiceNote.durationSeconds > 0.0 -> voiceNote.durationSeconds
        else -> 0.0
    }
    val progressFraction = when {
        isActive && totalDuration > 0.0 ->
            (audioState.currentTimeSeconds / totalDuration).toFloat().coerceIn(0f, 1f)
        !isActive -> pendingSeekFraction
        else -> 0f
    }

    val bars = remember(voiceNote.waveformData) {
        resampleWaveformTo20Bars(voiceNote.waveformData)
    }

    val accent = wdwAccentColor()
    val fgMuted = if (isMe) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
    val activeBarColor = if (isMe) Color.White else accent
    val inactiveBarColor = if (isMe) Color.White.copy(alpha = 0.36f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)
    val playBg = if (isMe) Color.White.copy(alpha = 0.24f) else WdwOrangeButton

    val latestOnSeek by rememberUpdatedState(onSeek)
    val latestIsActive by rememberUpdatedState(isActive)
    val latestTotalDuration by rememberUpdatedState(totalDuration)

    Column(
        modifier = modifier
            .widthIn(min = 216.dp, max = 280.dp)
            .padding(vertical = 2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            // Play / Pause button
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(playBg)
                    .semantics {
                        role = Role.Button
                        contentDescription = if (isPlaying) "Pause voice note" else "Play voice note"
                    }
                    .clickable {
                        onTogglePlay(attachmentKey, voiceNote.assetUrl, pendingSeekFraction, totalDuration)
                    },
                contentAlignment = Alignment.Center,
            ) {
                when {
                    isLoading -> CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    isPlaying -> {
                        // Crisp two-bar pause glyph (avoids extra Material Icons dependency)
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Box(
                                Modifier
                                    .width(3.dp)
                                    .height(13.dp)
                                    .background(Color.White, RoundedCornerShape(1.dp))
                            )
                            Box(
                                Modifier
                                    .width(3.dp)
                                    .height(13.dp)
                                    .background(Color.White, RoundedCornerShape(1.dp))
                            )
                        }
                    }
                    else -> Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            // 20-bar interactive scrubbing waveform
            Column(modifier = Modifier.weight(1f)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .semantics {
                            contentDescription = "Voice note waveform"
                        }
                        .pointerInput(attachmentKey) {
                            detectTapGestures { offset ->
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val frac = (offset.x / w).coerceIn(0f, 1f)
                                if (latestIsActive) {
                                    latestOnSeek(attachmentKey, frac, latestTotalDuration)
                                } else {
                                    pendingSeekFraction = frac
                                }
                            }
                        }
                        .pointerInput(attachmentKey) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val frac = (change.position.x / w).coerceIn(0f, 1f)
                                if (latestIsActive) {
                                    latestOnSeek(attachmentKey, frac, latestTotalDuration)
                                } else {
                                    pendingSeekFraction = frac
                                }
                            }
                        },
                ) {
                    val count = bars.size.coerceAtLeast(1)
                    val gap = 3.dp.toPx()
                    val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
                    val maxH = size.height
                    for (i in 0 until count) {
                        val barFraction = (i + 0.5f) / count.toFloat()
                        val amp = bars[i].coerceIn(0.08f, 1.0f)
                        val barH = (maxH * amp).coerceAtLeast(4f)
                        val x = i * (barWidth + gap)
                        val y = (maxH - barH) / 2f
                        drawRoundRect(
                            color = if (barFraction <= progressFraction) activeBarColor else inactiveBarColor,
                            topLeft = Offset(x, y),
                            size = Size(barWidth, barH),
                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                        )
                    }
                }

                Spacer(Modifier.height(3.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val elapsedDisplay = if (isActive) {
                        formatDurationSeconds(audioState.currentTimeSeconds)
                    } else if (pendingSeekFraction > 0f && totalDuration > 0.0) {
                        formatDurationSeconds(totalDuration * pendingSeekFraction)
                    } else {
                        "0:00"
                    }
                    val totalDisplay = formatDurationSeconds(totalDuration)
                    Text(
                        text = "$elapsedDisplay / $totalDisplay",
                        color = fgMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                    )

                    // Playback speed pill (1× -> 1.5× -> 2×)
                    val rateLabel = when {
                        audioState.playbackRate >= 1.9f -> "2\u00D7"
                        audioState.playbackRate >= 1.4f -> "1.5\u00D7"
                        else -> "1\u00D7"
                    }
                    Surface(
                        color = if (isMe) Color.White.copy(alpha = 0.22f) else accent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .semantics {
                                role = Role.Button
                                contentDescription = "Playback speed $rateLabel"
                            }
                            .clickable(onClick = onCycleRate),
                    ) {
                        Text(
                            text = rateLabel,
                            color = if (isMe) Color.White else accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }

        if (!errorText.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = errorText,
                color = if (isMe) Color.White else MaterialTheme.colorScheme.error,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/**
 * Live Voice Note recording bar rendered inside the composer while recording.
 * Displays pulsing indicator, elapsed timer, live 20-bar meter, optional WebM iOS compatibility note,
 * Cancel button, and Send button.
 */
@Composable
fun WdwVoiceRecorderBar(
    elapsedMs: Long,
    liveSamples: List<Float>,
    isIosCompatible: Boolean,
    isSending: Boolean,
    onCancel: () -> Unit,
    onStopAndSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bars = remember(liveSamples) {
        if (liveSamples.isEmpty()) List(20) { 0.12f }
        else {
            val tail = liveSamples.takeLast(20)
            if (tail.size < 20) List(20 - tail.size) { 0.10f } + tail else tail
        }
    }
    val recorderAccent = wdwAccentColor()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(
                onClick = onCancel,
                enabled = !isSending,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Cancel voice recording",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
            }

            // Red live dot
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error)
            )

            Text(
                text = formatDurationSeconds(elapsedMs / 1000.0),
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
            )

            // Live 20-bar amplitude meter
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp),
            ) {
                val count = bars.size
                val gap = 3.dp.toPx()
                val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
                val maxH = size.height
                for (i in 0 until count) {
                    val h = (maxH * bars[i].coerceIn(0.08f, 1.0f)).coerceAtLeast(4f)
                    val x = i * (barW + gap)
                    val y = (maxH - h) / 2f
                    drawRoundRect(
                        color = recorderAccent,
                        topLeft = Offset(x, y),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                    )
                }
            }

            Surface(
                color = WdwOrangeButton,
                shape = CircleShape,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Send voice note"
                    }
                    .clickable(enabled = !isSending, onClick = onStopAndSend),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isSending) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        if (!isIosCompatible) {
            val noticeAccent = wdwAccentColor()
            Spacer(Modifier.height(4.dp))
            Surface(
                color = noticeAccent.copy(alpha = 0.12f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, noticeAccent.copy(alpha = 0.30f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Recording as WebM — plays on Web & Android; use Chrome, Safari, or Edge for iOS playback.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}
