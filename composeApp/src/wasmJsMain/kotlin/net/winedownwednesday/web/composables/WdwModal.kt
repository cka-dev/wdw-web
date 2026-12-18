package net.winedownwednesday.web.composables

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Unified editorial corner radius across all WDW modal cards and dialogs. */
val WdwModalCornerRadius: Dp = 22.dp

/** Harmonized warm-obsidian / warm-espresso modal backdrop scrim color. */
fun wdwModalScrimColor(isDark: Boolean): Color =
    if (isDark) Color(0xFF0A0607).copy(alpha = 0.72f)
    else Color(0xFF1A110E).copy(alpha = 0.50f)

/** Elevated modal card surface color with subtle warmth in dark mode and crisp white in light mode. */
fun wdwModalSurfaceColor(isDark: Boolean): Color =
    if (isDark) Color(0xFF1A1617) else Color(0xFFFFFFFF)

/** Hairline framing border color that separates modal cards crisply against dark and ivory backdrops. */
fun wdwModalBorderColor(isDark: Boolean): Color =
    if (isDark) WdwOrange.copy(alpha = 0.24f) else Color(0xFFD6C8B4)

/**
 * Signature 3.dp burgundy-to-orange crest strip crowning non-hero modal cards
 * (matching [WdwContextMenuCard]).
 */
@Composable
fun WdwModalCrestStrip(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(WdwBurgundy, WdwOrange)
                )
            )
    )
}

/**
 * Refined tactile circular dismiss pill anchored top-right inside modals.
 *
 * When [overMedia] is true, renders a translucent obsidian scrim circle with a crisp
 * white border & icon so it stays WCAG-readable over any hero photograph or bottle backdrop.
 */
@Composable
fun WdwModalCloseButton(
    onClick: () -> Unit,
    overMedia: Boolean = false,
    contentDescription: String = "Close",
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    val bgColor = when {
        overMedia -> Color(0xFF120E0F).copy(alpha = 0.66f)
        isDark -> Color(0xFF2B2426)
        else -> Color(0xFFF3ECDF)
    }
    val borderColor = when {
        overMedia -> Color.White.copy(alpha = 0.26f)
        isDark -> Color.White.copy(alpha = 0.12f)
        else -> Color(0xFFD6C8B4)
    }
    val iconTint = if (overMedia) Color.White else MaterialTheme.colorScheme.onSurface

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(bgColor, CircleShape)
            .border(1.dp, borderColor, CircleShape)
            .semantics {
                this.role = Role.Button
                this.contentDescription = contentDescription
            }
            .clickable(onClick = onClick),
    ) {
        Icon(
            imageVector = Icons.Default.Close,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * Computes a responsive max modal height from [LocalWindowInfo] without using
 * `BoxWithConstraints` / `SubcomposeLayout`, keeping `movableContentOf` slots
 * (such as the YouTube player) safe across breakpoint changes.
 */
@Composable
fun rememberWdwModalMaxHeight(
    heightFraction: Float = 0.88f,
    minHeight: Dp = 280.dp,
): Dp {
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    return remember(windowInfo.containerSize.height, density, heightFraction, minHeight) {
        with(density) {
            (windowInfo.containerSize.height.toDp() * heightFraction).coerceAtLeast(minHeight)
        }
    }
}

/**
 * Elevated editorial modal surface with unified `22.dp` corners, warm dark/light surface,
 * hairline border, soft elevation, optional top burgundy-to-orange crest strip, and GPU-only
 * scale + lift entrance.
 */
@Composable
fun WdwModalCard(
    modifier: Modifier = Modifier,
    showCrest: Boolean = true,
    animateEntrance: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val entranceProgress = remember { Animatable(if (animateEntrance) 0f else 1f) }
    LaunchedEffect(animateEntrance) {
        if (animateEntrance) {
            entranceProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
            )
        }
    }

    val motionModifier = if (animateEntrance) {
        Modifier.graphicsLayer {
            val p = entranceProgress.value
            val scale = 0.96f + 0.04f * p
            scaleX = scale
            scaleY = scale
            translationY = (1f - p) * 12f
        }
    } else {
        Modifier
    }

    Surface(
        shape = RoundedCornerShape(WdwModalCornerRadius),
        color = wdwModalSurfaceColor(isDark),
        shadowElevation = if (isDark) 24.dp else 16.dp,
        border = BorderStroke(1.dp, wdwModalBorderColor(isDark)),
        modifier = modifier.then(motionModifier),
    ) {
        if (showCrest) {
            Column(modifier = Modifier.fillMaxWidth()) {
                WdwModalCrestStrip()
                Box(modifier = Modifier.fillMaxWidth(), content = content)
            }
        } else {
            Box(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

/**
 * Inline full-screen modal overlay used by page detail popups (`EventDetailPopup`,
 * `WineDetailPopup`, compact `MembersPage` popup, `EpisodeVideoPopup`).
 *
 * Uses a plain `Box` (never `BoxWithConstraints`) and natural content-hugging height
 * capped at [maxHeightFraction] of the viewport so short profiles or events never
 * show awkward blank voids at the bottom.
 */
@Composable
fun WdwModalOverlay(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    maxWidth: Dp = 620.dp,
    widthFraction: Float = 0.92f,
    maxHeightFraction: Float = 0.88f,
    showCrest: Boolean = true,
    animateEntrance: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val maxModalHeight = rememberWdwModalMaxHeight(heightFraction = maxHeightFraction)
    RegisterTabScrollModalBlock(enabled = true)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(wdwModalScrimColor(isDark))
            .blockTabScrollPropagation()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismissRequest,
            )
            .padding(horizontal = 16.dp, vertical = 20.dp),
    ) {
        WdwModalCard(
            showCrest = showCrest,
            animateEntrance = animateEntrance,
            modifier = Modifier
                .widthIn(max = maxWidth)
                .fillMaxWidth(widthFraction)
                .heightIn(max = maxModalHeight)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { /* consume click so backdrop does not dismiss */ },
            content = content,
        )
    }
}

/**
 * Unified `Dialog`-backed editorial modal with `usePlatformDefaultWidth = false`
 * so desktop dialogs never suffer double-padded narrow widths, sharing the exact same
 * `22.dp` geometry, hairline border, crest strip, elevation, and entrance motion
 * as [WdwModalOverlay].
 */
@Composable
fun WdwModalDialog(
    onDismissRequest: () -> Unit,
    maxWidth: Dp = 540.dp,
    maxHeightFraction: Float = 0.88f,
    showCrest: Boolean = true,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val maxModalHeight = rememberWdwModalMaxHeight(heightFraction = maxHeightFraction)
    RegisterTabScrollModalBlock(enabled = true)

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = dismissOnClickOutside,
            usePlatformDefaultWidth = false,
        ),
    ) {
        WdwModalCard(
            showCrest = showCrest,
            animateEntrance = true,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .heightIn(max = maxModalHeight)
                .onPreviewKeyEvent { ev ->
                    if (dismissOnBackPress && ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                        onDismissRequest()
                        true
                    } else false
                },
            content = content,
        )
    }
}
