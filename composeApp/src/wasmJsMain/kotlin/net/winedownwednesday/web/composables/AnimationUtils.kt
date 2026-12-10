package net.winedownwednesday.web.composables

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Scales the composable up smoothly on mouse hover (web/desktop) using a
 * lightweight [ModifierNodeElement] with draw-phase layer transforms — zero
 * recompositions on hover and no deprecated `Modifier.composed` overhead.
 * Effectively a no-op on touch-only devices.
 */
fun Modifier.hoverScale(scale: Float = 1.04f): Modifier =
    this.then(HoverScaleElement(scale))

private data class HoverScaleElement(
    val targetScale: Float,
) : ModifierNodeElement<HoverScaleNode>() {
    override fun create(): HoverScaleNode = HoverScaleNode(targetScale)

    override fun update(node: HoverScaleNode) {
        node.targetScale = targetScale
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "hoverScale"
        properties["targetScale"] = targetScale
    }
}

private class HoverScaleNode(
    var targetScale: Float,
) : Modifier.Node(), PointerInputModifierNode, LayoutModifierNode {

    private var scaleAnim = Animatable(1f)
    private var animJob: Job? = null

    private val layerBlock: GraphicsLayerScope.() -> Unit = {
        val s = scaleAnim.value
        scaleX = s
        scaleY = s
    }

    private fun animateTo(target: Float) {
        if (!isAttached) return
        animJob?.cancel()
        animJob = coroutineScope.launch {
            scaleAnim.animateTo(
                targetValue = target,
                animationSpec = tween(
                    durationMillis = 180,
                    easing = FastOutSlowInEasing,
                ),
            )
        }
    }

    override fun onAttach() {
        if (scaleAnim.value != 1f) {
            animJob?.cancel()
            animJob = coroutineScope.launch {
                scaleAnim.snapTo(1f)
            }
        }
    }

    override fun onDetach() {
        animJob?.cancel()
        animJob = null
    }

    override fun onReset() {
        animJob?.cancel()
        animJob = null
        if (scaleAnim.value != 1f) {
            scaleAnim = Animatable(1f)
        }
    }

    override fun onPointerEvent(
        pointerEvent: PointerEvent,
        pass: PointerEventPass,
        bounds: IntSize,
    ) {
        if (pass != PointerEventPass.Main) return
        when (pointerEvent.type) {
            PointerEventType.Enter -> animateTo(targetScale)
            PointerEventType.Exit -> animateTo(1f)
            else -> Unit
        }
    }

    override fun onCancelPointerInput() {
        animateTo(1f)
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0, layerBlock = layerBlock)
        }
    }
}

/**
 * Bounded session registry of grid/list keys that have already completed their
 * entrance reveal so background SWR cache revalidations never flash visible
 * cards back to alpha 0.
 */
private val revealedItemKeys = LinkedHashSet<Any>()
private const val MAX_REVEALED_KEYS = 500

private fun markItemRevealed(key: Any) {
    if (revealedItemKeys.size >= MAX_REVEALED_KEYS) {
        val oldest = revealedItemKeys.firstOrNull()
        if (oldest != null) {
            revealedItemKeys.remove(oldest)
        }
    }
    revealedItemKeys.add(key)
}

/**
 * Micro-drift card reveal: content fades in over 750ms with a barely-perceptible
 * 16dp lateral drift. The motion is so subtle that inner carousels/animations
 * are never visibly "moving" during the reveal — it reads purely as a fade
 * with a hint of directionality. Industry-standard for premium content grids.
 */

// Ease-out-expo: fast entry, extremely gradual settle — precise and deliberate
private val EaseOutExpo = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

@Composable
fun SlideInCard(delayMs: Int = 0, content: @Composable () -> Unit) {
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (delayMs > 0) delay(delayMs.toLong())
        appeared = true
    }
    val progress by animateFloatAsState(
        targetValue  = if (appeared) 1f else 0f,
        animationSpec = tween(durationMillis = 360, easing = EaseOutExpo),
        label        = "slideInProgress"
    )
    val density = LocalDensity.current
    val slideOffsetPx = remember(density) { with(density) { 20.dp.toPx() } }
    Box(
        modifier = Modifier.graphicsLayer {
            translationX = slideOffsetPx * (1f - progress)
            alpha        = progress
        }
    ) {
        content()
    }
}

/**
 * Page-level fade: uses graphicsLayer alpha (NOT AnimatedVisibility) so that HtmlElementView
 * elements (embedded video/iframes, etc.) remain correctly positioned during the fade.
 * AnimatedVisibility's slideInVertically clips content which mispositions HTML elements.
 */
@Composable
fun FadeInPage(content: @Composable () -> Unit) {
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val alpha by animateFloatAsState(
        targetValue  = if (appeared) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label        = "pageAlpha"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha }
    ) {
        content()
    }
}

/**
 * Animates dialog card content: scale 0.92→1.0 + alpha over ~220ms.
 * Use as: Dialog { DialogReveal { Surface/Card { content } } }
 * The dark backdrop appears instantly (browser limitation), but the card entrance is smooth.
 */
@Composable
fun DialogReveal(content: @Composable () -> Unit) {
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val scale by animateFloatAsState(
        targetValue  = if (appeared) 1f else 0.92f,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label        = "dialogScale"
    )
    val alpha by animateFloatAsState(
        targetValue  = if (appeared) 1f else 0f,
        animationSpec = tween(200, easing = LinearEasing),
        label        = "dialogAlpha"
    )
    Box(
        modifier = Modifier.graphicsLayer {
            scaleX     = scale
            scaleY     = scale
            this.alpha = alpha
        }
    ) {
        content()
    }
}

/**
 * Replaces the platform Dialog composable with a fully-animated in-place overlay.
 * Animates the dark scrim (fade in over 200ms) AND the dialog card (scale + fade over 240ms).
 * Must be placed inside a Box(Modifier.fillMaxSize()) parent to cover the full screen.
 */
@Composable
fun AnimatedScrimOverlay(
    onDismiss: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val scrimAlpha by animateFloatAsState(
        targetValue  = if (appeared) 0.65f else 0f,
        animationSpec = tween(200, easing = LinearEasing),
        label        = "scrimAlpha"
    )
    val dialogScale by animateFloatAsState(
        targetValue  = if (appeared) 1f else 0.92f,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label        = "dialogScale"
    )
    val dialogAlpha by animateFloatAsState(
        targetValue  = if (appeared) 1f else 0f,
        animationSpec = tween(200, easing = LinearEasing),
        label        = "dialogAlpha"
    )
    Box(modifier = Modifier.fillMaxSize()) {
        // Animated scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = scrimAlpha }
                .background(Color.Black)
                .clickable(onClick = onDismiss)
        )
        // Animated dialog content, centered
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    scaleX     = dialogScale
                    scaleY     = dialogScale
                    this.alpha = dialogAlpha
                },
            content = content
        )
    }
}

/**
 * Bottom-up staggered reveal for grid items.
 * Each card rises subtly from 16dp below over 220ms EaseOut. Only the first
 * viewport (indices 0..7) staggers (20ms/item); items scrolled into view later
 * animate immediately without lag. Supplying [itemKey] prevents SWR background
 * refreshes from flashing already-revealed items invisible.
 */
@Composable
fun GridItemReveal(
    index: Int,
    animationKey: Any? = Unit,
    itemKey: Any? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val trackingKey = remember(animationKey, itemKey) {
        if (itemKey != null) animationKey to itemKey else null
    }
    val alreadyRevealed = trackingKey != null && trackingKey in revealedItemKeys
    val delayMs = if (index < 8) index * 20L else 0L
    var appeared by remember(animationKey, itemKey) { mutableStateOf(alreadyRevealed) }
    LaunchedEffect(animationKey, itemKey) {
        if (appeared) return@LaunchedEffect
        if (delayMs > 0L) delay(delayMs)
        appeared = true
        if (trackingKey != null) markItemRevealed(trackingKey)
    }
    val density = LocalDensity.current
    val offsetPx = remember(density) { with(density) { 16.dp.toPx() } }
    val progress by animateFloatAsState(
        targetValue  = if (appeared) 1f else 0f,
        animationSpec = tween(220, easing = EaseOut),
        label        = "gridItemReveal"
    )
    Box(
        modifier = modifier.graphicsLayer {
            translationY = offsetPx * (1f - progress)
            alpha        = progress
        }
    ) {
        content()
    }
}

/**
 * Scroll-triggered slide-up reveal for lazy list items.
 * Slides up 20dp while fading in over 240ms EaseOut.
 * Supplying [itemKey] avoids re-flashing items on SWR refreshes.
 */
@Composable
fun ScrollReveal(
    itemKey: Any? = null,
    content: @Composable () -> Unit,
) {
    val trackingKey = remember(itemKey) {
        if (itemKey != null) "scroll_$itemKey" else null
    }
    val alreadyRevealed = trackingKey != null && trackingKey in revealedItemKeys
    var appeared by remember(itemKey) { mutableStateOf(alreadyRevealed) }
    LaunchedEffect(itemKey) {
        if (appeared) return@LaunchedEffect
        appeared = true
        if (trackingKey != null) markItemRevealed(trackingKey)
    }
    val density = LocalDensity.current
    val offsetPx = remember(density) { with(density) { 20.dp.toPx() } }
    val progress by animateFloatAsState(
        targetValue  = if (appeared) 1f else 0f,
        animationSpec = tween(240, easing = EaseOut),
        label        = "scrollReveal"
    )
    Box(
        modifier = Modifier.graphicsLayer {
            translationY = offsetPx * (1f - progress)
            alpha        = progress
        }
    ) {
        content()
    }
}

// ── Shared scrollbar style (visible on dark backgrounds) ─────────────────
fun wdwScrollbarStyle() = ScrollbarStyle(
    minimalHeight       = 48.dp,
    thickness           = 10.dp,
    shape               = RoundedCornerShape(5.dp),
    hoverDurationMillis = 300,
    unhoverColor        = Color(0xFFFF7F33).copy(alpha = 0.6f),
    hoverColor          = Color(0xFFFF7F33)
)

// ── Always-visible scrollbar track ───────────────────────────────────────
// Renders a subtle persistent track strip so the scrollbar gutter is always
// visible even when content doesn't overflow.  The real VerticalScrollbar
// thumb renders on top via the `scrollbar` slot.
@Composable
fun BoxScope.WdwScrollbarTrack(
    endPadding: Dp = 4.dp,
    scrollbar: @Composable BoxScope.() -> Unit,
) {
    // Persistent track background
    Box(
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight()
            .padding(vertical = 8.dp, horizontal = endPadding)
            .width(10.dp)
            .background(
                Color(0xFFFF7F33).copy(alpha = 0.12f),
                RoundedCornerShape(5.dp)
            )
    )
    // Actual scrollbar thumb on top
    scrollbar()
}

// ── MarqueeText: auto-scrolling title for overflowing single-line text ────
/**
 * A single-line text composable that auto-scrolls horizontally when
 * the content overflows the available width.
 *
 * Auto-starts the scroll cycle after [autoStartDelayMs].
 * The scroll cycle repeats: pause → scroll right → pause → snap back.
 * Subtle edge-fade gradients indicate clipped content.
 *
 * Has NO hover interaction so it does not interfere with parent
 * composables that use [hoverScale] or similar hover effects.
 */
@Composable
fun MarqueeText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    initialDelayMs: Int = 1500,
    endPauseMs: Int = 2000,
    scrollSpeedDpPerSec: Float = 60f,
    autoStartDelayMs: Int = 2000,
    fadeEdgeWidth: Dp = 24.dp,
    enabled: Boolean = true,
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val rightFadeBrush = remember(surfaceColor) {
        Brush.horizontalGradient(
            colors = listOf(Color.Transparent, surfaceColor),
        )
    }
    val leftFadeBrush = remember(surfaceColor) {
        Brush.horizontalGradient(
            colors = listOf(surfaceColor, Color.Transparent),
        )
    }

    // Measure container vs text width to detect overflow
    var containerWidthPx by remember { mutableIntStateOf(0) }
    var textWidthPx by remember { mutableIntStateOf(0) }
    val isOverflowing = textWidthPx > containerWidthPx &&
        containerWidthPx > 0

    // Gate edge fades behind derivedStateOf so pixel-by-pixel scroll updates
    // don't recompose MarqueeText on every frame, and avoid compiling a LinearGradient
    // shader on Frame 1 before the marquee actually starts scrolling.
    val showRightFade by remember(isOverflowing) {
        derivedStateOf {
            isOverflowing &&
                scrollState.value < scrollState.maxValue &&
                (scrollState.isScrollInProgress || scrollState.value > 0)
        }
    }
    val showLeftFade by remember(isOverflowing) {
        derivedStateOf {
            isOverflowing && scrollState.value > 0
        }
    }

    var lastScrolledText by remember { mutableStateOf(text) }

    // Single unified scroll driver keyed on text, layout width, and enabled state:
    // avoids stale maxScroll on resize and avoids cancelling animateScrollTo when text changes.
    LaunchedEffect(text, containerWidthPx, textWidthPx, enabled) {
        if (lastScrolledText != text) {
            lastScrolledText = text
            if (scrollState.value != 0) {
                scrollState.scrollTo(0)
            }
        }
        if (!isOverflowing) {
            if (scrollState.value != 0) {
                scrollState.scrollTo(0)
            }
            return@LaunchedEffect
        }
        if (!enabled) {
            // Pause in place without snapping back to x=0 so outgoing carousel
            // slides keep their scroll offset while sliding out; disposal resets.
            return@LaunchedEffect
        }

        delay(autoStartDelayMs.toLong())
        val initialMaxScroll = if (scrollState.maxValue > 0) {
            scrollState.maxValue
        } else {
            snapshotFlow { scrollState.maxValue }.first { it > 0 }
        }
        if (initialMaxScroll <= 0) return@LaunchedEffect

        val speedPx = with(density) {
            scrollSpeedDpPerSec.dp.toPx()
        }.coerceAtLeast(1f)

        while (isActive) {
            val maxScroll = scrollState.maxValue
            if (maxScroll <= 0) break
            val scrollDurationMs = (
                (maxScroll.toFloat() / speedPx) * 1000
            ).toInt().coerceIn(800, 8000)

            // Phase 1: initial pause
            delay(initialDelayMs.toLong())

            // Phase 2: scroll to end
            scrollState.animateScrollTo(
                maxScroll,
                animationSpec = tween(
                    durationMillis = scrollDurationMs,
                    easing = LinearEasing
                )
            )

            // Phase 3: pause at end
            delay(endPauseMs.toLong())

            // Phase 4: fast snap back to start
            scrollState.animateScrollTo(
                0,
                animationSpec = tween(
                    durationMillis = 400,
                    easing = EaseOut
                )
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .onSizeChanged { size ->
                containerWidthPx = size.width
            }
    ) {
        Row(
            modifier = Modifier.horizontalScroll(scrollState)
        ) {
            Text(
                text = text,
                style = style,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                softWrap = false,
                onTextLayout = { result ->
                    textWidthPx = result.size.width
                }
            )
        }
        // Right edge fade (when not fully scrolled)
        if (showRightFade) {
            Box(modifier = Modifier.matchParentSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(fadeEdgeWidth)
                        .background(rightFadeBrush)
                )
            }
        }
        // Left edge fade (when scrolled past start)
        if (showLeftFade) {
            Box(modifier = Modifier.matchParentSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .width(fadeEdgeWidth)
                        .background(leftFadeBrush)
                )
            }
        }
    }
}

// ── ContentReveal: subtle slide-up + fade for card content ───────────────

/**
 * Wraps content in a crisp slide-up + fade-in reveal animation.
 * Triggers on initial composition — re-triggers when the composable
 * re-enters the composition tree (e.g., card transitions).
 *
 * @param offsetDp  How far below the content starts (default 12dp)
 * @param durationMs  Animation duration (default 240ms)
 */
@Composable
fun ContentReveal(
    offsetDp: Dp = 12.dp,
    durationMs: Int = 240,
    delayMs: Int = 40,
    content: @Composable () -> Unit
) {
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        appeared = true
    }
    val density = LocalDensity.current
    val offsetPx = remember(density) {
        with(density) { offsetDp.toPx() }
    }
    val progress by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = tween(durationMs, easing = EaseOut),
        label = "contentReveal"
    )
    Box(
        modifier = Modifier.graphicsLayer {
            translationY = offsetPx * (1f - progress)
            alpha = progress
        }
    ) {
        content()
    }
}
