package net.winedownwednesday.web.composables

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.browser.localStorage
import kotlinx.browser.window
import net.winedownwednesday.web.data.models.EventPromo
import net.winedownwednesday.web.utils.WdwLocalDate

private val AccentOrange = Color(0xFFFF7F33)
private val UrgencyRed = Color(0xFFC62828)
private val DarkBg = Color(0xFF0A0A14)
private const val SEEN_PREFIX = "wdw_event_promo_seen_"
private const val URGENCY_PREFIX = "wdw_event_promo_urgency_seen_"
private const val LEGACY_SEEN_PREFIX = "event_promo_seen_"
private const val LEGACY_URGENCY_PREFIX = "event_promo_urgency_seen_"

private fun parsePromoEndLocalDate(promoEndDate: String): WdwLocalDate? {
    val isoDay = promoEndDate.trim().take(10)
    if (isoDay.length < 10) return null
    return runCatching { WdwLocalDate.parse(isoDay) }.getOrNull()
}

private fun daysUntilInTimezone(promoEndDate: String, timezone: String?): Int? {
    val endDate = parsePromoEndLocalDate(promoEndDate) ?: return null
    val tz = CalendarUtils.resolveTimezone(timezone)
    val today = CalendarUtils.todayInTimezone(tz)
    return (endDate.toEpochDays() - today.toEpochDays()).toInt()
}

// ── Seen-tracking helpers (UID-scoped in localStorage, sessionStorage for guests) ──

private fun normalizedPromoUserKey(userKey: String?): String? {
    val trimmed = userKey?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return if (trimmed.contains("@")) trimmed.lowercase() else trimmed
}

private fun promoStorageKey(prefix: String, eventId: Long, userKey: String?): String {
    val norm = normalizedPromoUserKey(userKey)
    return if (norm != null) "$prefix${norm}_$eventId" else "$prefix$eventId"
}

/**
 * Returns true if the user has already dismissed the promo for the given event.
 * Scoped per authenticated UID in localStorage; anonymous visits use sessionStorage
 * so logged-out dismissals never suppress promos after sign-in or for other users.
 */
fun isPromoSeen(eventId: Long, userKey: String? = null): Boolean =
    runCatching {
        val norm = normalizedPromoUserKey(userKey)
        if (norm != null) {
            localStorage.getItem(promoStorageKey(SEEN_PREFIX, eventId, norm)) != null ||
                localStorage.getItem(promoStorageKey(LEGACY_SEEN_PREFIX, eventId, norm.lowercase())) != null
        } else {
            window.sessionStorage.getItem(promoStorageKey(SEEN_PREFIX, eventId, null)) != null
        }
    }.getOrDefault(false)

/**
 * Returns true if the urgency re-show has already
 * been dismissed for the given event.
 */
fun isPromoUrgencySeen(eventId: Long, userKey: String? = null): Boolean =
    runCatching {
        val norm = normalizedPromoUserKey(userKey)
        if (norm != null) {
            localStorage.getItem(promoStorageKey(URGENCY_PREFIX, eventId, norm)) != null ||
                localStorage.getItem(promoStorageKey(LEGACY_URGENCY_PREFIX, eventId, norm.lowercase())) != null
        } else {
            window.sessionStorage.getItem(promoStorageKey(URGENCY_PREFIX, eventId, null)) != null
        }
    }.getOrDefault(false)

/**
 * Marks the promo as seen. If urgent, also marks
 * the urgency re-show as seen.
 */
fun markPromoSeen(eventId: Long, isUrgent: Boolean, userKey: String? = null) {
    try {
        val norm = normalizedPromoUserKey(userKey)
        val seenKey = promoStorageKey(SEEN_PREFIX, eventId, norm)
        val urgencyKey = promoStorageKey(URGENCY_PREFIX, eventId, norm)
        val storage = if (norm != null) localStorage else window.sessionStorage
        storage.setItem(seenKey, "seen")
        if (isUrgent) {
            storage.setItem(urgencyKey, "seen")
        }
    } catch (_: Throwable) {
    }
}

/**
 * Returns true if the promo end date is within 0..2 days in the event's IANA timezone
 * (defaulting to America/New_York).
 */
fun isPromoUrgent(promoEndDate: String, timezone: String? = null): Boolean {
    if (promoEndDate.isBlank()) return false
    val days = daysUntilInTimezone(promoEndDate, timezone) ?: return false
    return days in 0..2
}

/**
 * Returns true if the promo has expired in the event's IANA timezone.
 */
fun isPromoExpired(promoEndDate: String, timezone: String? = null): Boolean {
    if (promoEndDate.isBlank()) return false
    val days = daysUntilInTimezone(promoEndDate, timezone) ?: return false
    return days < 0
}

/**
 * Computes how many days remain until the promo end date in the event's IANA timezone.
 * Returns null if no end date or if [promoEndDate] is malformed.
 */
fun promoDaysLeft(promoEndDate: String, timezone: String? = null): Int? {
    if (promoEndDate.isBlank()) return null
    val days = daysUntilInTimezone(promoEndDate, timezone) ?: return null
    return days.coerceAtLeast(0)
}

/**
 * Decides whether to show the promo for a given event.
 * - First time: always show
 * - Already seen: only re-show if urgent (0..2 days in event timezone) AND urgency
 *   hasn't been dismissed yet
 */
fun shouldShowPromo(
    eventId: Long,
    promoEndDate: String,
    userKey: String? = null,
    timezone: String? = null,
): Boolean {
    if (!isPromoSeen(eventId, userKey)) return true
    if (isPromoUrgent(promoEndDate, timezone) && !isPromoUrgencySeen(eventId, userKey)) {
        return true
    }
    return false
}

// ── Dialog composable ──────────────────────────────────

/**
 * Event promo interstitial modal. Shows a hero image with
 * gradient overlay, event details, urgency badge, and
 * RSVP/dismiss CTAs.
 *
 * Priority: Onboarding > What's New > **EventPromo** > PasskeyPrompt
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventPromoDialog(
    promo: EventPromo,
    onRsvp: () -> Unit,
    onDismiss: () -> Unit,
    userKey: String? = null,
    eventTimezone: String? = null,
) {
    val urgent = remember(promo.promoEndDate, eventTimezone) {
        isPromoUrgent(promo.promoEndDate, eventTimezone)
    }
    val remaining = remember(promo.promoEndDate, eventTimezone) {
        promoDaysLeft(promo.promoEndDate, eventTimezone)
    }
    val heroUrl = promo.heroImageUrl.ifBlank { promo.eventImageUrl }

    BasicAlertDialog(onDismissRequest = {
        markPromoSeen(promo.eventId, urgent, userKey)
        onDismiss()
    }) {
        Box(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(DarkBg)
        ) {
            Column {
                // ── Hero image + gradient ────────────────────
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                ) {
                    if (heroUrl.isNotBlank()) {
                        WdwAsyncImage(
                            url = heroUrl,
                            contentDescription = promo.eventName
                                .ifBlank { "Event promotion" },
                            decodeWidthPx = 960,
                            decodeHeightPx = 560,
                            cacheTag = "promo960",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .wdwBottomProgressiveBlur(
                                    maxRadius = 10.dp,
                                    clearUntilFraction = 0.58f,
                                ),
                        )
                    }
                    // Gradient overlay
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        DarkBg.copy(alpha = 0.25f),
                                        DarkBg.copy(alpha = 0.7f),
                                        DarkBg,
                                    ),
                                    startY = 0f,
                                    endY = Float.MAX_VALUE,
                                )
                            )
                    )

                    // Close button
                    IconButton(
                        onClick = {
                            markPromoSeen(promo.eventId, urgent, userKey)
                            onDismiss()
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .size(36.dp)
                            .background(
                                Color.Black.copy(alpha = 0.4f),
                                CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // ── Content ─────────────────────────────────
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 32.dp)
                        .padding(bottom = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Urgency badge
                    if (urgent && remaining != null) {
                        UrgencyBadge(remaining)
                        Spacer(Modifier.height(16.dp))
                    }

                    // Tagline
                    Text(
                        text = promo.tagline.ifBlank { "You're Invited" },
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        lineHeight = 32.sp,
                    )

                    Spacer(Modifier.height(20.dp))

                    // Event details
                    if (promo.eventName.isNotBlank()) {
                        PromoDetailRow(
                            icon = Icons.Default.Star,
                            text = promo.eventName,
                        )
                    }
                    if (promo.eventDate.isNotBlank()) {
                        PromoDetailRow(
                            icon = Icons.Default.DateRange,
                            text = promo.eventDate,
                        )
                    }
                    if (promo.eventLocation.isNotBlank()) {
                        PromoDetailRow(
                            icon = Icons.Default.LocationOn,
                            text = promo.eventLocation,
                        )
                    }

                    Spacer(Modifier.height(24.dp))

                    // RSVP CTA (WCAG AA WdwBannerFillDark 4.78:1 with white ink)
                    Button(
                        onClick = {
                            markPromoSeen(promo.eventId, urgent, userKey)
                            onRsvp()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WdwBannerFillDark,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Text(
                            text = promo.ctaText.ifBlank { "RSVP Now" },
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    // Maybe Later
                    TextButton(
                        onClick = {
                            markPromoSeen(promo.eventId, urgent, userKey)
                            onDismiss()
                        },
                    ) {
                        Text(
                            text = "Maybe Later",
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 15.sp,
                        )
                    }
                }
            }
        }
    }
}

// ── Sub-composables ────────────────────────────────────

@Composable
private fun UrgencyBadge(daysLeft: Int) {
    val transition = rememberInfiniteTransition(
        label = "urgency-pulse"
    )
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse-alpha",
    )

    val text = when (daysLeft) {
        0 -> "Last day to RSVP!"
        1 -> "Only 1 day left to RSVP!"
        else -> "Only $daysLeft days left to RSVP!"
    }

    Box(
        modifier = Modifier
            .graphicsLayer { this.alpha = alpha }
            .background(UrgencyRed, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun PromoDetailRow(
    icon: ImageVector,
    text: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = AccentOrange,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = text,
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 15.sp,
        )
    }
}
