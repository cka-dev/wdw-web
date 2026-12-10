package net.winedownwednesday.web.composables

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@JsFun(
    """() => {
    try {
        return Boolean(window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches);
    } catch (_) { return false; }
}"""
)
private external fun jsPrefersReducedMotion(): Boolean

/**
 * Shared shimmer clock (0f..1f) provided by [ShimmerHost] so an entire screen
 * of skeleton cards drives off a single infinite transition and triggers
 * **zero recompositions** per frame (read exclusively inside `drawBehind`).
 */
val LocalShimmerProgress = compositionLocalOf<State<Float>?> { null }
private val LocalHasShimmerHost = compositionLocalOf { false }

@Composable
fun ShimmerHost(
    active: Boolean = true,
    content: @Composable () -> Unit,
) {
    val reducedMotion = remember { jsPrefersReducedMotion() }
    val progressState = if (!active || reducedMotion) {
        null
    } else {
        val transition = rememberInfiniteTransition(label = "wdwShimmerHost")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1250, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "wdwShimmerProgress",
        )
    }
    CompositionLocalProvider(
        LocalHasShimmerHost provides true,
        LocalShimmerProgress provides progressState,
    ) {
        content()
    }
}

/**
 * Draw-phase shimmer skeleton box: reads animation state ONLY inside `drawBehind`
 * so Compose skips recomposition completely at 60 fps.
 */
@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
) {
    val isDark = LocalIsDarkTheme.current
    val baseColor = if (isDark) Color(0xFF252224) else Color(0xFFE4E0DB)
    val highlightColor = if (isDark) Color(0xFF3A3538) else Color(0xFFF3F0EC)
    val colors = remember(baseColor, highlightColor) {
        listOf(baseColor, highlightColor, baseColor)
    }

    val hasHost = LocalHasShimmerHost.current
    val hostProgress = LocalShimmerProgress.current
    val localProgress = if (hasHost) {
        hostProgress
    } else {
        val reducedMotion = remember { jsPrefersReducedMotion() }
        if (reducedMotion) {
            null
        } else {
            val transition = rememberInfiniteTransition(label = "wdwSingleShimmer")
            transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1250, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "wdwSingleShimmerProgress",
            )
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                if (localProgress == null) {
                    drawRect(color = baseColor)
                } else {
                    val p = localProgress.value
                    val bandWidth = (size.width * 0.65f).coerceAtLeast(180f)
                    val startX = -bandWidth + (size.width + bandWidth * 2f) * p
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = colors,
                            start = Offset(startX, 0f),
                            end = Offset(startX + bandWidth, size.height * 0.45f),
                        )
                    )
                }
            }
    )
}

@Composable
fun SkeletonCircle(size: Dp, modifier: Modifier = Modifier) {
    SkeletonBox(modifier = modifier.size(size), shape = CircleShape)
}

@Composable
fun SkeletonLine(
    widthFraction: Float = 1f,
    height: Dp = 14.dp,
    modifier: Modifier = Modifier,
) {
    SkeletonBox(
        modifier = modifier
            .fillMaxWidth(widthFraction)
            .height(height),
        shape = RoundedCornerShape(6.dp),
    )
}

// ─── Domain-Shaped Skeleton Cards ────────────────────────────────────────────

@Composable
fun HomeCardSkeleton(
    isSpotlight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = if (isSpotlight) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        if (isSpotlight) {
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp),
                shape = RectangleShape,
            )
            SkeletonLine(widthFraction = 0.55f, height = 18.dp)
            SkeletonLine(widthFraction = 0.38f, height = 13.dp)
            Spacer(modifier = Modifier.height(4.dp))
            SkeletonLine(widthFraction = 0.75f, height = 12.dp)
            SkeletonLine(widthFraction = 0.65f, height = 12.dp)
        } else {
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp),
                shape = RectangleShape,
            )
            SkeletonLine(widthFraction = 0.78f, height = 18.dp)
            SkeletonLine(widthFraction = 0.52f, height = 13.dp)
            SkeletonLine(widthFraction = 0.40f, height = 13.dp)
        }
    }
}

@Composable
fun EventCardSkeleton(modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
            )
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SkeletonLine(widthFraction = 0.76f, height = 18.dp)
                SkeletonLine(widthFraction = 0.48f, height = 13.dp)
                SkeletonLine(widthFraction = 0.62f, height = 13.dp)
            }
        }
    }
}

@Composable
fun WineListItemSkeleton(modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SkeletonBox(
                modifier = Modifier.size(80.dp),
                shape = RoundedCornerShape(8.dp),
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SkeletonLine(widthFraction = 0.75f, height = 16.dp)
                SkeletonLine(widthFraction = 0.48f, height = 12.dp)
                SkeletonLine(widthFraction = 0.35f, height = 12.dp)
            }
        }
    }
}

@Composable
fun WineCardSkeleton(modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                shape = RoundedCornerShape(12.dp),
            )
            SkeletonLine(widthFraction = 0.72f, height = 18.dp)
            SkeletonLine(widthFraction = 0.45f, height = 13.dp)
        }
    }
}

@Composable
fun MemberCardSkeleton(modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SkeletonCircle(size = 80.dp)
            SkeletonLine(widthFraction = 0.7f, height = 15.dp)
            SkeletonLine(widthFraction = 0.45f, height = 12.dp)
        }
    }
}

@Composable
fun PodcastItemSkeleton(modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SkeletonBox(
                modifier = Modifier.size(80.dp),
                shape = RoundedCornerShape(8.dp),
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SkeletonLine(widthFraction = 0.82f, height = 16.dp)
                SkeletonLine(widthFraction = 0.55f, height = 12.dp)
                SkeletonLine(widthFraction = 0.34f, height = 12.dp)
            }
        }
    }
}

@Composable
fun BlogCardSkeleton(modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            )
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SkeletonLine(widthFraction = 0.8f, height = 20.dp)
                SkeletonLine(widthFraction = 0.4f, height = 12.dp)
                SkeletonLine(widthFraction = 0.95f, height = 14.dp)
                SkeletonLine(widthFraction = 0.72f, height = 14.dp)
            }
        }
    }
}

@Composable
fun BlogBodySkeleton(modifier: Modifier = Modifier) {
    ShimmerHost {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SkeletonLine(widthFraction = 0.96f, height = 15.dp)
            SkeletonLine(widthFraction = 0.92f, height = 15.dp)
            SkeletonLine(widthFraction = 0.78f, height = 15.dp)
            Spacer(modifier = Modifier.height(6.dp))
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                shape = RoundedCornerShape(12.dp),
            )
            Spacer(modifier = Modifier.height(6.dp))
            SkeletonLine(widthFraction = 0.94f, height = 15.dp)
            SkeletonLine(widthFraction = 0.88f, height = 15.dp)
            SkeletonLine(widthFraction = 0.62f, height = 15.dp)
        }
    }
}

@Composable
fun AboutCardSkeleton(modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SkeletonBox(
                modifier = Modifier.size(120.dp),
                shape = RoundedCornerShape(12.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SkeletonLine(widthFraction = 0.6f, height = 18.dp)
                SkeletonLine(widthFraction = 0.95f, height = 13.dp)
                SkeletonLine(widthFraction = 0.88f, height = 13.dp)
                SkeletonLine(widthFraction = 0.70f, height = 13.dp)
            }
        }
    }
}

@Composable
fun ChatChannelSkeleton(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SkeletonCircle(size = 44.dp)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SkeletonLine(widthFraction = 0.62f, height = 14.dp)
            SkeletonLine(widthFraction = 0.85f, height = 12.dp)
        }
    }
}

@Composable
fun ChatMessageSkeleton(isOwn: Boolean = false, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = if (isOwn) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!isOwn) {
            SkeletonCircle(size = 32.dp)
            Spacer(modifier = Modifier.width(8.dp))
        }
        Column(
            horizontalAlignment = if (isOwn) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (!isOwn) {
                SkeletonBox(
                    modifier = Modifier.width(88.dp).height(11.dp),
                    shape = RoundedCornerShape(4.dp),
                )
            }
            SkeletonBox(
                modifier = Modifier
                    .width(if (isOwn) 200.dp else 240.dp)
                    .height(if (isOwn) 44.dp else 56.dp),
                shape = RoundedCornerShape(14.dp),
            )
        }
    }
}

@Composable
fun ProfileCardSkeleton(modifier: Modifier = Modifier) {
    ShimmerHost {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SkeletonCircle(size = 110.dp)
            SkeletonLine(widthFraction = 0.45f, height = 20.dp)
            SkeletonLine(widthFraction = 0.62f, height = 14.dp)
            Spacer(modifier = Modifier.height(6.dp))
            SkeletonLine(widthFraction = 0.9f, height = 44.dp)
            SkeletonLine(widthFraction = 0.9f, height = 44.dp)
            SkeletonLine(widthFraction = 0.9f, height = 44.dp)
        }
    }
}

@Composable
fun PasskeyRowSkeleton(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SkeletonCircle(size = 36.dp)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SkeletonLine(widthFraction = 0.5f, height = 14.dp)
            SkeletonLine(widthFraction = 0.35f, height = 11.dp)
        }
    }
}

@Composable
fun OfflineOrErrorState(
    title: String,
    subtitle: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            textAlign = TextAlign.Center,
        )
        if (onRetry != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF7F33)),
                shape = RoundedCornerShape(20.dp),
            ) {
                Text("Retry", color = Color.White)
            }
        }
    }
}
