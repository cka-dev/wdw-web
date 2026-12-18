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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.size.Scale
import net.winedownwednesday.web.composables.WdwModalCloseButton
import net.winedownwednesday.web.composables.WdwModalDialog
import net.winedownwednesday.web.composables.WdwOrangeButton
import net.winedownwednesday.web.composables.WdwOverlayEscapeHandler
import net.winedownwednesday.web.composables.wdwAccentColor
import net.winedownwednesday.web.composables.wdwImageRequest
import net.winedownwednesday.web.data.Event
import net.winedownwednesday.web.data.Wine
import net.winedownwednesday.web.ui.icons.WdwIcons

/**
 * Modal picker for sharing a Cellar Wine (`wdw_wine`) or Gathering (`wdw_event`) card
 * directly into the active channel or thread without disturbing the composer draft.
 */
@Composable
fun WdwShareCardPickerModal(
    wines: List<Wine>?,
    events: List<Event>?,
    isHydrating: Boolean,
    isOnline: Boolean,
    onHydrateCatalog: () -> Unit,
    onSelectWine: (Wine) -> Unit,
    onSelectEvent: (Event) -> Unit,
    onDismiss: () -> Unit,
) {
    WdwOverlayEscapeHandler(enabled = true, priority = 30, onDismiss = onDismiss)

    LaunchedEffect(wines, events, isOnline) {
        if (isOnline && (wines == null || events == null)) {
            onHydrateCatalog()
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = The Cellar, 1 = Gatherings
    val searchState = rememberTextFieldState()
    val query = searchState.text.toString().trim()

    val filteredWines = remember(wines, query) {
        val list = wines.orEmpty()
        if (query.isEmpty()) list
        else list.filter { w ->
            w.name.contains(query, ignoreCase = true) ||
                w.type.contains(query, ignoreCase = true) ||
                w.region.contains(query, ignoreCase = true) ||
                w.year.contains(query, ignoreCase = true)
        }
    }

    val filteredEvents = remember(events, query) {
        val list = events.orEmpty()
        if (query.isEmpty()) list
        else list.filter { e ->
            e.name.contains(query, ignoreCase = true) ||
                e.location.contains(query, ignoreCase = true) ||
                e.date.contains(query, ignoreCase = true)
        }
    }

    WdwModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 500.dp,
        maxHeightFraction = 0.84f,
        showCrest = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Share in Bubbly Chat",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                WdwModalCloseButton(onClick = onDismiss, contentDescription = "Close share picker")
            }

            Spacer(Modifier.height(12.dp))

            val accent = wdwAccentColor()
            // Segmented tabs: The Cellar | Gatherings
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf("🍷 The Cellar", "📅 Gatherings").forEachIndexed { idx, label ->
                    val active = selectedTab == idx
                    Surface(
                        color = if (active) WdwOrangeButton else Color.Transparent,
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .semantics {
                                role = Role.Button
                                contentDescription = label
                            }
                            .clickable { selectedTab = idx },
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Search input (TextFieldState)
            val searchFocusRequester = remember { FocusRequester() }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        try {
                            searchFocusRequester.requestFocus()
                        } catch (_: Throwable) {
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    state = searchState,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                    ),
                    cursorBrush = SolidColor(accent),
                    decorator = { innerTextField ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = if (selectedTab == 0) "Search wines by name, varietal, or region..." else "Search gatherings by title, date, or venue...",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            innerTextField()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(searchFocusRequester)
                        .semantics {
                            contentDescription = if (selectedTab == 0) "Search wines" else "Search gatherings"
                        },
                )
                if (query.isNotEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .semantics {
                                role = Role.Button
                                contentDescription = "Clear search"
                            }
                            .clickable { searchState.clearText() },
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            if (!isOnline) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "You're offline — reconnect to share a card.",
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 12.sp,
                )
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Spacer(Modifier.height(6.dp))

            val loadingActiveTab = isHydrating && ((selectedTab == 0 && wines == null) || (selectedTab == 1 && events == null))
            when {
                loadingActiveTab -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = accent, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = if (selectedTab == 0) "Loading The Cellar..." else "Loading Gatherings...",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
                selectedTab == 0 -> {
                    if (filteredWines.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (query.isEmpty()) "No wines available yet" else "No wines matching \"${query.take(60)}\"",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(filteredWines, key = { "share_wine_${it.id}" }) { wine ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = "Share wine ${wine.name}"
                                        }
                                        .clickable(enabled = isOnline) {
                                            onSelectWine(wine)
                                            onDismiss()
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFFF7F3EC)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            val safeImg = sanitizeChatHttpsUrl(wine.imageUrl)
                                            if (safeImg.isNotEmpty()) {
                                                val ctx = LocalPlatformContext.current
                                                val req = remember(safeImg, ctx) {
                                                    wdwImageRequest(ctx, safeImg, 128, 128, Scale.FIT, "winePick128")
                                                }
                                                AsyncImage(
                                                    model = req,
                                                    contentDescription = wine.name,
                                                    modifier = Modifier.fillMaxSize().padding(2.dp),
                                                    contentScale = ContentScale.Fit,
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = WdwIcons.WineBar,
                                                    contentDescription = null,
                                                    tint = accent,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = wine.name,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val sub = listOf(wine.year, wine.type, wine.region)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" \u00B7 ")
                                            if (sub.isNotEmpty()) {
                                                Text(
                                                    text = sub,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Share",
                                            color = if (isOnline) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (filteredEvents.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (query.isEmpty()) "No gatherings available yet" else "No gatherings matching \"${query.take(60)}\"",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(filteredEvents, key = { "share_event_${it.id}" }) { event ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = "Share gathering ${event.name}"
                                        }
                                        .clickable(enabled = isOnline) {
                                            onSelectEvent(event)
                                            onDismiss()
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(accent.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            val safeImg = sanitizeChatHttpsUrl(event.imageUrl)
                                            if (safeImg.isNotEmpty()) {
                                                val ctx = LocalPlatformContext.current
                                                val req = remember(safeImg, ctx) {
                                                    wdwImageRequest(ctx, safeImg, 128, 128, Scale.FILL, "eventPick128")
                                                }
                                                AsyncImage(
                                                    model = req,
                                                    contentDescription = event.name,
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop,
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = WdwIcons.Event,
                                                    contentDescription = null,
                                                    tint = accent,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = event.name,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val dt = listOf(event.date, event.time.orEmpty())
                                                .filter { it.isNotBlank() }
                                                .joinToString(" \u00B7 ")
                                            if (dt.isNotEmpty()) {
                                                Text(
                                                    text = dt,
                                                    color = accent,
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            if (event.location.isNotBlank()) {
                                                Text(
                                                    text = event.location,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Share",
                                            color = if (isOnline) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
