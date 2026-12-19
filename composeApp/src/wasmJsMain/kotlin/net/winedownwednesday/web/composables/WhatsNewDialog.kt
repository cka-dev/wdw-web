package net.winedownwednesday.web.composables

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.browser.localStorage
import kotlinx.browser.window
import net.winedownwednesday.web.data.models.WhatsNew
import net.winedownwednesday.web.ui.icons.WdwIcons
import net.winedownwednesday.web.utils.SemVer
import net.winedownwednesday.web.utils.whatsNewSeenKey

/**
 * Returns the last "What's New" version the user has seen.
 * Authenticated users are strictly scoped by Firebase UID (`wdw_whats_new_seen_version_${uid}`)
 * in `localStorage`; anonymous visitors use `sessionStorage` so guest dismissals never bleed
 * into signed-in accounts on a shared browser (CP-3).
 */
fun getSeenWhatsNewVersion(userKey: String? = null): String? =
    runCatching {
        val norm = userKey?.trim()?.takeIf { it.isNotEmpty() }
        if (norm != null) {
            localStorage.getItem(whatsNewSeenKey(norm))
                ?: localStorage.getItem(whatsNewSeenKey(norm.lowercase()))
        } else {
            window.sessionStorage.getItem(whatsNewSeenKey(null))
        }
    }.getOrNull()

/**
 * Marks the given version as "seen" monotonically (never downgrading a higher
 * SemVer already stored for that UID).
 */
fun markWhatsNewSeen(version: String, userKey: String? = null) {
    try {
        val norm = userKey?.trim()?.takeIf { it.isNotEmpty() }
        val key = whatsNewSeenKey(norm)
        val storage = if (norm != null) localStorage else window.sessionStorage
        val existing = storage.getItem(key)
        val canonical = SemVer.maxCanonical(existing, version) ?: version
        storage.setItem(key, canonical)
    } catch (_: Throwable) {
    }
}

/**
 * Dialog showing release highlights for the current version.
 * Shown once per SemVer — the caller gates display via [shouldShowWhatsNew].
 * Programmatic dismissals (sign-out, deep-link arrival, route interruption)
 * bypass [markWhatsNewSeen] so seen markers are never burned prematurely.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewDialog(
    whatsNew: WhatsNew,
    onDismiss: () -> Unit,
    userKey: String? = null,
    isProgrammaticDismiss: () -> Boolean = { false },
) {
    val isDark = LocalIsDarkTheme.current
    val dismissWithSeen = {
        if (!isProgrammaticDismiss()) {
            markWhatsNewSeen(whatsNew.version, userKey)
        }
        onDismiss()
    }

    WdwModalDialog(
        onDismissRequest = dismissWithSeen,
        maxWidth = 460.dp,
        showCrest = true,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 26.dp, vertical = 26.dp)
            ) {
                // ── Vector sparkle header (zero raw emoji on Skiko canvas) ──
                Icon(
                    imageVector = WdwIcons.AutoAwesome,
                    contentDescription = null,
                    tint = wdwAccentColor(isDark),
                    modifier = Modifier.size(36.dp),
                )
                Spacer(Modifier.height(10.dp))

                // ── Title ───────────────────────────────────
                Text(
                    text = whatsNew.title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))

                // ── Items list ──────────────────────────────
                whatsNew.items.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = item.emoji,
                            fontSize = 22.sp,
                            modifier = Modifier
                                .size(36.dp)
                                .padding(end = 8.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme
                                    .colorScheme.onSurface,
                            )
                            Text(
                                text = item.description,
                                fontSize = 13.sp,
                                color = MaterialTheme
                                    .colorScheme.onSurfaceVariant,
                                lineHeight = 18.sp,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))

                // ── Dismiss button (WCAG AA wdwPrimaryButtonColors) ──
                Button(
                    onClick = dismissWithSeen,
                    colors = wdwPrimaryButtonColors(isDark),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp),
                ) {
                    Text(
                        text = "Got it!",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }

            WdwModalCloseButton(
                onClick = dismissWithSeen,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(14.dp),
            )
        }
    }
}
