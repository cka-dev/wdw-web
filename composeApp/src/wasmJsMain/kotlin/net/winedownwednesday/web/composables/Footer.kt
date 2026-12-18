package net.winedownwednesday.web.composables

import net.winedownwednesday.web.BuildConfig

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Grid
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.browser.window
import net.winedownwednesday.web.ui.icons.WdwIcons
import net.winedownwednesday.web.utils.WdwDateClock
import org.jetbrains.compose.resources.painterResource
import wdw_web.composeapp.generated.resources.Download_on_the_App_Store_Badge_US_UK_RGB_wht_092917
import wdw_web.composeapp.generated.resources.Google_Play_App
import wdw_web.composeapp.generated.resources.Res
import wdw_web.composeapp.generated.resources.ig_logo_96
import wdw_web.composeapp.generated.resources.yt_logo_96

// ── External links ────────────────────────────────────────
private const val INSTAGRAM_URL    = "https://www.instagram.com/thewinedownwednesday/"
private const val YOUTUBE_URL      = "https://www.youtube.com/@uncorked.conversations"
private const val PLAY_STORE_URL   =
    "https://play.google.com/store/apps/details?id=net.winedownwednesday.android"
private const val APP_STORE_URL    = "https://apps.apple.com/us/app/wine-down-wednesday/id6760641629"
internal const val PRIVACY_POLICY_URL = "/privacy"
internal const val TERMS_OF_USE_URL   = "/terms"
internal const val DELETE_ACCOUNT_URL = "/delete-account"

internal fun openLegalUrl(url: String) {
    window.open(url, "_blank", "noopener")
}

@Immutable
private data class WdwStickyFooterArrangement(
    override val spacing: Dp = 0.dp,
) : Arrangement.Vertical {
    override fun Density.arrange(
        totalSize: Int,
        sizes: IntArray,
        outPositions: IntArray,
    ) {
        if (sizes.isEmpty()) return
        val spacingPx = spacing.roundToPx()
        var y = 0
        for (i in sizes.indices) {
            outPositions[i] = y
            y += sizes[i] + spacingPx
        }
        val contentHeight = y - spacingPx
        if (sizes.size >= 2 && contentHeight < totalSize) {
            outPositions[sizes.lastIndex] =
                (totalSize - sizes[sizes.lastIndex]).coerceAtLeast(
                    outPositions[sizes.lastIndex],
                )
        }
    }
}

/**
 * Vertical arrangement for scrollable page lists (`LazyColumn` / `LazyVerticalGrid`)
 * whose final item is the site [Footer].
 *
 * Stacks items top-down with [spacing] between them. When all items together are
 * shorter than the available viewport height, the final item (the footer) is anchored
 * flush to the bottom edge so short pages never show an empty band beneath the footer.
 * When content meets or exceeds the viewport height, placement matches
 * `Arrangement.spacedBy(spacing)`.
 */
fun wdwStickyFooterArrangement(spacing: Dp = 0.dp): Arrangement.Vertical =
    WdwStickyFooterArrangement(spacing)

// ──────────────────────────────────────────────────────────
//  Slim desktop / tablet footer  — single-row layout
// ──────────────────────────────────────────────────────────
@Composable
fun Footer(
    modifier: Modifier = Modifier,
    onContactClick: () -> Unit = {},
    onShortcutsClick: (() -> Unit)? = null,
) {
    val accent = wdwAccentColor()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .focusGroup()
            .background(MaterialTheme.colorScheme.primary)
    ) {
        // Brand accent divider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(accent.copy(alpha = 0.85f))
        )

        // ── Main content grid (4 responsive equal-track columns via Compose 1.13 Grid) ──
        Grid(
            config = {
                column(1.fr)
                column(1.fr)
                column(1.fr)
                column(1.fr)
                gap(row = 0.dp, column = 24.dp)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 48.dp, vertical = 18.dp),
        ) {
            // ── Col 1 · Connect (social icons) ───────────────────────
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FooterLabel("Connect")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(
                        painter = painterResource(Res.drawable.ig_logo_96),
                        contentDescription = "Instagram",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .size(24.dp)
                            .clickable { window.open(INSTAGRAM_URL) }
                    )
                    Icon(
                        painter = painterResource(Res.drawable.yt_logo_96),
                        contentDescription = "YouTube",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .size(24.dp)
                            .clickable { window.open(YOUTUBE_URL) }
                    )
                }
            }

            // ── Col 2 · Contact ───────────────────────────────────────
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FooterLabel("Contact")
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.clickable { onContactClick() },
                    ) {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Default.Email,
                            contentDescription = "Contact us",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Contact Us",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.Default.Phone,
                        contentDescription = "Call us",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .size(22.dp)
                            .clickable { window.open("tel:+14049393370") }
                    )
                }
            }

            // ── Col 3 · Get our Apps ──────────────────────────────────
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FooterLabel("Get our Apps")
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(Res.drawable.Google_Play_App),
                        contentDescription = "Get it on Google Play",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .height(34.dp)
                            .widthIn(max = 105.dp)
                            .clickable { window.open(PLAY_STORE_URL) }
                    )
                    Image(
                        painter = painterResource(Res.drawable
                            .Download_on_the_App_Store_Badge_US_UK_RGB_wht_092917),
                        contentDescription = "Download on the App Store",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .height(34.dp)
                            .widthIn(max = 105.dp)
                            .clickable { window.open(APP_STORE_URL) }
                    )
                }
            }

            // ── Col 4 · Legal ─────────────────────────────────────────
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val currentYear = remember {
                    WdwDateClock.currentYear()
                }
                FooterLabel("Legal")
                Text(
                    text = "© $currentYear Wine Down Wednesday · v${BuildConfig.VERSION}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.76f),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FooterLegalLink(
                        label = "Privacy Policy",
                        description = "Open Privacy Policy",
                        onClick = { openLegalUrl(PRIVACY_POLICY_URL) },
                    )
                    FooterLegalDot()
                    FooterLegalLink(
                        label = "Terms",
                        description = "Open Terms of Use & Community Guidelines",
                        onClick = { openLegalUrl(TERMS_OF_USE_URL) },
                    )
                    FooterLegalDot()
                    FooterLegalLink(
                        label = "Delete Account",
                        description = "Open Account & Data Deletion",
                        onClick = { openLegalUrl(DELETE_ACCOUNT_URL) },
                    )
                }
                if (onShortcutsClick != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .semantics { contentDescription = "Keyboard shortcuts" }
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Open keyboard shortcuts",
                                onClick = { onShortcutsClick() },
                            ),
                    ) {
                        Icon(
                            imageVector = WdwIcons.Keyboard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "Shortcuts (?)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
                        )
                    }
                }
            }
        }
    }
}


// ── Internal helpers ──────────────────────────────────────

@Composable
private fun FooterLegalLink(
    label: String,
    description: String,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f),
        modifier = Modifier
            .semantics { contentDescription = description }
            .clickable(
                role = Role.Button,
                onClickLabel = description,
                onClick = onClick,
            ),
    )
}

@Composable
private fun FooterLegalDot() {
    Text(
        text = "·",
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.55f),
    )
}

@Composable
private fun FooterLabel(text: String) {
    Text(
        text = text.uppercase(),
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = wdwAccentColor(),
        letterSpacing = 1.sp
    )
}

// ──────────────────────────────────────────────────────────
//  Slim compact footer — rendered at the bottom of scrollable pages on mobile
// ──────────────────────────────────────────────────────────
@Composable
fun CompactFooter(
    modifier: Modifier = Modifier,
    onContactClick: () -> Unit = {},
) {
    val accent = wdwAccentColor()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .focusGroup()
            .background(MaterialTheme.colorScheme.primary)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(accent.copy(alpha = 0.55f))
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Social + Contact icons
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ig_logo_96),
                    contentDescription = "Instagram",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { window.open(INSTAGRAM_URL) }
                )
                Icon(
                    painter = painterResource(Res.drawable.yt_logo_96),
                    contentDescription = "YouTube",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { window.open(YOUTUBE_URL) }
                )
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Default.Email,
                    contentDescription = "Contact Us",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { onContactClick() }
                )
            }

            // Store badges
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(
                    painter = painterResource(Res.drawable.Google_Play_App),
                    contentDescription = "Google Play",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .height(22.dp)
                        .widthIn(max = 74.dp)
                        .clickable { window.open(PLAY_STORE_URL) }
                )
                Image(
                    painter = painterResource(Res.drawable
                        .Download_on_the_App_Store_Badge_US_UK_RGB_wht_092917),
                    contentDescription = "App Store",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .height(22.dp)
                        .widthIn(max = 74.dp)
                        .clickable { window.open(APP_STORE_URL) }
                )
            }

            // Version
            Text(
                text = "v${BuildConfig.VERSION}",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.68f),
            )
        }

        // Subtle first-party legal links row (clean on 360px phones)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FooterLegalLink(
                label = "Privacy Policy",
                description = "Open Privacy Policy",
                onClick = { openLegalUrl(PRIVACY_POLICY_URL) },
            )
            FooterLegalDot()
            FooterLegalLink(
                label = "Terms",
                description = "Open Terms of Use & Community Guidelines",
                onClick = { openLegalUrl(TERMS_OF_USE_URL) },
            )
            FooterLegalDot()
            FooterLegalLink(
                label = "Delete Account",
                description = "Open Account & Data Deletion",
                onClick = { openLegalUrl(DELETE_ACCOUNT_URL) },
            )
        }
    }
}