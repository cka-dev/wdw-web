package net.winedownwednesday.web.composables.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.size.Scale
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import net.winedownwednesday.web.composables.LocalIsDarkTheme
import net.winedownwednesday.web.composables.wdwAccentColor
import net.winedownwednesday.web.composables.wdwImageRequest
import net.winedownwednesday.web.data.Event
import net.winedownwednesday.web.data.Wine
import net.winedownwednesday.web.ui.icons.WdwIcons
import kotlin.math.roundToInt

private val WineCardAccentDark = Color(0xFFE07B5F)
private val WineCardAccentLight = Color(0xFFA93B22)
private val CardDarkBg = Color(0xFF1F1311)
private val CardLightBg = Color(0xFFFAF6EF)
private val WinePedestalLight = Color(0xFFF7F3EC)

/**
 * Builds the locked cross-platform `wdw_wine` Stream attachment JSON payload.
 * Always emits `name`, `title` (= name), AND `fallback` (`"🍷 <name>"`).
 * Never sets `title_link` or `og_scrape_url`.
 */
fun buildSharedWineAttachmentJson(wine: Wine): String {
    val cleanName = clampChatText(wine.name, 160)
    val safeImg = sanitizeChatHttpsUrl(wine.imageUrl)
    return buildJsonObject {
        put("type", "wdw_wine")
        put("wine_id", wine.id)
        put("name", cleanName)
        put("title", cleanName)
        put("fallback", "\uD83C\uDF77 $cleanName")
        put("year", clampChatText(wine.year, 32))
        put("wine_type", clampChatText(wine.type, 80))
        put("region", clampChatText(wine.region, 120))
        if (safeImg.isNotEmpty()) {
            put("image_url", safeImg)
        }
        if (wine.averageRating.isFinite() && wine.averageRating > 0.0 && wine.averageRating <= 5.0) {
            put("rating", (wine.averageRating * 10.0).roundToInt() / 10.0)
        }
    }.toString()
}

/**
 * Builds the locked cross-platform `wdw_event` Stream attachment JSON payload.
 * Always emits `name`, `title` (= name), AND `fallback` (`"📅 <name>"`).
 * Never sets `title_link` or `og_scrape_url`.
 */
fun buildSharedEventAttachmentJson(event: Event): String {
    val cleanName = clampChatText(event.name, 160)
    val safeImg = sanitizeChatHttpsUrl(event.imageUrl)
    return buildJsonObject {
        put("type", "wdw_event")
        put("event_id", event.id)
        put("name", cleanName)
        put("title", cleanName)
        put("fallback", "\uD83D\uDCC5 $cleanName")
        put("date", clampChatText(event.date, 64))
        put("time", clampChatText(event.time, 64))
        put("location", clampChatText(event.location, 160))
        if (safeImg.isNotEmpty()) {
            put("image_url", safeImg)
        }
    }.toString()
}

private fun formatRatingOneDecimal(rating: Double): String {
    val tenths = (rating * 10.0).roundToInt()
    return "${tenths / 10}.${tenths % 10}"
}

@Composable
fun WdwSharedWineBubbleCard(
    data: SharedWineCardData,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    val accent = if (isDark) WineCardAccentDark else WineCardAccentLight
    val bgColor = if (isDark) CardDarkBg else CardLightBg
    val borderColor = accent.copy(alpha = 0.50f)
    val titleColor = if (isDark) Color(0xFFF9F3ED) else Color(0xFF1F1311)
    val subColor = if (isDark) Color(0xFFD5C5BC) else Color(0xFF5C4B44)

    val subtitle = remember(data.year, data.wineType, data.region) {
        listOf(data.year, data.wineType, data.region)
            .filter { it.isNotBlank() }
            .joinToString(" \u00B7 ")
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .widthIn(min = 220.dp, max = 300.dp)
            .clip(RoundedCornerShape(16.dp))
            .semantics {
                role = Role.Button
                contentDescription = "Shared wine ${data.name}. View in The Cellar"
            }
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (data.imageUrl.isNotEmpty()) WinePedestalLight else accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (data.imageUrl.isNotEmpty()) {
                        val ctx = LocalPlatformContext.current
                        val req = remember(data.imageUrl, ctx) {
                            wdwImageRequest(ctx, data.imageUrl, 160, 160, Scale.FIT, "wineCard160")
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = data.name,
                            modifier = Modifier.fillMaxSize().padding(2.dp),
                            contentScale = ContentScale.Fit,
                        )
                    } else {
                        Icon(
                            imageVector = WdwIcons.WineBar,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = data.name,
                        color = titleColor,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = subtitle,
                            color = subColor,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    data.rating?.takeIf { it > 0.0 }?.let { rating ->
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            color = accent.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = "\u2605 ${formatRatingOneDecimal(rating)}",
                                color = accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = borderColor.copy(alpha = 0.35f))
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "View in The Cellar \u2192",
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
fun WdwSharedEventBubbleCard(
    data: SharedEventCardData,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    val accent = wdwAccentColor(isDark)
    val bgColor = if (isDark) CardDarkBg else CardLightBg
    val borderColor = accent.copy(alpha = 0.50f)
    val titleColor = if (isDark) Color(0xFFF9F3ED) else Color(0xFF1F1311)
    val subColor = if (isDark) Color(0xFFD5C5BC) else Color(0xFF5C4B44)

    val dateTime = remember(data.date, data.time) {
        listOf(data.date, data.time).filter { it.isNotBlank() }.joinToString(" \u00B7 ")
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .widthIn(min = 220.dp, max = 300.dp)
            .clip(RoundedCornerShape(16.dp))
            .semantics {
                role = Role.Button
                contentDescription = "Shared gathering ${data.name}. View Gathering and RSVP"
            }
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (data.imageUrl.isNotEmpty()) {
                        val ctx = LocalPlatformContext.current
                        val req = remember(data.imageUrl, ctx) {
                            wdwImageRequest(ctx, data.imageUrl, 160, 160, Scale.FILL, "eventCard160")
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = data.name,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Icon(
                            imageVector = WdwIcons.Event,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = data.name,
                        color = titleColor,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (dateTime.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = dateTime,
                            color = accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (data.location.isNotBlank()) {
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = data.location,
                            color = subColor,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = borderColor.copy(alpha = 0.35f))
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "View Gathering & RSVP \u2192",
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
